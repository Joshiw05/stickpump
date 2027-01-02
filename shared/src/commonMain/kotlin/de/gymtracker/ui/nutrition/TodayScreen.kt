package de.gymtracker.ui.nutrition

import de.gymtracker.core.i18n.trCount
import de.gymtracker.ui.common.nestedShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import de.gymtracker.LocalAppGraph
import kotlinx.datetime.toLocalDateTime
import de.gymtracker.ui.common.RevealArrow
import de.gymtracker.ui.common.Reveal
import de.gymtracker.ui.common.RollingNumber
import de.gymtracker.ui.common.aboveDock
import de.gymtracker.ui.common.dockPadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.OutlinedButton
import de.gymtracker.ui.training.PastDatePickerDialog
import de.gymtracker.ui.common.StickFilterChip
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.i18n.localDecimal
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import de.gymtracker.ui.common.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import de.gymtracker.ui.common.TextButton
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.StarBorder
import de.gymtracker.ui.common.FilledTonalIconButton
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.nutrition.Meal
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.core.time.minusDays
import de.gymtracker.core.time.plusDays
import de.gymtracker.core.time.today
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.data.db.entity.CalorieTargetEntity
import de.gymtracker.data.db.entity.FoodEntryEntity
import de.gymtracker.data.nutrition.NutritionRepository
import de.gymtracker.data.nutrition.total
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.theme.appColors
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format

data class TodayState(
    val day: LocalDate,
    val today: LocalDate,
    val entries: List<FoodEntryEntity> = emptyList(),
    val target: CalorieTargetEntity? = null,
    /** Einträge des Vortags, Quelle für "Vom Vortag übernehmen". */
    val previous: List<FoodEntryEntity> = emptyList(),
) {
    /** Mahlzeiten, die der Vortag füllt und die heute noch leer sind. Gefüllte Mahlzeiten bleiben unberührt. */
    val copyable: Set<Meal> get() = previous.map { it.meal }.toSet() - entries.map { it.meal }.toSet()
}

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(private val repo: NutritionRepository) : ViewModel() {
    /** Angezeigter Tag und der heutige Tag beim letzten Öffnen. */
    private val days = MutableStateFlow(today().let { it to it })

    val state: StateFlow<TodayState> = days.flatMapLatest { (day, today) ->
        combine(repo.observeDay(day), repo.observeTarget(day), repo.observeDay(day.minusDays(1))) { e, t, p -> TodayState(day, today, e, t, p) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), days.value.let { TodayState(it.first, it.second) })

    /** Nach Mitternacht springt die Ansicht mit, außer es ist gerade ein älterer Tag offen. */
    fun refreshToday(now: LocalDate = today()) {
        val (day, today) = days.value
        if (now != today) days.value = (if (day == today) now else day) to now
    }

    fun move(by: Int) {
        val (day, today) = days.value
        val next = day.plusDays(by)
        if (next <= today) days.value = next to today
    }

    /** IDs der zuletzt übernommenen Einträge, solange "Rückgängig" angeboten wird. */
    val copied = MutableStateFlow<List<Long>>(emptyList())

    fun copyFromPrevious(meals: Set<Meal>) {
        val day = days.value.first
        if (meals.isEmpty()) return
        viewModelScope.launch { copied.value = repo.copyDay(day.minusDays(1), day, meals) }
    }

    fun copyEntry(entry: FoodEntryEntity, day: LocalDate, meal: Meal) {
        viewModelScope.launch { copied.value = listOf(repo.copyEntry(entry, day, meal)) }
    }

    fun undoCopy() {
        val ids = copied.value
        copied.value = emptyList()
        viewModelScope.launch { repo.deleteAll(ids) }
    }

    fun clearCopied() { copied.value = emptyList() }

    /** Speichert die Einträge einer Mahlzeit als Vorlage. [onDone] bekommt null bei Erfolg, sonst die Meldung. */
    fun saveTemplate(name: String, entries: List<FoodEntryEntity>, onDone: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                repo.saveTemplate(name, entries)
                onDone(null)
            } catch (e: IllegalArgumentException) {
                onDone(e.message)
            }
        }
    }

    fun update(entry: FoodEntryEntity) = viewModelScope.launch { repo.update(entry) }
    fun deleteAll(ids: List<Long>) = viewModelScope.launch { repo.deleteAll(ids) }

    /** Der zuletzt gelöschte Eintrag, solange "Rückgängig" angeboten wird. */
    val deleted = MutableStateFlow<FoodEntryEntity?>(null)

    fun delete(entry: FoodEntryEntity) = viewModelScope.launch {
        repo.delete(entry.id)
        deleted.value = entry
    }

    fun undoDelete() {
        val entry = deleted.value ?: return
        deleted.value = null
        viewModelScope.launch { repo.restore(entry) }
    }

    fun clearDeleted(entry: FoodEntryEntity) { deleted.compareAndSet(entry, null) }
}


@Composable
fun TodayScreen(onAdd: (LocalDate, Meal) -> Unit, onAddWith: (LocalDate, Meal, String) -> Unit = { day, meal, _ -> onAdd(day, meal) }, logged: List<Long> = emptyList(), onLoggedShown: () -> Unit = {}, viewModel: TodayViewModel = appViewModel()) {
    val state by viewModel.state.collectAsState()
    var editing by remember { mutableStateOf<FoodEntryEntity?>(null) }
    var copying by remember { mutableStateOf<FoodEntryEntity?>(null) }
    var savingTemplate by remember { mutableStateOf<List<FoodEntryEntity>?>(null) }
    LifecycleResumeEffect(Unit) {
        viewModel.refreshToday()
        onPauseOrDispose { }
    }
    val snackbar = remember { SnackbarHostState() }
    val copied by viewModel.copied.collectAsState()
    val copiedText = if (copied.isEmpty()) null else if (copied.size == 1) tr("Eintrag kopiert", "Entry copied") else tr("${copied.size} Einträge übernommen", "${copied.size} entries copied")
    val undoLabel = tr("Rückgängig", "Undo")
    LaunchedEffect(copied) {
        val text = copiedText ?: return@LaunchedEffect
        when (snackbar.showSnackbar(text, undoLabel, duration = SnackbarDuration.Long)) {
            SnackbarResult.ActionPerformed -> viewModel.undoCopy()
            SnackbarResult.Dismissed -> viewModel.clearCopied()
        }
    }
    val deleted by viewModel.deleted.collectAsState()
    LaunchedEffect(deleted) {
        val entry = deleted ?: return@LaunchedEffect
        when (snackbar.showSnackbar(tr("${entry.name} gelöscht", "${entry.name} deleted"), undoLabel, duration = SnackbarDuration.Long)) {
            SnackbarResult.ActionPerformed -> viewModel.undoDelete()
            SnackbarResult.Dismissed -> viewModel.clearDeleted(entry)
        }
    }
    LaunchedEffect(logged) {
        if (logged.isEmpty()) return@LaunchedEffect
        val text = if (logged.size == 1) tr("1 Lebensmittel eingetragen", "1 food logged") else tr("${logged.size} Lebensmittel eingetragen", "${logged.size} foods logged")
        try {
            if (snackbar.showSnackbar(text, undoLabel, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) viewModel.deleteAll(logged)
        } finally {
            onLoggedShown() // auch beim Verlassen der Seite, sonst käme die Meldung bei jeder Rückkehr wieder
        }
    }
    val canScan = LocalAppGraph.current.platform.canScan
    Box(Modifier.fillMaxSize()) {
        TodayContent(state, onMove = viewModel::move, onAdd = { onAdd(state.day, it) }, onEdit = { editing = it }, onCopy = viewModel::copyFromPrevious, onSaveTemplate = { savingTemplate = it },
            onQuick = { onAddWith(state.day, Meal.forHour(currentHour()), "quick") },
            onScan = if (canScan) ({ onAddWith(state.day, Meal.forHour(currentHour()), "scan") }) else null,
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).aboveDock())
    }
    savingTemplate?.let { entries ->
        var name by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        var checked by remember { mutableStateOf(entries.map { it.id }.toSet()) }
        AlertDialog(
            onDismissRequest = { savingTemplate = null },
            title = { Text(tr("Als Vorlage speichern", "Save as template")) },
            text = { TemplateSaveContent(entries, checked, { id -> checked = if (id in checked) checked - id else checked + id }, name, { name = it; error = null }, error) },
            confirmButton = {
                TextButton(
                    enabled = checked.isNotEmpty(),
                    onClick = { viewModel.saveTemplate(name, entries.filter { it.id in checked }) { err -> if (err == null) savingTemplate = null else error = err } },
                ) { Text(tr("Speichern", "Save")) }
            },
            dismissButton = { TextButton(onClick = { savingTemplate = null }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
    copying?.let { e ->
        CopyEntryDialog(e, onDismiss = { copying = null }, onCopy = { day, meal -> viewModel.copyEntry(e, day, meal); copying = null })
    }
    editing?.let { e ->
        AmountSheet(
            name = e.name, brand = "", per100 = e.per100, initialG = e.amountG, choices = emptyList(), confirm = tr("Speichern", "Save"),
            onDismiss = { editing = null },
            onConfirm = { g -> viewModel.update(e.copy(amountG = g)); editing = null },
            onDelete = { viewModel.delete(e); editing = null },
            onCopy = { copying = e; editing = null },
        )
    }
}

/** Ziel einer Kopie: Tag (nicht in der Zukunft, dort lässt sich das Tagebuch nicht öffnen) und Mahlzeit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CopyEntryDialog(entry: FoodEntryEntity, onDismiss: () -> Unit, onCopy: (LocalDate, Meal) -> Unit) {
    var day by remember { mutableStateOf(today()) }
    var meal by remember { mutableStateOf(entry.meal) }
    var pickDay by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Kopieren nach", "Copy to")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { pickDay = true }) { Text(day.format(LocalizedDate.full)) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Meal.entries.forEach { m -> StickFilterChip(selected = m == meal, onClick = { meal = m }, label = { Text(m.label) }) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onCopy(day, meal) }) { Text(tr("Kopieren", "Copy")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } },
    )
    if (pickDay) PastDatePickerDialog(day, onPick = { day = it }, onDismiss = { pickDay = false })
}

@Composable
fun TodayContent(state: TodayState, onMove: (Int) -> Unit, onAdd: (Meal) -> Unit, onEdit: (FoodEntryEntity) -> Unit, onCopy: (Set<Meal>) -> Unit = {}, onSaveTemplate: (List<FoodEntryEntity>) -> Unit = {}, onQuick: () -> Unit = {}, onScan: (() -> Unit)? = null) {
    val swipeThreshold = with(LocalDensity.current) { 64.dp.toPx() }
    LazyColumn(
        // Nach rechts wischen = vorheriger Tag, nach links = nächster Tag (wie die Pfeile oben).
        Modifier.fillMaxSize().pointerInput(onMove, swipeThreshold) {
            var dragX = 0f
            detectHorizontalDragGestures(
                onDragStart = { dragX = 0f },
                onDragEnd = {
                    if (dragX > swipeThreshold) onMove(-1) else if (dragX < -swipeThreshold) onMove(1)
                },
                onHorizontalDrag = { _, delta -> dragX += delta },
            )
        },
        contentPadding = dockPadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when (state.day) {
                            state.today -> tr("Heute", "Today")
                            state.today.minusDays(1) -> tr("Gestern", "Yesterday")
                            else -> tr("Tagebuch", "Diary")
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    if (state.copyable.isNotEmpty()) {
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = tr("Mehr", "More")) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text(tr("Leere Mahlzeiten vom Vortag übernehmen", "Copy empty meals from the day before")) },
                                    onClick = { menu = false; onCopy(state.copyable) },
                                )
                            }
                        }
                    }
                    PartSwitchButton(AppPart.WORKOUT)
                }
                // Der Pfeil sitzt mittig in seiner 48-dp-Fläche, so schließt er optisch mit dem Titel ab.
                Row(Modifier.offset(x = (-12).dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onMove(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = tr("Vorheriger Tag", "Previous day")) }
                    Text(state.day.format(LocalizedDate.weekdayShort), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    IconButton(onClick = { onMove(1) }, enabled = state.day < state.today) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = tr("Nächster Tag", "Next day"))
                    }
                }
            }
        }
        state.target?.let { t -> item { BalanceCard(state.entries, t, onAdd = { onAdd(Meal.forHour(currentHour())) }, onQuick = onQuick, onScan = onScan) } }
        item { Text(tr("Mahlzeiten", "Meals"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 4.dp).semantics { heading() }) }
        items(Meal.entries, key = { it.name }) { meal ->
            MealCard(
                meal, state.entries.filter { it.meal == meal }, onAdd = { onAdd(meal) }, onEdit = onEdit,
                copyCount = if (meal in state.copyable) state.previous.count { it.meal == meal } else 0,
                onCopy = { onCopy(setOf(meal)) },
                onSaveTemplate = { onSaveTemplate(state.entries.filter { it.meal == meal }) },
            )
        }
    }
}

@Composable
private fun BalanceCard(entries: List<FoodEntryEntity>, t: CalorieTargetEntity, onAdd: () -> Unit, onQuick: () -> Unit, onScan: (() -> Unit)?) {
    val sum = entries.total()
    val eaten = sum.kcal.roundToInt()
    val left = t.kcal - eaten
    val leftText = if (left >= 0) "kcal" else tr("kcal über dem Ziel", "kcal over the target")
    AppCard(Modifier.fillMaxWidth()) {
        if (left >= 0) Text(tr("Noch übrig", "Left"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RollingNumber(abs(left).grouped(), "kcal-left", style = MaterialTheme.typography.displaySmall, modifier = Modifier.alignByBaseline())
            Text(leftText, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f).alignByBaseline())
            RollingNumber(
                "${eaten.grouped()} / ${t.kcal.grouped()}", "kcal-eaten",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.alignByBaseline().semantics { contentDescription = tr("$eaten von ${t.kcal} Kilokalorien gegessen", "$eaten of ${t.kcal} kilocalories eaten") },
            )
        }
        Bar(eaten.toFloat() / t.kcal, MaterialTheme.colorScheme.primary, 14.dp, Modifier.padding(top = 10.dp, bottom = 14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Macro(tr("Eiweiß", "Protein"), sum.proteinG, t.proteinG, MaterialTheme.appColors.coral, Modifier.weight(1f))
            Macro(tr("Kohlenh.", "Carbs"), sum.carbsG, t.carbsG, MaterialTheme.appColors.rirBlue, Modifier.weight(1f))
            Macro(tr("Fett", "Fat"), sum.fatG, t.fatG, MaterialTheme.appColors.violet, Modifier.weight(1f))
        }
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) { Text(tr("Essen eintragen", "Log food")) }
        Row(Modifier.fillMaxWidth()) {
            if (onScan != null) TextButton(onClick = onScan, modifier = Modifier.weight(1f)) { Text(tr("Barcode scannen", "Scan barcode")) }
            TextButton(onClick = onQuick, modifier = Modifier.weight(1f)) { Text(tr("Direkt eintragen", "Quick entry")) }
        }
    }
}

@Composable
private fun Macro(label: String, grams: Double, target: Int, color: Color, modifier: Modifier) {
    val g = grams.roundToInt()
    Column(
        modifier.clearAndSetSemantics { contentDescription = tr("$label: $g von $target Gramm", "$label: $g of $target grams") },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Bar(g.toFloat() / target.coerceAtLeast(1), color, 8.dp)
        RollingNumber("$g/$target g", "macro-$label", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Bar(share: Float, color: Color, height: Dp, modifier: Modifier = Modifier) {
    val width by animateFloatAsState(share.coerceIn(0f, 1f), label = "bar")
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(MaterialTheme.colorScheme.outlineVariant)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(width).background(color, CircleShape))
    }
}

/** Trennt "Name (Marke)" in Name und Marke. Ohne Klammer am Ende bleibt die Marke leer. */
private fun splitBrand(name: String): Pair<String, String?> {
    val i = name.lastIndexOf(" (")
    return if (name.endsWith(")") && i > 0) name.substring(0, i) to name.substring(i + 2, name.length - 1) else name to null
}

/** Mahlzeit mit Summe. Tippen klappt die einzelnen Lebensmittel zum Ändern auf. */
@Composable
private fun MealCard(meal: Meal, entries: List<FoodEntryEntity>, onAdd: () -> Unit, onEdit: (FoodEntryEntity) -> Unit, copyCount: Int = 0, onCopy: () -> Unit = {}, onSaveTemplate: () -> Unit = {}) {
    var open by rememberSaveable { mutableStateOf(false) }
    val expanded = open && entries.isNotEmpty()
    AppCard(Modifier.fillMaxWidth(), onClick = if (entries.isEmpty()) onAdd else ({ open = !open })) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(meal.label, style = MaterialTheme.typography.titleMedium)
                Text(
                    when {
                        entries.isEmpty() -> tr("Noch nichts eingetragen", "Nothing logged yet")
                        expanded -> trCount(entries.size, "Lebensmittel", "Lebensmittel", "item", "items")
                        else -> entries.joinToString { splitBrand(it.name).first }
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (entries.isNotEmpty()) {
                Text("${entries.total().kcal.roundToInt().grouped()} kcal")
                // Der Pfeil sitzt rechts, damit Titel und Untertitel aller Karten am gleichen linken Rand beginnen.
                RevealArrow(
                    expanded,
                    contentDescription = if (expanded) tr("Zuklappen", "Collapse") else tr("Aufklappen", "Expand"),
                    modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (entries.isNotEmpty()) IconButton(onClick = onSaveTemplate) {
                Icon(Icons.Filled.StarBorder, contentDescription = tr("${meal.label} als Vorlage speichern", "Save ${meal.label} as template"))
            }
            if (copyCount > 0) {
                val copyLabel = tr("${meal.label} vom Vortag übernehmen ($copyCount)", "Copy ${meal.label} from the day before ($copyCount)")
                FilledTonalButton(onClick = onCopy, modifier = Modifier.semantics { contentDescription = copyLabel }) { Text(tr("Vortag ($copyCount)", "Day before ($copyCount)")) }
            }
            FilledTonalIconButton(onClick = onAdd) { Icon(Icons.Filled.Add, contentDescription = tr("${meal.label}: Lebensmittel eintragen", "${meal.label}: log food")) }
        }
        Reveal(expanded) { Column(
            Modifier.fillMaxWidth().padding(top = 12.dp).clip(nestedShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(horizontal = 12.dp),
        ) {
            entries.forEachIndexed { i, e ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val (name, brand) = splitBrand(e.name)
                val n = e.per100.forAmount(e.amountG)
                val g = NumberInput.formatWeight(e.amountG).localDecimal()
                val detail = listOfNotNull(brand, "$g g", tr("${n.proteinG.roundToInt()} g Eiweiß", "${n.proteinG.roundToInt()} g protein")).joinToString(" · ")
                Row(
                    Modifier.fillMaxWidth().clickable(onClickLabel = tr("Menge ändern", "Change amount")) { onEdit(e) }.heightIn(min = 48.dp).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.bodyMedium)
                        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        "${n.kcal.roundToInt()} kcal", style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.End, modifier = Modifier.padding(start = 8.dp).widthIn(min = 64.dp),
                    )
                }
            }
        } }
    }
}

/** Inhalt des Dialogs "Als Vorlage speichern": Name und Liste der Lebensmittel zum Anhaken. Nur Angehaktes kommt in die Vorlage. */
@Composable
fun TemplateSaveContent(
    entries: List<FoodEntryEntity>,
    checked: Set<Long>,
    onToggle: (Long) -> Unit,
    name: String,
    onName: (String) -> Unit,
    error: String? = null,
) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = name, onValueChange = onName, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text(tr("Name der Vorlage", "Template name")) }, isError = error != null,
            supportingText = error?.let { { Text(it) } },
        )
        Text(tr("Das kommt in die Vorlage:", "Included in the template:"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        entries.forEach { e ->
            Row(
                Modifier.fillMaxWidth().toggleable(value = e.id in checked, role = Role.Checkbox, onValueChange = { onToggle(e.id) }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = e.id in checked, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${NumberInput.formatWeight(e.amountG).localDecimal()} g · ${e.per100.forAmount(e.amountG).kcal.roundToInt().grouped()} kcal", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

internal fun currentHour(): Int = kotlin.time.Clock.System.now().toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault()).hour
