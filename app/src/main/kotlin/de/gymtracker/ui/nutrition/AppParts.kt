package de.gymtracker.ui.nutrition

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.gymtracker.AppState
import de.gymtracker.data.db.dao.SessionDao
import de.gymtracker.data.nutrition.NutritionRepository
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.data.settings.StartArea
import de.gymtracker.ui.nav.AppNav
import de.gymtracker.ui.theme.appColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.hypot
import kotlin.math.max

/** Die beiden Teile der App. */
enum class AppPart(val switchLabel: String, val icon: ImageVector) {
    WORKOUT("Zum Workout wechseln", Icons.Filled.FitnessCenter),
    NUTRITION("Zur Ernährung wechseln", Icons.Filled.Restaurant),
}

/** Wechselt den App-Teil. Der Mittelpunkt des Buttons (Root-Koordinaten) ist der Ursprung der Überblende. */
private val LocalPartSwitch = staticCompositionLocalOf<(AppPart, Offset) -> Unit> { { _, _ -> } }

@HiltViewModel
class AppPartsViewModel @Inject constructor(
    repo: NutritionRepository,
    private val settings: SettingsStore,
    private val sessions: SessionDao,
) : ViewModel() {
    private val _start = MutableStateFlow<AppPart?>(null)
    /** Teil beim Öffnen laut Einstellung. Ein laufendes Training geht vor. Null, bis das feststeht. */
    val start: StateFlow<AppPart?> = _start.asStateFlow()

    init {
        val nutrition = when (settings.current.startArea) {
            StartArea.WORKOUT -> false
            StartArea.NUTRITION -> true
            StartArea.LAST -> settings.lastWasNutrition
        }
        if (!nutrition) {
            _start.value = AppPart.WORKOUT
        } else {
            viewModelScope.launch { _start.value = if (sessions.getRunning() == null) AppPart.NUTRITION else AppPart.WORKOUT }
        }
    }

    fun opened(part: AppPart) {
        settings.lastWasNutrition = part == AppPart.NUTRITION
    }

    /** Ist die Ernährung eingerichtet? Null, bis die Datenbank geantwortet hat. */
    val nutritionReady: StateFlow<Boolean?> = repo.observeTarget()
        .map<_, Boolean?> { it != null && repo.energyProfile() != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}

/**
 * Hält Workout und Ernährung und blendet mit einem Kreis aus der Ecke des Buttons zwischen beiden um.
 * Nur der sichtbare Teil ist in der Komposition, sonst würden verdeckte Screens auf "Zurück" und TalkBack reagieren.
 */
@Composable
fun AppParts(viewModel: AppPartsViewModel = hiltViewModel()) {
    val start by viewModel.start.collectAsState()
    start?.let { AppParts(it, viewModel) }
}

@Composable
private fun AppParts(start: AppPart, viewModel: AppPartsViewModel) {
    var part by rememberSaveable { mutableStateOf(start) }
    var origin by remember { mutableStateOf<Offset?>(null) }
    val reveal = remember { Animatable(if (part == AppPart.NUTRITION) 1f else 0f) }
    val showWorkout by remember { derivedStateOf { reveal.value < 1f } }
    val showNutrition by remember { derivedStateOf { reveal.value > 0f } }
    val states = rememberSaveableStateHolder()

    LaunchedEffect(part) {
        viewModel.opened(part)
        val open = part == AppPart.NUTRITION
        reveal.animateTo(if (open) 1f else 0f, tween(if (open) 520 else 420, easing = REVEAL_EASING))
    }
    // Benachrichtigung eines laufenden Trainings oder ein neuer Plan führen immer ins Workout.
    val openWorkout by AppState.openWorkoutRequest.collectAsState()
    val openProgram by AppState.openProgramRequest.collectAsState()
    LaunchedEffect(openWorkout, openProgram) {
        if (openWorkout || openProgram != null) part = AppPart.WORKOUT
    }

    CompositionLocalProvider(LocalPartSwitch provides { to, from -> origin = from; part = to }) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            if (showWorkout) {
                Box(Modifier.fillMaxSize().graphicsLayer { (1f - 0.06f * reveal.value).let { scaleX = it; scaleY = it } }) {
                    states.SaveableStateProvider(AppPart.WORKOUT) { AppNav() }
                }
            }
            if (showNutrition) {
                val corner = origin
                val tint = MaterialTheme.appColors.green
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        clip = reveal.value < 1f
                        shape = RevealShape(reveal.value, corner ?: Offset(size.width - 40.dp.toPx(), 64.dp.toPx()))
                    }.background(MaterialTheme.colorScheme.background).drawWithContent {
                        drawContent()
                        // Nur während der Überblende: grüner Schleier, der sich beim Öffnen auflöst.
                        if (reveal.value < 1f) drawRect(tint, alpha = REVEAL_TINT * (1f - reveal.value))
                    },
                ) {
                    BackHandler { part = AppPart.WORKOUT }
                    val ready by viewModel.nutritionReady.collectAsState()
                    states.SaveableStateProvider(AppPart.NUTRITION) {
                        Crossfade(ready, label = "nutrition-ready") { r ->
                            when (r) {
                                null -> Unit
                                true -> NutritionNav()
                                false -> NutritionSetupScreen(onCancel = { part = AppPart.WORKOUT })
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Deckkraft der Tönung am Anfang der Überblende. */
private const val REVEAL_TINT = 0.85f
private val REVEAL_EASING = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)

/** Kreis um [center], der bei [progress] = 1 die ganze Fläche bedeckt. */
internal class RevealShape(private val progress: Float, private val center: Offset) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(Path().apply { addOval(Rect(center, radius(size))) })

    fun radius(size: Size): Float =
        progress * hypot(max(center.x, size.width - center.x), max(center.y, size.height - center.y))
}

/** Runder Button in der Ecke, zeigt immer das Ziel des Wechsels. */
@Composable
fun PartSwitchButton(target: AppPart, modifier: Modifier = Modifier) {
    val switch = LocalPartSwitch.current
    var center by remember { mutableStateOf(Offset.Zero) }
    FilledTonalIconButton(
        onClick = { switch(target, center) },
        modifier = modifier.size(48.dp).onGloballyPositioned { center = it.boundsInRoot().center },
    ) { Icon(target.icon, contentDescription = target.switchLabel) }
}
