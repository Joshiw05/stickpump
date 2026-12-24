package de.gymtracker.core.health

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StepsTest {
    @Test fun emptyInputGivesNothing() = assertNull(Steps.summarize(emptyList()))

    @Test fun todayIsLastAndAverageCoversAllDays() {
        val s = Steps.summarize(listOf(7000, 7000, 7000, 7000, 7000, 7000, 8000))!!
        assertEquals(8000, s.today)
        assertEquals(7142, s.average)
    }

    @Test fun progressIsCappedAtOne() {
        assertEquals(1f, Steps.summarize(listOf(25_000))!!.progress)
        assertEquals(0.5f, Steps.summarize(listOf(5_000))!!.progress)
    }

    @Test fun shortListIsPaddedAndLongListTrimmed() {
        assertEquals(listOf(0L, 0, 0, 0, 0, 100, 200), Steps.summarize(listOf(100, 200))!!.days)
        assertEquals(7, Steps.summarize(List(10) { 1L })!!.days.size)
    }

    @Test fun negativeValuesAreClamped() = assertEquals(0, Steps.summarize(listOf(-5))!!.today)

    @Test fun windowAndPeriodFigures() {
        val s = Steps.summarize(listOf(12_000, 9_000, 10_000, 3_000), window = 30)!!
        assertEquals(30, s.days.size)
        assertEquals(34_000, s.total)
        assertEquals(12_000, s.best)
        assertEquals(2, s.goalDays)
        assertEquals(3, Steps.summarize(listOf(1, 2, 3), window = 3)!!.days.size)
    }

    @Test fun goalIsClamped() {
        assertEquals(1_000, Steps.clampGoal(0))
        assertEquals(50_000, Steps.clampGoal(1_000_000))
        assertEquals(12_000, Steps.clampGoal(12_000))
    }
}
