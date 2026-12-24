package de.gymtracker.ui.nutrition

import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.gymtracker.LocalAppGraph

/**
 * Vollbild-Kamera. [onCode] bekommt jeden erkannten Code, solange [active] ist und der vorige verarbeitet wurde.
 * Bilder werden nur im Speicher ausgewertet.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun BarcodeScanScreen(active: Boolean, onBack: () -> Unit, onCode: suspend (String) -> Unit) {
    BackHandler { onBack() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        LocalAppGraph.current.platform.BarcodeCamera(active, onCode) { openSettings ->
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                Text(tr("Zum Scannen braucht Stickpump die Kamera. Bilder werden nicht gespeichert.", "Stickpump needs the camera to scan. Images are not stored."), color = Color.White, textAlign = TextAlign.Center)
                Button(onClick = openSettings) { Text(tr("Einstellungen öffnen", "Open settings")) }
            }
        }
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Zurück", "Back"), tint = Color.White) }
            Text(tr("Barcode scannen", "Scan barcode"), style = MaterialTheme.typography.titleLarge, color = Color.White)
        }
    }
}

/** Abgedunkelter Rand mit freiem Feld als Zielhilfe. */
@Composable
fun ScanFrame() {
    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val side = size.minDimension * 0.7f // quadratisch, weil Codes waagerecht und senkrecht gelesen werden
        val at = Offset((size.width - side) / 2, size.height * 0.2f)
        val box = androidx.compose.ui.geometry.Size(side, side)
        val corner = CornerRadius(18.dp.toPx())
        drawRect(Color.Black.copy(alpha = 0.5f))
        drawRoundRect(Color.Transparent, at, box, corner, blendMode = BlendMode.Clear)
        drawRoundRect(Color.White, at, box, corner, style = Stroke(3.dp.toPx()))
    }
}
