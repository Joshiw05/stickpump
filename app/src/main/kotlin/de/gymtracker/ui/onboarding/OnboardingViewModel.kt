package de.gymtracker.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.gymtracker.core.generator.Experience
import de.gymtracker.core.generator.GeneratorInput
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.data.db.dao.ProgramDao
import de.gymtracker.data.db.dao.SessionDao
import de.gymtracker.data.repo.ProgramRepository
import de.gymtracker.data.settings.OnboardingStore
import de.gymtracker.ui.nutrition.AppPart
import de.gymtracker.ui.settings.HealthSetupResult
import javax.inject.Inject
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Wie der erste Plan entsteht: fertige Vorlage, selbst bauen oder generieren lassen. */
enum class PlanMode(val label: String, val description: String) {
    TEMPLATE("Vorlage", "Einen fertigen Plan übernehmen."),
    CUSTOM("Selbst bauen", "Leeren Plan anlegen und nach der Einrichtung selbst mit Übungen füllen."),
    GENERATE("Generieren", "Die App stellt aus deinen Angaben einen Plan zusammen."),
}

/** Eingaben für den Plan im Onboarding. */
data class OnboardingPlanForm(
    val mode: PlanMode = PlanMode.GENERATE,
    val templateId: String? = null,
    val experience: Experience = Experience.BEGINNER,
    val goal: ProgramGoal = ProgramGoal.HYPERTROPHY,
    val days: Int = 3,
    val minutes: Int = 60,
    /** Optional, höchstens [MAX_FOCUS] Muskeln, die etwas mehr Volumen bekommen. */
    val focus: Set<de.gymtracker.core.model.Muscle> = emptySet(),
) {
    fun toInput() = GeneratorInput(goal, days, minutes, weeks = WEEKS, deload = false, focus = focus, experience = experience)

    /** Plan anlegbar? Bei Vorlage muss eine gewählt sein. */
    val ready: Boolean get() = mode != PlanMode.TEMPLATE || templateId != null

    companion object {
        const val WEEKS = 6
        const val MAX_FOCUS = 3
    }
}

sealed interface PlanState {
    data object Idle : PlanState
    data object Busy : PlanState
    data class Created(val programId: Long, val name: String, val openBuilder: Boolean = false) : PlanState
    data class Failed(val message: String) : PlanState
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val store: OnboardingStore,
    private val programs: ProgramRepository,
    private val profile: de.gymtracker.data.stats.ProfileStore,
    private val settings: de.gymtracker.data.settings.SettingsStore,
) : ViewModel() {
    private val _parts = MutableStateFlow(AppPart.entries.toSet())
    /** App-Teile, die jetzt eingerichtet werden. */
    val parts: StateFlow<Set<AppPart>> = _parts.asStateFlow()

    fun togglePart(part: AppPart) {
        _parts.value = OnboardingFlow.toggle(_parts.value, part)
    }

    private val _sex = MutableStateFlow<de.gymtracker.core.stats.Sex?>(null)
    /** Auswahl Mann/Frau; null = noch nicht gewählt (Standard bleibt Mann). */
    val sex: StateFlow<de.gymtracker.core.stats.Sex?> = _sex.asStateFlow()

    fun setSex(value: de.gymtracker.core.stats.Sex) {
        profile.sex = value
        _sex.value = value
    }

    private val _form = MutableStateFlow(OnboardingPlanForm())
    val form: StateFlow<OnboardingPlanForm> = _form.asStateFlow()
    private val _plan = MutableStateFlow<PlanState>(PlanState.Idle)
    val plan: StateFlow<PlanState> = _plan.asStateFlow()
    private val _health = MutableStateFlow<HealthSetupResult?>(null)
    val health: StateFlow<HealthSetupResult?> = _health.asStateFlow()

    fun update(change: (OnboardingPlanForm) -> OnboardingPlanForm) {
        _form.value = change(_form.value).let { f -> f.copy(focus = f.focus.take(OnboardingPlanForm.MAX_FOCUS).toSet()) }
        // Neue Angaben: ein bereits erstellter Plan bleibt, der Knopf erstellt bei Bedarf einen weiteren.
        if (_plan.value is PlanState.Failed) _plan.value = PlanState.Idle
    }

    fun createPlan() {
        if (_plan.value == PlanState.Busy) return
        _plan.value = PlanState.Busy
        viewModelScope.launch {
            val f = _form.value
            val now = Clock.System.now()
            _plan.value = try {
                when (f.mode) {
                    PlanMode.GENERATE -> {
                        val (id, plan) = programs.generate(f.toInput(), null, activate = true, now = now)
                        PlanState.Created(id, plan.name)
                    }
                    PlanMode.TEMPLATE -> {
                        val t = de.gymtracker.core.program.ProgramTemplates.byId(f.templateId ?: "") ?: error("Keine Vorlage gewählt")
                        val (id, _) = programs.createFromTemplate(t, includeDeload = false, now = now)
                        programs.setActive(id)
                        PlanState.Created(id, t.name)
                    }
                    PlanMode.CUSTOM -> {
                        val id = programs.createProgram(CUSTOM_NAME, f.goal, now)
                        programs.setActive(id)
                        PlanState.Created(id, CUSTOM_NAME, openBuilder = true)
                    }
                }
            } catch (e: Exception) {
                PlanState.Failed("Plan konnte nicht erstellt werden: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun onHealthResult(result: HealthSetupResult) {
        _health.value = result
    }

    /** Schließt ab; ein selbst zu bauender Plan wird danach direkt im Plan-Editor geöffnet. */
    fun finish() {
        store.markDone()
        // Wer nur die Ernährung nutzt, soll auch dort landen.
        if (AppPart.WORKOUT !in _parts.value) settings.setStartArea(de.gymtracker.data.settings.StartArea.NUTRITION)
        (_plan.value as? PlanState.Created)?.takeIf { it.openBuilder }?.let { de.gymtracker.AppState.openProgramRequest.value = it.programId }
    }

    companion object {
        const val CUSTOM_NAME = "Mein Plan"
    }
}

/** Aus dem Google-Konto wiederhergestellte Daten, die beim ersten Start gefunden wurden. */
data class RestoredData(val sessions: Int, val programs: Int)

/**
 * Entscheidet beim Start, ob das Onboarding gezeigt wird. Bestehende Nutzer mit Daten sehen es nie.
 * Nach einer Neuinstallation mit Daten aus der Android-Sicherung (Google-Konto) wird erst gefragt,
 * ob sie übernommen werden sollen.
 */
@HiltViewModel
class OnboardingGateViewModel @Inject constructor(
    private val store: OnboardingStore,
    private val install: de.gymtracker.data.settings.InstallStore,
    private val sessions: SessionDao,
    private val programDao: ProgramDao,
    private val db: de.gymtracker.data.db.GymDatabase,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) : ViewModel() {
    private val _needed = MutableStateFlow<Boolean?>(null)
    val needed: StateFlow<Boolean?> = _needed.asStateFlow()
    private val _healthNeeded = MutableStateFlow(install.healthConsentPending)
    /** Nach einer Wiederherstellung: Health-Connect-Zustimmung einholen, bevor die App startet (nicht überspringbar). */
    val healthNeeded: StateFlow<Boolean> = _healthNeeded.asStateFlow()

    fun healthDone() {
        install.setHealthConsentPending(false)
        _healthNeeded.value = false
    }

    private val _restored = MutableStateFlow<RestoredData?>(null)
    /** Gesetzt, solange der Import-Dialog offen ist. */
    val restored: StateFlow<RestoredData?> = _restored.asStateFlow()

    init {
        val firstRun = !install.known
        val fresh = firstRun && install.freshInstall
        if (firstRun) install.markKnown()
        if (!fresh && store.done) {
            _needed.value = false
        } else {
            viewModelScope.launch {
                val s = runCatching { sessions.sessionCount() }.getOrDefault(0)
                val p = runCatching { programDao.programCount() }.getOrDefault(0)
                val n = runCatching { db.nutritionDao().latestTarget() != null }.getOrDefault(false)
                val hasData = s > 0 || p > 0 || n
                when {
                    fresh && hasData -> _restored.value = RestoredData(s, p)
                    hasData -> { store.markDone(); _needed.value = false }
                    else -> _needed.value = !store.done
                }
            }
        }
    }

    /** "Übernehmen": wiederhergestellte Daten behalten, Onboarding überspringen. */
    fun keepRestored() {
        store.markDone()
        install.setHealthConsentPending(true)
        _healthNeeded.value = true
        _restored.value = null
        _needed.value = false
    }

    /**
     * "Neu beginnen": löscht die wiederhergestellten Daten (Datenbank und Einstellungen, außer dem Installationsmerker)
     * und meldet sich danach; die App startet dann neu, damit alle Speicher leer geladen werden und der Katalog neu entsteht.
     */
    fun startFresh(onWiped: () -> Unit) {
        viewModelScope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                db.clearAllTables()
                val dir = java.io.File(context.applicationInfo.dataDir, "shared_prefs")
                dir.listFiles()?.map { it.name.removeSuffix(".xml") }
                    ?.filter { it != de.gymtracker.data.settings.InstallStore.PREFS }
                    ?.forEach { context.getSharedPreferences(it, android.content.Context.MODE_PRIVATE).edit().clear().commit() }
            }
            _restored.value = null
            onWiped()
        }
    }

    fun finished() {
        store.markDone()
        _needed.value = false
    }
}
