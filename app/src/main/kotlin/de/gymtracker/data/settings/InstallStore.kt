package de.gymtracker.data.settings

import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Merker "diese Installation ist bekannt". Liegt in eigenen Prefs, die von der Android-Sicherung
 * ausgeschlossen sind (backup_rules.xml, data_extraction_rules.xml). Fehlt er bei einer frischen
 * Installation, aber die Datenbank hat schon Trainings oder Pläne, wurden sie aus dem Google-Konto wiederhergestellt.
 */
@Singleton
class InstallStore @Inject constructor(@ApplicationContext private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    val known: Boolean get() = prefs.getBoolean(KEY_KNOWN, false)

    fun markKnown() {
        prefs.edit().putBoolean(KEY_KNOWN, true).commit()
    }

    /** Frisch installiert (kein Update einer älteren Version): erste Installation = letzte Aktualisierung. */
    val freshInstall: Boolean
        get() = runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= 33) {
                pm.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION") pm.getPackageInfo(context.packageName, 0)
            }
            info.firstInstallTime == info.lastUpdateTime
        }.getOrDefault(false)

    companion object {
        const val PREFS = "install"
        private const val KEY_KNOWN = "known"
    }
}
