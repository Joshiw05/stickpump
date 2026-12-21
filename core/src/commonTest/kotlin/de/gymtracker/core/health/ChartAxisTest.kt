package de.gymtracker.core.health

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChartAxisTest {
    @Test
    fun niceTicksForWeightRange() {
        assertEquals(listOf(76.0, 78.0, 80.0, 82.0, 84.0, 86.0), ChartAxis.niceTicks(75.7, 86.8))
        assertEquals(listOf(15.0, 16.0, 17.0, 18.0, 19.0, 20.0), ChartAxis.niceTicks(14.7, 20.6, 5))
        assertEquals(listOf(80.0), ChartAxis.niceTicks(80.0, 80.0))
    }

    @Test
    fun timeTicksIncludeBothEnds() {
        assertEquals(listOf(0L, 100L, 200L, 300L), ChartAxis.timeTicks(0, 300, 4))
        assertEquals(listOf(5L), ChartAxis.timeTicks(5, 5))
    }

    @Test
    fun nearestPointIsFound() {
        val ps = listOf(TrendPoint(0, 1.0), TrendPoint(10, 2.0), TrendPoint(20, 3.0))
        assertEquals(0, ChartAxis.nearestIndex(ps, -5))
        assertEquals(1, ChartAxis.nearestIndex(ps, 12))
        assertEquals(2, ChartAxis.nearestIndex(ps, 16))
        assertEquals(2, ChartAxis.nearestIndex(ps, 99))
        assertNull(ChartAxis.nearestIndex(emptyList(), 3))
    }
}
