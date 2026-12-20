package de.gymtracker.core.gym

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LoadEntryTest {
    @Test fun defaultModeKeepsValue() {
        val m = LoadEntryMode()
        assertEquals(80.0, m.totalKg(80.0, 20.0))
        assertEquals(80.0, m.enteredKg(80.0, 20.0))
        assertTrue(m.isDefault)
    }

    @Test fun perArmDoublesDumbbell() {
        val m = LoadEntryMode(perSide = true)
        assertEquals(40.0, m.totalKg(20.0, 20.0))
        assertEquals(20.0, m.enteredKg(40.0, 20.0))
    }

    @Test fun withoutBarAddsBar() {
        val m = LoadEntryMode(barExcluded = true)
        assertEquals(100.0, m.totalKg(80.0, 20.0))
        assertEquals(80.0, m.enteredKg(100.0, 20.0))
    }

    @Test fun platesPerSideWithoutBar() {
        val m = LoadEntryMode(perSide = true, barExcluded = true)
        // 2 x (20 + 10 + 2,5) + 20 Stange
        assertEquals(85.0, m.totalKg(32.5, 20.0))
        assertEquals(32.5, m.enteredKg(85.0, 20.0))
    }

    @Test fun roundTripIsStable() {
        val m = LoadEntryMode(perSide = true, barExcluded = true)
        listOf(20.0, 42.5, 101.25, 60.0).forEach { total ->
            assertEquals(total, m.totalKg(m.enteredKg(total, 15.0), 15.0), 0.011)
        }
    }

    @Test fun totalBelowBarNeverNegative() {
        assertEquals(0.0, LoadEntryMode(barExcluded = true).enteredKg(10.0, 20.0))
    }

    @Test fun encodeDecodeAndMap() {
        assertEquals("sb", LoadEntryMode(true, true).encode())
        assertEquals(LoadEntryMode(true, false), LoadEntryMode.decode("s"))
        assertEquals(LoadEntryMode(), LoadEntryMode.decode(null))
        val map = mapOf(1L to LoadEntryMode(true, false), 2L to LoadEntryMode(), 3L to LoadEntryMode(false, true))
        assertEquals("1:s,3:b", LoadEntryMode.formatMap(map))
        assertEquals(mapOf(1L to LoadEntryMode(true, false), 3L to LoadEntryMode(false, true)), LoadEntryMode.parseMap("1:s,3:b,kaputt,x:s"))
    }

    @Test fun describe() {
        assertEquals("", LoadEntryMode().describe())
        assertEquals("pro Seite, ohne Stange", LoadEntryMode(true, true).describe())
    }
}
