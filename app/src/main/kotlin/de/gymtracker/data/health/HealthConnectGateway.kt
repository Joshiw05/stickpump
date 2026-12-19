package de.gymtracker.data.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import de.gymtracker.core.health.BodyMetricSample
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

enum class HcAvailability { AVAILABLE, UPDATE_REQUIRED, UNAVAILABLE }

/** Dünne Schicht über Health Connect (nur Lesen), damit Repository und Tests ohne Health Connect laufen. */
interface HealthConnectGateway {
    fun availability(): HcAvailability
    val permissions: Set<String>
    /** Berechtigung für Daten älter als 30 Tage; null, wenn Health Connect sie auf dem Gerät nicht kennt. */
    val historyPermission: String? get() = null
    suspend fun grantedPermissions(): Set<String>

    /** Liest Gewicht und Körperfett im Zeitraum [from, to) vollständig (mit Paginierung). */
    suspend fun read(from: Instant, to: Instant): List<BodyMetricSample>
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

    override suspend fun grantedPermissions(): Set<String> = client.permissionController.getGrantedPermissions()

    override suspend fun read(from: Instant, to: Instant): List<BodyMetricSample> {
        val granted = grantedPermissions()
        val out = ArrayList<BodyMetricSample>()
        val filter = TimeRangeFilter.between(from, to)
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
    }
}
