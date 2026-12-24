package de.gymtracker.ui.settings

import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import de.gymtracker.ui.common.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxWidth
import de.gymtracker.core.release.UpdateStatus
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import de.gymtracker.LocalAppGraph
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.core.release.Changelog
import de.gymtracker.core.release.ReleaseChannel

/** Prüft auf Tastendruck bei GitHub nach einer neuen Version. */
@Composable
fun UpdateSection() {
    val platform = LocalAppGraph.current.platform
    val updater = platform.updater ?: return
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<UpdateStatus?>(null) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    fun checkNow() {
        scope.launch {
            busy = true; message = null
            try { status = updater.check(platform.appVersion) } catch (e: Exception) { message = e.message ?: tr("Update-Prüfung fehlgeschlagen.", "Update check failed.") }
            busy = false
        }
    }

    fun installNow(available: UpdateStatus.Available) {
        scope.launch {
            busy = true; message = null; progress = 0f
            try {
                updater.install(available.release) { progress = it }
            } catch (e: Exception) {
                message = e.message ?: tr("Update fehlgeschlagen.", "Update failed.")
            }
            progress = null; busy = false
        }
    }

     HorizontalDivider()
     Text(tr("Update", "Update"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
     when (val st = status) {
         is UpdateStatus.Available -> {
             Text(tr("Neue Version ${st.release.version} verfügbar (installiert: ${st.current}).", "New version ${st.release.version} available (installed: ${st.current})."))
             if (st.release.notes.isNotBlank()) Text(st.release.notes.take(600), style = MaterialTheme.typography.bodySmall)
             Button(onClick = { installNow(st) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                 Text(if (progress != null) tr("Lade herunter …", "Downloading …") else updater.installLabel)
             }
             progress?.let { p ->
                 if (p >= 0f) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                 else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
             }
             Text(
                 updater.installHint,
                 style = MaterialTheme.typography.bodySmall,
                 color = MaterialTheme.colorScheme.onSurfaceVariant,
             )
         }
         is UpdateStatus.UpToDate -> Text(tr("Du hast die neueste Version.", "You have the latest version."))
         null -> Text(
             tr("Prüft bei GitHub, ob es eine neuere Version gibt. Nur auf Tastendruck, nichts läuft im Hintergrund.", "Checks GitHub for a newer version. Only on tap, nothing runs in the background."),
             style = MaterialTheme.typography.bodySmall,
             color = MaterialTheme.colorScheme.onSurfaceVariant,
         )
     }
     message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
     OutlinedButton(onClick = { checkNow() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
         Text(if (busy && progress == null) tr("Prüfe …", "Checking …") else tr("Nach Update suchen", "Check for updates"))
     }
}
