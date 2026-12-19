package de.gymtracker.ui.exercises

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.core.model.Equipment
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.repo.ExerciseRepository
import de.gymtracker.data.repo.GymRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExercisesViewModelGymFilterTest {
    private lateinit var db: GymDatabase

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GymDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun gymOnlyHidesExercisesWithoutAvailableEquipment() = runTest {
        val gyms = GymRepository(db)
        val gym = gyms.create("Home")
        gyms.update(gyms.get(gym)!!.profile.copy(equipment = setOf(Equipment.DUMBBELL, Equipment.BODYWEIGHT)))
        db.exerciseDao().insert(ExerciseEntity(name = "Langhantel-Rudern", equipment = Equipment.BARBELL, isCustom = true))
        db.exerciseDao().insert(ExerciseEntity(name = "Kurzhantel-Rudern", equipment = Equipment.DUMBBELL, isCustom = true))
        db.exerciseDao().insert(ExerciseEntity(name = "Klimmzug", equipment = Equipment.BODYWEIGHT, isCustom = true))

        val vm = ExercisesViewModel(ExerciseRepository(db.exerciseDao()), gyms, de.gymtracker.data.machines.MachineCatalog(androidx.test.core.app.ApplicationProvider.getApplicationContext()))
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.exercises.collect {} }

        assertEquals(3, vm.exercises.first { it.size == 3 }.size)
        vm.gymOnly.value = true
        val filtered = vm.exercises.first { it.size == 2 }
        assertEquals(setOf("Kurzhantel-Rudern", "Klimmzug"), filtered.map { it.exercise.name }.toSet())
        vm.gymOnly.value = false
        assertEquals(3, vm.exercises.first { it.size == 3 }.size)
        collector.cancel()
    }
}
