package de.gymtracker.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material3.AlertDialog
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
        data.sessions.takeIf { it > 0 }?.let { if (it == 1) "1 Training" else "$it Trainings" },
        data.programs.takeIf { it > 0 }?.let { if (it == 1) "1 Plan" else "$it Pläne" },
    ).joinToString(" und ")
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        icon = { Icon(Icons.Outlined.CloudDownload, contentDescription = null) },
        title = { Text(if (confirmFresh) "Wirklich neu beginnen?" else "Daten aus deinem Google-Konto gefunden") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (confirmFresh) {
                    Text("Die gefundenen Daten ($parts) werden auf diesem Gerät gelöscht. Die App startet danach neu.")
                } else {
                    Text("Die Android-Sicherung hat deine Stickpump-Daten wiederhergestellt: $parts samt Einstellungen.")
                    Text(
                        "Möchtest du sie übernehmen?",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            if (confirmFresh) TextButton(onClick = onFresh) { Text("Löschen und neu beginnen") }
            else TextButton(onClick = onKeep) { Text("Übernehmen") }
        },
        dismissButton = {
            if (confirmFresh) TextButton(onClick = { confirmFresh = false }) { Text("Zurück") }
            else TextButton(onClick = { confirmFresh = true }) { Text("Neu beginnen") }
        },
    )
}
