package de.gymtracker.data

import de.gymtracker.ui.training.WorkoutBanner

/** Zeigt das laufende Training und das Pausenende außerhalb der App an. */
interface RestNotifier {
    fun show(banner: WorkoutBanner)
    fun stop()
}
