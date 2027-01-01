package de.gymtracker.ui.common

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.animation.SharedTransitionScope.OverlayClip
import androidx.compose.animation.SharedTransitionScope.SharedContentState
import androidx.compose.animation.BoundsTransform
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance

/**
 * Zentrale Bewegungswerte der App: Standard ist [EaseOut], Oberflächen-Animationen bleiben unter 300 ms, und Ausblenden
 * läuft etwa 30 % schneller als Einblenden. Dock, Schalter, Chips, Kachel-Zoom und Ziehen behalten ihre Federn.
 */
object StickMotion {
    /**
     * Browser und iOS melden "weniger Bewegung" nicht über Compose, dort setzt die Plattform diesen Wert.
     * Auf Android verkürzt Compose die Animationen selbst.
     */
    var reduced by mutableStateOf(false)

    /** Standard: schneller Anfang, weiches Ankommen. */
    val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

    const val PRESS_MS = 120
    const val RELEASE_MS = 160
    const val PRESSED_SCALE = 0.97f

    /** Auf Android stehen dieselben Werte in `res/anim/dialog_in.xml` und `dialog_out.xml`. Im Browser animiert Compose Dialoge selbst. */
    const val DIALOG_IN_MS = 200
    const val DIALOG_OUT_MS = 140

    const val MENU_IN_MS = 180
    const val MENU_OUT_MS = 125

    /** Aufklappbare Bereiche ([Reveal]). */
    const val REVEAL_IN_MS = 220
    const val REVEAL_OUT_MS = 150

    /** Bildschirmwechsel. */
    const val SCREEN_IN_MS = 210
    const val SCREEN_OUT_MS = 110

    /** Welle zwischen Training und Ernährung. */
    const val PART_MS = 280

    /** Rollende Zahlen ([RollingNumber]): Dauer je Ziffer, und um so viel beginnt jede Ziffer später als ihre rechte Nachbarin. */
    const val ROLL_MS = 380
    const val ROLL_STAGGER_MS = 30

    /** Einträge einer Liste: Nachrücken und Ein- oder Ausblenden. */
    const val ITEM_MOVE_MS = 200
    const val ITEM_FADE_MS = 120

    /** Inhalt erscheint, sobald er geladen ist. */
    const val READY_MS = 150

    /** Dauer mit dem Standard-Verlauf, ohne Bewegung bei [reduced]. */
    fun <T> ease(ms: Int, delayMs: Int = 0): FiniteAnimationSpec<T> = if (reduced) snap() else tween(ms, delayMs, EaseOut)

    /** Standard-Feder: leichtes Nachschwingen. */
    fun <T> spring(): FiniteAnimationSpec<T> = if (reduced) snap() else spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)

    /** Toggle-Feder: schneller, mit deutlichem, kurzem Bounce. */
    fun <T> toggleSpring(): FiniteAnimationSpec<T> = if (reduced) snap() else spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium)

    /** Farbwechsel beim Umschalten: so kurz, dass es sofort wirkt. */
    const val TOGGLE_COLOR_MS = 120
}

/**
 * Switch mit Bounce: der Knopf überschwingt kurz und dehnt sich beim Drücken, der Farbwechsel dauert nur ~120 ms.
 * Gleiche Aufrufform wie `androidx.compose.material3.Switch`.
 */
@Composable
fun StickSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val trackW = 52.dp
    val trackH = 32.dp
    val pad = 4.dp
    val thumbIdle = 24.dp
    val thumbSize by animateDpAsState(if (pressed && enabled) 28.dp else thumbIdle, StickMotion.toggleSpring(), label = "thumb-size")
    // Mittelpunkt des Knopfes wandert; die Breite des gedrückten Knopfes wächst symmetrisch um diesen Punkt.
    val travel = trackW - pad * 2 - thumbIdle
    val center by animateDpAsState(if (checked) pad + travel + thumbIdle / 2 else pad + thumbIdle / 2, StickMotion.toggleSpring(), label = "thumb-pos")
    val trackColor by androidx.compose.animation.animateColorAsState(
        if (checked) scheme.primary else scheme.surfaceContainerHighest, StickMotion.ease(StickMotion.TOGGLE_COLOR_MS), label = "track",
    )
    val thumbColor by androidx.compose.animation.animateColorAsState(
        if (checked) scheme.onPrimary else scheme.outline, StickMotion.ease(StickMotion.TOGGLE_COLOR_MS), label = "thumb",
    )
    val borderColor by androidx.compose.animation.animateColorAsState(
        if (checked) scheme.primary else scheme.outline, StickMotion.ease(StickMotion.TOGGLE_COLOR_MS), label = "border",
    )
    Box(
        modifier
            .size(trackW, trackH)
            .alpha(if (enabled) 1f else 0.38f)
            .background(trackColor, CircleShape)
            .border(BorderStroke(2.dp, borderColor), CircleShape)
            .then(
                if (onCheckedChange != null) {
                    Modifier.toggleable(
                        value = checked, enabled = enabled, role = Role.Switch,
                        interactionSource = source, indication = null, onValueChange = onCheckedChange,
                    )
                } else Modifier,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = center - thumbSize / 2)
                .size(thumbSize)
                .background(thumbColor, CircleShape),
        )
    }
}

/** Kurzer Bounce (0,95 auf 1, ohne Sprung) bei jedem Wechsel von [selected]. Nicht beim ersten Zeichnen. */
@Composable
fun Modifier.selectBounce(selected: Boolean): Modifier {
    val scale = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(selected) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (StickMotion.reduced) return@LaunchedEffect
        scale.animateTo(0.95f, tween(30, easing = LinearEasing))
        scale.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 2200f))
    }
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

/** Eintrag einer Liste: rückt nach, wenn andere kommen oder gehen, und blendet selbst kurz ein und aus. */
fun LazyItemScope.moveItem(): Modifier = Modifier.animateItem(
    fadeInSpec = StickMotion.ease(StickMotion.ITEM_FADE_MS),
    placementSpec = StickMotion.ease(StickMotion.ITEM_MOVE_MS),
    fadeOutSpec = StickMotion.ease(StickMotion.ITEM_FADE_MS),
)

/** Druck-Feedback: Skalierung auf [StickMotion.PRESSED_SCALE]. Auch ein kurzer Tipp erreicht sie, bevor es zurückgeht. */
@Composable
fun Modifier.pressScale(source: InteractionSource): Modifier {
    val scale = remember(source) { Animatable(1f) }
    LaunchedEffect(source) {
        source.interactions.filterIsInstance<PressInteraction>().collectLatest { press ->
            val down = press is PressInteraction.Press || press is PressInteraction.Release && scale.value > StickMotion.PRESSED_SCALE
            if (down) scale.animateTo(StickMotion.PRESSED_SCALE, StickMotion.ease(StickMotion.PRESS_MS))
            if (press !is PressInteraction.Press) scale.animateTo(1f, StickMotion.ease(StickMotion.RELEASE_MS))
        }
    }
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

// ---------------------------------------------------------------------------------------------------------------
// Kachel-Zoom (Container Transform): Kachel wächst als Container zum Detail-Screen, zurück schrumpft sie.
// ---------------------------------------------------------------------------------------------------------------

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalZoomVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Radius der Kachel in dp (entspricht MaterialTheme.shapes.large der Karten). */
private val ZOOM_CORNER: Dp = 24.dp

/**
 * Markiert Kachel und Detail-Screen als dasselbe Element ([key] muss auf beiden Seiten gleich sein).
 * Der Inhalt wird einmal in voller Größe gemessen und dann gleichmäßig skaliert. Neu messen in jedem Bild (RemeasureToBounds)
 * war bei vollen Bildschirmen zu teuer. Ohne die Scopes (z. B. in Vorschauen) bleibt die Kachel unverändert.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.zoomContainer(key: String): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val visibility = LocalZoomVisibilityScope.current ?: return this
    val screenWidthPx = LocalWindowInfo.current.containerSize.width.toFloat()
    val clip = remember(screenWidthPx) { ZoomClip(screenWidthPx) }
    return with(shared) {
        this@zoomContainer.sharedBounds(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = visibility,
            enter = fadeIn(StickMotion.ease(130, delayMs = 30)),
            exit = fadeOut(StickMotion.ease(80)),
            boundsTransform = ZoomBounds,
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillWidth, Alignment.TopCenter),
            clipInOverlayDuringTransition = clip,
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
private val ZoomBounds = BoundsTransform { _, _ ->
    // Fast kritisch gedämpft: weiches Ankommen ohne Überschwingen über den Bildschirmrand hinaus.
    if (StickMotion.reduced) snap() else spring<Rect>(dampingRatio = 0.9f, stiffness = 620f, visibilityThreshold = Rect.VisibilityThreshold)
}

/** Rundung schrumpft mit wachsender Breite von der Kachelrundung (24 dp) auf 0 im Vollbild. */
@OptIn(ExperimentalSharedTransitionApi::class)
private class ZoomClip(private val fullWidthPx: Float) : OverlayClip {
    override fun getClipPath(
        sharedContentState: SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path? {
        // Kacheln sind rund halb so breit wie der Bildschirm; darüber hinaus schrumpft die Rundung linear auf 0.
        val t = ((bounds.width / fullWidthPx - 0.5f) / 0.5f).coerceIn(0f, 1f)
        val r = with(density) { ZOOM_CORNER.toPx() } * (1f - t)
        return Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(bounds, androidx.compose.ui.geometry.CornerRadius(r, r)))
        }
    }
}

/** FilterChip mit Bounce beim Wählen und Abwählen. Dieselben Parameter wie das Material-Original, soweit die App sie nutzt. */
@Composable
fun StickFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    colors: androidx.compose.material3.SelectableChipColors = androidx.compose.material3.FilterChipDefaults.filterChipColors(),
) {
    val source = remember { MutableInteractionSource() }
    androidx.compose.material3.FilterChip(
        selected = selected, onClick = onClick, label = label,
        modifier = modifier.selectBounce(selected).pressScale(source), enabled = enabled, interactionSource = source,
        leadingIcon = leadingIcon, trailingIcon = trailingIcon, colors = colors,
    )
}
