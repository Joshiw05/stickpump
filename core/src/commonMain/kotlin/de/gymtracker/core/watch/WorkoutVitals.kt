package de.gymtracker.core.watch

import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/**
 * Pulsverlauf eines Trainings im festen Abstand von [stepSeconds] ab Trainingsbeginn. 0 bedeutet Lücke: kein Messwert,
 * etwa weil die Uhr locker saß. [kcal] ist die Schätzung der Uhr einschließlich
 * Grundumsatz (Health Services liefert nur diesen Wert), null wenn sie keine liefert. Nicht aufs Kalorienziel anrechnen: Das enthält beides schon.
 */
@Serializable
data class WorkoutVitals(val stepSeconds: Int, val bpm: List<Int>, val kcal: Double? = null) {
    private val measured get() = bpm.filter { it > 0 }
    val averageBpm: Int? get() = measured.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
    val maxBpm: Int? get() = measured.maxOrNull()
    val isEmpty: Boolean get() = measured.isEmpty() && (kcal ?: 0.0) <= 0.0

    companion object {
        const val STEP_SECONDS = 5

        /** Längstes aufgezeichnetes Training. Deckelt die Datenmenge, falls das Beenden vergessen wurde. */
        const val MAX_SAMPLES = 4 * 3600 / STEP_SECONDS

        /** Plausibler Bereich; alles andere sind Messfehler. */
        val VALID_BPM = 25..240
    }
}

/** Sammelt Messwerte auf der Uhr. Mehrere Werte im selben Abschnitt werden gemittelt. */
class VitalsRecorder(private val startedAtMs: Long, initial: WorkoutVitals? = null) {
    private val done = initial?.bpm.orEmpty().toMutableList()
    private var bucket = -1
    private var sum = 0
    private var count = 0

    /** Kalorien der laufenden Messung kommen zu denen vor einem Neustart der Uhr-App dazu. */
    private val kcalBefore = initial?.kcal
    private var kcal: Double? = null

    fun heartRate(atMs: Long, bpm: Double) {
        val index = ((atMs - startedAtMs) / 1000 / WorkoutVitals.STEP_SECONDS).toInt()
        val value = bpm.roundToInt()
        if (atMs < startedAtMs || index >= WorkoutVitals.MAX_SAMPLES || value !in WorkoutVitals.VALID_BPM) return
        if (index != bucket) {
            flush()
            bucket = index
        }
        sum += value
        count++
    }

    fun calories(total: Double) {
        if (total.isFinite() && total >= 0) kcal = total
    }

    private fun MutableList<Int>.closeStep() {
        if (count == 0) return
        while (size <= bucket) add(0)
        this[bucket] = (sum.toDouble() / count).roundToInt()
    }

    private fun flush() {
        done.closeStep()
        sum = 0
        count = 0
    }

    /** Stand bis jetzt. Der laufende Abschnitt zählt mit, sammelt aber weiter. */
    fun snapshot(): WorkoutVitals {
        val all = done.toMutableList().also { it.closeStep() }
        val total = if (kcal == null && kcalBefore == null) null else (kcal ?: 0.0) + (kcalBefore ?: 0.0)
        return WorkoutVitals(WorkoutVitals.STEP_SECONDS, all, total)
    }
}
