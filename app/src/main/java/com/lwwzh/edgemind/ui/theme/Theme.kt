package com.lwwzh.edgemind.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.lwwzh.edgemind.core.data.ThemeMode

private val LightColors = lightColorScheme(
    primary = Color(0xFF00696D),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF9DF0F2),
    onPrimaryContainer = Color(0xFF002F31),
    secondary = Color(0xFF4A6366),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCE8EA),
    onSecondaryContainer = Color(0xFF051F21),
    tertiary = Color(0xFF5B5E7B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE1E1FF),
    onTertiaryContainer = Color(0xFF171938),
    background = Color(0xFFF6FAFA),
    onBackground = Color(0xFF161D1E),
    surface = Color(0xFFF6FAFA),
    onSurface = Color(0xFF161D1E),
    surfaceVariant = Color(0xFFDAE5E5),
    onSurfaceVariant = Color(0xFF3E494A),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4CD8DB),
    onPrimary = Color(0xFF003637),
    primaryContainer = Color(0xFF005053),
    onPrimaryContainer = Color(0xFF9DF0F2),
    secondary = Color(0xFFB0CCCD),
    onSecondary = Color(0xFF1C3436),
    tertiary = Color(0xFFC3C5E5),
    onTertiary = Color(0xFF2D3050),
    tertiaryContainer = Color(0xFF454869),
    onTertiaryContainer = Color(0xFFE1E1FF),
    background = Color(0xFF0E1516),
    onBackground = Color(0xFFDCE4E5),
    surface = Color(0xFF0E1516),
    onSurface = Color(0xFFDCE4E5),
    surfaceVariant = Color(0xFF3E494A),
    onSurfaceVariant = Color(0xFFBCC8C9),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

@Composable
fun EdgeMindTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
