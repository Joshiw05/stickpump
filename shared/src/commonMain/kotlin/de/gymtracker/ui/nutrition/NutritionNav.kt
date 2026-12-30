package de.gymtracker.ui.nutrition

import de.gymtracker.ui.nav.NavMotion
import de.gymtracker.ui.common.underDock
import de.gymtracker.ui.common.LocalDockPadding
import de.gymtracker.ui.common.DockBar
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import de.gymtracker.core.i18n.tr
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import de.gymtracker.ui.common.stringResource
import de.gymtracker.shared.resources.Res
import de.gymtracker.shared.resources.nav_more
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
    fun add(day: LocalDate, meal: Meal) = nav.navigate("$ADD/${day.toEpochDays()}/${meal.name}") { launchSingleTop = true }

    val docked = route in TABS
    Scaffold(
        bottomBar = {
            if (docked) {
                fun go(tab: String) {
                    if (tab == TODAY) nav.popBackStack(TODAY, inclusive = false)
                    else nav.navigate(tab) { popUpTo(TODAY); launchSingleTop = true }
                }
                DockBar(onSwipe = { step ->
                    val at = TABS.indexOf(nav.currentDestination?.route)
                    if (at >= 0) TABS.getOrNull(at + step)?.let(::go)
                }) {
                    NavigationBarItem(
                        selected = route == TODAY,
                        onClick = { go(TODAY) },
                        icon = { Icon(Icons.Filled.WbSunny, contentDescription = null) },
                        label = { Text(tr("Heute", "Today")) },
                    )
                    NavigationBarItem(
                        selected = route == COACH,
                        onClick = { go(COACH) },
                        icon = { FloribaerHead() },
                        label = { Text("Coach") },
                    )
                    NavigationBarItem(
                        selected = route == MORE,
                        onClick = { go(MORE) },
                        icon = { Icon(Icons.Filled.MoreHoriz, contentDescription = null) },
                        label = { Text(stringResource(Res.string.nav_more), maxLines = 1) },
                    )
                }
            }
        },
    ) { padding ->
        val dock = if (docked) padding.calculateBottomPadding() else 0.dp
        CompositionLocalProvider(LocalDockPadding provides dock) {
        NavHost(
            nav, startDestination = TODAY, modifier = Modifier.underDock(padding, dock),
            enterTransition = { NavMotion.enter(initialState.destination.route, targetState.destination.route, TABS) },
            exitTransition = { NavMotion.exit(initialState.destination.route, targetState.destination.route, TABS) },
            popEnterTransition = { NavMotion.popEnter(initialState.destination.route, targetState.destination.route, TABS) },
            popExitTransition = { NavMotion.popExit(initialState.destination.route, targetState.destination.route, TABS) },
        ) {
            composable(TODAY) { TodayScreen(onAdd = ::add, logged = logged, onLoggedShown = { logged = emptyList() }) }
            composable(COACH) { CoachScreen(onEditGoal = { nav.navigate(SETUP) { launchSingleTop = true } }) }
            composable(MORE) { de.gymtracker.ui.settings.SettingsHub(nav, AppPart.NUTRITION) }
            sharedSettingsRoutes(nav)
            composable(SETUP) { NutritionSetupScreen(onCancel = { nav.popBackStack() }, onDone = { nav.popBackStack() }) }
            composable(
                "$ADD/{day}/{meal}",
                arguments = listOf(navArgument("day") { type = NavType.LongType }, navArgument("meal") { type = NavType.StringType }),
            ) { e ->
                val back = { if (nav.currentBackStackEntry?.id == e.id) nav.popBackStack(); Unit }
                FoodAddScreen(onBack = back, onLogged = { logged = it; back() })
            }
        }
        }
    }
}
