package de.gymtracker.core.dock

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Form der Auswahl im Dock: eine Pille, die beim Queren des Plus-Knopfs um ihn herumfließt. */
object DockShape {
    /** So weit neben dem Knopf (in Radien) beginnt die Wölbung. */
    private const val SPREAD = 1.5f

    /** Tab, der dem Finger am nächsten liegt. */
    fun nearest(centers: List<Float>, x: Float): Int = centers.indices.minByOrNull { abs(centers[it] - x) } ?: -1

    /** 1 = Pille sitzt auf dem Knopf, 0 = sie steht auf einem Tab ([reach] = Abstand zum nächsten Tab). */
    fun strength(distance: Float, reach: Float): Float {
        if (reach <= 0f) return 0f
        val t = (1f - abs(distance) / reach).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }

    /**
     * Umriss der Pille als x, y, x, y, ... Über dem Kreis ([holeX], [holeY], [radius]) weicht die obere
     * Hälfte nach oben und die untere nach unten aus. x bleibt gleich, dadurch schließt sich der Ring stetig mit der Bewegung.
     */
    fun outline(
        cx: Float, cy: Float, width: Float, height: Float,
        holeX: Float = 0f, holeY: Float = 0f, radius: Float = 0f, steps: Int = 24,
    ): FloatArray {
        val r = height / 2
        val straight = (width / 2 - r).coerceAtLeast(0f)
        val points = ArrayList<Float>(steps * 8)
        fun add(x: Float, y: Float) {
            val t = if (radius <= 0f) 1f else ((x - holeX) / (radius * SPREAD)).let { (it * it).coerceAtMost(1f) }
            val bulge = radius * (1 - t)
            val dy = y - holeY
            points += x
            points += if (bulge == 0f) y else holeY + (if (dy < 0) -1 else 1) * sqrt(dy * dy + bulge * bulge)
        }
        // Oben nach rechts, rechter Bogen, unten nach links, linker Bogen.
        for (i in 0 until steps) add(cx - straight + 2 * straight * i / steps, cy - r)
        for (i in 0 until steps) (-PI / 2 + PI * i / steps).let { add(cx + straight + r * cos(it).toFloat(), cy + r * sin(it).toFloat()) }
        for (i in 0 until steps) add(cx + straight - 2 * straight * i / steps, cy + r)
        for (i in 0 until steps) (PI / 2 + PI * i / steps).let { add(cx - straight + r * cos(it).toFloat(), cy + r * sin(it).toFloat()) }
        return points.toFloatArray()
    }
}
