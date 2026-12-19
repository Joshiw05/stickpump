package de.gymtracker.ui.nav

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import de.gymtracker.R
import de.gymtracker.ui.exercises.ExerciseDetailScreen
import de.gymtracker.ui.exercises.ExerciseEditScreen
import de.gymtracker.ui.exercises.ExercisesScreen
import de.gymtracker.ui.plans.GeneratorScreen
import de.gymtracker.ui.plans.PlansScreen
import de.gymtracker.ui.plans.ProgramBuilderScreen
import de.gymtracker.ui.settings.GymEditScreen
import de.gymtracker.ui.settings.GymsScreen
import de.gymtracker.ui.settings.LandmarksScreen
import de.gymtracker.ui.settings.LicensesScreen
import de.gymtracker.ui.settings.SettingsScreen
import de.gymtracker.ui.training.SessionDetailScreen
import de.gymtracker.ui.training.SessionEditScreen
import de.gymtracker.ui.training.TrainingScreen
import de.gymtracker.ui.training.WorkoutScreen

/** Hauptziele der Bottom-Navigation. Inhalte folgen in den späteren Phasen. */
enum class TopLevelDestination(
    val route: String,
    @StringRes val label: Int,
    val icon: ImageVector,
) {
    TODAY("today", R.string.nav_today, Icons.Filled.Today),
    CALENDAR("calendar", R.string.nav_calendar, Icons.Filled.CalendarMonth),
    PLANS("plans", R.string.nav_plans, Icons.AutoMirrored.Filled.ListAlt),
    EXERCISES("exercises", R.string.nav_exercises, Icons.Filled.FitnessCenter),
    PROGRESS("progress", R.string.nav_progress, Icons.Filled.BarChart),
    SETTINGS("settings", R.string.nav_settings, Icons.Filled.Settings),
}

@Composable
fun AppNav() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    Scaffold(
        bottomBar = {
            NavigationBar {
                TopLevelDestination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = currentDestination?.hierarchy?.any { it.route?.startsWith(destination.route) == true } == true,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(destination.icon, contentDescription = null) },
                        label = { Text(stringResource(destination.label)) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.TODAY.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            TopLevelDestination.entries
                .filter { it != TopLevelDestination.CALENDAR && it != TopLevelDestination.EXERCISES && it != TopLevelDestination.PROGRESS && it != TopLevelDestination.TODAY && it != TopLevelDestination.PLANS && it != TopLevelDestination.SETTINGS }
                .forEach { destination ->
                    composable(destination.route) { PlaceholderScreen(destination) }
                }
            composable(TopLevelDestination.CALENDAR.route) {
                de.gymtracker.ui.calendar.CalendarScreen(onOpenSession = { navController.navigate("today/session/$it") })
            }
            composable(TopLevelDestination.PROGRESS.route) { de.gymtracker.ui.progress.ProgressScreen() }
            composable(TopLevelDestination.TODAY.route) {
                TrainingScreen(
                    onOpenWorkout = { navController.navigate("today/workout") },
                    onOpenSession = { navController.navigate("today/session/$it") },
                    onBackfilled = { navController.navigate("today/session/$it/edit") },
                )
            }
            composable("today/workout") { entry ->
                val picked by entry.savedStateHandle.getStateFlow<Long?>("picked", null).collectAsState()
                WorkoutScreen(
                    pickedExerciseId = picked,
                    onPickedConsumed = { entry.savedStateHandle["picked"] = null },
                    onAddExercise = { navController.navigate("today/pick") },
                    onClose = { navController.popBackStack() },
                )
            }
            composable("today/pick") {
                ExercisesScreen(
                    onOpen = { id ->
                        navController.previousBackStackEntry?.savedStateHandle?.set("picked", id)
                        navController.popBackStack()
                    },
                    onCreate = {},
                    showCreate = false,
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
                    onCreate = {},
                    showCreate = false,
                )
            }
            composable(TopLevelDestination.SETTINGS.route) {
                SettingsScreen(
                    onOpenGyms = { navController.navigate("settings/gyms") },
                    onOpenLandmarks = { navController.navigate("settings/landmarks") },
                    onOpenLicenses = { navController.navigate("settings/licenses") },
                )
            }
            composable("settings/landmarks") { LandmarksScreen(onBack = { navController.popBackStack() }) }
            composable("settings/licenses") { LicensesScreen(onBack = { navController.popBackStack() }) }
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
                GymEditScreen(onBack = { navController.popBackStack() })
            }
            composable(TopLevelDestination.EXERCISES.route) {
                ExercisesScreen(
                    onOpen = { navController.navigate("exercises/detail/$it") },
                    onCreate = { navController.navigate("exercises/edit/0") },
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
                        // Nach dem Anlegen direkt die Detailansicht zeigen.
                        if (navController.currentDestination?.route == TopLevelDestination.EXERCISES.route) {
                            navController.navigate("exercises/detail/$id")
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun PlaceholderScreen(destination: TopLevelDestination) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(destination.label) + "\n" +
                stringResource(R.string.placeholder_coming_soon),
        )
    }
}
