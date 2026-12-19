package de.gymtracker.ui.progress

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.gymtracker.data.db.dao.BodyMetricDao
import de.gymtracker.data.db.entity.BodyMetricEntity
import de.gymtracker.data.db.entity.MetricSource
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.LocalWeightUnit
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

@HiltViewModel
class BodyDataViewModel @Inject constructor(dao: BodyMetricDao) : ViewModel() {
    val weight: StateFlow<BodyMetricEntity?> = dao.observeLatestWeight()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val bodyFat: StateFlow<BodyMetricEntity?> = dao.observeLatestBodyFat()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Körperdaten aus Health Connect (Gewicht, Körperfett) mit Quelle und Datum. Erscheint nur, wenn Werte vorliegen. */
@Composable
fun BodyDataCard(vm: BodyDataViewModel = hiltViewModel()) {
    val weight by vm.weight.collectAsState()
    val fat by vm.bodyFat.collectAsState()
    if (weight == null && fat == null) return
    val unit = LocalWeightUnit.current
    val fmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())
    fun source(e: BodyMetricEntity) =
        (if (e.source == MetricSource.HEALTH_CONNECT) "Health Connect" else "manuell") + ", " + fmt.format(Instant.ofEpochMilli(e.timestampMs))
    AppCard(Modifier.fillMaxWidth()) {
        Column {
            Text("Körperdaten", style = MaterialTheme.typography.titleMedium)
            weight?.weightKg?.let {
                Text("Gewicht: ${unit.format(it)} ${unit.symbol}", style = MaterialTheme.typography.bodyLarge)
                Text(source(weight!!), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            fat?.bodyFatPercent?.let {
                Text("Körperfett: ${String.format(java.util.Locale.GERMANY, "%.1f", it)} %", style = MaterialTheme.typography.bodyLarge)
                Text(source(fat!!), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
