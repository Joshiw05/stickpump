package de.gymtracker.ui.body

import de.gymtracker.core.health.BodyRange
import de.gymtracker.data.db.entity.BodyMetricEntity
import de.gymtracker.data.db.entity.MetricSource
import org.junit.Assert.assertEquals
import org.junit.Test

class BodyDataStateTest {
    private val day = 86_400_000L
    private val now = 500 * day

    @Test fun buildsTrendAndKeepsAllEntries() {
        val all = listOf(
            BodyMetricEntity(1, now - 100 * day, 85.0, null, MetricSource.MANUAL),
            BodyMetricEntity(2, now - 5 * day, 83.0, 19.0, MetricSource.HEALTH_CONNECT, "hc:a"),
            BodyMetricEntity(3, now - 1 * day, 82.0, 18.5, MetricSource.HEALTH_CONNECT, "hc:b"),
        )
        val s = BodyDataViewModel.build(all, BodyRange.DAYS_30, now)
        assertEquals(listOf(83.0, 82.0), s.weights.map { it.value })
        assertEquals(-1.0, s.weightChange!!.delta, 1e-9)
        assertEquals(2, s.bodyFat.size)
        assertEquals(3, s.entries.size)
        assertEquals(3L, s.latestWeight!!.id)
        assertEquals(18.5, s.latestBodyFat!!.bodyFatPercent!!, 1e-9)
    }
}
