package de.gymtracker.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.gymtracker.core.calendar.MonthGrid
import de.gymtracker.core.workout.CardioMath
import de.gymtracker.core.workout.WorkoutMath
import de.gymtracker.data.db.entity.WorkoutSessionEntity
import de.gymtracker.data.repo.WorkoutRepository
import de.gymtracker.ui.training.HistoryItem
import de.gymtracker.ui.training.toLite
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val repo: WorkoutRepository,
) : ViewModel() {

    private val zone: ZoneId get() = ZoneId.systemDefault()

    val month = MutableStateFlow(YearMonth.now())
    val selected = MutableStateFlow<LocalDate?>(LocalDate.now())

    /** Abgeschlossene Trainings je Kalendertag (lokale Zeit). */
    private val sessionsByDay: StateFlow<Map<LocalDate, List<WorkoutSessionEntity>>> = repo.observeHistory()
        .map { MonthGrid.groupByDay(it, zone) { s -> s.startedAt } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Tage des angezeigten Monats mit mindestens einem Training. */
    val trainedDays: StateFlow<Set<LocalDate>> = combine(sessionsByDay, month) { map, m ->
        map.keys.filter { YearMonth.from(it) == m }.toSet()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val monthTrainingCount: StateFlow<Int> = combine(sessionsByDay, month) { map, m ->
        map.filterKeys { YearMonth.from(it) == m }.values.sumOf { it.size }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Details der Trainings am gewählten Tag. */
    val selectedItems: StateFlow<List<HistoryItem>> = combine(sessionsByDay, selected) { map, day -> map to day }
        .flatMapLatest { (map, day) ->
            flow {
                val sessions = day?.let { map[it] }.orEmpty().sortedBy { it.startedAt }
                emit(
                    sessions.mapNotNull { s ->
                        repo.getFull(s.id)?.let { full ->
                            val sets = full.exercises.flatMap { it.sets }.map { it.toLite() }
                            HistoryItem(
                                s, full.exercises.size, WorkoutMath.workingSetCount(sets), WorkoutMath.tonnageKg(sets),
                                cardio = full.cardio.sortedBy { it.performedAt }
                                    .map { "${it.activity}: ${CardioMath.summary(it.activity, it.durationSeconds, it.distanceMeters)}" },
                            )
                        }
                    },
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun previousMonth() { month.value = month.value.minusMonths(1) }
    fun nextMonth() { month.value = month.value.plusMonths(1) }
    fun today() { month.value = YearMonth.now(); selected.value = LocalDate.now() }
    fun select(day: LocalDate) { selected.value = day }
}
