package de.gymtracker.ui.common

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Höhe der schwebenden Leiste. Inhalte laufen darunter durch und brauchen am Ende so viel Luft. */
val LocalDockPadding = compositionLocalOf { 0.dp }

@Composable
fun dockPadding(side: Dp = 16.dp, top: Dp = side, bottom: Dp = side) = PaddingValues(side, top, side, bottom + LocalDockPadding.current)

/** Für Spalten, Plus-Knöpfe und Snackbars, die über der Leiste bleiben müssen. */
@Composable
fun Modifier.aboveDock() = padding(bottom = LocalDockPadding.current)
