package de.gymtracker

/** Prozessweiter Zustand, den Activity und Pausen-Service teilen. */
object AppState {
    /** true, solange die MainActivity sichtbar ist. Der Pausen-Service meldet das Pausenende nur im Hintergrund. */
    @Volatile
    var inForeground: Boolean = false

    /** Tipp auf die Trainings-Benachrichtigung: die Navigation öffnet das laufende Training und setzt das zurück. */
    val openWorkoutRequest = kotlinx.coroutines.flow.MutableStateFlow(false)
}
