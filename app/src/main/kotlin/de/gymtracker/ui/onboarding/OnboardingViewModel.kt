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
import de.gymtracker.ui.settings.HealthSetupResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/** Eingaben für den Plan im Onboarding. */
data class OnboardingPlanForm(
    val experience: Experience = Experience.BEGINNER,
    val goal: ProgramGoal = ProgramGoal.HYPERTROPHY,
    val days: Int = 3,
    val minutes: Int = 60,
) {
    fun toInput() = GeneratorInput(goal, days, minutes, weeks = WEEKS, deload = false, experience = experience)

    companion object {
        const val WEEKS = 6
    }
}

sealed interface PlanState {
    data object Idle : PlanState
    data object Busy : PlanState
    data class Created(val programId: Long, val name: String) : PlanState
    data class Failed(val message: String) : PlanState
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val store: OnboardingStore,
    private val programs: ProgramRepository,
) : ViewModel() {
    private val _form = MutableStateFlow(OnboardingPlanForm())
    val form: StateFlow<OnboardingPlanForm> = _form.asStateFlow()
    private val _plan = MutableStateFlow<PlanState>(PlanState.Idle)
    val plan: StateFlow<PlanState> = _plan.asStateFlow()
    private val _health = MutableStateFlow<HealthSetupResult?>(null)
    val health: StateFlow<HealthSetupResult?> = _health.asStateFlow()

    fun update(change: (OnboardingPlanForm) -> OnboardingPlanForm) {
        _form.value = change(_form.value)
        // Neue Angaben: ein bereits erstellter Plan bleibt, der Knopf erstellt bei Bedarf einen weiteren.
        if (_plan.value is PlanState.Failed) _plan.value = PlanState.Idle
    }

    fun createPlan() {
        if (_plan.value == PlanState.Busy) return
        _plan.value = PlanState.Busy
        viewModelScope.launch {
            _plan.value = try {
                val (id, plan) = programs.generate(_form.value.toInput(), null, activate = true, now = Instant.now())
                PlanState.Created(id, plan.name)
            } catch (e: Exception) {
                PlanState.Failed("Plan konnte nicht erstellt werden: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun onHealthResult(result: HealthSetupResult) {
        _health.value = result
    }

    fun finish() = store.markDone()
}

/** Entscheidet beim Start, ob das Onboarding gezeigt wird. Bestehende Nutzer mit Daten sehen es nie. */
@HiltViewModel
class OnboardingGateViewModel @Inject constructor(
    private val store: OnboardingStore,
    private val sessions: SessionDao,
    private val programDao: ProgramDao,
) : ViewModel() {
    private val _needed = MutableStateFlow<Boolean?>(if (store.done) false else null)
    val needed: StateFlow<Boolean?> = _needed.asStateFlow()

    init {
        if (_needed.value == null) {
            viewModelScope.launch {
                val hasData = runCatching { sessions.sessionCount() > 0 || programDao.programCount() > 0 }.getOrDefault(false)
                if (hasData) store.markDone()
                _needed.value = !hasData
            }
        }
    }

    fun finished() {
        store.markDone()
        _needed.value = false
    }
}
