package com.droidmind.assistant.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Neutral, fixed palette: does not follow wallpaper accent colours. */
object DroidMindNeutralPalette {
    const val EXTRA_DARK_THEME = "com.droidmind.assistant.extra.DARK_THEME"

    private val dark = darkColorScheme(
        primary = Color(0xFFE8E2D9),
        onPrimary = Color(0xFF171717),
        primaryContainer = Color(0xFF333333),
        onPrimaryContainer = Color(0xFFF5F2ED),
        secondary = Color(0xFFC8C1B7),
        onSecondary = Color(0xFF222222),
        secondaryContainer = Color(0xFF292929),
        onSecondaryContainer = Color(0xFFF1EDE7),
        tertiary = Color(0xFFD5C6B3),
        onTertiary = Color(0xFF2B261F),
        tertiaryContainer = Color(0xFF39342D),
        onTertiaryContainer = Color(0xFFF2E6D6),
        background = Color(0xFF090909),
        onBackground = Color(0xFFF5F3EF),
        surface = Color(0xFF141414),
        onSurface = Color(0xFFF5F3EF),
        surfaceVariant = Color(0xFF252525),
        onSurfaceVariant = Color(0xFFBDB9B3),
        surfaceTint = Color(0xFFE8E2D9),
        inverseSurface = Color(0xFFE8E3DC),
        inverseOnSurface = Color(0xFF242424),
        inversePrimary = Color(0xFF4A4035),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF601410),
        errorContainer = Color(0xFF451C19),
        onErrorContainer = Color(0xFFFFDAD6),
        outline = Color(0xFF88847E),
        outlineVariant = Color(0xFF383838),
        scrim = Color(0xFF000000),
        surfaceDim = Color(0xFF090909),
        surfaceBright = Color(0xFF2B2B2B),
        surfaceContainerLowest = Color(0xFF090909),
        surfaceContainerLow = Color(0xFF101010),
        surfaceContainer = Color(0xFF181818),
        surfaceContainerHigh = Color(0xFF222222),
        surfaceContainerHighest = Color(0xFF2B2B2B)
    )

    private val light = lightColorScheme(
        primary = Color(0xFF3D342B),
        onPrimary = Color(0xFFFFF9F1),
        primaryContainer = Color(0xFFE3D5C3),
        onPrimaryContainer = Color(0xFF241D17),
        secondary = Color(0xFF645547),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFEADCCD),
        onSecondaryContainer = Color(0xFF2D251D),
        tertiary = Color(0xFF655541),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFEAD9C2),
        onTertiaryContainer = Color(0xFF32271A),
        background = Color(0xFFF3E9DB),
        onBackground = Color(0xFF211C17),
        surface = Color(0xFFFFF9F0),
        onSurface = Color(0xFF211C17),
        surfaceVariant = Color(0xFFEAE0D2),
        onSurfaceVariant = Color(0xFF5B5147),
        surfaceTint = Color(0xFF3D342B),
        inverseSurface = Color(0xFF342D26),
        inverseOnSurface = Color(0xFFF7EDE0),
        inversePrimary = Color(0xFFE8D9C6),
        error = Color(0xFFA62B25),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFADBD4),
        onErrorContainer = Color(0xFF641D17),
        outline = Color(0xFF827365),
        outlineVariant = Color(0xFFD5C7B6),
        scrim = Color(0xFF000000),
        surfaceDim = Color(0xFFE6D9C9),
        surfaceBright = Color(0xFFFFF9F0),
        surfaceContainerLowest = Color(0xFFFFFCF7),
        surfaceContainerLow = Color(0xFFF8F0E5),
        surfaceContainer = Color(0xFFF0E5D7),
        surfaceContainerHigh = Color(0xFFEAE0D2),
        surfaceContainerHighest = Color(0xFFE3D5C3)
    )

    fun scheme(darkTheme: Boolean): ColorScheme = if (darkTheme) dark else light

    fun isDark(current: ColorScheme): Boolean = current.background.luminance() < 0.5f

    // Preserve the host's existing theme-mode selection.
    fun forScheme(current: ColorScheme): ColorScheme = scheme(isDark(current))
}
