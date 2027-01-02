package de.gymtracker.ui.training

import de.gymtracker.core.i18n.tr
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.AppState
import de.gymtracker.core.model.SetType
import de.gymtracker.core.progression.PerformedSet
import de.gymtracker.core.progression.Suggestion
import de.gymtracker.core.stats.RecordSet
import de.gymtracker.core.stats.RecordType
import de.gymtracker.core.stats.Records
import de.gymtracker.core.workout.CardioEntry
import de.gymtracker.core.workout.RestExercise
import de.gymtracker.core.workout.RestRules
import de.gymtracker.core.workout.RestSet
import de.gymtracker.core.workout.RestStep
import de.gymtracker.core.workout.RestTimerState
import de.gymtracker.data.Haptics
import de.gymtracker.data.LiveWorkout
import de.gymtracker.data.RestNotifier
import de.gymtracker.data.db.entity.CardioLogEntity
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.SessionExerciseEntity
import de.gymtracker.data.db.entity.SessionFull
import de.gymtracker.data.db.entity.SetHistoryRow
import de.gymtracker.data.repo.FinishResult
import de.gymtracker.data.repo.PlannedProgress
import de.gymtracker.data.repo.DeletedEntry
import de.gymtracker.data.db.entity.SessionExerciseWithSets
import de.gymtracker.data.repo.ProgressionService
import de.gymtracker.data.repo.WorkoutRepository
import de.gymtracker.data.repo.hasMachine
import de.gymtracker.data.settings.AppSettings
import de.gymtracker.data.settings.SettingsStore
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pausen-Vorgaben. Standard- und Aufwärmpause sind in den Einstellungen änderbar. */
object RestDefaults {
    val PRESETS = listOf(60, 90, 120, 180, 240)
    const val WARMUP_SECONDS = AppSettings.DEFAULT_WARMUP_REST_SECONDS
}

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutViewModel(
    private val repo: WorkoutRepository,
    private val haptics: Haptics,
    private val progression: ProgressionService,
    private val restNotifier: RestNotifier,
    private val settings: SettingsStore,
    private val exercises: de.gymtracker.data.repo.ExerciseRepository,
    private val catalog: de.gymtracker.data.machines.MachineCatalog,
    private val live: LiveWorkout = LiveWorkout(),
) : ViewModel() {

    val session: StateFlow<SessionFull?> = repo.observeRunning()
        .flatMapLatest { running -> if (running == null) flowOf(null) else repo.observeFull(running.id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Übungsnamen vom letzten Training desselben Plantags; leer ohne Plantag oder Vorgänger. */
    val lastOrder: StateFlow<List<String>> = session.map { it?.session?.let { s -> s.programDayId to s.id } }
        .distinctUntilChanged()
        .map { key -> key?.first?.let { day -> repo.lastOrderOfDay(day, key.second) }.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Sekundentakt für Session- und Pausenanzeige. */
    val nowMs: StateFlow<Long> = flow {
        while (true) {
            emit(Clock.System.now().toEpochMilliseconds())
            delay(1_000)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Clock.System.now().toEpochMilliseconds())

    val appSettings: StateFlow<AppSettings> = settings.settings

    fun setRestEnabled(enabled: Boolean) {
        val id = session.value?.session?.id ?: return
        settings.setRestEnabled(id, enabled)
        if (!enabled) stopRest()
    }

    /** Laufende Pause. Auch die Uhr kann sie starten und beenden. */
    val restTimer: MutableStateFlow<RestTimerState?> = live.rest

    /** Letzte Leistung je Übung (für "Letztes Mal"). */
    val previous = MutableStateFlow<Map<Long, List<SetHistoryRow>>>(emptyMap())

    /** Progressionsvorschlag je Session-Übung (nur für Übungen aus einem Plan). */
    val suggestions = MutableStateFlow<Map<Long, Suggestion>>(emptyMap())

    /** Session-Übungen, für die "Letztes Mal" und Vorschlag geladen sind. Vorher zeigt der Bildschirm ihre Karte nicht, sonst rutscht die Satztabelle nach. */
    val ready = MutableStateFlow<Set<Long>>(emptySet())

    /** Beim Start aus dem Plan schon berechnet, siehe [WorkoutRepository.takeProgress]. */
    private var startProgress: Map<Long, PlannedProgress> = emptyMap()

    /** Grundlage für [suggestions], einmal je Übung geladen. */
    private val progress = mutableMapOf<Long, PlannedProgress>()

    /** Zieldauer in Minuten je Session-Übung (nur Cardio aus einem Plan). */
    val cardioTargets = MutableStateFlow<Map<Long, Int>>(emptyMap())

    /** Beenden/Verwerfen läuft: keine Benachrichtigung mehr zeigen, auch wenn die Session kurz noch da ist. */
    @kotlin.concurrent.Volatile
    private var closing = false

    /** Neue persönliche Rekorde je Satz-ID im laufenden Training (für das Pokal-Symbol). */
    val records = MutableStateFlow<Map<Long, Set<RecordType>>>(emptyMap())

    /** Frühere Arbeitssätze je Übung aus beendeten Trainings; einmal je Session geladen. */
    private val recordHistory = mutableMapOf<Long, List<RecordSet>>()

    /** Abgehakte Sätze der letzten Rekordprüfung; ohne Änderung daran wird nicht neu gerechnet. */
    private var checkedSets: Map<Long, List<RecordSet>>? = null

    /** Session-Übung -> Übung, für die Vorschlag und Zieldauer schon geladen sind (auch wenn es keine gibt). */
    private val planLoaded = mutableMapOf<Long, Long>()

    init {
        viewModelScope.launch {
            var lastSessionId: Long? = null
            session.collect { full ->
                // Neue Session: "Letztes Mal" und Vorschläge neu laden, da sich die Historie geändert hat.
                if (full?.session?.id != lastSessionId) {
                    lastSessionId = full?.session?.id
                    previous.value = emptyMap()
                    suggestions.value = emptyMap()
                    ready.value = emptySet()
                    startProgress = full?.let { repo.takeProgress(it.session.id) }.orEmpty()
                    progress.clear()
                    cardioTargets.value = emptyMap()
                    recordHistory.clear()
                    checkedSets = null
                    planLoaded.clear()
                    records.value = emptyMap()
                    if (full != null) closing = false
                }
                // Angezeigte Übung zuerst, damit ihre Karte sofort vollständig erscheint.
                val ordered = full?.exercises.orEmpty().sortedWith(compareBy({ it.sessionExercise.id != selectedId.value }, { it.sessionExercise.position }))
                for (se in ordered) {
                    val id = se.sessionExercise.id
                    loadPlan(se, full?.session?.gymProfileId)
                    val done = se.sets.filter { it.setType == SetType.WORKING && it.isCompleted }.sortedBy { it.position }
                    val suggestion = progress[id]?.after(done.map { s -> PerformedSet(s.weightKg, s.reps, s.rir) })
                    suggestions.update { if (suggestion == null) it - id else it + (id to suggestion) }
                    val exerciseId = se.exercise.id
                    if (exerciseId !in previous.value) {
                        val last = repo.lastPerformance(exerciseId)
                        previous.update { it + (exerciseId to last) }
                    }
                    ready.update { it + id }
                }
                val ids = ordered.map { it.sessionExercise.id }.toSet()
                suggestions.update { it.filterKeys(ids::contains) }
                if (full != null) updateRecords(full)
            }
        }
    }

    /** Lädt Vorschlag und Zieldauer einer Übung, einmal je Übung. Nach einem Tausch gilt der Verlauf der neuen, nicht der der geplanten Übung. */
    private suspend fun loadPlan(se: SessionExerciseWithSets, gymProfileId: Long?) {
        val id = se.sessionExercise.id
        val exerciseId = se.sessionExercise.exerciseId
        val planned = se.sessionExercise.plannedExerciseId ?: return
        if (planLoaded.put(id, exerciseId) == exerciseId) return
        val loaded = startProgress[id]?.takeIf { se.sessionExercise.replacedExerciseId == null } ?: progression.progress(planned, gymProfileId, exerciseId)
        if (loaded == null) progress.remove(id) else progress[id] = loaded
        val minutes = if (se.exercise.isCardio) repo.cardioTarget(planned) else null
        cardioTargets.update { if (minutes == null) it - id else it + (id to minutes) }
    }

    /**
     * Prüft alle abgehakten Arbeitssätze dieser Session gegen die Historie. Läuft bei jeder Änderung der
     * abgehakten Sätze, damit das Pokal-Symbol direkt nach dem Abhaken erscheint und beim Wiederöffnen verschwindet.
     */
    private suspend fun updateRecords(full: SessionFull) {
        val byExercise = full.exercises.sortedBy { it.sessionExercise.position }.groupBy { it.exercise.id }
        for (exerciseId in byExercise.keys) {
            if (exerciseId !in recordHistory) recordHistory[exerciseId] = repo.recordHistory(exerciseId)
        }
        val done = byExercise.mapValues { (exerciseId, list) ->
            list.flatMap { se ->
                se.sets.filter { it.isCompleted }.sortedBy { it.position }.map { set ->
                    RecordSet(set.id, exerciseId, set.completedAt ?: full.session.startedAt, set.weightKg, set.reps, set.rir, set.setType)
                }
            }
        }
        if (done == checkedSets) return
        checkedSets = done
        records.value = withContext(Dispatchers.Default) {
            Records.bySet(
                done.flatMap { (exerciseId, current) ->
                    if (current.isEmpty()) emptyList() else Records.feed(recordHistory[exerciseId].orEmpty() + current)
                        .filter { r -> current.any { it.id == r.setId } }
                },
            )
        }
    }

    /** Angezeigte Übung (Session-Übungs-ID). `null` = automatisch (erste offene), siehe [WorkoutSelection]. */
    val selectedId = MutableStateFlow<Long?>(null)

    init {
        // Laufende Benachrichtigung: aktuelle Übung, nächster Satz, Pausen-Countdown. Endet mit dem Training.
        viewModelScope.launch {
            var shown = false
            combine(session, restTimer, selectedId, settings.settings) { full, rest, selected, s ->
                full?.let { WorkoutBanners.build(it, selected, rest, Clock.System.now().toEpochMilliseconds(), s.unit) }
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

    init {
        viewModelScope.launch { restTimer.collectLatest { if (it != null) awaitRestEnd(it) } }
        // Auf der Uhr abgehakte Sätze: Eingabefelder neu starten, sonst zeigen sie die alten Werte.
        viewModelScope.launch { live.changed.collect { bump(it); repo.runningSessionId()?.let { id -> repo.getFull(id) }?.let { full -> advance(full, it) } } }
    }

    /** Wechselt zur nächsten offenen Übung, wenn die angezeigte gerade fertig geworden ist. */
    private fun advance(full: SessionFull, finished: Long) {
        if (selectedId.value != finished) return
        val exercises = full.exercises.sortedBy { it.sessionExercise.position }
        // Auch offene Drop- und Aufwärmsätze halten die Übung offen.
        if (exercises.firstOrNull { it.sessionExercise.id == finished }?.sets?.all { it.isCompleted } != true) return
        val done = exercises.filter { isExerciseDone(it, full.cardio) }.map { it.sessionExercise.id }.toSet()
        WorkoutSelection.next(exercises.map { it.sessionExercise.id }, done, finished)?.let { selectedId.value = it }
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

    fun prepareSwapFromLibrary(sessionExerciseId: Long?) {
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

    /** Erst wenn [session] die geänderten Sätze schon zeigt: Sonst starten die Felder mit den alten Werten neu und behalten sie. */
    private suspend fun bump(sessionExerciseId: Long) {
        session.first { full ->
            full == null || full.exercises.firstOrNull { it.sessionExercise.id == sessionExerciseId }?.sets.orEmpty().sortedBy { it.id } ==
                repo.setsOf(sessionExerciseId).sortedBy { it.id }
        }
        revisions.update { it + (sessionExerciseId to ((it[sessionExerciseId] ?: 0) + 1)) }
    }

    /** Ergebnis der letzten Aktion zum Anzeigen (Snackbar-artige Meldung); wird von der UI konsumiert. */
    val message = MutableStateFlow<String?>(null)

    fun consumeMessage() {
        message.value = null
    }

    /** Antippen des Pokal-Symbols: kurz sagen, welche Rekorde der Satz aufgestellt hat. */
    fun showRecordInfo(types: Set<RecordType>) {
        message.value = tr("Neuer Rekord: ", "New record: ") + types.sortedBy { it.ordinal }.joinToString(", ") { de.gymtracker.ui.progress.recordLabel(it) }
    }

    fun addWarmups(sessionExerciseId: Long) {
        viewModelScope.launch {
            val n = repo.addWarmups(sessionExerciseId)
            message.value = if (n > 0) tr("$n Aufwärmsätze hinzugefügt", "$n warm-up sets added") else tr("Kein Aufwärmen nötig oder noch kein Arbeitsgewicht eingetragen", "No warm-up needed or no working weight entered yet")
            bump(sessionExerciseId)
        }
    }

    fun addWarmupsForAll() {
        viewModelScope.launch {
            val s = repo.runningSessionId() ?: return@launch
            val n = repo.addWarmupsForAll(s)
            message.value = if (n > 0) tr("$n Aufwärmsätze hinzugefügt", "$n warm-up sets added") else tr("Kein Aufwärmen nötig oder noch keine Arbeitsgewichte eingetragen", "No warm-up needed or no working weights entered yet")
            session.value?.exercises?.forEach { bump(it.sessionExercise.id) }
        }
    }

    fun addDropSet(set: LoggedSetEntity) {
        viewModelScope.launch {
            val id = repo.addDropSet(set.id, set.sessionExerciseId)
            if (id == null) message.value = tr("Kein leichteres Gewicht einstellbar", "No lighter weight available")
            bump(set.sessionExerciseId)
        }
    }

    /** Verlauf der zuletzt angefragten Übung (letzte Trainingstage). */
    val history = MutableStateFlow<List<de.gymtracker.data.repo.ExerciseDay>>(emptyList())

    /** Abbrechen, sonst kann eine langsamere ältere Anfrage das Ergebnis der neuen überschreiben. */
    private var historyJob: Job? = null
    private var alternativesJob: Job? = null

    fun loadHistory(exerciseId: Long) {
        history.value = emptyList()
        historyJob?.cancel()
        historyJob = viewModelScope.launch { history.value = repo.recentDays(exerciseId) }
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
        alternativesJob?.cancel()
        alternativesJob = viewModelScope.launch { alternatives.value = withContext(Dispatchers.Default) { buildSwapOptions(sessionExerciseId) } }
    }

    private suspend fun buildSwapOptions(sessionExerciseId: Long): SwapOptions {
        val mv = de.gymtracker.data.machines.MachineVariants
        val full = repo.runningSessionId()?.let { repo.getFull(it) }
        val currentId = full?.exercises?.firstOrNull { it.sessionExercise.id == sessionExerciseId }?.exercise?.id
        val alts = repo.alternatives(sessionExerciseId, limit = 12)
        if (alts.any { it.isCardio }) {
            return SwapOptions(null, alts.mapNotNull { exercises.get(it.id) }.map { de.gymtracker.data.machines.MovementOption(it.exercise.name, it, emptyList()) })
        }
        val gym = repo.gymFor(full?.session?.gymProfileId)
        val pool = exercises.activeStrength().filter { it.exercise.id == currentId || gym?.hasMachine(it.exercise) != false }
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
            // Den Vorschlag der Ersatzübung lädt der Beobachter der Session; der einer schon begonnenen Übung ist erledigt.
            val target = repo.swapExercise(sessionExerciseId, newExerciseId)
            if (target != sessionExerciseId) {
                progress.remove(sessionExerciseId)
                suggestions.update { it - sessionExerciseId }
            }
            if (selectedId.value == sessionExerciseId) selectedId.value = target
            bump(sessionExerciseId); bump(target)
            if (old != null) message.value = tr("${old.exercise.name} getauscht", "${old.exercise.name} swapped")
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
            if (!repo.linkSuperset(sessionExerciseId)) message.value = tr("Es gibt keine passende nächste Übung für einen Supersatz", "There is no suitable next exercise for a superset")
        }
    }

    fun unlinkSuperset(sessionExerciseId: Long) {
        viewModelScope.launch { repo.unlinkSuperset(sessionExerciseId) }
    }

    /** "Weiter mit: X" im Supersatz (ohne Pause zwischen den Übungen). */
    val supersetHint = MutableStateFlow<String?>(null)

    fun addCardio(entry: CardioEntry) {
        viewModelScope.launch {
            val s = repo.runningSessionId() ?: return@launch
            repo.addCardio(s, entry, Clock.System.now())
        }
    }

    fun deleteCardio(log: CardioLogEntity) {
        viewModelScope.launch { deleted.value = repo.deleteCardio(log) }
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
            repo.updateSet(set.copy(isCompleted = completed, completedAt = if (completed) Clock.System.now() else null))
            if (!completed) {
                supersetHint.value = null
                // Der zuletzt abgehakte Satz zurückgenommen: Die Pause danach gilt nicht mehr (wie auf der Uhr).
                val latest = repo.runningSessionId()?.let { repo.getFull(it) }?.exercises.orEmpty().flatMap { it.sets }.mapNotNull { it.completedAt }.maxOrNull()
                if (set.completedAt != null && (latest == null || latest <= set.completedAt)) stopRest()
                return@launch
            }
            val full = repo.runningSessionId()?.let { repo.getFull(it) }
            val exercises = full?.exercises.orEmpty().sortedBy { it.sessionExercise.position }
            // Inzwischen beendet oder verworfen: keine Pause mehr starten.
            if (closing) return@launch
            // Pausen laufen nur, wenn sie in diesem Training eingeschaltet wurden.
            val restEnabled = settings.current.restEnabledFor(full?.session?.id)
            val after = RestRules.afterSet(
                exercises.map { e ->
                    RestExercise(
                        e.sessionExercise.id, e.sessionExercise.supersetGroup,
                        e.sets.map { RestSet(it.id, it.setType, it.parentSetId, it.isCompleted) },
                    )
                },
                set.id,
            )
            if (after.step == RestStep.WARMUP_REST) {
                if (restEnabled) startRest(settings.current.warmupRestSeconds)
                return@launch
            }
            supersetHint.value = after.nextExerciseId
                ?.let { id -> exercises.firstOrNull { it.sessionExercise.id == id }?.exercise?.name }?.let { tr("Weiter mit: $it", "Next: $it") }
            // Im Supersatz automatisch zur nächsten Übung der Runde wechseln.
            if (after.nextExerciseId != null) selectedId.value = after.nextExerciseId else if (full != null) advance(full, set.sessionExerciseId)
            when (after.step) {
                RestStep.WORKING_REST -> if (restEnabled) startRest(settings.current.restSeconds)
                RestStep.SKIP -> stopRest()
                else -> Unit
            }
        }
    }

    fun deleteSet(set: LoggedSetEntity) {
        viewModelScope.launch { deleted.value = repo.deleteSet(set) }
    }

    fun deleteExercise(se: SessionExerciseEntity) {
        viewModelScope.launch { deleted.value = repo.deleteSessionExercise(se) }
    }

    /** Das zuletzt Gelöschte, solange die UI "Rückgängig" anbietet. */
    val deleted = MutableStateFlow<DeletedEntry?>(null)

    fun undoDelete() {
        val d = deleted.value ?: return
        deleted.value = null
        viewModelScope.launch {
            repo.undoDelete(d)
            d.exercise?.let { selectedId.value = it.id }
        }
    }

    fun updateExerciseNotes(se: SessionExerciseEntity, notes: String) {
        viewModelScope.launch { repo.updateSessionExercise(se.copy(notes = notes)) }
    }

    fun finish(onDone: (FinishResult) -> Unit) = finishWithSummary { result, _ -> onDone(result) }

    /** Beendet das Training und liefert, wenn es gespeichert wurde, den Überblick für den Abschlussbildschirm. */
    fun finishWithSummary(onDone: (FinishResult, WorkoutSummary?) -> Unit) {
        viewModelScope.launch {
            val id = repo.runningSessionId() ?: return@launch
            closing = true
            stopRest()
            restNotifier.stop()
            val result = repo.finish(id, Clock.System.now())
            val summary = if (result == FinishResult.SAVED) repo.getFull(id)?.let(WorkoutSummary::of) else null
            onDone(result, summary)
        }
    }

    /** Nur einmal je Training fragen, auch wenn man es verlässt und fortsetzt. */
    fun shouldAskLocker(sessionId: Long): Boolean = settings.current.askLocker && settings.lockerAskedSessionId != sessionId

    fun lockerAsked(sessionId: Long) { settings.lockerAskedSessionId = sessionId }

    fun stopAskingLocker() {
        settings.setAskLocker(false)
        message.value = tr("Spindnummer wird nicht mehr abgefragt. Ändern unter Einstellungen, Training und Timer.", "You will no longer be asked for a locker number. Change this in Settings, Workout and timer.")
    }

    /** Spindnummer des laufenden Trainings setzen; leer löscht sie. */
    fun setLocker(value: String) {
        val s = session.value?.session ?: return
        viewModelScope.launch { repo.setLocker(s.id, value) }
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
        restTimer.value = RestTimerState.start(seconds, Clock.System.now().toEpochMilliseconds())
    }

    fun adjustRest(deltaSeconds: Int) {
        val current = restTimer.value ?: return
        restTimer.value = current.adjust(deltaSeconds, Clock.System.now().toEpochMilliseconds())
    }

    /** Beendet nur die Pause; die Trainings-Benachrichtigung bleibt (ohne Countdown). */
    fun stopRest() {
        restTimer.value = null
    }

    /** Setzt die Standardpause für diese und künftige Trainings. */
    fun setDefaultRest(seconds: Int) {
        settings.setRestSeconds(seconds)
    }

    private suspend fun awaitRestEnd(state: RestTimerState) {
        // Endete schon, während der Bildschirm zu war: nicht nachträglich vibrieren.
        if (state.isFinished(Clock.System.now().toEpochMilliseconds())) {
            restTimer.compareAndSet(state, null)
            return
        }
        delay(state.remainingMs(Clock.System.now().toEpochMilliseconds()))
        // Im Hintergrund meldet der Service das Pausenende, sonst vibriert es doppelt.
        if (AppState.inForeground) haptics.restFinished()
        // Kurz sichtbar lassen, dann ausblenden.
        delay(3_000)
        restTimer.compareAndSet(state, null)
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
                minutes = s.endedAt?.let { (it - s.startedAt).inWholeMinutes } ?: 0,
                exerciseCount = full.exercises.size,
                workingSets = de.gymtracker.core.workout.WorkoutMath.workingSetCount(sets),
                tonnageKg = full.tonnageKg(),
                cardioCount = full.cardio.size,
                lockerNumber = s.lockerNumber,
            )
        }
    }
}
