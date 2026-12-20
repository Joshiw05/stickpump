package de.gymtracker.core.gym

import kotlin.math.round

/**
 * Wie ein Gewicht eingegeben wird. Gespeichert und gerechnet wird immer die Gesamtlast in kg
 * (Volumen, 1RM, Progression); der Modus betrifft nur Eingabe und Anzeige.
 *
 * - `perSide`: Eingabe gilt je Arm, Bein oder Hantelseite, die Gesamtlast ist das Doppelte.
 * - `barExcluded`: Die Stange ist in der Eingabe nicht enthalten (nur Scheiben), sie wird addiert.
 */
data class LoadEntryMode(val perSide: Boolean = false, val barExcluded: Boolean = false) {

    val isDefault: Boolean get() = !perSide && !barExcluded

    /** Gesamtlast in kg aus dem eingegebenen Wert. `barKg` zählt nur bei `barExcluded`. */
    fun totalKg(entered: Double, barKg: Double): Double =
        round2(entered * (if (perSide) 2.0 else 1.0) + (if (barExcluded) barKg else 0.0))

    /** Eingabewert, der zur Gesamtlast passt (Umkehrung von [totalKg]); nie negativ. */
    fun enteredKg(totalKg: Double, barKg: Double): Double =
        round2(maxOf(0.0, totalKg - (if (barExcluded) barKg else 0.0)) / (if (perSide) 2.0 else 1.0))

    /** Kurzcode für die Speicherung: "", "s", "b" oder "sb". */
    fun encode(): String = (if (perSide) "s" else "") + (if (barExcluded) "b" else "")

    companion object {
        fun decode(code: String?): LoadEntryMode =
            LoadEntryMode(perSide = code?.contains('s') == true, barExcluded = code?.contains('b') == true)

        /** Liest "id:code,id:code"; kaputte Einträge werden ignoriert. */
        fun parseMap(text: String?): Map<Long, LoadEntryMode> =
            text.orEmpty().split(',').mapNotNull { part ->
                val (id, code) = part.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                id.toLongOrNull()?.let { it to decode(code) }
            }.toMap()

        /** Schreibt nur Übungen mit abweichendem Modus. */
        fun formatMap(map: Map<Long, LoadEntryMode>): String =
            map.filterValues { !it.isDefault }.entries.joinToString(",") { "${it.key}:${it.value.encode()}" }

        private fun round2(v: Double): Double = round(v * 100.0) / 100.0
    }
}

/** Beschriftung der Eingabe, z. B. "pro Seite, ohne Stange". Leer im Standardmodus. */
fun LoadEntryMode.describe(perSideWord: String = "pro Seite"): String = when {
    perSide && barExcluded -> "$perSideWord, ohne Stange"
    perSide -> perSideWord
    barExcluded -> "ohne Stange"
    else -> ""
}

