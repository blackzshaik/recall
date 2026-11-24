package com.recall.app.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val RecallDarkColors = darkColorScheme(
    primary = RecallIndigoLight,
    onPrimary = Color(0xFF0E1333),
    secondary = RecallTeal,
    onSecondary = Color(0xFF002923),
    tertiary = RecallViolet,
    background = DarkSurface,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFB7C0D1)
)

private val RecallLightColors = lightColorScheme(
    primary = RecallIndigo,
    onPrimary = Color.White,
    secondary = RecallTeal,
    onSecondary = Color.White,
    tertiary = RecallViolet,
    background = LightSurface,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF475066)
)

@Composable
fun RecallTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) RecallDarkColors else RecallLightColors,
        content = content
    )
}
