package de.gymtracker.core.model

/** Art eines Satzes. Nur WORKING zählt für Wochenvolumen und Progression. */
enum class SetType {
    WORKING,
    WARMUP,
    DROP,
}

/** Volle oder Teilwiederholungen. Teilwiederholungen werden getrennt gezählt. */
enum class RepType {
    FULL,
    PARTIAL,
}
