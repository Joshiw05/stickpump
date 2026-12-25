package de.gymtracker.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import de.gymtracker.LocalAppGraph
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.release.ReleaseNote
import de.gymtracker.core.release.WhatsNew
import de.gymtracker.data.settings.InstallStore
import de.gymtracker.ui.common.appViewModel

/**
 * Entscheidet einmal pro Start, ob das Neuerungen-Pop-up erscheint, und merkt sich die gesehene Version.
 * Frische Installation oder Wiederherstellung: kein Pop-up, die Version wird still vermerkt.
 */
class WhatsNewViewModel(private val install: InstallStore, private val version: String) : ViewModel() {
    val pending: List<ReleaseNote> = WhatsNew.pending(install.whatsNewSeenVersion, version, install.knownAtStart)
        .also { if (it.isEmpty()) install.markWhatsNewSeen(version) }

    /** Ab welcher Version die Liste gilt, für die Zeile unter der Überschrift. */
    val since: String? = install.whatsNewSeenVersion

    fun dismiss() = install.markWhatsNewSeen(version)
}

/**
 * Kleiner Dialog nach einem Update mit den Neuerungen aus dem Changelog. Nur dort, wo es keinen eigenen Updater gibt
 * (Web-App); unter Android zeigt der Update-Dialog die Änderungen schon vor der Installation.
 * Liefert wahr zurück, solange der Dialog offen ist.
 */
@Composable
fun WhatsNewPrompt(viewModel: WhatsNewViewModel = appViewModel()): Boolean {
    var open by remember { mutableStateOf(viewModel.pending.isNotEmpty()) }
    if (!open || LocalAppGraph.current.platform.hasUpdater) return false
    val notes = viewModel.pending
    val single = notes.size == 1
    AlertDialog(
        onDismissRequest = { viewModel.dismiss(); open = false },
        title = { Text(if (single) tr("Neu in Stickpump ${notes.first().version}", "New in Stickpump ${notes.first().version}") else tr("Neu in Stickpump", "New in Stickpump")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                viewModel.since?.let { Text(tr("Du hattest zuletzt $it.", "You last had $it."), style = MaterialTheme.typography.bodySmall) }
                notes.forEach { r ->
                    if (!single) Text(r.version, style = MaterialTheme.typography.titleSmall)
                    r.notes.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { viewModel.dismiss(); open = false }) { Text(tr("Alles klar", "Got it")) } },
    )
    return true
}
