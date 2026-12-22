package de.gymtracker.core.io

/**
 * Kleiner CSV-Leser/-Schreiber nach RFC 4180: Felder in Anführungszeichen dürfen Trennzeichen,
 * Zeilenumbrüche und verdoppelte Anführungszeichen ("") enthalten. CRLF und LF werden akzeptiert,
 * ein UTF-8-BOM am Anfang wird entfernt.
 */
object Csv {

    /** Zerlegt [text] in Zeilen und Felder. Komplett leere Zeilen werden übersprungen. */
    fun parse(text: String, delimiter: Char = ','): List<List<String>> {
        val src = text.removePrefix("\uFEFF")
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var fieldStarted = false
        var i = 0
        fun endField() {
            row.add(field.toString())
            field.setLength(0)
            fieldStarted = false
        }
        fun endRow() {
            endField()
            if (!(row.size == 1 && row[0].isEmpty())) rows.add(row)
            row = ArrayList()
        }
        while (i < src.length) {
            val c = src[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < src.length && src[i + 1] == '"') {
                        field.append('"'); i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            } else {
                when {
                    c == '"' && !fieldStarted && field.isEmpty() -> { inQuotes = true; fieldStarted = true }
                    c == delimiter -> endField()
                    c == '\r' -> {
                        if (i + 1 < src.length && src[i + 1] == '\n') i++
                        endRow()
                    }
                    c == '\n' -> endRow()
                    else -> { field.append(c); fieldStarted = true }
                }
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty() || fieldStarted) endRow()
        return rows
    }

    /** Erkennt das Trennzeichen an der Kopfzeile: Semikolon, Tab oder Komma (Standard). */
    fun detectDelimiter(text: String): Char {
        val header = text.removePrefix("\uFEFF").lineSequence().firstOrNull().orEmpty()
        val counts = listOf(',', ';', '\t').associateWith { d -> header.count { it == d } }
        return counts.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key ?: ','
    }

    /** Ein Feld für die Ausgabe; in Anführungszeichen, sobald es Trennzeichen, Anführungszeichen oder Umbrüche enthält. */
    fun escape(value: String, delimiter: Char = ','): String =
        if (value.any { it == delimiter || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else value

    /** Schreibt Zeilen mit CRLF-Zeilenende (wie von Tabellenprogrammen erwartet). */
    fun write(rows: List<List<String>>, delimiter: Char = ','): String =
        rows.joinToString(separator = "\r\n", postfix = "\r\n") { r -> r.joinToString(delimiter.toString()) { escape(it, delimiter) } }
}
