package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Matrix
import android.graphics.Rect as AndroidRect
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size as CoilSize
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.security.CryptoManager
import com.example.data.vault.VaultMediaKey
import com.example.data.vault.VaultStorageManager
import com.example.data.vault.VaultThumbKey
import com.example.ui.theme.LocalUmbraTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Stable
class ZoomableTransformState(
    initialScale: Float = 1f,
    initialOffsetX: Float = 0f,
    initialOffsetY: Float = 0f
) {
    var scale by mutableFloatStateOf(initialScale)
    var offsetX by mutableFloatStateOf(initialOffsetX)
    var offsetY by mutableFloatStateOf(initialOffsetY)
    var minScale by mutableFloatStateOf(1f)
    var maxScale by mutableFloatStateOf(8f)
    var isInteracting by mutableStateOf(false)

    val isZoomed: Boolean
        get() = scale > minScale + 0.015f

    fun reset() {
        scale = minScale
        offsetX = 0f
        offsetY = 0f
        isInteracting = false
    }
}

@Composable
fun rememberZoomableTransformState(key: Any? = Unit): ZoomableTransformState =
    remember(key) { ZoomableTransformState() }

private enum class ZoomGestureAxis {
    PINCH,
    PAN,
    HORIZ_PAGER,
    VERT_DISMISS,
    VERT_PANEL
}

private data class DecodedTileRegion(
    val bitmap: Bitmap,
    val u0: Float,
    val v0: Float,
    val u1: Float,
    val v1: Float
)

@Composable
fun ZoomableImage(
    item: MediaItem,
    thumbVersion: Int = 0,
    storage: VaultStorageManager? = null,
    isSettled: Boolean = true,
    isFillMode: Boolean = false,
    viewRotationDeg: Int = 0,
    state: ZoomableTransformState = rememberZoomableTransformState(item.id),
    maxZoomLimit: Float = 8f,
    verticalGesturesEnabled: Boolean = true,
    edgeHandoffEnabled: Boolean = true,
    deferFullResUntilSettledOrZoomed: Boolean = true,
    enableTapAndDoubleTap: Boolean = true,
    previewTierPx: Int = 1536,
    onSingleTap: () -> Unit = {},
    onInteractionActive: () -> Unit = {},
    onPagerDragStart: () -> Unit = {},
    onPagerDrag: (Float) -> Unit = {},
    onPagerDragEnd: (Float) -> Unit = {},
    onVerticalDismissDrag: (Float) -> Unit = {},
    onVerticalDismissEnd: (Float, Float) -> Unit = { _, _ -> },
    onVerticalPanelSwipeUp: () -> Unit = {},
    modifier: Modifier = Modifier,
    customContent: (@Composable (Modifier) -> Unit)? = null
) {
    val theme = LocalUmbraTheme.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val currentOnSingleTap by rememberUpdatedState(onSingleTap)
    val currentOnInteractionActive by rememberUpdatedState(onInteractionActive)
    val currentOnPagerStart by rememberUpdatedState(onPagerDragStart)
    val currentOnPagerDrag by rememberUpdatedState(onPagerDrag)
    val currentOnPagerEnd by rememberUpdatedState(onPagerDragEnd)
    val currentOnDismissDrag by rememberUpdatedState(onVerticalDismissDrag)
    val currentOnDismissEnd by rememberUpdatedState(onVerticalDismissEnd)
    val currentOnPanelSwipeUp by rememberUpdatedState(onVerticalPanelSwipeUp)
    val currentIsFill by rememberUpdatedState(isFillMode)
    val currentRotDeg by rememberUpdatedState(viewRotationDeg)
    val currentEdgeHandoff by rememberUpdatedState(edgeHandoffEnabled)
    val currentVerticalEnabled by rememberUpdatedState(verticalGesturesEnabled)

    val animatedRotation by animateFloatAsState(
        targetValue = viewRotationDeg.toFloat(),
        animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 180, easing = FastOutSlowInEasing),
        label = "view_rotation"
    )

    // Progressive sharpness: 35ms settle or scale > 1.25x loads native original resolution immediately
    var settledReady by remember(item.id) { mutableStateOf(!deferFullResUntilSettledOrZoomed) }
    LaunchedEffect(item.id, isSettled, deferFullResUntilSettledOrZoomed) {
        if (!deferFullResUntilSettledOrZoomed) {
            settledReady = true
            return@LaunchedEffect
        }
        if (isSettled) {
            delay(35L)
            settledReady = true
        } else {
            settledReady = false
        }
    }
    val loadFullRes = !deferFullResUntilSettledOrZoomed || settledReady || state.scale > 1.25f

    // Oversized image tiled decoding support (>4096px non-GIF images)
    val isOversizedStaticImage = remember(item.id, item.width, item.height, item.extension, item.type) {
        item.type == MediaType.IMAGE &&
            !item.extension.equals("gif", ignoreCase = true) &&
            !item.extension.equals("svg", ignoreCase = true) &&
            (item.width > 4096 || item.height > 4096)
    }

    var largeBaseBitmap by remember(item.id, thumbVersion) { mutableStateOf<Bitmap?>(null) }
    var largeTile by remember(item.id, thumbVersion) { mutableStateOf<DecodedTileRegion?>(null) }
    var regionDecoderHolder by remember(item.id, thumbVersion) {
        mutableStateOf<Triple<BitmapRegionDecoder, Int, Int>?>(null)
    }
    var regionExifOrientation by remember(item.id) { mutableStateOf(ExifInterface.ORIENTATION_NORMAL) }
    var tempDecodedFile by remember(item.id) { mutableStateOf<File?>(null) }

    DisposableEffect(item.id) {
        onDispose {
            regionDecoderHolder?.first?.recycle()
            regionDecoderHolder = null
            largeBaseBitmap?.recycle()
            largeBaseBitmap = null
            largeTile?.bitmap?.recycle()
            largeTile = null
            tempDecodedFile?.delete()
            tempDecodedFile = null
        }
    }

    LaunchedEffect(item.id, loadFullRes, isOversizedStaticImage, thumbVersion) {
        if (!isOversizedStaticImage || !loadFullRes || storage == null) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val source = storage.mediaFileFor(item)
            if (!source.exists()) return@withContext
            val plainFile = if (item.encrypted) {
                File(context.cacheDir, "zoom_dec_${item.uuid}").also { tmp ->
                    if (!tmp.exists() || tmp.length() == 0L) {
                        CryptoManager.decryptFileToTempFile(source, tmp)
                    }
                    tempDecodedFile = tmp
                }
            } else {
                source
            }
            val exifOrient = runCatching {
                ExifInterface(plainFile.absolutePath)
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            regionExifOrientation = exifOrient

            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(plainFile.absolutePath, opts)
            val rawW = opts.outWidth
            val rawH = opts.outHeight
            if (rawW <= 0 || rawH <= 0) return@withContext

            // Base sampled bitmap <= 3072px in full 32-bit ARGB_8888
            var sample = 1
            while ((rawW / sample) > 3072 || (rawH / sample) > 3072) {
                sample *= 2
            }
            val baseOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val rawBase = BitmapFactory.decodeFile(plainFile.absolutePath, baseOpts)
            val rotatedBase = rawBase?.let { rotateBitmapByExif(it, exifOrient) }
            val decoder = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    BitmapRegionDecoder.newInstance(plainFile.absolutePath)
                } else {
                    @Suppress("DEPRECATION")
                    BitmapRegionDecoder.newInstance(plainFile.absolutePath, false)
                }
            }.getOrNull()

            withContext(Dispatchers.Main) {
                largeBaseBitmap = rotatedBase
                if (decoder != null) {
                    regionDecoderHolder = Triple(decoder, rawW, rawH)
                }
            }
        }
    }

    var activeAnimJob by remember { mutableStateOf<Job?>(null) }

    fun cancelActiveAnim() {
        activeAnimJob?.cancel()
        activeAnimJob = null
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        val rawImgW = (if (item.width > 0) item.width else 1080).toFloat()
        val rawImgH = (if (item.height > 0) item.height else 1440).toFloat()
        val quarterTurns = ((viewRotationDeg % 360) + 360) % 360
        val rotatedSideSwap = quarterTurns == 90 || quarterTurns == 270
        val dispW = if (rotatedSideSwap) rawImgH else rawImgW
        val dispH = if (rotatedSideSwap) rawImgW else rawImgH

        // When rotating by 90/270 in Fit container, base Fit image width/height shrinks/expands inside box
        val fitScaleUnrotated = min(boxW / rawImgW, boxH / rawImgH)
        val baseUnrotW = rawImgW * fitScaleUnrotated
        val baseUnrotH = rawImgH * fitScaleUnrotated
        val fitScaleRotated = min(boxW / dispW, boxH / dispH)
        val renderedW = dispW * fitScaleRotated
        val renderedH = dispH * fitScaleRotated
        // Relative scale factor if ContentScale.Fit laid out unrotated dimensions inside box
        val rotationCompScale = if (rotatedSideSwap) {
            min(boxW / baseUnrotH, boxH / baseUnrotW).coerceAtLeast(0.4f)
        } else 1f

        val fillScale = max(boxW / renderedW, boxH / renderedH).coerceAtLeast(1f)
        val effectiveMinScale = if (isFillMode) fillScale else 1f
        val effectiveMaxScale = max(maxZoomLimit, effectiveMinScale * 4f)

        LaunchedEffect(effectiveMinScale, effectiveMaxScale) {
            state.minScale = effectiveMinScale
            state.maxScale = effectiveMaxScale
        }

        // Smooth transition when toggling Fit / Fill from menu or viewer controls
        var lastAppliedFill by remember(item.id) { mutableStateOf(isFillMode) }
        LaunchedEffect(isFillMode) {
            if (isFillMode != lastAppliedFill) {
                lastAppliedFill = isFillMode
                val targetScale = if (isFillMode) fillScale else 1f
                val animS = Animatable(state.scale)
                val animX = Animatable(state.offsetX)
                val animY = Animatable(state.offsetY)
                launch {
                    animS.animateTo(targetScale, tween(if (theme.reduceMotion) 0 else 200)) {
                        state.scale = value
                    }
                }
                launch {
                    animX.animateTo(0f, tween(if (theme.reduceMotion) 0 else 200)) {
                        state.offsetX = value
                    }
                }
                launch {
                    animY.animateTo(0f, tween(if (theme.reduceMotion) 0 else 200)) {
                        state.offsetY = value
                    }
                }
            } else if (isFillMode && abs(state.scale - 1f) < 0.01f && fillScale > 1.02f) {
                state.scale = fillScale
            }
        }

        fun maxPanFor(s: Float): Pair<Float, Float> {
            val scaledW = renderedW * s
            val scaledH = renderedH * s
            return max(0f, (scaledW - boxW) / 2f) to max(0f, (scaledH - boxH) / 2f)
        }

        fun clampOffset(rawX: Float, rawY: Float, s: Float, overscroll: Float = 0f): Pair<Float, Float> {
            val (mx, my) = maxPanFor(s)
            val cx = if (overscroll <= 0f) {
                rawX.coerceIn(-mx, mx)
            } else {
                softOverscroll(rawX, mx, overscroll)
            }
            val cy = if (overscroll <= 0f) {
                rawY.coerceIn(-my, my)
            } else {
                softOverscroll(rawY, my, overscroll)
            }
            return cx to cy
        }

        // Decode visible high-res tile when zoomed into >4096px image
        val decoderTriple = regionDecoderHolder
        LaunchedEffect(
            decoderTriple,
            state.scale,
            state.offsetX,
            state.offsetY,
            state.isInteracting,
            quarterTurns
        ) {
            if (decoderTriple == null || state.scale <= 1.35f) {
                if (largeTile != null) {
                    largeTile?.bitmap?.recycle()
                    largeTile = null
                }
                return@LaunchedEffect
            }
            delay(55L)
            val (decoder, rawW, rawH) = decoderTriple
            val s = state.scale
            val offX = state.offsetX
            val offY = state.offsetY
            // Map 4 corners of screen [-boxW/2..boxW/2, -boxH/2..boxH/2] back to displayed [0..1] UV
            val screenCorners = listOf(
                Offset(-boxW / 2f, -boxH / 2f),
                Offset(boxW / 2f, -boxH / 2f),
                Offset(-boxW / 2f, boxH / 2f),
                Offset(boxW / 2f, boxH / 2f)
            )
            var minU = 1f
            var minV = 1f
            var maxU = 0f
            var maxV = 0f
            screenCorners.forEach { corner ->
                val px = (corner.x - offX) / s
                val py = (corner.y - offY) / s
                val (ux, uy) = rotatePointInverse(px, py, quarterTurns)
                val u = (ux / renderedW + 0.5f).coerceIn(0f, 1f)
                val v = (uy / renderedH + 0.5f).coerceIn(0f, 1f)
                minU = min(minU, u)
                minV = min(minV, v)
                maxU = max(maxU, u)
                maxV = max(maxV, v)
            }
            // Add slight 8% margin so tiny pans remain crisp
            val padU = (maxU - minU) * 0.08f
            val padV = (maxV - minV) * 0.08f
            val u0 = (minU - padU).coerceIn(0f, 1f)
            val v0 = (minV - padV).coerceIn(0f, 1f)
            val u1 = (maxU + padU).coerceIn(0f, 1f)
            val v1 = (maxV + padV).coerceIn(0f, 1f)
            if (u1 - u0 < 0.01f || v1 - v0 < 0.01f) return@LaunchedEffect

            val tileBmp = withContext(Dispatchers.IO) {
                val rawRect = mapDisplayedUvToRawRect(u0, v0, u1, v1, rawW, rawH, regionExifOrientation)
                if (rawRect.width() <= 2 || rawRect.height() <= 2) return@withContext null
                var sample = 1
                while ((rawRect.width() / sample) > 2560 || (rawRect.height() / sample) > 2560) {
                    sample *= 2
                }
                val decOpts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val rawCrop = runCatching { decoder.decodeRegion(rawRect, decOpts) }.getOrNull()
                    ?: return@withContext null
                rotateBitmapByExif(rawCrop, regionExifOrientation)
            }
            if (tileBmp != null) {
                largeTile?.bitmap?.recycle()
                largeTile = DecodedTileRegion(tileBmp, u0, v0, u1, v1)
            }
        }

        fun animateDoubleTapAt(tapPos: Offset) {
            cancelActiveAnim()
            val curMin = if (currentIsFill) fillScale else 1f
            val targetScale = if (state.scale > curMin + 0.1f) {
                curMin
            } else {
                if (!currentIsFill && fillScale > 1.04f) fillScale else (curMin * 2.5f).coerceAtMost(effectiveMaxScale)
            }
            val ratio = targetScale / state.scale.coerceAtLeast(0.1f)
            val center = Offset(boxW / 2f, boxH / 2f)
            val rawX = state.offsetX * ratio + (tapPos.x - center.x) * (1f - ratio)
            val rawY = state.offsetY * ratio + (tapPos.y - center.y) * (1f - ratio)
            val (clampedX, clampedY) = if (targetScale <= curMin + 0.01f) 0f to 0f else clampOffset(rawX, rawY, targetScale)

            activeAnimJob = scope.launch {
                val startS = state.scale
                val startX = state.offsetX
                val startY = state.offsetY
                val prog = Animatable(0f)
                prog.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 200, easing = FastOutSlowInEasing)
                ) {
                    val t = value
                    state.scale = startS + (targetScale - startS) * t
                    state.offsetX = startX + (clampedX - startX) * t
                    state.offsetY = startY + (clampedY - startY) * t
                }
            }
        }

        fun launchSpringBackAndFling(vx: Float, vy: Float, wasPan: Boolean) {
            cancelActiveAnim()
            val targetScale = state.scale.coerceIn(state.minScale, state.maxScale)
            val (mx, my) = maxPanFor(targetScale)
            val needsScaleSnap = abs(targetScale - state.scale) > 0.005f
            val outOfBounds = abs(state.offsetX) > mx + 1f || abs(state.offsetY) > my + 1f

            activeAnimJob = scope.launch {
                if (needsScaleSnap || outOfBounds || targetScale <= state.minScale + 0.01f) {
                    val targetX = if (targetScale <= state.minScale + 0.01f) 0f else state.offsetX.coerceIn(-mx, mx)
                    val targetY = if (targetScale <= state.minScale + 0.01f) 0f else state.offsetY.coerceIn(-my, my)
                    val s0 = state.scale
                    val x0 = state.offsetX
                    val y0 = state.offsetY
                    val anim = Animatable(0f)
                    anim.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.86f)) {
                        state.scale = s0 + (targetScale - s0) * value
                        state.offsetX = x0 + (targetX - x0) * value
                        state.offsetY = y0 + (targetY - y0) * value
                    }
                } else if (wasPan && hypot(vx, vy) > 180f) {
                    val decay = exponentialDecay<Float>(frictionMultiplier = 2.6f)
                    launch {
                        val ax = Animatable(state.offsetX)
                        ax.animateDecay(vx, decay) {
                            state.offsetX = value.coerceIn(-mx, mx)
                            if (abs(value) >= mx) {
                                scope.launch { ax.stop() }
                            }
                        }
                    }
                    launch {
                        val ay = Animatable(state.offsetY)
                        ay.animateDecay(vy, decay) {
                            state.offsetY = value.coerceIn(-my, my)
                            if (abs(value) >= my) {
                                scope.launch { ay.stop() }
                            }
                        }
                    }
                }
                state.isInteracting = false
            }
        }

        val slopPx = with(density) { 12.dp.toPx() }
        val overscrollPx = with(density) { 40.dp.toPx() }
        val bottomGuardPx = with(density) { 24.dp.toPx() }
        val panelTriggerPx = with(density) { 80.dp.toPx() }
        val panelVelocityPx = with(density) { 450.dp.toPx() }

        val gestureModifier = Modifier.pointerInput(item.id, maxZoomLimit, enableTapAndDoubleTap, currentVerticalEnabled) {
            awaitEachGesture {
                val firstDown = awaitFirstDown(requireUnconsumed = false)
                if (firstDown.position.y > size.height - bottomGuardPx) {
                    return@awaitEachGesture
                }
                cancelActiveAnim()

                val center = Offset(size.width / 2f, size.height / 2f)
                val tracker = VelocityTracker()
                tracker.addPosition(firstDown.uptimeMillis, firstDown.position)

                var axis: ZoomGestureAxis? = null
                var movedPastSlop = false
                var cumulativeDx = 0f
                var cumulativeDy = 0f
                var lastSinglePos = firstDown.position
                var wasEverMultiTouch = false
                var panelTriggered = false

                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) {
                        // All fingers lifted
                        val lastUp = event.changes.firstOrNull()
                        val vel = tracker.calculateVelocity()
                        when (axis) {
                            ZoomGestureAxis.PINCH, ZoomGestureAxis.PAN -> {
                                launchSpringBackAndFling(vel.x, vel.y, wasPan = axis == ZoomGestureAxis.PAN)
                            }
                            ZoomGestureAxis.HORIZ_PAGER -> {
                                currentOnPagerEnd(vel.x)
                            }
                            ZoomGestureAxis.VERT_DISMISS -> {
                                currentOnDismissEnd(cumulativeDy.coerceAtLeast(0f), vel.y)
                            }
                            ZoomGestureAxis.VERT_PANEL -> {
                                if (!panelTriggered && (-cumulativeDy > panelTriggerPx || vel.y < -panelVelocityPx)) {
                                    panelTriggered = true
                                    currentOnPanelSwipeUp()
                                }
                            }
                            null -> {
                                if (!movedPastSlop && !wasEverMultiTouch && enableTapAndDoubleTap && lastUp != null) {
                                    // Tap-vs-double-tap timing window
                                    val tapPos = lastUp.position
                                    val secondDown = try {
                                        withTimeout(viewConfiguration.doubleTapTimeoutMillis) {
                                            awaitFirstDown(requireUnconsumed = false)
                                        }
                                    } catch (_: PointerEventTimeoutCancellationException) {
                                        null
                                    }
                                    if (secondDown == null) {
                                        currentOnSingleTap()
                                    } else {
                                        var secondMoved = false
                                        while (true) {
                                            val ev2 = awaitPointerEvent()
                                            val ch2 = ev2.changes.firstOrNull { it.id == secondDown.id } ?: break
                                            if (hypot(ch2.position.x - secondDown.position.x, ch2.position.y - secondDown.position.y) > slopPx) {
                                                secondMoved = true
                                            }
                                            if (!ch2.pressed) {
                                                if (!secondMoved) {
                                                    animateDoubleTapAt(tapPos)
                                                }
                                                break
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        break
                    }

                    if (pressed.size >= 2) {
                        wasEverMultiTouch = true
                        axis = ZoomGestureAxis.PINCH
                        state.isInteracting = true
                        currentOnInteractionActive()

                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        val centroid = event.calculateCentroid(useCurrent = false)
                        if (zoom != 1f || pan != Offset.Zero) {
                            val oldScale = state.scale
                            val rawScale = oldScale * zoom
                            val softMin = state.minScale * 0.85f
                            val softMax = state.maxScale * 1.15f
                            val newScale = rawScale.coerceIn(softMin, softMax)
                            val ratio = newScale / oldScale.coerceAtLeast(0.01f)
                            val targetX = state.offsetX * ratio + (centroid.x - center.x) * (1f - ratio) + pan.x
                            val targetY = state.offsetY * ratio + (centroid.y - center.y) * (1f - ratio) + pan.y
                            val (clampedX, clampedY) = clampOffset(targetX, targetY, newScale, overscroll = overscrollPx)
                            state.scale = newScale
                            state.offsetX = clampedX
                            state.offsetY = clampedY
                        }
                        pressed.forEach { it.consume() }
                        lastSinglePos = pressed.first().position
                        continue
                    }

                    // Single finger
                    val change = pressed.first()
                    tracker.addPosition(change.uptimeMillis, change.position)
                    val delta = if (wasEverMultiTouch && axis == ZoomGestureAxis.PINCH) {
                        // Transition smoothly from 2 fingers -> 1 finger pan without jump
                        axis = if (state.scale > state.minScale + 0.015f) ZoomGestureAxis.PAN else null
                        wasEverMultiTouch = false
                        lastSinglePos = change.position
                        Offset.Zero
                    } else {
                        change.positionChange()
                    }
                    lastSinglePos = change.position
                    cumulativeDx += delta.x
                    cumulativeDy += delta.y

                    if (axis == null) {
                        val dist = hypot(cumulativeDx, cumulativeDy)
                        if (dist > slopPx) {
                            movedPastSlop = true
                            val atRest = state.scale <= state.minScale + 0.015f
                            val (mx, _) = maxPanFor(state.scale)
                            axis = if (!atRest) {
                                val tryingHoriz = abs(cumulativeDx) > abs(cumulativeDy) * 1.15f
                                val atLeftEdge = state.offsetX >= mx - 1.5f && cumulativeDx > 0f
                                val atRightEdge = state.offsetX <= -mx + 1.5f && cumulativeDx < 0f
                                if (currentEdgeHandoff && tryingHoriz && (atLeftEdge || atRightEdge)) {
                                    currentOnPagerStart()
                                    ZoomGestureAxis.HORIZ_PAGER
                                } else {
                                    state.isInteracting = true
                                    currentOnInteractionActive()
                                    ZoomGestureAxis.PAN
                                }
                            } else {
                                if (currentVerticalEnabled && abs(cumulativeDy) > abs(cumulativeDx) * 1.2f) {
                                    if (cumulativeDy > 0f) ZoomGestureAxis.VERT_DISMISS else ZoomGestureAxis.VERT_PANEL
                                } else {
                                    currentOnPagerStart()
                                    ZoomGestureAxis.HORIZ_PAGER
                                }
                            }
                            // Apply initial slop delta smoothly
                            when (axis) {
                                ZoomGestureAxis.HORIZ_PAGER -> currentOnPagerDrag(cumulativeDx)
                                ZoomGestureAxis.VERT_DISMISS -> currentOnDismissDrag(cumulativeDy.coerceAtLeast(0f))
                                ZoomGestureAxis.PAN -> {
                                    val (cx, cy) = clampOffset(state.offsetX + cumulativeDx, state.offsetY + cumulativeDy, state.scale, overscrollPx)
                                    state.offsetX = cx
                                    state.offsetY = cy
                                }
                                else -> Unit
                            }
                            change.consume()
                        }
                    } else {
                        when (axis) {
                            ZoomGestureAxis.PAN -> {
                                val (mx, _) = maxPanFor(state.scale)
                                val atLeftBoundary = state.offsetX >= mx - 1.5f && delta.x > 0f
                                val atRightBoundary = state.offsetX <= -mx + 1.5f && delta.x < 0f
                                if (currentEdgeHandoff && (atLeftBoundary || atRightBoundary) && abs(delta.x) > abs(delta.y) * 1.15f) {
                                    state.offsetX = state.offsetX.coerceIn(-mx, mx)
                                    state.isInteracting = false
                                    axis = ZoomGestureAxis.HORIZ_PAGER
                                    currentOnPagerStart()
                                    currentOnPagerDrag(delta.x)
                                } else {
                                    val (cx, cy) = clampOffset(state.offsetX + delta.x, state.offsetY + delta.y, state.scale, overscrollPx)
                                    state.offsetX = cx
                                    state.offsetY = cy
                                }
                                change.consume()
                            }
                            ZoomGestureAxis.HORIZ_PAGER -> {
                                currentOnPagerDrag(delta.x)
                                change.consume()
                            }
                            ZoomGestureAxis.VERT_DISMISS -> {
                                currentOnDismissDrag(cumulativeDy.coerceAtLeast(0f))
                                change.consume()
                            }
                            ZoomGestureAxis.VERT_PANEL -> {
                                if (!panelTriggered && -cumulativeDy > panelTriggerPx) {
                                    panelTriggered = true
                                    currentOnPanelSwipeUp()
                                }
                                change.consume()
                            }
                            ZoomGestureAxis.PINCH -> {
                                change.consume()
                            }
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(gestureModifier)
                .graphicsLayer {
                    scaleX = state.scale * rotationCompScale
                    scaleY = state.scale * rotationCompScale
                    translationX = state.offsetX
                    translationY = state.offsetY
                    rotationZ = animatedRotation
                },
            contentAlignment = Alignment.Center
        ) {
            if (customContent != null) {
                customContent(Modifier.fillMaxSize())
            } else {
                // Instant cached thumbnail tier so swiping/dial-scrubbing/opening never flashes blank
                val previewPainter = rememberAsyncImagePainter(
                    model = VaultThumbKey(item = item, targetTierPx = previewTierPx, version = thumbVersion)
                )
                Image(
                    painter = previewPainter,
                    contentDescription = item.originalName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )

                if (isOversizedStaticImage) {
                    val baseBmp = largeBaseBitmap
                    if (baseBmp != null) {
                        val baseAlpha by animateFloatAsState(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 100),
                            label = "large_base_alpha"
                        )
                        Image(
                            bitmap = baseBmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = baseAlpha }
                        )
                    }
                    val tile = largeTile
                    if (tile != null && state.scale > 1.25f) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val drawFit = min(size.width / rawImgW, size.height / rawImgH)
                            val imgW = rawImgW * drawFit
                            val imgH = rawImgH * drawFit
                            val left = (size.width - imgW) / 2f
                            val top = (size.height - imgH) / 2f
                            val dstLeft = (left + tile.u0 * imgW).roundToInt()
                            val dstTop = (top + tile.v0 * imgH).roundToInt()
                            val dstRight = (left + tile.u1 * imgW).roundToInt()
                            val dstBottom = (top + tile.v1 * imgH).roundToInt()
                            val dstW = (dstRight - dstLeft).coerceAtLeast(1)
                            val dstH = (dstBottom - dstTop).coerceAtLeast(1)
                            drawImage(
                                image = tile.bitmap.asImageBitmap(),
                                dstOffset = IntOffset(dstLeft, dstTop),
                                dstSize = IntSize(dstW, dstH)
                            )
                        }
                    }
                } else if (loadFullRes) {
                    val fullRequest = remember(item.uuid, thumbVersion) {
                        ImageRequest.Builder(context)
                            .data(VaultMediaKey(item = item, version = thumbVersion))
                            .size(CoilSize.ORIGINAL)
                            .precision(Precision.EXACT)
                            .bitmapConfig(Bitmap.Config.ARGB_8888)
                            .allowHardware(true)
                            .build()
                    }
                    val fullPainter = rememberAsyncImagePainter(model = fullRequest)
                    val fullReady = fullPainter.state is AsyncImagePainter.State.Success
                    val fullAlpha by animateFloatAsState(
                        targetValue = if (fullReady) 1f else 0f,
                        animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 90),
                        label = "full_res_alpha"
                    )
                    Image(
                        painter = fullPainter,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = fullAlpha }
                    )
                }
            }
        }
    }
}

private fun softOverscroll(value: Float, limit: Float, maxOverscroll: Float): Float {
    if (value in -limit..limit) return value
    val excess = if (value > limit) value - limit else value + limit
    val damped = (excess * 0.35f).coerceIn(-maxOverscroll, maxOverscroll)
    return (if (value > limit) limit else -limit) + damped
}

private fun rotatePointInverse(px: Float, py: Float, quarterTurns: Int): Pair<Float, Float> {
    return when (((quarterTurns % 360) + 360) % 360) {
        90 -> py to -px
        180 -> -px to -py
        270 -> -py to px
        else -> px to py
    }
}

private fun rotateBitmapByExif(bmp: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
        else -> return bmp
    }
    return runCatching {
        Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true).also {
            if (it != bmp) bmp.recycle()
        }
    }.getOrDefault(bmp)
}

private fun mapDisplayedUvToRawRect(
    u0: Float,
    v0: Float,
    u1: Float,
    v1: Float,
    rawW: Int,
    rawH: Int,
    orientation: Int
): AndroidRect {
    val (ru0, rv0, ru1, rv1) = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> floatArrayOf(v0, 1f - u1, v1, 1f - u0)
        ExifInterface.ORIENTATION_ROTATE_180 -> floatArrayOf(1f - u1, 1f - v1, 1f - u0, 1f - v0)
        ExifInterface.ORIENTATION_ROTATE_270 -> floatArrayOf(1f - v1, u0, 1f - v0, u1)
        else -> floatArrayOf(u0, v0, u1, v1)
    }
    val l = floorClamp(ru0 * rawW, 0, rawW - 1)
    val t = floorClamp(rv0 * rawH, 0, rawH - 1)
    val r = ceilClamp(ru1 * rawW, l + 1, rawW)
    val b = ceilClamp(rv1 * rawH, t + 1, rawH)
    return AndroidRect(l, t, r, b)
}

private fun floorClamp(v: Float, lo: Int, hi: Int): Int = v.toInt().coerceIn(lo, hi)
private fun ceilClamp(v: Float, lo: Int, hi: Int): Int = ceil(v).toInt().coerceIn(lo, hi)
