package de.gymtracker.core.stats

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.time.isoWeek
import de.gymtracker.core.time.minusDays
import de.gymtracker.core.time.monday
import de.gymtracker.core.time.plusDays
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Reine Kennzahlen fürs Dashboard (Mini-Diagramme und Gewohnheiten). */
object DashboardStats {

    /** Arbeitssätze der letzten [count] Trainings, ältestes zuerst. [newestFirst] ist nach Datum absteigend sortiert. */
    fun lastWorkoutSets(newestFirst: List<Int>, count: Int = 7): List<Int> =
        newestFirst.take(count).reversed()

    /** Trainierte Kalendertage in lokaler Zeit. */
    fun trainedDates(starts: List<Instant>, zone: TimeZone): Set<LocalDate> =
        starts.map { it.toLocalDateTime(zone).date }.toSet()

    /** Letzte [days] Tage bis einschließlich [today], ältester Tag zuerst; true = Training an dem Tag. */
    fun habitDays(trained: Set<LocalDate>, today: LocalDate, days: Int = 30): List<Boolean> =
        (days - 1 downTo 0).map { today.minusDays(it) in trained }

    /**
     * Wochenraster Montag bis Sonntag für die letzten [weeks] Wochen (älteste Woche zuerst, je 7 Einträge).
     * true = trainiert, false = nicht trainiert, null = Tag liegt in der Zukunft.
     */
    fun weekGrid(trained: Set<LocalDate>, today: LocalDate, weeks: Int = 5): List<Boolean?> {
        val firstMonday = today.monday().minusDays(7 * (weeks - 1))
        return (0 until weeks * 7).map { i ->
            val d = firstMonday.plusDays(i)
            if (d > today) null else d in trained
        }
    }

    /** Anzahl Trainingstage in der laufenden Woche (Montag bis Sonntag). */
    fun daysThisWeek(trained: Set<LocalDate>, today: LocalDate): Int {
        val monday = today.monday()
        val sunday = monday.plusDays(6)
        return trained.count { it in monday..sunday }
    }

    /** Kalenderwoche nach ISO 8601 (Woche beginnt Montag) mit dem Jahr, zu dem die Woche gehört. */
    data class CalendarWeek(val year: Int, val week: Int) : Comparable<CalendarWeek> {
        override fun compareTo(other: CalendarWeek): Int = compareValuesBy(this, other, { it.year }, { it.week })
        val label: String get() = tr("KW $week · $year", "Wk $week · $year")
    }

    fun calendarWeek(date: LocalDate): CalendarWeek =
        date.isoWeek().let { (year, week) -> CalendarWeek(year, week) }

    /** Gliedert Einträge nach Kalenderwoche, neueste Woche zuerst; die Reihenfolge innerhalb einer Woche bleibt. */
    fun <T> byCalendarWeek(items: List<T>, date: (T) -> LocalDate): List<Pair<CalendarWeek, List<T>>> =
        items.groupBy { calendarWeek(date(it)) }.toList().sortedByDescending { it.first }
}

