package de.gymtracker.data.watch

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.model.ExerciseCategory
import de.gymtracker.core.program.WeekdaySchedule
import de.gymtracker.core.time.today
import de.gymtracker.core.watch.WatchCardio
import de.gymtracker.core.watch.WatchCardioLog
import de.gymtracker.core.watch.WatchCodec
import de.gymtracker.core.watch.WatchDay
import de.gymtracker.core.watch.WatchEvent
import de.gymtracker.core.watch.WatchExercise
import de.gymtracker.core.watch.WatchFinished
import de.gymtracker.core.watch.WatchFlow
import de.gymtracker.core.watch.WatchIds
import de.gymtracker.core.watch.WatchRest
import de.gymtracker.core.watch.WatchSet
import de.gymtracker.core.watch.WatchState
import de.gymtracker.core.watch.WatchWorkout
import de.gymtracker.core.workout.CardioEntry
import de.gymtracker.core.workout.CardioMath
import de.gymtracker.core.workout.RestTimerState
import de.gymtracker.core.workout.WorkoutMath
import de.gymtracker.data.KeyValueStore
import de.gymtracker.data.LiveWorkout
import de.gymtracker.data.RestNotifier
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.CardioLogEntity
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.SessionExerciseEntity
import de.gymtracker.data.db.entity.SessionExerciseWithSets
import de.gymtracker.data.db.entity.SessionFull
import de.gymtracker.data.db.entity.SessionVitalsEntity
import de.gymtracker.data.db.entity.WorkoutSessionEntity
import de.gymtracker.data.db.withTransaction
import de.gymtracker.data.repo.GymRepository
import de.gymtracker.data.repo.ProgramRepository
import de.gymtracker.data.repo.WorkoutRepository
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.data.settings.WeekdayStore
import de.gymtracker.ui.training.toLite
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Handy-Seite des Abgleichs mit der Uhr: liefert den Stand für die Uhr und trägt deren Eingaben in die Datenbank ein.
 * Wie die Texte übertragen werden, weiß nur die Plattform.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WatchSync(
    private val db: GymDatabase,
    private val workouts: WorkoutRepository,
    private val programs: ProgramRepository,
    private val gyms: GymRepository,
    private val weekdays: WeekdayStore,
    private val settings: SettingsStore,
    private val live: LiveWorkout,
    private val restNotifier: RestNotifier,
    private val prefs: KeyValueStore,
    private val appVersion: String,
) {
    private val dao = db.sessionDao()
    private val mutex = Mutex()
    private val applied = MutableStateFlow(prefs.getString(KEY_APPLIED, null).orEmpty().split('\n').filter { it.isNotEmpty() })

    /** Letztes Öffnen der Uhr-App. 0 = noch nie: Ohne Uhr rechnet und sendet das Handy nichts. */
    private val seenAt = MutableStateFlow(prefs.getLong(KEY_SEEN, 0L))

    /** Die Uhr-App ist neu genug für Cardio. */
    private val cardio = MutableStateFlow(prefs.getBoolean(KEY_CARDIO, false))

    /** Stand für die Uhr, als Text für die Übertragung. Bleibt still, bis sich zum ersten Mal eine Uhr meldet. */
    val outgoing: Flow<String> get() = state.map(WatchCodec::encode)

    val state: Flow<WatchState>
        get() = seenAt.map { it > 0 }.distinctUntilChanged().flatMapLatest { if (it) buildState() else emptyFlow() }.distinctUntilChanged()

    /** Trainings, die auf der Uhr gestartet wurden: Dort ist die App schon offen. */
    private val startedOnWatch = mutableSetOf<Long>()

    /** Meldet jedes am Handy gestartete Training, damit sich die Uhr-App öffnet. */
    val phoneStarts: Flow<Unit>
        get() = workouts.observeRunning().map { it?.startedAt?.toEpochMilliseconds() }.distinctUntilChanged()
            .drop(1) // Stand beim App-Start, kein neues Training
            .filter { it != null && it !in startedOnWatch && seenAt.value > 0 }.map { }

    /** Jede Änderung löst nur aus. Gelesen wird danach neu und alles zusammen, siehe [current]. */
    private fun buildState(): Flow<WatchState> {
        val content: Flow<Any?> = workouts.observeRunning().map { it?.id }.distinctUntilChanged().flatMapLatest { id ->
            if (id != null) workouts.observeFull(id) else combine(
                workouts.observeHistory(), programs.observePrograms(false), weekdays.version, gyms.observeAll(), seenAt,
            ) { it.toList() }
        }
        return combine(content, live.rest, settings.settings, applied, cardio) { _, _, _, _, _ -> }.conflate().map { current() }
    }

    /**
     * Die Liste verarbeiteter Eingaben wird vor der Datenbank gelesen. Umgekehrt könnte eine Eingabe als erledigt gelten, deren
     * Wirkung noch fehlt: Die Uhr spränge kurz zurück und wieder vor.
     */
    private suspend fun current(): WatchState {
        val ids = applied.value
        val running = workouts.runningSessionId()?.let { workouts.getFull(it) }
        val s = settings.current
        val content = if (running == null) idle() else WatchState(
            workout = running.toWatch().copy(
                restEnabled = s.restEnabledFor(running.session.id),
                rest = live.rest.value?.let { WatchRest(it.totalSeconds, it.endAtMs) },
            ),
        )
        return content.copy(
            appVersion = appVersion, language = de.gymtracker.core.i18n.AppLocale.language.tag, unit = s.unit, showRir = s.showRir, restSeconds = s.restSeconds, warmupRestSeconds = s.warmupRestSeconds,
            applied = ids,
            setEditing = true,
        )
    }

    /** Ohne laufendes Training: Tage der aktuellen Planwoche und das zuletzt beendete Training. */
    private suspend fun idle(): WatchState {
        val next = programs.nextDay(today().dayOfWeek, weekdays::overrides)
        return WatchState(
            days = next?.weekDays.orEmpty().map { (dayId, name) ->
                val suggested = dayId == next?.dayId
                WatchDay(
                    dayId = dayId,
                    name = name,
                    label = if (suggested && next?.scheduledToday == true) tr("Heute", "Today") else next?.weekdays?.get(dayId)?.let(WeekdaySchedule::longLabel).orEmpty(),
                    suggested = suggested,
                    // Die Nummern bleiben die des ganzen Tages, auch wenn eine ältere Uhr kein Cardio kennt, siehe findExercise.
                    exercises = workouts.previewDay(dayId).mapIndexedNotNull { e, p ->
                        if (!p.exercise.fitsWatch()) null else WatchExercise(
                            id = WatchIds.exercise(e),
                            exerciseId = p.exercise.id,
                            name = p.exercise.name,
                            supersetGroup = p.entry.supersetGroup,
                            sets = p.sets.mapIndexed { i, s -> s.toWatch().copy(id = WatchIds.set(e, i)) },
                            cardio = p.exercise.toCardio(p.entry.plannedExerciseId),
                        )
                    },
                )
            },
            finished = workouts.observeHistory().first().firstOrNull { !it.isBackfilled }?.let { finished(it) },
        )
    }

    private suspend fun finished(session: WorkoutSessionEntity): WatchFinished? {
        val end = session.endedAt?.takeIf { Clock.System.now() - it < 1.hours } ?: return null
        val sets = workouts.getFull(session.id)?.exercises.orEmpty().flatMap { it.sets }.map { it.toLite() }
        return WatchFinished(
            session.startedAt.toEpochMilliseconds(), end.toEpochMilliseconds(), session.name,
            WorkoutMath.workingSetCount(sets), WorkoutMath.tonnageKg(sets), session.lockerNumber,
        )
    }

    private fun ExerciseEntity.fitsWatch() = category != ExerciseCategory.CARDIO || this@WatchSync.cardio.value

    private suspend fun ExerciseEntity.toCardio(plannedId: Long?, logs: List<CardioLogEntity> = emptyList()): WatchCardio? =
        if (category != ExerciseCategory.CARDIO) null else WatchCardio(
            CardioMath.activityOf(externalId, name), plannedId?.let { workouts.cardioTarget(it) },
            logs.filter { it.exerciseId == id }.map { WatchCardioLog(it.performedAt.toEpochMilliseconds(), it.durationSeconds, it.distanceMeters, it.kcal) },
        )

    private suspend fun SessionFull.toWatch() =
        WatchWorkout(
            startedAtMs = session.startedAt.toEpochMilliseconds(),
            name = session.name,
            locker = session.lockerNumber,
            exercises = ordered().filter { it.exercise.fitsWatch() }.map { e ->
                WatchExercise(
                    id = e.sessionExercise.id,
                    exerciseId = e.exercise.id,
                    name = e.exercise.name,
                    supersetGroup = e.sessionExercise.supersetGroup,
                    sets = e.orderedSets().map { it.toWatch() },
                    cardio = e.exercise.toCardio(e.sessionExercise.plannedExerciseId, cardio),
                )
            },
        )

    private fun LoggedSetEntity.toWatch() = WatchSet(id, setType, weightKg, reps, rir, isCompleted, parentSetId, completedAt?.toEpochMilliseconds())

    private fun SessionFull.ordered() = exercises.sortedBy { it.sessionExercise.position }
    private fun SessionExerciseWithSets.orderedSets() = sets.sortedBy { it.position }

    /** Verarbeitet die Liste der Uhr. Schon verarbeitete Eingaben werden übersprungen, unlesbarer Text wird ignoriert. */
    suspend fun receive(text: String) {
        val outbox = WatchCodec.outbox(text) ?: return
        mutex.withLock {
            for (event in outbox.events) {
                if (event.id in applied.value) continue
                apply(event)
                val ids = (applied.value + event.id).takeLast(REMEMBERED)
                prefs.edit { putString(KEY_APPLIED, ids.joinToString("\n")) }
                applied.value = ids
            }
            // Erst jetzt melden: Beim allerersten Kontakt enthält der Stand dann schon die Eingaben.
            if (outbox.openedAtMs > 0) {
                prefs.edit {
                    putLong(KEY_SEEN, outbox.openedAtMs)
                    putBoolean(KEY_CARDIO, outbox.cardio)
                }
                cardio.value = outbox.cardio
                seenAt.value = outbox.openedAtMs
            }
        }
    }

    private suspend fun apply(event: WatchEvent) {
        val startedAt = Instant.fromEpochMilliseconds(event.workout)
        val session = dao.startedAt(startedAt)
        if (event is WatchEvent.Start) {
            // Läuft am Handy schon ein anderes Training, entsteht dieses daneben. So geht kein Satz verloren.
            startedOnWatch += event.workout
            if (session == null && db.programDao().getDay(event.dayId) != null) workouts.startFromDay(event.dayId, startedAt, parallel = true)
            return
        }
        // Am Handy verworfen: Die Eingabe hat kein Ziel mehr.
        if (session == null) return
        val running = session.endedAt == null
        when (event) {
            is WatchEvent.LogSet -> log(session, event)
            is WatchEvent.Cardio -> logCardio(session, event)
            is WatchEvent.AddSet -> if (running) add(session, event)
            is WatchEvent.RemoveSet -> if (running) remove(session, event)
            is WatchEvent.ReopenSet -> if (running) reopen(session, event)
            is WatchEvent.Rest -> if (running) {
                live.rest.value = event.rest?.let { RestTimerState(it.totalSeconds, it.endAtMs) }?.takeIf { !it.isFinished(Clock.System.now().toEpochMilliseconds()) }
            }
            is WatchEvent.RestEnabled -> if (running) {
                settings.setRestEnabled(session.id, event.enabled)
                if (!event.enabled) live.rest.value = null
            }
            is WatchEvent.Locker -> workouts.setLocker(session.id, event.number)
            is WatchEvent.Finish -> if (running) {
                live.rest.value = null
                workouts.finish(session.id, Instant.fromEpochMilliseconds(maxOf(event.atMs, event.workout + 1)))
                restNotifier.stop()
            }
            is WatchEvent.Vitals -> if (!event.vitals.isEmpty) dao.upsertVitals(SessionVitalsEntity.of(session.id, event.vitals))
            is WatchEvent.Start -> Unit
        }
    }

    private suspend fun log(session: WorkoutSessionEntity, event: WatchEvent.LogSet) {
        val doneAt = Instant.fromEpochMilliseconds(event.atMs)
        val target = db.withTransaction {
            val exercises = dao.getFull(session.id)?.ordered().orEmpty()
            val exercise = findExercise(exercises, event.exercise, event.exerciseId)
            // Am Handy entfernt oder getauscht: Der Satz wurde trotzdem gemacht, also Übung wieder anhängen.
            val exerciseRow = exercise?.sessionExercise?.id ?: run {
                if (db.exerciseDao().getWithMuscles(event.exerciseId) == null) return@withTransaction null
                dao.insertSessionExercise(SessionExerciseEntity(sessionId = session.id, exerciseId = event.exerciseId, position = dao.maxExercisePosition(session.id) + 1))
            }
            val sets = exercise?.orderedSets().orEmpty()
            // Derselbe Satz noch einmal (doppelt übertragen oder auf der Uhr geändert) ist an der Uhrzeit zu erkennen.
            val set = sets.firstOrNull { it.isCompleted && it.completedAt == doneAt } ?: findSet(session, sets, event.set)
            val before = sets.takeWhile { it.id != set?.id }.map { it.toWatch() }
            val parent = WatchFlow.dropParent(event.type, set?.parentSetId, before)
            if (set != null) {
                dao.updateSet(set.copy(setType = event.type, parentSetId = parent, weightKg = event.weightKg, reps = event.reps, rir = event.rir, isCompleted = true, completedAt = set.completedAt.takeIf { set.isCompleted } ?: doneAt))
            } else {
                dao.insertSet(
                    LoggedSetEntity(
                        sessionExerciseId = exerciseRow, position = (sets.lastOrNull()?.position ?: -1) + 1,
                        setType = event.type, parentSetId = parent, weightKg = event.weightKg, reps = event.reps, rir = event.rir, completedAt = doneAt,
                    ),
                )
            }
            exerciseRow
        }
        target?.let { live.changed.emit(it) }
    }

    private suspend fun add(session: WorkoutSessionEntity, event: WatchEvent.AddSet) {
        val exercise = findExercise(dao.getFull(session.id)?.ordered().orEmpty(), event.exercise, event.exerciseId) ?: return
        val sets = exercise.orderedSets()
        if (findSet(session, sets, event.atMs) != null) return
        dao.insertSet(
            LoggedSetEntity(
                sessionExerciseId = exercise.sessionExercise.id, position = (sets.lastOrNull()?.position ?: -1) + 1,
                // Offen, der Zeitpunkt ist nur die Kennung der Uhr. Beim Abhaken am Handy wird er überschrieben.
                weightKg = event.weightKg, reps = event.reps, rir = event.rir, isCompleted = false, completedAt = Instant.fromEpochMilliseconds(event.atMs),
            ),
        )
        live.changed.emit(exercise.sessionExercise.id)
    }

    private suspend fun remove(session: WorkoutSessionEntity, event: WatchEvent.RemoveSet) {
        val exercise = findExercise(dao.getFull(session.id)?.ordered().orEmpty(), event.exercise, event.exerciseId) ?: return
        dao.deleteSet(findSet(session, exercise.orderedSets(), event.set) ?: return)
        live.changed.emit(exercise.sessionExercise.id)
    }

    private suspend fun logCardio(session: WorkoutSessionEntity, event: WatchEvent.Cardio) {
        val full = dao.getFull(session.id) ?: return
        val at = Instant.fromEpochMilliseconds(event.log.atMs)
        if (event.log.durationSeconds <= 0 || full.cardio.any { it.performedAt == at }) return
        workouts.addCardio(
            session.id,
            CardioEntry(
                event.activity, event.log.durationSeconds, event.log.distanceMeters?.takeIf { it > 0 }, kcal = event.log.kcal?.takeIf { it in 1..CardioMath.MAX_KCAL },
                exerciseId = event.exerciseId.takeIf { db.exerciseDao().exists(it) },
            ),
            at,
        )
        findExercise(full.ordered(), event.exercise, event.exerciseId)?.let { live.changed.emit(it.sessionExercise.id) }
    }

    private suspend fun reopen(session: WorkoutSessionEntity, event: WatchEvent.ReopenSet) {
        val exercise = findExercise(dao.getFull(session.id)?.ordered().orEmpty(), event.exercise, null) ?: return
        val set = findSet(session, exercise.orderedSets(), event.set) ?: return
        // Auf der Uhr hinzugefügt: Zurücknehmen entfernt den Satz wieder.
        if (WatchIds.isAdded(event.set)) dao.deleteSet(set) else dao.updateSet(set.copy(isCompleted = false, completedAt = null))
        live.changed.emit(exercise.sessionExercise.id)
    }

    /** [exerciseId] null = nicht prüfen, ob an dieser Stelle noch dieselbe Übung steht. */
    private fun findExercise(exercises: List<SessionExerciseWithSets>, id: Long, exerciseId: Long?): SessionExerciseWithSets? {
        val found = if (id < 0) exercises.getOrNull(WatchIds.exerciseIndex(id)) else exercises.firstOrNull { it.sessionExercise.id == id }
        if (exerciseId == null || found?.exercise?.id == exerciseId) return found
        return exercises.firstOrNull { it.exercise.id == exerciseId }
    }

    /** Die Stelle gilt nur, solange das Training läuft: Beim Beenden fallen offene Sätze weg und die Stellen verrutschen. */
    private fun findSet(session: WorkoutSessionEntity, sets: List<LoggedSetEntity>, id: Long): LoggedSetEntity? = when {
        WatchIds.isAdded(id) -> sets.firstOrNull { it.completedAt?.toEpochMilliseconds() == id }
        id >= 0 -> sets.firstOrNull { it.id == id }
        session.endedAt == null -> sets.getOrNull(WatchIds.setIndex(id))
        else -> null
    }

    companion object {
        const val PREFS = "watch"
        private const val KEY_APPLIED = "applied"
        private const val KEY_SEEN = "seenAt"
        private const val KEY_CARDIO = "cardio"
        private const val REMEMBERED = 300
    }
}
