package de.gymtracker.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import de.gymtracker.core.machines.DrawItem
import de.gymtracker.core.machines.DrawRole
import de.gymtracker.core.machines.MotionEngine
import de.gymtracker.core.machines.MotionSpec
import de.gymtracker.ui.theme.appColors
import kotlin.math.min

/**
 * Eigene 2D-Ausführungsanimation (Strichfigur am Gerät), gezeichnet mit Canvas.
 * [animate] = false zeigt nur die Startpose (z. B. für inaktive Vorschaukacheln).
 */
@Composable
fun MotionAnimation(
    spec: MotionSpec,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    contentDescription: String? = null,
    cycleMillis: Int = 2600,
) {
    val t = if (animate) {
        val transition = rememberInfiniteTransition(label = "motion-${spec.id}")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(cycleMillis, easing = LinearEasing), RepeatMode.Restart),
            label = "phase",
        )
        MotionEngine.progress(phase)
    } else {
        0f
    }
    val scheme = MaterialTheme.colorScheme
    val focus = MaterialTheme.appColors.coral
    val body = scheme.onSurface
    val colors = remember(scheme, focus) {
        mapOf(
        DrawRole.FLOOR to scheme.outlineVariant,
        DrawRole.MACHINE to scheme.onSurfaceVariant.copy(alpha = 0.55f),
        DrawRole.MACHINE_MOVING to scheme.onSurfaceVariant.copy(alpha = 0.9f),
        DrawRole.BODY_FAR to body.copy(alpha = 0.45f),
        DrawRole.BODY to body,
        DrawRole.BODY_FOCUS to focus,
        )
    }
    // Für Standbilder (animate = false) wird der Frame nur einmal berechnet statt bei jedem Zeichnen.
    val frame = remember(spec, t) { MotionEngine.frame(spec, t) }
    Box(
        modifier
            .background(scheme.surfaceVariant)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val scale = min(size.width / MotionEngine.WIDTH, size.height / MotionEngine.HEIGHT)
            val ox = (size.width - MotionEngine.WIDTH * scale) / 2f
            val oy = (size.height - MotionEngine.HEIGHT * scale) / 2f
            for (item in frame) {
                val c = colors[item.role] ?: Color.Gray
                when (item) {
                    is DrawItem.Seg -> drawLine(
                        color = c,
                        start = Offset(ox + item.x1 * scale, oy + item.y1 * scale),
                        end = Offset(ox + item.x2 * scale, oy + item.y2 * scale),
                        strokeWidth = item.width * scale,
                        cap = StrokeCap.Round,
                    )
                    is DrawItem.Dot -> drawCircle(c, item.r * scale, Offset(ox + item.x * scale, oy + item.y * scale))
                }
            }
        }
    }
}
