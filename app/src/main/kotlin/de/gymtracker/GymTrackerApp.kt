package de.gymtracker

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import de.gymtracker.data.repo.GymRepository
import de.gymtracker.data.seed.ExerciseSeeder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class GymTrackerApp : Application() {

    @Inject lateinit var exerciseSeeder: ExerciseSeeder
    @Inject lateinit var gymRepository: GymRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Erster Start: Seed-Übungen importieren (läuft im Hintergrund, die UI beobachtet die DB).
        appScope.launch { exerciseSeeder.seedIfNeeded() }
        // Ohne Gym-Profil gäbe es kein Standard-Equipment, daher beim Start eines anlegen.
        appScope.launch { gymRepository.ensureDefault() }
    }
}
