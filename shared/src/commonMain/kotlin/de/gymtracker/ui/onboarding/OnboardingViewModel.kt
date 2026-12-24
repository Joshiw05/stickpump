package de.gymtracker.ui.onboarding

import de.gymtracker.core.i18n.tr
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.generator.Experience
import de.gymtracker.core.generator.GeneratorInput
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.data.repo.ProgramRepository
import de.gymtracker.data.settings.OnboardingStore
import de.gymtracker.ui.nutrition.AppPart
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Ergebnis der Verbindung mit dem Gesundheitsdienst des Geräts. */
data class HealthSetupResult(
    /** Der Dienst ist installiert und nutzbar. */
    val available: Boolean,
    /** Körperdaten dürfen gelesen werden (Sync wurde gestartet). */
    val readGranted: Boolean,
    /** Trainings dürfen geschrieben werden (Schalter wurde eingeschaltet). */
    val writeGranted: Boolean,
)

/** Wie der erste Plan entsteht: fertige Vorlage, selbst bauen oder generieren lassen. */
enum class PlanMode(val label: String, val description: String) {
    TEMPLATE(tr("Vorlage", "Template"), tr("Einen fertigen Plan übernehmen.", "Use a ready-made plan.")),
    CUSTOM(tr("Selbst bauen", "Build it yourself"), tr("Leeren Plan anlegen und nach der Einrichtung selbst mit Übungen füllen.", "Create an empty plan and fill it with exercises yourself after setup.")),
    GENERATE(tr("Generieren", "Generate"), tr("Die App stellt aus deinen Angaben einen Plan zusammen.", "The app puts a plan together from your answers.")),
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

class OnboardingViewModel(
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
                        val t = de.gymtracker.core.program.ProgramTemplates.byId(f.templateId ?: "") ?: error(tr("Keine Vorlage gewählt", "No template chosen"))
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
                PlanState.Failed(tr("Plan konnte nicht erstellt werden: ${e.message ?: e::class.simpleName}", "Could not create the plan: ${e.message ?: e::class.simpleName}"))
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
        val CUSTOM_NAME: String get() = tr("Mein Plan", "My plan")
    }
}

