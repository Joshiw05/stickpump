package de.gymtracker.core.program

import kotlinx.datetime.LocalDate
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
            WeekdaySchedule.assignNamed(names, emptyMap()).map { it.single() },
        )
        assertEquals("Brust Workout", WeekdaySchedule.cleanName(names[0]))
        assertEquals("Push", WeekdaySchedule.cleanName("Push"))
        // eigene Zuordnung schlägt den Namen
        assertEquals(setOf(MONDAY, THURSDAY), WeekdaySchedule.assignNamed(names, mapOf(0 to setOf(MONDAY, THURSDAY)))[0])
        assertEquals(listOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), WeekdaySchedule.assignNamed(listOf("Push", "Pull"), emptyMap()).map { it.single() })
    }

    @Test fun weekdayInNameWorksInBothLanguages() {
        assertEquals(listOf(TUESDAY, FRIDAY), WeekdaySchedule.assignNamed(listOf("Tue · Chest", "Fri · Back"), emptyMap()).map { it.single() })
        assertEquals("Chest", WeekdaySchedule.cleanName("Tue · Chest"))
        AppLocale.language = AppLanguage.EN
        try {
            assertEquals(listOf(TUESDAY, SUNDAY), WeekdaySchedule.assignNamed(listOf("Di · Brust", "So · Beine"), emptyMap()).map { it.single() })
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

    // 2026-03-02 ist ein Montag. Brust Di und Fr, Rücken Mi und Sa, Beine So.
    private val twice = listOf(setOf(TUESDAY, FRIDAY), setOf(WEDNESDAY, SATURDAY), setOf(SUNDAY))
    private fun march(day: Int) = LocalDate(2026, 3, day)
    private fun slot(index: Int, day: Int) = WeekdaySchedule.Slot(index, march(day))

    @Test fun daysOnSeveralWeekdaysComeBackInTheSameWeek() {
        assertEquals(slot(0, 3), WeekdaySchedule.nextSlot(twice, march(2), null))
        assertEquals(slot(1, 4), WeekdaySchedule.nextSlot(twice, march(3), slot(0, 3)), "heute erledigt")
        assertEquals(slot(0, 6), WeekdaySchedule.nextSlot(twice, march(6), slot(1, 4)))
        assertEquals(slot(0, 6), WeekdaySchedule.nextSlot(twice, march(6), slot(0, 3)), "Mittwoch ausgelassen: Freitag trotzdem Brust")
        assertEquals(slot(0, 10), WeekdaySchedule.nextSlot(twice, march(8), slot(2, 8)))
        assertEquals(null, WeekdaySchedule.nextSlot(emptyList(), march(2), null))
    }

    @Test fun earlyWorkoutCoversTheSlotLateOneDoesNot() {
        assertEquals(slot(1, 7), WeekdaySchedule.nextSlot(twice, march(6), slot(0, 5)), "Freitag am Donnerstag vorgezogen")
        assertEquals(slot(0, 6), WeekdaySchedule.nextSlot(twice, march(6), slot(0, 4)), "Dienstag am Mittwoch nachgeholt")
        assertEquals(slot(0, 16), WeekdaySchedule.nextSlot(listOf(setOf(MONDAY)), march(8), slot(0, 8)))
    }

    @Test fun labelNamesOneDayInFullAndSeveralShort() {
        assertEquals("Dienstag", WeekdaySchedule.label(setOf(TUESDAY)))
        assertEquals("Di, Fr", WeekdaySchedule.label(setOf(FRIDAY, TUESDAY)))
    }
}
