package de.gymtracker.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Aufklappbarer Bereich: gleitet auf und zu. Ändert sich der Inhalt, während er offen ist, wächst er ebenso weich mit. */
@Composable
fun Reveal(visible: Boolean, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(
        visible, modifier,
        enter = expandVertically(StickMotion.ease(StickMotion.REVEAL_IN_MS), Alignment.Top) + fadeIn(StickMotion.ease(StickMotion.REVEAL_IN_MS)),
        exit = shrinkVertically(StickMotion.ease(StickMotion.REVEAL_OUT_MS), Alignment.Top) + fadeOut(StickMotion.ease(StickMotion.REVEAL_OUT_MS)),
        label = "reveal",
    ) { Column(Modifier.animateContentSize(StickMotion.ease(StickMotion.REVEAL_IN_MS)), content = content) }
}

/** Pfeil zu [Reveal]: dreht sich beim Auf- und Zuklappen. */
@Composable
fun RevealArrow(open: Boolean, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    val turn by animateFloatAsState(if (open) 180f else 0f, StickMotion.ease(if (open) StickMotion.REVEAL_IN_MS else StickMotion.REVEAL_OUT_MS), label = "reveal-arrow")
    Icon(Icons.Filled.ExpandMore, contentDescription, modifier.graphicsLayer { rotationZ = turn }, tint)
}

/**
 * Blatt von unten, das auch nach einer Auswahl hinausgleitet statt zu verschwinden: Knöpfe im Blatt rufen `close { … }` auf,
 * die Aktion läuft, sobald das Blatt unten ist, und genau einmal. Ein Tipp auf den Hintergrund oder Wischen nach unten schließt
 * bei offener Tastatur zuerst die Tastatur, nicht das Blatt.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomSheet(
    onDismissRequest: () -> Unit,
    containerColor: Color,
    skipPartiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.(close: (then: () -> Unit) -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val closing = remember { mutableStateOf(false) }
    val imeVisible = rememberUpdatedState(isImeVisible())
    val focus = LocalFocusManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded) { target ->
        if (target == SheetValue.Hidden && imeVisible.value && !closing.value) {
            focus.clearFocus()
            false
        } else true
    }
    val close: (() -> Unit) -> Unit = { then ->
        if (!closing.value) {
            closing.value = true
            scope.launch { sheetState.hide() }.invokeOnCompletion { closing.value = false; then() }
        }
    }
    ModalBottomSheet(onDismissRequest, sheetState = sheetState, containerColor = containerColor) { Nested(28.dp, 20.dp) { content(close) } }
}
