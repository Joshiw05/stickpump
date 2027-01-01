package de.gymtracker.core.stats

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.i18n.AppLocale
import de.gymtracker.core.i18n.groupedThousands
import kotlin.math.roundToLong
import kotlin.random.Random

/** Ein Vergleichsobjekt mit Gewicht in kg. Der Plural ist als Ganzes angegeben, damit kein Deutsch geraten wird. */
data class ComparisonItem(val singular: String, val plural: String, val weightKg: Double, val verb: String)

/** Ergebnis: z. B. "10.000 Döner gehoben" (count = 10000). */
data class WeightComparison(val count: Long, val item: ComparisonItem, val index: Int) {
    val text: String
        get() {
            val name = if (count == 1L) "1 ${item.singular}" else "${formatCount(count)} ${item.plural}"
            return if (AppLocale.isEnglish) "${item.verb} $name" else "$name ${item.verb}"
        }

    /** Vollständiger deutscher Satz, grammatisch korrekt: "Das ist, als hättest du 13.960 Gummibärchen-Tüten gestemmt." */
    val sentence: String get() = tr("Das ist, als hättest du $text.", "That is as if you had $text.")

    private fun formatCount(n: Long): String = n.toInt().groupedThousands()
}

/** Lustige Vergleiche für das bewegte Gesamtgewicht. Gewichte sind grobe Schätzwerte. */
object WeightComparisons {

    val items: List<ComparisonItem> = listOf(
        ComparisonItem(tr("Döner", "doner kebab"), tr("Döner", "doner kebabs"), 0.45, tr("gehoben", "lifted")),
        ComparisonItem(tr("Brezel", "pretzel"), tr("Brezeln", "pretzels"), 0.1, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Gummibärchen-Tüte", "bag of gummy bears"), tr("Gummibärchen-Tüten", "bags of gummy bears"), 0.2, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Packung Toilettenpapier", "pack of toilet paper"), tr("Packungen Toilettenpapier", "packs of toilet paper"), 1.0, tr("gehoben", "lifted")),
        ComparisonItem(tr("Katze", "cat"), tr("Katzen", "cats"), 4.5, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Kasten Bier", "crate of beer"), tr("Kästen Bier", "crates of beer"), 16.0, tr("gewuchtet", "hoisted")),
        ComparisonItem(tr("Waschmaschine", "washing machine"), tr("Waschmaschinen", "washing machines"), 70.0, tr("gehoben", "lifted")),
        ComparisonItem(tr("Pinguin", "penguin"), tr("Pinguine", "penguins"), 30.0, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Flügel", "grand piano"), tr("Flügel", "grand pianos"), 300.0, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Eisbär", "polar bear"), tr("Eisbären", "polar bears"), 450.0, tr("bewegt", "moved")),
        ComparisonItem(tr("Nilpferd", "hippo"), tr("Nilpferde", "hippos"), 1500.0, tr("bewegt", "moved")),
        ComparisonItem(tr("Kleinwagen", "compact car"), tr("Kleinwagen", "compact cars"), 1100.0, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Elefant", "elephant"), tr("Elefanten", "elephants"), 5000.0, tr("bewegt", "moved")),
        ComparisonItem(tr("Blauwal-Herz", "blue whale heart"), tr("Blauwal-Herzen", "blue whale hearts"), 180.0, tr("gehoben", "lifted")),
        ComparisonItem(tr("Linienbus", "city bus"), tr("Linienbusse", "city buses"), 12000.0, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Tyrannosaurus", "Tyrannosaurus"), tr("Tyrannosaurier", "Tyrannosaurs"), 8000.0, tr("bewegt", "moved")),
        ComparisonItem(tr("Lokomotive", "locomotive"), tr("Lokomotiven", "locomotives"), 80000.0, tr("angeschoben", "pushed")),
        ComparisonItem(tr("Jumbojet", "jumbo jet"), tr("Jumbojets", "jumbo jets"), 180000.0, tr("bewegt", "moved")),
        ComparisonItem(tr("Teebeutel", "tea bag"), tr("Teebeutel", "tea bags"), 0.002, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Büroklammer", "paper clip"), tr("Büroklammern", "paper clips"), 0.001, tr("gehoben", "lifted")),
        ComparisonItem(tr("Ei", "egg"), tr("Eier", "eggs"), 0.06, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Tomate", "tomato"), tr("Tomaten", "tomatoes"), 0.12, tr("gehoben", "lifted")),
        ComparisonItem(tr("Butterbrot", "sandwich"), tr("Butterbrote", "sandwiches"), 0.08, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Handy", "phone"), tr("Handys", "phones"), 0.19, tr("gehoben", "lifted")),
        ComparisonItem(tr("Tafel Schokolade", "bar of chocolate"), tr("Tafeln Schokolade", "bars of chocolate"), 0.1, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Currywurst", "currywurst"), tr("Currywürste", "currywursts"), 0.35, tr("gehoben", "lifted")),
        ComparisonItem(tr("Pizza", "pizza"), tr("Pizzen", "pizzas"), 0.5, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Laib Brot", "loaf of bread"), tr("Laibe Brot", "loaves of bread"), 0.75, tr("gehoben", "lifted")),
        ComparisonItem(tr("Liter Milch", "liter of milk"), tr("Liter Milch", "liters of milk"), 1.03, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Laptop", "laptop"), tr("Laptops", "laptops"), 2.0, tr("gehoben", "lifted")),
        ComparisonItem(tr("Meerschweinchen", "guinea pig"), tr("Meerschweinchen", "guinea pigs"), 1.0, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Kürbis", "pumpkin"), tr("Kürbisse", "pumpkins"), 3.0, tr("gewuchtet", "hoisted")),
        ComparisonItem(tr("Bowlingkugel", "bowling ball"), tr("Bowlingkugeln", "bowling balls"), 6.5, tr("geworfen", "thrown")),
        ComparisonItem(tr("Staubsauger", "vacuum cleaner"), tr("Staubsauger", "vacuum cleaners"), 6.0, tr("gehoben", "lifted")),
        ComparisonItem(tr("Dackel", "dachshund"), tr("Dackel", "dachshunds"), 9.0, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Reisekoffer", "suitcase"), tr("Reisekoffer", "suitcases"), 23.0, tr("gehoben", "lifted")),
        ComparisonItem(tr("Sack Kartoffeln", "sack of potatoes"), tr("Säcke Kartoffeln", "sacks of potatoes"), 25.0, tr("geschleppt", "hauled")),
        ComparisonItem(tr("Mikrowelle", "microwave"), tr("Mikrowellen", "microwaves"), 15.0, tr("gehoben", "lifted")),
        ComparisonItem(tr("Fahrrad", "bicycle"), tr("Fahrräder", "bicycles"), 14.0, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Schäferhund", "German shepherd"), tr("Schäferhunde", "German shepherds"), 35.0, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Kühlschrank", "fridge"), tr("Kühlschränke", "fridges"), 60.0, tr("gewuchtet", "hoisted")),
        ComparisonItem(tr("Hirsch", "deer"), tr("Hirsche", "deer"), 150.0, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Tresor", "safe"), tr("Tresore", "safes"), 200.0, tr("gehoben", "lifted")),
        ComparisonItem(tr("Moped", "moped"), tr("Mopeds", "mopeds"), 100.0, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Löwe", "lion"), tr("Löwen", "lions"), 190.0, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Klavier", "piano"), tr("Klaviere", "pianos"), 250.0, tr("gehoben", "lifted")),
        ComparisonItem(tr("Sumo-Ringer", "sumo wrestler"), tr("Sumo-Ringer", "sumo wrestlers"), 150.0, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Kuh", "cow"), tr("Kühe", "cows"), 650.0, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Giraffe", "giraffe"), tr("Giraffen", "giraffes"), 1200.0, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Kaffeeautomat", "coffee machine"), tr("Kaffeeautomaten", "coffee machines"), 120.0, tr("gehoben", "lifted")),
        ComparisonItem(tr("Müllcontainer", "dumpster"), tr("Müllcontainer", "dumpsters"), 400.0, tr("geschoben", "shoved")),
        ComparisonItem(tr("Traktor", "tractor"), tr("Traktoren", "tractors"), 6000.0, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Nashorn", "rhino"), tr("Nashörner", "rhinos"), 2300.0, tr("bewegt", "moved")),
        ComparisonItem(tr("Straßenbahn", "tram"), tr("Straßenbahnen", "trams"), 30000.0, tr("angeschoben", "pushed")),
        ComparisonItem(tr("Schwertwal", "orca"), tr("Schwertwale", "orcas"), 5000.0, tr("bewegt", "moved")),
        ComparisonItem(tr("Blauwal", "blue whale"), tr("Blauwale", "blue whales"), 150000.0, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Freiheitsstatue", "Statue of Liberty"), tr("Freiheitsstatuen", "Statues of Liberty"), 204000.0, tr("gestemmt", "pressed")),
        ComparisonItem(tr("Eiffelturm", "Eiffel Tower"), tr("Eiffeltürme", "Eiffel Towers"), 10_100_000.0, tr("gestemmt", "pressed")),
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
