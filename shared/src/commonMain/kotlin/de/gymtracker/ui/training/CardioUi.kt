package de.gymtracker.ui.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsRun
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.model.ExerciseCategory
import de.gymtracker.core.workout.CardioEntry
import de.gymtracker.core.workout.CardioMath
import de.gymtracker.data.db.entity.CardioLogEntity
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.SessionExerciseWithSets
import de.gymtracker.shared.resources.*
import de.gymtracker.ui.common.stringResource
import de.gymtracker.ui.theme.appColors

val ExerciseEntity.isCardio: Boolean get() = category == ExerciseCategory.CARDIO

fun CardioLogEntity.label(): String = CardioMath.label(activity)
fun CardioLogEntity.summary(): String = CardioMath.summary(activity, durationSeconds, distanceMeters, inclinePercent, kcal)

/** Einheiten, die zu dieser Cardioübung eingetragen sind. */
fun List<CardioLogEntity>.of(ex: SessionExerciseWithSets): List<CardioLogEntity> =
    if (ex.exercise.isCardio) filter { it.exerciseId == ex.exercise.id }.sortedBy { it.performedAt } else emptyList()

/** Einheiten ohne passende Übung im Training: Sie stehen als eigene Karte. */
fun List<CardioLogEntity>.loose(exercises: List<SessionExerciseWithSets>): List<CardioLogEntity> {
    val shown = exercises.filter { it.exercise.isCardio }.map { it.exercise.id }.toSet()
    return filter { it.exerciseId !in shown }.sortedBy { it.performedAt }
}

@Composable
internal fun CardioCard(log: CardioLogEntity, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        de.gymtracker.ui.common.Nested(22.dp, 16.dp) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.DirectionsRun, null, tint = MaterialTheme.appColors.green, modifier = Modifier.padding(end = 12.dp))
                Column(Modifier.weight(1f)) {
                    Text(log.label(), style = MaterialTheme.typography.titleMedium)
                    Text(log.summary(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, stringResource(Res.string.set_delete)) }
            }
        }
    }
}

/**
 * Trägt eine Cardio-Einheit ein. Mit [exercise] steht die Aktivität fest, sonst wählt man sie aus.
 * Die Steigung erscheint nur am Laufband.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CardioDialog(
    onDismiss: () -> Unit,
    onSave: (CardioEntry) -> Unit,
    exercise: ExerciseEntity? = null,
    targetMinutes: Int? = null,
) {
    var activity by remember {
        mutableStateOf(exercise?.let { CardioMath.activityOf(it.externalId, it.name) } ?: CardioMath.ACTIVITIES.first())
    }
    var minutes by remember { mutableStateOf(targetMinutes?.toString().orEmpty()) }
    var km by remember { mutableStateOf("") }
    var incline by remember { mutableStateOf("") }
    var kcalText by remember { mutableStateOf("") }
    val seconds = CardioMath.parsePositive(minutes)?.let { (it * 60).toInt() }?.takeIf { it > 0 }
    val meters = CardioMath.parsePositive(km)?.let { it * 1000 }
    val percent = CardioMath.parsePositive(incline)?.takeIf { it <= CardioMath.MAX_INCLINE }
    val kcal = kcalText.trim().toIntOrNull()?.takeIf { it in 1..CardioMath.MAX_KCAL }
    val hasIncline = CardioMath.hasIncline(activity)
    val kmInvalid = km.isNotBlank() && meters == null
    // 0 % ist am Laufband eine normale Angabe und heißt "keine Steigung".
    val inclineInvalid = hasIncline && incline.isNotBlank() && percent == null && incline.trim().replace(',', '.').toDoubleOrNull() != 0.0
    val kcalInvalid = kcalText.isNotBlank() && kcal == null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(exercise?.name ?: stringResource(Res.string.workout_add_cardio)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (exercise == null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CardioMath.ACTIVITIES.forEach { a ->
                            de.gymtracker.ui.common.StickFilterChip(selected = a == activity, onClick = { activity = a }, label = { Text(CardioMath.label(a)) })
                        }
                    }
                }
                CardioField(minutes, { minutes = it }, stringResource(Res.string.cardio_minutes))
                CardioField(km, { km = it }, stringResource(Res.string.cardio_km), kmInvalid)
                if (hasIncline) CardioField(incline, { incline = it }, tr("Steigung (%, optional)", "Incline (%, optional)"), inclineInvalid)
                CardioField(kcalText, { kcalText = it }, tr("Kalorien (kcal, optional)", "Calories (kcal, optional)"), kcalInvalid, KeyboardType.Number)
            }
        },
        confirmButton = {
            TextButton(
                enabled = seconds != null && !kmInvalid && !inclineInvalid && !kcalInvalid,
                onClick = { onSave(CardioEntry(activity, seconds!!, meters, percent.takeIf { hasIncline }, kcal, exercise?.id)) },
            ) { Text(stringResource(Res.string.edit_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

@Composable
private fun CardioField(value: String, onChange: (String) -> Unit, label: String, invalid: Boolean = false, keyboard: KeyboardType = KeyboardType.Decimal) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        isError = invalid,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth(),
    )
}
