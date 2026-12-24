package de.gymtracker.core.model

import de.gymtracker.core.i18n.tr

/**
 * Unterkategorien eines Muskels (z. B. obere/untere Brust) für den Übungsfilter.
 * Die Zuordnung ist eine Heuristik über den Übungsnamen (Englisch und Deutsch),
 * keine Volumenrechnung: Volumen zählt weiter nur je [Muscle].
 */
enum class MuscleSubgroup(val muscle: Muscle, val label: String) {
    UPPER_CHEST(Muscle.CHEST, tr("Obere Brust", "Upper chest")),
    MID_CHEST(Muscle.CHEST, tr("Mittlere Brust", "Mid chest")),
    LOWER_CHEST(Muscle.CHEST, tr("Untere Brust", "Lower chest")),
    BICEPS_LONG(Muscle.BICEPS, tr("Langer Kopf", "Long head")),
    BICEPS_SHORT(Muscle.BICEPS, tr("Kurzer Kopf", "Short head")),
    BRACHIALIS(Muscle.BICEPS, tr("Brachialis (Hammer)", "Brachialis (hammer)")),
    TRICEPS_LONG(Muscle.TRICEPS, tr("Langer Kopf", "Long head")),
    TRICEPS_LATERAL(Muscle.TRICEPS, tr("Seitlicher Kopf", "Lateral head")),
    UPPER_ABS(Muscle.ABS, tr("Oberer Bauch", "Upper abs")),
    LOWER_ABS(Muscle.ABS, tr("Unterer Bauch", "Lower abs")),
    OBLIQUES(Muscle.ABS, tr("Seitlicher Bauch", "Obliques")),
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
