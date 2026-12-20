package de.gymtracker.ui.common

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Floribär: ein kleiner Stickman mit Bärenohren, der stolz auf das Training ist.
 * Brust raus, Arme im Jubel nach oben, lächelnd, mit leichtem Hüpfen. [animate] = false zeigt nur die Pose.
 */
@Composable
fun Floribaer(modifier: Modifier = Modifier, size: Dp = 160.dp, animate: Boolean = true) {
    val line = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "floribaer")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "cheer",
    )
    val phase = if (animate) t else 0.5f
    Canvas(
        modifier.size(size).semantics { contentDescription = "Floribär jubelt stolz über dein Training" },
    ) {
        val u = this.size.minDimension / 100f
        val stroke = Stroke(width = 3.2f * u, cap = StrokeCap.Round)
        fun p(x: Float, y: Float) = Offset(x * u, y * u)

        val hop = -4f * sin(phase * Math.PI.toFloat()) // Hüpfer nach oben
        val cx = 50f
        val headY = 26f + hop
        val neckY = 36f + hop
        val hipY = 66f + hop
        val chestY = 46f + hop

        // Kopf mit Bärenohren
        drawCircle(line, 10f * u, p(cx, headY), style = stroke)
        drawCircle(line, 4.2f * u, p(cx - 9f, headY - 9f), style = stroke)
        drawCircle(line, 4.2f * u, p(cx + 9f, headY - 9f), style = stroke)
        // Augen und Lächeln
        drawCircle(line, 1.3f * u, p(cx - 3.6f, headY - 2f))
        drawCircle(line, 1.3f * u, p(cx + 3.6f, headY - 2f))
        drawArc(
            line, startAngle = 20f, sweepAngle = 140f, useCenter = false,
            topLeft = p(cx - 5f, headY - 1f), size = Size(10f * u, 8f * u), style = Stroke(width = 1.8f * u, cap = StrokeCap.Round),
        )
        // Rumpf, Brust leicht nach vorn gewölbt
        drawLine(line, p(cx, neckY), p(cx, hipY), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawArc(
            accent, startAngle = -60f, sweepAngle = 120f, useCenter = false,
            topLeft = p(cx - 3f, chestY - 8f), size = Size(12f * u, 16f * u), style = Stroke(width = 1.6f * u, cap = StrokeCap.Round),
        )
        // Arme: Jubel-V, wippen gegenläufig
        val wave = 12f * (phase - 0.5f)
        for (side in listOf(-1f, 1f)) {
            val a = Math.toRadians((58.0 + side * wave * 1.6)).toFloat() // Winkel zur Senkrechten
            val elbow = p(cx + side * 9f, neckY + 3f - 7f * cos(a))
            val hand = p(cx + side * (18f + 4f * sin(a)), neckY - 14f - 3f * (phase - 0.5f) * side)
            drawLine(line, p(cx, neckY + 3f), elbow, strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(line, elbow, hand, strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
        // Beine, breit und fest
        val legSwing = 2f * (phase - 0.5f)
        drawLine(line, p(cx, hipY), p(cx - 11f - legSwing, 92f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(line, p(cx, hipY), p(cx + 11f + legSwing, 92f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        // Funkeln
        val spark = 1.2f + 1.4f * phase
        for ((sx, sy) in listOf(18f to 20f, 82f to 18f, 86f to 52f, 12f to 50f)) {
            drawLine(accent, p(sx - spark * 2, sy), p(sx + spark * 2, sy), strokeWidth = 1.4f * u, cap = StrokeCap.Round)
            drawLine(accent, p(sx, sy - spark * 2), p(sx, sy + spark * 2), strokeWidth = 1.4f * u, cap = StrokeCap.Round)
        }
    }
}
