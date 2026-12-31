package de.gymtracker.ui.nutrition

import de.gymtracker.core.time.today
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import de.gymtracker.ui.nav.NavMotion
import de.gymtracker.ui.common.underDock
import de.gymtracker.ui.common.LocalDockPadding
import de.gymtracker.ui.common.DockBar
import de.gymtracker.ui.common.DockScreen
import de.gymtracker.ui.common.DockTab
import de.gymtracker.ui.common.rememberDockState
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import de.gymtracker.core.i18n.tr
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import de.gymtracker.ui.common.stringResource
import de.gymtracker.shared.resources.Res
import de.gymtracker.shared.resources.nav_more
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import de.gymtracker.core.nutrition.Meal
import de.gymtracker.ui.common.FloribaerHead
import de.gymtracker.ui.settings.sharedSettingsRoutes
import kotlinx.datetime.LocalDate

private const val TODAY = "nutrition/today"
private const val COACH = "nutrition/coach"
private const val SETUP = "nutrition/setup"
private const val ADD = "nutrition/add"
private const val MORE = "nutrition/more"
private val TABS = listOf(TODAY, COACH, MORE)

/** Navigation der Ernährung: "Heute", "Coach" und "Mehr" (Einstellungen). Eintragen läuft über die Plus-Knöpfe der Mahlzeiten. */
@Composable
fun NutritionNav() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    /** Frisch per Foto eingetragene Lebensmittel, "Heute" bietet dazu "Rückgängig" an. */
    var logged by remember { mutableStateOf<List<Long>>(emptyList()) }
    val route = entry?.destination?.route
    fun add(day: LocalDate, meal: Meal, start: String = "") = nav.navigate("$ADD/${day.toEpochDays()}/${meal.name}?start=$start") { launchSingleTop = true }

    val docked = route in TABS
    val dock = rememberDockState()
    val tabs = listOf(
        DockTab(tr("Heute", "Today")) { Icon(Icons.Filled.WbSunny, contentDescription = null) },
        DockTab("Coach") { FloribaerHead() },
        DockTab(stringResource(Res.string.nav_more)) { Icon(Icons.Filled.Settings, contentDescription = null) },
    )
    Scaffold(
        bottomBar = {
            if (docked) {
                fun go(tab: String) {
                    if (tab == TODAY) nav.popBackStack(TODAY, inclusive = false)
                    else nav.navigate(tab) { popUpTo(TODAY); launchSingleTop = true }
                }
                DockBar(dock, tabs, TABS.indexOf(route), onSelect = { go(TABS[it]) }) {
                    val label = tr("Essen eintragen", "Log food")
                    FilledIconButton(
                        onClick = { add(today(), Meal.forHour(currentHour())) },
                        modifier = Modifier.size(56.dp).semantics { contentDescription = label },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(30.dp)) }
                }
            }
        },
    ) { padding ->
        val height = if (docked) padding.calculateBottomPadding() else 0.dp
        CompositionLocalProvider(LocalDockPadding provides height) {
        DockScreen(dock, tabs, Modifier.underDock(padding, height)) {
        NavHost(
            nav, startDestination = TODAY,
            enterTransition = { NavMotion.enter(initialState.destination.route, targetState.destination.route, TABS, dock.switching) },
            exitTransition = { NavMotion.exit(initialState.destination.route, targetState.destination.route, TABS, dock.switching) },
            popEnterTransition = { NavMotion.popEnter(initialState.destination.route, targetState.destination.route, TABS, dock.switching) },
            popExitTransition = { NavMotion.popExit(initialState.destination.route, targetState.destination.route, TABS, dock.switching) },
        ) {
            composable(TODAY) { TodayScreen(onAdd = { day, meal -> add(day, meal) }, onAddWith = ::add, logged = logged, onLoggedShown = { logged = emptyList() }) }
            composable(COACH) { CoachScreen(onEditGoal = { nav.navigate(SETUP) { launchSingleTop = true } }) }
            composable(MORE) { de.gymtracker.ui.settings.SettingsHub(nav, AppPart.NUTRITION) }
            sharedSettingsRoutes(nav)
            composable(SETUP) { NutritionSetupScreen(onCancel = { nav.popBackStack() }, onDone = { nav.popBackStack() }) }
            composable(
                "$ADD/{day}/{meal}?start={start}",
                arguments = listOf(navArgument("day") { type = NavType.LongType }, navArgument("meal") { type = NavType.StringType }, navArgument("start") { type = NavType.StringType; defaultValue = "" }),
            ) { e ->
                val back = { if (nav.currentBackStackEntry?.id == e.id) nav.popBackStack(); Unit }
                FoodAddScreen(onBack = back, onLogged = { logged = it; back() })
            }
        }
        }
        }
    }
}
