package de.gymtracker.ui.training

import de.gymtracker.core.workout.CardioMath
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.gymtracker.core.workout.SetLite
import de.gymtracker.core.workout.WorkoutMath
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.SessionFull
import de.gymtracker.data.db.entity.WorkoutSessionEntity
import de.gymtracker.data.db.entity.GymProfileWithStacks
import de.gymtracker.data.repo.GymRepository
import de.gymtracker.data.repo.NextDay
import de.gymtracker.data.repo.ProgramRepository
import de.gymtracker.data.repo.WorkoutRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

internal fun LoggedSetEntity.toLite() = SetLite(setType, weightKg, reps, isCompleted)

fun SessionFull.tonnageKg(): Double = WorkoutMath.tonnageKg(exercises.flatMap { it.sets }.map { it.toLite() })

fun WorkoutSessionEntity.duration(): Duration? = endedAt?.let { Duration.between(startedAt, it) }

data class HistoryItem(
    val session: WorkoutSessionEntity,
    val exerciseCount: Int,
    val workingSets: Int,
    val tonnageKg: Double,
    val cardio: List<String> = emptyList(),
)

private val dayFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy")
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

fun Instant.formatDate(): String = dayFormat.format(atZone(ZoneId.systemDefault()))
fun Instant.formatTime(): String = timeFormat.format(atZone(ZoneId.systemDefault()))

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TrainingViewModel @Inject constructor(
    private val repo: WorkoutRepository,
    private val programs: ProgramRepository,
    private val gyms: GymRepository,
) : ViewModel() {

    val gymList: StateFlow<List<GymProfileWithStacks>> = gyms.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectGym(id: Long) = viewModelScope.launch { gyms.setDefault(id) }

    /** Nächster Tag des aktiven Plans; aktualisiert sich bei Plan-, Session- und Verlaufsänderungen. */
    val nextDay: StateFlow<NextDay?> = combine(
        repo.observeRunning(),
        repo.observeHistory(),
        programs.observePrograms(false),
    ) { _, _, _ -> }
        .map { programs.nextDay() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Startet eine Session aus dem gewählten Plantag. */
    fun startDay(dayId: Long, onStarted: (Long) -> Unit) {
        viewModelScope.launch { onStarted(repo.startFromDay(dayId, Instant.now())) }
    }

    val running: StateFlow<WorkoutSessionEntity?> = repo.observeRunning()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val history: StateFlow<List<HistoryItem>> = repo.observeHistory()
        .map { sessions ->
            sessions.take(100).mapNotNull { s ->
                repo.getFull(s.id)?.let { full ->
                    val sets = full.exercises.flatMap { it.sets }.map { it.toLite() }
                    HistoryItem(
                        s, full.exercises.size, WorkoutMath.workingSetCount(sets), WorkoutMath.tonnageKg(sets),
                        cardio = full.cardio.sortedBy { it.performedAt }.map { "${it.activity}: ${CardioMath.summary(it.activity, it.durationSeconds, it.distanceMeters)}" },
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Startet eine leere Session (oder setzt die laufende fort) und liefert deren ID. */
    fun start(onStarted: (Long) -> Unit) {
        viewModelScope.launch {
            val now = Instant.now()
            onStarted(repo.startSession("Training ${now.formatDate()}", now))
        }
    }
}

@HiltViewModel
class SessionDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: WorkoutRepository,
) : ViewModel() {
    private val id: Long = checkNotNull(savedState["id"])
    val session = MutableStateFlow<SessionFull?>(null)

    init {
        viewModelScope.launch { session.value = repo.getFull(id) }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            repo.discard(id)
            onDone()
        }
    }
}
