package de.gymtracker.ui.common

import androidx.compose.runtime.staticCompositionLocalOf
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.data.settings.AppSettings

/** Aktuelle Einstellungen; werden in `MainActivity` aus dem `SettingsStore` bereitgestellt. */
val LocalAppSettings = staticCompositionLocalOf { AppSettings() }

/** Aktuelle Anzeigeeinheit für Gewichte (Standard: kg). */
val LocalWeightUnit = staticCompositionLocalOf { WeightUnit.KG }
