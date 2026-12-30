package de.gymtracker.ui.common

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/** Wie das Menü von Material, aber es wächst mit den Werten aus [StickMotion] aus seinem Auslöser heraus. */
@Composable
fun DropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = expanded
    if (!visible.currentState && !visible.targetState) return
    var origin by remember { mutableStateOf(TransformOrigin(0f, 0f)) }
    val margin = with(LocalDensity.current) { 8.dp.roundToPx() }
    val position = remember(margin) { MenuPosition(margin) { origin = it } }
    val transition = rememberTransition(visible, "menu")
    val shown by transition.animateFloat({ StickMotion.ease(if (targetState) StickMotion.MENU_IN_MS else StickMotion.MENU_OUT_MS) }, "menu") { if (it) 1f else 0f }
    Popup(position, onDismissRequest, PopupProperties(focusable = true)) {
        Surface(
            Modifier.graphicsLayer {
                val scale = StickMotion.PRESSED_SCALE + (1f - StickMotion.PRESSED_SCALE) * shown
                scaleX = scale
                scaleY = scale
                alpha = shown
                transformOrigin = origin
            },
            shape = MenuDefaults.shape, color = MenuDefaults.containerColor,
            tonalElevation = MenuDefaults.TonalElevation, shadowElevation = MenuDefaults.ShadowElevation,
        ) {
            Column(Modifier.padding(vertical = 8.dp).width(IntrinsicSize.Max).verticalScroll(rememberScrollState()), content = content)
        }
    }
}

/** Unter dem Auslöser, sonst darüber. Seitlich bündig, solange es in das Fenster passt. [onOrigin] erhält die Stelle des Auslösers im Menü. */
internal class MenuPosition(private val margin: Int, private val onOrigin: (TransformOrigin) -> Unit) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val (width, height) = popupContentSize
        val fitsLeftAligned = anchorBounds.left + width <= windowSize.width - margin
        val x = (if (fitsLeftAligned) anchorBounds.left else anchorBounds.right - width).coerceIn(0, (windowSize.width - width).coerceAtLeast(0))
        val below = anchorBounds.bottom + height <= windowSize.height - margin
        val above = !below && anchorBounds.top - height >= margin
        val y = when {
            below -> anchorBounds.bottom
            above -> anchorBounds.top - height
            else -> (windowSize.height - margin - height).coerceAtLeast(margin)
        }
        val pivotX = if (width == 0) 0f else ((anchorBounds.center.x - x) / width.toFloat()).coerceIn(0f, 1f)
        val pivotY = if (height == 0) 0f else ((anchorBounds.center.y - y) / height.toFloat()).coerceIn(0f, 1f)
        onOrigin(TransformOrigin(pivotX, pivotY))
        return IntOffset(x, y)
    }
}
