package de.gymtracker.core.watch

import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Künstliche Bewegungen mit Rauschen. Echte Aufnahmen gibt es noch nicht, siehe `docs/UHR-PLAN.md`. */
class RepCounterTest {
    private class Motion(seed: Int = 1, private val hz: Int = 50, private val noise: Double = 0.06) {
        val counter = RepCounter()
        private val random = Random(seed)
        private var ms = 1_000L

        /** Drehung um [angle] rad in [seconds], sanft an- und abschwellend. */
        fun turn(axis: List<Double>, angle: Double, seconds: Double) = apply {
            val length = sqrt(axis.sumOf { it * it })
            val n = (seconds * hz).toInt()
            repeat(n) { i ->
                val speed = angle * PI / (2 * seconds) * sin(PI * (i + 0.5) / n)
                fun part(k: Int) = speed * axis[k] / length + (random.nextDouble() - 0.5) * 2 * noise
                counter.add(ms, part(0), part(1), part(2))
                ms += 1000 / hz
            }
        }

        /** Wie [turn], dazu starkes Zittern: [tremor] rad/s mit [shakes] Hin und Her pro Sekunde. */
        fun shaky(axis: List<Double>, angle: Double, seconds: Double, tremor: Double, shakes: Double) = apply {
            val length = sqrt(axis.sumOf { it * it })
            val n = (seconds * hz).toInt()
            repeat(n) { i ->
                val speed = angle * PI / (2 * seconds) * sin(PI * (i + 0.5) / n) + tremor * sin(2 * PI * shakes * i / hz)
                fun part(k: Int) = speed * axis[k] / length + (random.nextDouble() - 0.5) * 2 * noise
                counter.add(ms, part(0), part(1), part(2))
                ms += 1000 / hz
            }
        }

        fun rest(seconds: Double) = turn(listOf(1.0, 0.0, 0.0), 0.0, seconds)

        fun reps(n: Int, axis: List<Double> = listOf(1.0, 0.4, -0.2), angle: Double = 1.6, up: Double = 1.0, hold: Double = 0.2, down: Double = 1.6, pause: Double = 0.4) = apply {
            repeat(n) {
                val a = angle * (0.9 + random.nextDouble() * 0.2)
                turn(axis, a, up).rest(hold).turn(axis, -a, down).rest(pause)
            }
        }
    }

    @Test
    fun countsReps() {
        for (n in listOf(3, 5, 8, 12, 20)) for (seed in 1..5) assertEquals(n, Motion(seed).rest(2.0).reps(n).counter.count, "$n, $seed")
    }

    @Test
    fun anyAxisAndDirection() {
        val axes = listOf(listOf(0.0, 0.0, 1.0), listOf(-1.0, 1.0, 0.3), listOf(0.1, -1.0, 0.0))
        for (axis in axes) assertEquals(8, Motion().rest(1.0).reps(8, axis).counter.count, "$axis")
    }

    @Test
    fun slowFastAndSmallMovements() {
        assertEquals(6, Motion().reps(6, up = 2.0, hold = 1.0, down = 4.0, pause = 1.0).counter.count)
        assertEquals(15, Motion().reps(15, up = 0.5, hold = 0.0, down = 0.6, pause = 0.0).rest(0.5).counter.count)
        assertEquals(10, Motion().reps(10, angle = 0.6).counter.count)
    }

    /** Die letzten Wiederholungen werden langsamer und stocken. */
    @Test
    fun fatigue() {
        val m = Motion().reps(6)
        m.reps(2, up = 2.0).reps(2, up = 3.0, hold = 0.5)
        assertEquals(10, m.counter.count)
    }

    @Test
    fun ignoresGettingReadyAndLookingAtTheWatch() {
        val m = Motion().turn(listOf(0.2, 1.0, 0.5), 2.0, 0.5).turn(listOf(1.0, -0.3, 0.8), -1.2, 0.7).rest(5.0).reps(8)
        assertEquals(8, m.counter.count)
        m.rest(5.0).turn(listOf(0.0, 1.0, 0.0), 1.5, 0.5).rest(1.0).turn(listOf(0.0, 1.0, 0.0), -1.5, 0.5).rest(1.0)
        assertEquals(8, m.counter.count)
    }

    /** Erst zum Gerät gehen (schwingender Arm), dann der Satz. */
    @Test
    fun theLastRunCounts() = assertEquals(8, Motion().reps(20, listOf(0.0, 1.0, 0.0), angle = 0.8, up = 0.5, hold = 0.0, down = 0.5, pause = 0.0).rest(6.0).reps(8).counter.count)

    @Test
    fun stillnessAndTremorCountNothing() {
        assertEquals(0, Motion(noise = 0.15).rest(60.0).counter.count)
        assertTrue(Motion().reps(2).counter.count == 0)
    }

    /** Drücken: Der Unterarm kippt auf dem Hinweg und auf dem Rückweg je einmal hin und her und steht oben anders als unten. */
    @Test
    fun twoSwingsPerPressCountOnce() {
        val tilt = listOf(1.0, 0.2, 0.1)
        for (end in listOf(0.3, 0.5)) for (n in listOf(5, 8, 12)) for (seed in 1..5) {
            val m = Motion(seed).rest(2.0)
            repeat(n) {
                m.turn(tilt, 0.9, 0.5).turn(tilt, -0.9 + end, 0.5).rest(0.3)
                m.turn(tilt, 0.9 - end, 0.8).turn(tilt, -0.9, 0.8).rest(0.4)
            }
            assertEquals(n, m.rest(1.0).counter.count, "$n, $seed, $end")
        }
    }

    /** Wie oben, aber die Endstellung unterscheidet sich um eine andere Achse. */
    @Test
    fun twoSwingsWithTwistCountOnce() {
        val tilt = listOf(1.0, 0.0, 0.0)
        for (seed in 1..5) {
            val m = Motion(seed).rest(2.0)
            repeat(12) {
                m.turn(tilt, 0.9, 0.5).turn(listOf(-0.9, 0.4, 0.0), 0.985, 0.5).rest(0.3)
                m.turn(listOf(0.9, -0.4, 0.0), 0.985, 0.8).turn(tilt, -0.9, 0.8).rest(0.4)
            }
            assertEquals(12, m.rest(1.0).counter.count, "$seed")
        }
    }

    /** Die letzte Wiederholung geht nur noch zitternd hoch. */
    @Test
    fun tremorInTheLastRepCountsOnce() {
        val axis = listOf(1.0, 0.4, -0.2)
        for (tremor in listOf(1.0, 2.0, 3.0, 4.5)) for (shakes in listOf(2.0, 3.0, 4.0, 6.0, 8.0)) {
            // 4,5 rad/s bei 2 Hz sind 40 Grad hin und her, das ist von Teilwiederholungen nicht zu unterscheiden.
            if (tremor > 4 && shakes < 3) continue
            val m = Motion().reps(7).shaky(axis, 1.6, 4.0, tremor, shakes).rest(0.2).shaky(axis, -1.6, 2.0, tremor / 2, shakes).rest(1.0)
            assertEquals(8, m.counter.count, "$tremor rad/s, $shakes Hz")
        }
    }

    /** Zittern an Ort und Stelle, etwa beim Halten, ist keine Wiederholung. */
    @Test
    fun tremorWhileHoldingCountsNothing() {
        for (tremor in listOf(1.0, 2.0, 3.0)) for (shakes in listOf(2.0, 3.0, 5.0)) {
            val m = Motion().reps(5).shaky(listOf(1.0, 0.4, -0.2), 0.0, 8.0, tremor, shakes).rest(1.0)
            assertEquals(5, m.counter.count, "$tremor rad/s, $shakes Hz")
        }
    }

    /** Halbe Wiederholungen zählen nicht, ob zwischendurch oder am Ende. */
    @Test
    fun partialRepsDoNotCount() {
        for (seed in 1..5) {
            assertEquals(8, Motion(seed).reps(8).reps(3, angle = 0.8).rest(1.0).counter.count, "$seed Ende")
            assertEquals(6, Motion(seed).reps(3).reps(1, angle = 0.8).reps(3).counter.count, "$seed Mitte")
            assertEquals(5, Motion(seed).reps(5).reps(8, angle = 0.7).rest(1.0).counter.count, "$seed viele")
        }
    }

    @Test
    fun unevenSampling() {
        assertEquals(8, Motion(hz = 25).reps(8).counter.count)
        assertEquals(8, Motion(hz = 100).reps(8).counter.count)
    }
}
