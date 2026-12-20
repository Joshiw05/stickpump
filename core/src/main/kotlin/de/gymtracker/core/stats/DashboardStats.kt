package de.gymtracker.core.stats

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Reine Kennzahlen fürs Dashboard (Mini-Diagramme und Gewohnheiten). */
object DashboardStats {

    /** Arbeitssätze der letzten [count] Trainings, ältestes zuerst. [newestFirst] ist nach Datum absteigend sortiert. */
    fun lastWorkoutSets(newestFirst: List<Int>, count: Int = 7): List<Int> =
        newestFirst.take(count).reversed()

    /** Trainierte Kalendertage in lokaler Zeit. */
    fun trainedDates(starts: List<Instant>, zone: ZoneId): Set<LocalDate> =
        starts.map { it.atZone(zone).toLocalDate() }.toSet()

    /** Letzte [days] Tage bis einschließlich [today], ältester Tag zuerst; true = Training an dem Tag. */
    fun habitDays(trained: Set<LocalDate>, today: LocalDate, days: Int = 30): List<Boolean> =
        (days - 1 downTo 0).map { today.minusDays(it.toLong()) in trained }

    /**
     * Wochenraster Montag bis Sonntag für die letzten [weeks] Wochen (älteste Woche zuerst, je 7 Einträge).
     * true = trainiert, false = nicht trainiert, null = Tag liegt in der Zukunft.
     */
    fun weekGrid(trained: Set<LocalDate>, today: LocalDate, weeks: Int = 5): List<Boolean?> {
        val firstMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks((weeks - 1).toLong())
        return (0 until weeks * 7).map { i ->
            val d = firstMonday.plusDays(i.toLong())
            if (d.isAfter(today)) null else d in trained
        }
    }

    /** Anzahl Trainingstage in der laufenden Woche (Montag bis Sonntag). */
    fun daysThisWeek(trained: Set<LocalDate>, today: LocalDate): Int {
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val sunday = monday.plusDays(6)
        return trained.count { it in monday..sunday }
    }

    /** Kalenderwoche nach ISO 8601 (Woche beginnt Montag) mit dem Jahr, zu dem die Woche gehört. */
    data class CalendarWeek(val year: Int, val week: Int) : Comparable<CalendarWeek> {
        override fun compareTo(other: CalendarWeek): Int = compareValuesBy(this, other, { it.year }, { it.week })
        val label: String get() = "KW $week · $year"
    }

    fun calendarWeek(date: LocalDate): CalendarWeek =
        CalendarWeek(date.get(java.time.temporal.IsoFields.WEEK_BASED_YEAR), date.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR))

    /** Gliedert Einträge nach Kalenderwoche, neueste Woche zuerst; die Reihenfolge innerhalb einer Woche bleibt. */
    fun <T> byCalendarWeek(items: List<T>, date: (T) -> LocalDate): List<Pair<CalendarWeek, List<T>>> =
        items.groupBy { calendarWeek(date(it)) }.toList().sortedByDescending { it.first }
}
