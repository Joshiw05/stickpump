package de.gymtracker.ui.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.gymtracker.core.model.SetType
import de.gymtracker.core.stats.RecordSet
import de.gymtracker.core.stats.RecordType
import de.gymtracker.core.stats.Records
import de.gymtracker.core.workout.RestTimerState
import de.gymtracker.AppState
import de.gymtracker.data.Haptics
import de.gymtracker.data.RestNotifier
import de.gymtracker.core.workout.CardioMath
import de.gymtracker.core.workout.Superset
import de.gymtracker.core.workout.SupersetMember
import de.gymtracker.data.db.entity.CardioLogEntity
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.SessionExerciseEntity
import de.gymtracker.data.db.entity.SessionFull
import de.gymtracker.data.db.entity.SetHistoryRow
import de.gymtracker.data.repo.FinishResult
import de.gymtracker.core.progression.Suggestion
import de.gymtracker.data.repo.ProgressionService
import de.gymtracker.data.repo.WorkoutRepository
import de.gymtracker.data.settings.AppSettings
import de.gymtracker.data.settings.SettingsStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/** Pausen-Vorgaben. Standard- und Aufwärmpause sind in den Einstellungen änderbar. */
object RestDefaults {
    val PRESETS = listOf(60, 90, 120, 180, 240)
    const val DEFAULT_SECONDS = AppSettings.DEFAULT_REST_SECONDS
    const val WARMUP_SECONDS = AppSettings.DEFAULT_WARMUP_REST_SECONDS
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WorkoutViewModel @Inject constructor(
    private val repo: WorkoutRepository,
    private val haptics: Haptics,
    private val progression: ProgressionService,
    private val restNotifier: RestNotifier,
    private val settings: SettingsStore,
    private val exercises: de.gymtracker.data.repo.ExerciseRepository,
    private val catalog: de.gymtracker.data.machines.MachineCatalog,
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

    val restSeconds = MutableStateFlow(settings.current.restSeconds)
    val appSettings: StateFlow<AppSettings> = settings.settings

    /** Pausen laufen nur, wenn sie in diesem Training eingeschaltet wurden. */
    private fun restEnabled(): Boolean = settings.current.restEnabledFor(session.value?.session?.id)

    fun setRestEnabled(enabled: Boolean) {
        val id = session.value?.session?.id ?: return
        settings.setRestEnabled(id, enabled)
        if (!enabled) stopRest()
    }
    val restTimer = MutableStateFlow<RestTimerState?>(null)
    private var restJob: Job? = null

    /** Letzte Leistung je Übung (für "Letztes Mal"). */
    val previous = MutableStateFlow<Map<Long, List<SetHistoryRow>>>(emptyMap())

    /** Progressionsvorschlag je Session-Übung (nur für Übungen aus einem Plan). */
    val suggestions = MutableStateFlow<Map<Long, Suggestion>>(emptyMap())

    /** Beenden/Verwerfen läuft: keine Benachrichtigung mehr zeigen, auch wenn die Session kurz noch da ist. */
    @Volatile
    private var closing = false

    /** Neue persönliche Rekorde je Satz-ID im laufenden Training (für das Pokal-Symbol). */
    val records = MutableStateFlow<Map<Long, Set<RecordType>>>(emptyMap())

    /** Frühere Arbeitssätze je Übung aus beendeten Trainings; einmal je Session geladen. */
    private val recordHistory = mutableMapOf<Long, List<RecordSet>>()

    init {
        viewModelScope.launch {
            var lastSessionId: Long? = null
            session.collect { full ->
                // Neue Session: "Letztes Mal" und Vorschläge neu laden, da sich die Historie geändert hat.
                if (full?.session?.id != lastSessionId) {
                    lastSessionId = full?.session?.id
                    previous.value = emptyMap()
                    suggestions.value = emptyMap()
                    recordHistory.clear()
                    records.value = emptyMap()
                    if (full != null) closing = false
                }
                if (full != null) updateRecords(full)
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

    /**
     * Prüft alle abgehakten Arbeitssätze dieser Session gegen die Historie. Läuft bei jeder Änderung der
     * Session, damit das Pokal-Symbol direkt nach dem Abhaken erscheint und beim Wiederöffnen verschwindet.
     */
    private suspend fun updateRecords(full: SessionFull) {
        val byExercise = full.exercises.sortedBy { it.sessionExercise.position }.groupBy { it.exercise.id }
        for (exerciseId in byExercise.keys) {
            if (exerciseId !in recordHistory) recordHistory[exerciseId] = repo.recordHistory(exerciseId)
        }
        val found = byExercise.flatMap { (exerciseId, list) ->
            val current = list.flatMap { se ->
                se.sets.filter { it.isCompleted }.sortedBy { it.position }.map { set ->
                    RecordSet(set.id, exerciseId, set.completedAt ?: full.session.startedAt, set.weightKg, set.reps, set.rir, set.setType)
                }
            }
            if (current.isEmpty()) emptyList() else Records.feed(recordHistory[exerciseId].orEmpty() + current)
                .filter { r -> current.any { it.id == r.setId } }
        }
        records.value = Records.bySet(found)
    }

    /** Angezeigte Übung (Session-Übungs-ID). `null` = automatisch (erste offene), siehe [WorkoutSelection]. */
    val selectedId = MutableStateFlow<Long?>(null)

    init {
        // Laufende Benachrichtigung: aktuelle Übung, nächster Satz, Pausen-Countdown. Endet mit dem Training.
        viewModelScope.launch {
            var shown = false
            combine(session, restTimer, selectedId, settings.settings) { full, rest, selected, s ->
                full?.let { WorkoutBanners.build(it, selected, rest, System.currentTimeMillis(), s.unit) }
            }.distinctUntilChanged().collect { banner ->
                if (banner != null && !closing) {
                    restNotifier.show(banner)
                    shown = true
                } else if (shown) {
                    restNotifier.stop()
                    shown = false
                }
            }
        }
    }

    fun select(sessionExerciseId: Long) {
        selectedId.value = sessionExerciseId
    }

    fun addExercise(exerciseId: Long) {
        viewModelScope.launch {
            val s = repo.runningSessionId() ?: return@launch
            // Die neu hinzugefügte Übung gleich anzeigen.
            selectedId.value = repo.addExercise(s, exerciseId)
        }
    }

    /** Übung, die gerade über die Bibliothek getauscht wird (der Picker liefert nur eine ID zurück). */
    private var pendingSwap: Long? = null

    fun prepareSwapFromLibrary(sessionExerciseId: Long) {
        pendingSwap = sessionExerciseId
    }

    /** Ergebnis des Übungs-Pickers: tauscht, wenn ein Tausch vorbereitet wurde, sonst hinzufügen. */
    fun onPicked(exerciseId: Long) {
        val swap = pendingSwap
        pendingSwap = null
        if (swap != null) swap(swap, exerciseId) else addExercise(exerciseId)
    }

    /** Wird hochgezählt, wenn Sätze von außen geändert wurden und die Eingabefelder neu starten müssen. */
    val revisions = MutableStateFlow<Map<Long, Int>>(emptyMap())

    private fun bump(sessionExerciseId: Long) = revisions.update { it + (sessionExerciseId to ((it[sessionExerciseId] ?: 0) + 1)) }

    /** Ergebnis der letzten Aktion zum Anzeigen (Snackbar-artige Meldung); wird von der UI konsumiert. */
    val message = MutableStateFlow<String?>(null)

    fun consumeMessage() {
        message.value = null
    }

    /** Antippen des Pokal-Symbols: kurz sagen, welche Rekorde der Satz aufgestellt hat. */
    fun showRecordInfo(types: Set<RecordType>) {
        message.value = "Neuer Rekord: " + types.sortedBy { it.ordinal }.joinToString(", ") { de.gymtracker.ui.progress.recordLabel(it) }
    }

    fun addWarmups(sessionExerciseId: Long) {
        viewModelScope.launch {
            val n = repo.addWarmups(sessionExerciseId)
            message.value = if (n > 0) "$n Aufwärmsätze hinzugefügt" else "Kein Aufwärmen nötig oder noch kein Arbeitsgewicht eingetragen"
            bump(sessionExerciseId)
        }
    }

    fun addWarmupsForAll() {
        viewModelScope.launch {
            val s = repo.runningSessionId() ?: return@launch
            val n = repo.addWarmupsForAll(s)
            message.value = if (n > 0) "$n Aufwärmsätze hinzugefügt" else "Kein Aufwärmen nötig oder noch keine Arbeitsgewichte eingetragen"
            session.value?.exercises?.forEach { bump(it.sessionExercise.id) }
        }
    }

    fun addDropSet(set: LoggedSetEntity) {
        viewModelScope.launch {
            val id = repo.addDropSet(set.id, set.sessionExerciseId)
            if (id == null) message.value = "Kein leichteres Gewicht einstellbar"
            bump(set.sessionExerciseId)
        }
    }

    /** Ersatzvorschläge für den Tausch-Dialog. */
    /** Verlauf der zuletzt angefragten Übung (letzte Trainingstage). */
    val history = MutableStateFlow<List<de.gymtracker.data.repo.ExerciseDay>>(emptyList())

    fun loadHistory(exerciseId: Long) {
        history.value = emptyList()
        viewModelScope.launch { history.value = repo.recentDays(exerciseId) }
    }

    /**
     * Tausch-Auswahl: [devices] = andere Geräte derselben Bewegung (Hersteller optional, wie ein Attachment),
     * [others] = Ersatzübungen, je Bewegung zusammengefasst mit ihren Geräten.
     */
    data class SwapOptions(
        val devices: de.gymtracker.data.machines.MovementOption?,
        val others: List<de.gymtracker.data.machines.MovementOption>,
        val loaded: Boolean = true,
    )

    val alternatives = MutableStateFlow(SwapOptions(null, emptyList(), loaded = false))

    fun loadAlternatives(sessionExerciseId: Long) {
        alternatives.value = SwapOptions(null, emptyList(), loaded = false)
        viewModelScope.launch { alternatives.value = buildSwapOptions(sessionExerciseId) }
    }

    private suspend fun buildSwapOptions(sessionExerciseId: Long): SwapOptions {
        val mv = de.gymtracker.data.machines.MachineVariants
        val full = repo.runningSessionId()?.let { repo.getFull(it) }
        val currentId = full?.exercises?.firstOrNull { it.sessionExercise.id == sessionExerciseId }?.exercise?.id
        val alts = repo.alternatives(sessionExerciseId, limit = 12)
        val pool = exercises.activeStrength()
        val variants = pool.associate { it.exercise.id to mv.variantOf(catalog, it) }
        fun key(e: de.gymtracker.data.db.entity.ExerciseWithMuscles) = mv.movementKey(variants.getValue(e.exercise.id), e.exercise.id)
        val byKey = pool.groupBy { key(it) }
        fun motionsInBase(baseKey: String) = variants.values.filter { it.baseKey == baseKey }.mapNotNull { it.motion }.toSet().size
        val current = pool.firstOrNull { it.exercise.id == currentId } ?: currentId?.let { exercises.get(it) }
        val currentKey = current?.let { c -> variants[c.exercise.id]?.let { mv.movementKey(it, c.exercise.id) } }
        val devices = currentKey?.takeIf { !it.startsWith("id:") }?.let { k ->
            val members = byKey[k].orEmpty()
            if (members.size > 1 || members.any { variants.getValue(it.exercise.id).brand != null }) {
                mv.option(catalog, members, motionsInBase(variants.getValue(members.first().exercise.id).baseKey))
            } else null
        }
        val others = alts.mapNotNull { a -> pool.firstOrNull { it.exercise.id == a.id } }
            .map { key(it) }
            .filter { it != currentKey }
            .distinct()
            .map { k -> byKey.getValue(k).let { mv.option(catalog, it, motionsInBase(variants.getValue(it.first().exercise.id).baseKey)) } }
        return SwapOptions(devices, others)
    }

    /** Tauscht auf die herstellerneutrale Übung einer Bewegung (legt sie bei Bedarf an). */
    fun swapToNeutral(sessionExerciseId: Long, option: de.gymtracker.data.machines.MovementOption) {
        viewModelScope.launch {
            val id = de.gymtracker.data.machines.MachineVariants.ensureNeutral(exercises, catalog, option)
            swap(sessionExerciseId, id)
        }
    }

    fun swap(sessionExerciseId: Long, newExerciseId: Long) {
        viewModelScope.launch {
            val old = repo.runningSessionId()?.let { repo.getFull(it) }?.exercises?.firstOrNull { it.sessionExercise.id == sessionExerciseId }
            val target = repo.swapExercise(sessionExerciseId, newExerciseId)
            // Vorschlag der alten Übung gilt nicht mehr, der neue wird mit der Historie der Ersatzübung berechnet.
            suggestions.update { it - sessionExerciseId - target }
            val full = repo.runningSessionId()?.let { repo.getFull(it) }
            val planned = full?.exercises?.firstOrNull { it.sessionExercise.id == target }?.sessionExercise?.plannedExerciseId
            if (planned != null) {
                progression.suggest(planned, full.session.gymProfileId, newExerciseId)?.let { sg -> suggestions.update { it + (target to sg) } }
            }
            if (newExerciseId !in previous.value) previous.update { it + (newExerciseId to repo.lastPerformance(newExerciseId)) }
            bump(sessionExerciseId); bump(target)
            if (selectedId.value == sessionExerciseId) selectedId.value = target
            if (old != null) message.value = "${old.exercise.name} getauscht"
        }
    }

    /** Übernimmt den Progressionsvorschlag in die offenen Sätze. */
    fun applySuggestion(sessionExerciseId: Long) {
        val sg = suggestions.value[sessionExerciseId] ?: return
        viewModelScope.launch {
            repo.applySuggestion(sessionExerciseId, sg)
            bump(sessionExerciseId)
        }
    }

    fun linkSuperset(sessionExerciseId: Long) {
        viewModelScope.launch {
            if (!repo.linkSuperset(sessionExerciseId)) message.value = "Es gibt keine nächste Übung für einen Supersatz"
        }
    }

    fun unlinkSuperset(sessionExerciseId: Long) {
        viewModelScope.launch { repo.unlinkSuperset(sessionExerciseId) }
    }

    /** "Weiter mit: X" im Supersatz (ohne Pause zwischen den Übungen). */
    val supersetHint = MutableStateFlow<String?>(null)

    fun addCardio(activity: String, durationSeconds: Int, distanceMeters: Double?) {
        viewModelScope.launch {
            val s = repo.runningSessionId() ?: return@launch
            repo.addCardio(s, activity, durationSeconds, distanceMeters, Instant.now())
        }
    }

    fun deleteCardio(log: CardioLogEntity) {
        viewModelScope.launch { repo.deleteCardio(log) }
    }

    fun addSet(sessionExerciseId: Long) {
        viewModelScope.launch { repo.addSet(sessionExerciseId) }
    }

    fun updateSet(set: LoggedSetEntity) {
        viewModelScope.launch { repo.updateSet(set) }
    }

    /**
     * Hakt einen Satz ab oder öffnet ihn wieder. Pausen-Regeln:
     * Aufwärmsätze kurze Pause; Drop-Ketten ohne Pause bis zum letzten Drop; im Supersatz erst nach der Runde.
     */
    fun setCompleted(set: LoggedSetEntity, completed: Boolean) {
        viewModelScope.launch {
            repo.updateSet(set.copy(isCompleted = completed, completedAt = if (completed) Instant.now() else null))
            if (!completed) {
                supersetHint.value = null
                return@launch
            }
            val full = repo.runningSessionId()?.let { repo.getFull(it) }
            val exercises = full?.exercises.orEmpty().sortedBy { it.sessionExercise.position }
            val own = exercises.firstOrNull { it.sessionExercise.id == set.sessionExerciseId }
            val sets = own?.sets.orEmpty()
            when {
                set.setType == SetType.WARMUP -> if (restEnabled()) startRest(settings.current.warmupRestSeconds)
                else -> {
                    val chainRoot = if (set.setType == SetType.DROP) set.parentSetId else set.id
                    val dropStillOpen = sets.any { it.setType == SetType.DROP && it.parentSetId == chainRoot && !it.isCompleted }
                    if (dropStillOpen) {
                        supersetHint.value = null // direkt weiter mit dem nächsten Drop
                    } else {
                        restAfterRound(exercises, set.sessionExerciseId, own)
                    }
                }
            }
        }
    }

    private fun restAfterRound(
        exercises: List<de.gymtracker.data.db.entity.SessionExerciseWithSets>,
        justCompletedId: Long,
        own: de.gymtracker.data.db.entity.SessionExerciseWithSets?,
    ) {
        val group = own?.sessionExercise?.supersetGroup
        if (group == null) {
            supersetHint.value = null
            if (restEnabled()) startRest(restSeconds.value)
            return
        }
        val members = exercises.filter { it.sessionExercise.supersetGroup == group }
        val step = Superset.afterSet(
            members.map { m ->
                val working = m.sets.filter { it.setType == SetType.WORKING }
                SupersetMember(m.sessionExercise.id, working.count { it.isCompleted }, working.size)
            },
            justCompletedId,
        )
        supersetHint.value = step.nextId?.let { id -> members.firstOrNull { it.sessionExercise.id == id }?.exercise?.name?.let { "Weiter mit: $it" } }
        // Im Supersatz automatisch zur nächsten Übung der Runde wechseln.
        step.nextId?.let { selectedId.value = it }
        if (step.startRest && restEnabled()) startRest(restSeconds.value) else stopRest()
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

    fun finish(onDone: (FinishResult) -> Unit) = finishWithSummary { result, _ -> onDone(result) }

    /** Beendet das Training und liefert, wenn es gespeichert wurde, den Überblick für den Abschlussbildschirm. */
    fun finishWithSummary(onDone: (FinishResult, WorkoutSummary?) -> Unit) {
        viewModelScope.launch {
            val id = repo.runningSessionId() ?: return@launch
            closing = true
            stopRest()
            restNotifier.stop()
            val result = repo.finish(id, Instant.now())
            val summary = if (result == FinishResult.SAVED) repo.getFull(id)?.let(WorkoutSummary::of) else null
            onDone(result, summary)
        }
    }

    /** Spindnummer des laufenden Trainings setzen; leer löscht sie. */
    fun setLocker(value: String) {
        val s = session.value?.session ?: return
        viewModelScope.launch { repo.updateSession(s.copy(lockerNumber = value.trim().ifBlank { null })) }
    }

    fun discard(onDone: () -> Unit) {
        viewModelScope.launch {
            val id = repo.runningSessionId() ?: return@launch
            closing = true
            stopRest()
            restNotifier.stop()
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

    /** Beendet nur die Pause; die Trainings-Benachrichtigung bleibt (ohne Countdown). */
    fun stopRest() {
        restJob?.cancel()
        restTimer.value = null
    }

    /** Setzt die Standardpause für diese und künftige Trainings. */
    fun setDefaultRest(seconds: Int) {
        settings.setRestSeconds(seconds)
        restSeconds.value = settings.current.restSeconds
    }

    private fun scheduleRestEnd(state: RestTimerState) {
        restJob?.cancel()
        restJob = viewModelScope.launch {
            delay(state.remainingMs(System.currentTimeMillis()))
            if (restTimer.value == state) {
                // Im Hintergrund meldet der Service das Pausenende, sonst vibriert es doppelt.
                if (AppState.inForeground) haptics.restFinished()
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

/** Kennzahlen eines beendeten Trainings für den Abschlussbildschirm. */
data class WorkoutSummary(
    val name: String,
    val minutes: Long,
    val exerciseCount: Int,
    val workingSets: Int,
    val tonnageKg: Double,
    val cardioCount: Int,
    val lockerNumber: String?,
) {
    companion object {
        fun of(full: SessionFull): WorkoutSummary {
            val s = full.session
            val sets = full.exercises.flatMap { it.sets }.map { it.toLite() }
            return WorkoutSummary(
                name = s.name,
                minutes = s.endedAt?.let { java.time.Duration.between(s.startedAt, it).toMinutes() } ?: 0,
                exerciseCount = full.exercises.size,
                workingSets = de.gymtracker.core.workout.WorkoutMath.workingSetCount(sets),
                tonnageKg = full.tonnageKg(),
                cardioCount = full.cardio.size,
                lockerNumber = s.lockerNumber,
            )
        }
    }
}
