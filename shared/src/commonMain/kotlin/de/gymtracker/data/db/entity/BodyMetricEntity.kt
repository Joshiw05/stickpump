package de.gymtracker.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** [HEALTH_CONNECT] steht für den Gesundheitsdienst der Plattform, unter iOS also Apple Health. Der Name liegt so in der Datenbank. */
enum class MetricSource { MANUAL, HEALTH_CONNECT }

/**
 * Körperdaten-Messung (Gewicht, Magermasse, Knochenmasse, Körperwasser in kg, Körperfett in %, Grundumsatz in kcal). Messungen aus Health Connect tragen die
 * Record-ID (mit Präfix) als `externalId`; sie ist eindeutig, damit ein erneuter Sync keine Duplikate erzeugt.
 */
@Entity(
    tableName = "body_metric",
    indices = [Index(value = ["externalId"], unique = true), Index("timestampMs")],
)
data class BodyMetricEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val weightKg: Double? = null,
    val bodyFatPercent: Double? = null,
    val leanMassKg: Double? = null,
    val boneMassKg: Double? = null,
    val bodyWaterKg: Double? = null,
    val bmrKcal: Double? = null,
    val source: MetricSource,
    val externalId: String? = null,
)
