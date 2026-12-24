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
        }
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
