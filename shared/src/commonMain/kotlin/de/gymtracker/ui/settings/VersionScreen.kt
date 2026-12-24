package de.gymtracker.ui.settings

import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.LocalAppGraph
import de.gymtracker.core.release.Changelog
import de.gymtracker.core.release.ReleaseChannel
import de.gymtracker.core.support.DeveloperUnlock
import de.gymtracker.ui.common.appViewModel
import kotlinx.coroutines.launch

/** Versionsübersicht: aktuelle Version mit Stand (Alpha oder Beta) und kurze Patchnotes aller Versionen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VersionScreen(onBack: () -> Unit, support: SupportViewModel = appViewModel()) {
    val platform = LocalAppGraph.current.platform
    val current = platform.appVersion
    val unlocked by support.developerOptions.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var taps by remember { mutableIntStateOf(0) }
    // Siebenmal auf die Versionsnummer tippen schaltet die Entwickleroptionen frei. Die Snackbar wird von TalkBack und VoiceOver vorgelesen.
    val onVersionTap: () -> Unit = {
        if (unlocked) {
            scope.launch { snackbar.showSnackbar(tr("Entwickleroptionen sind schon freigeschaltet", "Developer options are already unlocked")) }
        } else {
            taps++
            when (val step = DeveloperUnlock.step(taps)) {
                DeveloperUnlock.Step.Silent -> Unit
                is DeveloperUnlock.Step.Countdown -> scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(tr("Noch ${step.remaining} Schritte bis zu den Entwickleroptionen", "${step.remaining} steps left to developer options"))
                }
                DeveloperUnlock.Step.Unlocked -> {
                    support.setDeveloperOptions(true)
                    scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        snackbar.showSnackbar(tr("Entwickleroptionen sind jetzt freigeschaltet", "Developer options are now unlocked"))
                    }
                }
            }
        }
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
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
            Text(
                "Stickpump $current",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier
                    .clickable(onClick = onVersionTap)
                    .semantics {
                        // Für TalkBack und VoiceOver: statt siebenmal doppeltippen genügt eine Aktion.
                        if (!unlocked) {
                            customActions = listOf(
                                CustomAccessibilityAction(tr("Entwickleroptionen freischalten", "Unlock developer options")) {
                                    support.setDeveloperOptions(true)
                                    scope.launch { snackbar.showSnackbar(tr("Entwickleroptionen sind jetzt freigeschaltet", "Developer options are now unlocked")) }
                                    true
                                },
                            )
                        }
                    },
            )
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
