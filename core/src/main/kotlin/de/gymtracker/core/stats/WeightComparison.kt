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

    /** Vollständiger deutscher Satz, grammatisch korrekt: "Das ist, als hättest du 13.960 Gummibärchen-Tüten gestemmt." */
    val sentence: String get() = "Das ist, als hättest du $text."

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
        ComparisonItem("Teebeutel", "Teebeutel", 0.002, "gestemmt"),
        ComparisonItem("Büroklammer", "Büroklammern", 0.001, "gehoben"),
        ComparisonItem("Ei", "Eier", 0.06, "gestemmt"),
        ComparisonItem("Tomate", "Tomaten", 0.12, "gehoben"),
        ComparisonItem("Butterbrot", "Butterbrote", 0.08, "gestemmt"),
        ComparisonItem("Handy", "Handys", 0.19, "gehoben"),
        ComparisonItem("Tafel Schokolade", "Tafeln Schokolade", 0.1, "gestemmt"),
        ComparisonItem("Currywurst", "Currywürste", 0.35, "gehoben"),
        ComparisonItem("Pizza", "Pizzen", 0.5, "gestemmt"),
        ComparisonItem("Laib Brot", "Laibe Brot", 0.75, "gehoben"),
        ComparisonItem("Liter Milch", "Liter Milch", 1.03, "gestemmt"),
        ComparisonItem("Laptop", "Laptops", 2.0, "gehoben"),
        ComparisonItem("Meerschweinchen", "Meerschweinchen", 1.0, "gestemmt"),
        ComparisonItem("Kürbis", "Kürbisse", 3.0, "gewuchtet"),
        ComparisonItem("Bowlingkugel", "Bowlingkugeln", 6.5, "geworfen"),
        ComparisonItem("Staubsauger", "Staubsauger", 6.0, "gehoben"),
        ComparisonItem("Dackel", "Dackel", 9.0, "gestemmt"),
        ComparisonItem("Reisekoffer", "Reisekoffer", 23.0, "gehoben"),
        ComparisonItem("Sack Kartoffeln", "Säcke Kartoffeln", 25.0, "geschleppt"),
        ComparisonItem("Mikrowelle", "Mikrowellen", 15.0, "gehoben"),
        ComparisonItem("Fahrrad", "Fahrräder", 14.0, "gestemmt"),
        ComparisonItem("Schäferhund", "Schäferhunde", 35.0, "gestemmt"),
        ComparisonItem("Kühlschrank", "Kühlschränke", 60.0, "gewuchtet"),
        ComparisonItem("Hirsch", "Hirsche", 150.0, "gestemmt"),
        ComparisonItem("Tresor", "Tresore", 200.0, "gehoben"),
        ComparisonItem("Moped", "Mopeds", 100.0, "gestemmt"),
        ComparisonItem("Löwe", "Löwen", 190.0, "gestemmt"),
        ComparisonItem("Klavier", "Klaviere", 250.0, "gehoben"),
        ComparisonItem("Sumo-Ringer", "Sumo-Ringer", 150.0, "gestemmt"),
        ComparisonItem("Kuh", "Kühe", 650.0, "gestemmt"),
        ComparisonItem("Giraffe", "Giraffen", 1200.0, "gestemmt"),
        ComparisonItem("Kaffeeautomat", "Kaffeeautomaten", 120.0, "gehoben"),
        ComparisonItem("Müllcontainer", "Müllcontainer", 400.0, "geschoben"),
        ComparisonItem("Traktor", "Traktoren", 6000.0, "gestemmt"),
        ComparisonItem("Nashorn", "Nashörner", 2300.0, "bewegt"),
        ComparisonItem("Straßenbahn", "Straßenbahnen", 30000.0, "angeschoben"),
        ComparisonItem("Schwertwal", "Schwertwale", 5000.0, "bewegt"),
        ComparisonItem("Blauwal", "Blauwale", 150000.0, "gestemmt"),
        ComparisonItem("Freiheitsstatue", "Freiheitsstatuen", 204000.0, "gestemmt"),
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
