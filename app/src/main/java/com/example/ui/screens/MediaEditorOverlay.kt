package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size as CoilSize
import com.example.data.db.MediaItem
import com.example.data.vault.EditFilter
import com.example.data.vault.VaultMediaKey
import com.example.data.vault.VaultThumbKey
import com.example.ui.components.AppChip
import com.example.ui.components.AppCircleButton
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.GlassSurface
import com.example.ui.components.LocalUmbraHaptics
import com.example.ui.components.OverlayFullscreen
import com.example.ui.components.PhIcon
import com.example.ui.components.UmbraIcons
import com.example.ui.components.UmbraSliderRow
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.UmbraTextStyles
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

enum class CropAspectPreset(val label: String, val ratio: Float?) {
    FREE("Free", null),
    ORIGINAL("Original", -1f),
    SQUARE("1:1", 1f),
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_16_9("16:9", 16f / 9f)
}

private enum class EditorTab(val label: String, val iconRes: Int) {
    ADJUST("Adjust", UmbraIcons.SlidersHorizontal),
    FILTERS("Filters", UmbraIcons.Sparkle),
    CROP("Crop", UmbraIcons.Crop)
}

private fun filterColorMatrixFor(
    brightness: Float,
    contrast: Float,
    saturation: Float,
    filter: EditFilter
): ColorFilter {
    val cm = ColorMatrix()
    cm.setToSaturation(saturation)
    val translate = brightness * 2.55f + (1f - contrast) * 128f
    val bc = ColorMatrix(
        floatArrayOf(
            contrast, 0f, 0f, 0f, translate,
            0f, contrast, 0f, 0f, translate,
            0f, 0f, contrast, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )
    )
    cm.timesAssign(bc)
    when (filter) {
        EditFilter.MONOCHROME -> cm.timesAssign(ColorMatrix().apply { setToSaturation(0f) })
        EditFilter.WARM_FILM -> cm.timesAssign(
            ColorMatrix(floatArrayOf(1.12f, 0f, 0f, 0f, 10f, 0f, 1.03f, 0f, 0f, 4f, 0f, 0f, 0.88f, 0f, -6f, 0f, 0f, 0f, 1f, 0f))
        )
        EditFilter.VIVID -> cm.timesAssign(
            ColorMatrix(floatArrayOf(1.15f, 0f, 0.1f, 0f, 0f, 0f, 1.15f, 0f, 0f, 4f, 0.08f, 0f, 1.25f, 0f, 12f, 0f, 0f, 0f, 1f, 0f))
        )
        EditFilter.MIDNIGHT -> cm.timesAssign(
            ColorMatrix(floatArrayOf(0.85f, 0f, 0f, 0f, -8f, 0f, 0.92f, 0f, 0f, -4f, 0f, 0f, 1.18f, 0f, 16f, 0f, 0f, 0f, 1f, 0f))
        )
        EditFilter.FADED -> cm.timesAssign(
            ColorMatrix(floatArrayOf(0.86f, 0f, 0f, 0f, 22f, 0f, 0.86f, 0f, 0f, 20f, 0f, 0f, 0.86f, 0f, 24f, 0f, 0f, 0f, 1f, 0f))
        )
        EditFilter.CRISP -> cm.timesAssign(
            ColorMatrix(floatArrayOf(1.22f, 0f, 0f, 0f, -18f, 0f, 1.22f, 0f, 0f, -18f, 0f, 0f, 1.22f, 0f, -18f, 0f, 0f, 0f, 1f, 0f))
        )
        EditFilter.NONE -> Unit
    }
    return ColorFilter.colorMatrix(cm)
}

@Composable
fun MediaEditorOverlay(
    item: MediaItem,
    thumbVersion: Int,
    onDismiss: () -> Unit,
    onSave: (
        rotation: Float,
        flipH: Boolean,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        filter: EditFilter,
        cropNormalized: RectF?,
        overwrite: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalUmbraHaptics.current
    val density = LocalDensity.current

    var activeTab by remember { mutableStateOf(EditorTab.ADJUST) }
    var rotation by remember { mutableFloatStateOf(0f) }
    var flipH by remember { mutableStateOf(false) }
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var saturation by remember { mutableFloatStateOf(1f) }
    var filter by remember { mutableStateOf(EditFilter.NONE) }

    var cropActive by remember { mutableStateOf(false) }
    var cropPreset by remember { mutableStateOf(CropAspectPreset.FREE) }
    var cropLeft by remember { mutableFloatStateOf(0f) }
    var cropTop by remember { mutableFloatStateOf(0f) }
    var cropRight by remember { mutableFloatStateOf(1f) }
    var cropBottom by remember { mutableFloatStateOf(1f) }
    var isSaving by remember { mutableStateOf(false) }

    val origRatio = remember(item.width, item.height, rotation) {
        val w = item.width.coerceAtLeast(1).toFloat()
        val h = item.height.coerceAtLeast(1).toFloat()
        if (rotation % 180f == 0f) w / h else h / w
    }

    fun targetRatioFor(preset: CropAspectPreset): Float? = when (preset) {
        CropAspectPreset.FREE -> null
        CropAspectPreset.ORIGINAL -> origRatio
        else -> preset.ratio
    }

    fun applyAspectPreset(preset: CropAspectPreset) {
        cropPreset = preset
        val targetRatio = targetRatioFor(preset) ?: run {
            cropLeft = 0.06f; cropTop = 0.06f; cropRight = 0.94f; cropBottom = 0.94f
            return
        }
        val relRatio = targetRatio / origRatio
        if (relRatio >= 1f) {
            val halfH = (0.9f / relRatio).coerceIn(0.15f, 0.95f) / 2f
            cropLeft = 0.05f
            cropRight = 0.95f
            cropTop = 0.5f - halfH
            cropBottom = 0.5f + halfH
        } else {
            val halfW = (0.9f * relRatio).coerceIn(0.15f, 0.95f) / 2f
            cropTop = 0.05f
            cropBottom = 0.95f
            cropLeft = 0.5f - halfW
            cropRight = 0.5f + halfW
        }
    }

    fun resetAllEdits() {
        haptics.tick()
        rotation = 0f
        flipH = false
        brightness = 0f
        contrast = 1f
        saturation = 1f
        filter = EditFilter.NONE
        cropActive = false
        cropPreset = CropAspectPreset.FREE
        cropLeft = 0f
        cropTop = 0f
        cropRight = 1f
        cropBottom = 1f
    }

    val previewColorFilter = remember(brightness, contrast, saturation, filter) {
        filterColorMatrixFor(brightness, contrast, saturation, filter)
    }

    val hasCustomCrop = cropLeft > 0.005f || cropTop > 0.005f || cropRight < 0.995f || cropBottom < 0.995f
    val hasAnyEdits = (rotation % 360f) != 0f ||
        flipH ||
        abs(brightness) > 0.5f ||
        abs(contrast - 1f) > 0.01f ||
        abs(saturation - 1f) > 0.01f ||
        filter != EditFilter.NONE ||
        hasCustomCrop

    val originalRequest = remember(item.id, thumbVersion, context) {
        ImageRequest.Builder(context)
            .data(VaultMediaKey(item = item, version = thumbVersion))
            .size(CoilSize.ORIGINAL)
            .precision(Precision.EXACT)
            .bitmapConfig(Bitmap.Config.ARGB_8888)
            .crossfade(false)
            .build()
    }

    OverlayFullscreen(
        key = "media_editor_${item.id}",
        onDismiss = { if (!isSaving) onDismiss() }
    ) {
        BackHandler(enabled = !isSaving) { onDismiss() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF060608))
                .statusBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Compact single-line Top Bar: Cancel | Reset (if edited) | Save copy & Overwrite
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassSurface(
                        shape = CircleShape,
                        overPhoto = true,
                        onClick = { if (!isSaving) onDismiss() }
                    ) {
                        Text(
                            text = "Cancel",
                            style = UmbraTextStyles.BodyM,
                            color = Color.White,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                        )
                    }

                    if (hasAnyEdits) {
                        AppCircleButton(
                            iconRes = UmbraIcons.ArrowCounterClockwise,
                            contentDescription = "Reset edits",
                            tint = Color.White,
                            containerColor = Color.White.copy(alpha = 0.14f),
                            size = 38.dp,
                            onClick = { if (!isSaving) resetAllEdits() }
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    GlassSurface(
                        shape = CircleShape,
                        overPhoto = true,
                        onClick = {
                            if (!isSaving) {
                                isSaving = true
                                val cropRect = if (hasCustomCrop) RectF(cropLeft, cropTop, cropRight, cropBottom) else null
                                onSave(rotation, flipH, brightness, contrast, saturation, filter, cropRect, false)
                            }
                        }
                    ) {
                        Text(
                            text = "Save copy",
                            style = UmbraTextStyles.BodyM,
                            color = Color.White,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                        )
                    }
                    AppSurface(
                        shape = CircleShape,
                        colorOverride = Color.White,
                        borderColorOverride = Color.White,
                        onClick = {
                            if (!isSaving) {
                                isSaving = true
                                val cropRect = if (hasCustomCrop) RectF(cropLeft, cropTop, cropRight, cropBottom) else null
                                onSave(rotation, flipH, brightness, contrast, saturation, filter, cropRect, true)
                            }
                        }
                    ) {
                        Text(
                            text = "Overwrite",
                            style = UmbraTextStyles.BodyM,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0A0A0C),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                        )
                    }
                }

                // Padded Canvas Viewport (corner handles stay strictly unclipped even at edges)
                val padDp = 14.dp
                val padPx = with(density) { padDp.toPx() }
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val availW = (maxWidth - padDp * 2).coerceAtLeast(100.dp)
                    val availH = (maxHeight - padDp * 2).coerceAtLeast(100.dp)
                    val boxRatio = availW / availH
                    val dispW = if (origRatio > boxRatio) availW else availH * origRatio
                    val dispH = if (origRatio > boxRatio) availW / origRatio else availH

                    Box(
                        modifier = Modifier.size(dispW + padDp * 2, dispH + padDp * 2),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = rememberAsyncImagePainter(model = originalRequest),
                            contentDescription = item.originalName,
                            contentScale = ContentScale.Fit,
                            colorFilter = previewColorFilter,
                            modifier = Modifier
                                .size(dispW, dispH)
                                .graphicsLayer {
                                    rotationZ = rotation
                                    scaleX = if (flipH) -1f else 1f
                                }
                        )

                        if (cropActive) {
                            var activeCorner by remember { mutableIntStateOf(-1) } // 0=TL,1=TR,2=BL,3=BR,4=MOVE
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(cropPreset, rotation) {
                                        detectDragGestures(
                                            onDragStart = { start ->
                                                val imgW = (size.width - padPx * 2f).coerceAtLeast(1f)
                                                val imgH = (size.height - padPx * 2f).coerceAtLeast(1f)
                                                val nx = (start.x - padPx) / imgW
                                                val ny = (start.y - padPx) / imgH
                                                val corners = listOf(
                                                    cropLeft to cropTop,
                                                    cropRight to cropTop,
                                                    cropLeft to cropBottom,
                                                    cropRight to cropBottom
                                                )
                                                activeCorner = corners.indexOfFirst { (cx, cy) ->
                                                    hypot(nx - cx, ny - cy) < 0.14f
                                                }
                                                if (activeCorner == -1 && nx in cropLeft..cropRight && ny in cropTop..cropBottom) {
                                                    activeCorner = 4
                                                }
                                                if (activeCorner != -1) haptics.tick()
                                            },
                                            onDragEnd = { activeCorner = -1 },
                                            onDragCancel = { activeCorner = -1 }
                                        ) { _, drag ->
                                            val imgW = (size.width - padPx * 2f).coerceAtLeast(1f)
                                            val imgH = (size.height - padPx * 2f).coerceAtLeast(1f)
                                            val dx = drag.x / imgW
                                            val dy = drag.y / imgH
                                            val minSpan = 0.15f

                                            if (activeCorner == 4) {
                                                val w = cropRight - cropLeft
                                                val h = cropBottom - cropTop
                                                val nl = (cropLeft + dx).coerceIn(0f, 1f - w)
                                                val nt = (cropTop + dy).coerceIn(0f, 1f - h)
                                                cropLeft = nl; cropRight = nl + w
                                                cropTop = nt; cropBottom = nt + h
                                                return@detectDragGestures
                                            }

                                            val targetRatio = targetRatioFor(cropPreset)
                                            if (targetRatio == null) {
                                                when (activeCorner) {
                                                    0 -> {
                                                        cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - minSpan)
                                                        cropTop = (cropTop + dy).coerceIn(0f, cropBottom - minSpan)
                                                    }
                                                    1 -> {
                                                        cropRight = (cropRight + dx).coerceIn(cropLeft + minSpan, 1f)
                                                        cropTop = (cropTop + dy).coerceIn(0f, cropBottom - minSpan)
                                                    }
                                                    2 -> {
                                                        cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - minSpan)
                                                        cropBottom = (cropBottom + dy).coerceIn(cropTop + minSpan, 1f)
                                                    }
                                                    3 -> {
                                                        cropRight = (cropRight + dx).coerceIn(cropLeft + minSpan, 1f)
                                                        cropBottom = (cropBottom + dy).coerceIn(cropTop + minSpan, 1f)
                                                    }
                                                }
                                            } else if (activeCorner in 0..3) {
                                                // Aspect-locked corner resize anchored at opposite corner
                                                val relRatio = (targetRatio / origRatio).coerceAtLeast(0.05f)
                                                val anchorX = if (activeCorner == 0 || activeCorner == 2) cropRight else cropLeft
                                                val anchorY = if (activeCorner == 0 || activeCorner == 1) cropBottom else cropTop
                                                val maxSpanX = if (activeCorner == 0 || activeCorner == 2) anchorX else 1f - anchorX
                                                val maxSpanY = if (activeCorner == 0 || activeCorner == 1) anchorY else 1f - anchorY
                                                val maxW = min(maxSpanX, maxSpanY * relRatio).coerceAtLeast(minSpan)
                                                val minW = min(maxW, maxOf(minSpan, minSpan * relRatio))

                                                val rawW = if (activeCorner == 0 || activeCorner == 2) {
                                                    anchorX - (cropLeft + dx)
                                                } else {
                                                    (cropRight + dx) - anchorX
                                                }
                                                val rawH = if (activeCorner == 0 || activeCorner == 1) {
                                                    anchorY - (cropTop + dy)
                                                } else {
                                                    (cropBottom + dy) - anchorY
                                                }
                                                val candW = if (abs(dx) >= abs(dy)) rawW else rawH * relRatio
                                                val newW = candW.coerceIn(minW, maxW)
                                                val newH = newW / relRatio

                                                when (activeCorner) {
                                                    0 -> { cropLeft = anchorX - newW; cropTop = anchorY - newH }
                                                    1 -> { cropRight = anchorX + newW; cropTop = anchorY - newH }
                                                    2 -> { cropLeft = anchorX - newW; cropBottom = anchorY + newH }
                                                    3 -> { cropRight = anchorX + newW; cropBottom = anchorY + newH }
                                                }
                                            }
                                        }
                                    }
                            ) {
                                val imgW = size.width - padPx * 2f
                                val imgH = size.height - padPx * 2f
                                val imgRight = padPx + imgW
                                val imgBottom = padPx + imgH
                                val l = padPx + cropLeft * imgW
                                val t = padPx + cropTop * imgH
                                val r = padPx + cropRight * imgW
                                val b = padPx + cropBottom * imgH

                                // Dim exterior strictly over the image bounds
                                drawRect(Color.Black.copy(alpha = 0.58f), Offset(padPx, padPx), Size(imgW, (t - padPx).coerceAtLeast(0f)))
                                drawRect(Color.Black.copy(alpha = 0.58f), Offset(padPx, b), Size(imgW, (imgBottom - b).coerceAtLeast(0f)))
                                drawRect(Color.Black.copy(alpha = 0.58f), Offset(padPx, t), Size((l - padPx).coerceAtLeast(0f), b - t))
                                drawRect(Color.Black.copy(alpha = 0.58f), Offset(r, t), Size((imgRight - r).coerceAtLeast(0f), b - t))

                                // Crisp border + 3x3 rule-of-thirds grid
                                drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(1.75.dp.toPx()))
                                val w3 = (r - l) / 3f
                                val h3 = (b - t) / 3f
                                drawLine(Color.White.copy(alpha = 0.35f), Offset(l + w3, t), Offset(l + w3, b), 1.dp.toPx())
                                drawLine(Color.White.copy(alpha = 0.35f), Offset(l + w3 * 2, t), Offset(l + w3 * 2, b), 1.dp.toPx())
                                drawLine(Color.White.copy(alpha = 0.35f), Offset(l, t + h3), Offset(r, t + h3), 1.dp.toPx())
                                drawLine(Color.White.copy(alpha = 0.35f), Offset(l, t + h3 * 2), Offset(r, t + h3 * 2), 1.dp.toPx())

                                // Reinforced corner brackets & unclipped grab dots
                                val bracketLen = min(20.dp.toPx(), min((r - l) * 0.28f, (b - t) * 0.28f))
                                val bracketStroke = 3.dp.toPx()
                                drawLine(Color.White, Offset(l, t), Offset(l + bracketLen, t), bracketStroke)
                                drawLine(Color.White, Offset(l, t), Offset(l, t + bracketLen), bracketStroke)
                                drawLine(Color.White, Offset(r - bracketLen, t), Offset(r, t), bracketStroke)
                                drawLine(Color.White, Offset(r, t), Offset(r, t + bracketLen), bracketStroke)
                                drawLine(Color.White, Offset(l, b), Offset(l + bracketLen, b), bracketStroke)
                                drawLine(Color.White, Offset(l, b - bracketLen), Offset(l, b), bracketStroke)
                                drawLine(Color.White, Offset(r - bracketLen, b), Offset(r, b), bracketStroke)
                                drawLine(Color.White, Offset(r, b - bracketLen), Offset(r, b), bracketStroke)

                                val rad = 7.dp.toPx()
                                listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach { pt ->
                                    drawCircle(Color.Black.copy(alpha = 0.4f), radius = rad + 1.5.dp.toPx(), center = pt)
                                    drawCircle(Color.White, radius = rad, center = pt)
                                }
                            }

                            if (item.width > 0 && item.height > 0) {
                                val rotW = if (rotation % 180f == 0f) item.width else item.height
                                val rotH = if (rotation % 180f == 0f) item.height else item.width
                                val outW = ((cropRight - cropLeft) * rotW).roundToInt().coerceAtLeast(1)
                                val outH = ((cropBottom - cropTop) * rotH).roundToInt().coerceAtLeast(1)
                                GlassSurface(
                                    shape = CircleShape,
                                    overPhoto = true,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 4.dp)
                                ) {
                                    Text(
                                        text = "$outW × $outH",
                                        style = UmbraTextStyles.NumeralsTabularM,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Tabbed Darkroom Dock (Adjust | Filters | Crop) so controls never clip or crowd preview
                AppSurface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    tone = AppSurfaceTone.OPAQUE_SHEET,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val theme = LocalUmbraTheme.current
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Segmented 3-Tab Pill Bar
                        AppSurface(
                            shape = CircleShape,
                            tone = AppSurfaceTone.RAISED,
                            showTopHighlight = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                EditorTab.entries.forEach { tab ->
                                    val selected = activeTab == tab
                                    AppSurface(
                                        shape = CircleShape,
                                        colorOverride = if (selected) theme.accent else Color.Transparent,
                                        borderColorOverride = Color.Transparent,
                                        showTopHighlight = false,
                                        onClick = {
                                            haptics.tick()
                                            activeTab = tab
                                            if (tab == EditorTab.CROP && !cropActive) {
                                                cropActive = true
                                                if (!hasCustomCrop) applyAspectPreset(CropAspectPreset.FREE)
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    ) {
                                        Row(
                                            modifier = Modifier.align(Alignment.Center),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            PhIcon(
                                                resId = tab.iconRes,
                                                contentDescription = null,
                                                tint = if (selected) theme.onAccent else theme.textSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = tab.label,
                                                style = UmbraTextStyles.BodyM,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (selected) theme.onAccent else theme.textSecondary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        when (activeTab) {
                            EditorTab.ADJUST -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    UmbraSliderRow(
                                        label = "Brightness",
                                        valueText = "${brightness.toInt()}",
                                        value = brightness,
                                        valueRange = -50f..50f,
                                        isModified = abs(brightness) > 0.5f,
                                        onReset = { brightness = 0f },
                                        onValueChange = { brightness = it }
                                    )
                                    UmbraSliderRow(
                                        label = "Contrast",
                                        valueText = String.format(Locale.US, "%.2fx", contrast),
                                        value = contrast,
                                        valueRange = 0.5f..1.8f,
                                        isModified = abs(contrast - 1f) > 0.01f,
                                        onReset = { contrast = 1f },
                                        onValueChange = { contrast = it }
                                    )
                                    UmbraSliderRow(
                                        label = "Saturation",
                                        valueText = String.format(Locale.US, "%.2fx", saturation),
                                        value = saturation,
                                        valueRange = 0f..2f,
                                        isModified = abs(saturation - 1f) > 0.01f,
                                        onReset = { saturation = 1f },
                                        onValueChange = { saturation = it }
                                    )
                                }
                            }

                            EditorTab.FILTERS -> {
                                LazyRow(
                                    contentPadding = PaddingValues(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(EditFilter.entries) { f ->
                                        val selected = f == filter
                                        val chipColorFilter = remember(f) {
                                            filterColorMatrixFor(0f, 1f, 1f, f)
                                        }
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable {
                                                    haptics.tick()
                                                    filter = f
                                                }
                                                .padding(2.dp)
                                        ) {
                                            Image(
                                                painter = rememberAsyncImagePainter(
                                                    model = VaultThumbKey(item = item, targetTierPx = 160, version = thumbVersion)
                                                ),
                                                contentDescription = f.label,
                                                contentScale = ContentScale.Crop,
                                                colorFilter = chipColorFilter,
                                                modifier = Modifier
                                                    .size(64.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(theme.surfaceRaised)
                                                    .border(
                                                        width = if (selected) 2.5.dp else 1.dp,
                                                        color = if (selected) theme.accent else theme.hairline,
                                                        shape = RoundedCornerShape(14.dp)
                                                    )
                                            )
                                            Text(
                                                text = f.label,
                                                fontFamily = SoraFontFamily,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                fontSize = 11.sp,
                                                color = if (selected) theme.textPrimary else theme.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            EditorTab.CROP -> {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AppCircleButton(
                                            iconRes = UmbraIcons.ArrowCounterClockwise,
                                            contentDescription = "Rotate 90° left",
                                            onClick = {
                                                haptics.tick()
                                                rotation = (rotation + 270f) % 360f
                                            }
                                        )
                                        AppCircleButton(
                                            iconRes = UmbraIcons.ArrowClockwise,
                                            contentDescription = "Rotate 90° right",
                                            onClick = {
                                                haptics.tick()
                                                rotation = (rotation + 90f) % 360f
                                            }
                                        )
                                        AppCircleButton(
                                            iconRes = UmbraIcons.FlipHorizontal,
                                            contentDescription = "Flip Horizontal",
                                            containerColor = if (flipH) theme.accent else null,
                                            tint = if (flipH) theme.onAccent else theme.textPrimary,
                                            onClick = {
                                                haptics.tick()
                                                flipH = !flipH
                                            }
                                        )
                                        AppChip(
                                            label = if (cropActive) "Crop on" else "Crop frame",
                                            selected = cropActive,
                                            leadingIconRes = UmbraIcons.Crop,
                                            onClick = {
                                                haptics.tick()
                                                cropActive = !cropActive
                                                if (cropActive && !hasCustomCrop) applyAspectPreset(CropAspectPreset.FREE)
                                            }
                                        )
                                        if (hasCustomCrop) {
                                            AppChip(
                                                label = "Reset",
                                                selected = false,
                                                onClick = {
                                                    cropLeft = 0f; cropTop = 0f; cropRight = 1f; cropBottom = 1f
                                                    cropPreset = CropAspectPreset.FREE
                                                }
                                            )
                                        }
                                    }

                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(CropAspectPreset.entries) { preset ->
                                            AppChip(
                                                label = preset.label,
                                                selected = cropActive && preset == cropPreset,
                                                onClick = {
                                                    haptics.tick()
                                                    cropActive = true
                                                    applyAspectPreset(preset)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isSaving) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
        }
    }
}
