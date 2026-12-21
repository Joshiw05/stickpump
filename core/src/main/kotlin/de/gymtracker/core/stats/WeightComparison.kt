package de.gymtracker.core.stats

import kotlin.math.roundToLong
import kotlin.random.Random

/** Ein Vergleichsobjekt mit Gewicht in kg. Der Plural ist als Ganzes angegeben, damit kein Deutsch geraten wird. */
data class ComparisonItem(val singular: String, val plural: String, val weightKg: Double, val verb: String)

/** Ergebnis: z. B. "10.000 Döner gehoben" (count = 10000). */
data class WeightComparison(val count: Long, val item: ComparisonItem, val index: Int) {
    val text: String
        get() {
            val name = if (count == 1L) "1 ${item.singular}" else "${formatCount(count)} ${item.plural}"
            return "$name ${item.verb}"
        }

    private fun formatCount(n: Long): String = n.toString().reversed().chunked(3).joinToString(".").reversed()
}

/** Lustige Vergleiche für das bewegte Gesamtgewicht. Gewichte sind grobe Schätzwerte. */
object WeightComparisons {

    val items: List<ComparisonItem> = listOf(
        ComparisonItem("Döner", "Döner", 0.45, "gehoben"),
        ComparisonItem("Brezel", "Brezeln", 0.1, "gestemmt"),
        ComparisonItem("Gummibärchen-Tüte", "Gummibärchen-Tüten", 0.2, "gestemmt"),
        ComparisonItem("Packung Toilettenpapier", "Packungen Toilettenpapier", 1.0, "gehoben"),
        ComparisonItem("Katze", "Katzen", 4.5, "gestemmt"),
        ComparisonItem("Kasten Bier", "Kästen Bier", 16.0, "gewuchtet"),
        ComparisonItem("Waschmaschine", "Waschmaschinen", 70.0, "gehoben"),
        ComparisonItem("Pinguin", "Pinguine", 30.0, "gestemmt"),
        ComparisonItem("Flügel", "Flügel", 300.0, "gestemmt"),
        ComparisonItem("Eisbär", "Eisbären", 450.0, "bewegt"),
        ComparisonItem("Nilpferd", "Nilpferde", 1500.0, "bewegt"),
        ComparisonItem("Kleinwagen", "Kleinwagen", 1100.0, "gestemmt"),
        ComparisonItem("Elefant", "Elefanten", 5000.0, "bewegt"),
        ComparisonItem("Blauwal-Herz", "Blauwal-Herzen", 180.0, "gehoben"),
        ComparisonItem("Linienbus", "Linienbusse", 12000.0, "gestemmt"),
        ComparisonItem("Tyrannosaurus", "Tyrannosaurier", 8000.0, "bewegt"),
        ComparisonItem("Lokomotive", "Lokomotiven", 80000.0, "angeschoben"),
        ComparisonItem("Jumbojet", "Jumbojets", 180000.0, "bewegt"),
        ComparisonItem("Eiffelturm", "Eiffeltürme", 10_100_000.0, "gestemmt"),
    )

    private const val MIN_COUNT = 2L
    private const val MAX_COUNT = 50_000L

    /**
     * Wählt zufällig ein Objekt, bei dem die Anzahl zwischen [MIN_COUNT] und [MAX_COUNT] liegt,
     * und nie [avoidIndex] (das zuletzt gezeigte), solange es Alternativen gibt.
     * Bei sehr kleinem Gewicht (unter dem leichtesten Objekt) wird das leichteste mit Anzahl 1 genommen.
     */
    fun pick(tonnageKg: Double, random: Random, avoidIndex: Int? = null): WeightComparison? {
        if (tonnageKg <= 0.0) return null
        val fitting = items.indices.filter { i ->
            val n = (tonnageKg / items[i].weightKg).roundToLong()
            n in MIN_COUNT..MAX_COUNT
        }
        val pool = (fitting.filter { it != avoidIndex }.ifEmpty { fitting }).ifEmpty {
            // Nichts passt: nächstliegendes Objekt nach Verhältnis nehmen.
            listOf(items.indices.minBy { i -> kotlin.math.abs(kotlin.math.ln(tonnageKg / items[i].weightKg / 100.0)) })
        }
        val index = pool[random.nextInt(pool.size)]
        val count = (tonnageKg / items[index].weightKg).roundToLong().coerceAtLeast(1L)
        return WeightComparison(count, items[index], index)
    }
}
