package de.gymtracker.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.gymtracker.core.i18n.tr
import de.gymtracker.ui.AppInstall
import de.gymtracker.ui.AppUpdate
import de.gymtracker.ui.InstallWay
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.rememberOpenLink

private const val ANDROID_APK = "https://github.com/Joshiw05/stickpump/releases/latest/download/Stickpump.apk"

/** Hinweis auf dem Dashboard der Web-App. Verschwindet nach dem Wegtippen und sobald die App installiert ist. */
@Composable
fun InstallHintCard(install: AppInstall) {
    val way by install.way.collectAsState()
    val dismissed by install.hintDismissed.collectAsState()
    var open by remember { mutableStateOf(false) }
    if (way == null || dismissed) return
    AppCard(Modifier.fillMaxWidth(), onClick = { open = true }) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.secondary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr("Stickpump als App einrichten", "Set up Stickpump as an app"), style = MaterialTheme.typography.titleMedium)
                Text(
                    tr("Mit eigenem Symbol, startet auch ohne Internet.", "With its own icon, also starts without internet."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(tr("So geht es", "How it works"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = install::dismissHint) {
                Icon(Icons.Filled.Close, contentDescription = tr("Hinweis schließen", "Dismiss hint"))
            }
        }
    }
    if (open) InstallDialog(install) { open = false }
}

/** Karte "Neue Version geladen" mit Knopf zum Neustart, nur in der Web-App und nur, wenn wirklich eine wartet. */
@Composable
fun UpdateReadyCard(update: AppUpdate) {
    val ready by update.ready.collectAsState()
    if (!ready) return
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.secondary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Neue Version geladen", "New version ready"), style = MaterialTheme.typography.titleMedium)
                Text(
                    tr("Sie gilt beim nächsten Start. Jetzt neu starten geht auch.", "It applies on the next start. You can also restart now."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = update::apply) { Text(tr("Jetzt neu starten", "Restart now")) }
            }
        }
    }
}

/** Eintrag in den Einstellungen, solange die App nicht installiert ist. */
@Composable
fun InstallEntry(install: AppInstall) {
    val way by install.way.collectAsState()
    var open by remember { mutableStateOf(false) }
    if (way == null) return
    SettingsEntry(
        Icons.Filled.Download,
        tr("Als App installieren", "Install as an app"),
        tr("Eigenes Symbol, startet auch ohne Internet", "Own icon, also starts without internet"),
    ) { open = true }
    if (open) InstallDialog(install) { open = false }
}

/** Anleitung passend zum Browser. */
@Composable
private fun InstallDialog(install: AppInstall, onDismiss: () -> Unit) {
    val way = install.way.collectAsState().value ?: return
    val openLink = rememberOpenLink()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Stickpump als App installieren", "Install Stickpump as an app")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                steps(way).forEachIndexed { i, step -> Text(if (steps(way).size > 1) "${i + 1}. $step" else step) }
                notes(way).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        },
        confirmButton = {
            when (way) {
                InstallWay.PROMPT -> Button(onClick = { install.install(); onDismiss() }) { Text(tr("Installieren", "Install")) }
                InstallWay.ANDROID -> Button(onClick = { openLink(ANDROID_APK); onDismiss() }) { Text(tr("Android-App laden", "Get the Android app")) }
                else -> Unit
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Schließen", "Close")) } },
    )
}

private fun steps(way: InstallWay): List<String> = when (way) {
    InstallWay.PROMPT -> listOf(tr("Dein Browser kann Stickpump direkt installieren.", "Your browser can install Stickpump directly."))
    InstallWay.ADDRESS_BAR -> listOf(
        tr("Klicke rechts in der Adressleiste auf das Symbol zum Installieren.", "Click the install icon on the right of the address bar."),
        tr("Bestätige mit „Installieren“.", "Confirm with “Install”."),
    )
    InstallWay.FIREFOX -> listOf(
        tr("Klicke rechts in der Adressleiste auf das Symbol für Web-Apps.", "Click the web apps icon on the right of the address bar."),
        tr("Bestätige das Anheften an die Taskleiste.", "Confirm pinning it to the taskbar."),
    )
    InstallWay.SAFARI_MAC -> listOf(
        tr("Wähle in der Menüleiste „Ablage“ und dann „Zum Dock hinzufügen“ (ab macOS 14).", "Choose “File” in the menu bar, then “Add to Dock” (macOS 14 or later)."),
        tr("Öffne Stickpump über das neue Symbol.", "Open Stickpump from the new icon."),
    )
    InstallWay.IPHONE -> listOf(
        tr("Tippe auf „Teilen“, das Quadrat mit dem Pfeil. Siehst du es nicht, liegt es im Menü deines Browsers neben der Adresse.", "Tap “Share”, the square with the arrow. If you do not see it, look in your browser’s menu next to the address."),
        tr("Wähle „Zum Home-Bildschirm“. Der Eintrag steht weiter unten, manchmal erst nach dem Aufklappen der Liste.", "Choose “Add to Home Screen”. It is further down, sometimes only after expanding the list."),
        tr("Öffne Stickpump über das neue Symbol.", "Open Stickpump from the new icon."),
    )
    InstallWay.ANDROID -> listOf(
        tr("Für Android gibt es eine eigene App. Sie kann mehr als die Web-App, zum Beispiel Health Connect und den Pausen-Timer im Hintergrund.", "There is a separate app for Android. It can do more than the web app, for example Health Connect and the rest timer in the background."),
    )
}

private fun notes(way: InstallWay): List<String> {
    val own = tr("Danach hat Stickpump ein eigenes Fenster und Symbol. Deine Daten bleiben auf diesem Gerät.", "Stickpump then has its own window and icon. Your data stays on this device.")
    val otherBrowser = tr("Jeder Browser speichert getrennt. Hast du hier schon Daten, nimm sie über „Daten und Sicherung“ mit.", "Each browser stores data separately. If you already have data here, take it along via “Data and backup”.")
    val iconSeparate = tr("Der Browser und das Symbol speichern getrennt. Hast du hier schon Daten, nimm sie über „Daten und Sicherung“ mit.", "The browser and the icon store data separately. If you already have data here, take it along via “Data and backup”.")
    return when (way) {
        InstallWay.PROMPT -> listOf(own)
        InstallWay.ADDRESS_BAR -> listOf(
            tr("Kein Symbol da? Dann ist Stickpump hier schon installiert, oder dein Browser kann es nicht. Mit Edge und Chrome geht es.", "No icon? Then Stickpump is already installed here, or your browser does not support it. It works with Edge and Chrome."),
            otherBrowser,
        )
        InstallWay.FIREFOX -> listOf(
            tr("Kein Symbol da? Dann kann dein Browser es nicht. Das geht nur mit Firefox ab Version 143 unter Windows. Öffne app.stickpump.de sonst in Edge oder Chrome.", "No icon? Then your browser does not support it. It only works with Firefox 143 or later on Windows. Otherwise open app.stickpump.de in Edge or Chrome."),
            otherBrowser,
        )
        InstallWay.SAFARI_MAC, InstallWay.IPHONE -> listOf(iconSeparate)
        InstallWay.ANDROID -> listOf(
            tr("Die Web-App lässt sich auch installieren: im Browser-Menü „Zum Startbildschirm hinzufügen“ oder „App installieren“.", "You can also install the web app: in the browser menu choose “Add to Home screen” or “Install app”."),
        )
    }
}
