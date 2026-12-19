package de.gymtracker.core.program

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
            errors += "Nicht unterstützte Format-Version ${file.formatVersion}"
        }
        if (file.name.isBlank()) errors += "Planname fehlt"
        if (file.weeks.isEmpty()) errors += "Plan enthält keine Woche"
        file.weeks.forEachIndexed { w, week ->
            if (week.days.isEmpty()) errors += "Woche ${w + 1} enthält keinen Tag"
            week.days.forEachIndexed { d, day ->
                if (day.name.isBlank()) errors += "Woche ${w + 1}, Tag ${d + 1}: Name fehlt"
                day.exercises.forEachIndexed { e, ex ->
                    val where = "Woche ${w + 1}, ${day.name.ifBlank { "Tag ${d + 1}" }}, Übung ${e + 1}"
                    if (ex.exercise.name.isBlank()) errors += "$where: Übungsname fehlt"
                    if (ex.restSeconds < 0 || ex.restSeconds > 3600) errors += "$where: Pause außerhalb 0..3600 s"
                    if (ex.sets.isEmpty()) errors += "$where: keine Sätze"
                    ex.sets.forEachIndexed { s, set ->
                        if (set.repsMin < 1 || set.repsMax < set.repsMin || set.repsMax > 100) {
                            errors += "$where, Satz ${s + 1}: Wiederholungen ungültig (${set.repsMin}-${set.repsMax})"
                        }
                        if (set.targetRir != null && set.targetRir !in 0..6) errors += "$where, Satz ${s + 1}: RIR muss 0..6 sein"
                        if (set.targetWeightKg != null && set.targetWeightKg < 0) errors += "$where, Satz ${s + 1}: Gewicht negativ"
                        if (set.percentOf1Rm != null && set.percentOf1Rm !in 0.0..1.5) errors += "$where, Satz ${s + 1}: Prozent außerhalb 0..1.5"
                    }
                }
            }
        }
        return errors
    }
}
