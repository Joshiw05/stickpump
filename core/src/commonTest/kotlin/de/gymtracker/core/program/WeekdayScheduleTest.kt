package de.gymtracker.core.program

import de.gymtracker.core.program.WeekdaySchedule
import kotlin.test.Test
import de.gymtracker.core.i18n.AppLanguage
import de.gymtracker.core.i18n.AppLocale
import kotlin.test.assertEquals
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.DayOfWeek.FRIDAY
import kotlinx.datetime.DayOfWeek.MONDAY
import kotlinx.datetime.DayOfWeek.SATURDAY
import kotlinx.datetime.DayOfWeek.SUNDAY
import kotlinx.datetime.DayOfWeek.THURSDAY
import kotlinx.datetime.DayOfWeek.TUESDAY
import kotlinx.datetime.DayOfWeek.WEDNESDAY

class WeekdayScheduleTest {
    @Test
    fun movingADayKeepsWeekdaysInTheirSlots() {
        assertEquals(listOf("Mo · Beine", "Mi · Brust", "Fr · Rücken"), WeekdaySchedule.reorderNames(listOf("Mo · Brust", "Mi · Rücken", "Fr · Beine"), 2, 0))
        assertEquals(listOf("Rücken", "Beine", "Brust"), WeekdaySchedule.reorderNames(listOf("Brust", "Rücken", "Beine"), 0, 2))
    }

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

    @Test fun weekdayInNameWorksInBothLanguages() {
        assertEquals(listOf(TUESDAY, FRIDAY), WeekdaySchedule.assignNamed(listOf("Tue · Chest", "Fri · Back"), emptyMap()))
        assertEquals("Chest", WeekdaySchedule.cleanName("Tue · Chest"))
        AppLocale.language = AppLanguage.EN
        try {
            assertEquals(listOf(TUESDAY, SUNDAY), WeekdaySchedule.assignNamed(listOf("Di · Brust", "So · Beine"), emptyMap()))
        } finally {
            AppLocale.language = AppLanguage.DE
        }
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
