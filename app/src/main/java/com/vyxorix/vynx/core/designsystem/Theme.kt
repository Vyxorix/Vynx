/*
 * Vynx — Private Workspace for Android
 * Copyright (C) 2026 Vyxorix (https://github.com/Vyxorix)
 *
 * This program is free software: you can redistribute it
 * and/or modify it under the terms of the GNU General
 * Public License as published by the Free Software
 * Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * https://github.com/Vyxorix/Vynx
 */

package com.vyxorix.vynx.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.vyxorix.vynx.domain.model.ThemeMode

private val VynxDarkColorScheme = darkColorScheme(
    primary = VynxAmber,
    onPrimary = Color(0xFF1F1400),
    primaryContainer = VynxAmberContainerDark,
    onPrimaryContainer = Color(0xFFFFDDA0),
    secondary = Color(0xFFE0B86A),
    onSecondary = Color(0xFF231800),
    secondaryContainer = Color(0xFF33260E),
    onSecondaryContainer = Color(0xFFFFDFA0),
    tertiary = VynxAmber,
    onTertiary = Color(0xFF1F1400),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceVariant,
    surfaceContainerHighest = Color(0xFF252533),
    outline = DarkOutline,
    outlineVariant = DarkOutline,
    error = DarkError,
    onError = Color(0xFF2B0000)
)

private val VynxLightColorScheme = lightColorScheme(
    primary = VynxAmberDark,
    onPrimary = Color.White,
    primaryContainer = VynxAmberContainerLight,
    onPrimaryContainer = Color(0xFF2E1B00),
    secondary = Color(0xFF725B2E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE5B8),
    onSecondaryContainer = Color(0xFF2E1B00),
    tertiary = VynxAmberDark,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceVariant,
    surfaceContainerHighest = Color(0xFFE3E3EC),
    outline = LightOutline,
    outlineVariant = LightOutline,
    error = LightError,
    onError = Color.White
)

private val DarkCardBorder = BorderStroke(width = 1.dp, color = DarkOutline.copy(alpha = 0.6f))
private val LightCardBorder = BorderStroke(width = 1.dp, color = LightOutline.copy(alpha = 0.6f))
private val DarkChipContainerColor = VynxAmber.copy(alpha = 0.14f)
private val LightChipContainerColor = VynxAmberDark.copy(alpha = 0.14f)
private val DarkChipBorder = BorderStroke(width = 1.dp, color = VynxAmber.copy(alpha = 0.28f))
private val LightChipBorder = BorderStroke(width = 1.dp, color = VynxAmberDark.copy(alpha = 0.28f))

val LocalVynxCardBorder = staticCompositionLocalOf { DarkCardBorder }
val LocalVynxChipContainerColor = staticCompositionLocalOf { DarkChipContainerColor }
val LocalVynxChipBorder = staticCompositionLocalOf { DarkChipBorder }
val LocalVynxLinkColor = staticCompositionLocalOf { VynxLinkDark }

/**
 * Root Material 3 theme for VYNX supporting System, Light, and Dark modes.
 */
@Composable
fun VynxTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    CompositionLocalProvider(
        LocalOverscrollFactory provides null,
        LocalVynxCardBorder provides if (useDarkTheme) DarkCardBorder else LightCardBorder,
        LocalVynxChipContainerColor provides if (useDarkTheme) DarkChipContainerColor else LightChipContainerColor,
        LocalVynxChipBorder provides if (useDarkTheme) DarkChipBorder else LightChipBorder,
        LocalVynxLinkColor provides if (useDarkTheme) VynxLinkDark else VynxLinkLight
    ) {
        MaterialTheme(
            colorScheme = if (useDarkTheme) VynxDarkColorScheme else VynxLightColorScheme,
            typography = VynxTypography,
            shapes = VynxShapes,
            content = content
        )
    }
}
