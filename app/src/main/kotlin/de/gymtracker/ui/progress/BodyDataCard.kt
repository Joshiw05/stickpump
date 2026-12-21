package de.gymtracker.ui.progress

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import de.gymtracker.ui.training.formatDate
import javax.inject.Inject
import kotlin.time.Instant
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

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
    fun source(e: BodyMetricEntity) =
        (if (e.source == MetricSource.HEALTH_CONNECT) "Health Connect" else "manuell") + ", " + Instant.fromEpochMilliseconds(e.timestampMs).formatDate()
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
