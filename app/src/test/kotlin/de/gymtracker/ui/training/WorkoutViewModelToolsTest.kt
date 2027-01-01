package de.gymtracker.ui.training

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Mechanic
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.MuscleRole
import de.gymtracker.core.model.SetType
import de.gymtracker.data.Haptics
import de.gymtracker.data.RestNotifier
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.ExerciseMuscleEntity
import de.gymtracker.data.repo.ProgressionService
import de.gymtracker.data.repo.WorkoutRepository
import de.gymtracker.data.settings.SettingsStore
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pausen-Regeln für Aufwärmsätze, Drop-Ketten und Supersätze sowie Tausch über die Bibliothek. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkoutViewModelToolsTest {
    private val viewModels = de.gymtracker.ui.OpenViewModels()
    private lateinit var db: GymDatabase
    private lateinit var repo: WorkoutRepository
    private lateinit var vm: WorkoutViewModel
    private lateinit var timerCollector: kotlinx.coroutines.Job

    private lateinit var settings: SettingsStore

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, GymDatabase::class.java).allowMainThreadQueries().build()
        repo = WorkoutRepository(db, db.sessionDao(), db.programDao(), ProgressionService(db))
        settings = SettingsStore(ctx)
        // Vor dem ViewModel beobachten: Es lässt die Pause in virtueller Zeit sofort ablaufen, danach wäre sie schon wieder weg.
        val live = de.gymtracker.data.LiveWorkout()
        seen.clear()
        timerCollector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher()).launch { live.rest.collect { seen += it } }
        vm = WorkoutViewModel(repo, Haptics(ctx), ProgressionService(db), RestNotifier(ctx), settings, de.gymtracker.data.repo.ExerciseRepository(db.exerciseDao()), de.gymtracker.data.machines.MachineCatalog(ctx), live).also(viewModels::add)
    }

    @After
    fun tearDown() {
        timerCollector.cancel()
        vm.stopRest()
        viewModels.close()
        db.close()
        Dispatchers.resetMain()
    }

    private suspend fun exercise(name: String, muscle: Muscle = Muscle.CHEST) = db.exerciseDao().insertWithMuscles(
        ExerciseEntity(name = name, equipment = Equipment.BARBELL, mechanic = Mechanic.COMPOUND),
        listOf(ExerciseMuscleEntity(0, muscle, MuscleRole.PRIMARY)),
    )

    /** Alle Timer-Zustände seit Start des Tests; die virtuelle Zeit von `runTest` kann einen Timer sonst "weglaufen" lassen. */
    private val seen = mutableListOf<de.gymtracker.core.workout.RestTimerState?>()
    private suspend fun awaitTimer() = real { while (seen.none { it != null }) delay(10); seen.first { it != null }!! }

    /** Echtzeit-Timeout: `runTest` überspringt sonst virtuelle Zeit, während Room noch im Hintergrund arbeitet. */
    private suspend fun <T> real(block: suspend () -> T): T = withContext(Dispatchers.Default) { withTimeout(5_000) { block() } }

    /** Wartet real, damit "kein Timer" nicht nur bedeutet "noch nicht gestartet". */
    private suspend fun settle() = withContext(Dispatchers.Default) { delay(400) }

    private suspend fun withWorkingSets(vararg ids: Long, sets: Int = 1): List<Long> {
        val s = repo.startSession("T", Clock.System.now())
        settings.setRestEnabled(s, true) // Pausen sind standardmäßig aus
        return ids.map { id ->
            val se = repo.addExercise(s, id)
            repeat(sets - 1) { repo.addSet(se) }
            db.sessionDao().setsOf(se).forEach { repo.updateSet(it.copy(weightKg = 50.0, reps = 8)) }
            se
        }
    }

    private suspend fun set(se: Long, index: Int) = db.sessionDao().setsOf(se)[index]

    @Test
    fun warmupSetStartsShortRest() = runTest {
        val bench = exercise("Bank")
        val (se) = withWorkingSets(bench)
        repo.addWarmups(se)
        vm.setCompleted(set(se, 0), true)
        assertEquals(RestDefaults.WARMUP_SECONDS, awaitTimer().totalSeconds)
    }

    @Test
    fun dropChainHasNoRestUntilLastDrop() = runTest {
        val press = exercise("Drücken")
        val (se) = withWorkingSets(press)
        val working = set(se, 0)
        repo.addDropSet(working.id, se)
        repo.addDropSet(working.id, se)
        vm.setDefaultRest(90)

        vm.setCompleted(set(se, 0), true)
        settle()
        assertTrue(seen.none { it != null }, "nach dem Arbeitssatz folgt sofort der Drop")
        vm.setCompleted(set(se, 1), true)
        settle()
        assertTrue(seen.none { it != null }, "noch ein Drop offen")
        vm.setCompleted(set(se, 2), true)
        assertEquals(90, awaitTimer().totalSeconds)
    }

    @Test
    fun supersetAlternatesWithoutRestAndRestsAfterRound() = runTest {
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.session.collect {} }
        val a = exercise("Curl", Muscle.BICEPS)
        val b = exercise("Trizeps", Muscle.TRICEPS)
        val (seA, seB) = withWorkingSets(a, b, sets = 2)
        repo.linkSuperset(seA)
        vm.setDefaultRest(60)

        vm.setCompleted(set(seA, 0), true)
        real { vm.supersetHint.first { it != null } }
        assertEquals("Weiter mit: Trizeps", vm.supersetHint.value)
        assertTrue(seen.none { it != null }, "zwischen den Übungen einer Runde keine Pause")

        vm.setCompleted(set(seB, 0), true)
        assertEquals(60, awaitTimer().totalSeconds)
        assertEquals("Weiter mit: Curl", vm.supersetHint.value)
        collector.cancel()
    }

    @Test
    fun uncompletingClearsHint() = runTest {
        val a = exercise("Curl", Muscle.BICEPS)
        val b = exercise("Trizeps", Muscle.TRICEPS)
        val (seA, _) = withWorkingSets(a, b)
        repo.linkSuperset(seA)
        vm.setCompleted(set(seA, 0), true)
        real { vm.supersetHint.first { it != null } }
        vm.setCompleted(set(seA, 0), false)
        real { vm.supersetHint.first { it == null } }
    }

    @Test
    fun pickerResultSwapsWhenSwapWasPrepared() = runTest {
        val bench = exercise("Bank")
        val dips = exercise("Dips")
        val fly = exercise("Fliegende")
        val (se) = withWorkingSets(bench)

        vm.prepareSwapFromLibrary(se)
        vm.onPicked(dips)
        real { while (db.sessionDao().getSessionExercise(se)!!.exerciseId != dips) delay(20) }
        assertEquals(bench, db.sessionDao().getSessionExercise(se)!!.replacedExerciseId)
        real { while ((vm.revisions.value[se] ?: 0) == 0) delay(10) } // bump folgt nach dem DB-Update
        assertTrue(vm.revisions.value.getValue(se) > 0, "Eingabefelder müssen neu starten")

        // Ohne vorbereiteten Tausch wird hinzugefügt
        vm.onPicked(fly)
        val s = repo.runningSessionId()!!
        real { while (db.sessionDao().exercisesOf(s).size < 2) delay(20) }
        assertNotNull(db.sessionDao().exercisesOf(s).firstOrNull { it.exerciseId == fly })
    }

    @Test
    fun dropSetAtLowestLoadReportsMessage() = runTest {
        val curl = db.exerciseDao().insertWithMuscles(
            ExerciseEntity(name = "SZ-Curl", equipment = Equipment.BARBELL, mechanic = Mechanic.ISOLATION),
            listOf(ExerciseMuscleEntity(0, Muscle.BICEPS, MuscleRole.PRIMARY)),
        )
        val s = repo.startSession("T", Clock.System.now())
        val se = repo.addExercise(s, curl)
        repo.updateSet(set(se, 0).copy(weightKg = 20.0, reps = 10))
        vm.addDropSet(set(se, 0))
        assertEquals("Kein leichteres Gewicht einstellbar", real { vm.message.first { it != null } })
    }
}
