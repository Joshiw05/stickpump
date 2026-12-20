package de.gymtracker

import android.app.Application
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import de.gymtracker.data.backup.AutoBackupScheduler
import de.gymtracker.data.repo.WorkoutRepository
import de.gymtracker.data.repo.GymRepository
import de.gymtracker.data.seed.ExerciseSeeder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class GymTrackerApp : Application(), Configuration.Provider {

    @Inject lateinit var exerciseSeeder: ExerciseSeeder
    @Inject lateinit var gymRepository: GymRepository
    @Inject lateinit var healthSync: de.gymtracker.data.health.HealthSyncRepository
    @Inject lateinit var autoBackupScheduler: AutoBackupScheduler
    @Inject lateinit var workoutRepository: WorkoutRepository
    @Inject lateinit var healthWorkouts: de.gymtracker.data.health.HealthWorkoutExporter

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = autoBackupScheduler.workManagerConfiguration()

    override fun onCreate() {
        super.onCreate()
        // Erster Start: Seed-Übungen importieren (läuft im Hintergrund, die UI beobachtet die DB).
        appScope.launch { exerciseSeeder.seedIfNeeded() }
        // Ohne Gym-Profil gäbe es kein Standard-Equipment, daher beim Start eines anlegen.
        appScope.launch { gymRepository.ensureDefault() }
        // Health Connect: nur wenn schon freigegeben, im Hintergrund, Fehler bleiben still (Status steht in den Einstellungen).
        appScope.launch { runCatching { healthSync.syncIfPermitted() } }
        // Trainings nach Health Connect schreiben (nur mit Schalter und Berechtigung); holt Ausstehendes nach.
        appScope.launch { runCatching { healthWorkouts.exportPending() } }
        // Automatische Ordner-Sicherung planen und nach jedem beendeten Training anstoßen.
        // Fehler der Planung (z. B. WorkManager nicht verfügbar) dürfen den Start nicht stören.
        appScope.launch { runCatching { autoBackupScheduler.sync() } }
        appScope.launch {
            var wasRunning = false
            workoutRepository.observeRunning().collect { running ->
                if (wasRunning && running == null) {
                    runCatching { autoBackupScheduler.backupAfterWorkout() }
                    runCatching { healthWorkouts.exportPending() }
                }
                wasRunning = running != null
            }
        }
    }
}
