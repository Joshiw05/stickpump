package de.gymtracker.core.nutrition

import de.gymtracker.core.health.BodyDay
import de.gymtracker.core.health.median
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Geschätzter Tagesbedarf aus eigenen Daten, gewichtet mit der Formel. */
data class NeedEstimate(
    val kcal: Double,
    /** Anteil der eigenen Daten am Ergebnis (0..1), der Rest ist die Formel. */
    val dataShare: Double,
    val meanIntakeKcal: Double,
    val trendKgPerWeek: Double,
    val trendPercentPerWeek: Double,
    val weighDays: Int,
)

/** Was für eine Schätzung noch fehlt. [weighDays], [spanDays] und [loggedShare] zeigen den aktuellen Stand. */
data class MissingData(
    val weighDays: Int,
    val spanDays: Int,
    val loggedShare: Double,
    /** Tage, bis nach Start oder Zielwechsel der erste Tag ausgewertet ist; 0 = Karenz vorbei. */
    val settleDaysLeft: Int = 0,
    /** Erster Tag, der zählt. */
    val countsFromDay: Long = 0,
    /** Wiegetage der letzten vier Wochen vor [countsFromDay]: im Diagramm zu sehen, aber nicht auswertbar. */
    val ignoredWeighDays: Int = 0,
    /** Frühestens in so vielen Tagen reichen die Wägungen, wenn ab jetzt täglich gewogen wird. */
    val weightsReadyInDays: Int = 0,
) {
    val needsWeights: Boolean get() = weighDays < NeedEstimator.MIN_WEIGH_DAYS || spanDays < NeedEstimator.MIN_SPAN_DAYS
    val needsLogging: Boolean get() = loggedShare < NeedEstimator.MIN_LOGGED_SHARE
}

sealed interface NeedResult {
    data class Ready(val estimate: NeedEstimate) : NeedResult
    data class NotEnough(val missing: MissingData) : NeedResult
}

/**
 * Bedarf = gegessene Kalorien minus gespeicherte Energie (Gewichtstrend mal [EnergyNeeds.KCAL_PER_KG]).
 *
 * Der Trend ist die Ausgleichsgerade über bis zu [WINDOW_DAYS] Tage. Je unsicherer er ist (wenige oder schwankende
 * Messungen), desto stärker zählt die Formel: Beide Werte werden mit dem Kehrwert ihrer Varianz gewichtet.
 * Es gibt keinen gespeicherten Zwischenstand, jede Auswertung rechnet aus den Rohdaten neu.
 */
object NeedEstimator {
    const val WINDOW_DAYS = 28
    /** Nach einem Zielwechsel schwankt vor allem Wasser und Glykogen, diese Tage zählen nicht. */
    const val SETTLE_DAYS = 7
    const val MIN_WEIGH_DAYS = 6
    const val MIN_SPAN_DAYS = 14
    const val MIN_LOGGED_SHARE = 0.7

    private const val FORMULA_SD = 300.0
    private const val LOGGING_SD = 100.0
    private const val MIN_WEIGHT_NOISE_KG = 0.5
    private const val WEIGHT_OUTLIER_SHARE = 0.05
    private const val INCOMPLETE_DAY_SHARE = 0.5
    private const val MIN_PAL = 1.1
    private const val MAX_PAL = 2.6

    /**
     * @param intake gegessene Kalorien je Epoch-Tag. Der heutige Tag und Tage unter der Hälfte des Ruheumsatzes gelten als unvollständig.
     * @param goalSinceDay Tag, an dem das aktuelle Ziel begann.
     */
    fun estimate(
        formulaKcal: Double,
        restingKcal: Double,
        weights: List<BodyDay>,
        intake: Map<Long, Double>,
        goalSinceDay: Long,
        today: Long,
    ): NeedResult {
        val from = max(today - WINDOW_DAYS + 1, goalSinceDay + SETTLE_DAYS)
        val raw = weights.filter { it.day in from..today && it.weightKg != null }.sortedBy { it.day }
        val mid = if (raw.isEmpty()) 0.0 else median(raw.map { it.weightKg!! })
        val points = raw.filter { abs(it.weightKg!! - mid) <= mid * WEIGHT_OUTLIER_SHARE }

        val span = if (points.isEmpty()) 0 else (points.last().day - points.first().day).toInt()
        // Alle Tage bis gestern, auch die ohne Wägung davor oder danach.
        val days = from until today
        val logged = days.mapNotNull { d -> intake[d]?.takeIf { it >= restingKcal * INCOMPLETE_DAY_SHARE } }
        val dayCount = days.count()
        val missing = MissingData(points.size, span, if (dayCount == 0) 0.0 else logged.size.toDouble() / dayCount,
            (goalSinceDay + SETTLE_DAYS + 1 - today).toInt().coerceAtLeast(0),
            countsFromDay = from,
            ignoredWeighDays = weights.count { it.weightKg != null && it.day > today - WINDOW_DAYS && it.day < from },
            weightsReadyInDays = max(
                (points.firstOrNull()?.day ?: today) + MIN_SPAN_DAYS - today,
                // Heute zählt noch mit, wenn heute noch nicht gewogen wurde.
                MIN_WEIGH_DAYS - points.size - (if (points.lastOrNull()?.day == today) 0L else 1L),
            ).toInt().coerceAtLeast(0))
        if (missing.needsWeights || missing.needsLogging) return NeedResult.NotEnough(missing)

        val meanDay = points.map { it.day.toDouble() }.average()
        val meanWeight = points.map { it.weightKg!! }.average()
        val sxx = points.sumOf { (it.day - meanDay).let { d -> d * d } }
        val slope = points.sumOf { (it.day - meanDay) * (it.weightKg!! - meanWeight) } / sxx
        val residual = points.sumOf { (it.weightKg!! - meanWeight - slope * (it.day - meanDay)).let { r -> r * r } }
        val noise = max(MIN_WEIGHT_NOISE_KG, sqrt(residual / (points.size - 2)))
        val slopeSd = noise / sqrt(sxx)

        val measured = logged.average() - slope * EnergyNeeds.KCAL_PER_KG
        val measuredVar = (slopeSd * EnergyNeeds.KCAL_PER_KG).let { it * it } + LOGGING_SD * LOGGING_SD
        val share = FORMULA_SD * FORMULA_SD / (FORMULA_SD * FORMULA_SD + measuredVar)
        val kcal = (measured * share + formulaKcal * (1 - share)).coerceIn(restingKcal * MIN_PAL, restingKcal * MAX_PAL)
        return NeedResult.Ready(
            NeedEstimate(kcal, share, logged.average(), slope * 7, slope * 7 / meanWeight * 100, points.size),
        )
    }
}
