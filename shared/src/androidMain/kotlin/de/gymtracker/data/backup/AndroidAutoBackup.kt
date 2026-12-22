package de.gymtracker.data.backup

import android.content.Context
import de.gymtracker.data.keyValueStore

fun AutoBackupStore(context: Context) = AutoBackupStore(context.keyValueStore(AutoBackupStore.PREFS))
