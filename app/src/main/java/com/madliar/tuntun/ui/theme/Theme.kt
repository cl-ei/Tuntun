package com.madliar.tuntun.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF8F4E00),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDDB8),
    onPrimaryContainer = Color(0xFF2E1500),
    secondary = Color(0xFF725A42),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEDDBF),
    onSecondaryContainer = Color(0xFF29180A),
    tertiary = Color(0xFF5C6238),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE0E7AE),
    onTertiaryContainer = Color(0xFF191E00),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFFF8F4),
    onBackground = Color(0xFF211A15),
    surface = Color(0xFFFFF8F4),
    onSurface = Color(0xFF211A15),
    surfaceVariant = Color(0xFFF2DFD0),
    onSurfaceVariant = Color(0xFF51443A),
    outline = Color(0xFF837469),
    outlineVariant = Color(0xFFD5C3B4),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF2E8),
    surfaceContainer = Color(0xFFFAECE2),
    surfaceContainerHigh = Color(0xFFF4E6DC),
    surfaceContainerHighest = Color(0xFFEEE0D6),
    surfaceDim = Color(0xFFE7D8CD),
    surfaceBright = Color(0xFFFFF8F4),
    inverseSurface = Color(0xFF362F29),
    inverseOnSurface = Color(0xFFFBEEE6),
    inversePrimary = Color(0xFFFFB86B),
    scrim = Color(0xFF000000),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB86B),
    onPrimary = Color(0xFF4A2800),
    primaryContainer = Color(0xFF6B3A00),
    onPrimaryContainer = Color(0xFFFFDDB8),
    secondary = Color(0xFFE1C2A4),
    onSecondary = Color(0xFF402D1C),
    secondaryContainer = Color(0xFF594330),
    onSecondaryContainer = Color(0xFFFEDDBF),
    tertiary = Color(0xFFC4CA95),
    onTertiary = Color(0xFF2E3405),
    tertiaryContainer = Color(0xFF444A20),
    onTertiaryContainer = Color(0xFFE0E7AE),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF1A120D),
    onBackground = Color(0xFFF0DFD2),
    surface = Color(0xFF1A120D),
    onSurface = Color(0xFFF0DFD2),
    surfaceVariant = Color(0xFF51443A),
    onSurfaceVariant = Color(0xFFD5C3B4),
    outline = Color(0xFF9D8E80),
    outlineVariant = Color(0xFF51443A),
    surfaceContainerLowest = Color(0xFF140C08),
    surfaceContainerLow = Color(0xFF221913),
    surfaceContainer = Color(0xFF271E17),
    surfaceContainerHigh = Color(0xFF322821),
    surfaceContainerHighest = Color(0xFF3D322B),
    surfaceDim = Color(0xFF1A120D),
    surfaceBright = Color(0xFF42362F),
    inverseSurface = Color(0xFFF0DFD2),
    inverseOnSurface = Color(0xFF362F29),
    inversePrimary = Color(0xFF8F4E00),
    scrim = Color(0xFF000000),
)

/**
 * 囤囤的主题：固定使用品牌暖色，不跟随系统壁纸取色，
 * 这样在 One UI 上也能保持自己的辨识度。
 */
@Composable
fun TuntunTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = TuntunTypography,
        content = content,
    )
}
