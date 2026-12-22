package de.gymtracker.data.stats

import android.content.Context
import de.gymtracker.data.assetSource
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.keyValueStore
import de.gymtracker.data.settings.SettingsStore

fun ProfileStore(context: Context) = ProfileStore(context.keyValueStore(ProfileStore.PREFS))
fun StatsRepository(db: GymDatabase, profile: ProfileStore, settings: SettingsStore, context: Context) =
    StatsRepository(db, profile, settings, context.assetSource())
