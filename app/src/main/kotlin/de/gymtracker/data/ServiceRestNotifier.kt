package de.gymtracker.data

import android.content.Context
import de.gymtracker.service.RestTimerService
import de.gymtracker.ui.training.WorkoutBanner

fun RestNotifier(context: Context): RestNotifier = ServiceRestNotifier(context)

/** Dünner Zugang zur Trainings-Benachrichtigung (Service). */
private class ServiceRestNotifier(private val context: Context) : RestNotifier {
    override fun show(banner: WorkoutBanner) =
        RestTimerService.show(context, banner.title, banner.text, banner.startedAtMs, banner.restEndAtMs)

    override fun stop() = RestTimerService.stop(context)
}
