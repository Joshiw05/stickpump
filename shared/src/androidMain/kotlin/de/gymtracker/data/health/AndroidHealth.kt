package de.gymtracker.data.health

import android.content.Context
import de.gymtracker.data.keyValueStore

fun HealthSettings(context: Context) = HealthSettings(context.keyValueStore(HealthSettings.PREFS))
