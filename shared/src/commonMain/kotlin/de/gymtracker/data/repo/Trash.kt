package de.gymtracker.data.repo

import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.CardioLogEntity
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.PlannedExerciseEntity
import de.gymtracker.data.db.entity.PlannedSetEntity
import de.gymtracker.data.db.entity.ProgramDayEntity
import de.gymtracker.data.db.entity.ProgramEntity
import de.gymtracker.data.db.entity.ProgramFocusEntity
import de.gymtracker.data.db.entity.ProgramWeekEntity
import de.gymtracker.data.db.entity.SessionExerciseEntity
import de.gymtracker.data.db.entity.SessionVitalsEntity
import de.gymtracker.data.db.entity.TrashEntity
import de.gymtracker.data.db.entity.TrashKind
import de.gymtracker.data.db.entity.WorkoutSessionEntity
import de.gymtracker.data.db.withTransaction
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** So lange bleibt Gelöschtes wiederherstellbar. */
val TRASH_KEEP = 7.days

@Serializable
private data class SessionSnapshot(
    val session: WorkoutSessionEntity,
    val exercises: List<SessionExerciseEntity>,
    val sets: List<LoggedSetEntity>,
    val cardio: List<CardioLogEntity>,
    val vitals: SessionVitalsEntity? = null,
)

@Serializable
private data class ProgramSnapshot(
    val program: ProgramEntity,
    val focus: List<ProgramFocusEntity>,
    val weeks: List<ProgramWeekEntity>,
    val days: List<ProgramDayEntity>,
    val exercises: List<PlannedExerciseEntity>,
    val sets: List<PlannedSetEntity>,
    /** Trainings, die auf einen Tag des Plans zeigten (Training -> Tag). */
    val sessionDays: Map<Long, Long>,
)

private val json = Json { ignoreUnknownKeys = true }

suspend fun GymDatabase.purgeTrash(now: Instant = Clock.System.now()) =
    trashDao().deleteOlderThan((now - TRASH_KEEP).toEpochMilliseconds())

private suspend fun GymDatabase.put(kind: TrashKind, title: String, payload: String, now: Instant) {
    purgeTrash(now)
    trashDao().insert(TrashEntity(kind = kind, title = title, deletedAtMillis = now.toEpochMilliseconds(), payload = payload))
}

suspend fun GymDatabase.trashSession(sessionId: Long, now: Instant = Clock.System.now()) = withTransaction {
    val full = sessionDao().getFull(sessionId) ?: return@withTransaction
    val snapshot = SessionSnapshot(
        session = full.session,
        exercises = full.exercises.map { it.sessionExercise },
        sets = full.exercises.flatMap { it.sets },
        cardio = full.cardio,
        vitals = sessionDao().vitalsOf(sessionId),
    )
    put(TrashKind.SESSION, full.session.name, json.encodeToString(SessionSnapshot.serializer(), snapshot), now)
    sessionDao().deleteSessionById(sessionId)
}

suspend fun GymDatabase.trashProgram(programId: Long, now: Instant = Clock.System.now()) = withTransaction {
    val full = programDao().getFull(programId) ?: return@withTransaction
    val days = full.weeks.flatMap { it.days }
    val exercises = days.flatMap { it.exercises }
    val snapshot = ProgramSnapshot(
        program = full.program,
        focus = full.focus,
        weeks = full.weeks.map { it.week },
        days = days.map { it.day },
        exercises = exercises.map { it.plannedExercise },
        sets = exercises.flatMap { it.sets },
        sessionDays = days.flatMap { d -> sessionDao().sessionIdsOfDay(d.day.id).map { it to d.day.id } }.toMap(),
    )
    put(TrashKind.PROGRAM, full.program.name, json.encodeToString(ProgramSnapshot.serializer(), snapshot), now)
    programDao().deleteProgram(programId)
}

/** Legt den Eintrag mit den alten IDs wieder an und entfernt ihn aus dem Papierkorb. */
suspend fun GymDatabase.restoreFromTrash(trashId: Long, now: Instant = Clock.System.now()) = withTransaction {
    val entry = trashDao().byId(trashId) ?: return@withTransaction
    when (entry.kind) {
        TrashKind.SESSION -> restoreSession(json.decodeFromString(SessionSnapshot.serializer(), entry.payload), now)
        TrashKind.PROGRAM -> restoreProgram(json.decodeFromString(ProgramSnapshot.serializer(), entry.payload))
    }
    trashDao().delete(trashId)
}

private suspend fun GymDatabase.restoreSession(s: SessionSnapshot, now: Instant) {
    // Ein verworfenes Training läuft nur weiter, wenn es frisch ist und kein anderes läuft. Sonst kommt es als beendet zurück.
    val resume = sessionDao().getRunning() == null && now - s.session.startedAt < 24.hours
    // Was es inzwischen nicht mehr gibt (Plantag, Gym, geplante Übung), bleibt leer; fehlende Übungen entfallen.
    val day = s.session.programDayId?.takeIf { programDao().dayExists(it) }
    val gym = s.session.gymProfileId?.takeIf { gymProfileDao().exists(it) }
    sessionDao().insertSession(s.session.copy(programDayId = day, gymProfileId = gym))
    val kept = HashSet<Long>()
    s.exercises.forEach { e ->
        if (exerciseDao().exists(e.exerciseId)) {
            val planned = e.plannedExerciseId?.takeIf { programDao().plannedExerciseExists(it) }
            sessionDao().insertSessionExercise(e.copy(plannedExerciseId = planned))
            kept += e.id
        }
    }
    // Ausgangssätze vor ihren Drop-Sets (Fremdschlüssel auf den Elternsatz).
    s.sets.filter { it.sessionExerciseId in kept }.sortedBy { it.parentSetId != null }.forEach { sessionDao().insertSet(it) }
    s.cardio.forEach { c -> sessionDao().insertCardio(c.copy(exerciseId = c.exerciseId?.takeIf { exerciseDao().exists(it) })) }
    s.vitals?.let { sessionDao().upsertVitals(it) }
    if (s.session.endedAt == null && !resume) {
        val end = (s.sets.mapNotNull { it.completedAt } + s.cardio.map { it.performedAt }).maxOrNull() ?: s.session.startedAt
        sessionDao().closeSession(s.session.id, end)
    }
}

private suspend fun GymDatabase.restoreProgram(s: ProgramSnapshot) {
    val dao = programDao()
    // Nie als aktiven Plan zurückholen: inzwischen kann ein anderer aktiv sein.
    dao.insertProgram(s.program.copy(isActive = false))
    if (s.focus.isNotEmpty()) dao.insertFocus(s.focus)
    s.weeks.forEach { dao.insertWeek(it) }
    s.days.forEach { dao.insertDay(it) }
    val kept = HashSet<Long>()
    s.exercises.forEach { if (exerciseDao().exists(it.exerciseId)) { dao.insertPlannedExercise(it); kept += it.id } }
    dao.insertPlannedSets(s.sets.filter { it.plannedExerciseId in kept })
    s.sessionDays.forEach { (session, day) -> sessionDao().setProgramDay(session, day) }
}
