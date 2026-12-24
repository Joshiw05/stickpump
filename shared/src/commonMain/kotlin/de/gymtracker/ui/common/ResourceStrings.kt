package de.gymtracker.ui.common

import de.gymtracker.core.i18n.AppLocale
import org.jetbrains.compose.resources.StringResource

/**
 * Text eines Eintrags aus `strings.xml` in der Sprache der App ([AppLocale]), unabhängig von der Locale des Geräts.
 * Ersetzt `org.jetbrains.compose.resources.stringResource`, das der Standard-Locale des Prozesses folgt (siehe
 * `scripts/gen_resource_texts.py`). Platzhalter wie `%1$s` und `%2$d` werden durch [formatArgs] ersetzt.
 */
fun stringResource(resource: StringResource, vararg formatArgs: Any): String = resourceText(resource.key, *formatArgs)

internal fun resourceText(key: String, vararg formatArgs: Any): String {
    val (de, en) = ResourceTexts.table[key] ?: error("Text '$key' fehlt in ResourceTexts (scripts/gen_resource_texts.py ausführen)")
    val text = if (AppLocale.isEnglish) en else de
    if (formatArgs.isEmpty()) return text
    return PLACEHOLDER.replace(text) { m -> formatArgs[m.groupValues[1].toInt() - 1].toString() }
}

private val PLACEHOLDER = Regex("""%(\d+)\$[sd]""")
