package de.gymtracker.ui.body

import kotlin.time.Clock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.health.BodyComposition
import de.gymtracker.core.health.BodyMetricSample
import de.gymtracker.core.health.BodyRange
import de.gymtracker.core.health.BodyTrend
import de.gymtracker.core.health.TrendChange
import de.gymtracker.core.health.TrendPoint
import de.gymtracker.data.db.dao.BodyMetricDao
import de.gymtracker.data.db.entity.BodyMetricEntity
import de.gymtracker.data.db.entity.MetricSource
import de.gymtracker.data.stats.ProfileStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BodyDataState(
    val range: BodyRange = BodyRange.DAYS_90,
    val weights: List<TrendPoint> = emptyList(),
    val weightAverage: List<TrendPoint> = emptyList(),
    val weightChange: TrendChange? = null,
    val bodyFat: List<TrendPoint> = emptyList(),
    val bodyFatChange: TrendChange? = null,
    val bodyFatKg: List<TrendPoint> = emptyList(),
    val bodyFatKgChange: TrendChange? = null,
    /** Geschätzte Muskelmasse (Magermasse minus Knochenmasse) im Zeitraum, in kg und als Anteil am Körpergewicht in %. */
    val muscleKg: List<TrendPoint> = emptyList(),
    val musclePercent: List<TrendPoint> = emptyList(),
    val muscleKgChange: TrendChange? = null,
    val musclePercentChange: TrendChange? = null,
    /** Alle Messungen, neueste zuerst (Liste unabhängig vom Zeitraum). */
    val entries: List<BodyMetricEntity> = emptyList(),
    val loaded: Boolean = false,
) {
    val latestWeight: BodyMetricEntity? get() = entries.firstOrNull { it.weightKg != null }
    val latestBodyFat: BodyMetricEntity? get() = entries.firstOrNull { it.bodyFatPercent != null }
}

class BodyDataViewModel(
    private val dao: BodyMetricDao,
    private val profile: ProfileStore,
) : ViewModel() {

    val range = MutableStateFlow(BodyRange.DAYS_90)

    val state: StateFlow<BodyDataState> = combine(dao.observeAll(), range) { all, r ->
        build(all, r, Clock.System.now().toEpochMilliseconds())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BodyDataState())

    fun selectRange(r: BodyRange) { range.value = r }

    /** Speichert eine manuelle Messung. Ist sie die neueste, wird sie auch Profilgewicht für die Levels. */
    fun addManual(weightKg: Double, bodyFatPercent: Double?, timeMs: Long = Clock.System.now().toEpochMilliseconds()) {
        viewModelScope.launch {
            dao.insert(BodyMetricEntity(timestampMs = timeMs, weightKg = weightKg, bodyFatPercent = bodyFatPercent, source = MetricSource.MANUAL))
            val latest = dao.latestWeight()
            if (latest?.timestampMs == timeMs && weightKg in ProfileStore.MIN_WEIGHT..ProfileStore.MAX_WEIGHT) {
                profile.bodyWeightKg = weightKg
            }
        }
    }

    fun deleteManual(id: Long) {
        viewModelScope.launch { dao.deleteManual(id) }
    }

    companion object {
        fun build(all: List<BodyMetricEntity>, r: BodyRange, nowMs: Long): BodyDataState {
            val w = BodyTrend.filter(all.mapNotNull { e -> e.weightKg?.let { TrendPoint(e.timestampMs, it) } }, r, nowMs)
            val f = BodyTrend.filter(all.mapNotNull { e -> e.bodyFatPercent?.let { TrendPoint(e.timestampMs, it) } }, r, nowMs)
            val snaps = BodyComposition.snapshots(all.map { e ->
                BodyMetricSample(
                    externalId = e.externalId ?: "m:${e.id}", timestampMs = e.timestampMs, weightKg = e.weightKg, bodyFatPercent = e.bodyFatPercent,
                    leanMassKg = e.leanMassKg, boneMassKg = e.boneMassKg, bodyWaterKg = e.bodyWaterKg, bmrKcal = e.bmrKcal,
                )
            })
            val fk = BodyTrend.filter(BodyComposition.bodyFatKgPoints(snaps), r, nowMs)
            val mk = BodyTrend.filter(BodyComposition.muscleMassKgPoints(snaps), r, nowMs)
            val mp = BodyTrend.filter(BodyComposition.muscleMassPercentPoints(snaps), r, nowMs)
            return BodyDataState(
                range = r,
                weights = w,
                weightAverage = BodyTrend.movingAverage(w),
                weightChange = BodyTrend.change(w),
                bodyFat = f,
                bodyFatChange = BodyTrend.change(f),
                bodyFatKg = fk,
                bodyFatKgChange = BodyTrend.change(fk),
                muscleKg = mk,
                musclePercent = mp,
                muscleKgChange = BodyTrend.change(mk),
                musclePercentChange = BodyTrend.change(mp),
                entries = all.sortedByDescending { it.timestampMs },
                loaded = true,
            )
        }
    }
}
