package de.gymtracker.data.settings

import android.content.Context
import de.gymtracker.data.keyValueStore

fun SettingsStore(context: Context) = SettingsStore(context.keyValueStore(SettingsStore.PREFS))
fun OnboardingStore(context: Context) = OnboardingStore(context.keyValueStore(OnboardingStore.PREFS))
fun WeekdayStore(context: Context) = WeekdayStore(context.keyValueStore(WeekdayStore.PREFS))
