package de.gymtracker.ui.nutrition

import de.gymtracker.ui.nav.NavMotion
import androidx.compose.animation.AnimatedContent
import de.gymtracker.ui.common.BottomSheet
import de.gymtracker.ui.common.RollingNumber
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import de.gymtracker.ui.common.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import de.gymtracker.ui.common.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.gymtracker.core.i18n.localDecimal
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.nutrition.Meal
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.data.nutrition.FoodItem
import de.gymtracker.ui.common.AppCard
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.decodeToImageBitmap

/** Kamera oder Galerie, als Blatt von unten. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhotoSourceSheet(picker: PhotoPicker, onDismiss: () -> Unit) {
    BottomSheet(onDismiss, MaterialTheme.colorScheme.surfaceContainerHigh) { close ->
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("Mahlzeit per Foto", "Meal by photo"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Button(onClick = { close { onDismiss(); picker.take() } }, modifier = Modifier.fillMaxWidth()) { Text(tr("Foto aufnehmen", "Take photo")) }
            FilledTonalButton(onClick = { close { onDismiss(); picker.choose() } }, modifier = Modifier.fillMaxWidth()) { Text(tr("Aus Galerie wählen", "Choose from gallery")) }
        }
    }
}

/** Alles ab dem gewählten Foto: Beschreibung, Warten, Ergebnis. [onLogged] bekommt die IDs der neuen Einträge. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun MealPhotoScreen(meal: Meal, onMeal: (Meal) -> Unit, onOtherPhoto: () -> Unit, onLogged: (List<Long>) -> Unit, viewModel: MealPhotoViewModel) {
    val state by viewModel.state.collectAsState()
    /** Zeile, deren Menge oder Lebensmittel gerade geändert wird. */
    var editing by remember { mutableStateOf<Int?>(null) }
    var searching by remember { mutableStateOf(false) }

    AnimatedContent(searching, transitionSpec = { NavMotion.step(forward = targetState) }, label = "meal-photo-search") { search ->
        if (search) {
        val row = state.rows.firstOrNull { it.id == editing }
        FoodPicker(
            initial = row?.detected.orEmpty(), search = viewModel::search,
            onBack = { searching = false; editing = null },
            onPick = { food ->
                if (row != null) viewModel.replace(row.id, food) else editing = viewModel.addRow(food).id
                searching = false
            },
        )
        } else {
    BackHandler { viewModel.back() }
    MealPhotoContent(
        state, meal, onBack = viewModel::back, onMeal = onMeal, onHint = viewModel::setHint, onAnalyze = viewModel::analyze, onOtherPhoto = onOtherPhoto,
        onRow = { editing = it.id; searching = it.food == null },
        onAdd = { editing = null; searching = true },
        onLog = { viewModel.log(meal, onLogged) },
    )
        }
    }
    if (searching) return
    val row = state.rows.firstOrNull { it.id == editing }
    val food = row?.food ?: return
    AmountSheet(
        name = food.name, brand = food.brand, per100 = food.per100, initialG = row.grams, choices = emptyList(),
        confirm = tr("Übernehmen", "Apply"),
        onDismiss = { editing = null },
        onConfirm = { viewModel.setGrams(row.id, it); editing = null },
        onDelete = { viewModel.remove(row.id); editing = null },
        details = food.details, portionG = food.portionG,
        deleteLabel = tr("Entfernen", "Remove"),
        onOther = { searching = true },
        onForget = if (row.remembered) ({ viewModel.forget(row.id); editing = null }) else null,
    )
}

@Composable
fun MealPhotoContent(
    state: MealPhotoState,
    meal: Meal,
    onBack: () -> Unit = {},
    onMeal: (Meal) -> Unit = {},
    onHint: (String) -> Unit = {},
    onAnalyze: () -> Unit = {},
    onOtherPhoto: () -> Unit = {},
    onRow: (PhotoRow) -> Unit = {},
    onAdd: () -> Unit = {},
    onLog: () -> Unit = {},
    /** Für Tests abschaltbar, eine endlose Animation wird dort nie fertig. */
    animate: Boolean = true,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        MealHeader(meal, onBack, onMeal)
        AnimatedContent(state.step, Modifier.weight(1f), transitionSpec = { NavMotion.step((targetState?.ordinal ?: -1) > (initialState?.ordinal ?: -1)) }, label = "meal-photo") { step ->
            Column(Modifier.fillMaxSize()) {
                when (step) {
                    PhotoStep.DESCRIBE -> Describe(state, onHint, onAnalyze, onOtherPhoto, Modifier.weight(1f))
                    PhotoStep.WAIT -> Wait(state, onBack, animate, Modifier.weight(1f))
                    PhotoStep.RESULT -> Result(state, onBack, onRow, onAdd, onLog, Modifier.weight(1f))
                    null -> Unit
                }
            }
        }
    }
}

@Composable
private fun Photo(jpeg: ByteArray?, height: Dp) {
    val image = remember(jpeg) { jpeg?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() } } ?: return
    Image(
        image, contentDescription = tr("Foto der Mahlzeit", "Photo of the meal"), contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().height(height).clip(MaterialTheme.shapes.large),
    )
}

@Composable
private fun Describe(state: MealPhotoState, onHint: (String) -> Unit, onAnalyze: () -> Unit, onOtherPhoto: () -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Photo(state.photo, 240.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("Was ist auf dem Teller?", "What is on the plate?"), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(tr("Freiwillig", "Optional"), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedTextField(
            value = state.hint, onValueChange = onHint, minLines = 2, maxLines = 4,
            placeholder = { Text(tr("z. B. Sauerbraten mit 3 Klößen", "e.g. Sauerbraten mit 3 Klößen (German works best)")) },
            supportingText = { Text(tr("Mit Gericht, Stückzahl oder Gramm wird das Ergebnis deutlich besser.", "Naming the dish, pieces or grams improves the result a lot.")) },
            shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
        )
        state.problem?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Button(onClick = onAnalyze, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.hint.isBlank()) tr("Ohne Beschreibung auswerten", "Analyze without description") else tr("Auswerten", "Analyze"))
        }
        TextButton(onClick = onOtherPhoto) { Text(tr("Anderes Foto", "Different photo")) }
    }
}

@Composable
private fun Wait(state: MealPhotoState, onCancel: () -> Unit, animate: Boolean, modifier: Modifier) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Photo(state.photo, 240.dp)
        Spacer(Modifier.height(24.dp))
        if (animate) {
            val lift by rememberInfiniteTransition(label = "lift").animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "lift")
            LiftingStickman { lift }
        } else LiftingStickman { 1f }
        Text(
            tr("Foto wird ausgewertet", "Analyzing photo"), style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(
            tr("Dauert je nach Handy etwa 20 Sekunden bis eine Minute. Das Foto bleibt auf deinem Handy.", "Takes about 20 seconds to a minute depending on your phone. The photo stays on your phone."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        TextButton(onClick = onCancel) { Text(tr("Abbrechen", "Cancel")) }
    }
}

/** Strichmännchen, das die Hantel über den Kopf drückt: [position] 0 = unten, 1 = oben. */
@Composable
private fun LiftingStickman(position: () -> Float) {
    val body = MaterialTheme.colorScheme.onSurface
    val bar = MaterialTheme.colorScheme.secondary
    Canvas(Modifier.size(130.dp)) {
        val u = size.width / 130f
        fun line(color: androidx.compose.ui.graphics.Color, x1: Float, y1: Float, x2: Float, y2: Float, w: Float = 6f) =
            drawLine(color, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), w * u, StrokeCap.Round)
        val lift = position()
        val y = 34f - 18f * lift
        drawCircle(body, 10f * u, Offset(65f * u, 48f * u), style = androidx.compose.ui.graphics.drawscope.Stroke(5f * u))
        line(body, 65f, 60f, 65f, 94f)
        line(body, 65f, 94f, 51f, 122f)
        line(body, 65f, 94f, 79f, 122f)
        for (side in listOf(-1f, 1f)) {
            line(body, 65f, 74f, 65f + side * 22f, 60f - 8f * lift)
            line(body, 65f + side * 22f, 60f - 8f * lift, 65f + side * 22f, y)
            line(bar, 65f + side * 50f, y - 10f, 65f + side * 50f, y + 10f, 10f)
        }
        line(bar, 9f, y, 121f, y)
    }
}

@Composable
private fun Result(state: MealPhotoState, onChange: () -> Unit, onRow: (PhotoRow) -> Unit, onAdd: () -> Unit, onLog: () -> Unit, modifier: Modifier) {
    LazyColumn(modifier.fillMaxWidth()) {
        item {
            Photo(state.photo, 110.dp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (state.hint.isBlank()) tr("Ohne Beschreibung ausgewertet", "Analyzed without description") else "„${state.hint.trim()}“",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
                TextButton(onClick = onChange) { Text(tr("Ändern", "Change")) }
            }
        }
        items(state.rows, key = { it.id }) { ResultRow(it) { onRow(it) } }
        item { TextButton(onClick = onAdd, modifier = Modifier.padding(vertical = 4.dp)) { Text(tr("Lebensmittel hinzufügen", "Add food")) } }
    }
    val total = state.total
    val count = state.loggable.size
    AppCard(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RollingNumber("${total.kcal.roundToInt().grouped()} kcal", null, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            Text(tr("Schätzung, bitte prüfen", "Estimate, please check"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val (p, c, f) = listOf(total.proteinG, total.carbsG, total.fatG).map { it.roundToInt() }
        Text(
            tr("$p g Eiweiß · $c g Kohlenhydrate · $f g Fett", "$p g protein · $c g carbohydrates · $f g fat"),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp),
        )
        Button(onClick = onLog, enabled = count > 0, modifier = Modifier.fillMaxWidth()) {
            Text(if (count == 1) tr("1 Lebensmittel eintragen", "Log 1 food") else tr("$count Lebensmittel eintragen", "Log $count foods"))
        }
    }
}

@Composable
private fun ResultRow(row: PhotoRow, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = tr("Ändern", "Change"), onClick = onClick).padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val food = row.food
        Column(Modifier.weight(1f)) {
            Text(food?.name ?: row.detected, maxLines = 2, overflow = TextOverflow.Ellipsis)
            @Composable fun sub(text: String, warn: Boolean = false) =
                Text(text, style = MaterialTheme.typography.bodySmall, color = if (warn) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
            when {
                food == null -> sub(tr("Nicht gefunden, tippen und suchen", "Not found, tap to search"), warn = true)
                row.substitute -> sub(tr("Ersatz für „${row.detected}“", "Stand-in for “${row.detected}”"), warn = true)
                row.remembered -> sub(tr("Deine gemerkte Wahl für „${row.detected}“", "Your saved choice for “${row.detected}”"))
                food.brand.isNotEmpty() -> sub(food.brand)
            }
            row.note?.let { sub(it) }
        }
        Column(horizontalAlignment = Alignment.End) {
            if (food != null) Text("${row.nutrients.kcal.roundToInt()} kcal", style = MaterialTheme.typography.bodyMedium)
            Text("${NumberInput.formatWeight(row.grams).localDecimal()} g", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** Datenbanksuche, um ein Lebensmittel zu tauschen oder zu ergänzen. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun FoodPicker(initial: String, search: suspend (String) -> List<FoodItem>, onBack: () -> Unit, onPick: (FoodItem) -> Unit) {
    var query by rememberSaveable { mutableStateOf(initial) }
    var hits by remember { mutableStateOf<List<FoodItem>?>(null) }
    LaunchedEffect(query) {
        delay(150)
        hits = if (query.trim().length < 2) null else search(query)
    }
    BackHandler { onBack() }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Zurück", "Back")) }
            Text(tr("Lebensmittel wählen", "Choose food"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(8.dp))
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true, shape = CircleShape,
            placeholder = { Text(tr("Lebensmittel suchen", "Search foods")) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), modifier = Modifier.fillMaxWidth(),
        )
        LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
            if (hits?.isEmpty() == true) item { Text(tr("Nichts gefunden.", "Nothing found."), modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp)) }
            items(hits.orEmpty()) { FoodRow(FoodChoice(it), onClick = { onPick(it) }) }
        }
    }
}
