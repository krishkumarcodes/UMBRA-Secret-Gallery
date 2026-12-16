package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.db.MediaItem
import com.example.data.vault.EditFilter
import com.example.data.vault.EditorColorMath
import com.example.data.vault.OriginalImageDecoder
import com.example.data.vault.VaultStorageManager
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.GlassSurface
import com.example.ui.components.LocalUmbraHaptics
import com.example.ui.components.OverlayBottomSheet
import com.example.ui.components.OverlayDialog
import com.example.ui.components.PhIcon
import com.example.ui.components.UmbraIcons
import com.example.ui.theme.InstrumentSerifFamily
import com.example.ui.theme.InterTightFontFamily
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

enum class CropAspectPreset(val label: String, val ratio: Float?) {
    FREE("Free", null),
    ORIGINAL("Original", -1f),
    SQUARE("1:1", 1f),
    RATIO_4_5("4:5", 4f / 5f),
    RATIO_3_4("3:4", 3f / 4f),
    RATIO_9_16("9:16", 9f / 16f),
    RATIO_16_9("16:9", 16f / 9f)
}

private enum class EditorTool(val label: String, @DrawableRes val iconRes: Int) {
    CROP("Crop", UmbraIcons.Crop),
    ADJUST("Adjust", UmbraIcons.SlidersHorizontal),
    FILTERS("Filters", UmbraIcons.MagicWand),
    ROTATE("Rotate", UmbraIcons.ArrowClockwise)
}

/**
 * Full-screen darkroom photo editor v7:
 * - Opaque black, edge-to-edge, top 56dp bar (X, Instrument Serif "Edit", white pill "Save")
 * - Flexible weight(1f) canvas with 16dp padding and Hold-to-compare ("Original" chip)
 * - Fixed 140dp tool panel (120dp on <700dp screens)
 * - 64dp circular dock (Crop, Adjust, Filters, Rotate) + separate 64dp round Reset button
 * - Save bottom sheet ("Save as copy" recommended & "Overwrite original")
 * - Real-time GPU preview on 1440px working copy, full-resolution save off main thread
 */
@Composable
fun MediaEditorOverlay(
    item: MediaItem,
    storage: VaultStorageManager,
    thumbVersion: Int,
    onDismiss: () -> Unit,
    onSave: (
        rotation: Float,
        flipH: Boolean,
        flipV: Boolean,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        filter: EditFilter,
        filterIntensity: Float,
        cropNormalized: RectF?,
        overwrite: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val theme = LocalUmbraTheme.current
    val haptics = LocalUmbraHaptics.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val isCompactScreen = configuration.screenHeightDp < 700

    // Decode 1440px original working copy + 200px filter thumbnail off the main thread
    var workingBitmap by remember(item.id, thumbVersion) { mutableStateOf<Bitmap?>(null) }
    var filterThumbBitmap by remember(item.id, thumbVersion) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.id, thumbVersion) {
        val loaded = OriginalImageDecoder.decodeEditorWorkingBitmap(
            context = context,
            storage = storage,
            item = item,
            maxLongEdgePx = 1440
        )
        if (loaded != null) {
            val smallThumb = withContext(Dispatchers.Default) {
                val maxEdge = maxOf(loaded.width, loaded.height).coerceAtLeast(1)
                val ratio = (200f / maxEdge).coerceAtMost(1f)
                val tw = (loaded.width * ratio).roundToInt().coerceAtLeast(1)
                val th = (loaded.height * ratio).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(loaded, tw, th, true)
            }
            workingBitmap?.let { if (!it.isRecycled && it !== loaded) it.recycle() }
            filterThumbBitmap?.let { if (!it.isRecycled && it !== smallThumb) it.recycle() }
            workingBitmap = loaded
            filterThumbBitmap = smallThumb
        }
    }

    DisposableEffect(item.id, thumbVersion) {
        onDispose {
            filterThumbBitmap?.let { if (!it.isRecycled) it.recycle() }
            filterThumbBitmap = null
            workingBitmap?.let { if (!it.isRecycled) it.recycle() }
            workingBitmap = null
        }
    }

    var activeTool by remember { mutableStateOf(EditorTool.ADJUST) }
    var rotation by remember { mutableFloatStateOf(0f) }
    var flipH by remember { mutableStateOf(false) }
    var flipV by remember { mutableStateOf(false) }
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(0f) }
    var saturation by remember { mutableFloatStateOf(0f) }
    var filter by remember { mutableStateOf(EditFilter.NONE) }
    var filterIntensity by remember { mutableFloatStateOf(1f) }

    var cropPreset by remember { mutableStateOf(CropAspectPreset.FREE) }
    var cropLeft by remember { mutableFloatStateOf(0f) }
    var cropTop by remember { mutableFloatStateOf(0f) }
    var cropRight by remember { mutableFloatStateOf(1f) }
    var cropBottom by remember { mutableFloatStateOf(1f) }

    var isComparingOriginal by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }
    var showSaveSheet by remember { mutableStateOf(false) }

    val bmpW = workingBitmap?.takeIf { !it.isRecycled }?.width ?: item.width.coerceAtLeast(1)
    val bmpH = workingBitmap?.takeIf { !it.isRecycled }?.height ?: item.height.coerceAtLeast(1)
    val naturalRatio = bmpW.toFloat() / bmpH.toFloat().coerceAtLeast(1f)
    val isSideways = ((rotation.roundToInt() % 180) + 180) % 180 == 90
    val origRatio = remember(naturalRatio, isSideways) {
        if (isSideways) (1f / naturalRatio.coerceAtLeast(0.05f)) else naturalRatio
    }

    fun targetRatioFor(preset: CropAspectPreset): Float? = when (preset) {
        CropAspectPreset.FREE -> null
        CropAspectPreset.ORIGINAL -> origRatio
        else -> preset.ratio
    }

    fun applyAspectPreset(preset: CropAspectPreset) {
        cropPreset = preset
        val targetRatio = targetRatioFor(preset) ?: run {
            cropLeft = 0f; cropTop = 0f; cropRight = 1f; cropBottom = 1f
            return
        }
        val relRatio = (targetRatio / origRatio).coerceAtLeast(0.05f)
        if (relRatio >= 1f) {
            val halfH = (0.94f / relRatio).coerceIn(0.15f, 0.96f) / 2f
            cropLeft = 0.03f
            cropRight = 0.97f
            cropTop = 0.5f - halfH
            cropBottom = 0.5f + halfH
        } else {
            val halfW = (0.94f * relRatio).coerceIn(0.15f, 0.96f) / 2f
            cropTop = 0.03f
            cropBottom = 0.97f
            cropLeft = 0.5f - halfW
            cropRight = 0.5f + halfW
        }
    }

    fun resetAllEdits() {
        haptics.confirm()
        rotation = 0f
        flipH = false
        flipV = false
        brightness = 0f
        contrast = 0f
        saturation = 0f
        filter = EditFilter.NONE
        filterIntensity = 1f
        cropPreset = CropAspectPreset.FREE
        cropLeft = 0f
        cropTop = 0f
        cropRight = 1f
        cropBottom = 1f
    }

    val hasCustomCrop = cropLeft > 0.005f || cropTop > 0.005f || cropRight < 0.995f || cropBottom < 0.995f
    val normalizedRotation = ((rotation % 360f) + 360f) % 360f
    val hasAnyEdits = normalizedRotation > 0.1f ||
        flipH ||
        flipV ||
        abs(brightness) > 0.5f ||
        abs(contrast) > 0.5f ||
        abs(saturation) > 0.5f ||
        (filter != EditFilter.NONE && filterIntensity > 0.01f) ||
        hasCustomCrop

    fun requestClose() {
        if (isSaving) return
        if (hasAnyEdits) {
            showDiscardDialog = true
        } else {
            onDismiss()
        }
    }

    BackHandler(enabled = !isSaving && !showDiscardDialog && !showResetConfirmDialog && !showSaveSheet) {
        requestClose()
    }

    val previewColorFilter = remember(brightness, contrast, saturation, filter, filterIntensity) {
        val arr = EditorColorMath.buildColorMatrixArray(
            brightnessSlider = brightness,
            contrastSlider = contrast,
            saturationSlider = saturation,
            filter = filter,
            filterIntensity = filterIntensity
        )
        ColorFilter.colorMatrix(ColorMatrix(arr))
    }

    val panelHeightDp = if (isCompactScreen) 120.dp else 140.dp
    // Darkroom dock stays always-dark over the black editor canvas regardless of Obsidian/Porcelain theme
    val dockFill = Color(0xFF16161B).copy(alpha = 0.94f)
    val dockBorderBrush = remember {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f)))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(20f)
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Top bar (56dp): X on left, centered Instrument Serif "Edit" (28sp), white pill "Save" on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .height(56.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f), CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .clickable(enabled = !isSaving) { requestClose() }
                        .testTag("editor_close_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    PhIcon(
                        resId = UmbraIcons.Close,
                        contentDescription = "Close editor",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Text(
                    text = "Edit",
                    fontFamily = InstrumentSerifFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 28.sp,
                    lineHeight = 32.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(40.dp)
                        .clip(CircleShape)
                        .background(Color.White, CircleShape)
                        .clickable(enabled = !isSaving) { showSaveSheet = true }
                        .padding(horizontal = 18.dp)
                        .testTag("editor_save_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Save",
                        fontFamily = InterTightFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = Color(0xFF0A0A0C),
                        maxLines = 1
                    )
                }
            }

            val cornerHandlePadDp = 12.dp
            val cornerHandlePadPx = with(density) { cornerHandlePadDp.toPx() }

            val editorCanvas: @Composable (Modifier) -> Unit = { canvasMod ->
                BoxWithConstraints(
                    modifier = canvasMod
                        .padding(16.dp)
                        .pointerInput(activeTool, isSaving) {
                            if (activeTool != EditorTool.CROP && !isSaving) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    isComparingOriginal = true
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (event.changes.none { it.pressed }) {
                                            isComparingOriginal = false
                                            break
                                        }
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                val activeRatio = if (isComparingOriginal) naturalRatio else origRatio
                val availW = (maxWidth - cornerHandlePadDp * 2).coerceAtLeast(80.dp)
                val availH = (maxHeight - cornerHandlePadDp * 2).coerceAtLeast(80.dp)
                val boxRatio = availW / availH
                val dispW = if (activeRatio > boxRatio) availW else availH * activeRatio
                val dispH = if (activeRatio > boxRatio) availW / activeRatio else availH

                val unrotW = if (!isComparingOriginal && isSideways) dispH else dispW
                val unrotH = if (!isComparingOriginal && isSideways) dispW else dispH

                val currentBmp = workingBitmap?.takeIf { !it.isRecycled }
                if (currentBmp != null) {
                    Box(
                        modifier = Modifier.size(dispW + cornerHandlePadDp * 2, dispH + cornerHandlePadDp * 2),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = currentBmp.asImageBitmap(),
                            contentDescription = item.originalName,
                            contentScale = ContentScale.Fit,
                            filterQuality = FilterQuality.High,
                            colorFilter = if (isComparingOriginal) null else previewColorFilter,
                            modifier = Modifier
                                .requiredSize(unrotW, unrotH)
                                .graphicsLayer {
                                    if (!isComparingOriginal) {
                                        rotationZ = rotation
                                        scaleX = if (flipH) -1f else 1f
                                        scaleY = if (flipV) -1f else 1f
                                    }
                                }
                        )

                        if (activeTool == EditorTool.CROP && !isComparingOriginal) {
                            var activeCorner by remember { mutableIntStateOf(-1) } // 0=TL,1=TR,2=BL,3=BR,4=MOVE
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(cropPreset, rotation, origRatio) {
                                        val handleHitPx = with(density) { 24.dp.toPx() }
                                        detectDragGestures(
                                            onDragStart = { start ->
                                                val imgW = (size.width - cornerHandlePadPx * 2f).coerceAtLeast(1f)
                                                val imgH = (size.height - cornerHandlePadPx * 2f).coerceAtLeast(1f)
                                                val lPx = cornerHandlePadPx + cropLeft * imgW
                                                val tPx = cornerHandlePadPx + cropTop * imgH
                                                val rPx = cornerHandlePadPx + cropRight * imgW
                                                val bPx = cornerHandlePadPx + cropBottom * imgH
                                                val corners = listOf(
                                                    lPx to tPx,
                                                    rPx to tPx,
                                                    lPx to bPx,
                                                    rPx to bPx
                                                )
                                                activeCorner = corners.indexOfFirst { (cx, cy) ->
                                                    hypot(start.x - cx, start.y - cy) <= handleHitPx
                                                }
                                                if (activeCorner == -1 && start.x in lPx..rPx && start.y in tPx..bPx) {
                                                    activeCorner = 4
                                                }
                                                if (activeCorner != -1) haptics.tick()
                                            },
                                            onDragEnd = { activeCorner = -1 },
                                            onDragCancel = { activeCorner = -1 }
                                        ) { _, drag ->
                                            val imgW = (size.width - cornerHandlePadPx * 2f).coerceAtLeast(1f)
                                            val imgH = (size.height - cornerHandlePadPx * 2f).coerceAtLeast(1f)
                                            val dx = drag.x / imgW
                                            val dy = drag.y / imgH
                                            val minSpan = 0.14f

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
                                val imgW = size.width - cornerHandlePadPx * 2f
                                val imgH = size.height - cornerHandlePadPx * 2f
                                val imgRight = cornerHandlePadPx + imgW
                                val imgBottom = cornerHandlePadPx + imgH
                                val l = cornerHandlePadPx + cropLeft * imgW
                                val t = cornerHandlePadPx + cropTop * imgH
                                val r = cornerHandlePadPx + cropRight * imgW
                                val b = cornerHandlePadPx + cropBottom * imgH

                                // Dim outside crop frame
                                drawRect(
                                    Color.Black.copy(alpha = 0.62f),
                                    Offset(cornerHandlePadPx, cornerHandlePadPx),
                                    Size(imgW, (t - cornerHandlePadPx).coerceAtLeast(0f))
                                )
                                drawRect(
                                    Color.Black.copy(alpha = 0.62f),
                                    Offset(cornerHandlePadPx, b),
                                    Size(imgW, (imgBottom - b).coerceAtLeast(0f))
                                )
                                drawRect(
                                    Color.Black.copy(alpha = 0.62f),
                                    Offset(cornerHandlePadPx, t),
                                    Size((l - cornerHandlePadPx).coerceAtLeast(0f), b - t)
                                )
                                drawRect(
                                    Color.Black.copy(alpha = 0.62f),
                                    Offset(r, t),
                                    Size((imgRight - r).coerceAtLeast(0f), b - t)
                                )

                                // Rule of thirds + border
                                drawRect(Color.White.copy(alpha = 0.85f), Offset(l, t), Size(r - l, b - t), style = Stroke(1.25.dp.toPx()))
                                val w3 = (r - l) / 3f
                                val h3 = (b - t) / 3f
                                drawLine(Color.White.copy(alpha = 0.35f), Offset(l + w3, t), Offset(l + w3, b), 1.dp.toPx())
                                drawLine(Color.White.copy(alpha = 0.35f), Offset(l + w3 * 2, t), Offset(l + w3 * 2, b), 1.dp.toPx())
                                drawLine(Color.White.copy(alpha = 0.35f), Offset(l, t + h3), Offset(r, t + h3), 1.dp.toPx())
                                drawLine(Color.White.copy(alpha = 0.35f), Offset(l, t + h3 * 2), Offset(r, t + h3 * 2), 1.dp.toPx())

                                // Rounded 2dp white corner handles
                                val handleLen = min(20.dp.toPx(), min((r - l) * 0.28f, (b - t) * 0.28f))
                                val cornerR = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                val thick = 3.5.dp.toPx()
                                // Top-Left
                                drawRoundRect(Color.White, Offset(l - thick / 2f, t - thick / 2f), Size(handleLen, thick), cornerR)
                                drawRoundRect(Color.White, Offset(l - thick / 2f, t - thick / 2f), Size(thick, handleLen), cornerR)
                                // Top-Right
                                drawRoundRect(Color.White, Offset(r - handleLen + thick / 2f, t - thick / 2f), Size(handleLen, thick), cornerR)
                                drawRoundRect(Color.White, Offset(r - thick / 2f, t - thick / 2f), Size(thick, handleLen), cornerR)
                                // Bottom-Left
                                drawRoundRect(Color.White, Offset(l - thick / 2f, b - thick / 2f), Size(handleLen, thick), cornerR)
                                drawRoundRect(Color.White, Offset(l - thick / 2f, b - handleLen + thick / 2f), Size(thick, handleLen), cornerR)
                                // Bottom-Right
                                drawRoundRect(Color.White, Offset(r - handleLen + thick / 2f, b - thick / 2f), Size(handleLen, thick), cornerR)
                                drawRoundRect(Color.White, Offset(r - thick / 2f, b - handleLen + thick / 2f), Size(thick, handleLen), cornerR)
                            }
                        }
                    }
                } else {
                    CircularProgressIndicator(color = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(28.dp))
                }

                // Crop dimension badge in Sora
                if (activeTool == EditorTool.CROP && hasCustomCrop && !isComparingOriginal && item.width > 0 && item.height > 0) {
                    val rotW = if (isSideways) item.height else item.width
                    val rotH = if (isSideways) item.width else item.height
                    val outW = ((cropRight - cropLeft) * rotW).roundToInt().coerceAtLeast(1)
                    val outH = ((cropBottom - cropTop) * rotH).roundToInt().coerceAtLeast(1)
                    GlassSurface(
                        shape = CircleShape,
                        overPhoto = true,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 2.dp)
                    ) {
                        Text(
                            text = "$outW × $outH",
                            style = UmbraTextStyles.NumeralsTabularM,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Hold-to-compare Caption chip
                androidx.compose.animation.AnimatedVisibility(
                    visible = isComparingOriginal,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.72f), CircleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "Original",
                            style = UmbraTextStyles.Caption,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                    }
                }
            }
            }

            val toolPanel: @Composable (Modifier) -> Unit = { panelMod ->
                Box(
                    modifier = panelMod,
                    contentAlignment = Alignment.Center
                ) {
                    when (activeTool) {
                        EditorTool.CROP -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(CropAspectPreset.entries) { preset ->
                                        val selected = preset == cropPreset
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(CircleShape)
                                                .clickable {
                                                    haptics.tick()
                                                    applyAspectPreset(preset)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .height(34.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (selected) Color.White else Color.White.copy(alpha = 0.12f),
                                                        CircleShape
                                                    )
                                                    .padding(horizontal = 14.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = preset.label,
                                                    fontFamily = if (preset.ratio != null && preset.ratio > 0f) SoraFontFamily else InterTightFontFamily,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                    fontSize = 13.sp,
                                                    color = if (selected) Color(0xFF0A0A0C) else Color.White,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(if (isCompactScreen) 8.dp else 12.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SmallEditorCircleAction(
                                        iconRes = UmbraIcons.ArrowClockwise,
                                        contentDescription = "Rotate 90 degrees",
                                        active = false,
                                        onClick = {
                                            haptics.tick()
                                            rotation = (rotation + 90f) % 360f
                                        }
                                    )
                                    SmallEditorCircleAction(
                                        iconRes = UmbraIcons.FlipHorizontal,
                                        contentDescription = "Flip horizontal",
                                        active = flipH,
                                        onClick = {
                                            haptics.tick()
                                            flipH = !flipH
                                        }
                                    )
                                    if (hasCustomCrop) {
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(CircleShape)
                                                .clickable {
                                                    haptics.tick()
                                                    cropLeft = 0f; cropTop = 0f; cropRight = 1f; cropBottom = 1f
                                                    cropPreset = CropAspectPreset.FREE
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .height(36.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.12f), CircleShape)
                                                    .padding(horizontal = 12.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "Reset crop",
                                                    style = UmbraTextStyles.Caption,
                                                    color = Color.White.copy(alpha = 0.85f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                    EditorTool.ADJUST -> {
                        val rowHeight = if (isCompactScreen) 38.dp else 44.dp
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(if (isCompactScreen) 2.dp else 4.dp)
                        ) {
                            EditorCenteredSliderRow(
                                label = "Brightness",
                                value = brightness,
                                valueRange = -100f..100f,
                                rowHeight = rowHeight,
                                onValueChange = { brightness = it },
                                onReset = { brightness = 0f }
                            )
                            EditorCenteredSliderRow(
                                label = "Contrast",
                                value = contrast,
                                valueRange = -100f..100f,
                                rowHeight = rowHeight,
                                onValueChange = { contrast = it },
                                onReset = { contrast = 0f }
                            )
                            EditorCenteredSliderRow(
                                label = "Saturation",
                                value = saturation,
                                valueRange = -100f..100f,
                                rowHeight = rowHeight,
                                onValueChange = { saturation = it },
                                onReset = { saturation = 0f }
                            )
                        }
                    }

                    EditorTool.FILTERS -> {
                        val thumbBmp = filterThumbBitmap?.takeIf { !it.isRecycled }
                        val showIntensity = filter != EditFilter.NONE
                        val squircleSize = when {
                            isCompactScreen && showIntensity -> 56.dp
                            isCompactScreen -> 68.dp
                            showIntensity -> 68.dp
                            else -> 72.dp
                        }
                        val squircleShape = RoundedCornerShape(20.dp)
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center
                        ) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(EditFilter.entries, key = { it.name }) { preset ->
                                    val selected = preset == filter
                                    val chipFilter = remember(preset) {
                                        val arr = EditorColorMath.buildColorMatrixArray(
                                            brightnessSlider = 0f,
                                            contrastSlider = 0f,
                                            saturationSlider = 0f,
                                            filter = preset,
                                            filterIntensity = 1f
                                        )
                                        ColorFilter.colorMatrix(ColorMatrix(arr))
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(20.dp))
                                            .clickable {
                                                haptics.tick()
                                                if (filter != preset) {
                                                    filter = preset
                                                    if (preset != EditFilter.NONE && filterIntensity <= 0.01f) {
                                                        filterIntensity = 1f
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 2.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(squircleSize)
                                                .clip(squircleShape)
                                                .background(Color(0xFF141418), squircleShape)
                                                .border(
                                                    width = if (selected) 2.dp else 1.dp,
                                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.14f),
                                                    shape = squircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (thumbBmp != null) {
                                                Image(
                                                    bitmap = thumbBmp.asImageBitmap(),
                                                    contentDescription = preset.label,
                                                    contentScale = ContentScale.Crop,
                                                    colorFilter = chipFilter,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                        Text(
                                            text = preset.label,
                                            style = UmbraTextStyles.Caption,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (showIntensity) {
                                Spacer(modifier = Modifier.height(if (isCompactScreen) 2.dp else 4.dp))
                                EditorLinearIntensityRow(
                                    intensity = filterIntensity,
                                    onIntensityChange = { filterIntensity = it },
                                    rowHeight = if (isCompactScreen) 38.dp else 44.dp,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }

                    EditorTool.ROTATE -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RotateActionButton(
                                iconRes = UmbraIcons.ArrowCounterClockwise,
                                label = "Left 90°",
                                active = false,
                                onClick = {
                                    haptics.tick()
                                    rotation = (rotation + 270f) % 360f
                                }
                            )
                            RotateActionButton(
                                iconRes = UmbraIcons.ArrowClockwise,
                                label = "Right 90°",
                                active = false,
                                onClick = {
                                    haptics.tick()
                                    rotation = (rotation + 90f) % 360f
                                }
                            )
                            RotateActionButton(
                                iconRes = UmbraIcons.FlipHorizontal,
                                label = "Flip H",
                                active = flipH,
                                onClick = {
                                    haptics.tick()
                                    flipH = !flipH
                                }
                            )
                            RotateActionButton(
                                iconRes = UmbraIcons.FlipVertical,
                                label = "Flip V",
                                active = flipV,
                                onClick = {
                                    haptics.tick()
                                    flipV = !flipV
                                }
                            )
                        }
                    }
                }
            }
            }

            val toolDock: @Composable (Modifier) -> Unit = { dockMod ->
                Row(
                    modifier = dockMod,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .clip(CircleShape)
                            .background(dockFill, CircleShape)
                            .border(BorderStroke(1.dp, dockBorderBrush), CircleShape)
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditorTool.entries.forEach { tool ->
                            val selected = activeTool == tool
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) Color.White else Color.Transparent,
                                        CircleShape
                                    )
                                    .clickable {
                                        haptics.tick()
                                        activeTool = tool
                                    }
                                    .testTag("editor_tool_${tool.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                PhIcon(
                                    resId = tool.iconRes,
                                    contentDescription = tool.label,
                                    tint = if (selected) Color(0xFF0A0A0C) else Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(dockFill, CircleShape)
                            .border(BorderStroke(1.dp, dockBorderBrush), CircleShape)
                            .clickable(enabled = hasAnyEdits && !isSaving) {
                                haptics.tick()
                                showResetConfirmDialog = true
                            }
                            .testTag("editor_reset_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        PhIcon(
                            resId = UmbraIcons.ArrowCounterClockwise,
                            contentDescription = "Reset all edits",
                            tint = if (hasAnyEdits) Color.White else Color.White.copy(alpha = 0.42f),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (maxWidth > maxHeight && maxHeight < 520.dp) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        editorCanvas(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        Column(
                            modifier = Modifier
                                .width(320.dp)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            toolPanel(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 128.dp, max = 180.dp)
                            )
                            toolDock(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        editorCanvas(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                        toolPanel(
                            Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                                .height(panelHeightDp)
                        )
                        toolDock(
                            Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp)
                        )
                    }
                }
            }
        }

        if (isSaving) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .pointerInput(Unit) {},
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = Color.White)
                    Text(
                        text = "Saving full-resolution image…",
                        style = UmbraTextStyles.BodyM,
                        color = Color.White
                    )
                }
            }
        }
    }

    if (showDiscardDialog) {
        OverlayDialog(
            key = "editor_discard_dialog",
            onDismiss = { showDiscardDialog = false }
        ) {
            Text("Discard changes?", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
            Text(
                text = "Your current edits will be lost if you close the editor.",
                style = UmbraTextStyles.BodyM,
                color = theme.textSecondary
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Keep editing", color = theme.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                AppSurface(
                    shape = CircleShape,
                    colorOverride = UmbraColors.Destructive,
                    borderColorOverride = UmbraColors.Destructive,
                    onClick = {
                        showDiscardDialog = false
                        onDismiss()
                    }
                ) {
                    Text(
                        text = "Discard",
                        style = UmbraTextStyles.BodyM,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    if (showResetConfirmDialog) {
        OverlayDialog(
            key = "editor_reset_dialog",
            onDismiss = { showResetConfirmDialog = false }
        ) {
            Text("Reset all edits?", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
            Text(
                text = "Restore brightness, contrast, saturation, filter, crop, and rotation back to the original photo.",
                style = UmbraTextStyles.BodyM,
                color = theme.textSecondary
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showResetConfirmDialog = false }) {
                    Text("Cancel", color = theme.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                AppSurface(
                    shape = CircleShape,
                    colorOverride = theme.accent,
                    borderColorOverride = theme.accent,
                    onClick = {
                        showResetConfirmDialog = false
                        resetAllEdits()
                    }
                ) {
                    Text(
                        text = "Reset",
                        style = UmbraTextStyles.BodyM,
                        fontWeight = FontWeight.SemiBold,
                        color = theme.onAccent,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    if (showSaveSheet) {
        OverlayBottomSheet(
            key = "editor_save_sheet",
            onDismiss = { showSaveSheet = false }
        ) {
            Text("Save photo", style = UmbraTextStyles.TitleL, color = theme.textPrimary)
            val cropRect = if (hasCustomCrop) RectF(cropLeft, cropTop, cropRight, cropBottom) else null
            SaveOptionRow(
                iconRes = UmbraIcons.ImageDuotone,
                title = "Save as copy",
                subtitle = "Recommended · Keeps original untouched",
                titleColor = theme.textPrimary,
                subtitleColor = theme.textSecondary,
                onClick = {
                    showSaveSheet = false
                    isSaving = true
                    onSave(rotation, flipH, flipV, brightness, contrast, saturation, filter, filterIntensity, cropRect, false)
                }
            )
            SaveOptionRow(
                iconRes = UmbraIcons.PencilSimple,
                title = "Overwrite original",
                subtitle = "Replaces the original vault file permanently",
                titleColor = theme.textPrimary,
                subtitleColor = UmbraColors.Destructive,
                onClick = {
                    showSaveSheet = false
                    isSaving = true
                    onSave(rotation, flipH, flipV, brightness, contrast, saturation, filter, filterIntensity, cropRect, true)
                }
            )
        }
    }
}

@Composable
private fun SaveOptionRow(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    titleColor: Color,
    subtitleColor: Color,
    onClick: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    AppSurface(
        shape = RoundedCornerShape(20.dp),
        tone = AppSurfaceTone.RAISED,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(theme.surface, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                PhIcon(
                    resId = iconRes,
                    contentDescription = null,
                    tint = titleColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = UmbraTextStyles.BodyLSemiBold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = UmbraTextStyles.Caption,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            PhIcon(
                resId = UmbraIcons.CaretRight,
                contentDescription = null,
                tint = theme.textTertiary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SmallEditorCircleAction(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(
                    if (active) Color.White else Color.White.copy(alpha = 0.14f),
                    CircleShape
                )
                .border(1.dp, Color.White.copy(alpha = if (active) 0f else 0.16f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            PhIcon(
                resId = iconRes,
                contentDescription = null,
                tint = if (active) Color(0xFF0A0A0C) else Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun RotateActionButton(
    @DrawableRes iconRes: Int,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(
                    if (active) Color.White else Color.White.copy(alpha = 0.14f),
                    CircleShape
                )
                .border(1.dp, Color.White.copy(alpha = if (active) 0f else 0.18f), CircleShape)
                .clickable(onClick = onClick)
                .semantics {
                    role = Role.Button
                    contentDescription = label
                },
            contentAlignment = Alignment.Center
        ) {
            PhIcon(
                resId = iconRes,
                contentDescription = null,
                tint = if (active) Color(0xFF0A0A0C) else Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = label,
            style = UmbraTextStyles.Caption,
            color = if (active) Color.White else Color.White.copy(alpha = 0.72f),
            maxLines = 1
        )
    }
}

/**
 * Custom 44dp slider row: Inter Tight 14sp label + 4dp centered-zero track with 20dp white thumb
 * + double-tap reset + Sora numeric readout at right.
 */
@Composable
private fun EditorCenteredSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    rowHeight: androidx.compose.ui.unit.Dp,
    onValueChange: (Float) -> Unit,
    onReset: () -> Unit
) {
    val haptics = LocalUmbraHaptics.current
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentOnReset by rememberUpdatedState(onReset)
    val minV = valueRange.start
    val maxV = valueRange.endInclusive
    val span = (maxV - minV).coerceAtLeast(1f)
    val frac = ((value - minV) / span).coerceIn(0f, 1f)
    val isNonZero = abs(value) >= 0.5f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .semantics(mergeDescendants = true) {
                contentDescription = "$label slider"
                stateDescription = EditorColorMath.formatSignedSlider(value)
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = label,
            fontFamily = InterTightFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            color = if (isNonZero) Color.White else Color.White.copy(alpha = 0.78f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(82.dp)
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .pointerInput(minV, maxV) {
                    detectTapGestures(
                        onDoubleTap = {
                            haptics.tick()
                            currentOnReset()
                        },
                        onTap = { tapOffset ->
                            val usableW = size.width.toFloat().coerceAtLeast(1f)
                            val f = (tapOffset.x / usableW).coerceIn(0f, 1f)
                            val next = minV + f * span
                            haptics.tick()
                            currentOnChange(if (abs(next) < 3f) 0f else next)
                        }
                    )
                }
                .pointerInput(minV, maxV) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val usableW = size.width.toFloat().coerceAtLeast(1f)
                        val f = (change.position.x / usableW).coerceIn(0f, 1f)
                        val next = minV + f * span
                        val snapped = if (abs(next) < 2.2f) 0f else next
                        if (abs(snapped - currentValue) >= 0.5f) {
                            currentOnChange(snapped)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
            ) {
                val thumbR = 10.dp.toPx() // 20dp diameter white thumb
                val trackH = 4.dp.toPx()
                val cy = size.height / 2f
                val trackStart = thumbR
                val trackEnd = (size.width - thumbR).coerceAtLeast(trackStart + 1f)
                val trackW = trackEnd - trackStart
                val centerX = trackStart + trackW * 0.5f
                val thumbX = trackStart + trackW * frac

                // Background 4dp track
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.20f),
                    topLeft = Offset(trackStart, cy - trackH / 2f),
                    size = Size(trackW, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )

                // Active segment from centered zero point to thumb
                val segLeft = min(centerX, thumbX)
                val segRight = maxOf(centerX, thumbX)
                if (segRight - segLeft > 1f) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.85f),
                        topLeft = Offset(segLeft, cy - trackH / 2f),
                        size = Size(segRight - segLeft, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )
                }

                // Centered zero tick notch
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.70f),
                    topLeft = Offset(centerX - 1.dp.toPx(), cy - 6.dp.toPx()),
                    size = Size(2.dp.toPx(), 12.dp.toPx()),
                    cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                )

                // 20dp white thumb
                drawCircle(
                    color = Color.Black.copy(alpha = 0.35f),
                    radius = thumbR + 1.dp.toPx(),
                    center = Offset(thumbX, cy)
                )
                drawCircle(
                    color = Color.White,
                    radius = thumbR,
                    center = Offset(thumbX, cy)
                )
            }
        }

        Text(
            text = EditorColorMath.formatSignedSlider(value),
            fontFamily = SoraFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            color = if (isNonZero) Color.White else Color.White.copy(alpha = 0.55f),
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(40.dp)
        )
    }
}

@Composable
private fun EditorLinearIntensityRow(
    intensity: Float,
    onIntensityChange: (Float) -> Unit,
    rowHeight: androidx.compose.ui.unit.Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val currentOnChange by rememberUpdatedState(onIntensityChange)
    val clamped = intensity.coerceIn(0f, 1f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(rowHeight)
            .semantics(mergeDescendants = true) {
                contentDescription = "Filter intensity slider"
                stateDescription = "${(clamped * 100).roundToInt()}%"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Intensity",
            fontFamily = InterTightFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            color = Color.White.copy(alpha = 0.8f),
            maxLines = 1,
            modifier = Modifier.width(64.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val f = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        currentOnChange(f)
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val f = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        currentOnChange(f)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp)
            ) {
                val thumbR = 9.dp.toPx()
                val trackH = 4.dp.toPx()
                val cy = size.height / 2f
                val trackStart = thumbR
                val trackEnd = (size.width - thumbR).coerceAtLeast(trackStart + 1f)
                val trackW = trackEnd - trackStart
                val thumbX = trackStart + trackW * clamped

                drawRoundRect(
                    color = Color.White.copy(alpha = 0.20f),
                    topLeft = Offset(trackStart, cy - trackH / 2f),
                    size = Size(trackW, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(trackStart, cy - trackH / 2f),
                    size = Size((thumbX - trackStart).coerceAtLeast(0f), trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )
                drawCircle(
                    color = Color.White,
                    radius = thumbR,
                    center = Offset(thumbX, cy)
                )
            }
        }
        Text(
            text = "${(clamped * 100).roundToInt()}%",
            fontFamily = SoraFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            color = Color.White,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 38.dp)
        )
    }
}
