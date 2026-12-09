package com.example.ui.screens

import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.data.db.MediaItem
import com.example.data.vault.EditFilter
import com.example.data.vault.VaultMediaKey
import com.example.ui.components.AppChip
import com.example.ui.components.AppCircleButton
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.GlassSurface
import com.example.ui.components.OverlayFullscreen
import com.example.ui.components.UmbraIcons
import com.example.ui.components.UmbraSliderRow
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraTextStyles
import java.util.Locale
import kotlin.math.hypot

enum class CropAspectPreset(val label: String, val ratio: Float?) {
    FREE("Free", null),
    ORIGINAL("Original", -1f),
    SQUARE("1:1", 1f),
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_16_9("16:9", 16f / 9f)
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

    fun applyAspectPreset(preset: CropAspectPreset) {
        cropPreset = preset
        val targetRatio = when (preset) {
            CropAspectPreset.FREE -> {
                cropLeft = 0.08f; cropTop = 0.08f; cropRight = 0.92f; cropBottom = 0.92f
                return
            }
            CropAspectPreset.ORIGINAL -> {
                val baseW = item.width.coerceAtLeast(1).toFloat()
                val baseH = item.height.coerceAtLeast(1).toFloat()
                if (rotation % 180f == 0f) baseW / baseH else baseH / baseW
            }
            else -> preset.ratio ?: 1f
        }
        val origRatio = run {
            val w = item.width.coerceAtLeast(1).toFloat()
            val h = item.height.coerceAtLeast(1).toFloat()
            if (rotation % 180f == 0f) w / h else h / w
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

    val previewColorFilter = remember(brightness, contrast, saturation, filter) {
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
        ColorFilter.colorMatrix(cm)
    }

    val hasCustomCrop = cropLeft > 0.005f || cropTop > 0.005f || cropRight < 0.995f || cropBottom < 0.995f

    OverlayFullscreen(
        key = "media_editor_${item.id}",
        onDismiss = { if (!isSaving) onDismiss() }
    ) {
        BackHandler(enabled = !isSaving) { onDismiss() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(enabled = !isSaving, onClick = onDismiss) {
                        Text("Cancel", color = Color.White)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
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
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                            )
                        }
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val imgRatio = remember(item.width, item.height, rotation) {
                        val w = item.width.coerceAtLeast(1).toFloat()
                        val h = item.height.coerceAtLeast(1).toFloat()
                        if (rotation % 180f == 0f) w / h else h / w
                    }
                    val boxRatio = maxWidth / maxHeight.coerceAtLeast(1.dp)
                    val dispW = if (imgRatio > boxRatio) maxWidth else maxHeight * imgRatio
                    val dispH = if (imgRatio > boxRatio) maxWidth / imgRatio else maxHeight

                    Box(
                        modifier = Modifier.size(dispW, dispH),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = rememberAsyncImagePainter(model = VaultMediaKey(item = item, version = thumbVersion)),
                            contentDescription = item.originalName,
                            contentScale = ContentScale.Fit,
                            colorFilter = previewColorFilter,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    rotationZ = rotation
                                    scaleX = if (flipH) -1f else 1f
                                }
                        )

                        if (cropActive) {
                            var activeCorner by remember { mutableStateOf(-1) } // 0=TL,1=TR,2=BL,3=BR,4=MOVE
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(cropPreset) {
                                        detectDragGestures(
                                            onDragStart = { start ->
                                                val nx = start.x / size.width
                                                val ny = start.y / size.height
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
                                            },
                                            onDragEnd = { activeCorner = -1 },
                                            onDragCancel = { activeCorner = -1 }
                                        ) { _, drag ->
                                            val dx = drag.x / size.width
                                            val dy = drag.y / size.height
                                            val minSpan = 0.15f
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
                                                4 -> {
                                                    val w = cropRight - cropLeft
                                                    val h = cropBottom - cropTop
                                                    val nl = (cropLeft + dx).coerceIn(0f, 1f - w)
                                                    val nt = (cropTop + dy).coerceIn(0f, 1f - h)
                                                    cropLeft = nl; cropRight = nl + w
                                                    cropTop = nt; cropBottom = nt + h
                                                }
                                            }
                                        }
                                    }
                            ) {
                                val l = cropLeft * size.width
                                val t = cropTop * size.height
                                val r = cropRight * size.width
                                val b = cropBottom * size.height
                                // Dim exterior
                                drawRect(Color.Black.copy(alpha = 0.55f), Offset.Zero, Size(size.width, t))
                                drawRect(Color.Black.copy(alpha = 0.55f), Offset(0f, b), Size(size.width, size.height - b))
                                drawRect(Color.Black.copy(alpha = 0.55f), Offset(0f, t), Size(l, b - t))
                                drawRect(Color.Black.copy(alpha = 0.55f), Offset(r, t), Size(size.width - r, b - t))
                                // Border + 3x3 rule of thirds
                                drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(2.dp.toPx()))
                                val w3 = (r - l) / 3f
                                val h3 = (b - t) / 3f
                                drawLine(Color.White.copy(alpha = 0.35f), Offset(l + w3, t), Offset(l + w3, b), 1.dp.toPx())
                                drawLine(Color.White.copy(alpha = 0.35f), Offset(l + w3 * 2, t), Offset(l + w3 * 2, b), 1.dp.toPx())
                                drawLine(Color.White.copy(alpha = 0.35f), Offset(l, t + h3), Offset(r, t + h3), 1.dp.toPx())
                                drawLine(Color.White.copy(alpha = 0.35f), Offset(l, t + h3 * 2), Offset(r, t + h3 * 2), 1.dp.toPx())
                                // Corner handles
                                val rad = 7.dp.toPx()
                                listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach { pt ->
                                    drawCircle(Color.White, radius = rad, center = pt)
                                }
                            }
                        }
                    }
                }

                AppSurface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    tone = AppSurfaceTone.OPAQUE_SHEET,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val theme = LocalUmbraTheme.current
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppCircleButton(
                                iconRes = UmbraIcons.ArrowClockwise,
                                contentDescription = "Rotate 90",
                                onClick = { rotation = (rotation + 90f) % 360f }
                            )
                            AppCircleButton(
                                iconRes = UmbraIcons.FlipHorizontal,
                                contentDescription = "Flip Horizontal",
                                onClick = { flipH = !flipH }
                            )
                            AppCircleButton(
                                iconRes = UmbraIcons.Crop,
                                contentDescription = "Crop",
                                containerColor = if (cropActive) theme.accent else null,
                                tint = if (cropActive) theme.onAccent else theme.textPrimary,
                                onClick = {
                                    cropActive = !cropActive
                                    if (cropActive && !hasCustomCrop) applyAspectPreset(CropAspectPreset.FREE)
                                }
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(EditFilter.entries) { f ->
                                    AppChip(
                                        label = f.label,
                                        selected = f == filter,
                                        onClick = { filter = f }
                                    )
                                }
                            }
                        }
                        if (cropActive) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(CropAspectPreset.entries) { preset ->
                                    AppChip(
                                        label = preset.label,
                                        selected = preset == cropPreset,
                                        onClick = { applyAspectPreset(preset) }
                                    )
                                }
                            }
                        }
                        UmbraSliderRow(
                            label = "Brightness",
                            valueText = "${brightness.toInt()}",
                            value = brightness,
                            valueRange = -50f..50f,
                            onValueChange = { brightness = it }
                        )
                        UmbraSliderRow(
                            label = "Contrast",
                            valueText = String.format(Locale.US, "%.2fx", contrast),
                            value = contrast,
                            valueRange = 0.5f..1.8f,
                            onValueChange = { contrast = it }
                        )
                        UmbraSliderRow(
                            label = "Saturation",
                            valueText = String.format(Locale.US, "%.2fx", saturation),
                            value = saturation,
                            valueRange = 0f..2f,
                            onValueChange = { saturation = it }
                        )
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
