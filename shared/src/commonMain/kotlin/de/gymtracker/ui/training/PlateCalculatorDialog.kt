package de.gymtracker.ui.training

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.i18n.localDecimal
import de.gymtracker.ui.common.LocalWeightUnit
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.MaterialTheme
import de.gymtracker.ui.common.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.gym.GymLoad
import de.gymtracker.core.gym.GymLoadSpec
import de.gymtracker.core.gym.PlateCalculator
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.data.repo.GymRepository
import de.gymtracker.data.repo.loadSpec
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class PlateCalcViewModel(
    repo: GymRepository,
) : ViewModel() {
    /** Gewichtsausstattung des Standard-Gyms; solange nichts geladen ist, gelten die Standardwerte. */
    val spec: StateFlow<GymLoadSpec> = repo.observeDefault()
        .map { it?.profile?.loadSpec() ?: GymLoadSpec() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GymLoadSpec())
}

/** Plattenfarben nach internationaler Norm, unbekannte Größen grau. */
private fun plateColor(kg: Double): Color = when (kg) {
    25.0 -> Color(0xFFD32F2F)
    20.0 -> Color(0xFF1976D2)
    15.0 -> Color(0xFFFBC02D)
    10.0 -> Color(0xFF388E3C)
    5.0 -> Color(0xFFEEEEEE)
    else -> Color(0xFF9E9E9E)
}

/** Zeigt, welche Scheiben pro Seite auf die Stange gehören. Rein informativ, ändert keine Daten. */
@Composable
fun PlateCalculatorDialog(
    equipment: Equipment,
    initialKg: Double,
    onDismiss: () -> Unit,
    viewModel: PlateCalcViewModel = appViewModel(),
) {
    val spec by viewModel.spec.collectAsState()
    val unit = LocalWeightUnit.current
    // Gerechnet wird in der Anzeigeeinheit mit Zweistellen-Rundung, damit lb-Scheiben (45, 10, 5 ...) exakt aufgehen.
    fun inUnit(kg: Double) = (unit.fromKg(kg) * 100).roundToInt() / 100.0
    val barKg = if (equipment == Equipment.EZ_BAR) spec.ezBarKg else spec.barKg
    val bar = inUnit(barKg)
    val plates = spec.platesKg.map(::inUnit)
    var text by remember(unit) { mutableStateOf(if (initialKg > 0) unit.format(initialKg) else "") }
    val target = NumberInput.parseWeight(text)
    fun step(from: Double, up: Boolean) = unit.format(GymLoad.next(unit.toKg(from), equipment, spec, up = up))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Scheibenrechner", "Plate calculator")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val cur = target ?: bar
                        text = step(cur, up = false)
                    }) { Text("−") }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text(tr("Gesamtgewicht (${unit.symbol})", "Total weight (${unit.symbol})")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = {
                        val cur = target ?: bar
                        text = step(cur, up = true)
                    }) { Text("+") }
                }
                if (target == null || target <= 0) {
                    Text(tr("Zielgewicht eingeben.", "Enter a target weight."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    val load = PlateCalculator.load(target, bar, plates)
                    Text(tr("Stange ${NumberInput.formatWeight(bar).localDecimal()} ${unit.symbol}", "Bar ${NumberInput.formatWeight(bar).localDecimal()} ${unit.symbol}"), style = MaterialTheme.typography.bodyMedium)
                    if (load.perSide.isEmpty()) {
                        Text(
                            if (target < bar) tr("Ziel liegt unter der Stange.", "Target is below the bar.") else tr("Keine Scheiben nötig.", "No plates needed."),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        Text(tr("Pro Seite: ", "Per side: ") + load.perSide.joinToString(" + ") { NumberInput.formatWeight(it).localDecimal() }, style = MaterialTheme.typography.titleMedium)
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            load.perSide.forEach { p ->
                                Box(
                                    Modifier.width(22.dp).height((28 + p * 2.4).dp.coerceAtMost(90.dp))
                                        .background(plateColor(p), RoundedCornerShape(3.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {}
                            }
                        }
                    }
                    Text(tr("Geladen: ${NumberInput.formatWeight(load.loadedKg).localDecimal()} ${unit.symbol}", "Loaded: ${NumberInput.formatWeight(load.loadedKg).localDecimal()} ${unit.symbol}"), style = MaterialTheme.typography.bodyMedium)
                    if (!load.isExact) {
                        Text(
                            tr("Mit deinen Scheiben nicht exakt ladbar, es fehlen ${NumberInput.formatWeight(load.shortfallKg).localDecimal()} ${unit.symbol}. ", "Cannot be loaded exactly with your plates, ${NumberInput.formatWeight(load.shortfallKg).localDecimal()} ${unit.symbol} missing. ") +
                                tr("Nächster ladbarer Wert darüber: ${step(load.loadedKg, up = true)} ${unit.symbol}.", "Next loadable value above: ${step(load.loadedKg, up = true)} ${unit.symbol}."),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Schließen", "Close")) } },
    )
}
