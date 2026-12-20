package de.gymtracker.ui.plans

import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgramSource
import de.gymtracker.core.model.ProgressionRule

fun ProgramGoal.label() = when (this) {
    ProgramGoal.STRENGTH -> "Kraft"
    ProgramGoal.HYPERTROPHY -> "Muskelaufbau"
    ProgramGoal.POWERBUILDING -> "Kraft + Aufbau"
}

fun ProgramSource.label() = when (this) {
    ProgramSource.GENERATED -> "Generiert"
    ProgramSource.CUSTOM -> "Eigener Plan"
    ProgramSource.IMPORTED -> "Importiert"
}

fun ProgressionRule.label() = when (this) {
    ProgressionRule.NONE -> "Keine Steigerung"
    ProgressionRule.LINEAR -> "Linear (+Gewicht)"
    ProgressionRule.DOUBLE_PROGRESSION -> "Doppelte Progression"
    ProgressionRule.RIR_AUTOREGULATED -> "RIR-geregelt"
}

fun ProgressionRule.glossary() = when (this) {
    ProgressionRule.NONE -> de.gymtracker.core.glossary.GlossaryTerm.PROGRESSIVE_OVERLOAD
    ProgressionRule.LINEAR -> de.gymtracker.core.glossary.GlossaryTerm.LINEAR
    ProgressionRule.DOUBLE_PROGRESSION -> de.gymtracker.core.glossary.GlossaryTerm.DOUBLE_PROGRESSION
    ProgressionRule.RIR_AUTOREGULATED -> de.gymtracker.core.glossary.GlossaryTerm.RIR_AUTOREGULATED
}
