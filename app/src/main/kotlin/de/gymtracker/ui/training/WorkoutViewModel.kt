package de.gymtracker.ui.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.gymtracker.core.model.SetType
import de.gymtracker.core.workout.RestTimerState
import de.gymtracker.data.Haptics
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.SessionExerciseEntity
import de.gymtracker.data.db.entity.SessionFull
import de.gymtracker.data.db.entity.SetHistoryRow
import de.gymtracker.data.repo.FinishResult
import de.gymtracker.core.progression.Suggestion
import de.gymtracker.data.repo.ProgressionService
import de.gymtracker.data.repo.WorkoutRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/** Standardpausen. Aufwärmsätze haben eine feste kurze Pause. */
object RestDefaults {
    val PRESETS = listOf(60, 90, 120, 180, 240)
    const val DEFAULT_SECONDS = 120
    const val WARMUP_SECONDS = 60
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WorkoutViewModel @Inject constructor(
    private val repo: WorkoutRepository,
    private val haptics: Haptics,
    private val progression: ProgressionService,
) : ViewModel() {

    val session: StateFlow<SessionFull?> = repo.observeRunning()
        .flatMapLatest { running -> if (running == null) flowOf(null) else repo.observeFull(running.id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Sekundentakt für Session- und Pausenanzeige. */
    val nowMs: StateFlow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), System.currentTimeMillis())

    val restSeconds = MutableStateFlow(RestDefaults.DEFAULT_SECONDS)
    val restTimer = MutableStateFlow<RestTimerState?>(null)
    private var restJob: Job? = null

    /** Letzte Leistung je Übung (für "Letztes Mal"). */
    val previous = MutableStateFlow<Map<Long, List<SetHistoryRow>>>(emptyMap())

    /** Progressionsvorschlag je Session-Übung (nur für Übungen aus einem Plan). */
    val suggestions = MutableStateFlow<Map<Long, Suggestion>>(emptyMap())

    init {
        viewModelScope.launch {
            var lastSessionId: Long? = null
            session.collect { full ->
                // Neue Session: "Letztes Mal" und Vorschläge neu laden, da sich die Historie geändert hat.
                if (full?.session?.id != lastSessionId) {
                    lastSessionId = full?.session?.id
                    previous.value = emptyMap()
                    suggestions.value = emptyMap()
                }
                val planned = full?.exercises.orEmpty()
                    .filter { it.sessionExercise.plannedExerciseId != null && it.sessionExercise.id !in suggestions.value }
                if (planned.isNotEmpty()) {
                    val loaded = planned.mapNotNull { se ->
                        progression.suggest(se.sessionExercise.plannedExerciseId!!, full?.session?.gymProfileId)
                            ?.let { se.sessionExercise.id to it }
                    }.toMap()
                    suggestions.update { it + loaded }
                }
                val missing = full?.exercises.orEmpty().map { it.exercise.id }.filter { it !in previous.value }.distinct()
                if (missing.isNotEmpty()) {
                    val loaded = missing.associateWith { repo.lastPerformance(it) }
                    previous.update { it + loaded }
                }
            }
        }
    }

    fun addExercise(exerciseId: Long) {
        viewModelScope.launch {
            val s = repo.runningSessionId() ?: return@launch
            repo.addExercise(s, exerciseId)
        }
    }

    fun addSet(sessionExerciseId: Long) {
        viewModelScope.launch { repo.addSet(sessionExerciseId) }
    }

    fun updateSet(set: LoggedSetEntity) {
        viewModelScope.launch { repo.updateSet(set) }
    }

    /** Hakt einen Satz ab oder öffnet ihn wieder. Beim Abhaken startet die Pause. */
    fun setCompleted(set: LoggedSetEntity, completed: Boolean) {
        viewModelScope.launch {
            repo.updateSet(set.copy(isCompleted = completed, completedAt = if (completed) Instant.now() else null))
            if (completed) {
                startRest(if (set.setType == SetType.WARMUP) RestDefaults.WARMUP_SECONDS else restSeconds.value)
            }
        }
    }

    fun deleteSet(set: LoggedSetEntity) {
        viewModelScope.launch { repo.deleteSet(set) }
    }

    fun deleteExercise(se: SessionExerciseEntity) {
        viewModelScope.launch { repo.deleteSessionExercise(se) }
    }

    fun updateExerciseNotes(se: SessionExerciseEntity, notes: String) {
        viewModelScope.launch { repo.updateSessionExercise(se.copy(notes = notes)) }
    }

    fun updateSessionNotes(notes: String) {
        val s = session.value?.session ?: return
        viewModelScope.launch { repo.updateSession(s.copy(notes = notes)) }
    }

    fun finish(onDone: (FinishResult) -> Unit) {
        viewModelScope.launch {
            val id = repo.runningSessionId() ?: return@launch
            stopRest()
            onDone(repo.finish(id, Instant.now()))
        }
    }

    fun discard(onDone: () -> Unit) {
        viewModelScope.launch {
            val id = repo.runningSessionId() ?: return@launch
            stopRest()
            repo.discard(id)
            onDone()
        }
    }

    // Pausentimer

    fun startRest(seconds: Int) {
        val state = RestTimerState.start(seconds, System.currentTimeMillis())
        restTimer.value = state
        scheduleRestEnd(state)
    }

    fun adjustRest(deltaSeconds: Int) {
        val current = restTimer.value ?: return
        val state = current.adjust(deltaSeconds, System.currentTimeMillis())
        restTimer.value = state
        scheduleRestEnd(state)
    }

    fun stopRest() {
        restJob?.cancel()
        restTimer.value = null
    }

    fun setDefaultRest(seconds: Int) {
        restSeconds.value = seconds
    }

    private fun scheduleRestEnd(state: RestTimerState) {
        restJob?.cancel()
        restJob = viewModelScope.launch {
            delay(state.remainingMs(System.currentTimeMillis()))
            if (restTimer.value == state) {
                haptics.restFinished()
                // Kurz sichtbar lassen, dann ausblenden.
                delay(3_000)
                if (restTimer.value == state) restTimer.value = null
            }
        }
    }

    override fun onCleared() {
        restJob?.cancel()
    }
}
