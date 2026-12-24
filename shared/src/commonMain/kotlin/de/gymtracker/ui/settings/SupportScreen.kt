package de.gymtracker.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.support.SupportConfig
import de.gymtracker.core.support.SupportPrompt
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.OutlinedButton
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.ui.common.rememberOpenLink

/** "Entwickler unterstützen": freiwilliges Trinkgeld über einen Link im Browser. Schaltet nichts frei. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportScreen(onBack: () -> Unit, viewModel: SupportViewModel = appViewModel()) {
    val contributor by viewModel.contributor.collectAsState()
    val openLink = rememberOpenLink()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Entwickler unterstützen", "Support the developer")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Zurück", "Back")) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                tr("Stickpump bleibt kostenlos", "Stickpump stays free"),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                tr(
                    "Stickpump wird von einer einzelnen Person gebaut, ohne Werbung, ohne Konto und ohne Datensammlung. Wenn dir die App beim Training hilft, freue ich mich über eine freiwillige Unterstützung. Dafür gibt es nichts extra: Alle Funktionen sind für alle da.",
                    "Stickpump is built by a single person, with no ads, no account and no data collection. If the app helps your training, I'd be glad about a voluntary contribution. It unlocks nothing: every feature is available to everyone.",
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = { openLink(SupportConfig.SUPPORT_URL) }, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Freiwillig unterstützen", "Support voluntarily"))
            }
            Text(
                tr(
                    "Der Betrag ist frei wählbar und wird im Browser eingegeben. Das ist keine Spende im steuerlichen Sinn, es gibt keine Spendenquittung. Kein Beitrag? Auch gut: Weitersagen oder einen Fehler melden hilft genauso.",
                    "You choose the amount in your browser. This is not a donation in the tax sense and there is no donation receipt. No contribution? Also fine: telling others or reporting a bug helps just as much.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (SupportConfig.CONTRIBUTOR_PUBLIC_KEY.isNotBlank()) ContributorSection(viewModel, contributor)
        }
    }
}

@Composable
private fun ContributorSection(viewModel: SupportViewModel, contributor: String?) {
    var text by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    Text(
        tr("Entwickler und Mitwirkende", "Developers and contributors"),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp).semantics { heading() },
    )
    if (contributor != null) {
        AppCard(Modifier.fillMaxWidth()) {
            Text(tr("Schlüssel gültig: $contributor", "Key valid: $contributor"), style = MaterialTheme.typography.titleMedium)
            Text(
                tr("Der Hinweis auf dem Dashboard ist ausgeschaltet.", "The hint on the dashboard is switched off."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(onClick = { viewModel.clearKey() }, modifier = Modifier.fillMaxWidth()) { Text(tr("Schlüssel entfernen", "Remove key")) }
    } else {
        Text(
            tr(
                "Du arbeitest an Stickpump mit? Mit einem Mitwirkenden-Schlüssel erscheint der Hinweis auf dem Dashboard nicht mehr. Funktionen schaltet der Schlüssel nicht frei.",
                "Do you work on Stickpump? With a contributor key the hint on the dashboard no longer appears. The key does not unlock any feature.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it; wrong = false },
            label = { Text(tr("Schlüssel einfügen", "Paste key")) },
            isError = wrong,
            supportingText = { if (wrong) Text(tr("Dieser Schlüssel ist ungültig.", "This key is not valid.")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            onClick = { wrong = !viewModel.submitKey(text); if (!wrong) text = "" },
            enabled = text.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(tr("Schlüssel prüfen", "Check key")) }
    }
}

/** Hinweis auf dem Dashboard, siehe [SupportPrompt]. [onOpen] öffnet die Seite, das ✕ blendet ihn bis zum nächsten Block aus. */
@Composable
fun SupportHintCard(finishedWorkouts: Int, workoutRunning: Boolean, onOpen: () -> Unit, viewModel: SupportViewModel = appViewModel()) {
    val contributor by viewModel.contributor.collectAsState()
    val dismissedAt by viewModel.dismissedAt.collectAsState()
    if (!SupportConfig.enabled || !SupportPrompt.shouldShow(finishedWorkouts, dismissedAt, contributor != null, workoutRunning)) return
    AppCard(Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr("Gefällt dir Stickpump?", "Enjoying Stickpump?"), style = MaterialTheme.typography.titleMedium)
                Text(
                    tr(
                        "Schon $finishedWorkouts Trainings geschafft. Die App bleibt kostenlos und nichts wird freigeschaltet. Wenn du magst, unterstütze die Entwicklung freiwillig.",
                        "$finishedWorkouts workouts done. The app stays free and nothing is unlocked. If you like, support its development voluntarily.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(tr("Entwickler unterstützen", "Support the developer"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = { viewModel.dismiss(finishedWorkouts) }) {
                Icon(Icons.Filled.Close, contentDescription = tr("Hinweis schließen", "Dismiss hint"))
            }
        }
    }
}
