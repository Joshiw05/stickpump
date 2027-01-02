package de.gymtracker.ui.nav

import de.gymtracker.ui.training.ZOOM_HISTORY
import de.gymtracker.ui.training.ZOOM_STEPS
import de.gymtracker.ui.common.underDock
import de.gymtracker.ui.common.DockBar
import de.gymtracker.ui.common.DockScreen
import de.gymtracker.ui.common.DockTab
import de.gymtracker.ui.common.rememberDockState
import de.gymtracker.ui.common.LocalDockPadding
import de.gymtracker.core.i18n.tr

import de.gymtracker.LocalAppGraph
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import de.gymtracker.ui.common.LocalSharedTransitionScope
import de.gymtracker.ui.common.LocalZoomVisibilityScope
import de.gymtracker.ui.common.zoomContainer
import de.gymtracker.ui.training.ZOOM_TRAININGS
import de.gymtracker.ui.training.ZOOM_WEIGHT
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Settings
import de.gymtracker.ui.common.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import de.gymtracker.core.backup.BackupNag
import de.gymtracker.ui.settings.rememberBackupNagLevel
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import de.gymtracker.ui.common.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import de.gymtracker.shared.resources.*
import org.jetbrains.compose.resources.StringResource
import de.gymtracker.ui.exercises.ExerciseDetailScreen
import de.gymtracker.ui.exercises.ExerciseEditScreen
import de.gymtracker.ui.exercises.ExercisesScreen
import de.gymtracker.ui.plans.GeneratorScreen
import de.gymtracker.ui.plans.PlansScreen
import de.gymtracker.ui.plans.ProgramBuilderScreen
import de.gymtracker.ui.settings.GymEditScreen
import de.gymtracker.ui.settings.GymsScreen
import de.gymtracker.ui.settings.LandmarksScreen
import de.gymtracker.ui.settings.sharedSettingsRoutes
import de.gymtracker.ui.settings.TrainingSettingsScreen
import de.gymtracker.ui.settings.VolumeSettingsScreen
import de.gymtracker.ui.training.SessionDetailScreen
import de.gymtracker.ui.training.SessionEditScreen
import de.gymtracker.ui.training.TrainingScreen
import de.gymtracker.ui.training.TrainingViewModel
import de.gymtracker.ui.training.WorkoutScreen

/** Routen der Hauptbereiche. In der Leiste erscheinen Dashboard, Workout, "+", Levels und Mehr. */
enum class TopLevelDestination(
    val route: String,
    val label: StringResource,
    val icon: ImageVector,
) {
    TODAY("today", Res.string.nav_dashboard, Icons.Filled.Dashboard),
    PLANS("plans", Res.string.nav_workout, Icons.Filled.FitnessCenter),
    PROGRESS("progress", Res.string.nav_levels, Icons.Filled.BarChart),
    MORE("more", Res.string.nav_more, Icons.Filled.Settings),
    CALENDAR("calendar", Res.string.nav_calendar, Icons.Filled.CalendarMonth),
    EXERCISES("exercises/browse", Res.string.nav_exercises, Icons.Filled.Search),
}

/** Einträge in der unteren Leiste und die Routen, die sie als "aktiv" markieren. */
private data class BarItem(val destination: TopLevelDestination, val activeRoots: List<String>)

private val barItems = listOf(
    BarItem(TopLevelDestination.TODAY, listOf("today", "calendar")),
    BarItem(TopLevelDestination.PLANS, listOf("plans")),
    BarItem(TopLevelDestination.PROGRESS, listOf("progress")),
    BarItem(TopLevelDestination.MORE, listOf("more", "exercises", "settings", "body")),
)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppNav() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val toNutrition = de.gymtracker.ui.nutrition.partSwipe(de.gymtracker.ui.nutrition.AppPart.NUTRITION)
    var progressTarget by remember { mutableStateOf<de.gymtracker.ui.progress.ProgressTarget?>(null) }
    val currentDestination = backStackEntry?.destination

    // Der "+"-Button öffnet eine Auswahl: laufendes Training fortsetzen, einen Tag des aktiven Plans
    // starten (der nächste ist markiert) oder ein freies Training.
    val training: TrainingViewModel = appViewModel()
    val running by training.running.collectAsState()
    val startInfo by training.startInfo.collectAsState()
    val nextDay = startInfo?.next
    val workouts by training.workoutCount.collectAsState()
    val backupLevel = rememberBackupNagLevel(LocalAppGraph.current.backupReminder, workouts)
    val inWorkout = currentDestination?.route == "today/workout"
    var showStart by remember { mutableStateOf(false) }

    // Tipp auf die Trainings-Benachrichtigung: ins laufende Training springen.
    val openWorkout by de.gymtracker.AppState.openWorkoutRequest.collectAsState()
    LaunchedEffect(openWorkout, running) {
        if (openWorkout && running != null) {
            de.gymtracker.AppState.openWorkoutRequest.value = false
            if (!inWorkout) navController.navigate("today/workout")
        }
    }

    // Beim Kaltstart steht die Navigation erst nach dem ersten Layout, vorher würde navigate() abstürzen.
    val navReady = backStackEntry != null

    // Onboarding "Selbst bauen": leeren Plan direkt im Editor öffnen.
    val openProgram by de.gymtracker.AppState.openProgramRequest.collectAsState()
    LaunchedEffect(openProgram, navReady) {
        openProgram?.takeIf { navReady }?.let { id ->
            de.gymtracker.AppState.openProgramRequest.value = null
            navController.navigate("plans/edit/$id")
        }
    }

    // Geöffnete .stickpump-Datei: zu "Pläne" wechseln, dort erscheint die Import-Vorschau.
    val incomingPlan by de.gymtracker.AppState.incomingPlan.collectAsState()
    LaunchedEffect(incomingPlan, navReady) {
        if (navReady && incomingPlan != null && navController.currentDestination?.route != "plans") {
            navController.navigate("plans") { popUpTo(navController.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true }
        }
    }

    if (showStart) {
        val r = running
        StartWorkoutSheet(
            choices = StartChoices.build(r?.id, r?.name, nextDay),
            programName = nextDay?.program?.name,
            weekLabel = nextDay?.let { tr("Woche ${it.weekNumber} von ${it.totalWeeks}", "Week ${it.weekNumber} of ${it.totalWeeks}") },
            onDismiss = { showStart = false },
            onPick = { choice ->
                showStart = false
                when (choice) {
                    is StartChoice.Continue -> navController.navigate("today/workout")
                    is StartChoice.PlanDay -> training.startDay(choice.dayId) { navController.navigate("today/workout") }
                    StartChoice.Free -> training.start { navController.navigate("today/workout") }
                }
            },
            onOpenPlans = {
                showStart = false
                navController.navigate(TopLevelDestination.PLANS.route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                }
            },
        )
    }

    val dock = rememberDockState()
    val tabs = barItems.map { i ->
        DockTab(stringResource(i.destination.label), badge = i.destination == TopLevelDestination.MORE && BackupNag.showsDot(backupLevel)) {
            Icon(i.destination.icon, contentDescription = null)
        }
    }
    Scaffold(
        bottomBar = {
            if (!inWorkout) {
                // Ein Tipp auf einen Eintrag führt immer zur Hauptseite dieses Bereichs, auch aus einem
                // Untermenü heraus (kein Wiederherstellen des zuletzt offenen Unterscreens).
                fun go(route: String) {
                    val start = navController.graph.findStartDestination()
                    if (route == start.route) {
                        navController.popBackStack(start.id, inclusive = false)
                    } else {
                        navController.navigate(route) {
                            popUpTo(start.id)
                            launchSingleTop = true
                        }
                    }
                }
                val route = currentDestination?.route.orEmpty()
                DockBar(dock, tabs, barItems.indexOfFirst { i -> i.activeRoots.any { route == it || route.startsWith("$it/") } }, onSelect = { go(barItems[it].destination.route) }, onSwipeUp = toNutrition) {
                    val label = stringResource(Res.string.nav_start_workout)
                    FilledIconButton(
                        onClick = { showStart = true },
                        modifier = Modifier.size(56.dp).semantics { contentDescription = label },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(30.dp)) }
                }
            }
        },
    ) { innerPadding ->
        // SharedTransitionLayout: Basis für den Kachel-Zoom (Dashboard-Kachel -> Kalender / Körperdaten).
        // Die Leiste schwebt über dem Inhalt: unten nicht abschneiden, nur den Bildschirmen die Höhe mitgeben.
        // Ohne Leiste (laufendes Training) bleibt der Systemabstand.
        val height = if (inWorkout) 0.dp else innerPadding.calculateBottomPadding()
        DockScreen(dock, tabs, Modifier.underDock(innerPadding, height).consumeWindowInsets(innerPadding)) {
        SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedTransitionScope provides this, LocalDockPadding provides height) {
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.TODAY.route,
            enterTransition = { NavMotion.enter(initialState.destination.route, targetState.destination.route, dock = dock.switching) },
            exitTransition = { NavMotion.exit(initialState.destination.route, targetState.destination.route, dock = dock.switching) },
            popEnterTransition = { NavMotion.popEnter(initialState.destination.route, targetState.destination.route, dock = dock.switching) },
            popExitTransition = { NavMotion.popExit(initialState.destination.route, targetState.destination.route, dock = dock.switching) },
        ) {
            composable(TopLevelDestination.MORE.route) {
                de.gymtracker.ui.settings.SettingsHub(navController, de.gymtracker.ui.nutrition.AppPart.WORKOUT)
            }
            composable("today/history") {
                ZoomTarget(this, ZOOM_HISTORY) {
                    de.gymtracker.ui.training.HistoryScreen(
                        onBack = { navController.popBackStack() },
                        onOpenSession = { navController.navigate("today/session/$it") },
                    )
                }
            }
            composable("today/steps") {
                ZoomTarget(this, ZOOM_STEPS) { de.gymtracker.ui.training.StepsScreen(onBack = { navController.popBackStack() }) }
            }
            composable("body") {
                ZoomTarget(this, ZOOM_WEIGHT) {
                    de.gymtracker.ui.body.BodyDataScreen(
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { navController.navigate(TopLevelDestination.MORE.route) },
                    )
                }
            }
            composable(TopLevelDestination.CALENDAR.route) {
                ZoomTarget(this, ZOOM_TRAININGS) {
                    de.gymtracker.ui.calendar.CalendarScreen(onBack = { navController.popBackStack() }, onOpenSession = { navController.navigate("today/session/$it") })
                }
            }
            composable(TopLevelDestination.PROGRESS.route) { de.gymtracker.ui.progress.ProgressScreen(onOpenBody = { navController.navigate("body") }, target = progressTarget, onTargetOpened = { progressTarget = null }) }
            composable(TopLevelDestination.TODAY.route) {
                CompositionLocalProvider(LocalZoomVisibilityScope provides this) {
                    TrainingScreen(
                        onOpenWorkout = { navController.navigate("today/workout") },
                        onOpenSession = { navController.navigate("today/session/$it") },
                        onBackfilled = { navController.navigate("today/session/$it/edit") },
                        onOpenCalendar = { navController.navigate(TopLevelDestination.CALENDAR.route) },
                        onOpenBody = { navController.navigate("body") },
                        onOpenProgress = { progressTarget = it; navController.navigate(TopLevelDestination.PROGRESS.route) },
                        onOpenSteps = { navController.navigate("today/steps") },
                        onOpenHistory = { navController.navigate("today/history") },
                        onOpenSupport = { navController.navigate("settings/support") },
                        onOpenHealth = { navController.navigate("settings/health") },
                    )
                }
            }
            composable("today/workout") { entry ->
                val picked by entry.savedStateHandle.getStateFlow<Long?>("picked", null).collectAsState()
                WorkoutScreen(
                    pickedExerciseId = picked,
                    onPickedConsumed = { entry.savedStateHandle["picked"] = null },
                    onAddExercise = { navController.navigate("today/pick") },
                    // Nur zurück, solange das Training oben liegt: "Beenden" und das Ende der Session melden beide
                    // onClose; ein zweites popBackStack hat sonst auch das Dashboard entfernt (leerer grauer Screen).
                    onClose = {
                        if (navController.currentBackStackEntry?.id == entry.id) {
                            if (!navController.popBackStack()) navController.navigate(TopLevelDestination.TODAY.route)
                        }
                    },
                )
            }
            composable("today/pick") {
                ExercisesScreen(
                    onOpen = { id ->
                        navController.previousBackStackEntry?.savedStateHandle?.set("picked", id)
                        navController.popBackStack()
                    },
                    onCreate = { navController.navigate("exercises/edit/0") },
                    picking = true,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                "today/session/{id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) {
                SessionDetailScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.navigate("today/session/$it/edit") },
                )
            }
            composable(
                "today/session/{id}/edit",
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) { entry ->
                val picked by entry.savedStateHandle.getStateFlow<Long?>("picked", null).collectAsState()
                SessionEditScreen(
                    pickedExerciseId = picked,
                    onPickedConsumed = { entry.savedStateHandle["picked"] = null },
                    onAddExercise = { navController.navigate("today/pick") },
                    onTransfer = { navController.navigate("today/pick") },
                    onClose = { kept ->
                        // Wurde ein leeres Training gelöscht, gibt es die Detailseite nicht mehr.
                        if (!kept) navController.popBackStack("today", false) else navController.popBackStack()
                    },
                )
            }
            composable(TopLevelDestination.PLANS.route) {
                PlansScreen(
                    onOpen = { navController.navigate("plans/edit/$it") },
                    onGenerate = { navController.navigate("plans/generate") },
                )
            }
            composable("plans/generate") {
                GeneratorScreen(
                    onCreated = { id ->
                        navController.navigate("plans/edit/$id") { popUpTo("plans/generate") { inclusive = true } }
                    },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                "plans/edit/{id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) { entry ->
                val picked by entry.savedStateHandle.getStateFlow<Long?>("picked", null).collectAsState()
                ProgramBuilderScreen(
                    pickedExerciseId = picked,
                    onPickedConsumed = { entry.savedStateHandle["picked"] = null },
                    onAddExercise = { navController.navigate("plans/pick") },
                    onBack = { navController.popBackStack() },
                )
            }
            composable("plans/pick") {
                ExercisesScreen(
                    onOpen = { id ->
                        navController.previousBackStackEntry?.savedStateHandle?.set("picked", id)
                        navController.popBackStack()
                    },
                    onCreate = { navController.navigate("exercises/edit/0") },
                    picking = true,
                    onBack = { navController.popBackStack() },
                )
            }
            composable("settings/training") { TrainingSettingsScreen(onBack = { navController.popBackStack() }) }
            composable("settings/volume") {
                VolumeSettingsScreen(onBack = { navController.popBackStack() }, onOpenLandmarks = { navController.navigate("settings/landmarks") })
            }
            composable("settings/landmarks") { LandmarksScreen(onBack = { navController.popBackStack() }) }
            sharedSettingsRoutes(navController)
            composable("settings/gyms") {
                GymsScreen(
                    onOpen = { navController.navigate("settings/gyms/$it") },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                "settings/gyms/{id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) {
                GymEditScreen(onBack = { navController.popBackStack() }, onMachines = { navController.navigate("settings/gyms/$it/machines") })
            }
            composable(
                "settings/gyms/{id}/machines",
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) {
                de.gymtracker.ui.settings.GymMachinesScreen(onBack = { navController.popBackStack() })
            }
            composable("exercises/browse") {
                de.gymtracker.ui.exercises.ExerciseBrowserScreen(
                    onBack = { navController.popBackStack() },
                    onSearchAll = { navController.navigate("exercises") },
                    onOpenMuscle = { m -> navController.navigate("exercises/muscle/${m.name}") },
                    onOpenCardio = { navController.navigate("exercises/muscle/CARDIO") },
                )
            }
            composable("exercises/muscle/{muscle}", arguments = listOf(navArgument("muscle") { type = NavType.StringType })) {
                ExercisesScreen(
                    onOpen = { navController.navigate("exercises/detail/$it") },
                    onCreate = { navController.navigate("exercises/edit/0") },
                    onBack = { navController.popBackStack() },
                )
            }
            composable("exercises") {
                ExercisesScreen(
                    focusSearch = true,
                    onOpen = { navController.navigate("exercises/detail/$it") },
                    onCreate = { navController.navigate("exercises/edit/0") },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                "exercises/detail/{id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) {
                ExerciseDetailScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.navigate("exercises/edit/$it") },
                )
            }
            composable(
                "exercises/edit/{id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) {
                ExerciseEditScreen(
                    onBack = { navController.popBackStack() },
                    onSaved = { id ->
                        navController.popBackStack()
                        if (navController.currentDestination?.route in setOf("today/pick", "plans/pick")) {
                            // Aus der Auswahl angelegt: gleich ins Training oder in den Plan übernehmen.
                            navController.previousBackStackEntry?.savedStateHandle?.set("picked", id)
                            navController.popBackStack()
                            // Sonst nach dem Anlegen direkt die Detailansicht zeigen.
                        } else if (navController.currentDestination?.route?.startsWith("exercises") == true && navController.currentDestination?.route != "exercises/browse") {
                            navController.navigate("exercises/detail/$id")
                        }
                    },
                )
            }
        }
        }
        }
        }
    }
}

/**
 * Ziel-Screen eines Kachel-Zooms: gleicher Schlüssel wie die Kachel im Dashboard, eigener Hintergrund, damit der
 * wachsende Container beim Zoomen als Fläche sichtbar ist.
 */
@Composable
private fun ZoomTarget(scope: AnimatedVisibilityScope, key: String, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalZoomVisibilityScope provides scope) {
        Box(Modifier.zoomContainer(key).fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
    }
}
