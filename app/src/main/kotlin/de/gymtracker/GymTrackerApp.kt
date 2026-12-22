package de.gymtracker

import android.app.Application
import androidx.work.Configuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GymTrackerApp : Application(), Configuration.Provider {

    val graph by lazy { AndroidGraph(this) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = graph.backupScheduler.workManagerConfiguration()

    override fun onCreate() {
        super.onCreate()
        // Erster Start: Seed-Übungen importieren (läuft im Hintergrund, die UI beobachtet die DB).
        appScope.launch { graph.seeder.seedIfNeeded() }
        // Ohne Gym-Profil gäbe es kein Standard-Equipment, daher beim Start eines anlegen.
        appScope.launch { graph.gyms.ensureDefault() }
        // Health Connect: nur wenn schon freigegeben, im Hintergrund, Fehler bleiben still (Status steht in den Einstellungen).
        appScope.launch { runCatching { graph.healthSync.syncIfPermitted() } }
        // Trainings nach Health Connect schreiben (nur mit Schalter und Berechtigung); holt Ausstehendes nach.
        appScope.launch { runCatching { graph.healthWorkouts.exportPending() } }
        // Automatische Ordner-Sicherung planen und nach jedem beendeten Training anstoßen.
        // Fehler der Planung (z. B. WorkManager nicht verfügbar) dürfen den Start nicht stören.
        appScope.launch { runCatching { graph.backupScheduler.sync() } }
        appScope.launch {
            var wasRunning = false
            graph.workouts.observeRunning().collect { running ->
                if (wasRunning && running == null) {
                    runCatching { graph.backupScheduler.backupAfterWorkout() }
                    runCatching { graph.healthWorkouts.exportPending() }
                }
                wasRunning = running != null
            }
        }
    }
}
