package de.gymtracker.ui.settings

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
import androidx.compose.material3.OutlinedButton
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
import de.gymtracker.data.update.UpdateManager
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.core.release.Changelog
import de.gymtracker.core.release.ReleaseChannel

/** Versionsübersicht: aktuelle Version mit Stand (Alpha oder Beta) und kurze Patchnotes aller Versionen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VersionScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val current = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty().substringBefore('-')
    val manager = remember { UpdateManager(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<UpdateStatus?>(null) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    fun checkNow() {
        scope.launch {
            busy = true; message = null
            try { status = manager.check(current) } catch (e: Exception) { message = e.message ?: "Update-Prüfung fehlgeschlagen." }
            busy = false
        }
    }

    fun installNow(available: UpdateStatus.Available) {
        scope.launch {
            if (!manager.canInstall()) {
                message = "Bitte erlaube Stickpump in den folgenden Einstellungen das Installieren von Apps und tippe danach erneut auf Installieren."
                manager.openInstallPermissionSettings()
                return@launch
            }
            busy = true; message = null; progress = 0f
            try {
                val apk = manager.download(available.release) { progress = it }
                manager.install(apk)
            } catch (e: Exception) {
                message = e.message ?: "Update fehlgeschlagen."
            }
            progress = null; busy = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Version und Patchnotes") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Stickpump $current", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Stand: ${Changelog.channelOf(current).label}. Kein volles Release. Alpha war alles vor der Signierung, Beta ist alles ab Version ${Changelog.FIRST_BETA}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider()
            Text("Update", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            when (val st = status) {
                is UpdateStatus.Available -> {
                    Text("Neue Version ${st.release.version} verfügbar (installiert: ${st.current}).")
                    if (st.release.notes.isNotBlank()) Text(st.release.notes.take(600), style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { installNow(st) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Text(if (progress != null) "Lade herunter …" else "Herunterladen und installieren")
                    }
                    progress?.let { p ->
                        if (p >= 0f) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                        else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Text(
                        "Die APK kommt aus den GitHub-Releases dieser App. Android prüft die Signatur und installiert nur Updates mit demselben Schlüssel. Deine Daten bleiben erhalten.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is UpdateStatus.UpToDate -> Text("Du hast die neueste Version.")
                null -> Text(
                    "Prüft bei GitHub, ob es eine neuere Version gibt. Nur auf Tastendruck, nichts läuft im Hintergrund.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            OutlinedButton(onClick = { checkNow() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(if (busy && progress == null) "Prüfe …" else "Nach Update suchen")
            }
            HorizontalDivider()
            Changelog.releases.forEach { r ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row {
                        Text(
                            "Version ${r.version}" + if (r.version == current) " (installiert)" else "",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f).semantics { heading() },
                        )
                        Text(
                            r.channel.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (r.channel == ReleaseChannel.BETA) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    r.notes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                }
                HorizontalDivider()
            }
        }
    }
}
