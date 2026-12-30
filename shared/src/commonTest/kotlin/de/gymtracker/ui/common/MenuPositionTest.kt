package de.gymtracker.ui.common

import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.test.Test
import kotlin.test.assertEquals

class MenuPositionTest {
    private val window = IntSize(400, 800)
    private val menu = IntSize(200, 300)
    private var origin = TransformOrigin.Center

    private fun place(anchor: IntRect, size: IntSize = menu) =
        MenuPosition(8) { origin = it }.calculatePosition(anchor, window, LayoutDirection.Ltr, size)

    @Test
    fun opensBelowAndGrowsFromTheButton() {
        assertEquals(IntOffset(20, 140), place(IntRect(20, 100, 60, 140)))
        assertEquals(TransformOrigin(0.1f, 0f), origin)
    }

    @Test
    fun alignsRightAtTheEdge() {
        assertEquals(IntOffset(190, 140), place(IntRect(350, 100, 390, 140)))
        assertEquals(TransformOrigin(0.9f, 0f), origin)
    }

    @Test
    fun opensAboveWhenThereIsNoRoomBelow() {
        assertEquals(IntOffset(20, 400), place(IntRect(20, 700, 60, 740)))
        assertEquals(TransformOrigin(0.1f, 1f), origin)
    }

    @Test
    fun staysInTheWindowWhenItFitsNowhere() {
        val y = place(IntRect(20, 380, 60, 420), IntSize(200, 700)).y
        assertEquals(92, y)
        assertEquals((400 - 92) / 700f, origin.pivotFractionY)
    }
}
