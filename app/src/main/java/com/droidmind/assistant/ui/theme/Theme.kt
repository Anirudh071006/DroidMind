
package com.droidmind.assistant.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// ==========================================
// DARK COLOR SCHEME
// ==========================================

private val DarkColorScheme = darkColorScheme(

    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,

    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,

    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,

    tertiary = DarkTertiary,
    onTertiary = Color(0xFF00382F),

    background = DarkBackground,
    onBackground = DarkOnBackground,

    surface = DarkSurface,
    onSurface = DarkOnSurface,

    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,

    surfaceContainerLowest = Color(0xFF090C13),
    surfaceContainerLow = Color(0xFF121620),
    surfaceContainer = Color(0xFF181C28),
    surfaceContainerHigh = Color(0xFF202534),
    surfaceContainerHighest = Color(0xFF292E40),

    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,

    error = Error,
    onError = Color(0xFF450A0A),

    surfaceTint = DarkPrimary
)

// ==========================================
// LIGHT COLOR SCHEME
// ==========================================

private val LightColorScheme = lightColorScheme(

    primary = LightPrimary,
    onPrimary = LightOnPrimary,

    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,

    secondary = LightSecondary,
    onSecondary = LightOnSecondary,

    tertiary = LightTertiary,
    onTertiary = Color.White,

    background = LightBackground,
    onBackground = LightOnBackground,

    surface = LightSurface,
    onSurface = LightOnSurface,

    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,

    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF5F2FA),
    surfaceContainer = Color(0xFFF0EDF7),
    surfaceContainerHigh = Color(0xFFEAE6F2),
    surfaceContainerHighest = Color(0xFFE4DFEE),

    outline = LightOutline,
    outlineVariant = LightOutlineVariant,

    error = LightError,
    onError = Color.White,

    surfaceTint = LightPrimary
)

// ==========================================
// GLOBAL APPLICATION THEME
// ==========================================

@Composable
fun DroidMindTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {

    val colorScheme = if (darkTheme) {
        DarkColorScheme
    } else {
        LightColorScheme
    }

    MaterialTheme(
        colorScheme = com.droidmind.assistant.ui.theme.DroidMindNeutralPalette.forScheme(colorScheme),
        typography = DroidMindTypography,
        shapes = DroidMindShapes,
        content = content
    )
}
