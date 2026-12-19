package de.gymtracker.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Eigenes Design: dunkles Anthrazit/Navy, große abgerundete Karten, ein kräftiger "Volt"-Akzent.
 * Inspiriert von der Ruhe und Klarheit moderner Trainings-Apps, aber mit eigener Palette und Formsprache.
 */
private val Volt = Color(0xFFC6F24E)
private val VoltDeep = Color(0xFF4C6A00)
private val Sky = Color(0xFF8FA8FF)

private val DarkColors = darkColorScheme(
    primary = Volt,
    onPrimary = Color(0xFF1B2600),
    primaryContainer = Color(0xFF2E3D0A),
    onPrimaryContainer = Color(0xFFE2FF9C),
    secondary = Sky,
    onSecondary = Color(0xFF0E1A4D),
    secondaryContainer = Color(0xFF232E57),
    onSecondaryContainer = Color(0xFFDCE2FF),
    tertiary = Color(0xFFFFB86B),
    background = Color(0xFF0D1118),
    onBackground = Color(0xFFE8ECF4),
    surface = Color(0xFF0D1118),
    onSurface = Color(0xFFE8ECF4),
    surfaceVariant = Color(0xFF1B2230),
    onSurfaceVariant = Color(0xFFA7B1C4),
    surfaceContainerLowest = Color(0xFF090C11),
    surfaceContainerLow = Color(0xFF121821),
    surfaceContainer = Color(0xFF161D28),
    surfaceContainerHigh = Color(0xFF1B2330),
    surfaceContainerHighest = Color(0xFF222B3A),
    outline = Color(0xFF5E6A80),
    outlineVariant = Color(0xFF2B3546),
    error = Color(0xFFFF6B6B),
)

private val LightColors = lightColorScheme(
    primary = VoltDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9F77F),
    onPrimaryContainer = Color(0xFF141C00),
    secondary = Color(0xFF3F55B8),
    secondaryContainer = Color(0xFFDCE2FF),
    background = Color(0xFFF5F7FB),
    surface = Color(0xFFF5F7FB),
    surfaceVariant = Color(0xFFE6EAF2),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F3F9),
    surfaceContainer = Color(0xFFEBEFF6),
    surfaceContainerHigh = Color(0xFFE4E9F2),
    surfaceContainerHighest = Color(0xFFDDE3EE),
    outlineVariant = Color(0xFFCBD3E1),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val base = Typography()
private val AppTypography = Typography(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Bold),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(lineHeight = 24.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, letterSpacing = 0.1.sp),
    labelSmall = base.labelSmall.copy(fontWeight = FontWeight.Medium),
)

@Composable
fun GymTrackerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colorScheme, shapes = AppShapes, typography = AppTypography, content = content)
}
