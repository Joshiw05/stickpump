package de.gymtracker.core.program

import kotlin.test.Test
import kotlin.test.assertEquals

class DragReorderTest {
    private val heights = listOf(100, 60, 100, 100)

    @Test
    fun passesNeighborAtHalfItsHeight() {
        assertEquals(0, dropIndex(heights, 0, 29f))
        assertEquals(1, dropIndex(heights, 0, 31f))
        assertEquals(2, dropIndex(heights, 0, 111f))
        assertEquals(1, dropIndex(heights, 2, -31f))
    }

    @Test
    fun staysInsideTheList() {
        assertEquals(3, dropIndex(heights, 1, 5000f))
        assertEquals(0, dropIndex(heights, 2, -5000f))
    }
}
