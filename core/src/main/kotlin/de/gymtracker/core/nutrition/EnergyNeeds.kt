package de.gymtracker.core.nutrition

import de.gymtracker.core.health.PhaseType
import de.gymtracker.core.stats.Sex
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Kalorienbedarf und Tagesziel. Quellen aller Formeln und Schwellen: `docs/DATA_SOURCES.md` (Ernährung).
 *
 * Alltag ohne Training als PAL-Faktor (Referenzbereiche DGE/FAO), Krafttraining kommt über
 * [EnergyNeeds.trainingKcalPerDay] dazu. Nur der Startwert: danach korrigiert [NeedEstimator] den Bedarf anhand der eigenen Daten.
 */
enum class ActivityLevel(val pal: Double, val label: String, val hint: String) {
    LOW(1.4, "Kaum aktiv", "Büro oder Homeoffice, wenig Wege zu Fuß"),
    MODERATE(1.6, "Etwas aktiv", "Überwiegend sitzend, dazu regelmäßig Gehen oder Stehen"),
    HIGH(1.8, "Aktiv", "Den Großteil des Tages auf den Beinen, etwa Verkauf oder Handwerk"),
    VERY_HIGH(2.0, "Sehr aktiv", "Körperlich harte Arbeit, etwa Bau oder Landwirtschaft"),
}

/** Körperdaten für die Formeln. [bodyFatPercent] ist optional (Waage oder Health Connect). */
data class EnergyProfile(
    val sex: Sex,
    val ageYears: Int,
    val heightCm: Double,
    val weightKg: Double,
    val bodyFatPercent: Double? = null,
) {
    init {
        require(ageYears in AGE_RANGE) { "Alter außerhalb von $AGE_RANGE" }
        require(heightCm in HEIGHT_RANGE_CM) { "Größe außerhalb von $HEIGHT_RANGE_CM cm" }
        require(weightKg in WEIGHT_RANGE_KG) { "Gewicht außerhalb von $WEIGHT_RANGE_KG kg" }
    }

    val bmi: Double get() = weightKg / (heightCm / 100).let { it * it }

    companion object {
        val AGE_RANGE = 14..100
        val HEIGHT_RANGE_CM = 120.0..230.0
        val WEIGHT_RANGE_KG = 30.0..300.0
    }
}

/** Warum das Ziel vom reinen Rechenwert abweicht. */
enum class TargetLimit(val text: String) {
    UNDERWEIGHT("Dein BMI liegt unter 18,5. Ich plane deshalb kein Defizit, sondern Halten."),
    MINOR("Unter 18 plane ich kein Kaloriendefizit, sondern Halten."),
    MAX_DEFICIT("Das Defizit ist auf 25 % deines Bedarfs begrenzt."),
    MIN_KCAL("Das Ziel liegt an der Untergrenze, weniger empfehle ich nicht."),
}

/** Tagesziel. [maintenanceKcal] ist der Bedarf, aus dem es berechnet wurde. */
data class CalorieTarget(
    val kcal: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val maintenanceKcal: Int,
    val limits: Set<TargetLimit> = emptySet(),
)

/** Angepeilte Gewichtsänderung in % des Körpergewichts pro Woche: Standard und vorsichtige Variante. */
data class GoalRate(val standard: Double, val gentle: Double) {
    companion object {
        fun of(goal: PhaseType): GoalRate = when (goal) {
            PhaseType.CUT -> GoalRate(-0.7, -0.5)
            PhaseType.MAINTAIN -> GoalRate(0.0, 0.0)
            PhaseType.BULK -> GoalRate(0.35, 0.25)
        }
    }
}

object EnergyNeeds {
    /** Energie je kg Gewichtsänderung. Bedarfsschätzung und Ziel nutzen denselben Wert, Fehler darin heben sich am Zieltempo auf. */
    const val KCAL_PER_KG = 7700.0
    const val MIN_BMI_FOR_DEFICIT = 18.5
    const val MAX_DEFICIT_SHARE = 0.25
    val TRAININGS_PER_WEEK = 0..7
    /** Zusatzverbrauch je kg und Krafttraining: 3,5 MET abzüglich Ruhe (1 MET) über gut 70 Minuten samt Pausen. */
    private const val KCAL_PER_KG_AND_TRAINING = 3.0
    private const val PLAUSIBLE_MIN_FAT = 4.0
    private const val PLAUSIBLE_MAX_FAT = 60.0
    private const val MIN_FAT_G_PER_KG = 0.6
    private const val FAT_SHARE = 0.25
    /** Protein orientiert sich höchstens am Gewicht bei diesem BMI, sonst wird es bei starkem Übergewicht unnötig hoch. */
    private const val PROTEIN_BMI_CAP = 30.0

    fun minKcal(sex: Sex): Int = if (sex == Sex.MALE) 1500 else 1200

    /** Ruheumsatz: mit Körperfett Cunningham (fettfreie Masse), sonst Mifflin-St Jeor. */
    fun restingKcal(p: EnergyProfile): Double {
        val fat = p.bodyFatPercent?.takeIf { it in PLAUSIBLE_MIN_FAT..PLAUSIBLE_MAX_FAT }
        if (fat != null) return 500 + 22 * p.weightKg * (1 - fat / 100)
        return 10 * p.weightKg + 6.25 * p.heightCm - 5 * p.ageYears + if (p.sex == Sex.MALE) 5 else -161
    }

    /** Krafttraining auf den Tag umgelegt. */
    fun trainingKcalPerDay(weightKg: Double, trainingsPerWeek: Int): Double {
        require(trainingsPerWeek in TRAININGS_PER_WEEK) { "Trainings pro Woche außerhalb von $TRAININGS_PER_WEEK" }
        return weightKg * KCAL_PER_KG_AND_TRAINING * trainingsPerWeek / 7
    }

    fun formulaMaintenance(p: EnergyProfile, activity: ActivityLevel, trainingsPerWeek: Int): Double =
        restingKcal(p) * activity.pal + trainingKcalPerDay(p.weightKg, trainingsPerWeek)

    /** Tagesziel aus Bedarf, Ziel und Tempo (% Körpergewicht pro Woche), innerhalb der Leitplanken. */
    fun target(
        p: EnergyProfile,
        maintenanceKcal: Double,
        goal: PhaseType,
        ratePercentPerWeek: Double = GoalRate.of(goal).standard,
    ): CalorieTarget {
        val limits = mutableSetOf<TargetLimit>()
        var delta = p.weightKg * ratePercentPerWeek / 100 * KCAL_PER_KG / 7
        if (delta < 0) {
            if (p.bmi < MIN_BMI_FOR_DEFICIT) limits += TargetLimit.UNDERWEIGHT
            if (p.ageYears < 18) limits += TargetLimit.MINOR
            if (limits.isNotEmpty()) delta = 0.0
            val maxDeficit = -maintenanceKcal * MAX_DEFICIT_SHARE
            if (delta < maxDeficit) {
                delta = maxDeficit
                limits += TargetLimit.MAX_DEFICIT
            }
        }
        var kcal = maintenanceKcal + delta
        // Die Untergrenze darf bei sehr kleinem Bedarf keinen Überschuss erzeugen.
        val floor = min(minKcal(p.sex).toDouble(), maintenanceKcal)
        if (delta < 0 && kcal < floor) {
            kcal = floor
            limits += TargetLimit.MIN_KCAL
        }
        return withMacros(p, roundTo10(kcal), roundTo10(maintenanceKcal), if (delta < 0) PhaseType.CUT else goal, limits)
    }

    /** Verteilt [kcal] auf Protein, Fett und als Rest Kohlenhydrate. */
    fun withMacros(p: EnergyProfile, kcal: Int, maintenanceKcal: Int, goal: PhaseType, limits: Set<TargetLimit> = emptySet()): CalorieTarget {
        val h = p.heightCm / 100
        val refWeight = min(p.weightKg, PROTEIN_BMI_CAP * h * h)
        val protein = (refWeight * if (goal == PhaseType.CUT) 2.2 else 1.8).roundToInt()
        val fat = max(kcal * FAT_SHARE / 9, refWeight * MIN_FAT_G_PER_KG).roundToInt()
        val carbs = max(0, ((kcal - protein * 4 - fat * 9) / 4.0).roundToInt())
        return CalorieTarget(kcal, protein, carbs, fat, maintenanceKcal, limits)
    }

    private fun roundTo10(v: Double) = (v / 10).roundToInt() * 10
}
