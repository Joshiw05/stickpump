package de.gymtracker.core.health

import de.gymtracker.core.i18n.tr

/** Zeitraum für die Körperdaten-Ansicht. */
enum class BodyRange(val label: String, val days: Int?) {
    DAYS_30(tr("30 Tage", "30 days"), 30),
    DAYS_90(tr("90 Tage", "90 days"), 90),
    YEAR(tr("1 Jahr", "1 year"), 365),
    ALL(tr("Alles", "All"), null),
}

/** Ein Messpunkt (Zeit in ms, Wert z. B. kg oder %). */
data class TrendPoint(val timeMs: Long, val value: Double)

/** Veränderung im Zeitraum: erster und letzter Wert. */
data class TrendChange(val first: Double, val last: Double) {
    val delta: Double get() = last - first
}

object BodyTrend {
    private const val DAY_MS = 86_400_000L

    /** Punkte im Zeitraum bis [nowMs], aufsteigend nach Zeit sortiert. */
    fun filter(points: List<TrendPoint>, range: BodyRange, nowMs: Long): List<TrendPoint> {
        val from = range.days?.let { nowMs - it * DAY_MS } ?: Long.MIN_VALUE
        return points.filter { it.timeMs in from..nowMs }.sortedBy { it.timeMs }
    }

    /**
     * Gleitender Durchschnitt über die letzten [windowDays] Tage je Punkt (zeitbasiert, nicht nach Anzahl),
     * damit unregelmäßige Messungen richtig gewichtet sind. Eingabe aufsteigend sortiert.
     */
    fun movingAverage(points: List<TrendPoint>, windowDays: Int = 7): List<TrendPoint> {
        require(windowDays > 0)
        val window = windowDays * DAY_MS
        var start = 0
        var sum = 0.0
        val out = ArrayList<TrendPoint>(points.size)
        for (i in points.indices) {
            sum += points[i].value
            while (points[i].timeMs - points[start].timeMs >= window) {
                sum -= points[start].value
                start++
            }
            out += TrendPoint(points[i].timeMs, sum / (i - start + 1))
        }
        return out
    }

    /** Veränderung vom ersten zum letzten Punkt (aufsteigend sortiert), null bei weniger als zwei Punkten. */
    fun change(points: List<TrendPoint>): TrendChange? =
        if (points.size < 2) null else TrendChange(points.first().value, points.last().value)
}
