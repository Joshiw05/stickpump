package de.gymtracker.wear

import android.content.Context
import android.os.SystemClock
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.clearUpdateCallback
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseLapSummary
import androidx.health.services.client.data.ExerciseTrackedStatus
import androidx.health.services.client.data.ExerciseType
import androidx.health.services.client.data.ExerciseUpdate
import androidx.health.services.client.endExercise
import androidx.health.services.client.getCapabilities
import androidx.health.services.client.getCurrentExerciseInfo
import androidx.health.services.client.startExercise
import java.time.Instant

/** Misst Puls und Kalorien über Health Services, als Krafttraining oder als Cardio mit Distanz. */
class VitalsSensor(context: Context) {
    private val client = HealthServices.getClient(context).exerciseClient
    private var callback: ExerciseUpdateCallback? = null

    interface Listener {
        fun onHeartRate(atMs: Long, bpm: Double)
        fun onCalories(total: Double)
        fun onDistance(meters: Double)
        fun onSignalLost()
    }

    /**
     * Startet die Messung oder hängt sich an die eigene laufende an. [onStart] erfährt vorher, ob sie schon lief.
     * Zeichnet eine andere App ein Training auf, bleibt es dabei: Der Start würde deren Aufzeichnung beenden.
     * [activity] ist die laufende Cardio-Einheit, sonst null. Eine eigene Messung anderer Art endet mit dem Start der neuen.
     * @return false, wenn nicht gemessen wird.
     */
    suspend fun start(activity: String?, onStart: (resumed: Boolean) -> Listener): Boolean {
        val info = client.getCurrentExerciseInfo()
        val status = info.exerciseTrackedStatus
        if (status == ExerciseTrackedStatus.OTHER_APP_IN_PROGRESS) return false
        val capabilities = client.getCapabilities()
        // Kennt die Uhr die Sportart nicht, zählt sie als Krafttraining: Puls und Kalorien ja, Distanz nein.
        val type = listOfNotNull(activity?.let(::typeOf), ExerciseType.STRENGTH_TRAINING).firstOrNull { it in capabilities.supportedExerciseTypes } ?: return false
        val resumed = status == ExerciseTrackedStatus.OWNED_EXERCISE_IN_PROGRESS && info.exerciseType == type
        val types = capabilities.getExerciseTypeCapabilities(type).supportedDataTypes
            .intersect(setOfNotNull(DataType.HEART_RATE_BPM, DataType.CALORIES_TOTAL, DataType.DISTANCE_TOTAL.takeIf { type != ExerciseType.STRENGTH_TRAINING }))
        if (types.isEmpty()) return false
        val cb = Callback(onStart(resumed)).also { callback = it }
        client.setUpdateCallback(cb)
        if (!resumed) {
            client.startExercise(ExerciseConfig(type, types, isAutoPauseAndResumeEnabled = false, isGpsEnabled = false))
        }
        return true
    }

    suspend fun stop() {
        val cb = callback ?: return
        callback = null
        // Beenden schlägt fehl, wenn eine andere App die Messung schon übernommen hat.
        runCatching { client.endExercise() }
        runCatching { client.clearUpdateCallback(cb) }
    }

    /** Ohne GPS, die Uhr schätzt die Strecke aus den Schritten. Das spart die Standort-Erlaubnis und Akku. */
    private fun typeOf(activity: String): ExerciseType = when (activity) {
        "Laufband" -> ExerciseType.RUNNING_TREADMILL
        "Laufen" -> ExerciseType.RUNNING
        "Gehen" -> ExerciseType.WALKING
        "Radfahren" -> ExerciseType.BIKING_STATIONARY
        "Rudern" -> ExerciseType.ROWING_MACHINE
        "Crosstrainer" -> ExerciseType.ELLIPTICAL
        "Treppensteiger" -> ExerciseType.STAIR_CLIMBING_MACHINE
        "Seilspringen" -> ExerciseType.JUMP_ROPE
        else -> ExerciseType.WORKOUT
    }

    private class Callback(private val listener: Listener) : ExerciseUpdateCallback {
        override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
            val boot = Instant.ofEpochMilli(System.currentTimeMillis() - SystemClock.elapsedRealtime())
            update.latestMetrics.getData(DataType.HEART_RATE_BPM).forEach { listener.onHeartRate(it.getTimeInstant(boot).toEpochMilli(), it.value) }
            update.latestMetrics.getData(DataType.CALORIES_TOTAL)?.let { listener.onCalories(it.total) }
            update.latestMetrics.getData(DataType.DISTANCE_TOTAL)?.let { listener.onDistance(it.total) }
        }

        override fun onAvailabilityChanged(dataType: DataType<*, *>, availability: Availability) {
            if (dataType == DataType.HEART_RATE_BPM && availability != androidx.health.services.client.data.DataTypeAvailability.AVAILABLE) listener.onSignalLost()
        }

        override fun onRegistered() = Unit
        override fun onRegistrationFailed(throwable: Throwable) = listener.onSignalLost()
        override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) = Unit
    }
}
