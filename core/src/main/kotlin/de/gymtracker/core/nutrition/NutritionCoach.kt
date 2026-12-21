package de.gymtracker.core.nutrition

import de.gymtracker.core.health.BodyComparisons
import de.gymtracker.core.health.BodyDay
import de.gymtracker.core.health.BodyFatOutliers
import de.gymtracker.core.health.ChangeStatus
import de.gymtracker.core.health.PhaseType
import de.gymtracker.core.health.StrengthSet
import kotlin.math.abs
import kotlin.math.roundToLong

/** Alles, was Floribär für den Wochen-Check-in braucht. Tage sind Epoch-Tage in der Zeitzone des Geräts. */
data class CoachInput(
    val today: Long,
    val profile: EnergyProfile,
    val activity: ActivityLevel,
    val trainingsPerWeek: Int,
    val goal: PhaseType,
    val goalSinceDay: Long,
    val current: CalorieTarget,
    /** Tag des letzten Check-ins, null = noch keiner seit [goalSinceDay]. */
    val lastCheckInDay: Long? = null,
    val body: List<BodyDay> = emptyList(),
    val intake: Map<Long, Double> = emptyMap(),
    val strength: List<StrengthSet> = emptyList(),
)

enum class CheckInStatus {
    /** Noch keine Woche seit dem letzten Check-in. */
    NOT_DUE,
    /** Fällig, aber zu wenige Daten für eine ehrliche Empfehlung. */
    NEEDS_DATA,
    /** Ausgewertet, das Ziel passt. */
    KEEP,
    /** Ausgewertet, [CheckIn.proposal] weicht vom aktuellen Ziel ab. */
    CHANGE,
}

/** Ergebnis des Check-ins. Es gilt erst, wenn der Nutzer [proposal] bestätigt. */
data class CheckIn(
    val status: CheckInStatus,
    val headline: String,
    val reasons: List<String> = emptyList(),
    val proposal: CalorieTarget? = null,
    val estimate: NeedEstimate? = null,
    val dueInDays: Int = 0,
)

/** Regeln des Ernährungs-Coachs. Jede Aussage kommt mit Begründung, nichts ändert sich von allein. */
object NutritionCoach {
    const val INTERVAL_DAYS = 7
    /** Größter Schritt pro Check-in, damit ein Messfehler das Ziel nicht umwirft. */
    const val MAX_STEP_KCAL = 250
    const val MIN_STEP_KCAL = 50
    private const val STRENGTH_WINDOW_DAYS = 28
    private const val FAT_WINDOW_DAYS = 14
    private const val MIN_FAT_DAYS = 3
    private const val FAT_NOISE_POINTS = 1.0
    /** Abweichung vom Zieltempo (% pro Woche), die als "im Plan" gilt. */
    private const val ON_TRACK_PERCENT = 0.15

    fun review(i: CoachInput): CheckIn {
        val since = i.lastCheckInDay?.coerceAtLeast(i.goalSinceDay) ?: i.goalSinceDay
        val due = (since + INTERVAL_DAYS - i.today).toInt()
        if (due > 0) return CheckIn(CheckInStatus.NOT_DUE, "Nächster Check-in ${inDays(due)}.", dueInDays = due)

        val formula = EnergyNeeds.formulaMaintenance(i.profile, i.activity, i.trainingsPerWeek)
        val need = NeedEstimator.estimate(formula, EnergyNeeds.restingKcal(i.profile), i.body, i.intake, i.goalSinceDay, i.today)
        val est = when (need) {
            is NeedResult.NotEnough -> return needsData(need.missing)
            is NeedResult.Ready -> need.estimate
        }

        val rates = GoalRate.of(i.goal)
        var rate = rates.standard
        val reasons = mutableListOf(
            "Du isst im Schnitt ${kcal(est.meanIntakeKcal)} pro Tag, ${trendText(est)} " +
                "Daraus ergibt sich ein Bedarf von etwa ${kcal(est.kcal)}.",
        )

        val strength = BodyComparisons.strength(
            i.strength,
            before = i.today - 2 * STRENGTH_WINDOW_DAYS + 1..i.today - STRENGTH_WINDOW_DAYS,
            after = i.today - STRENGTH_WINDOW_DAYS + 1..i.today,
        )
        val fat = bodyFatChange(i.body, i.today)
        val strengthPct = strength.medianPercent?.let { num(abs(it)) }
        when (i.goal) {
            PhaseType.CUT -> when (strength.status) {
                ChangeStatus.WORSE -> {
                    rate = rates.gentle
                    reasons += "Deine Kraft ist um $strengthPct % gefallen. Ich nehme Tempo raus (${num(abs(rate))} % pro Woche), um Muskeln zu schützen."
                }
                ChangeStatus.BETTER, ChangeStatus.WITHIN_NOISE -> reasons += "Deine Kraft hält sich im Defizit. Das spricht dafür, dass die Muskeln bleiben."
                ChangeStatus.INSUFFICIENT -> Unit
            }
            PhaseType.BULK -> {
                val stronger = strength.status == ChangeStatus.BETTER
                if (fat != null && fat >= FAT_NOISE_POINTS && !stronger) {
                    rate = rates.gentle
                    reasons += "Dein Körperfett ist um ${num(fat)} Prozentpunkte gestiegen, ohne belegten Kraftzuwachs. Ich verkleinere den Überschuss."
                } else if (stronger) {
                    reasons += "Deine Kraft ist um $strengthPct % gestiegen. Der Überschuss kommt an."
                } else if (strength.status != ChangeStatus.INSUFFICIENT && est.trendPercentPerWeek >= rate - ON_TRACK_PERCENT) {
                    reasons += "Du nimmst wie geplant zu, die Kraft steigt aber nicht. Mehr Kalorien lösen das nicht, schau auf Trainingsreize, Schlaf und Eiweiß."
                }
            }
            PhaseType.MAINTAIN -> if (strength.status == ChangeStatus.WORSE) {
                reasons += "Deine Kraft ist um $strengthPct % gefallen. Schau auf Schlaf, Eiweiß und Trainingspausen."
            }
        }

        val ideal = EnergyNeeds.target(i.profile, est.kcal, i.goal, rate)
        reasons += ideal.limits.map { it.text }
        val step = (ideal.kcal - i.current.kcal).coerceIn(-MAX_STEP_KCAL, MAX_STEP_KCAL)
        if (abs(step) < MIN_STEP_KCAL) {
            return CheckIn(CheckInStatus.KEEP, "Alles passt. Bleib bei ${kcal(i.current.kcal.toDouble())}.", reasons, i.current.copy(maintenanceKcal = ideal.maintenanceKcal), est)
        }
        if (abs(ideal.kcal - i.current.kcal) > MAX_STEP_KCAL) {
            reasons += "Ich ändere höchstens $MAX_STEP_KCAL kcal pro Woche, den Rest prüfe ich beim nächsten Check-in."
        }
        val next = EnergyNeeds.withMacros(i.profile, i.current.kcal + step, ideal.maintenanceKcal, macroGoal(i.goal, ideal), ideal.limits)
        val headline = if (step > 0) "Iss etwas mehr: ${kcal(next.kcal.toDouble())} pro Tag." else "Iss etwas weniger: ${kcal(next.kcal.toDouble())} pro Tag."
        return CheckIn(CheckInStatus.CHANGE, headline, reasons, next, est)
    }

    /** Eine Diät, die aus Sicherheitsgründen ausgesetzt ist, bekommt auch die Makros fürs Halten. */
    private fun macroGoal(goal: PhaseType, t: CalorieTarget): PhaseType =
        if (goal == PhaseType.CUT && t.kcal >= t.maintenanceKcal) PhaseType.MAINTAIN else goal

    private fun needsData(m: MissingData): CheckIn {
        val reasons = buildList {
            if (m.needsWeights) {
                add("Gewogen: ${m.weighDays} Tage über ${m.spanDays} Tage verteilt. Ich brauche mindestens ${NeedEstimator.MIN_WEIGH_DAYS} über ${NeedEstimator.MIN_SPAN_DAYS} Tage.")
            }
            if (m.needsLogging) {
                add("Vollständig protokolliert: ${(m.loggedShare * 100).toInt()} % der Tage. Ich brauche mindestens ${(NeedEstimator.MIN_LOGGED_SHARE * 100).toInt()} %.")
            }
            add("Die erste Woche nach einem Zielwechsel zählt nicht, weil sich dann vor allem Wasser verschiebt.")
        }
        return CheckIn(CheckInStatus.NEEDS_DATA, "Ich brauche noch etwas mehr Daten. Dein Ziel bleibt so lange gleich.", reasons)
    }

    /** Veränderung des Körperfetts: letzte 14 Tage gegen die 14 Tage vier Wochen davor, null bei zu wenigen Messungen. */
    private fun bodyFatChange(body: List<BodyDay>, today: Long): Double? {
        val clean = BodyFatOutliers.without(body, BodyFatOutliers.find(body))
        fun mean(end: Long): Double? = clean.filter { it.day > end - FAT_WINDOW_DAYS && it.day <= end }
            .mapNotNull { it.bodyFatPercent }.takeIf { it.size >= MIN_FAT_DAYS }?.average()
        val now = mean(today) ?: return null
        val before = mean(today - STRENGTH_WINDOW_DAYS) ?: return null
        return now - before
    }

    private fun trendText(e: NeedEstimate): String {
        val kg = abs(e.trendKgPerWeek)
        if (kg < 0.05) return "dein Gewicht bleibt im Trend gleich."
        val dir = if (e.trendKgPerWeek < 0) "sinkt" else "steigt"
        return "dein Gewicht $dir im Trend um ${decimal(kg, 2)} kg (${num(abs(e.trendPercentPerWeek))} %) pro Woche."
    }

    private fun inDays(n: Int) = if (n == 1) "morgen" else "in $n Tagen"
    private fun num(v: Double) = decimal(v, 1)

    // Bewusst ohne String.format/Locale, damit das Paket frei von java.* bleibt (spätere iOS-Variante).
    private fun decimal(v: Double, digits: Int): String {
        var factor = 1L
        repeat(digits) { factor *= 10 }
        val n = (abs(v) * factor).roundToLong()
        return (if (v < 0 && n > 0) "-" else "") + "${n / factor},${(n % factor).toString().padStart(digits, '0')}"
    }

    private fun kcal(v: Double): String {
        val n = (v / 10).roundToLong() * 10
        return (if (n >= 1000) "${n / 1000}.${(n % 1000).toString().padStart(3, '0')}" else "$n") + " kcal"
    }
}
