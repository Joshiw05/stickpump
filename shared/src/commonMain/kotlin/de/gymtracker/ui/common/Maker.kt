package de.gymtracker.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.theme.appColors

/** Anfangsbuchstaben auf der Farbe des Herstellers, kein Logo. */
@Composable
internal fun MakerBadge(maker: String) {
    val color = makerColor(maker)
    Box(Modifier.size(32.dp).clip(nestedShape(10.dp)).background(color), contentAlignment = Alignment.Center) {
        Text(maker.split(" ").joinToString("") { it.take(1) }, style = MaterialTheme.typography.labelLarge, color = if (color.luminance() > 0.4f) Color.Black else Color.White, modifier = Modifier.clearAndSetSemantics { })
    }
}

/** Feste Farbe je Hersteller, in jeder Übung dieselbe. */
@Composable
internal fun makerColor(maker: String): Color = when (maker) {
    "Gym80" -> Color(0xFF6B4843)
    "Hammer Strength" -> MaterialTheme.appColors.rirRed
    "Hoist" -> MaterialTheme.appColors.rirYellow
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}
