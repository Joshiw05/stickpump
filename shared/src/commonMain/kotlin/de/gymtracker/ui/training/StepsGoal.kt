package de.gymtracker.ui.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import de.gymtracker.core.health.Steps
import de.gymtracker.core.i18n.tr
import de.gymtracker.data.health.HealthSettings
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.appViewModel
import kotlinx.coroutines.flow.StateFlow

class StepsGoalViewModel(private val settings: HealthSettings) : ViewModel() {
    val goal: StateFlow<Int> = settings.stepsGoal
    fun set(goal: Int) = settings.setStepsGoal(goal)
}

/** Tagesziel für Schritte mit Hinweis, dass die App Schritte nur aus dem Gesundheitsdienst anzeigt. */
@Composable
fun StepsGoalCard(service: String, modifier: Modifier = Modifier, viewModel: StepsGoalViewModel = appViewModel()) {
    val goal by viewModel.goal.collectAsState()
    var text by remember { mutableStateOf(goal.toString()) }
    val typed = text.toIntOrNull()
    val valid = typed != null && typed in Steps.MIN_GOAL..Steps.MAX_GOAL
    fun change(delta: Int) {
        val next = Steps.clampGoal((if (valid) typed!! else goal) + delta)
        viewModel.set(next)
        text = next.toString()
    }
    AppCard(modifier.fillMaxWidth(), animateSize = false) {
        Text(tr("Tagesziel Schritte", "Daily step goal"), style = MaterialTheme.typography.titleMedium)
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(onClick = { change(-Steps.GOAL_STEP) }) { Icon(Icons.Filled.Remove, tr("Ziel senken", "Lower goal")) }
            OutlinedTextField(
                value = text,
                onValueChange = { v ->
                    text = v.filter { it.isDigit() }.take(5)
                    text.toIntOrNull()?.takeIf { it in Steps.MIN_GOAL..Steps.MAX_GOAL }?.let(viewModel::set)
                },
                modifier = Modifier.weight(1f),
                singleLine = true,
                isError = !valid,
                textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                supportingText = if (valid) null else {
                    { Text(tr("${thousands(Steps.MIN_GOAL.toLong())} bis ${thousands(Steps.MAX_GOAL.toLong())}", "${thousands(Steps.MIN_GOAL.toLong())} to ${thousands(Steps.MAX_GOAL.toLong())}")) }
                },
            )
            IconButton(onClick = { change(Steps.GOAL_STEP) }) { Icon(Icons.Filled.Add, tr("Ziel erhöhen", "Raise goal")) }
        }
        Text(
            tr(
                "Stickpump zählt keine Schritte selbst. Die Zahlen werden nur aus $service importiert und angezeigt.",
                "Stickpump does not count steps itself. The numbers are only imported from $service and displayed.",
            ),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
