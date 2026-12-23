package de.gymtracker.ui.common

import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import de.gymtracker.core.glossary.GlossaryTerm

/** Kleiner (i)-Knopf, der die Erklärung eines Fachbegriffs in einem Dialog zeigt. */
@Composable
fun InfoButton(term: GlossaryTerm, modifier: Modifier = Modifier, compact: Boolean = false) {
    var open by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = modifier.size(if (compact) 22.dp else 32.dp)) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = tr("Was bedeutet ${term.term.title}?", "What does ${term.term.title} mean?"),
            modifier = Modifier.size(if (compact) 14.dp else 16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(term.term.title) },
            text = { Text(term.term.text) },
            confirmButton = { TextButton(onClick = { open = false }) { Text(tr("Verstanden", "Understood")) } },
        )
    }
}

/** Beschriftung mit angehängtem Info-Knopf. */
@Composable
fun LabelWithInfo(text: String, term: GlossaryTerm, style: TextStyle = MaterialTheme.typography.titleSmall, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = style)
        InfoButton(term)
    }
}
