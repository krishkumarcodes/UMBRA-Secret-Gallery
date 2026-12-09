package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.vault.VaultThumbKey
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

@Stable
class GridPeekState {
    var activeItem by mutableStateOf<MediaItem?>(null)
    var dragDeltaY by mutableFloatStateOf(0f)
    var slideOpenReady by mutableStateOf(false)

    fun dismiss() {
        activeItem = null
        dragDeltaY = 0f
        slideOpenReady = false
    }
}

@Composable
fun rememberGridPeekState(): GridPeekState = remember { GridPeekState() }

data class GridMediaRect(
    val id: Long,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

interface GridInteractiveAdapter {
    fun visibleMediaRects(): List<GridMediaRect>
    fun viewportHeight(): Float
    suspend fun scrollBy(delta: Float): Float
}

private class LazyGridInteractiveAdapter(
    private val state: LazyGridState
) : GridInteractiveAdapter {
    override fun visibleMediaRects(): List<GridMediaRect> {
        return state.layoutInfo.visibleItemsInfo.mapNotNull { info ->
            val id = info.key as? Long ?: return@mapNotNull null
            val left = info.offset.x.toFloat()
            val top = info.offset.y.toFloat()
            GridMediaRect(
                id = id,
                left = left,
                top = top,
                right = left + info.size.width.toFloat(),
                bottom = top + info.size.height.toFloat()
            )
        }
    }

    override fun viewportHeight(): Float = state.layoutInfo.viewportSize.height.toFloat()

    override suspend fun scrollBy(delta: Float): Float = state.scrollBy(delta)
}

private class LazyStaggeredGridInteractiveAdapter(
    private val state: LazyStaggeredGridState
) : GridInteractiveAdapter {
    override fun visibleMediaRects(): List<GridMediaRect> {
        return state.layoutInfo.visibleItemsInfo.mapNotNull { info ->
            val id = info.key as? Long ?: return@mapNotNull null
            val left = info.offset.x.toFloat()
            val top = info.offset.y.toFloat()
            GridMediaRect(
                id = id,
                left = left,
                top = top,
                right = left + info.size.width.toFloat(),
                bottom = top + info.size.height.toFloat()
            )
        }
    }

    override fun viewportHeight(): Float = state.layoutInfo.viewportSize.height.toFloat()

    override suspend fun scrollBy(delta: Float): Float = state.scrollBy(delta)
}

@Composable
fun Modifier.umbraGridInteractive(
    gridState: LazyGridState,
    orderedIds: List<Long>,
    itemsById: Map<Long, MediaItem>,
    peekEnabled: Boolean,
    selectionMode: Boolean,
    selectedIds: Set<Long>,
    peekState: GridPeekState,
    onTapItem: (MediaItem) -> Unit,
    onOpenViewer: (MediaItem) -> Unit,
    onSelectionModeChange: (Boolean) -> Unit,
    onSelectedIdsChange: (Set<Long>) -> Unit
): Modifier = umbraGridInteractiveImpl(
    adapter = remember(gridState) { LazyGridInteractiveAdapter(gridState) },
    adapterKey = gridState,
    orderedIds = orderedIds,
    itemsById = itemsById,
    peekEnabled = peekEnabled,
    selectionMode = selectionMode,
    selectedIds = selectedIds,
    peekState = peekState,
    onTapItem = onTapItem,
    onOpenViewer = onOpenViewer,
    onSelectionModeChange = onSelectionModeChange,
    onSelectedIdsChange = onSelectedIdsChange
)

@Composable
fun Modifier.umbraGridInteractive(
    staggeredGridState: LazyStaggeredGridState,
    orderedIds: List<Long>,
    itemsById: Map<Long, MediaItem>,
    peekEnabled: Boolean,
    selectionMode: Boolean,
    selectedIds: Set<Long>,
    peekState: GridPeekState,
    onTapItem: (MediaItem) -> Unit,
    onOpenViewer: (MediaItem) -> Unit,
    onSelectionModeChange: (Boolean) -> Unit,
    onSelectedIdsChange: (Set<Long>) -> Unit
): Modifier = umbraGridInteractiveImpl(
    adapter = remember(staggeredGridState) { LazyStaggeredGridInteractiveAdapter(staggeredGridState) },
    adapterKey = staggeredGridState,
    orderedIds = orderedIds,
    itemsById = itemsById,
    peekEnabled = peekEnabled,
    selectionMode = selectionMode,
    selectedIds = selectedIds,
    peekState = peekState,
    onTapItem = onTapItem,
    onOpenViewer = onOpenViewer,
    onSelectionModeChange = onSelectionModeChange,
    onSelectedIdsChange = onSelectedIdsChange
)

/**
 * Grid-level gesture coordinator handling:
 * - Single tap -> [onTapItem] (opens viewer or toggles selection)
 * - Short vertical/diagonal swipe -> yields immediately to lazy grid scrolling
 * - 2+ finger pinch -> yields immediately to column pinch-resize
 * - Hold (outside selection mode, peek enabled):
 *   - Shows [UmbraGridPeekHost] preview
 *   - Sliding straight UP >= 56dp & releasing -> opens full viewer
 *   - Dragging sideways or downward >= 32dp -> smoothly transitions into Hold-and-Drag range selection
 *     with automatic top/bottom edge scrolling
 * - Hold (inside selection mode or peek disabled):
 *   - Immediately begins contiguous drag range select (or deselect if started on an already selected tile)
 *     with automatic top/bottom edge scrolling
 */
@Composable
private fun Modifier.umbraGridInteractiveImpl(
    adapter: GridInteractiveAdapter,
    adapterKey: Any,
    orderedIds: List<Long>,
    itemsById: Map<Long, MediaItem>,
    peekEnabled: Boolean,
    selectionMode: Boolean,
    selectedIds: Set<Long>,
    peekState: GridPeekState,
    onTapItem: (MediaItem) -> Unit,
    onOpenViewer: (MediaItem) -> Unit,
    onSelectionModeChange: (Boolean) -> Unit,
    onSelectedIdsChange: (Set<Long>) -> Unit
): Modifier {
    val haptics = LocalUmbraHaptics.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val openThresholdPx = remember(density) { with(density) { 56.dp.toPx() } }
    val dragSelectSwitchPx = remember(density) { with(density) { 32.dp.toPx() } }
    val edgeZonePx = remember(density) { with(density) { 64.dp.toPx() } }
    val maxAutoScrollPx = remember(density) { with(density) { 22.dp.toPx() } }
    val idIndexMap = remember(orderedIds) {
        HashMap<Long, Int>(orderedIds.size).apply {
            orderedIds.forEachIndexed { idx, id -> put(id, idx) }
        }
    }

    val currentOrderedIds by rememberUpdatedState(orderedIds)
    val currentIdIndexMap by rememberUpdatedState(idIndexMap)
    val currentItemsById by rememberUpdatedState(itemsById)
    val currentPeekEnabled by rememberUpdatedState(peekEnabled)
    val currentSelectionMode by rememberUpdatedState(selectionMode)
    val currentSelectedIds by rememberUpdatedState(selectedIds)
    val currentOnTapItem by rememberUpdatedState(onTapItem)
    val currentOnOpenViewer by rememberUpdatedState(onOpenViewer)
    val currentOnSelectionModeChange by rememberUpdatedState(onSelectionModeChange)
    val currentOnSelectedIdsChange by rememberUpdatedState(onSelectedIdsChange)

    fun hitExactMediaId(pos: Offset): Long? {
        return adapter.visibleMediaRects().firstOrNull { r ->
            pos.x >= r.left && pos.x <= r.right && pos.y >= r.top && pos.y <= r.bottom
        }?.id
    }

    fun findClosestMediaId(pos: Offset): Long? {
        val rects = adapter.visibleMediaRects()
        if (rects.isEmpty()) return null
        val exact = rects.firstOrNull { r ->
            pos.x >= r.left && pos.x <= r.right && pos.y >= r.top && pos.y <= r.bottom
        }
        if (exact != null) return exact.id

        var bestId: Long? = null
        var bestDistSq = Float.MAX_VALUE
        for (r in rects) {
            val cx = pos.x.coerceIn(r.left, r.right)
            val cy = pos.y.coerceIn(r.top, r.bottom)
            val dx = pos.x - cx
            val dy = pos.y - cy
            val distSq = dx * dx + dy * dy
            if (distSq < bestDistSq) {
                bestDistSq = distSq
                bestId = r.id
            }
        }
        return bestId
    }

    return this.pointerInput(adapterKey) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val startPos = down.position
            val initialHitId = hitExactMediaId(startPos) ?: return@awaitEachGesture
            val initialItem = currentItemsById[initialHitId] ?: return@awaitEachGesture

            val holdTimeoutMs = if (currentSelectionMode || !currentPeekEnabled) 170L else 270L
            var releasedEarly = false
            var movedPastSlop = false
            var abortedMultiTouch = false

            try {
                withTimeout(holdTimeoutMs) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            abortedMultiTouch = true
                            break
                        }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            releasedEarly = true
                            break
                        }
                        if (hypot(change.position.x - startPos.x, change.position.y - startPos.y) > touchSlop) {
                            movedPastSlop = true
                            break
                        }
                    }
                }
            } catch (_: PointerEventTimeoutCancellationException) {
                // Hold threshold reached without scrolling or pinching
            }

            if (abortedMultiTouch || movedPastSlop) {
                return@awaitEachGesture
            }
            if (releasedEarly) {
                currentItemsById[initialHitId]?.let(currentOnTapItem)
                return@awaitEachGesture
            }

            // Hold confirmed!
            val anchorIdx = currentIdIndexMap[initialHitId] ?: -1
            var isDraggingSelect = false
            var isPeeking = false
            var preDragIds = currentSelectedIds
            var isDeselectDrag = false
            var lastHoveredId = initialHitId
            var lastTickTimeMs = 0L
            var currentPointerPos = startPos
            var autoScrollJob: Job? = null

            fun applyRangeSelection(targetId: Long, emitTick: Boolean) {
                val ids = currentOrderedIds
                val idxMap = currentIdIndexMap
                val aIdx = if (anchorIdx >= 0) anchorIdx else (idxMap[initialHitId] ?: return)
                val tIdx = idxMap[targetId] ?: return
                val lo = min(aIdx, tIdx).coerceIn(0, ids.lastIndex)
                val hi = max(aIdx, tIdx).coerceIn(0, ids.lastIndex)
                val rangeSet = HashSet<Long>((hi - lo + 1).coerceAtLeast(1))
                for (i in lo..hi) {
                    rangeSet.add(ids[i])
                }
                val nextSet = if (isDeselectDrag) preDragIds - rangeSet else preDragIds + rangeSet
                if (emitTick) {
                    val now = System.currentTimeMillis()
                    if (now - lastTickTimeMs >= 26L) {
                        lastTickTimeMs = now
                        haptics.tick()
                    }
                }
                currentOnSelectedIdsChange(nextSet)
            }

            fun startDragSelection(initialTargetId: Long) {
                isDraggingSelect = true
                preDragIds = currentSelectedIds
                isDeselectDrag = currentSelectionMode && (initialHitId in preDragIds)
                if (!currentSelectionMode) {
                    currentOnSelectionModeChange(true)
                }
                applyRangeSelection(initialTargetId, emitTick = false)

                autoScrollJob?.cancel()
                autoScrollJob = scope.launch {
                    while (isActive) {
                        delay(16L)
                        val vpH = adapter.viewportHeight()
                        if (vpH <= 0f) continue
                        val y = currentPointerPos.y
                        val scrollDelta = when {
                            y < edgeZonePx -> {
                                val factor = ((edgeZonePx - y) / edgeZonePx).coerceIn(0.15f, 1.4f)
                                -maxAutoScrollPx * factor
                            }
                            y > vpH - edgeZonePx -> {
                                val factor = ((y - (vpH - edgeZonePx)) / edgeZonePx).coerceIn(0.15f, 1.4f)
                                maxAutoScrollPx * factor
                            }
                            else -> 0f
                        }
                        if (abs(scrollDelta) > 0.5f) {
                            val consumed = adapter.scrollBy(scrollDelta)
                            if (abs(consumed) > 0.5f) {
                                val hovered = findClosestMediaId(currentPointerPos)
                                if (hovered != null && hovered != lastHoveredId) {
                                    lastHoveredId = hovered
                                    applyRangeSelection(hovered, emitTick = true)
                                }
                            }
                        }
                    }
                }
            }

            haptics.bump()
            if (!currentSelectionMode && currentPeekEnabled) {
                isPeeking = true
                peekState.activeItem = initialItem
                peekState.dragDeltaY = 0f
                peekState.slideOpenReady = false
            } else {
                startDragSelection(initialHitId)
            }

            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.size >= 2) {
                        if (isPeeking) peekState.dismiss()
                        break
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    currentPointerPos = change.position

                    if (!change.pressed) {
                        if (isPeeking) {
                            val shouldOpen = peekState.slideOpenReady
                            peekState.dismiss()
                            if (shouldOpen) {
                                haptics.confirm()
                                currentOnOpenViewer(initialItem)
                            }
                        }
                        break
                    }

                    change.consume()

                    if (isPeeking) {
                        val dx = change.position.x - startPos.x
                        val dy = change.position.y - startPos.y
                        val dist = hypot(dx, dy)
                        val isUpwardOpenMotion = dy < 0f && abs(dy) > abs(dx) * 1.15f

                        if (dist >= dragSelectSwitchPx && !isUpwardOpenMotion) {
                            // Dragged sideways/down during peek -> transition directly to sweep range selection!
                            isPeeking = false
                            peekState.dismiss()
                            haptics.bump()
                            val hovered = findClosestMediaId(change.position) ?: initialHitId
                            lastHoveredId = hovered
                            startDragSelection(hovered)
                        } else {
                            peekState.dragDeltaY = dy
                            val nowReady = dy <= -openThresholdPx && isUpwardOpenMotion
                            if (nowReady != peekState.slideOpenReady) {
                                peekState.slideOpenReady = nowReady
                                if (nowReady) haptics.tick()
                            }
                        }
                    } else if (isDraggingSelect) {
                        val hovered = findClosestMediaId(change.position)
                        if (hovered != null && hovered != lastHoveredId) {
                            lastHoveredId = hovered
                            applyRangeSelection(hovered, emitTick = true)
                        }
                    }
                }
            } finally {
                autoScrollJob?.cancel()
                if (isPeeking) peekState.dismiss()
            }
        }
    }
}

/**
 * Touch handler for standalone tiles (LazyRow / LazyColumn circles):
 * - Outside selection mode: tap opens item; pressing & holding 280ms triggers [GridPeekState].
 *   Sliding UP opens full viewer; dragging sideways/down calls [onEnterSelection] if supplied.
 * - Inside selection mode: tap toggles selection; long-press calls [onSelectionLongPress].
 */
@Composable
fun Modifier.gridPeekGesture(
    item: MediaItem,
    peekEnabled: Boolean,
    selectionMode: Boolean,
    peekState: GridPeekState,
    onTap: () -> Unit,
    onOpenViewer: (MediaItem) -> Unit,
    onEnterSelection: ((MediaItem) -> Unit)? = null,
    onSelectionLongPress: (() -> Unit)? = null
): Modifier {
    val haptics = LocalUmbraHaptics.current
    val density = LocalDensity.current
    val openThresholdPx = remember(density) { with(density) { 56.dp.toPx() } }
    val dragSwitchPx = remember(density) { with(density) { 36.dp.toPx() } }
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnOpenViewer by rememberUpdatedState(onOpenViewer)
    val currentOnEnterSelection by rememberUpdatedState(onEnterSelection)
    val currentOnSelLong by rememberUpdatedState(onSelectionLongPress)
    val currentItem by rememberUpdatedState(item)

    return this.pointerInput(item.id, peekEnabled, selectionMode) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val startPos = down.position
            var peeking = false
            var movedPastSlop = false

            if (!selectionMode && peekEnabled) {
                var releasedEarly = false
                try {
                    withTimeout(280L) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                releasedEarly = true
                                break
                            }
                            val dist = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                            if (dist > touchSlop) {
                                movedPastSlop = true
                                break
                            }
                        }
                    }
                    if (releasedEarly) {
                        if (!movedPastSlop) currentOnTap()
                        return@awaitEachGesture
                    }
                    if (movedPastSlop) return@awaitEachGesture
                } catch (_: PointerEventTimeoutCancellationException) {
                    peeking = true
                    haptics.bump()
                    peekState.activeItem = currentItem
                    peekState.dragDeltaY = 0f
                    peekState.slideOpenReady = false
                }

                if (peeking) {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.pressed) {
                            change.consume()
                            val dx = change.position.x - startPos.x
                            val dy = change.position.y - startPos.y
                            val dist = hypot(dx, dy)
                            val upwardMotion = dy < 0f && abs(dy) > abs(dx) * 1.15f
                            val enterSel = currentOnEnterSelection
                            if (enterSel != null && dist >= dragSwitchPx && !upwardMotion) {
                                peekState.dismiss()
                                haptics.bump()
                                enterSel(currentItem)
                                return@awaitEachGesture
                            }
                            peekState.dragDeltaY = dy
                            val nowReady = dy <= -openThresholdPx && upwardMotion
                            if (nowReady != peekState.slideOpenReady) {
                                peekState.slideOpenReady = nowReady
                                if (nowReady) haptics.tick()
                            }
                        } else {
                            val shouldOpen = peekState.slideOpenReady
                            val target = currentItem
                            peekState.dismiss()
                            if (shouldOpen) {
                                haptics.confirm()
                                currentOnOpenViewer(target)
                            }
                            return@awaitEachGesture
                        }
                    }
                    peekState.dismiss()
                }
            } else {
                var triggeredLong = false
                if (!selectionMode && currentOnSelLong != null || (selectionMode && currentOnSelLong != null)) {
                    var releasedEarly = false
                    try {
                        withTimeout(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    releasedEarly = true
                                    break
                                }
                                val dist = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                                if (dist > touchSlop) {
                                    movedPastSlop = true
                                    break
                                }
                            }
                        }
                    } catch (_: PointerEventTimeoutCancellationException) {
                        triggeredLong = true
                        currentOnSelLong?.invoke()
                    }
                    if (releasedEarly) {
                        if (!movedPastSlop) currentOnTap()
                        return@awaitEachGesture
                    }
                    if (movedPastSlop) return@awaitEachGesture
                }
                if (!triggeredLong) {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val dist = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                        if (dist > touchSlop) movedPastSlop = true
                        if (!change.pressed) {
                            if (!movedPastSlop) currentOnTap()
                            break
                        }
                    }
                }
            }
        }
    }
}

/**
 * High-resolution (`1536px`, >=92% WebP) bounded peek preview card over a 62% black scrim.
 * Bounded dynamically via [BoxWithConstraints] so portrait/tall images never push header pills
 * or metadata off-screen on compact viewports or landscape foldables.
 */
@Composable
fun UmbraGridPeekHost(
    state: GridPeekState,
    thumbVersion: Int = 0
) {
    val item = state.activeItem ?: return
    val theme = LocalUmbraTheme.current
    val context = LocalContext.current
    val enterAnim = remember(item.id) { Animatable(if (theme.reduceMotion) 1f else 0f) }

    LaunchedEffect(item.id) {
        if (!theme.reduceMotion) {
            enterAnim.animateTo(1f, tween(durationMillis = 120, easing = FastOutSlowInEasing))
        }
    }

    OverlayFullscreen(
        key = "grid_peek_preview_${item.id}",
        onDismiss = { state.dismiss() }
    ) {
        val rawRatio = remember(item.id, item.width, item.height) {
            if (item.width > 0 && item.height > 0) {
                (item.width.toFloat() / item.height.toFloat()).coerceIn(0.45f, 2.2f)
            } else 1f
        }
        val liftPx = (state.dragDeltaY.coerceIn(-160f, 30f)) * 0.35f

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f * enterAnim.value))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxCardW = (maxWidth * 0.88f).coerceAtMost(420.dp)
            val maxImgH = (maxHeight - 156.dp).coerceAtLeast(180.dp)
            var imgW = maxCardW
            var imgH = imgW / rawRatio
            if (imgH > maxImgH) {
                imgH = maxImgH
                imgW = (imgH * rawRatio).coerceAtLeast(180.dp).coerceAtMost(maxCardW)
            }
            val cardW = imgW.coerceAtLeast(248.dp)

            Column(
                modifier = Modifier
                    .width(cardW)
                    .graphicsLayer {
                        val s = 0.92f + 0.08f * enterAnim.value + (if (state.slideOpenReady) 0.02f else 0f)
                        scaleX = s
                        scaleY = s
                        translationY = liftPx
                        alpha = enterAnim.value
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassSurface(
                    shape = CircleShape,
                    overPhoto = true,
                    tintOverride = if (state.slideOpenReady) Color.White else null,
                    borderColorOverride = if (state.slideOpenReady) Color.White else null
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PhIcon(
                            resId = UmbraIcons.ArrowUpRight,
                            contentDescription = null,
                            tint = if (state.slideOpenReady) Color(0xFF0A0A0C) else Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (state.slideOpenReady) "Release to open" else "Slide up to open · Drag to select",
                            style = UmbraTextStyles.Caption,
                            fontWeight = FontWeight.Medium,
                            color = if (state.slideOpenReady) Color(0xFF0A0A0C) else Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                AppSurface(
                    shape = RoundedCornerShape(26.dp),
                    tone = AppSurfaceTone.OPAQUE_SHEET,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val mediaShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(imgH)
                                .clip(mediaShape)
                                .background(Color(0xFF070709)),
                            contentAlignment = Alignment.Center
                        ) {
                            val hiReq = remember(item.id, thumbVersion, context) {
                                ImageRequest.Builder(context)
                                    .data(VaultThumbKey(item = item, targetTierPx = 1536, version = thumbVersion))
                                    .bitmapConfig(Bitmap.Config.ARGB_8888)
                                    .precision(Precision.EXACT)
                                    .crossfade(false)
                                    .build()
                            }
                            val hiPainter = rememberAsyncImagePainter(model = hiReq)
                            val loPainter = rememberAsyncImagePainter(
                                model = VaultThumbKey(item = item, targetTierPx = 384, version = thumbVersion)
                            )

                            if (hiPainter.state !is AsyncImagePainter.State.Success) {
                                Image(
                                    painter = loPainter,
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Image(
                                painter = hiPainter,
                                contentDescription = item.originalName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )

                            if (item.isFavorite) {
                                GlassSurface(
                                    shape = CircleShape,
                                    overPhoto = true,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(10.dp)
                                        .size(28.dp)
                                ) {
                                    PhIcon(
                                        resId = UmbraIcons.HeartFill,
                                        contentDescription = "Favorite",
                                        tint = Color(0xFFFF6B6B),
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(14.dp)
                                    )
                                }
                            }

                            if (item.type == MediaType.VIDEO) {
                                GlassSurface(
                                    shape = CircleShape,
                                    overPhoto = true,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        PhIcon(
                                            resId = UmbraIcons.Play,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = FormatUtils.formatDuration(item.duration),
                                            style = UmbraTextStyles.NumeralsBadge,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = item.originalName,
                                style = UmbraTextStyles.BodyM,
                                fontWeight = FontWeight.SemiBold,
                                color = theme.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            val metaLine = buildString {
                                append(FormatUtils.formatFullDate(item.dateTaken))
                                if (item.extension.isNotBlank()) {
                                    append(" · ")
                                    append(item.extension.uppercase())
                                }
                                if (item.width > 0 && item.height > 0) {
                                    append(" · ")
                                    append("${item.width}×${item.height}")
                                }
                                if (item.size > 0L) {
                                    append(" · ")
                                    append(FormatUtils.formatBytes(item.size))
                                }
                            }
                            Text(
                                text = metaLine,
                                style = UmbraTextStyles.Caption,
                                color = theme.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
