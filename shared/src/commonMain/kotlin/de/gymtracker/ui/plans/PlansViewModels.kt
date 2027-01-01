package de.gymtracker.ui.plans

import de.gymtracker.core.program.WeekdaySchedule
import de.gymtracker.data.settings.WeekdayStore
import de.gymtracker.core.i18n.tr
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
    private val weekdayStore: WeekdayStore,
) : ViewModel() {

    /** Trainingstage der ersten Planwoche, für die Wochenleiste der Plankarte. */
    suspend fun trainingDays(programId: Long): Set<DayOfWeek> {
        val week = repo.getFull(programId)?.weeks?.minByOrNull { it.week.weekIndex } ?: return emptySet()
        return WeekdaySchedule.assignNamed(week.days.sortedBy { it.day.dayIndex }.map { it.day.name }, weekdayStore.overrides(programId)).flatten().toSet()
    }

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
            message.value = if (skipped.isEmpty()) tr("Plan \"${template.name}\" angelegt", "Plan \"${template.name}\" created")
            else tr("Plan angelegt, ${skipped.size} Übungen nicht gefunden und ausgelassen: ${skipped.joinToString(", ")}", "Plan created, ${skipped.size} exercises not found and left out: ${skipped.joinToString(", ")}")
            onCreated(id)
        }
    }

    fun activate(id: Long) = viewModelScope.launch { repo.setActive(id) }
    fun setArchived(id: Long, archived: Boolean) = viewModelScope.launch { repo.setArchived(id, archived) }
    fun delete(id: Long) = viewModelScope.launch { repo.delete(id) }
    fun duplicate(program: ProgramEntity) = viewModelScope.launch {
        repo.duplicate(program.id, tr("${program.name} (Kopie)", "${program.name} (copy)"), Clock.System.now())
    }

    fun export(file: PickedFile) {
        val id = pendingExportId ?: return
        pendingExportId = null
        viewModelScope.launch {
            message.value = runCatching {
                if (file.writeText(ProgramJson.toJson(repo.export(id)))) tr("Plan exportiert", "Plan exported") else null
            }.getOrElse { tr("Export fehlgeschlagen: ${it.message}", "Export failed: ${it.message}") }
        }
    }

    /** Übergibt den Plan als .stickpump-Datei an das System-Teilen. */
    fun share(id: Long, send: (fileName: String, text: String) -> Unit) {
        viewModelScope.launch {
            runCatching { repo.export(id).let { send(PlanFiles.fileName(it.name), ProgramJson.toJson(it)) } }
                .onFailure { message.value = tr("Teilen fehlgeschlagen: ${it.message}", "Sharing failed: ${it.message}") }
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
                else message.value = tr("Import nicht möglich:\n", "Import not possible:\n") + errors.take(5).joinToString("\n") { "• $it" }
            } catch (e: ProgramJson.ParseException) {
                message.value = e.message ?: tr("Ungültige Datei", "Invalid file")
            } catch (e: Exception) {
                message.value = tr("Import fehlgeschlagen: ${e.message}", "Import failed: ${e.message}")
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
                tr("Plan importiert", "Plan imported")
            } catch (e: ImportException) {
                tr("Import nicht möglich:\n", "Import not possible:\n") + e.errors.take(5).joinToString("\n") { "• $it" }
            } catch (e: ProgramJson.ParseException) {
                e.message ?: tr("Ungültige Datei", "Invalid file")
            } catch (e: Exception) {
                tr("Import fehlgeschlagen: ${e.message}", "Import failed: ${e.message}")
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

    /** Eigene Wochentage je Tag-Position. */
    val weekdayOverrides: StateFlow<Map<Int, Set<DayOfWeek>>> = weekdayStore.version
        .map { weekdayStore.overrides(programId) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, weekdayStore.overrides(programId))

    /** Leer = wieder Standard. */
    fun setWeekdays(dayPosition: Int, days: Set<DayOfWeek>) = weekdayStore.set(programId, dayPosition, days)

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

    fun duplicateDay(day: de.gymtracker.data.db.entity.ProgramDayWithExercises) {
        val w = currentWeek()?.week ?: return
        val name = tr("${day.day.name} (Kopie)", "${day.day.name} (copy)")
        viewModelScope.launch { repo.duplicateDay(w.id, day, name) }
    }

    fun addDay() {
        val w = currentWeek()?.week ?: return
        val n = (currentWeek()?.days?.size ?: 0) + 1
        viewModelScope.launch { repo.addDay(w.id, tr("Tag $n", "Day $n")) }
    }

    fun renameDay(day: ProgramDayEntity, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { repo.renameDay(day, name.trim()) }
    }

    fun moveDay(id: Long, delta: Int) {
        val w = currentWeek()?.week ?: return
        viewModelScope.launch { repo.moveDay(w.id, id, delta) }
    }

    fun deleteDay(day: ProgramDayEntity) = viewModelScope.launch {
        val before = repo.getFull(programId)?.weeks?.singleOrNull()?.days?.sortedBy { it.day.dayIndex }?.map { it.day }
        repo.deleteDay(day.weekId, day.id)
        // Eigene Wochentage hängen an der Position: Die übrigen Tage behalten ihre Wochentage.
        // shortcut: nur bei Plänen mit einer Woche, denn die Zuordnung gilt für alle Wochen; ändern, wenn sie je Woche gespeichert wird.
        val own = weekdayStore.overrides(programId)
        if (before == null || own.isEmpty()) return@launch
        val kept = WeekdaySchedule.assignNamed(before.map { it.name }, own).filterIndexed { i, _ -> before[i].id != day.id }
        before.indices.forEach { setWeekdays(it, kept.getOrElse(it) { emptySet() }) }
    }

    fun updateScheme(plannedExerciseId: Long, scheme: SetScheme, superset: Int?, notes: String) =
        viewModelScope.launch { repo.updateScheme(plannedExerciseId, scheme, superset, notes) }

    fun updateCardio(plannedExerciseId: Long, minutes: Int, notes: String) =
        viewModelScope.launch { repo.updateCardio(plannedExerciseId, minutes, notes) }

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
        planName.filter { it.isLetterOrDigit() || it in " ._-" }.trim().ifBlank { tr("Plan", "Plan") } + ".$EXTENSION"

    fun summary(file: ProgramFile): String {
        val days = file.weeks.maxOfOrNull { it.days.size } ?: 0
        val exercises = file.weeks.flatMap { it.days }.flatMap { it.exercises }.map { it.exercise.name }.distinct().size
        val weeks = file.weeks.size
        return tr(
            "$weeks ${if (weeks == 1) "Woche" else "Wochen"} · bis zu $days ${if (days == 1) "Tag" else "Tage"} pro Woche · " +
                "$exercises ${if (exercises == 1) "Übung" else "Übungen"}",
            "$weeks ${if (weeks == 1) "week" else "weeks"} · up to $days ${if (days == 1) "day" else "days"} per week · " +
                "$exercises ${if (exercises == 1) "exercise" else "exercises"}",
        )
    }
}
