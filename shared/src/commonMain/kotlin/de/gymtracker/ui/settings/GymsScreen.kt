package de.gymtracker.ui.settings

import de.gymtracker.ui.common.moveItem
import de.gymtracker.ui.common.dockPadding
import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import de.gymtracker.ui.common.AlertDialog
import de.gymtracker.ui.common.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import de.gymtracker.ui.common.FloatingActionButton
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.appViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GymsScreen(
    onOpen: (Long) -> Unit,
    onBack: () -> Unit,
    viewModel: GymsViewModel = appViewModel(),
) {
    val profiles by viewModel.profiles.collectAsState()
    var showCreate by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Gym-Profile", "Gym profiles")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Zurück", "Back")) } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = dockPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    tr("Das Standard-Gym bestimmt Equipment-Filter, Scheiben und Gewichtsstufen für neue Trainings.", "The default gym sets the equipment filter, plates and weight steps for new workouts."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(profiles, key = { it.profile.id }) { g ->
Box(moveItem()) {
                AppCard(Modifier.fillMaxWidth(), onClick = { onOpen(g.profile.id) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(g.profile.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            tr("${g.profile.equipment.size} Equipment-Arten · ${g.stacks.size} Gewichtsstapel", "${g.profile.equipment.size} equipment types · ${g.stacks.size} weight stacks"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (g.profile.isDefault) {
                            AssistChip(onClick = {}, label = { Text(tr("Standard", "Default")) })
                        } else {
                            TextButton(onClick = { viewModel.setDefault(g.profile.id) }) { Text(tr("Als Standard setzen", "Set as default")) }
                        }
                    }
                }
            }
}
            item(key = "create") {
                AppCard(Modifier.fillMaxWidth(), onClick = { showCreate = true }) {
                    Text(tr("+ Gym-Profil anlegen", "+ Add gym profile"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.align(Alignment.CenterHorizontally))
                }
            }
        }
    }
    if (showCreate) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text(tr("Neues Gym", "New gym")) },
            text = { OutlinedTextField(name, { name = it }, label = { Text(tr("Name", "Name")) }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { showCreate = false; viewModel.create(name, onOpen) }) { Text(tr("Anlegen", "Create")) }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
}
