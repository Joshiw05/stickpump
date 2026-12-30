package de.gymtracker.core.health

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BodyCompositionTest {
    private val min = 60_000L
    private val day = 24L * 60 * min

    private fun scale(t: Long, weight: Double, fat: Double, lean: Double, bone: Double, water: Double, bmr: Double) = listOf(
        BodyMetricSample("w$t", t, weightKg = weight),
        BodyMetricSample("f$t", t + min, bodyFatPercent = fat),
        BodyMetricSample("l$t", t + min, leanMassKg = lean),
        BodyMetricSample("b$t", t + 2 * min, boneMassKg = bone),
        BodyMetricSample("a$t", t + 2 * min, bodyWaterKg = water),
        BodyMetricSample("m$t", t + 2 * min, bmrKcal = bmr),
    )

    @Test fun groupsSeparateRecordsIntoOneMeasurementAndComputesShares() {
        val snaps = BodyComposition.snapshots(scale(0, 100.0, 22.8, 77.2, 3.8, 55.7, 2094.0))
        assertEquals(1, snaps.size)
        val s = snaps.single()
        assertEquals(22.8, s.bodyFatPercent)
        assertEquals(77.2, s.leanMassPercent!!, 1e-9)
        assertEquals(73.4, s.muscleMassPercent!!, 1e-9)
        assertEquals(3.8, s.boneMassPercent!!, 1e-9)
        assertEquals(55.7, s.bodyWaterPercent!!, 1e-9)
        assertEquals(2094.0, s.bmrKcal)
    }

    @Test fun muscleMassSeriesInKgAndPercentSkipsMeasurementsWithoutBoneMass() {
        val samples = scale(0, 100.0, 22.8, 77.2, 3.8, 55.7, 2094.0) +
            listOf(
                BodyMetricSample("f2", 2 * day, bodyFatPercent = 21.0),
                BodyMetricSample("l2", 2 * day, leanMassKg = 78.0),
            ) +
            scale(4 * day, 100.0, 22.0, 78.0, 4.0, 55.7, 2094.0)
        val snaps = BodyComposition.snapshots(samples)
        assertEquals(3, snaps.size)
        assertNull(snaps[1].muscleMassKg)
        val kg = BodyComposition.muscleMassKgPoints(snaps)
        assertEquals(2, kg.size)
        assertEquals(73.4, kg[0].value, 1e-9)
        assertEquals(74.0, kg[1].value, 1e-9)
        assertEquals(listOf(73.4, 74.0), BodyComposition.muscleMassPercentPoints(snaps).map { kotlin.math.round(it.value * 10) / 10.0 })
    }

    @Test fun bodyFatInKgNeedsAWeight() {
        val samples = listOf(BodyMetricSample("f0", 0, bodyFatPercent = 30.0)) + scale(day, 80.0, 20.0, 64.0, 3.0, 45.0, 1800.0)
        val points = BodyComposition.bodyFatKgPoints(BodyComposition.snapshots(samples))
        assertEquals(16.0, points.single().value, 1e-9)
    }

    @Test fun separateDaysAreSeparateMeasurementsAndWeightOnlyOnesAreSkipped() {
        val samples = scale(0, 90.0, 24.0, 66.0, 3.0, 50.0, 2000.0) +
            BodyMetricSample("w-only", day, weightKg = 89.0) +
            scale(2 * day, 88.0, 23.0, 66.0, 3.0, 50.0, 2000.0)
        val snaps = BodyComposition.snapshots(samples)
        assertEquals(2, snaps.size)
        assertEquals(listOf(0L + 2 * min, 2 * day + 2 * min), snaps.map { it.timestampMs })
    }

    @Test fun missingWeightFallsBackToLastKnownWeight() {
        val samples = listOf(
            BodyMetricSample("w", 0, weightKg = 80.0),
            BodyMetricSample("l", day, leanMassKg = 60.0),
        )
        assertEquals(75.0, BodyComposition.snapshots(samples).single().leanMassPercent!!, 1e-9)
    }

    @Test fun noWeightMeansNoShares() {
        val s = BodyComposition.snapshots(listOf(BodyMetricSample("l", 0, leanMassKg = 60.0, bodyFatPercent = 20.0))).single()
        assertNull(s.leanMassPercent)
        assertEquals(20.0, s.bodyFatPercent)
    }

    @Test fun changeComparesNewestWithPreviousAndNeedsTwoValues() {
        val one = BodyComposition.snapshots(scale(0, 100.0, 25.0, 75.0, 3.0, 55.0, 2000.0))
        val none = BodyComposition.change(one)
        assertNull(none.bodyFatPoints)
        val two = BodyComposition.snapshots(scale(0, 100.0, 25.0, 75.0, 3.0, 55.0, 2000.0) + scale(day, 100.0, 22.6, 77.0, 3.0, 55.0, 2000.0))
        val c = BodyComposition.change(two)
        assertEquals(-2.4, c.bodyFatPoints!!, 1e-9)
        assertEquals(2.0, c.muscleMassPoints!!, 1e-9)
    }

    @Test fun bmiAndClass() {
        assertEquals(28.1, BodyComposition.bmi(86.4, 175.4)!!, 0.05)
        assertNull(BodyComposition.bmi(80.0, 50.0))
        assertNull(BodyComposition.bmi(null, 180.0))
        assertEquals(BodyComposition.BmiClass.UNDER, BodyComposition.bmiClass(18.4))
        assertEquals(BodyComposition.BmiClass.NORMAL, BodyComposition.bmiClass(24.9))
        assertEquals(BodyComposition.BmiClass.OVER, BodyComposition.bmiClass(25.0))
    }

    @Test fun normalizeKeepsNewCompositionFieldsAndDropsImplausible() {
        val out = BodyMetrics.normalize(
            listOf(
                BodyMetricSample("l", 1, leanMassKg = 60.0),
                BodyMetricSample("b", 2, boneMassKg = 50.0),
                BodyMetricSample("m", 3, bmrKcal = 2000.0, bodyWaterKg = 1.0),
            ),
        )
        assertEquals(listOf("l", "m"), out.map { it.externalId })
        assertNull(out[1].bodyWaterKg)
    }
}
