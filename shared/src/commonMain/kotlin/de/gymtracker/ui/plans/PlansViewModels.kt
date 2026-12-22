package de.gymtracker.ui.plans

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgressionRule
import de.gymtracker.core.program.ProgramFile
import de.gymtracker.core.program.ProgramFileValidator
import de.gymtracker.core.program.ProgramTemplate
import de.gymtracker.core.program.SetScheme
import de.gymtracker.data.db.entity.ProgramDayEntity
import de.gymtracker.data.db.entity.ProgramEntity
import de.gymtracker.data.db.entity.ProgramFull
import de.gymtracker.data.program.ProgramJson
import de.gymtracker.data.repo.ImportException
import de.gymtracker.data.repo.ProgramRepository
import de.gymtracker.ui.common.PickedFile
import kotlin.time.Clock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek

@OptIn(ExperimentalCoroutinesApi::class)
class PlansViewModel(
    private val repo: ProgramRepository,
) : ViewModel() {

    val showArchived = MutableStateFlow(false)

    val programs: StateFlow<List<ProgramEntity>> = showArchived
        .flatMapLatest { repo.observePrograms(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Einmalige Rückmeldung (Import-Ergebnis, Fehler); wird von der UI angezeigt und geleert. */
    val message = MutableStateFlow<String?>(null)

    /** Plan der zum Speichern exportiert werden soll (nach Auswahl des Zielorts). */
    var pendingExportId: Long? = null

    fun create(name: String, goal: ProgramGoal, onCreated: (Long) -> Unit) {
        if (name.isBlank()) return
        viewModelScope.launch { onCreated(repo.createProgram(name, goal, Clock.System.now())) }
    }

    /** Legt einen Plan aus einer Vorlage an und öffnet ihn. Fehlende Übungen werden ausgelassen und gemeldet. */
    fun createFromTemplate(template: ProgramTemplate, includeDeload: Boolean, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val (id, skipped) = repo.createFromTemplate(template, includeDeload, Clock.System.now())
            message.value = if (skipped.isEmpty()) "Plan \"${template.name}\" angelegt"
            else "Plan angelegt, ${skipped.size} Übungen nicht gefunden und ausgelassen: ${skipped.joinToString(", ")}"
            onCreated(id)
        }
    }

    fun activate(id: Long) = viewModelScope.launch { repo.setActive(id) }
    fun setArchived(id: Long, archived: Boolean) = viewModelScope.launch { repo.setArchived(id, archived) }
    fun delete(id: Long) = viewModelScope.launch { repo.delete(id) }
    fun duplicate(program: ProgramEntity) = viewModelScope.launch {
        repo.duplicate(program.id, "${program.name} (Kopie)", Clock.System.now())
    }

    fun export(file: PickedFile) {
        val id = pendingExportId ?: return
        pendingExportId = null
        viewModelScope.launch {
            message.value = runCatching {
                if (file.writeText(ProgramJson.toJson(repo.export(id)))) "Plan exportiert" else null
            }.getOrElse { "Export fehlgeschlagen: ${it.message}" }
        }
    }

    /** Übergibt den Plan als .stickpump-Datei an das System-Teilen. */
    fun share(id: Long, send: (fileName: String, text: String) -> Unit) {
        viewModelScope.launch {
            runCatching { repo.export(id) }
                .onSuccess { send(PlanFiles.fileName(it.name), ProgramJson.toJson(it)) }
                .onFailure { message.value = "Teilen fehlgeschlagen: ${it.message}" }
        }
    }

    /** Plan aus der gewählten oder von außen geöffneten Datei, wartet in der Vorschau auf die Bestätigung. */
    val incoming = MutableStateFlow<ProgramFile?>(null)

    /** Liest und prüft die Datei, ohne etwas zu speichern. Fehler erscheinen als Meldung. */
    fun import(file: PickedFile) {
        viewModelScope.launch {
            try {
                val parsed = ProgramJson.fromJson(file.readText())
                val errors = ProgramFileValidator.validate(parsed)
                if (errors.isEmpty()) incoming.value = parsed
                else message.value = "Import nicht möglich:\n" + errors.take(5).joinToString("\n") { "• $it" }
            } catch (e: ProgramJson.ParseException) {
                message.value = e.message ?: "Ungültige Datei"
            } catch (e: Exception) {
                message.value = "Import fehlgeschlagen: ${e.message}"
            }
        }
    }

    fun dismissImport() { incoming.value = null }

    fun confirmImport() {
        val file = incoming.value ?: return
        incoming.value = null
        viewModelScope.launch {
            message.value = try {
                repo.import(file, Clock.System.now())
                "Plan importiert"
            } catch (e: ImportException) {
                "Import nicht möglich:\n" + e.errors.take(5).joinToString("\n") { "• $it" }
            } catch (e: ProgramJson.ParseException) {
                e.message ?: "Ungültige Datei"
            } catch (e: Exception) {
                "Import fehlgeschlagen: ${e.message}"
            }
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ProgramBuilderViewModel(
    savedState: SavedStateHandle,
    private val repo: ProgramRepository,
    private val weekdayStore: de.gymtracker.data.settings.WeekdayStore,
) : ViewModel() {
    private val programId: Long = checkNotNull(savedState["id"])

    /** Geplanter Wochentag je Tag-Position (eigene Zuordnung oder Standard). */
    val weekdayOverrides: StateFlow<Map<Int, DayOfWeek>> = weekdayStore.version
        .map { weekdayStore.overrides(programId) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, weekdayStore.overrides(programId))

    fun setWeekday(dayPosition: Int, day: DayOfWeek?) = weekdayStore.set(programId, dayPosition, day)

    val program: StateFlow<ProgramFull?> = repo.observeFull(programId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Index der angezeigten Woche (Position in der sortierten Wochenliste). */
    val selectedWeek = MutableStateFlow(0)

    /** Tag, zu dem gerade eine Übung aus der Auswahl hinzugefügt wird. */
    private var pendingDayId: Long? = null
    fun prepareAddExercise(dayId: Long) { pendingDayId = dayId }

    fun addPicked(exerciseId: Long) {
        val day = pendingDayId ?: return
        pendingDayId = null
        viewModelScope.launch {
            val goal = repo.getFull(programId)?.program?.goal ?: ProgramGoal.HYPERTROPHY
            repo.addExercise(day, exerciseId, goal)
        }
    }

    fun rename(name: String, goal: ProgramGoal, notes: String) {
        val p = program.value?.program ?: return
        if (name.isBlank()) return
        viewModelScope.launch { repo.updateProgram(p.copy(name = name.trim(), goal = goal, notes = notes)) }
    }

    fun addWeek(copyLast: Boolean) = viewModelScope.launch {
        repo.addWeek(programId, copyLast)
        selectedWeek.value = (repo.getFull(programId)?.weeks?.size ?: 1) - 1
    }

    fun toggleDeload() {
        val w = currentWeek()?.week ?: return
        viewModelScope.launch { repo.updateWeek(w.copy(isDeload = !w.isDeload)) }
    }

    fun deleteWeek() {
        val w = currentWeek()?.week ?: return
        viewModelScope.launch {
            if (repo.deleteWeek(programId, w.id)) selectedWeek.value = (selectedWeek.value - 1).coerceAtLeast(0)
        }
    }

    fun addDay() {
        val w = currentWeek()?.week ?: return
        val n = (currentWeek()?.days?.size ?: 0) + 1
        viewModelScope.launch { repo.addDay(w.id, "Tag $n") }
    }

    fun renameDay(day: ProgramDayEntity, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { repo.renameDay(day, name.trim()) }
    }

    fun deleteDay(day: ProgramDayEntity) = viewModelScope.launch { repo.deleteDay(day.weekId, day.id) }

    fun updateScheme(plannedExerciseId: Long, scheme: SetScheme, superset: Int?, notes: String) =
        viewModelScope.launch { repo.updateScheme(plannedExerciseId, scheme, superset, notes) }

    /** Setzt die Werte für alle Übungen des Plans oder nur der angezeigten Woche. */
    fun applySchemeToAll(scheme: SetScheme, onlyThisWeek: Boolean) = viewModelScope.launch {
        repo.applySchemeToAll(programId, if (onlyThisWeek) currentWeek()?.week?.id else null, scheme)
    }

    fun moveExercise(dayId: Long, id: Long, delta: Int) = viewModelScope.launch { repo.moveExercise(dayId, id, delta) }
    fun deleteExercise(dayId: Long, id: Long) = viewModelScope.launch { repo.deleteExercise(dayId, id) }

    private fun currentWeek() = program.value?.weeks?.sortedBy { it.week.weekIndex }
        ?.let { it.getOrNull(selectedWeek.value.coerceIn(0, it.lastIndex)) }
}

/** Dateiname und Zusammenfassung für den Austausch von Plänen (.stickpump enthält JSON). */
object PlanFiles {
    const val EXTENSION = "stickpump"

    fun fileName(planName: String): String =
        planName.filter { it.isLetterOrDigit() || it in " ._-" }.trim().ifBlank { "Plan" } + ".$EXTENSION"

    fun summary(file: ProgramFile): String {
        val days = file.weeks.maxOfOrNull { it.days.size } ?: 0
        val exercises = file.weeks.flatMap { it.days }.flatMap { it.exercises }.map { it.exercise.name }.distinct().size
        val weeks = file.weeks.size
        return "$weeks ${if (weeks == 1) "Woche" else "Wochen"} · bis zu $days ${if (days == 1) "Tag" else "Tage"} pro Woche · " +
            "$exercises ${if (exercises == 1) "Übung" else "Übungen"}"
    }
}
