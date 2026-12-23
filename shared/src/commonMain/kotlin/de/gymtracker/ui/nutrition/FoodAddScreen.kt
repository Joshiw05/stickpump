package de.gymtracker.ui.nutrition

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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import de.gymtracker.data.db.entity.CustomFoodEntity
import de.gymtracker.data.db.entity.FoodEntryEntity
import de.gymtracker.data.nutrition.BarcodeResult
import de.gymtracker.data.nutrition.FoodItem
import de.gymtracker.data.nutrition.FoodRepository
import de.gymtracker.data.nutrition.NutritionRepository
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
data class FoodAddState(val recent: List<FoodChoice> = emptyList(), val results: List<FoodChoice>? = null)

@OptIn(ExperimentalCoroutinesApi::class)
class FoodAddViewModel(
    saved: SavedStateHandle,
    private val foods: FoodRepository,
    private val repo: NutritionRepository,
) : ViewModel() {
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

    val state: StateFlow<FoodAddState> = combine(recent, recentDetails, found) { r, d, f ->
        FoodAddState(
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

    fun setMeal(meal: Meal) { _meal.value = meal }
    fun search(text: String) { _query.value = text }

    fun add(item: FoodItem, amountG: Double) = viewModelScope.launch {
        repo.add(day, _meal.value, item, amountG)
        _query.value = ""
        message.value = "${item.name} eingetragen"
        loadRecent()
    }

    /** Legt ein eigenes Lebensmittel an und liefert es zum Eintragen, oder eine anzeigbare Fehlermeldung. */
    fun createCustom(food: CustomFoodEntity, onResult: (FoodItem?, String?) -> Unit) = viewModelScope.launch {
        try {
            val id = foods.saveCustom(food)
            onResult(FoodItem(food.name.trim(), "", food.per100, food.portionG, customFoodId = id), null)
        } catch (e: IllegalArgumentException) {
            onResult(null, e.message)
        }
    }

    /** Freier Eintrag: Die Werte gelten für die ganze Portion und werden als 100 g gespeichert, es entsteht kein Lebensmittel. */
    fun addQuick(name: String, total: Nutrients) = viewModelScope.launch {
        val label = name.trim().ifEmpty { QUICK_NAME }
        repo.add(day, _meal.value, FoodItem(label, "", total, portionG = null), 100.0)
        message.value = "$label eingetragen"
        loadRecent()
    }

    suspend fun lookup(code: String): BarcodeResult = foods.byBarcode(code)

    /** Treffer mit der zuletzt gegessenen Menge. */
    fun choice(item: FoodItem) = FoodChoice(item, recent.value.firstOrNull { it.isSame(item) }?.amountG)

    private fun FoodEntryEntity.isSame(item: FoodItem) =
        if (item.foodId != null) foodId == item.foodId else item.customFoodId != null && customFoodId == item.customFoodId

    private companion object {
        const val QUICK_NAME = "Direkt eingetragen"
        const val SEARCH_DELAY_MS = 150L
        const val RECENT_SHOWN = 20
        const val RECENT_KNOWN = 200
    }
}

/** Suche mit zuletzt gegessenen Lebensmitteln. Nach dem Eintragen bleibt die Seite offen für das nächste. */
@Composable
fun FoodAddScreen(onBack: () -> Unit, viewModel: FoodAddViewModel = appViewModel()) {
    val meal by viewModel.meal.collectAsState()
    val query by viewModel.query.collectAsState()
    val state by viewModel.state.collectAsState()
    val message by viewModel.message.collectAsState()
    var picked by remember { mutableStateOf<FoodChoice?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var scanning by rememberSaveable { mutableStateOf(false) }
    var quick by rememberSaveable { mutableStateOf(false) }
    /** Gescannter Code ohne Eintrag: erst Nachfrage, mit [creating] dann das Formular. */
    var unknownCode by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.message.value = null
        }
    }

    val platform = LocalAppGraph.current.platform
    Box(Modifier.fillMaxSize().imePadding()) {
        if (scanning) {
            BarcodeScanScreen(
                active = picked == null && unknownCode == null,
                onBack = { scanning = false },
                onCode = { code ->
                    when (val r = viewModel.lookup(code)) {
                        is BarcodeResult.Found -> picked = viewModel.choice(r.item)
                        is BarcodeResult.Unknown -> unknownCode = r.barcode
                        BarcodeResult.Invalid -> Unit
                    }
                },
            )
        } else FoodAddContent(
            meal, query, state, onScan = { scanning = true }, canScan = platform.canScan,
            onBack = onBack, onMeal = viewModel::setMeal, onQuery = viewModel::search,
            onPick = { picked = it }, onCreate = { creating = true }, onQuick = { quick = true },
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    picked?.let { c ->
        AmountSheet(
            name = c.item.name, brand = c.item.brand, per100 = c.item.per100, initialG = c.startG,
            choices = listOfNotNull(c.item.portionG?.let { "1 Portion" to it }, "100 g" to 100.0, c.lastG?.let { "Zuletzt" to it }),
            confirm = "Eintragen",
            onDismiss = { picked = null },
            onConfirm = { g -> viewModel.add(c.item, g); picked = null; scanning = false },
            details = c.item.details,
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
            title = { Text("Produkt nicht gefunden") },
            text = { Text("Der Code $code steht nicht in der Datenbank. Lege das Produkt mit den Werten von der Packung an, dann findet der Scan es beim nächsten Mal.") },
            confirmButton = { TextButton(onClick = { creating = true }) { Text("Selbst anlegen") } },
            dismissButton = { TextButton(onClick = { unknownCode = null }) { Text("Weiter scannen") } },
        )
    }
    if (creating) {
        CustomFoodDialog(
            initialName = query.trim(),
            barcode = unknownCode,
            onDismiss = { creating = false; unknownCode = null },
            onSave = { food, onError ->
                viewModel.createCustom(food) { item, error ->
                    if (item != null) {
                        creating = false
                        unknownCode = null
                        picked = FoodChoice(item)
                    } else {
                        onError(error ?: "Speichern hat nicht geklappt.")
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
    onScan: () -> Unit = {},
    canScan: Boolean = false,
) {
    var chooseMeal by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") }
            Box {
                Row(
                    Modifier.clickable(onClickLabel = "Mahlzeit wechseln") { chooseMeal = true }.padding(8.dp),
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
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            placeholder = { Text("Lebensmittel suchen") },
            singleLine = true,
            shape = CircleShape,
            trailingIcon = {
                Row(Modifier.padding(end = 4.dp)) {
                    if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Clear, contentDescription = "Suche leeren") }
                    if (canScan) FilledTonalIconButton(onClick = onScan) { Icon(Icons.Filled.QrCodeScanner, contentDescription = "Barcode scannen") }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.fillMaxWidth(),
        )
        val list = state.results ?: state.recent
        Button(onClick = onQuick, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Nährwerte direkt eintragen") }
        LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
            if (state.results == null) item {
                Text(
                    if (state.recent.isEmpty()) "Suche nach einem Lebensmittel oder einer Marke. Was du einträgst, steht beim nächsten Mal hier." else "Zuletzt gegessen",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
            if (state.results?.isEmpty() == true) item {
                Text("Nichts gefunden.", modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp))
            }
            items(list) { c -> FoodRow(c, onClick = { onPick(c) }) }
            item { TextButton(onClick = onCreate, modifier = Modifier.padding(vertical = 8.dp)) { Text("Eigenes Lebensmittel anlegen") } }
        }
    }
}

@Composable
private fun FoodRow(c: FoodChoice, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(c.item.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val sub = c.item.brand.ifEmpty { if (c.item.customFoodId != null) "Eigenes Lebensmittel" else null }
            sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("${c.item.per100.kcal.roundToInt()} kcal", style = MaterialTheme.typography.bodyMedium)
            Text("je 100 g", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = de.gymtracker.ui.common.rememberKeyboardAwareSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) { AmountContent(name, brand, per100, initialG, choices, confirm, onConfirm, onDelete, details) }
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
) {
    fun text(g: Double) = NumberInput.formatWeight(g).localDecimal()
    var input by rememberSaveable { mutableStateOf(text(initialG)) }
    val amount = NumberInput.parseWeight(input)?.takeIf { it > 0 && it <= MAX_G }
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
            Text("${sum.kcal.roundToInt().grouped()} kcal", style = MaterialTheme.typography.headlineSmall)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            val now = amount ?: 0.0
            FilledTonalIconButton(onClick = { input = text(now - STEP_G) }, enabled = now > STEP_G, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.Remove, contentDescription = "10 Gramm weniger")
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                suffix = { Text("g") },
                isError = amount == null,
                supportingText = if (amount == null) ({ Text("1 bis 5.000 g") }) else null,
                textStyle = MaterialTheme.typography.headlineSmall.copy(textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                modifier = Modifier.width(150.dp),
            )
            FilledTonalIconButton(onClick = { input = text((now + STEP_G).coerceAtMost(MAX_G)) }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.Add, contentDescription = "10 Gramm mehr")
            }
        }
        if (choices.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            choices.forEach { (label, g) -> StickFilterChip(selected = amount == g, onClick = { input = text(g) }, label = { Text(label) }) }
        }
        fun g(v: Double) = text((v * 10).roundToInt() / 10.0) + " g"
        Text(
            "${g(sum.proteinG)} Eiweiß · ${g(sum.carbsG)} Kohlenhydrate · ${g(sum.fatG)} Fett",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        Button(onClick = { amount?.let(onConfirm) }, enabled = amount != null, modifier = Modifier.fillMaxWidth()) { Text(confirm) }
        details?.let { d ->
            TextButton(onClick = { showAll = !showAll }) {
                Text("Alle Nährwerte")
                Icon(if (showAll) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = if (showAll) "einklappen" else "ausklappen")
            }
            if (showAll) AllNutrients(sum, d.forAmount(amount ?: 0.0))
        }
        onDelete?.let { TextButton(onClick = it) { Text("Eintrag löschen", color = MaterialTheme.colorScheme.error) } }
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
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp).semantics { contentDescription = "Nährwert-Ampel: ${q.level.label}" },
            )
        }
        val reasons = q.positives.map { "+ $it" } + q.negatives.map { "− $it" }
        reasons.ifEmpty { listOf("nichts Ungünstiges") }.forEach {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Nährwerttabelle in der Reihenfolge der Packung, für die gewählte Menge. */
@Composable
private fun AllNutrients(sum: Nutrients, d: NutrientDetails) {
    fun grams(v: Double?, perGram: Int = 10) =
        v?.let { NumberInput.formatWeight((it * perGram).roundToInt() / perGram.toDouble()).localDecimal() + " g" } ?: "unbekannt"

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
        line("Fett", grams(sum.fatG))
        line("davon gesättigt", grams(d.saturatedFatG), part = true)
        line("Kohlenhydrate", grams(sum.carbsG))
        line("davon Zucker", grams(d.sugarG), part = true)
        line("Ballaststoffe", grams(d.fiberG))
        line("Eiweiß", grams(sum.proteinG))
        line("Salz", grams(d.saltG, perGram = 100))
    }
}

/** Eigenes Lebensmittel mit Angaben von der Packung. */
@Composable
internal fun CustomFoodDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (CustomFoodEntity, onError: (String) -> Unit) -> Unit,
    barcode: String? = null,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var kcal by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    var carbs by rememberSaveable { mutableStateOf("") }
    var fat by rememberSaveable { mutableStateOf("") }
    var portion by rememberSaveable { mutableStateOf("") }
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
        title = { Text("Eigenes Lebensmittel") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it; error = null }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Nährwerte pro 100 g oder 100 ml", style = MaterialTheme.typography.titleSmall)
                number("Kalorien (kcal)", kcal) { kcal = it }
                number("Eiweiß (g)", protein) { protein = it }
                number("Kohlenhydrate (g)", carbs) { carbs = it }
                number("Fett (g)", fat) { fat = it }
                number("Eine Portion in g (optional)", portion) { portion = it }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && values.all { it != null } && (portion.isBlank() || portionG != null),
                onClick = {
                    val (k, p, c, f) = values.map { it ?: 0.0 }
                    onSave(CustomFoodEntity(name = name, per100 = Nutrients(k, p, c, f), portionG = portionG, barcode = barcode)) { error = it }
                },
            ) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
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
        title = { Text("Direkt eintragen · ${meal.label}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name, { name = it }, label = { Text("Name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                number("Kalorien (kcal)", kcal, QUICK_MAX_KCAL, true, false, Modifier.fillMaxWidth()) { kcal = it }
                Text("Eiweiß, Kohlenhydrate und Fett sind optional.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                number("Eiweiß (g)", protein, QUICK_MAX_G, false, false, Modifier.fillMaxWidth()) { protein = it }
                number("Kohlenhydrate (g)", carbs, QUICK_MAX_G, false, false, Modifier.fillMaxWidth()) { carbs = it }
                number("Fett (g)", fat, QUICK_MAX_G, false, true, Modifier.fillMaxWidth()) { fat = it }
            }
        },
        confirmButton = {
            TextButton(
                enabled = ok,
                onClick = {
                    fun v(t: String) = NumberInput.parseWeight(t) ?: 0.0
                    onSave(name, Nutrients(v(kcal), v(protein), v(carbs), v(fat)))
                },
            ) { Text("Eintragen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
