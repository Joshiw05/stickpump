package de.gymtracker.core.program

import de.gymtracker.core.i18n.tr
import kotlinx.datetime.DayOfWeek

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
            val d = DayOfWeek.entries[(today.ordinal + ahead) % 7]
            weekdays.indexOf(d).takeIf { it >= 0 }?.let { return Pick(it, false) }
        }
        return Pick(0, false)
    }

    private val NAME_PREFIX = Regex("""^\s*(Mon|Tue|Wed|Thu|Fri|Sat|Sun|Mo|Di|Mi|Do|Fr|Sa|So)\.?\s*[·:\-–]\s*""")

    /** Unabhängig von der App-Sprache: Ein Plan behält die Kürzel, mit denen er angelegt wurde. */
    private val SHORT = listOf("Mo" to "Mon", "Di" to "Tue", "Mi" to "Wed", "Do" to "Thu", "Fr" to "Fri", "Sa" to "Sat", "So" to "Sun")

    private fun fromShort(s: String): DayOfWeek? = DayOfWeek.entries.firstOrNull { SHORT[it.ordinal].let { (de, en) -> s == de || s == en } }

    /** Wochentag, der im Tagesnamen steht ("Di · Brust Workout" → Dienstag), sonst null. */
    fun weekdayInName(name: String): DayOfWeek? = NAME_PREFIX.find(name)?.groupValues?.get(1)?.let(::fromShort)

    /** Tagesname ohne eingebautes Wochentagskürzel ("Di · Brust Workout" → "Brust Workout"). */
    fun cleanName(name: String): String = NAME_PREFIX.replaceFirst(name, "").ifBlank { name }

    /** Tagesnamen nach dem Verschieben von [from] nach [to]: Ein Wochentagskürzel im Namen bleibt an seinem Platz. */
    fun reorderNames(names: List<String>, from: Int, to: Int): List<String> {
        val prefixes = names.map { NAME_PREFIX.find(it)?.value.orEmpty() }
        val moved = names.map(::cleanName).toMutableList().apply { add(to, removeAt(from)) }
        return moved.mapIndexed { i, name -> prefixes[i] + name }
    }

    /**
     * Wochentage der Tage einer Woche: eigene Zuordnung, sonst ein Kürzel im Namen (importierte oder
     * erzeugte Pläne), sonst die Standardverteilung.
     */
    fun assignNamed(names: List<String>, overrides: Map<Int, DayOfWeek>): List<DayOfWeek> {
        val base = defaults(names.size)
        return List(names.size) { overrides[it] ?: weekdayInName(names[it]) ?: base[it] }
    }

    fun shortLabel(d: DayOfWeek): String = SHORT[d.ordinal].let { (de, en) -> tr(de, en) }

    fun longLabel(d: DayOfWeek): String = when (d) {
        DayOfWeek.MONDAY -> tr("Montag", "Monday")
        DayOfWeek.TUESDAY -> tr("Dienstag", "Tuesday")
        DayOfWeek.WEDNESDAY -> tr("Mittwoch", "Wednesday")
        DayOfWeek.THURSDAY -> tr("Donnerstag", "Thursday")
        DayOfWeek.FRIDAY -> tr("Freitag", "Friday")
        DayOfWeek.SATURDAY -> tr("Samstag", "Saturday")
        DayOfWeek.SUNDAY -> tr("Sonntag", "Sunday")
    }
}

