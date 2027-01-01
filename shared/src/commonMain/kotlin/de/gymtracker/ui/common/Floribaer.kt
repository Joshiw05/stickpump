package de.gymtracker.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Floribär in den Farben der App, siehe [FloribaerArt]. */
@Composable
fun Floribaer(
    modifier: Modifier = Modifier,
    size: Dp = 160.dp,
    animate: Boolean = true,
    pose: FloribaerPose = FloribaerPose.CHEER,
    description: String = pose.description,
) = FloribaerArt(MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.primary, modifier, size, animate, pose, description)

/** Nur der Kopf, als Symbol in der Leiste. Farbe wie ein Icon. */
@Composable
fun FloribaerHead(modifier: Modifier = Modifier, size: Dp = 24.dp) {
    val color = LocalContentColor.current
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 30f
        drawBearHead(color, 15f, 18.5f, u, 2.2f * u)
    }
}
