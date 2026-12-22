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

/** Liest die Schritte der letzten Tage frisch aus dem Gesundheitsdienst. Es wird nichts gespeichert. */
class StepsRepository(private val gateway: HealthGateway) {
    val permission: String? get() = gateway.stepsPermission

    suspend fun load(): StepsState {
        val steps = gateway.stepsPermission ?: return StepsState.Hidden
        if (gateway.availability() != HcAvailability.AVAILABLE) return StepsState.Hidden
        return try {
            val granted = gateway.grantedPermissions()
            when {
                steps in granted -> Steps.summarize(gateway.readDailySteps(Steps.WINDOW_DAYS))?.let(StepsState::Data) ?: StepsState.Hidden
                granted.any { it in gateway.permissions } -> StepsState.NeedsPermission
                else -> StepsState.Hidden
            }
        } catch (e: Exception) {
            if (gateway.isDenied(e)) StepsState.NeedsPermission else StepsState.Hidden
        }
    }
}
