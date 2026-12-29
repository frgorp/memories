package com.frgorp.memories.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

val LocalMemoriesExtendedColors = staticCompositionLocalOf { LightMemoriesExtendedColors }

@Composable
fun MemoriesTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) MemoriesDarkColorScheme else MemoriesLightColorScheme
    val extendedColors = if (darkTheme) DarkMemoriesExtendedColors else LightMemoriesExtendedColors

    CompositionLocalProvider(
        LocalMemoriesExtendedColors provides extendedColors,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MemoriesTypography,
            content = content,
        )
    }
}

object MemoriesTheme {
    val extendedColors: MemoriesExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalMemoriesExtendedColors.current
}
