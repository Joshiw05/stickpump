package de.gymtracker.ui.nav

import de.gymtracker.core.i18n.tr

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable

/** Auswahl hinter dem "+"-Button: welches Training soll laufen? */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartWorkoutSheet(
    choices: List<StartChoice>,
    programName: String?,
    weekLabel: String?,
    onDismiss: () -> Unit,
    onPick: (StartChoice) -> Unit,
    onOpenPlans: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                tr("Training starten", "Start workout"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            val running = choices.filterIsInstance<StartChoice.Continue>().firstOrNull()
            if (running != null) {
                Row(
                    headline = tr("Laufendes Training fortsetzen", "Resume running workout"),
                    supporting = running.name.ifBlank { null },
                    icon = { Icon(Icons.Filled.PlayArrow, null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = { onPick(running) },
                )
                Text(
                    tr("Ein anderes Training kannst du starten, sobald das laufende beendet oder verworfen ist.", "You can start another workout once the running one is finished or discarded."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
                return@Column
            }
            val days = choices.filterIsInstance<StartChoice.PlanDay>()
            if (days.isNotEmpty()) {
                Text(
                    listOfNotNull(programName, weekLabel).joinToString(" · "),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
                days.forEach { d ->
                    Row(
                        headline = d.dayName,
                        supporting = if (d.isNext) tr("Als Nächstes dran", "Up next") else null,
                        icon = {
                            Icon(
                                Icons.Filled.FitnessCenter,
                                null,
                                tint = if (d.isNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        onClick = { onPick(d) },
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
            }
            Row(
                headline = tr("Freies Training", "Free workout"),
                supporting = tr("Ohne Plan, Übungen selbst hinzufügen", "No plan, add exercises yourself"),
                icon = { Icon(Icons.Filled.Add, null) },
                onClick = { onPick(StartChoice.Free) },
            )
            Row(
                headline = if (days.isEmpty()) tr("Plan anlegen oder aktivieren", "Create or activate a plan") else tr("Anderen Plan wählen", "Choose another plan"),
                supporting = null,
                icon = { Icon(Icons.AutoMirrored.Filled.List, null) },
                onClick = onOpenPlans,
            )
        }
    }
}

@Composable
private fun Row(headline: String, supporting: String?, icon: @Composable () -> Unit, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(headline, fontWeight = FontWeight.SemiBold) },
        supportingContent = supporting?.let { { Text(it) } },
        leadingContent = icon,
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 4.dp),
    )
}
