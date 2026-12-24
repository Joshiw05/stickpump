package de.gymtracker.ui.nutrition

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.i18n.localDecimal
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
)

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(private val repo: NutritionRepository) : ViewModel() {
    /** Angezeigter Tag und der heutige Tag beim letzten Öffnen. */
    private val days = MutableStateFlow(today().let { it to it })

    val state: StateFlow<TodayState> = days.flatMapLatest { (day, today) ->
        combine(repo.observeDay(day), repo.observeTarget(day)) { e, t -> TodayState(day, today, e, t) }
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

    fun update(entry: FoodEntryEntity) = viewModelScope.launch { repo.update(entry) }
    fun delete(id: Long) = viewModelScope.launch { repo.delete(id) }
}


@Composable
fun TodayScreen(onAdd: (LocalDate, Meal) -> Unit, viewModel: TodayViewModel = appViewModel()) {
    val state by viewModel.state.collectAsState()
    var editing by remember { mutableStateOf<FoodEntryEntity?>(null) }
    LifecycleResumeEffect(Unit) {
        viewModel.refreshToday()
        onPauseOrDispose { }
    }
    TodayContent(state, onMove = viewModel::move, onAdd = { onAdd(state.day, it) }, onEdit = { editing = it })
    editing?.let { e ->
        AmountSheet(
            name = e.name, brand = "", per100 = e.per100, initialG = e.amountG, choices = emptyList(), confirm = tr("Speichern", "Save"),
            onDismiss = { editing = null },
            onConfirm = { g -> viewModel.update(e.copy(amountG = g)); editing = null },
            onDelete = { viewModel.delete(e.id); editing = null },
        )
    }
}

@Composable
fun TodayContent(state: TodayState, onMove: (Int) -> Unit, onAdd: (Meal) -> Unit, onEdit: (FoodEntryEntity) -> Unit) {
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
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        when (state.day) {
                            state.today -> tr("Heute", "Today")
                            state.today.minusDays(1) -> tr("Gestern", "Yesterday")
                            else -> tr("Tagebuch", "Diary")
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    // Der Pfeil sitzt mittig in seiner 48-dp-Fläche, so schließt er optisch mit dem Titel ab.
                    Row(Modifier.offset(x = (-12).dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onMove(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = tr("Vorheriger Tag", "Previous day")) }
                        Text(state.day.format(LocalizedDate.weekdayShort), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        IconButton(onClick = { onMove(1) }, enabled = state.day < state.today) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = tr("Nächster Tag", "Next day"))
                        }
                    }
                }
                PartSwitchButton(AppPart.WORKOUT, Modifier.align(Alignment.Top))
            }
        }
        state.target?.let { t -> item { BalanceCard(state.entries, t) } }
        items(Meal.entries, key = { it.name }) { meal ->
            MealCard(meal, state.entries.filter { it.meal == meal }, onAdd = { onAdd(meal) }, onEdit = onEdit)
        }
    }
}

@Composable
private fun BalanceCard(entries: List<FoodEntryEntity>, t: CalorieTargetEntity) {
    val sum = entries.total()
    val eaten = sum.kcal.roundToInt()
    val left = t.kcal - eaten
    val leftText = if (left >= 0) tr("kcal übrig", "kcal left") else tr("kcal über dem Ziel", "kcal over the target")
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(abs(left).grouped(), style = MaterialTheme.typography.displaySmall, modifier = Modifier.alignByBaseline())
            Text(leftText, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f).alignByBaseline())
            Text(
                "${eaten.grouped()} / ${t.kcal.grouped()}",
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
        Text("$g/$target g", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
private fun MealCard(meal: Meal, entries: List<FoodEntryEntity>, onAdd: () -> Unit, onEdit: (FoodEntryEntity) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val expanded = open && entries.isNotEmpty()
    AppCard(Modifier.fillMaxWidth(), onClick = if (entries.isEmpty()) onAdd else ({ open = !open })) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(meal.label, style = MaterialTheme.typography.titleMedium)
                Text(
                    when {
                        entries.isEmpty() -> tr("Noch nichts eingetragen", "Nothing logged yet")
                        expanded -> tr("${entries.size} Lebensmittel", "${entries.size} items")
                        else -> entries.joinToString { splitBrand(it.name).first }
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (entries.isNotEmpty()) {
                Text("${entries.total().kcal.roundToInt().grouped()} kcal")
                // Der Pfeil sitzt rechts, damit Titel und Untertitel aller Karten am gleichen linken Rand beginnen.
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = if (expanded) tr("Zuklappen", "Collapse") else tr("Aufklappen", "Expand"),
                    modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalIconButton(onClick = onAdd) { Icon(Icons.Filled.Add, contentDescription = tr("${meal.label}: Lebensmittel eintragen", "${meal.label}: log food")) }
        }
        if (expanded) Column(
            Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp))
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
        }
    }
}
