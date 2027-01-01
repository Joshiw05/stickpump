package de.gymtracker.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WeightUnitFormatTest {
    @Test
    fun formatsPerUnit() {
        assertEquals("100", WeightUnit.KG.format(100.0))
        assertEquals("82.5", WeightUnit.KG.format(82.5))
        assertEquals("220.5", WeightUnit.LB.format(100.0))
        assertEquals("45", WeightUnit.LB.format(45 / WeightUnit.LB_PER_KG), "45-lb-Scheibe bleibt glatt")
        assertEquals("0", WeightUnit.LB.format(0.0))
    }

    @Test
    fun displayUsesDecimalComma() {
        assertEquals("82,14", WeightUnit.KG.display(82.14))
        assertEquals("100", WeightUnit.KG.display(100.0))
        assertEquals("220,5", WeightUnit.LB.display(100.0))
    }

    @Test
    fun parsesInUnitAndConvertsToKg() {
        assertEquals(100.0, WeightUnit.KG.parse("100")!!)
        assertEquals(82.5, WeightUnit.KG.parse("82,5")!!)
        assertEquals(61.2350, WeightUnit.LB.parse("135")!!, 1e-3)
        assertNull(WeightUnit.LB.parse(""))
        assertNull(WeightUnit.LB.parse("-5"))
        assertNull(WeightUnit.KG.parse("abc"))
    }

    @Test
    fun lbRoundTripIsStableForTypicalValues() {
        for (lb in listOf(5.0, 10.0, 25.0, 35.0, 45.0, 135.0, 185.0, 225.0, 315.0, 2.5, 52.5)) {
            val kg = WeightUnit.LB.parse(lb.toString())!!
            assertEquals(WeightUnit.LB.format(kg), WeightUnit.LB.format(WeightUnit.LB.parse(WeightUnit.LB.format(kg))!!), "$lb lb")
            assertEquals(NumberInputFormat.plain(lb), WeightUnit.LB.format(kg), "$lb lb muss unverändert angezeigt werden")
        }
    }

    @Test
    fun lbDisplayAbsorbsKgRounding() {
        // Ein 10-lb-Stapel mit auf 0,01 kg gerundeter Stufe: 20 Stufen sind 200,17 lb, bleiben aber "200".
        assertEquals("200", WeightUnit.LB.format(4.54 * 20))
        assertEquals("3", WeightUnit.LB.format(1.25))
        assertEquals("5.5", WeightUnit.LB.format(2.5))
    }

    @Test
    fun tonnageFormatting() {
        assertEquals("12,5 t", WeightUnit.KG.formatTonnage(12_500.0))
        assertEquals("27.558 lb", WeightUnit.LB.formatTonnage(12_500.0))
        assertEquals("0 t", WeightUnit.KG.formatTonnage(0.0))
    }

    @Test
    fun convertsKilogramsInFinishedTexts() {
        val text = "Alle 3 Sätze geschafft: 80 kg → 82,5 kg (RIR 2)."
        assertEquals(text, WeightUnit.KG.inText(text))
        assertEquals("Alle 3 Sätze geschafft: 176,5 lb → 182 lb (RIR 2).", WeightUnit.LB.inText(text))
    }

    private object NumberInputFormat {
        fun plain(v: Double) = de.gymtracker.core.workout.NumberInput.formatWeight(v)
    }
}
