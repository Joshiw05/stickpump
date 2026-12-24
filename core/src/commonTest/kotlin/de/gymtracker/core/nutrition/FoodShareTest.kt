package de.gymtracker.core.nutrition

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FoodShareTest {
    private val ok = Nutrients(kcal = 63.0, proteinG = 11.0, carbsG = 4.0, fatG = 0.2)

    @Test fun validFoodHasNoProblem() {
        assertNull(FoodShare.problem("4006381333931", "Skyr Natur", "Rühl", ok, 150.0))
    }

    @Test fun missingOrBadBarcodeBlocksSharing() {
        assertNotNull(FoodShare.problem(null, "Skyr", "Rühl", ok, null))
        assertNotNull(FoodShare.problem("4006381333932", "Skyr", "Rühl", ok, null)) // falsche Prüfziffer
        assertEquals(false, FoodShare.canShare("123"))
        assertEquals(true, FoodShare.canShare("4006381333931"))
    }

    @Test fun barcodeIsNormalized() {
        assertEquals("0012345678905", FoodShare.barcodeFor("012345678905"))
    }

    @Test fun nameLengthAndControlCharsAreChecked() {
        assertNotNull(FoodShare.problem("4006381333931", " a ", "Rühl", ok, null))
        assertNotNull(FoodShare.problem("4006381333931", "x".repeat(101), "Rühl", ok, null))
        assertNotNull(FoodShare.problem("4006381333931", "Skyr\nNatur", "Rühl", ok, null))
    }

    @Test fun nutritionMustBePlausible() {
        assertNotNull(FoodShare.problem("4006381333931", "Skyr", "Rühl", Nutrients(0.0, 1.0, 1.0, 1.0), null))
        assertNotNull(FoodShare.problem("4006381333931", "Skyr", "Rühl", Nutrients(100.0, 60.0, 60.0, 10.0), null))
        assertNotNull(FoodShare.problem("4006381333931", "Skyr", "Rühl", ok, -5.0))
    }

    private fun ean13(body12: String): String {
        val sum = body12.reversed().mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 3 else 1 }.sum()
        return body12 + ((10 - sum % 10) % 10)
    }

    @Test fun globallyUniqueBarcodesAreOk() {
        assertEquals(FoodShare.BarcodeCheck.OK, FoodShare.barcodeCheck("4006381333931"))
        assertEquals(FoodShare.BarcodeCheck.OK, FoodShare.barcodeCheck(ean13("400041702500")))
        assertEquals(FoodShare.BarcodeCheck.OK, FoodShare.barcodeCheck("73513537")) // EAN-8
        assertEquals(FoodShare.BarcodeCheck.OK, FoodShare.barcodeCheck("012345678905")) // UPC-A
    }

    @Test fun missingAndInvalidAreTold() {
        assertEquals(FoodShare.BarcodeCheck.MISSING, FoodShare.barcodeCheck(null))
        assertEquals(FoodShare.BarcodeCheck.MISSING, FoodShare.barcodeCheck("  "))
        assertEquals(FoodShare.BarcodeCheck.INVALID, FoodShare.barcodeCheck("4006381333932"))
        assertEquals(FoodShare.BarcodeCheck.INVALID, FoodShare.barcodeCheck("abc"))
    }

    @Test fun internalPrefixesAreBlocked() {
        // UPC-A mit 4 am Anfang = interner Präfix 04x
        assertEquals(FoodShare.BarcodeCheck.INTERNAL, FoodShare.barcodeCheck("0484144626812"))
        assertEquals(FoodShare.BarcodeCheck.INTERNAL, FoodShare.barcodeCheck("0485874631015"))
        listOf("020", "029", "040", "049", "050", "059", "200", "250", "299", "980", "981", "990", "999").forEach { prefix ->
            val code = ean13(prefix + "123456789")
            assertEquals(FoodShare.BarcodeCheck.INTERNAL, FoodShare.barcodeCheck(code), "Präfix $prefix")
            assertEquals(null, FoodShare.barcodeFor(code))
        }
        listOf("019", "030", "039", "060", "199", "300", "400", "977", "978", "979").forEach { prefix ->
            assertEquals(FoodShare.BarcodeCheck.OK, FoodShare.barcodeCheck(ean13(prefix + "123456789")), "Präfix $prefix")
        }
    }

    @Test fun ean8WithTwoIsInternal() {
        fun ean8(body7: String): String {
            val sum = body7.reversed().mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 3 else 1 }.sum()
            return body7 + ((10 - sum % 10) % 10)
        }
        assertEquals(FoodShare.BarcodeCheck.INTERNAL, FoodShare.barcodeCheck(ean8("2123456")))
        assertEquals(FoodShare.BarcodeCheck.OK, FoodShare.barcodeCheck(ean8("7351353")))
    }

    @Test fun reasonsAreShort() {
        assertEquals(null, FoodShare.reason(FoodShare.BarcodeCheck.OK))
        FoodShare.BarcodeCheck.entries.drop(1).forEach { assertNotNull(FoodShare.reason(it)) }
    }

    @Test fun brandIsRequiredForSharing() {
        assertNotNull(FoodShare.problem("4006381333931", "Skyr", null, ok, null))
        assertNotNull(FoodShare.problem("4006381333931", "Skyr", "  ", ok, null))
        assertNotNull(FoodShare.problem("4006381333931", "Skyr", "x".repeat(101), ok, null))
        assertNotNull(FoodShare.problem("4006381333931", "Skyr", "Rü\nhl", ok, null))
        assertNull(FoodShare.problem("4006381333931", "Skyr", " Rühl ", ok, null))
    }
}
