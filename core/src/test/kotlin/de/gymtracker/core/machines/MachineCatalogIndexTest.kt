package de.gymtracker.core.machines

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MachineCatalogIndexTest {
    private val a = Machine("hoist-roc-it-rs-2301-chest-press", "Hoist", "ROC-IT Selectorized", MachineType.STACK, "RS-2301", "Chest Press", "Leverage_Chest_Press")
    private val b = Machine("gym80-sygnum-3016-seated-chest-press", "Gym80", "Sygnum", MachineType.STACK, "3016", "Seated Chest Press", "Leverage_Chest_Press")
    private val c = Machine("gym80-pure-kraft-4159n-hack-squat", "Gym80", "Pure Kraft", MachineType.PLATE, "4159N", "Hack Squat", "Hack_Squat")
    private val index = MachineCatalogIndex(listOf(a, b, c))

    @Test fun exerciseNameContainsBrandAndModel() {
        assertEquals("Hoist · Chest Press (RS-2301)", a.exerciseName)
        assertEquals("machine:hoist-roc-it-rs-2301-chest-press", a.externalId)
    }

    @Test fun brandsAndLines() {
        assertEquals(listOf("Hoist", "Gym80"), index.brands)
        assertEquals(listOf("Sygnum", "Pure Kraft"), index.lines("Gym80"))
        assertEquals(3, index.lines(null).size)
    }

    @Test fun matchesFiltersByBrandAndLine() {
        assertTrue(index.matches(null, null, null))
        assertTrue(index.matches(b.externalId, "Gym80", null))
        assertFalse(index.matches(b.externalId, "Gym80", "Pure Kraft"))
        assertFalse(index.matches("Leg_Press", "Gym80", null)) // generische Übung ist kein Gerät
        assertNull(index.forExternalId("nope"))
    }
}
