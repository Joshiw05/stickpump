package de.gymtracker.core.roll

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OdometerTest {
    private fun places(text: String, decimal: Char = ',') = Odometer.parse(text, decimal)!!.cells.map { it.place to it.char }

    @Test
    fun splitsGermanAndEnglishNumbers() {
        val de = Odometer.parse("1.234,5 kg", ',')!!
        assertEquals(1234.5, de.value)
        assertEquals(" kg", de.suffix)
        assertEquals(listOf(3 to '1', 3 to '.', 2 to '2', 1 to '3', 0 to '4', 0 to ',', -1 to '5'), places("1.234,5 kg"))
        assertEquals(1234.5, Odometer.parse("1,234.5 kg", '.')!!.value)
    }

    @Test
    fun samePlaceKeepsItsColumnWhenTheNumberGrows() {
        assertEquals(listOf(1 to '9', 0 to '9'), places("99"))
        assertEquals(listOf(2 to '1', 1 to '0', 0 to '0'), places("100"))
        assertEquals(listOf(1 to '8', 0 to '0'), places("80"))
    }

    @Test
    fun onlyTheFirstNumberCounts() {
        val o = Odometer.parse("12/150 g", ',')!!
        assertEquals(12.0, o.value)
        assertEquals("/150 g", o.suffix)
        assertEquals("Satz 3.", Odometer.parse("Satz 3.", ',')!!.let { it.prefix + it.cells.map { c -> c.char }.joinToString("") + it.suffix })
    }

    @Test
    fun signCounts() {
        assertEquals(-2.5, Odometer.parse("-2,5 kg", ',')!!.value)
        assertEquals(2.5, Odometer.parse("+2,5 kg", ',')!!.value)
    }

    @Test
    fun textWithoutDigitsIsNoNumber() = assertNull(Odometer.parse("–", ','))

    @Test
    fun turnsUpWhenRisingAndDownWhenFalling() {
        assertEquals(10f, Odometer.turn(9f, 0, up = true))
        assertEquals(13f, Odometer.turn(7f, 3, up = true))
        assertEquals(-1f, Odometer.turn(0f, 9, up = false))
        assertEquals(3f, Odometer.turn(7f, 3, up = false))
    }

    @Test
    fun unchangedDigitStaysPut() {
        assertEquals(4f, Odometer.turn(4f, 4, up = true))
        assertEquals(14f, Odometer.turn(14f, 4, up = false))
    }

    @Test
    fun continuesFromBetweenTwoDigits() {
        assertEquals(5f, Odometer.turn(4.6f, 5, up = true))
        assertEquals(14f, Odometer.turn(4.6f, 4, up = true))
        assertEquals(4f, Odometer.turn(4.6f, 4, up = false))
    }
}
