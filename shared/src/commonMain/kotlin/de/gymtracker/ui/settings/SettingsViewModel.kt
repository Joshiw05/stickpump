package de.gymtracker.ui.settings

import de.gymtracker.core.i18n.localDecimal
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.stats.VolumeLandmarks
import de.gymtracker.data.backup.BackupException
import de.gymtracker.data.backup.BackupService
import de.gymtracker.ui.common.PickedFile
import de.gymtracker.core.io.CsvFormatException
import de.gymtracker.data.io.CsvImportSummary
import de.gymtracker.data.io.WorkoutCsvRepository
import de.gymtracker.data.settings.AppSettings
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.data.settings.StartArea
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.ui.nutrition.nutritionLabel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Zustand von Sicherung und Wiederherstellung für die Oberfläche. */
sealed interface BackupUi {
    data object Idle : BackupUi
    data object Working : BackupUi
    data class Done(val message: String, val title: String = "Sicherung") : BackupUi
    data class Failed(val message: String) : BackupUi

    /** Datenbank wurde ersetzt; die App muss neu starten. */
    data class Restored(val message: String) : BackupUi
}

class SettingsViewModel(
    private val store: SettingsStore,
    private val backup: BackupService,
    private val csv: WorkoutCsvRepository,
    nutrition: de.gymtracker.data.nutrition.NutritionRepository,
    foods: de.gymtracker.data.nutrition.FoodRepository,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = store.settings
    val backupState = MutableStateFlow<BackupUi>(BackupUi.Idle)

    /** Angaben der Ernährung in einer Zeile, null = noch nicht eingerichtet. */
    val nutritionSummary: StateFlow<String?> = nutrition.observeTarget().map { t ->
        val d = nutrition.setupDraft()
        val height = d.heightCm
        if (t == null || height == null) null
        else "${t.goal.nutritionLabel} · ${NumberInput.formatWeight(height).localDecimal()} cm · ${d.activity.label}"
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Anzahl eigener Lebensmittel, null = noch nicht geladen. */
    val customFoodCount: StateFlow<Int?> = foods.observeCustom().map { it.size }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val chosenLanguage: de.gymtracker.core.i18n.AppLanguage? get() = store.chosenLanguage
    fun setLanguage(language: de.gymtracker.core.i18n.AppLanguage) = store.setLanguage(language)
    fun setStartArea(area: StartArea) = store.setStartArea(area)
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

    fun export(target: PickedFile) {
        backupState.value = BackupUi.Working
        viewModelScope.launch {
            backupState.value = try {
                backup.export(target)?.let { BackupUi.Done("Sicherung gespeichert (${it.bytes / 1024} KB).") } ?: BackupUi.Idle
            } catch (e: BackupException) {
                BackupUi.Failed(e.message.orEmpty())
            } catch (e: Exception) {
                BackupUi.Failed("Sicherung fehlgeschlagen: ${e.message ?: e::class.simpleName}")
            }
        }
    }

    fun restore(source: PickedFile) {
        backupState.value = BackupUi.Working
        viewModelScope.launch {
            backupState.value = try {
                val info = backup.restore(source)
                BackupUi.Restored(
                    "Daten wiederhergestellt" + info.createdAt.takeIf { it.isNotBlank() }?.let { " (Sicherung vom ${it.take(10)})" }.orEmpty() +
                        ". Der vorherige Stand liegt als before-restore.zip im App-Speicher. Die App startet jetzt neu.",
                )
            } catch (e: BackupException) {
                BackupUi.Failed(e.message.orEmpty())
            } catch (e: Exception) {
                BackupUi.Failed("Wiederherstellung fehlgeschlagen: ${e.message ?: e::class.simpleName}")
            }
        }
    }

    fun dismissBackupMessage() {
        if (backupState.value !is BackupUi.Restored && backupState.value !is BackupUi.Working) backupState.value = BackupUi.Idle
    }

    fun restartApp() { backup.restartApp() }

    // CSV-Export und Import (Strong, Hevy)

    fun exportCsv(target: PickedFile) {
        backupState.value = BackupUi.Working
        viewModelScope.launch {
            backupState.value = try {
                val export = csv.exportCsv()
                if (!target.writeText(export.text)) BackupUi.Idle
                else BackupUi.Done("Verlauf als CSV gespeichert (${export.sets} Sätze).", title = "CSV-Export")
            } catch (e: BackupException) {
                BackupUi.Failed(e.message.orEmpty())
            } catch (e: Exception) {
                BackupUi.Failed("CSV-Export fehlgeschlagen: ${e.message ?: e::class.simpleName}")
            }
        }
    }

    fun importCsv(source: PickedFile) {
        backupState.value = BackupUi.Working
        viewModelScope.launch {
            backupState.value = try {
                val text = source.readText()
                BackupUi.Done(csvSummaryText(csv.importCsv(text, store.current.unit)), title = "CSV-Import")
            } catch (e: CsvFormatException) {
                BackupUi.Failed(e.message.orEmpty())
            } catch (e: BackupException) {
                BackupUi.Failed(e.message.orEmpty())
            } catch (e: Exception) {
                BackupUi.Failed("CSV-Import fehlgeschlagen: ${e.message ?: e::class.simpleName}")
            }
        }
    }
}

/** Zusammenfassung nach dem CSV-Import (Trainings, Sätze, neue Übungen). */
fun csvSummaryText(r: CsvImportSummary): String = buildString {
    append("Aus ${r.source} importiert: ${r.workouts} Trainings, ${r.sets} Sätze.")
    if (r.newExercises.isNotEmpty()) {
        append("\n\n${r.newExercises.size} neue eigene Übungen: ")
        append(r.newExercises.take(MAX_LISTED).joinToString(", "))
        if (r.newExercises.size > MAX_LISTED) append(" und ${r.newExercises.size - MAX_LISTED} weitere")
        append(". Muskeln kannst du in den Übungsdetails ergänzen.")
    } else {
        append("\n\nAlle Übungen wurden vorhandenen Übungen zugeordnet.")
    }
    if (r.duplicates > 0) append("\n\n${r.duplicates} Trainings waren schon vorhanden und wurden übersprungen.")
    if (r.skippedRows > 0) append("\n\n${r.skippedRows} Zeilen ohne Kraftsatz (Cardio, Zeit, Pausen) wurden ausgelassen.")
    r.assumedUnit?.let { append("\n\nDie Datei enthält keine Einheit; Gewichte wurden als ${it.symbol} gelesen (Einstellung \"Einheit\").") }
}

private const val MAX_LISTED = 8
