package de.gymtracker.ui.gym

import de.gymtracker.core.i18n.tr

import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.core.model.WeightUnit
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.data.db.entity.MachineStackEntity

/** Zahlenliste mit Leerzeichen oder Semikolon als Trenner (Komma ist das Dezimalzeichen). */
fun parseNumberList(text: String, unit: WeightUnit = WeightUnit.KG): List<Double>? {
    val parts = text.split(Regex("[\\s;]+")).filter { it.isNotBlank() }
    val values = parts.map { unit.parse(it) ?: return null }
    return if (values.any { it <= 0 }) null else values
}

fun formatNumberList(values: List<Double>, unit: WeightUnit = WeightUnit.KG): String = values.joinToString(" ") { unit.display(it) }

/** Dialog zum Anlegen oder Bearbeiten eines Gewichtsstapels. `template` trägt Profil, Übung und Namen. */
@Composable
fun StackDialog(
    template: MachineStackEntity,
    onDismiss: () -> Unit,
    onSave: (MachineStackEntity) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val unit = LocalWeightUnit.current
    var name by remember(template) { mutableStateOf(template.name) }
    var min by remember(template) { mutableStateOf(if (template.id == 0L && template.maxKg == 0.0) "" else unit.display(template.minKg)) }
    var max by remember(template) { mutableStateOf(if (template.maxKg == 0.0) "" else unit.display(template.maxKg)) }
    var step by remember(template) { mutableStateOf(if (template.stepKg == 0.0) "" else unit.display(template.stepKg)) }
    var addOns by remember(template) { mutableStateOf(formatNumberList(template.addOnWeightsKg, unit)) }

    val minV = unit.parse(min)
    val maxV = unit.parse(max)
    val stepV = unit.parse(step)
    val addV = parseNumberList(addOns, unit)
    val valid = name.isNotBlank() && minV != null && maxV != null && stepV != null && stepV > 0 && maxV >= minV && addV != null
    val num = KeyboardOptions(keyboardType = KeyboardType.Decimal)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Gewichtsstapel", "Weight stack")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(min, { min = it }, label = { Text(tr("Min (${unit.symbol})", "Min (${unit.symbol})")) }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(max, { max = it }, label = { Text("Max (${unit.symbol})") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(step, { step = it }, label = { Text(tr("Schritt (${unit.symbol})", "Step (${unit.symbol})")) }, singleLine = true, keyboardOptions = num, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    addOns, { addOns = it },
                    label = { Text(tr("Zusatzgewichte (${unit.symbol}, optional)", "Add-on weights (${unit.symbol}, optional)")) },
                    placeholder = { Text(tr("z. B. 1,25 2,5", "e.g. 1.25 2.5")) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                if (!valid) {
                    Text(
                        tr("Bitte Werte prüfen: Max ≥ Min, Schritt > 0, Zusatzgewichte mit Leerzeichen trennen.", "Please check the values: max ≥ min, step > 0, separate add-on weights with spaces."),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { onSave(template.copy(name = name.trim(), minKg = minV!!, maxKg = maxV!!, stepKg = stepV!!, addOnWeightsKg = addV!!)) },
            ) { Text(tr("Speichern", "Save")) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text(tr("Löschen", "Delete")) }
                TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) }
            }
        },
    )
}
