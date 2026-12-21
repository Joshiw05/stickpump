package de.gymtracker.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.stats.ExercisePoint
import de.gymtracker.core.stats.MuscleRecovery
import de.gymtracker.core.stats.Sex
import de.gymtracker.core.stats.WeekSummary
import de.gymtracker.data.db.dao.TrainedExerciseRow
import de.gymtracker.data.repo.WorkoutRepository
import de.gymtracker.data.stats.LevelsResult
import de.gymtracker.data.stats.RecordEntry
import de.gymtracker.data.stats.StatsRepository
import de.gymtracker.data.stats.WeekVolume
import javax.inject.Inject
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

@HiltViewModel
class ProgressViewModel @Inject constructor(
    private val stats: StatsRepository,
    workouts: WorkoutRepository,
) : ViewModel() {

    companion object {
        const val WEEKS = 12
    }

    val weekly = MutableStateFlow<List<WeekSummary>>(emptyList())
    val volume = MutableStateFlow<List<WeekVolume>>(emptyList())
    val levels = MutableStateFlow<LevelsResult?>(null)
    /** Erholung je Muskel (Körperkarte, Modus "Erholung"). */
    val recovery = MutableStateFlow<Map<Muscle, MuscleRecovery>>(emptyMap())
    val trained = MutableStateFlow<List<TrainedExerciseRow>>(emptyList())
    val selectedExercise = MutableStateFlow<Long?>(null)
    val series = MutableStateFlow<List<ExercisePoint>>(emptyList())

    /** Persönliche Rekorde, neueste zuerst (aus der Satzhistorie berechnet). */
    val records = MutableStateFlow<List<RecordEntry>>(emptyList())
    val loaded = MutableStateFlow(false)

    /** Wochen vor der aktuellen Woche, die im Volumen-Tab angezeigt werden (0 = aktuelle Woche). */
    val volumeWeeksAgo = MutableStateFlow(0)

    val bodyMap get() = stats.bodyMap
    val levelNames get() = stats.standards.levelNames

    init {
        refresh()
        // Beendete oder gelöschte Trainings ändern die Auswertung.
        viewModelScope.launch { workouts.observeHistory().drop(1).collect { refresh() } }
    }

    fun refresh() {
        viewModelScope.launch {
            val now = Clock.System.now()
            val zone = TimeZone.currentSystemDefault()
            weekly.value = stats.weekly(now, zone, WEEKS)
            volume.value = stats.weeklyVolume(now, zone, WEEKS)
            levels.value = stats.levels()
            recovery.value = stats.recovery(now)
            val list = stats.trainedExercises()
            trained.value = list
            val current = selectedExercise.value?.takeIf { id -> list.any { it.exerciseId == id } } ?: list.firstOrNull()?.exerciseId
            selectedExercise.value = current
            series.value = current?.let { stats.exerciseSeries(it) }.orEmpty()
            records.value = stats.records()
            loaded.value = true
        }
    }

    fun selectExercise(id: Long) {
        selectedExercise.value = id
        viewModelScope.launch { series.value = stats.exerciseSeries(id) }
    }

    fun shiftVolumeWeek(delta: Int) {
        volumeWeeksAgo.value = (volumeWeeksAgo.value + delta).coerceIn(0, WEEKS - 1)
    }

    fun setBodyWeight(kg: Double): Boolean = runCatching {
        stats.bodyWeightKg = kg
        refreshLevels()
    }.isSuccess

    fun setSex(sex: Sex) {
        stats.sex = sex
        refreshLevels()
    }

    private fun refreshLevels() {
        viewModelScope.launch { levels.value = stats.levels() }
    }
}
