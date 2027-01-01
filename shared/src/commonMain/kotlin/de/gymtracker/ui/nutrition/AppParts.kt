@file:OptIn(ExperimentalComposeUiApi::class)

package de.gymtracker.ui.nutrition

import de.gymtracker.core.i18n.tr
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Restaurant
import de.gymtracker.ui.common.FilledTonalIconButton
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.ui.common.StickMotion
import de.gymtracker.ui.common.steady
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.AppState
import de.gymtracker.data.db.dao.SessionDao
import de.gymtracker.data.nutrition.NutritionRepository
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.data.settings.StartArea
import de.gymtracker.ui.nav.AppNav
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/** Die beiden Teile der App. */
enum class AppPart(val switchLabel: String, val icon: ImageVector) {
    WORKOUT(tr("Zum Workout wechseln", "Switch to workout"), Icons.Filled.FitnessCenter),
    NUTRITION(tr("Zur Ernährung wechseln", "Switch to nutrition"), Icons.Filled.Restaurant),
}

/** Wechselt den App-Teil. Der Mittelpunkt des Buttons (Root-Koordinaten) ist der Ursprung der Überblende. */
private val LocalPartSwitch = staticCompositionLocalOf<(AppPart, Offset) -> Unit> { { _, _ -> } }

class AppPartsViewModel(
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
 * Hält Workout und Ernährung und blendet mit einer flachen Welle aus der Ecke des Buttons zwischen beiden um.
 * Nur der sichtbare Teil ist in der Komposition, sonst würden verdeckte Screens auf "Zurück" und TalkBack reagieren.
 */
@Composable
fun AppParts(viewModel: AppPartsViewModel = appViewModel()) {
    val start by viewModel.start.collectAsState()
    start?.let { AppParts(it, viewModel) }
    // Zuerst die Neuerungen, der Update-Dialog folgt erst danach.
    if (!de.gymtracker.ui.settings.WhatsNewPrompt()) de.gymtracker.ui.settings.StartupUpdatePrompt()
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
        if (reveal.value == (if (open) 1f else 0f)) return@LaunchedEffect
        // Erst den neuen Teil aufbauen, dann bewegen: Der Aufbau fräße sonst den Anfang der Animation.
        if (!reveal.isRunning && reveal.value in setOf(0f, 1f)) {
            reveal.snapTo(if (open) 0.001f else 0.999f)
            repeat(2) { withFrameNanos { } }
        }
        steady { reveal.animateTo(if (open) 1f else 0f, StickMotion.ease(StickMotion.PART_MS)) }
    }
    // Benachrichtigung eines laufenden Trainings ein neuer oder ein geöffneter Plan führen immer ins Workout.
    val openWorkout by AppState.openWorkoutRequest.collectAsState()
    val openProgram by AppState.openProgramRequest.collectAsState()
    val incomingPlan by AppState.incomingPlan.collectAsState()
    LaunchedEffect(openWorkout, openProgram, incomingPlan) {
        if (openWorkout || openProgram != null || incomingPlan != null) part = AppPart.WORKOUT
    }

    CompositionLocalProvider(LocalPartSwitch provides { to, from -> origin = from; part = to }) {
        val foam = MaterialTheme.colorScheme.onSurface
        fun wave(size: Size, density: Density) =
            RevealWave(reveal.value, origin ?: with(density) { Offset(size.width - 40.dp.toPx(), 64.dp.toPx()) }, density.density)
        Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).drawWithContent {
                drawContent()
                if (reveal.value > 0f && reveal.value < 1f) {
                    // Feiner Saum auf dem Wellenrand, dahinter ein breiterer, kaum sichtbarer Nachlauf.
                    val w = wave(size, this)
                    val strength = sin(PI.toFloat() * reveal.value)
                    drawPath(w.path(size), foam, alpha = 0.3f * strength, style = Stroke(1.5.dp.toPx()))
                    drawPath(w.path(size, inset = 12.dp.toPx()), foam, alpha = 0.07f * strength, style = Stroke(7.dp.toPx()))
                }
            },
        ) {
            if (showWorkout) {
                Box(Modifier.fillMaxSize().graphicsLayer { (1f - 0.02f * reveal.value).let { scaleX = it; scaleY = it } }) {
                    states.SaveableStateProvider(AppPart.WORKOUT) { AppNav() }
                }
            }
            if (showNutrition) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        clip = reveal.value < 1f
                        shape = wave(size, this)
                    }.background(MaterialTheme.colorScheme.background),
                ) {
                    BackHandler { part = AppPart.WORKOUT }
                    val ready by viewModel.nutritionReady.collectAsState()
                    states.SaveableStateProvider(AppPart.NUTRITION) {
                        Crossfade(ready, animationSpec = StickMotion.ease(StickMotion.READY_MS), label = "nutrition-ready") { r ->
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

/**
 * Fläche um [center] mit Wellenrand, die bei [progress] = 1 alles bedeckt. Die Wellen sind flach und laufen zum Ende hin aus.
 * [density] rechnet dp in Pixel um.
 */
class RevealWave(private val progress: Float, private val center: Offset, private val density: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Generic(path(size))

    /** Rand der Welle, um [inset] Pixel nach innen versetzt. */
    fun path(size: Size, inset: Float = 0f): Path = Path().apply {
        val radius = radius(size) - inset
        if (radius <= 0f) return@apply
        val height = WAVE_DP * density * sin(PI.toFloat() * (progress * 1.15f).coerceAtMost(1f))
        for (i in 0 until POINTS) {
            val angle = 2 * PI.toFloat() * i / POINTS
            val r = (radius + height * (sin(angle * 12 + progress * 7) + 0.3f * sin(angle * 7 - progress * 5))).coerceAtLeast(0f)
            val x = center.x + r * cos(angle)
            val y = center.y + r * sin(angle)
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    /** Mittlerer Radius. Der Zuschlag sorgt dafür, dass auch Wellentäler am Ende außerhalb des Bildschirms liegen. */
    fun radius(size: Size): Float =
        progress * (hypot(max(center.x, size.width - center.x), max(center.y, size.height - center.y)) + 2 * WAVE_DP * density)

    private companion object {
        const val WAVE_DP = 9f
        const val POINTS = 240
    }
}

/** Derselbe Wechsel wie über den Knopf, für die Wischgeste im Dock. [from] ist der Ursprung der Welle. */
@Composable
fun partSwipe(target: AppPart): (Offset) -> Unit {
    val switch = LocalPartSwitch.current
    return { from -> switch(target, from) }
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
