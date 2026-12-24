package de.gymtracker.data.health

import de.gymtracker.core.health.Steps
import de.gymtracker.core.health.StepsSummary

/** Was die Schritte-Karte im Dashboard zeigt. */
sealed interface StepsState {
    /** Keine Karte: Dienst nicht verfügbar, liefert keine Schritte oder noch gar nicht verbunden. */
    data object Hidden : StepsState
    /** Dienst ist verbunden, Schritte sind aber noch nicht freigegeben. */
    data object NeedsPermission : StepsState
    data class Data(val summary: StepsSummary) : StepsState
}

/**
 * Schritte der letzten Wochen für die Schritte-Seite, ältester Tag zuerst, der letzte ist heute.
 * [unlockPermission] ist gesetzt, wenn der Dienst ohne diese Berechtigung nur [Steps.FREE_HISTORY_DAYS] Tage liefert.
 */
data class StepsHistory(val days: List<Long>, val unlockPermission: String? = null, val goal: Int = Steps.DEFAULT_GOAL)

/** Liest die Schritte der letzten Tage frisch aus dem Gesundheitsdienst. Es wird nichts gespeichert. */
class StepsRepository(private val gateway: HealthGateway, private val goal: () -> Int = { Steps.DEFAULT_GOAL }) {
    val permission: String? get() = gateway.stepsPermission

    suspend fun load(): StepsState {
        val steps = gateway.stepsPermission ?: return StepsState.Hidden
        if (gateway.availability() != HcAvailability.AVAILABLE) return StepsState.Hidden
        return try {
            val granted = gateway.grantedPermissions()
            when {
                steps in granted -> Steps.summarize(gateway.readDailySteps(Steps.WINDOW_DAYS), goal())?.let(StepsState::Data) ?: StepsState.Hidden
                granted.any { it in gateway.permissions } -> StepsState.NeedsPermission
                else -> StepsState.Hidden
            }
        } catch (e: Exception) {
            if (gateway.isDenied(e)) StepsState.NeedsPermission else StepsState.Hidden
        }
    }

    /** Null, wenn der Dienst keine Schritte liefern darf oder nichts gelesen werden konnte. */
    suspend fun loadHistory(): StepsHistory? {
        val steps = gateway.stepsPermission ?: return null
        if (gateway.availability() != HcAvailability.AVAILABLE) return null
        return try {
            val granted = gateway.grantedPermissions()
            if (steps !in granted) return null
            val history = gateway.historyPermission
            val full = history != null && history in granted
            val days = gateway.readDailySteps(if (full) Steps.HISTORY_DAYS else Steps.FREE_HISTORY_DAYS)
            if (days.isEmpty()) null else StepsHistory(days.map { it.coerceAtLeast(0L) }, history.takeIf { !full }, goal())
        } catch (e: Exception) {
            null
        }
    }
}
