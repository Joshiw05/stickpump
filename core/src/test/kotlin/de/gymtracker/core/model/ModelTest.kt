package de.gymtracker.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RirTest {
    @Test
    fun `of clamps to range`() {
        assertEquals(0, Rir.of(-3).value)
        assertEquals(6, Rir.of(9).value)
        assertEquals(2, Rir.of(2).value)
    }

    @Test
    fun `ofOrNull rejects out of range`() {
        assertNull(Rir.ofOrNull(7))
        assertNull(Rir.ofOrNull(-1))
        assertEquals(0, Rir.ofOrNull(0)?.value)
    }

    @Test
    fun `six is shown as six plus`() {
        assertEquals("6+", Rir.of(6).label)
        assertTrue(Rir.of(6).isPlus)
        assertEquals("3", Rir.of(3).label)
        assertFalse(Rir.of(5).isPlus)
    }
}

class WeightUnitTest {
    @Test
    fun `kg is identity`() {
        assertEquals(80.0, WeightUnit.KG.fromKg(80.0))
        assertEquals(80.0, WeightUnit.KG.toKg(80.0))
    }

    @Test
    fun `lb roundtrip`() {
        val kg = 100.0
        val back = WeightUnit.LB.toKg(WeightUnit.LB.fromKg(kg))
        assertEquals(kg, back, 1e-9)
        assertEquals(220.46, WeightUnit.LB.fromKg(kg), 0.01)
    }

    @Test
    fun `roundToStep rounds to nearest multiple`() {
        assertEquals(82.5, WeightUnit.roundToStep(82.4, 2.5), 1e-9)
        assertEquals(80.0, WeightUnit.roundToStep(81.0, 2.5), 1e-9)
        assertEquals(0.0, WeightUnit.roundToStep(-4.0, 2.5), 1e-9)
    }

    @Test
    fun `roundToStep requires positive step`() {
        assertFailsWith<IllegalArgumentException> { WeightUnit.roundToStep(10.0, 0.0) }
    }
}

class MuscleTest {
    @Test
    fun `every muscle has a region and label`() {
        Muscle.entries.forEach {
            assertTrue(it.label.isNotBlank())
            assertTrue(BodyRegion.entries.contains(it.region))
        }
    }

    @Test
    fun `deltoids are split in three`() {
        val delts = Muscle.entries.filter { it.name.endsWith("_DELTS") }
        assertEquals(3, delts.size)
    }
}
