package de.gymtracker.core.roll

import kotlin.math.ceil
import kotlin.math.floor

/** Ziffer oder Trennzeichen. [place] ist die Zehnerpotenz der Ziffer (0 = Einer, -1 = Zehntel), beim Trennzeichen die der Ziffer links davon. */
data class OdometerCell(val place: Int, val char: Char) {
    val digit: Int? get() = char.digitToIntOrNull()
}

/** Erste Zahl in einem fertig formatierten Text, zerlegt für die Anzeige als Kilometerzähler. Alles danach ist [suffix] und rollt nicht. */
data class Odometer(val prefix: String, val cells: List<OdometerCell>, val suffix: String, val value: Double) {
    companion object {
        /** [decimal] ist das Dezimalzeichen der Sprache, das jeweils andere von Punkt und Komma trennt Tausender. Ohne Ziffer null. */
        fun parse(text: String, decimal: Char): Odometer? {
            val start = text.indexOfFirst { it in '0'..'9' }
            if (start < 0) return null
            var end = start
            while (end < text.length && (text[end] in '0'..'9' || text[end] in ".," && (text.getOrNull(end + 1) ?: ' ') in '0'..'9')) end++
            val number = text.substring(start, end)
            val integers = number.substringBefore(decimal).count { it in '0'..'9' }
            var place = integers
            val cells = number.map { c -> OdometerCell(if (c in '0'..'9') --place else place, c) }
            val plain = number.filter { it in '0'..'9' || it == decimal }.replace(decimal, '.').toDoubleOrNull() ?: 0.0
            val prefix = text.substring(0, start)
            return Odometer(prefix, cells, text.substring(end), if (prefix.endsWith('-') || prefix.endsWith('−')) -plain else plain)
        }

        /**
         * Nächste Stellung der Walze, auf der [digit] steht, von [from] aus gesehen. Stellungen laufen über 9 hinaus weiter
         * (12 zeigt eine 2), damit die Walze nie zurückspringt. Hoch heißt wachsende Stellung.
         */
        fun turn(from: Float, digit: Int, up: Boolean): Float {
            val turns = (from - digit) / 10f
            return digit + 10f * if (up) ceil(turns - EPSILON) else floor(turns + EPSILON)
        }

        private const val EPSILON = 0.0001f
    }
}
