package de.gymtracker.data.nutrition

import de.gymtracker.core.health.BodyDays
import de.gymtracker.core.health.BodySample
import de.gymtracker.core.health.PhaseType
import de.gymtracker.core.health.StrengthSet
import de.gymtracker.core.model.SetType
import de.gymtracker.core.nutrition.ActivityLevel
import de.gymtracker.core.nutrition.CalorieTarget
import de.gymtracker.core.nutrition.CheckIn
import de.gymtracker.core.nutrition.CheckInStatus
import de.gymtracker.core.nutrition.CoachInput
import de.gymtracker.core.nutrition.EnergyNeeds
import de.gymtracker.core.nutrition.EnergyProfile
import de.gymtracker.core.nutrition.Meal
import de.gymtracker.core.nutrition.NutritionCoach
import de.gymtracker.core.nutrition.Nutrients
import de.gymtracker.data.db.dao.BodyMetricDao
import de.gymtracker.data.db.dao.NutritionDao
import de.gymtracker.data.db.dao.SessionDao
import de.gymtracker.data.db.entity.CalorieTargetEntity
import de.gymtracker.data.db.entity.FoodEntryEntity
import de.gymtracker.data.db.entity.TargetSource
import de.gymtracker.data.stats.ProfileStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Tagebuch, Tagesziel und Wochen-Check-in. Gerechnet wird in `:core`, hier nur Daten holen und speichern. */
@Singleton
class NutritionRepository @Inject constructor(
    private val dao: NutritionDao,
    private val bodyDao: BodyMetricDao,
    private val sessionDao: SessionDao,
    private val profile: ProfileStore,
) {
    fun observeDay(day: LocalDate): Flow<List<FoodEntryEntity>> = dao.observeDay(day.toEpochDay())

    /** Aktuelles Ziel, null solange die Ernährung nicht eingerichtet ist. */
    fun observeTarget(): Flow<CalorieTargetEntity?> = dao.observeTarget()

    suspend fun recent(limit: Int = 20): List<FoodEntryEntity> = dao.recentEntries(limit)

    suspend fun add(day: LocalDate, meal: Meal, item: FoodItem, amountG: Double): Long {
        requireAmount(amountG)
        val name = if (item.brand.isEmpty()) item.name else "${item.name} (${item.brand})"
        return dao.insertEntry(
            FoodEntryEntity(
                day = day.toEpochDay(), meal = meal, name = name, amountG = amountG, per100 = item.per100,
                foodId = item.foodId, customFoodId = item.customFoodId,
            ),
        )
    }

    suspend fun update(entry: FoodEntryEntity) {
        requireAmount(entry.amountG)
        dao.updateEntry(entry)
    }

    suspend fun delete(entryId: Long) = dao.deleteEntry(entryId)

    /**
     * Einrichtung oder Zielwechsel. [ProfileStore] muss Größe, Geburtsjahr und Aktivität schon enthalten.
     * Ein bereits aus eigenen Daten bekannter Bedarf bleibt beim Zielwechsel erhalten, sonst gilt die Formel.
     */
    suspend fun setGoal(goal: PhaseType, today: LocalDate = LocalDate.now()): CalorieTarget {
        val p = checkNotNull(energyProfile(today)) { "Größe und Geburtsjahr fehlen." }
        val known = if (dao.lastCheckInDay() != null) dao.latestTarget()?.maintenanceKcal?.toDouble() else null
        val target = EnergyNeeds.target(p, known ?: EnergyNeeds.formulaMaintenance(p, profile.activity), goal)
        dao.insertTarget(target.toEntity(today.toEpochDay(), goal, today.toEpochDay(), TargetSource.SETUP))
        return target
    }

    /** Aktueller Stand des Coachs, null solange die Ernährung nicht eingerichtet ist. Ändert nichts. */
    suspend fun checkIn(today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): CheckIn? {
        val current = dao.latestTarget() ?: return null
        val p = energyProfile(today) ?: return null
        fun dayOf(i: Instant) = i.atZone(zone).toLocalDate().toEpochDay()
        val now = today.toEpochDay()
        return NutritionCoach.review(
            CoachInput(
                today = now,
                profile = p,
                activity = profile.activity,
                goal = current.goal,
                goalSinceDay = current.goalSinceDay,
                current = CalorieTarget(current.kcal, current.proteinG, current.carbsG, current.fatG, current.maintenanceKcal),
                lastCheckInDay = dao.lastCheckInDay(),
                body = BodyDays.daily(bodyDao.observeAll().first().map { BodySample(it.timestampMs, it.weightKg, it.bodyFatPercent) }) {
                    dayOf(Instant.ofEpochMilli(it))
                },
                intake = dao.kcalPerDay(now - HISTORY_DAYS).associate { it.day to it.kcal },
                strength = sessionDao.recordSets().filter { it.setType == SetType.WORKING && it.weightKg > 0 }
                    .map { StrengthSet(it.exerciseId, it.name, dayOf(it.startedAt), it.weightKg, it.reps, it.rir) },
            ),
        )
    }

    /**
     * Schließt den Check-in ab. [accept] = false behält das bisherige Ziel, der nächste Check-in ist trotzdem erst in einer Woche.
     * Ohne auswertbare Daten passiert nichts, der Coach fragt dann weiter nach.
     */
    suspend fun finishCheckIn(result: CheckIn, accept: Boolean, today: LocalDate = LocalDate.now()) {
        val proposal = result.proposal ?: return
        val current = dao.latestTarget() ?: return
        val day = today.toEpochDay()
        dao.insertTarget(
            if (accept && result.status == CheckInStatus.CHANGE) {
                proposal.toEntity(day, current.goal, current.goalSinceDay, TargetSource.COACH)
            } else {
                current.copy(id = 0, day = day, maintenanceKcal = proposal.maintenanceKcal, source = TargetSource.COACH_KEPT)
            },
        )
    }

    /** Aktuelle Körperdaten für die Formeln, null solange Größe oder Geburtsjahr fehlen. */
    suspend fun energyProfile(today: LocalDate = LocalDate.now()): EnergyProfile? {
        val height = profile.heightCm ?: return null
        val birthYear = profile.birthYear ?: return null
        val fatSince = today.minusDays(BODY_FAT_MAX_AGE_DAYS).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val fat = bodyDao.observeAll().first().filter { it.timestampMs >= fatSince }.mapNotNull { it.bodyFatPercent }
        return EnergyProfile(
            sex = profile.sex,
            ageYears = (today.year - birthYear).coerceIn(EnergyProfile.AGE_RANGE),
            heightCm = height,
            weightKg = profile.bodyWeightKg,
            bodyFatPercent = fat.takeIf { it.isNotEmpty() }?.average(),
        )
    }

    private fun requireAmount(g: Double) = require(g > 0 && g <= MAX_AMOUNT_G) { "Die Menge muss zwischen 1 g und 5 kg liegen." }

    private fun CalorieTarget.toEntity(day: Long, goal: PhaseType, since: Long, source: TargetSource) = CalorieTargetEntity(
        day = day, goal = goal, goalSinceDay = since, kcal = kcal, proteinG = proteinG, carbsG = carbsG, fatG = fatG,
        maintenanceKcal = maintenanceKcal, source = source,
    )

    private companion object {
        const val HISTORY_DAYS = 60L
        const val BODY_FAT_MAX_AGE_DAYS = 28L
        const val MAX_AMOUNT_G = 5_000.0
    }
}

/** Summe eines Tages oder einer Mahlzeit. */
fun List<FoodEntryEntity>.total(): Nutrients = fold(Nutrients()) { sum, e -> sum + e.per100.forAmount(e.amountG) }
