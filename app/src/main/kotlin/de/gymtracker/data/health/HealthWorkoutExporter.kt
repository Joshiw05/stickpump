package de.gymtracker.data.health

import de.gymtracker.data.db.dao.SessionDao
import de.gymtracker.data.db.entity.WorkoutSessionEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Ergebnis eines Schreibvorgangs nach Health Connect. */
sealed interface WorkoutExportResult {
    data class Written(val count: Int) : WorkoutExportResult
    data object Disabled : WorkoutExportResult
    data object NoPermission : WorkoutExportResult
    data class NotAvailable(val availability: HcAvailability) : WorkoutExportResult
    data class Failed(val message: String) : WorkoutExportResult
}

/**
 * Schreibt beendete Trainings als Krafttraining-Einheit (ExerciseSessionRecord, Titel = Trainingsname)
 * nach Health Connect, wenn der Schalter an ist. Doppelte Einträge verhindert die clientRecordId
 * "stickpump-workout-<id>"; die Version ist das Trainingsende, ein nachträglich geändertes Ende wird übernommen.
 *
 * Beim ersten Einschalten werden die Trainings der letzten [BACKFILL_DAYS] Tage übertragen, danach alle,
 * die seit dem letzten erfolgreichen Schreiben beendet wurden.
 */
@Singleton
class HealthWorkoutExporter @Inject constructor(
    private val gateway: HealthConnectGateway,
    private val sessions: SessionDao,
    private val settings: HealthSettings,
) {
    suspend fun hasWritePermission(): Boolean {
        val p = gateway.workoutWritePermission ?: return false
        return gateway.availability() == HcAvailability.AVAILABLE && runCatching { p in gateway.grantedPermissions() }.getOrDefault(false)
    }

    /** Überträgt noch nicht geschriebene Trainings. Ohne Schalter oder Berechtigung passiert nichts. */
    suspend fun exportPending(now: Instant = Clock.System.now()): WorkoutExportResult {
        if (!settings.writeWorkouts.value) return WorkoutExportResult.Disabled
        val a = gateway.availability()
        if (a != HcAvailability.AVAILABLE) return WorkoutExportResult.NotAvailable(a)
        if (!hasWritePermission()) return WorkoutExportResult.NoPermission
        val since = settings.lastWorkoutExportMs?.let { Instant.fromEpochMilliseconds(it).minus(OVERLAP) }
            ?: now.minus(BACKFILL_DAYS.days)
        return try {
            val records = sessions.finishedSince(since).mapNotNull(::toRecord)
            gateway.writeWorkouts(records)
            settings.lastWorkoutExportMs = now.toEpochMilliseconds()
            WorkoutExportResult.Written(records.size)
        } catch (e: SecurityException) {
            WorkoutExportResult.NoPermission
        } catch (e: Exception) {
            WorkoutExportResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    companion object {
        const val BACKFILL_DAYS = 30L
        private val OVERLAP: Duration = 5.minutes

        fun clientRecordId(sessionId: Long) = "stickpump-workout-$sessionId"

        /** Health Connect verlangt Ende nach Start; leere Namen werden zu "Krafttraining". */
        fun toRecord(s: WorkoutSessionEntity): WorkoutRecord? {
            val end = s.endedAt ?: return null
            if (end <= s.startedAt) return null
            return WorkoutRecord(
                clientRecordId = clientRecordId(s.id),
                version = end.toEpochMilliseconds(),
                title = s.name.ifBlank { "Krafttraining" },
                start = s.startedAt,
                end = end,
                manualEntry = s.isBackfilled,
            )
        }
    }
}
