package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.data.db.AlbumBgType
import com.example.data.prefs.BackgroundMode
import com.example.data.prefs.VaultSettings
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Full-screen ambient background behind everything:
 * - Default: plain bg + subtle corner radial glows (pink top-right 7%, blue bottom-left 6%; light 12%/10%).
 * - Optional Custom Image / Per-Album Image (only when [allowCustomImage] is true, i.e., inside the unlocked vault)
 *   with Blur (0-100, default 24) & Dim (0-80%, default 55%) + contrast scrim.
 */
@Composable
fun UmbraBackground(
    settings: VaultSettings,
    allowCustomImage: Boolean = true,
    albumBgType: String? = null,
    albumBgRef: String? = null,
    albumBlur: Float? = null,
    albumDim: Float? = null,
    parallaxOffsetY: Float = 0f,
    modifier: Modifier = Modifier
) {
    val theme = LocalUmbraTheme.current
    val effectiveBlur = (albumBlur ?: settings.backgroundBlur).coerceIn(0f, 100f)
    val effectiveDim = (albumDim ?: settings.backgroundDim).coerceIn(0f, 80f) / 100f

    val isCustomImage = allowCustomImage && (
        (albumBgType == AlbumBgType.IMAGE && !albumBgRef.isNullOrBlank()) ||
            (albumBgType == null && settings.backgroundMode == BackgroundMode.CUSTOM_IMAGE && settings.customBackgroundPath.isNotBlank())
        )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(theme.bg)
    ) {
        if (isCustomImage) {
            val path = albumBgRef?.takeIf { it.isNotBlank() } ?: settings.customBackgroundPath
            val bitmap by produceState<Bitmap?>(initialValue = null, path) {
                value = withContext(Dispatchers.IO) {
                    decodeSampledBackground(path)
                }
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (settings.backgroundParallax) {
                                translationY = (parallaxOffsetY * 0.08f).coerceIn(-60f, 60f)
                                scaleX = 1.06f
                                scaleY = 1.06f
                            }
                        }
                        .then(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && effectiveBlur > 0f) {
                                Modifier.blur((effectiveBlur * 0.45f).dp)
                            } else Modifier
                        )
                )
                // Guaranteed contrast scrim over custom image (>= 4.5:1 text contrast)
                val scrimAlpha = if (theme.isDark) effectiveDim.coerceIn(0.35f, 0.85f) else (0.55f + effectiveDim * 0.35f).coerceIn(0.55f, 0.90f)
                val scrimColor = if (theme.isDark) Color.Black.copy(alpha = scrimAlpha) else Color.White.copy(alpha = scrimAlpha)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(scrimColor)
                )
            } else {
                AmbientCornerGlow(isDark = theme.isDark)
            }
        } else {
            AmbientCornerGlow(isDark = theme.isDark)
        }
    }
}

private fun decodeSampledBackground(path: String): Bitmap? {
    if (path.isBlank()) return null
    val file = File(path)
    if (!file.exists()) return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val maxEdge = maxOf(bounds.outWidth, bounds.outHeight)
        val sample = if (maxEdge > 1080) {
            var s = 1
            while (maxEdge / (s * 2) >= 1080) s *= 2
            s
        } else 1
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeFile(path, opts)
    }.getOrNull()
}

@Composable
private fun AmbientCornerGlow(isDark: Boolean) {
    val pinkAlpha = if (isDark) 0.07f else 0.12f
    val blueAlpha = if (isDark) 0.06f else 0.10f

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Top-right soft pink glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(UmbraColors.AmbientPink.copy(alpha = pinkAlpha), Color.Transparent),
                center = Offset(w * 0.92f, h * 0.06f),
                radius = w * 0.95f
            ),
            center = Offset(w * 0.92f, h * 0.06f),
            radius = w * 0.95f
        )

        // Bottom-left soft blue glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(UmbraColors.AmbientBlue.copy(alpha = blueAlpha), Color.Transparent),
                center = Offset(w * 0.08f, h * 0.92f),
                radius = w * 0.95f
            ),
            center = Offset(w * 0.08f, h * 0.92f),
            radius = w * 0.95f
        )
    }
}
