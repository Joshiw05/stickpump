package de.gymtracker.ui.body

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.health.BodyComposition
import de.gymtracker.core.health.BodyCompositionChange
import de.gymtracker.core.health.BodyCompositionSnapshot
import de.gymtracker.core.health.BodyMetricSample
import de.gymtracker.core.health.BodyRange
import de.gymtracker.core.health.TrendPoint
import de.gymtracker.data.db.dao.BodyMetricDao
import de.gymtracker.data.db.entity.BodyMetricEntity
import de.gymtracker.data.health.HcAvailability
import de.gymtracker.data.health.HealthSyncRepository
import de.gymtracker.data.stats.ProfileStore
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Was Dashboard-Karte und Detailseite zeigen. [latest] ist null, solange keine Körperzusammensetzung vorliegt. */
data class BodyCompositionState(
    val loaded: Boolean = false,
    val range: BodyRange = BodyRange.DAYS_90,
    val latest: BodyCompositionSnapshot? = null,
    val change: BodyCompositionChange = BodyCompositionChange(null, null),
    val bmi: Double? = null,
    val bmiClass: BodyComposition.BmiClass? = null,
    /** Fettanteil der Messungen im gewählten Zeitraum. */
    val fatPoints: List<TrendPoint> = emptyList(),
    /** Der Gesundheitsdienst ist da, hat aber (noch) keine Muskelmasse geliefert: Die Karte mit Werten bietet "Weitere Werte erlauben" an. */
    val canConnect: Boolean = false,
)

class BodyCompositionViewModel(
    private val dao: BodyMetricDao,
    private val profile: ProfileStore,
    private val health: HealthSyncRepository,
) : ViewModel() {
    private val range = MutableStateFlow(BodyRange.DAYS_90)

    private val recheck = MutableStateFlow(0)

    /** Berechtigungen neu prüfen, zum Beispiel nach der Rückkehr in die App. */
    fun recheckPermissions() { recheck.value++ }

    /**
     * "Erlauben" gibt es nur, solange der Dienst da ist und noch etwas fehlt. Ist alles erlaubt und es fehlen nur Werte
     * (die Waage schreibt nichts), gibt es nichts mehr zu erlauben: Ohne Werte bleibt die Karte ohnehin weg.
     */
    val state: StateFlow<BodyCompositionState> = combine(dao.observeAll(), range, recheck) { all, r, _ ->
        val canAsk = health.availability() == HcAvailability.AVAILABLE && health.missingPermissions().isNotEmpty()
        build(all, r, Clock.System.now().toEpochMilliseconds(), profile.heightCm, canAsk)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BodyCompositionState())

    fun selectRange(r: BodyRange) { range.value = r }

    /** Berechtigungen, die für die Körperzusammensetzung angefragt werden. */
    val permissions: Set<String> get() = health.requiredPermissions

    private val _notice = MutableStateFlow<Notice?>(null)

    /** Rückmeldung nach "Erlauben": Der Dienst zeigt keinen Dialog mehr, wenn oft abgelehnt wurde. */
    val notice: StateFlow<Notice?> = _notice

    enum class Notice { BLOCKED }

    /** Nach dem Dialog des Gesundheitsdienstes: neu lesen und sagen, warum sich ggf. nichts ändert. */
    fun onPermissionsResult() {
        viewModelScope.launch {
            health.sync()
            _notice.value = if (health.missingPermissions().isEmpty()) null else Notice.BLOCKED
            recheckPermissions()
        }
    }

    companion object {
        fun build(all: List<BodyMetricEntity>, range: BodyRange, nowMs: Long, heightCm: Double?, available: Boolean): BodyCompositionState {
            val snapshots = BodyComposition.snapshots(all.map { it.toSample() })
            val latest = snapshots.lastOrNull()
            val since = range.days?.let { nowMs - it * 24L * 60 * 60 * 1000 }
            val bmi = BodyComposition.bmi(latest?.weightKg, heightCm)
            return BodyCompositionState(
                loaded = true,
                range = range,
                latest = latest,
                change = BodyComposition.change(snapshots),
                bmi = bmi,
                bmiClass = bmi?.let(BodyComposition::bmiClass),
                fatPoints = (if (since == null) snapshots else BodyComposition.since(snapshots, since))
                    .mapNotNull { s -> s.bodyFatPercent?.let { TrendPoint(s.timestampMs, it) } },
                canConnect = available && (latest == null || latest.muscleMassPercent == null),
            )
        }

        private fun BodyMetricEntity.toSample() = BodyMetricSample(
            externalId = externalId ?: "m:$id", timestampMs = timestampMs, weightKg = weightKg, bodyFatPercent = bodyFatPercent,
            leanMassKg = leanMassKg, boneMassKg = boneMassKg, bodyWaterKg = bodyWaterKg, bmrKcal = bmrKcal,
        )
    }
}
