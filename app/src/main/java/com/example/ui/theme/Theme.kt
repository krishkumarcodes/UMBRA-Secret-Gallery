package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import androidx.core.view.WindowCompat
import com.example.data.prefs.BackgroundMode
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.VaultSettings
import com.example.ui.components.LocalUmbraHaptics
import com.example.ui.components.UmbraHaptics

object UmbraMotion {
    const val FAST_MS = 120
    const val NORMAL_MS = 180
    const val SLOW_MS = 220
}

object UmbraGridLayout {
    fun adaptiveGridColumns(availableWidthDp: Int): Int =
        (availableWidthDp / 120).coerceIn(3, 6)

    fun adaptiveMasonryColumns(availableWidthDp: Int): Int = when {
        availableWidthDp >= 840 -> 4
        availableWidthDp >= 600 -> 3
        else -> 2
    }
}

@Immutable
data class UmbraThemeConfig(
    val isDark: Boolean = true,
    val bg: Color = UmbraColors.DarkBg,
    val surface: Color = UmbraColors.DarkSurface,
    val surfaceRaised: Color = UmbraColors.DarkSurfaceRaised,
    val hairline: Color = UmbraColors.DarkHairline,
    val textPrimary: Color = UmbraColors.DarkTextPrimary,
    val textSecondary: Color = UmbraColors.DarkTextSecondary,
    val textTertiary: Color = UmbraColors.DarkTextTertiary,
    val accent: Color = UmbraColors.DarkTextPrimary,
    val onAccent: Color = UmbraColors.DarkOnAccent,
    val destructive: Color = UmbraColors.Destructive,
    val success: Color = UmbraColors.Success,
    val hasCustomBackground: Boolean = false,
    val reduceMotion: Boolean = false
)

val LocalUmbraTheme = compositionLocalOf { UmbraThemeConfig() }

val UmbraShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun UmbraTheme(
    settings: VaultSettings,
    hasCustomImageBg: Boolean = settings.backgroundMode == BackgroundMode.CUSTOM_IMAGE && settings.customBackgroundPath.isNotBlank(),
    content: @Composable () -> Unit
) {
    val sysDark = isSystemInDarkTheme()
    val isDark = when (settings.themeMode) {
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> sysDark
    }

    val isAmoled = settings.themeMode == ThemeMode.AMOLED
    val bg = when {
        !isDark -> UmbraColors.LightBg
        isAmoled -> Color.Black
        else -> UmbraColors.DarkBg
    }
    val surface = if (isDark) UmbraColors.DarkSurface else UmbraColors.LightSurface
    val surfaceRaised = if (isDark) UmbraColors.DarkSurfaceRaised else UmbraColors.LightSurfaceRaised
    val hairline = if (isDark) UmbraColors.DarkHairline else UmbraColors.LightHairline
    val textPrimary = if (isDark) UmbraColors.DarkTextPrimary else UmbraColors.LightTextPrimary
    val textSecondary = if (isDark) UmbraColors.DarkTextSecondary else UmbraColors.LightTextSecondary
    val textTertiary = if (isDark) UmbraColors.DarkTextTertiary else UmbraColors.LightTextTertiary
    val accent = textPrimary
    val onAccent = if (isDark) UmbraColors.DarkOnAccent else UmbraColors.LightOnAccent

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            secondary = textSecondary,
            onSecondary = bg,
            tertiary = textPrimary,
            error = UmbraColors.Destructive,
            onError = Color.White,
            background = bg,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceRaised,
            onSurfaceVariant = textSecondary,
            surfaceTint = Color.Transparent,
            outline = hairline
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            secondary = textSecondary,
            onSecondary = bg,
            tertiary = textPrimary,
            error = UmbraColors.Destructive,
            onError = Color.White,
            background = bg,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceRaised,
            onSurfaceVariant = textSecondary,
            surfaceTint = Color.Transparent,
            outline = hairline
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }
        }
    }

    val config = UmbraThemeConfig(
        isDark = isDark,
        bg = bg,
        surface = surface,
        surfaceRaised = surfaceRaised,
        hairline = hairline,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        textTertiary = textTertiary,
        accent = accent,
        onAccent = onAccent,
        destructive = UmbraColors.Destructive,
        success = UmbraColors.Success,
        hasCustomBackground = hasCustomImageBg,
        reduceMotion = settings.reduceMotion
    )

    val umbraHaptics = remember(view, settings.hapticsEnabled) {
        UmbraHaptics(view = view, enabled = settings.hapticsEnabled)
    }

    CompositionLocalProvider(
        LocalUmbraTheme provides config,
        LocalContentColor provides textPrimary,
        LocalUmbraHaptics provides umbraHaptics
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = UmbraTypography,
            shapes = UmbraShapes,
            content = content
        )
    }
}
