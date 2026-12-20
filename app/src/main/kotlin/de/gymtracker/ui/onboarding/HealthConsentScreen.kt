package de.gymtracker.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.settings.HealthSetupResult
import de.gymtracker.ui.settings.rememberHealthConnectSetup

/**
 * Nach einer Wiederherstellung (Google Drive, Ordner oder Android-Sicherung): Health-Connect-Berechtigungen gehören zum Gerät und
 * kommen nicht mit der Sicherung. Dieser Schritt lässt sich nicht überspringen; "Weiter" geht erst, wenn der Dialog von
 * Health Connect gezeigt wurde (oder Health Connect fehlt). Was dort erlaubt wird, entscheidet der Nutzer.
 */
@Composable
fun HealthConsentScreen(onDone: () -> Unit) {
    var asked by rememberSaveable { mutableStateOf(false) }
    var result by androidx.compose.runtime.remember { mutableStateOf<HealthSetupResult?>(null) }
    val setup = rememberHealthConnectSetup(onResult = { result = it; asked = true })
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Outlined.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                    Text("Health Connect erlauben", style = MaterialTheme.typography.headlineSmall)
                }
                Text(
                    "Deine Daten sind wiederhergestellt. Die Erlaubnis für Health Connect gehört aber zu diesem Gerät und muss hier neu erteilt werden, " +
                        "damit Stickpump Körpergewicht und Körperfett übernehmen und Trainings eintragen darf.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Im nächsten Dialog entscheidest du, was erlaubt ist. Die Daten bleiben auf deinem Gerät.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val r = result
                when {
                    !asked -> Button(onClick = setup, modifier = Modifier.fillMaxWidth()) { Text("Mit Health Connect verbinden") }
                    r?.available == false -> Text(
                        "Health Connect ist auf diesem Gerät nicht verfügbar. Du kannst es später installieren und in den Einstellungen verbinden.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    r != null && !r.readGranted && !r.writeGranted -> {
                        Text("Keine Berechtigung erteilt. Du kannst das später in den Einstellungen nachholen.", style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(onClick = setup) { Text("Erneut fragen") }
                    }
                    r != null -> {
                        if (r.readGranted) Done("Körperdaten werden übernommen.")
                        if (r.writeGranted) Done("Trainings werden in Health Connect eingetragen.")
                    }
                    else -> OutlinedButton(onClick = setup) { Text("Erneut fragen") }
                }
                Spacer(Modifier.size(8.dp))
            }
            Button(onClick = onDone, enabled = asked, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Weiter") }
        }
    }
}

@Composable
private fun Done(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
