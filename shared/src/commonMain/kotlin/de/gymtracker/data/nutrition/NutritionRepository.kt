package de.gymtracker.data.nutrition

import de.gymtracker.core.i18n.tr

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
import de.gymtracker.core.nutrition.Nutrients
import de.gymtracker.core.nutrition.NutritionCoach
import de.gymtracker.core.stats.Sex
import de.gymtracker.core.time.today
import de.gymtracker.data.db.dao.BodyMetricDao
import de.gymtracker.data.db.dao.NutritionDao
import de.gymtracker.data.db.dao.SessionDao
import de.gymtracker.data.db.entity.BodyMetricEntity
import de.gymtracker.data.db.entity.CalorieTargetEntity
import de.gymtracker.data.db.entity.FoodEntryEntity
import de.gymtracker.data.db.entity.MealTemplateEntity
import de.gymtracker.data.db.entity.MealTemplateItemEntity
import de.gymtracker.data.db.entity.MealTemplateWithItems
import de.gymtracker.data.db.entity.MetricSource
import de.gymtracker.data.db.entity.TargetSource
import de.gymtracker.data.stats.ProfileStore
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Tagebuch, Tagesziel und Wochen-Check-in. Gerechnet wird in `:core`, hier nur Daten holen und speichern. */
class NutritionRepository(
    private val dao: NutritionDao,
    private val bodyDao: BodyMetricDao,
    private val sessionDao: SessionDao,
    private val profile: ProfileStore,
) {
    fun observeDay(day: LocalDate): Flow<List<FoodEntryEntity>> = dao.observeDay(day.toEpochDays())

    /** Aktuelles Ziel, null solange die Ernährung nicht eingerichtet ist. */
    fun observeTarget(): Flow<CalorieTargetEntity?> = dao.observeTarget()

    fun observeTarget(day: LocalDate): Flow<CalorieTargetEntity?> = dao.observeTargetOn(day.toEpochDays())

    suspend fun kcalPerDay(from: LocalDate): Map<LocalDate, Double> =
        dao.kcalPerDay(from.toEpochDays()).associate { LocalDate.fromEpochDays(it.day) to it.kcal }

    suspend fun recent(limit: Int = 20): List<FoodEntryEntity> = dao.recentEntries(limit)

    suspend fun add(day: LocalDate, meal: Meal, item: FoodItem, amountG: Double): Long {
        requireAmount(amountG)
        val name = if (item.brand.isEmpty()) item.name else "${item.name} (${item.brand})"
        return dao.insertEntry(
            FoodEntryEntity(
                day = day.toEpochDays(), meal = meal, name = name, amountG = amountG, per100 = item.per100,
                foodId = item.foodId, customFoodId = item.customFoodId,
            ),
        )
    }

    suspend fun update(entry: FoodEntryEntity) {
        requireAmount(entry.amountG)
        dao.updateEntry(entry)
    }

    suspend fun delete(entryId: Long) = dao.deleteEntry(entryId)

    /** Legt einen gelöschten Eintrag mit seiner alten ID wieder an. */
    suspend fun restore(entry: FoodEntryEntity) = dao.insertEntry(entry)

    /**
     * Kopiert die Einträge der [meals] von [from] auf [to], mit Menge und Nährwerten wie damals.
     * Liefert die neuen IDs, damit "Rückgängig" genau diese Einträge wieder entfernen kann.
     */
    suspend fun copyDay(from: LocalDate, to: LocalDate, meals: Set<Meal>): List<Long> =
        dao.insertEntries(dao.entriesOn(from.toEpochDays()).filter { it.meal in meals }.map { it.copy(id = 0, day = to.toEpochDays()) })

    /** Kopiert einen Eintrag mit Menge und Nährwerten auf [day] und [meal]; liefert die neue ID. */
    suspend fun copyEntry(entry: FoodEntryEntity, day: LocalDate, meal: Meal): Long =
        dao.insertEntry(entry.copy(id = 0, day = day.toEpochDays(), meal = meal))

    fun observeTemplates(): Flow<List<MealTemplateWithItems>> = dao.observeTemplates()

    /** Speichert die [entries] einer Mahlzeit als Vorlage. Leerer Name oder keine Einträge sind ein Fehler mit Meldung. */
    suspend fun saveTemplate(name: String, entries: List<FoodEntryEntity>): Long {
        val clean = name.trim()
        require(clean.isNotEmpty()) { tr("Gib der Vorlage einen Namen.", "Give the template a name.") }
        require(clean.length <= MAX_TEMPLATE_NAME) { tr("Der Name ist zu lang.", "The name is too long.") }
        require(entries.isNotEmpty()) { tr("Die Mahlzeit ist leer.", "The meal is empty.") }
        return dao.insertTemplateWithItems(
            MealTemplateEntity(name = clean),
            entries.map { MealTemplateItemEntity(templateId = 0, name = it.name, amountG = it.amountG, per100 = it.per100, foodId = it.foodId, customFoodId = it.customFoodId) },
        )
    }

    suspend fun deleteTemplate(id: Long) = dao.deleteTemplate(id)

    /** Trägt alle Zutaten der Vorlage ein, jede Menge mal [factor]. Liefert die neuen IDs für "Rückgängig". */
    suspend fun addTemplate(day: LocalDate, meal: Meal, templateId: Long, factor: Double): List<Long> {
        val template = dao.template(templateId) ?: return emptyList()
        require(factor > 0 && factor <= MAX_TEMPLATE_FACTOR) { tr("Der Faktor muss zwischen 0 und $MAX_TEMPLATE_FACTOR liegen.", "The factor must be between 0 and $MAX_TEMPLATE_FACTOR.") }
        val amounts = template.items.map { it.amountG * factor }
        amounts.forEach(::requireAmount)
        return dao.insertEntries(
            template.items.zip(amounts).map { (i, g) ->
                FoodEntryEntity(day = day.toEpochDays(), meal = meal, name = i.name, amountG = g, per100 = i.per100, foodId = i.foodId, customFoodId = i.customFoodId)
            },
        )
    }

    suspend fun deleteAll(entryIds: List<Long>) = dao.deleteEntries(entryIds)

    /** Bekannte Angaben als Vorbelegung der Einrichtung. */
    suspend fun setupDraft(): NutritionSetup {
        val weightKnown = profile.weightAtMs > 0 || profile.bodyWeightKg != ProfileStore.DEFAULT_WEIGHT
        return NutritionSetup(
            goal = dao.latestTarget()?.goal ?: PhaseType.MAINTAIN,
            heightCm = profile.heightCm,
            weightKg = profile.bodyWeightKg.takeIf { weightKnown },
            birthYear = profile.birthYear,
            sex = profile.sex,
            activity = profile.activity,
            trainingsPerWeek = profile.trainingsPerWeek ?: DEFAULT_TRAININGS,
        )
    }

    /**
     * Tagesziel zu diesen Angaben, ohne etwas zu speichern. Ein bereits aus eigenen Daten bekannter Bedarf bleibt
     * beim Zielwechsel erhalten, sonst gilt die Formel.
     */
    suspend fun preview(setup: NutritionSetup, today: LocalDate = today()): CalorieTarget {
        val p = checkNotNull(setup.toProfile(today)) { tr("Größe, Gewicht oder Geburtsjahr fehlen.", "Height, weight or birth year is missing.") }
        val known = if (dao.lastCheckInDay() != null) dao.latestTarget()?.maintenanceKcal?.toDouble() else null
        return EnergyNeeds.target(p, known ?: EnergyNeeds.formulaMaintenance(p, setup.activity, setup.trainingsPerWeek), setup.goal)
    }

    /** Einrichtung oder Zielwechsel: speichert Körperdaten und Tagesziel. */
    suspend fun setUp(setup: NutritionSetup, today: LocalDate = today()): CalorieTarget {
        val target = preview(setup, today)
        val before = setupDraft().weightKg
        profile.heightCm = setup.heightCm
        profile.birthYear = setup.birthYear
        profile.sex = setup.sex
        profile.activity = setup.activity
        profile.trainingsPerWeek = setup.trainingsPerWeek
        val weight = checkNotNull(setup.weightKg)
        if (before == null || abs(before - weight) >= WEIGHT_EPSILON_KG) {
            // Auch als Messung speichern, sonst fehlt dem Coach der erste Punkt des Gewichtsverlaufs.
            bodyDao.insert(BodyMetricEntity(timestampMs = Clock.System.now().toEpochMilliseconds(), weightKg = weight, bodyFatPercent = null, source = MetricSource.MANUAL))
            profile.bodyWeightKg = weight
        }
        // Nur korrigierte Angaben bei gleichem Ziel: die Eingewöhnung beginnt nicht von vorn.
        val since = dao.latestTarget()?.takeIf { it.goal == setup.goal }?.goalSinceDay ?: today.toEpochDays()
        dao.insertTarget(target.toEntity(today.toEpochDays(), setup.goal, since, TargetSource.SETUP))
        return target
    }

    /** Aktueller Stand des Coachs, null solange die Ernährung nicht eingerichtet ist. Ändert nichts. */
    suspend fun checkIn(today: LocalDate = today(), zone: TimeZone = TimeZone.currentSystemDefault()): CheckIn? {
        val current = dao.latestTarget() ?: return null
        val p = energyProfile(today) ?: return null
        fun dayOf(i: Instant) = i.toLocalDateTime(zone).date.toEpochDays()
        val now = today.toEpochDays()
        return NutritionCoach.review(
            CoachInput(
                today = now,
                profile = p,
                activity = profile.activity,
                trainingsPerWeek = profile.trainingsPerWeek ?: 0,
                goal = current.goal,
                goalSinceDay = current.goalSinceDay,
                current = CalorieTarget(current.kcal, current.proteinG, current.carbsG, current.fatG, current.maintenanceKcal),
                lastCheckInDay = dao.lastCheckInDay(),
                body = BodyDays.daily(bodyDao.observeAll().first().map { BodySample(it.timestampMs, it.weightKg, it.bodyFatPercent) }) {
                    dayOf(Instant.fromEpochMilliseconds(it))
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
    suspend fun finishCheckIn(result: CheckIn, accept: Boolean, today: LocalDate = today()) {
        val proposal = result.proposal ?: return
        val current = dao.latestTarget() ?: return
        val day = today.toEpochDays()
        dao.insertTarget(
            if (accept && result.status == CheckInStatus.CHANGE) {
                proposal.toEntity(day, current.goal, current.goalSinceDay, TargetSource.COACH)
            } else {
                current.copy(id = 0, day = day, maintenanceKcal = proposal.maintenanceKcal, source = TargetSource.COACH_KEPT)
            },
        )
    }

    /** Aktuelle Körperdaten für die Formeln, null solange Größe oder Geburtsjahr fehlen. */
    suspend fun energyProfile(today: LocalDate = today()): EnergyProfile? =
        setupDraft().copy(weightKg = profile.bodyWeightKg).toProfile(today)

    private fun requireAmount(g: Double) = require(g > 0 && g <= MAX_AMOUNT_G) { tr("Die Menge muss zwischen 1 g und 5 kg liegen.", "The amount must be between 1 g and 5 kg.") }

    private fun CalorieTarget.toEntity(day: Long, goal: PhaseType, since: Long, source: TargetSource) = CalorieTargetEntity(
        day = day, goal = goal, goalSinceDay = since, kcal = kcal, proteinG = proteinG, carbsG = carbsG, fatG = fatG,
        maintenanceKcal = maintenanceKcal, source = source,
    )

    companion object {
        /** Obergrenze für den Faktor, mit dem eine Vorlage eingetragen wird. */
        const val MAX_TEMPLATE_FACTOR = 10.0
        private const val MAX_TEMPLATE_NAME = 60
        private const val HISTORY_DAYS = 60L
        private const val MAX_AMOUNT_G = 5_000.0
        private const val WEIGHT_EPSILON_KG = 0.05
    }
}

private const val DEFAULT_TRAININGS = 3

/** Angaben der Einrichtung. Null = noch nicht ausgefüllt. */
data class NutritionSetup(
    val goal: PhaseType = PhaseType.MAINTAIN,
    val heightCm: Double? = null,
    val weightKg: Double? = null,
    val birthYear: Int? = null,
    val sex: Sex = Sex.MALE,
    val activity: ActivityLevel = ActivityLevel.MODERATE,
    val trainingsPerWeek: Int = DEFAULT_TRAININGS,
) {
    /** Null, solange etwas fehlt oder außerhalb des erlaubten Bereichs liegt. */
    fun toProfile(today: LocalDate = today()): EnergyProfile? {
        val age = today.year - (birthYear ?: return null)
        val height = heightCm ?: return null
        val weight = weightKg ?: return null
        if (age !in EnergyProfile.AGE_RANGE || height !in EnergyProfile.HEIGHT_RANGE_CM || weight !in EnergyProfile.WEIGHT_RANGE_KG) return null
        return EnergyProfile(sex, age, height, weight)
    }
}

/** Summe eines Tages oder einer Mahlzeit. */
fun List<FoodEntryEntity>.total(): Nutrients = fold(Nutrients()) { sum, e -> sum + e.per100.forAmount(e.amountG) }
