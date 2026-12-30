package de.gymtracker.ui.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import de.gymtracker.ui.common.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import de.gymtracker.ui.common.DialogMotion
import de.gymtracker.ui.common.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import de.gymtracker.ui.common.stringResource
import androidx.compose.ui.unit.dp
import de.gymtracker.shared.resources.*
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.core.time.today
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.format
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

fun Instant.toLocal(): LocalDateTime = toLocalDateTime(TimeZone.currentSystemDefault())
fun LocalDateTime.toInstant(): Instant = toInstant(TimeZone.currentSystemDefault())

/** Datum und Uhrzeit als zwei Knöpfe mit Auswahldialogen. Zukünftige Tage sind nicht wählbar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimeFields(value: LocalDateTime, onChange: (LocalDateTime) -> Unit, modifier: Modifier = Modifier) {
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { showDate = true }) { Text(value.date.format(LocalizedDate.full)) }
        OutlinedButton(onClick = { showTime = true }) { Text(value.format(LocalizedDate.time)) }
    }
    if (showDate) PastDatePickerDialog(value.date, onPick = { onChange(LocalDateTime(it, value.time)) }, onDismiss = { showDate = false })
    if (showTime) {
        val state = rememberTimePickerState(initialHour = value.hour, initialMinute = value.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTime = false },
            text = { TimePicker(state) },
            confirmButton = {
                TextButton(onClick = {
                    onChange(LocalDateTime(value.date, LocalTime(state.hour, state.minute)))
                    showTime = false
                }) { Text(stringResource(Res.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text(stringResource(Res.string.cancel)) } },
        )
    }
}

/** Datumsauswahl; zukünftige Tage sind nicht wählbar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PastDatePickerDialog(date: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = date.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) =
                Instant.fromEpochMilliseconds(utcTimeMillis).toLocalDateTime(TimeZone.UTC).date <= today()
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            DialogMotion()
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date) }
                onDismiss()
            }) { Text(stringResource(Res.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    ) { DatePicker(state) }
}
