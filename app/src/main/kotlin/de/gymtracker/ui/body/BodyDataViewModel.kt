package de.gymtracker.ui.body

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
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
import javax.inject.Inject

data class BodyDataState(
    val range: BodyRange = BodyRange.DAYS_90,
    val weights: List<TrendPoint> = emptyList(),
    val weightAverage: List<TrendPoint> = emptyList(),
    val weightChange: TrendChange? = null,
    val bodyFat: List<TrendPoint> = emptyList(),
    val bodyFatChange: TrendChange? = null,
    /** Alle Messungen, neueste zuerst (Liste unabhängig vom Zeitraum). */
    val entries: List<BodyMetricEntity> = emptyList(),
    val loaded: Boolean = false,
) {
    val latestWeight: BodyMetricEntity? get() = entries.firstOrNull { it.weightKg != null }
    val latestBodyFat: BodyMetricEntity? get() = entries.firstOrNull { it.bodyFatPercent != null }
}

@HiltViewModel
class BodyDataViewModel @Inject constructor(
    private val dao: BodyMetricDao,
    private val profile: ProfileStore,
) : ViewModel() {

    val range = MutableStateFlow(BodyRange.DAYS_90)

    val state: StateFlow<BodyDataState> = combine(dao.observeAll(), range) { all, r ->
        build(all, r, System.currentTimeMillis())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BodyDataState())

    fun selectRange(r: BodyRange) { range.value = r }

    /** Speichert eine manuelle Messung. Ist sie die neueste, wird sie auch Profilgewicht für die Levels. */
    fun addManual(weightKg: Double, bodyFatPercent: Double?, timeMs: Long = System.currentTimeMillis()) {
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
            return BodyDataState(
                range = r,
                weights = w,
                weightAverage = BodyTrend.movingAverage(w),
                weightChange = BodyTrend.change(w),
                bodyFat = f,
                bodyFatChange = BodyTrend.change(f),
                entries = all.sortedByDescending { it.timestampMs },
                loaded = true,
            )
        }
    }
}
