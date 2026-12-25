package com.pcm.bibleapp.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.CompositionLocalProvider
import com.pcm.bibleapp.data.Palette
import com.pcm.bibleapp.data.ReadingFont
import com.pcm.bibleapp.data.ThemeMode

private val LightColors = lightColorScheme(
    primary = Color(0xFF7A4A1E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF3DFC4),
    onPrimaryContainer = Color(0xFF2E1804),
    secondary = Color(0xFF6B5B45),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEFE2CC),
    onSecondaryContainer = Color(0xFF241A0B),
    tertiary = Color(0xFF4F6443),
    background = Color(0xFFFBF7EF),
    onBackground = Color(0xFF211A12),
    surface = Color(0xFFFBF7EF),
    onSurface = Color(0xFF211A12),
    surfaceVariant = Color(0xFFEDE3D3),
    onSurfaceVariant = Color(0xFF5A4E3E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F1E6),
    surfaceContainer = Color(0xFFF2EADC),
    surfaceContainerHigh = Color(0xFFECE3D3),
    surfaceContainerHighest = Color(0xFFE6DCCA),
    outline = Color(0xFF8A7C69),
    outlineVariant = Color(0xFFD6CAB6),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE8B97E),
    onPrimary = Color(0xFF45280A),
    primaryContainer = Color(0xFF5E3A14),
    onPrimaryContainer = Color(0xFFFBE0BF),
    secondary = Color(0xFFD6C4A8),
    onSecondary = Color(0xFF3A2E1C),
    secondaryContainer = Color(0xFF4A3F2D),
    onSecondaryContainer = Color(0xFFF1E0C5),
    tertiary = Color(0xFFB5CDA5),
    background = Color(0xFF17130E),
    onBackground = Color(0xFFECE1D2),
    surface = Color(0xFF17130E),
    onSurface = Color(0xFFECE1D2),
    surfaceVariant = Color(0xFF4E4538),
    onSurfaceVariant = Color(0xFFD2C5B2),
    surfaceContainerLowest = Color(0xFF110E0A),
    surfaceContainerLow = Color(0xFF1F1B15),
    surfaceContainer = Color(0xFF241F18),
    surfaceContainerHigh = Color(0xFF2E2921),
    surfaceContainerHighest = Color(0xFF39342B),
    outline = Color(0xFF9B8F7E),
    outlineVariant = Color(0xFF4E4538),
)

// Royal purple: a deep violet on a faintly lavender page, with an amethyst accent in the dark.
private val PurpleLightColors = lightColorScheme(
    primary = Color(0xFF5B3A91),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE9DDFB),
    onPrimaryContainer = Color(0xFF200F45),
    secondary = Color(0xFF645A78),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6DCF6),
    onSecondaryContainer = Color(0xFF1F1830),
    tertiary = Color(0xFF8A4A6E),
    background = Color(0xFFFBF8FE),
    onBackground = Color(0xFF1C1A22),
    surface = Color(0xFFFBF8FE),
    onSurface = Color(0xFF1C1A22),
    surfaceVariant = Color(0xFFE6E0EE),
    onSurfaceVariant = Color(0xFF4A4558),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F1FB),
    surfaceContainer = Color(0xFFF0EAF7),
    surfaceContainerHigh = Color(0xFFEAE4F2),
    surfaceContainerHighest = Color(0xFFE4DDED),
    outline = Color(0xFF7B748B),
    outlineVariant = Color(0xFFCCC4D9),
)

private val PurpleDarkColors = darkColorScheme(
    primary = Color(0xFFCFBBF7),
    onPrimary = Color(0xFF35205F),
    primaryContainer = Color(0xFF4C3778),
    onPrimaryContainer = Color(0xFFEADDFF),
    secondary = Color(0xFFCDC1E3),
    onSecondary = Color(0xFF342C47),
    secondaryContainer = Color(0xFF453C5A),
    onSecondaryContainer = Color(0xFFE9DEF8),
    tertiary = Color(0xFFF0B6D4),
    background = Color(0xFF14121A),
    onBackground = Color(0xFFE7E1EE),
    surface = Color(0xFF14121A),
    onSurface = Color(0xFFE7E1EE),
    surfaceVariant = Color(0xFF494456),
    onSurfaceVariant = Color(0xFFCBC3D9),
    surfaceContainerLowest = Color(0xFF0F0D14),
    surfaceContainerLow = Color(0xFF1C1A23),
    surfaceContainer = Color(0xFF211E29),
    surfaceContainerHigh = Color(0xFF2B2834),
    surfaceContainerHighest = Color(0xFF36323F),
    outline = Color(0xFF958EA5),
    outlineVariant = Color(0xFF494456),
)

/** Highlighter colours, as (light theme, dark theme) pairs. The index is what gets saved. */
private val Highlighters = listOf(
    Color(0xFFFFEE99) to Color(0xFF6B5A12),
    Color(0xFFC9EFC0) to Color(0xFF2F5A2A),
    Color(0xFFC4E1FA) to Color(0xFF234C6E),
    Color(0xFFF9CFE0) to Color(0xFF6E2A47),
)

val highlighterCount: Int get() = Highlighters.size

fun highlighterColor(index: Int, dark: Boolean): Color {
    val pair = Highlighters.getOrElse(index) { Highlighters[0] }
    return if (dark) pair.second else pair.first
}

@Composable
fun isDarkTheme(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

/** The colour for the words of Jesus: a deep red on light pages, a softer one on dark pages. */
fun redLetterColor(dark: Boolean): Color = if (dark) Color(0xFFFF8A80) else Color(0xFFB3261E)

@Composable
fun BibleTheme(
    dark: Boolean,
    palette: Palette = Palette.Parchment,
    font: ReadingFont = ReadingFont.Serif,
    content: @Composable () -> Unit,
) {
    val colors = when (palette) {
        Palette.Parchment -> if (dark) DarkColors else LightColors
        Palette.Purple -> if (dark) PurpleDarkColors else PurpleLightColors
    }
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalReadingFont provides font.family, content = content)
    }
}
