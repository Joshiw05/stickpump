package de.gymtracker.ui.common

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.AlertDialog as Material3AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.window.DialogProperties

/**
 * Wie Material 3, nur: Ein Tipp neben das Fenster schließt bei offener Tastatur zuerst die Tastatur und
 * nicht das Fenster. Sonst geht beim Eintippen eines Werts die Eingabe verloren, sobald man die Tastatur wegtippt.
 * Zurück-Taste und Buttons verhalten sich wie gewohnt.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    shape: Shape = AlertDialogDefaults.shape,
    containerColor: Color = AlertDialogDefaults.containerColor,
    iconContentColor: Color = AlertDialogDefaults.iconContentColor,
    titleContentColor: Color = AlertDialogDefaults.titleContentColor,
    textContentColor: Color = AlertDialogDefaults.textContentColor,
    tonalElevation: androidx.compose.ui.unit.Dp = AlertDialogDefaults.TonalElevation,
    properties: DialogProperties = DialogProperties(),
) {
    val imeVisible = isImeVisible()
    val focus = LocalFocusManager.current
    Material3AlertDialog(
        onDismissRequest = { if (imeVisible) focus.clearFocus() else onDismissRequest() },
        confirmButton = {
            DialogMotion()
            confirmButton()
        },
        modifier = modifier,
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        shape = shape,
        containerColor = containerColor,
        iconContentColor = iconContentColor,
        titleContentColor = titleContentColor,
        textContentColor = textContentColor,
        tonalElevation = tonalElevation,
        properties = properties,
    )
}

/**
 * Zustand für ein ModalBottomSheet mit Eingabefeldern: Ein Tipp auf den Hintergrund oder Wischen nach unten
 * schließt bei offener Tastatur zuerst die Tastatur, nicht das Blatt.
 */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun rememberKeyboardAwareSheetState(skipPartiallyExpanded: Boolean = false): androidx.compose.material3.SheetState {
    val imeVisible = androidx.compose.runtime.rememberUpdatedState(isImeVisible())
    val focus = LocalFocusManager.current
    return androidx.compose.material3.rememberModalBottomSheetState(
        skipPartiallyExpanded = skipPartiallyExpanded,
        confirmValueChange = { target ->
            if (target == androidx.compose.material3.SheetValue.Hidden && imeVisible.value) {
                focus.clearFocus()
                false
            } else true
        },
    )
}

/** `WindowInsets.isImeVisible` gibt es in Compose Multiplatform nicht für iOS. `ime` und `getBottom` schon. */
@Composable
private fun isImeVisible(): Boolean = WindowInsets.ime.getBottom(LocalDensity.current) > 0
