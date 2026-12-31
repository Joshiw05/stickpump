package de.gymtracker.ui.common

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import kotlin.coroutines.EmptyCoroutineContext
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.gymtracker.core.dock.DockShape
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Wie schnell die Auswahl den Finger einholt (1/s). */
private const val FOLLOW = 28f

class DockTab(val label: String, val badge: Boolean = false, val icon: @Composable () -> Unit)

/**
 * Bildzeit ohne Aussetzer: Baut ein schwerer Bildschirm (Dashboard) sich lange auf, hält die Animation solange an,
 * statt danach schon vorbei zu sein.
 */
private class SteadyClock(private val base: MonotonicFrameClock) : MonotonicFrameClock {
    private var last = 0L
    private var skipped = 0L
    override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R = base.withFrameNanos { now ->
        if (last != 0L) skipped += (now - last - MAX_FRAME).coerceAtLeast(0)
        last = now
        onFrame(now - skipped)
    }

    private companion object { const val MAX_FRAME = 34_000_000L }
}

private object NoMotion : MotionDurationScale {
    override val scaleFactor = 0f
}

internal suspend fun steady(block: suspend CoroutineScope.() -> Unit) {
    val clock = currentCoroutineContext()[MonotonicFrameClock]
    val still = if (StickMotion.reduced) NoMotion else EmptyCoroutineContext
    if (clock == null) withContext(still, block) else withContext(SteadyClock(clock) + still, block)
}

/** Verbindet das Dock mit dem Bildschirm darüber: Wer ist angewählt, und wie weit ist der Bildschirm ein- oder ausgeblendet. */
@Stable
class DockState(private val scope: CoroutineScope) {
    /** Angewählter Tab, solange er noch nicht offen ist: unter dem Finger oder gerade angetippt. */
    internal var target by mutableStateOf<Int?>(null)
    internal var finger by mutableStateOf<Float?>(null)
    /** Nur der Wechsel zwischen Ziehen und nicht: [finger] selbst ändert sich je Bild und darf nichts neu aufbauen. */
    internal val dragging by derivedStateOf { finger != null }

    /** Das Dock bewegt den Bildschirm selbst, die Übergänge der Navigation müssen dann ruhen. */
    var switching by mutableStateOf(false)
        private set
    internal val screen = Animatable(1f)
    internal var shift by mutableStateOf(0f)
        private set
    private var job: Job? = null

    private fun run(block: suspend CoroutineScope.() -> Unit) {
        job?.cancel()
        job = scope.launch { steady(block) }
    }

    /** Finger liegt auf Tab [index]: Der Bildschirm weicht der Vorschau und kommt auf dem offenen Tab zurück. */
    internal fun hover(index: Int, selected: Int) {
        if (target == index) return
        target = index
        if (index == selected) run { screen.animateTo(1f, tween(IN)) }
        else {
            shift = if (index > selected) -OUT_SHIFT else OUT_SHIFT
            run { screen.animateTo(0f, tween(OUT)) }
        }
    }

    internal fun cancel() {
        finger = null
        target = null
        switching = false
        run { screen.animateTo(1f, tween(IN)) }
    }

    /** Alter Bildschirm raus, wechseln, und erst wenn der neue steht, herein mit ihm. */
    internal fun open(index: Int, selected: Int, navigate: (Int) -> Unit) {
        finger = null
        if (index == selected) return cancel()
        val side = if (index > selected) 1 else -1
        target = index
        shift = -side * OUT_SHIFT
        run {
            if (screen.value > 0f) screen.animateTo(0f, tween((OUT * screen.value.coerceAtMost(1f)).roundToInt()))
            switching = true
            navigate(index)
            repeat(2) { withFrameNanos { } }
            target = null
            shift = side * IN_SHIFT
            screen.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 1400f))
            switching = false
        }
    }

    private companion object {
        const val OUT = 60
        const val IN = 90
        const val OUT_SHIFT = 0.08f
        const val IN_SHIFT = 0.16f
    }
}

/** So weit muss man im Dock nach oben wischen, damit der App-Teil wechselt. */
private val SWIPE_SWITCH = 36.dp

@Composable
fun rememberDockState(): DockState {
    val scope = rememberCoroutineScope()
    return remember { DockState(scope) }
}

/** Der Bildschirm über dem Dock. Beim Ziehen zeigt er statt des Inhalts groß das Symbol des Tabs unter dem Finger. */
@Composable
fun DockScreen(dock: DockState, tabs: List<DockTab>, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val shown = dock.screen.value
                alpha = shown.coerceIn(0f, 1f)
                translationX = dock.shift * size.width * (1f - shown)
            },
        ) { content() }
        AnimatedContent(
            targetState = dock.target.takeIf { dock.dragging && dock.screen.targetValue == 0f },
            modifier = Modifier.align(BiasAlignment(0f, -0.2f)).fillMaxWidth().clearAndSetSemantics { },
            transitionSpec = {
                val side = if ((targetState ?: 0) >= (initialState ?: 0)) 1 else -1
                (slideInHorizontally(tween(140)) { side * it / 5 } + fadeIn(tween(110))) togetherWith
                    (slideOutHorizontally(tween(110)) { -side * it / 5 } + fadeOut(tween(70)))
            },
            contentAlignment = Alignment.Center,
            label = "dock-preview",
        ) { index ->
            Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                if (index != null) CompositionLocalProvider(
                    LocalContentColor provides MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                    // Dreifache Dichte statt scale(): so bleibt das Symbol scharf.
                    LocalDensity provides Density(LocalDensity.current.density * 3),
                ) { tabs[index].icon() }
            }
        }
    }
}

/**
 * Schwebende Insel: Abstand zum Rand, rund, heller als die Karten darunter, mit Rand und Schatten. Der Systemabstand liegt
 * außerhalb der Insel. Die Auswahl gleitet zum neuen Tab und fließt dabei um den Knopf in der Mitte ([center]). Beim Ziehen
 * folgt sie dem Finger, ein Schild nennt den Tab, und erst das Loslassen öffnet ihn.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun DockBar(dock: DockState, tabs: List<DockTab>, selected: Int, onSelect: (Int) -> Unit, onSwipeUp: ((Offset) -> Unit)? = null, center: (@Composable () -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    val current by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    var bar by remember { mutableStateOf(Offset.Zero) }
    val icons = remember { mutableStateListOf<Offset>().apply { repeat(tabs.size) { add(Offset.Unspecified) } } }
    var plus by remember { mutableStateOf<Offset?>(null) }
    fun ready() = icons.none { it == Offset.Unspecified }
    fun centers() = icons.map { it.x - bar.x }

    val pill = remember { Animatable(Float.NaN) }
    var dragSpeed by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(dock.dragging) {
        if (dock.dragging) {
            // Je Bild ein Stück zum Finger. Eine neue Animation je Fingerbewegung käme nie über ihr erstes Bild hinaus.
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val seconds = ((now - last) / 1e9f).coerceIn(0.001f, 0.034f)
                last = now
                val finger = dock.finger ?: break
                val from = pill.value.takeUnless { it.isNaN() } ?: finger
                val to = from + (finger - from) * (1 - exp(-seconds * FOLLOW))
                pill.snapTo(to)
                dragSpeed = (to - from) / seconds
            }
        } else {
            var velocity = dragSpeed
            dragSpeed = 0f
            snapshotFlow { if (ready()) centers().getOrNull(dock.target ?: current) else null }.filterNotNull().collectLatest { x ->
                if (pill.value.isNaN()) pill.snapTo(x)
                else {
                    val start = velocity
                    velocity = 0f
                    steady { pill.animateTo(x, spring(0.72f, 700f), initialVelocity = if (start != 0f) start else pill.velocity) }
                }
            }
        }
    }
    DisposableEffect(Unit) { onDispose { if (dock.finger != null) dock.cancel() } }
    val lift by animateFloatAsState(if (dock.dragging) 1f else 0f, tween(100), label = "dock-lift")

    // Nach oben wischen wechselt den App-Teil. Die Insel geht dabei gedämpft mit und federt zurück.
    val swipe by rememberUpdatedState(onSwipeUp)
    val rise = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
            .onGloballyPositioned { origin = it.boundsInRoot().topLeft }
            .pointerInput(Unit) {
                var up = 0f
                var at = Offset.Zero
                fun settle() { scope.launch { rise.animateTo(0f, spring(0.6f, 500f)) } }
                detectVerticalDragGestures(
                    onDragStart = { up = 0f; at = it },
                    onDragEnd = {
                        settle()
                        if (up > SWIPE_SWITCH.toPx()) swipe?.invoke(origin + at)
                    },
                    onDragCancel = { settle() },
                ) { change, dy ->
                    if (swipe == null) return@detectVerticalDragGestures
                    change.consume()
                    up -= dy
                    scope.launch { rise.snapTo(-(up * 0.25f).coerceIn(0f, 14.dp.toPx())) }
                }
            }
            .graphicsLayer { translationY = rise.value },
    ) {
        NavigationBar(
            modifier = Modifier
                // Ohne Beschriftung reicht weniger als die 80 dp von Material.
                .height(64.dp)
                .shadow(12.dp, CircleShape).clip(CircleShape)
                .background(scheme.surfaceVariant)
                .border(1.dp, scheme.onSurface.copy(alpha = 0.14f), CircleShape)
                .onGloballyPositioned { bar = it.boundsInRoot().topLeft }
                .pointerInput(Unit) {
                    fun move(x: Float) {
                        if (!ready() || current < 0) return
                        val at = centers()
                        dock.finger = x.coerceIn(at.first(), at.last())
                        dock.hover(DockShape.nearest(at, x), current)
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { move(it.x) },
                        onDragEnd = { dock.target?.let { dock.open(it, current, select) } },
                        onDragCancel = { dock.cancel() },
                    ) { change, _ ->
                        change.consume()
                        move(change.position.x)
                    }
                }
                .drawBehind {
                    val x = pill.value
                    if (x.isNaN() || !ready() || current < 0) return@drawBehind
                    val color = scheme.onSurface.copy(alpha = 0.14f)
                    val rowY = icons[0].y - bar.y
                    val base = Size(40.dp.toPx(), 40.dp.toPx())
                    // Der offene Tab bleibt beim Ziehen blass markiert.
                    if (lift > 0f) {
                        val home = Offset(centers()[current] - base.width / 2, rowY - base.height / 2)
                        drawRoundRect(color.copy(alpha = 0.07f * lift), home, base, CornerRadius(base.height / 2))
                    }
                    // Schnell heißt lang und flach.
                    val speed = (abs(if (dock.dragging) dragSpeed else pill.velocity) / 2500.dp.toPx()).coerceAtMost(1f)
                    val height = base.height * (1 - 0.18f * speed + 0.12f * lift)
                    val hole = plus?.let { it - bar }
                    val warp = if (hole == null) 0f else DockShape.strength(x - hole.x, centers().minOf { abs(it - hole.x) })
                    val radius = 31.dp.toPx()
                    // Am Knopf breiter als er, sonst verschwindet die Auswahl dahinter.
                    val width = base.width * (1 + 0.45f * speed * (1 - warp) + 0.08f * lift) + 40.dp.toPx() * warp
                    val y = if (hole == null) rowY else rowY + (hole.y - rowY) * warp
                    val points = DockShape.outline(x, y, width, height, hole?.x ?: 0f, hole?.y ?: 0f, radius * warp)
                    val blob = Path().apply {
                        moveTo(points[0], points[1])
                        for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
                        close()
                    }
                    if (hole == null || warp == 0f) drawPath(blob, color)
                    else clipPath(Path().apply { addOval(Rect(hole, radius)) }, ClipOp.Difference) { drawPath(blob, color) }
                },
            containerColor = Color.Transparent,
            windowInsets = WindowInsets(left = 2.dp, right = 2.dp),
        ) {
            tabs.forEachIndexed { i, tab ->
                if (center != null && i == tabs.size / 2) {
                    Box(Modifier.weight(1f).align(Alignment.CenterVertically), contentAlignment = Alignment.Center) {
                        Box(Modifier.onGloballyPositioned { plus = it.boundsInRoot().center }) { center() }
                    }
                }
                // Der eingebaute Druck- und Hover-Schimmer ist oval. Die runde Auswahl reicht, der Tastaturfokus bleibt sichtbar.
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.material3.LocalRippleConfiguration provides androidx.compose.material3.RippleConfiguration(
                        rippleAlpha = androidx.compose.material.ripple.RippleAlpha(draggedAlpha = 0f, focusedAlpha = 0.1f, hoveredAlpha = 0f, pressedAlpha = 0f),
                    ),
                ) {
                    NavigationBarItem(
                        selected = i == (dock.target ?: selected),
                        onClick = { if (i == selected) onSelect(i) else dock.open(i, selected, onSelect) },
                        icon = {
                            Box(
                                Modifier.onGloballyPositioned { icons[i] = it.boundsInRoot().center }
                                    .semantics { contentDescription = tab.label },
                            ) {
                                if (tab.badge) BadgedBox(badge = { Badge() }) { tab.icon() } else tab.icon()
                            }
                        },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = Color.Transparent),
                    )
                }
            }
        }
        if (lift > 0f) {
            var label by remember { mutableStateOf("") }
            dock.target?.let { label = tabs[it].label }
            AnimatedContent(
                label,
                modifier = Modifier.layout { measurable, _ ->
                    val p = measurable.measure(Constraints())
                    layout(0, 0) { p.place((pill.value - p.width / 2).roundToInt(), -p.height - 6.dp.roundToPx()) }
                }.graphicsLayer {
                    alpha = lift
                    scaleX = 0.7f + 0.3f * lift
                    scaleY = scaleX
                    translationY = (1 - lift) * 16.dp.toPx()
                }.clip(CircleShape).background(scheme.onSurface).clearAndSetSemantics { },
                transitionSpec = { fadeIn(tween(80)) togetherWith fadeOut(tween(60)) },
                contentAlignment = Alignment.Center,
                label = "dock-label-text",
            ) { Text(it, Modifier.padding(horizontal = 14.dp, vertical = 7.dp), color = scheme.surface, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
        }
    }
}
