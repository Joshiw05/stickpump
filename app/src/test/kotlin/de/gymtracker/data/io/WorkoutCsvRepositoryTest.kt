package de.gymtracker.data.io

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.core.io.Csv
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.SetType
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkoutCsvRepositoryTest {
    private lateinit var db: GymDatabase
    private lateinit var repo: WorkoutCsvRepository
    private val zone = TimeZone.of("Europe/Berlin")

    private val strong = """
        Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,Notes,Workout Notes,RPE
        2024-01-22 12:28:00,Upper A,1h 05m,Bench Press (Barbell),1,100,8,,,,,8
        2024-01-22 12:28:00,Upper A,1h 05m,Bench Press (Barbell),D,80,10,,,,,
        2024-01-22 12:28:00,Upper A,1h 05m,kniebeuge,1,120,5,,,,,
        2024-01-22 12:28:00,Upper A,1h 05m,Zottman Curl (Dumbbell),1,12,10,,,,,
    """.trimIndent()

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GymDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = WorkoutCsvRepository(db)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun importMapsNamesCreatesCustomAndSkipsDuplicates() = runTest {
        val bench = db.exerciseDao().insert(ExerciseEntity(name = "Bankdrücken (Langhantel)", nameEn = "Barbell Bench Press", equipment = Equipment.BARBELL))
        val squat = db.exerciseDao().insert(ExerciseEntity(name = "Kniebeuge", nameEn = "Barbell Squat", equipment = Equipment.BARBELL))

        val r = repo.importCsv(strong, WeightUnit.KG, zone)
        assertEquals(1, r.workouts)
        assertEquals(4, r.sets)
        assertEquals(listOf("Zottman Curl (Dumbbell)"), r.newExercises)
        assertEquals(WeightUnit.KG, r.assumedUnit)

        val session = db.sessionDao().finishedSessions().single()
        val full = assertNotNull(db.sessionDao().getFull(session.id))
        val ex = full.exercises.sortedBy { it.sessionExercise.position }
        assertEquals(listOf(bench, squat), ex.take(2).map { it.exercise.id })
        val custom = ex[2].exercise
        assertEquals(true, custom.isCustom)
        assertEquals(Equipment.DUMBBELL, custom.equipment)
        val benchSets = ex[0].sets.sortedBy { it.position }
        assertEquals(2, benchSets[0].rir)
        assertEquals(SetType.DROP, benchSets[1].setType)
        assertEquals(benchSets[0].id, benchSets[1].parentSetId)
        assertNull(benchSets[1].rir)
        assertEquals(65L, (session.endedAt!! - session.startedAt).inWholeMinutes)

        val again = repo.importCsv(strong, WeightUnit.KG, zone)
        assertEquals(0, again.workouts)
        assertEquals(1, again.duplicates)
        assertEquals(1, db.sessionDao().finishedSessions().size)
    }

    @Test
    fun exportWritesEveryCompletedSet() = runTest {
        repo.importCsv(strong, WeightUnit.KG, zone)
        val export = repo.exportCsv(zone)
        assertEquals(4, export.sets)
        val rows = Csv.parse(export.text)
        assertEquals(5, rows.size)
        assertEquals(listOf("2024-01-22 12:28", "Upper A", "Bench Press (Barbell)", "1", "working", "100", "8", "2", ""), rows[1])
    }
}
