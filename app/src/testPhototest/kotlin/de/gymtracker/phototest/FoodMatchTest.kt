package de.gymtracker.phototest

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FoodMatchTest {
    private val lines = File("src/phototest/assets/food_alias.tsv").readLines()
    private val aliases = FoodMatch.loadAliases(lines.asSequence())
    private fun same(a: String, b: String) = assertEquals(assertNotNull(FoodMatch.find(b, aliases), b), FoodMatch.find(a, aliases), a)

    @Test fun parsesBothFormats() {
        val r = FoodMatch.parse("Braten | 200\n- Klöße | 3 | 150 g\n2. Rotkohl (gekocht) | 100-150 g\nunsinn\nReis | viel\nBraten | 200")
        assertEquals(listOf("Braten" to 200, "Klöße" to 150, "Rotkohl" to 125), r.map { it.name to it.grams })
    }
    @Test fun everydayNamesAreFound() = listOf("Sauerbraten", "Rotkohl", "Kartoffelklöße", "Soße", "Spaghetti", "Tomatensoße", "Parmesan", "Hähnchenschnitzel",
        "Nudeln, gekocht", "Fisch, gebraten", "Pizza", "Rührei", "Pommes", "Reis").forEach { assertNotNull(FoodMatch.find(it, aliases), it) }
    @Test fun preparationAndCaseDoNotMatter() { same("Kartoffelklöße, gekocht", "kartoffelklöße"); same("Gurkenscheiben", "gurkenscheiben") }
    @Test fun sauceSpellings() = same("Tomatensauce", "Tomatensoße")
    @Test fun pieceEndings() = same("Kürbisstücke", "Kürbis")
    @Test fun turnedAroundNames() { same("Brot, Vollkorn", "Vollkornbrot"); same("Kartoffeln, frittiert", "Pommes frites"); same("Karotten, geraspelt", "Karotten roh") }
    @Test fun creamySauceIsNotGravy() = assertTrue(FoodMatch.find("Soße, cremige", aliases) != FoodMatch.find("Soße, braun", aliases))
    @Test fun nonsenseIsNotFound() { assertNull(FoodMatch.find("Dunkles Etwas", aliases)); assertNull(FoodMatch.find("", aliases)) }
    @Test fun tableIsWellFormed() {
        assertTrue(lines.filter { it.isNotEmpty() }.all { it.split('\t').size == 4 })
        assertTrue(aliases.values.all { it.foodId >= 100_000_000_000_000L && it.portionG in 1..1500 && it.pieceG in 0..1500 })
        assertTrue(aliases.keys.all { it == FoodMatch.normalize(it) })
    }

    @Test fun `seasoning lines are dropped but foods with similar names stay`() {
        val names = FoodMatch.parse("Salz, zum Würzen | 1 g\nSchwarzer Pfeffer | 1 g\nKräuter, gehackt | 2 g\nSalzkartoffeln | 200 g\nKräuterbutter | 10 g\nOlivenöl | 5 g").map { it.name }
        assertEquals(listOf("Salzkartoffeln", "Kräuterbutter", "Olivenöl"), names)
    }

    @Test fun `rows with a comma instead of a bar are read`() {
        val r = FoodMatch.parse("Sauerbraten, 250 Gramm\nHähnchenbrust, gebraten, ca. 150 g\nSoße: 50-100 g\nHier sind die Lebensmittel, die ich sehe:")
        assertEquals(listOf("Sauerbraten" to 250, "Hähnchenbrust, gebraten" to 150, "Soße" to 75), r.map { it.name to it.grams })
    }

    @Test fun `pizza size in the hint becomes a weight`() {
        assertTrue("etwa 420 Gramm" in PhotoPrompt.build("Pizza, 30 cm"))
        assertTrue("etwa 180 Gramm" in PhotoPrompt.build("kleine Pizza 20cm"))
        assertTrue("wiegt" !in PhotoPrompt.build("Pizza") && "wiegt" !in PhotoPrompt.build("Teller 27 cm"))
        same("Pizza, 30 cm", "Pizza")
    }
}
