package de.gymtracker.ui.onboarding

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.program.ProgramTemplates
import de.gymtracker.core.stats.Sex
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.repo.ProgramRepository
import de.gymtracker.data.seed.ExerciseSeeder
import de.gymtracker.data.keyValueStore
import de.gymtracker.data.settings.InstallStore
import de.gymtracker.data.settings.OnboardingStore
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.data.settings.StartArea
import de.gymtracker.data.stats.ProfileStore
import de.gymtracker.ui.nutrition.AppPart
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OnboardingViewModelTest {
    private val viewModels = de.gymtracker.ui.OpenViewModels()
    private lateinit var ctx: Context
    private lateinit var db: GymDatabase
    private lateinit var programs: ProgramRepository
    private lateinit var profile: ProfileStore
    private lateinit var vm: OnboardingViewModel
    private lateinit var settings: SettingsStore

    @Before
    fun setUp() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        ctx = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(ctx, GymDatabase::class.java).allowMainThreadQueries().build()
        ExerciseSeeder(ctx, db, de.gymtracker.data.machines.MachineCatalog(ctx)).seedIfNeeded()
        programs = ProgramRepository(db)
        profile = ProfileStore(ctx)
        ctx.getSharedPreferences(SettingsStore.PREFS, 0).edit().clear().commit()
        settings = SettingsStore(ctx)
        vm = OnboardingViewModel(OnboardingStore(ctx), programs, profile, settings).also(viewModels::add)
        de.gymtracker.AppState.openProgramRequest.value = null
    }

    @After
    fun tearDown() {
        viewModels.close()
        db.close()
        Dispatchers.resetMain()
    }

    private suspend fun created(): PlanState.Created = vm.plan.first { it is PlanState.Created || it is PlanState.Failed }.let {
        it as? PlanState.Created ?: error((it as PlanState.Failed).message)
    }

    @Test
    fun sexChoiceIsStoredInProfile() {
        vm.setSex(Sex.FEMALE)
        assertEquals(Sex.FEMALE, profile.sex)
    }

    @Test
    fun onlyNutritionBecomesTheStartArea() {
        vm.finish()
        assertEquals(StartArea.WORKOUT, settings.current.startArea)
        vm.togglePart(AppPart.WORKOUT)
        vm.finish()
        assertEquals(StartArea.NUTRITION, SettingsStore(ctx).current.startArea)
    }

    @Test
    fun templateModeNeedsTemplateAndActivatesIt() = runTest {
        vm.update { it.copy(mode = PlanMode.TEMPLATE) }
        assertFalse(vm.form.value.ready)
        val t = ProgramTemplates.ALL.first()
        vm.update { it.copy(templateId = t.id) }
        vm.createPlan()
        val c = created()
        assertEquals(t.name, c.name)
        assertTrue(programs.getFull(c.programId)!!.program.isActive)
        assertFalse(c.openBuilder)
    }

    @Test
    fun customModeCreatesEmptyPlanAndOpensEditorAfterFinish() = runTest {
        vm.update { it.copy(mode = PlanMode.CUSTOM) }
        vm.createPlan()
        val c = created()
        assertTrue(c.openBuilder)
        assertTrue(programs.getFull(c.programId)!!.program.isActive)
        vm.finish()
        assertEquals(c.programId, de.gymtracker.AppState.openProgramRequest.value)
    }

    @Test
    fun generateModeUsesOptionalFocusCappedAtSix() = runTest {
        val seven = setOf(Muscle.BICEPS, Muscle.CHEST, Muscle.LATS, Muscle.QUADS, Muscle.TRICEPS, Muscle.GLUTES, Muscle.CALVES)
        vm.update { it.copy(mode = PlanMode.GENERATE, focus = seven) }
        assertEquals(6, vm.form.value.focus.size)
        vm.createPlan()
        val c = created()
        assertEquals(6, programs.getFull(c.programId)!!.focus.size)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OnboardingGateTest {
    private val viewModels = de.gymtracker.ui.OpenViewModels()
    private lateinit var ctx: Context
    private lateinit var db: GymDatabase

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        ctx = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(ctx, GymDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        viewModels.close()
        db.close()
        Dispatchers.resetMain()
    }

    private fun gate() = OnboardingGateViewModel(
        OnboardingStore(ctx), install(), db.sessionDao(), db.programDao(), db, wipe = ::wipe,
    ).also(viewModels::add)

    private fun install() = InstallStore(ctx.keyValueStore(InstallStore.PREFS), freshInstall = true)

    private fun wipe() {
        db.clearAllTables()
        ctx.getSharedPreferences(OnboardingStore.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun restoredDataOnFreshInstallAsksBeforeImport() = runTest {
        ProgramRepository(db).createProgram("Alt", de.gymtracker.core.model.ProgramGoal.HYPERTROPHY, Instant.fromEpochMilliseconds(0))
        OnboardingStore(ctx).markDone() // wiederhergestellt: auch das Onboarding-Flag kommt aus der Sicherung
        val g = gate()
        val r = g.restored.first { it != null }!!
        assertEquals(1, r.programs)
        assertEquals(null, g.needed.value)
        g.keepRestored()
        assertEquals(false, g.needed.value)
        // Health-Connect-Zustimmung reist nicht mit der Sicherung: Schritt kommt, bis er erledigt ist
        assertEquals(true, g.healthNeeded.value)
        // Zweiter Start: Installation bekannt, kein Dialog mehr, Health-Schritt weiterhin offen
        val again = gate()
        assertEquals(false, again.needed.value)
        assertEquals(null, again.restored.value)
        assertEquals(true, again.healthNeeded.value)
        again.healthDone()
        assertEquals(false, gate().healthNeeded.value)
    }

    @Test
    fun restoreInOnboardingRequiresHealthConsentAfterRestart() = runTest {
        // Wie nach "Letzte Sicherung laden": Daten da, Merker gesetzt, App neu gestartet
        install().markKnown()
        ProgramRepository(db).createProgram("Alt", de.gymtracker.core.model.ProgramGoal.HYPERTROPHY, Instant.fromEpochMilliseconds(0))
        install().setHealthConsentPending(true)
        val g = gate()
        g.needed.first { it != null }
        assertEquals(false, g.needed.value)
        assertEquals(true, g.healthNeeded.value)
    }

    @Test
    fun startFreshWipesDataButKeepsInstallMarker() = runTest {
        ProgramRepository(db).createProgram("Alt", de.gymtracker.core.model.ProgramGoal.HYPERTROPHY, Instant.fromEpochMilliseconds(0))
        val g = gate()
        g.restored.first { it != null }
        val wiped = kotlinx.coroutines.CompletableDeferred<Unit>()
        g.startFresh { wiped.complete(Unit) }
        wiped.await()
        assertEquals(0, db.programDao().programCount())
        assertFalse(OnboardingStore(ctx).done)
        assertTrue(install().known)
    }

    @Test
    fun emptyFreshInstallShowsOnboarding() = runTest {
        val g = gate()
        assertEquals(true, g.needed.first { it != null })
        assertEquals(null, g.restored.value)
    }
}
