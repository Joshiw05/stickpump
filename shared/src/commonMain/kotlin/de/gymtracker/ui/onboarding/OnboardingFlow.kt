package de.gymtracker.ui.onboarding

import de.gymtracker.core.i18n.tr
import de.gymtracker.ui.nutrition.AppPart
import de.gymtracker.ui.nutrition.NutritionStep

/** Schritte des Onboardings in fester Reihenfolge. */
enum class OnboardingPage(
    /** "Überspringen" springt nur über diesen einen Schritt. */
    val skippable: Boolean,
) {
    /** Sprache der App, vorbelegt mit der Gerätesprache. */
    LANGUAGE(skippable = false),
    WELCOME(skippable = true),
    /** Direkt nach der Begrüßung: Wer eine Sicherung zurückholt, braucht die übrigen Schritte nicht. */
    RESTORE(skippable = true),
    /** Welche App-Teile jetzt eingerichtet werden, bestimmt die folgenden Seiten. */
    PARTS(skippable = false),
    /** Mann/Frau ist Pflicht (Levels-Referenz und Körperkarte). */
    ABOUT(skippable = false),
    PLAN(skippable = true),
    HEALTH(skippable = true),
    NUTRITION_GOAL(skippable = false),
    NUTRITION_BODY(skippable = false),
    NUTRITION_ACTIVITY(skippable = false),
    NUTRITION_TARGET(skippable = false),
    BACKUP(skippable = true),
    DONE(skippable = false),
    ;

    val isLast: Boolean get() = this == entries.last()

    /** Schritt der Ernährungs-Einrichtung, sonst null. */
    val nutrition: NutritionStep?
        get() = when (this) {
            NUTRITION_GOAL -> NutritionStep.GOAL
            NUTRITION_BODY -> NutritionStep.BODY
            NUTRITION_ACTIVITY -> NutritionStep.ACTIVITY
            NUTRITION_TARGET -> NutritionStep.TARGET
            else -> null
        }
}

/** Reine Navigationsregeln, getrennt von Compose testbar. */
object OnboardingFlow {
    /** Seiten für die gewählten Teile. Bis einschließlich [OnboardingPage.PARTS] immer gleich, damit der Index stabil bleibt. */
    fun pages(parts: Set<AppPart>, hasHealth: Boolean = true): List<OnboardingPage> = OnboardingPage.entries.filter { p ->
        when {
            p == OnboardingPage.HEALTH -> hasHealth
            p == OnboardingPage.PLAN -> AppPart.WORKOUT in parts
            p.nutrition != null -> AppPart.NUTRITION in parts
            else -> true
        }
    }

    /** An- oder abwählen, mindestens ein Teil bleibt an. */
    fun toggle(parts: Set<AppPart>, part: AppPart): Set<AppPart> =
        if (part !in parts) parts + part else (parts - part).ifEmpty { parts }

    /** "Weiter" ist überall möglich, nur bei "Über dich" erst nach der Wahl Mann/Frau. Die Ernährung prüft [NutritionStep.canAdvance]. */
    fun canAdvance(page: OnboardingPage, sexChosen: Boolean): Boolean = when (page) {
        OnboardingPage.ABOUT -> sexChosen
        else -> true
    }

    fun showSkip(page: OnboardingPage): Boolean = page.skippable
}
