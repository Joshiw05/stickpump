package de.gymtracker.core.health

import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BodyAnalysisTest {

    /** Stückweise lineares Gewicht mit kleinem, deterministischem Rauschen (±0,4 kg). */
    private fun series(vararg legs: Pair<Int, Double>, start: Double = 85.0, bf: ((Double) -> Double)? = null): List<BodyDay> {
        val out = mutableListOf<BodyDay>()
        var day = 0L
        var w = start
        for ((len, target) in legs) {
            val step = (target - w) / len
            repeat(len) {
                w += step
                val noisy = w + 0.4 * sin(day * 1.7)
                out += BodyDay(day, noisy, bf?.invoke(w))
                day++
            }
        }
        return out
    }

    @Test fun detectsMaintainCutBulk() {
        val days = series(84 to 85.5, 112 to 76.0, 70 to 81.0, 84 to 81.0)
        val phases = PhaseDetector.detect(days)
        assertEquals(listOf(PhaseType.MAINTAIN, PhaseType.CUT, PhaseType.BULK, PhaseType.MAINTAIN), phases.map { it.type })
        // lückenlos, deckt alle Tage ab
        assertEquals(0L, phases.first().startDay)
        assertEquals(days.last().day + 1, phases.last().endDay)
        assertTrue(phases.zipWithNext().all { (a, b) -> a.endDay == b.startDay })
        // Grenzen ungefähr an den echten Wendepunkten (±2 Wochen)
        assertTrue(abs(phases[1].startDay - 84) <= 14, "Diät beginnt bei ${phases[1].startDay}")
        assertTrue(abs(phases[2].startDay - 196) <= 14, "Aufbau beginnt bei ${phases[2].startDay}")
    }

    @Test fun shortWiggleIsAbsorbed() {
        // Aufbau mit kurzem Rückgang von 1 kg über 3 Wochen bleibt ein Aufbau
        val days = series(70 to 80.0, 21 to 79.0, 70 to 84.0, start = 76.0)
        val phases = PhaseDetector.detect(days)
        assertEquals(listOf(PhaseType.BULK), phases.map { it.type })
    }

    @Test fun tooFewDaysGiveNoPhase() {
        assertTrue(PhaseDetector.detect(listOf(BodyDay(0, 80.0, null))).isEmpty())
        assertTrue(PhaseDetector.detect(emptyList()).isEmpty())
    }

    @Test fun rateIsPercentOfBodyWeightPerWeek() {
        val t = (0L..14L).toList()
        val v = t.map { 80.0 - 0.08 * it } // 0,56 kg/Woche
        assertEquals(-0.56 / 79.44 * 100, PhaseDetector.ratePercentPerWeek(t, v), 0.01)
    }

    @Test fun dailyAveragesPerDay() {
        val d = 86_400_000L
        val days = BodyDays.daily(listOf(
            BodySample(0, 80.0, null), BodySample(1000, 81.0, 20.0), BodySample(d + 5, null, 18.0),
        ))
        assertEquals(2, days.size)
        assertEquals(80.5, days[0].weightKg!!, 1e-9)
        assertEquals(20.0, days[0].bodyFatPercent!!, 1e-9)
        assertNull(days[1].weightKg)
    }

    @Test fun isolatedBodyFatJumpIsOutlier() {
        val days = (0L..14L).map { BodyDay(it, 85.0, if (it == 0L) 17.6 else 20.0 + (it % 3) * 0.1) }
        val out = BodyFatOutliers.find(days)
        assertEquals(listOf(0L), out.map { it.day })
        assertEquals(20.1, out.single().reference, 0.11)
        assertNull(BodyFatOutliers.without(days, out)[0].bodyFatPercent)
        assertEquals(85.0, BodyFatOutliers.without(days, out)[0].weightKg)
    }

    @Test fun normalNoiseIsNoOutlier() {
        val days = (0L..20L).map { BodyDay(it, 80.0, 18.0 + sin(it.toDouble()) * 0.9) }
        assertTrue(BodyFatOutliers.find(days).isEmpty())
    }

    @Test fun bandStatsUseOnlyDaysInBandAndPhase() {
        val span = PhaseSpan(10, 20, PhaseType.CUT)
        val days = (0L..30L).map { BodyDay(it, 90.0 - it * 0.5, 20.0 - it * 0.1) }
        // Band 82 ± 0,75: Gewicht 82,5 (Tag 15) bis 81,5 (Tag 17)
        val s = assertNotNull(WeightBand.stats(span, days, 82.0))
        assertEquals(15L, s.firstDay)
        assertEquals(17L, s.lastDay)
        assertEquals(3, s.weightDays)
        assertEquals(82.0, s.weightMeanKg, 1e-9)
        assertEquals(18.4, s.bodyFatMean!!, 1e-9)
        assertEquals(82.0 * 0.184, s.fatMassKg!!, 1e-9)
        assertNull(WeightBand.stats(PhaseSpan(0, 5, PhaseType.CUT), days, 82.0))
    }

    private fun band(bf: Double?, count: Int, w: Double = 82.0, first: Long = 0, last: Long = 10) =
        BandStats(PhaseSpan(first, last + 1, PhaseType.CUT), first, last, w, count, bf, count)

    @Test fun bodyFatBelowNoiseIsGrey() {
        val c = BodyComparisons.compare(band(18.3, 11), band(18.1, 33, first = 100, last = 130), emptyList())
        assertEquals(ChangeStatus.WITHIN_NOISE, c.bodyFat.status)
        assertEquals(ChangeStatus.WITHIN_NOISE, c.leanMass.status)
        assertEquals(ChangeStatus.INSUFFICIENT, c.strength.status)
        assertEquals(
            "Körperfett ohne sicheren Unterschied, Kraft: keine vergleichbaren Trainingsdaten. Bei gleichem Gewicht nicht belegbar besser als damals.",
            c.verdict,
        )
    }

    @Test fun clearChangesAreColoured() {
        val better = BodyComparisons.compare(band(19.0, 10), band(17.5, 10, first = 100, last = 110), emptyList())
        assertEquals(ChangeStatus.BETTER, better.bodyFat.status)
        assertEquals(ChangeStatus.BETTER, better.fatMass.status)
        assertEquals(ChangeStatus.BETTER, better.leanMass.status)
        assertTrue(better.verdict.endsWith("belegbar besser als damals."))
        val worse = BodyComparisons.compare(band(17.0, 10), band(18.5, 10, first = 100, last = 110), emptyList())
        assertEquals(ChangeStatus.WORSE, worse.bodyFat.status)
        assertTrue(worse.verdict.endsWith("schlechter als damals."))
    }

    @Test fun fewMeasurementsGiveNoVerdict() {
        val c = BodyComparisons.compare(band(19.0, 2), band(15.0, 10, first = 100, last = 110), emptyList())
        assertEquals(ChangeStatus.INSUFFICIENT, c.bodyFat.status)
        assertEquals("Körperfett: zu wenige Messungen, Kraft: keine vergleichbaren Trainingsdaten. Kein Urteil möglich.", c.verdict)
    }

    @Test fun strengthUsesBestE1rmWithMinimumSessions() {
        val sets = listOf(
            // Kniebeuge: vorher 100x5 (e1RM 116,7), nachher 95x5 (110,8) -> -5 %
            StrengthSet(1, "Kniebeuge", 1, 100.0, 5, 0), StrengthSet(1, "Kniebeuge", 3, 90.0, 5, 0),
            StrengthSet(1, "Kniebeuge", 101, 95.0, 5, 0), StrengthSet(1, "Kniebeuge", 104, 90.0, 5, 0),
            // Bankdrücken: +6 %
            StrengthSet(2, "Bankdrücken", 2, 80.0, 5, 0), StrengthSet(2, "Bankdrücken", 5, 80.0, 4, 0),
            StrengthSet(2, "Bankdrücken", 102, 84.8, 5, 0), StrengthSet(2, "Bankdrücken", 105, 80.0, 5, 0),
            // Rudern nur einmal vorher: fällt raus
            StrengthSet(3, "Rudern", 2, 70.0, 8, 1), StrengthSet(3, "Rudern", 102, 72.0, 8, 1), StrengthSet(3, "Rudern", 106, 72.0, 8, 1),
            // außerhalb der Zeiträume: ignoriert
            StrengthSet(1, "Kniebeuge", 50, 200.0, 1, 0),
        )
        val s = BodyComparisons.strength(sets, 0L..10L, 100L..110L)
        assertEquals(listOf("Bankdrücken", "Kniebeuge"), s.exercises.map { it.name })
        assertEquals(ChangeStatus.BETTER, s.exercises[0].status)
        assertEquals(6.0, s.exercises[0].changePercent, 0.01)
        assertEquals(ChangeStatus.WORSE, s.exercises[1].status)
        assertEquals(-5.0, s.exercises[1].changePercent, 0.01)
        assertEquals(0.5, s.medianPercent!!, 0.01)
        assertEquals(ChangeStatus.WITHIN_NOISE, s.status)
    }

    @Test fun mixedVerdict() {
        val strength = StrengthComparison(emptyList(), -5.0, ChangeStatus.WORSE)
        val v = BodyComparisons.verdict(MetricChange(19.0, 17.0, ChangeStatus.BETTER), strength)
        assertEquals("Körperfett niedriger, Kraft niedriger. Gemischt: teils besser, teils schlechter.", v)
    }

    @Test fun phaseStatsFromSmoothedWeights() {
        val days = (0L..27L).map { BodyDay(it, 80.0 + it * 0.1, if (it % 2 == 0L) 18.0 else null) }
        val s = assertNotNull(PhaseStatistics.of(PhaseSpan(0, 28, PhaseType.BULK), days))
        assertEquals(14, s.bodyFatCount)
        assertEquals(18.0, s.meanBodyFat!!, 1e-9)
        assertTrue(s.ratePercentPerWeek > 0.8 && s.ratePercentPerWeek < 0.9)
        assertTrue(s.endWeightKg > s.startWeightKg)
    }

    @Test fun editsKeepPhasesContiguous() {
        val p = listOf(PhaseSpan(0, 50, PhaseType.MAINTAIN), PhaseSpan(50, 100, PhaseType.CUT), PhaseSpan(100, 150, PhaseType.BULK))
        val moved = PhaseEdits.moveEnd(p, 0, 60)
        assertEquals(60L, moved[0].endDay); assertEquals(60L, moved[1].startDay)
        assertEquals(149L, PhaseEdits.moveEnd(p, 1, 500)[1].endDay) // begrenzt, Nachbar behält einen Tag
        val merged = PhaseEdits.mergeWithNext(p, 1)
        assertEquals(listOf(PhaseType.MAINTAIN, PhaseType.CUT), merged.map { it.type }); assertEquals(150L, merged[1].endDay)
        val split = PhaseEdits.split(p, 2, 120, PhaseType.MAINTAIN)
        assertEquals(listOf(100L to 120L, 120L to 150L), split.drop(2).map { it.startDay to it.endDay })
        assertEquals(PhaseType.CUT, PhaseEdits.setType(p, 0, PhaseType.CUT)[0].type)
    }

    @Test fun encodeDecodeRoundTrip() {
        val p = listOf(PhaseSpan(10, 50, PhaseType.MAINTAIN), PhaseSpan(50, 80, PhaseType.BULK))
        assertEquals(p, PhaseEdits.decode(PhaseEdits.encode(p)))
        assertNull(PhaseEdits.decode("10:50:MAINTAIN;60:80:BULK")) // Lücke
        assertNull(PhaseEdits.decode("x"))
        assertNull(PhaseEdits.decode(""))
        assertNull(PhaseEdits.decode("1:5:WHATEVER"))
    }

    @Test fun extendToFollowsNewData() {
        val p = listOf(PhaseSpan(10, 50, PhaseType.MAINTAIN), PhaseSpan(50, 80, PhaseType.BULK))
        assertEquals(101L, PhaseEdits.extendTo(p, 10, 100).last().endDay)
        assertEquals(listOf(PhaseType.MAINTAIN), PhaseEdits.extendTo(p, 10, 40).map { it.type })
    }

    private fun abs(x: Long) = kotlin.math.abs(x)
}
