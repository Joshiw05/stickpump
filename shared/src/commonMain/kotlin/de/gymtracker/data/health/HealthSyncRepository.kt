package de.gymtracker.data.health

import de.gymtracker.core.health.Steps
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.health.BodyMetrics
import de.gymtracker.data.KeyValueStore
import de.gymtracker.data.db.dao.BodyMetricDao
import de.gymtracker.data.db.entity.BodyMetricEntity
import de.gymtracker.data.db.entity.MetricSource
import de.gymtracker.data.stats.ProfileStore
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Ergebnis eines Sync-Laufs. */
sealed interface SyncResult {
    data class Success(val imported: Int, val adoptedWeight: Boolean) : SyncResult
    data object NoPermission : SyncResult
    data class NotAvailable(val availability: HcAvailability) : SyncResult
    data class Failed(val message: String) : SyncResult
}

/** Einstellungen zum Gesundheitsdienst (eigene Datei "health", bewusst nicht Teil der Sicherung). */
class HealthSettings(private val prefs: KeyValueStore) {
    private val _adoptWeight = MutableStateFlow(prefs.getBoolean(KEY_ADOPT, true))
    val adoptWeight: StateFlow<Boolean> = _adoptWeight.asStateFlow()
    private val _lastSync = MutableStateFlow(prefs.getLong(KEY_LAST_SYNC, 0L).takeIf { it > 0 })
    val lastSyncMs: StateFlow<Long?> = _lastSync.asStateFlow()

    /** Beendete Trainings nach Health Connect schreiben. Standard aus. */
    private val _writeWorkouts = MutableStateFlow(prefs.getBoolean(KEY_WRITE_WORKOUTS, false))
    val writeWorkouts: StateFlow<Boolean> = _writeWorkouts.asStateFlow()

    fun setWriteWorkouts(on: Boolean) {
        prefs.edit { putBoolean(KEY_WRITE_WORKOUTS, on) }
        _writeWorkouts.value = on
    }

    /** Zeitpunkt des letzten erfolgreichen Schreibens von Trainings; null = noch nie. */
    var lastWorkoutExportMs: Long?
        get() = prefs.getLong(KEY_LAST_WORKOUT_EXPORT, 0L).takeIf { it > 0 }
        set(v) { prefs.edit { putLong(KEY_LAST_WORKOUT_EXPORT, v ?: 0L) } }

    private val _stepsGoal = MutableStateFlow(Steps.clampGoal(prefs.getInt(KEY_STEPS_GOAL, Steps.DEFAULT_GOAL)))
    /** Tagesziel für Schritte; die App zählt nicht selbst, das Ziel dient nur der Anzeige. */
    val stepsGoal: StateFlow<Int> = _stepsGoal.asStateFlow()

    fun setStepsGoal(goal: Int) {
        val v = Steps.clampGoal(goal)
        prefs.edit { putInt(KEY_STEPS_GOAL, v) }
        _stepsGoal.value = v
    }

    fun setAdoptWeight(on: Boolean) {
        prefs.edit { putBoolean(KEY_ADOPT, on) }
        _adoptWeight.value = on
    }

    /** Gesamter Verlauf wurde mit Verlaufs-Berechtigung einmal gelesen. */
    var fullHistoryDone: Boolean
        get() = prefs.getBoolean(KEY_FULL_HISTORY, false)
        set(v) { prefs.edit { putBoolean(KEY_FULL_HISTORY, v) } }

    fun setLastSync(ms: Long?) {
        prefs.edit { putLong(KEY_LAST_SYNC, ms ?: 0L) }
        _lastSync.value = ms
    }

    companion object {
        const val PREFS = "health"
        private const val KEY_ADOPT = "adoptWeight"
        private const val KEY_LAST_SYNC = "lastSyncMs"
        private const val KEY_FULL_HISTORY = "fullHistoryDone"
        private const val KEY_STEPS_GOAL = "stepsGoal"
        private const val KEY_WRITE_WORKOUTS = "writeWorkouts"
        private const val KEY_LAST_WORKOUT_EXPORT = "lastWorkoutExportMs"
    }
}

/**
 * Liest Gewicht und Körperfett aus dem Gesundheitsdienst in die lokale Tabelle `body_metric`.
 * Inkrementell: beim ersten Mal 365 Tage, danach seit dem letzten Sync mit Überlappung; Duplikate verhindert die `externalId`.
 */
class HealthSyncRepository(
    private val gateway: HealthGateway,
    private val dao: BodyMetricDao,
    private val settings: HealthSettings,
    private val profile: ProfileStore,
) {
    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    fun availability(): HcAvailability = gateway.availability()
    /** Angefragte Berechtigungen: Gewicht, Körperfett, Körperzusammensetzung, Schritte und (falls verfügbar) der gesamte Verlauf. */
    val requiredPermissions: Set<String> get() = gateway.permissions + gateway.compositionPermissions + listOfNotNull(gateway.historyPermission, gateway.stepsPermission)

    /** Alles, was die App nutzen kann: Lesen, Verlauf und Trainings schreiben (für Onboarding und den Schreib-Schalter). */
    val allPermissions: Set<String> get() = requiredPermissions + listOfNotNull(gateway.workoutWritePermission)

    /** Verlaufs-Berechtigung verfügbar, aber noch nicht erteilt (dann nur 30 Tage lesbar). */
    suspend fun historyMissing(): Boolean {
        val h = gateway.historyPermission ?: return false
        return runCatching { h !in gateway.grantedPermissions() }.getOrDefault(false)
    }

    /** Mindestens eine Berechtigung vorhanden (z. B. nur Gewicht freigegeben). */
    suspend fun hasAnyPermission(): Boolean =
        availability() == HcAvailability.AVAILABLE && runCatching { gateway.grantedPermissions().any { it in gateway.permissions } }.getOrDefault(false)

    /** Fehlen Berechtigungen für die Körperzusammensetzung (Magermasse, Knochen, Wasser, Grundumsatz)? */
    suspend fun compositionMissing(): Boolean =
        availability() == HcAvailability.AVAILABLE && gateway.compositionPermissions.isNotEmpty() &&
            runCatching { !gateway.grantedPermissions().containsAll(gateway.compositionPermissions) }.getOrDefault(false)

    /** Sync beim App-Start: nur, wenn schon eine Berechtigung erteilt wurde (kein Dialog). */
    suspend fun syncIfPermitted(now: Instant = Clock.System.now()): SyncResult? =
        if (hasAnyPermission()) sync(now) else null

    suspend fun sync(now: Instant = Clock.System.now()): SyncResult {
        val a = gateway.availability()
        if (a != HcAvailability.AVAILABLE) return SyncResult.NotAvailable(a)
        if (!hasAnyPermission()) return SyncResult.NoPermission
        if (!_syncing.compareAndSet(expect = false, update = true)) return SyncResult.Failed(tr("Ein Sync läuft bereits.", "A sync is already running."))
        try {
            val h = gateway.historyPermission
            val historyGranted = h != null && h in gateway.grantedPermissions()
            val full = historyGranted && !settings.fullHistoryDone
            val start = Instant.fromEpochMilliseconds(BodyMetrics.syncStartMs(settings.lastSyncMs.value, now.toEpochMilliseconds(), needsFullHistory = full))
            val samples = BodyMetrics.normalize(gateway.read(start, now.plus(60.seconds)))
            dao.upsertAll(
                samples.map {
                    BodyMetricEntity(
                        timestampMs = it.timestampMs, weightKg = it.weightKg, bodyFatPercent = it.bodyFatPercent,
                        leanMassKg = it.leanMassKg, boneMassKg = it.boneMassKg, bodyWaterKg = it.bodyWaterKg, bmrKcal = it.bmrKcal,
                        source = MetricSource.HEALTH_CONNECT, externalId = it.externalId,
                    )
                },
            )
            settings.setLastSync(now.toEpochMilliseconds())
            if (full) settings.fullHistoryDone = true
            return SyncResult.Success(samples.size, adoptLatestWeight())
        } catch (e: Exception) {
            return if (gateway.isDenied(e)) SyncResult.NoPermission else SyncResult.Failed(e.message ?: e::class.simpleName.orEmpty())
        } finally {
            _syncing.value = false
        }
    }

    /** Setzt das Profilgewicht (für Levels) auf die neueste Messung, falls erlaubt und neuer als der aktuelle Wert. */
    private suspend fun adoptLatestWeight(): Boolean {
        val latest = dao.latestWeight() ?: return false
        val kg = latest.weightKg ?: return false
        if (!BodyMetrics.shouldAdoptWeight(settings.adoptWeight.value, profile.weightAtMs, latest.timestampMs)) return false
        profile.setWeightFromHealth(kg, latest.timestampMs)
        return true
    }

    /** Entfernt alle aus Health Connect importierten Messungen (lokal) und setzt den Sync zurück. */
    suspend fun clearImported() {
        dao.deleteHealthConnect()
        settings.setLastSync(null)
        settings.fullHistoryDone = false
    }
}
