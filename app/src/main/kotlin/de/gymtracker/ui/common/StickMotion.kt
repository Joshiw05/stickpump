package de.gymtracker.ui.common

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.animation.SharedTransitionScope.OverlayClip
import androidx.compose.animation.SharedTransitionScope.SharedContentState
import androidx.compose.animation.BoundsTransform

/**
 * Zentrale Bewegungswerte der App. Alle Animationen laufen über Compose und folgen damit automatisch der
 * Systemeinstellung "Animationen entfernen" (Animator-Skala 0 = ohne Bewegung).
 */
object StickMotion {
    /** Standard-Feder: leichtes Nachschwingen. */
    fun <T> spring() = spring<T>(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)

    /** Toggle-Feder: schneller, mit deutlichem, kurzem Bounce. */
    fun <T> toggleSpring() = spring<T>(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium)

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
        if (checked) scheme.primary else scheme.surfaceContainerHighest, tween(StickMotion.TOGGLE_COLOR_MS), label = "track",
    )
    val thumbColor by androidx.compose.animation.animateColorAsState(
        if (checked) scheme.onPrimary else scheme.outline, tween(StickMotion.TOGGLE_COLOR_MS), label = "thumb",
    )
    val borderColor by androidx.compose.animation.animateColorAsState(
        if (checked) scheme.primary else scheme.outline, tween(StickMotion.TOGGLE_COLOR_MS), label = "border",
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

/** Kurzer Bounce (0,88 auf 1) bei jedem Wechsel von [selected]. Nicht beim ersten Zeichnen. */
@Composable
fun Modifier.selectBounce(selected: Boolean): Modifier {
    val scale = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(selected) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        scale.snapTo(0.88f)
        scale.animateTo(1f, StickMotion.toggleSpring())
    }
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

/** Druck-Feedback: Skalierung auf [pressedScale], beim Loslassen federt es zurück. */
@Composable
fun Modifier.pressScale(source: MutableInteractionSource, pressedScale: Float = 0.97f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) pressedScale else 1f, StickMotion.toggleSpring(), label = "press")
    return graphicsLayer { scaleX = s; scaleY = s }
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
 * Skalierung: Inhalt wird auf die jeweils aktuelle Größe neu gemessen (RemeasureToBounds), Text wird also nie
 * gestreckt. Ohne die Scopes (z. B. in Vorschauen) bleibt die Kachel unverändert.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.zoomContainer(key: String): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val visibility = LocalZoomVisibilityScope.current ?: return this
    val screenWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    val clip = remember(screenWidthPx) { ZoomClip(screenWidthPx) }
    return with(shared) {
        this@zoomContainer.sharedBounds(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = visibility,
            enter = fadeIn(tween(180, delayMillis = 60)),
            exit = fadeOut(tween(110)),
            boundsTransform = ZoomBounds,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = clip,
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
private val ZoomBounds = BoundsTransform { _, _ ->
    // Fast kritisch gedämpft: weiches Ankommen ohne Überschwingen über den Bildschirmrand hinaus.
    spring<Rect>(dampingRatio = 0.9f, stiffness = 380f, visibilityThreshold = Rect.VisibilityThreshold)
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
    androidx.compose.material3.FilterChip(
        selected = selected, onClick = onClick, label = label,
        modifier = modifier.selectBounce(selected), enabled = enabled,
        leadingIcon = leadingIcon, trailingIcon = trailingIcon, colors = colors,
    )
}
