package de.gymtracker.core.release

/** Textstück einer Zeile. [url] ist nur bei https-Links gesetzt. */
data class ReleaseSpan(val text: String, val bold: Boolean = false, val url: String? = null)

/** Eine Zeile der Release-Notizen. */
data class ReleaseLine(val spans: List<ReleaseSpan>, val heading: Boolean = false, val bullet: Boolean = false)

/** Liest die wenigen Markdown-Zeichen, die in den eigenen Release-Texten vorkommen: Überschrift, Liste, fett, Code und Link. */
object ReleaseText {
    private val inline = Regex("""\*\*(.+?)\*\*|`([^`]+)`|\[([^\]]+)]\(([^)\s]+)\)""")

    /** Nur bis zur Trennlinie "---": Darunter stehen Angaben zu den Dateien, die beim Update in der App nicht helfen. */
    fun parse(markdown: String): List<ReleaseLine> = markdown.lines()
        .map { it.trim() }
        .takeWhile { it != "---" }
        .filter { it.isNotEmpty() }
        .map { line ->
            when {
                line.startsWith("#") -> ReleaseLine(spans(line.trimStart('#').trim()), heading = true)
                line.startsWith("- ") || line.startsWith("* ") -> ReleaseLine(spans(line.drop(2).trim()), bullet = true)
                else -> ReleaseLine(spans(line))
            }
        }

    private fun spans(text: String, bold: Boolean = false): List<ReleaseSpan> = buildList {
        var pos = 0
        for (m in inline.findAll(text)) {
            if (m.range.first > pos) add(ReleaseSpan(text.substring(pos, m.range.first), bold))
            val (strong, code, label, url) = m.destructured
            when {
                strong.isNotEmpty() -> addAll(spans(strong, bold = true))
                code.isNotEmpty() -> add(ReleaseSpan(code, bold))
                else -> add(ReleaseSpan(label, bold, url.takeIf { it.startsWith("https://") }))
            }
            pos = m.range.last + 1
        }
        if (pos < text.length) add(ReleaseSpan(text.substring(pos), bold))
    }
}
