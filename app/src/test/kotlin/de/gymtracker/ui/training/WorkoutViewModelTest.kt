package de.gymtracker.ui.training

import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.SetType
import de.gymtracker.data.Haptics
import de.gymtracker.data.RestNotifier
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.repo.FinishResult
import de.gymtracker.data.repo.ProgressionService
import de.gymtracker.data.repo.WorkoutRepository
import de.gymtracker.data.settings.SettingsStore
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkoutViewModelTest {
    private lateinit var db: GymDatabase
    private lateinit var repo: WorkoutRepository
    private lateinit var vm: WorkoutViewModel
    private lateinit var settings: SettingsStore
    private lateinit var ctx: android.content.Context

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        settings = SettingsStore(ctx)
        db = Room.inMemoryDatabaseBuilder(ctx, GymDatabase::class.java).allowMainThreadQueries().build()
        repo = WorkoutRepository(db, db.sessionDao(), db.programDao(), ProgressionService(db))
        vm = WorkoutViewModel(repo, Haptics(ctx), ProgressionService(db), RestNotifier(ctx), settings, de.gymtracker.data.repo.ExerciseRepository(db.exerciseDao()), de.gymtracker.data.machines.MachineCatalog(ctx))
    }

    @After
    fun tearDown() {
        vm.stopRest()
        // Laufende ViewModel-Arbeit beenden, bevor die Datenbank schließt; sonst landen späte Room-Aufrufe
        // als "uncaught exception" im nächsten Test (wackelige Läufe dieser Klasse).
        kotlinx.coroutines.runBlocking { vm.viewModelScope.coroutineContext[kotlinx.coroutines.Job]?.cancelAndJoin() }
        db.close()
        Dispatchers.resetMain()
    }

    private suspend fun startWithExercise(restOn: Boolean = true): Long {
        val ex = db.exerciseDao().insert(ExerciseEntity(name = "Bankdrücken", equipment = Equipment.BARBELL))
        val sessionId = repo.startSession("T", Clock.System.now())
        if (restOn) settings.setRestEnabled(sessionId, true) // Pausen sind standardmäßig aus
        vm.addExercise(ex)
        // Session wird asynchron aus Room geladen
        vm.session.first { it?.exercises?.isNotEmpty() == true }
        return ex
    }

    @Test
    fun restIsOffByDefault() = runTest {
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.session.collect {} }
        startWithExercise(restOn = false)
        val set = vm.session.value!!.exercises.single().sets.single()
        vm.setCompleted(set.copy(weightKg = 80.0, reps = 8), true)
        vm.session.first { s -> s?.exercises?.single()?.sets?.single()?.isCompleted == true }
        assertNull(vm.restTimer.value)
        collector.cancel()
    }

    /** Auch wenn die Übung von Hand gewählt und eine davor ausgelassen wurde. */
    @Test
    fun lastSetMovesOnToTheNextOpenExercise() = runTest {
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.session.collect {} }
        val session = repo.startSession("T", Clock.System.now())
        val (skipped, chosen, next) = listOf("A", "B", "C").map { repo.addExercise(session, db.exerciseDao().insert(ExerciseEntity(name = it, equipment = Equipment.BARBELL))) }
        repo.addSet(chosen)
        vm.select(chosen)
        suspend fun check(se: Long, i: Int) = vm.setCompleted(db.sessionDao().setsOf(se)[i].copy(weightKg = 80.0, reps = 8), true)
        check(chosen, 0)
        vm.session.first { s -> s?.exercises?.any { e -> e.sets.any { it.isCompleted } } == true }
        assertEquals(chosen, vm.selectedId.value)
        check(chosen, 1)
        vm.selectedId.first { it == next }
        check(next, 0)
        vm.selectedId.first { it == skipped }
        collector.cancel()
    }

    /** Der erste Satz lief viel leichter als geplant: Der Vorschlag für den zweiten steigt sofort. */
    @Test
    fun suggestionFollowsTheSetsOfToday() = runTest {
        val press = db.exerciseDao().insert(ExerciseEntity(name = "Brustpresse", equipment = Equipment.BARBELL))
        val old = repo.startSession("alt", Clock.System.now().minus(86_400.seconds))
        db.sessionDao().setsOf(repo.addExercise(old, press)).forEach { db.sessionDao().updateSet(it.copy(weightKg = 100.0, reps = 5, isCompleted = true)) }
        repo.finish(old, Clock.System.now().minus(80_000.seconds))
        val programs = de.gymtracker.data.repo.ProgramRepository(db)
        val program = programs.createProgram("P", de.gymtracker.core.model.ProgramGoal.HYPERTROPHY, Clock.System.now())
        val day = programs.getFull(program)!!.weeks.single().days.single().day.id
        programs.addExercise(day, press, de.gymtracker.core.model.ProgramGoal.HYPERTROPHY)
        val se = repo.getFull(repo.startFromDay(day, Clock.System.now()))!!.exercises.single().sessionExercise.id
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.session.collect {} }
        assertEquals(100.0, vm.suggestions.first { se in it }.getValue(se).weightKg)
        vm.setCompleted(db.sessionDao().setsOf(se).first().copy(weightKg = 100.0, reps = 20), true)
        vm.suggestions.first { s -> s[se]?.weightKg?.let { it > 100 } == true }
        collector.cancel()
    }

    @Test
    fun completingWorkingSetStartsDefaultRest() = runTest {
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.session.collect {} }
        startWithExercise()
        val set = vm.session.value!!.exercises.single().sets.single()

        vm.setDefaultRest(90)
        vm.setCompleted(set.copy(weightKg = 80.0, reps = 8), true)
        val timer = vm.restTimer.first { it != null }
        assertEquals(90, timer!!.totalSeconds)
        val saved = vm.session.first { s -> s?.exercises?.single()?.sets?.single()?.isCompleted == true }
        assertNotNull(saved!!.exercises.single().sets.single().completedAt)
        collector.cancel()
    }

    @Test
    fun warmupSetUsesShortRestAndUncheckKeepsTimer() = runTest {
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.session.collect {} }
        startWithExercise()
        val set = vm.session.value!!.exercises.single().sets.single()
        vm.setCompleted(set.copy(setType = SetType.WARMUP, weightKg = 40.0, reps = 10), true)
        assertEquals(RestDefaults.WARMUP_SECONDS, vm.restTimer.first { it != null }!!.totalSeconds)

        vm.adjustRest(15)
        assertEquals(RestDefaults.WARMUP_SECONDS + 15, vm.restTimer.value!!.totalSeconds)
        vm.stopRest()
        assertNull(vm.restTimer.value)
        collector.cancel()
    }

    @Test
    fun warmupRestComesFromSettings() = runTest {
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.session.collect {} }
        settings.setWarmupRestSeconds(45)
        startWithExercise()
        val set = vm.session.value!!.exercises.single().sets.single()
        vm.setCompleted(set.copy(setType = SetType.WARMUP, weightKg = 40.0, reps = 10), true)
        assertEquals(45, vm.restTimer.first { it != null }!!.totalSeconds)
        vm.stopRest()
        collector.cancel()
    }

    @Test
    fun defaultRestIsPersistedForNextWorkout() = runTest {
        vm.setDefaultRest(150)
        assertEquals(150, settings.current.restSeconds)
        val next = WorkoutViewModel(repo, Haptics(ctx), ProgressionService(db), RestNotifier(ctx), SettingsStore(ctx), de.gymtracker.data.repo.ExerciseRepository(db.exerciseDao()), de.gymtracker.data.machines.MachineCatalog(ctx))
        assertEquals(150, next.appSettings.value.restSeconds)
    }

    @Test
    fun finishSavesCompletedWorkAndClearsRunningSession() = runTest {
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.session.collect {} }
        startWithExercise()
        val set = vm.session.value!!.exercises.single().sets.single()
        vm.setCompleted(set.copy(weightKg = 60.0, reps = 10), true)
        vm.session.first { s -> s?.exercises?.single()?.sets?.single()?.isCompleted == true }

        // Die Session ist schon beendet, bevor das Ergebnis kommt (danach wird noch der Überblick geladen). Deshalb auf beides warten.
        val result = kotlinx.coroutines.CompletableDeferred<FinishResult>()
        vm.finish { result.complete(it) }
        assertEquals(FinishResult.SAVED, result.await())
        vm.session.first { it == null }
        assertNull(vm.restTimer.value)
        assertEquals(1, repo.observeHistory().first().size)
        collector.cancel()
    }

    @Test
    fun previousPerformanceIsLoadedForNewExercise() = runTest {
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.session.collect {} }
        val ex = startWithExercise()
        val set = vm.session.value!!.exercises.single().sets.single()
        vm.setCompleted(set.copy(weightKg = 70.0, reps = 9), true)
        vm.session.first { s -> s?.exercises?.single()?.sets?.single()?.isCompleted == true }
        vm.finish { }
        vm.session.first { it == null }

        repo.startSession("T2", Clock.System.now().plus(100.seconds))
        vm.addExercise(ex)
        val prev = vm.previous.first { it[ex]?.isNotEmpty() == true }
        assertTrue(prev.getValue(ex).any { it.weightKg == 70.0 && it.reps == 9 })
        collector.cancel()
    }

    @Test
    fun selectionFollowsAddedExerciseAndMovesOnAfterTheLastSet() = runTest {
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.session.collect {} }
        startWithExercise()
        // Warten statt .value lesen: Die Datenbank meldet sich erst kurz danach. Bleibt der Wert aus, läuft der Test in sein Zeitlimit.
        val first = vm.session.value!!.exercises.single().sessionExercise.id
        vm.selectedId.first { it == first } // die zuerst hinzugefügte Übung wird angezeigt
        val second = db.exerciseDao().insert(ExerciseEntity(name = "Kniebeuge", equipment = Equipment.BARBELL))
        vm.addExercise(second)
        vm.session.first { it?.exercises?.size == 2 }
        val secondId = vm.session.value!!.exercises.first { it.exercise.id == second }.sessionExercise.id
        vm.selectedId.first { it == secondId } // neu hinzugefügt wird angezeigt
        vm.select(first)
        val set = vm.session.value!!.exercises.first { it.sessionExercise.id == first }.sets.single()
        vm.setCompleted(set.copy(weightKg = 80.0, reps = 5), true)
        vm.session.first { s -> s?.exercises?.any { e -> e.sets.any { it.isCompleted } } == true }
        vm.selectedId.first { it == secondId } // mit dem letzten Satz geht es zur nächsten offenen Übung
        // Zurück zur erledigten Übung: Sie bleibt stehen, solange dort nichts abgehakt wird.
        vm.select(first)
        vm.addSet(secondId)
        vm.session.first { s -> s?.exercises?.first { it.sessionExercise.id == secondId }?.sets?.size == 2 }
        assertEquals(first, vm.selectedId.value)
        collector.cancel()
    }

    @Test
    fun heavierCompletedSetIsMarkedAsRecord() = runTest {
        val ex = db.exerciseDao().insert(ExerciseEntity(name = "Kniebeuge", equipment = Equipment.BARBELL))
        // Frühere Session: 100 kg × 5
        val old = repo.startSession("alt", Clock.System.now().minus(86_400.seconds))
        val oldSe = repo.addExercise(old, ex)
        db.sessionDao().setsOf(oldSe).forEach { db.sessionDao().deleteSet(it) }
        db.sessionDao().insertSet(de.gymtracker.data.db.entity.LoggedSetEntity(sessionExerciseId = oldSe, position = 0, weightKg = 100.0, reps = 5))
        repo.finish(old, Clock.System.now().minus(80_000.seconds))

        // Erst jetzt beobachten: sonst sieht das ViewModel die alte Session noch laufen (Ursache der wackeligen Läufe).
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.session.collect {} }
        val current = repo.startSession("T", Clock.System.now())
        vm.addExercise(ex)
        // Ergebnis von first() verwenden statt .value: die Session kann kurz danach neu laden (flaky NPE).
        // Die alte Session kann noch kurz sichtbar sein, deshalb die ID prüfen.
        // Auf Übung UND Satz warten: Room kann die Session zwischen beiden Einfügungen melden.
        val set = vm.session.first { it?.session?.id == current && it.exercises.singleOrNull()?.sets?.isNotEmpty() == true }!!.exercises.single().sets.single()
        vm.setCompleted(set.copy(weightKg = 105.0, reps = 5), true)
        vm.session.first { s -> s?.exercises?.single()?.sets?.single()?.isCompleted == true }
        val marks = vm.records.first { it.isNotEmpty() }
        assertTrue(de.gymtracker.core.stats.RecordType.WEIGHT in marks[set.id].orEmpty())
        // Wieder öffnen nimmt den Pokal weg.
        vm.setCompleted(set.copy(weightKg = 105.0, reps = 5), false)
        vm.session.first { s -> s?.exercises?.single()?.sets?.single()?.isCompleted == false }
        vm.records.first { it.isEmpty() }
        vm.stopRest()
        collector.cancel()
    }

    @Test
    fun completingSetInSupersetSwitchesToPartnerExercise() = runTest {
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.session.collect {} }
        startWithExercise()
        val first = vm.session.first { it?.exercises?.size == 1 }!!.exercises.single().sessionExercise.id
        val second = db.exerciseDao().insert(ExerciseEntity(name = "Kniebeuge", equipment = Equipment.BARBELL))
        vm.addExercise(second)
        val secondId = vm.session.first { it?.exercises?.size == 2 }!!.exercises.first { it.exercise.id == second }.sessionExercise.id
        vm.linkSuperset(first)
        vm.session.first { s -> s?.exercises?.all { it.sessionExercise.supersetGroup != null } == true }
        vm.select(first)
        val set = vm.session.value!!.exercises.first { it.sessionExercise.id == first }.sets.first()
        vm.setCompleted(set.copy(weightKg = 80.0, reps = 5), true)
        vm.selectedId.first { it == secondId }
        assertEquals(secondId, vm.selectedId.value)
        vm.stopRest()
        collector.cancel()
    }

    @Test
    fun lockerNumberIsStoredAndReturnedInFinishSummary() = runTest {
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.session.collect {} }
        startWithExercise()
        val se = vm.session.first { it?.exercises?.size == 1 }!!.exercises.single()
        vm.setLocker("  A42 ")
        vm.session.first { it?.session?.lockerNumber == "A42" }
        vm.setCompleted(se.sets.first().copy(weightKg = 100.0, reps = 5), true)
        vm.session.first { s -> s?.exercises?.single()?.sets?.any { it.isCompleted } == true }
        val done = kotlinx.coroutines.CompletableDeferred<WorkoutSummary?>()
        vm.finishWithSummary { _, sum -> done.complete(sum) }
        val sum = done.await()!!
        assertEquals("A42", sum.lockerNumber)
        assertEquals(1, sum.exerciseCount)
        assertEquals(500.0, sum.tonnageKg, 1e-9)
        collector.cancel()
    }

    /** Nach einem Neustart der App muss der Vorschlag weiter zur getauschten Übung gehören, nicht zur geplanten. */
    @Test
    fun suggestionAfterSwapUsesHistoryOfReplacement() = runTest {
        val planned = db.exerciseDao().insert(ExerciseEntity(name = "Kniebeuge", equipment = Equipment.BARBELL))
        val other = db.exerciseDao().insert(ExerciseEntity(name = "Frontkniebeuge", equipment = Equipment.BARBELL))
        val old = repo.startSession("alt", Clock.System.now().minus(86_400.seconds))
        for ((exercise, kg) in listOf(planned to 140.0, other to 60.0)) {
            val se = repo.addExercise(old, exercise)
            db.sessionDao().setsOf(se).forEach { db.sessionDao().updateSet(it.copy(weightKg = kg, reps = 8, rir = 2, isCompleted = true)) }
        }
        repo.finish(old, Clock.System.now().minus(80_000.seconds))
        val programs = de.gymtracker.data.repo.ProgramRepository(db)
        val program = programs.createProgram("P", de.gymtracker.core.model.ProgramGoal.HYPERTROPHY, Clock.System.now())
        val day = programs.getFull(program)!!.weeks.single().days.single().day.id
        programs.addExercise(day, planned, de.gymtracker.core.model.ProgramGoal.HYPERTROPHY)
        val session = repo.startFromDay(day, Clock.System.now())
        val se = repo.getFull(session)!!.exercises.single().sessionExercise.id

        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.session.collect {} }
        val before = vm.suggestions.first { se in it }.getValue(se)
        assertTrue(before.weightKg > 100, "geplante Übung: ${before.weightKg}")
        vm.swap(se, other)
        vm.suggestions.first { s -> s[se]?.weightKg?.let { it < 100 } == true }

        val restarted = WorkoutViewModel(repo, Haptics(ctx), ProgressionService(db), RestNotifier(ctx), settings, de.gymtracker.data.repo.ExerciseRepository(db.exerciseDao()), de.gymtracker.data.machines.MachineCatalog(ctx))
        val after = restarted.suggestions.first { se in it }.getValue(se)
        assertTrue(after.weightKg < 100, "nach Neustart: ${after.weightKg}")
        restarted.viewModelScope.coroutineContext[kotlinx.coroutines.Job]?.cancelAndJoin()
        collector.cancel()
    }

    @Test
    fun lockerDoesNotReopenFinishedWorkout() = runTest {
        val id = repo.startSession("T", Clock.System.now().minus(600.seconds))
        db.sessionDao().updateSession(repo.getFull(id)!!.session.copy(endedAt = Clock.System.now()))
        repo.setLocker(id, " 7 ")
        val saved = repo.getFull(id)!!.session
        assertEquals("7", saved.lockerNumber)
        assertNotNull(saved.endedAt)
    }

    /** Die Eingabefelder starten mit der Revision neu: Dann muss die Session schon die Werte der neuen Übung zeigen. */
    @Test
    fun fieldsRestartOnlyWithTheSetsOfTheSwappedExercise() = runTest {
        val a = db.exerciseDao().insert(ExerciseEntity(name = "A", equipment = Equipment.BARBELL))
        val b = db.exerciseDao().insert(ExerciseEntity(name = "B", equipment = Equipment.BARBELL))
        val s = repo.startSession("T", Clock.System.now())
        val se = repo.addExercise(s, a)
        db.sessionDao().setsOf(se).forEach { repo.updateSet(it.copy(weightKg = 87.5, reps = 8)) }
        vm.session.first { it?.exercises?.single()?.sets?.single()?.weightKg == 87.5 }
        val shown = kotlinx.coroutines.CompletableDeferred<Double?>()
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch {
            vm.revisions.first { se in it }
            shown.complete(vm.session.value?.exercises?.single()?.sets?.single()?.weightKg)
        }
        vm.swap(se, b)
        assertEquals(0.0, shown.await())
        collector.cancel()
    }

    @Test
    fun removedExerciseComesBackWithUndo() = runTest {
        val a = db.exerciseDao().insert(ExerciseEntity(name = "A", equipment = Equipment.BARBELL))
        val s = repo.startSession("T", Clock.System.now())
        val se = repo.addExercise(s, a)
        val before = repo.getFull(s)
        vm.deleteExercise(before!!.exercises.single().sessionExercise)
        vm.deleted.first { it != null }
        assertEquals(0, repo.getFull(s)!!.exercises.size)
        vm.undoDelete()
        vm.selectedId.first { it == se }
        assertEquals(before, repo.getFull(s))
    }
}
