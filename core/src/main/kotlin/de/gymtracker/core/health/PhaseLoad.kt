package de.gymtracker.core.health

/** Ein beendetes Training für den Phasenvergleich: Epoch-Tag, bewegtes Gewicht (Arbeitssätze, ohne Aufwärmen) und Satzzahl. */
data class SessionLoad(val day: Long, val tonnageKg: Double, val workingSets: Int)

/** Bewegtes Gewicht (Tonnage) einer Phase, bezogen auf ihre Länge, damit Phasen unterschiedlicher Dauer vergleichbar sind. */
data class PhaseLoad(
    val span: PhaseSpan,
    val sessions: Int,
    val totalKg: Double,
    val workingSets: Int,
) {
    val weeks: Double get() = span.days / 7.0
    val kgPerWeek: Double get() = totalKg / weeks
    val sessionsPerWeek: Double get() = sessions / weeks
    val setsPerWeek: Double get() = workingSets / weeks
    val kgPerSession: Double? get() = if (sessions == 0) null else totalKg / sessions
}

object PhaseLoads {
    /** Phasen unter einer Woche liefern kein belastbares Wochenmittel. */
    const val MIN_DAYS = 7

    fun of(span: PhaseSpan, sessions: List<SessionLoad>): PhaseLoad {
        val inSpan = sessions.filter { it.day in span }
        return PhaseLoad(span, inSpan.size, inSpan.sumOf { it.tonnageKg }, inSpan.sumOf { it.workingSets })
    }

    fun all(spans: List<PhaseSpan>, sessions: List<SessionLoad>): List<PhaseLoad> = spans.map { of(it, sessions) }

    /** Veränderung des Wochenvolumens von [from] nach [to] in Prozent. Null, wenn die Ausgangsphase kein Volumen hat oder zu kurz ist. */
    fun changePercent(from: PhaseLoad, to: PhaseLoad): Double? {
        if (from.span.days < MIN_DAYS || to.span.days < MIN_DAYS || from.kgPerWeek <= 0.0) return null
        return (to.kgPerWeek - from.kgPerWeek) / from.kgPerWeek * 100.0
    }
}
