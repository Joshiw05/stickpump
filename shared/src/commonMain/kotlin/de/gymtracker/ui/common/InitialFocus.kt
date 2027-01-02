package de.gymtracker.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester

/** Aktiviert ein Textfeld einmal beim Öffnen der Seite, nicht noch einmal bei der Rückkehr. */
@Composable
fun rememberInitialFocus(enabled: Boolean): Modifier {
    val requester = remember { FocusRequester() }
    var done by rememberSaveable { mutableStateOf(!enabled) }
    LaunchedEffect(Unit) {
        if (done) return@LaunchedEffect
        withFrameNanos { }
        runCatching { requester.requestFocus() }
        done = true
    }
    return Modifier.focusRequester(requester)
}
