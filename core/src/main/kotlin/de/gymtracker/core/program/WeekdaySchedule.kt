package de.gymtracker.core.program

import java.time.DayOfWeek

/**
 * Ordnet die Trainingstage einer Planwoche Wochentagen zu und wählt danach das Training für heute.
 * Ohne eigene Zuordnung gilt eine gleichmäßige Standardverteilung (z. B. 3 Tage: Mo, Mi, Fr).
 */
object WeekdaySchedule {

    fun defaults(dayCount: Int): List<DayOfWeek> = when (dayCount) {
        0 -> emptyList()
        1 -> listOf(DayOfWeek.MONDAY)
        2 -> listOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY)
        3 -> listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        4 -> listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        5 -> listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        6 -> DayOfWeek.entries.take(6)
        else -> List(dayCount) { DayOfWeek.entries[it % 7] }
    }

    /** Wochentag je Tag-Position: eigene Zuordnung, sonst Standard. */
    fun assign(dayCount: Int, overrides: Map<Int, DayOfWeek>): List<DayOfWeek> {
        val base = defaults(dayCount)
        return List(dayCount) { overrides[it] ?: base[it] }
    }

    /** Ergebnis: der Tag (Position in der Woche) und ob er für heute geplant ist. */
    data class Pick(val index: Int, val today: Boolean)

    /**
     * Heute geplanter Tag; sonst der nächste geplante Tag danach (über das Wochenende hinweg).
     * Mehrere Tage am selben Wochentag: der erste.
     */
    fun pick(weekdays: List<DayOfWeek>, today: DayOfWeek): Pick? {
        if (weekdays.isEmpty()) return null
        weekdays.indexOf(today).takeIf { it >= 0 }?.let { return Pick(it, true) }
        for (ahead in 1..6) {
            val d = today.plus(ahead.toLong())
            weekdays.indexOf(d).takeIf { it >= 0 }?.let { return Pick(it, false) }
        }
        return Pick(0, false)
    }

    fun shortLabel(d: DayOfWeek): String = when (d) {
        DayOfWeek.MONDAY -> "Mo"
        DayOfWeek.TUESDAY -> "Di"
        DayOfWeek.WEDNESDAY -> "Mi"
        DayOfWeek.THURSDAY -> "Do"
        DayOfWeek.FRIDAY -> "Fr"
        DayOfWeek.SATURDAY -> "Sa"
        DayOfWeek.SUNDAY -> "So"
    }

    fun longLabel(d: DayOfWeek): String = when (d) {
        DayOfWeek.MONDAY -> "Montag"
        DayOfWeek.TUESDAY -> "Dienstag"
        DayOfWeek.WEDNESDAY -> "Mittwoch"
        DayOfWeek.THURSDAY -> "Donnerstag"
        DayOfWeek.FRIDAY -> "Freitag"
        DayOfWeek.SATURDAY -> "Samstag"
        DayOfWeek.SUNDAY -> "Sonntag"
    }
}
