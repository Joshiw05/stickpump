package de.gymtracker.ui.common

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min

/** Konzentrische Ecken: innen = außen − Abstand. Nie ganz eckig. */
fun concentric(outer: Dp, padding: Dp): Dp = (outer - padding).coerceAtLeast(4.dp)

/** Größter Radius, den ein Kasten an dieser Stelle haben darf; null außerhalb eines Behälters. */
private val LocalNestedRadius = compositionLocalOf<Dp?> { null }

@Composable
fun nestedRadius(default: Dp): Dp = LocalNestedRadius.current?.let { min(it, default) } ?: default

@Composable
fun nestedShape(default: Dp) = RoundedCornerShape(nestedRadius(default))

/**
 * Inhalt eines Behälters mit Eckenradius [outer] und Innenabstand [padding]: Alle Theme-Formen darin (und [nestedShape])
 * bekommen den konzentrischen Radius. Pillen und Kreise bleiben rund, sie sind von sich aus konzentrisch.
 */
@Composable
fun Nested(outer: Dp, padding: Dp, content: @Composable () -> Unit) {
    val radius = concentric(outer, padding)
    val shape = RoundedCornerShape(radius)
    val style = LocalTextStyle.current
    CompositionLocalProvider(LocalNestedRadius provides radius) {
        MaterialTheme(shapes = MaterialTheme.shapes.copy(extraSmall = shape, small = shape, medium = shape, large = shape)) {
            CompositionLocalProvider(LocalTextStyle provides style, content = content)
        }
    }
}
