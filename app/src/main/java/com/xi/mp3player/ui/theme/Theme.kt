package com.xi.mp3player.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Color(0xFF2B5EA8),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF6E5E00),
    onSecondary = Color(0xFFFFFFFF),
    surface = Color(0xFFF4F6FB),
    onSurface = Color(0xFF1A1C20)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9EC4FF),
    onPrimary = Color(0xFF00315F),
    secondary = Color(0xFFE6D36B),
    onSecondary = Color(0xFF393000),
    surface = Color(0xFF121418),
    onSurface = Color(0xFFE4E6EC)
)

@Composable
fun MP3PlayerTheme(content: @Composable () -> Unit) {
    val darkTheme = isSystemInDarkTheme()
    val context = LocalContext.current
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        content = content
    )
}
