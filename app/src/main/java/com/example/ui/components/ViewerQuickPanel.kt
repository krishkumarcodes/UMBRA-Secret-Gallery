package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.vault.VaultThumbKey
import com.example.ui.theme.InstrumentSerifFamily
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.abs

private sealed interface OverviewGridEntry {
    val stableKey: String

    data class MonthHeader(
        override val stableKey: String,
        val label: String
    ) : OverviewGridEntry

    data class ThumbTile(
        override val stableKey: String,
        val snapshotIndex: Int,
        val mediaId: Long
    ) : OverviewGridEntry
}

/**
 * Redesigned Viewer Overview Panel (§4.3):
 * - Two stages: Half (~52% screen height) and Full (~92% screen height)
 * - Fixed layout size at Full height, translated smoothly via graphicsLayer { translationY } (zero per-frame remeasure)
 * - 64dp header ("Overview" Instrument Serif 26sp + Sora counter + CaretDown close button)
 * - 88dp quick actions row (filename Caption + three circular 56dp Favorite / Tag / Delete buttons)
 * - Full-snapshot lazy 4-column grid (6dp gaps, 16dp square tiles, month headers when date-sorted,
 *   2dp white ring on current photo, un-animated center scroll on open)
 */
@Composable
fun ViewerQuickPanel(
    orderedIds: List<Long>,
    resolveItem: (Long) -> MediaItem?,
    currentIndex: Int,
    currentItem: MediaItem,
    isFavorite: Boolean,
    readOnlyTrashMode: Boolean,
    isLiveDragging: Boolean = false,
    liveDragUpPx: Float = 0f,
    liveDragVelocityY: Float = 0f,
    thumbVersion: Int = 0,
    onProgressChange: (Float) -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenTags: () -> Unit,
    onDelete: () -> Unit,
    onRestoreTrash: () -> Unit = {},
    onSelectIndex: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    val haptics = LocalUmbraHaptics.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val safeIndex = currentIndex.coerceIn(0, (orderedIds.size - 1).coerceAtLeast(0))

    OverlayFullscreen(
        key = "viewer_overview_panel",
        onDismiss = onDismiss
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val screenHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val halfPx = (screenHeightPx * 0.52f).coerceAtLeast(with(density) { 290.dp.toPx() })
            val fullPx = (screenHeightPx * 0.92f).coerceAtLeast(halfPx + with(density) { 120.dp.toPx() })
            val fullDp = with(density) { fullPx.toDp() }

            val visibleHeightAnim = remember { Animatable(0f) }

            suspend fun springTo(targetPx: Float, closeAfter: Boolean = false) {
                val spec = if (theme.reduceMotion) {
                    tween<Float>(0)
                } else {
                    spring(
                        stiffness = Spring.StiffnessMedium,
                        dampingRatio = 0.86f
                    )
                }
                visibleHeightAnim.animateTo(targetPx.coerceIn(0f, fullPx), spec)
                if (closeAfter) {
                    currentOnDismiss()
                }
            }

            // Track live 1:1 photo swipe-up drag, then settle on release (§4.2)
            LaunchedEffect(isLiveDragging) {
                if (!isLiveDragging) {
                    val thresholdPx = with(density) { 56.dp.toPx() }
                    val flingVelPx = with(density) { 700.dp.toPx() }
                    if (visibleHeightAnim.value == 0f && liveDragUpPx <= 0f) {
                        // Opened via handle pill tap / click: open straight to Half stage
                        springTo(halfPx)
                    } else if (liveDragUpPx >= thresholdPx || liveDragVelocityY <= -flingVelPx) {
                        visibleHeightAnim.snapTo(liveDragUpPx.coerceIn(0f, fullPx))
                        val target = if (liveDragUpPx > (halfPx + fullPx) * 0.5f) fullPx else halfPx
                        springTo(target)
                    } else {
                        visibleHeightAnim.snapTo(liveDragUpPx.coerceIn(0f, fullPx))
                        springTo(0f, closeAfter = true)
                    }
                }
            }

            LaunchedEffect(isLiveDragging, liveDragUpPx) {
                if (isLiveDragging) {
                    visibleHeightAnim.snapTo(liveDragUpPx.coerceIn(0f, fullPx))
                }
            }

            LaunchedEffect(visibleHeightAnim.value, fullPx) {
                onProgressChange((visibleHeightAnim.value / halfPx).coerceIn(0f, 1f))
            }

            DisposableEffect(Unit) {
                onDispose { onProgressChange(0f) }
            }

            val isAtFull by remember(fullPx) {
                derivedStateOf { visibleHeightAnim.value >= fullPx - with(density) { 12.dp.toPx() } }
            }

            // Scrim: black 50% scaled smoothly with visible panel height
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val frac = (visibleHeightAnim.value / halfPx).coerceIn(0f, 1f)
                        alpha = frac * 0.50f
                    }
                    .background(Color.Black)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        scope.launch { springTo(0f, closeAfter = true) }
                    }
            )

            // Build full-snapshot grouped entries off the main thread when snapshot changes
            val entries by produceState<List<OverviewGridEntry>>(
                initialValue = remember(orderedIds) {
                    orderedIds.mapIndexed { idx, id ->
                        OverviewGridEntry.ThumbTile(
                            stableKey = "t_$id",
                            snapshotIndex = idx,
                            mediaId = id
                        )
                    }
                },
                orderedIds
            ) {
                value = withContext(Dispatchers.Default) {
                    if (orderedIds.isEmpty()) return@withContext emptyList()
                    val resolved = orderedIds.map { resolveItem(it) }
                    val validDates = resolved.mapNotNull { it?.dateTaken }
                    val isDateOrdered = validDates.size >= 2 && (
                        (0 until validDates.lastIndex).all { validDates[it] >= validDates[it + 1] } ||
                            (0 until validDates.lastIndex).all { validDates[it] <= validDates[it + 1] }
                        )

                    if (!isDateOrdered) {
                        orderedIds.mapIndexed { idx, id ->
                            OverviewGridEntry.ThumbTile("t_$id", idx, id)
                        }
                    } else {
                        val cal = Calendar.getInstance()
                        val built = ArrayList<OverviewGridEntry>(orderedIds.size + 24)
                        var lastMonthKey = ""
                        orderedIds.forEachIndexed { idx, id ->
                            val item = resolved[idx]
                            if (item != null) {
                                cal.timeInMillis = item.dateTaken
                                val mKey = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.MONTH)}"
                                if (mKey != lastMonthKey) {
                                    lastMonthKey = mKey
                                    built.add(
                                        OverviewGridEntry.MonthHeader(
                                            stableKey = "mh_${mKey}_$idx",
                                            label = FormatUtils.formatMonthYear(item.dateTaken)
                                        )
                                    )
                                }
                            }
                            built.add(OverviewGridEntry.ThumbTile("t_$id", idx, id))
                        }
                        built
                    }
                }
            }

            val gridState = rememberLazyGridState()
            var centeredStageDone by remember { mutableIntStateOf(0) }
            LaunchedEffect(entries) {
                if (entries.isNotEmpty()) {
                    val hasHeaders = entries.any { it is OverviewGridEntry.MonthHeader }
                    val stage = if (hasHeaders) 2 else 1
                    if (stage > centeredStageDone) {
                        centeredStageDone = stage
                        val entryPos = entries.indexOfFirst {
                            it is OverviewGridEntry.ThumbTile && it.snapshotIndex == safeIndex
                        }.coerceAtLeast(0)
                        gridState.scrollToItem((entryPos - 4).coerceAtLeast(0))
                    }
                }
            }

            // Nested scroll coordination: grid scrolls only when sheet is at Full & not dragging down from top
            val nestedScrollConnection = remember(halfPx, fullPx, gridState) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        val dy = available.y
                        val curH = visibleHeightAnim.value
                        if (dy < 0f && curH < fullPx - 1f) {
                            val nextH = (curH - dy).coerceIn(0f, fullPx)
                            val consumedUp = nextH - curH
                            scope.launch { visibleHeightAnim.snapTo(nextH) }
                            return Offset(0f, -consumedUp)
                        }
                        if (dy > 0f && gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0) {
                            val nextH = (curH - dy).coerceIn(0f, fullPx)
                            val consumedDown = curH - nextH
                            scope.launch { visibleHeightAnim.snapTo(nextH) }
                            return Offset(0f, consumedDown)
                        }
                        return Offset.Zero
                    }

                    override suspend fun onPreFling(available: Velocity): Velocity {
                        val h = visibleHeightAnim.value
                        val vy = available.y
                        val atTop = gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0
                        if (h < fullPx - 2f || (atTop && vy > 250f)) {
                            val flingDownPx = with(density) { 600.dp.toPx() }
                            val flingUpPx = with(density) { -600.dp.toPx() }
                            when {
                                vy > flingDownPx || h < halfPx * 0.65f -> springTo(0f, closeAfter = true)
                                vy < flingUpPx || h > (halfPx + fullPx) * 0.5f -> springTo(fullPx)
                                else -> springTo(halfPx)
                            }
                            return available
                        }
                        return Velocity.Zero
                    }
                }
            }

            val sheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .height(fullDp)
                    .graphicsLayer {
                        translationY = (fullPx - visibleHeightAnim.value).coerceAtLeast(0f)
                    }
                    .clip(sheetShape)
                    .background(theme.surface)
                    .border(1.dp, theme.hairline, sheetShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .nestedScroll(nestedScrollConnection)
                    .displayCutoutPadding()
                    .semantics {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = "Overview, photo ${safeIndex + 1} of ${orderedIds.size}"
                    }
                    .testTag("viewer_overview_panel")
            ) {
                // Drag handle + 64dp Header area
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(halfPx, fullPx) {
                            val tracker = VelocityTracker()
                            detectVerticalDragGestures(
                                onDragStart = { tracker.resetTracking() },
                                onDragEnd = {
                                    val velY = tracker.calculateVelocity().y
                                    val h = visibleHeightAnim.value
                                    val flingDown = with(density) { 600.dp.toPx() }
                                    val flingUp = with(density) { -600.dp.toPx() }
                                    scope.launch {
                                        when {
                                            velY > flingDown || h < halfPx * 0.65f -> springTo(0f, closeAfter = true)
                                            velY < flingUp || h > (halfPx + fullPx) * 0.5f -> springTo(fullPx)
                                            else -> springTo(halfPx)
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        val target = if (visibleHeightAnim.value > (halfPx + fullPx) * 0.5f) fullPx else halfPx
                                        springTo(target)
                                    }
                                }
                            ) { change, dragAmount ->
                                tracker.addPosition(change.uptimeMillis, change.position)
                                scope.launch {
                                    visibleHeightAnim.snapTo((visibleHeightAnim.value - dragAmount).coerceIn(0f, fullPx))
                                }
                            }
                        }
                        .padding(horizontal = 20.dp)
                ) {
                    // 40×5dp drag handle at the top
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(40.dp)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(theme.textTertiary.copy(alpha = 0.45f))
                        )
                    }

                    // Header (64dp): "Overview" Instrument Serif 26sp + Sora counter + 36dp CaretDown button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (readOnlyTrashMode) "Trash overview" else "Overview",
                            style = UmbraTextStyles.displaySerif(26f),
                            color = theme.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${FormatUtils.formatCount(safeIndex + 1)} / ${FormatUtils.formatCount(orderedIds.size)}",
                            style = UmbraTextStyles.NumeralsTabularM.copy(
                                fontFamily = SoraFontFamily,
                                fontSize = 14.sp
                            ),
                            color = theme.textSecondary,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(theme.surfaceRaised, CircleShape)
                                .border(1.dp, theme.hairline, CircleShape)
                                .clickable {
                                    haptics.tick()
                                    scope.launch { springTo(0f, closeAfter = true) }
                                }
                                .testTag("overview_close_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            PhIcon(
                                resId = UmbraIcons.CaretDown,
                                contentDescription = "Close overview",
                                tint = theme.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Quick actions row (88dp + filename caption above)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = currentItem.originalName,
                        style = UmbraTextStyles.Caption,
                        color = theme.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(88.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (readOnlyTrashMode) {
                            OverviewCircleAction(
                                iconRes = UmbraIcons.ArrowCounterClockwise,
                                label = "Restore",
                                tint = theme.textPrimary,
                                activeBackground = null,
                                testTag = "overview_restore_btn",
                                onClick = {
                                    haptics.confirm()
                                    onRestoreTrash()
                                    scope.launch { springTo(0f, closeAfter = true) }
                                }
                            )
                            OverviewCircleAction(
                                iconRes = UmbraIcons.Trash,
                                label = "Delete forever",
                                tint = UmbraColors.Destructive,
                                activeBackground = UmbraColors.Destructive.copy(alpha = 0.14f),
                                testTag = "overview_delete_forever_btn",
                                onClick = {
                                    haptics.bump()
                                    onDelete()
                                    scope.launch { springTo(0f, closeAfter = true) }
                                }
                            )
                        } else {
                            OverviewCircleAction(
                                iconRes = if (isFavorite) UmbraIcons.HeartFill else UmbraIcons.Heart,
                                label = "Favorite",
                                tint = if (isFavorite) Color(0xFFFF5A6E) else theme.textPrimary,
                                activeBackground = if (isFavorite) Color(0xFFFF5A6E).copy(alpha = 0.14f) else null,
                                testTag = "overview_fav_btn",
                                onClick = {
                                    haptics.tick()
                                    onToggleFavorite()
                                }
                            )
                            OverviewCircleAction(
                                iconRes = UmbraIcons.Tag,
                                label = "Tag",
                                tint = theme.textPrimary,
                                activeBackground = null,
                                testTag = "overview_tag_btn",
                                onClick = {
                                    haptics.tick()
                                    scope.launch {
                                        springTo(0f, closeAfter = true)
                                        onOpenTags()
                                    }
                                }
                            )
                            OverviewCircleAction(
                                iconRes = UmbraIcons.Trash,
                                label = "Delete",
                                tint = UmbraColors.Destructive,
                                activeBackground = UmbraColors.Destructive.copy(alpha = 0.12f),
                                testTag = "overview_delete_btn",
                                onClick = {
                                    haptics.bump()
                                    onDelete()
                                }
                            )
                        }
                    }
                }

                HorizontalDivider(
                    thickness = 1.dp,
                    color = theme.hairline,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )

                // Subheader "All photos" + full-snapshot 4-column grid
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (readOnlyTrashMode) "Trash items" else "All photos",
                        style = UmbraTextStyles.BodyM,
                        fontWeight = FontWeight.Medium,
                        color = theme.textPrimary
                    )
                    Text(
                        text = FormatUtils.formatCount(orderedIds.size),
                        style = UmbraTextStyles.NumeralsTabularM,
                        color = theme.textSecondary
                    )
                }

                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(4),
                    userScrollEnabled = isAtFull,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        bottom = navBottom + 24.dp
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("overview_grid")
                ) {
                    items(
                        items = entries,
                        key = { it.stableKey },
                        span = { entry ->
                            when (entry) {
                                is OverviewGridEntry.MonthHeader -> GridItemSpan(4)
                                is OverviewGridEntry.ThumbTile -> GridItemSpan(1)
                            }
                        }
                    ) { entry ->
                        when (entry) {
                            is OverviewGridEntry.MonthHeader -> {
                                Text(
                                    text = entry.label,
                                    style = UmbraTextStyles.BodyM.copy(fontSize = 14.sp),
                                    color = theme.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                                )
                            }
                            is OverviewGridEntry.ThumbTile -> {
                                val neighbor = resolveItem(entry.mediaId)
                                val isCurrent = entry.snapshotIndex == safeIndex
                                val tileShape = RoundedCornerShape(16.dp)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(tileShape)
                                        .background(theme.surfaceRaised)
                                        .then(
                                            if (isCurrent) {
                                                Modifier.border(2.dp, Color.White, tileShape)
                                            } else {
                                                Modifier.border(1.dp, theme.hairline, tileShape)
                                            }
                                        )
                                        .clickable {
                                            haptics.tick()
                                            onSelectIndex(entry.snapshotIndex)
                                            scope.launch { springTo(0f, closeAfter = true) }
                                        }
                                ) {
                                    if (neighbor != null) {
                                        Image(
                                            painter = rememberAsyncImagePainter(
                                                model = VaultThumbKey(
                                                    item = neighbor,
                                                    targetTierPx = 160,
                                                    version = thumbVersion
                                                )
                                            ),
                                            contentDescription = neighbor.originalName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (neighbor.isFavorite) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(4.dp)
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.45f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                PhIcon(
                                                    resId = UmbraIcons.HeartFill,
                                                    contentDescription = "Favorite",
                                                    tint = Color(0xFFFF5A6E),
                                                    modifier = Modifier.size(10.dp)
                                                )
                                            }
                                        }
                                        if (neighbor.type == MediaType.VIDEO) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(4.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.65f))
                                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = FormatUtils.formatDuration(neighbor.duration),
                                                    style = UmbraTextStyles.NumeralsBadge,
                                                    color = Color.White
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
        }
    }
}

@Composable
private fun OverviewCircleAction(
    @DrawableRes iconRes: Int,
    label: String,
    tint: Color,
    activeBackground: Color?,
    testTag: String,
    onClick: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(activeBackground ?: theme.surfaceRaised, CircleShape)
                .border(1.dp, theme.hairline, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            PhIcon(
                resId = iconRes,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = UmbraTextStyles.Caption,
            color = if (tint == UmbraColors.Destructive) UmbraColors.Destructive else theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
