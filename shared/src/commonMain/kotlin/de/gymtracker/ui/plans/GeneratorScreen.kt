package de.gymtracker.ui.plans

import de.gymtracker.ui.common.RevealArrow
import de.gymtracker.ui.common.Reveal
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.aboveDock
import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import de.gymtracker.ui.common.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.generator.Experience
import de.gymtracker.core.generator.GeneratorInput
import de.gymtracker.core.glossary.GlossaryTerm
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.data.repo.GymRepository
import de.gymtracker.data.repo.ProgramRepository
import de.gymtracker.ui.common.LabelWithInfo
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GeneratorViewModel(
    private val programs: ProgramRepository,
    gyms: GymRepository,
) : ViewModel() {
    val gymName = gyms.observeDefault().map { it?.profile?.name }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val busy = MutableStateFlow(false)

    fun generate(input: GeneratorInput, activate: Boolean, onDone: (Long) -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                onDone(programs.generate(input, null, activate, Clock.System.now()).first)
            } finally {
                busy.value = false
            }
        }
    }
}

const val MAX_FOCUS = 6
private const val PERIODIZED_WEEKS = 5

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GeneratorScreen(
    onCreated: (Long) -> Unit,
    onBack: () -> Unit,
    viewModel: GeneratorViewModel = appViewModel(),
) {
    val gymName by viewModel.gymName.collectAsState()
    val busy by viewModel.busy.collectAsState()
    var goal by remember { mutableStateOf(ProgramGoal.HYPERTROPHY) }
    var days by remember { androidx.compose.runtime.mutableIntStateOf(4) }
    var minutes by remember { androidx.compose.runtime.mutableIntStateOf(60) }
    var periodize by remember { mutableStateOf(true) }
    var deload by remember { mutableStateOf(false) }
    var experience by remember { mutableStateOf(Experience.ADVANCED) }
    var activate by remember { mutableStateOf(true) }
    var focus by remember { mutableStateOf(setOf<Muscle>()) }
    var focusOpen by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Plan generieren", "Generate plan")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Zurück", "Back")) } },
            )
        },
        bottomBar = {
            Button(
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().aboveDock().padding(horizontal = 16.dp, vertical = 8.dp),
                onClick = { viewModel.generate(GeneratorInput(goal, days, minutes, if (!periodize) 1 else if (deload) PERIODIZED_WEEKS + 1 else PERIODIZED_WEEKS, periodize && deload, focus, experience), activate, onCreated) },
            ) {
                if (busy) CircularProgressIndicator(Modifier.padding(end = 8.dp)) else Text(tr("Plan erstellen", "Create plan"))
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Section(tr("Erfahrung", "Experience"), GlossaryTerm.EXPERIENCE) {
                Experience.entries.forEach { de.gymtracker.ui.common.StickFilterChip(selected = experience == it, onClick = { experience = it }, label = { Text(it.label) }) }
            }
            Text(experience.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Section(tr("Ziel", "Goal"), goalTerm(goal)) {
                ProgramGoal.entries.forEach { de.gymtracker.ui.common.StickFilterChip(selected = goal == it, onClick = { goal = it }, label = { Text(it.label()) }) }
            }
            }
            }
            AppCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Section(tr("Trainingstage pro Woche", "Training days per week"), GlossaryTerm.SPLIT) {
                (2..6).forEach { d -> de.gymtracker.ui.common.StickFilterChip(selected = days == d, onClick = { days = d }, label = { Text("$d") }) }
            }
            Text(splitHint(days, experience), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Section(tr("Dauer pro Training", "Duration per workout")) {
                listOf(45, 60, 75, 90).forEach { m -> de.gymtracker.ui.common.StickFilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text("$m min") }) }
            }
            }
            }
            AppCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    LabelWithInfo(tr("Periodisierung", "Periodization"), GlossaryTerm.PERIODIZATION)
                    Text(tr("Block über $PERIODIZED_WEEKS Wochen mit steigender Anstrengung. Aus: jede Woche gleich.", "$PERIODIZED_WEEKS week block with rising effort. Off: every week is the same."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                de.gymtracker.ui.common.StickSwitch(checked = periodize, onCheckedChange = { periodize = it }, modifier = Modifier.semantics { contentDescription = tr("Periodisierung", "Periodization") })
            }
            if (periodize) Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    LabelWithInfo(tr("Deload-Woche am Ende (optional)", "Deload week at the end (optional)"), GlossaryTerm.DELOAD)
                    Text(tr("Zusätzliche leichte Woche mit halben Sätzen", "Additional light week with half the sets"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                de.gymtracker.ui.common.StickSwitch(checked = deload, onCheckedChange = { deload = it }, modifier = Modifier.semantics { contentDescription = tr("Deload-Woche am Ende", "Deload week at the end") })
            }
            }
            }
            AppCard(Modifier.fillMaxWidth(), onClick = { focusOpen = !focusOpen }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        LabelWithInfo(tr("Fokus-Muskeln", "Focus muscles"), GlossaryTerm.FOCUS)
                        Text(tr("Optional, bis zu $MAX_FOCUS", "Optional, up to $MAX_FOCUS"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(if (focus.isEmpty()) tr("Keine", "None") else "${focus.size}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    RevealArrow(focusOpen, null)
                }
                Reveal(focusOpen) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Muscle.entries.filter { it != Muscle.NECK }.forEach { m ->
                    de.gymtracker.ui.common.StickFilterChip(
                        selected = m in focus,
                        enabled = m in focus || focus.size < MAX_FOCUS,
                        onClick = { focus = if (m in focus) focus - m else focus + m },
                        label = { Text(m.label) },
                    )
                }
            }
                }
            }
            AppCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Als aktiven Plan setzen", "Set as active plan"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                de.gymtracker.ui.common.StickSwitch(checked = activate, onCheckedChange = { activate = it }, modifier = Modifier.semantics { contentDescription = tr("Als aktiven Plan setzen", "Set as active plan") })
            }
            Text(
                tr("Übungen werden aus dem Equipment von „${gymName ?: "Standard-Gym"}“ gewählt. Den fertigen Plan kannst du anschließend frei bearbeiten.", "Exercises are chosen from the equipment of “${gymName ?: "Default gym"}”. You can edit the finished plan freely afterwards."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Section(title: String, term: GlossaryTerm? = null, content: @Composable () -> Unit) {
    if (term == null) Text(title, style = MaterialTheme.typography.titleSmall) else LabelWithInfo(title, term)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

private fun goalTerm(goal: ProgramGoal) = when (goal) {
    ProgramGoal.STRENGTH -> GlossaryTerm.STRENGTH
    ProgramGoal.HYPERTROPHY -> GlossaryTerm.HYPERTROPHY
    ProgramGoal.POWERBUILDING -> GlossaryTerm.POWERBUILDING
}

private fun splitHint(days: Int, experience: Experience) = if (experience == Experience.BEGINNER) {
    if (days <= 3) tr("Ganzkörper mit wenigen, einfachen Übungen", "Full body with few, simple exercises") else tr("Oberkörper/Unterkörper im Wechsel mit wenigen, einfachen Übungen", "Alternating upper/lower body with few, simple exercises")
} else when (days) {
    2 -> tr("Ganzkörper A/B", "Full body A/B")
    3 -> tr("Ganzkörper A/B/C", "Full body A/B/C")
    4 -> tr("Oberkörper/Unterkörper", "Upper/Lower")
    5 -> tr("Ober/Unter + Push/Pull/Beine", "Upper/Lower + Push/Pull/Legs")
    else -> tr("Push/Pull/Beine ×2", "Push/Pull/Legs ×2")
}
