package de.gymtracker.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/** Zahlenfeld, das beim Antippen seinen ganzen Inhalt markiert: Tippen ersetzt den alten Wert. [field] bekommt Wert, Änderung und den Fokus-Modifier. */
@Composable
fun SelectAllOnFocus(value: String, onValueChange: (String) -> Unit, field: @Composable (TextFieldValue, (TextFieldValue) -> Unit, Modifier) -> Unit) {
    var state by remember { mutableStateOf(TextFieldValue(value)) }
    var focused by remember { mutableStateOf(false) }
    val shown = if (state.text == value) state else TextFieldValue(value, TextRange(value.length))
    LaunchedEffect(focused) {
        if (!focused) return@LaunchedEffect
        // Erst im nächsten Bild: Der Tipp selbst setzt den Cursor noch nach dem Fokus.
        withFrameNanos { }
        val text = shown.text
        state = TextFieldValue(text, TextRange(0, text.length))
    }
    field(
        shown,
        {
            val changed = it.text != value
            state = it
            if (changed) onValueChange(it.text)
        },
        Modifier.onFocusChanged { focused = it.isFocused },
    )
}
