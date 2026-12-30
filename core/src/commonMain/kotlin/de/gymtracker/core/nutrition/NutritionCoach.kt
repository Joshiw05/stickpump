package de.gymtracker.core.nutrition

import de.gymtracker.core.i18n.AppLocale
import de.gymtracker.core.i18n.groupedThousands
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.health.BodyComparisons
import de.gymtracker.core.health.BodyDay
import de.gymtracker.core.health.BodyFatOutliers
import de.gymtracker.core.health.ChangeStatus
import de.gymtracker.core.health.PhaseType
import de.gymtracker.core.health.StrengthSet
import de.gymtracker.core.time.LocalizedDate
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format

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
        if (due > 0) return CheckIn(CheckInStatus.NOT_DUE, tr("Nächster Check-in ${inDays(due)}.", "Next check-in ${inDays(due)}."), dueInDays = due)

        val formula = EnergyNeeds.formulaMaintenance(i.profile, i.activity, i.trainingsPerWeek)
        val need = NeedEstimator.estimate(formula, EnergyNeeds.restingKcal(i.profile), i.body, i.intake, i.goalSinceDay, i.today)
        val est = when (need) {
            is NeedResult.NotEnough -> return needsData(need.missing)
            is NeedResult.Ready -> need.estimate
        }

        val rates = GoalRate.of(i.goal)
        var rate = rates.standard
        val reasons = mutableListOf(
            tr("Du isst im Schnitt ${kcal(est.meanIntakeKcal)} pro Tag, ${trendText(est)} ", "You eat ${kcal(est.meanIntakeKcal)} per day on average, ${trendText(est)} ") +
                tr("Daraus ergibt sich ein Bedarf von etwa ${kcal(est.kcal)}.", "That gives a need of about ${kcal(est.kcal)}."),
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
                    reasons += tr("Deine Kraft ist um $strengthPct % gefallen. Ich nehme Tempo raus (${num(abs(rate))} % pro Woche), um Muskeln zu schützen.", "Your strength has dropped by $strengthPct %. I am slowing down (${num(abs(rate))} % per week) to protect muscle.")
                }
                ChangeStatus.BETTER, ChangeStatus.WITHIN_NOISE -> reasons += tr("Deine Kraft hält sich im Defizit. Das spricht dafür, dass die Muskeln bleiben.", "Your strength holds in the deficit. That suggests your muscle is staying.")
                ChangeStatus.INSUFFICIENT -> Unit
            }
            PhaseType.BULK -> {
                val stronger = strength.status == ChangeStatus.BETTER
                if (fat != null && fat >= FAT_NOISE_POINTS && !stronger) {
                    rate = rates.gentle
                    reasons += tr("Dein Körperfett ist um ${num(fat)} Prozentpunkte gestiegen, ohne belegten Kraftzuwachs. Ich verkleinere den Überschuss.", "Your body fat has risen by ${num(fat)} percentage points without proven strength gain. I am reducing the surplus.")
                } else if (stronger) {
                    reasons += tr("Deine Kraft ist um $strengthPct % gestiegen. Der Überschuss kommt an.", "Your strength has risen by $strengthPct %. The surplus is working.")
                } else if (strength.status != ChangeStatus.INSUFFICIENT && est.trendPercentPerWeek >= rate - ON_TRACK_PERCENT) {
                    reasons += tr("Du nimmst wie geplant zu, die Kraft steigt aber nicht. Mehr Kalorien lösen das nicht, schau auf Trainingsreize, Schlaf und Eiweiß.", "You are gaining as planned, but your strength is not rising. More calories will not fix that, look at training stimulus, sleep and protein.")
                }
            }
            PhaseType.MAINTAIN -> if (strength.status == ChangeStatus.WORSE) {
                reasons += tr("Deine Kraft ist um $strengthPct % gefallen. Schau auf Schlaf, Eiweiß und Trainingspausen.", "Your strength has dropped by $strengthPct %. Look at sleep, protein and training breaks.")
            }
        }

        val ideal = EnergyNeeds.target(i.profile, est.kcal, i.goal, rate)
        reasons += ideal.limits.map { it.text }
        val step = (ideal.kcal - i.current.kcal).coerceIn(-MAX_STEP_KCAL, MAX_STEP_KCAL)
        if (abs(step) < MIN_STEP_KCAL) {
            return CheckIn(CheckInStatus.KEEP, tr("Alles passt. Bleib bei ${kcal(i.current.kcal.toDouble())}.", "Everything fits. Stay at ${kcal(i.current.kcal.toDouble())}."), reasons, i.current.copy(maintenanceKcal = ideal.maintenanceKcal), est)
        }
        if (abs(ideal.kcal - i.current.kcal) > MAX_STEP_KCAL) {
            reasons += tr("Ich ändere höchstens $MAX_STEP_KCAL kcal pro Woche, den Rest prüfe ich beim nächsten Check-in.", "I change at most $MAX_STEP_KCAL kcal per week and check the rest at the next check-in.")
        }
        val next = EnergyNeeds.withMacros(i.profile, i.current.kcal + step, ideal.maintenanceKcal, macroGoal(i.goal, ideal), ideal.limits)
        val headline = if (step > 0) tr("Iss etwas mehr: ${kcal(next.kcal.toDouble())} pro Tag.", "Eat a bit more: ${kcal(next.kcal.toDouble())} per day.") else tr("Iss etwas weniger: ${kcal(next.kcal.toDouble())} pro Tag.", "Eat a bit less: ${kcal(next.kcal.toDouble())} per day.")
        return CheckIn(CheckInStatus.CHANGE, headline, reasons, next, est)
    }

    /** Eine Diät, die aus Sicherheitsgründen ausgesetzt ist, bekommt auch die Makros fürs Halten. */
    private fun macroGoal(goal: PhaseType, t: CalorieTarget): PhaseType =
        if (goal == PhaseType.CUT && t.kcal >= t.maintenanceKcal) PhaseType.MAINTAIN else goal

    private fun needsData(m: MissingData): CheckIn {
        val reasons = buildList {
            if (m.settleDaysLeft > 0) {
                add(tr("Nach Start oder Zielwechsel zählen die ersten ${NeedEstimator.SETTLE_DAYS} Tage nicht, weil sich dann vor allem Wasser verschiebt. Den Stand siehst du ${inDays(m.settleDaysLeft)}.", "After starting or changing your goal the first ${NeedEstimator.SETTLE_DAYS} days do not count because mostly water shifts then. You will see your progress ${inDays(m.settleDaysLeft)}."))
                return@buildList
            }
            if (m.needsWeights) {
                if (m.ignoredWeighDays > 0) {
                    val from = LocalDate.fromEpochDays(m.countsFromDay).format(LocalizedDate.dayMonthShort)
                    add(tr("Wägungen zählen erst ab dem $from, eine Woche nach dem Start deines Ziels. Die ${m.ignoredWeighDays} davor gehören zu deinem früheren Essen und würden den Bedarf verfälschen.", "Weigh-ins only count from $from, one week after your goal started. The ${m.ignoredWeighDays} before that belong to how you ate earlier and would distort your need."))
                }
                add(tr("Bisher zählen ${m.weighDays} von ${NeedEstimator.MIN_WEIGH_DAYS} nötigen Wiegetagen, verteilt über mindestens ${NeedEstimator.MIN_SPAN_DAYS} Tage. Auswerten kann ich frühestens ${inDays(m.weightsReadyInDays)}.", "So far ${m.weighDays} of ${NeedEstimator.MIN_WEIGH_DAYS} required weigh-in days count, spread over at least ${NeedEstimator.MIN_SPAN_DAYS} days. I can evaluate ${inDays(m.weightsReadyInDays)} at the earliest."))
            }
            if (m.needsLogging) {
                add(tr("Vollständig protokolliert: ${(m.loggedShare * 100).toInt()} % der Tage. Ich brauche mindestens ${(NeedEstimator.MIN_LOGGED_SHARE * 100).toInt()} %.", "Fully logged: ${(m.loggedShare * 100).toInt()} % of days. I need at least ${(NeedEstimator.MIN_LOGGED_SHARE * 100).toInt()} %."))
            }
        }
        return CheckIn(CheckInStatus.NEEDS_DATA, tr("Ich brauche noch etwas mehr Daten. Dein Ziel bleibt so lange gleich.", "I need a bit more data. Your target stays the same until then."), reasons)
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
        if (kg < 0.05) return tr("dein Gewicht bleibt im Trend gleich.", "your weight stays the same on trend.")
        val falling = e.trendKgPerWeek < 0
        val dir = if (falling) tr("sinkt", "falls") else tr("steigt", "rises")
        return tr("dein Gewicht $dir im Trend um ${decimal(kg, 2)} kg (${num(abs(e.trendPercentPerWeek))} %) pro Woche.", "your weight $dir on trend by ${decimal(kg, 2)} kg (${num(abs(e.trendPercentPerWeek))} %) per week.")
    }

    private fun inDays(n: Int) = if (n == 0) tr("heute", "today") else if (n == 1) tr("morgen", "tomorrow") else tr("in $n Tagen", "in $n days")
    private fun num(v: Double) = decimal(v, 1)

    // Bewusst ohne String.format/Locale, damit das Paket frei von java.* bleibt (spätere iOS-Variante).
    private fun decimal(v: Double, digits: Int): String {
        var factor = 1L
        repeat(digits) { factor *= 10 }
        val n = (abs(v) * factor).roundToLong()
        return (if (v < 0 && n > 0) "-" else "") + "${n / factor}${if (AppLocale.isEnglish) "." else ","}${(n % factor).toString().padStart(digits, '0')}"
    }

    private fun kcal(v: Double): String {
        val n = (v / 10).roundToLong() * 10
        return n.toInt().groupedThousands() + " kcal"
    }
}
