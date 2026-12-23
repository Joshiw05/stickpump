package de.gymtracker.ui.body

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.LocalAppGraph
import de.gymtracker.core.health.BodyComposition
import de.gymtracker.core.health.BodyCompositionSnapshot
import de.gymtracker.core.health.BodyRange
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.StickFilterChip
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.ui.common.zoomContainer
import de.gymtracker.ui.theme.appColors
import de.gymtracker.core.time.LocalizedDate
import kotlin.math.abs
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt

/** Schlüssel für den Kachel-Zoom: gleicher Wert auf der Karte und auf dem Ziel-Screen (siehe AppNav). */
const val ZOOM_COMPOSITION = "zoom-composition"

private fun fmtDay(ms: Long) =
    Instant.fromEpochMilliseconds(ms).toLocalDateTime(TimeZone.currentSystemDefault()).date.format(LocalizedDate.full)

private fun pct(v: Double?) = v?.let { NumberInput.formatDecimals(it, 1) + " %" } ?: "–"

private fun signed(points: Double?): String? = points?.let {
    val sign = when {
        it > 0.05 -> "+"
        it < -0.05 -> "−"
        else -> "±"
    }
    sign + NumberInput.formatDecimals(abs(it), 1) + " %"
}

/** Karte fürs Dashboard unter "Überblick". Ohne Werte und ohne Gesundheitsdienst erscheint sie nicht. */
@Composable
fun BodyCompositionCard(onOpen: () -> Unit, viewModel: BodyCompositionViewModel = appViewModel()) {
    val state by viewModel.state.collectAsState()
    val platform = LocalAppGraph.current.platform
    val latest = state.latest
    val request = platform.rememberHealthPermissions { viewModel.onPermissionsResult() }
    if (latest == null) {
        if (!state.canConnect) return
        AppCard(Modifier.fillMaxWidth()) {
            Text("Körperzusammensetzung?", style = MaterialTheme.typography.titleMedium)
            Text(
                "Fettanteil, Muskel- und Knochenmasse von deiner Waage, über ${platform.healthService}. Die Werte bleiben auf dem Gerät.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = { request(viewModel.permissions) }, modifier = Modifier.fillMaxWidth()) { Text("Erlauben") }
        }
        return
    }
    val colors = MaterialTheme.appColors
    val fat = latest.bodyFatPercent
    val muscle = latest.muscleMassPercent
    AppCard(
        modifier = Modifier.fillMaxWidth().zoomContainer(ZOOM_COMPOSITION).semantics(mergeDescendants = true) {
            contentDescription = "Körperzusammensetzung: Fettanteil ${pct(fat)}, Muskelmasse ${pct(muscle)}"
        },
        onClick = onOpen,
        animateSize = false,
    ) {
        Text("Körperzusammensetzung", style = MaterialTheme.typography.titleMedium)
        Text(
            "Letzte Messung · ${fmtDay(latest.timestampMs)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Value("Fettanteil", pct(fat), signed(state.change.bodyFatPoints), Modifier.weight(1f))
            Value("Muskelmasse*", pct(muscle), signed(state.change.muscleMassPoints), Modifier.weight(1f))
        }
        val parts = listOf(latest.muscleMassPercent, fat, latest.boneMassPercent)
        if (parts.all { it != null }) {
            Spacer(Modifier.height(12.dp))
            ShareBar(parts.map { it!! }, listOf(colors.green, colors.violet, MaterialTheme.colorScheme.outline))
            Text(
                "Muskeln · Fett · Knochen",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (state.canConnect) {
            TextButton(onClick = { request(viewModel.permissions) }) { Text("Weitere Werte erlauben") }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("*geschätzt", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Value(label: String, value: String, change: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge)
        change?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.appColors.green) }
    }
}

/** Balken aus Anteilen (Prozent); der Rest bleibt leer. */
@Composable
private fun ShareBar(shares: List<Double>, colors: List<Color>) {
    Row(Modifier.fillMaxWidth().height(12.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        shares.forEachIndexed { i, s ->
            Box(
                Modifier.weight(s.coerceAtLeast(1.0).toFloat()).height(12.dp)
                    .background(colors[i], RoundedCornerShape(6.dp)),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyCompositionScreen(onBack: () -> Unit, viewModel: BodyCompositionViewModel = appViewModel()) {
    val state by viewModel.state.collectAsState()
    val colors = MaterialTheme.appColors
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Körperzusammensetzung") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BodyRange.entries.toList()) { r ->
                        StickFilterChip(selected = state.range == r, onClick = { viewModel.selectRange(r) }, label = { Text(r.label) })
                    }
                }
            }
            item {
                TrendCard(
                    title = "Fettanteil",
                    current = state.latest?.bodyFatPercent?.let { pct(it) },
                    change = signed(state.change.bodyFatPoints)?.let { "$it seit der Messung davor" },
                    points = state.fatPoints,
                    average = emptyList(),
                    lineColor = colors.violet,
                    avgColor = colors.violet,
                    valueText = { NumberInput.formatDecimals(it, 1) },
                    legend = null,
                    unitSuffix = " %",
                )
            }
            state.latest?.let { latest -> item { Values(latest, state) } }
            item {
                Text(
                    "* geschätzt: Magermasse minus Knochenmasse. Anteile beziehen sich auf das Körpergewicht der Messung. " +
                        "Viszeralfett fehlt, weil Health Connect dafür kein Feld hat. Eine Einstufung zeigt die App nur beim BMI (WHO-Grenzen für Erwachsene).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Values(s: BodyCompositionSnapshot, state: BodyCompositionState) {
    AppCard(Modifier.fillMaxWidth()) {
        Text("Letzte Messung · ${fmtDay(s.timestampMs)}", style = MaterialTheme.typography.titleMedium)
        val rows = buildList {
            state.bmi?.let { add(Triple("Body-Mass-Index", NumberInput.formatDecimals(it, 1), state.bmiClass)) }
            s.bmrKcal?.let { add(Triple("Grundumsatz", "${it.roundToInt()} kcal", null)) }
            s.leanMassPercent?.let { add(Triple("Magermasse", pct(it), null)) }
            s.muscleMassPercent?.let { add(Triple("Muskelmasse*", pct(it), null)) }
            s.boneMassPercent?.let { add(Triple("Knochenmasse", pct(it), null)) }
            s.bodyWaterPercent?.let { add(Triple("Körperwasser", pct(it), null)) }
        }
        rows.forEachIndexed { i, (label, value, bmiClass) ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.bodyLarge)
                    bmiClass?.let {
                        val (text, color) = when (it) {
                            BodyComposition.BmiClass.UNDER -> "Niedrig" to MaterialTheme.appColors.rirBlue
                            BodyComposition.BmiClass.NORMAL -> "Normal" to MaterialTheme.appColors.rirGreen
                            BodyComposition.BmiClass.OVER -> "Hoch" to MaterialTheme.appColors.rirYellow
                        }
                        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
                    }
                }
                Text(value, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.width(4.dp))
            }
        }
        if (rows.isEmpty()) Text("Keine Werte.", style = MaterialTheme.typography.bodySmall)
    }
}
