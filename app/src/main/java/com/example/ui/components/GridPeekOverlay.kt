package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size as CoilSize
import com.example.UmbraApplication
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.vault.ActiveBitmapPool
import com.example.data.vault.OriginalImageDecoder
import com.example.data.vault.VaultMediaKey
import com.example.data.vault.VaultThumbKey
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Pure, unit-testable contiguous range selection math used by drag-select. */
object DragSelectMath {
    fun computeDragRangeSelection(
        orderedIds: List<Long>,
        idIndexMap: Map<Long, Int>,
        anchorId: Long,
        targetId: Long,
        preDragIds: Set<Long>,
        isDeselectDrag: Boolean
    ): Set<Long>? {
        if (orderedIds.isEmpty()) return null
        val aIdx = idIndexMap[anchorId] ?: return null
        val tIdx = idIndexMap[targetId] ?: return null
        val lo = min(aIdx, tIdx).coerceIn(0, orderedIds.lastIndex)
        val hi = max(aIdx, tIdx).coerceIn(0, orderedIds.lastIndex)
        val rangeSet = HashSet<Long>((hi - lo + 1).coerceAtLeast(1))
        for (i in lo..hi) {
            rangeSet.add(orderedIds[i])
        }
        return if (isDeselectDrag) preDragIds - rangeSet else preDragIds + rangeSet
    }
}

@Stable
class GridPeekState {
    var activeItem by mutableStateOf<MediaItem?>(null)
    var isTransitioningToSelect by mutableStateOf(false)

    fun dismiss(toSelection: Boolean = false) {
        isTransitioningToSelect = toSelection
        activeItem = null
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
    fun isScrollInProgress(): Boolean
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
    override fun isScrollInProgress(): Boolean = state.isScrollInProgress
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
    override fun isScrollInProgress(): Boolean = state.isScrollInProgress
    override suspend fun scrollBy(delta: Float): Float = state.scrollBy(delta)
}

@Composable
fun Modifier.umbraGridInteractive(
    gridState: LazyGridState,
    orderedIds: List<Long>,
    itemsById: Map<Long, MediaItem>,
    selectionMode: Boolean,
    selectedIds: Set<Long>,
    peekState: GridPeekState,
    rightHandleGuardDp: Dp = 0.dp,
    onTapItem: (MediaItem) -> Unit,
    onSelectionModeChange: (Boolean) -> Unit,
    onSelectedIdsChange: (Set<Long>) -> Unit
): Modifier = umbraGridInteractiveImpl(
    adapter = remember(gridState) { LazyGridInteractiveAdapter(gridState) },
    adapterKey = gridState,
    orderedIds = orderedIds,
    itemsById = itemsById,
    selectionMode = selectionMode,
    selectedIds = selectedIds,
    peekState = peekState,
    rightHandleGuardDp = rightHandleGuardDp,
    onTapItem = onTapItem,
    onSelectionModeChange = onSelectionModeChange,
    onSelectedIdsChange = onSelectedIdsChange
)

@Composable
fun Modifier.umbraGridInteractive(
    staggeredGridState: LazyStaggeredGridState,
    orderedIds: List<Long>,
    itemsById: Map<Long, MediaItem>,
    selectionMode: Boolean,
    selectedIds: Set<Long>,
    peekState: GridPeekState,
    rightHandleGuardDp: Dp = 0.dp,
    onTapItem: (MediaItem) -> Unit,
    onSelectionModeChange: (Boolean) -> Unit,
    onSelectedIdsChange: (Set<Long>) -> Unit
): Modifier = umbraGridInteractiveImpl(
    adapter = remember(staggeredGridState) { LazyStaggeredGridInteractiveAdapter(staggeredGridState) },
    adapterKey = staggeredGridState,
    orderedIds = orderedIds,
    itemsById = itemsById,
    selectionMode = selectionMode,
    selectedIds = selectedIds,
    peekState = peekState,
    rightHandleGuardDp = rightHandleGuardDp,
    onTapItem = onTapItem,
    onSelectionModeChange = onSelectionModeChange,
    onSelectedIdsChange = onSelectedIdsChange
)

/**
 * Grid gesture coordinator:
 * - Tap -> [onTapItem] (opens viewer or toggles selection)
 * - Swiping/pinching -> yields immediately to lazy grid scrolling / column pinch
 * - Hold (300ms, outside selection mode with peek enabled):
 *   - Shows [UmbraGridPeekHost] preview
 *   - Releasing without moving -> closes preview, nothing selected
 *   - Moving > 12dp in ANY direction while holding -> fades preview (80ms), enters selection mode
 *     with that anchor item selected, and continues contiguous reading-order drag-selection
 * - Hold (inside selection mode or peek disabled):
 *   - Starts drag range select immediately (unselecting if anchor was already selected)
 *   - Edge auto-scroll within 80dp of top/bottom edge (up to ~1,200dp/s)
 */
@Composable
private fun Modifier.umbraGridInteractiveImpl(
    adapter: GridInteractiveAdapter,
    adapterKey: Any,
    orderedIds: List<Long>,
    itemsById: Map<Long, MediaItem>,
    selectionMode: Boolean,
    selectedIds: Set<Long>,
    peekState: GridPeekState,
    rightHandleGuardDp: Dp,
    onTapItem: (MediaItem) -> Unit,
    onSelectionModeChange: (Boolean) -> Unit,
    onSelectedIdsChange: (Set<Long>) -> Unit
): Modifier {
    val haptics = LocalUmbraHaptics.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val scrollSlopPx = remember(density) { with(density) { GridGestureStateMachine.SCROLL_SLOP_DP.dp.toPx() } }
    val dragSelectSwitchPx = remember(density) { with(density) { GridGestureStateMachine.PEEK_TO_DRAG_DP.dp.toPx() } }
    val edgeZonePx = remember(density) { with(density) { 80.dp.toPx() } }
    val maxAutoScrollPerFramePx = remember(density) { with(density) { (1200f / 60f).dp.toPx() } }
    val sideBackGuardPx = remember(density) { with(density) { GridGestureStateMachine.EDGE_BACK_GUARD_DP.dp.toPx() } }
    val rightGuardPx = remember(density, rightHandleGuardDp) {
        with(density) { max(GridGestureStateMachine.EDGE_BACK_GUARD_DP, rightHandleGuardDp.value).dp.toPx() }
    }

    val idIndexMap = remember(orderedIds) {
        HashMap<Long, Int>(orderedIds.size).apply {
            orderedIds.forEachIndexed { idx, id -> put(id, idx) }
        }
    }

    val currentOrderedIds by rememberUpdatedState(orderedIds)
    val currentIdIndexMap by rememberUpdatedState(idIndexMap)
    val currentItemsById by rememberUpdatedState(itemsById)
    val currentSelectionMode by rememberUpdatedState(selectionMode)
    val currentSelectedIds by rememberUpdatedState(selectedIds)
    val currentOnTapItem by rememberUpdatedState(onTapItem)
    val currentOnSelectionModeChange by rememberUpdatedState(onSelectionModeChange)
    val currentOnSelectedIdsChange by rememberUpdatedState(onSelectedIdsChange)

    LaunchedEffect(adapter) {
        snapshotFlow { adapter.isScrollInProgress() }.collect { scrolling ->
            if (scrolling && peekState.activeItem != null) {
                peekState.dismiss(toSelection = false)
            }
        }
    }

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

    return this.pointerInput(adapterKey, rightGuardPx) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val startPos = down.position
            // Ignore system edge back gestures (16dp) & right-edge fast scroller handle zone (28dp)
            if (GridGestureStateMachine.isInsideEdgeGuard(startPos.x, size.width.toFloat(), sideBackGuardPx, rightGuardPx)) {
                return@awaitEachGesture
            }
            val initialHitId = hitExactMediaId(startPos) ?: return@awaitEachGesture
            val initialItem = currentItemsById[initialHitId] ?: return@awaitEachGesture

            val holdTimeoutMs = GridGestureStateMachine.HOLD_TIMEOUT_MS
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
                        if (hypot(change.position.x - startPos.x, change.position.y - startPos.y) > scrollSlopPx) {
                            movedPastSlop = true
                            break
                        }
                    }
                }
            } catch (_: PointerEventTimeoutCancellationException) {
                // Hold confirmed without scrolling or pinching
            }

            if (abortedMultiTouch || movedPastSlop) {
                return@awaitEachGesture
            }
            if (releasedEarly) {
                currentItemsById[initialHitId]?.let(currentOnTapItem)
                return@awaitEachGesture
            }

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
                val anchorKey = if (anchorIdx in ids.indices) ids[anchorIdx] else initialHitId
                val nextSet = DragSelectMath.computeDragRangeSelection(
                    orderedIds = ids,
                    idIndexMap = idxMap,
                    anchorId = anchorKey,
                    targetId = targetId,
                    preDragIds = preDragIds,
                    isDeselectDrag = isDeselectDrag
                ) ?: return
                if (nextSet != currentSelectedIds) {
                    if (emitTick) {
                        val now = System.currentTimeMillis()
                        if (now - lastTickTimeMs >= 30L) {
                            lastTickTimeMs = now
                            haptics.tick()
                        }
                    }
                    currentOnSelectedIdsChange(nextSet)
                }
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
                                val factor = ((edgeZonePx - y) / edgeZonePx).coerceIn(0.08f, 1f)
                                -maxAutoScrollPerFramePx * factor
                            }
                            y > vpH - edgeZonePx -> {
                                val factor = ((y - (vpH - edgeZonePx)) / edgeZonePx).coerceIn(0.08f, 1f)
                                maxAutoScrollPerFramePx * factor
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
            if (!currentSelectionMode) {
                isPeeking = true
                peekState.isTransitioningToSelect = false
                peekState.activeItem = initialItem
            } else {
                startDragSelection(initialHitId)
            }

            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.size >= 2) {
                        if (isPeeking) peekState.dismiss(toSelection = false)
                        break
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    currentPointerPos = change.position

                    if (!change.pressed) {
                        if (isPeeking) {
                            peekState.dismiss(toSelection = false)
                        }
                        break
                    }

                    change.consume()

                    if (isPeeking) {
                        val dx = change.position.x - startPos.x
                        val dy = change.position.y - startPos.y
                        if (hypot(dx, dy) > dragSelectSwitchPx) {
                            isPeeking = false
                            peekState.dismiss(toSelection = true)
                            haptics.bump()
                            val hovered = findClosestMediaId(change.position) ?: initialHitId
                            lastHoveredId = hovered
                            startDragSelection(hovered)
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
                if (isPeeking) peekState.dismiss(toSelection = false)
            }
        }
    }
}

/**
 * Touch handler for standalone tiles (LazyRow / LazyColumn circles):
 * - Tap -> [onTap]
 * - Hold 280ms (outside selection mode) -> opens [GridPeekState] preview
 * - Release -> closes preview
 * - Move > 14dp while holding -> fades preview (80ms) and triggers [onEnterSelection]
 */
@Composable
fun Modifier.gridPeekGesture(
    item: MediaItem,
    selectionMode: Boolean,
    peekState: GridPeekState,
    onTap: () -> Unit,
    onEnterSelection: ((MediaItem) -> Unit)? = null,
    onSelectionLongPress: (() -> Unit)? = null
): Modifier {
    val haptics = LocalUmbraHaptics.current
    val density = LocalDensity.current
    val scrollSlopPx = remember(density) { with(density) { GridGestureStateMachine.SCROLL_SLOP_DP.dp.toPx() } }
    val dragSwitchPx = remember(density) { with(density) { GridGestureStateMachine.PEEK_TO_DRAG_DP.dp.toPx() } }
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnEnterSelection by rememberUpdatedState(onEnterSelection)
    val currentOnSelLong by rememberUpdatedState(onSelectionLongPress)
    val currentItem by rememberUpdatedState(item)

    return this.pointerInput(item.id, selectionMode) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val startPos = down.position
            var peeking = false
            var movedPastSlop = false

            if (!selectionMode) {
                var releasedEarly = false
                try {
                    withTimeout(GridGestureStateMachine.HOLD_TIMEOUT_MS) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                releasedEarly = true
                                break
                            }
                            val dist = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                            if (dist > scrollSlopPx) {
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
                    peekState.isTransitioningToSelect = false
                    peekState.activeItem = currentItem
                }

                if (peeking) {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.pressed) {
                            change.consume()
                            val dist = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                            val enterSel = currentOnEnterSelection
                            if (enterSel != null && dist > dragSwitchPx) {
                                peekState.dismiss(toSelection = true)
                                haptics.bump()
                                enterSel(currentItem)
                                return@awaitEachGesture
                            }
                        } else {
                            peekState.dismiss(toSelection = false)
                            return@awaitEachGesture
                        }
                    }
                    peekState.dismiss(toSelection = false)
                }
            } else {
                var triggeredLong = false
                if (currentOnSelLong != null) {
                    var releasedEarly = false
                    try {
                        withTimeout(GridGestureStateMachine.HOLD_TIMEOUT_MS) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    releasedEarly = true
                                    break
                                }
                                val dist = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                                if (dist > scrollSlopPx) {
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
                        if (dist > scrollSlopPx) movedPastSlop = true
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
 * Long-press preview card:
 * - Instant 1536px q92 tier -> swaps to Stage 2 exact screen-fit original decode when ready
 * - Aspect-fit inside max(88% screen width) x max(68% screen height), >= 20dp safe margin
 * - 32dp rounded card, 1dp gradient hairline, surface backing (for transparent PNGs), 60% black scrim
 * - Standalone 56dp rounded info capsule 12dp below card with Sora numbers + favorite heart
 */
@Composable
fun UmbraGridPeekHost(
    state: GridPeekState,
    thumbVersion: Int = 0
) {
    val theme = LocalUmbraTheme.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val storage = remember(context) {
        (context.applicationContext as UmbraApplication).container.storageManager
    }

    var renderedItem by remember { mutableStateOf<MediaItem?>(null) }
    val anim = remember { Animatable(0f) }

    LaunchedEffect(state.activeItem, state.isTransitioningToSelect, theme.reduceMotion) {
        val target = state.activeItem
        if (target != null) {
            val isNew = renderedItem?.id != target.id
            renderedItem = target
            if (theme.reduceMotion) {
                anim.snapTo(1f)
            } else {
                if (isNew) anim.snapTo(0f)
                anim.animateTo(1f, tween(durationMillis = 140, easing = FastOutSlowInEasing))
            }
        } else if (renderedItem != null) {
            if (!theme.reduceMotion) {
                val exitMs = if (state.isTransitioningToSelect) {
                    GridGestureStateMachine.PEEK_TO_SELECT_FADE_MS.toInt()
                } else 100
                anim.animateTo(0f, tween(durationMillis = exitMs, easing = FastOutSlowInEasing))
            }
            renderedItem = null
        }
    }

    val item = renderedItem ?: return

    OverlayFullscreen(
        key = "grid_peek_preview",
        onDismiss = { state.dismiss(toSelection = false) }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.60f * anim.value))
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxCardW = (maxWidth * 0.88f).coerceAtMost(640.dp).coerceAtMost(maxWidth)
            val maxCardH = (maxHeight * 0.68f).coerceAtMost((maxHeight - 84.dp).coerceAtLeast(160.dp))
            val ratio = remember(item.id, item.width, item.height) {
                if (item.width > 0 && item.height > 0) {
                    (item.width.toFloat() / item.height.toFloat()).coerceIn(0.15f, 8f)
                } else 1f
            }

            var cardW = maxCardW
            var cardH = cardW / ratio
            if (cardH > maxCardH) {
                cardH = maxCardH
                cardW = (cardH * ratio).coerceAtMost(maxCardW)
            }
            cardW = cardW.coerceAtLeast(minOf(72.dp, maxCardW))
            cardH = cardH.coerceAtLeast(minOf(72.dp, maxCardH))

            val cardWPx = with(density) { cardW.toPx() }.roundToInt().coerceAtLeast(64)
            val cardHPx = with(density) { cardH.toPx() }.roundToInt().coerceAtLeast(64)

            val isAnimatedOrVector = remember(item.id, item.extension, item.mime) {
                OriginalImageDecoder.isAnimatedOrVector(item)
            }
            var stage2Entry by remember(item.id, thumbVersion, cardWPx, cardHPx) {
                mutableStateOf<ActiveBitmapPool.PooledBitmap?>(null)
            }
            DisposableEffect(item.id, thumbVersion, cardWPx, cardHPx) {
                onDispose {
                    ActiveBitmapPool.release(stage2Entry)
                    stage2Entry = null
                }
            }
            LaunchedEffect(item.id, thumbVersion, cardWPx, cardHPx, isAnimatedOrVector) {
                if (isAnimatedOrVector || item.type != MediaType.IMAGE) return@LaunchedEffect
                val decoded = OriginalImageDecoder.decodeStage2ScreenFit(
                    context = context,
                    storage = storage,
                    item = item,
                    thumbVersion = thumbVersion,
                    targetBoxWidthPx = cardWPx,
                    targetBoxHeightPx = cardHPx,
                    allowHardware = true,
                    surface = "Preview"
                )
                if (decoded != null) {
                    val prev = stage2Entry
                    stage2Entry = decoded
                    if (prev != null && prev !== decoded) {
                        ActiveBitmapPool.release(prev)
                    }
                }
            }

            val cardShape = RoundedCornerShape(32.dp)
            val borderBrush = remember(theme.isDark) {
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.06f))
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    val s = if (state.activeItem != null) 0.94f + 0.06f * anim.value else 1f
                    scaleX = s
                    scaleY = s
                    alpha = anim.value
                }
            ) {
                Box(
                    modifier = Modifier
                        .size(width = cardW, height = cardH)
                        .clip(cardShape)
                        .background(theme.surface)
                        .border(BorderStroke(1.dp, borderBrush), cardShape),
                    contentAlignment = Alignment.Center
                ) {
                    val stage1Req = remember(item.id, thumbVersion, context) {
                        ImageRequest.Builder(context)
                            .data(
                                VaultThumbKey(
                                    item = item,
                                    targetTierPx = 1536,
                                    version = thumbVersion,
                                    forceFullTier = true
                                )
                            )
                            .bitmapConfig(Bitmap.Config.ARGB_8888)
                            .precision(Precision.EXACT)
                            .crossfade(false)
                            .build()
                    }
                    val stage1Painter = rememberAsyncImagePainter(model = stage1Req)
                    LaunchedEffect(stage1Painter.state, item.id) {
                        if (stage1Painter.state is AsyncImagePainter.State.Success) {
                            OriginalImageDecoder.debugLogStage(1, item, "Preview", "tier=1536")
                        }
                    }

                    Image(
                        painter = stage1Painter,
                        contentDescription = item.originalName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (isAnimatedOrVector) {
                        val animReq = remember(item.uuid, thumbVersion, context) {
                            ImageRequest.Builder(context)
                                .data(VaultMediaKey(item = item, version = thumbVersion))
                                .size(CoilSize.ORIGINAL)
                                .precision(Precision.EXACT)
                                .bitmapConfig(Bitmap.Config.ARGB_8888)
                                .build()
                        }
                        val fullPainter = rememberAsyncImagePainter(model = animReq)
                        val fullAlpha by animateFloatAsState(
                            targetValue = if (fullPainter.state is AsyncImagePainter.State.Success) 1f else 0f,
                            animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 100),
                            label = "peek_anim_alpha"
                        )
                        Image(
                            painter = fullPainter,
                            contentDescription = item.originalName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = fullAlpha }
                        )
                    } else {
                        val currentS2 = stage2Entry
                        val s2Ready = currentS2 != null && !currentS2.bitmap.isRecycled
                        val s2Alpha by animateFloatAsState(
                            targetValue = if (s2Ready) 1f else 0f,
                            animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 100),
                            label = "peek_stage2_alpha"
                        )
                        if (s2Ready) {
                            Image(
                                bitmap = currentS2.bitmap.asImageBitmap(),
                                contentDescription = item.originalName,
                                contentScale = ContentScale.Fit,
                                filterQuality = FilterQuality.High,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = s2Alpha }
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

                Spacer(modifier = Modifier.height(12.dp))

                // Standalone Info Capsule (56dp tall, rounded, 92% surface, Sora numerals, favorite heart)
                val capsuleBorder = remember(theme.isDark) {
                    val base = if (theme.isDark) Color.White else Color.Black
                    Brush.linearGradient(listOf(base.copy(alpha = 0.16f), base.copy(alpha = 0.04f)))
                }
                Box(
                    modifier = Modifier
                        .widthIn(min = minOf(220.dp, maxCardW), max = maxCardW)
                        .height(56.dp)
                        .clip(CircleShape)
                        .background(theme.surface.copy(alpha = 0.92f), CircleShape)
                        .border(BorderStroke(1.dp, capsuleBorder), CircleShape)
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = item.originalName,
                                style = UmbraTextStyles.BodyM,
                                fontWeight = FontWeight.SemiBold,
                                color = theme.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val metaAnnotated = remember(item.id, item.dateTaken, item.width, item.height, item.size) {
                                buildPeekMetadataLine(item)
                            }
                            Text(
                                text = metaAnnotated,
                                style = UmbraTextStyles.Caption,
                                color = theme.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (item.isFavorite) {
                            PhIcon(
                                resId = UmbraIcons.HeartFill,
                                contentDescription = "Favorite",
                                tint = Color(0xFFFF6B6B),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun buildPeekMetadataLine(item: MediaItem): AnnotatedString {
    val dateStr = FormatUtils.formatMediumDate(item.dateTaken)
    val parts = buildList {
        add(dateStr)
        if (item.width > 0 && item.height > 0) {
            add("${item.width}×${item.height}")
        }
        if (item.size > 0L) {
            add(FormatUtils.formatBytes(item.size))
        }
    }
    val raw = parts.joinToString(" · ")
    val soraStyle = SpanStyle(
        fontFamily = SoraFontFamily,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum"
    )
    return buildAnnotatedString {
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c.isDigit() || c == '×') {
                val start = i
                while (i < raw.length && (raw[i].isDigit() || raw[i] == '.' || raw[i] == '×')) {
                    i++
                }
                pushStyle(soraStyle)
                append(raw.substring(start, i))
                pop()
            } else {
                append(c)
                i++
            }
        }
    }
}
