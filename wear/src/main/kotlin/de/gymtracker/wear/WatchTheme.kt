package de.gymtracker.wear

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

/** Farben der Handy-App (Koralle für Training, Grün für Erledigtes) auf schwarzem Grund, der auf OLED Strom spart. */
private val Colors = ColorScheme(
    primary = Color(0xFFFF8A65),
    primaryDim = Color(0xFFD9593A),
    primaryContainer = Color(0xFF4A2B21),
    onPrimary = Color(0xFF3A1206),
    onPrimaryContainer = Color(0xFFFFDACE),
    secondary = Color(0xFFF2F2F2),
    secondaryDim = Color(0xFFA6A6A6),
    secondaryContainer = Color(0xFF3A3A3A),
    onSecondary = Color(0xFF111111),
    onSecondaryContainer = Color(0xFFF1F1F1),
    tertiary = Color(0xFF4CC38A),
    tertiaryDim = Color(0xFF3DAA6F),
    tertiaryContainer = Color(0xFF123524),
    onTertiary = Color(0xFF00210F),
    onTertiaryContainer = Color(0xFFBDF0D4),
    surfaceContainerLow = Color(0xFF1C1C1C),
    surfaceContainer = Color(0xFF262626),
    surfaceContainerHigh = Color(0xFF333333),
    onSurface = Color(0xFFF2F2F2),
    onSurfaceVariant = Color(0xFFB4B4B4),
    background = Color.Black,
    onBackground = Color(0xFFF2F2F2),
    error = Color(0xFFFF5C73),
)

@Composable
fun WatchTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = Colors, content = content)
