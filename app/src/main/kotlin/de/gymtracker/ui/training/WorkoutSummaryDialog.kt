package de.gymtracker.ui.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.stats.WeightComparisons
import kotlin.random.Random
import de.gymtracker.ui.common.Floribaer

/** Schritt 1: Überblick mit Floribär. Schritt 2 (nur mit Spindnummer): die Nummer groß. */
@Composable
fun WorkoutSummaryDialog(summary: WorkoutSummary, unit: WeightUnit, onDone: () -> Unit) {
    var step by rememberSaveable { mutableStateOf(0) }
    val locker = summary.lockerNumber
    val context = LocalContext.current
    // Jedes Mal ein anderer Vergleich: der zuletzt gezeigte wird in den SharedPreferences gemerkt.
    val comparison = remember {
        val prefs = context.getSharedPreferences("summary_fun", android.content.Context.MODE_PRIVATE)
        val last = prefs.getInt("last_comparison", -1).takeIf { it >= 0 }
        WeightComparisons.pick(summary.tonnageKg, Random.Default, last)?.also {
            prefs.edit().putInt("last_comparison", it.index).apply()
        }
    }
    if (step == 0) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Training geschafft!", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Floribaer()
                    Text("Floribär ist stolz auf dich.", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    Text(summary.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SummaryRow("Dauer", "${summary.minutes} Min.")
                        SummaryRow("Übungen", summary.exerciseCount.toString())
                        SummaryRow("Arbeitssätze", summary.workingSets.toString())
                        SummaryRow("Bewegtes Gewicht", unit.formatTonnage(summary.tonnageKg))
                        if (summary.cardioCount > 0) SummaryRow("Cardio", summary.cardioCount.toString())
                    }
                    if (comparison != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Das entspricht etwa ${comparison.text}.",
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
                    Text(if (locker == null) "Fertig" else "Weiter")
                }
            },
        )
    } else {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Deine Spindnummer", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(locker.orEmpty(), fontSize = 64.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text("Nicht vergessen, deine Sachen mitzunehmen.", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = { TextButton(onClick = onDone) { Text("Fertig") } },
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
fun LockerDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Spindnummer") },
        text = {
            Column {
                Text("Optional. Nach dem Training wird sie dir noch einmal gezeigt.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(12) },
                    singleLine = true,
                    label = { Text("Nummer") },
                    keyboardOptions = KeyboardOptions.Default,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (initial.isBlank()) "Überspringen" else "Abbrechen") } },
    )
}
