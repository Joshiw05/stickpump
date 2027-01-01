package de.gymtracker.core.i18n

/** Sprachen der App. Die Wahl gilt pro Start der App, ein Wechsel startet die App neu. */
enum class AppLanguage(val tag: String, val nativeName: String) {
    DE("de", "Deutsch"),
    EN("en", "English"),
    ;

    companion object {
        /** Sprache für ein Gebietsschema wie "en-US" oder "de_DE". Alles außer Englisch bleibt Deutsch. */
        fun fromTag(tag: String?): AppLanguage =
            if (tag != null && tag.lowercase().startsWith("en")) EN else DE

        fun fromName(name: String?): AppLanguage? = entries.firstOrNull { it.name == name }
    }
}

/**
 * Die Sprache der laufenden App. Sie wird beim Start aus den Einstellungen gesetzt und ändert sich danach nur
 * mit einem Neustart. Reine Logik in `:core` nutzt sie für Texte, die schon fertig formatiert zurückkommen.
 */
object AppLocale {
    var language: AppLanguage = AppLanguage.DE

    val isEnglish: Boolean get() = language == AppLanguage.EN
}

/** Wählt den Text der aktuellen Sprache. */
fun tr(de: String, en: String): String = if (AppLocale.isEnglish) en else de

/** Zahl mit Einzahl oder Mehrzahl: "1 Übung", "3 Übungen". */
fun trCount(n: Int, deOne: String, deMany: String, enOne: String, enMany: String): String =
    "$n " + if (n == 1) tr(deOne, enOne) else tr(deMany, enMany)

fun exercisesText(n: Int): String = trCount(n, "Übung", "Übungen", "exercise", "exercises")
fun repsText(n: Int): String = trCount(n, "Wdh.", "Wdh.", "rep", "reps")
fun setsText(n: Int): String = trCount(n, "Satz", "Sätze", "set", "sets")
fun workingSetsText(n: Int): String = trCount(n, "Arbeitssatz", "Arbeitssätze", "working set", "working sets")
fun workoutsText(n: Int): String = trCount(n, "Training", "Trainings", "workout", "workouts")

/** "82.5" → "82,5" auf Deutsch, auf Englisch bleibt der Punkt. */
fun String.localDecimal(): String = if (AppLocale.isEnglish) this else replace('.', ',')

/** 7234 → "7.234" auf Deutsch, "7,234" auf Englisch. */
fun Int.groupedThousands(): String {
    val sep = if (AppLocale.isEnglish) "," else "."
    val s = toString().removePrefix("-")
    val grouped = s.reversed().chunked(3).joinToString(sep).reversed()
    return if (this < 0) "-$grouped" else grouped
}
