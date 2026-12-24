package de.gymtracker.ui.progress

import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.data.stats.BodyMapData
import de.gymtracker.data.stats.BodyMapSide

/**
 * Körperkarte Vorder- und Rückseite. SVG-Pfade aus react-native-body-highlighter (MIT, siehe Info-Seite).
 * `colors` ordnet Flächen (Slug) eine Farbe zu; Flächen ohne Eintrag bleiben neutral.
 */
@Composable
fun BodyMapView(
    data: BodyMapData,
    frontColors: Map<String, Color>,
    backColors: Map<String, Color>,
    description: String,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth().semantics { contentDescription = description }) {
        BodySideCanvas(data.front, frontColors, Modifier.weight(1f).padding(horizontal = 4.dp))
        BodySideCanvas(data.back, backColors, Modifier.weight(1f).padding(horizontal = 4.dp))
    }
}

@Composable
private fun BodySideCanvas(side: BodyMapSide, colors: Map<String, Color>, modifier: Modifier) {
    val neutral = MaterialTheme.colorScheme.surfaceVariant
    val outline = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    // Pfade einmal parsen; das Zeichnen läuft dann ohne Textverarbeitung.
    val parsed: List<Pair<String, List<Path>>> = remember(side) {
        side.parts.map { part -> part.slug to part.paths.map { PathParser().parsePathString(it).toPath() } }
    }
    Canvas(modifier.fillMaxWidth().aspectRatio(side.width / side.height)) {
        val scale = size.width / side.width
        withTransform({
            scale(scale, scale, pivot = Offset.Zero)
            translate(-side.minX, -side.minY)
        }) {
            parsed.forEach { (slug, paths) ->
                val fill = colors[slug] ?: neutral
                paths.forEach { p ->
                    drawPath(p, fill)
                    drawPath(p, outline, style = Stroke(width = 1.5f / scale))
                }
            }
        }
    }
}

/** Pflichthinweis der MIT-Lizenz für die Körperkarten-Pfade (Volltext: assets/bodymap_LICENSE.txt). */
@Composable
fun BodyMapCredit(modifier: Modifier = Modifier) {
    androidx.compose.material3.Text(
        tr("Körperkarte: react-native-body-highlighter © 2022 ELABBASSI Hicham (MIT-Lizenz)", "Body map: react-native-body-highlighter © 2022 ELABBASSI Hicham (MIT license)"),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}
