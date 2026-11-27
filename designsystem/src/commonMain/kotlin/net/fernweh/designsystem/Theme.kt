package net.fernweh.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Warm paper in light, warm charcoal in dark (carried over from Ridge Light). Text colours reach
// at least 4.5:1 on their surfaces (snackbars' inverse colours 5.4:1 and more), outlines at least
// 3:1. The roles the app's components draw with are all set, so none of Material's purples shows. Data colours
// (map and profile classes) are fixed tokens and do not follow the system's dynamic colour.
private val LightScheme = lightColorScheme(
    primary = Color(0xFF2F5D8C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5E3F3),
    onPrimaryContainer = Color(0xFF0E2B47),
    secondary = Color(0xFF8A5A12),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF3E1C2),
    onSecondaryContainer = Color(0xFF3A2504),
    background = Color(0xFFFBF8F2),
    onBackground = Color(0xFF1F1B16),
    surface = Color(0xFFFBF8F2),
    onSurface = Color(0xFF1F1B16),
    surfaceVariant = Color(0xFFEFEADF),
    onSurfaceVariant = Color(0xFF4E4639),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F3EC),
    surfaceContainer = Color(0xFFF3EEE6),
    surfaceContainerHigh = Color(0xFFEEE9E0),
    surfaceContainerHighest = Color(0xFFE8E2D8),
    outline = Color(0xFF7F7667),
    outlineVariant = Color(0xFFD3C9B8),
    inverseSurface = Color(0xFF34302A),
    inverseOnSurface = Color(0xFFF7F0E6),
    inversePrimary = Color(0xFF9CC2EA),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF9CC2EA),
    onPrimary = Color(0xFF0E2B47),
    primaryContainer = Color(0xFF214566),
    onPrimaryContainer = Color(0xFFD5E3F3),
    secondary = Color(0xFFF0C070),
    onSecondary = Color(0xFF3A2504),
    secondaryContainer = Color(0xFF5C3F10),
    onSecondaryContainer = Color(0xFFF3E1C2),
    background = Color(0xFF1A1815),
    onBackground = Color(0xFFEAE3D9),
    surface = Color(0xFF1A1815),
    onSurface = Color(0xFFEAE3D9),
    surfaceVariant = Color(0xFF38332B),
    onSurfaceVariant = Color(0xFFD0C6B6),
    surfaceContainerLowest = Color(0xFF141210),
    surfaceContainerLow = Color(0xFF22201C),
    surfaceContainer = Color(0xFF2A2621),
    surfaceContainerHigh = Color(0xFF332F29),
    surfaceContainerHighest = Color(0xFF3D3831),
    outline = Color(0xFF9A9080),
    outlineVariant = Color(0xFF4E4639),
    inverseSurface = Color(0xFFEAE3D9),
    inverseOnSurface = Color(0xFF34302A),
    inversePrimary = Color(0xFF2F5D8C),
)

@Composable
fun FernwehTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, content = content)
}
