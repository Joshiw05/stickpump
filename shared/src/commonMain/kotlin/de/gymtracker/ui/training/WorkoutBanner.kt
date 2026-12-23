package de.gymtracker.ui.training

import de.gymtracker.core.model.SetType
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.workout.RestTimerState
import de.gymtracker.data.db.entity.SessionFull

/**
 * Inhalt der laufenden Trainings-Benachrichtigung: aktuelle Übung, nächster Satz und (falls eine Pause läuft)
 * das Pausenende für den Countdown. Ohne Pause zählt die Benachrichtigung die Trainingszeit ab [startedAtMs] hoch.
 */
data class WorkoutBanner(
    val title: String,
    val text: String,
    val startedAtMs: Long,
    val restEndAtMs: Long?,
)

object WorkoutBanners {

    /** Baut den Inhalt aus der Session. Auswahl der Übung wie im Trainings-Screen ([WorkoutSelection]). */
    fun build(full: SessionFull, selectedId: Long?, rest: RestTimerState?, nowMs: Long, unit: WeightUnit): WorkoutBanner {
        val exercises = full.exercises.sortedBy { it.sessionExercise.position }
        val currentId = WorkoutSelection.resolve(
            order = exercises.map { it.sessionExercise.id },
            doneIds = exercises.filter(::isExerciseDone).map { it.sessionExercise.id }.toSet(),
            selected = selectedId,
        )
        val current = exercises.firstOrNull { it.sessionExercise.id == currentId }
        val title = current?.exercise?.name ?: full.session.name.ifBlank { "Training läuft" }
        val text = when {
            current == null -> "Noch keine Übung"
            else -> {
                val sets = current.sets.sortedBy { it.position }
                val next = sets.firstOrNull { !it.isCompleted }
                if (next == null) {
                    "Alle Sätze erledigt"
                } else {
                    val working = sets.filter { it.setType == SetType.WORKING }
                    val label = when (next.setType) {
                        SetType.WORKING -> "Satz ${working.indexOfFirst { it.id == next.id } + 1}/${working.size}"
                        SetType.WARMUP -> "Aufwärmsatz"
                        SetType.DROP -> "Drop-Satz"
                    }
                    val load = when {
                        next.weightKg > 0 && next.reps > 0 -> "${unit.display(next.weightKg)} ${unit.symbol} × ${next.reps}"
                        next.weightKg > 0 -> "${unit.display(next.weightKg)} ${unit.symbol}"
                        next.reps > 0 -> "${next.reps} Wdh."
                        else -> null
                    }
                    listOfNotNull(label, load).joinToString(" · ")
                }
            }
        }
        val restEnd = rest?.takeIf { !it.isFinished(nowMs) }?.endAtMs
        return WorkoutBanner(title, text, full.session.startedAt.toEpochMilliseconds(), restEnd)
    }
}
