package de.gymtracker.ui.nutrition

import de.gymtracker.core.i18n.trCount
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.nav.NavMotion
import androidx.compose.animation.AnimatedContent
import de.gymtracker.ui.common.BottomSheet
import de.gymtracker.ui.common.RevealArrow
import de.gymtracker.ui.common.Reveal
import de.gymtracker.ui.common.RollingNumber
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.i18n.localDecimal
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import de.gymtracker.core.nutrition.FoodShare
import de.gymtracker.ui.common.AlertDialog
import de.gymtracker.ui.common.rememberPickPhoto
import de.gymtracker.ui.settings.CustomFoodsViewModel
import de.gymtracker.ui.settings.ShareDialog
import de.gymtracker.ui.common.Button
import de.gymtracker.ui.common.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import de.gymtracker.ui.common.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.LocalAppGraph
import de.gymtracker.core.nutrition.FoodQuality
import de.gymtracker.core.nutrition.FoodQualityRater
import de.gymtracker.core.nutrition.Meal
import de.gymtracker.core.nutrition.NutrientDetails
import de.gymtracker.core.nutrition.Nutrients
import de.gymtracker.core.nutrition.QualityLevel
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.core.nutrition.Barcode
import de.gymtracker.data.db.entity.CustomFoodEntity
import de.gymtracker.data.db.entity.MealTemplateWithItems
import de.gymtracker.data.db.entity.FoodEntryEntity
import de.gymtracker.data.nutrition.BarcodeResult
import de.gymtracker.data.nutrition.FoodItem
import de.gymtracker.data.nutrition.FoodRepository
import de.gymtracker.data.nutrition.NutritionRepository
import de.gymtracker.data.nutrition.PackageSplitStore
import de.gymtracker.data.nutrition.SavedSplit
import de.gymtracker.core.nutrition.PackageSplit
import de.gymtracker.ui.common.StickFilterChip
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.ui.theme.appColors
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** Ein Listeneintrag samt der zuletzt gegessenen Menge. */
data class FoodChoice(val item: FoodItem, val lastG: Double? = null) {
    val startG: Double get() = lastG ?: item.portionG ?: 100.0
}

/** [results] ist null, solange nichts zu suchen ist. Dann zeigt die Seite die zuletzt gegessenen Lebensmittel. */
data class FoodAddState(val recent: List<FoodChoice> = emptyList(), val results: List<FoodChoice>? = null, val templates: List<MealTemplateWithItems> = emptyList())

@OptIn(ExperimentalCoroutinesApi::class)
class FoodAddViewModel(
    saved: SavedStateHandle,
    private val foods: FoodRepository,
    private val repo: NutritionRepository,
    private val splits: PackageSplitStore,
) : ViewModel() {
    /** "scan" oder "quick": die Seite öffnet direkt im Scanner bzw. in der Direkteingabe. */
    val start: String = saved.get<String>("start").orEmpty()
    private val day = LocalDate.fromEpochDays(checkNotNull(saved.get<Long>("day")))
    private val _meal = MutableStateFlow(Meal.valueOf(checkNotNull(saved.get<String>("meal"))))
    val meal: StateFlow<Meal> = _meal.asStateFlow()
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    private val recent = MutableStateFlow<List<FoodEntryEntity>>(emptyList())
    private val recentDetails = MutableStateFlow<Map<Long, NutrientDetails>>(emptyMap())

    /** Kurze Meldung nach dem Eintragen, wird nach dem Anzeigen geleert. */
    val message = MutableStateFlow<String?>(null)

    private val found = _query.mapLatest { q ->
        if (q.trim().length < 2) return@mapLatest null
        delay(SEARCH_DELAY_MS)
        foods.search(q)
    }

    val state: StateFlow<FoodAddState> = combine(recent, recentDetails, found, repo.observeTemplates()) { r, d, f, t ->
        FoodAddState(
            templates = t,
            recent = r.take(RECENT_SHOWN).map { FoodChoice(FoodItem(it.name, "", it.per100, null, it.foodId, it.customFoodId, it.foodId?.let(d::get)), it.amountG) },
            results = f?.map(::choice),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FoodAddState())

    init {
        loadRecent()
    }

    private fun loadRecent() = viewModelScope.launch {
        val entries = repo.recent(RECENT_KNOWN)
        recentDetails.value = foods.details(entries.take(RECENT_SHOWN).mapNotNull { it.foodId })
        recent.value = entries
    }

    /** Trägt eine Vorlage mit allen Zutaten ein, die Mengen mal [factor]. */
    fun addTemplate(template: MealTemplateWithItems, factor: Double) = viewModelScope.launch {
        try {
            repo.addTemplate(day, _meal.value, template.template.id, factor)
            message.value = tr("${template.template.name} eingetragen", "${template.template.name} logged")
            loadRecent()
        } catch (e: IllegalArgumentException) {
            message.value = e.message
        }
    }

    fun deleteTemplate(template: MealTemplateWithItems) = viewModelScope.launch { repo.deleteTemplate(template.template.id) }

    fun setMeal(meal: Meal) { _meal.value = meal }
    fun search(text: String) { _query.value = text }

    fun add(item: FoodItem, amountG: Double) = viewModelScope.launch {
        repo.add(day, _meal.value, item, amountG)
        _query.value = ""
        message.value = tr("${item.name} eingetragen", "${item.name} logged")
        loadRecent()
    }

    /** Legt ein eigenes Lebensmittel an und liefert es zum Eintragen, oder eine anzeigbare Fehlermeldung. */
    fun createCustom(food: CustomFoodEntity, onResult: (FoodItem?, String?) -> Unit) = viewModelScope.launch {
        try {
            val id = foods.saveCustom(food)
            if (food.id == 0L) food.barcode?.toLongOrNull()?.let { splits.copyToCustom(it, id) }
            onResult(FoodItem(food.name.trim(), food.brand.orEmpty().trim(), food.per100, food.portionG, customFoodId = id), null)
        } catch (e: IllegalArgumentException) {
            onResult(null, e.message)
        }
    }

    /** Freier Eintrag: Die Werte gelten für die ganze Portion und werden als 100 g gespeichert, es entsteht kein Lebensmittel. */
    fun addQuick(name: String, total: Nutrients) = viewModelScope.launch {
        val label = name.trim().ifEmpty { QUICK_NAME }
        repo.add(day, _meal.value, FoodItem(label, "", total, portionG = null), 100.0)
        message.value = tr("$label eingetragen", "$label logged")
        loadRecent()
    }

    fun splitOf(item: FoodItem): SavedSplit? = splits.get(item)
    fun saveSplit(item: FoodItem, split: SavedSplit?) = splits.set(item, split)

    suspend fun lookup(code: String): BarcodeResult = foods.byBarcode(code)

    /** Treffer mit der zuletzt gegessenen Menge. */
    fun choice(item: FoodItem) = FoodChoice(item, recent.value.firstOrNull { it.isSame(item) }?.amountG)

    private fun FoodEntryEntity.isSame(item: FoodItem) =
        if (item.foodId != null) foodId == item.foodId else item.customFoodId != null && customFoodId == item.customFoodId

    private companion object {
        val QUICK_NAME: String get() = tr("Direkt eingetragen", "Logged directly")
        const val SEARCH_DELAY_MS = 150L
        const val RECENT_SHOWN = 20
        const val RECENT_KNOWN = 200
    }
}

/** Was der Bildschirm zum Eintragen gerade zeigt. Weiter hinten heißt tiefer, das bestimmt die Richtung des Übergangs. */
private enum class AddPart { LIST, SCAN, PHOTO }

/** Suche mit zuletzt gegessenen Lebensmitteln. Nach dem Eintragen bleibt die Seite offen für das nächste. */
@Composable
fun FoodAddScreen(onBack: () -> Unit, onLogged: (List<Long>) -> Unit = {}, viewModel: FoodAddViewModel = appViewModel(), shareVm: CustomFoodsViewModel = appViewModel()) {
    val meal by viewModel.meal.collectAsState()
    val query by viewModel.query.collectAsState()
    val state by viewModel.state.collectAsState()
    val message by viewModel.message.collectAsState()
    var picked by remember { mutableStateOf<FoodChoice?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var scanning by rememberSaveable { mutableStateOf(viewModel.start == "scan") }
    var quick by rememberSaveable { mutableStateOf(viewModel.start == "quick") }
    var template by remember { mutableStateOf<MealTemplateWithItems?>(null) }
    /** Frisch angelegtes Produkt aus einem Scan, zu dem noch die Frage nach dem Teilen offen ist. */
    var offer by remember { mutableStateOf<Pair<CustomFoodEntity, FoodItem>?>(null) }
    /** Gescannter Code ohne Eintrag: erst Nachfrage, mit [creating] dann das Formular. */
    var unknownCode by rememberSaveable { mutableStateOf<String?>(null) }
    /** Code des zuletzt erkannten Produkts und, solange dessen Werte korrigiert werden, die Vorbelegung des Formulars. */
    var scannedCode by remember { mutableStateOf<String?>(null) }
    var adjusting by remember { mutableStateOf<CustomFoodEntity?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.message.value = null
        }
    }

    val graph = LocalAppGraph.current
    val platform = graph.platform
    val photosOn by graph.mealPhotoStore.enabled.collectAsState()
    val photos = platform.mealPhotos?.takeIf { photosOn && it.model.collectAsState().value == PhotoModel.Ready }
    var choosePhoto by remember { mutableStateOf(false) }
    val photoVm: MealPhotoViewModel? = if (photos != null) appViewModel() else null
    val photoStep = photoVm?.state?.collectAsState()?.value?.step
    // Immer angemeldet: Android kann die App beenden, solange die Kamera offen ist, und liefert das Foto danach hier ab.
    val photoPicker = photos?.rememberPicker(onPhoto = { photoVm?.setPhoto(it) }, onProblem = { viewModel.message.value = it })
    Box(Modifier.fillMaxSize().imePadding()) {
        val part = if (scanning) AddPart.SCAN else if (photoVm != null && photoStep != null) AddPart.PHOTO else AddPart.LIST
        AnimatedContent(part, transitionSpec = { NavMotion.step(forward = targetState > initialState) }, label = "food-add") { shown ->
        if (shown == AddPart.SCAN) {
            BarcodeScanScreen(
                active = picked == null && unknownCode == null && offer == null && adjusting == null,
                onBack = { scanning = false },
                onCode = { code ->
                    when (val r = viewModel.lookup(code)) {
                        is BarcodeResult.Found -> {
                            scannedCode = Barcode.normalize(code)
                            picked = viewModel.choice(r.item)
                        }
                        is BarcodeResult.Unknown -> unknownCode = r.barcode
                        BarcodeResult.Invalid -> Unit
                    }
                },
            )
        } else if (shown == AddPart.PHOTO && photoVm != null) {
            MealPhotoScreen(meal, viewModel::setMeal, onOtherPhoto = { choosePhoto = true }, onLogged = onLogged, viewModel = photoVm)
        } else FoodAddContent(
            meal, query, state, onScan = { scanning = true }, canScan = platform.canScan,
            onBack = onBack, onMeal = viewModel::setMeal, onQuery = viewModel::search,
            onPick = { picked = it }, onCreate = { creating = true }, onQuick = { quick = true }, onTemplate = { template = it },
            onPhoto = if (photoPicker != null) ({ choosePhoto = true }) else null,
            focusSearch = viewModel.start.isEmpty(),
        )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    if (choosePhoto && photoPicker != null) PhotoSourceSheet(photoPicker, onDismiss = { choosePhoto = false })
    picked?.let { c ->
        val split = remember(c) { viewModel.splitOf(c.item) }
        AmountSheet(
            name = c.item.name, brand = c.item.brand, per100 = c.item.per100, initialG = c.lastG ?: split?.pieceG ?: c.startG,
            choices = listOfNotNull("100 g" to 100.0, c.lastG?.let { tr("Zuletzt", "Recent") to it }),
            confirm = tr("Eintragen", "Log"),
            onDismiss = { picked = null },
            onConfirm = { g -> viewModel.add(c.item, g); picked = null; scanning = false },
            details = c.item.details,
            portionG = c.item.portionG,
            split = split,
            onSplit = { viewModel.saveSplit(c.item, it) },
            onAdjust = if (scanning) scannedCode?.let { barcode ->
                {
                    adjusting = CustomFoodEntity(
                        id = c.item.customFoodId ?: 0, name = c.item.name, per100 = c.item.per100,
                        portionG = c.item.portionG, barcode = barcode, brand = c.item.brand,
                    )
                    picked = null
                }
            } else null,
        )
    }
    if (quick) {
        QuickEntryDialog(
            meal = meal,
            onDismiss = { quick = false },
            onSave = { name, nutrients -> viewModel.addQuick(name, nutrients); quick = false },
        )
    }
    unknownCode?.takeIf { !creating }?.let { code ->
        AlertDialog(
            onDismissRequest = { unknownCode = null },
            title = { Text(tr("Produkt nicht gefunden", "Product not found")) },
            text = { Text(tr("Der Code $code steht nicht in der Datenbank. Lege das Produkt mit den Werten von der Packung an, dann findet der Scan es beim nächsten Mal.", "The code $code is not in the database. Create the product with the values from the package and the scan will find it next time.")) },
            confirmButton = { TextButton(onClick = { creating = true }) { Text(tr("Selbst anlegen", "Create it yourself")) } },
            dismissButton = { TextButton(onClick = { unknownCode = null }) { Text(tr("Weiter scannen", "Keep scanning")) } },
        )
    }
    template?.let { t ->
        TemplateDialog(
            t, onDismiss = { template = null },
            onAdd = { factor -> viewModel.addTemplate(t, factor); template = null },
            onDelete = { viewModel.deleteTemplate(t); template = null },
        )
    }
    offer?.let { (food, item) ->
        AlertDialog(
            onDismissRequest = { offer = null; picked = FoodChoice(item) },
            title = { Text(tr("Mit Open Food Facts teilen?", "Share with Open Food Facts?")) },
            text = { Text(shareOfferText()) },
            confirmButton = { TextButton(onClick = { shareVm.startShare(food); offer = null; picked = FoodChoice(item) }) { Text(tr("Teilen ansehen", "Review and share")) } },
            dismissButton = { TextButton(onClick = { offer = null; picked = FoodChoice(item) }) { Text(tr("Nicht teilen", "Do not share")) } },
        )
    }
    val sharing by shareVm.sharing.collectAsState()
    val pickPhoto = rememberPickPhoto { shareVm.setPhoto(it) }
    sharing?.let { ShareDialog(it, shareVm::confirmShare, shareVm::closeShare, pickPhoto, { shareVm.setPhoto(null) }, shareVm::setBrand) }
    adjusting?.let { old ->
        CustomFoodDialog(
            initialName = old.name, initial = old,
            onDismiss = { adjusting = null },
            onSave = { food, onError ->
                viewModel.createCustom(food) { item, error ->
                    if (item != null) {
                        adjusting = null
                        picked = FoodChoice(item)
                    } else {
                        onError(error ?: tr("Speichern hat nicht geklappt.", "Saving did not work."))
                    }
                }
            },
        )
    }
    if (creating) {
        CustomFoodDialog(
            initialName = query.trim(),
            barcode = unknownCode,
            onDismiss = { creating = false; unknownCode = null },
            onSave = { food, onError ->
                val fromScan = unknownCode != null
                viewModel.createCustom(food) { item, error ->
                    if (item != null) {
                        creating = false
                        unknownCode = null
                        // Nach dem Scan eines unbekannten Produkts erst fragen, ob es geteilt wird, dann die Menge.
                        if (fromScan && FoodShare.canShare(food.barcode)) offer = food.copy(id = item.customFoodId ?: 0) to item
                        else picked = FoodChoice(item)
                    } else {
                        onError(error ?: tr("Speichern hat nicht geklappt.", "Saving did not work."))
                    }
                }
            },
        )
    }
}

@Composable
fun FoodAddContent(
    meal: Meal,
    query: String,
    state: FoodAddState,
    onBack: () -> Unit,
    onMeal: (Meal) -> Unit,
    onQuery: (String) -> Unit,
    onPick: (FoodChoice) -> Unit,
    onCreate: () -> Unit,
    onQuick: () -> Unit = {},
    onTemplate: (MealTemplateWithItems) -> Unit = {},
    onScan: () -> Unit = {},
    canScan: Boolean = false,
    /** Null, solange die Foto-Erkennung aus ist oder ihr Modell fehlt. */
    onPhoto: (() -> Unit)? = null,
    /** Suchfeld beim ersten Anzeigen aktivieren. */
    focusSearch: Boolean = false,
) {
    val searchFocus = de.gymtracker.ui.common.rememberInitialFocus(focusSearch)
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        MealHeader(meal, onBack, onMeal)
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            placeholder = { Text(tr("Lebensmittel suchen", "Search foods")) },
            singleLine = true,
            shape = CircleShape,
            trailingIcon = {
                Row(Modifier.padding(end = 4.dp)) {
                    if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Clear, contentDescription = tr("Suche leeren", "Clear search")) }
                    if (onPhoto != null) FilledTonalIconButton(onClick = onPhoto) { Icon(Icons.Filled.PhotoCamera, contentDescription = tr("Mahlzeit fotografieren", "Photograph meal")) }
                    if (canScan) FilledTonalIconButton(onClick = onScan) { Icon(Icons.Filled.QrCodeScanner, contentDescription = tr("Barcode scannen", "Scan barcode")) }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.fillMaxWidth().then(searchFocus),
        )
        val list = state.results ?: state.recent
        Button(onClick = onQuick, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(tr("Nährwerte direkt eintragen", "Enter nutrition values directly")) }
        LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
            if (state.results == null && state.templates.isNotEmpty()) {
                item {
                    Text(
                        tr("Vorlagen", "Templates"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                }
                items(state.templates, key = { "t${it.template.id}" }) { t -> TemplateRow(t, onClick = { onTemplate(t) }) }
            }
            if (state.results == null && state.templates.isEmpty()) item {
                Text(
                    tr("Tipp: Mit dem Stern bei einer Mahlzeit im Tagebuch speicherst du sie als Vorlage.", "Tip: the star on a meal in the diary saves it as a template."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
            if (state.results == null) item {
                Text(
                    if (state.recent.isEmpty()) tr("Suche nach einem Lebensmittel oder einer Marke. Was du einträgst, steht beim nächsten Mal hier.", "Search for a food or a brand. What you log shows up here next time.") else tr("Zuletzt gegessen", "Recently eaten"),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
            if (state.results?.isEmpty() == true) item {
                Text(tr("Nichts gefunden.", "Nothing found."), modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp))
            }
            // Zuletzt Gegessenes ist kurz und steht zusammen in einer Karte, Treffer der Suche bleiben eine lange Liste.
            if (state.results == null) {
                if (list.isNotEmpty()) item { AppCard(Modifier.fillMaxWidth()) { list.forEach { c -> FoodRow(c, onClick = { onPick(c) }) } } }
            } else items(list) { c -> FoodRow(c, onClick = { onPick(c) }) }
            item { TextButton(onClick = onCreate, modifier = Modifier.padding(vertical = 8.dp)) { Text(tr("Eigenes Lebensmittel anlegen", "Create custom food")) } }
        }
    }
}

/** Zurück-Pfeil und die Mahlzeit, ein Tipp darauf wechselt sie. */
@Composable
internal fun MealHeader(meal: Meal, onBack: () -> Unit, onMeal: (Meal) -> Unit) {
    var chooseMeal by remember { mutableStateOf(false) }
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Zurück", "Back")) }
        Box {
            Row(
                Modifier.clickable(onClickLabel = tr("Mahlzeit wechseln", "Change meal")) { chooseMeal = true }.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(meal.label, style = MaterialTheme.typography.titleLarge)
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = chooseMeal, onDismissRequest = { chooseMeal = false }) {
                Meal.entries.forEach { m -> DropdownMenuItem(text = { Text(m.label) }, onClick = { onMeal(m); chooseMeal = false }) }
            }
        }
    }
}

@Composable
private fun TemplateRow(t: MealTemplateWithItems, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = tr("Vorlage eintragen", "Log template"), onClick = onClick).padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Filled.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(t.template.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                trCount(t.items.size, "Zutat", "Zutaten", "item", "items"),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text("${t.total.kcal.roundToInt()} kcal", style = MaterialTheme.typography.bodyMedium)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** Text der Frage nach dem Teilen. Nennt ausdrücklich, dass die Daten ins Internet (Cloud) gehen und öffentlich sind. */
fun shareOfferText() = tr(
    "Open Food Facts ist eine öffentliche Datenbank im Internet (Cloud). Teilst du das Produkt, werden Name, Hersteller, Barcode und Nährwerte dorthin gesendet und sind für alle sichtbar, auf Wunsch auch ein Foto der Nährwerttabelle. Vorher zeigt dir die App noch einmal genau, was gesendet wird. Ohne Teilen bleibt alles auf deinem Gerät.",
    "Open Food Facts is a public database on the internet (cloud). If you share the product, its name, manufacturer, barcode and nutrition values are sent there and are visible to everyone, optionally with a photo of the nutrition table. The app shows you exactly what is sent before it goes out. If you do not share, everything stays on your device.",
)

/** Vorlage eintragen: Zutaten ansehen, Menge in halben Schritten ändern, eintragen oder die Vorlage löschen. */
@Composable
private fun TemplateDialog(t: MealTemplateWithItems, onDismiss: () -> Unit, onAdd: (Double) -> Unit, onDelete: () -> Unit) {
    var factor by remember { mutableStateOf(1.0) }
    var confirmDelete by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t.template.name) },
        text = { TemplateContent(t, factor, onFactor = { factor = it }, onDelete = { confirmDelete = true }) },
        confirmButton = { TextButton(onClick = { onAdd(factor) }) { Text(tr("Eintragen", "Log")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } },
    )
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(tr("Vorlage löschen?", "Delete template?")) },
        text = { Text(tr("Bereits eingetragene Mahlzeiten bleiben unverändert.", "Meals you already logged stay as they are.")) },
        confirmButton = { TextButton(onClick = onDelete) { Text(tr("Löschen", "Delete"), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Abbrechen", "Cancel")) } },
    )
}

@Composable
fun TemplateContent(t: MealTemplateWithItems, factor: Double, onFactor: (Double) -> Unit, onDelete: () -> Unit) {
    fun f(v: Double) = NumberInput.formatWeight((v * 10).roundToInt() / 10.0).localDecimal()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        t.items.forEach { i ->
            Text("${f(i.amountG * factor)} g ${i.name}", style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            FilledTonalIconButton(onClick = { onFactor((factor - TEMPLATE_STEP).coerceAtLeast(TEMPLATE_STEP)) }, enabled = factor > TEMPLATE_STEP) {
                Icon(Icons.Filled.Remove, contentDescription = tr("Halbe Portion weniger", "Half a serving less"))
            }
            Text(if (factor == 1.0) tr("1 Portion", "1 serving") else tr("${f(factor)} Portionen", "${f(factor)} servings"), style = MaterialTheme.typography.titleMedium)
            FilledTonalIconButton(onClick = { onFactor((factor + TEMPLATE_STEP).coerceAtMost(NutritionRepository.MAX_TEMPLATE_FACTOR)) }) {
                Icon(Icons.Filled.Add, contentDescription = tr("Halbe Portion mehr", "Half a serving more"))
            }
        }
        RollingNumber("${(t.total.kcal * factor).roundToInt()} kcal", null, style = MaterialTheme.typography.headlineSmall)
        TextButton(onClick = onDelete) { Text(tr("Vorlage löschen", "Delete template"), color = MaterialTheme.colorScheme.error) }
    }
}

private const val TEMPLATE_STEP = 0.5

@Composable
internal fun FoodRow(c: FoodChoice, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(c.item.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val sub = c.item.brand.ifEmpty { if (c.item.customFoodId != null) tr("Eigenes Lebensmittel", "Custom food") else null }
            sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("${c.item.per100.kcal.roundToInt()} kcal", style = MaterialTheme.typography.bodyMedium)
            Text(tr("je 100 g", "per 100 g"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

private const val STEP_G = 10.0
private const val MAX_G = 5_000.0

/** Mengenauswahl als Blatt von unten. [choices] sind Schnellwerte mit Beschriftung. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AmountSheet(
    name: String,
    brand: String,
    per100: Nutrients,
    initialG: Double,
    choices: List<Pair<String, Double>>,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
    onDelete: (() -> Unit)? = null,
    details: NutrientDetails? = null,
    portionG: Double? = null,
    deleteLabel: String = tr("Eintrag löschen", "Delete entry"),
    onOther: (() -> Unit)? = null,
    onForget: (() -> Unit)? = null,
    onAdjust: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    split: SavedSplit? = null,
    onSplit: ((SavedSplit?) -> Unit)? = null,
) {
    BottomSheet(
        onDismiss, MaterialTheme.colorScheme.surfaceContainerHigh, skipPartiallyExpanded = true,
    ) { close ->
        fun closing(then: (() -> Unit)?) = then?.let { { close(it) } }
        AmountContent(
            name, brand, per100, initialG, choices, confirm, { g -> close { onConfirm(g) } }, closing(onDelete), details, portionG, deleteLabel = deleteLabel,
            onOther = closing(onOther), onForget = closing(onForget), onAdjust = closing(onAdjust), onCopy = closing(onCopy),
            split = split, onSplit = onSplit,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AmountContent(
    name: String,
    brand: String,
    per100: Nutrients,
    initialG: Double,
    choices: List<Pair<String, Double>>,
    confirm: String,
    onConfirm: (Double) -> Unit,
    onDelete: (() -> Unit)? = null,
    /** Weitere Nährwerte pro 100 g. Ohne sie fehlen Ampel und "Alle Nährwerte". */
    details: NutrientDetails? = null,
    /** Gewicht einer Portion. Mit ihm gibt es einen zweiten Regler, der in ganzen Portionen steigt und fällt. */
    portionG: Double? = null,
    /** Nur für Vorschau und Tests: startet in der Einheit Portion. */
    startByPortion: Boolean = false,
    deleteLabel: String = tr("Eintrag löschen", "Delete entry"),
    /** Nur beim Foto-Ergebnis: das Lebensmittel austauschen. */
    onOther: (() -> Unit)? = null,
    /** Nur beim Foto-Ergebnis: die gemerkte Auswahl löschen. */
    onForget: (() -> Unit)? = null,
    /** Nur nach dem Scan: die Nährwerte korrigieren. */
    onAdjust: (() -> Unit)? = null,
    /** Nur im Tagebuch: den Eintrag auf einen anderen Tag oder eine andere Mahlzeit kopieren. */
    onCopy: (() -> Unit)? = null,
    /** Gemerkte Aufteilung der Packung: Das Blatt startet dann in Stück. */
    split: SavedSplit? = null,
    /** Meldet jede Änderung der Aufteilung, null zum Löschen. Ohne sie fehlt "Packung aufteilen". */
    onSplit: ((SavedSplit?) -> Unit)? = null,
) {
    fun text(g: Double) = NumberInput.formatWeight(g).localDecimal()
    // Portionsrechner: Packung geteilt durch Anzahl ersetzt die Portion aus der Datenbank.
    var packageInput by rememberSaveable { mutableStateOf(split?.let { text(it.packageG) }.orEmpty()) }
    var piecesInput by rememberSaveable { mutableStateOf(split?.pieces?.toString().orEmpty()) }
    var splitting by rememberSaveable { mutableStateOf(false) }
    val packageG = NumberInput.parseWeight(packageInput)
    val piece = PackageSplit.pieceGrams(packageG, piecesInput.toIntOrNull())
    val portion = piece ?: portionG?.takeIf { it > 0 }
    val startInPieces = startByPortion || split != null
    var input by rememberSaveable { mutableStateOf(if (startInPieces && portion != null) text((initialG / portion * 100).roundToInt() / 100.0) else text(initialG)) }
    // Mit Portionsgröße schaltet ein Wechsel zwischen Gramm und Portionen um; das Feld zählt dann in der gewählten Einheit.
    var byPortion by rememberSaveable { mutableStateOf(startInPieces && portion != null) }
    val unit = if (byPortion && portion != null) portion else 1.0
    val amount = NumberInput.parseWeight(input)?.times(unit)?.takeIf { it > 0 && it <= MAX_G }
    fun show(g: Double) = text(if (unit == 1.0) g else (g / unit * 100).roundToInt() / 100.0)
    val sum = per100.forAmount(amount ?: 0.0)
    val quality = remember(per100, details) { details?.let { FoodQualityRater.rate(per100, it) } }
    var showAll by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Gezeichnet statt als eigenes Element: Die Mindesthöhe einer FlowRow würde umbrochene Gründe abschneiden.
        val stripe = quality?.level?.color?.let { c ->
            Modifier.drawBehind { drawRoundRect(c, size = Size(6.dp.toPx(), size.height), cornerRadius = CornerRadius(3.dp.toPx())) }.padding(start = 18.dp)
        } ?: Modifier
        Row(Modifier.fillMaxWidth().then(stripe), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (brand.isNotEmpty()) Text(brand, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                quality?.let { QualityLine(it) }
            }
            RollingNumber("${sum.kcal.roundToInt().grouped()} kcal", null, style = MaterialTheme.typography.headlineSmall)
        }
        if (portion != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            StickFilterChip(selected = !byPortion, onClick = { if (byPortion) { input = text(amount ?: 0.0); byPortion = false } }, label = { Text(tr("Gramm", "Grams")) })
            StickFilterChip(selected = byPortion, onClick = { if (!byPortion) { input = text(((amount ?: 0.0) / portion * 100).roundToInt() / 100.0); byPortion = true } }, label = { Text(if (piece != null) tr("Stück (je ${text(portion)} g)", "Piece (${text(portion)} g each)") else tr("Portion (je ${text(portion)} g)", "Serving (${text(portion)} g each)")) })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            val now = amount ?: 0.0
            val step = if (byPortion) portion ?: STEP_G else STEP_G
            FilledTonalIconButton(onClick = { input = show(now - step) }, enabled = now > step, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.Remove, contentDescription = if (byPortion) tr("Eine Portion weniger", "One serving less") else tr("10 Gramm weniger", "10 grams less"))
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                suffix = { Text(if (!byPortion) "g" else if (piece != null) tr("Stück", "pieces") else tr("Portionen", "servings")) },
                isError = amount == null,
                supportingText = if (amount == null) ({ Text(tr("1 bis 5.000 g", "1 to 5,000 g")) }) else null,
                textStyle = MaterialTheme.typography.headlineSmall.copy(textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                modifier = Modifier.width(190.dp),
            )
            FilledTonalIconButton(onClick = { input = show((now + step).coerceAtMost(MAX_G)) }, enabled = now + step <= MAX_G, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.Add, contentDescription = if (byPortion) tr("Eine Portion mehr", "One serving more") else tr("10 Gramm mehr", "10 grams more"))
            }
        }
        val allChoices = choices + listOfNotNull(packageG?.takeIf { piece != null }?.let { tr("Ganze Packung", "Whole package") to it })
        if (allChoices.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            allChoices.forEach { (label, g) -> StickFilterChip(selected = amount == g, onClick = { input = show(g) }, label = { Text(label) }) }
        }
        if (onSplit != null) {
            // Beim Tippen: sobald beides stimmt, zählt das Feld oben in Stück und beginnt bei 1.
            fun changeSplit(total: String, pieces: String) {
                val before = piece
                packageInput = total
                piecesInput = pieces
                val totalG = NumberInput.parseWeight(total)
                val count = pieces.toIntOrNull()
                val after = PackageSplit.pieceGrams(totalG, count)
                onSplit(if (after != null) SavedSplit(totalG!!, count!!) else null)
                if (after != null) {
                    if (before == null) input = "1"
                    byPortion = true
                } else if (before != null) {
                    byPortion = false
                    input = text(initialG)
                }
            }
            TextButton(onClick = { splitting = !splitting }) {
                Text(tr("Packung aufteilen", "Split package"))
                RevealArrow(splitting, contentDescription = if (splitting) tr("einklappen", "collapse") else tr("ausklappen", "expand"))
            }
            Reveal(splitting) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = packageInput, onValueChange = { changeSplit(it, piecesInput) }, singleLine = true,
                        label = { Text(tr("Ganze Packung", "Whole package")) }, suffix = { Text("g") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = piecesInput, onValueChange = { changeSplit(packageInput, it) }, singleLine = true,
                        label = { Text(tr("Anzahl Teile", "Pieces")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        fun g(v: Double) = text((v * 10).roundToInt() / 10.0) + " g"
        Text(
            tr("${g(sum.proteinG)} Eiweiß · ${g(sum.carbsG)} Kohlenhydrate · ${g(sum.fatG)} Fett", "${g(sum.proteinG)} protein · ${g(sum.carbsG)} carbohydrates · ${g(sum.fatG)} fat"),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        Button(onClick = { amount?.let(onConfirm) }, enabled = amount != null, modifier = Modifier.fillMaxWidth()) { Text(confirm) }
        details?.let { d ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(onClick = { showAll = !showAll }) {
                    Text(tr("Alle Nährwerte", "All nutrition values"))
                    RevealArrow(showAll, contentDescription = if (showAll) tr("einklappen", "collapse") else tr("ausklappen", "expand"))
                }
                Reveal(showAll) { AllNutrients(sum, d.forAmount(amount ?: 0.0)) }
            }
        }
        onForget?.let { TextButton(onClick = it) { Text(tr("Gemerkte Wahl löschen", "Delete saved choice")) } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            onAdjust?.let { TextButton(onClick = it) { Text(tr("Nährwerte anpassen", "Adjust nutrition values")) } }
            onCopy?.let { TextButton(onClick = it) { Text(tr("Kopieren nach …", "Copy to …")) } }
            onOther?.let { TextButton(onClick = it) { Text(tr("Anderes Lebensmittel", "Different food")) } }
            onDelete?.let { TextButton(onClick = it) { Text(deleteLabel, color = MaterialTheme.colorScheme.error) } }
        }
    }
}

private val QualityLevel.color: Color
    @Composable get() = when (this) {
        QualityLevel.GOOD -> MaterialTheme.appColors.rirGreen
        QualityLevel.MEDIUM -> MaterialTheme.appColors.rirYellow
        QualityLevel.POOR -> MaterialTheme.appColors.rirRed
    }

/** Etikett der Ampel mit Begründung. Der Text trägt die Aussage, die Farbe allein reicht nicht für alle. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QualityLine(q: FoodQuality) {
    FlowRow(
        Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(shape = CircleShape, color = q.level.color, contentColor = if (q.level == QualityLevel.POOR) Color.White else Color.Black) {
            Text(
                q.level.label, style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp).semantics { contentDescription = tr("Nährwert-Ampel: ${q.level.label}", "Nutrition traffic light: ${q.level.label}") },
            )
        }
        val reasons = q.positives.map { "+ $it" } + q.negatives.map { "− $it" }
        reasons.ifEmpty { listOf(tr("nichts Ungünstiges", "nothing unfavorable")) }.forEach {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Nährwerttabelle in der Reihenfolge der Packung, für die gewählte Menge. */
@Composable
private fun AllNutrients(sum: Nutrients, d: NutrientDetails) {
    fun grams(v: Double?, perGram: Int = 10) =
        v?.let { NumberInput.formatWeight((it * perGram).roundToInt() / perGram.toDouble()).localDecimal() + " g" } ?: tr("unbekannt", "unknown")

    @Composable
    fun line(label: String, value: String, part: Boolean = false) {
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(start = if (part) 16.dp else 0.dp, top = 8.dp, bottom = 8.dp)) {
            val color = if (part) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
            Text(label, style = MaterialTheme.typography.bodyMedium, color = color, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = color)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
    Column(Modifier.fillMaxWidth()) {
        line(tr("Fett", "Fat"), grams(sum.fatG))
        line(tr("davon gesättigt", "of which saturated"), grams(d.saturatedFatG), part = true)
        line(tr("Kohlenhydrate", "Carbohydrates"), grams(sum.carbsG))
        line(tr("davon Zucker", "of which sugar"), grams(d.sugarG), part = true)
        line(tr("Ballaststoffe", "Fiber"), grams(d.fiberG))
        line(tr("Eiweiß", "Protein"), grams(sum.proteinG))
        line(tr("Salz", "Salt"), grams(d.saltG, perGram = 100))
    }
}

/** Eigenes Lebensmittel mit Angaben von der Packung. */
@Composable
internal fun CustomFoodDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (CustomFoodEntity, onError: (String) -> Unit) -> Unit,
    barcode: String? = null,
    /** Vorbelegung beim Korrigieren; [CustomFoodEntity.id] und Barcode bleiben erhalten. */
    initial: CustomFoodEntity? = null,
) {
    fun field(v: Double?) = v?.let { NumberInput.formatWeight(it).localDecimal() } ?: ""
    var name by rememberSaveable { mutableStateOf(initialName) }
    var brand by rememberSaveable { mutableStateOf(initial?.brand.orEmpty()) }
    var kcal by rememberSaveable { mutableStateOf(field(initial?.per100?.kcal)) }
    var protein by rememberSaveable { mutableStateOf(field(initial?.per100?.proteinG)) }
    var carbs by rememberSaveable { mutableStateOf(field(initial?.per100?.carbsG)) }
    var fat by rememberSaveable { mutableStateOf(field(initial?.per100?.fatG)) }
    var portion by rememberSaveable { mutableStateOf(field(initial?.portionG)) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    @Composable
    fun number(label: String, value: String, onChange: (String) -> Unit) = OutlinedTextField(
        value = value, onValueChange = { onChange(it); error = null }, label = { Text(label) }, singleLine = true,
        isError = value.isNotBlank() && NumberInput.parseWeight(value) == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )
    val values = listOf(kcal, protein, carbs, fat).map(NumberInput::parseWeight)
    val portionG = NumberInput.parseWeight(portion)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Eigenes Lebensmittel", "Custom food")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it; error = null }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    brand, { brand = it; error = null }, label = { Text(tr("Hersteller (optional)", "Manufacturer (optional)")) },
                    supportingText = { Text(tr("Steht auf der Verpackung. Zum Teilen nötig.", "Printed on the package. Needed for sharing.")) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Text(tr("Nährwerte pro 100 g oder 100 ml", "Nutrition values per 100 g or 100 ml"), style = MaterialTheme.typography.titleSmall)
                number(tr("Kalorien (kcal)", "Calories (kcal)"), kcal) { kcal = it }
                number(tr("Eiweiß (g)", "Protein (g)"), protein) { protein = it }
                number(tr("Kohlenhydrate (g)", "Carbohydrates (g)"), carbs) { carbs = it }
                number(tr("Fett (g)", "Fat (g)"), fat) { fat = it }
                number(tr("Eine Portion in g (optional)", "One serving in g (optional)"), portion) { portion = it }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && values.all { it != null } && (portion.isBlank() || portionG != null),
                onClick = {
                    val (k, p, c, f) = values.map { it ?: 0.0 }
                    onSave(CustomFoodEntity(id = initial?.id ?: 0, name = name, per100 = Nutrients(k, p, c, f), portionG = portionG, barcode = barcode ?: initial?.barcode, brand = brand)) { error = it }
                },
            ) { Text(tr("Speichern", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } },
    )
}

private const val QUICK_MAX_KCAL = 5_000.0
private const val QUICK_MAX_G = 500.0

/** Kalorien und Makros der ganzen Portion direkt eintragen, ohne ein Lebensmittel anzulegen. */
@Composable
internal fun QuickEntryDialog(meal: Meal, onDismiss: () -> Unit, onSave: (String, Nutrients) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var kcal by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    var carbs by rememberSaveable { mutableStateOf("") }
    var fat by rememberSaveable { mutableStateOf("") }

    fun valid(v: String, max: Double, required: Boolean): Boolean {
        if (v.isBlank()) return !required
        return NumberInput.parseWeight(v)?.let { it <= max } == true
    }
    val ok = valid(kcal, QUICK_MAX_KCAL, true) && valid(protein, QUICK_MAX_G, false) && valid(carbs, QUICK_MAX_G, false) && valid(fat, QUICK_MAX_G, false)

    @Composable
    fun number(label: String, value: String, max: Double, required: Boolean, last: Boolean, modifier: Modifier, onChange: (String) -> Unit) = OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        isError = value.isNotBlank() && !valid(value, max, required),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = if (last) ImeAction.Done else ImeAction.Next),
        modifier = modifier,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Direkt eintragen · ${meal.label}", "Log directly · ${meal.label}")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name, { name = it }, label = { Text(tr("Name (optional)", "Name (optional)")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                number(tr("Kalorien (kcal)", "Calories (kcal)"), kcal, QUICK_MAX_KCAL, true, false, Modifier.fillMaxWidth()) { kcal = it }
                Text(tr("Eiweiß, Kohlenhydrate und Fett sind optional.", "Protein, carbohydrates and fat are optional."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                number(tr("Eiweiß (g)", "Protein (g)"), protein, QUICK_MAX_G, false, false, Modifier.fillMaxWidth()) { protein = it }
                number(tr("Kohlenhydrate (g)", "Carbohydrates (g)"), carbs, QUICK_MAX_G, false, false, Modifier.fillMaxWidth()) { carbs = it }
                number(tr("Fett (g)", "Fat (g)"), fat, QUICK_MAX_G, false, true, Modifier.fillMaxWidth()) { fat = it }
            }
        },
        confirmButton = {
            TextButton(
                enabled = ok,
                onClick = {
                    fun v(t: String) = NumberInput.parseWeight(t) ?: 0.0
                    onSave(name, Nutrients(v(kcal), v(protein), v(carbs), v(fat)))
                },
            ) { Text(tr("Eintragen", "Log")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } },
    )
}
