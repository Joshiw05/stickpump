package de.gymtracker.core.watch

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Zählt Wiederholungen aus der Drehung des Handgelenks (Gyroskop, rad/s). Eine Wiederholung ist eine Drehung hin und wieder
 * zurück um die Achse, um die sich der Arm gerade am meisten dreht. Welche das ist, hängt von Übung und Griff ab, darum
 * wird sie laufend neu bestimmt.
 *
 * Gezählt wird nur eine zusammenhängende Folge ab [MIN_RUN] Wiederholungen. Der Griff zur Hantel davor und der Blick auf
 * die Uhr danach fallen so meist heraus. Übungen mit ruhigem Handgelenk (Beinpresse) kann das Verfahren nicht erkennen.
 */
class RepCounter {
    private class Rep(val startMs: Long, val endMs: Long, val peak: Double) {
        val durationMs get() = endMs - startMs
    }

    private val reps = mutableListOf<Rep>()
    private var lastMs = -1L
    private val smooth = DoubleArray(3)

    /** Obere Hälfte der Kovarianz: xx, xy, xz, yy, yz, zz. */
    private val spread = DoubleArray(6)
    private val axis = DoubleArray(3)
    private var envelope = 0.0

    /** Richtung der ersten Hälfte (+1 oder -1), 0 = zwischen zwei Wiederholungen. */
    private var first = 0
    private var turned = false
    private var startMs = 0L
    private var peak = 0.0
    private var quietSince = -1L
    private var movedMs = 0L

    /** Wiederholungen der letzten zusammenhängenden Folge, 0 solange es keine gibt. */
    var count = 0
        private set

    fun add(atMs: Long, x: Double, y: Double, z: Double) {
        if (lastMs < 0) { lastMs = atMs; movedMs = atMs; return }
        val dt = (atMs - lastMs).coerceAtMost(200) / 1000.0
        if (dt <= 0) return
        lastMs = atMs
        val turn = project(x, y, z, dt)
        forgetWhenStill(atMs)
        envelope = maxOf(abs(turn), envelope * exp(-dt / ENVELOPE_SECONDS))
        step(atMs, turn, maxOf(MIN_TURN, envelope * SHARE_OF_PEAK))
    }

    /** Nach längerer Ruhe beginnt eine neue Bewegung, oft um eine andere Achse. Eine angefangene Drehung davor zählt nicht mit. */
    private fun forgetWhenStill(atMs: Long) {
        if (smooth.any { abs(it) > MIN_TURN }) movedMs = atMs
        if (atMs - movedMs < STILL_MS) return
        spread.fill(0.0)
        axis.fill(0.0)
        envelope = 0.0
        first = 0
    }

    /** Geglättete Drehung um die Hauptachse. */
    private fun project(x: Double, y: Double, z: Double, dt: Double): Double {
        val keep = exp(-dt / SMOOTH_SECONDS)
        smooth[0] = smooth[0] * keep + x * (1 - keep)
        smooth[1] = smooth[1] * keep + y * (1 - keep)
        smooth[2] = smooth[2] * keep + z * (1 - keep)
        val (a, b, c) = smooth
        val old = exp(-dt / AXIS_SECONDS)
        val fresh = doubleArrayOf(a * a, a * b, a * c, b * b, b * c, c * c)
        for (i in spread.indices) spread[i] = spread[i] * old + fresh[i] * (1 - old)
        if (axis.all { it == 0.0 }) {
            val length = sqrt(a * a + b * b + c * c)
            if (length < MIN_TURN) return 0.0
            for (i in 0..2) axis[i] = smooth[i] / length
        }
        // Ein Schritt Potenzmethode je Messwert genügt, die Achse ändert sich langsam. Das Vorzeichen bleibt dabei erhalten.
        val n0 = spread[0] * axis[0] + spread[1] * axis[1] + spread[2] * axis[2]
        val n1 = spread[1] * axis[0] + spread[3] * axis[1] + spread[4] * axis[2]
        val n2 = spread[2] * axis[0] + spread[4] * axis[1] + spread[5] * axis[2]
        val length = sqrt(n0 * n0 + n1 * n1 + n2 * n2)
        if (length > 1e-9) { axis[0] = n0 / length; axis[1] = n1 / length; axis[2] = n2 / length }
        return a * axis[0] + b * axis[1] + c * axis[2]
    }

    private fun step(atMs: Long, turn: Double, threshold: Double) {
        val direction = if (turn > threshold) 1 else if (turn < -threshold) -1 else 0
        if (first == 0) {
            if (direction != 0) { first = direction; turned = false; startMs = atMs; peak = abs(turn); quietSince = -1 }
            return
        }
        peak = maxOf(peak, abs(turn))
        if (!turned) {
            if (direction == -first) turned = true
            else if (atMs - startMs > MAX_REP_MS) first = 0
            return
        }
        // Zurückgedreht: fertig, sobald die Bewegung kurz ruht oder umkehrt. Ein Ruckler allein beendet sie nicht.
        val back = direction == first
        if (!back && abs(turn) > threshold / 2) { quietSince = -1; return }
        if (quietSince < 0) quietSince = atMs
        if (!back && atMs - quietSince < QUIET_MS) return
        if (atMs - startMs in MIN_REP_MS..MAX_REP_MS) {
            reps += Rep(startMs, atMs, peak)
            count = countRun()
        }
        first = 0
        if (back) step(atMs, turn, threshold)
    }

    private fun countRun(): Int {
        var end = reps.size
        while (end >= MIN_RUN) {
            var begin = end - 1
            while (begin > 0 && reps[begin].startMs - reps[begin - 1].endMs <= MAX_GAP_MS) begin--
            val run = trim(reps.subList(begin, end))
            if (run >= MIN_RUN) return run
            end = begin
        }
        return 0
    }

    /** Länge der Folge ohne Ausreißer an beiden Enden, etwa das Greifen der Hantel. */
    private fun trim(run: List<Rep>): Int {
        if (run.size < MIN_RUN) return 0
        val typicalPeak = run.map { it.peak }.sorted()[run.size / 2]
        val typicalMs = run.map { it.durationMs }.sorted()[run.size / 2]
        fun fits(r: Rep) = r.peak in typicalPeak * 0.5..typicalPeak * 1.8 && r.durationMs in typicalMs * 4 / 10..typicalMs * 5 / 2
        return run.dropWhile { !fits(it) }.dropLastWhile { !fits(it) }.size
    }

    private companion object {
        const val SMOOTH_SECONDS = 0.12
        const val AXIS_SECONDS = 4.0
        const val ENVELOPE_SECONDS = 5.0

        /** Kleinere Drehungen (rad/s) sind Zittern. */
        const val MIN_TURN = 0.25
        const val SHARE_OF_PEAK = 0.35
        const val STILL_MS = 3_000L
        const val QUIET_MS = 120L
        const val MIN_REP_MS = 600L
        const val MAX_REP_MS = 12_000L
        const val MAX_GAP_MS = 4_000L
        const val MIN_RUN = 3
    }
}
