package de.gymtracker.core.health

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BodyMetricsTest {
    private val day = 24L * 60 * 60 * 1000

    @Test fun normalizeDropsImplausibleValuesAndEmptySamples() {
        val out = BodyMetrics.normalize(
            listOf(
                BodyMetricSample("a", 1, weightKg = 80.0),
                BodyMetricSample("b", 2, weightKg = 5.0), // kein gültiger Wert
                BodyMetricSample("c", 3, weightKg = 700.0, bodyFatPercent = 18.0), // Gewicht verworfen, Fett bleibt
                BodyMetricSample("d", 4, weightKg = Double.NaN),
                BodyMetricSample("e", 5, bodyFatPercent = 0.0),
            ),
        )
        assertEquals(listOf("a", "c"), out.map { it.externalId })
        assertNull(out[1].weightKg)
        assertEquals(18.0, out[1].bodyFatPercent)
    }

    @Test fun normalizeDedupesByExternalIdKeepingNewestAndSorts() {
        val out = BodyMetrics.normalize(
            listOf(
                BodyMetricSample("x", 30, weightKg = 81.0),
                BodyMetricSample("y", 10, weightKg = 80.0),
                BodyMetricSample("x", 50, weightKg = 82.0),
            ),
        )
        assertEquals(listOf("y", "x"), out.map { it.externalId })
        assertEquals(82.0, out.last().weightKg)
    }

    @Test fun syncStartInitialAndIncremental() {
        val now = 1_000 * day
        assertEquals(now - 365 * day, BodyMetrics.syncStartMs(null, now))
        assertEquals(now - 365 * day, BodyMetrics.syncStartMs(0L, now))
        assertEquals(now - 10 * day - 2 * day, BodyMetrics.syncStartMs(now - 10 * day, now))
        // sehr alter Sync: nie weiter zurück als das Anfangsfenster
        assertEquals(now - 365 * day, BodyMetrics.syncStartMs(now - 900 * day, now))
        // Sync in der Zukunft (Uhr verstellt): nicht nach "jetzt"
        assertEquals(now, BodyMetrics.syncStartMs(now + 10 * day, now).coerceAtMost(now))
    }

    @Test fun fullHistoryGoesBackDecadesRegardlessOfLastSync() {
        val now = 20_000 * day
        assertEquals(now - BodyMetrics.FULL_HISTORY_DAYS * day, BodyMetrics.syncStartMs(now - 2 * day, now, needsFullHistory = true))
        assertEquals(now - BodyMetrics.FULL_HISTORY_DAYS * day, BodyMetrics.syncStartMs(null, now, needsFullHistory = true))
    }

    @Test fun lastWeightsAreChronologicalAndLimited() {
        val s = (1..10).map { BodyMetricSample("i$it", it.toLong(), weightKg = 70.0 + it) } +
            BodyMetricSample("bf", 11, bodyFatPercent = 15.0)
        assertEquals(listOf(74.0, 75.0, 76.0, 77.0, 78.0, 79.0, 80.0), BodyMetrics.lastWeights(s, 7))
        assertEquals(80.0, BodyMetrics.latestWeight(s)?.weightKg)
        assertEquals(15.0, BodyMetrics.latestBodyFat(s)?.bodyFatPercent)
    }

    @Test fun adoptionNeverOverwritesNewerManualValue() {
        assertTrue(BodyMetrics.shouldAdoptWeight(true, currentAtMs = 100, sampleAtMs = 200))
        assertFalse(BodyMetrics.shouldAdoptWeight(true, currentAtMs = 300, sampleAtMs = 200))
        assertFalse(BodyMetrics.shouldAdoptWeight(true, currentAtMs = 200, sampleAtMs = 200))
        assertFalse(BodyMetrics.shouldAdoptWeight(false, currentAtMs = 0, sampleAtMs = 200))
    }
}
