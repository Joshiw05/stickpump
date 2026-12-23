package de.gymtracker.core.health

import de.gymtracker.core.i18n.tr
import kotlin.math.abs
import kotlinx.datetime.LocalDate

/**
 * Körperanalyse: Phasen (Diät, Aufbau, Halten) aus dem Gewichtsverlauf erkennen und Körperfett,
 * Fett- und fettfreie Masse sowie Kraft bei gleichem Gewicht zwischen Phasen vergleichen.
 *
 * Alle Tage sind Epoch-Tage (`LocalDate.toEpochDays()`), die Zeitzone legt der Aufrufer fest.
 * Quellen der Schwellen: siehe `docs/DATA_SOURCES.md` (Körperanalyse).
 */
enum class PhaseType(val label: String) {
    CUT(tr("Diät", "Cut")),
    BULK(tr("Aufbau", "Bulk")),
    MAINTAIN(tr("Halten", "Hold")),
}

/** Tagesmittel aus allen Messungen eines Tages. */
data class BodyDay(val day: Long, val weightKg: Double?, val bodyFatPercent: Double?)

/** Eine Rohmessung (Zeit in ms) für [BodyDays.daily]. */
data class BodySample(val timeMs: Long, val weightKg: Double?, val bodyFatPercent: Double?)

/** Phase als halboffenes Tagesintervall [startDay, endDay). Aufeinanderfolgende Phasen grenzen lückenlos aneinander. */
data class PhaseSpan(val startDay: Long, val endDay: Long, val type: PhaseType) {
    init { require(endDay > startDay) { tr("Phase braucht mindestens einen Tag", "A phase needs at least one day") } }
    val days: Long get() = endDay - startDay
    operator fun contains(day: Long): Boolean = day >= startDay && day < endDay
}

/** Ein Körperfettwert, der wegen starker Abweichung von seiner Umgebung nicht gewertet wird. */
data class BodyFatOutlier(val day: Long, val value: Double, val reference: Double)

/** Kennzahlen einer Phase. Gewicht am Anfang und Ende aus dem 7-Tage-Schnitt, Tempo aus der Regression der Tageswerte. */
data class PhaseStats(
    val span: PhaseSpan,
    val startWeightKg: Double,
    val endWeightKg: Double,
    val ratePercentPerWeek: Double,
    val meanBodyFat: Double?,
    val bodyFatCount: Int,
)

object BodyDays {
    private const val DAY_MS = 86_400_000L

    /** Tagesmittel je Kalendertag. [dayOf] bildet die Messzeit auf den Epoch-Tag ab (Zeitzone des Geräts). */
    fun daily(samples: List<BodySample>, dayOf: (Long) -> Long = { it.floorDiv(DAY_MS) }): List<BodyDay> =
        samples.groupBy { dayOf(it.timeMs) }.map { (day, list) ->
            BodyDay(
                day = day,
                weightKg = list.mapNotNull { it.weightKg }.takeIf { it.isNotEmpty() }?.average(),
                bodyFatPercent = list.mapNotNull { it.bodyFatPercent }.takeIf { it.isNotEmpty() }?.average(),
            )
        }.sortedBy { it.day }
}

/** Parameter der Phasenerkennung. Defaults an echten Waagendaten abgestimmt, im Zweifel korrigiert der Nutzer von Hand. */
data class PhaseParams(
    /** Abweichung des 7-Tage-Schnitts von der Verbindungslinie, ab der ein Abschnitt geteilt wird (kg). */
    val splitToleranceKg: Double = 1.0,
    /** Kein Abschnitt kürzer als das beim Teilen. */
    val minSegmentDays: Int = 21,
    /** Darunter (Betrag, % Körpergewicht pro Woche) gilt ein Abschnitt als Halten. */
    val flatRatePercent: Double = 0.15,
    /** Abschnitte mit weniger Gewichtsänderung gelten als Halten (kg). */
    val minSwingKg: Double = 2.0,
    /** Abschnitte mit weniger Änderung als [minSwingKg] und kürzer als das werden dem Nachbarn zugeschlagen. */
    val absorbBelowDays: Int = 42,
)

object PhaseDetector {

    /**
     * Erkennt Phasen aus den Tageswerten (nur Tage mit Gewicht zählen).
     * 1. 7-Tage-Schnitt. 2. Rekursiv an der größten Abweichung von der Sehne teilen (Douglas-Peucker),
     * mindestens [PhaseParams.minSegmentDays] je Teil. 3. Kurze Abschnitte mit kleiner Änderung dem Nachbarn
     * zuschlagen (gleiche Richtung bevorzugt). 4. Einordnen und gleiche Nachbarn zusammenfassen.
     * Weniger als zwei Gewichtstage: keine Phase.
     */
    fun detect(days: List<BodyDay>, params: PhaseParams = PhaseParams()): List<PhaseSpan> {
        val w = days.filter { it.weightKg != null }.sortedBy { it.day }
        if (w.size < 2) return emptyList()
        val t = w.map { it.day }
        val raw = w.map { it.weightKg!! }
        val smooth = smoothed(t, raw)

        val cuts = mutableSetOf(0, w.lastIndex)
        split(0, w.lastIndex, t, smooth, params, cuts)
        val segs = cuts.sorted().zipWithNext().map { (a, b) -> intArrayOf(a, b) }.toMutableList()

        fun delta(s: IntArray) = smooth[s[1]] - smooth[s[0]]
        fun length(s: IntArray) = t[s[1]] - t[s[0]]
        while (segs.size > 1) {
            val weak = segs.indices.filter { abs(delta(segs[it])) < params.minSwingKg && length(segs[it]) < params.absorbBelowDays }
            if (weak.isEmpty()) break
            val i = weak.minBy { length(segs[it]) }
            var j = if (i > 0) i - 1 else i + 1
            if (i > 0 && i < segs.lastIndex) {
                val d = delta(segs[i])
                if (delta(segs[i + 1]) * d > 0 && delta(segs[i - 1]) * d <= 0) j = i + 1
            }
            val lo = minOf(i, j)
            segs[lo] = intArrayOf(segs[lo][0], segs[lo + 1][1])
            segs.removeAt(lo + 1)
        }

        val typed = segs.map { s -> s to classify(t, raw, smooth, s[0], s[1], params) }
        val merged = mutableListOf<Pair<IntArray, PhaseType>>()
        for ((s, type) in typed) {
            val last = merged.lastOrNull()
            if (last != null && last.second == type) merged[merged.lastIndex] = intArrayOf(last.first[0], s[1]) to type
            else merged += s to type
        }
        return merged.mapIndexed { idx, (s, type) ->
            val start = t[s[0]]
            val end = if (idx == merged.lastIndex) t[s[1]] + 1 else t[s[1]]
            PhaseSpan(start, end, type)
        }
    }

    /** Zeitbasierter 7-Tage-Schnitt (wie [BodyTrend.movingAverage], auf Tagesbasis). */
    fun smoothed(t: List<Long>, v: List<Double>, windowDays: Int = 7): List<Double> {
        var start = 0
        var sum = 0.0
        return v.indices.map { i ->
            sum += v[i]
            while (t[i] - t[start] >= windowDays) { sum -= v[start]; start++ }
            sum / (i - start + 1)
        }
    }

    private fun split(a: Int, b: Int, t: List<Long>, s: List<Double>, p: PhaseParams, out: MutableSet<Int>) {
        var best = -1.0
        var bi = -1
        for (i in a + 1 until b) {
            if (t[i] - t[a] < p.minSegmentDays || t[b] - t[i] < p.minSegmentDays) continue
            val chord = s[a] + (s[b] - s[a]) * (t[i] - t[a]).toDouble() / (t[b] - t[a]).toDouble()
            val dev = abs(s[i] - chord)
            if (dev > best) { best = dev; bi = i }
        }
        if (bi >= 0 && best > p.splitToleranceKg) {
            out += bi
            split(a, bi, t, s, p, out)
            split(bi, b, t, s, p, out)
        }
    }

    private fun classify(t: List<Long>, raw: List<Double>, smooth: List<Double>, a: Int, b: Int, p: PhaseParams): PhaseType {
        val rate = ratePercentPerWeek(t.subList(a, b + 1), raw.subList(a, b + 1))
        val delta = smooth[b] - smooth[a]
        return when {
            abs(rate) < p.flatRatePercent || abs(delta) < p.minSwingKg -> PhaseType.MAINTAIN
            rate > 0 -> PhaseType.BULK
            else -> PhaseType.CUT
        }
    }

    /** Steigung der Regressionsgeraden in % des mittleren Gewichts pro Woche. 0 bei weniger als zwei Tagen. */
    fun ratePercentPerWeek(t: List<Long>, v: List<Double>): Double {
        if (t.size < 2) return 0.0
        val mx = t.average()
        val my = v.average()
        var num = 0.0
        var den = 0.0
        for (i in t.indices) { num += (t[i] - mx) * (v[i] - my); den += (t[i] - mx) * (t[i] - mx) }
        if (den == 0.0 || my == 0.0) return 0.0
        return num / den * 7.0 / my * 100.0
    }
}

object BodyFatOutliers {
    /** Abweichung vom Median der Umgebung, ab der ein Wert nicht gewertet wird (%-Punkte). */
    const val THRESHOLD = 2.0
    const val WINDOW_DAYS = 7
    private const val MIN_NEIGHBOURS = 3

    /**
     * Ein Körperfett-Tageswert ist ein Ausreißer, wenn er um mindestens [THRESHOLD] %-Punkte vom Median der Werte
     * in ±[WINDOW_DAYS] Tagen (ohne ihn selbst, mindestens drei) abweicht. Typisch: Waagenwechsel, anderer Messmodus,
     * Messung direkt nach dem Training.
     */
    fun find(days: List<BodyDay>): List<BodyFatOutlier> {
        val f = days.filter { it.bodyFatPercent != null }.sortedBy { it.day }
        return f.mapNotNull { d ->
            val near = f.filter { it !== d && abs(it.day - d.day) <= WINDOW_DAYS }.map { it.bodyFatPercent!! }
            if (near.size < MIN_NEIGHBOURS) return@mapNotNull null
            val ref = median(near)
            if (abs(d.bodyFatPercent!! - ref) >= THRESHOLD) BodyFatOutlier(d.day, d.bodyFatPercent, ref) else null
        }
    }

    /** Tage ohne die Ausreißer-Körperfettwerte (Gewicht bleibt erhalten). */
    fun without(days: List<BodyDay>, outliers: List<BodyFatOutlier>): List<BodyDay> {
        val skip = outliers.map { it.day }.toSet()
        return days.map { if (it.day in skip) it.copy(bodyFatPercent = null) else it }
    }
}

internal fun median(values: List<Double>): Double {
    require(values.isNotEmpty())
    val s = values.sorted()
    val m = s.size / 2
    return if (s.size % 2 == 1) s[m] else (s[m - 1] + s[m]) / 2.0
}

object PhaseStatistics {
    fun of(span: PhaseSpan, days: List<BodyDay>): PhaseStats? {
        val inSpan = days.filter { it.day in span }.sortedBy { it.day }
        val w = inSpan.filter { it.weightKg != null }
        if (w.isEmpty()) return null
        val t = w.map { it.day }
        val v = w.map { it.weightKg!! }
        val s = PhaseDetector.smoothed(t, v)
        val bf = inSpan.mapNotNull { it.bodyFatPercent }
        return PhaseStats(
            span = span,
            startWeightKg = s.first(),
            endWeightKg = s.last(),
            ratePercentPerWeek = PhaseDetector.ratePercentPerWeek(t, v),
            meanBodyFat = bf.takeIf { it.isNotEmpty() }?.average(),
            bodyFatCount = bf.size,
        )
    }
}

/** Die Tage einer Phase, an denen das Tagesgewicht im Band lag, und ihre Mittelwerte. */
data class BandStats(
    val span: PhaseSpan,
    val firstDay: Long,
    val lastDay: Long,
    val weightMeanKg: Double,
    val weightDays: Int,
    val bodyFatMean: Double?,
    val bodyFatCount: Int,
) {
    val fatMassKg: Double? get() = bodyFatMean?.let { weightMeanKg * it / 100.0 }
    val leanMassKg: Double? get() = fatMassKg?.let { weightMeanKg - it }
}

object WeightBand {
    const val DEFAULT_TOLERANCE_KG = 0.75

    /** Band-Tage der Phase: Tagesgewicht in [centerKg] ± [toleranceKg]. Null, wenn die Phase das Band nie erreicht. */
    fun stats(span: PhaseSpan, days: List<BodyDay>, centerKg: Double, toleranceKg: Double = DEFAULT_TOLERANCE_KG): BandStats? {
        val hit = days.filter { it.day in span && it.weightKg != null && abs(it.weightKg - centerKg) <= toleranceKg }
        if (hit.isEmpty()) return null
        val bf = hit.mapNotNull { it.bodyFatPercent }
        return BandStats(
            span = span,
            firstDay = hit.minOf { it.day },
            lastDay = hit.maxOf { it.day },
            weightMeanKg = hit.map { it.weightKg!! }.average(),
            weightDays = hit.size,
            bodyFatMean = bf.takeIf { it.isNotEmpty() }?.average(),
            bodyFatCount = bf.size,
        )
    }
}

/** Bewertung einer Veränderung. Die App färbt danach: grün, rot, grau, ohne Farbe. */
enum class ChangeStatus { BETTER, WORSE, WITHIN_NOISE, INSUFFICIENT }

data class MetricChange(val before: Double?, val after: Double?, val status: ChangeStatus) {
    val delta: Double? get() = if (before != null && after != null) after - before else null
}

/** Ein abgeschlossener Arbeitssatz für den Kraftvergleich. */
data class StrengthSet(val exerciseId: Long, val name: String, val day: Long, val weightKg: Double, val reps: Int, val rir: Int?)

data class ExerciseStrengthChange(
    val exerciseId: Long,
    val name: String,
    val beforeKg: Double,
    val afterKg: Double,
    val changePercent: Double,
    val status: ChangeStatus,
)

data class StrengthComparison(val exercises: List<ExerciseStrengthChange>, val medianPercent: Double?, val status: ChangeStatus)

data class BodyComparison(
    val before: BandStats,
    val after: BandStats,
    val bodyFat: MetricChange,
    val fatMass: MetricChange,
    val leanMass: MetricChange,
    val strength: StrengthComparison,
    val verdict: String,
)

object BodyComparisons {
    /** Messrauschen Körperfett (%-Punkte), angelehnt an den Wochen-Messfehler einer Impedanzwaage (~1,2). */
    const val BODY_FAT_NOISE = 1.0
    /** Mindestzahl Körperfettmessungen je Seite, sonst kein Urteil. */
    const val MIN_BODY_FAT_COUNT = 3
    /** Kraftänderungen darunter gelten als Rauschen (Annahme, keine Studie). */
    const val STRENGTH_NOISE_PERCENT = 2.5
    /** Mindestzahl Trainings je Übung und Seite. */
    const val MIN_SESSIONS = 2

    /**
     * Vergleicht [before] (frühere Phase) mit [after]. Kraft aus den Sätzen im Zeitraum der Band-Tage jeder Seite
     * (erster bis letzter Band-Tag).
     */
    fun compare(before: BandStats, after: BandStats, sets: List<StrengthSet>): BodyComparison {
        val enough = before.bodyFatCount >= MIN_BODY_FAT_COUNT && after.bodyFatCount >= MIN_BODY_FAT_COUNT
        val bf = change(before.bodyFatMean, after.bodyFatMean, enough, BODY_FAT_NOISE, lowerIsBetter = true)
        val massNoise = (before.weightMeanKg + after.weightMeanKg) / 2.0 * BODY_FAT_NOISE / 100.0
        val fm = change(before.fatMassKg, after.fatMassKg, enough, massNoise, lowerIsBetter = true)
        val lm = change(before.leanMassKg, after.leanMassKg, enough, massNoise, lowerIsBetter = false)
        val strength = strength(sets, before.firstDay..before.lastDay, after.firstDay..after.lastDay)
        return BodyComparison(before, after, bf, fm, lm, strength, verdict(bf, strength))
    }

    private fun change(a: Double?, b: Double?, enough: Boolean, noise: Double, lowerIsBetter: Boolean): MetricChange {
        if (a == null || b == null || !enough) return MetricChange(a, b, ChangeStatus.INSUFFICIENT)
        val d = b - a
        val status = when {
            abs(d) < noise -> ChangeStatus.WITHIN_NOISE
            (d < 0) == lowerIsBetter -> ChangeStatus.BETTER
            else -> ChangeStatus.WORSE
        }
        return MetricChange(a, b, status)
    }

    /** Bester geschätzter 1RM je Übung in beiden Zeiträumen, nur Übungen mit [MIN_SESSIONS] Trainingstagen auf beiden Seiten. */
    fun strength(sets: List<StrengthSet>, before: LongRange, after: LongRange): StrengthComparison {
        fun best(range: LongRange): Map<Long, Pair<String, Double>> =
            sets.filter { it.day in range }
                .mapNotNull { s -> de.gymtracker.core.stats.OneRepMax.estimate(s.weightKg, s.reps, s.rir)?.let { s to it } }
                .groupBy { it.first.exerciseId }
                .filterValues { list -> list.map { it.first.day }.distinct().size >= MIN_SESSIONS }
                .mapValues { (_, list) -> list.first().first.name to list.maxOf { it.second } }
        val a = best(before)
        val b = best(after)
        val rows = a.keys.intersect(b.keys).map { id ->
            val (name, x) = a.getValue(id)
            val y = b.getValue(id).second
            val pct = (y - x) / x * 100.0
            ExerciseStrengthChange(id, name, x, y, pct, pctStatus(pct))
        }.sortedBy { it.name }
        if (rows.isEmpty()) return StrengthComparison(emptyList(), null, ChangeStatus.INSUFFICIENT)
        val med = median(rows.map { it.changePercent })
        return StrengthComparison(rows, med, pctStatus(med))
    }

    private fun pctStatus(pct: Double) = when {
        abs(pct) < STRENGTH_NOISE_PERCENT -> ChangeStatus.WITHIN_NOISE
        pct > 0 -> ChangeStatus.BETTER
        else -> ChangeStatus.WORSE
    }

    /** Ein ehrlicher Satz: gelobt wird nur, was über dem Rauschen liegt. */
    fun verdict(bodyFat: MetricChange, strength: StrengthComparison): String {
        val parts = mutableListOf<String>()
        parts += when (bodyFat.status) {
            ChangeStatus.BETTER -> tr("Körperfett niedriger", "Body fat lower")
            ChangeStatus.WORSE -> tr("Körperfett höher", "Body fat higher")
            ChangeStatus.WITHIN_NOISE -> tr("Körperfett ohne sicheren Unterschied", "Body fat without a reliable difference")
            ChangeStatus.INSUFFICIENT -> tr("Körperfett: zu wenige Messungen", "Body fat: too few measurements")
        }
        parts += when (strength.status) {
            ChangeStatus.BETTER -> tr("Kraft höher", "Strength higher")
            ChangeStatus.WORSE -> tr("Kraft niedriger", "Strength lower")
            ChangeStatus.WITHIN_NOISE -> tr("Kraft etwa gleich", "Strength about the same")
            ChangeStatus.INSUFFICIENT -> tr("Kraft: keine vergleichbaren Trainingsdaten", "Strength: no comparable training data")
        }
        val statuses = listOf(bodyFat.status, strength.status)
        val conclusion = when {
            statuses.all { it == ChangeStatus.INSUFFICIENT } -> tr("Kein Urteil möglich.", "No verdict possible.")
            ChangeStatus.BETTER in statuses && ChangeStatus.WORSE in statuses -> tr("Gemischt: teils besser, teils schlechter.", "Mixed: partly better, partly worse.")
            ChangeStatus.WORSE in statuses -> tr("Bei gleichem Gewicht schlechter als damals.", "At the same weight worse than back then.")
            ChangeStatus.BETTER in statuses -> tr("Bei gleichem Gewicht belegbar besser als damals.", "At the same weight demonstrably better than back then.")
            else -> tr("Bei gleichem Gewicht nicht belegbar besser als damals.", "At the same weight not demonstrably better than back then.")
        }
        return parts.joinToString(", ") + ". " + conclusion
    }
}

/** Reine Bearbeitungsschritte für von Hand korrigierte Phasen. Die Liste bleibt lückenlos und aufsteigend. */
object PhaseEdits {
    fun setType(phases: List<PhaseSpan>, index: Int, type: PhaseType): List<PhaseSpan> =
        phases.toMutableList().also { it[index] = it[index].copy(type = type) }

    /** Verschiebt die Grenze zwischen [index] und [index]+1. Beide Phasen behalten mindestens einen Tag. */
    fun moveEnd(phases: List<PhaseSpan>, index: Int, newEndDay: Long): List<PhaseSpan> {
        require(index in 0 until phases.lastIndex) { tr("Die letzte Phase hat keine verschiebbare Grenze", "The last phase has no movable limit") }
        val a = phases[index]
        val b = phases[index + 1]
        val end = newEndDay.coerceIn(a.startDay + 1, b.endDay - 1)
        return phases.toMutableList().also {
            it[index] = a.copy(endDay = end)
            it[index + 1] = b.copy(startDay = end)
        }
    }

    /** Fasst [index] und die folgende Phase zusammen, der Typ der ersten bleibt. */
    fun mergeWithNext(phases: List<PhaseSpan>, index: Int): List<PhaseSpan> {
        require(index in 0 until phases.lastIndex)
        return phases.toMutableList().also {
            it[index] = it[index].copy(endDay = it[index + 1].endDay)
            it.removeAt(index + 1)
        }
    }

    /** Teilt [index] am Tag [atDay]; der zweite Teil bekommt [secondType]. */
    fun split(phases: List<PhaseSpan>, index: Int, atDay: Long, secondType: PhaseType): List<PhaseSpan> {
        val p = phases[index]
        require(atDay > p.startDay && atDay < p.endDay) { tr("Teilungstag muss innerhalb der Phase liegen", "The split day must be within the phase") }
        return phases.toMutableList().also {
            it[index] = p.copy(endDay = atDay)
            it.add(index + 1, PhaseSpan(atDay, p.endDay, secondType))
        }
    }

    /**
     * Passt gespeicherte Phasen an neue Daten an: die letzte Phase reicht bis [lastDataDay] (inklusive),
     * Phasen ganz außerhalb der Daten entfallen.
     */
    fun extendTo(phases: List<PhaseSpan>, firstDataDay: Long, lastDataDay: Long): List<PhaseSpan> {
        val kept = phases.filter { it.endDay > firstDataDay && it.startDay <= lastDataDay }.toMutableList()
        if (kept.isEmpty()) return kept
        val last = kept.last()
        if (last.endDay != lastDataDay + 1) kept[kept.lastIndex] = last.copy(endDay = maxOf(last.startDay + 1, lastDataDay + 1))
        return kept
    }

    /** Kompakte Textform zum Speichern: `start:end:TYP;...`. */
    fun encode(phases: List<PhaseSpan>): String = phases.joinToString(";") { "${it.startDay}:${it.endDay}:${it.type.name}" }

    /** Gegenstück zu [encode]. Ungültige oder nicht lückenlose Daten ergeben null (dann gilt die automatische Erkennung). */
    fun decode(text: String?): List<PhaseSpan>? {
        if (text.isNullOrBlank()) return null
        val list = text.split(";").map { part ->
            val f = part.split(":")
            if (f.size != 3) return null
            val s = f[0].toLongOrNull() ?: return null
            val e = f[1].toLongOrNull() ?: return null
            val t = PhaseType.entries.firstOrNull { it.name == f[2] } ?: return null
            if (e <= s) return null
            PhaseSpan(s, e, t)
        }
        if (list.zipWithNext().any { (a, b) -> a.endDay != b.startDay }) return null
        return list
    }
}
