package de.gymtracker.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun SettingsScreen(onOpenGyms: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ListItem(
            headlineContent = { Text("Gym-Profile") },
            supportingContent = { Text("Equipment, Scheiben, Hanteln, Gewichtsstapel") },
            modifier = Modifier.clickable(onClick = onOpenGyms),
        )
        HorizontalDivider()
    }
}
