package de.gymtracker.core.stats

import kotlin.test.assertEquals
import de.gymtracker.core.time.minusDays
import kotlin.test.Test
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

class DashboardStatsTest {
    private val berlin = TimeZone.of("Europe/Berlin")

    @Test fun weekGridStartsOnMondayAndMarksFuture() {
        val today = LocalDate(2026, 12, 20) // Sonntag
        val grid = DashboardStats.weekGrid(setOf(today, LocalDate(2026, 12, 14)), today, weeks = 2)
        assertEquals(14, grid.size)
        assertEquals(true, grid[7]) // Mo 14.12.
        assertEquals(true, grid[13]) // So 20.12.
        val wed = DashboardStats.weekGrid(emptySet(), LocalDate(2026, 12, 16), weeks = 1)
        assertEquals(listOf(false, false, false, null, null, null, null), wed)
    }

    @Test fun lastWorkoutSetsAreOldestFirstAndLimited() {
        val newestFirst = listOf(9, 8, 7, 6, 5, 4, 3, 2, 1)
        assertEquals(listOf(3, 4, 5, 6, 7, 8, 9), DashboardStats.lastWorkoutSets(newestFirst))
        assertEquals(listOf(2, 1), DashboardStats.lastWorkoutSets(listOf(1, 2)))
        assertEquals(emptyList(), DashboardStats.lastWorkoutSets(emptyList()))
    }

    @Test fun trainedDatesUseLocalTime() {
        // 23:30 UTC am 18.12. ist in Berlin schon der 19.12.
        val dates = DashboardStats.trainedDates(listOf(Instant.parse("2026-12-18T23:30:00Z")), berlin)
        assertEquals(setOf(LocalDate(2026, 12, 19)), dates)
    }

    @Test fun habitDaysCoverThirtyDaysEndingToday() {
        val today = LocalDate(2026, 12, 19)
        val days = DashboardStats.habitDays(setOf(today, today.minusDays(29), today.minusDays(30)), today)
        assertEquals(30, days.size)
        assertEquals(true, days.last())
        assertEquals(true, days.first())
        assertEquals(2, days.count { it })
    }

    @Test fun daysThisWeekStartsOnMonday() {
        val saturday = LocalDate(2026, 12, 19) // Samstag
        val trained = setOf(
            LocalDate(2026, 12, 14), // Montag
            LocalDate(2026, 12, 18),
            LocalDate(2026, 12, 13), // Sonntag der Vorwoche
        )
        assertEquals(2, DashboardStats.daysThisWeek(trained, saturday))
        assertEquals(2, DashboardStats.daysThisWeek(trained, LocalDate(2026, 12, 14))) // Montag selbst
        assertEquals(1, DashboardStats.daysThisWeek(trained, LocalDate(2026, 12, 13))) // Sonntag: Woche davor
    }

    @kotlin.test.Test
    fun groupsByIsoCalendarWeekNewestFirst() {
        val d = listOf("2026-12-18", "2026-12-14", "2026-12-12", "2021-01-03").map(LocalDate::parse)
        val g = DashboardStats.byCalendarWeek(d) { it }
        assertEquals(listOf("KW 51 · 2026", "KW 50 · 2026", "KW 53 · 2020"), g.map { it.first.label })
        assertEquals(2, g.first().second.size)
    }
}
