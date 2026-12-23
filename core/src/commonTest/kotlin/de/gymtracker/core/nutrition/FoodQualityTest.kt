package de.gymtracker.core.nutrition

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FoodQualityTest {
    private fun rate(
        kcal: Double, protein: Double, carbs: Double, fat: Double,
        sugar: Double?, saturated: Double?, fiber: Double?, salt: Double?, kind: FoodKind = FoodKind.FOOD,
    ) = FoodQualityRater.rate(Nutrients(kcal, protein, carbs, fat), NutrientDetails(sugar, saturated, fiber, salt, kind))

    private fun level(food: FoodQuality?) = assertNotNull(food).level

    @Test
    fun carbsAndLittleProteinAreNotBad() {
        assertEquals(QualityLevel.GOOD, level(rate(346.0, 12.4, 68.8, 1.6, 2.0, 0.2, 3.4, 0.01)), "Nudeln")
        val rice = rate(351.0, 7.9, 77.1, 0.6, 0.3, 0.1, 1.0, 0.0)
        assertEquals(FoodQuality(QualityLevel.GOOD, emptyList(), emptyList()), rice)
    }

    @Test
    fun sugarSeparatesSweetsFromStarch() {
        assertEquals(FoodQuality(QualityLevel.POOR, emptyList(), listOf("viel Zucker")), rate(312.0, 4.8, 70.7, 0.3, 56.7, 0.0, 1.0, 0.1))
        assertEquals(QualityLevel.POOR, level(rate(532.0, 6.8, 54.0, 31.3, 52.8, 18.8, 3.3, 0.2)), "Milchschokolade")
    }

    @Test
    fun proteinLimitsPerCalories() {
        fun positives(protein: Double) = assertNotNull(rate(100.0, protein, 5.0, 1.0, 0.0, 0.0, 0.0, 0.0)).positives
        assertEquals(emptyList(), positives(5.9))
        assertEquals(listOf("gutes Eiweiß"), positives(6.0))
        assertEquals(listOf("gutes Eiweiß"), positives(9.8))
        assertEquals(listOf("viel Eiweiß"), positives(9.9))
    }

    @Test
    fun plusAndMinusAreWeighed() {
        val egg = assertNotNull(rate(135.0, 13.2, 0.3, 9.0, 0.3, 2.4, 0.0, 0.4))
        assertEquals(QualityLevel.MEDIUM, egg.level)
        assertEquals(listOf("etwas gesättigtes Fett", "etwas Salz"), egg.negatives)
        assertEquals(QualityLevel.GOOD, level(rate(210.0, 7.2, 38.0, 1.0, 0.8, 0.1, 10.0, 1.2)), "Vollkornbrot")
    }

    @Test
    fun drinksAreStricterAndFruitIsSpared() {
        assertEquals(QualityLevel.POOR, level(rate(41.0, 0.0, 10.3, 0.0, 10.3, 0.0, 0.0, 0.0, FoodKind.DRINK)))
        assertEquals(QualityLevel.GOOD, level(rate(58.0, 0.4, 11.7, 0.5, 10.5, 0.2, 2.3, 0.0, FoodKind.PRODUCE)))
        assertEquals(QualityLevel.MEDIUM, level(rate(58.0, 0.4, 11.7, 0.5, 10.5, 0.2, 0.0, 0.0)))
    }

    @Test
    fun oilsAreRatedByShareOfSaturatedFat() {
        assertEquals(QualityLevel.GOOD, level(rate(899.0, 0.0, 0.0, 99.9, 0.0, 12.0, 0.0, 0.0)), "Olivenöl")
        assertEquals(QualityLevel.POOR, level(rate(740.0, 0.7, 0.7, 82.0, 0.7, 52.0, 0.0, 0.0)), "Butter")
    }

    @Test
    fun noRatingWithoutDataOrMeaning() {
        assertNull(rate(100.0, 5.0, 5.0, 5.0, null, 1.0, 1.0, 1.0))
        assertNull(rate(100.0, 5.0, 5.0, 5.0, 1.0, null, 1.0, 1.0))
        assertNull(rate(100.0, 5.0, 5.0, 5.0, 1.0, 1.0, 1.0, null))
        assertNotNull(rate(100.0, 5.0, 5.0, 5.0, 1.0, 1.0, null, 1.0), "Ballaststoffe stehen selten auf der Packung")
        assertNull(rate(43.0, 0.5, 3.1, 0.0, 0.0, 0.0, 0.0, 0.0, FoodKind.ALCOHOL))
        assertNull(rate(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, FoodKind.DRINK), "Wasser")
        assertNotNull(rate(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 2.0), "keine Division durch 0")
    }

    @Test
    fun detailsScaleWithAmount() {
        assertEquals(NutrientDetails(5.0, null, 1.0, 0.5), NutrientDetails(10.0, null, 2.0, 1.0).forAmount(50.0))
    }
}
