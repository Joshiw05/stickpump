package de.gymtracker.core.program

import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import kotlin.test.Test
import kotlin.test.assertEquals

class WeekdayScheduleTest {
    @Test
    fun weekdayInNameIsUsedAndStrippedFromDisplay() {
        val names = listOf("Di · Brust Workout", "Mi · Rücken Workout", "Fr · Brust Workout", "Sa · Rücken Workout", "So · Beine Workout")
        assertEquals(
            listOf(DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
            WeekdaySchedule.assignNamed(names, emptyMap()),
        )
        assertEquals("Brust Workout", WeekdaySchedule.cleanName(names[0]))
        assertEquals("Push", WeekdaySchedule.cleanName("Push"))
        // eigene Zuordnung schlägt den Namen
        assertEquals(DayOfWeek.MONDAY, WeekdaySchedule.assignNamed(names, mapOf(0 to DayOfWeek.MONDAY))[0])
        assertEquals(listOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), WeekdaySchedule.assignNamed(listOf("Push", "Pull"), emptyMap()))
    }

    @Test fun defaultsSpreadDays() {
        assertEquals(listOf(MONDAY, WEDNESDAY, FRIDAY), WeekdaySchedule.defaults(3))
        assertEquals(5, WeekdaySchedule.defaults(5).size)
        assertEquals(listOf(MONDAY, THURSDAY), WeekdaySchedule.defaults(2))
    }

    @Test fun overridesWin() {
        assertEquals(listOf(TUESDAY, WEDNESDAY, SATURDAY), WeekdaySchedule.assign(3, mapOf(0 to TUESDAY, 2 to SATURDAY)))
    }

    @Test fun picksTodayOrNextScheduledDay() {
        val days = listOf(MONDAY, WEDNESDAY, FRIDAY)
        assertEquals(WeekdaySchedule.Pick(1, true), WeekdaySchedule.pick(days, WEDNESDAY))
        assertEquals(WeekdaySchedule.Pick(2, false), WeekdaySchedule.pick(days, THURSDAY))
        assertEquals(WeekdaySchedule.Pick(0, false), WeekdaySchedule.pick(days, SUNDAY))
        assertEquals(null, WeekdaySchedule.pick(emptyList(), SUNDAY))
    }
}
