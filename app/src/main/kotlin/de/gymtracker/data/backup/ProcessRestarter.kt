package de.gymtracker.data.backup

import android.content.Context
import android.content.Intent

/** Startet die Start-Activity neu und beendet den alten Prozess, damit die Datenbank frisch geöffnet wird. */
class AndroidProcessRestarter(private val context: Context) : ProcessRestarter {
    override fun restart() {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (intent != null) context.startActivity(intent)
        Runtime.getRuntime().exit(0)
    }
}
