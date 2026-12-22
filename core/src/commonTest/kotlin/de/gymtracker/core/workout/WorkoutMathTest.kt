package de.gymtracker.core.workout

import de.gymtracker.core.model.SetType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorkoutMathTest {
    private fun s(t: SetType, w: Double, r: Int, done: Boolean = true) = SetLite(t, w, r, done)

    @Test
    fun `tonnage ignores warmups and uncompleted sets`() {
        val sets = listOf(
            s(SetType.WARMUP, 40.0, 10),
            s(SetType.WORKING, 80.0, 8),
            s(SetType.WORKING, 80.0, 7, done = false),
            s(SetType.DROP, 60.0, 8),
        )
        assertEquals(80.0 * 8 + 60.0 * 8, WorkoutMath.tonnageKg(sets))
        assertEquals(1, WorkoutMath.workingSetCount(sets))
    }

    @Test
    fun `epley`() {
        assertEquals(100.0, WorkoutMath.epley1Rm(100.0, 1))
        assertEquals(100.0 * (1 + 5 / 30.0), WorkoutMath.epley1Rm(100.0, 5)!!, 1e-9)
        assertNull(WorkoutMath.epley1Rm(0.0, 5))
        assertNull(WorkoutMath.epley1Rm(80.0, 0))
    }
}

class NumberInputTest {
    @Test
    fun `parses comma and dot`() {
        assertEquals(82.5, NumberInput.parseWeight("82,5"))
        assertEquals(82.5, NumberInput.parseWeight(" 82.5 "))
        assertEquals(0.0, NumberInput.parseWeight("0"))
    }

    @Test
    fun `rejects invalid`() {
        assertNull(NumberInput.parseWeight(""))
        assertNull(NumberInput.parseWeight("abc"))
        assertNull(NumberInput.parseWeight("-5"))
        assertNull(NumberInput.parseWeight("NaN"))
        assertNull(NumberInput.parseReps("-1"))
        assertNull(NumberInput.parseReps("8.5"))
        assertEquals(8, NumberInput.parseReps("8"))
    }

    @Test
    fun `formats without trailing zero`() {
        assertEquals("80", NumberInput.formatWeight(80.0))
        assertEquals("82.5", NumberInput.formatWeight(82.5))
        assertEquals("1.25", NumberInput.formatWeight(1.25))
        assertEquals("0", NumberInput.formatWeight(0.0))
    }
}

class TimeFormatTest {
    @Test
    fun `duration`() {
        assertEquals("0:00", TimeFormat.duration(0))
        assertEquals("1:05", TimeFormat.duration(65))
        assertEquals("59:59", TimeFormat.duration(3599))
        assertEquals("1:00:00", TimeFormat.duration(3600))
        assertEquals("0:00", TimeFormat.duration(-5))
    }
}

class RestTimerStateTest {
    @Test
    fun `counts down and finishes`() {
        val t = RestTimerState.start(90, nowMs = 1_000)
        assertEquals(90, t.remainingSeconds(1_000))
        assertEquals(60, t.remainingSeconds(31_000))
        assertEquals(1, t.remainingSeconds(90_500))
        assertFalse(t.isFinished(90_999))
        assertTrue(t.isFinished(91_000))
        assertEquals(0, t.remainingSeconds(200_000))
        assertEquals(0.5f, t.progress(46_000), 1e-6f)
    }

    @Test
    fun `adjust never goes negative`() {
        val t = RestTimerState.start(30, nowMs = 0)
        val longer = t.adjust(15, nowMs = 10_000)
        assertEquals(35, longer.remainingSeconds(10_000))
        assertEquals(45, longer.totalSeconds)
        val shorter = t.adjust(-100, nowMs = 10_000)
        assertTrue(shorter.isFinished(10_000))
        assertEquals(1, shorter.totalSeconds)
    }

    @Test
    fun formatsDecimalsAndThousandsTheGermanWay() {
        assertEquals("2,3", NumberInput.formatDecimals(2.25, 1))
        assertEquals("0,35", NumberInput.formatDecimals(0.35, 2))
        assertEquals("-1,0", NumberInput.formatDecimals(-0.96, 1))
        assertEquals("20", NumberInput.formatDecimals(19.5, 0))
        assertEquals("0,05", NumberInput.formatDecimals(0.05, 2))
        assertEquals("950", NumberInput.formatGrouped(950))
        assertEquals("2.840", NumberInput.formatGrouped(2840))
        assertEquals("-1.234.567", NumberInput.formatGrouped(-1_234_567))
    }
}
