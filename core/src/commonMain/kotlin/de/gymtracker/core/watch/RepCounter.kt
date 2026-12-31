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
    private class Rep(val startMs: Long, val endMs: Long, val peak: Double, val range: Double) {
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

    /** Gedrehter Winkel um die Hauptachse in rad, mit Anfang, weitestem und Rückkehrpunkt der laufenden Wiederholung. */
    private var angle = 0.0
    private var origin = 0.0
    private var far = 0.0
    private var farMs = 0L
    private var low = 0.0
    private var lowMs = 0L
    private var lastSwing = 0.0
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
        step(atMs, turn, dt, maxOf(MIN_TURN, envelope * SHARE_OF_PEAK))
    }

    /** Nach längerer Ruhe beginnt eine neue Bewegung, oft um eine andere Achse. Eine angefangene Drehung davor zählt nicht mit. */
    private fun forgetWhenStill(atMs: Long) {
        if (smooth.any { abs(it) > MIN_TURN }) movedMs = atMs
        if (atMs - movedMs < STILL_MS) return
        spread.fill(0.0)
        axis.fill(0.0)
        envelope = 0.0
        lastSwing = 0.0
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

    /**
     * Hin und zurück, gemessen als Winkel. Zittern dreht zwar schnell, kommt aber kaum vom Fleck: Eine Umkehr gilt erst,
     * wenn sich das Handgelenk dabei um [MIN_SWING] bewegt hat.
     */
    private fun step(atMs: Long, turn: Double, dt: Double, threshold: Double) {
        angle += turn * dt
        if (first == 0) {
            if (abs(turn) > threshold) begin(if (turn > 0) 1 else -1, atMs, angle, abs(turn))
            return
        }
        peak = maxOf(peak, abs(turn))
        val along = angle * first
        val swing = maxOf(MIN_SWING, lastSwing * SHARE_OF_SWING)
        if (!turned) {
            if (along > far) { far = along; farMs = atMs }
            val out = far - origin
            when {
                out >= swing && far - along >= swing -> { turned = true; low = along; lowMs = atMs; quietSince = -1 }
                // Nur gewackelt und dann in die andere Richtung los: Dort beginnt die Wiederholung.
                out < swing && far - along >= swing -> begin(-first, farMs, far * first, abs(turn))
                atMs - startMs > MAX_REP_MS -> first = 0
            }
            return
        }
        if (along < low) { low = along; lowMs = atMs }
        // Zurückgedreht: fertig, sobald die Bewegung kurz ruht oder wieder hinausgeht.
        if (abs(turn) > threshold / 2) quietSince = -1 else if (quietSince < 0) quietSince = atMs
        val again = along - low >= swing
        if (!again && (quietSince < 0 || atMs - quietSince < QUIET_MS)) return
        val end = if (again) lowMs else atMs
        if (end - startMs in MIN_REP_MS..MAX_REP_MS) {
            reps += Rep(startMs, end, peak, minOf(far - origin, far - low))
            count = countRun()
            lastSwing = far - low
        }
        val next = first
        first = 0
        if (again) begin(next, lowMs, low * next, abs(turn))
    }

    private fun begin(direction: Int, atMs: Long, from: Double, speed: Double) {
        first = direction
        turned = false
        startMs = atMs
        origin = from * direction
        far = origin
        farMs = atMs
        peak = speed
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

    /**
     * Länge der Folge ohne Ausreißer an beiden Enden, etwa das Greifen der Hantel. Teilwiederholungen, also kürzere Wege als
     * [FULL_RANGE] des üblichen Wegs, halten die Folge zusammen, zählen aber nicht.
     */
    private fun trim(run: List<Rep>): Int {
        if (run.size < MIN_RUN) return 0
        // Oberes Viertel statt Mitte: Viele Teilwiederholungen am Ende sollen den Maßstab nicht senken.
        // shortcut: sind mehr als drei Viertel eines Satzes halb, gelten die halben als voll.
        val full = run.map { it.range }.sorted()[run.size * 3 / 4] * FULL_RANGE
        // Auch die übliche Geschwindigkeit und Dauer kommen von den vollen.
        val whole = run.filter { it.range >= full }
        val typicalPeak = whole.map { it.peak }.sorted()[whole.size / 2]
        val typicalMs = whole.map { it.durationMs }.sorted()[whole.size / 2]
        fun fits(r: Rep) = r.peak in typicalPeak * 0.5..typicalPeak * 1.8 && r.durationMs in typicalMs * 4 / 10..typicalMs * 5 / 2
        return run.dropWhile { !fits(it) }.dropLastWhile { !fits(it) }.count { it.range >= full }
    }

    private companion object {
        const val SMOOTH_SECONDS = 0.12
        const val AXIS_SECONDS = 4.0
        const val ENVELOPE_SECONDS = 5.0

        /** Kleinere Drehungen (rad/s) sind Zittern. */
        const val MIN_TURN = 0.25
        const val SHARE_OF_PEAK = 0.35

        /** So weit (rad) muss sich das Handgelenk hin und wieder zurück drehen, rund 17 Grad. */
        const val MIN_SWING = 0.3

        /** Nach großen Bewegungen braucht es auch für die Umkehr mehr, das hält starkes Zittern heraus. */
        const val SHARE_OF_SWING = 0.3
        const val STILL_MS = 3_000L
        const val QUIET_MS = 120L
        const val MIN_REP_MS = 600L
        const val MAX_REP_MS = 12_000L
        const val MAX_GAP_MS = 4_000L
        const val MIN_RUN = 3
        const val FULL_RANGE = 0.7
    }
}
