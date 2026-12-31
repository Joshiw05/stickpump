package de.gymtracker.ui.body

import de.gymtracker.ui.common.RollingNumber
import de.gymtracker.ui.common.dockPadding
import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.ui.common.OutlinedButton
import androidx.compose.foundation.layout.size
import de.gymtracker.core.i18n.tr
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
import de.gymtracker.ui.common.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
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

@Composable
private fun NoticeText(notice: BodyCompositionViewModel.Notice?, service: String, openSettings: () -> Boolean) {
    val text = when (notice) {
        null -> return
        BodyCompositionViewModel.Notice.BLOCKED -> tr(
            "Android zeigt die Anfrage nicht mehr. Erlaube Stickpump in den Einstellungen von $service unter App-Berechtigungen.",
            "Android no longer shows the request. Allow Stickpump in the $service settings under app permissions.",
        )
    }
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp))
    if (notice == BodyCompositionViewModel.Notice.BLOCKED) {
        TextButton(onClick = { openSettings() }) { Text(tr("Freigaben öffnen", "Open permissions")) }
    }
}

/** Tab "Zusammensetzung" der Körper-Seite. */
@Composable
internal fun BodyCompositionTab(viewModel: BodyCompositionViewModel = appViewModel()) {
    val state by viewModel.state.collectAsState()
    val notice by viewModel.notice.collectAsState()
    val colors = MaterialTheme.appColors
    val platform = LocalAppGraph.current.platform
    val request = de.gymtracker.ui.settings.rememberHealthRequest { viewModel.onPermissionsResult() }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { viewModel.recheckPermissions() }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = dockPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.latest?.let { latest -> item { Values(latest, state) } }
            if (state.canConnect) item {
                Column {
                    OutlinedButton(onClick = { request(viewModel.permissions) }, modifier = Modifier.fillMaxWidth()) { Text(tr("Weitere Werte erlauben", "Allow more values")) }
                    NoticeText(notice, platform.healthService, platform::openHealthPermissions)
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BodyRange.entries.toList()) { r ->
                        StickFilterChip(selected = state.range == r, onClick = { viewModel.selectRange(r) }, label = { Text(r.label) })
                    }
                }
            }
            item {
                TrendCard(
                    title = tr("Fettanteil", "Body fat percentage"),
                    current = state.latest?.bodyFatPercent?.let { pct(it) },
                    change = signed(state.change.bodyFatPoints)?.let { tr("$it seit der Messung davor", "$it since the measurement before") },
                    points = state.fatPoints,
                    average = emptyList(),
                    lineColor = colors.violet,
                    avgColor = colors.violet,
                    valueText = { NumberInput.formatDecimals(it, 1) },
                    legend = null,
                    unitSuffix = " %",
                )
            }
            item {
                Text(
                    tr("* geschätzt: Magermasse minus Knochenmasse. Anteile beziehen sich auf das Körpergewicht der Messung. ", "* estimated: lean mass minus bone mass. Shares refer to the body weight at the measurement. ") +
                        tr("Viszeralfett fehlt, weil Health Connect dafür kein Feld hat. Eine Einstufung zeigt die App nur beim BMI (WHO-Grenzen für Erwachsene).", "Visceral fat is missing because Health Connect has no field for it. The app only shows a rating for BMI (WHO limits for adults)."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
}

@Composable
private fun Values(s: BodyCompositionSnapshot, state: BodyCompositionState) {
    val unit = LocalWeightUnit.current
    val colors = MaterialTheme.appColors
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outline
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppCard(Modifier.fillMaxWidth()) {
            Text(tr("Letzte Messung · ${fmtDay(s.timestampMs)}", "Last measurement · ${fmtDay(s.timestampMs)}"), style = MaterialTheme.typography.bodySmall, color = muted)
            s.weightKg?.let { Text(unit.display(it) + " " + unit.symbol, style = MaterialTheme.typography.headlineMedium) }
            val parts = listOfNotNull(
                s.bodyFatPercent?.let { Triple(tr("Fettmasse", "Fat mass"), it, colors.green) },
                s.muscleMassPercent?.let { Triple(tr("Muskelmasse*", "Muscle mass*"), it, colors.coral) },
                s.boneMassPercent?.let { Triple(tr("Knochenmasse", "Bone mass"), it, colors.violet) },
            )
            val rest = (100.0 - parts.sumOf { it.second }).coerceAtLeast(0.0)
            val all = if (parts.isEmpty()) parts else parts + Triple(tr("Übriges", "Other"), rest, outline)
            if (all.isNotEmpty()) ShareBar(all.map { it.second }, all.map { it.third })
            all.forEach { (label, percent, color) ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(10.dp).background(color, RoundedCornerShape(3.dp)))
                    Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    s.weightKg?.let { Text(unit.display(it * percent / 100) + " " + unit.symbol, style = MaterialTheme.typography.titleSmall) }
                    Text(pct(percent), style = MaterialTheme.typography.bodyMedium, color = muted)
                }
            }
        }
        val bmiText = state.bmiClass?.let {
            when (it) {
                BodyComposition.BmiClass.UNDER -> tr("Niedrig", "Low")
                BodyComposition.BmiClass.NORMAL -> tr("Normal", "Normal")
                BodyComposition.BmiClass.OVER -> tr("Hoch", "High")
            }
        }
        val tiles = listOfNotNull(
            s.bodyWaterPercent?.let { listOf(tr("Körperwasser", "Body water"), pct(it), null) },
            s.bmrKcal?.let { listOf(tr("Grundumsatz", "Basal metabolic rate"), "${it.roundToInt()} kcal", null) },
            state.bmi?.let { listOf("BMI", NumberInput.formatDecimals(it, 1), bmiText) },
            s.leanMassPercent?.let { listOf(tr("Magermasse", "Lean mass"), pct(it), null) },
        )
        tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, value, note) ->
                    AppCard(Modifier.weight(1f)) {
                        Text(label!!, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1)
                        Text(value!!, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                        Text(note ?: "", style = MaterialTheme.typography.labelSmall, color = muted)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ShareBar(shares: List<Double>, colors: List<Color>) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        shares.forEachIndexed { i, s ->
            Box(Modifier.weight(s.coerceAtLeast(1.0).toFloat()).height(12.dp).background(colors[i], RoundedCornerShape(6.dp)))
        }
    }
}
