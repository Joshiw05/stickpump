@file:OptIn(ExperimentalComposeUiApi::class)

package de.gymtracker.ui.nutrition

import de.gymtracker.ui.common.RollingNumber
import de.gymtracker.core.i18n.tr
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import de.gymtracker.ui.common.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import de.gymtracker.ui.common.StickMotion
import de.gymtracker.ui.common.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.health.PhaseType
import de.gymtracker.core.nutrition.ActivityLevel
import de.gymtracker.core.nutrition.CalorieTarget
import de.gymtracker.core.nutrition.EnergyNeeds
import de.gymtracker.core.nutrition.EnergyProfile
import de.gymtracker.core.nutrition.GoalRate
import de.gymtracker.core.stats.Sex
import de.gymtracker.core.time.today
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.data.nutrition.NutritionRepository
import de.gymtracker.data.nutrition.NutritionSetup
import de.gymtracker.ui.common.Floribaer
import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.ui.common.StickFilterChip
import de.gymtracker.ui.onboarding.ChoiceCard
import de.gymtracker.ui.onboarding.PageDots
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class NutritionSetupViewModel(private val repo: NutritionRepository) : ViewModel() {
    private val _form = MutableStateFlow<NutritionSetup?>(null)
    /** Null, bis die bekannten Angaben geladen sind. */
    val form: StateFlow<NutritionSetup?> = _form.asStateFlow()
    private val _preview = MutableStateFlow<CalorieTarget?>(null)
    val preview: StateFlow<CalorieTarget?> = _preview.asStateFlow()
    private var saving = false
    private var touched = false

    /** Übernimmt die aktuellen Daten, solange noch nichts von Hand geändert wurde. */
    fun load() = viewModelScope.launch {
        val draft = repo.setupDraft()
        if (!touched) _form.value = draft
    }

    /** Mann/Frau aus dem Onboarding, dort steht die Frage schon vorher. */
    fun setSex(sex: Sex) {
        _form.value = _form.value?.copy(sex = sex)
    }

    fun update(change: (NutritionSetup) -> NutritionSetup) {
        touched = true
        _form.value = _form.value?.let(change)
        _preview.value = null
    }

    fun loadPreview() {
        val f = _form.value?.takeIf { it.toProfile() != null } ?: return
        viewModelScope.launch { _preview.value = repo.preview(f) }
    }

    /** Speichert Angaben und Tagesziel, danach folgt [onSaved]. */
    fun finish(onSaved: () -> Unit) {
        val f = _form.value ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            try {
                repo.setUp(f)
                touched = false
                onSaved()
            } finally {
                saving = false
            }
        }
    }
}

/** Schritte der Einrichtung, einzeln auch Seiten im Onboarding. */
enum class NutritionStep {
    GOAL, BODY, ACTIVITY, TARGET;

    fun canAdvance(form: NutritionSetup?, preview: CalorieTarget?): Boolean = when (this) {
        BODY -> form?.toProfile() != null
        TARGET -> preview != null
        else -> form != null
    }
}

private val PAGES = NutritionStep.entries.size

@Composable
fun NutritionSetupPage(
    step: NutritionStep,
    form: NutritionSetup,
    preview: CalorieTarget?,
    update: ((NutritionSetup) -> NutritionSetup) -> Unit,
    animate: Boolean = true,
) = when (step) {
    NutritionStep.GOAL -> GoalPage(form, update)
    NutritionStep.BODY -> BodyPage(form, update)
    NutritionStep.ACTIVITY -> ActivityPage(form, update)
    NutritionStep.TARGET -> TargetPage(preview, animate)
}

/** Einrichtung der Ernährung: Ziel, Angaben zur Person, Alltag, Startziel. "Zurück" auf der ersten Seite bricht ab. */
@Composable
fun NutritionSetupScreen(onCancel: () -> Unit, onDone: () -> Unit = {}, viewModel: NutritionSetupViewModel = appViewModel()) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val form by viewModel.form.collectAsState()
    val preview by viewModel.preview.collectAsState()
    fun back() = if (page > 0) page -= 1 else onCancel()
    BackHandler { back() }
    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(page, form) { if (page == PAGES - 1) viewModel.loadPreview() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val f = form ?: return@Surface
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = ::back) { Text(if (page == 0) tr("Abbrechen", "Cancel") else tr("Zurück", "Back")) }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) { PageDots(page, PAGES) }
            }
            AnimatedContent(
                targetState = page,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(StickMotion.ease(StickMotion.SCREEN_IN_MS)) { it * dir / 3 } + fadeIn(StickMotion.ease(StickMotion.SCREEN_IN_MS))) togetherWith
                        (slideOutHorizontally(StickMotion.ease(StickMotion.SCREEN_OUT_MS)) { -it * dir / 3 } + fadeOut(StickMotion.ease(StickMotion.SCREEN_OUT_MS)))
                },
                label = "nutrition-setup",
            ) { p ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    NutritionSetupPage(NutritionStep.entries[p], f, preview, viewModel::update)
                }
            }
            Button(
                onClick = { if (page == PAGES - 1) viewModel.finish(onDone) else page += 1 },
                enabled = NutritionStep.entries[page].canAdvance(f, preview),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) { Text(if (page == PAGES - 1) tr("Los geht's", "Let's go") else tr("Weiter", "Continue")) }
        }
    }
}

@Composable
private fun PageTitle(text: String) =
    Text(text, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })

@Composable
private fun GoalPage(f: NutritionSetup, update: ((NutritionSetup) -> NutritionSetup) -> Unit) {
    PageTitle(tr("Was ist dein Ziel?", "What is your goal?"))
    listOf(PhaseType.CUT, PhaseType.MAINTAIN, PhaseType.BULK).forEach { g ->
        ChoiceCard(g.nutritionLabel, g.nutritionHint, selected = f.goal == g, onClick = { update { it.copy(goal = g) } })
    }
}

@Composable
private fun BodyPage(f: NutritionSetup, update: ((NutritionSetup) -> NutritionSetup) -> Unit) {
    val unit = LocalWeightUnit.current
    // Eigene Texte, damit halbe Eingaben wie "18" beim Tippen stehen bleiben.
    var height by rememberSaveable { mutableStateOf(f.heightCm?.let(NumberInput::formatWeight).orEmpty()) }
    var weight by rememberSaveable { mutableStateOf(f.weightKg?.let(unit::format).orEmpty()) }
    var year by rememberSaveable { mutableStateOf(f.birthYear?.toString().orEmpty()) }
    val weightKnown = remember { f.weightKg != null }
    val thisYear = remember { today().year }

    PageTitle(tr("Über dich", "About you"))
    Text(
        tr("Daraus berechne ich deinen Kalorienbedarf. Alles bleibt auf deinem Gerät.", "From that I calculate your calorie need. Everything stays on your device."),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    NumberField(tr("Größe (cm)", "Height (cm)"), height, f.heightCm?.let { it in EnergyProfile.HEIGHT_RANGE_CM } == true, tr("Zwischen 120 und 230 cm", "Between 120 and 230 cm")) { t ->
        height = t
        update { it.copy(heightCm = NumberInput.parseWeight(t)) }
    }
    NumberField(
        tr("Gewicht (${unit.symbol})", "Weight (${unit.symbol})"), weight, f.weightKg?.let { it in EnergyProfile.WEIGHT_RANGE_KG } == true,
        tr("Zwischen ${unit.display(30.0)} und ${unit.display(300.0)} ${unit.symbol}", "Between ${unit.display(30.0)} and ${unit.display(300.0)} ${unit.symbol}"), hint = if (weightKnown) tr("Aus deinen Daten übernommen", "Taken from your data") else null,
    ) { t ->
        weight = t
        update { it.copy(weightKg = unit.parse(t)) }
    }
    val years = thisYear - EnergyProfile.AGE_RANGE.last..thisYear - EnergyProfile.AGE_RANGE.first
    NumberField(tr("Geburtsjahr", "Birth year"), year, f.birthYear?.let { it in years } == true, tr("Zwischen ${years.first} und ${years.last}", "Between ${years.first} and ${years.last}"), decimal = false, last = true) { t ->
        year = t
        update { it.copy(birthYear = t.trim().toIntOrNull()) }
    }
    Text(tr("Referenz für die Formel", "Reference for the formula"), style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Sex.MALE to tr("Mann", "Male"), Sex.FEMALE to tr("Frau", "Female")).forEach { (s, label) ->
            StickFilterChip(selected = f.sex == s, onClick = { update { it.copy(sex = s) } }, label = { Text(label) })
        }
    }
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    valid: Boolean,
    error: String,
    hint: String? = null,
    decimal: Boolean = true,
    last: Boolean = false,
    onChange: (String) -> Unit,
) {
    val wrong = value.isNotBlank() && !valid
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = wrong,
        supportingText = (if (wrong) error else hint)?.let { t -> { Text(t) } },
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = if (last) ImeAction.Done else ImeAction.Next,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActivityPage(f: NutritionSetup, update: ((NutritionSetup) -> NutritionSetup) -> Unit) {
    PageTitle(tr("Wie aktiv ist dein Alltag?", "How active is your daily life?"))
    Text(
        tr("Ohne Krafttraining, das zählt unten extra.", "Without strength training, that counts separately below."),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ActivityLevel.entries.forEach { a ->
        ChoiceCard(a.label, a.hint, selected = f.activity == a, onClick = { update { it.copy(activity = a) } })
    }
    Text(tr("Krafttrainings pro Woche", "Strength workouts per week"), style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EnergyNeeds.TRAININGS_PER_WEEK.forEach { n ->
            StickFilterChip(selected = f.trainingsPerWeek == n, onClick = { update { it.copy(trainingsPerWeek = n) } }, label = { Text("$n") })
        }
    }
}

@Composable
private fun TargetPage(t: CalorieTarget?, animate: Boolean) {
    if (t == null) return
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Floribaer(size = 170.dp, animate = animate, description = tr("Floribär freut sich auf dich", "Floribär is looking forward to you"))
        Text(tr("Dein Startziel", "Your starting target"), style = MaterialTheme.typography.titleMedium)
        RollingNumber("${t.kcal.grouped()} kcal", null, style = MaterialTheme.typography.displaySmall)
        Text(t.macroText(), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        t.limits.forEach { Text(it.text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
        Text(
            tr("Das ist eine Schätzung. Nach etwa drei Wochen kann ich dir einen Wert aus deinen eigenen Daten vorschlagen. ", "This is an estimate. After about three weeks I can suggest a value from your own data. ") +
                tr("Trage dafür dein Essen ein und wiege dich mehrmals pro Woche.", "For that, log your food and weigh yourself several times a week."),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
    }
}

internal val PhaseType.nutritionLabel: String
    get() = when (this) {
        PhaseType.CUT -> tr("Abnehmen", "Lose weight")
        PhaseType.MAINTAIN -> tr("Halten", "Hold")
        PhaseType.BULK -> tr("Aufbauen", "Build muscle")
    }

private val PhaseType.nutritionHint: String
    get() {
        val rate = NumberInput.formatDecimals(abs(GoalRate.of(this).standard), 2).trimEnd('0')
        return when (this) {
            PhaseType.CUT -> tr("Etwa $rate % pro Woche, Muskeln schützen", "About $rate % per week, protecting muscle")
            PhaseType.MAINTAIN -> tr("Gewicht stabil, Kraft weiter steigern", "Stable weight, keep getting stronger")
            PhaseType.BULK -> tr("Etwa $rate % pro Woche, kleiner Überschuss", "About $rate % per week, small surplus")
        }
    }

/** Ganze Zahl mit Tausenderpunkt. */
internal fun Int.grouped(): String = NumberInput.formatGrouped(this)

internal fun CalorieTarget.macroText(): String = tr("$proteinG g Eiweiß · $carbsG g Kohlenhydrate · $fatG g Fett", "$proteinG g protein · $carbsG g carbohydrates · $fatG g fat")
