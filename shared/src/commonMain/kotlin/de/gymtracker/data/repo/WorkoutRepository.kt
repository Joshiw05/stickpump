package de.gymtracker.data.repo

import de.gymtracker.core.i18n.tr
import de.gymtracker.data.db.withTransaction
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Mechanic
import de.gymtracker.core.model.SetType
import de.gymtracker.core.program.WeekdaySchedule
import de.gymtracker.core.progression.Suggestion
import de.gymtracker.core.watch.WorkoutVitals
import de.gymtracker.core.workout.CardioEntry
import de.gymtracker.core.workout.CardioMath
import de.gymtracker.core.workout.DropSets
import de.gymtracker.core.workout.WarmupCalculator
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.dao.ProgramDao
import de.gymtracker.data.db.dao.SessionDao
import de.gymtracker.data.db.entity.CardioLogEntity
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.ProgramDayWithExercises
import de.gymtracker.data.db.entity.SessionExerciseEntity
import de.gymtracker.data.db.entity.SessionFull
import de.gymtracker.data.db.entity.SetHistoryRow
import de.gymtracker.data.db.entity.WorkoutSessionEntity
import de.gymtracker.data.db.entity.warmupsFirst
import de.gymtracker.data.stats.toRecordSet
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Ergebnis von [WorkoutRepository.finish]. */
enum class FinishResult { SAVED, DISCARDED_EMPTY }

/** Gelöschtes aus einem Training, solange die UI "Rückgängig" anbietet, siehe [WorkoutRepository.undoDelete]. */
class DeletedEntry(
    val exercise: SessionExerciseEntity? = null,
    /** Beim Löschen eines Satzes auch seine Drop-Sätze. */
    val sets: List<LoggedSetEntity> = emptyList(),
    val cardio: CardioLogEntity? = null,
) {
    val message: String get() = when {
        exercise != null -> tr("Übung entfernt", "Exercise removed")
        cardio != null -> tr("Cardio gelöscht", "Cardio deleted")
        else -> tr("Satz gelöscht", "Set deleted")
    }
}

/** Der Platzhalter einer Cardioübung entfällt beim Beenden, seine Notiz zieht an die eingetragene Einheit um. */
private suspend fun SessionDao.keepCardioNotes(sessionId: Long) {
    val full = getFull(sessionId) ?: return
    for (ex in full.exercises.filter { it.sessionExercise.notes.isNotBlank() }) {
        val log = full.cardio.firstOrNull { it.exerciseId == ex.exercise.id && it.notes.isBlank() } ?: continue
        updateCardio(log.copy(notes = ex.sessionExercise.notes))
    }
}

/** Beendet die Session ohne offene Sätze und leere Übungen. Bleibt nichts übrig, wird sie gelöscht. */
internal suspend fun SessionDao.closeSession(sessionId: Long, end: Instant): FinishResult {
    detachCompletedDrops(sessionId)
    deleteUncompletedSets(sessionId)
    keepCardioNotes(sessionId)
    deleteEmptyExercises(sessionId)
    if (exerciseCount(sessionId) == 0 && cardioCount(sessionId) == 0) {
        deleteSessionById(sessionId)
        return FinishResult.DISCARDED_EMPTY
    }
    finish(sessionId, end)
    return FinishResult.SAVED
}

class WorkoutRepository(
    private val db: GymDatabase,
    private val dao: SessionDao,
    private val programDao: ProgramDao,
    private val progression: ProgressionService,
) {
    /** ID der laufenden Session, direkt aus der Datenbank (unabhängig vom UI-Zustand). */
    suspend fun runningSessionId(): Long? = dao.getRunning()?.id

    suspend fun lastOrderOfDay(programDayId: Long, sessionId: Long): List<String> =
        db.sessionDao().lastOrderOfDay(programDayId, sessionId)

    fun observeRunning(): Flow<WorkoutSessionEntity?> = dao.observeRunning()
    fun observeFull(id: Long): Flow<SessionFull?> = dao.observeFull(id)
    fun observeVitals(id: Long): Flow<WorkoutVitals?> = dao.observeVitals(id).map { it?.toVitals() }
    fun observeHistory(): Flow<List<WorkoutSessionEntity>> = dao.observeHistory()
    suspend fun getFull(id: Long): SessionFull? = dao.getFull(id)

    /** Neueste zuerst. In Blöcken, weil SQLite nur 999 Werte je Abfrage sicher annimmt. */
    suspend fun getFull(ids: List<Long>): List<SessionFull> = ids.chunked(500).flatMap { dao.getFull(it) }

    /** Startet eine leere Session. Läuft bereits eine, wird deren ID zurückgegeben. */
    suspend fun startSession(name: String, now: Instant, gymProfileId: Long? = null): Long =
        db.withTransaction {
            dao.getRunning()?.id ?: dao.insertSession(
                WorkoutSessionEntity(name = name, startedAt = now, gymProfileId = gymProfileId ?: db.gymProfileDao().getDefault()?.id),
            )
        }

    /** Eine Übung eines Plantags mit fertig berechneten Sätzen, noch ohne Session (IDs sind 0). */
    data class PreparedExercise(val exercise: ExerciseEntity, val entry: SessionExerciseEntity, val sets: List<LoggedSetEntity>, val progress: PlannedProgress? = null)

    /** Beim Start berechnete Vorschläge (Session, Session-Übung -> Vorschlag), siehe [takeProgress]. */
    private var startProgress: Pair<Long, Map<Long, PlannedProgress>>? = null

    /** Die beim Start schon berechneten Vorschläge, einmalig: Der Trainings-Bildschirm rechnet sie sonst sofort noch einmal aus. */
    fun takeProgress(sessionId: Long): Map<Long, PlannedProgress> =
        startProgress?.takeIf { it.first == sessionId }?.second.orEmpty().also { startProgress = null }

    /**
     * Übungen und Sätze eines Plantags, wie sie beim Start entstehen: Sätze aus dem Plan, Gewicht und
     * Wiederholungen der Arbeitssätze aus der Progressionsengine (Deload-Woche halbiert die Sätze).
     * Ein festes Zielgewicht im Plan hat Vorrang. Alle Sätze sind offen (nicht abgehakt).
     */
    private suspend fun prepare(day: ProgramDayWithExercises, gymId: Long?): List<PreparedExercise> =
        day.exercises.sortedBy { it.plannedExercise.position }.map { pe ->
            val progress = progression.progress(pe.plannedExercise.id, gymId)
            val suggestion = progress?.base
            val planned = pe.sets.sortedBy { it.position }
            fun fixed(type: SetType) = planned.filter { it.setType == type }.map { p ->
                LoggedSetEntity(
                    sessionExerciseId = 0, position = 0, setType = p.setType,
                    weightKg = p.targetWeightKg ?: 0.0, reps = p.repsMin, rir = p.targetRir, isCompleted = false,
                )
            }
            val working = planned.filter { it.setType == SetType.WORKING }
                .let { w -> if (suggestion != null && suggestion.sets < w.size) w.take(suggestion.sets) else w }
                .mapIndexed { i, p ->
                    LoggedSetEntity(
                        sessionExerciseId = 0,
                        position = 0,
                        setType = SetType.WORKING,
                        weightKg = p.targetWeightKg ?: suggestion?.weightKg ?: 0.0,
                        reps = suggestion?.reps?.getOrNull(i) ?: suggestion?.reps?.lastOrNull() ?: p.repsMin,
                        rir = suggestion?.targetRir ?: p.targetRir,
                        isCompleted = false,
                    )
                }
            PreparedExercise(
                pe.exercise,
                SessionExerciseEntity(
                    sessionId = 0,
                    exerciseId = pe.exercise.id,
                    plannedExerciseId = pe.plannedExercise.id,
                    position = pe.plannedExercise.position,
                    supersetGroup = pe.plannedExercise.supersetGroup,
                    notes = pe.plannedExercise.notes,
                ),
                (fixed(SetType.WARMUP) + working + fixed(SetType.DROP)).mapIndexed { i, s -> s.copy(position = i) },
                progress,
            )
        }

    /** Vorschau eines Plantags im Standard-Gym, ohne etwas anzulegen. */
    suspend fun previewDay(dayId: Long): List<PreparedExercise> =
        programDao.getDay(dayId)?.let { prepare(it, db.gymProfileDao().getDefault()?.id) }.orEmpty()

    /**
     * Startet eine Session aus einem Plantag, Inhalt siehe [prepare]. Läuft bereits eine Session, wird deren ID
     * zurückgegeben. Mit [parallel] entsteht trotzdem eine neue: für ein Training, das auf der Uhr ohne Handy begann.
     */
    suspend fun startFromDay(dayId: Long, now: Instant, gymProfileId: Long? = null, parallel: Boolean = false): Long = db.withTransaction {
        if (!parallel) dao.getRunning()?.let { return@withTransaction it.id }
        val day = programDao.getDay(dayId) ?: error("Plan day $dayId not found")
        val gymId = gymProfileId ?: db.gymProfileDao().getDefault()?.id
        val sessionId = dao.insertSession(
            WorkoutSessionEntity(
                name = de.gymtracker.core.program.WeekdaySchedule.cleanName(day.day.name),
                startedAt = now,
                programDayId = dayId,
                gymProfileId = gymId,
            ),
        )
        val progress = mutableMapOf<Long, PlannedProgress>()
        for (p in prepare(day, gymId)) {
            val seId = dao.insertSessionExercise(p.entry.copy(sessionId = sessionId))
            p.progress?.let { progress[seId] = it }
            var root: Long? = null
            p.sets.forEach {
                val id = dao.insertSet(it.copy(sessionExerciseId = seId, parentSetId = root.takeIf { _ -> it.setType == SetType.DROP }))
                if (it.setType == SetType.WORKING) root = id
            }
        }
        startProgress = sessionId to progress
        sessionId
    }

    private suspend fun isCardio(exerciseId: Long) = db.exerciseDao().isCardio(exerciseId) == true

    /** Fügt eine Übung hinzu, inklusive eines ersten, vorbefüllten und noch offenen Satzes. Cardio hat keine Sätze. */
    suspend fun addExercise(sessionId: Long, exerciseId: Long): Long = db.withTransaction {
        val seId = dao.insertSessionExercise(
            SessionExerciseEntity(
                sessionId = sessionId,
                exerciseId = exerciseId,
                position = dao.maxExercisePosition(sessionId) + 1,
            ),
        )
        if (!isCardio(exerciseId)) addSet(seId)
        seId
    }

    /**
     * Fügt einen offenen Satz an. Vorbefüllung: letzter Arbeitssatz dieser Übung in der Session,
     * sonst der erste Arbeitssatz der letzten abgeschlossenen Session, sonst leer (0).
     */
    suspend fun addSet(sessionExerciseId: Long, type: SetType = SetType.WORKING): Long = db.withTransaction {
        val sets = dao.setsOf(sessionExerciseId)
        val last = sets.lastOrNull()
        val se = dao.getSessionExercise(sessionExerciseId)
        // Nicht der letzte Satz überhaupt: Ein Aufwärm- oder Drop-Satz ist leichter als der nächste Arbeitssatz.
        val seed = sets.lastOrNull { it.setType == type }?.let { Triple(it.weightKg, it.reps, it.rir) }
            ?: se?.let { lastPerformance(it.exerciseId).firstOrNull() }?.let { Triple(it.weightKg, it.reps, it.rir) }
            ?: last?.let { Triple(it.weightKg, it.reps, it.rir) }
        dao.insertSet(
            LoggedSetEntity(
                sessionExerciseId = sessionExerciseId,
                position = (last?.position ?: -1) + 1,
                setType = type,
                weightKg = seed?.first ?: 0.0,
                reps = seed?.second ?: 0,
                rir = seed?.third,
                isCompleted = false,
            ),
        )
    }

    suspend fun updateSet(set: LoggedSetEntity) = dao.updateSet(linked(set))

    /**
     * Nur Drop-Sätze hängen an einem Ausgangssatz. Ohne das Lösen würde ein zum Arbeitssatz gemachter Drop-Satz
     * beim Löschen seines früheren Ausgangssatzes mit gelöscht.
     */
    private suspend fun linked(set: LoggedSetEntity): LoggedSetEntity = when {
        set.setType != SetType.DROP -> if (set.parentSetId == null) set else set.copy(parentSetId = null)
        set.parentSetId != null -> set
        else -> {
            val root = dao.setsOf(set.sessionExerciseId).lastOrNull { it.position < set.position && it.setType != SetType.WARMUP }
            set.copy(parentSetId = root?.let { it.parentSetId ?: it.id })
        }
    }

    suspend fun setsOf(sessionExerciseId: Long): List<LoggedSetEntity> = dao.setsOf(sessionExerciseId)

    /** Löscht einen Satz samt seiner Drop-Sätze. */
    suspend fun deleteSet(set: LoggedSetEntity): DeletedEntry = db.withTransaction {
        val gone = dao.setsOf(set.sessionExerciseId).filter { it.id == set.id || it.parentSetId == set.id }
        dao.deleteSet(set)
        DeletedEntry(sets = gone)
    }

    suspend fun deleteSessionExercise(se: SessionExerciseEntity): DeletedEntry = db.withTransaction {
        val gone = DeletedEntry(exercise = dao.getSessionExercise(se.id), sets = dao.setsOf(se.id))
        dao.deleteSessionExercise(se)
        gone
    }

    /** Legt Gelöschtes mit den alten IDs wieder an. Ist das Training oder die Übung inzwischen weg, passiert nichts. */
    suspend fun undoDelete(d: DeletedEntry) = db.withTransaction {
        d.exercise?.let { if (dao.getSession(it.sessionId) != null) dao.insertSessionExercise(it) }
        d.cardio?.let { c -> if (c.sessionId?.let { dao.getSession(it) } != null) dao.insertCardio(c) }
        val seId = d.sets.firstOrNull()?.sessionExerciseId ?: return@withTransaction
        if (dao.getSessionExercise(seId) == null) return@withTransaction
        val known = dao.setsOf(seId).map { it.id }.toMutableSet()
        // Ausgangssätze vor ihren Drop-Sätzen (Fremdschlüssel auf den Elternsatz).
        d.sets.sortedBy { it.parentSetId != null }.forEach { s ->
            known += dao.insertSet(s.copy(parentSetId = s.parentSetId?.takeIf { it in known }))
        }
    }

    suspend fun updateSessionExercise(se: SessionExerciseEntity) = dao.updateSessionExercise(se)
    /** Nur die Spindnummer schreiben: eine ältere Kopie der Session könnte sonst ein Training wieder öffnen. */
    suspend fun setLocker(sessionId: Long, number: String?) = dao.setLocker(sessionId, number?.trim()?.ifBlank { null })
    suspend fun updateSession(session: WorkoutSessionEntity) = dao.updateSession(session)

    /**
     * Beendet die Session. Offene (nicht abgehakte) Sätze und leere Übungen werden entfernt.
     * Bleibt nichts übrig, wird die Session verworfen.
     */
    suspend fun finish(sessionId: Long, now: Instant): FinishResult = db.withTransaction {
        dao.closeSession(sessionId, now)
    }

    /** Verwirft ein laufendes Training: mit abgehakten Sätzen oder Cardio in den Papierkorb, sonst endgültig. */
    suspend fun discard(sessionId: Long) {
        val full = dao.getFull(sessionId) ?: return
        if (full.cardio.isNotEmpty() || full.exercises.any { e -> e.sets.any { it.isCompleted } }) db.trashSession(sessionId) else dao.deleteSessionById(sessionId)
    }

    /** Löscht ein Training aus der Historie in den Papierkorb. */
    suspend fun trash(sessionId: Long) = db.trashSession(sessionId)

    // Historie bearbeiten und nachtragen

    /** Längstes erlaubtes Training beim Nachtragen oder Ändern der Zeiten. */
    private val maxDuration = 24.hours

    private fun validateTimes(startedAt: Instant, endedAt: Instant, now: Instant) {
        require(endedAt > startedAt) { tr("Das Ende muss nach dem Start liegen.", "The end must be after the start.") }
        require((endedAt - startedAt) <= maxDuration) { tr("Ein Training darf höchstens 24 Stunden dauern.", "A workout can last 24 hours at most.") }
        require(startedAt <= now + 60.seconds) { tr("Der Start darf nicht in der Zukunft liegen.", "The start must not be in the future.") }
    }

    /**
     * Legt ein bereits beendetes Training in der Vergangenheit an (`isBackfilled`). Es hat zunächst keine Übungen.
     * Sets zählen erst, wenn Wiederholungen eingetragen sind (siehe [saveEditedSet]).
     */
    suspend fun createBackfilled(name: String, startedAt: Instant, durationMinutes: Int, now: Instant, gymProfileId: Long? = null): Long {
        require(durationMinutes in 1..24 * 60) { tr("Dauer muss zwischen 1 Minute und 24 Stunden liegen.", "Duration must be between 1 minute and 24 hours.") }
        val end = startedAt.plus((durationMinutes * 60L).seconds)
        validateTimes(startedAt, end, now)
        return dao.insertSession(
            WorkoutSessionEntity(
                name = name.trim().ifBlank { tr("Nachgetragenes Training", "Added workout") },
                startedAt = startedAt,
                endedAt = end,
                gymProfileId = gymProfileId ?: db.gymProfileDao().getDefault()?.id,
                isBackfilled = true,
            ),
        )
    }

    /** Ändert Start und Ende eines beendeten Trainings. Wirft `IllegalArgumentException` bei ungültigen Zeiten. */
    suspend fun updateSessionTimes(sessionId: Long, startedAt: Instant, endedAt: Instant, now: Instant) = db.withTransaction {
        validateTimes(startedAt, endedAt, now)
        val s = dao.getSession(sessionId) ?: return@withTransaction
        require(s.endedAt != null) { tr("Das laufende Training wird im Training-Tab bearbeitet.", "The running workout is edited in the Workout tab.") }
        dao.updateSession(s.copy(startedAt = startedAt, endedAt = endedAt))
    }

    /** Fügt einem beendeten Training einen Satz an: Kopie des letzten Satzes, oder leer (zählt erst mit Wiederholungen). */
    suspend fun addEditableSet(sessionExerciseId: Long, sessionStart: Instant): Long = db.withTransaction {
        val stored = dao.setsOf(sessionExerciseId)
        val sets = stored.warmupsFirst()
        val end = sets.lastOrNull()
        val last = if (end?.setType == SetType.DROP) sets.lastOrNull { it.setType == SetType.WORKING } ?: end else end
        val counts = (last?.reps ?: 0) > 0
        dao.insertSet(
            LoggedSetEntity(
                sessionExerciseId = sessionExerciseId,
                position = (stored.lastOrNull()?.position ?: -1) + 1,
                setType = if (last?.setType == SetType.DROP) SetType.WORKING else last?.setType ?: SetType.WORKING,
                weightKg = last?.weightKg ?: 0.0,
                reps = last?.reps ?: 0,
                rir = last?.rir,
                isCompleted = counts,
                completedAt = if (counts) sessionStart else null,
            ),
        )
    }

    /** Fügt einem beendeten Training eine Übung mit einem leeren Satz hinzu (ohne Vorbefüllung aus fremden Sessions). */
    suspend fun addEditableExercise(sessionId: Long, exerciseId: Long): Long = db.withTransaction {
        val seId = dao.insertSessionExercise(
            SessionExerciseEntity(sessionId = sessionId, exerciseId = exerciseId, position = dao.maxExercisePosition(sessionId) + 1),
        )
        dao.insertSet(LoggedSetEntity(sessionExerciseId = seId, position = 0, weightKg = 0.0, reps = 0, isCompleted = false))
        seId
    }

    /** Merkt sich, wie ein Übertragen aussah, damit [undoTransfer] es zurücknehmen kann. */
    class TransferResult(
        val source: SessionExerciseEntity,
        val sets: List<LoggedSetEntity>,
        /** Bestehende Zielübung, an die angehängt wurde; null = die Übung selbst wurde getauscht. */
        val mergedInto: Long?,
    )

    suspend fun exercise(id: Long): ExerciseEntity? = db.exerciseDao().getWithMuscles(id)?.exercise
    suspend fun exerciseName(id: Long): String? = exercise(id)?.name

    /**
     * Verschiebt alle Sätze einer Übung auf eine andere Übung desselben Trainings (falsche Übung eingetragen).
     * Gibt es die Zielübung schon, werden die Sätze hinten angehängt, sonst ersetzt die Zielübung die alte an
     * derselben Stelle. Die alte Übung entfällt. Gleiche Übung, unbekannte Übung oder Cardio = null, keine Änderung.
     */
    suspend fun transferSets(sessionExerciseId: Long, targetExerciseId: Long): TransferResult? = db.withTransaction {
        val src = dao.getSessionExercise(sessionExerciseId) ?: return@withTransaction null
        if (src.exerciseId == targetExerciseId || isCardio(src.exerciseId) || isCardio(targetExerciseId)) return@withTransaction null
        val sets = dao.setsOf(sessionExerciseId)
        val existing = dao.exercisesOf(src.sessionId).firstOrNull { it.exerciseId == targetExerciseId && it.id != src.id }
        if (existing == null) {
            dao.updateSessionExercise(src.copy(exerciseId = targetExerciseId, replacedExerciseId = null, plannedExerciseId = null))
        } else {
            val offset = (dao.lastSetOf(existing.id)?.position ?: -1) + 1
            sets.forEach { dao.updateSet(it.copy(sessionExerciseId = existing.id, position = offset + it.position)) }
            dao.deleteSessionExercise(src)
        }
        TransferResult(src, sets, existing?.id)
    }

    /** Nimmt [transferSets] zurück: Übung und Sätze stehen danach wieder wie vorher. */
    suspend fun undoTransfer(r: TransferResult) = db.withTransaction {
        if (r.mergedInto == null) {
            dao.updateSessionExercise(r.source)
        } else {
            dao.insertSessionExercise(r.source)
            r.sets.forEach { dao.updateSet(it) }
        }
    }

    /** Speichert einen Satz eines beendeten Trainings. Er zählt, sobald Wiederholungen eingetragen sind. */
    suspend fun saveEditedSet(set: LoggedSetEntity, sessionStart: Instant) {
        val counts = set.reps > 0 && set.weightKg >= 0.0
        dao.updateSet(linked(set).copy(isCompleted = counts, completedAt = if (counts) (set.completedAt ?: sessionStart) else null))
    }

    /**
     * Räumt nach dem Bearbeiten auf: Sätze ohne Wiederholungen und leere Übungen entfallen.
     * @return false, wenn das Training danach leer war und gelöscht wurde.
     */
    suspend fun tidyEdited(sessionId: Long): Boolean = db.withTransaction {
        dao.detachCompletedDrops(sessionId)
        dao.deleteUncompletedSets(sessionId)
        dao.keepCardioNotes(sessionId)
        dao.deleteEmptyExercises(sessionId)
        if (dao.exerciseCount(sessionId) == 0 && dao.cardioCount(sessionId) == 0) {
            dao.deleteSessionById(sessionId)
            false
        } else {
            true
        }
    }

    // Aufwärmen

    /**
     * Fügt vor den Arbeitssätzen eine Aufwärmrampe ein (siehe `WarmupCalculator`). Basis ist der erste Arbeitssatz
     * mit Gewicht. "Schon warm": eine frühere Übung der Session trainiert denselben Hauptmuskel.
     * Hat die Übung bereits Aufwärmsätze oder noch kein Arbeitsgewicht, passiert nichts.
     * @return Anzahl der eingefügten Sätze.
     */
    suspend fun addWarmups(sessionExerciseId: Long): Int = db.withTransaction {
        val se = dao.getSessionExercise(sessionExerciseId) ?: return@withTransaction 0
        val sets = dao.setsOf(sessionExerciseId)
        if (sets.any { it.setType == SetType.WARMUP }) return@withTransaction 0
        val work = sets.firstOrNull { it.setType == SetType.WORKING && it.weightKg > 0.0 }?.weightKg ?: return@withTransaction 0
        val ex = db.exerciseDao().getWithMuscles(se.exerciseId) ?: return@withTransaction 0
        val session = dao.getSession(se.sessionId)
        val ctx = progression.loadContext(se.exerciseId, session?.gymProfileId) ?: return@withTransaction 0
        val primary = ex.primary.toSet()
        val warm = dao.exercisesOf(se.sessionId).filter { it.position < se.position }.any { earlier ->
            db.exerciseDao().getWithMuscles(earlier.exerciseId)?.primary.orEmpty().any { it in primary }
        }
        val plan = WarmupCalculator.plan(work, ex.exercise.equipment, ex.exercise.mechanic != Mechanic.ISOLATION, ctx.grid, warm)
        if (plan.isEmpty()) return@withTransaction 0
        dao.shiftSets(sessionExerciseId, after = -1, by = plan.size)
        plan.forEachIndexed { i, w ->
            dao.insertSet(
                LoggedSetEntity(sessionExerciseId = sessionExerciseId, position = i, setType = SetType.WARMUP, weightKg = w.weightKg, reps = w.reps, isCompleted = false),
            )
        }
        plan.size
    }

    /** Aufwärmsätze für alle Übungen der laufenden Session in Planreihenfolge. Rückgabe: Anzahl Sätze. */
    suspend fun addWarmupsForAll(sessionId: Long): Int =
        dao.exercisesOf(sessionId).sumOf { addWarmups(it.id) }

    // Drop-Sätze

    /**
     * Hängt hinter die Drop-Kette des Satzes einen weiteren Drop-Satz (~20 % weniger, auf einstellbares Gewicht).
     * Wird auf einem Drop-Satz aufgerufen, setzt er die Kette seines Ausgangssatzes fort.
     * @return ID des neuen Satzes oder null, wenn kein leichteres Gewicht einstellbar ist.
     */
    suspend fun addDropSet(setId: Long, sessionExerciseId: Long): Long? = db.withTransaction {
        val se = dao.getSessionExercise(sessionExerciseId) ?: return@withTransaction null
        val all = dao.setsOf(sessionExerciseId)
        val tapped = all.firstOrNull { it.id == setId } ?: return@withTransaction null
        val root = tapped.parentSetId?.let { pid -> all.firstOrNull { it.id == pid } } ?: tapped
        val chain = all.filter { it.id == root.id || it.parentSetId == root.id }.sortedBy { it.position }
        val last = chain.last()
        val session = dao.getSession(se.sessionId)
        val ctx = progression.loadContext(se.exerciseId, session?.gymProfileId) ?: return@withTransaction null
        val weight = DropSets.plan(last.weightKg, ctx.grid).firstOrNull() ?: return@withTransaction null
        dao.shiftSets(sessionExerciseId, after = last.position, by = 1)
        dao.insertSet(
            LoggedSetEntity(
                sessionExerciseId = sessionExerciseId, position = last.position + 1, setType = SetType.DROP,
                weightKg = weight, reps = last.reps, rir = 0, parentSetId = root.id, isCompleted = false,
            ),
        )
    }

    // Progressionsvorschlag übernehmen

    /** Schreibt den Vorschlag in die noch offenen Arbeitssätze und ergänzt fehlende Sätze bis zur vorgeschlagenen Anzahl. */
    suspend fun applySuggestion(sessionExerciseId: Long, suggestion: Suggestion) = db.withTransaction {
        val sets = dao.setsOf(sessionExerciseId)
        val done = sets.count { it.setType == SetType.WORKING && it.isCompleted }
        val open = sets.filter { it.setType == SetType.WORKING && !it.isCompleted }
        fun repsFor(i: Int) = suggestion.reps.getOrNull(done + i) ?: suggestion.reps.last()
        open.forEachIndexed { i, set ->
            dao.updateSet(
                set.copy(
                    weightKg = if (suggestion.weightKg > 0.0) suggestion.weightKg else set.weightKg,
                    reps = repsFor(i),
                    rir = suggestion.targetRir ?: set.rir,
                ),
            )
        }
        var position = (sets.maxOfOrNull { it.position } ?: -1) + 1
        for (i in open.size until (suggestion.sets - done).coerceAtLeast(0)) {
            dao.insertSet(
                LoggedSetEntity(
                    sessionExerciseId = sessionExerciseId, position = position++, setType = SetType.WORKING,
                    weightKg = suggestion.weightKg, reps = repsFor(i), rir = suggestion.targetRir, isCompleted = false,
                ),
            )
        }
    }

    // Übungstausch

    /**
     * Tauscht eine Übung im laufenden Training. Bereits abgehakte Sätze bleiben bei der ursprünglichen Übung
     * (sonst wären sie falsch zugeordnet), die offenen Sätze wandern zur Ersatzübung. Hat die Übung noch keine
     * abgehakten Sätze, wird sie an Ort und Stelle ersetzt. Offene Aufwärm- und Drop-Sätze entfallen, weil sie zum alten
     * Gewicht gehörten. Gewicht und Wiederholungen der offenen Arbeitssätze kommen aus dem Plan-Schema (falls
     * die Übung geplant war) bzw. der letzten Leistung der Ersatzübung.
     * @return ID der Session-Übung, die die offenen Sätze trägt.
     */
    suspend fun swapExercise(sessionExerciseId: Long, newExerciseId: Long): Long = db.withTransaction {
        val se = dao.getSessionExercise(sessionExerciseId) ?: return@withTransaction sessionExerciseId
        if (se.exerciseId == newExerciseId) return@withTransaction sessionExerciseId
        val sets = dao.setsOf(sessionExerciseId)
        val (stale, remaining) = sets.partition { it.setType != SetType.WORKING && !it.isCompleted }
        stale.forEach { dao.deleteSet(it) }
        val completed = remaining.filter { it.isCompleted }
        val open = remaining.filter { !it.isCompleted }
        val original = se.replacedExerciseId ?: se.exerciseId
        val replaced = if (original == newExerciseId) null else original

        val targetId = if (completed.isEmpty()) {
            dao.updateSessionExercise(se.copy(exerciseId = newExerciseId, replacedExerciseId = replaced))
            sessionExerciseId
        } else {
            dao.shiftExercises(se.sessionId, after = se.position)
            val created = dao.insertSessionExercise(
                se.copy(id = 0, exerciseId = newExerciseId, replacedExerciseId = se.exerciseId, position = se.position + 1),
            )
            if (open.isNotEmpty()) dao.moveSets(open.map { it.id }, created)
            created
        }

        if (isCardio(newExerciseId)) {
            dao.setsOf(targetId).filter { !it.isCompleted }.forEach { dao.deleteSet(it) }
            return@withTransaction targetId
        }

        val session = dao.getSession(se.sessionId)
        val suggestion = se.plannedExerciseId?.let { progression.suggest(it, session?.gymProfileId, newExerciseId) }
        val last = lastPerformance(newExerciseId)
        val working = dao.setsOf(targetId).filter { it.setType == SetType.WORKING && !it.isCompleted }
        if (working.isEmpty() && dao.setsOf(targetId).isEmpty()) {
            addSet(targetId)
        }
        working.forEachIndexed { i, set ->
            val ref = last.getOrNull(i) ?: last.lastOrNull()
            dao.updateSet(
                set.copy(
                    weightKg = if (suggestion != null && suggestion.weightKg > 0.0) suggestion.weightKg else ref?.weightKg ?: 0.0,
                    reps = suggestion?.reps?.getOrNull(i) ?: suggestion?.reps?.lastOrNull() ?: ref?.reps ?: set.reps,
                    rir = suggestion?.targetRir ?: ref?.rir ?: set.rir,
                ),
            )
        }
        targetId
    }

    /** Gym der Session, sonst das Standard-Gym. */
    suspend fun gymFor(gymProfileId: Long?): de.gymtracker.data.db.entity.GymProfileEntity? =
        db.gymProfileDao().let { dao -> gymProfileId?.let { dao.get(it)?.profile } ?: dao.getDefault() }

    /** Ersatzübungen für den Tausch: gleicher Hauptmuskel, Equipment des Gyms der Session, ähnliche Bewegung zuerst. Für Cardio alle Cardioübungen. */
    suspend fun alternatives(sessionExerciseId: Long, limit: Int = 8): List<de.gymtracker.data.db.entity.ExerciseEntity> {
        val se = dao.getSessionExercise(sessionExerciseId) ?: return emptyList()
        if (isCardio(se.exerciseId)) return db.exerciseDao().activeCardio().filter { it.id != se.exerciseId }
        val session = dao.getSession(se.sessionId)
        val gym = gymFor(session?.gymProfileId)
        val available = gym?.equipment ?: Equipment.entries.toSet()
        val pool = db.exerciseDao().activeStrength().filter {
            gym?.hasMachine(it.exercise) != false && de.gymtracker.core.machines.MotionResolver.fitsGym(it.exercise.nameEn.ifBlank { it.exercise.name }, it.exercise.equipment, available, it.exercise.category, it.primary)
        }.map {
            de.gymtracker.core.generator.CandidateExercise(
                id = it.exercise.id, externalId = it.exercise.externalId, name = it.exercise.name, matchName = it.exercise.nameEn.ifBlank { it.exercise.name },
                equipment = it.exercise.equipment, mechanic = it.exercise.mechanic, force = it.exercise.force,
                primary = it.primary, secondary = it.secondary, isCustom = it.exercise.isCustom,
            ) to it.exercise
        }
        val current = pool.firstOrNull { it.first.id == se.exerciseId }?.first
            ?: db.exerciseDao().getWithMuscles(se.exerciseId)?.let {
                de.gymtracker.core.generator.CandidateExercise(
                    id = it.exercise.id, externalId = it.exercise.externalId, name = it.exercise.name, matchName = it.exercise.nameEn.ifBlank { it.exercise.name },
                    equipment = it.exercise.equipment, mechanic = it.exercise.mechanic, force = it.exercise.force,
                    primary = it.primary, secondary = it.secondary, isCustom = it.exercise.isCustom,
                )
            } ?: return emptyList()
        val byId = pool.associate { it.first.id to it.second }
        // Übungen, die schon im Training stehen, sind keine sinnvolle Alternative.
        val used = dao.exercisesOf(se.sessionId).map { it.exerciseId }.toSet() - se.exerciseId
        return de.gymtracker.core.generator.Alternatives.find(current, pool.map { it.first }.filter { it.id !in used }, available, limit)
            .mapNotNull { byId[it.id] }
    }

    // Supersätze

    /** Verbindet die Übung mit der nächsten der Session zu einem Supersatz (verschmilzt bestehende Gruppen). */
    suspend fun linkSuperset(sessionExerciseId: Long): Boolean = db.withTransaction {
        val se = dao.getSessionExercise(sessionExerciseId) ?: return@withTransaction false
        val list = dao.exercisesOf(se.sessionId)
        val next = list.getOrNull(list.indexOfFirst { it.id == se.id } + 1) ?: return@withTransaction false
        if (isCardio(se.exerciseId) || isCardio(next.exerciseId)) return@withTransaction false
        val group = se.supersetGroup ?: next.supersetGroup ?: ((list.mapNotNull { it.supersetGroup }.maxOrNull() ?: 0) + 1)
        list.filter { (it.supersetGroup != null && it.supersetGroup in setOf(se.supersetGroup, next.supersetGroup)) || it.id == se.id || it.id == next.id }
            .forEach { dao.updateSessionExercise(it.copy(supersetGroup = group)) }
        true
    }

    /** Löst die Übung aus ihrem Supersatz. Bleibt nur eine Übung übrig, löst sich die Gruppe auf. */
    suspend fun unlinkSuperset(sessionExerciseId: Long) = db.withTransaction {
        val se = dao.getSessionExercise(sessionExerciseId) ?: return@withTransaction
        val group = se.supersetGroup ?: return@withTransaction
        dao.updateSessionExercise(se.copy(supersetGroup = null))
        val rest = dao.exercisesOf(se.sessionId).filter { it.supersetGroup == group }
        if (rest.size == 1) dao.updateSessionExercise(rest.single().copy(supersetGroup = null))
    }

    // Cardio

    suspend fun addCardio(sessionId: Long, entry: CardioEntry, now: Instant): Long {
        require(entry.durationSeconds > 0) { tr("Dauer muss größer als 0 sein", "Duration must be greater than 0") }
        require(entry.distanceMeters.let { it == null || it > 0 }) { tr("Distanz muss größer als 0 sein", "Distance must be greater than 0") }
        require(entry.inclinePercent.let { it == null || (it > 0 && it <= CardioMath.MAX_INCLINE) }) { tr("Steigung muss zwischen 0 und 40 % liegen", "Incline must be between 0 and 40%") }
        require(entry.kcal.let { it == null || it in 1..CardioMath.MAX_KCAL }) { tr("Kalorien müssen zwischen 1 und 10000 liegen", "Calories must be between 1 and 10000") }
        return dao.insertCardio(
            CardioLogEntity(
                sessionId = sessionId, exerciseId = entry.exerciseId, activity = entry.activity, durationSeconds = entry.durationSeconds,
                distanceMeters = entry.distanceMeters, inclinePercent = entry.inclinePercent, kcal = entry.kcal, performedAt = now,
            ),
        )
    }

    /** Zieldauer aus dem Plan in Minuten, null ohne Vorgabe. */
    suspend fun cardioTarget(plannedExerciseId: Long): Int? = programDao.getPlannedExercise(plannedExerciseId)?.cardioMinutes

    suspend fun deleteCardio(log: CardioLogEntity): DeletedEntry {
        dao.deleteCardio(log)
        return DeletedEntry(cardio = log)
    }

    /** Sätze der letzten abgeschlossenen Session für diese Übung (Arbeitssätze, in Reihenfolge). */
    suspend fun lastPerformance(exerciseId: Long): List<SetHistoryRow> {
        val rows = dao.workingSetHistory(exerciseId)
        val latest = rows.firstOrNull()?.sessionId ?: return emptyList()
        return rows.filter { it.sessionId == latest }
    }

    /** Frühere Arbeitssätze einer Übung aus beendeten Trainings, chronologisch; Grundlage der Rekordsuche im Training. */
    suspend fun recordHistory(exerciseId: Long): List<de.gymtracker.core.stats.RecordSet> =
        dao.recordSetsOf(exerciseId).map { it.toRecordSet() }

    /** Die letzten [days] Trainingstage einer Übung, neueste zuerst (Arbeitssätze). */
    suspend fun recentDays(exerciseId: Long, days: Int = 10): List<ExerciseDay> =
        ExerciseDay.group(dao.workingSetHistory(exerciseId, limit = 400)).take(days)
}

/** Ein Trainingstag einer Übung im Verlauf. */
data class ExerciseDay(val sessionId: Long, val startedAt: Instant, val sets: List<SetHistoryRow>) {
    /** Schwerster Satz (bei Gleichstand der mit mehr Wiederholungen). */
    val topSet: SetHistoryRow? get() = sets.maxWithOrNull(compareBy<SetHistoryRow> { it.weightKg }.thenBy { it.reps })
    val volumeKg: Double get() = sets.sumOf { it.weightKg * it.reps }

    companion object {
        /** Gruppiert Satzzeilen (neueste Session zuerst) nach Session, Reihenfolge bleibt erhalten. */
        fun group(rows: List<SetHistoryRow>): List<ExerciseDay> =
            rows.groupBy { it.sessionId }.map { (id, sets) -> ExerciseDay(id, sets.first().startedAt, sets) }
                .sortedByDescending { it.startedAt }
    }
}
