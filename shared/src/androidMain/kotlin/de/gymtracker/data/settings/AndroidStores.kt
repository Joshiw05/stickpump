package de.gymtracker.data.settings

import android.content.Context
import android.content.res.Configuration
import de.gymtracker.core.i18n.AppLocale
import java.util.Locale
import de.gymtracker.data.keyValueStore

fun SettingsStore(context: Context) = SettingsStore(context.keyValueStore(SettingsStore.PREFS))
fun OnboardingStore(context: Context) = OnboardingStore(context.keyValueStore(OnboardingStore.PREFS))
fun WeekdayStore(context: Context) = WeekdayStore(context.keyValueStore(WeekdayStore.PREFS))

/** Setzt die App-Sprache für diesen Start aus den Einstellungen, sonst aus der Gerätesprache. Zuerst aufrufen, vor jeder Oberfläche. */
fun applyStartupLanguage(context: Context) {
    SettingsStore.applyStartupLanguage(context.keyValueStore(SettingsStore.PREFS), Locale.getDefault().language)
    Locale.setDefault(Locale.forLanguageTag(AppLocale.language.tag))
}

/** Kontext mit der App-Sprache, damit Android-Ressourcen und Compose dieselbe Sprache nutzen. */
fun Context.withAppLanguage(): Context {
    val config = Configuration(resources.configuration).apply { setLocale(Locale.forLanguageTag(AppLocale.language.tag)) }
    return createConfigurationContext(config)
}
