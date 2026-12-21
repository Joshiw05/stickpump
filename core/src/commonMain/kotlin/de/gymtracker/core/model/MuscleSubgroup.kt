package de.gymtracker.core.model

/**
 * Unterkategorien eines Muskels (z. B. obere/untere Brust) für den Übungsfilter.
 * Die Zuordnung ist eine Heuristik über den Übungsnamen (Englisch und Deutsch),
 * keine Volumenrechnung: Volumen zählt weiter nur je [Muscle].
 */
enum class MuscleSubgroup(val muscle: Muscle, val label: String) {
    UPPER_CHEST(Muscle.CHEST, "Obere Brust"),
    MID_CHEST(Muscle.CHEST, "Mittlere Brust"),
    LOWER_CHEST(Muscle.CHEST, "Untere Brust"),
    BICEPS_LONG(Muscle.BICEPS, "Langer Kopf"),
    BICEPS_SHORT(Muscle.BICEPS, "Kurzer Kopf"),
    BRACHIALIS(Muscle.BICEPS, "Brachialis (Hammer)"),
    TRICEPS_LONG(Muscle.TRICEPS, "Langer Kopf"),
    TRICEPS_LATERAL(Muscle.TRICEPS, "Seitlicher Kopf"),
    UPPER_ABS(Muscle.ABS, "Oberer Bauch"),
    LOWER_ABS(Muscle.ABS, "Unterer Bauch"),
    OBLIQUES(Muscle.ABS, "Seitlicher Bauch"),
    ;

    companion object {
        fun of(muscle: Muscle): List<MuscleSubgroup> = entries.filter { it.muscle == muscle }

        /** Ordnet eine Übung anhand ihrer Namen einer Unterkategorie des Muskels zu (oder keiner). */
        fun classify(muscle: Muscle, vararg names: String?): MuscleSubgroup? {
            val n = names.filterNotNull().joinToString(" ").lowercase().replace("hammer strength", "")
            fun has(vararg k: String) = k.any { it in n }
            return when (muscle) {
                Muscle.CHEST -> when {
                    has("decline", "negativ", "dip", "high to low", "high-to-low", "von oben") -> LOWER_CHEST
                    has("incline", "schräg", "low to high", "low-to-high", "low cable", "von unten", "reverse grip", "untergriff") -> UPPER_CHEST
                    else -> MID_CHEST
                }
                Muscle.BICEPS -> when {
                    has("hammer", "reverse", "zottman", "neutral", "brachialis", "obergriff") -> BRACHIALIS
                    has("preacher", "scott", "concentration", "konzentration", "spider", "wide", "weit") -> BICEPS_SHORT
                    has("incline", "schräg", "drag", "bayesian", "behind", "hinter") -> BICEPS_LONG
                    else -> null
                }
                Muscle.TRICEPS -> when {
                    has("overhead", "über kopf", "überkopf", "skull", "stirn", "french", "lying", "liegend", "behind", "hinter", "nacken") -> TRICEPS_LONG
                    has("pushdown", "push-down", "pressdown", "kickback", "dip", "close", "eng", "drücken am kabel", "trizepsdrücken") -> TRICEPS_LATERAL
                    else -> null
                }
                Muscle.ABS -> when {
                    has("oblique", "schräg", "side", "seit", "twist", "woodchop", "holzhack", "pallof", "windmill") -> OBLIQUES
                    has("leg raise", "knee raise", "beinheben", "knieheben", "reverse crunch", "hanging", "hängend", "flutter", "scissor", "schere") -> LOWER_ABS
                    has("crunch", "sit-up", "situp", "sit up", "rollout", "ab wheel") -> UPPER_ABS
                    else -> null
                }
                else -> null
            }
        }
    }
}
