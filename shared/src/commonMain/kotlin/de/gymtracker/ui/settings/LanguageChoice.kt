package de.gymtracker.ui.settings

import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import de.gymtracker.core.i18n.AppLanguage
import de.gymtracker.core.i18n.AppLocale
import de.gymtracker.ui.common.AlertDialog
import de.gymtracker.ui.common.StickFilterChip
import de.gymtracker.ui.common.appViewModel

/**
 * Auswahl der App-Sprache für Onboarding und Einstellungen. Eine andere Sprache wird gespeichert und gilt nach
 * einem Neustart der App. Die Texte des Hinweises stehen beider Sprachen wegen schon in der neuen Sprache.
 */
@Composable
fun LanguageChoice(modifier: Modifier = Modifier, viewModel: SettingsViewModel = appViewModel()) {
    var selected by remember { mutableStateOf(viewModel.chosenLanguage ?: AppLocale.language) }
    var restart by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppLanguage.entries.forEach { l ->
            StickFilterChip(
                selected = selected == l,
                onClick = {
                    selected = l
                    viewModel.setLanguage(l)
                    if (l != AppLocale.language) restart = true
                },
                label = { Text(l.nativeName) },
            )
        }
    }
    if (restart) {
        val english = selected == AppLanguage.EN
        if (viewModel.restartsProcess) {
            AlertDialog(
                onDismissRequest = viewModel::restartApp,
                title = { Text(if (english) "Language changed" else "Sprache geändert") },
                text = { Text(if (english) "Stickpump restarts now to switch to English." else "Stickpump startet jetzt neu und wechselt auf Deutsch.") },
                confirmButton = { TextButton(onClick = viewModel::restartApp) { Text(if (english) "Restart" else "Neu starten") } },
            )
        } else {
            // iOS erlaubt keinen Neustart durch die App: Die Wahl ist gespeichert und gilt beim nächsten Öffnen.
            AlertDialog(
                onDismissRequest = { restart = false },
                title = { Text(if (english) "Language changed" else "Sprache geändert") },
                text = {
                    Text(
                        if (english) "Close Stickpump completely (swipe it away in the app switcher) and open it again to switch to English."
                        else "Schließe Stickpump ganz (im App-Wechsler nach oben wischen) und öffne die App neu, um auf Deutsch zu wechseln.",
                    )
                },
                confirmButton = { TextButton(onClick = { restart = false }) { Text("OK") } },
            )
        }
    }
}
