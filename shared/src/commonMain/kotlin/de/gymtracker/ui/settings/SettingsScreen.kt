package de.gymtracker.ui.settings

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.clickable
import de.gymtracker.ui.common.aboveDock
import androidx.compose.material.icons.filled.Delete
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.i18n.localDecimal
import de.gymtracker.LocalAppGraph
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LunchDining
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.PhotoCamera
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
import androidx.compose.runtime.Composable
import androidx.navigation.compose.composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.data.settings.AppSettings
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.nutrition.AppPart

/** Einstellungen als Übersicht: Karten, die je eine Unterseite öffnen. */
@Composable
fun SettingsScreen(
    area: AppPart,
    onOpenExercises: () -> Unit,
    onOpenGyms: () -> Unit,
    onOpenTraining: () -> Unit,
    onOpenVolume: () -> Unit,
    onOpenGeneral: () -> Unit,
    onOpenData: () -> Unit,
    onOpenHealth: () -> Unit,
    onOpenLicenses: () -> Unit = {},
    onOpenVersion: () -> Unit = {},
    onOpenNutrition: () -> Unit = {},
    onOpenCustomFoods: () -> Unit = {},
    onOpenPhotos: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
    onOpenDeveloper: () -> Unit = {},
    onOpenTrash: () -> Unit = {},
    viewModel: SettingsViewModel = appViewModel(),
    support: SupportViewModel = appViewModel(),
) {
    val developerOptions by support.developerOptions.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val nutrition by viewModel.nutritionSummary.collectAsState()
    val customFoods by viewModel.customFoodCount.collectAsState()
    val platform = LocalAppGraph.current.platform
    val current = platform.appVersion
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).aboveDock().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(tr("Einstellungen", "Settings"), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        if (area == AppPart.WORKOUT) {
            SettingsEntry(Icons.Filled.Search, tr("Übungen", "Exercises"), tr("Übungen und Geräte durchsuchen", "Browse exercises and equipment"), onOpenExercises)

            GroupTitle(tr("Training", "Workout"))
            SettingsGroup {
            SettingsEntry(Icons.Filled.FitnessCenter, tr("Gym-Profile", "Gym profiles"), tr("Equipment, Scheiben, Hanteln, Gewichtsstapel", "Equipment, plates, dumbbells, weight stacks"), onOpenGyms)
            SettingsEntry(
                Icons.Filled.Timer,
                tr("Training und Timer", "Workout and timer"),
                tr("RIR ${if (settings.showRir) "an" else "aus"}, Standardpause ${formatSeconds(settings.restSeconds)}", "RIR ${if (settings.showRir) "on" else "off"}, default rest ${formatSeconds(settings.restSeconds)}"),
                onOpenTraining,
            )
            SettingsEntry(
                Icons.Filled.BarChart,
                tr("Volumen", "Volume"),
                tr("Nebenmuskel-Faktor ${NumberInput.formatWeight(settings.secondaryWeight).localDecimal()}, Richtwerte", "Secondary muscle factor ${NumberInput.formatWeight(settings.secondaryWeight).localDecimal()}, guidelines"),
                onOpenVolume,
            )
            }
        } else {
            GroupTitle(tr("Ernährung", "Nutrition"))
            SettingsGroup {
            SettingsEntry(Icons.Filled.Restaurant, tr("Angaben und Ziel", "Details and goal"), nutrition ?: tr("Noch nicht eingerichtet", "Not set up yet"), onOpenNutrition)
            SettingsEntry(
                Icons.Filled.LunchDining,
                tr("Eigene Lebensmittel", "Custom foods"),
                when (customFoods) {
                    null -> tr("Exportieren", "Export")
                    0 -> tr("Noch keine angelegt", "None created yet")
                    else -> tr("$customFoods angelegt, exportieren", "$customFoods created, export")
                },
                onOpenCustomFoods,
            )
            platform.mealPhotos?.let { reader ->
                val photosOn by LocalAppGraph.current.mealPhotoStore.enabled.collectAsState()
                val model by reader.model.collectAsState()
                SettingsEntry(Icons.Filled.PhotoCamera, tr("Foto-Erkennung", "Photo recognition"), photoSummary(photosOn, model), onOpenPhotos)
            }
            }
        }

        GroupTitle(tr("App", "App"))
        SettingsGroup {
        platform.appInstall?.let { InstallEntry(it) }
        SettingsEntry(
            Icons.Filled.Settings,
            tr("Allgemein und Einheit", "General and unit"),
            tr("Start: ${settings.startArea.label}, ${settings.unit.symbol}", "Start: ${settings.startArea.label}, ${settings.unit.symbol}"),
            onOpenGeneral,
        )
        if (!platform.isDemo) SettingsEntry(Icons.Filled.Save, tr("Daten und Sicherung", "Data and backup"), if (platform.hasBackupFolder) tr("Sicherung, CSV, automatische Sicherung", "Backup, CSV, automatic backup") else tr("Sicherung, CSV, Erinnerung", "Backup, CSV, reminder"), onOpenData)
        SettingsEntry(Icons.Filled.Delete, tr("Papierkorb", "Trash"), tr("Gelöschte Pläne und Trainings, 7 Tage lang", "Deleted plans and workouts, for 7 days"), onOpenTrash)
        if (platform.hasHealth || platform.hasHealthShortcut) SettingsEntry(
            Icons.Filled.FavoriteBorder, platform.healthService,
            if (platform.hasHealth) tr("Gewicht, Körperfett und Trainings abgleichen", "Sync weight, body fat and workouts") else tr("Schritte und Gewicht per Kurzbefehl", "Steps and weight via shortcut"),
            onOpenHealth,
        )
        if (de.gymtracker.core.support.SupportConfig.enabled && !platform.isDemo) {
            SettingsEntry(
                Icons.Filled.Favorite,
                tr("Entwickler unterstützen", "Support the developer"),
                tr("Freiwillig, die App bleibt komplett kostenlos", "Voluntary, the app stays completely free"),
                onOpenSupport,
            )
        }
        if (developerOptions) {
            SettingsEntry(
                Icons.Filled.Build,
                tr("Entwickleroptionen", "Developer options"),
                tr("Schlüssel für Entwickler und Mitwirkende", "Key for developers and contributors"),
                onOpenDeveloper,
            )
        }
        SettingsEntry(Icons.Filled.Info, tr("Lizenzen und Quellen", "Licenses and sources"), tr("Übungsdaten, Körperkarte und verwendete Bibliotheken", "Exercise data, body map and libraries used"), onOpenLicenses)
        SettingsEntry(
            Icons.Filled.NewReleases,
            tr("Stickpump $current (${de.gymtracker.core.release.Changelog.channelOf(current).label})", "Stickpump $current (${de.gymtracker.core.release.Changelog.channelOf(current).label})"),
            tr("Versionsübersicht und Patchnotes", "Version overview and patch notes"),
            onOpenVersion,
        )
        }
        Text(
            tr("Eigene Lizenz: privates Projekt. Die Anzeige der Level und Volumen-Bereiche sind grobe Richtwerte, keine Trainingsberatung.", "Own license: private project. The displayed levels and volume ranges are rough guidelines, not training advice."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun GroupTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { heading() },
    )
}

private val LocalInSettingsGroup = staticCompositionLocalOf { false }

/** Fasst die Einträge eines Abschnitts in einer Karte zusammen. */
@Composable
private fun SettingsGroup(content: @Composable () -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        CompositionLocalProvider(LocalInSettingsGroup provides true) { content() }
    }
}

/** Zeile mit Symbol, Titel und Erklärung; außerhalb einer [SettingsGroup] mit eigener Karte. */
@Composable
internal fun SettingsEntry(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val row: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.secondary)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (LocalInSettingsGroup.current) {
        row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp))
    } else {
        AppCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) { row(Modifier) }
    }
}

internal const val REST_STEP = 15
internal const val SECONDARY_STEP = 0.25

internal fun formatSeconds(seconds: Int): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp).semantics { heading() },
    )
}

@Composable
fun MessageDialog(title: String, message: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    )
}

/** Zeile mit Beschriftung, Wert und −/+-Tasten. Die Tasten sind mindestens 48 dp groß. */
@Composable
internal fun Stepper(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusEnabled: Boolean = true,
    plusEnabled: Boolean = true,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        IconButton(onClick = onMinus, enabled = minusEnabled) {
            Icon(Icons.Filled.Remove, tr("$label verringern", "Decrease $label"))
        }
        Text(value, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 8.dp))
        IconButton(onClick = onPlus, enabled = plusEnabled) {
            Icon(Icons.Filled.Add, tr("$label erhöhen", "Increase $label"))
        }
    }
}


/** Einstellungs-Übersicht samt Navigation, für beide Bereiche gleich; nur die Gruppe des Bereichs wechselt. */
@Composable
fun SettingsHub(nav: androidx.navigation.NavController, area: AppPart) {
    SettingsScreen(
        area = area,
        onOpenExercises = { nav.navigate("exercises/browse") },
        onOpenGyms = { nav.navigate("settings/gyms") },
        onOpenTraining = { nav.navigate("settings/training") },
        onOpenVolume = { nav.navigate("settings/volume") },
        onOpenGeneral = { nav.navigate("settings/general") },
        onOpenData = { nav.navigate("settings/data") },
        onOpenHealth = { nav.navigate("settings/health") },
        onOpenLicenses = { nav.navigate("settings/licenses") },
        onOpenVersion = { nav.navigate("settings/version") },
        onOpenDeveloper = { nav.navigate("settings/developer") },
        onOpenNutrition = { nav.navigate("settings/nutrition") },
        onOpenCustomFoods = { nav.navigate("settings/foods") },
        onOpenPhotos = { nav.navigate("settings/photos") },
        onOpenSupport = { nav.navigate("settings/support") },
        onOpenTrash = { nav.navigate("settings/trash") },
    )
}

/** Unterseiten der Einstellungen, die beide Bereiche teilen. */
fun androidx.navigation.NavGraphBuilder.sharedSettingsRoutes(nav: androidx.navigation.NavController) {
    val back = { nav.popBackStack(); Unit }
    composable("settings/general") { GeneralSettingsScreen(onBack = back) }
    composable("settings/trash") { TrashScreen(onBack = back) }
    composable("settings/data") { DataSettingsScreen(onBack = back) }
    composable("settings/health") { HealthSettingsScreen(onBack = back) }
    composable("settings/nutrition") {
        de.gymtracker.ui.nutrition.NutritionSetupScreen(onCancel = back, onDone = back)
    }
    composable("settings/foods") { CustomFoodsScreen(onBack = back) }
    composable("settings/photos") { MealPhotoSettingsScreen(onBack = back) }
    composable("settings/version") { VersionScreen(onBack = back) }
    composable("settings/developer") { DeveloperOptionsScreen(onBack = back) }
    composable("settings/support") { SupportScreen(onBack = back) }
    composable("settings/licenses") { LicensesScreen(onBack = back) }
}
