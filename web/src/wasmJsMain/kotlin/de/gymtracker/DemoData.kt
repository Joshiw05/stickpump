package de.gymtracker

import de.gymtracker.core.health.PhaseType
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.nutrition.ActivityLevel
import de.gymtracker.core.nutrition.Meal
import de.gymtracker.core.nutrition.Nutrients
import de.gymtracker.core.program.ProgramTemplates
import de.gymtracker.core.program.WeekdaySchedule
import de.gymtracker.core.stats.Sex
import de.gymtracker.core.time.minusDays
import de.gymtracker.core.time.today
import de.gymtracker.data.db.entity.BodyMetricEntity
import de.gymtracker.data.db.entity.CustomFoodEntity
import de.gymtracker.data.db.entity.FoodEntryEntity
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.MetricSource
import de.gymtracker.data.db.entity.SessionExerciseEntity
import de.gymtracker.data.db.entity.TargetSource
import de.gymtracker.data.db.entity.WorkoutSessionEntity
import de.gymtracker.data.db.withTransaction
import de.gymtracker.data.nutrition.NutritionSetup
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

private const val WEEKS = 8

/** Gewicht der ersten Demo-Woche in kg, 0 = Körpergewicht. Frei erfunden, passend zu einem Fortgeschrittenen mit 80 kg. */
private val START_WEIGHTS = mapOf(
    "Barbell_Bench_Press_-_Medium_Grip" to 80.0, "Bent_Over_Barbell_Row" to 70.0, "Standing_Military_Press" to 45.0,
    "Wide-Grip_Lat_Pulldown" to 60.0, "Side_Lateral_Raise" to 10.0, "Barbell_Curl" to 30.0, "Triceps_Pushdown" to 30.0,
    "Barbell_Squat" to 100.0, "Romanian_Deadlift" to 90.0, "Leg_Press" to 160.0, "Lying_Leg_Curls" to 40.0,
    "Seated_Calf_Raise" to 80.0, "Hanging_Leg_Raise" to 0.0, "Incline_Dumbbell_Press" to 28.0, "Pullups" to 0.0,
    "Seated_Dumbbell_Press" to 22.0, "Seated_Cable_Rows" to 60.0, "Cable_Crossover" to 15.0, "Hammer_Curls" to 14.0,
    "Cable_Rope_Overhead_Triceps_Extension" to 25.0, "Barbell_Deadlift" to 125.0, "Hack_Squat" to 90.0,
    "Barbell_Hip_Thrust" to 110.0, "Seated_Leg_Curl" to 45.0, "Leg_Extensions" to 50.0, "Seated_Calf_Raise" to 45.0,
)

private class DemoFood(val meal: Meal, val name: String, val grams: Double, val per100: Nutrients)

/** Gerundete, allgemein bekannte Nährwerte, keine Einträge aus der Lebensmitteldatenbank. */
private val MENU = listOf(
    DemoFood(Meal.BREAKFAST, tr("Haferflocken", "Oats"), 80.0, Nutrients(370.0, 13.0, 59.0, 7.0)),
    DemoFood(Meal.BREAKFAST, tr("Skyr natur", "Plain skyr"), 250.0, Nutrients(63.0, 11.0, 4.0, 0.2)),
    DemoFood(Meal.BREAKFAST, tr("Banane", "Banana"), 120.0, Nutrients(89.0, 1.1, 20.0, 0.3)),
    DemoFood(Meal.LUNCH, tr("Hähnchenbrust", "Chicken breast"), 200.0, Nutrients(110.0, 23.0, 0.0, 1.5)),
    DemoFood(Meal.LUNCH, tr("Reis, gekocht", "Rice, cooked"), 250.0, Nutrients(130.0, 2.7, 28.0, 0.3)),
    DemoFood(Meal.LUNCH, tr("Brokkoli", "Broccoli"), 200.0, Nutrients(34.0, 3.0, 3.0, 0.4)),
    DemoFood(Meal.DINNER, tr("Vollkornbrot", "Wholegrain bread"), 150.0, Nutrients(215.0, 7.5, 39.0, 1.5)),
    DemoFood(Meal.DINNER, tr("Gouda", "Gouda cheese"), 60.0, Nutrients(356.0, 25.0, 0.0, 28.0)),
    DemoFood(Meal.DINNER, tr("Rührei", "Scrambled eggs"), 150.0, Nutrients(155.0, 11.0, 1.0, 12.0)),
    DemoFood(Meal.SNACK, tr("Mandeln", "Almonds"), 30.0, Nutrients(600.0, 21.0, 6.0, 52.0)),
)

/**
 * Füllt die leere Datenbank der Demo: acht Wochen Training nach Plan, Gewichtsverlauf und Tagebuch, alles bis heute.
 * Läuft bei jedem Aufruf neu, weil die Demo nichts speichert.
 */
internal suspend fun WebGraph.fillDemo() {
    val today = today()
    val firstDay = today.minusDays(WEEKS * 7)
    val zone = TimeZone.currentSystemDefault()
    val now = Clock.System.now()

    onboarding.markDone()
    support.dismiss(Int.MAX_VALUE) // kein Spendenhinweis
    profile.sex = Sex.MALE
    profile.bodyWeightKg = weightOn(0)
    seeder.seedIfNeeded()
    gyms.ensureDefault()
    val programId = programs.createFromTemplate(checkNotNull(ProgramTemplates.byId("upper_lower_4")), includeDeload = false, now).first
    programs.setActive(programId)

    val days = checkNotNull(programs.getFull(programId)).weeks.single().days.sortedBy { it.day.dayIndex }
    val weekdays = WeekdaySchedule.defaults(days.size)
    db.withTransaction {
        val dao = db.sessionDao()
        for (ago in WEEKS * 7 downTo 1) {
            val date = today.minusDays(ago)
            val day = days.getOrNull(weekdays.indexOf(date.dayOfWeek)) ?: continue
            val week = WEEKS - 1 - (ago - 1) / 7
            val start = date.at(17, 30, zone)
            val session = dao.insertSession(
                WorkoutSessionEntity(programDayId = day.day.id, name = day.day.name, startedAt = start, endedAt = start + (58 + ago % 14).minutes, bodyWeightKg = weightOn(ago)),
            )
            var at = start
            for (planned in day.exercises.sortedBy { it.plannedExercise.position }) {
                val base = START_WEIGHTS[planned.exercise.externalId] ?: 20.0
                val exercise = dao.insertSessionExercise(
                    SessionExerciseEntity(
                        sessionId = session, exerciseId = planned.exercise.id, plannedExerciseId = planned.plannedExercise.id, position = planned.plannedExercise.position,
                    ),
                )
                for (set in planned.sets.sortedBy { it.position }) {
                    at += 3.minutes
                    // Doppelte Progression: zwei Wochen mehr Wiederholungen, dann mehr Gewicht.
                    val reps = set.repsMin + (set.repsMax - set.repsMin) * (week % 2 + 1) / 2 - set.position / 2
                    dao.insertSet(
                        LoggedSetEntity(
                            sessionExerciseId = exercise, position = set.position, weightKg = progressed(base, week / 2),
                            reps = reps.coerceAtLeast(set.repsMin), rir = set.targetRir, completedAt = at,
                        ),
                    )
                }
            }
        }
    }

    db.bodyMetricDao().upsertAll(
        (WEEKS * 7 downTo 0).map { ago ->
            BodyMetricEntity(
                timestampMs = minOf(today.minusDays(ago).at(7, 0, zone), now).toEpochMilliseconds(), weightKg = weightOn(ago),
                bodyFatPercent = ((17.0 + ago * 0.025) * 10).roundToInt() / 10.0, source = MetricSource.MANUAL,
                leanMassKg = 66.5 - (ago / 7) * 0.08, boneMassKg = 3.3,
            )
        },
    )

    val food = db.nutritionDao()
    nutrition.setUp(
        NutritionSetup(PhaseType.CUT, heightCm = 181.0, weightKg = weightOn(0), birthYear = today.year - 31, activity = ActivityLevel.MODERATE, trainingsPerWeek = days.size),
        firstDay,
    )
    // Letzter Check-in vor acht Tagen: Coach Floribär hat gleich einen neuen Vorschlag.
    food.insertTarget(checkNotNull(food.latestTarget()).copy(id = 0, day = today.minusDays(8).toEpochDays(), source = TargetSource.COACH_KEPT))
    val hour = now.toLocalDateTime(zone).hour
    db.withTransaction {
        for (ago in 27 downTo 0) for (item in MENU) {
            if (ago == 0 && hour < item.meal.fromHour()) continue
            food.insertEntry(
                FoodEntryEntity(day = today.minusDays(ago).toEpochDays(), meal = item.meal, name = item.name, amountG = item.grams + (ago * 7 % 5 - 2) * item.grams / 20, per100 = item.per100),
            )
        }
        food.insertCustomFood(CustomFoodEntity(name = tr("Mein Proteinriegel", "My protein bar"), per100 = Nutrients(360.0, 33.0, 32.0, 11.0), portionG = 50.0))
    }
}

private fun Meal.fromHour() = when (this) {
    Meal.BREAKFAST -> 0
    Meal.LUNCH -> 12
    Meal.SNACK -> 15
    Meal.DINNER -> 18
}

private fun LocalDate.at(hour: Int, minute: Int, zone: TimeZone): Instant = atTime(hour, minute).toInstant(zone)

/** Leichte Diät mit den üblichen Schwankungen von Tag zu Tag. */
private fun weightOn(daysAgo: Int): Double = ((80.0 + daysAgo * 0.045 + 0.4 * sin(daysAgo * 1.7)) * 10).roundToInt() / 10.0

/** Etwa 2,5 % je Stufe, mindestens ein Schritt: 2,5 kg an Stange und Kabel, 2 kg bei Kurzhanteln, 1 kg darunter. */
private fun progressed(base: Double, steps: Int): Double {
    if (base == 0.0) return 0.0
    val step = when { base < 20 -> 1.0; base < 30 -> 2.0; else -> 2.5 }
    return base + steps * maxOf(step, (base * 0.025 / step).roundToInt() * step)
}
