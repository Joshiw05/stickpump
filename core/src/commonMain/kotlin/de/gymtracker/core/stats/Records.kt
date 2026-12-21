package de.gymtracker.core.stats

import de.gymtracker.core.model.SetType
import kotlin.math.abs
import kotlin.time.Instant

/** Arten persönlicher Rekorde je Übung. */
enum class RecordType {
    /** Bestes geschätztes 1RM (Epley, RIR-korrigiert, siehe [OneRepMax]). */
    E1RM,

    /** Schwerstes Gewicht in einem Arbeitssatz. */
    WEIGHT,

    /** Meiste Wiederholungen mit genau diesem Gewicht (auch Körpergewicht = 0 kg). */
    REPS_AT_WEIGHT,

    /** Größtes Satzvolumen (Gewicht × Wiederholungen) in einem einzelnen Satz. */
    SET_VOLUME,
}

/**
 * Ein abgeschlossener Satz einer Übung für die Rekordsuche. `id` ist die Satz-ID, `key` die Übung.
 * Nur [SetType.WORKING] zählt; Aufwärm- und Drop-Sätze werden ignoriert.
 */
data class RecordSet(
    val id: Long,
    val key: Long,
    val time: Instant,
    val weightKg: Double,
    val reps: Int,
    val rir: Int?,
    val setType: SetType = SetType.WORKING,
)

/**
 * Ein neuer Rekord: [value] ist der neue Bestwert (kg, Wdh. oder kg·Wdh.), [previous] der alte.
 * Bei [RecordType.REPS_AT_WEIGHT] steht das Gewicht in [weightKg].
 */
data class PersonalRecord(
    val type: RecordType,
    val setId: Long,
    val key: Long,
    val time: Instant,
    val weightKg: Double,
    val reps: Int,
    val value: Double,
    val previous: Double,
)

/**
 * Erkennt persönliche Rekorde. Ein Rekord braucht einen Vorwert: Der allererste Satz einer Übung ist
 * kein Rekord, und ein Gewicht, das noch nie bewegt wurde, ergibt keinen Wiederholungsrekord (dafür
 * zählt es als Gewichtsrekord, wenn es schwerer ist als alles davor). Gleichstand ist kein Rekord.
 */
object Records {
    private const val EPS = 1e-6

    /** Gewichte gelten als gleich, wenn sie sich um weniger als 1 g unterscheiden (Rundung kg/lb). */
    private const val WEIGHT_EPS = 0.001

    private fun counts(s: RecordSet) = s.setType == SetType.WORKING && s.reps > 0 && s.weightKg >= 0.0

    /** Laufende Bestwerte einer Übung. */
    private class Best {
        var e1rm: Double? = null
        var weight: Double? = null
        var volume: Double? = null
        val repsAtWeight = mutableListOf<Pair<Double, Int>>()

        fun repsAt(w: Double): Int? = repsAtWeight.firstOrNull { abs(it.first - w) < WEIGHT_EPS }?.second

        fun check(s: RecordSet): List<PersonalRecord> {
            val out = mutableListOf<PersonalRecord>()
            fun rec(type: RecordType, value: Double, prev: Double) =
                out.add(PersonalRecord(type, s.id, s.key, s.time, s.weightKg, s.reps, value, prev))

            val e = OneRepMax.estimate(s.weightKg, s.reps, s.rir)
            if (e != null) e1rm?.let { if (e > it + EPS) rec(RecordType.E1RM, e, it) }
            if (s.weightKg > 0) weight?.let { if (s.weightKg > it + EPS) rec(RecordType.WEIGHT, s.weightKg, it) }
            repsAt(s.weightKg)?.let { if (s.reps > it) rec(RecordType.REPS_AT_WEIGHT, s.reps.toDouble(), it.toDouble()) }
            val v = s.weightKg * s.reps
            if (v > 0) volume?.let { if (v > it + EPS) rec(RecordType.SET_VOLUME, v, it) }
            return out
        }

        fun add(s: RecordSet) {
            OneRepMax.estimate(s.weightKg, s.reps, s.rir)?.let { e -> if (e > (e1rm ?: 0.0)) e1rm = e }
            if (s.weightKg > 0 && s.weightKg > (weight ?: 0.0)) weight = s.weightKg
            val v = s.weightKg * s.reps
            if (v > 0 && v > (volume ?: 0.0)) volume = v
            val i = repsAtWeight.indexOfFirst { abs(it.first - s.weightKg) < WEIGHT_EPS }
            if (i < 0) repsAtWeight.add(s.weightKg to s.reps)
            else if (s.reps > repsAtWeight[i].second) repsAtWeight[i] = s.weightKg to s.reps
        }
    }

    /**
     * Rekorde, die [candidate] gegenüber [earlier] aufstellt. [earlier] enthält alle früheren Sätze
     * derselben Übung (Reihenfolge egal). Leer, wenn der Kandidat nicht zählt.
     */
    fun detect(earlier: List<RecordSet>, candidate: RecordSet): List<PersonalRecord> {
        if (!counts(candidate)) return emptyList()
        val best = Best()
        earlier.filter { it.key == candidate.key && counts(it) }.forEach(best::add)
        return best.check(candidate)
    }

    /**
     * Alle Rekorde aus einer Historie, neueste zuerst. [sets] muss chronologisch sortiert sein
     * (älteste zuerst; innerhalb einer Session nach Satzreihenfolge). Übungen werden getrennt ausgewertet.
     */
    fun feed(sets: List<RecordSet>): List<PersonalRecord> {
        val bests = mutableMapOf<Long, Best>()
        val out = mutableListOf<PersonalRecord>()
        for (s in sets) {
            if (!counts(s)) continue
            val best = bests.getOrPut(s.key) { Best() }
            out += best.check(s)
            best.add(s)
        }
        return out.asReversed().toList()
    }

    /** Rekordarten je Satz-ID; praktisch für Markierungen in der Satztabelle. */
    fun bySet(records: List<PersonalRecord>): Map<Long, Set<RecordType>> =
        records.groupBy { it.setId }.mapValues { (_, r) -> r.map { it.type }.toSet() }
}
