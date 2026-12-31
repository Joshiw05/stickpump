package de.gymtracker.data.watch

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertFalse
import de.gymtracker.core.watch.removeSet
import de.gymtracker.core.watch.addSet
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Mechanic
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.MuscleRole
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.SetType
import de.gymtracker.core.watch.WatchClient
import de.gymtracker.core.watch.WatchCodec
import de.gymtracker.core.watch.WatchEvent
import de.gymtracker.core.watch.WatchFlow
import de.gymtracker.core.watch.WatchIds
import de.gymtracker.core.watch.WatchOutbox
import de.gymtracker.core.watch.WatchRest
import de.gymtracker.core.watch.WatchState
import de.gymtracker.core.watch.WatchUndo
import de.gymtracker.core.watch.WorkoutVitals
import de.gymtracker.core.watch.edit
import de.gymtracker.core.watch.log
import de.gymtracker.core.watch.reopen
import de.gymtracker.core.watch.start
import de.gymtracker.data.LiveWorkout
import de.gymtracker.data.RestNotifier
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.ExerciseMuscleEntity
import de.gymtracker.data.db.entity.PlannedExerciseEntity
import de.gymtracker.data.db.entity.PlannedSetEntity
import de.gymtracker.data.db.entity.SessionFull
import de.gymtracker.data.keyValueStore
import de.gymtracker.data.repo.GymRepository
import de.gymtracker.data.repo.ProgramRepository
import de.gymtracker.data.repo.ProgressionService
import de.gymtracker.data.repo.WorkoutRepository
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.data.settings.WeekdayStore
import de.gymtracker.ui.training.WorkoutBanner
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Spielt Uhr ([WatchClient]) und Handy ([WatchSync]) gegeneinander, die Übertragung ist nur ein Text. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WatchSyncTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: GymDatabase
    private lateinit var workouts: WorkoutRepository
    private lateinit var settings: SettingsStore
    private val live = LiveWorkout()
    private var dayId = 0L
    private val now get() = Clock.System.now().toEpochMilliseconds()

    private var bannerStopped = 0
    private val notifier = object : RestNotifier {
        override fun show(banner: WorkoutBanner) = Unit
        override fun stop() { bannerStopped++ }
    }

    private fun sync() = WatchSync(
        db, workouts, ProgramRepository(db), GymRepository(db), WeekdayStore(ctx.keyValueStore("weekdays")),
        settings, live, notifier, ctx.keyValueStore(WatchSync.PREFS), "4.3.0",
    )

    @Before
    fun setUp(): Unit = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ctx, GymDatabase::class.java).allowMainThreadQueries().build()
        workouts = WorkoutRepository(db, db.sessionDao(), db.programDao(), ProgressionService(db))
        settings = SettingsStore(ctx.keyValueStore("settings"))
        GymRepository(db).ensureDefault()
        val programs = ProgramRepository(db)
        val program = programs.createProgram("Plan", ProgramGoal.HYPERTROPHY, Clock.System.now())
        programs.setActive(program)
        dayId = programs.getFull(program)!!.weeks.single().days.single().day.id
        listOf("Bankdrücken", "Rudern").forEachIndexed { i, name ->
            val exercise = db.exerciseDao().insertWithMuscles(
                ExerciseEntity(name = name, equipment = Equipment.BARBELL, mechanic = Mechanic.COMPOUND),
                listOf(ExerciseMuscleEntity(0, Muscle.CHEST, MuscleRole.PRIMARY)),
            )
            val planned = db.programDao().insertPlannedExercise(PlannedExerciseEntity(dayId = dayId, exerciseId = exercise, position = i))
            db.programDao().insertPlannedSets(
                List(2) { s -> PlannedSetEntity(plannedExerciseId = planned, position = s, repsMin = 8, repsMax = 10, targetWeightKg = 60.0) },
            )
        }
    }

    @After
    fun tearDown() = db.close()

    private suspend fun WatchSync.now(): WatchState = withTimeout(5_000) { state.first() }

    /** Uhr sendet ihre offene Liste, Handy antwortet mit seinem Stand. */
    private suspend fun WatchClient.exchange(sync: WatchSync): WatchClient {
        sync.receive(WatchCodec.encode(WatchOutbox(openedAtMs = 1, outbox)))
        val expected = outbox.map { it.id }.toSet()
        return received(withTimeout(5_000) { sync.state.first { it.applied.containsAll(expected) } })
    }

    private suspend fun session(startedAtMs: Long): SessionFull? =
        db.sessionDao().startedAt(Instant.fromEpochMilliseconds(startedAtMs))?.let { db.sessionDao().getFull(it.id) }

    private fun log(id: String, workout: Long, exercise: Int, set: Int, exerciseId: Long, atMs: Long = workout + 1_000 * (exercise * 10 + set + 1L)) =
        WatchEvent.LogSet(id, workout, atMs, WatchIds.exercise(exercise), WatchIds.set(exercise, set), exerciseId, SetType.WORKING, 62.5, 9, 1)

    @Test
    fun staysSilentUntilAWatchShowsUp(): Unit = runBlocking {
        val sync = sync()
        assertNull(withTimeoutOrNull(300) { sync.state.first() })
        sync.receive(WatchCodec.encode(WatchOutbox(openedAtMs = 5)))
        val day = sync.now().days.single()
        assertTrue(day.suggested)
        assertEquals(listOf("Bankdrücken", "Rudern"), day.exercises.map { it.name })
        assertEquals(listOf(60.0, 60.0), day.exercises[0].sets.map { it.weightKg })
        assertEquals("4.3.0", sync.now().appVersion)
        // Nach einem Neustart der App ist die Uhr weiter bekannt.
        assertNotNull(sync().now())
    }

    @Test
    fun workoutDoneCompletelyWithoutPhoneArrivesInOneGo(): Unit = runBlocking {
        val sync = sync()
        val start = now - 30 * 60_000
        val offline = WatchClient().exchange(sync)
        val ids = offline.view()!!.days.single().exercises.map { it.exerciseId }
        val done = offline.send(
            WatchEvent.Start("1", start, dayId),
            log("2", start, 0, 0, ids[0]),
            log("3", start, 1, 1, ids[1]),
            WatchEvent.Locker("4", start, " 17 "),
            WatchEvent.Finish("5", start, start + 20 * 60_000),
            WatchEvent.Vitals("6", start, WorkoutVitals(5, listOf(100, 120), 88.0)),
        ).exchange(sync)

        assertTrue(done.outbox.isEmpty())
        val full = session(start)!!
        assertEquals("17", full.session.lockerNumber)
        assertEquals(start + 20 * 60_000, full.session.endedAt?.toEpochMilliseconds())
        assertEquals(listOf(62.5 to 9, 62.5 to 9), full.exercises.flatMap { it.sets }.map { it.weightKg to it.reps })
        assertEquals(88.0, db.sessionDao().observeVitals(full.session.id).first()?.kcal)
        assertEquals("17", done.finishedToShow(now)?.locker)
        assertEquals(1, bannerStopped)
    }

    @Test
    fun repeatedDeliveryCountsOnce(): Unit = runBlocking {
        val sync = sync()
        val start = now - 60_000
        val exerciseId = WatchClient().exchange(sync).view()!!.days.single().exercises[0].exerciseId
        val text = WatchCodec.encode(WatchOutbox(1, listOf(WatchEvent.Start("1", start, dayId), log("2", start, 0, 0, exerciseId))))
        repeat(2) { sync.receive(text) }
        // Auch wenn das Handy seine Liste verarbeiteter Eingaben verloren hat.
        ctx.keyValueStore(WatchSync.PREFS).edit { remove("applied") }
        sync().receive(text)
        assertEquals(1, db.sessionDao().sessionCount())
        assertEquals(1, session(start)!!.exercises.flatMap { it.sets }.count { it.isCompleted })
    }

    @Test
    fun phoneWorkoutIsControlledFromTheWatch(): Unit = runBlocking {
        val sync = sync()
        val id = workouts.startFromDay(dayId, Clock.System.now())
        val client = WatchClient().exchange(sync)
        val workout = client.view()!!.workout!!
        assertTrue(client.view()!!.days.isEmpty())
        val exercise = workout.exercises[0]
        val set = exercise.sets[0]
        val end = now + 90_000
        val after = client.send(
            WatchEvent.LogSet("1", workout.startedAtMs, now, exercise.id, set.id, exercise.exerciseId, set.type, 65.0, 8, null),
            WatchEvent.RestEnabled("2", workout.startedAtMs, true),
            WatchEvent.Rest("3", workout.startedAtMs, WatchRest(90, end)),
        ).exchange(sync)
        val row = db.sessionDao().getFull(id)!!.exercises.flatMap { it.sets }.single { it.id == set.id }
        assertEquals(Triple(65.0, 8, true), Triple(row.weightKg, row.reps, row.isCompleted))
        assertEquals(end, live.rest.value?.endAtMs)
        val shown = after.view()!!.workout!!
        assertEquals(WatchRest(90, end), shown.rest)
        assertTrue(shown.restEnabled)

        after.send(WatchEvent.ReopenSet("4", workout.startedAtMs, exercise.id, set.id)).exchange(sync)
        assertTrue(db.sessionDao().getFull(id)!!.exercises.flatMap { it.sets }.none { it.isCompleted })
    }

    /** Bestätigt das Handy eine Eingabe, muss ihre Wirkung im selben Stand stehen. Sonst springt die Uhr kurz zurück. */
    @Test
    fun confirmedInputIsAlwaysVisible(): Unit = runBlocking {
        val sync = sync()
        val id = workouts.startFromDay(dayId, Clock.System.now())
        val first = WatchClient().exchange(sync)
        val workout = first.view()!!.workout!!
        val seen = CopyOnWriteArrayList<WatchState>()
        val collector = launch(Dispatchers.Default) { sync.state.collect { seen += it } }
        for (e in workout.exercises) for (set in e.sets) {
            sync.receive(WatchCodec.encode(WatchOutbox(1, listOf(WatchEvent.LogSet("${set.id}", workout.startedAtMs, now, e.id, set.id, e.exerciseId, set.type, 65.0, 8, null)))))
        }
        sync.receive(WatchCodec.encode(WatchOutbox(1, listOf(WatchEvent.Finish("end", workout.startedAtMs, now)))))
        withTimeout(5_000) { while (seen.none { "end" in it.applied }) delay(10) }
        collector.cancel()
        for (state in seen) {
            if ("end" in state.applied) assertNull(state.workout)
            val sets = state.workout?.exercises.orEmpty().flatMap { it.sets }
            assertTrue(sets.none { "${it.id}" in state.applied && !it.done }, "Bestätigter Satz fehlt")
        }
        assertEquals(4, db.sessionDao().getFull(id)!!.exercises.sumOf { it.sets.size })
    }

    @Test
    fun setsCanBeCorrectedOnTheWatch(): Unit = runBlocking {
        val sync = sync()
        val start = now - 60_000
        // Handy hat den Satz schon, die Bestätigung kam aber noch nicht an.
        val offline = WatchClient().exchange(sync).start(dayId, start)
        val exercise = offline.view()!!.workout!!.exercises[0]
        val logged = offline.log(exercise, exercise.sets[0], 60.0, 8, null, start + 5_000)
        sync.receive(WatchCodec.encode(WatchOutbox(1, logged.outbox)))
        val pending = logged.view()!!.workout!!.exercises[0]
        val confirmed = logged.edit(pending, pending.sets[0], 57.5, 10, null, now).exchange(sync)
        // Und noch einmal nach der Bestätigung.
        val real = confirmed.view()!!.workout!!.exercises[0]
        assertEquals(57.5 to 10, real.sets[0].let { it.weightKg to it.reps })
        confirmed.edit(real, real.sets[0], 55.0, 11, null, now).exchange(sync)
        val done = session(start)!!.exercises.flatMap { it.sets }.single { it.isCompleted }
        assertEquals(Triple(55.0, 11, start + 5_000), Triple(done.weightKg, done.reps, done.completedAt?.toEpochMilliseconds()))
    }

    @Test
    fun addedSetAndSetTypeReachThePhone(): Unit = runBlocking {
        val sync = sync()
        val start = now - 60_000
        var client = WatchClient().exchange(sync).start(dayId, start)
        fun bench() = client.view()!!.workout!!.exercises[0]
        client = client.log(bench(), bench().sets[0], 60.0, 8, null, start + 1_000)
        client = client.log(bench(), bench().sets[1], 45.0, 10, null, start + 2_000, SetType.DROP)
        val extra = WatchFlow.extraSet(bench(), start + 3_000)
        client = client.log(bench(), extra, 62.5, 6, null, start + 4_000).exchange(sync)
        assertEquals(3, bench().sets.size)
        suspend fun rows() = session(start)!!.exercises.first { it.exercise.name == "Bankdrücken" }.sets.sortedBy { it.position }
        assertEquals(listOf(SetType.WORKING, SetType.DROP, SetType.WORKING), rows().map { it.setType })
        assertEquals(rows()[0].id, rows()[1].parentSetId)
        assertEquals(62.5 to 6, rows()[2].let { it.weightKg to it.reps })
        client = client.reopen(WatchUndo(start, bench().id, extra.id)).exchange(sync)
        assertEquals(2, rows().size)
        assertEquals(2, bench().sets.size)
    }

    @Test
    fun openSetsAreAddedAndRemovedOnThePhoneRightAway(): Unit = runBlocking {
        val sync = sync()
        val start = now - 60_000
        var client = WatchClient().exchange(sync).start(dayId, start).exchange(sync)
        fun bench() = client.view()!!.workout!!.exercises[0]
        suspend fun rows() = session(start)!!.exercises.first { it.exercise.name == "Bankdrücken" }.sets.sortedBy { it.position }
        val planned = bench().sets.size
        client = client.addSet(bench(), start + 1_000).exchange(sync)
        assertEquals(planned + 1, rows().size)
        assertFalse(rows().last().isCompleted)
        client = client.log(bench(), bench().sets.last(), 62.5, 6, null, start + 2_000).exchange(sync)
        assertEquals(planned + 1, rows().size)
        assertTrue(rows().last().isCompleted)
        client = client.removeSet(bench(), bench().sets.first()).exchange(sync)
        assertEquals(planned, rows().size)
        assertEquals(planned, bench().sets.size)
    }

    @Test
    fun addedSetLoggedBeforeThePhoneAnsweredCountsOnce(): Unit = runBlocking {
        val sync = sync()
        val start = now - 60_000
        var client = WatchClient().exchange(sync).start(dayId, start).exchange(sync)
        fun bench() = client.view()!!.workout!!.exercises[0]
        val planned = bench().sets.size
        val at = 1_700_000_000_000L
        client = client.addSet(bench(), at)
        client = client.log(bench(), bench().sets.last(), 62.5, 6, null, start + 2_000).exchange(sync)
        assertEquals(planned + 1, bench().sets.size)
        assertEquals(planned + 1, session(start)!!.exercises.first { it.exercise.name == "Bankdrücken" }.sets.size)
    }

    @Test
    fun onlyPhoneStartsOpenTheWatch(): Unit = runBlocking {
        val sync = sync()
        WatchClient().exchange(sync)
        var opened = 0
        val collector = launch(Dispatchers.Default) { sync.phoneStarts.collect { opened++ } }
        delay(300)
        val phone = workouts.startFromDay(dayId, Clock.System.now())
        withTimeout(5_000) { while (opened == 0) delay(10) }
        workouts.discard(phone)
        delay(300)
        sync.receive(WatchCodec.encode(WatchOutbox(1, listOf(WatchEvent.Start("s", now, dayId)))))
        delay(500)
        collector.cancel()
        assertEquals(1, opened)
    }

    /** Am Handy schon beendet: Offene Sätze sind dort gelöscht, der auf der Uhr gemachte Satz zählt trotzdem. */
    @Test
    fun setsLoggedBeforeThePhoneFinishedAreNotLost(): Unit = runBlocking {
        val sync = sync()
        val id = workouts.startFromDay(dayId, Clock.System.now())
        val workout = WatchClient().exchange(sync).view()!!.workout!!
        val (bench, row) = workout.exercises
        db.sessionDao().setsOf(bench.id).first().let { workouts.updateSet(it.copy(isCompleted = true, completedAt = Clock.System.now())) }
        workouts.finish(id, Clock.System.now())
        sync.receive(
            WatchCodec.encode(
                WatchOutbox(1, listOf(WatchEvent.LogSet("1", workout.startedAtMs, workout.startedAtMs + 5, row.id, row.sets[0].id, row.exerciseId, SetType.WORKING, 50.0, 12, null))),
            ),
        )
        val sets = db.sessionDao().getFull(id)!!.exercises.associate { it.exercise.name to it.sets.size }
        assertEquals(mapOf("Bankdrücken" to 1, "Rudern" to 1), sets)
    }

    /** Uhr ohne Verbindung, am Handy läuft inzwischen ein anderes Training: Beide bleiben erhalten. */
    @Test
    fun offlineStartNextToAPhoneWorkout(): Unit = runBlocking {
        val sync = sync()
        val offline = WatchClient().exchange(sync)
        val exerciseId = offline.view()!!.days.single().exercises[0].exerciseId
        val start = now - 60_000
        val phone = workouts.startSession("Frei", Clock.System.now())
        offline.send(WatchEvent.Start("1", start, dayId), log("2", start, 0, 0, exerciseId), WatchEvent.Finish("3", start, now)).exchange(sync)
        assertEquals(1, session(start)!!.exercises.size)
        assertEquals(phone, workouts.runningSessionId())
    }

    @Test
    fun discardedWorkoutSwallowsLateEvents(): Unit = runBlocking {
        val sync = sync()
        val id = workouts.startFromDay(dayId, Clock.System.now())
        val client = WatchClient().exchange(sync)
        val w = client.view()!!.workout!!
        workouts.discard(id)
        val after = client.send(WatchEvent.Locker("1", w.startedAtMs, "3"), WatchEvent.Finish("2", w.startedAtMs, now)).exchange(sync)
        assertTrue(after.outbox.isEmpty())
        assertEquals(0, db.sessionDao().sessionCount())
    }

    @Test
    fun unreadableTextIsIgnored(): Unit = runBlocking { sync().receive("{") }

    private suspend fun planCardio(): Long {
        val run = db.exerciseDao().insert(ExerciseEntity(name = "Laufband", equipment = Equipment.MACHINE, category = de.gymtracker.core.model.ExerciseCategory.CARDIO, externalId = "Running_Treadmill"))
        db.programDao().insertPlannedExercise(PlannedExerciseEntity(dayId = dayId, exerciseId = run, position = 9, cardioMinutes = 20))
        return run
    }

    /** Eine ältere Uhr meldet kein Cardio und bekommt es nicht, eine neue schon. */
    @Test
    fun cardioOnlyGoesToWatchesThatKnowIt(): Unit = runBlocking {
        planCardio()
        val sync = sync()
        sync.receive(WatchCodec.encode(WatchOutbox(openedAtMs = 1)))
        assertEquals(2, sync.now().days.single().exercises.size)
        sync.receive(WatchCodec.encode(WatchOutbox(openedAtMs = 2, cardio = true)))
        val cardio = withTimeout(5_000) { sync.state.first { it.days.single().exercises.size == 3 } }.days.single().exercises.last().cardio
        assertEquals(de.gymtracker.core.watch.WatchCardio("Laufband", 20), cardio)
    }

    @Test
    fun cardioFromTheWatchIsLogged(): Unit = runBlocking {
        val run = planCardio()
        val sync = sync()
        sync.receive(WatchCodec.encode(WatchOutbox(openedAtMs = 1, cardio = true)))
        val start = now - 1_800_000
        val log = de.gymtracker.core.watch.WatchCardioLog(start + 1_200_000, 1_200, 3_100.0, 210)
        val events = listOf(
            WatchEvent.Start("1", start, dayId),
            WatchEvent.Cardio("2", start, WatchIds.exercise(2), run, "Laufband", log),
        )
        sync.receive(WatchCodec.encode(WatchOutbox(2, events, cardio = true)))
        val logs = withTimeout(5_000) { sync.state.first { it.workout != null } }.workout!!.exercises.last().cardio!!.logs
        assertEquals(listOf(log), logs)
        // Doppelt übertragen und danach beendet: Es bleibt eine Einheit, das Training zählt auch ohne Sätze.
        sync.receive(WatchCodec.encode(WatchOutbox(2, listOf(WatchEvent.Cardio("3", start, WatchIds.exercise(2), run, "Laufband", log), WatchEvent.Finish("4", start, now)), cardio = true)))
        val saved = session(start)!!
        assertNotNull(saved.session.endedAt)
        val row = saved.cardio.single()
        assertEquals(run, row.exerciseId)
        assertEquals(1_200, row.durationSeconds)
        assertEquals(3_100.0, row.distanceMeters)
        assertEquals(210, row.kcal)
    }
}
