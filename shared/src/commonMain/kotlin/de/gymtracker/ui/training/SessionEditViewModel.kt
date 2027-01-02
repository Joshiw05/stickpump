package de.gymtracker.ui.training

import de.gymtracker.core.i18n.tr
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.workout.CardioEntry
import de.gymtracker.data.db.entity.CardioLogEntity
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.SessionExerciseEntity
import de.gymtracker.data.db.entity.SessionFull
import de.gymtracker.data.repo.DeletedEntry
import de.gymtracker.data.repo.WorkoutRepository
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Bearbeitet ein beendetes oder nachgetragenes Training. Änderungen gelten sofort und wirken auf alle Auswertungen. */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionEditViewModel(
    savedState: SavedStateHandle,
    private val repo: WorkoutRepository,
) : ViewModel() {
    private val id: Long = checkNotNull(savedState["id"])

    val session: StateFlow<SessionFull?> = repo.observeFull(id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Fehlermeldung zur letzten Aktion (z. B. ungültige Zeit); die UI zeigt sie an und ruft [consumeError] auf. */
    val error = MutableStateFlow<String?>(null)

    fun consumeError() {
        error.value = null
    }

    fun setName(name: String) = withSession { s -> repo.updateSession(s.copy(name = name)) }

    fun setNotes(notes: String) = withSession { s -> repo.updateSession(s.copy(notes = notes)) }

    /** Setzt Start und Dauer. Das Ende ergibt sich aus Start + Dauer. */
    fun setTimes(startedAt: Instant, durationMinutes: Int) {
        viewModelScope.launch {
            try {
                require(durationMinutes > 0) { tr("Die Dauer muss größer als 0 sein.", "The duration must be greater than 0.") }
                repo.updateSessionTimes(id, startedAt, startedAt.plus((durationMinutes * 60L).seconds), Clock.System.now())
            } catch (e: IllegalArgumentException) {
                error.value = e.message
            }
        }
    }

    fun updateSet(set: LoggedSetEntity) = withSession { s -> repo.saveEditedSet(set, s.startedAt) }

    fun addSet(se: SessionExerciseEntity) = withSession { s -> repo.addEditableSet(se.id, s.startedAt) }

    fun deleteSet(set: LoggedSetEntity) {
        viewModelScope.launch { offerUndo(repo.deleteSet(set)) }
    }

    fun deleteExercise(se: SessionExerciseEntity) {
        viewModelScope.launch { offerUndo(repo.deleteSessionExercise(se)) }
    }

    /** Das zuletzt Gelöschte, solange die UI "Rückgängig" anbietet. */
    val deleted = MutableStateFlow<DeletedEntry?>(null)

    private fun offerUndo(entry: DeletedEntry) {
        lastTransfer.value = null
        deleted.value = entry
    }

    fun undoDelete() {
        val d = deleted.value ?: return
        deleted.value = null
        viewModelScope.launch { repo.undoDelete(d) }
    }

    /** Verschiebt die Sätze einer falsch gewählten Übung auf [exerciseId]. */
    fun transferSets(se: SessionExerciseEntity, exerciseId: Long) {
        viewModelScope.launch {
            val result = repo.transferSets(se.id, exerciseId)
            if (result != null) deleted.value = null
            lastTransfer.value = result
            if (result == null && repo.exercise(exerciseId)?.isCardio == true) error.value = tr("Sätze lassen sich nicht auf Cardio übertragen.", "Sets cannot be moved to cardio.")
        }
    }

    /** Das letzte Übertragen, solange die UI "Rückgängig" anbietet. */
    val lastTransfer = MutableStateFlow<WorkoutRepository.TransferResult?>(null)

    fun undoTransfer() {
        val r = lastTransfer.value ?: return
        lastTransfer.value = null
        viewModelScope.launch { repo.undoTransfer(r) }
    }

    suspend fun exerciseName(id: Long): String = repo.exerciseName(id) ?: ""

    /** Gewählte Cardioübung, zu der die UI jetzt nach Dauer und Distanz fragt. */
    val cardioPick = MutableStateFlow<ExerciseEntity?>(null)

    fun addExercise(exerciseId: Long) {
        viewModelScope.launch {
            val cardio = repo.exercise(exerciseId)?.takeIf { it.isCardio }
            if (cardio != null) cardioPick.value = cardio else repo.addEditableExercise(id, exerciseId)
        }
    }

    fun addCardio(entry: CardioEntry) = withSession { s ->
        try {
            repo.addCardio(id, entry, s.startedAt)
        } catch (e: IllegalArgumentException) {
            error.value = e.message
        }
    }

    fun deleteCardio(log: CardioLogEntity) {
        viewModelScope.launch { offerUndo(repo.deleteCardio(log)) }
    }

    /** Räumt auf (leere Sätze/Übungen entfallen) und meldet, ob das Training erhalten blieb. */
    fun finish(onDone: (kept: Boolean) -> Unit) {
        viewModelScope.launch { onDone(repo.tidyEdited(id)) }
    }

    private fun withSession(block: suspend (de.gymtracker.data.db.entity.WorkoutSessionEntity) -> Unit) {
        viewModelScope.launch {
            val s = repo.getFull(id)?.session ?: return@launch
            block(s)
        }
    }
}
