package de.gymtracker.ui.training

import de.gymtracker.core.i18n.tr
import de.gymtracker.LocalAppGraph
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.remember
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.stats.WeightComparisons
import kotlin.random.Random
import de.gymtracker.ui.common.Floribaer

/** Schritt 1: Überblick mit Floribär. Schritt 2 (nur mit Spindnummer): die Nummer groß. */
@Composable
fun WorkoutSummaryDialog(summary: WorkoutSummary, unit: WeightUnit, onDone: () -> Unit) {
    var step by rememberSaveable { mutableStateOf(0) }
    val locker = summary.lockerNumber
    val graph = LocalAppGraph.current
    // Jedes Mal ein anderer Vergleich: der zuletzt gezeigte wird gemerkt.
    val comparison = remember {
        val prefs = graph.prefs("summary_fun")
        val last = prefs.getInt("last_comparison", -1).takeIf { it >= 0 }
        WeightComparisons.pick(summary.tonnageKg, Random.Default, last)?.also {
            prefs.edit { putInt("last_comparison", it.index) }
        }
    }
    if (step == 0) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(tr("Training geschafft!", "Workout done!"), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Floribaer()
                    Text(tr("Floribär ist stolz auf dich.", "Floribär is proud of you."), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    Text(summary.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SummaryRow(tr("Dauer", "Duration"), tr("${summary.minutes} Min.", "${summary.minutes} min"))
                        SummaryRow(tr("Übungen", "Exercises"), summary.exerciseCount.toString())
                        SummaryRow(tr("Arbeitssätze", "Working sets"), summary.workingSets.toString())
                        SummaryRow(tr("Bewegtes Gewicht", "Weight moved"), unit.formatTonnage(summary.tonnageKg))
                        if (summary.cardioCount > 0) SummaryRow(tr("Cardio", "Cardio"), summary.cardioCount.toString())
                    }
                    graph.backupReminder?.let { de.gymtracker.ui.settings.BackupAfterWorkout(it) }
                    if (comparison != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            comparison.sentence,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { if (locker == null) onDone() else step = 1 }) {
                    Text(if (locker == null) tr("Fertig", "Done") else tr("Weiter", "Continue"))
                }
            },
        )
    } else {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(tr("Deine Spindnummer", "Your locker number"), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(locker.orEmpty(), fontSize = 64.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(tr("Nicht vergessen, deine Sachen mitzunehmen.", "Don't forget to take your things."), style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = { TextButton(onClick = onDone) { Text(tr("Fertig", "Done")) } },
        )
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

/** Spindnummer eintragen, beim Start des Trainings und über das Menü. */
@Composable
fun LockerDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit, onNeverAsk: (() -> Unit)? = null) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Spindnummer", "Locker number")) },
        text = {
            Column {
                Text(tr("Optional. Nach dem Training wird sie dir noch einmal gezeigt.", "Optional. It is shown to you again after the workout."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(12) },
                    singleLine = true,
                    label = { Text(tr("Nummer", "Number")) },
                    keyboardOptions = KeyboardOptions.Default,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                if (onNeverAsk != null) TextButton(onClick = onNeverAsk, modifier = Modifier.padding(top = 4.dp)) { Text(tr("Nicht mehr fragen", "Don't ask again")) }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text(tr("Speichern", "Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (initial.isBlank()) tr("Überspringen", "Skip") else tr("Abbrechen", "Cancel")) } },
    )
}
