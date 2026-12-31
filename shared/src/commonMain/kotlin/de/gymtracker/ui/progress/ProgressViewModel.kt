package de.gymtracker.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.stats.MuscleRecovery
import de.gymtracker.core.stats.WeekSummary
import de.gymtracker.data.repo.WorkoutRepository
import de.gymtracker.data.stats.RecordEntry
import de.gymtracker.data.stats.StatsRepository
import de.gymtracker.data.stats.WeekVolume
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

class ProgressViewModel(
    private val stats: StatsRepository,
    workouts: WorkoutRepository,
) : ViewModel() {

    companion object {
        const val WEEKS = 12
    }

    val weekly = MutableStateFlow<List<WeekSummary>>(emptyList())
    val volume = MutableStateFlow<List<WeekVolume>>(emptyList())
    /** Erholung je Muskel (Körperkarte, Modus "Erholung"). */
    val recovery = MutableStateFlow<Map<Muscle, MuscleRecovery>>(emptyMap())

    /** Persönliche Rekorde, neueste zuerst (aus der Satzhistorie berechnet). */
    val records = MutableStateFlow<List<RecordEntry>>(emptyList())
    val loaded = MutableStateFlow(false)

    /** Wochen vor der aktuellen Woche, die im Reiter „Muskeln“ angezeigt werden (0 = aktuelle Woche). */
    val volumeWeeksAgo = MutableStateFlow(0)

    val bodyMap get() = stats.bodyMap

    private var refreshJob: Job? = null

    init {
        // Beendete oder gelöschte Trainings ändern die Auswertung.
        viewModelScope.launch { workouts.observeHistory().drop(1).collect { refresh() } }
    }

    /** Lädt alles neu; die Seite ruft das beim Öffnen auf. Rechnet abseits der Oberfläche. */
    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch(Dispatchers.Default) {
            val now = Clock.System.now()
            val zone = TimeZone.currentSystemDefault()
            weekly.value = stats.weekly(now, zone, WEEKS)
            volume.value = stats.weeklyVolume(now, zone, WEEKS)
            recovery.value = stats.recovery(now)
            records.value = stats.records()
            loaded.value = true
        }
    }

    fun shiftVolumeWeek(delta: Int) {
        volumeWeeksAgo.value = (volumeWeeksAgo.value + delta).coerceIn(0, WEEKS - 1)
    }
}
