package de.gymtracker.core.stats

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.model.Muscle

/** Ein abgeschlossener Arbeitssatz für einen Muskel; [weight] 1,0 primär, sonst der Sekundär-Faktor (Standard 0,5). */
data class RecoverySet(val muscle: Muscle, val weight: Double, val atMs: Long)

/** Erholungszustand je Muskel, vom schlechtesten ([FATIGUED]) bis "nicht trainiert". */
enum class RecoveryStatus(val label: String, val rank: Int) {
    FATIGUED(tr("ermüdet", "fatigued"), 3),
    RECOVERING(tr("teilweise erholt", "partially recovered"), 2),
    RECOVERED(tr("erholt", "recovered"), 1),
    UNTRAINED(tr("in 7 Tagen nicht trainiert", "not trained in 7 days"), 0),
}

data class MuscleRecovery(
    /** 0 = frisch, 1 = stark ermüdet (gekappt). */
    val fatigue: Double,
    val status: RecoveryStatus,
    /** Stunden, bis der Muskel voraussichtlich als erholt gilt; 0 wenn schon erholt. */
    val hoursUntilRecovered: Int,
)

/**
 * Einfaches, erklärbares Erholungsmodell (eigene Heuristik, keine wissenschaftliche Messung):
 * Jeder Arbeitssatz erzeugt Ermüdung in Höhe seines Gewichts (primär 1, sekundär 0,5), die linear über die
 * Erholungszeit des Muskels auf 0 fällt: große Muskeln 72 h, mittlere 60 h, kleine 48 h.
 * Die Summe wird auf [FULL_FATIGUE_SETS] normiert. Ab [FATIGUED_AT] gilt der Muskel als ermüdet, ab [RECOVERING_AT]
 * als teilweise erholt, darunter als erholt. Ohne Satz in den letzten [WINDOW_DAYS] Tagen: nicht trainiert.
 */
object Recovery {
    const val WINDOW_DAYS = 7
    const val FULL_FATIGUE_SETS = 6.0
    const val FATIGUED_AT = 0.5
    const val RECOVERING_AT = 0.15
    private const val HOUR_MS = 3_600_000L

    private val large = setOf(Muscle.QUADS, Muscle.HAMSTRINGS, Muscle.GLUTES, Muscle.LOWER_BACK, Muscle.CHEST, Muscle.LATS, Muscle.UPPER_BACK)
    private val medium = setOf(Muscle.TRAPS, Muscle.ADDUCTORS, Muscle.ABDUCTORS, Muscle.FRONT_DELTS)

    /** Erholungszeit in Stunden: große Muskeln erholen sich langsamer. */
    fun recoveryHours(m: Muscle): Double = when (m) {
        in large -> 72.0
        in medium -> 60.0
        else -> 48.0
    }

    /** Normierte Ermüdung eines Muskels zum Zeitpunkt [atMs]. */
    fun fatigue(muscle: Muscle, sets: List<RecoverySet>, atMs: Long): Double {
        val r = recoveryHours(muscle)
        val sum = sets.filter { it.muscle == muscle && it.atMs <= atMs }.sumOf { s ->
            val h = (atMs - s.atMs).toDouble() / HOUR_MS
            s.weight * (1.0 - h / r).coerceIn(0.0, 1.0)
        }
        return (sum / FULL_FATIGUE_SETS).coerceIn(0.0, 1.0)
    }

    fun status(fatigue: Double): RecoveryStatus = when {
        fatigue >= FATIGUED_AT -> RecoveryStatus.FATIGUED
        fatigue >= RECOVERING_AT -> RecoveryStatus.RECOVERING
        else -> RecoveryStatus.RECOVERED
    }

    /** Zustand aller Muskeln zum Zeitpunkt [nowMs]. Sätze in der Zukunft werden ignoriert. */
    fun compute(sets: List<RecoverySet>, nowMs: Long): Map<Muscle, MuscleRecovery> {
        val windowStart = nowMs - WINDOW_DAYS * 24 * HOUR_MS
        val recent = sets.filter { it.atMs in windowStart..nowMs && it.weight > 0.0 }
        val byMuscle = recent.groupBy { it.muscle }
        return Muscle.entries.associateWith { m ->
            val own = byMuscle[m]
            if (own.isNullOrEmpty()) {
                MuscleRecovery(0.0, RecoveryStatus.UNTRAINED, 0)
            } else {
                val f = fatigue(m, own, nowMs)
                var hours = 0
                while (hours < recoveryHours(m) && fatigue(m, own, nowMs + hours * HOUR_MS) >= RECOVERING_AT) hours++
                MuscleRecovery(f, status(f), hours)
            }
        }
    }
}
