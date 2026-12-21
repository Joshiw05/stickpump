package de.gymtracker.ui.training

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.data.Haptics
import de.gymtracker.data.RestNotifier
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.machines.MachineCatalog
import de.gymtracker.data.repo.ExerciseRepository
import de.gymtracker.data.repo.ProgressionService
import de.gymtracker.data.repo.WorkoutRepository
import de.gymtracker.data.seed.ExerciseSeeder
import de.gymtracker.data.settings.SettingsStore
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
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

/** Tausch im Training: Geräte derselben Bewegung als optionaler Zusatz, nicht als eigene Übungen. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SwapOptionsTest {
    private lateinit var ctx: Context
    private lateinit var db: GymDatabase
    private lateinit var repo: WorkoutRepository
    private lateinit var vm: WorkoutViewModel

    @Before
    fun setUp() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        ctx = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(ctx, GymDatabase::class.java).allowMainThreadQueries().build()
        ExerciseSeeder(ctx, db, MachineCatalog(ctx)).seedIfNeeded()
        repo = WorkoutRepository(db, db.sessionDao(), db.programDao(), ProgressionService(db))
        vm = WorkoutViewModel(repo, Haptics(ctx), ProgressionService(db), RestNotifier(ctx), SettingsStore(ctx), ExerciseRepository(db.exerciseDao()), MachineCatalog(ctx))
    }

    @After
    fun tearDown() {
        kotlinx.coroutines.runBlocking { vm.viewModelScope.coroutineContext[kotlinx.coroutines.Job]?.cancelAndJoin() }
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun legExtensionDevicesAreOptionsOfOneExercise() = runTest {
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.session.collect {} }
        val gym80 = db.exerciseDao().getByExternalId("machine:gym80-sygnum-3001-leg-extension")!!.id
        repo.startSession("T", Clock.System.now())
        vm.addExercise(gym80)
        val se = vm.session.first { it?.exercises?.isNotEmpty() == true }!!.exercises.single().sessionExercise.id
        vm.loadAlternatives(se)
        val o = vm.alternatives.first { it.loaded }
        val devices = assertNotNull(o.devices)
        assertEquals("Beinstrecker", devices.title)
        assertTrue(devices.brands.any { it.first.startsWith("Hoist") }, devices.brands.toString())
        assertTrue(devices.brands.any { it.second.exercise.id == gym80 })
        // Keine Geräte derselben Bewegung als eigene Ersatzübung
        val deviceIds = devices.ids
        assertTrue(o.others.none { it.ids.any { id -> id in deviceIds } }, o.others.map { it.title }.toString())
        assertTrue(o.others.none { it.title.startsWith("Hoist") || it.title.startsWith("Hammer") }, o.others.map { it.title }.toString())

        // "Beliebige Maschine" tauscht auf die neutrale Übung
        vm.swapToNeutral(se, devices)
        val swapped = vm.session.first { s -> s?.exercises?.singleOrNull()?.exercise?.id == devices.neutral!!.exercise.id }
        assertEquals("Beinstrecker", swapped!!.exercises.single().exercise.name)
        collector.cancel()
    }
}
