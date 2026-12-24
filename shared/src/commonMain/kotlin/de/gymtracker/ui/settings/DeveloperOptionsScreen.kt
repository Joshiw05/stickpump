package de.gymtracker.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.support.SupportConfig
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.OutlinedButton
import de.gymtracker.ui.common.appViewModel

/**
 * Entwickleroptionen: erscheinen erst, nachdem man in "Version und Patchnotes" die Versionsnummer freigetippt hat
 * ([de.gymtracker.core.support.DeveloperUnlock]). Enthalten ist der Mitwirkenden-Schlüssel, der den Spendenhinweis ausschaltet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperOptionsScreen(onBack: () -> Unit, viewModel: SupportViewModel = appViewModel()) {
    val contributor by viewModel.contributor.collectAsState()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Entwickleroptionen", "Developer options")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Zurück", "Back")) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                tr("Mitwirkenden-Schlüssel", "Contributor key"),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            if (SupportConfig.CONTRIBUTOR_PUBLIC_KEY.isBlank()) {
                Text(
                    tr("In dieser Version ist noch kein öffentlicher Schlüssel hinterlegt, Schlüssel lassen sich deshalb nicht prüfen.", "This version has no public key yet, so keys cannot be checked."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                ContributorSection(viewModel, contributor)
            }
            OutlinedButton(
                onClick = { viewModel.setDeveloperOptions(false); onBack() },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) { Text(tr("Entwickleroptionen ausblenden", "Hide developer options")) }
        }
    }
}

@Composable
private fun ContributorSection(viewModel: SupportViewModel, contributor: String?) {
    var text by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    if (contributor != null) {
        AppCard(Modifier.fillMaxWidth()) {
            Text(tr("Schlüssel gültig: $contributor", "Key valid: $contributor"), style = MaterialTheme.typography.titleMedium)
            Text(
                tr("Der Spendenhinweis auf dem Dashboard ist ausgeschaltet.", "The donation hint on the dashboard is switched off."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(onClick = { viewModel.clearKey() }, modifier = Modifier.fillMaxWidth()) { Text(tr("Schlüssel entfernen", "Remove key")) }
    } else {
        Text(
            tr(
                "Du arbeitest an Stickpump mit? Mit einem Mitwirkenden-Schlüssel erscheint der Spendenhinweis auf dem Dashboard nicht mehr. Funktionen schaltet der Schlüssel nicht frei.",
                "Do you work on Stickpump? With a contributor key the donation hint on the dashboard no longer appears. The key does not unlock any feature.",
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
