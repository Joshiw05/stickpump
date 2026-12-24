package de.gymtracker.ui.onboarding

import de.gymtracker.core.i18n.tr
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
import de.gymtracker.ui.common.OutlinedButton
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
import de.gymtracker.LocalAppGraph
import de.gymtracker.ui.settings.rememberHealthSetup

/**
 * Nach einer Wiederherstellung (Google Drive, Ordner oder Android-Sicherung): Health-Berechtigungen gehören zum Gerät und
 * kommen nicht mit der Sicherung. Dieser Schritt lässt sich nicht überspringen; "Weiter" geht erst, wenn der Dialog von
 * der Gesundheitsdienst gezeigt wurde (oder der Gesundheitsdienst fehlt). Was dort erlaubt wird, entscheidet der Nutzer.
 */
@Composable
fun HealthConsentScreen(onDone: () -> Unit) {
    val platform = LocalAppGraph.current.platform
    val name = platform.healthService
    var asked by rememberSaveable { mutableStateOf(false) }
    var result by androidx.compose.runtime.remember { mutableStateOf<HealthSetupResult?>(null) }
    val setup = rememberHealthSetup(onResult = { result = it; asked = true })
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Outlined.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                    Text(tr("$name erlauben", "Allow $name"), style = MaterialTheme.typography.headlineSmall)
                }
                Text(
                    tr("Deine Daten sind wiederhergestellt. Die Erlaubnis für $name gehört aber zu diesem Gerät und muss hier neu erteilt werden, ", "Your data is restored. The permission for $name belongs to this device though and has to be granted again here, ") +
                        tr("damit Stickpump Körpergewicht und Körperfett übernehmen und Trainings eintragen darf.", "so Stickpump can import body weight and body fat and record workouts."),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    tr("Im nächsten Dialog entscheidest du, was erlaubt ist. Die Daten bleiben auf deinem Gerät.", "You decide in the next dialog what is allowed. The data stays on your device."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val r = result
                when {
                    !asked -> Button(onClick = setup, modifier = Modifier.fillMaxWidth()) { Text(tr("Mit $name verbinden", "Connect to $name")) }
                    r?.available == false -> Text(
                        tr("$name ist auf diesem Gerät nicht verfügbar. ${platform.healthMissingHint}", "$name is not available on this device. ${platform.healthMissingHint}"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    r != null && !r.readGranted && !r.writeGranted -> {
                        Text(tr("Keine Berechtigung erteilt. Du kannst das später in den Einstellungen nachholen.", "No permission granted. You can do this later in Settings."), style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(onClick = setup) { Text(tr("Erneut fragen", "Ask again")) }
                    }
                    r != null -> {
                        if (r.readGranted) Done(tr("Körperdaten werden übernommen.", "Body data will be imported."))
                        if (r.writeGranted) Done(tr("Trainings werden in $name eingetragen.", "Workouts will be recorded in $name."))
                    }
                    else -> OutlinedButton(onClick = setup) { Text(tr("Erneut fragen", "Ask again")) }
                }
                Spacer(Modifier.size(8.dp))
            }
            Button(onClick = onDone, enabled = asked, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(tr("Weiter", "Continue")) }
        }
    }
}
