package de.gymtracker.core.catalog

import de.gymtracker.core.i18n.tr

/** Griffweite. [label] ist der gespeicherte deutsche Name, [title] der kurze Text auf der Auswahl. */
enum class GripWidth(val label: String, private val labelEn: String, private val short: String, private val shortEn: String) {
    NARROW("Enger Griff", "Close grip", "Eng", "Close"),
    MEDIUM("Mittlerer Griff", "Medium grip", "Mittel", "Medium"),
    WIDE("Weiter Griff", "Wide grip", "Breit", "Wide");

    val title: String get() = tr(short, shortEn)
    val fullName: String get() = tr(label, labelEn)
}

enum class GripHold(val label: String, private val labelEn: String) {
    OVER("Obergriff", "Overhand grip"),
    UNDER("Untergriff", "Underhand grip"),
    NEUTRAL("Neutralgriff", "Neutral grip"),
    MIXED("Wechselgriff", "Mixed grip");

    val title: String get() = tr(label, labelEn)
}

enum class GripHandle(val label: String, private val labelEn: String) {
    WIDE_BAR("Breite Stange", "Wide bar"),
    STRAIGHT_BAR("Gerade Stange", "Straight bar"),
    EZ_BAR("SZ-Stange", "EZ bar"),
    PARALLEL("Parallelgriff", "Parallel bar"),
    V_BAR("V-Griff", "V-handle"),
    MAG("MAG-Griff", "MAG grip"),
    ROPE("Seil", "Rope"),
    SINGLE("Einzelgriff", "Single handle");

    val title: String get() = tr(label, labelEn)
}

/** Gewählter Griff einer Übung; alles leer = allgemeine Ausführung. */
data class Grip(val width: GripWidth? = null, val hold: GripHold? = null, val handle: GripHandle? = null) {
    val isEmpty: Boolean get() = width == null && hold == null && handle == null

    /** Anzeige und Namenszusatz, z. B. "Weiter Griff · Obergriff · MAG-Griff". */
    val text: String get() = listOfNotNull(width?.fullName, hold?.title, handle?.title).joinToString(" · ")

    /** Wie [text], aber immer deutsch (gespeicherter Wert der Ausführung). */
    val germanText: String get() = listOfNotNull(width?.label, hold?.label, handle?.label).joinToString(" · ")

    /** Nur die Teile, die [axes] anbietet. */
    fun within(axes: GripAxes) = Grip(width?.takeIf { it in axes.widths }, hold?.takeIf { it in axes.holds }, handle?.takeIf { it in axes.handles })

    companion object {
        val NONE = Grip()

        /** Liest den Griff aus deutschen oder englischen Variantenteilen; zurück kommen Griff und die übrigen Teile. */
        fun split(parts: List<String>, handles: Boolean): Pair<Grip, List<String>> {
            var g = NONE
            val rest = parts.filter { part ->
                val next = parse(part.trim().lowercase(), g, handles)
                if (next != null) g = next
                next == null
            }
            return g to rest
        }

        private fun parse(p: String, g: Grip, handles: Boolean): Grip? = when (p) {
            "enger griff", "close grip", "enge trizepsposition" -> g.copy(width = GripWidth.NARROW)
            "mittlerer griff", "medium grip" -> g.copy(width = GripWidth.MEDIUM)
            "weiter griff", "breiter griff", "wide grip" -> g.copy(width = GripWidth.WIDE)
            "breiter neutralgriff" -> g.copy(width = GripWidth.WIDE, hold = GripHold.NEUTRAL)
            "enger untergriff" -> g.copy(width = GripWidth.NARROW, hold = GripHold.UNDER)
            "weiter obergriff" -> g.copy(width = GripWidth.WIDE, hold = GripHold.OVER)
            "obergriff", "overhand grip" -> g.copy(hold = GripHold.OVER)
            "untergriff", "underhand grip" -> g.copy(hold = GripHold.UNDER)
            "neutralgriff", "hammergriff", "neutral grip", "hammer grip" -> g.copy(hold = GripHold.NEUTRAL)
            "wechselgriff", "mixed grip" -> g.copy(hold = GripHold.MIXED)
            else -> if (!handles) null else GripHandle.entries.firstOrNull { p == it.label.lowercase() || p == it.englishKey }?.let { g.copy(handle = it) }
        }

        private val GripHandle.englishKey: String
            get() = when (this) {
                GripHandle.WIDE_BAR -> "wide bar"
                GripHandle.STRAIGHT_BAR -> "straight bar"
                GripHandle.EZ_BAR -> "ez bar"
                GripHandle.PARALLEL -> "parallel bar"
                GripHandle.V_BAR -> "v-handle"
                GripHandle.MAG -> "mag grip"
                GripHandle.ROPE -> "rope"
                GripHandle.SINGLE -> "single handle"
            }
    }
}

/** Welche Griffe eine Ausführung sinnvoll anbietet; leer = keine Griffauswahl (z. B. Beinpresse). */
data class GripAxes(
    val widths: List<GripWidth> = emptyList(),
    val holds: List<GripHold> = emptyList(),
    val handles: List<GripHandle> = emptyList(),
) {
    val isEmpty: Boolean get() = widths.isEmpty() && holds.isEmpty() && handles.isEmpty()

    companion object {
        val NONE = GripAxes()
    }
}

/**
 * Kennung einer selbst gewählten Griffvariante: `variant:<externalId der Vorlage>#<Weite>,<Haltung>,<Griff>`.
 * Darüber behält die Variante Gerät, Animation und Hauptübung ihrer Vorlage, auch nach Export und Sicherung.
 */
object VariantId {
    private const val PREFIX = "variant:"

    fun of(source: String, grip: Grip): String =
        PREFIX + source(source) + "#" + listOf(grip.width?.name, grip.hold?.name, grip.handle?.name).joinToString(",") { it.orEmpty() }

    /** `externalId` der Vorlage; andere Kennungen bleiben unverändert. */
    fun source(externalId: String): String =
        if (externalId.startsWith(PREFIX)) externalId.removePrefix(PREFIX).substringBeforeLast('#') else externalId

    fun grip(externalId: String?): Grip? {
        if (externalId == null || !externalId.startsWith(PREFIX)) return null
        val p = externalId.substringAfterLast('#').split(',')
        return Grip(
            GripWidth.entries.firstOrNull { it.name == p.getOrNull(0) },
            GripHold.entries.firstOrNull { it.name == p.getOrNull(1) },
            GripHandle.entries.firstOrNull { it.name == p.getOrNull(2) },
        )
    }
}
