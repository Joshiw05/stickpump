package de.gymtracker.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.gymtracker.service.RestTimerService
import javax.inject.Inject
import javax.inject.Singleton

/** Dünner Zugang zum Pausen-Service, damit ViewModels ohne Context auskommen. */
@Singleton
class RestNotifier @Inject constructor(@ApplicationContext private val context: Context) {
    fun start(endAtMs: Long) = RestTimerService.start(context, endAtMs)
    fun stop() = RestTimerService.stop(context)
}
