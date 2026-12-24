package de.gymtracker.core.nutrition

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FoodShareTest {
    private val ok = Nutrients(kcal = 63.0, proteinG = 11.0, carbsG = 4.0, fatG = 0.2)

    @Test fun validFoodHasNoProblem() {
        assertNull(FoodShare.problem("4006381333931", "Skyr Natur", ok, 150.0))
    }

    @Test fun missingOrBadBarcodeBlocksSharing() {
        assertNotNull(FoodShare.problem(null, "Skyr", ok, null))
        assertNotNull(FoodShare.problem("4006381333932", "Skyr", ok, null)) // falsche Prüfziffer
        assertEquals(false, FoodShare.canShare("123"))
        assertEquals(true, FoodShare.canShare("4006381333931"))
    }

    @Test fun barcodeIsNormalized() {
        assertEquals("0012345678905", FoodShare.barcodeFor("012345678905"))
    }

    @Test fun nameLengthAndControlCharsAreChecked() {
        assertNotNull(FoodShare.problem("4006381333931", " a ", ok, null))
        assertNotNull(FoodShare.problem("4006381333931", "x".repeat(101), ok, null))
        assertNotNull(FoodShare.problem("4006381333931", "Skyr\nNatur", ok, null))
    }

    @Test fun nutritionMustBePlausible() {
        assertNotNull(FoodShare.problem("4006381333931", "Skyr", Nutrients(0.0, 1.0, 1.0, 1.0), null))
        assertNotNull(FoodShare.problem("4006381333931", "Skyr", Nutrients(100.0, 60.0, 60.0, 10.0), null))
        assertNotNull(FoodShare.problem("4006381333931", "Skyr", ok, -5.0))
    }
}
