package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

val LocalAppColors = staticCompositionLocalOf { DarkAppPalette }
val LocalThemeMode = staticCompositionLocalOf { ThemeMode.DARK }
val LocalIsDarkTheme = staticCompositionLocalOf { true }
val LocalAccentTheme = staticCompositionLocalOf { AccentThemePreset.PURPLE_PINK.tokens(isDark = true) }

@Composable
fun PlanYarTheme(
    accentPreset: AccentThemePreset = AccentThemePreset.PURPLE_PINK,
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (isDark) DarkAppPalette else LightAppPalette
    val accentTokens = accentPreset.tokens(isDark = isDark)

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = accentTokens.primary,
            onPrimary = Color.White,
            primaryContainer = accentTokens.pillBg,
            onPrimaryContainer = accentTokens.primary,
            secondary = accentTokens.secondary,
            onSecondary = Color.White,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.divider,
            error = DangerRed,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = accentTokens.primary,
            onPrimary = Color.White,
            primaryContainer = accentTokens.pillBg,
            onPrimaryContainer = accentTokens.primary,
            secondary = accentTokens.secondary,
            onSecondary = Color.White,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.divider,
            error = DangerRed,
            onError = Color.White
        )
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalAppColors provides palette,
        LocalThemeMode provides themeMode,
        LocalIsDarkTheme provides isDark,
        LocalAccentTheme provides accentTokens
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content
        )
    }
}
