package de.gymtracker.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import de.gymtracker.LocalAppGraph
import de.gymtracker.core.health.PermissionRequest
import kotlin.time.Clock

/**
 * Wie `rememberHealthPermissions`, aber ohne Sackgasse: Zeigt das System die Anfrage nicht mehr (zu oft abgelehnt), öffnet
 * der Knopf die Freigaben von Stickpump im Gesundheitsdienst. [onResult] kommt in jedem Fall.
 */
@Composable
fun rememberHealthRequest(onResult: (granted: Set<String>) -> Unit): (Set<String>) -> Unit {
    val platform = LocalAppGraph.current.platform
    val callback by rememberUpdatedState(onResult)
    val last = remember { LastRequest() }
    val launcher = platform.rememberHealthPermissions { granted ->
        if (PermissionRequest.wasBlocked(last.permissions, granted, Clock.System.now().toEpochMilliseconds() - last.startedMs)) platform.openHealthPermissions()
        callback(granted)
    }
    return remember(launcher) {
        { permissions ->
            last.permissions = permissions
            last.startedMs = Clock.System.now().toEpochMilliseconds()
            launcher(permissions)
        }
    }
}

private class LastRequest {
    var permissions: Set<String> = emptySet()
    var startedMs: Long = 0L
}
