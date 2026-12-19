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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Eigene Designsprache (angelehnt an ruhige, kartenbasierte Trainings-Apps, aber mit eigener Palette):
 * Hell: sehr helles Grau mit weißen, weich gerundeten Karten. Dunkel: Anthrazit mit etwas helleren Karten.
 * Akzent Koralle für Training, Grün für Gewicht/Gewohnheiten, Violett für Trends. Primärbuttons sind
 * schwarz (hell) bzw. weiß (dunkel).
 */
private val Coral = Color(0xFFFF8A65)
private val CoralDeep = Color(0xFFD9593A)
private val Mint = Color(0xFF3DAA6F)
private val Violet = Color(0xFF8B7BD8)

/** Zusätzliche Farben außerhalb des Material-Schemas (Diagramme, RIR, Kacheln). */
@Immutable
data class AppColors(
    val coral: Color,
    val green: Color,
    val violet: Color,
    val tileOff: Color,
    val rirRed: Color,
    val rirYellow: Color,
    val rirGreen: Color,
    val rirBlue: Color,
)

private val LightAppColors = AppColors(
    coral = Coral, green = Mint, violet = Violet, tileOff = Color(0xFFE9E9E9),
    rirRed = Color(0xFFE5173F), rirYellow = Color(0xFFF7B731), rirGreen = Color(0xFF2E9E5B), rirBlue = Color(0xFF2F6BFF),
)
private val DarkAppColors = AppColors(
    coral = Coral, green = Color(0xFF4CC38A), violet = Color(0xFF9D8DF0), tileOff = Color(0xFF3A3A3A),
    rirRed = Color(0xFFE5173F), rirYellow = Color(0xFFF7B731), rirGreen = Color(0xFF2E9E5B), rirBlue = Color(0xFF2F6BFF),
)

val LocalAppColors = staticCompositionLocalOf { LightAppColors }

/** Zugriff auf die Zusatzfarben: `MaterialTheme.appColors.coral`. */
val MaterialTheme.appColors: AppColors
    @Composable @ReadOnlyComposable get() = LocalAppColors.current

private val DarkColors = darkColorScheme(
    primary = Color.White,
    onPrimary = Color(0xFF111111),
    primaryContainer = Color(0xFF4A2B21),
    onPrimaryContainer = Color(0xFFFFDACE),
    secondary = Coral,
    onSecondary = Color(0xFF3A1206),
    secondaryContainer = Color(0xFF3A3A3A),
    onSecondaryContainer = Color(0xFFF1F1F1),
    tertiary = Color(0xFF4CC38A),
    onTertiary = Color(0xFF00210F),
    background = Color(0xFF1E1E1E),
    onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF1E1E1E),
    onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF333333),
    onSurfaceVariant = Color(0xFFA6A6A6),
    surfaceContainerLowest = Color(0xFF161616),
    surfaceContainerLow = Color(0xFF222222),
    surfaceContainer = Color(0xFF262626),
    surfaceContainerHigh = Color(0xFF2A2A2A),
    surfaceContainerHighest = Color(0xFF2A2A2A),
    outline = Color(0xFF6B6B6B),
    outlineVariant = Color(0xFF3D3D3D),
    error = Color(0xFFFF5C73),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF111111),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE4DA),
    onPrimaryContainer = Color(0xFF4A1A0B),
    secondary = CoralDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDEDED),
    onSecondaryContainer = Color(0xFF1B1B1B),
    tertiary = Mint,
    onTertiary = Color.White,
    background = Color(0xFFF5F5F5),
    onBackground = Color(0xFF111111),
    surface = Color(0xFFF5F5F5),
    onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFE9E9E9),
    onSurfaceVariant = Color(0xFF616161),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White,
    outline = Color(0xFF9E9E9E),
    outlineVariant = Color(0xFFE0E0E0),
    error = Color(0xFFD0143A),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val base = Typography()
private val AppTypography = Typography(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Bold),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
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
    CompositionLocalProvider(LocalAppColors provides if (darkTheme) DarkAppColors else LightAppColors) {
        MaterialTheme(colorScheme = colorScheme, shapes = AppShapes, typography = AppTypography, content = content)
    }
}
