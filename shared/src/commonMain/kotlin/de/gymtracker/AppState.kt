package de.gymtracker

/** Prozessweiter Zustand, den Activity und Pausen-Service teilen. */
object AppState {
    /** true, solange die MainActivity sichtbar ist. Der Pausen-Service meldet das Pausenende nur im Hintergrund. */
    @kotlin.concurrent.Volatile
    var inForeground: Boolean = false

    /** Tipp auf die Trainings-Benachrichtigung: die Navigation öffnet das laufende Training und setzt das zurück. */
    val openWorkoutRequest = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** Nach dem Onboarding ("Selbst bauen"): die Navigation öffnet diesen Plan im Editor und setzt das zurück. */
    val openProgramRequest = kotlinx.coroutines.flow.MutableStateFlow<Long?>(null)

    /** Eine von außen geöffnete Plandatei (.stickpump): die Navigation öffnet "Pläne", dort erscheint die Import-Vorschau. */
    val incomingPlan = kotlinx.coroutines.flow.MutableStateFlow<de.gymtracker.ui.common.PickedFile?>(null)
}
