package de.gymtracker.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import de.gymtracker.LocalAppGraph
import de.gymtracker.core.i18n.tr
import de.gymtracker.data.health.ShortcutHealthGateway
import de.gymtracker.data.health.SyncResult
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.OutlinedButton
import kotlinx.coroutines.launch

/** Name, unter dem der Kurzbefehl angelegt wird. */
const val HEALTH_SHORTCUT = "Stickpump Health"

/** Inhalt der Text-Aktion; in die Leerzeilen kommen am iPhone die Variablen (Variablen lassen sich nicht kopieren). */
private fun template() = tr("#Schritte\n\n\n#Gewicht\n\n\n#Körperfett\n\n\n#Magermasse\n\n", "#Steps\n\n\n#Weight\n\n\n#BodyFat\n\n\n#LeanMass\n\n")

/** Ein Abschnitt der Anleitung; [copy] ist Beschriftung und Text eines Kopier-Knopfs. */
private class Section(val title: String, val steps: List<String>, val copy: Pair<String, String>? = null)

private fun sections() = listOf(
    Section(
        tr("Anlegen", "Create"),
        listOf(tr("Öffne die App „Kurzbefehle“, tippe oben rechts auf „+“ und nenne den Kurzbefehl genau „$HEALTH_SHORTCUT“.", "Open the “Shortcuts” app, tap “+” at the top right and name the shortcut exactly “$HEALTH_SHORTCUT”.")),
        tr("Namen kopieren", "Copy name") to HEALTH_SHORTCUT,
    ),
    Section(
        tr("Schritte und Gewicht suchen", "Find steps and weight"),
        listOf(
            tr("Füge „Health-Messungen suchen“ hinzu: Typ „Schritte“, Startdatum „in den letzten 30 Tagen“, „Gruppieren nach: Tag“.", "Add “Find Health Samples”: type “Steps”, start date “in the last 30 days”, “Group by: Day”."),
            tr("Füge dieselbe Aktion noch einmal hinzu: Typ „Gewicht“, letzte 30 Tage, „Sortieren nach: Startdatum“, neueste zuerst, Einheit kg.", "Add the same action again: type “Weight”, last 30 days, “Sort by: Start Date”, latest first, unit kg."),
        ),
    ),
    Section(
        tr("Text zusammensetzen", "Assemble the text"),
        listOf(
            tr("Füge die Aktion „Text“ hinzu und setze den kopierten Text ein. Er enthält vier Überschriften mit je zwei Leerzeilen darunter.", "Add the “Text” action and paste the copied text. It contains four headings with two empty lines below each."),
            tr("Setze in die erste Leerzeile unter „#Schritte“ die Variable der Schritt-Suche, tippe sie an, wähle „Startdatum“ und als Datumsformat „ISO 8601“.", "Insert the variable of the steps search in the first empty line below “#Steps”, tap it, choose “Start Date” and the date format “ISO 8601”."),
            tr("Setze in die zweite Leerzeile dieselbe Variable und wähle „Wert“.", "Insert the same variable in the second empty line and choose “Value”."),
            tr("Unter „#Gewicht“ genauso „Startdatum“ (ISO 8601) und „Wert“ der Gewichts-Suche.", "Below “#Weight”, “Start Date” (ISO 8601) and “Value” of the weight search in the same way."),
        ),
        tr("Text kopieren", "Copy text") to template(),
    ),
    Section(
        tr("Abschließen", "Finish"),
        listOf(
            tr("Füge zum Schluss „In die Zwischenablage kopieren“ hinzu.", "Finally add “Copy to Clipboard”."),
            tr("Starte den Kurzbefehl einmal und erlaube den Zugriff auf Health.", "Run the shortcut once and allow access to Health."),
        ),
    ),
    Section(
        tr("Körperwaage (optional)", "Body scale (optional)"),
        listOf(
            tr("Füge zwei weitere Suchen hinzu, wie beim Gewicht: „Körperfettanteil“ und „Fettfreie Körpermasse“.", "Add two more searches like the weight one: “Body Fat Percentage” and “Lean Body Mass”."),
            tr("Setze „Startdatum“ (ISO 8601) und „Wert“ unter „#Körperfett“ und „#Magermasse“. Ohne diese Suchen bleiben die Überschriften einfach leer.", "Put “Start Date” (ISO 8601) and “Value” below “#BodyFat” and “#LeanMass”. Without these searches the headings just stay empty."),
        ),
    ),
)

@Composable
private fun CopyButton(label: String, text: String) {
    val platform = LocalAppGraph.current.platform
    var copied by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { platform.copyText(text); copied = true }, modifier = Modifier.fillMaxWidth()) {
        Text(if (copied) tr("Kopiert", "Copied") else label)
    }
}

@Composable
private fun SetupSection(number: Int, section: Section, open: Boolean, onToggle: () -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
            Text("$number. ${section.title}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(vertical = 4.dp))
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = if (open) tr("Zuklappen", "Collapse") else tr("Aufklappen", "Expand"))
        }
        if (open) Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            section.copy?.let { (label, text) -> CopyButton(label, text) }
            section.steps.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

/** Dashboard: Hinweis, solange noch nichts aus Apple Health eingelesen wurde. */
@Composable
fun HealthShortcutHintCard(onOpen: () -> Unit) {
    val graph = LocalAppGraph.current
    val gateway = graph.healthGateway as? ShortcutHealthGateway ?: return
    var dismissed by remember { mutableStateOf(gateway.hintDismissed) }
    if (!graph.platform.hasHealthShortcut || gateway.configured || dismissed) return
    AppCard(Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(Icons.Filled.FavoriteBorder, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr("Apple Health verbinden", "Connect Apple Health"), style = MaterialTheme.typography.titleMedium)
                Text(tr("Schritte und Gewicht per Kurzbefehl.", "Steps and weight via shortcut."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(tr("Jetzt einrichten", "Set up now"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = { gateway.hintDismissed = true; dismissed = true }) {
                Icon(Icons.Filled.Close, contentDescription = tr("Hinweis schließen", "Dismiss hint"))
            }
        }
    }
}

/** iPhone, Web-App: Anleitung für den Kurzbefehl, ihn starten und das Ergebnis einlesen. */
@Composable
fun HealthShortcutCards() {
    val graph = LocalAppGraph.current
    val gateway = graph.healthGateway as? ShortcutHealthGateway ?: return
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }

    SettingsCard(tr("Einlesen", "Read"), tr("Schritte, Gewicht und Körperwerte der letzten 30 Tage. Erst den Kurzbefehl starten, dann hierher zurück und einlesen.", "Steps, weight and body values of the last 30 days. Run the shortcut first, then come back and read.")) {
        OutlinedButton(onClick = { graph.platform.runHealthShortcut() }, modifier = Modifier.fillMaxWidth()) {
            Text(tr("Kurzbefehl starten", "Run shortcut"))
        }
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                graph.platform.readClipboard { text ->
                    if (text.isBlank()) return@readClipboard
                    scope.launch {
                        message = if (!gateway.store(text)) {
                            tr("Das ist nicht der Text des Kurzbefehls. Prüfe die Zeilen #Schritte und #Gewicht und ob jede Zeile Datum und Wert hat.", "This is not the text of the shortcut. Check the #Steps and #Weight lines and that date and value are both there.")
                        } else when (val r = graph.healthSync.sync()) {
                            is SyncResult.Success -> tr("Eingelesen. Messtage: ${r.imported}. Schritte stehen im Dashboard.", "Done. Days measured: ${r.imported}. Steps are on the dashboard.")
                            is SyncResult.Failed -> tr("Hat nicht geklappt: ${r.message}", "That did not work: ${r.message}")
                            else -> tr("Hat nicht geklappt.", "That did not work.")
                        }
                    }
                }
            },
        ) { Text(tr("Aus Zwischenablage einlesen", "Read from clipboard")) }
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
    Text(tr("Kurzbefehl einrichten (einmal)", "Set up the shortcut (once)"), style = MaterialTheme.typography.titleSmall)
    var open by remember { mutableStateOf<Int?>(null) }
    sections().forEachIndexed { i, section ->
        SetupSection(i + 1, section, open == i) { open = if (open == i) null else i }
    }
}
