package de.gymtracker.data.backup

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import de.gymtracker.core.backup.AutoBackupPlanner
import de.gymtracker.core.backup.BackupInterval
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Einstellungen und Status der automatischen Sicherung. */
data class AutoBackupConfig(
    val folderUri: String? = null,
    val folderLabel: String? = null,
    val interval: BackupInterval = BackupInterval.DAILY,
    val keep: Int = AutoBackupPlanner.DEFAULT_KEEP,
    val lastSuccessMs: Long? = null,
    val lastError: String? = null,
)

/**
 * Eigene SharedPreferences "autobackup". Bewusst NICHT Teil der Sicherung (BackupManager.PREF_SCHEMA):
 * Der Ordner gehört zu diesem Gerät und dieser Installation, eine wiederhergestellte alte URI wäre wertlos.
 */
@Singleton
class AutoBackupStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val config: StateFlow<AutoBackupConfig> = state.asStateFlow()
    val current: AutoBackupConfig get() = state.value

    private fun read() = AutoBackupConfig(
        folderUri = prefs.getString(KEY_URI, null),
        folderLabel = prefs.getString(KEY_LABEL, null),
        interval = runCatching { BackupInterval.valueOf(prefs.getString(KEY_INTERVAL, null) ?: "DAILY") }.getOrDefault(BackupInterval.DAILY),
        keep = prefs.getInt(KEY_KEEP, AutoBackupPlanner.DEFAULT_KEEP).coerceIn(AutoBackupPlanner.KEEP_RANGE),
        lastSuccessMs = if (prefs.contains(KEY_LAST_OK)) prefs.getLong(KEY_LAST_OK, 0L) else null,
        lastError = prefs.getString(KEY_ERROR, null),
    )

    fun setFolder(uri: String?, label: String?) {
        prefs.edit().apply {
            if (uri == null) { remove(KEY_URI); remove(KEY_LABEL) } else { putString(KEY_URI, uri); putString(KEY_LABEL, label) }
            remove(KEY_ERROR)
        }.apply()
        state.value = read()
    }

    fun setInterval(interval: BackupInterval) {
        prefs.edit().putString(KEY_INTERVAL, interval.name).apply()
        state.value = read()
    }

    fun setKeep(keep: Int) {
        prefs.edit().putInt(KEY_KEEP, keep.coerceIn(AutoBackupPlanner.KEEP_RANGE)).apply()
        state.value = read()
    }

    fun recordSuccess(nowMs: Long) {
        prefs.edit().putLong(KEY_LAST_OK, nowMs).remove(KEY_ERROR).apply()
        state.value = read()
    }

    fun recordError(message: String) {
        prefs.edit().putString(KEY_ERROR, message).apply()
        state.value = read()
    }

    companion object {
        const val PREFS = "autobackup"
        private const val KEY_URI = "folderUri"
        private const val KEY_LABEL = "folderLabel"
        private const val KEY_INTERVAL = "interval"
        private const val KEY_KEEP = "keep"
        private const val KEY_LAST_OK = "lastSuccessMs"
        private const val KEY_ERROR = "lastError"
    }
}
