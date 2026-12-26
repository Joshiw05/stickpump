package de.gymtracker.data.backup

import de.gymtracker.core.backup.AutoBackupPlanner
import de.gymtracker.core.backup.BackupInterval
import de.gymtracker.data.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Einstellungen und Status der automatischen Sicherung. */
data class AutoBackupConfig(
    val folderUri: String? = null,
    val folderLabel: String? = null,
    val interval: BackupInterval = BackupInterval.DAILY,
    val keep: Int = AutoBackupPlanner.DEFAULT_KEEP,
    val lastSuccessMs: Long? = null,
    val lastError: String? = null,
    /** Nur Web: Bis dahin ruht die Erinnerung ([de.gymtracker.core.backup.BackupNag]). */
    val snoozedUntilMs: Long? = null,
    /** Nur Web: Der einmalige Hinweis nach dem ersten Training wurde gezeigt. */
    val introSeen: Boolean = false,
)

/**
 * Eigene Einstellungsdatei "autobackup". Bewusst NICHT Teil der Sicherung (BackupFormat.PREF_SCHEMA):
 * Der Ordner gehört zu diesem Gerät und dieser Installation, eine wiederhergestellte alte URI wäre wertlos.
 */
class AutoBackupStore(private val prefs: KeyValueStore) {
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
        snoozedUntilMs = if (prefs.contains(KEY_SNOOZE)) prefs.getLong(KEY_SNOOZE, 0L) else null,
        introSeen = prefs.getBoolean(KEY_INTRO, false),
    )

    private fun change(block: KeyValueStore.Editor.() -> Unit) {
        prefs.edit(block)
        state.value = read()
    }

    fun setFolder(uri: String?, label: String?) = change {
        if (uri == null) remove(KEY_URI) else putString(KEY_URI, uri)
        if (uri == null || label == null) remove(KEY_LABEL) else putString(KEY_LABEL, label)
        remove(KEY_ERROR)
    }

    fun setInterval(interval: BackupInterval) = change { putString(KEY_INTERVAL, interval.name) }

    fun setKeep(keep: Int) = change { putInt(KEY_KEEP, keep.coerceIn(AutoBackupPlanner.KEEP_RANGE)) }

    fun recordSuccess(nowMs: Long) = change { putLong(KEY_LAST_OK, nowMs); remove(KEY_ERROR); remove(KEY_SNOOZE) }

    fun snooze(untilMs: Long) = change { putLong(KEY_SNOOZE, untilMs) }

    fun markIntroSeen() = change { putBoolean(KEY_INTRO, true) }

    fun recordError(message: String) = change { putString(KEY_ERROR, message) }

    companion object {
        const val PREFS = "autobackup"
        private const val KEY_URI = "folderUri"
        private const val KEY_LABEL = "folderLabel"
        private const val KEY_INTERVAL = "interval"
        private const val KEY_KEEP = "keep"
        private const val KEY_LAST_OK = "lastSuccessMs"
        private const val KEY_ERROR = "lastError"
        private const val KEY_SNOOZE = "snoozedUntilMs"
        private const val KEY_INTRO = "introSeen"
    }
}
