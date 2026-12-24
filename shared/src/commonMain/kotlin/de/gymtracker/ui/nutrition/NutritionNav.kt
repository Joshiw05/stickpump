package de.gymtracker.ui.nutrition

import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreHoriz
import de.gymtracker.ui.common.stringResource
import de.gymtracker.shared.resources.Res
import de.gymtracker.shared.resources.nav_more
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import de.gymtracker.ui.common.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import de.gymtracker.core.nutrition.Meal
import de.gymtracker.core.time.today
import de.gymtracker.ui.common.FloribaerHead
import de.gymtracker.ui.settings.sharedSettingsRoutes
import kotlin.time.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private const val TODAY = "nutrition/today"
private const val COACH = "nutrition/coach"
private const val SETUP = "nutrition/setup"
private const val ADD = "nutrition/add"
private const val MORE = "nutrition/more"

/** Navigation der Ernährung: "Heute", zentrales Plus und "Coach". */
@Composable
fun NutritionNav() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    fun add(day: LocalDate, meal: Meal) = nav.navigate("$ADD/${day.toEpochDays()}/${meal.name}") { launchSingleTop = true }

    Scaffold(
        bottomBar = {
            if (route == TODAY || route == COACH || route == MORE) {
                NavigationBar {
                    NavigationBarItem(
                        selected = route == TODAY,
                        onClick = { nav.popBackStack(TODAY, inclusive = false) },
                        icon = { Icon(Icons.Filled.WbSunny, contentDescription = null) },
                        label = { Text(tr("Heute", "Today")) },
                    )
                    Box(Modifier.weight(1f).align(Alignment.CenterVertically), contentAlignment = Alignment.Center) {
                        FilledIconButton(
                            onClick = { add(today(), Meal.forHour(Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).hour)) },
                            modifier = Modifier.size(56.dp),
                        ) { Icon(Icons.Filled.Add, contentDescription = tr("Lebensmittel eintragen", "Log food"), modifier = Modifier.size(30.dp)) }
                    }
                    NavigationBarItem(
                        selected = route == COACH,
                        onClick = { nav.navigate(COACH) { launchSingleTop = true } },
                        icon = { FloribaerHead() },
                        label = { Text("Coach") },
                    )
                    NavigationBarItem(
                        selected = route == MORE,
                        onClick = { nav.navigate(MORE) { popUpTo(TODAY); launchSingleTop = true } },
                        icon = { Icon(Icons.Filled.MoreHoriz, contentDescription = null) },
                        label = { Text(stringResource(Res.string.nav_more), maxLines = 1) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = TODAY, modifier = Modifier.padding(padding)) {
            composable(TODAY) { TodayScreen(onAdd = ::add) }
            composable(COACH) { CoachScreen(onEditGoal = { nav.navigate(SETUP) { launchSingleTop = true } }) }
            composable(MORE) { de.gymtracker.ui.settings.SettingsHub(nav, AppPart.NUTRITION) }
            sharedSettingsRoutes(nav)
            composable(SETUP) { NutritionSetupScreen(onCancel = { nav.popBackStack() }, onDone = { nav.popBackStack() }) }
            composable(
                "$ADD/{day}/{meal}",
                arguments = listOf(navArgument("day") { type = NavType.LongType }, navArgument("meal") { type = NavType.StringType }),
            ) { e -> FoodAddScreen(onBack = { if (nav.currentBackStackEntry?.id == e.id) nav.popBackStack() }) }
        }
    }
}
