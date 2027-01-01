package de.gymtracker.ui.settings

import de.gymtracker.ui.common.aboveDock
import de.gymtracker.LocalAppGraph
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.i18n.localDecimal
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import de.gymtracker.ui.common.AlertDialog
import de.gymtracker.ui.common.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.core.time.today
import de.gymtracker.data.db.entity.ShareStatus
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.data.db.entity.CustomFoodEntity
import de.gymtracker.data.nutrition.FoodJson
import de.gymtracker.data.nutrition.FoodRepository
import de.gymtracker.data.nutrition.FoodShareClient
import de.gymtracker.data.nutrition.ShareResult
import de.gymtracker.core.nutrition.FoodShare
import de.gymtracker.shared.resources.*
import de.gymtracker.ui.common.OutlinedButton
import de.gymtracker.ui.common.PickedFile
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.ui.common.rememberPickPhoto
import de.gymtracker.ui.common.rememberSaveFile
import de.gymtracker.ui.common.rememberShareFile
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import de.gymtracker.ui.common.stringResource

data class CustomFoodsState(val foods: List<CustomFoodEntity>, val excluded: Set<Long>) {
    val chosen: List<CustomFoodEntity> get() = foods.filter { it.id !in excluded }

    /** Noch nicht bei Open Food Facts: hier kann geteilt werden. */
    val notShared: List<CustomFoodEntity> get() = foods.filter { it.shareStatus == null }

    /** Von dieser App hochgeladen oder dort schon vorhanden. */
    val onOff: List<CustomFoodEntity> get() = foods.filter { it.shareStatus != null }
}

/** Stand des Teilen-Ablaufs für ein Lebensmittel: prüfen, bestätigen, senden, Ergebnis. */
sealed interface ShareUi {
    data class Preview(val food: CustomFoodEntity, val photo: ByteArray? = null, val brand: String = food.brand.orEmpty()) : ShareUi
    data class Sending(val food: CustomFoodEntity, val photo: ByteArray? = null) : ShareUi
    data class Done(val food: CustomFoodEntity, val result: ShareResult, val photo: ByteArray? = null) : ShareUi
}

class CustomFoodsViewModel(private val foods: FoodRepository, private val share: FoodShareClient, private val appVersion: String) : ViewModel() {
    /** Null = kein Teilen-Fenster offen. */
    val sharing = MutableStateFlow<ShareUi?>(null)

    /** Abgewählte Einträge, alles andere wird exportiert. */
    private val excluded = MutableStateFlow(emptySet<Long>())

    /** Null, bis die Liste geladen ist. */
    val state: StateFlow<CustomFoodsState?> = combine(foods.observeCustom(), excluded, ::CustomFoodsState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Zuletzt gelöschter Eintrag, solange "Rückgängig" angeboten wird. */
    val deleted = MutableStateFlow<CustomFoodEntity?>(null)

    /** Löscht nur hier. Mahlzeiten im Tagebuch behalten ihre Werte, bei Open Food Facts bleibt das Produkt bestehen. */
    fun delete(food: CustomFoodEntity) {
        viewModelScope.launch {
            foods.deleteCustom(food.id)
            deleted.value = food
        }
    }

    /** Stellt den Eintrag mit derselben ID, demselben Hersteller und demselben Teilen-Status wieder her. */
    fun undoDelete() {
        val food = deleted.value ?: return
        deleted.value = null
        viewModelScope.launch { foods.restoreCustom(food) }
    }

    fun clearDeleted() { deleted.value = null }

    fun startShare(food: CustomFoodEntity) { sharing.value = ShareUi.Preview(food) }
    fun setBrand(brand: String) { (sharing.value as? ShareUi.Preview)?.let { sharing.value = it.copy(brand = brand) } }
    fun setPhoto(jpeg: ByteArray?) { (sharing.value as? ShareUi.Preview)?.let { sharing.value = it.copy(photo = jpeg) } }
    fun closeShare() { if (sharing.value !is ShareUi.Sending) sharing.value = null }

    /** Sendet erst, wenn der Nutzer in der Vorschau bestätigt hat. */
    fun confirmShare() {
        val (food, photo) = when (val s = sharing.value) {
            is ShareUi.Preview -> s.food.copy(brand = s.brand.trim().ifEmpty { null }) to s.photo
            is ShareUi.Done -> s.food to s.photo
            else -> return
        }
        sharing.value = ShareUi.Sending(food, photo)
        viewModelScope.launch {
            val result = try {
                // Der Hersteller bleibt am Eintrag, auch wenn das Senden nicht klappt.
                foods.saveCustom(food)
                share.send(food, appVersion, photo).also { r ->
                    val status = when (r) { is ShareResult.Created -> ShareStatus.CREATED; ShareResult.Exists -> ShareStatus.EXISTS; else -> null }
                    if (status != null) foods.markShared(food, status, today().toEpochDays())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ShareResult.Retry(tr("Senden fehlgeschlagen. Bitte später erneut versuchen.", "Sending failed. Please try again later."))
            }
            sharing.value = ShareUi.Done(food, result, photo)
        }
    }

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

    val sharing by viewModel.sharing.collectAsState()
    val pickPhoto = rememberPickPhoto { viewModel.setPhoto(it) }
    sharing?.let { ShareDialog(it, viewModel::confirmShare, viewModel::closeShare, pickPhoto, { viewModel.setPhoto(null) }, viewModel::setBrand) }
    val snackbar = remember { SnackbarHostState() }
    val deleted by viewModel.deleted.collectAsState()
    val undoLabel = tr("Rückgängig", "Undo")
    val deletedText = deleted?.let { tr("${it.name} gelöscht", "${it.name} deleted") }
    LaunchedEffect(deleted) {
        val text = deletedText ?: return@LaunchedEffect
        when (snackbar.showSnackbar(text, undoLabel, duration = SnackbarDuration.Long)) {
            SnackbarResult.ActionPerformed -> viewModel.undoDelete()
            SnackbarResult.Dismissed -> viewModel.clearDeleted()
        }
    }
    CustomFoodsContent(
        state, onBack, viewModel::toggle, viewModel::toggleAll, onShareFood = if (LocalAppGraph.current.platform.isDemo) null else viewModel::startShare,
        onShare = { run { share(fileName(), json()) } },
        onSave = { save(fileName()) },
        onDelete = viewModel::delete,
        snackbar = snackbar,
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
    /** null blendet „Teilen“ aus (Demo). */
    onShareFood: ((CustomFoodEntity) -> Unit)?,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onDelete: (CustomFoodEntity) -> Unit = {},
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    var confirmDelete by remember { mutableStateOf<CustomFoodEntity?>(null) }
    confirmDelete?.let { f ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(tr("${f.name} löschen?", "Delete ${f.name}?")) },
            text = {
                Text(
                    tr("Mahlzeiten behalten ihre Werte.", "Meals keep their values.") +
                        if (f.shareStatus != null) " " + tr("Bei Open Food Facts bleibt das Produkt bestehen.", "On Open Food Facts the product stays.") else "",
                )
            },
            confirmButton = { TextButton(onClick = { confirmDelete = null; onDelete(f) }) { Text(tr("Löschen", "Delete")) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar, Modifier.aboveDock()) },
        topBar = {
            TopAppBar(
                title = { Text(tr("Eigene Lebensmittel", "Custom foods")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back)) } },
            )
        },
        bottomBar = {
            val count = state?.chosen?.size ?: 0
            if (!state?.foods.isNullOrEmpty()) Column(Modifier.fillMaxWidth().aboveDock().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = onShare, enabled = count > 0, modifier = Modifier.fillMaxWidth()) { Text(tr("$count Lebensmittel exportieren", if (count == 1) "Export 1 food" else "Export $count foods")) }
                OutlinedButton(onClick = onSave, enabled = count > 0, modifier = Modifier.fillMaxWidth()) { Text(tr("Als Datei speichern", "Save as file")) }
            }
        },
    ) { padding ->
        if (state == null) return@Scaffold
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Text(
                    if (state.foods.isEmpty()) tr("Noch keine eigenen Lebensmittel. Du legst sie in der Ernährung an, wenn die Suche oder der Barcode-Scan nichts findet.", "No custom foods yet. You create them in Nutrition when search or barcode scan finds nothing.")
                    else tr("Einträge mit Barcode kannst du mit „Teilen“ direkt an Open Food Facts senden. Alternativ exportierst du sie als Datei und lädst sie bei Claude hoch. Nach der Prüfung kommen sie mit einem Update in die Datenbank für alle.", "Entries with a barcode can be sent straight to Open Food Facts with “Share”. Alternatively export them as a file and upload it to Claude. After review they go into the database for everyone with an update."),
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
            if (state.notShared.isNotEmpty()) {
                item(key = "h-open") { GroupHeader(tr("Noch nicht geteilt", "Not shared yet")) }
                items(state.notShared, key = { it.id }) { f -> FoodRow(f, f.id !in state.excluded, onToggle, onShareFood) { confirmDelete = it } }
            }
            if (state.onOff.isNotEmpty()) {
                item(key = "h-off") { GroupHeader(tr("Bereits bei Open Food Facts", "Already on Open Food Facts")) }
                items(state.onOff, key = { it.id }) { f -> FoodRow(f, f.id !in state.excluded, onToggle, onShareFood) { confirmDelete = it } }
            }
        }
    }
}

@Composable
private fun GroupHeader(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun FoodRow(f: CustomFoodEntity, on: Boolean, onToggle: (Long) -> Unit, onShareFood: ((CustomFoodEntity) -> Unit)?, onDelete: (CustomFoodEntity) -> Unit) {
    val note = when (f.shareStatus) {
        ShareStatus.CREATED -> tr("Hochgeladen am ${f.sharedDay?.let { LocalDate.fromEpochDays(it).format(LocalizedDate.full) }.orEmpty()}", "Uploaded on ${f.sharedDay?.let { LocalDate.fromEpochDays(it).format(LocalizedDate.full) }.orEmpty()}")
        ShareStatus.EXISTS -> tr("Gab es dort schon", "Was already there")
        // Ohne weltweit eindeutigen Barcode bleibt Teilen aus: Open Food Facts kennt nur verpackte Produkte.
        null -> FoodShare.reason(FoodShare.barcodeCheck(f.barcode))
    }
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { onToggle(f.id) }.padding(start = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Checkbox(
            checked = on, onCheckedChange = null,
            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.secondary, checkmarkColor = MaterialTheme.colorScheme.onSecondary),
        )
        Column(Modifier.weight(1f)) {
            Text(f.name, style = MaterialTheme.typography.bodyLarge)
            f.brand?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Text(f.valuesText(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            f.barcode?.let { Text(tr("Barcode $it", "Barcode $it"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (onShareFood != null && f.shareStatus == null && FoodShare.canShare(f.barcode)) TextButton(onClick = { onShareFood(f) }) { Text(tr("Teilen", "Share")) }
        IconButton(onClick = { onDelete(f) }) { Icon(Icons.Filled.Delete, tr("${f.name} löschen", "Delete ${f.name}")) }
    }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
}

private fun CustomFoodEntity.valuesText(): String {
    fun n(v: Double) = NumberInput.formatWeight(v).localDecimal()
    return tr("${n(per100.kcal)} kcal · ${n(per100.proteinG)} g E · ${n(per100.carbsG)} g K · ${n(per100.fatG)} g F je 100 g", "${n(per100.kcal)} kcal · ${n(per100.proteinG)} g P · ${n(per100.carbsG)} g C · ${n(per100.fatG)} g F per 100 g")
}

/** Vorschau mit allem, was öffentlich wird, danach Ergebnis. Gesendet wird erst nach dem Haken und dem Tipp auf "Jetzt senden". */
@Composable
internal fun ShareDialog(ui: ShareUi, onSend: () -> Unit, onClose: () -> Unit, onPickPhoto: () -> Unit, onRemovePhoto: () -> Unit, onBrand: (String) -> Unit) {
    when (ui) {
        is ShareUi.Preview -> {
            var confirmed by remember { mutableStateOf(false) }
            var photoOk by remember(ui.photo == null) { mutableStateOf(false) }
            val f = ui.food
            AlertDialog(
                onDismissRequest = onClose,
                title = { Text(tr("Das wird öffentlich", "This becomes public")) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tr("Barcode: ${FoodShare.barcodeFor(f.barcode)}", "Barcode: ${FoodShare.barcodeFor(f.barcode)}"))
                        Text(tr("Name: ${f.name.trim()}", "Name: ${f.name.trim()}"))
                        // Open Food Facts führt immer den Hersteller. Er wird am Eintrag gespeichert.
                        OutlinedTextField(
                            ui.brand, onBrand, label = { Text(tr("Hersteller (nötig zum Teilen)", "Manufacturer (required to share)")) },
                            supportingText = { Text(tr("Wird an deinem Eintrag gespeichert.", "Is saved with your entry.")) },
                            singleLine = true, isError = ui.brand.isBlank(), modifier = Modifier.fillMaxWidth(),
                        )
                        Text(f.valuesText())
                        f.portionG?.let { Text(tr("Portion: ${NumberInput.formatWeight(it).localDecimal()} g", "Serving: ${NumberInput.formatWeight(it).localDecimal()} g")) }
                        Text(
                            tr(
                                "Die App sendet das an stickpump.de, von dort geht es an Open Food Facts. Ein vorhandener Eintrag wird nicht überschrieben. Nicht gesendet werden Tagebuch, Gewicht, Ziele und Training. Beiträge sind bei Open Food Facts öffentlich (ODbL/DbCL) und nicht widerrufbar.",
                                "The app sends this to stickpump.de, which passes it on to Open Food Facts. An existing entry is never overwritten. Your diary, weight, goals and training are not sent. Contributions are public on Open Food Facts (ODbL/DbCL) and cannot be withdrawn.",
                            ),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        // Freiwilliges Foto der Nährwerttabelle: Moderatoren prüfen damit die Werte.
                        if (ui.photo == null) {
                            OutlinedButton(onClick = onPickPhoto) { Text(tr("Foto der Nährwerttabelle hinzufügen (freiwillig)", "Add photo of the nutrition table (optional)")) }
                        } else {
                            Text(tr("Foto ausgewählt (${ui.photo.size / 1024} KB). Es wird mit gesendet und ist öffentlich.", "Photo selected (${ui.photo.size / 1024} KB). It is sent along and becomes public."), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = onRemovePhoto) { Text(tr("Foto entfernen", "Remove photo")) }
                            Row(
                                Modifier.fillMaxWidth().toggleable(photoOk, role = Role.Checkbox) { photoOk = it },
                                verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Checkbox(checked = photoOk, onCheckedChange = null)
                                Text(
                                    tr("Ich habe das Foto selbst gemacht und erlaube die Veröffentlichung unter CC BY-SA 3.0.", "I took this photo myself and allow publishing it under CC BY-SA 3.0."),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().toggleable(confirmed, role = Role.Checkbox) { confirmed = it },
                            verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Checkbox(checked = confirmed, onCheckedChange = null)
                            Text(
                                tr("Die Werte stammen von der Verpackung, nicht von einer anderen Website oder Datenbank.", "These values come from the package, not from another website or database."),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                },
                confirmButton = { TextButton(onClick = onSend, enabled = confirmed && ui.brand.isNotBlank() && (ui.photo == null || photoOk)) { Text(tr("Jetzt senden", "Send now")) } },
                dismissButton = { TextButton(onClick = onClose) { Text(tr("Abbrechen", "Cancel")) } },
            )
        }
        is ShareUi.Sending -> AlertDialog(
            onDismissRequest = {},
            title = { Text(tr("Wird gesendet …", "Sending …")) },
            text = { Text(tr("Bitte einen Moment warten.", "Please wait a moment.")) },
            confirmButton = {},
        )
        is ShareUi.Done -> {
            val (title, text) = when (val r = ui.result) {
                is ShareResult.Created -> tr("Gesendet", "Sent") to tr(
                    "${ui.food.name} ist jetzt bei Open Food Facts. In Stickpump erscheint es für alle erst mit dem nächsten Datenexport und App-Update. Dein eigener Eintrag bleibt bis dahin bestehen.",
                    "${ui.food.name} is now on Open Food Facts. In Stickpump it will show up for everyone after the next data export and app update. Your own entry stays until then.",
                ) + (if (r.photoFailed) " " + tr("Das Foto konnte nicht hochgeladen werden.", "The photo could not be uploaded.") else "")
                ShareResult.Exists -> tr("Schon vorhanden", "Already there") to tr(
                    "Diesen Barcode gibt es bei Open Food Facts bereits. Bestehende Einträge werden nicht überschrieben.",
                    "This barcode already exists on Open Food Facts. Existing entries are never overwritten.",
                )
                is ShareResult.Rejected -> tr("Abgelehnt", "Rejected") to r.message
                is ShareResult.Retry -> tr("Nicht gesendet", "Not sent") to (r.message + " " + tr("Dein Eintrag bleibt lokal gespeichert.", "Your entry stays stored locally."))
            }
            AlertDialog(
                onDismissRequest = onClose,
                title = { Text(title) },
                text = { Text(text) },
                confirmButton = {
                    if (ui.result is ShareResult.Retry) TextButton(onClick = onSend) { Text(tr("Später erneut senden", "Send again later")) }
                    else TextButton(onClick = onClose) { Text(tr("Fertig", "Done")) }
                },
                dismissButton = { if (ui.result is ShareResult.Retry) TextButton(onClick = onClose) { Text(tr("Schließen", "Close")) } },
            )
        }
    }
}
