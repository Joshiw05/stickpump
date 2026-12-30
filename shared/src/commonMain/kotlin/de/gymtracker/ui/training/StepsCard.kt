package de.gymtracker.ui.training

import de.gymtracker.ui.common.RollingNumber
import de.gymtracker.core.i18n.AppLocale
import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.gymtracker.core.health.StepsSummary
import de.gymtracker.data.health.StepsState
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.OutlinedButton
import de.gymtracker.ui.theme.appColors
import de.gymtracker.shared.resources.*
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.DatePeriod
import de.gymtracker.ui.common.stringResource

/** Schritte aus dem Gesundheitsdienst. [Hidden][StepsState.Hidden] zeichnet nichts. */
@Composable
fun StepsCard(state: StepsState, today: LocalDate, service: String, onAllow: () -> Unit, onOpen: () -> Unit = {}, modifier: Modifier = Modifier) {
    when (state) {
        StepsState.Hidden -> Unit
        StepsState.NeedsPermission -> AppCard(modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.dash_steps), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(Res.string.dash_steps_permission, service),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            OutlinedButton(onClick = onAllow) { Text(stringResource(Res.string.dash_steps_allow)) }
        }
        is StepsState.Data -> StepsData(state.summary, today, service, onOpen, modifier)
    }
}

@Composable
private fun StepsData(s: StepsSummary, today: LocalDate, service: String, onOpen: () -> Unit, modifier: Modifier) {
    val title = stringResource(Res.string.dash_steps)
    val goalText = stringResource(Res.string.dash_steps_today, thousands(s.goal.toLong()))
    val average = stringResource(Res.string.dash_steps_average, thousands(s.average), service)
    val todayLabel = stringResource(Res.string.dash_steps_today_label)
    val labels = s.days.indices.map { i ->
        if (i == s.days.lastIndex) todayLabel else weekdayShort(today.minus(DatePeriod(days = s.days.lastIndex - i)).dayOfWeek)
    }
    val bar = MaterialTheme.appColors.violet
    val barToday = MaterialTheme.appColors.coral
    AppCard(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$title: ${thousands(s.today)}, $goalText. $average" },
        onClick = onOpen,
        animateSize = false,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RollingNumber(thousands(s.today), "steps-today", style = MaterialTheme.typography.headlineMedium)
        Text(goalText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LinearProgressIndicator(progress = { s.progress }, drawStopIndicator = {}, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).clearAndSetSemantics { })
        val max = (s.days.max().coerceAtLeast(s.goal.toLong())).toFloat()
        Canvas(Modifier.fillMaxWidth().height(72.dp).clearAndSetSemantics { }) {
            val gap = 8.dp.toPx()
            val w = (size.width - gap * (s.days.size - 1)) / s.days.size
            s.days.forEachIndexed { i, v ->
                val h = (v / max * size.height).coerceAtLeast(2.dp.toPx())
                drawRoundRect(
                    color = if (i == s.days.lastIndex) barToday else bar,
                    topLeft = Offset(i * (w + gap), size.height - h), size = Size(w, h), cornerRadius = CornerRadius(4.dp.toPx()),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            labels.forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1)
            }
        }
        Text(average, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
    }
}

internal fun weekdayShort(d: DayOfWeek) = when (d) {
    DayOfWeek.MONDAY -> tr("Mo", "Mon"); DayOfWeek.TUESDAY -> tr("Di", "Tue"); DayOfWeek.WEDNESDAY -> tr("Mi", "Wed"); DayOfWeek.THURSDAY -> tr("Do", "Thu")
    DayOfWeek.FRIDAY -> tr("Fr", "Fri"); DayOfWeek.SATURDAY -> tr("Sa", "Sat"); DayOfWeek.SUNDAY -> tr("So", "Sun")
}

/** 7234 → "7.234" auf Deutsch, "7,234" auf Englisch (ohne Locale-API in commonMain). */
internal fun thousands(n: Long): String = n.toString().reversed().chunked(3).joinToString(if (AppLocale.isEnglish) "," else ".").reversed()
