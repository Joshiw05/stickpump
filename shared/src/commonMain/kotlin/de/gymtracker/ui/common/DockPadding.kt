package de.gymtracker.ui.common

import kotlin.math.abs
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.border
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.material3.NavigationBar
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Höhe der schwebenden Leiste. Inhalte laufen darunter durch und brauchen am Ende so viel Luft. */
val LocalDockPadding = compositionLocalOf { 0.dp }

@Composable
fun dockPadding(side: Dp = 16.dp, top: Dp = side, bottom: Dp = side) = PaddingValues(side, top, side, bottom + LocalDockPadding.current)

/** Für Spalten, Plus-Knöpfe und Snackbars, die über der Leiste bleiben müssen. */
@Composable
fun Modifier.aboveDock() = padding(bottom = LocalDockPadding.current)

/** Fingerweg auf dem Dock je Tab. */
private val SWIPE_STEP = 56.dp

/**
 * Schwebende Insel: Abstand zum Rand, rund, heller als die Karten darunter, mit Rand und Schatten. Der Systemabstand
 * liegt außerhalb der Insel. Beim Wischen folgt die Auswahl dem Finger: [onSwipe] bekommt +1 (rechts) oder -1 (links).
 */
@Composable
fun DockBar(onSwipe: (Int) -> Unit, content: @Composable RowScope.() -> Unit) {
    val swipe by rememberUpdatedState(onSwipe)
    NavigationBar(
        modifier = Modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
            .shadow(12.dp, CircleShape).clip(CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f), CircleShape)
            .pointerInput(Unit) {
                var moved = 0f
                detectHorizontalDragGestures(onDragStart = { moved = 0f }) { change, amount ->
                    change.consume()
                    moved += amount
                    if (abs(moved) >= SWIPE_STEP.toPx()) {
                        swipe(if (moved > 0) 1 else -1)
                        moved = 0f
                    }
                }
            },
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        windowInsets = WindowInsets(left = 8.dp, right = 8.dp),
        content = content,
    )
}

/** Abstand der Navigation im Scaffold: Die Höhe der Leiste ([dock]) fehlt unten, sie kommt über [LocalDockPadding] bei den Bildschirmen an. */
@Composable
fun Modifier.underDock(scaffold: PaddingValues, dock: Dp): Modifier {
    val direction = LocalLayoutDirection.current
    return padding(
        start = scaffold.calculateStartPadding(direction),
        top = scaffold.calculateTopPadding(),
        end = scaffold.calculateEndPadding(direction),
        bottom = scaffold.calculateBottomPadding() - dock,
    )
}
