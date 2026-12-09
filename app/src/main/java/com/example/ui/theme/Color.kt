package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class ThemeMode(
    val key: String,
    val persianName: String,
    val subtitle: String
) {
    DARK(
        key = "DARK",
        persianName = "تم تیره",
        subtitle = "نمای شب با پس‌زمینه سرمه‌ای تیره و مشکی"
    ),
    LIGHT(
        key = "LIGHT",
        persianName = "تم روشن",
        subtitle = "نمای روز با پس‌زمینه روشن و خوانایی بالا"
    ),
    SYSTEM(
        key = "SYSTEM",
        persianName = "پیش‌فرض سیستم",
        subtitle = "هماهنگ‌سازی خودکار با تنظیمات نمایشگر دستگاه"
    );

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: DARK
    }
}

@Immutable
data class AppColorPalette(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val bottomBar: Color,
    val divider: Color,
    val pillBg: Color,
    val selectedDayBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color
)

val DarkAppPalette = AppColorPalette(
    background = Color(0xFF141218),
    surface = Color(0xFF1C1922),
    surfaceElevated = Color(0xFF231F2B),
    bottomBar = Color(0xFF18161D),
    divider = Color(0xFF2A2633),
    pillBg = Color(0xFF2C2032),
    selectedDayBg = Color(0xFF3E2042),
    textPrimary = Color(0xFFF3F1F6),
    textSecondary = Color(0xFF9F9AA9),
    textMuted = Color(0xFF6E6978)
)

val LightAppPalette = AppColorPalette(
    background = Color(0xFFF5F4FA),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFECE9F5),
    bottomBar = Color(0xFFFFFFFF),
    divider = Color(0xFFE0DCEB),
    pillBg = Color(0xFFEDE4F6),
    selectedDayBg = Color(0xFFE5D4F3),
    textPrimary = Color(0xFF181523),
    textSecondary = Color(0xFF5A546B),
    textMuted = Color(0xFF8B849C)
)

// Dynamic semantic getters backed by LocalAppColors so all screens react immediately to Light/Dark/System mode
val DarkBackground: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.background

val DarkSurface: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.surface

val DarkSurfaceElevated: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.surfaceElevated

val DarkBottomBar: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.bottomBar

val DarkDivider: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.divider

val DarkPillBg: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.pillBg

val DarkSelectedDayBg: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.selectedDayBg

val TextPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.textPrimary

val TextSecondary: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.textSecondary

val TextMuted: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.textMuted

// Accent presets
enum class AccentThemePreset(
    val key: String,
    val persianName: String,
    val primary: Color,
    val secondary: Color,
    val darkPillBg: Color,
    val darkSelectedDayBg: Color,
    val lightPillBg: Color,
    val lightSelectedDayBg: Color
) {
    PURPLE_PINK(
        key = "PURPLE_PINK",
        persianName = "بنفش و صورتی (پیش‌فرض)",
        primary = Color(0xFFD067C9),
        secondary = Color(0xFF7B74F2),
        darkPillBg = Color(0xFF2E1F33),
        darkSelectedDayBg = Color(0xFF432148),
        lightPillBg = Color(0xFFF5E1F6),
        lightSelectedDayBg = Color(0xFFEBD0EE)
    ),
    TAK1_BLUE_GOLD(
        key = "TAK1_BLUE_GOLD",
        persianName = "آبی و طلایی تک۱",
        primary = Color(0xFF3B82F6),
        secondary = Color(0xFFF5B942),
        darkPillBg = Color(0xFF1A2844),
        darkSelectedDayBg = Color(0xFF22365C),
        lightPillBg = Color(0xFFE1EEFF),
        lightSelectedDayBg = Color(0xFFD2E4FF)
    ),
    VIOLET_BLUE(
        key = "VIOLET_BLUE",
        persianName = "نیلی و آبی کهکشانی",
        primary = Color(0xFF8C7AE6),
        secondary = Color(0xFF48A9FE),
        darkPillBg = Color(0xFF222338),
        darkSelectedDayBg = Color(0xFF2D2E4E),
        lightPillBg = Color(0xFFE7E4FA),
        lightSelectedDayBg = Color(0xFFDAD5F7)
    ),
    ROSE_CORAL(
        key = "ROSE_CORAL",
        persianName = "رز و مرجانی",
        primary = Color(0xFFE86A92),
        secondary = Color(0xFFF39C6B),
        darkPillBg = Color(0xFF341F29),
        darkSelectedDayBg = Color(0xFF4B2435),
        lightPillBg = Color(0xFFFBE3EC),
        lightSelectedDayBg = Color(0xFFF7D1DF)
    ),
    EMERALD_TEAL(
        key = "EMERALD_TEAL",
        persianName = "زمردی و فیروزه‌ای",
        primary = Color(0xFF38C99E),
        secondary = Color(0xFF4CA2EE),
        darkPillBg = Color(0xFF1C302B),
        darkSelectedDayBg = Color(0xFF22423A),
        lightPillBg = Color(0xFFDDF5EE),
        lightSelectedDayBg = Color(0xFFCBEFE4)
    );

    val gradient: Brush
        get() = Brush.linearGradient(colors = listOf(primary, secondary))

    fun tokens(isDark: Boolean): AccentThemeTokens = AccentThemeTokens(
        preset = this,
        isDark = isDark
    )

    companion object {
        fun fromKey(key: String?): AccentThemePreset =
            entries.firstOrNull { it.key == key } ?: PURPLE_PINK
    }
}

@Immutable
data class AccentThemeTokens(
    val preset: AccentThemePreset,
    val isDark: Boolean = true
) {
    val key: String get() = preset.key
    val persianName: String get() = preset.persianName
    val primary: Color get() = preset.primary
    val secondary: Color get() = preset.secondary
    val pillBg: Color get() = if (isDark) preset.darkPillBg else preset.lightPillBg
    val selectedDayBg: Color get() = if (isDark) preset.darkSelectedDayBg else preset.lightSelectedDayBg
    val gradient: Brush get() = preset.gradient
}

val WarningOrange = Color(0xFFE89138)
val DangerRed = Color(0xFFE05D5D)
val SuccessGreen = Color(0xFF49C78A)

object Tak1LuxuryColors {
    val DeepObsidian = Color(0xFF090A0F)
    val ObsidianCard = Color(0xFF11131B)
    val ObsidianElevated = Color(0xFF181B26)
    val ObsidianGlass = Color(0xCC161923)
    val GoldPrimary = Color(0xFFD9AE56)
    val GoldBright = Color(0xFFF5D88B)
    val GoldDeep = Color(0xFF8C6924)
    val SilverPrimary = Color(0xFFE4E7EE)
    val SilverMuted = Color(0xFFA2A8B8)
    val HairlineBorder = Color(0x33E4E7EE)
    val SubtleGoldGlow = Color(0x40D9AE56)
}

