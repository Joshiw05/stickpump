package de.gymtracker.ui.body

import de.gymtracker.core.health.BodyComposition
import de.gymtracker.core.health.BodyRange
import de.gymtracker.data.db.entity.BodyMetricEntity
import de.gymtracker.data.db.entity.MetricSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BodyCompositionStateTest {
    private val day = 24L * 3600 * 1000
    private val now = 1000 * day

    private fun scale(t: Long, w: Double, fat: Double, lean: Double, bone: Double) = listOf(
        BodyMetricEntity(timestampMs = t, weightKg = w, source = MetricSource.HEALTH_CONNECT, externalId = "w$t"),
        BodyMetricEntity(timestampMs = t, bodyFatPercent = fat, source = MetricSource.HEALTH_CONNECT, externalId = "f$t"),
        BodyMetricEntity(timestampMs = t, leanMassKg = lean, source = MetricSource.HEALTH_CONNECT, externalId = "l$t"),
        BodyMetricEntity(timestampMs = t, boneMassKg = bone, source = MetricSource.HEALTH_CONNECT, externalId = "b$t"),
    )

    @Test fun buildsLatestChangeBmiAndRangeFilteredFatPoints() {
        val all = scale(now - 100 * day, 90.0, 25.0, 66.0, 3.0) + scale(now - day, 86.4, 22.8, 66.9, 3.3)
        val s = BodyCompositionViewModel.build(all, BodyRange.DAYS_30, now, 175.4, available = true)
        assertTrue(s.loaded)
        assertEquals(22.8, s.latest!!.bodyFatPercent)
        assertEquals(-2.2, s.change.bodyFatPoints!!, 1e-9)
        assertEquals(1, s.fatPoints.size) // die alte Messung liegt außerhalb von 30 Tagen
        assertEquals(2, BodyCompositionViewModel.build(all, BodyRange.ALL, now, 175.4, true).fatPoints.size)
        assertEquals(28.1, s.bmi!!, 0.05)
        assertEquals(BodyComposition.BmiClass.OVER, s.bmiClass)
        assertFalse(s.canConnect)
    }

    @Test fun withoutCompositionOffersConnectOnlyWhenServiceAvailable() {
        val weightOnly = listOf(BodyMetricEntity(timestampMs = now, weightKg = 80.0, source = MetricSource.MANUAL))
        assertTrue(BodyCompositionViewModel.build(weightOnly, BodyRange.ALL, now, null, available = true).canConnect)
        assertFalse(BodyCompositionViewModel.build(weightOnly, BodyRange.ALL, now, null, available = false).canConnect)
        val s = BodyCompositionViewModel.build(weightOnly, BodyRange.ALL, now, null, true)
        assertNull(s.latest)
        assertNull(s.bmi)
    }
}
