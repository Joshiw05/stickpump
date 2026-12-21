package de.gymtracker.data.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import de.gymtracker.core.health.BodyMetricSample
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Instant
import kotlin.time.toJavaInstant

enum class HcAvailability { AVAILABLE, UPDATE_REQUIRED, UNAVAILABLE }

/**
 * Ein beendetes Training für Health Connect. [clientRecordId] macht das Schreiben idempotent:
 * Health Connect ersetzt einen Eintrag mit gleicher ID, wenn [version] größer ist, sonst bleibt er unverändert.
 */
data class WorkoutRecord(
    val clientRecordId: String,
    val version: Long,
    val title: String,
    val start: Instant,
    val end: Instant,
    /** Nachgetragen statt live aufgezeichnet. */
    val manualEntry: Boolean,
)

/** Dünne Schicht über Health Connect, damit Repository und Tests ohne Health Connect laufen. */
interface HealthConnectGateway {
    fun availability(): HcAvailability
    val permissions: Set<String>
    /** Berechtigung für Daten älter als 30 Tage; null, wenn Health Connect sie auf dem Gerät nicht kennt. */
    val historyPermission: String? get() = null
    suspend fun grantedPermissions(): Set<String>

    /** Liest Gewicht und Körperfett im Zeitraum [from, to) vollständig (mit Paginierung). */
    suspend fun read(from: Instant, to: Instant): List<BodyMetricSample>

    /** Schreibrecht für Trainings (ExerciseSessionRecord); null, wenn der Gateway nicht schreiben kann. */
    val workoutWritePermission: String? get() = null

    /** Schreibt Trainings als Krafttraining-Einheiten. */
    suspend fun writeWorkouts(records: List<WorkoutRecord>) {}
}

@Singleton
class HealthConnectClientGateway @Inject constructor(
    @ApplicationContext private val context: Context,
) : HealthConnectGateway {

    override val permissions: Set<String> = setOf(
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(BodyFatRecord::class),
    )

    override val historyPermission: String?
        get() = runCatching {
            if (availability() == HcAvailability.AVAILABLE &&
                client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY) ==
                HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
            ) HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY else null
        }.getOrNull()

    override fun availability(): HcAvailability = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> HcAvailability.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HcAvailability.UPDATE_REQUIRED
        else -> HcAvailability.UNAVAILABLE
    }

    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    override val workoutWritePermission: String = HealthPermission.getWritePermission(ExerciseSessionRecord::class)

    override suspend fun writeWorkouts(records: List<WorkoutRecord>) {
        if (records.isEmpty()) return
        val zone = ZoneId.systemDefault()
        val phone = Device(type = Device.TYPE_PHONE)
        records.chunked(WRITE_BATCH).forEach { batch ->
            client.insertRecords(
                batch.map { r ->
                    val start = r.start.toJavaInstant()
                    val end = r.end.toJavaInstant()
                    ExerciseSessionRecord(
                        startTime = start,
                        startZoneOffset = zone.rules.getOffset(start),
                        endTime = end,
                        endZoneOffset = zone.rules.getOffset(end),
                        metadata = if (r.manualEntry) {
                            Metadata.manualEntry(clientRecordId = r.clientRecordId, clientRecordVersion = r.version)
                        } else {
                            Metadata.activelyRecorded(phone, clientRecordId = r.clientRecordId, clientRecordVersion = r.version)
                        },
                        exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
                        title = r.title,
                    )
                },
            )
        }
    }

    override suspend fun grantedPermissions(): Set<String> = client.permissionController.getGrantedPermissions()

    override suspend fun read(from: Instant, to: Instant): List<BodyMetricSample> {
        val granted = grantedPermissions()
        val out = ArrayList<BodyMetricSample>()
        val filter = TimeRangeFilter.between(from.toJavaInstant(), to.toJavaInstant())
        if (HealthPermission.getReadPermission(WeightRecord::class) in granted) {
            var token: String? = null
            do {
                val r = client.readRecords(ReadRecordsRequest(WeightRecord::class, filter, pageSize = PAGE_SIZE, pageToken = token))
                r.records.forEach { rec ->
                    out += BodyMetricSample("w:${rec.metadata.id}", rec.time.toEpochMilli(), weightKg = rec.weight.inKilograms)
                }
                token = r.pageToken
            } while (token != null)
        }
        if (HealthPermission.getReadPermission(BodyFatRecord::class) in granted) {
            var token: String? = null
            do {
                val r = client.readRecords(ReadRecordsRequest(BodyFatRecord::class, filter, pageSize = PAGE_SIZE, pageToken = token))
                r.records.forEach { rec ->
                    out += BodyMetricSample("bf:${rec.metadata.id}", rec.time.toEpochMilli(), bodyFatPercent = rec.percentage.value)
                }
                token = r.pageToken
            } while (token != null)
        }
        return out
    }

    private companion object {
        const val PAGE_SIZE = 500
        const val WRITE_BATCH = 100
    }
}
