package de.gymtracker

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.runComposeUiTest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import de.gymtracker.data.AssetSource
import de.gymtracker.data.Haptics
import de.gymtracker.data.RestNotifier
import de.gymtracker.core.health.BodyMetricSample
import de.gymtracker.data.backup.BackupScheduler
import de.gymtracker.data.backup.BackupService
import de.gymtracker.data.health.HcAvailability
import de.gymtracker.data.health.HealthGateway
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.keyValueStore
import de.gymtracker.data.nutrition.openFoodDatabase
import de.gymtracker.core.release.SigningPeriod
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.data.program.ProgramJson
import de.gymtracker.data.readText
import de.gymtracker.data.update.SigningStore
import de.gymtracker.ui.AppRoot
import de.gymtracker.ui.common.PickedFile
import de.gymtracker.ui.nutrition.AppPart
import de.gymtracker.ui.nutrition.AppParts
import de.gymtracker.ui.onboarding.OnboardingScreen
import de.gymtracker.ui.training.WorkoutBanner
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.runBlocking
import platform.CoreFoundation.CFRunLoopRunInMode
import platform.CoreFoundation.kCFRunLoopDefaultMode
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TimeSource

/** Bedient die echte Oberfläche im iOS-Simulator, Gegenstück zum `NutritionFlowTest` unter Android. */
@OptIn(ExperimentalTestApi::class, ExperimentalForeignApi::class)
class AppFlowTest {
    /**
     * Die Tests suchen deutsche Texte, der Simulator steht aber auf Englisch. Deshalb Deutsch festlegen: für die App-Texte
     * ([AppLocale]) und für die Ressourcen, die iOS über "AppleLanguages" bestimmt (wie in `applyLanguage` der App).
     */
    @BeforeTest
    fun german() {
        de.gymtracker.core.i18n.AppLocale.language = de.gymtracker.core.i18n.AppLanguage.DE
        platform.Foundation.NSUserDefaults.standardUserDefaults.setObject(listOf("de"), "AppleLanguages")
    }

    private class TestGraph(signingEnds: Instant? = null) : AppGraph() {
        private val folder = NSProcessInfo.processInfo.environment["ASSETS"] as String
        private val run = NSUUID().UUIDString
        override val db = Room.inMemoryDatabaseBuilder<GymDatabase>().setDriver(BundledSQLiteDriver()).build()
        override val foodDb by lazy { openFoodDatabase("$folder/foods.db", NSTemporaryDirectory()) }
        override val assets = AssetSource { readText("$folder/$it") }
        override val haptics = Haptics { }
        override val restNotifier = object : RestNotifier {
            override fun show(banner: WorkoutBanner) = Unit
            override fun stop() = Unit
        }
        override val backup = object : BackupService {
            override suspend fun export(target: PickedFile) = null
            override suspend fun restore(source: PickedFile) = error("Hier nicht nötig")
            override fun restartApp() = Unit
        }
        override val backupScheduler = object : BackupScheduler {
            override fun sync() = Unit
            override fun backupAfterWorkout() = Unit
        }
        override fun backupFolder(uri: String) = error("Hier nicht nötig")
        override val healthGateway = object : HealthGateway {
            override fun availability() = HcAvailability.UNAVAILABLE
            override val permissions = emptySet<String>()
            override suspend fun grantedPermissions() = emptySet<String>()
            override suspend fun read(from: Instant, to: Instant) = emptyList<BodyMetricSample>()
        }
        override val platform = IosUi
        override val signing = signingEnds?.let { SigningStore(prefs("signing"), SigningPeriod(it - 7.days, it)) { } }
        override fun prefs(name: String) = keyValueStore("$run-$name")
    }

    private class Owner : LifecycleOwner, ViewModelStoreOwner {
        private val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = registry
        override val viewModelStore = ViewModelStore()
    }

    /**
     * Ein Bild weiter. Die ViewModels arbeiten auf dem Haupt-Thread, den der Test besetzt, deshalb muss er dessen Aufgaben
     * selbst abarbeiten. Die Uhr läuft nur hier weiter: `waitForIdle` würde sonst ohne Ende auf diese Aufgaben warten.
     */
    private fun ComposeUiTest.step() {
        CFRunLoopRunInMode(kCFRunLoopDefaultMode, 0.005, false)
        mainClock.advanceTimeByFrame()
    }

    private fun ComposeUiTest.waitFor(text: String) = waitFor(text) { onAllNodesWithText(text, substring = true) }

    private fun ComposeUiTest.waitFor(what: String, nodes: () -> SemanticsNodeInteractionCollection) {
        val start = TimeSource.Monotonic.markNow()
        while (nodes().fetchSemanticsNodes().isEmpty()) {
            if (start.elapsedNow() > 30.seconds) throw AssertionError("\"$what\" erscheint nicht. Zu sehen ist:\n" + onAllNodes(isRoot()).printToString(30))
            step()
        }
    }

    /** Lässt Übergänge zu Ende laufen, damit kein Text doppelt zu sehen ist. */
    private fun ComposeUiTest.settle() = repeat(60) { step() }

    private fun ComposeUiTest.tap(text: String) {
        waitFor(text) { onAllNodesWithText(text) }
        onNodeWithText(text).performClick()
        settle()
    }

    private fun ComposeUiTest.tapIcon(description: String) {
        waitFor(description) { onAllNodesWithContentDescription(description) }
        onAllNodesWithContentDescription(description).onFirst().performClick()
        settle()
    }

    private fun ComposeUiTest.back() = tapIcon("Zurück")

    private fun app(graph: AppGraph, content: @androidx.compose.runtime.Composable () -> Unit, steps: ComposeUiTest.() -> Unit) = runComposeUiTest {
        mainClock.autoAdvance = false
        val owner = Owner()
        setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner, LocalViewModelStoreOwner provides owner) { AppRoot(graph, content) }
        }
        step()
        steps()
    }

    private fun graph(signingEnds: Instant? = null) = TestGraph(signingEnds).also { g -> runBlocking { g.seeder.seedIfNeeded(); g.gyms.ensureDefault() } }

    @Test
    fun onboardingHasTheSameStepsAsAndroid() = app(graph(), { OnboardingScreen(onFinished = {}) }) {
        waitFor("Sprache / Language")
        tap("Weiter")
        waitFor("Willkommen bei Stickpump")
        tap("Weiter")
        waitFor("Ordner")
        tap("Weiter")
        waitFor("Was möchtest du einrichten?")
        tap("Weiter")
        waitFor("Über dich")
        tap("Mann")
        tap("Weiter")
        waitFor("Dein Trainingsplan")
        tap("Weiter")
        waitFor("Apple Health")
        tap("Weiter")
        waitFor("Was ist dein Ziel?")
    }

    @Test
    fun workoutScreensOpen() = app(graph(), { AppParts() }) {
        waitFor("Dashboard")
        tap("Workout")
        waitFor("Plan generieren")
        tap("Levels")
        waitFor("Levels")
        tap("Mehr")
        waitFor("Training und Timer")
        tap("Übungen")
        waitFor("Brust")
    }

    @Test
    fun openedPlanFileShowsThePreviewAndImports() {
        val graph = graph()
        val json = runBlocking { ProgramJson.toJson(graph.programs.export(graph.programs.createProgram("Geteilter Plan", ProgramGoal.STRENGTH, Clock.System.now()))) }
        AppState.incomingPlan.value = object : PickedFile {
            override suspend fun readText() = json
            override suspend fun writeText(text: String) = error("Nur zum Lesen")
        }
        app(graph, { AppParts() }) {
            waitFor("Plan importieren?")
            onNode(hasText("Importieren") and hasAnyAncestor(isDialog())).performClick()
            waitFor("Plan importiert")
        }
    }

    @Test
    fun settingsPagesOpen() = app(graph(), { AppParts() }) {
        waitFor("Dashboard")
        tap("Mehr")
        waitFor("Training und Timer")
        listOf("Gym-Profile", "Training und Timer", "Volumen", "Allgemein und Einheit", "Daten und Sicherung", "Apple Health").forEach {
            // Die unteren Einträge liegen auf dem Simulator unter der Navigationsleiste. `performScrollTo` endet bei angehaltener Uhr nie.
            if (it == "Allgemein und Einheit" || it == "Daten und Sicherung" || it == "Apple Health") {
                onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, 1000f) }
                settle()
            }
            tap(it)
            back()
            waitFor("Training und Timer")
        }
    }

    @Test
    fun warnsBeforeTheSigningExpires() = app(graph(signingEnds = Clock.System.now() + 25.hours), { AppParts() }) {
        waitFor("sonst startet die App danach nicht mehr")
        tap("Schon erneuert")
        check(onAllNodesWithText("Schon erneuert").fetchSemanticsNodes().isEmpty())
        tap("Mehr")
        waitFor("Training und Timer")
        // Die Versionsübersicht steht unten und liegt auf dem Simulator unter der Navigationsleiste.
        onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, 3000f) }
        settle()
        tap("Versionsübersicht und Patchnotes")
        waitFor("noch 6 Tage")
    }

    @Test
    fun startsAWorkoutAndAddsAnExercise() = app(graph(), { AppParts() }) {
        waitFor("Dashboard")
        tapIcon("Training starten oder fortsetzen")
        waitFor("Freies Training")
        tap("Freies Training")
        waitFor("Spindnummer")
        tap("Überspringen")
        waitFor("Übung hinzufügen")
    }

    @Test
    fun setsUpNutritionAndLogsFood() = app(graph(), { AppParts() }) {
        waitFor("Dashboard")
        tapIcon(AppPart.NUTRITION.switchLabel)
        waitFor("Was ist dein Ziel?")
        tap("Abnehmen")
        tap("Weiter")
        waitFor("Über dich")
        onNode(hasSetTextAction() and hasText("Größe (cm)")).performTextInput("181")
        onNode(hasSetTextAction() and hasText("Gewicht (kg)")).performTextInput("80")
        onNode(hasSetTextAction() and hasText("Geburtsjahr")).performTextInput("1996")
        tap("Weiter")
        waitFor("Wie aktiv ist dein Alltag?")
        tap("Weiter")
        waitFor("Dein Startziel")
        tap("Los geht's")
        waitFor("kcal übrig")
        tapIcon("Frühstück: Lebensmittel eintragen")
        waitFor("Suche nach einem Lebensmittel")
        onNode(hasSetTextAction()).performTextInput("Haferfl")
        waitFor("Kölln")
        back()
        waitFor("kcal übrig")
        tap("Coach")
        waitFor("Nächster Check-in")
    }
}
