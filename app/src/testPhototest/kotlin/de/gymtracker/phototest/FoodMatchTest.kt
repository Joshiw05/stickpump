package de.gymtracker.phototest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FoodMatchTest {
    private fun pick(q: String, vararg names: String) = FoodMatch.pick(q, names.map { it to "" })?.let { names[it] }

    @Test fun parsesLines() {
        val r = FoodMatch.parse("Braten | 1 | 200\nKlöße | 3 | 150\nRotkohl (gekocht) | 0 | 150 g\nunsinn")
        assertEquals(listOf("Braten", "Klöße", "Rotkohl"), r.map { it.name })
        assertEquals(listOf(200, 150, 150), r.map { it.grams })
        assertEquals(3, r[1].count)
    }
    @Test fun simpleNameBeatsComposedDish() =
        assertEquals("Nudeln, gekocht", pick("Nudeln", "Nudel - Frikadellen - Pfanne", "Nudeln, gekocht"))
    @Test fun noSilentVariantForGenericName() =
        assertNull(pick("Soße", "Soße Hollandaise", "Soße zu Braten"))
    @Test fun cookedBeatsRaw() =
        assertEquals("Rotkohl, gekocht", pick("Rotkohl", "Rotkohl, roh", "Rotkohl, gekocht"))
    @Test fun brandedNeverMatches() =
        assertNull(FoodMatch.pick("Fett", listOf("Fett Burner" to "Marke")))
    @Test fun fishCakeIsNotFish() =
        assertNull(pick("Fisch, gebraten", "Fischfrikadellen mit Seelachs gebraten"))
}
