package de.gymtracker.ui.plans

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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.gymtracker.core.generator.Experience
import de.gymtracker.core.generator.GeneratorInput
import de.gymtracker.core.glossary.GlossaryTerm
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.data.repo.GymRepository
import de.gymtracker.data.repo.ProgramRepository
import de.gymtracker.ui.common.LabelWithInfo
import javax.inject.Inject
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class GeneratorViewModel @Inject constructor(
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

const val MAX_FOCUS = 3

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GeneratorScreen(
    onCreated: (Long) -> Unit,
    onBack: () -> Unit,
    viewModel: GeneratorViewModel = hiltViewModel(),
) {
    val gymName by viewModel.gymName.collectAsState()
    val busy by viewModel.busy.collectAsState()
    var goal by remember { mutableStateOf(ProgramGoal.HYPERTROPHY) }
    var days by remember { androidx.compose.runtime.mutableIntStateOf(4) }
    var minutes by remember { androidx.compose.runtime.mutableIntStateOf(60) }
    var weeks by remember { androidx.compose.runtime.mutableIntStateOf(5) }
    var deload by remember { mutableStateOf(false) }
    var experience by remember { mutableStateOf(Experience.ADVANCED) }
    var activate by remember { mutableStateOf(true) }
    var focus by remember { mutableStateOf(setOf<Muscle>()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Plan generieren") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section("Erfahrung", GlossaryTerm.EXPERIENCE) {
                Experience.entries.forEach { de.gymtracker.ui.common.StickFilterChip(selected = experience == it, onClick = { experience = it }, label = { Text(it.label) }) }
            }
            Text(experience.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Section("Ziel", goalTerm(goal)) {
                ProgramGoal.entries.forEach { de.gymtracker.ui.common.StickFilterChip(selected = goal == it, onClick = { goal = it }, label = { Text(it.label()) }) }
            }
            Section("Trainingstage pro Woche", GlossaryTerm.SPLIT) {
                (2..6).forEach { d -> de.gymtracker.ui.common.StickFilterChip(selected = days == d, onClick = { days = d }, label = { Text("$d") }) }
            }
            Text(splitHint(days, experience), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Section("Dauer pro Training") {
                listOf(45, 60, 75, 90).forEach { m -> de.gymtracker.ui.common.StickFilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text("$m min") }) }
            }
            Section("Wochen im Block", GlossaryTerm.PERIODIZATION) {
                listOf(4, 5, 6, 8).forEach { w -> de.gymtracker.ui.common.StickFilterChip(selected = weeks == w, onClick = { weeks = w }, label = { Text("$w") }) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    LabelWithInfo("Deload-Woche am Ende (optional)", GlossaryTerm.DELOAD)
                    Text("Zusätzliche leichte Woche mit halben Sätzen", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                de.gymtracker.ui.common.StickSwitch(checked = deload, onCheckedChange = { deload = it }, modifier = Modifier.semantics { contentDescription = "Deload-Woche am Ende" })
            }
            LabelWithInfo("Fokus-Muskeln (optional, bis zu $MAX_FOCUS)", GlossaryTerm.FOCUS)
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Als aktiven Plan setzen", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                de.gymtracker.ui.common.StickSwitch(checked = activate, onCheckedChange = { activate = it }, modifier = Modifier.semantics { contentDescription = "Als aktiven Plan setzen" })
            }
            Text(
                "Übungen werden aus dem Equipment von „${gymName ?: "Standard-Gym"}“ gewählt. Den fertigen Plan kannst du anschließend frei bearbeiten.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = { viewModel.generate(GeneratorInput(goal, days, minutes, if (deload) weeks + 1 else weeks, deload, focus, experience), activate, onCreated) },
            ) {
                if (busy) CircularProgressIndicator(Modifier.padding(end = 8.dp)) else Text("Plan erstellen")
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
    if (days <= 3) "Ganzkörper mit wenigen, einfachen Übungen" else "Oberkörper/Unterkörper im Wechsel mit wenigen, einfachen Übungen"
} else when (days) {
    2 -> "Ganzkörper A/B"
    3 -> "Ganzkörper A/B/C"
    4 -> "Oberkörper/Unterkörper"
    5 -> "Ober/Unter + Push/Pull/Beine"
    else -> "Push/Pull/Beine ×2"
}
