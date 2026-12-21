package de.gymtracker.data.repo

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.core.model.Equipment
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.MachineStackEntity
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GymRepositoryTest {
    private lateinit var db: GymDatabase
    private lateinit var repo: GymRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GymDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = GymRepository(db)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun ensureDefaultIsIdempotentAndCoversAllEquipment() = runTest {
        val a = repo.ensureDefault()
        val b = repo.ensureDefault()
        assertEquals(a.profile.id, b.profile.id)
        assertEquals(1, db.gymProfileDao().count())
        assertTrue(a.profile.isDefault)
        assertEquals(Equipment.entries.toSet(), a.profile.equipment)
    }

    @Test
    fun firstCreatedProfileBecomesDefaultAndSwitchWorks() = runTest {
        val a = repo.create(" Heimgym ")
        val b = repo.create("Studio")
        assertEquals("Heimgym", repo.get(a)!!.profile.name)
        assertTrue(repo.get(a)!!.profile.isDefault)
        assertFalse(repo.get(b)!!.profile.isDefault)
        repo.setDefault(b)
        assertTrue(repo.get(b)!!.profile.isDefault)
        assertFalse(repo.get(a)!!.profile.isDefault)
    }

    @Test
    fun deletingDefaultPromotesAnotherAndLastCannotBeDeleted() = runTest {
        val a = repo.create("A")
        val b = repo.create("B")
        assertTrue(repo.delete(a))
        assertTrue(repo.get(b)!!.profile.isDefault)
        assertFalse(repo.delete(b), "das letzte Profil bleibt")
        assertNotNull(repo.get(b))
    }

    @Test
    fun stackIsUniquePerProfileAndExerciseAndValidated() = runTest {
        val gym = repo.create("G")
        val ex = db.exerciseDao().insert(ExerciseEntity(name = "Beinpresse", equipment = Equipment.MACHINE))
        val first = repo.saveStack(MachineStackEntity(gymProfileId = gym, exerciseId = ex, name = "Beinpresse", minKg = 10.0, maxKg = 100.0, stepKg = 10.0))
        val again = repo.saveStack(MachineStackEntity(gymProfileId = gym, exerciseId = ex, name = "Beinpresse", minKg = 5.0, maxKg = 120.0, stepKg = 5.0, addOnWeightsKg = listOf(2.5)))
        assertEquals(first, again)
        val s = repo.stackFor(gym, ex)!!
        assertEquals(120.0, s.maxKg)
        assertEquals(listOf(2.5), s.addOnWeightsKg)
        assertEquals(1, repo.get(gym)!!.stacks.size)
        assertFailsWith<IllegalArgumentException> {
            repo.saveStack(MachineStackEntity(gymProfileId = gym, exerciseId = null, name = "X", minKg = 10.0, maxKg = 5.0, stepKg = 5.0))
        }
        repo.deleteStack(s)
        assertNull(repo.stackFor(gym, ex))
    }

    @Test
    fun stacksAreRemovedWithProfileButExerciseSurvives() = runTest {
        val keep = repo.create("Keep")
        val gym = repo.create("Weg")
        val ex = db.exerciseDao().insert(ExerciseEntity(name = "Latzug", equipment = Equipment.CABLE))
        repo.saveStack(MachineStackEntity(gymProfileId = gym, exerciseId = ex, name = "Latzug", minKg = 5.0, maxKg = 80.0, stepKg = 5.0))
        repo.delete(gym)
        assertNull(repo.get(gym))
        assertNotNull(db.exerciseDao().getWithMuscles(ex))
        assertNotNull(repo.get(keep))
    }

    @Test
    fun loadSpecAndStackSpecMapFields() = runTest {
        val id = repo.create("S")
        val p = repo.get(id)!!.profile.copy(barWeightKg = 15.0, platesKg = listOf(10.0, 2.5), cableStepKg = 5.0)
        repo.update(p)
        val spec = repo.get(id)!!.profile.loadSpec()
        assertEquals(15.0, spec.barKg)
        assertEquals(listOf(10.0, 2.5), spec.platesKg)
        assertEquals(5.0, spec.cableStepKg)
        val st = MachineStackEntity(gymProfileId = id, name = "M", minKg = 5.0, maxKg = 50.0, stepKg = 5.0, addOnWeightsKg = listOf(1.25)).spec()
        assertEquals(5.0, st.stepKg)
        assertEquals(listOf(1.25), st.addOnKg)
    }

    @Test
    fun sessionsRecordDefaultGymAndKeepItWhenGymIsDeleted() = runTest {
        val workouts = WorkoutRepository(db, db.sessionDao(), db.programDao(), ProgressionService(db))
        assertNull(db.sessionDao().getRunning(), "kein Lauf vorab")
        val a = repo.create("A")
        repo.create("B")
        val s = workouts.startSession("T", Clock.System.now())
        assertEquals(a, db.sessionDao().getRunning()!!.gymProfileId)
        assertEquals(s, db.sessionDao().getRunning()!!.id)
        repo.setDefault(repo.get(a)!!.profile.id) // keine Änderung
        repo.delete(a)
        assertNull(db.sessionDao().getRunning()!!.gymProfileId, "FK SET_NULL: Training bleibt erhalten")
    }
}
