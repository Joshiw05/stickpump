package de.gymtracker.ui.settings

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
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LunchDining
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.NewReleases
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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

/** Einstellungen als Übersicht: Karten, die je eine Unterseite öffnen. */
@Composable
fun SettingsScreen(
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
    viewModel: SettingsViewModel = appViewModel(),
) {
    val settings by viewModel.settings.collectAsState()
    val nutrition by viewModel.nutritionSummary.collectAsState()
    val customFoods by viewModel.customFoodCount.collectAsState()
    val platform = LocalAppGraph.current.platform
    val current = platform.appVersion
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Einstellungen", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        SettingsEntry(
            Icons.Filled.NewReleases,
            "Stickpump $current (${de.gymtracker.core.release.Changelog.channelOf(current).label})",
            "Versionsübersicht und Patchnotes",
            onOpenVersion,
        )

        GroupTitle("Training")
        SettingsEntry(Icons.Filled.FitnessCenter, "Gym-Profile", "Equipment, Scheiben, Hanteln, Gewichtsstapel", onOpenGyms)
        SettingsEntry(
            Icons.Filled.Timer,
            "Training und Timer",
            "RIR ${if (settings.showRir) "an" else "aus"}, Standardpause ${formatSeconds(settings.restSeconds)}",
            onOpenTraining,
        )
        SettingsEntry(
            Icons.Filled.BarChart,
            "Volumen",
            "Nebenmuskel-Faktor ${NumberInput.formatWeight(settings.secondaryWeight).localDecimal()}, Richtwerte",
            onOpenVolume,
        )

        GroupTitle("Ernährung")
        SettingsEntry(Icons.Filled.Restaurant, "Angaben und Ziel", nutrition ?: "Noch nicht eingerichtet", onOpenNutrition)
        SettingsEntry(
            Icons.Filled.LunchDining,
            "Eigene Lebensmittel",
            when (customFoods) {
                null -> "Exportieren"
                0 -> "Noch keine angelegt"
                else -> "$customFoods angelegt, exportieren"
            },
            onOpenCustomFoods,
        )

        GroupTitle("App")
        SettingsEntry(
            Icons.Filled.Settings,
            "Allgemein und Einheit",
            "Start: ${settings.startArea.label}, ${settings.unit.symbol}",
            onOpenGeneral,
        )
        SettingsEntry(Icons.Filled.Save, "Daten und Sicherung", "Sicherung, CSV, automatische Sicherung", onOpenData)
        SettingsEntry(Icons.Filled.FavoriteBorder, platform.healthService, "Gewicht, Körperfett und Trainings abgleichen", onOpenHealth)
        SettingsEntry(Icons.Filled.Info, "Lizenzen und Quellen", "Übungsdaten, Körperkarte und verwendete Bibliotheken", onOpenLicenses)

        Text(
            "Eigene Lizenz: privates Projekt. Die Anzeige der Level und Volumen-Bereiche sind grobe Richtwerte, keine Trainingsberatung.",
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
        modifier = Modifier.padding(top = 8.dp).semantics { heading() },
    )
}

@Composable
private fun SettingsEntry(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.secondary)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        IconButton(onClick = onMinus, enabled = minusEnabled) {
            Icon(Icons.Filled.Remove, "$label verringern")
        }
        Text(value, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 8.dp))
        IconButton(onClick = onPlus, enabled = plusEnabled) {
            Icon(Icons.Filled.Add, "$label erhöhen")
        }
    }
}
