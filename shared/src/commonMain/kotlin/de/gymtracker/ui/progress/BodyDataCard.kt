package de.gymtracker.ui.progress

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.workout.NumberInput
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import de.gymtracker.LocalAppGraph
import de.gymtracker.ui.common.appViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.data.db.dao.BodyMetricDao
import de.gymtracker.data.db.entity.BodyMetricEntity
import de.gymtracker.data.db.entity.MetricSource
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.ui.training.formatDate
import kotlin.time.Instant
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class BodyDataViewModel(dao: BodyMetricDao) : ViewModel() {
    val weight: StateFlow<BodyMetricEntity?> = dao.observeLatestWeight()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val bodyFat: StateFlow<BodyMetricEntity?> = dao.observeLatestBodyFat()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Körperdaten (Gewicht, Körperfett) in einer Zeile mit Quelle und Datum; führt zur Körper-Seite. */
@Composable
fun BodyDataCard(onClick: () -> Unit, vm: BodyDataViewModel = appViewModel()) {
    val weight by vm.weight.collectAsState()
    val fat by vm.bodyFat.collectAsState()
    if (weight == null && fat == null) return
    val unit = LocalWeightUnit.current
    val health = LocalAppGraph.current.platform.healthService
    fun source(e: BodyMetricEntity) =
        (if (e.source == MetricSource.HEALTH_CONNECT) health else tr("manuell", "manual")) + ", " + Instant.fromEpochMilliseconds(e.timestampMs).formatDate()
    val values = listOfNotNull(
        weight?.weightKg?.let { "${unit.display(it)} ${unit.symbol}" },
        fat?.bodyFatPercent?.let { tr("${NumberInput.formatDecimals(it, 1).removeSuffix(",0")} % Fett", "${NumberInput.formatDecimals(it, 1).removeSuffix(".0")}% fat") },
    )
    AppCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(values.joinToString(" · "), style = MaterialTheme.typography.titleSmall)
                // Verschiedene Quellen oder Tage: beide nennen.
                Text(
                    listOfNotNull(weight?.let { source(it) }, fat?.let { source(it) }).distinct().joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(tr("Körper ›", "Body ›"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
