package de.gymtracker.core.calendar

import de.gymtracker.core.time.monday
import de.gymtracker.core.time.plusDays
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.yearMonth

/** Eine Zelle des Monatsrasters. `inMonth = false` für Tage der Nachbarmonate. */
data class GridDay(val date: LocalDate, val inMonth: Boolean)

/** Monatsraster mit Wochenstart Montag, immer volle Wochen (4 bis 6 Zeilen à 7 Tage). */
data class MonthGrid(val month: YearMonth, val weeks: List<List<GridDay>>) {
    companion object {
        fun of(month: YearMonth): MonthGrid {
            val first = month.firstDay
            val start = first.monday()
            val last = month.lastDay
            val end = last.monday().plusDays(6)
            val weeks = generateSequence(start) { it.plusDays(1) }
                .takeWhile { it <= end }
                .map { GridDay(it, it.yearMonth == month) }
                .chunked(7)
                .toList()
            return MonthGrid(month, weeks)
        }

        /** Kalendertag eines Zeitpunkts in der gegebenen Zeitzone (DST-sicher über LocalDate). */
        fun dayOf(instant: Instant, zone: TimeZone): LocalDate = instant.toLocalDateTime(zone).date

        /** Gruppiert Elemente nach lokalem Kalendertag. */
        fun <T> groupByDay(items: List<T>, zone: TimeZone, time: (T) -> Instant): Map<LocalDate, List<T>> =
            items.groupBy { dayOf(time(it), zone) }
    }
}

