package de.gymtracker.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ChipColors
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/*
 * Material 3 1.4 zeichnet Rahmen und Schrift dieser Bausteine blasser als 1.3 und färbt die aktive Beschriftung
 * der unteren Leiste ein. Die Varianten hier halten das bisherige Aussehen auf beiden Plattformen fest.
 */

@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    androidx.compose.material3.OutlinedButton(
        onClick, modifier.pressScale(source), enabled,
        interactionSource = source,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.primary, disabledContentColor = scheme.onSurface.copy(alpha = 0.38f)),
        border = BorderStroke(1.dp, if (enabled) scheme.outline else scheme.onSurface.copy(alpha = 0.12f)),
        contentPadding = contentPadding,
        content = content,
    )
}

@Composable
fun AssistChip(
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    colors: ChipColors = AssistChipDefaults.assistChipColors(),
    border: BorderStroke? = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = MaterialTheme.colorScheme.outline),
) {
    val source = remember { MutableInteractionSource() }
    androidx.compose.material3.AssistChip(onClick, label, modifier.pressScale(source), leadingIcon = leadingIcon, trailingIcon = trailingIcon, colors = colors, border = border, interactionSource = source)
}

@Composable
fun SuggestionChip(onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    androidx.compose.material3.SuggestionChip(
        onClick, label, modifier.pressScale(source),
        border = SuggestionChipDefaults.suggestionChipBorder(enabled = true, borderColor = MaterialTheme.colorScheme.outline),
        interactionSource = source,
    )
}

@Composable
fun FilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    colors: SelectableChipColors = FilterChipDefaults.filterChipColors(),
) {
    val source = remember { MutableInteractionSource() }
    androidx.compose.material3.FilterChip(
        selected, onClick, label, modifier.pressScale(source), enabled,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        colors = colors,
        border = FilterChipDefaults.filterChipBorder(enabled, selected, borderColor = MaterialTheme.colorScheme.outline),
        interactionSource = source,
    )
}
