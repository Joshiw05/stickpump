package de.gymtracker.ui.settings

import de.gymtracker.ui.common.StickMotion
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.release.StepState
import de.gymtracker.core.release.StepStatus
import de.gymtracker.core.release.UpdateVerification
import de.gymtracker.core.release.VerifyState
import de.gymtracker.core.release.VerifyStep
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.theme.LocalAppColors

private val VerifyStep.label: String
    get() = when (this) {
        VerifyStep.HASH -> tr("Prüfsumme (SHA-256)", "Checksum (SHA-256)")
        VerifyStep.PACKAGE -> tr("Paketname", "Package name")
        VerifyStep.SIGNATURE -> tr("Signatur", "Signature")
        VerifyStep.VERSION -> tr("Version", "Version")
    }

/**
 * Zeigt die Prüfung der heruntergeladenen APK Schritt für Schritt. Jede Zeile gibt den echten Stand wieder:
 * läuft, bestanden, übersprungen oder durchgefallen, bei Hash und Signatur mit beiden verglichenen Fingerabdrücken.
 */
@Composable
fun UpdateVerifyPanel(state: VerifyState) {
    AppCard(Modifier.fillMaxWidth()) {
        Text(
            when {
                state.failed != null -> tr("Prüfung fehlgeschlagen, nichts wird installiert", "Check failed, nothing will be installed")
                state.passed -> tr("Update ist echt und unverändert", "Update is genuine and unmodified")
                else -> tr("Prüfe das Update …", "Checking the update …")
            },
            style = MaterialTheme.typography.titleSmall,
            color = if (state.failed != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            state.steps.forEach { VerifyRow(it) }
        }
    }
}

@Composable
private fun VerifyRow(s: StepState) {
    val colors = LocalAppColors.current
    val tint by animateColorAsState(
        when (s.status) {
            StepStatus.PASSED -> colors.green
            StepStatus.FAILED -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "verify-tint",
    )
    val pop by animateFloatAsState(
        if (s.status == StepStatus.PASSED || s.status == StepStatus.FAILED) 1f else 0.4f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "verify-pop",
    )
    val statusText = when (s.status) {
        StepStatus.PENDING -> tr("wartet", "waiting")
        StepStatus.RUNNING -> tr("läuft", "running")
        StepStatus.PASSED -> tr("bestanden", "passed")
        StepStatus.FAILED -> tr("durchgefallen", "failed")
        StepStatus.SKIPPED -> tr("übersprungen", "skipped")
    }
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "${s.step.label}: $statusText. ${s.detail}" },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            when (s.status) {
                StepStatus.RUNNING -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                StepStatus.PASSED -> Icon(Icons.Filled.Check, null, tint = tint, modifier = Modifier.scale(pop))
                StepStatus.FAILED -> Icon(Icons.Filled.Close, null, tint = tint, modifier = Modifier.scale(pop))
                StepStatus.SKIPPED -> Icon(Icons.Filled.Remove, null, tint = tint)
                StepStatus.PENDING -> Box(Modifier.size(8.dp))
            }
        }
        Column(Modifier.weight(1f).animateContentSize(StickMotion.ease(StickMotion.REVEAL_IN_MS))) {
            Text(s.step.label, style = MaterialTheme.typography.bodyMedium, color = if (s.status == StepStatus.PENDING) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
            if (s.detail.isNotBlank() && s.status != StepStatus.RUNNING) {
                Text(s.detail, style = MaterialTheme.typography.bodySmall, color = tint)
            }
            if (s.status == StepStatus.PASSED || s.status == StepStatus.FAILED || s.status == StepStatus.SKIPPED) {
                s.expected?.let { Fingerprint(if (s.step == VerifyStep.HASH) tr("GitHub", "GitHub") else tr("Installiert", "Installed"), it) }
                s.actual?.let { Fingerprint(if (s.step == VerifyStep.HASH) tr("Datei", "File") else tr("Update", "Update"), it) }
            }
        }
    }
}

@Composable
private fun Fingerprint(label: String, value: String) {
    Text(
        "$label  ${if (value.length >= 40) UpdateVerification.short(value) else value}",
        style = MaterialTheme.typography.bodySmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
