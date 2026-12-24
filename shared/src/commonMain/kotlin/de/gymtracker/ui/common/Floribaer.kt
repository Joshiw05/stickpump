package de.gymtracker.ui.common

import de.gymtracker.core.i18n.tr
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Haltung von Floribär: Jubel nach dem Training, Daumen hoch und Nachdenken beim Ernährungs-Coach. */
enum class FloribaerPose(val description: String) {
    CHEER(tr("Floribär jubelt stolz über dein Training", "Floribär cheers proudly about your workout")),
    THUMB(tr("Floribär zeigt Daumen hoch", "Floribär gives a thumbs up")),
    THINK(tr("Floribär denkt nach", "Floribär is thinking")),
}

/**
 * Floribär: ein kleiner Stickman mit Bärenohren, der stolz auf das Training ist.
 * Brust raus, Arme im Jubel nach oben, lächelnd, mit leichtem Hüpfen. [animate] = false zeigt nur die Pose.
 */
@Composable
fun Floribaer(
    modifier: Modifier = Modifier,
    size: Dp = 160.dp,
    animate: Boolean = true,
    pose: FloribaerPose = FloribaerPose.CHEER,
    description: String = pose.description,
) {
    val line = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val phase = if (animate) cheerPhase() else 0.5f
    Canvas(
        modifier.size(size).semantics { contentDescription = description },
    ) {
        val u = this.size.minDimension / 100f
        val stroke = Stroke(width = 3.2f * u, cap = StrokeCap.Round)
        fun p(x: Float, y: Float) = Offset(x * u, y * u)

        // Jubel hüpft, die ruhigen Posen atmen nur leicht.
        val hop = (if (pose == FloribaerPose.CHEER) -4f else -1f) * sin(phase * PI.toFloat())
        val cx = 50f
        val headY = 26f + hop
        val neckY = 36f + hop
        val hipY = 66f + hop
        val chestY = 46f + hop

        drawBearHead(line, cx, headY, u, stroke.width)
        // Rumpf, Brust leicht nach vorn gewölbt
        drawLine(line, p(cx, neckY), p(cx, hipY), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawArc(
            accent, startAngle = -60f, sweepAngle = 120f, useCenter = false,
            topLeft = p(cx - 3f, chestY - 8f), size = Size(12f * u, 16f * u), style = Stroke(width = 1.6f * u, cap = StrokeCap.Round),
        )
        // Arme: Jubel-V, wippen gegenläufig
        val wave = 12f * (phase - 0.5f)
        fun arm(vararg points: Pair<Float, Float>) = points.toList().zipWithNext { a, b ->
            drawLine(line, p(a.first, a.second + hop), p(b.first, b.second + hop), strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
        when (pose) {
            FloribaerPose.THUMB -> arm(50f to 39f, 38f to 50f, 44f to 60f).also { arm(50f to 39f, 64f to 45f, 74f to 34f, 74f to 27f) }
            FloribaerPose.THINK -> arm(50f to 39f, 38f to 50f, 50f to 57f).also { arm(50f to 39f, 63f to 48f, 57f to 36f) }
            FloribaerPose.CHEER -> for (side in listOf(-1f, 1f)) {
                val a = ((58.0 + side * wave * 1.6) * PI / 180).toFloat() // Winkel zur Senkrechten
                val elbow = p(cx + side * 9f, neckY + 3f - 7f * cos(a))
                val hand = p(cx + side * (18f + 4f * sin(a)), neckY - 14f - 3f * (phase - 0.5f) * side)
                drawLine(line, p(cx, neckY + 3f), elbow, strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(line, elbow, hand, strokeWidth = stroke.width, cap = StrokeCap.Round)
            }
        }
        // Beine, breit und fest
        val legSwing = 2f * (phase - 0.5f)
        drawLine(line, p(cx, hipY), p(cx - 11f - legSwing, 92f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(line, p(cx, hipY), p(cx + 11f + legSwing, 92f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        if (pose != FloribaerPose.CHEER) return@Canvas
        // Funkeln
        val spark = 1.2f + 1.4f * phase
        for ((sx, sy) in listOf(18f to 20f, 82f to 18f, 86f to 52f, 12f to 50f)) {
            drawLine(accent, p(sx - spark * 2, sy), p(sx + spark * 2, sy), strokeWidth = 1.4f * u, cap = StrokeCap.Round)
            drawLine(accent, p(sx, sy - spark * 2), p(sx, sy + spark * 2), strokeWidth = 1.4f * u, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun cheerPhase(): Float {
    val t by rememberInfiniteTransition(label = "floribaer").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "cheer",
    )
    return t
}

/** Nur der Kopf, als Symbol in der Leiste. Farbe wie ein Icon. */
@Composable
fun FloribaerHead(modifier: Modifier = Modifier, size: Dp = 24.dp) {
    val color = LocalContentColor.current
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 30f
        drawBearHead(color, 15f, 18.5f, u, 2.2f * u)
    }
}

/** Kopf mit Bärenohren, Augen und Lächeln. [u] ist die Größe einer Zeicheneinheit in Pixeln. */
private fun DrawScope.drawBearHead(line: Color, cx: Float, headY: Float, u: Float, width: Float) {
    fun p(x: Float, y: Float) = Offset(x * u, y * u)
    val stroke = Stroke(width = width, cap = StrokeCap.Round)
    drawCircle(line, 10f * u, p(cx, headY), style = stroke)
    drawCircle(line, 4.2f * u, p(cx - 9f, headY - 9f), style = stroke)
    drawCircle(line, 4.2f * u, p(cx + 9f, headY - 9f), style = stroke)
    drawCircle(line, 1.3f * u, p(cx - 3.6f, headY - 2f))
    drawCircle(line, 1.3f * u, p(cx + 3.6f, headY - 2f))
    drawArc(
        line, startAngle = 20f, sweepAngle = 140f, useCenter = false,
        topLeft = p(cx - 5f, headY - 1f), size = Size(10f * u, 8f * u), style = Stroke(width = 1.8f * u, cap = StrokeCap.Round),
    )
}
