package de.gymtracker.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.gymtracker.service.RestTimerService
import de.gymtracker.ui.training.WorkoutBanner
import javax.inject.Inject
import javax.inject.Singleton

/** Dünner Zugang zur Trainings-Benachrichtigung (Service), damit ViewModels ohne Context auskommen. */
@Singleton
class RestNotifier @Inject constructor(@ApplicationContext private val context: Context) {
    fun show(banner: WorkoutBanner) =
        RestTimerService.show(context, banner.title, banner.text, banner.startedAtMs, banner.restEndAtMs)

    fun stop() = RestTimerService.stop(context)
}
