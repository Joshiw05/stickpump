package de.gymtracker.core.stats

import de.gymtracker.core.model.Muscle
import kotlin.time.Instant

/** Geschätztes Einwiederholungsmaximum (Epley), RIR-korrigiert. */
object OneRepMax {
    /** Wiederholungen darüber gelten als zu ungenau für eine 1RM-Schätzung. */
    const val MAX_REPS = 12

    /** RIR zählt höchstens mit 4, damit "6+" die Schätzung nicht aufbläht. */
    private const val RIR_CAP = 4

    /**
     * `w · (1 + n/30)` mit n = Wiederholungen + RIR. Bei n = 1 ist das Gewicht selbst das Maximum.
     * Null bei Sätzen ohne Gewicht, ohne Wiederholungen oder mit mehr als [MAX_REPS] Wiederholungen.
     */
    fun estimate(weightKg: Double, reps: Int, rir: Int?): Double? {
        if (weightKg <= 0.0 || reps <= 0 || reps > MAX_REPS) return null
        val n = reps + (rir ?: 0).coerceIn(0, RIR_CAP)
        return if (n <= 1) weightKg else weightKg * (1.0 + n / 30.0)
    }
}

/** Ein abgeschlossener Arbeitssatz für Auswertungen. `key` identifiziert die Übung (z. B. Seed-ID). */
data class SetRecord(val key: String, val time: Instant, val weightKg: Double, val reps: Int, val rir: Int?)

enum class Sex { MALE, FEMALE }

/** Gruppe bestimmt, welcher Korrekturfaktor für Frauen gilt. */
enum class LiftGroup { UPPER, LOWER }

/**
 * Stärkestandard einer Übung: Schwellen für Level 1 bis n als Vielfaches des Körpergewichts (Männer-Referenz).
 * Daten kommen aus `assets/strength_standards.json` und sind frei editierbar.
 */
data class StrengthStandard(
    val key: String,
    val group: LiftGroup,
    val muscles: List<Muscle>,
    val thresholds: List<Double>,
    /** Nebenmuskeln: bekommen nur [StrengthLevels.SECONDARY_FACTOR] der Leistung angerechnet. */
    val secondary: List<Muscle> = emptyList(),
) {
    init {
        require(thresholds.isNotEmpty() && thresholds.zipWithNext().all { (a, b) -> a > 0 && a < b }) {
            "Schwellen müssen positiv und aufsteigend sein: $key"
        }
        require(muscles.isNotEmpty()) { "Mindestens ein Muskel: $key" }
    }
}

data class StrengthStandards(
    val levelNames: List<String>,
    val femaleFactor: Map<LiftGroup, Double>,
    val standards: List<StrengthStandard>,
) {
    init {
        require(standards.all { it.thresholds.size == levelNames.size }) { "Jede Übung braucht ${levelNames.size} Schwellen" }
    }

    val byKey: Map<String, StrengthStandard> = standards.associateBy { it.key }

    fun factor(group: LiftGroup, sex: Sex): Double = if (sex == Sex.FEMALE) femaleFactor[group] ?: 1.0 else 1.0
}

/**
 * Level 0 = unter der ersten Schwelle, Level n = alle n Schwellen erreicht.
 * `progress` (0..1) ist der Weg zur nächsten Schwelle. `nextKg` null im höchsten Level.
 */
data class LevelResult(
    val level: Int,
    val progress: Float,
    val currentKg: Double,
    val nextKg: Double?,
    /** Wahr, wenn ein höheres Level erreicht wurde, aber noch nicht in einem zweiten Training bestätigt ist. */
    val unconfirmed: Boolean = false,
) {
    /** Level inklusive Nachkommaanteil, z. B. 2.4. Dient zum Vergleichen und Einfärben. */
    val score: Double get() = level + progress.toDouble()
}

data class MuscleLevel(val result: LevelResult, val viaKey: String, val e1rmKg: Double)

object StrengthLevels {
    /** Für Level zählen nur Sätze bis zu dieser Wiederholungszahl, weil Epley darüber deutlich überschätzt. */
    const val LEVEL_MAX_REPS = 10

    /** Anteil der Leistung, der für Nebenmuskeln einer Übung zählt. */
    const val SECONDARY_FACTOR = 0.7

    /** Ab diesem Level (einschließlich) muss die Schwelle in zwei verschiedenen Trainings erreicht sein. */
    const val CONFIRM_FROM_LEVEL = 4

    fun level(standard: StrengthStandard, e1rmKg: Double, bodyWeightKg: Double, sex: Sex, standards: StrengthStandards): LevelResult {
        val f = standards.factor(standard.group, sex)
        val kg = standard.thresholds.map { it * bodyWeightKg * f }
        val reached = kg.count { e1rmKg >= it }
        if (reached == kg.size) return LevelResult(reached, 1f, kg.last(), null)
        val floor = if (reached == 0) 0.0 else kg[reached - 1]
        val ceiling = kg[reached]
        val progress = ((e1rmKg - floor) / (ceiling - floor)).coerceIn(0.0, 1.0).toFloat()
        return LevelResult(reached, progress, floor, ceiling)
    }

    /** Bestes geschätztes 1RM je Übung aus allen Sätzen. Sätze, die sich nicht schätzen lassen, zählen nicht. */
    fun bestE1rm(sets: List<SetRecord>): Map<String, Double> {
        val best = mutableMapOf<String, Double>()
        for (s in sets) {
            if (s.reps > LEVEL_MAX_REPS) continue
            val e = OneRepMax.estimate(s.weightKg, s.reps, s.rir) ?: continue
            if (e > (best[s.key] ?: 0.0)) best[s.key] = e
        }
        return best
    }

    /**
     * Zweitbestes geschätztes 1RM je Übung, gezählt je Training (gleicher Startzeitpunkt).
     * Übungen, die nur in einem Training vorkommen, fehlen.
     */
    fun confirmedE1rm(sets: List<SetRecord>): Map<String, Double> {
        val perSession = mutableMapOf<String, MutableMap<Instant, Double>>()
        for (s in sets) {
            if (s.reps > LEVEL_MAX_REPS) continue
            val e = OneRepMax.estimate(s.weightKg, s.reps, s.rir) ?: continue
            val m = perSession.getOrPut(s.key) { mutableMapOf() }
            if (e > (m[s.time] ?: 0.0)) m[s.time] = e
        }
        return perSession.mapNotNull { (k, m) ->
            m.values.sortedDescending().getOrNull(1)?.let { k to it }
        }.toMap()
    }

    /**
     * Level mit Bestätigungsregel: Ab [CONFIRM_FROM_LEVEL] zählt ein Level nur, wenn das zweitbeste Training
     * es ebenfalls erreicht. Sonst bleibt es am oberen Ende des letzten bestätigten Levels (`unconfirmed`).
     * `confirmedKg` null schaltet die Regel ab.
     */
    fun confirmedLevel(
        standard: StrengthStandard,
        e1rmKg: Double,
        confirmedKg: Double?,
        bodyWeightKg: Double,
        sex: Sex,
        standards: StrengthStandards,
    ): LevelResult {
        val raw = level(standard, e1rmKg, bodyWeightKg, sex, standards)
        val cap = CONFIRM_FROM_LEVEL - 1
        if (confirmedKg == null && raw.level <= cap) return raw
        val confirmed = confirmedKg?.let { level(standard, it, bodyWeightKg, sex, standards).level } ?: 0
        val allowed = maxOf(cap, confirmed)
        if (raw.level <= allowed) return raw
        val f = standards.factor(standard.group, sex)
        val kg = standard.thresholds.map { it * bodyWeightKg * f }
        return LevelResult(allowed, 1f, kg[allowed - 1], kg[allowed], unconfirmed = true)
    }

    /**
     * Level je Muskel: die beste (Level + Fortschritt) unter allen Übungen mit Standard,
     * die den Muskel anrechnen. Muskeln ohne passende Übung fehlen im Ergebnis.
     */
    fun muscleLevels(
        bestE1rm: Map<String, Double>,
        standards: StrengthStandards,
        bodyWeightKg: Double,
        sex: Sex,
        confirmedE1rm: Map<String, Double>? = null,
    ): Map<Muscle, MuscleLevel> {
        require(bodyWeightKg > 0) { "Körpergewicht muss positiv sein" }
        val out = mutableMapOf<Muscle, MuscleLevel>()
        for ((key, e1rm) in bestE1rm) {
            val st = standards.byKey[key] ?: continue
            val confirmed = confirmedE1rm?.let { it[key] ?: 0.0 }
            val primary = confirmedLevel(st, e1rm, confirmed, bodyWeightKg, sex, standards)
            val side = if (st.secondary.isEmpty()) null else
                confirmedLevel(st, e1rm * SECONDARY_FACTOR, confirmed?.times(SECONDARY_FACTOR), bodyWeightKg, sex, standards)
            fun credit(m: Muscle, result: LevelResult) {
                val cur = out[m]
                if (cur == null || result.score > cur.result.score) out[m] = MuscleLevel(result, key, e1rm)
            }
            st.muscles.forEach { credit(it, primary) }
            if (side != null) st.secondary.filter { it !in st.muscles }.forEach { credit(it, side) }
        }
        return out
    }
}
