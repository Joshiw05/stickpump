package de.gymtracker.ui.plans

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgramSource
import de.gymtracker.core.model.ProgressionRule

fun ProgramGoal.label() = when (this) {
    ProgramGoal.STRENGTH -> tr("Kraft", "Strength")
    ProgramGoal.HYPERTROPHY -> tr("Muskelaufbau", "Muscle building")
    ProgramGoal.POWERBUILDING -> tr("Kraft + Aufbau", "Strength + hypertrophy")
}

fun ProgramSource.label() = when (this) {
    ProgramSource.GENERATED -> tr("Generiert", "Generated")
    ProgramSource.CUSTOM -> tr("Eigener Plan", "Custom plan")
    ProgramSource.IMPORTED -> tr("Importiert", "Imported")
}

fun ProgressionRule.label() = when (this) {
    ProgressionRule.NONE -> tr("Keine Steigerung", "No progression")
    ProgressionRule.LINEAR -> tr("Linear (+Gewicht)", "Linear (+weight)")
    ProgressionRule.DOUBLE_PROGRESSION -> tr("Doppelte Progression", "Double progression")
    ProgressionRule.RIR_AUTOREGULATED -> tr("RIR-geregelt", "RIR-regulated")
}

fun ProgressionRule.glossary() = when (this) {
    ProgressionRule.NONE -> de.gymtracker.core.glossary.GlossaryTerm.PROGRESSIVE_OVERLOAD
    ProgressionRule.LINEAR -> de.gymtracker.core.glossary.GlossaryTerm.LINEAR
    ProgressionRule.DOUBLE_PROGRESSION -> de.gymtracker.core.glossary.GlossaryTerm.DOUBLE_PROGRESSION
    ProgressionRule.RIR_AUTOREGULATED -> de.gymtracker.core.glossary.GlossaryTerm.RIR_AUTOREGULATED
}
