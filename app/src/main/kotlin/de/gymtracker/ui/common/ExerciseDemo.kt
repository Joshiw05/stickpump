package de.gymtracker.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.gymtracker.core.machines.MotionSpec

/**
 * Vorschau einer Übung: immer die eigene 2D-Ausführungsanimation (Strichfigur).
 * [animate] = false zeigt die Startpose als Standbild (z. B. in Listen).
 */
@Composable
fun ExerciseDemo(
    motion: MotionSpec,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    animate: Boolean = true,
) {
    MotionAnimation(motion, modifier, animate, contentDescription)
}
