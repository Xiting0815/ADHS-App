package de.stressapp.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import de.stressapp.R

private val Figtree = FontFamily(
    Font(R.font.figtree_medium, FontWeight.Normal),
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold),
)

private fun style(size: Int, line: Int, weight: FontWeight) =
    TextStyle(fontFamily = Figtree, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val Type = Typography(
    displayLarge = style(72, 76, FontWeight.Bold),
    headlineLarge = style(32, 38, FontWeight.Bold),
    headlineMedium = style(26, 32, FontWeight.Bold),
    titleLarge = style(20, 26, FontWeight.Bold),
    titleMedium = style(17, 23, FontWeight.Bold),
    titleSmall = style(16, 22, FontWeight.SemiBold),
    bodyLarge = style(17, 25, FontWeight.Medium),
    bodyMedium = style(15, 22, FontWeight.Medium),
    bodySmall = style(14, 20, FontWeight.Medium),
    labelLarge = style(17, 22, FontWeight.Bold),
    labelMedium = style(13, 16, FontWeight.SemiBold),
)

private val Ink = Color(0xFF12282C)
private val Petrol = Color(0xFF0F4A50)
private val Apricot = Color(0xFFF3B48B)

/** Farben aus dem freigegebenen Entwurf. */
private val Light = lightColorScheme(
    primary = Petrol, onPrimary = Color.White,
    secondaryContainer = Color(0xFFCFE2DF), onSecondaryContainer = Petrol,
    tertiaryContainer = Apricot, onTertiaryContainer = Ink,
    background = Color.White, onBackground = Ink,
    surface = Color.White, onSurface = Ink,
    surfaceContainer = Color(0xFFE6EFED), onSurfaceVariant = Color(0xFF465B5E),
    outline = Color(0xFF6B8084), outlineVariant = Color(0xFFCAD6D4),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9FD3CE), onPrimary = Color(0xFF0B2023),
    secondaryContainer = Color(0xFF2C4A4C), onSecondaryContainer = Color(0xFF9FD3CE),
    tertiaryContainer = Color(0xFF5A3A26), onTertiaryContainer = Color(0xFFE3EDEC),
    background = Color(0xFF0E1A1C), onBackground = Color(0xFFE3EDEC),
    surface = Color(0xFF0E1A1C), onSurface = Color(0xFFE3EDEC),
    surfaceContainer = Color(0xFF1B2C2F), onSurfaceVariant = Color(0xFFA9BDBB),
    outline = Color(0xFF7F9694), outlineVariant = Color(0xFF2E4144),
)

/** Während einer Übung ist der Bildschirm immer dunkel und ruhig. */
private val Exercise = darkColorScheme(
    primary = Color.White, onPrimary = Ink,
    secondaryContainer = Color(0xFF1D454B), onSecondaryContainer = Color.White,
    tertiaryContainer = Apricot, onTertiaryContainer = Ink,
    background = Color(0xFF0C2F34), onBackground = Color.White,
    surface = Color(0xFF0C2F34), onSurface = Color.White,
    surfaceContainer = Color(0xFF16393E), onSurfaceVariant = Color(0xFFC9DCDA),
    outline = Color(0xFFC9DCDA), outlineVariant = Color(0xFF3A5A5F),
)

@Composable
fun StressTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) = Themed(if (dark) Dark else Light, content)

@Composable
fun ExerciseTheme(content: @Composable () -> Unit) = Themed(Exercise, content)

@Composable
private fun Themed(colors: ColorScheme, content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = colors, typography = Type, content = content)
