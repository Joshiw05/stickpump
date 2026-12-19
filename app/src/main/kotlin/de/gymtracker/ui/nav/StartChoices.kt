package de.gymtracker.ui.nav

import de.gymtracker.data.repo.NextDay

/** Ein Eintrag der Auswahl hinter dem "+"-Button. */
sealed interface StartChoice {
    /** Ein Training läuft bereits: fortsetzen. */
    data class Continue(val sessionId: Long, val name: String) : StartChoice
    /** Ein Tag des aktiven Plans. `isNext` markiert den anstehenden Tag. */
    data class PlanDay(val dayId: Long, val dayName: String, val isNext: Boolean) : StartChoice
    /** Leeres Training ohne Plan. */
    data object Free : StartChoice
}

/**
 * Baut die Auswahl: der nächste Plantag, die übrigen Tage der Woche, zuletzt frei.
 * Läuft schon ein Training, gibt es nur "fortsetzen": es kann immer nur eine Session laufen.
 */
object StartChoices {
    fun build(runningId: Long?, runningName: String?, next: NextDay?): List<StartChoice> = buildList {
        if (runningId != null) {
            add(StartChoice.Continue(runningId, runningName.orEmpty()))
            return@buildList
        }
        if (next != null) {
            add(StartChoice.PlanDay(next.dayId, next.dayName, isNext = true))
            next.weekDays.filter { it.first != next.dayId }.forEach { (id, name) ->
                add(StartChoice.PlanDay(id, name, isNext = false))
            }
        }
        add(StartChoice.Free)
    }
}
