package de.gymtracker.ui.body

import de.gymtracker.core.i18n.tr
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.health.BandStats
import de.gymtracker.core.health.BodyComparison
import de.gymtracker.core.health.BodyComparisons
import de.gymtracker.core.health.BodyDay
import de.gymtracker.core.health.BodyDays
import de.gymtracker.core.health.BodyFatOutlier
import de.gymtracker.core.health.BodyFatOutliers
import de.gymtracker.core.health.BodySample
import de.gymtracker.core.health.PhaseDetector
import de.gymtracker.core.health.PhaseEdits
import de.gymtracker.core.health.PhaseLoad
import de.gymtracker.core.health.PhaseLoads
import de.gymtracker.core.health.PhaseSpan
import de.gymtracker.core.health.PhaseStatistics
import de.gymtracker.core.health.PhaseStats
import de.gymtracker.core.health.PhaseType
import de.gymtracker.core.health.SessionLoad
import de.gymtracker.core.health.StrengthSet
import de.gymtracker.core.model.SetType
import de.gymtracker.data.body.BodyAnalysisPrefs
import de.gymtracker.data.body.BodyAnalysisStore
import de.gymtracker.data.db.dao.BodyMetricDao
import de.gymtracker.data.db.dao.SessionDao
import de.gymtracker.data.db.entity.BodyMetricEntity
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Eine Phase mit Kennzahlen und, falls sie das Gewichtsband erreicht, den Band-Werten. */
data class PhaseRow(val index: Int, val stats: PhaseStats, val band: BandStats?)

data class BodyAnalysisState(
    val loaded: Boolean = false,
    /** Tage mit Gewicht oder Körperfett (Ausreißer-Körperfett bereits entfernt). */
    val days: List<BodyDay> = emptyList(),
    val phases: List<PhaseRow> = emptyList(),
    val manual: Boolean = false,
    val outliers: List<BodyFatOutlier> = emptyList(),
    val bandCenterKg: Double? = null,
    val bandToleranceKg: Double = 0.75,
    /** Ausgewählte Phasen (Index), höchstens zwei, in Auswahlreihenfolge. */
    val selected: List<Int> = emptyList(),
    val comparison: BodyComparison? = null,
    /** Warum kein Vergleich angezeigt wird (null, wenn es einen gibt oder nichts gewählt ist). */
    val comparisonHint: String? = null,
    val hasTrainingData: Boolean = false,
    /** Bewegtes Gewicht je Phase, gleiche Reihenfolge wie [phases]. */
    val loads: List<PhaseLoad> = emptyList(),
)

class BodyAnalysisViewModel(
    private val bodyDao: BodyMetricDao,
    private val sessionDao: SessionDao,
    private val store: BodyAnalysisStore,
) : ViewModel() {

    private val zone: TimeZone = TimeZone.currentSystemDefault()
    private val selection = MutableStateFlow<List<Int>>(emptyList())
    private val strengthSets = MutableStateFlow<List<StrengthSet>>(emptyList())
    private val sessionLoads = MutableStateFlow<List<SessionLoad>>(emptyList())

    init { reloadStrength() }

    val state: StateFlow<BodyAnalysisState> = combine(bodyDao.observeAll(), store.state, selection, strengthSets, sessionLoads) { all, prefs, sel, sets, loads ->
        build(all, prefs, sel, sets, zone, loads)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BodyAnalysisState())

    fun reloadStrength() {
        viewModelScope.launch(Dispatchers.Default) {
            sessionLoads.value = sessionDao.sessionStats(Instant.fromEpochMilliseconds(0))
                .map { SessionLoad(it.startedAt.toLocalDateTime(zone).date.toEpochDays(), it.tonnageKg, it.workingSets) }
            strengthSets.value = sessionDao.recordSets()
                .filter { it.setType == SetType.WORKING && it.weightKg > 0 }
                .map { StrengthSet(it.exerciseId, it.name, it.startedAt.toLocalDateTime(zone).date.toEpochDays(), it.weightKg, it.reps, it.rir) }
        }
    }

    /** Antippen wählt eine Phase an oder ab; eine dritte ersetzt die zuerst gewählte. */
    fun toggle(index: Int) {
        val cur = selection.value
        selection.value = when {
            index in cur -> cur - index
            cur.size >= 2 -> cur.drop(1) + index
            else -> cur + index
        }
    }

    fun setBand(centerKg: Double, toleranceKg: Double) = store.setBand(centerKg, toleranceKg)

    fun resetBandToCurrent() = store.setBand(null, store.state.value.bandToleranceKg)

    /** Wendet eine Bearbeitung auf die aktuell angezeigten Phasen an und speichert sie als manuell. */
    fun edit(transform: (List<PhaseSpan>) -> List<PhaseSpan>) {
        val current = state.value.phases.map { it.stats.span }
        if (current.isEmpty()) return
        store.setManualPhases(transform(current))
        selection.value = emptyList()
    }

    fun setType(index: Int, type: PhaseType) = edit { PhaseEdits.setType(it, index, type) }
    fun moveEnd(index: Int, newEndDay: Long) = edit { PhaseEdits.moveEnd(it, index, newEndDay) }
    fun mergeWithNext(index: Int) = edit { PhaseEdits.mergeWithNext(it, index) }
    fun split(index: Int, atDay: Long, secondType: PhaseType) = edit { PhaseEdits.split(it, index, atDay, secondType) }

    fun resetToAutomatic() {
        store.setManualPhases(null)
        selection.value = emptyList()
    }

    companion object {
        fun build(
            all: List<BodyMetricEntity>,
            prefs: BodyAnalysisPrefs,
            selected: List<Int>,
            sets: List<StrengthSet>,
            zone: TimeZone,
            loads: List<SessionLoad> = emptyList(),
        ): BodyAnalysisState {
            val raw = BodyDays.daily(all.map { BodySample(it.timestampMs, it.weightKg, it.bodyFatPercent) }) {
                Instant.fromEpochMilliseconds(it).toLocalDateTime(zone).date.toEpochDays()
            }
            if (raw.isEmpty()) return BodyAnalysisState(loaded = true, hasTrainingData = sets.isNotEmpty())
            val outliers = BodyFatOutliers.find(raw)
            val days = BodyFatOutliers.without(raw, outliers)

            val manual = prefs.manualPhases?.let { PhaseEdits.extendTo(it, days.first().day, days.last().day) }?.takeIf { it.isNotEmpty() }
            val spans = manual ?: PhaseDetector.detect(days)

            val center = prefs.bandCenterKg ?: currentWeight(days)
            val tol = prefs.bandToleranceKg
            val rows = spans.mapIndexedNotNull { i, span ->
                PhaseStatistics.of(span, days)?.let { PhaseRow(i, it, center?.let { c -> de.gymtracker.core.health.WeightBand.stats(span, days, c, tol) }) }
            }
            val sel = selected.filter { it in rows.indices }

            var comparison: BodyComparison? = null
            var hint: String? = null
            if (sel.size == 2) {
                val (a, b) = sel.sorted().map { rows[it] }
                when {
                    a.band == null || b.band == null -> hint = tr("Mindestens eine der gewählten Phasen erreicht das Gewichtsband nicht. Wähle ein anderes Gewicht oder ein breiteres Band.", "At least one of the chosen phases does not reach the weight band. Choose another weight or a wider band.")
                    else -> comparison = BodyComparisons.compare(a.band, b.band, sets)
                }
            } else if (sel.size == 1) {
                hint = tr("Wähle eine zweite Phase zum Vergleichen.", "Choose a second phase to compare.")
            }
            return BodyAnalysisState(
                loaded = true,
                days = days,
                phases = rows,
                manual = manual != null,
                outliers = outliers,
                bandCenterKg = center,
                bandToleranceKg = tol,
                selected = sel,
                comparison = comparison,
                comparisonHint = hint,
                hasTrainingData = sets.isNotEmpty(),
                loads = PhaseLoads.all(rows.map { it.stats.span }, loads),
            )
        }

        /** Mittel der Gewichte der letzten 7 Tage mit Messung, auf 0,5 kg gerundet. */
        fun currentWeight(days: List<BodyDay>): Double? {
            val w = days.filter { it.weightKg != null }
            if (w.isEmpty()) return null
            val last = w.last().day
            val avg = w.filter { last - it.day < 7 }.map { it.weightKg!! }.average()
            return (avg * 2).roundToInt() / 2.0
        }
    }
}
