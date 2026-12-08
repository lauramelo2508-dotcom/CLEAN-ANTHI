package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val CleanAnthiDarkColorScheme =
  darkColorScheme(
    primary = AnthiEmerald,
    onPrimary = Color(0xFF032319),
    primaryContainer = AnthiEmeraldDim,
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = AnthiCyan,
    onSecondary = Color(0xFF042630),
    secondaryContainer = AnthiCyanDim,
    onSecondaryContainer = Color(0xFFA5F3FC),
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
    outlineVariant = Color(0xFF1E293B),
  )

@Composable
fun CleanAnthiTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = CleanAnthiDarkColorScheme,
    typography = AnthiTypography,
    content = content,
  )
}
