package de.gymtracker.data.backup

import android.content.Context
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/** Worker der automatischen Sicherung. Fehler landen im Store (Anzeige in den Einstellungen), kein Retry-Sturm. */
class AutoBackupWorker(
    context: Context,
    params: WorkerParameters,
    private val runner: AutoBackupRunner,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runner.run(force = inputData.getBoolean(KEY_FORCE, false))
        return Result.success()
    }

    companion object {
        const val KEY_FORCE = "force"
    }
}

/** Baut den Worker ohne hilt-work (zusätzliche Bibliothek) über einen Provider des Runners. */
@Singleton
class AutoBackupWorkerFactory @Inject constructor(private val runner: Provider<AutoBackupRunner>) : WorkerFactory() {
    override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters) =
        if (workerClassName == AutoBackupWorker::class.java.name) AutoBackupWorker(appContext, workerParameters, runner.get()) else null
}

/** Plant die periodische Sicherung und die entprellte Sicherung nach einem Training. */
@Singleton
class AutoBackupScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: AutoBackupStore,
    private val factory: AutoBackupWorkerFactory,
) {
    /** Aktualisiert die Planung passend zur Konfiguration (Ordner gesetzt: periodisch, sonst abbrechen). */
    fun sync() {
        val wm = workManager()
        val config = store.current
        if (config.folderUri == null) {
            wm.cancelUniqueWork(PERIODIC)
            wm.cancelUniqueWork(AFTER_WORKOUT)
            return
        }
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(config.interval.hours, TimeUnit.HOURS).build()
        // UPDATE: ein geändertes Intervall greift sofort, ohne die Laufzeit unnötig neu zu starten.
        wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    /** Sicherung kurz nach einem beendeten Training; mehrere Trainings hintereinander werden zusammengefasst. */
    fun backupAfterWorkout() {
        if (store.current.folderUri == null) return
        val request = OneTimeWorkRequestBuilder<AutoBackupWorker>()
            .setInitialDelay(AFTER_WORKOUT_DELAY_MIN, TimeUnit.MINUTES)
            .setInputData(Data.Builder().putBoolean(AutoBackupWorker.KEY_FORCE, true).build())
            .build()
        workManager().enqueueUniqueWork(AFTER_WORKOUT, ExistingWorkPolicy.REPLACE, request)
    }

    fun workManagerConfiguration(): Configuration = Configuration.Builder().setWorkerFactory(factory).build()

    private fun workManager() = WorkManager.getInstance(context)

    companion object {
        const val PERIODIC = "auto-backup-periodic"
        const val AFTER_WORKOUT = "auto-backup-after-workout"
        const val AFTER_WORKOUT_DELAY_MIN = 2L
    }
}
