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
    reducedMotion: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) MemoriesDarkColorScheme else MemoriesLightColorScheme
    val extendedColors = if (darkTheme) DarkMemoriesExtendedColors else LightMemoriesExtendedColors
    val systemReducedMotion = rememberSystemReducedMotion()
    val effectiveReducedMotion = reducedMotion ?: systemReducedMotion

    CompositionLocalProvider(
        LocalMemoriesExtendedColors provides extendedColors,
        LocalReducedMotion provides effectiveReducedMotion,
        LocalAnimationsEnabled provides !effectiveReducedMotion,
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

    val reducedMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReducedMotion.current
}
