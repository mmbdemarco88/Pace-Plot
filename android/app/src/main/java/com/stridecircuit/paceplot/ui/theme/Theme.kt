package com.stridecircuit.paceplot.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Terracotta,
    onPrimary = Color.White,
    primaryContainer = TerracottaDark,
    onPrimaryContainer = TerracottaLight,
    secondary = EmeraldSafe,
    onSecondary = Obsidian950,
    background = Obsidian950,
    onBackground = Cream,
    surface = Obsidian900,
    onSurface = Cream,
    surfaceVariant = Obsidian800,
    onSurfaceVariant = Color(0xFFB4BDC9),
    outline = Obsidian700,
    error = CrimsonSos,
    onError = Color.White
)

private val LightColors = lightColorScheme(
    primary = Terracotta,
    onPrimary = Color.White,
    primaryContainer = TerracottaLight,
    onPrimaryContainer = TerracottaDark,
    secondary = EmeraldSafe,
    onSecondary = Color.White,
    background = Cream,
    onBackground = Obsidian900,
    surface = Color.White,
    onSurface = Obsidian900,
    surfaceVariant = CreamDarker,
    onSurfaceVariant = Color(0xFF525866),
    outline = WarmBorderLight,
    error = CrimsonSos,
    onError = Color.White
)

@Composable
fun PacePlotTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = PacePlotTypography,
        content = content
    )
}
