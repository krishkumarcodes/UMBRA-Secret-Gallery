package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

object UmbraColors {
    // Dark theme ("Obsidian", default)
    val DarkBg = Color(0xFF0A0A0C)
    val DarkSurface = Color(0xFF131316)
    val DarkSurfaceRaised = Color(0xFF1B1B20)
    val DarkHairline = Color.White.copy(alpha = 0.08f)
    val DarkTextPrimary = Color(0xFFF5F5F7)
    val DarkTextSecondary = Color(0xFFA3A3AD)
    val DarkTextTertiary = Color(0xFF6E6E78)
    val DarkOnAccent = Color(0xFF0A0A0C)

    // Light theme ("Porcelain")
    val LightBg = Color(0xFFF4F4F6)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceRaised = Color(0xFFECECF0)
    val LightHairline = Color.Black.copy(alpha = 0.08f)
    val LightTextPrimary = Color(0xFF0B0B0F)
    val LightTextSecondary = Color(0xFF5C5C66)
    val LightTextTertiary = Color(0xFF8E8E99)
    val LightOnAccent = Color(0xFFFFFFFF)

    // Semantic status colors (subtle, never neon)
    val Destructive = Color(0xFFFF5A52)
    val Success = Color(0xFF34C759)

    // Ambient soft corner glow tints
    val AmbientPink = Color(0xFFFF9DBB)
    val AmbientBlue = Color(0xFF8DB8FF)

    // Primary CTA Pastel Gradient (#8DB8FF -> #FFD98A -> #FF9DBB)
    val CtaPastelGradient = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFF8DB8FF),
            Color(0xFFFFD98A),
            Color(0xFFFF9DBB)
        )
    )

    // Preset Dominant Color Swatches for Search Filter
    val FilterSwatches = listOf(
        "red" to Color(0xFFFF5A52),
        "amber" to Color(0xFFFF9F0A),
        "yellow" to Color(0xFFFFD60A),
        "green" to Color(0xFF34C759),
        "cyan" to Color(0xFF64D2FF),
        "blue" to Color(0xFF8DB8FF),
        "purple" to Color(0xFFBF5AF2),
        "pink" to Color(0xFFFF9DBB),
        "monochrome" to Color(0xFF8E8E99)
    )

    fun contrastRatio(foreground: Color, background: Color): Double =
        ColorUtils.calculateContrast(foreground.toArgb(), background.toArgb())

    fun meetsWcagAa(foreground: Color, background: Color, isLargeText: Boolean = false): Boolean {
        val minRatio = if (isLargeText) 3.0 else 4.5
        return contrastRatio(foreground, background) >= minRatio
    }
}
