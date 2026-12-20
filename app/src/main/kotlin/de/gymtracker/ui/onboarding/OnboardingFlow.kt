package de.gymtracker.ui.onboarding

/** Schritte des Onboardings in fester Reihenfolge. */
enum class OnboardingPage(
    /** "Überspringen" springt nur über diesen einen Schritt. */
    val skippable: Boolean,
) {
    WELCOME(skippable = true),
    /** Direkt nach der Begrüßung: Wer eine Sicherung zurückholt, braucht die übrigen Schritte nicht. */
    RESTORE(skippable = true),
    /** Mann/Frau ist Pflicht (Levels-Referenz und Körperkarte). */
    ABOUT(skippable = false),
    PLAN(skippable = true),
    HEALTH(skippable = true),
    BACKUP(skippable = true),
    DONE(skippable = false),
    ;

    val isLast: Boolean get() = this == entries.last()
}

/** Reine Navigationsregeln, getrennt von Compose testbar. */
object OnboardingFlow {
    val count: Int get() = OnboardingPage.entries.size

    fun page(index: Int): OnboardingPage = OnboardingPage.entries[index.coerceIn(0, count - 1)]

    /** "Weiter" ist überall möglich, nur bei "Über dich" erst nach der Wahl Mann/Frau. */
    fun canAdvance(page: OnboardingPage, sexChosen: Boolean): Boolean = when (page) {
        OnboardingPage.ABOUT -> sexChosen
        else -> true
    }

    fun showSkip(page: OnboardingPage): Boolean = page.skippable

    fun next(index: Int): Int = (index + 1).coerceAtMost(count - 1)
    fun previous(index: Int): Int = (index - 1).coerceAtLeast(0)
}
