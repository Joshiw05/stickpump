package de.gymtracker.ui.training

import de.gymtracker.core.i18n.tr
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.core.time.today
import de.gymtracker.core.workout.SetLite
import de.gymtracker.core.workout.WorkoutMath
import de.gymtracker.data.db.entity.GymProfileWithStacks
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.SessionFull
import de.gymtracker.data.db.entity.WorkoutSessionEntity
import de.gymtracker.data.repo.GymRepository
import de.gymtracker.data.repo.NextDay
import de.gymtracker.data.repo.ProgramRepository
import de.gymtracker.data.repo.WorkoutRepository
import de.gymtracker.ui.training.formatDate
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime

internal fun LoggedSetEntity.toLite() = SetLite(setType, weightKg, reps, isCompleted)

fun SessionFull.tonnageKg(): Double = WorkoutMath.tonnageKg(exercises.flatMap { it.sets }.map { it.toLite() })

fun WorkoutSessionEntity.duration(): Duration? = endedAt?.let { (it - startedAt) }

data class HistoryItem(
    val session: WorkoutSessionEntity,
    val exerciseCount: Int,
    val workingSets: Int,
    val tonnageKg: Double,
    val cardio: List<String> = emptyList(),
)

fun Instant.formatDate(): String = toLocalDateTime(TimeZone.currentSystemDefault()).date.format(LocalizedDate.full)
fun Instant.formatTime(): String = toLocalDateTime(TimeZone.currentSystemDefault()).format(LocalizedDate.time)

/** Inhalt der Startkarte, erst vorhanden, wenn Plan und Gym geladen sind. */
class StartInfo(val next: NextDay?, val gymName: String?)

@OptIn(ExperimentalCoroutinesApi::class)
class TrainingViewModel(
    private val repo: WorkoutRepository,
    private val programs: ProgramRepository,
    private val gyms: GymRepository,
    private val weekdayStore: de.gymtracker.data.settings.WeekdayStore,
) : ViewModel() {

    val gymList: StateFlow<List<GymProfileWithStacks>> = gyms.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectGym(id: Long) = viewModelScope.launch { gyms.setDefault(id) }

    /** Nächster Tag des aktiven Plans; aktualisiert sich bei Plan-, Session- und Verlaufsänderungen. */
    private val loadedNextDay = combine(
        repo.observeRunning(),
        repo.observeHistory(),
        programs.observePrograms(false),
        weekdayStore.version,
    ) { _, _, _, _ -> }
        .map { programs.nextDay(today(), weekdayStore::overrides) }

    /** null = lädt noch. Ohne diese Unterscheidung stünde beim Laden kurz "Training starten" für ein freies Training da. */
    val startInfo: StateFlow<StartInfo?> = combine(loadedNextDay, gyms.observeAll()) { next, all -> StartInfo(next, all.firstOrNull { it.profile.isDefault }?.profile?.name) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Ein Start läuft: Der Knopf zeigt es und nimmt keinen zweiten Tipp an. */
    val starting = MutableStateFlow(false)

    /** Startet eine Session aus dem gewählten Plantag. */
    fun startDay(dayId: Long, onStarted: (Long) -> Unit) {
        launchStart { onStarted(repo.startFromDay(dayId, Clock.System.now())) }
    }

    private fun launchStart(block: suspend () -> Unit) {
        if (!starting.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                block()
            } finally {
                starting.value = false
            }
        }
    }

    val running: StateFlow<WorkoutSessionEntity?> = repo.observeRunning()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private suspend fun historyItems(sessions: List<WorkoutSessionEntity>): List<HistoryItem> =
        repo.getFull(sessions.map { it.id }).map { full ->
            val sets = full.exercises.flatMap { it.sets }.map { it.toLite() }
            HistoryItem(
                full.session, full.exercises.size, WorkoutMath.workingSetCount(sets), WorkoutMath.tonnageKg(sets),
                cardio = full.cardio.sortedBy { it.performedAt }.map { "${it.label()}: ${it.summary()}" },
            )
        }

    /** Nur die Anzahl, für die Leiste: Sie braucht die Trainings selbst nicht zu laden. */
    val workoutCount: StateFlow<Int> = repo.observeHistory().map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Letzte 100 Trainings für das Dashboard (Kacheln, Kennzahlen). */
    val history: StateFlow<List<HistoryItem>> = repo.observeHistory()
        .map { historyItems(it.take(100)) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Alle Trainings für die Verlaufsseite; wird nur berechnet, solange sie offen ist. */
    val allHistory: StateFlow<List<HistoryItem>?> = repo.observeHistory()
        .map { historyItems(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Trägt ein Training in der Vergangenheit ein. Liefert die ID oder eine Fehlermeldung. */
    fun backfill(name: String, startedAt: Instant, durationMinutes: Int, onResult: (Long?, String?) -> Unit) {
        viewModelScope.launch {
            try {
                onResult(repo.createBackfilled(name, startedAt, durationMinutes, Clock.System.now()), null)
            } catch (e: IllegalArgumentException) {
                onResult(null, e.message)
            }
        }
    }

    /** Startet eine leere Session (oder setzt die laufende fort) und liefert deren ID. */
    fun start(onStarted: (Long) -> Unit) {
        launchStart {
            val now = Clock.System.now()
            onStarted(repo.startSession(tr("Training ${now.formatDate()}", "Workout ${now.formatDate()}"), now))
        }
    }
}

class SessionDetailViewModel(
    savedState: SavedStateHandle,
    private val repo: WorkoutRepository,
    val catalog: de.gymtracker.data.machines.MachineCatalog,
    settings: de.gymtracker.data.settings.SettingsStore,
) : ViewModel() {
    val appSettings = settings.settings
    private val id: Long = checkNotNull(savedState["id"])

    /** Beobachtet die Session, damit Änderungen aus dem Bearbeiten-Screen sofort sichtbar sind. */
    val session: kotlinx.coroutines.flow.StateFlow<SessionFull?> = repo.observeFull(id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Puls und Kalorien, falls das Training mit der Uhr aufgezeichnet wurde. */
    val vitals: StateFlow<de.gymtracker.core.watch.WorkoutVitals?> = repo.observeVitals(id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            repo.trash(id)
            onDone()
        }
    }
}
