package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val CleanAnthiDarkColorScheme =
  darkColorScheme(
    primary = AnthiSky,
    onPrimary = Color(0xFF041C2C),
    primaryContainer = AnthiSkyDim,
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = AnthiSkyLight,
    onSecondary = Color(0xFF052133),
    secondaryContainer = AnthiSkyDim,
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = AnthiAmber,
    onTertiary = Color(0xFF2B1402),
    tertiaryContainer = AnthiAmberDim,
    onTertiaryContainer = Color(0xFFFDE68A),
    error = AnthiRed,
    onError = Color.White,
    errorContainer = AnthiRedDim,
    onErrorContainer = Color(0xFFFECACA),
    background = AnthiBackground,
    onBackground = AnthiTextPrimary,
    surface = AnthiSurface,
    onSurface = AnthiTextPrimary,
    surfaceVariant = AnthiSurfaceElevated,
    onSurfaceVariant = AnthiTextSecondary,
    outline = AnthiBorder,
    outlineVariant = Color(0xFF1D3554),
  )

@Composable
fun CleanAnthiTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = CleanAnthiDarkColorScheme,
    typography = AnthiTypography,
    content = content,
  )
}
