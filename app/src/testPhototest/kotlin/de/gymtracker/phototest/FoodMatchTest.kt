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
    private fun same(a: String, b: String) = assertEquals(assertNotNull(FoodMatch.find(b, aliases), b).target, FoodMatch.find(a, aliases)?.target, a)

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
    @Test fun creamySauceIsNotGravy() = assertTrue(FoodMatch.find("Soße, cremige", aliases)?.target != FoodMatch.find("Soße, braun", aliases)?.target)
    @Test fun nonsenseIsNotFound() { assertNull(FoodMatch.find("Dunkles Etwas", aliases)); assertNull(FoodMatch.find("", aliases)) }
    @Test fun tableIsWellFormed() {
        assertTrue(lines.filter { it.isNotEmpty() }.all { it.split('\t').size == 4 })
        assertTrue(aliases.values.all { it.foodId > 0 && it.portionG in 1..1500 && it.pieceG in 0..1500 })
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

    /** Alle Schreibweisen landen beim Gericht, nie beim Belag. */
    @Test fun `the dish wins over its topping in every spelling`() {
        listOf("Sucuk Pizza, gebacken", "Sucuk-Pizza", "Sucukpizza", "Pizza Sucuk", "Pizza mit Sucuk", "Pizza, Sucuk").forEach { same(it, "Pizza Salami") }
        listOf("Thunfisch Salat", "Thunfisch-Salat", "Salat, Thunfisch").forEach { same(it, "Thunfischsalat") }
        listOf("Käse Omelett", "Käse-Omelett", "Omelett mit Käse").forEach { same(it, "Käseomelett") }
        listOf("Hähnchen Döner", "Hähnchen-Döner", "Döner, Hähnchen").forEach { same(it, "Hähnchendöner") }
        listOf("Spargel Pizza", "Spargel-Pizza", "Spargelpizza", "Pizza Spargel", "Pizza mit Spargel", "Döner Pizza").forEach { same(it, "Pizza") }
        same("Penne Bolognaise", "Penne")
    }
    @Test fun `a related entry is marked as a substitute`() {
        listOf("Sucuk Pizza, gebacken", "Spargel Pizza", "Pizza mit Spargel", "Spargelpizza").forEach { assertEquals(false, FoodMatch.find(it, aliases)?.exact, it) }
        listOf("Pizza", "Sucuk", "Salami-Pizza", "Käse Omelett", "Nudeln, gekocht", "Hähnchenbrust, gebraten", "Pizza, gebacken").forEach { assertEquals(true, FoodMatch.find(it, aliases)?.exact, it) }
    }
    @Test fun `a topping alone never stands in for an unknown dish`() = assertNull(FoodMatch.find("Sucuk Dingsbums", aliases))
    @Test fun `text after the comma describes or names the kind`() {
        same("Brot, Fladenbrot", "Fladenbrot"); same("Blumensalat, Karotten", "Salat"); same("Corn, Mais", "Mais"); same("Gemüse-Mix", "Gemüse")
        assertEquals(true, FoodMatch.find("Butter, zum Braten", aliases)?.exact)
        assertNull(FoodMatch.find("Eierplatte", aliases))
    }

    @Test fun `small typos are corrected`() {
        same("Hänchenschnitzel, gebraten", "Hähnchenschnitzel"); same("Hänchen Döner", "Hähnchendöner"); same("Spagetti", "Spaghetti"); same("Kartofelsalat", "Kartoffelsalat")
        assertEquals(true, FoodMatch.find("Hänchenschnitzel, gebraten", aliases)?.exact)
    }
    @Test fun `a topping is not remembered for a dish`() {
        assertTrue(FoodMatch.isToppingOnly("Sucuk Pizza, gebacken", "Sucuk"))
        listOf("Pizza Salami", "Lahmacun").forEach { assertTrue(!FoodMatch.isToppingOnly("Sucuk Pizza, gebacken", it), it) }
        assertTrue(!FoodMatch.isToppingOnly("Sucuk", "Sucuk")); assertTrue(!FoodMatch.isToppingOnly("Hähnchenbrust, gebraten", "Hähnchenbrust"))
    }
    private fun plate(answer: String) = FoodMatch.withoutDoubleSauce(FoodMatch.parse(answer).map { it to FoodMatch.find(it.name, aliases) })
    @Test fun `sauce on its own line is not counted twice`() {
        val roast = plate("Sauerbraten, geschmort | 250 Gramm\nRotkohl, geschmort | 150 Gramm\nKartoffelklöße | 200 Gramm\nSoße, Bratensauce | 100 Gramm")
        assertEquals(4, roast.size)
        assertEquals(FoodMatch.find("Rinderbraten", aliases)?.target?.foodId, roast[0].second?.target?.foodId)
        assertEquals(listOf(false, true), listOf(roast[0].second?.exact, roast[3].second?.exact))
        assertEquals(listOf("Gulasch" to 350, "Nudeln" to 200), plate("Gulasch | 250 g\nNudeln | 200 g\nBraune Soße | 100 g").map { it.first.name to it.first.grams })
        val alone = plate("Sauerbraten | 250 g\nRotkohl | 150 g")
        assertEquals(FoodMatch.find("Sauerbraten", aliases)?.target, alone[0].second?.target)
        assertEquals(3, plate("Gulasch | 250 g\nSalat | 100 g\nJoghurtsoße | 30 g").size)
    }
}
