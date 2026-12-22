package de.gymtracker.data.nutrition

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.core.health.PhaseType
import de.gymtracker.core.nutrition.CheckInStatus
import de.gymtracker.core.nutrition.Meal
import de.gymtracker.core.nutrition.Nutrients
import de.gymtracker.core.time.plusDays
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.BodyMetricEntity
import de.gymtracker.data.db.entity.MetricSource
import de.gymtracker.data.db.entity.TargetSource
import de.gymtracker.data.stats.ProfileStore
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class NutritionRepositoryTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: GymDatabase
    private lateinit var profile: ProfileStore
    private lateinit var repo: NutritionRepository
    private val start = LocalDate(2026, 12, 1)
    private val zone = TimeZone.currentSystemDefault()
    private val oats = FoodItem("Hafer Flocken", "", Nutrients(348.0, 13.2, 55.0, 6.7), 50.0, foodId = 1)

    @Before
    fun setUp() {
        ctx.getSharedPreferences("profile", 0).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(ctx, GymDatabase::class.java).allowMainThreadQueries().build()
        profile = ProfileStore(ctx)
        repo = NutritionRepository(db.nutritionDao(), db.bodyMetricDao(), db.sessionDao(), profile)
    }

    @After
    fun tearDown() = db.close()

    private fun setup(goal: PhaseType) = NutritionSetup(goal, heightCm = 180.0, weightKg = 80.0, birthYear = 1996)

    @Test
    fun diaryAddsUpAndKeepsValues() = runTest {
        repo.add(start, Meal.BREAKFAST, oats, 50.0)
        val id = repo.add(start, Meal.SNACK, oats.copy(name = "Riegel", brand = "Marke"), 100.0)
        repo.add(start.plusDays(1), Meal.LUNCH, oats, 10.0)
        val day = repo.observeDay(start).first()
        assertEquals(listOf("Hafer Flocken", "Riegel (Marke)"), day.map { it.name })
        assertEquals(522.0, day.total().kcal, 0.001)
        repo.update(day.last().copy(amountG = 50.0))
        assertEquals(348.0, repo.observeDay(start).first().total().kcal, 0.001)
        repo.delete(id)
        assertEquals(1, repo.observeDay(start).first().size)
        assertFailsWith<IllegalArgumentException> { repo.add(start, Meal.LUNCH, oats, 0.0) }
        assertEquals(listOf("Hafer Flocken"), repo.recent().map { it.name })
    }

    @Test
    fun setupNeedsProfileAndStoresFormulaTarget() = runTest {
        assertNull(repo.checkIn(start, zone))
        assertFailsWith<IllegalStateException> { repo.setUp(setup(PhaseType.CUT).copy(heightCm = null), start) }
        assertNull(repo.setupDraft().weightKg) // nie eingegeben: der Standardwert gilt nicht als bekannt
        repo.preview(setup(PhaseType.CUT), start)
        assertNull(repo.observeTarget().first()) // die Vorschau speichert nichts
        val t = repo.setUp(setup(PhaseType.CUT), start)
        assertEquals(2950, t.maintenanceKcal) // (800 + 1125 - 150 + 5) * 1,6 + 80 * 3 * 3 / 7
        assertEquals(t.kcal, repo.observeTarget().first()!!.kcal)
        assertEquals(setup(PhaseType.CUT), repo.setupDraft())
        assertEquals(listOf(80.0), db.bodyMetricDao().observeAll().first().map { it.weightKg })
        repo.setUp(setup(PhaseType.BULK), start.plusDays(2)) // gleiches Gewicht: keine zweite Messung
        assertEquals(1, db.bodyMetricDao().count())
        // Jeder Tag zeigt das Ziel, das damals galt, Tage davor das erste.
        suspend fun goalOn(d: Int) = repo.observeTarget(start.plusDays(d)).first()!!.goal
        assertEquals(listOf(PhaseType.CUT, PhaseType.CUT, PhaseType.BULK), listOf(goalOn(-3), goalOn(1), goalOn(5)))
        repo.setUp(setup(PhaseType.CUT), start)
        assertEquals(CheckInStatus.NOT_DUE, repo.checkIn(start.plusDays(3), zone)!!.status)
        assertEquals(CheckInStatus.NEEDS_DATA, repo.checkIn(start.plusDays(8), zone)!!.status)
    }

    private suspend fun liveOnPlan(days: Int, kcal: Double, kgPerDay: Double) {
        for (i in 0..days) {
            val day = start.plusDays(i)
            repo.add(day, Meal.LUNCH, FoodItem("Essen", "", Nutrients(100.0, 5.0, 10.0, 4.0), null, foodId = 2), kcal)
            db.bodyMetricDao().insert(
                BodyMetricEntity(
                    timestampMs = day.atTime(7, 0).toInstant(zone).toEpochMilliseconds(),
                    weightKg = 80.0 + kgPerDay * i, source = MetricSource.MANUAL,
                ),
            )
        }
    }

    @Test
    fun acceptedAndDeclinedCheckIns() = runTest {
        val first = repo.setUp(setup(PhaseType.CUT), start)
        liveOnPlan(35, first.kcal.toDouble(), 0.0) // Gewicht steht: Bedarf liegt niedriger als die Formel
        val today = start.plusDays(28)
        val r = assertNotNull(repo.checkIn(today, zone))
        assertEquals(CheckInStatus.CHANGE, r.status)

        repo.finishCheckIn(r, accept = false, today)
        val kept = db.nutritionDao().latestTarget()!!
        assertEquals(first.kcal, kept.kcal)
        assertEquals(TargetSource.COACH_KEPT, kept.source)
        assertEquals(CheckInStatus.NOT_DUE, repo.checkIn(today.plusDays(1), zone)!!.status)

        val next = repo.checkIn(today.plusDays(7), zone)!!
        repo.finishCheckIn(next, accept = true, today.plusDays(7))
        val accepted = db.nutritionDao().latestTarget()!!
        assertEquals(next.proposal!!.kcal, accepted.kcal)
        assertEquals(start.toEpochDays(), accepted.goalSinceDay)

        // Zielwechsel: der gelernte Bedarf bleibt, die Eingewöhnung beginnt neu.
        val maintain = repo.setUp(setup(PhaseType.MAINTAIN), today.plusDays(8))
        assertEquals(accepted.maintenanceKcal, maintain.kcal)
        assertEquals(CheckInStatus.NOT_DUE, repo.checkIn(today.plusDays(9), zone)!!.status)
    }
}
