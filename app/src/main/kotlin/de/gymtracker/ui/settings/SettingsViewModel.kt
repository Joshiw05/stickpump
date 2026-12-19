package de.gymtracker.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.stats.VolumeLandmarks
import de.gymtracker.data.backup.BackupException
import de.gymtracker.data.backup.BackupManager
import de.gymtracker.data.settings.AppSettings
import de.gymtracker.data.settings.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Zustand von Sicherung und Wiederherstellung für die Oberfläche. */
sealed interface BackupUi {
    data object Idle : BackupUi
    data object Working : BackupUi
    data class Done(val message: String) : BackupUi
    data class Failed(val message: String) : BackupUi

    /** Datenbank wurde ersetzt; die App muss neu starten. */
    data class Restored(val message: String) : BackupUi
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val store: SettingsStore,
    private val backup: BackupManager,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = store.settings
    val backupState = MutableStateFlow<BackupUi>(BackupUi.Idle)

    fun setUnit(unit: WeightUnit) = store.setUnit(unit)
    fun setRestSeconds(seconds: Int) = store.setRestSeconds(seconds)
    fun setShowRir(show: Boolean) = store.setShowRir(show)
    fun setShowRestTimes(show: Boolean) = store.setShowRestTimes(show)
    fun setWarmupRestSeconds(seconds: Int) = store.setWarmupRestSeconds(seconds)
    fun setSecondaryWeight(weight: Double) = store.setSecondaryWeight(weight)

    /** Gibt null bei Erfolg zurück, sonst die Fehlermeldung für das Eingabefeld. */
    fun setLandmarks(muscle: Muscle, mv: Double?, mev: Double?, mav: Double?, mrv: Double?): String? {
        if (mv == null || mev == null || mav == null || mrv == null) return "Bitte alle vier Werte als Zahl eingeben."
        if (listOf(mv, mev, mav, mrv).any { it < 0.0 || it > VolumeLandmarks.MAX_SETS }) return "Werte zwischen 0 und ${VolumeLandmarks.MAX_SETS.toInt()} Sätzen."
        if (!(mv <= mev && mev <= mav && mav <= mrv)) return "Die Werte müssen aufsteigend sein: MV ≤ MEV ≤ MAV ≤ MRV."
        store.setLandmarks(muscle, VolumeLandmarks(mv, mev, mav, mrv))
        return null
    }

    fun resetLandmarks(muscle: Muscle) = store.setLandmarks(muscle, VolumeLandmarks.defaults(muscle))
    fun resetAllLandmarks() = store.resetLandmarks()

    fun export(target: Uri) {
        backupState.value = BackupUi.Working
        viewModelScope.launch {
            backupState.value = try {
                val out = context.contentResolver.openOutputStream(target, "wt") ?: throw BackupException("Zieldatei konnte nicht geöffnet werden.")
                val info = backup.export(out)
                BackupUi.Done("Sicherung gespeichert (${info.bytes / 1024} KB).")
            } catch (e: BackupException) {
                BackupUi.Failed(e.message.orEmpty())
            } catch (e: Exception) {
                BackupUi.Failed("Sicherung fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun restore(source: Uri) {
        backupState.value = BackupUi.Working
        viewModelScope.launch {
            backupState.value = try {
                val input = context.contentResolver.openInputStream(source) ?: throw BackupException("Datei konnte nicht geöffnet werden.")
                val info = backup.restore(input)
                BackupUi.Restored(
                    "Daten wiederhergestellt" + info.createdAt.takeIf { it.isNotBlank() }?.let { " (Sicherung vom ${it.take(10)})" }.orEmpty() +
                        ". Der vorherige Stand liegt als before-restore.zip im App-Speicher. Die App startet jetzt neu.",
                )
            } catch (e: BackupException) {
                BackupUi.Failed(e.message.orEmpty())
            } catch (e: Exception) {
                BackupUi.Failed("Wiederherstellung fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun dismissBackupMessage() {
        if (backupState.value !is BackupUi.Restored && backupState.value !is BackupUi.Working) backupState.value = BackupUi.Idle
    }

    fun restartApp() = backup.restartApp()
}
