package de.gymtracker.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.gymtracker.core.machines.MotionSpec

/**
 * Vorschau einer Übung: eigene 2D-Ausführungsanimation, wenn [motion] vorhanden ist (Geräte),
 * sonst der Start-/Endbild-Wechsel aus den Bildern. [animate] = false zeigt ein Standbild.
 */
@Composable
fun ExerciseDemo(
    imagePaths: List<String>,
    motion: MotionSpec?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    animate: Boolean = true,
) {
    when {
        motion != null -> MotionAnimation(motion, modifier, animate, contentDescription)
        animate -> ExerciseAnimation(imagePaths, modifier, contentDescription)
        else -> ExerciseImage(imagePaths.firstOrNull(), modifier, contentDescription)
    }
}
