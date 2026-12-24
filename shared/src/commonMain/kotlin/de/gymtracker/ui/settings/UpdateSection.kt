package de.gymtracker.ui.settings

import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import de.gymtracker.core.release.ReleaseText
import de.gymtracker.core.release.RemoteRelease
import de.gymtracker.ui.common.StickSwitch
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import de.gymtracker.core.release.Changelog
import de.gymtracker.core.release.ReleaseChannel

/**
 * Knopf zum Laden und Installieren mit Fortschritt, Prüfanimation und Fehlermeldung. Gemeinsam für die Versionsseite
 * und den Hinweis beim Start.
 */
@Composable
fun UpdateInstallBlock(release: RemoteRelease) {
    val updater = LocalAppGraph.current.platform.updater
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val verify by updater.verification.collectAsState()
    DisposableEffect(Unit) { onDispose { updater.clearVerification() } }

    Button(
        onClick = {
            scope.launch {
                busy = true; message = null; progress = 0f
                try {
                    updater.install(release) { progress = it }
                } catch (e: Exception) {
                    message = e.message ?: tr("Update fehlgeschlagen.", "Update failed.")
                }
                progress = null; busy = false
            }
        },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (progress != null) tr("Lade herunter …", "Downloading …") else updater.installLabel)
    }
    progress?.let { p ->
        if (p >= 0f) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
        else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
    verify?.let { UpdateVerifyPanel(it) }
    message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    Text(
        updater.installHint,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Release-Text von GitHub, ohne die Markdown-Zeichen und mit antippbaren Links. */
@Composable
fun ReleaseNotes(markdown: String) {
    val linkStyle = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ReleaseText.parse(markdown).forEach { line ->
            val text = buildAnnotatedString {
                line.spans.forEach { span ->
                    val url = span.url
                    withStyle(SpanStyle(fontWeight = if (span.bold) FontWeight.Bold else null)) {
                        if (url != null) withLink(LinkAnnotation.Url(url, linkStyle)) { append(span.text) } else append(span.text)
                    }
                }
            }
            when {
                line.heading -> Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                line.bullet -> Row {
                    Text("•  ", style = MaterialTheme.typography.bodySmall)
                    Text(text, style = MaterialTheme.typography.bodySmall)
                }
                else -> Text(text, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Prüft auf Tastendruck bei GitHub nach einer neuen Version. Unter Android zusätzlich einmal beim Start (abschaltbar). */
@Composable
fun UpdateSection() {
    val graph = LocalAppGraph.current
    val platform = graph.platform
    val updater = platform.updater
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<UpdateStatus?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val settings by graph.settings.settings.collectAsState()

    fun checkNow() {
        scope.launch {
            busy = true; message = null
            try { status = updater.check(platform.appVersion) } catch (e: Exception) { message = e.message ?: tr("Update-Prüfung fehlgeschlagen.", "Update check failed.") }
            busy = false
        }
    }

    HorizontalDivider()
    Text(tr("Update", "Update"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
    when (val st = status) {
        is UpdateStatus.Available -> {
            Text(tr("Neue Version ${st.release.version} verfügbar (installiert: ${st.current}).", "New version ${st.release.version} available (installed: ${st.current})."))
            ReleaseNotes(st.release.notes)
            UpdateInstallBlock(st.release)
        }
        is UpdateStatus.UpToDate -> Text(tr("Du hast die neueste Version.", "You have the latest version."))
        null -> Text(
            if (updater.checksOnStart) tr("Prüft bei GitHub, ob es eine neuere Version gibt.", "Checks GitHub for a newer version.")
            else tr("Prüft bei GitHub, ob es eine neuere Version gibt. Nur auf Tastendruck, nichts läuft im Hintergrund.", "Checks GitHub for a newer version. Only on tap, nothing runs in the background."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    OutlinedButton(onClick = { checkNow() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Text(if (busy) tr("Prüfe …", "Checking …") else tr("Nach Update suchen", "Check for updates"))
    }
    if (updater.checksOnStart) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(tr("Beim Start nach Updates suchen", "Check for updates on start"), Modifier.weight(1f))
            StickSwitch(checked = settings.autoUpdateCheck, onCheckedChange = graph.settings::setAutoUpdateCheck)
        }
        Text(
            tr("Fragt beim App-Start einmal die öffentliche Release-Liste bei GitHub ab (GitHub sieht dabei deine IP-Adresse). Installiert wird nie ohne deine Bestätigung.", "Asks GitHub's public release list once when the app starts (GitHub sees your IP address). Nothing is ever installed without your confirmation."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Ob in diesem Prozess schon beim Start geprüft wurde. */
private object StartupCheck { var done = false }

/**
 * Prüft beim Start einmal nach einem Update (nur wo die Plattform es erlaubt und der Schalter an ist) und zeigt dann einen
 * Dialog mit Installieren oder Später. Fehler (kein Netz, Limit) bleiben still, der Nutzer hat nichts angefragt.
 */
@Composable
fun StartupUpdatePrompt() {
    val graph = LocalAppGraph.current
    val updater = graph.platform.updater
    val enabled by graph.settings.settings.collectAsState()
    var available by remember { mutableStateOf<UpdateStatus.Available?>(null) }
    var dismissed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!updater.checksOnStart || StartupCheck.done || !graph.settings.current.autoUpdateCheck) return@LaunchedEffect
        StartupCheck.done = true
        available = try { updater.check(graph.platform.appVersion) as? UpdateStatus.Available } catch (e: Exception) { null }
    }
    val a = available ?: return
    if (dismissed || !enabled.autoUpdateCheck) return
    val verify by updater.verification.collectAsState()
    val installing = verify != null
    AlertDialog(
        onDismissRequest = { if (!installing) dismissed = true },
        title = { Text(tr("Neue Version ${a.release.version}", "New version ${a.release.version}")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Installiert ist ${a.current}.", "You have ${a.current} installed."), style = MaterialTheme.typography.bodySmall)
                ReleaseNotes(a.release.notes)
                UpdateInstallBlock(a.release)
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { dismissed = true }, enabled = !installing) { Text(tr("Später", "Later")) } },
    )
}
