package de.gymtracker.ui.settings

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.i18n.localDecimal
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.time.today
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.data.db.entity.CustomFoodEntity
import de.gymtracker.data.nutrition.FoodJson
import de.gymtracker.data.nutrition.FoodRepository
import de.gymtracker.shared.resources.*
import de.gymtracker.ui.common.OutlinedButton
import de.gymtracker.ui.common.PickedFile
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.ui.common.rememberSaveFile
import de.gymtracker.ui.common.rememberShareFile
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

data class CustomFoodsState(val foods: List<CustomFoodEntity>, val excluded: Set<Long>) {
    val chosen: List<CustomFoodEntity> get() = foods.filter { it.id !in excluded }
}

class CustomFoodsViewModel(foods: FoodRepository) : ViewModel() {
    /** Abgewählte Einträge, alles andere wird exportiert. */
    private val excluded = MutableStateFlow(emptySet<Long>())

    /** Null, bis die Liste geladen ist. */
    val state: StateFlow<CustomFoodsState?> = combine(foods.observeCustom(), excluded, ::CustomFoodsState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun toggle(id: Long) {
        excluded.value = excluded.value.let { if (id in it) it - id else it + id }
    }

    /** Wählt alle aus, oder keinen, wenn schon alle ausgewählt sind. */
    fun toggleAll() {
        val s = state.value ?: return
        excluded.value = if (s.chosen.size == s.foods.size) s.foods.map { it.id }.toSet() else emptySet()
    }
}

/** Eigene Lebensmittel auswählen und als Datei weitergeben, damit sie in die mitgelieferte Datenbank kommen. */
@Composable
fun CustomFoodsScreen(onBack: () -> Unit, viewModel: CustomFoodsViewModel = appViewModel()) {
    val state by viewModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    val json = { FoodJson.toJson(state?.chosen.orEmpty()) }
    fun run(action: suspend () -> Unit) {
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = tr("Export fehlgeschlagen: ${e.message ?: e::class.simpleName}", "Export failed: ${e.message ?: e::class.simpleName}")
            }
        }
    }
    val share = rememberShareFile(MIME)
    val save = rememberSaveFile(MIME) { file: PickedFile -> run { file.writeText(json()) } }

    CustomFoodsContent(
        state, onBack, viewModel::toggle, viewModel::toggleAll,
        onShare = { run { share(fileName(), json()) } },
        onSave = { save(fileName()) },
    )
    error?.let { MessageDialog(tr("Hat nicht geklappt", "That did not work"), it) { error = null } }
}

private const val MIME = "application/json"
private fun fileName() = "Stickpump-Lebensmittel-${today()}.json"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomFoodsContent(
    state: CustomFoodsState?,
    onBack: () -> Unit,
    onToggle: (Long) -> Unit,
    onToggleAll: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Eigene Lebensmittel", "Custom foods")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back)) } },
            )
        },
        bottomBar = {
            val count = state?.chosen?.size ?: 0
            if (!state?.foods.isNullOrEmpty()) Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = onShare, enabled = count > 0, modifier = Modifier.fillMaxWidth()) { Text(tr("$count Lebensmittel exportieren", "Export $count foods")) }
                OutlinedButton(onClick = onSave, enabled = count > 0, modifier = Modifier.fillMaxWidth()) { Text(tr("Als Datei speichern", "Save as file")) }
            }
        },
    ) { padding ->
        if (state == null) return@Scaffold
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Text(
                    if (state.foods.isEmpty()) tr("Noch keine eigenen Lebensmittel. Du legst sie in der Ernährung an, wenn die Suche oder der Barcode-Scan nichts findet.", "No custom foods yet. You create them in Nutrition when search or barcode scan finds nothing.")
                    else tr("Exportiere deine Einträge als Datei und lade sie bei Claude hoch. Nach der Prüfung kommen sie mit einem Update in die Datenbank für alle.", "Export your entries as a file and upload it to Claude. After review they go into the database for everyone with an update."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            if (state.foods.isNotEmpty()) item {
                TextButton(onClick = onToggleAll, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(if (state.chosen.size == state.foods.size) tr("Keine auswählen", "Select none") else tr("Alle auswählen", "Select all"))
                }
            }
            items(state.foods, key = { it.id }) { f ->
                val on = f.id !in state.excluded
                Row(
                    Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { onToggle(f.id) }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Checkbox(
                        checked = on, onCheckedChange = null,
                        colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.secondary, checkmarkColor = MaterialTheme.colorScheme.onSecondary),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(f.name, style = MaterialTheme.typography.bodyLarge)
                        Text(f.valuesText(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        f.barcode?.let { Text(tr("Barcode $it", "Barcode $it"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}

private fun CustomFoodEntity.valuesText(): String {
    fun n(v: Double) = NumberInput.formatWeight(v).localDecimal()
    return tr("${n(per100.kcal)} kcal · ${n(per100.proteinG)} g E · ${n(per100.carbsG)} g K · ${n(per100.fatG)} g F je 100 g", "${n(per100.kcal)} kcal · ${n(per100.proteinG)} g P · ${n(per100.carbsG)} g C · ${n(per100.fatG)} g F per 100 g")
}
