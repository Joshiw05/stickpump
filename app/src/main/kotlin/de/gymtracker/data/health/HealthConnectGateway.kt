package de.gymtracker.data.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BasalMetabolicRateRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.BodyWaterMassRecord
import androidx.health.connect.client.records.BoneMassRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import de.gymtracker.core.health.BodyMetricSample
import java.time.LocalDate
import java.time.LocalTime
import java.time.Period
import java.time.ZoneId
import kotlin.time.Instant
import kotlin.time.toJavaInstant

class HealthConnectClientGateway(
    private val context: Context,
) : HealthGateway {

    override fun isDenied(e: Exception) = e is SecurityException

    override val permissions: Set<String> = setOf(
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(BodyFatRecord::class),
    )

    override val compositionPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(LeanBodyMassRecord::class),
        HealthPermission.getReadPermission(BoneMassRecord::class),
        HealthPermission.getReadPermission(BodyWaterMassRecord::class),
        HealthPermission.getReadPermission(BasalMetabolicRateRecord::class),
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

    override val stepsPermission: String = HealthPermission.getReadPermission(StepsRecord::class)

    /** Aggregation statt Einzelwerte: Health Connect rechnet doppelte Quellen (Uhr und Handy) heraus. */
    override suspend fun readDailySteps(days: Int): List<Long> {
        val firstDay = LocalDate.now().minusDays((days - 1).toLong())
        val rows = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(firstDay.atStartOfDay(), java.time.LocalDateTime.now().with(LocalTime.MAX)),
                timeRangeSlicer = Period.ofDays(1),
            ),
        ).associate { it.startTime.toLocalDate() to (it.result[StepsRecord.COUNT_TOTAL] ?: 0L) }
        return List(days) { rows[firstDay.plusDays(it.toLong())] ?: 0L }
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
        out += readAll(LeanBodyMassRecord::class, granted, filter) { BodyMetricSample("lm:${it.metadata.id}", it.time.toEpochMilli(), leanMassKg = it.mass.inKilograms) }
        out += readAll(BoneMassRecord::class, granted, filter) { BodyMetricSample("bm:${it.metadata.id}", it.time.toEpochMilli(), boneMassKg = it.mass.inKilograms) }
        out += readAll(BodyWaterMassRecord::class, granted, filter) { BodyMetricSample("ww:${it.metadata.id}", it.time.toEpochMilli(), bodyWaterKg = it.mass.inKilograms) }
        out += readAll(BasalMetabolicRateRecord::class, granted, filter) { BodyMetricSample("bmr:${it.metadata.id}", it.time.toEpochMilli(), bmrKcal = it.basalMetabolicRate.inKilocaloriesPerDay) }
        return out
    }

    /** Liest einen Datentyp vollständig (mit Paginierung), sofern dafür gelesen werden darf. */
    private suspend fun <T : androidx.health.connect.client.records.Record> readAll(
        type: kotlin.reflect.KClass<T>,
        granted: Set<String>,
        filter: TimeRangeFilter,
        map: (T) -> BodyMetricSample,
    ): List<BodyMetricSample> {
        if (HealthPermission.getReadPermission(type) !in granted) return emptyList()
        val out = ArrayList<BodyMetricSample>()
        var token: String? = null
        do {
            val r = client.readRecords(ReadRecordsRequest(type, filter, pageSize = PAGE_SIZE, pageToken = token))
            r.records.forEach { out += map(it) }
            token = r.pageToken
        } while (token != null)
        return out
    }

    private companion object {
        const val PAGE_SIZE = 500
        const val WRITE_BATCH = 100
    }
}
