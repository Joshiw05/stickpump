package de.gymtracker.ui.settings

import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.LocalAppGraph
import de.gymtracker.core.release.Changelog
import de.gymtracker.core.release.ReleaseChannel

/** Versionsübersicht: aktuelle Version mit Stand (Alpha oder Beta) und kurze Patchnotes aller Versionen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VersionScreen(onBack: () -> Unit) {
    val platform = LocalAppGraph.current.platform
    val current = platform.appVersion
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Version und Patchnotes", "Version and patch notes")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Zurück", "Back")) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Stickpump $current", style = MaterialTheme.typography.headlineSmall)
            Text(
                tr("Stand: ${Changelog.channelOf(current).label}. Kein volles Release. Alpha war alles vor der Signierung, Beta ist alles ab Version ${Changelog.FIRST_BETA}.", "Status: ${Changelog.channelOf(current).label}. Not a full release. Alpha was everything before signing, beta is everything from version ${Changelog.FIRST_BETA}."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LocalAppGraph.current.signing?.let { SigningSection(it) }
            if (LocalAppGraph.current.platform.hasUpdater) UpdateSection()
            HorizontalDivider()
            Changelog.releases.forEach { r ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row {
                        Text(
                            tr("Version ${r.version}", "Version ${r.version}") + if (r.version == current) tr(" (installiert)", " (installed)") else "",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f).semantics { heading() },
                        )
                        Text(
                            r.channel.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (r.channel == ReleaseChannel.BETA) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    r.notes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                }
                HorizontalDivider()
            }
        }
    }
}
