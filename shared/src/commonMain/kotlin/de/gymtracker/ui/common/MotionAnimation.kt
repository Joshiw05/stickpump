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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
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
    boxed: Boolean = true,
) {
    // Die Phase wird erst beim Zeichnen gelesen: pro Bild wird nur neu gezeichnet, nicht neu komponiert.
    val phaseState = if (animate) {
        val transition = rememberInfiniteTransition(label = "motion-${spec.id}")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(spec.tempo.millis, easing = LinearEasing), RepeatMode.Restart),
            label = "phase",
        )
    } else {
        null
    }
    val scheme = MaterialTheme.colorScheme
    val focus = MaterialTheme.appColors.coral
    val body = scheme.onSurface
    val colors = remember(scheme, focus) {
        mapOf(
            DrawRole.SHADOW to Color.Black.copy(alpha = 0.22f),
            DrawRole.FLOOR to scheme.outlineVariant,
            DrawRole.MACHINE to scheme.onSurfaceVariant.copy(alpha = 0.55f),
            DrawRole.MACHINE_MOVING to scheme.onSurfaceVariant.copy(alpha = 0.9f),
            DrawRole.BODY_FAR to body.copy(alpha = 0.45f),
            DrawRole.BODY to body,
            DrawRole.BODY_FOCUS to focus,
        )
    }
    // Die Spur zeigt die bewegten Gliedmaßen, auch wenn ein anderer Muskel farbig ist.
    val limbs = remember(spec) { spec.copy(muscles = emptySet(), highlight = true) }
    val glow = remember(focus) { focus.copy(alpha = 0.22f) }
    // Standbild: Frame nur einmal berechnen.
    val still = remember(spec, animate) { if (animate) null else MotionEngine.frame(spec, 0f) }
    Box(
        modifier
            .background(if (boxed) scheme.surfaceVariant else Color.Transparent)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val scale = min(size.width / MotionEngine.WIDTH, size.height / MotionEngine.HEIGHT)
            val ox = (size.width - MotionEngine.WIDTH * scale) / 2f
            val oy = (size.height - MotionEngine.HEIGHT * scale) / 2f
            fun o(x: Float, y: Float) = Offset(ox + x * scale, oy + y * scale)
            fun DrawScope.item(item: DrawItem, color: Color, widen: Float = 0f) {
                when (item) {
                    is DrawItem.Seg -> drawLine(color, o(item.x1, item.y1), o(item.x2, item.y2), (item.width + widen) * scale, StrokeCap.Round)
                    is DrawItem.Dot -> drawCircle(color, (item.r + widen / 2f) * scale, o(item.x, item.y))
                    is DrawItem.Oval -> drawOval(
                        color,
                        topLeft = o(item.cx - item.rx, item.cy - item.ry),
                        size = Size(item.rx * 2f * scale, item.ry * 2f * scale),
                    )
                }
            }
            val phase = phaseState?.value
            val frame = still ?: MotionEngine.frame(spec, MotionEngine.progress(spec, phase ?: 0f))
            if (phase != null) {
                // Bewegungsspur: zwei blasse Vorgänger-Posen der arbeitenden Gliedmaßen.
                for ((lag, alpha) in TRAILS) {
                    val ghost = MotionEngine.frame(limbs, MotionEngine.progress(spec, phase - lag))
                    val c = (if (spec.highlight && spec.muscles.isEmpty()) focus else body).copy(alpha = alpha)
                    for (g in ghost) if (g.role == DrawRole.BODY_FOCUS && g is DrawItem.Seg) item(g, c)
                }
            }
            for (it in frame) {
                // Weicher Schein unter den arbeitenden Gliedmaßen.
                if (it.role == DrawRole.BODY_FOCUS) item(it, glow, widen = 2.4f)
                item(it, colors[it.role] ?: Color.Gray)
            }
        }
    }
}

private val TRAILS = listOf(0.05f to 0.10f, 0.025f to 0.18f)
