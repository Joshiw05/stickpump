package de.gymtracker.core.health

import kotlin.math.roundToLong
import kotlinx.datetime.LocalDate

/** Was der iPhone-Kurzbefehl liefert, nach Tagen (Epoch-Tag). Gewicht in kg. */
data class ShortcutData(
    val steps: Map<Long, Long>,
    val weights: Map<Long, Double>,
    val bodyFat: Map<Long, Double> = emptyMap(),
    val leanMass: Map<Long, Double> = emptyMap(),
) {
    /** Schritte der letzten [days] Tage bis [today], ältester zuerst; leer, wenn der Kurzbefehl keine geliefert hat. */
    fun dailySteps(today: Long, days: Int): List<Long> =
        if (steps.isEmpty()) emptyList() else List(days) { steps[today - days + 1 + it] ?: 0L }
}

/**
 * Liest den Text, den der Kurzbefehl in die Zwischenablage legt: eine Zeile "#Schritte", "#Gewicht", "#Körperfett" oder "#Magermasse", darunter erst alle
 * Daten, dann alle Werte in derselben Reihenfolge. So kommt der Kurzbefehl ohne Schleife aus.
 */
object ShortcutImport {
    private const val KG_PER_LB = 0.45359237
    private val ISO = Regex("""^(\d{4})-(\d{2})-(\d{2})(?!\d).*""")
    private val GERMAN = Regex("""^(\d{1,2})\.(\d{1,2})\.(\d{4})(?!\d).*""")
    private val NUMBER = Regex("""^(\d[\d.,' \u00a0\u202f]*?)\s*(count|steps|Schritte|kg|lb|lbs|%)?$""")
    private val GROUPED = Regex("""^\d{1,3}([.,' \u00a0\u202f]\d{3})+$""")

    private class Block {
        val days = mutableListOf<Long>()
        val values = mutableListOf<Pair<String, String>>()
        fun pairs() = if (days.size == values.size) days.zip(values) else emptyList()
    }

    fun parse(text: String): ShortcutData? {
        val steps = Block()
        val weights = Block()
        val fat = Block()
        val lean = Block()
        var block: Block? = null
        for (line in text.lineSequence().map { it.trim() }) {
            when (line.lowercase()) {
                "#schritte", "#steps" -> block = steps
                "#gewicht", "#weight" -> block = weights
                "#körperfett", "#bodyfat" -> block = fat
                "#magermasse", "#leanmass" -> block = lean
                else -> {
                    val current = block ?: continue
                    val day = day(line)
                    if (day != null) current.days += day
                    else NUMBER.matchEntire(line)?.let { current.values += it.groupValues[1] to it.groupValues[2] }
                }
            }
        }
        val daily = steps.pairs().mapNotNull { (day, v) -> count(v.first)?.let { day to it } }
            .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
        val data = ShortcutData(
            daily,
            weights.byDay(BodyMetrics.WEIGHT_RANGE_KG, ::kilos),
            // Health speichert Anteile, je nach Kurzbefehl kommt 0,17 oder 17 an.
            fat.byDay(BodyMetrics.BODY_FAT_RANGE) { n, _ -> if (n <= 1) n * 100 else n },
            lean.byDay(BodyMetrics.LEAN_MASS_RANGE_KG, ::kilos),
        )
        return data.takeIf { daily.isNotEmpty() || it.weights.isNotEmpty() || it.bodyFat.isNotEmpty() || it.leanMass.isNotEmpty() }
    }

    private fun kilos(number: Double, unit: String) = if (unit.startsWith("lb")) number * KG_PER_LB else number

    /** Erster gültiger Wert je Tag. */
    private fun Block.byDay(range: ClosedFloatingPointRange<Double>, convert: (Double, String) -> Double): Map<Long, Double> = buildMap {
        for ((day, v) in pairs()) {
            val value = convert(decimal(v.first) ?: continue, v.second)
            if (value in range && day !in this) put(day, value)
        }
    }

    private fun day(line: String): Long? {
        val (year, month, date) = ISO.matchEntire(line)?.destructured?.let { (y, m, d) -> Triple(y, m, d) }
            ?: GERMAN.matchEntire(line)?.destructured?.let { (d, m, y) -> Triple(y, m, d) }
            ?: return null
        return runCatching { LocalDate(year.toInt(), month.toInt(), date.toInt()).toEpochDays().toLong() }.getOrNull()
    }

    private fun decimal(s: String): Double? = s.filterNot { it.isWhitespace() || it == '\'' || it == '\u00a0' || it == '\u202f' }.replace(',', '.').toDoubleOrNull()

    /** Schritte: "8.432" ist achttausend, "250,6" eine Kommazahl. */
    private fun count(s: String): Long? =
        if (GROUPED.matches(s)) s.filter { it.isDigit() }.toLongOrNull() else decimal(s)?.roundToLong()
}
