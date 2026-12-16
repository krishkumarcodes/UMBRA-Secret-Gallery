package com.example.ui.components

import android.graphics.Bitmap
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
import androidx.compose.ui.graphics.FilterQuality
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
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size as CoilSize
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.vault.ActiveBitmapPool
import com.example.data.vault.OriginalImageDecoder
import com.example.data.vault.OriginalImageSession
import com.example.data.vault.VaultMediaKey
import com.example.data.vault.VaultStorageManager
import com.example.data.vault.VaultThumbKey
import com.example.ui.theme.LocalUmbraTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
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

private data class GridTileKey(
    val col: Int,
    val row: Int,
    val sampleSize: Int
)

private data class DecodedGridTile(
    val key: GridTileKey,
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
    onVerticalPanelDragStart: () -> Unit = {},
    onVerticalPanelDrag: (Float) -> Unit = {},
    onVerticalPanelDragEnd: (Float, Float) -> Unit = { _, _ -> },
    onVerticalPanelSwipeUp: () -> Unit = {},
    topGuardPx: Float = 0f,
    bottomChromeGuardPx: Float = 0f,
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
    val currentOnPanelDragStart by rememberUpdatedState(onVerticalPanelDragStart)
    val currentOnPanelDrag by rememberUpdatedState(onVerticalPanelDrag)
    val currentOnPanelDragEnd by rememberUpdatedState(onVerticalPanelDragEnd)
    val currentOnPanelSwipeUp by rememberUpdatedState(onVerticalPanelSwipeUp)
    val currentIsFill by rememberUpdatedState(isFillMode)
    val currentEdgeHandoff by rememberUpdatedState(edgeHandoffEnabled)
    val currentVerticalEnabled by rememberUpdatedState(verticalGesturesEnabled)

    val animatedRotation by animateFloatAsState(
        targetValue = viewRotationDeg.toFloat(),
        animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 180, easing = FastOutSlowInEasing),
        label = "view_rotation"
    )

    // Progressive sharpness: ~45ms settle (under 100ms total) or zoom > 1.2x swaps Stage 2 original screen-fit
    var settledReady by remember(item.id) { mutableStateOf(!deferFullResUntilSettledOrZoomed) }
    LaunchedEffect(item.id, isSettled, deferFullResUntilSettledOrZoomed) {
        if (!deferFullResUntilSettledOrZoomed) {
            settledReady = true
            return@LaunchedEffect
        }
        if (isSettled) {
            delay(45L)
            settledReady = true
        } else {
            settledReady = false
        }
    }
    val loadStage2 = !deferFullResUntilSettledOrZoomed || settledReady || state.scale > 1.2f
    val isAnimatedOrVector = remember(item.id, item.extension, item.mime) {
        OriginalImageDecoder.isAnimatedOrVector(item)
    }

    var stage2Entry by remember(item.id, thumbVersion) { mutableStateOf<ActiveBitmapPool.PooledBitmap?>(null) }
    var regionSession by remember(item.id, thumbVersion) { mutableStateOf<OriginalImageSession?>(null) }
    var activeTiles by remember(item.id, thumbVersion) { mutableStateOf<Map<GridTileKey, DecodedGridTile>>(emptyMap()) }
    var stage3Logged by remember(item.id, thumbVersion) { mutableStateOf(false) }

    DisposableEffect(item.id, thumbVersion) {
        onDispose {
            activeTiles.values.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
            activeTiles = emptyMap()
            regionSession?.close()
            regionSession = null
            ActiveBitmapPool.release(stage2Entry)
            stage2Entry = null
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
        val boxWInt = boxW.roundToInt().coerceAtLeast(64)
        val boxHInt = boxH.roundToInt().coerceAtLeast(64)

        val nativeW = (stage2Entry?.orientedWidth ?: item.width).takeIf { it > 0 } ?: 1080
        val nativeH = (stage2Entry?.orientedHeight ?: item.height).takeIf { it > 0 } ?: 1440
        val rawImgW = nativeW.toFloat()
        val rawImgH = nativeH.toFloat()

        val quarterTurns = ((viewRotationDeg % 360) + 360) % 360
        val rotatedSideSwap = quarterTurns == 90 || quarterTurns == 270
        val dispW = if (rotatedSideSwap) rawImgH else rawImgW
        val dispH = if (rotatedSideSwap) rawImgW else rawImgH

        val fitScaleUnrotated = min(boxW / rawImgW, boxH / rawImgH)
        val baseUnrotW = rawImgW * fitScaleUnrotated
        val baseUnrotH = rawImgH * fitScaleUnrotated
        val fitScaleRotated = min(boxW / dispW, boxH / dispH)
        val renderedW = dispW * fitScaleRotated
        val renderedH = dispH * fitScaleRotated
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

        // Stage 2: Exact target-size original decode off the main thread
        LaunchedEffect(item.id, loadStage2, isAnimatedOrVector, thumbVersion, boxWInt, boxHInt) {
            if (customContent != null || !loadStage2 || isAnimatedOrVector || item.type != MediaType.IMAGE || storage == null) {
                return@LaunchedEffect
            }
            val decoded = OriginalImageDecoder.decodeStage2ScreenFit(
                context = context,
                storage = storage,
                item = item,
                thumbVersion = thumbVersion,
                targetBoxWidthPx = boxWInt,
                targetBoxHeightPx = boxHInt,
                allowHardware = true,
                surface = "Viewer"
            )
            if (decoded != null) {
                val previous = stage2Entry
                stage2Entry = decoded
                if (previous != null && previous !== decoded) {
                    ActiveBitmapPool.release(previous)
                }
            }
        }

        // Stage 3: Open tiled BitmapRegionDecoder when native image resolution exceeds Stage 2 screen-fit
        val needsDetailTiles = remember(stage2Entry, item.id, item.width, item.height, boxWInt, boxHInt, isAnimatedOrVector) {
            if (isAnimatedOrVector || item.type != MediaType.IMAGE) return@remember false
            val s2 = stage2Entry
            if (s2 != null) {
                s2.orientedWidth > s2.bitmap.width + 8 || s2.orientedHeight > s2.bitmap.height + 8
            } else {
                item.width > boxWInt || item.height > boxHInt
            }
        }

        LaunchedEffect(
            item.id,
            thumbVersion,
            state.scale > 1.2f,
            needsDetailTiles,
            loadStage2
        ) {
            if (customContent != null || storage == null || !needsDetailTiles || !loadStage2) {
                return@LaunchedEffect
            }
            if (state.scale <= 1.2f) {
                if (activeTiles.isNotEmpty()) {
                    activeTiles.values.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
                    activeTiles = emptyMap()
                }
                return@LaunchedEffect
            }
            if (regionSession == null) {
                regionSession = OriginalImageDecoder.openRegionSession(context, storage, item)
            }
        }

        // Update visible Stage 3 grid tiles (512–1024px) during zoom/pan
        val session = regionSession
        LaunchedEffect(
            session,
            state.scale,
            state.offsetX,
            state.offsetY,
            state.isInteracting,
            quarterTurns,
            rotationCompScale
        ) {
            if (session == null || state.scale <= 1.2f) {
                if (activeTiles.isNotEmpty()) {
                    activeTiles.values.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
                    activeTiles = emptyMap()
                }
                return@LaunchedEffect
            }

            if (state.isInteracting) {
                delay(32L)
            } else {
                delay(16L)
            }

            val effScale = (state.scale * rotationCompScale).coerceAtLeast(0.1f)
            val offX = state.offsetX
            val offY = state.offsetY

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
                val px = (corner.x - offX) / effScale
                val py = (corner.y - offY) / effScale
                val (lx, ly) = rotatePointInverse(px, py, quarterTurns)
                val u = (lx / baseUnrotW + 0.5f).coerceIn(0f, 1f)
                val v = (ly / baseUnrotH + 0.5f).coerceIn(0f, 1f)
                minU = min(minU, u)
                minV = min(minV, v)
                maxU = max(maxU, u)
                maxV = max(maxV, v)
            }
            if (maxU - minU < 0.005f || maxV - minV < 0.005f) return@LaunchedEffect

            val tilePx = 768f
            val cols = ceil(session.orientedWidth / tilePx).toInt().coerceAtLeast(1)
            val rows = ceil(session.orientedHeight / tilePx).toInt().coerceAtLeast(1)

            val c0 = floor(minU * cols).toInt().coerceIn(0, cols - 1)
            val c1 = floor((maxU - 1e-4f).coerceAtLeast(minU) * cols).toInt().coerceIn(c0, cols - 1)
            val r0 = floor(minV * rows).toInt().coerceIn(0, rows - 1)
            val r1 = floor((maxV - 1e-4f).coerceAtLeast(minV) * rows).toInt().coerceIn(r0, rows - 1)

            val visibleTilesCount = (c1 - c0 + 1) * (r1 - r0 + 1)
            var sampleSize = 1
            if (visibleTilesCount > 12) {
                val visibleNativeSpan = max(
                    (maxU - minU) * session.orientedWidth,
                    (maxV - minV) * session.orientedHeight
                )
                val maxScreenPx = max(boxW, boxH)
                while ((visibleNativeSpan / (sampleSize * 2)) >= maxScreenPx * 1.5f) {
                    sampleSize *= 2
                }
            }

            val neededKeys = LinkedHashSet<GridTileKey>()
            for (r in r0..r1) {
                for (c in c0..c1) {
                    neededKeys.add(GridTileKey(c, r, sampleSize))
                }
            }

            // Release off-screen / wrong-LOD tiles immediately
            val nextMap = LinkedHashMap<GridTileKey, DecodedGridTile>()
            activeTiles.forEach { (k, v) ->
                if (k in neededKeys && !v.bitmap.isRecycled) {
                    nextMap[k] = v
                } else if (!v.bitmap.isRecycled) {
                    v.bitmap.recycle()
                }
            }

            val missingKeys = neededKeys.filter { it !in nextMap }
            if (missingKeys.isNotEmpty()) {
                val decodedList = withContext(Dispatchers.IO) {
                    missingKeys.mapNotNull { key ->
                        val u0 = key.col.toFloat() / cols
                        val u1 = ((key.col + 1).toFloat() / cols).coerceAtMost(1f)
                        val v0 = key.row.toFloat() / rows
                        val v1 = ((key.row + 1).toFloat() / rows).coerceAtMost(1f)
                        val bmp = session.decodeRegionTile(u0, v0, u1, v1, key.sampleSize)
                        if (bmp != null) {
                            DecodedGridTile(key, bmp, u0, v0, u1, v1)
                        } else null
                    }
                }
                decodedList.forEach { tile ->
                    nextMap[tile.key] = tile
                }
                if (decodedList.isNotEmpty() && !stage3Logged) {
                    stage3Logged = true
                    OriginalImageDecoder.debugLogStage(
                        3,
                        item,
                        "Viewer",
                        "tiles=${decodedList.size} grid=${cols}x${rows} sample=$sampleSize scale=${"%.2f".format(state.scale)}"
                    )
                }
            }
            activeTiles = nextMap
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

        val slopPx = with(density) { 8.dp.toPx() }
        val overscrollPx = with(density) { 40.dp.toPx() }
        val bottomGuardPx = max(with(density) { 24.dp.toPx() }, bottomChromeGuardPx)

        val gestureModifier = Modifier.pointerInput(item.id, maxZoomLimit, enableTapAndDoubleTap, currentVerticalEnabled, topGuardPx, bottomGuardPx) {
            awaitEachGesture {
                val firstDown = awaitFirstDown(requireUnconsumed = false)
                if (firstDown.position.y < topGuardPx || firstDown.position.y > size.height - bottomGuardPx) {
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
                var wasEverMultiTouch = false

                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) {
                        val lastUp = event.changes.firstOrNull()
                        val vel = tracker.calculateVelocity()
                        when (axis) {
                            ZoomGestureAxis.PINCH, ZoomGestureAxis.PAN -> {
                                launchSpringBackAndFling(vel.x, vel.y, wasPan = axis == ZoomGestureAxis.PAN)
                            }
                            ZoomGestureAxis.HORIZ_PAGER -> {
                                // Yielded to native HorizontalPager when at 1x; only notify if edge handoff started
                                if (state.isZoomed) currentOnPagerEnd(vel.x)
                            }
                            ZoomGestureAxis.VERT_DISMISS -> {
                                currentOnDismissEnd(cumulativeDy.coerceAtLeast(0f), vel.y)
                            }
                            ZoomGestureAxis.VERT_PANEL -> {
                                currentOnPanelDragEnd((-cumulativeDy).coerceAtLeast(0f), vel.y)
                            }
                            null -> {
                                if (!movedPastSlop && !wasEverMultiTouch && enableTapAndDoubleTap && lastUp != null) {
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
                        continue
                    }

                    val change = pressed.first()
                    tracker.addPosition(change.uptimeMillis, change.position)
                    val delta = if (wasEverMultiTouch && axis == ZoomGestureAxis.PINCH) {
                        axis = if (state.scale > state.minScale + 0.015f) ZoomGestureAxis.PAN else null
                        wasEverMultiTouch = false
                        Offset.Zero
                    } else {
                        change.positionChange()
                    }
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
                                // Strictly require |dy| > |dx| * 1.5 for vertical axis lock (§4.2); never mix axes
                                if (currentVerticalEnabled && abs(cumulativeDy) > abs(cumulativeDx) * 1.5f) {
                                    if (cumulativeDy > 0f) {
                                        ZoomGestureAxis.VERT_DISMISS
                                    } else {
                                        currentOnPanelDragStart()
                                        ZoomGestureAxis.VERT_PANEL
                                    }
                                } else {
                                    // Yield immediately to HorizontalPager at 1x zoom
                                    ZoomGestureAxis.HORIZ_PAGER
                                    break
                                }
                            }
                            when (axis) {
                                ZoomGestureAxis.HORIZ_PAGER -> if (state.isZoomed) {
                                    currentOnPagerDrag(cumulativeDx)
                                    change.consume()
                                }
                                ZoomGestureAxis.VERT_DISMISS -> {
                                    currentOnDismissDrag(cumulativeDy.coerceAtLeast(0f))
                                    change.consume()
                                }
                                ZoomGestureAxis.VERT_PANEL -> {
                                    currentOnPanelDrag((-cumulativeDy).coerceAtLeast(0f))
                                    change.consume()
                                }
                                ZoomGestureAxis.PAN -> {
                                    val (cx, cy) = clampOffset(state.offsetX + cumulativeDx, state.offsetY + cumulativeDy, state.scale, overscrollPx)
                                    state.offsetX = cx
                                    state.offsetY = cy
                                    change.consume()
                                }
                                else -> Unit
                            }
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
                                if (state.isZoomed) {
                                    currentOnPagerDrag(delta.x)
                                    change.consume()
                                }
                            }
                            ZoomGestureAxis.VERT_DISMISS -> {
                                currentOnDismissDrag(cumulativeDy.coerceAtLeast(0f))
                                change.consume()
                            }
                            ZoomGestureAxis.VERT_PANEL -> {
                                currentOnPanelDrag((-cumulativeDy).coerceAtLeast(0f))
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
                // Stage 1: Instant cached 1536px q92 tier (zero blank/spinner)
                val previewPainter = rememberAsyncImagePainter(
                    model = VaultThumbKey(
                        item = item,
                        targetTierPx = previewTierPx,
                        version = thumbVersion,
                        forceFullTier = true
                    )
                )
                LaunchedEffect(previewPainter.state, item.id) {
                    if (previewPainter.state is AsyncImagePainter.State.Success) {
                        OriginalImageDecoder.debugLogStage(1, item, "Viewer", "tier=$previewTierPx")
                    }
                }
                Image(
                    painter = previewPainter,
                    contentDescription = item.originalName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )

                if (isAnimatedOrVector) {
                    if (loadStage2) {
                        val animRequest = remember(item.uuid, thumbVersion) {
                            ImageRequest.Builder(context)
                                .data(VaultMediaKey(item = item, version = thumbVersion))
                                .size(CoilSize.ORIGINAL)
                                .precision(Precision.EXACT)
                                .bitmapConfig(Bitmap.Config.ARGB_8888)
                                .allowHardware(true)
                                .build()
                        }
                        val fullPainter = rememberAsyncImagePainter(model = animRequest)
                        val fullReady = fullPainter.state is AsyncImagePainter.State.Success
                        LaunchedEffect(fullReady, item.id) {
                            if (fullReady) {
                                OriginalImageDecoder.debugLogStage(2, item, "Viewer", "animatedOrVector=true")
                            }
                        }
                        val fullAlpha by animateFloatAsState(
                            targetValue = if (fullReady) 1f else 0f,
                            animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 100),
                            label = "full_anim_alpha"
                        )
                        Image(
                            painter = fullPainter,
                            contentDescription = item.originalName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = fullAlpha }
                        )
                    }
                } else {
                    val currentStage2 = stage2Entry
                    val stage2Ready = currentStage2 != null && !currentStage2.bitmap.isRecycled
                    val stage2Alpha by animateFloatAsState(
                        targetValue = if (stage2Ready) 1f else 0f,
                        animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 100),
                        label = "stage2_alpha"
                    )
                    if (stage2Ready) {
                        Image(
                            bitmap = currentStage2.bitmap.asImageBitmap(),
                            contentDescription = item.originalName,
                            contentScale = ContentScale.Fit,
                            filterQuality = FilterQuality.High,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = stage2Alpha }
                        )
                    }

                    // Stage 3: Tiled region overlay at zoom > 1.2x
                    val tiles = activeTiles
                    if (tiles.isNotEmpty() && state.scale > 1.2f) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val drawFit = min(size.width / rawImgW, size.height / rawImgH)
                            val imgW = rawImgW * drawFit
                            val imgH = rawImgH * drawFit
                            val left = (size.width - imgW) / 2f
                            val top = (size.height - imgH) / 2f
                            tiles.values.forEach { tile ->
                                if (!tile.bitmap.isRecycled) {
                                    val dstLeft = (left + tile.u0 * imgW).roundToInt()
                                    val dstTop = (top + tile.v0 * imgH).roundToInt()
                                    val dstRight = (left + tile.u1 * imgW).roundToInt()
                                    val dstBottom = (top + tile.v1 * imgH).roundToInt()
                                    val dstW = (dstRight - dstLeft).coerceAtLeast(1)
                                    val dstH = (dstBottom - dstTop).coerceAtLeast(1)
                                    drawImage(
                                        image = tile.bitmap.asImageBitmap(),
                                        dstOffset = IntOffset(dstLeft, dstTop),
                                        dstSize = IntSize(dstW, dstH),
                                        filterQuality = FilterQuality.High
                                    )
                                }
                            }
                        }
                    }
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
