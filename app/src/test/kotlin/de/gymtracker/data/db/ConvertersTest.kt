package de.gymtracker.data.db

import kotlin.test.assertEquals
import de.gymtracker.core.model.Equipment
import kotlin.test.assertNull
import kotlin.time.Instant
import org.junit.Test

class ConvertersTest {
    private val c = Converters()

    @Test
    fun instantRoundtrip() {
        val now = Instant.parse("2026-12-19T12:00:00Z")
        assertEquals(now, c.longToInstant(c.instantToLong(now)))
        assertNull(c.instantToLong(null))
    }

    @Test
    fun stringListKeepsCommas() {
        val list = listOf("a,b/0.jpg", "c.jpg")
        assertEquals(list, c.stringToStringList(c.stringListToString(list)))
        assertEquals(emptyList(), c.stringToStringList(c.stringListToString(emptyList())))
    }

    @Test
    fun doubleListRoundtrip() {
        val list = listOf(25.0, 1.25)
        assertEquals(list, c.stringToDoubleList(c.doubleListToString(list)))
    }

    @Test
    fun equipmentSetRoundtripIgnoresUnknown() {
        val set = setOf(Equipment.CABLE, Equipment.BARBELL)
        assertEquals(set, c.stringToEquipmentSet(c.equipmentSetToString(set)))
        assertEquals(setOf(Equipment.CABLE), c.stringToEquipmentSet("CABLE\u001FHOVERBOARD"))
    }
}
