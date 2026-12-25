package de.gymtracker.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Kleines Pop-up mit "Rückgängig"; eine Ladeleiste unten läuft in [seconds] ab, dann ruft es [onTimeout] auf. */
@Composable
fun UndoToast(message: String, undoLabel: String, onUndo: () -> Unit, onTimeout: () -> Unit, seconds: Int = 5, key: Any = message, modifier: Modifier = Modifier) {
    val progress = remember(key) { Animatable(1f) }
    LaunchedEffect(key) {
        progress.animateTo(0f, tween(seconds * 1000, easing = LinearEasing))
        onTimeout()
    }
    Surface(
        modifier = modifier.padding(horizontal = 24.dp, vertical = 12.dp).widthIn(max = 360.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 6.dp,
    ) {
        Column {
            Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onUndo) { Text(undoLabel, color = MaterialTheme.colorScheme.inversePrimary) }
            }
            LinearProgressIndicator(
                progress = { progress.value },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.inversePrimary,
                trackColor = MaterialTheme.colorScheme.inverseSurface,
            )
        }
    }
}
