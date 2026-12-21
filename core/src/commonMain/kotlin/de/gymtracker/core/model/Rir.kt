package de.gymtracker.core.model

import kotlin.jvm.JvmInline

/**
 * Reps in Reserve, 0 bis 6. Der Wert 6 steht für "6 oder mehr" (6+).
 */
@JvmInline
value class Rir private constructor(val value: Int) {

    val isPlus: Boolean get() = value == MAX

    /** Anzeigetext, z. B. "2" oder "6+". */
    val label: String get() = if (isPlus) "$MAX+" else value.toString()

    companion object {
        const val MIN = 0
        const val MAX = 6

        /** Begrenzt den Wert auf 0..6. */
        fun of(value: Int): Rir = Rir(value.coerceIn(MIN, MAX))

        /** Gibt null zurück, wenn der Wert außerhalb von 0..6 liegt. */
        fun ofOrNull(value: Int): Rir? = if (value in MIN..MAX) Rir(value) else null
    }
}
