package de.gymtracker.core.dock

import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DockShapeTest {
    @Test
    fun nearestTabFollowsTheFinger() {
        val centers = listOf(40f, 110f, 250f, 320f)
        assertEquals(0, DockShape.nearest(centers, -20f))
        assertEquals(1, DockShape.nearest(centers, 170f))
        assertEquals(2, DockShape.nearest(centers, 190f))
        assertEquals(3, DockShape.nearest(centers, 999f))
        assertEquals(-1, DockShape.nearest(emptyList(), 5f))
    }

    @Test
    fun warpIsFullOnTheButtonAndGoneOnTheTab() {
        assertEquals(1f, DockShape.strength(0f, 70f))
        assertEquals(0f, DockShape.strength(-70f, 70f))
        assertEquals(0f, DockShape.strength(10f, 0f))
    }

    @Test
    fun outlineStaysOutsideTheButton() {
        for (cx in 100..260 step 5) {
            val p = DockShape.outline(cx.toFloat(), 40f, 64f, 32f, holeX = 180f, holeY = 40f, radius = 31f)
            for (i in p.indices step 2) assertTrue(hypot(p[i] - 180f, p[i + 1] - 40f) >= 30.9f, "cx $cx")
        }
    }

    @Test
    fun ringClosesWithoutJumps() {
        var last: FloatArray? = null
        for (cx in 100..260) {
            val p = DockShape.outline(cx.toFloat(), 40f, 64f, 32f, holeX = 180f, holeY = 40f, radius = 31f)
            last?.let { l -> for (i in p.indices) assertTrue(kotlin.math.abs(p[i] - l[i]) < 3f, "cx $cx") }
            last = p
        }
    }

    @Test
    fun withoutButtonItIsAPlainPill() {
        val p = DockShape.outline(50f, 20f, 64f, 32f)
        val xs = p.filterIndexed { i, _ -> i % 2 == 0 }
        val ys = p.filterIndexed { i, _ -> i % 2 == 1 }
        assertEquals(18f, xs.min(), 0.01f)
        assertEquals(82f, xs.max(), 0.01f)
        assertEquals(4f, ys.min(), 0.01f)
        assertEquals(36f, ys.max(), 0.01f)
    }
}
