package de.gymtracker.core.health

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BodyTrendTest {
    private val day = 86_400_000L
    private val now = 1_000 * day

    @Test fun filterKeepsRangeAndSorts() {
        val pts = listOf(TrendPoint(now - 40 * day, 80.0), TrendPoint(now - 1 * day, 82.0), TrendPoint(now - 10 * day, 81.0))
        assertEquals(listOf(81.0, 82.0), BodyTrend.filter(pts, BodyRange.DAYS_30, now).map { it.value })
        assertEquals(3, BodyTrend.filter(pts, BodyRange.ALL, now).size)
        assertEquals(80.0, BodyTrend.filter(pts, BodyRange.DAYS_90, now).first().value)
    }

    @Test fun movingAverageIsTimeBased() {
        val pts = listOf(
            TrendPoint(0, 80.0), TrendPoint(1 * day, 82.0), TrendPoint(2 * day, 84.0),
            TrendPoint(10 * day, 90.0),
        )
        val avg = BodyTrend.movingAverage(pts, 7).map { it.value }
        assertEquals(80.0, avg[0], 1e-9)
        assertEquals(81.0, avg[1], 1e-9)
        assertEquals(82.0, avg[2], 1e-9)
        assertEquals(90.0, avg[3], 1e-9) // ältere Werte liegen außerhalb des 7-Tage-Fensters
    }

    @Test fun changeNeedsTwoPoints() {
        assertNull(BodyTrend.change(listOf(TrendPoint(0, 80.0))))
        assertEquals(-1.5, BodyTrend.change(listOf(TrendPoint(0, 80.0), TrendPoint(day, 78.5)))!!.delta, 1e-9)
    }
}
