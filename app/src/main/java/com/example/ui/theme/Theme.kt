package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = YouTubeRed,
    onPrimary = YouTubeTextWhite,
    primaryContainer = YouTubeRedDark,
    secondary = YouTubeTextGray,
    background = YouTubeBlack,
    onBackground = YouTubeTextWhite,
    surface = YouTubeSurface,
    onSurface = YouTubeTextWhite,
    surfaceVariant = YouTubeSurfaceVariant,
    onSurfaceVariant = YouTubeTextWhite
)

private val LightColorScheme = lightColorScheme(
    primary = YouTubeRed,
    onPrimary = YouTubeTextWhite,
    primaryContainer = YouTubeRedDark,
    secondary = Color(0xFF606060),
    background = Color(0xFFF9F9F9),
    onBackground = Color(0xFF0F0F0F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F0F0F),
    surfaceVariant = Color(0xFFE5E5E5),
    onSurfaceVariant = Color(0xFF0F0F0F)
)

@Composable
fun StreamTubeTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
