package de.gymtracker.core.nutrition

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FoodTest {
    @Test
    fun nutrientsScaleAndAdd() {
        val oats = Nutrients(370.0, 13.5, 58.7, 7.0)
        assertEquals(185.0, oats.forAmount(50.0).kcal, 0.001)
        assertEquals(555.0, (oats + oats.forAmount(50.0)).kcal, 0.001)
    }

    @Test
    fun customFoodValuesAreChecked() {
        assertNull(Nutrients(900.0, 0.0, 0.0, 100.0).problemPer100())
        assertNotNull(Nutrients(1550.0, 13.5, 58.7, 7.0).problemPer100()) // kJ statt kcal
        assertNotNull(Nutrients(300.0, 50.0, 50.0, 20.0).problemPer100())
        assertNotNull(Nutrients(-1.0).problemPer100())
        assertNotNull(Nutrients(Double.NaN).problemPer100())
    }

    @Test
    fun barcodesAreValidatedAndNormalized() {
        assertEquals("4006381333931", Barcode.normalize(" 4006381333931 "))
        assertNull(Barcode.normalize("4006381333932"), "Prüfziffer falsch")
        assertEquals("80177173", Barcode.normalize("80177173"))
        assertEquals("80177173", Barcode.normalize("0000080177173"), "EAN-8 mit Nullen aufgefüllt")
        assertEquals("0036000291452", Barcode.normalize("036000291452"), "UPC-A")
        assertEquals("4006381333931", Barcode.normalize("04006381333931"), "GTIN-14")
        assertNull(Barcode.normalize("https://example.org"))
        assertNull(Barcode.normalize("00000000"))
    }

    @Test
    fun searchTextBecomesSafePrefixQuery() {
        assertEquals("hafer* flo*", FoodSearch.matchQuery("Hafer Flo"))
        assertEquals("müsli* 0* 1*", FoodSearch.matchQuery("Müsli \"0,1%\" *"))
        assertEquals("a* or* near*", FoodSearch.matchQuery("a OR NEAR"), "keine FTS-Operatoren")
        assertNull(FoodSearch.matchQuery(" - * \""))
        assertNull(FoodSearch.matchQuery("a"))
    }

    @Test
    fun mealFollowsTheClock() {
        assertEquals(
            listOf(Meal.SNACK, Meal.BREAKFAST, Meal.LUNCH, Meal.SNACK, Meal.DINNER, Meal.SNACK),
            listOf(2, 7, 12, 15, 19, 23).map(Meal::forHour),
        )
    }
}
