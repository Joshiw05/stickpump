package de.gymtracker.ui.onboarding

import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

/** Erststart nach Neuinstallation: Daten aus der Android-Sicherung (Google-Konto) übernehmen oder neu beginnen. */
@Composable
fun RestoreDialog(data: RestoredData, onKeep: () -> Unit, onFresh: () -> Unit) {
    var confirmFresh by remember { mutableStateOf(false) }
    val parts = listOfNotNull(
        data.sessions.takeIf { it > 0 }?.let { if (it == 1) tr("1 Training", "1 workout") else tr("$it Trainings", "$it workouts") },
        data.programs.takeIf { it > 0 }?.let { if (it == 1) tr("1 Plan", "1 plan") else tr("$it Pläne", "$it plans") },
    ).joinToString(tr(" und ", " and "))
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        icon = { Icon(Icons.Outlined.CloudDownload, contentDescription = null) },
        title = { Text(if (confirmFresh) tr("Wirklich neu beginnen?", "Really start over?") else tr("Daten aus deinem Google-Konto gefunden", "Data found in your Google account")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (confirmFresh) {
                    Text(tr("Die gefundenen Daten ($parts) werden auf diesem Gerät gelöscht. Die App startet danach neu.", "The data found ($parts) will be deleted on this device. The app restarts afterwards."))
                } else {
                    Text(tr("Die Android-Sicherung hat deine Stickpump-Daten wiederhergestellt: $parts samt Einstellungen.", "Android backup has restored your Stickpump data: $parts including settings."))
                    Text(
                        tr("Möchtest du sie übernehmen?", "Do you want to keep it?"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            if (confirmFresh) TextButton(onClick = onFresh) { Text(tr("Löschen und neu beginnen", "Delete and start over")) }
            else TextButton(onClick = onKeep) { Text(tr("Übernehmen", "Keep")) }
        },
        dismissButton = {
            if (confirmFresh) TextButton(onClick = { confirmFresh = false }) { Text(tr("Zurück", "Back")) }
            else TextButton(onClick = { confirmFresh = true }) { Text(tr("Neu beginnen", "Start over")) }
        },
    )
}
