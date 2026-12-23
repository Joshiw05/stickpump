package de.gymtracker.core.progression

import de.gymtracker.core.i18n.localDecimal
import de.gymtracker.core.gym.GymLoad
import de.gymtracker.core.gym.GymLoadSpec
import de.gymtracker.core.gym.StackSpec
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ProgressionRule
import de.gymtracker.core.workout.NumberInput
import kotlin.math.abs
import kotlin.math.ceil

/** Ein abgehakter Arbeitssatz aus dem Verlauf. */
data class PerformedSet(val weightKg: Double, val reps: Int, val rir: Int? = null)

/** Arbeitssätze einer Übung in einem abgeschlossenen Training, in Ausführungsreihenfolge. */
data class SessionPerformance(val sets: List<PerformedSet>)

/** Was der Plan für die Übung vorsieht. */
data class ProgressionTarget(
    val sets: Int,
    val repsMin: Int,
    val repsMax: Int,
    val targetRir: Int? = null,
) {
    init {
        require(sets >= 1) { "sets >= 1" }
        require(repsMin >= 1 && repsMax >= repsMin) { "reps range invalid" }
    }
}

/** Welche Gewichte an einem Gerät einstellbar sind. */
interface LoadGrid {
    fun up(weightKg: Double): Double
    fun down(weightKg: Double): Double
    fun snapDown(weightKg: Double): Double
    fun snapNearest(weightKg: Double): Double
}

/** Raster aus der Gym-Ausstattung (Scheiben, Kurzhanteln, Kabel, Stapel). */
class GymLoadGrid(
    private val equipment: Equipment,
    private val spec: GymLoadSpec,
    private val stack: StackSpec? = null,
) : LoadGrid {
    override fun up(weightKg: Double) = GymLoad.next(weightKg, equipment, spec, stack, up = true)
    override fun down(weightKg: Double) = GymLoad.next(weightKg, equipment, spec, stack, up = false)
    override fun snapDown(weightKg: Double) = GymLoad.snapDown(weightKg, equipment, spec, stack)
    override fun snapNearest(weightKg: Double) = GymLoad.snapNearest(weightKg, equipment, spec, stack)
}

enum class ProgressionAction { START, INCREASE_WEIGHT, INCREASE_REPS, HOLD, DECREASE_WEIGHT, DELOAD, REPEAT }

/**
 * Vorschlag für das nächste Training einer Übung.
 * `weightKg == 0` bedeutet: kein Gewicht bekannt (erstes Mal) oder Körpergewicht.
 */
data class Suggestion(
    val action: ProgressionAction,
    val weightKg: Double,
    /** Ziel-Wiederholungen je Arbeitssatz; Länge = Satzzahl. */
    val reps: List<Int>,
    val targetRir: Int?,
    /** Begründung auf Deutsch, für die Anzeige. */
    val reason: String,
    /** Geschätztes 1RM aus dem letzten Training (Epley, RIR eingerechnet), falls bestimmbar. */
    val estimated1RmKg: Double? = null,
) {
    val sets: Int get() = reps.size
}

/**
 * Regelbasierte Progression ("Smart Progression").
 *
 * Grundregeln je [ProgressionRule]:
 * - NONE: letztes Training wiederholen.
 * - LINEAR: Alle geplanten Sätze mit mindestens `repsMin` geschafft → eine Gewichtsstufe mehr.
 * - DOUBLE_PROGRESSION: Erst Wiederholungen bis `repsMax` steigern, dann Gewicht erhöhen und bei `repsMin` neu beginnen.
 * - RIR_AUTOREGULATED: Gewicht aus dem geschätzten 1RM des letzten Trainings für Ziel-Wdh. und Ziel-RIR berechnen.
 *
 * Zusätzliche "smarte" Regeln für alle außer NONE:
 * - RIR-Rückmeldung: deutlich zu schwer (RIR mehr als 1 unter Ziel) verhindert Steigerung,
 *   deutlich zu leicht (RIR 2 oder mehr über Ziel) erlaubt einen Doppelschritt.
 * - Zweimal in Folge unter `repsMin` beim selben Gewicht → eine Stufe zurück.
 * - Stagnation: drei Trainings ohne Anstieg des geschätzten 1RM bei gleichem oder höherem Gewicht → Deload (~90 %).
 * - Deload-Woche aus dem Plan: ~90 % Gewicht, halbe Satzzahl, 2 RIR mehr.
 * - Vorschläge fallen immer auf einstellbare Gewichte ([LoadGrid]).
 */
object ProgressionEngine {

    const val STALL_SESSIONS = 3
    private const val DELOAD_FACTOR = 0.9
    private const val MAX_AUTO_INCREASE = 1.10
    private const val MAX_AUTO_DECREASE = 0.85

    /**
     * @param history abgeschlossene Trainings dieser Übung, neuestes zuerst (nur Arbeitssätze).
     * @param deloadWeek die Plan-Woche ist als Deload markiert.
     */
    fun suggest(
        rule: ProgressionRule,
        target: ProgressionTarget,
        history: List<SessionPerformance>,
        grid: LoadGrid,
        deloadWeek: Boolean = false,
    ): Suggestion {
        val sessions = history.filter { it.sets.isNotEmpty() }
        val last = sessions.firstOrNull()
            ?: return Suggestion(
                ProgressionAction.START, 0.0, List(target.sets) { target.repsMin }, target.targetRir,
                "Erstes Mal: Wähle ein Gewicht, mit dem du ${range(target)} Wdh." + rirText(target.targetRir) + " schaffst.",
            )

        val work = workWeight(last)
        val e1rm = estimated1Rm(last, target.targetRir)

        if (deloadWeek) return deload(target, grid, work, e1rm, "Deload-Woche laut Plan")
        if (rule != ProgressionRule.NONE && isStalled(sessions, target.targetRir)) {
            return deload(
                target, grid, work, e1rm,
                "Seit $STALL_SESSIONS Trainings kein Fortschritt" + (e1rm?.let { " (geschätztes 1RM ${kg(it)})" } ?: ""),
            )
        }

        val atWork = last.sets.filter { abs(it.weightKg - work) < 1e-6 }
        if (rule == ProgressionRule.NONE) {
            return Suggestion(
                ProgressionAction.REPEAT, work, repeatReps(atWork, target), target.targetRir,
                "Keine automatische Steigerung eingestellt: letztes Training wiederholen.", e1rm,
            )
        }
        if (work <= 0.0) return bodyweight(target, atWork, e1rm)

        return when (rule) {
            ProgressionRule.LINEAR -> linear(target, sessions, atWork, work, grid, e1rm)
            ProgressionRule.DOUBLE_PROGRESSION -> double(target, sessions, atWork, work, grid, e1rm)
            ProgressionRule.RIR_AUTOREGULATED -> autoregulated(target, last, work, grid)
            ProgressionRule.NONE -> error("handled above")
        }
    }

    // Regeln

    private fun linear(
        t: ProgressionTarget, sessions: List<SessionPerformance>, atWork: List<PerformedSet>,
        work: Double, grid: LoadGrid, e1rm: Double?,
    ): Suggestion {
        val effort = effort(atWork, t.targetRir)
        return when {
            atWork.size < t.sets -> hold(t, work, repeatReps(atWork, t), e1rm, "Nur ${atWork.size} von ${t.sets} Sätzen mit ${kg(work)}: Gewicht halten.")
            atWork.any { it.reps < t.repsMin } -> missedMin(t, sessions, work, grid, e1rm)
            effort == Effort.TOO_HARD -> hold(t, work, repeatReps(atWork, t), e1rm, "Alle Sätze geschafft, aber näher am Versagen als geplant" + rirText(t.targetRir) + ": Gewicht halten.")
            else -> increase(t, work, grid, e1rm, effort == Effort.TOO_EASY, List(t.sets) { t.repsMin },
                "Alle ${t.sets} Sätze mit mindestens ${t.repsMin} Wdh. geschafft")
        }
    }

    private fun double(
        t: ProgressionTarget, sessions: List<SessionPerformance>, atWork: List<PerformedSet>,
        work: Double, grid: LoadGrid, e1rm: Double?,
    ): Suggestion {
        val effort = effort(atWork, t.targetRir)
        if (atWork.any { it.reps < t.repsMin }) return missedMin(t, sessions, work, grid, e1rm)
        val complete = atWork.size >= t.sets
        if (complete && atWork.take(t.sets).all { it.reps >= t.repsMax } && effort != Effort.TOO_HARD) {
            return increase(t, work, grid, e1rm, effort == Effort.TOO_EASY, List(t.sets) { t.repsMin },
                "Obergrenze von ${t.repsMax} Wdh. in allen ${t.sets} Sätzen erreicht")
        }
        if (effort == Effort.TOO_HARD) {
            return hold(t, work, repeatReps(atWork, t), e1rm,
                "Näher am Versagen als geplant" + rirText(t.targetRir) + ": gleiche Wiederholungen festigen.")
        }
        val reps = List(t.sets) { i ->
            val prev = atWork.getOrNull(i)?.reps ?: atWork.lastOrNull()?.reps ?: t.repsMin
            (prev + 1).coerceIn(t.repsMin, t.repsMax)
        }
        val why = if (!complete) "Nur ${atWork.size} von ${t.sets} Sätzen: erst alle Sätze, dann Wiederholungen steigern."
        else "Je Satz eine Wiederholung mehr, bis ${t.repsMax} Wdh. in allen Sätzen erreicht sind."
        return Suggestion(ProgressionAction.INCREASE_REPS, work, reps, t.targetRir, why, e1rm)
    }

    private fun autoregulated(t: ProgressionTarget, last: SessionPerformance, work: Double, grid: LoadGrid): Suggestion {
        val assumed = last.sets.all { it.rir == null }
        val rir = t.targetRir ?: 2
        val e1rm = estimated1Rm(last, rir)
            ?: return Suggestion(ProgressionAction.HOLD, work, List(t.sets) { t.repsMin }, t.targetRir, "Keine auswertbaren Sätze: Gewicht halten.")
        val reps = (t.repsMin + t.repsMax) / 2
        val raw = e1rm / (1.0 + (reps + rir) / 30.0)
        val capped = raw.coerceIn(work * MAX_AUTO_DECREASE, work * MAX_AUTO_INCREASE)
        val next = grid.snapNearest(capped)
        val action = when {
            next > work + 1e-6 -> ProgressionAction.INCREASE_WEIGHT
            next < work - 1e-6 -> ProgressionAction.DECREASE_WEIGHT
            else -> ProgressionAction.HOLD
        }
        val top = last.sets.maxBy { it.weightKg * (1.0 + (it.reps + (it.rir ?: rir)) / 30.0) }
        val reason = buildString {
            append("Letztes Mal ${kg(top.weightKg)} × ${top.reps}")
            append(if (top.rir != null) " @ RIR ${top.rir}" else "")
            append(" → geschätztes 1RM ${kg(e1rm)}. Für $reps Wdh. bei RIR $rir passen ${kg(next)}.")
            if (abs(capped - raw) > 1e-6) append(" Änderung auf höchstens ±10–15 % begrenzt.")
            if (assumed) append(" RIR nicht erfasst, RIR $rir angenommen.")
        }
        return Suggestion(action, next, List(t.sets) { reps }, t.targetRir, reason, e1rm)
    }

    private fun bodyweight(t: ProgressionTarget, atWork: List<PerformedSet>, e1rm: Double?): Suggestion {
        val done = atWork.size >= t.sets && atWork.take(t.sets).all { it.reps >= t.repsMax }
        return if (done) {
            Suggestion(ProgressionAction.HOLD, 0.0, List(t.sets) { t.repsMax }, t.targetRir,
                "Obergrenze erreicht: Zusatzgewicht oder eine schwerere Variante wählen.", e1rm)
        } else {
            val reps = List(t.sets) { i -> ((atWork.getOrNull(i) ?: atWork.lastOrNull())?.reps?.plus(1) ?: t.repsMin).coerceIn(t.repsMin, t.repsMax) }
            Suggestion(ProgressionAction.INCREASE_REPS, 0.0, reps, t.targetRir, "Ohne Zusatzgewicht: je Satz eine Wiederholung mehr.", e1rm)
        }
    }

    // Bausteine

    private fun increase(
        t: ProgressionTarget, work: Double, grid: LoadGrid, e1rm: Double?, doubleStep: Boolean,
        reps: List<Int>, why: String,
    ): Suggestion {
        val one = grid.up(work)
        val next = if (doubleStep) grid.up(one) else one
        if (next <= work + 1e-6) {
            return hold(t, work, List(t.sets) { t.repsMax }, e1rm, "$why, aber kein höheres Gewicht einstellbar: Wiederholungen bis ${t.repsMax} ausreizen.")
        }
        val text = "$why: ${kg(work)} → ${kg(next)}" + if (doubleStep) " (doppelter Schritt, deutlich mehr Reserve als geplant)." else "."
        return Suggestion(ProgressionAction.INCREASE_WEIGHT, next, reps, t.targetRir, text, e1rm)
    }

    private fun hold(t: ProgressionTarget, work: Double, reps: List<Int>, e1rm: Double?, why: String) =
        Suggestion(ProgressionAction.HOLD, work, reps, t.targetRir, why, e1rm)

    /** Mindestens ein Satz unter `repsMin`. Zweimal in Folge beim selben Gewicht → eine Stufe zurück. */
    private fun missedMin(t: ProgressionTarget, sessions: List<SessionPerformance>, work: Double, grid: LoadGrid, e1rm: Double?): Suggestion {
        val prev = sessions.getOrNull(1)
        val prevMissedSame = prev != null && abs(workWeight(prev) - work) < 1e-6 &&
            prev.sets.filter { abs(it.weightKg - work) < 1e-6 }.any { it.reps < t.repsMin }
        if (prevMissedSame) {
            val lower = grid.down(work)
            if (lower < work - 1e-6) {
                return Suggestion(ProgressionAction.DECREASE_WEIGHT, lower, List(t.sets) { t.repsMin }, t.targetRir,
                    "Zweimal in Folge unter ${t.repsMin} Wdh. mit ${kg(work)}: eine Stufe zurück auf ${kg(lower)}.", e1rm)
            }
        }
        return hold(t, work, List(t.sets) { t.repsMin }, e1rm, "Mindestens ein Satz unter ${t.repsMin} Wdh.: Gewicht halten und ${t.repsMin} Wdh. in allen Sätzen anpeilen.")
    }

    private fun deload(t: ProgressionTarget, grid: LoadGrid, work: Double, e1rm: Double?, why: String): Suggestion {
        val weight = if (work > 0) grid.snapDown(work * DELOAD_FACTOR).let { if (it >= work) grid.down(work) else it } else 0.0
        val sets = ceil(t.sets / 2.0).toInt().coerceAtLeast(1)
        val rir = ((t.targetRir ?: 2) + 2).coerceAtMost(6)
        val text = "$why: leichter trainieren (" + (if (work > 0) "${kg(weight)} statt ${kg(work)}, " else "") +
            "$sets statt ${t.sets} Sätze, RIR $rir), danach normal weiter."
        return Suggestion(ProgressionAction.DELOAD, weight, List(sets) { t.repsMin }, rir, text, e1rm)
    }

    private enum class Effort { TOO_HARD, OK, TOO_EASY }

    /** Bewertet die gemeldeten RIR gegen das Ziel. Ohne Ziel oder ohne Angaben gilt OK. */
    private fun effort(sets: List<PerformedSet>, targetRir: Int?): Effort {
        if (targetRir == null) return Effort.OK
        val rirs = sets.mapNotNull { it.rir }
        if (rirs.isEmpty()) return Effort.OK
        return when {
            rirs.any { it < targetRir - 1 } -> Effort.TOO_HARD
            rirs.size == sets.size && rirs.all { it >= targetRir + 2 } -> Effort.TOO_EASY
            else -> Effort.OK
        }
    }

    /** Arbeitsgewicht: häufigstes Gewicht, bei Gleichstand das höhere. */
    fun workWeight(s: SessionPerformance): Double =
        s.sets.groupingBy { it.weightKg }.eachCount().entries
            .maxWith(compareBy<Map.Entry<Double, Int>> { it.value }.thenBy { it.key }).key

    /** Bestes geschätztes 1RM (Epley mit Wdh. + RIR). Fehlender RIR zählt als `assumedRir` (sonst 0). */
    fun estimated1Rm(s: SessionPerformance, assumedRir: Int?): Double? =
        s.sets.filter { it.weightKg > 0 && it.reps > 0 }
            .maxOfOrNull { it.weightKg * (1.0 + (it.reps + (it.rir ?: assumedRir ?: 0)) / 30.0) }

    /**
     * Stagnation: In den letzten [STALL_SESSIONS] Trainings wurde nie weniger Gewicht als im Training davor genutzt
     * (also kein Deload dazwischen) und das geschätzte 1RM ist nicht gestiegen.
     */
    fun isStalled(sessions: List<SessionPerformance>, targetRir: Int?): Boolean {
        if (sessions.size <= STALL_SESSIONS) return false
        val window = sessions.take(STALL_SESSIONS + 1)
        val weights = window.map(::workWeight)
        if (weights.any { it <= 0 }) return false
        // Neuestes zuerst: jedes Training mindestens so schwer wie das ältere davor.
        if (weights.zipWithNext().any { (newer, older) -> newer < older - 1e-6 }) return false
        val baseline = estimated1Rm(window.last(), targetRir) ?: return false
        val recentBest = window.dropLast(1).mapNotNull { estimated1Rm(it, targetRir) }.maxOrNull() ?: return false
        return recentBest <= baseline + 1e-6
    }

    private fun repeatReps(atWork: List<PerformedSet>, t: ProgressionTarget): List<Int> =
        List(t.sets) { i -> ((atWork.getOrNull(i) ?: atWork.lastOrNull())?.reps ?: t.repsMin).coerceIn(t.repsMin, t.repsMax) }

    private fun range(t: ProgressionTarget) = if (t.repsMin == t.repsMax) "${t.repsMin}" else "${t.repsMin}–${t.repsMax}"
    private fun rirText(rir: Int?) = rir?.let { " (RIR $it)" } ?: ""
    internal fun kg(v: Double) = NumberInput.formatWeight(v).localDecimal() + " kg"
}
