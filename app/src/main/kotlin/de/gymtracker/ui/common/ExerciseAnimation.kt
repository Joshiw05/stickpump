package de.gymtracker.ui.common

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.delay

/**
 * Kurze Bewegungsanimation: wechselt endlos zwischen den Start-/Endbildern einer Übung
 * (weiche Überblendung). Bei nur einem Bild wird dieses statisch gezeigt.
 * Die Bilder sind lokale Assets, es wird nichts geladen.
 */
@Composable
fun ExerciseAnimation(
    paths: List<String>,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    frameMillis: Long = 900,
) {
    if (paths.isEmpty()) return
    var frame by remember(paths) { mutableIntStateOf(0) }
    LaunchedEffect(paths) {
        if (paths.size < 2) return@LaunchedEffect
        while (true) {
            delay(frameMillis)
            frame = (frame + 1) % paths.size
        }
    }
    Box(modifier) {
        Crossfade(
            targetState = frame,
            animationSpec = tween(durationMillis = 450, easing = LinearEasing),
            label = "exercise-animation",
        ) { i ->
            ExerciseImage(paths[i], Modifier.matchParentSize(), contentDescription, ContentScale.Fit)
        }
    }
}
