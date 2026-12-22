package de.gymtracker.data

import de.gymtracker.core.workout.RestTimerState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/** Was Bildschirm und Uhr über das laufende Training teilen, ohne dass es in der Datenbank steht. */
class LiveWorkout {
    /** Laufende Pause. */
    val rest = MutableStateFlow<RestTimerState?>(null)

    /** Session-Übungen, deren Sätze gerade außerhalb des Trainings-Bildschirms geändert wurden. */
    val changed = MutableSharedFlow<Long>(extraBufferCapacity = 64)
}
