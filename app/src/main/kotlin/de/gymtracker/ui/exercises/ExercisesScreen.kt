package de.gymtracker.ui.exercises

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import de.gymtracker.R
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Muscle
import de.gymtracker.data.db.entity.ExerciseWithMuscles

@Composable
fun ExercisesScreen(
    onOpen: (Long) -> Unit,
    onCreate: () -> Unit,
    showCreate: Boolean = true,
    viewModel: ExercisesViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsState()
    val equipment by viewModel.equipment.collectAsState()
    val muscle by viewModel.muscle.collectAsState()
    val strengthOnly by viewModel.strengthOnly.collectAsState()
    val gymOnly by viewModel.gymOnly.collectAsState()
    val exercises by viewModel.exercises.collectAsState()
    val brand by viewModel.brand.collectAsState()
    val line by viewModel.line.collectAsState()

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.query.value = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text(stringResource(R.string.exercises_search)) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.query.value = "" }) { Icon(Icons.Filled.Clear, "Suche leeren") }
                    }
                },
                singleLine = true,
            )
            // Gerätesuche: Hersteller (und Linie) wählen, um Übungen am konkreten Gerät zu finden.
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = brand == null,
                        onClick = { viewModel.selectBrand(null) },
                        label = { Text("Alle Geräte") },
                    )
                }
                items(viewModel.catalog.index.brands) { b ->
                    FilterChip(
                        selected = brand == b,
                        onClick = { viewModel.selectBrand(if (brand == b) null else b) },
                        label = { Text(b) },
                    )
                }
            }
            if (brand != null) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(viewModel.catalog.index.lines(brand)) { l ->
                        FilterChip(
                            selected = line == l,
                            onClick = { viewModel.selectLine(l) },
                            label = { Text(l) },
                        )
                    }
                }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = strengthOnly,
                        onClick = { viewModel.strengthOnly.value = !strengthOnly },
                        label = { Text(stringResource(R.string.exercises_strength_only)) },
                    )
                }
                item {
                    FilterChip(
                        selected = gymOnly,
                        onClick = { viewModel.gymOnly.value = !gymOnly },
                        label = { Text("Nur mein Gym") },
                    )
                }
                items(Equipment.entries.toList()) { e ->
                    FilterChip(
                        selected = e in equipment,
                        onClick = { viewModel.toggleEquipment(e) },
                        label = { Text(e.label) },
                    )
                }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = muscle == null,
                        onClick = { viewModel.selectMuscle(null) },
                        label = { Text(stringResource(R.string.exercises_all_muscles)) },
                    )
                }
                items(Muscle.entries.toList()) { m ->
                    FilterChip(
                        selected = muscle == m,
                        onClick = { viewModel.selectMuscle(if (muscle == m) null else m) },
                        label = { Text(m.label) },
                    )
                }
            }
            // Unterkategorien öffnen sich erst, wenn ein Hauptmuskel gewählt ist (z. B. Brust -> obere/mittlere/untere).
            val subgroups = muscle?.let { de.gymtracker.core.model.MuscleSubgroup.of(it) }.orEmpty()
            if (subgroups.isNotEmpty()) {
                val subgroup by viewModel.subgroup.collectAsState()
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        FilterChip(
                            selected = subgroup == null,
                            onClick = { viewModel.selectSubgroup(null) },
                            label = { Text("Alle") },
                        )
                    }
                    items(subgroups) { sg ->
                        FilterChip(
                            selected = subgroup == sg,
                            onClick = { viewModel.selectSubgroup(if (subgroup == sg) null else sg) },
                            label = { Text(sg.label) },
                        )
                    }
                }
            }
            if (exercises.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.exercises_empty))
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                    items(exercises, key = { it.exercise.id }) { ex ->
                        ExerciseRow(ex, viewModel.catalog, onClick = { onOpen(ex.exercise.id) })
                    }
                }
            }
        }
        if (showCreate) {
            FloatingActionButton(
                onClick = onCreate,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            ) { Icon(Icons.Filled.Add, stringResource(R.string.exercises_add)) }
        }
    }
}

@Composable
private fun ExerciseRow(ex: ExerciseWithMuscles, catalog: de.gymtracker.data.machines.MachineCatalog, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        de.gymtracker.ui.common.ExerciseDemo(
            motion = androidx.compose.runtime.remember(ex.exercise, ex.primary) { catalog.motionFor(ex.exercise, ex.primary) },
            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)),
            animate = false,
        )
        Column(Modifier.weight(1f)) {
            Text(ex.exercise.name, style = MaterialTheme.typography.titleMedium, maxLines = 2)
            Text(
                text = (ex.primary.map { it.label } + ex.exercise.equipment.label).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
