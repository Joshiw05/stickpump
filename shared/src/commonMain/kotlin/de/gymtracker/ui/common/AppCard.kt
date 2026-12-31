package de.gymtracker.ui.common

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Große, flache, rahmenlose Karte im App-Stil (weiß im hellen, #2A2A2A im dunklen Theme). Mit `onClick` anklickbar. Aufklappbares darin über [Reveal]. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    val shape = MaterialTheme.shapes.large
    val inner = Modifier.padding(16.dp)
    if (onClick != null) {
        val source = remember { MutableInteractionSource() }
        Card(onClick = onClick, modifier = modifier.pressScale(source), shape = shape, colors = colors, interactionSource = source) {
            Column(inner) { Nested(22.dp, 16.dp) { content() } }
        }
    } else {
        Card(modifier = modifier, shape = shape, colors = colors) {
            Column(inner) { Nested(22.dp, 16.dp) { content() } }
        }
    }
}
