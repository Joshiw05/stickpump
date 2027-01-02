package de.gymtracker.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import de.gymtracker.core.catalog.ExerciseSearch
import de.gymtracker.core.i18n.tr
import de.gymtracker.ui.common.ExerciseDemo
import de.gymtracker.ui.common.IconButton
import de.gymtracker.ui.common.MakerBadge
import de.gymtracker.ui.common.TextButton
import de.gymtracker.ui.common.aboveDock
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.ui.common.makerColor
import de.gymtracker.ui.common.nestedShape

/** Welche Geräte stehen im Gym? Jeder Haken gilt sofort. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GymMachinesScreen(onBack: () -> Unit, viewModel: GymEditViewModel = appViewModel()) {
    val data by viewModel.profile.collectAsState()
    val sections by viewModel.machines.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf("") }
    val words = ExerciseSearch.words(query)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Geräte", "Machines")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Zurück", "Back")) } },
            )
        },
    ) { padding ->
        val chosen = data?.let { it.profile.machines?.toSet() ?: sections.flatMap { s -> s.ids }.toSet() } ?: return@Scaffold
        LazyColumn(Modifier.padding(padding).aboveDock().padding(horizontal = 16.dp)) {
            item(key = "head") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr(
                            "Nicht gewählte Geräte sind im Übungsbrowser, im Plangenerator und beim Übungstausch ausgeblendet, solange dieses Gym ausgewählt ist. Deine Pläne und dein Verlauf bleiben unverändert.",
                            "Machines you don't select are hidden in the exercise browser, the plan generator and exercise swaps while this gym is selected. Your plans and history stay unchanged.",
                        ),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(query, { query = it }, placeholder = { Text(tr("Gerät suchen", "Search machines")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row {
                        TextButton(onClick = { viewModel.setMachines(sections.flatMap { it.ids }.toSet(), true) }) { Text(tr("Alle auswählen", "Select all")) }
                        TextButton(onClick = { viewModel.setMachines(sections.flatMap { it.ids }.toSet(), false) }) { Text(tr("Keine auswählen", "Select none")) }
                    }
                }
            }
            // Je Hersteller eine Karte mit seinen Serien. Die Zeilen bleiben einzeln, damit nur sichtbare Animationen laufen.
            sections.groupBy { it.maker ?: it.title }.forEach { (group, lines) ->
                val hits = lines.associateWith { s -> if (words.isEmpty()) s.machines else s.machines.filter { ExerciseSearch.matches(words, ExerciseSearch.haystack(listOf(it.name, s.title))) } }
                    .filterValues { it.isNotEmpty() }
                if (hits.isEmpty()) return@forEach
                val maker = lines.first().maker
                if (maker != null) item(key = "maker-$maker") {
                    val all = lines.flatMap { it.machines }
                    Segment(first = true, last = false, color = makerColor(maker).copy(alpha = 0.3f)) {
                        MakerBadge(maker)
                        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                            Text(maker, style = MaterialTheme.typography.titleMedium)
                            Count(all, chosen)
                        }
                        AllCheckbox(maker, all, chosen) { viewModel.setMachines(all.flatMap { m -> m.ids }.toSet(), it) }
                    }
                }
                hits.entries.forEachIndexed { i, (s, shown) ->
                    val expanded = words.isNotEmpty() || open == s.title
                    val lastLine = i == hits.size - 1
                    item(key = "section-${s.title}") {
                        Segment(first = maker == null, last = lastLine && !expanded, modifier = Modifier.clickable { open = if (open == s.title) "" else s.title }) {
                            Icon(
                                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (expanded) tr("Zuklappen", "Collapse") else tr("Aufklappen", "Expand"), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(s.line, style = MaterialTheme.typography.titleSmall)
                                Count(s.machines, chosen)
                            }
                            AllCheckbox(s.title, s.machines, chosen) { viewModel.setMachines(s.ids, it) }
                        }
                    }
                    if (expanded) itemsIndexed(shown, key = { _, m -> "${s.title}|${m.name}" }) { n, m ->
                        val on = m.isIn(chosen)
                        Segment(
                            first = false, last = lastLine && n == shown.size - 1,
                            modifier = Modifier.toggleable(value = on, role = Role.Checkbox, onValueChange = { viewModel.setMachines(m.ids, it) }),
                        ) {
                            // Abgewählte Geräte treten zurück.
                            Row(Modifier.weight(1f).alpha(if (on) 1f else 0.5f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(80.dp, 60.dp).clip(nestedShape(10.dp))) { ExerciseDemo(m.motion, Modifier.fillMaxSize(), animate = on) }
                                Column {
                                    Text(m.title, style = MaterialTheme.typography.bodyLarge)
                                    m.model?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                            }
                            Checkbox(checked = on, onCheckedChange = null, modifier = Modifier.padding(horizontal = 12.dp))
                        }
                    }
                }
                item(key = "gap-$group") { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}

/** Zeile einer Karte, die sich über mehrere Listeneinträge zieht. */
@Composable
private fun Segment(first: Boolean, last: Boolean, modifier: Modifier = Modifier, color: Color = Color.Transparent, content: @Composable RowScope.() -> Unit) {
    val top = if (first) 16.dp else 0.dp
    val bottom = if (last) 16.dp else 0.dp
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom)).background(MaterialTheme.colorScheme.surfaceContainerHigh).background(color)
            .then(modifier).heightIn(min = 60.dp).padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

@Composable
private fun Count(machines: List<GymMachine>, chosen: Set<String>) {
    val count = machines.count { it.isIn(chosen) }
    Text(tr("$count von ${machines.size}", "$count of ${machines.size}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun AllCheckbox(name: String, machines: List<GymMachine>, chosen: Set<String>, onSet: (Boolean) -> Unit) {
    val count = machines.count { it.isIn(chosen) }
    TriStateCheckbox(
        state = when (count) { 0 -> ToggleableState.Off; machines.size -> ToggleableState.On; else -> ToggleableState.Indeterminate },
        onClick = { onSet(count < machines.size) },
        modifier = Modifier.semantics { contentDescription = tr("Alle von $name", "All of $name") },
    )
}
