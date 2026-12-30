package de.gymtracker.core.program

import de.gymtracker.core.i18n.tr

/**
 * Austauschformat für Pläne (JSON). Unabhängig von Datenbank-IDs, damit Pläne zwischen
 * Geräten und Installationen übertragbar sind. Übungen werden über `externalId` oder Name referenziert.
 */
data class ProgramFile(
    val formatVersion: Int = FORMAT_VERSION,
    val name: String,
    val goal: String,
    val notes: String = "",
    val focus: List<String> = emptyList(),
    val weeks: List<WeekFile>,
) {
    companion object {
        const val FORMAT_VERSION = 1
    }
}

data class WeekFile(val isDeload: Boolean = false, val notes: String = "", val days: List<DayFile>)

data class DayFile(val name: String, val exercises: List<PlannedExerciseFile>)

data class ExerciseRef(
    val externalId: String?,
    val name: String,
    val equipment: String,
    val primary: List<String>,
    val secondary: List<String>,
)

data class PlannedExerciseFile(
    val exercise: ExerciseRef,
    val supersetGroup: Int? = null,
    val progressionRule: String = "DOUBLE_PROGRESSION",
    val restSeconds: Int = 120,
    val notes: String = "",
    val sets: List<PlannedSetFile>,
    /** Zieldauer einer Cardioübung; sie hat keine Sätze. */
    val cardioMinutes: Int? = null,
)

data class PlannedSetFile(
    val setType: String = "WORKING",
    val repsMin: Int,
    val repsMax: Int,
    val targetRir: Int? = null,
    val targetWeightKg: Double? = null,
    val percentOf1Rm: Double? = null,
)

object ProgramFileValidator {

    /** Gibt eine Liste verständlicher Fehler zurück. Leer bedeutet gültig. */
    fun validate(file: ProgramFile): List<String> {
        val errors = mutableListOf<String>()
        if (file.formatVersion < 1 || file.formatVersion > ProgramFile.FORMAT_VERSION) {
            errors += tr("Nicht unterstützte Format-Version ${file.formatVersion}", "Unsupported format version ${file.formatVersion}")
        }
        if (file.name.isBlank()) errors += tr("Planname fehlt", "Plan name missing")
        if (file.weeks.isEmpty()) errors += tr("Plan enthält keine Woche", "Plan contains no week")
        file.weeks.forEachIndexed { w, week ->
            if (week.days.isEmpty()) errors += tr("Woche ${w + 1} enthält keinen Tag", "Week ${w + 1} contains no day")
            week.days.forEachIndexed { d, day ->
                if (day.name.isBlank()) errors += tr("Woche ${w + 1}, Tag ${d + 1}: Name fehlt", "Week ${w + 1}, day ${d + 1}: name missing")
                day.exercises.forEachIndexed { e, ex ->
                    val where = tr("Woche ${w + 1}, ${day.name.ifBlank { "Tag ${d + 1}" }}, Übung ${e + 1}", "Week ${w + 1}, ${day.name.ifBlank { "day ${d + 1}" }}, exercise ${e + 1}")
                    if (ex.exercise.name.isBlank()) errors += tr("$where: Übungsname fehlt", "$where: exercise name missing")
                    if (ex.restSeconds < 0 || ex.restSeconds > 3600) errors += tr("$where: Pause außerhalb 0..3600 s", "$where: rest outside 0..3600 s")
                    if (ex.cardioMinutes != null && ex.cardioMinutes !in PlanDefaults.CARDIO_MINUTES) errors += tr("$where: Cardio-Dauer außerhalb 1..600 min", "$where: cardio duration outside 1..600 min")
                    if (ex.sets.isEmpty() && ex.cardioMinutes == null) errors += tr("$where: keine Sätze", "$where: no sets")
                    ex.sets.forEachIndexed { s, set ->
                        if (set.repsMin < 1 || set.repsMax < set.repsMin || set.repsMax > 100) {
                            errors += tr("$where, Satz ${s + 1}: Wiederholungen ungültig (${set.repsMin}-${set.repsMax})", "$where, set ${s + 1}: invalid reps (${set.repsMin}-${set.repsMax})")
                        }
                        if (set.targetRir != null && set.targetRir !in 0..6) errors += tr("$where, Satz ${s + 1}: RIR muss 0..6 sein", "$where, set ${s + 1}: RIR must be 0..6")
                        if (set.targetWeightKg != null && set.targetWeightKg < 0) errors += tr("$where, Satz ${s + 1}: Gewicht negativ", "$where, set ${s + 1}: negative weight")
                        if (set.percentOf1Rm != null && set.percentOf1Rm !in 0.0..1.5) errors += tr("$where, Satz ${s + 1}: Prozent außerhalb 0..1.5", "$where, set ${s + 1}: percent outside 0..1.5")
                    }
                }
            }
        }
        return errors
    }
}
