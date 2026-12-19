package de.gymtracker.ui.progress

import de.gymtracker.data.settings.SettingsStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Mechanic
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.MuscleRole
import de.gymtracker.core.stats.Sex
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.ExerciseMuscleEntity
import de.gymtracker.data.repo.ProgressionService
import de.gymtracker.data.repo.WorkoutRepository
import de.gymtracker.data.stats.ProfileStore
import de.gymtracker.data.stats.StatsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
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
import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProgressViewModelTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var db: GymDatabase
    private lateinit var workouts: WorkoutRepository
    private lateinit var vm: ProgressViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        ctx.getSharedPreferences("profile", 0).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(ctx, GymDatabase::class.java).allowMainThreadQueries().build()
        workouts = WorkoutRepository(db, db.sessionDao(), db.programDao(), ProgressionService(db))
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private suspend fun <T> real(block: suspend () -> T): T = withContext(Dispatchers.Default) { withTimeout(10_000) { block() } }

    @Test
    fun loadsAllSectionsAndReactsToProfileAndWeekChanges() = runTest {
        val ex = db.exerciseDao().insertWithMuscles(
            ExerciseEntity(name = "Bank", externalId = "Barbell_Bench_Press_-_Medium_Grip", equipment = Equipment.BARBELL, mechanic = Mechanic.COMPOUND),
            listOf(ExerciseMuscleEntity(0, Muscle.CHEST, MuscleRole.PRIMARY)),
        )
        // Zwei Trainings: gestern und vor 9 Tagen (Zeitzone des Geräts, deshalb großzügig gerundet)
        val now = Instant.now()
        for (daysAgo in listOf(1L, 9L)) {
            val id = workouts.createBackfilled("t", now.minus(Duration.ofDays(daysAgo)), 60, now)
            val se = workouts.addEditableExercise(id, ex)
            workouts.saveEditedSet(db.sessionDao().setsOf(se).single().copy(weightKg = 100.0, reps = 5), now.minus(Duration.ofDays(daysAgo)))
        }

        vm = ProgressViewModel(StatsRepository(db, ProfileStore(ctx), SettingsStore(ctx), ctx), workouts)
        real { while (!vm.loaded.value) delay(10) }

        assertEquals(ProgressViewModel.WEEKS, vm.weekly.value.size)
        assertEquals(2, vm.weekly.value.sumOf { it.sessions })
        assertEquals(ProgressViewModel.WEEKS, vm.volume.value.size)
        assertEquals(2.0, vm.volume.value.sumOf { it.muscles[Muscle.CHEST] ?: 0.0 }, "je Training ein Arbeitssatz Brust")
        assertEquals(listOf("Bank"), vm.trained.value.map { it.name })
        assertEquals(ex, vm.selectedExercise.value)
        assertEquals(2, vm.series.value.size)
        assertTrue(vm.levels.value!!.muscles.containsKey(Muscle.CHEST))
        val before = vm.levels.value!!.muscles.getValue(Muscle.CHEST).result.score

        // Körpergewicht ändern wirkt auf die Level; ungültige Werte werden abgelehnt
        assertEquals(false, vm.setBodyWeight(10.0))
        assertEquals(true, vm.setBodyWeight(120.0))
        real { while (vm.levels.value!!.bodyWeightKg != 120.0) delay(10) }
        assertTrue(vm.levels.value!!.muscles.getValue(Muscle.CHEST).result.score < before, "schwerere Person → niedrigeres Level bei gleicher Leistung")
        vm.setSex(Sex.FEMALE)
        real { while (vm.levels.value!!.sex != Sex.FEMALE) delay(10) }

        // Wochenwahl bleibt in Grenzen
        vm.shiftVolumeWeek(-1); assertEquals(0, vm.volumeWeeksAgo.value)
        repeat(30) { vm.shiftVolumeWeek(1) }
        assertEquals(ProgressViewModel.WEEKS - 1, vm.volumeWeeksAgo.value)
    }
}
