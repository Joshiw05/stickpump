package de.gymtracker.core.calendar

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Eine Zelle des Monatsrasters. `inMonth = false` für Tage der Nachbarmonate. */
data class GridDay(val date: LocalDate, val inMonth: Boolean)

/** Monatsraster mit Wochenstart Montag, immer volle Wochen (4 bis 6 Zeilen à 7 Tage). */
data class MonthGrid(val month: YearMonth, val weeks: List<List<GridDay>>) {
    companion object {
        fun of(month: YearMonth): MonthGrid {
            val first = month.atDay(1)
            val start = first.minusDays((first.dayOfWeek.value - DayOfWeek.MONDAY.value).toLong())
            val last = month.atEndOfMonth()
            val end = last.plusDays((DayOfWeek.SUNDAY.value - last.dayOfWeek.value).toLong())
            val weeks = generateSequence(start) { it.plusDays(1) }
                .takeWhile { !it.isAfter(end) }
                .map { GridDay(it, YearMonth.from(it) == month) }
                .chunked(7)
                .toList()
            return MonthGrid(month, weeks)
        }

        /** Kalendertag eines Zeitpunkts in der gegebenen Zeitzone (DST-sicher über LocalDate). */
        fun dayOf(instant: Instant, zone: ZoneId): LocalDate = instant.atZone(zone).toLocalDate()

        /** Gruppiert Elemente nach lokalem Kalendertag. */
        fun <T> groupByDay(items: List<T>, zone: ZoneId, time: (T) -> Instant): Map<LocalDate, List<T>> =
            items.groupBy { dayOf(time(it), zone) }
    }
}
