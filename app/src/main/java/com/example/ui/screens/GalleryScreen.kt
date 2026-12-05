package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.example.data.db.AlbumWithStats
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.prefs.GridViewMode
import com.example.ui.components.AppCircleButton
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.CollectionHeader
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FormatUtils
import com.example.ui.components.GlassCircleButton
import com.example.ui.components.GlassSurface
import com.example.ui.components.LocalOverlayController
import com.example.ui.components.LocalUmbraHaptics
import com.example.ui.components.MediaThumbnailBox
import com.example.ui.components.OverlayBottomSheet
import com.example.ui.components.PhIcon
import com.example.ui.components.UmbraGridPeekHost
import com.example.ui.components.UmbraIcons
import com.example.ui.components.UmbraMenuItem
import com.example.ui.components.gridPeekGesture
import com.example.ui.components.rememberGridPeekState
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class MediaSortOption(val label: String) {
    NEWEST("Newest first"),
    OLDEST("Oldest first"),
    NAME("Name A–Z"),
    SIZE("Largest first"),
    DATE_IMPORTED("Recently imported"),
    TYPE("Type")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryScreen(
    title: String = "Gallery",
    media: List<MediaItem>,
    pagedMediaProvider: ((MediaSortOption) -> Flow<PagingData<MediaItem>>)? = null,
    totalItemCountOverride: Int? = null,
    thumbVersion: Int = 0,
    albums: List<AlbumWithStats>,
    initialMode: GridViewMode,
    previewOnLongPress: Boolean = true,
    scrollToMediaId: Long? = null,
    scrollToNonce: Int = 0,
    preservedSelectedIds: Set<Long>? = null,
    preservedSelectionNonce: Int = 0,
    showBackButton: Boolean = false,
    onBack: () -> Unit = {},
    onScrollDirectionChange: (Boolean) -> Unit,
    onModalStateChange: (Boolean) -> Unit = {},
    onOpenMedia: (MediaItem, List<Long>) -> Unit,
    onCompareItems: (MediaItem, MediaItem) -> Unit = { _, _ -> },
    onOpenCleanup: () -> Unit,
    onOpenSearch: () -> Unit,
    onImportClick: () -> Unit = {},
    onMoveToAlbum: (List<Long>, Long?) -> Unit,
    onSetFavorites: (List<Long>, Boolean) -> Unit,
    onShareItems: (List<MediaItem>) -> Unit,
    onExportItems: (List<MediaItem>) -> Unit,
    onDeleteItems: (List<Long>) -> Unit,
    onLockItems: (List<Long>, Boolean) -> Unit,
    onSetAsBackground: (MediaItem) -> Unit
) {
    val theme = LocalUmbraTheme.current
    val overlay = LocalOverlayController.current
    val haptics = LocalUmbraHaptics.current
    val scope = rememberCoroutineScope()
    val peekState = rememberGridPeekState()

    var sortOption by remember { mutableStateOf(MediaSortOption.NEWEST) }
    var viewMode by remember(initialMode) {
        mutableStateOf(
            when (initialMode) {
                GridViewMode.MASONRY_2 -> GridViewMode.MASONRY_2
                GridViewMode.TIMELINE -> GridViewMode.TIMELINE
                else -> GridViewMode.GRID_3
            }
        )
    }
    var pinchColumns by remember { mutableIntStateOf(if (initialMode == GridViewMode.GRID_4) 4 else 3) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showMoveSheet by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(preservedSelectionNonce) {
        if (preservedSelectionNonce > 0 && !preservedSelectedIds.isNullOrEmpty()) {
            selectedIds = preservedSelectedIds
            selectionMode = true
        }
    }

    LaunchedEffect(showMoveSheet) {
        onModalStateChange(showMoveSheet)
    }

    val pagedFlow = remember(pagedMediaProvider, sortOption) {
        pagedMediaProvider?.invoke(sortOption)
    }
    val lazyPagingItems = pagedFlow?.collectAsLazyPagingItems()

    val sortedMedia = remember(media, sortOption) {
        when (sortOption) {
            MediaSortOption.NEWEST -> media.sortedByDescending { it.dateTaken }
            MediaSortOption.OLDEST -> media.sortedBy { it.dateTaken }
            MediaSortOption.NAME -> media.sortedBy { it.originalName.lowercase() }
            MediaSortOption.SIZE -> media.sortedByDescending { it.size }
            MediaSortOption.DATE_IMPORTED -> media.sortedByDescending { it.dateImported }
            MediaSortOption.TYPE -> media.sortedBy { it.type }
        }
    }
    val orderedIds = remember(sortedMedia) { sortedMedia.map { it.id } }

    val displayCount = totalItemCountOverride ?: if (lazyPagingItems != null) {
        maxOf(lazyPagingItems.itemCount, sortedMedia.size)
    } else sortedMedia.size

    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = 64.dp + 12.dp + navBottomInset + 24.dp

    val gridState = rememberLazyGridState()
    val staggeredState = rememberLazyStaggeredGridState()

    val timelineGrouped = remember(sortedMedia) {
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        sortedMedia.groupBy { fmt.format(Date(it.dateTaken)) }
    }

    LaunchedEffect(scrollToNonce) {
        if (scrollToNonce <= 0 || scrollToMediaId == null) return@LaunchedEffect
        when (viewMode) {
            GridViewMode.MASONRY_2 -> {
                val snapIdx = lazyPagingItems?.itemSnapshotList?.items?.indexOfFirst { it?.id == scrollToMediaId }
                val idx = if (snapIdx != null && snapIdx >= 0) snapIdx else sortedMedia.indexOfFirst { it.id == scrollToMediaId }
                if (idx >= 0) staggeredState.scrollToItem(idx)
            }
            GridViewMode.TIMELINE -> {
                var slot = 0
                var targetSlot = -1
                for ((_, groupItems) in timelineGrouped) {
                    slot += 1 // header
                    val idxInGroup = groupItems.indexOfFirst { it.id == scrollToMediaId }
                    if (idxInGroup >= 0) {
                        targetSlot = slot + idxInGroup
                        break
                    }
                    slot += groupItems.size
                }
                if (targetSlot >= 0) gridState.scrollToItem(targetSlot)
            }
            else -> {
                val snapIdx = lazyPagingItems?.itemSnapshotList?.items?.indexOfFirst { it?.id == scrollToMediaId }
                val idx = if (snapIdx != null && snapIdx >= 0) snapIdx else sortedMedia.indexOfFirst { it.id == scrollToMediaId }
                if (idx >= 0) gridState.scrollToItem(idx)
            }
        }
    }

    var prevIdx by remember { mutableIntStateOf(0) }
    var prevOff by remember { mutableIntStateOf(0) }
    val scrollDir by remember {
        derivedStateOf {
            val idx = if (viewMode == GridViewMode.MASONRY_2) staggeredState.firstVisibleItemIndex else gridState.firstVisibleItemIndex
            val off = if (viewMode == GridViewMode.MASONRY_2) staggeredState.firstVisibleItemScrollOffset else gridState.firstVisibleItemScrollOffset
            val down = if (idx != prevIdx) idx > prevIdx else off > prevOff + 14
            val up = if (idx != prevIdx) idx < prevIdx else off < prevOff - 14
            prevIdx = idx
            prevOff = off
            when {
                idx == 0 && off < 40 -> true
                down -> false
                up -> true
                else -> null
            }
        }
    }
    LaunchedEffect(scrollDir, selectionMode) {
        if (selectionMode) onScrollDirectionChange(false) else scrollDir?.let(onScrollDirectionChange)
    }

    val pinchState = rememberTransformableState { zoomChange, _, _ ->
        if (zoomChange > 1.08f && pinchColumns > 2) {
            pinchColumns = (pinchColumns - 1).coerceIn(2, 6)
            viewMode = GridViewMode.GRID_3
        } else if (zoomChange < 0.92f && pinchColumns < 6) {
            pinchColumns = (pinchColumns + 1).coerceIn(2, 6)
            viewMode = GridViewMode.GRID_3
        }
    }

    fun toggleSelect(id: Long) {
        haptics.tick()
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
        if (selectedIds.isEmpty()) selectionMode = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .transformable(state = pinchState)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GalleryTopControls(
                title = title,
                count = displayCount,
                showBackButton = showBackButton,
                selectionMode = selectionMode,
                selectedCount = selectedIds.size,
                viewMode = viewMode,
                sortOption = sortOption,
                onOpenSortMenu = { bounds ->
                    val items = MediaSortOption.entries.map { opt ->
                        UmbraMenuItem(
                            id = "sort_${opt.name}",
                            label = opt.label,
                            iconRes = if (opt == sortOption) UmbraIcons.Check else UmbraIcons.ArrowsDownUp,
                            onClick = { sortOption = opt }
                        )
                    } + UmbraMenuItem(
                        id = "cleanup_dups",
                        label = "Clean up duplicates",
                        iconRes = UmbraIcons.SparkleDuotone,
                        dividerBefore = true,
                        onClick = onOpenCleanup
                    )
                    overlay.showPopupMenu(
                        key = "gallery_sort_menu",
                        anchorBounds = bounds,
                        items = items,
                        onDismiss = {}
                    )
                },
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onToggleSelectMode = {
                    selectionMode = !selectionMode
                    if (!selectionMode) selectedIds = emptySet()
                },
                onSelectAll = { selectedIds = sortedMedia.map { it.id }.toSet() },
                onSelectViewMode = { viewMode = it }
            )

            val isEmptyAll = if (lazyPagingItems != null) {
                lazyPagingItems.itemCount == 0 && sortedMedia.isEmpty()
            } else sortedMedia.isEmpty()

            if (isEmptyAll) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomClearance),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateView(
                        iconRes = UmbraIcons.ImagesDuotone,
                        title = UmbraTextStyles.serifWithItalic("Nothing here ", "yet."),
                        subtitle = "Import photos or videos to keep them private inside UMBRA.",
                        actionLabel = "Import media",
                        onAction = onImportClick
                    )
                }
            } else {
                when (viewMode) {
                    GridViewMode.MASONRY_2 -> {
                        LazyVerticalStaggeredGrid(
                            state = staggeredState,
                            columns = StaggeredGridCells.Fixed(2),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = bottomClearance),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalItemSpacing = 6.dp,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (lazyPagingItems != null) {
                                items(
                                    count = lazyPagingItems.itemCount,
                                    key = lazyPagingItems.itemKey { it.id },
                                    contentType = lazyPagingItems.itemContentType { it.type }
                                ) { idx ->
                                    val item = lazyPagingItems[idx] ?: return@items
                                    val aspect = if (item.width > 0 && item.height > 0) {
                                        (item.width.toFloat() / item.height.toFloat()).coerceIn(0.6f, 1.55f)
                                    } else if (item.id % 2L == 0L) 0.78f else 1.1f

                                    MediaThumbnailBox(
                                        item = item,
                                        cornerRadius = 16.dp,
                                        isSelected = item.id in selectedIds,
                                        selectionMode = selectionMode,
                                        thumbVersion = thumbVersion,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(aspect)
                                            .gridPeekGesture(
                                                item = item,
                                                peekEnabled = previewOnLongPress,
                                                selectionMode = selectionMode,
                                                peekState = peekState,
                                                onTap = {
                                                    if (selectionMode) toggleSelect(item.id)
                                                    else onOpenMedia(item, orderedIds)
                                                },
                                                onOpenViewer = { onOpenMedia(it, orderedIds) }
                                            )
                                    )
                                }
                            } else {
                                staggeredItems(sortedMedia, key = { it.id }, contentType = { it.type }) { item ->
                                    val aspect = if (item.width > 0 && item.height > 0) {
                                        (item.width.toFloat() / item.height.toFloat()).coerceIn(0.6f, 1.55f)
                                    } else if (item.id % 2L == 0L) 0.78f else 1.1f

                                    MediaThumbnailBox(
                                        item = item,
                                        cornerRadius = 16.dp,
                                        isSelected = item.id in selectedIds,
                                        selectionMode = selectionMode,
                                        thumbVersion = thumbVersion,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(aspect)
                                            .gridPeekGesture(
                                                item = item,
                                                peekEnabled = previewOnLongPress,
                                                selectionMode = selectionMode,
                                                peekState = peekState,
                                                onTap = {
                                                    if (selectionMode) toggleSelect(item.id)
                                                    else onOpenMedia(item, orderedIds)
                                                },
                                                onOpenViewer = { onOpenMedia(it, orderedIds) }
                                            )
                                    )
                                }
                            }
                        }
                    }

                    GridViewMode.TIMELINE -> {
                        val timelineRanges = remember(timelineGrouped) {
                            var cursor = 0
                            timelineGrouped.entries.map { (label, groupItems) ->
                                val start = cursor
                                cursor += 1 + groupItems.size
                                Triple(start until cursor, label, groupItems.size)
                            }
                        }
                        val activeStickyGroup by remember(timelineRanges) {
                            derivedStateOf {
                                val firstIdx = gridState.firstVisibleItemIndex
                                val firstOff = gridState.firstVisibleItemScrollOffset
                                if (firstIdx == 0 && firstOff <= 8) null
                                else timelineRanges.firstOrNull { firstIdx in it.first }
                            }
                        }

                        Box(modifier = Modifier.fillMaxSize()) {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(3),
                                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottomClearance),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                timelineGrouped.forEach { (dateLabel, groupItems) ->
                                    item(span = { GridItemSpan(3) }) {
                                        TimelineDateHeaderRow(
                                            dateLabel = dateLabel,
                                            count = groupItems.size,
                                            modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)
                                        )
                                    }
                                    items(groupItems, key = { it.id }, contentType = { it.type }) { item ->
                                        MediaThumbnailBox(
                                            item = item,
                                            cornerRadius = 16.dp,
                                            isSelected = item.id in selectedIds,
                                            selectionMode = selectionMode,
                                            thumbVersion = thumbVersion,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .gridPeekGesture(
                                                    item = item,
                                                    peekEnabled = previewOnLongPress,
                                                    selectionMode = selectionMode,
                                                    peekState = peekState,
                                                    onTap = {
                                                        if (selectionMode) toggleSelect(item.id)
                                                        else onOpenMedia(item, orderedIds)
                                                    },
                                                    onOpenViewer = { onOpenMedia(it, orderedIds) }
                                                )
                                        )
                                    }
                                }
                            }

                            activeStickyGroup?.let { (_, stickyLabel, stickyCount) ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.TopCenter)
                                        .background(theme.bg)
                                ) {
                                    TimelineDateHeaderRow(
                                        dateLabel = stickyLabel,
                                        count = stickyCount,
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                                    )
                                    HorizontalDivider(color = theme.hairline, thickness = 0.5.dp)
                                }
                            }
                        }
                    }

                    else -> {
                        val cols = pinchColumns.coerceIn(2, 6)
                        var dragSelectInitial by remember { mutableStateOf<Set<Long>>(emptySet()) }
                        var dragAnchorIdx by remember { mutableIntStateOf(-1) }

                        fun findGridIndexAt(x: Float, y: Float): Int? {
                            val hit = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                x >= info.offset.x && x <= info.offset.x + info.size.width &&
                                    y >= info.offset.y && y <= info.offset.y + info.size.height
                            }
                            return hit?.index
                        }

                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(cols),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = bottomClearance),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (selectionMode) {
                                        Modifier.pointerInput(lazyPagingItems?.itemCount, sortedMedia.size, true) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { offset ->
                                                    val startIdx = findGridIndexAt(offset.x, offset.y)
                                                        ?: return@detectDragGesturesAfterLongPress
                                                    val startItem = if (lazyPagingItems != null) {
                                                        if (startIdx in 0 until lazyPagingItems.itemCount) lazyPagingItems.peek(startIdx) else null
                                                    } else {
                                                        sortedMedia.getOrNull(startIdx)
                                                    }
                                                    if (startItem != null) {
                                                        haptics.bump()
                                                        dragAnchorIdx = startIdx
                                                        dragSelectInitial = selectedIds + startItem.id
                                                        selectedIds = dragSelectInitial
                                                    }
                                                },
                                                onDrag = { change, _ ->
                                                    val curIdx = findGridIndexAt(change.position.x, change.position.y)
                                                    if (curIdx != null && dragAnchorIdx >= 0) {
                                                        val lo = minOf(dragAnchorIdx, curIdx)
                                                        val hi = maxOf(dragAnchorIdx, curIdx)
                                                        val rangeIds = mutableSetOf<Long>()
                                                        for (i in lo..hi) {
                                                            val it = if (lazyPagingItems != null) {
                                                                if (i in 0 until lazyPagingItems.itemCount) lazyPagingItems.peek(i) else null
                                                            } else sortedMedia.getOrNull(i)
                                                            if (it != null) rangeIds.add(it.id)
                                                        }
                                                        selectedIds = dragSelectInitial + rangeIds
                                                    }
                                                },
                                                onDragEnd = { dragAnchorIdx = -1 },
                                                onDragCancel = { dragAnchorIdx = -1 }
                                            )
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            if (lazyPagingItems != null) {
                                items(
                                    count = lazyPagingItems.itemCount,
                                    key = lazyPagingItems.itemKey { it.id },
                                    contentType = lazyPagingItems.itemContentType { it.type }
                                ) { idx ->
                                    val item = lazyPagingItems[idx] ?: return@items
                                    MediaThumbnailBox(
                                        item = item,
                                        cornerRadius = 16.dp,
                                        isSelected = item.id in selectedIds,
                                        selectionMode = selectionMode,
                                        thumbVersion = thumbVersion,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .gridPeekGesture(
                                                item = item,
                                                peekEnabled = previewOnLongPress,
                                                selectionMode = selectionMode,
                                                peekState = peekState,
                                                onTap = {
                                                    if (selectionMode) toggleSelect(item.id)
                                                    else onOpenMedia(item, orderedIds)
                                                },
                                                onOpenViewer = { onOpenMedia(it, orderedIds) }
                                            )
                                    )
                                }
                            } else {
                                items(sortedMedia, key = { it.id }, contentType = { it.type }) { item ->
                                    MediaThumbnailBox(
                                        item = item,
                                        cornerRadius = 16.dp,
                                        isSelected = item.id in selectedIds,
                                        selectionMode = selectionMode,
                                        thumbVersion = thumbVersion,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .gridPeekGesture(
                                                item = item,
                                                peekEnabled = previewOnLongPress,
                                                selectionMode = selectionMode,
                                                peekState = peekState,
                                                onTap = {
                                                    if (selectionMode) toggleSelect(item.id)
                                                    else onOpenMedia(item, orderedIds)
                                                },
                                                onOpenViewer = { onOpenMedia(it, orderedIds) }
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Fast-scroll handle + floating Sora date bubble on right edge
        val totalScrollable = sortedMedia.size
        if (totalScrollable > 15 && viewMode != GridViewMode.MASONRY_2) {
            BoxWithConstraints(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(top = 112.dp, bottom = bottomClearance, end = 4.dp)
                    .width(24.dp)
                    .fillMaxHeight()
                    .pointerInput(totalScrollable) {
                        detectVerticalDragGestures(
                            onDragEnd = { scrubProgress = null },
                            onDragCancel = { scrubProgress = null }
                        ) { change, _ ->
                            val frac = (change.position.y / size.height).coerceIn(0f, 1f)
                            scrubProgress = frac
                            val idx = (frac * (totalScrollable - 1)).toInt().coerceIn(0, sortedMedia.lastIndex)
                            scope.launch { gridState.scrollToItem(idx) }
                        }
                    }
            ) {
                val trackHeight = maxHeight
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(4.dp)
                        .fillMaxHeight(0.75f)
                        .clip(CircleShape)
                        .background(theme.textTertiary.copy(alpha = 0.35f))
                )
                scrubProgress?.let { p ->
                    val idx = (p * (totalScrollable - 1)).toInt().coerceIn(0, sortedMedia.lastIndex)
                    val dateStr = SimpleDateFormat("dd MMM yy", Locale.getDefault()).format(Date(sortedMedia[idx].dateTaken))
                    GlassSurface(
                        shape = CircleShape,
                        modifier = Modifier
                            .offset { IntOffset(-126, (p * (trackHeight.toPx() - 72f)).toInt()) }
                    ) {
                        Text(
                            text = dateStr,
                            style = UmbraTextStyles.NumeralsTabularM,
                            color = theme.textPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Bottom Multi-Select Glass Action Bar
        if (selectionMode) {
            val selectedItems = sortedMedia.filter { it.id in selectedIds }
            val canCompare = selectedItems.size == 2 && selectedItems.all { it.type == MediaType.IMAGE }
            GlassSurface(
                shape = RoundedCornerShape(32.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassCircleButton(
                        iconRes = UmbraIcons.Columns,
                        contentDescription = "Compare 2 photos",
                        tint = if (canCompare) theme.textPrimary else theme.textTertiary.copy(alpha = 0.45f),
                        overPhoto = false,
                        modifier = Modifier.testTag("gallery_compare_btn"),
                        onClick = {
                            if (canCompare) {
                                onCompareItems(selectedItems[0], selectedItems[1])
                            } else {
                                overlay.showSnackbar("Select 2 photos to compare")
                            }
                        }
                    )
                    GlassCircleButton(
                        iconRes = UmbraIcons.Stack,
                        contentDescription = "Move to album",
                        overPhoto = false,
                        onClick = { showMoveSheet = true }
                    )
                    GlassCircleButton(
                        iconRes = UmbraIcons.Heart,
                        contentDescription = "Favorite",
                        overPhoto = false,
                        onClick = {
                            onSetFavorites(selectedIds.toList(), true)
                            selectionMode = false
                            selectedIds = emptySet()
                        }
                    )
                    GlassCircleButton(
                        iconRes = UmbraIcons.ShareNetwork,
                        contentDescription = "Share",
                        overPhoto = false,
                        onClick = { onShareItems(selectedItems) }
                    )
                    GlassCircleButton(
                        iconRes = UmbraIcons.Export,
                        contentDescription = "Export to phone",
                        overPhoto = false,
                        onClick = {
                            onExportItems(selectedItems)
                            selectionMode = false
                            selectedIds = emptySet()
                        }
                    )
                    GlassCircleButton(
                        iconRes = UmbraIcons.Trash,
                        contentDescription = "Delete",
                        tint = theme.destructive,
                        overPhoto = false,
                        onClick = {
                            onDeleteItems(selectedIds.toList())
                            selectionMode = false
                            selectedIds = emptySet()
                        }
                    )
                    var moreBounds by remember { mutableStateOf(Rect.Zero) }
                    GlassCircleButton(
                        iconRes = UmbraIcons.DotsThree,
                        contentDescription = "More actions",
                        overPhoto = false,
                        modifier = Modifier.onGloballyPositioned { moreBounds = it.boundsInRoot() },
                        onClick = {
                            val menuItems = buildList {
                                add(
                                    UmbraMenuItem(
                                        id = "hide_lock",
                                        label = "Hide-lock selected",
                                        iconRes = UmbraIcons.LockKeyDuotone,
                                        onClick = {
                                            onLockItems(selectedIds.toList(), true)
                                            selectionMode = false
                                            selectedIds = emptySet()
                                        }
                                    )
                                )
                                if (selectedItems.size == 1) {
                                    add(
                                        UmbraMenuItem(
                                            id = "set_bg",
                                            label = "Set as app background",
                                            iconRes = UmbraIcons.PaletteDuotone,
                                            onClick = {
                                                onSetAsBackground(selectedItems.first())
                                                selectionMode = false
                                                selectedIds = emptySet()
                                            }
                                        )
                                    )
                                }
                            }
                            overlay.showPopupMenu(
                                key = "gallery_select_more_menu",
                                anchorBounds = moreBounds,
                                items = menuItems,
                                onDismiss = {}
                            )
                        }
                    )
                }
            }
        }
    }

    UmbraGridPeekHost(state = peekState, thumbVersion = thumbVersion)

    if (showMoveSheet) {
        MoveToAlbumDialog(
            albums = albums,
            onDismiss = { showMoveSheet = false },
            onSelectAlbum = { albId ->
                onMoveToAlbum(selectedIds.toList(), albId)
                showMoveSheet = false
                selectionMode = false
                selectedIds = emptySet()
            }
        )
    }
}

@Composable
private fun TimelineDateHeaderRow(
    dateLabel: String,
    count: Int,
    modifier: Modifier = Modifier
) {
    val theme = LocalUmbraTheme.current
    val parts = remember(dateLabel) { dateLabel.split(" ") }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = parts.take(2).joinToString(" "),
                style = UmbraTextStyles.TitleM,
                color = theme.textPrimary
            )
            Text(
                text = parts.getOrNull(2).orEmpty(),
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 18.sp,
                color = theme.textTertiary
            )
        }
        Text(
            text = "$count",
            style = UmbraTextStyles.NumeralsTabularM,
            color = theme.textSecondary
        )
    }
}

@Composable
private fun GalleryTopControls(
    title: String,
    count: Int,
    showBackButton: Boolean,
    selectionMode: Boolean,
    selectedCount: Int,
    viewMode: GridViewMode,
    sortOption: MediaSortOption,
    onOpenSortMenu: (Rect) -> Unit,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onToggleSelectMode: () -> Unit,
    onSelectAll: () -> Unit,
    onSelectViewMode: (GridViewMode) -> Unit
) {
    val theme = LocalUmbraTheme.current
    var sortAnchorBounds by remember { mutableStateOf(Rect.Zero) }

    if (showBackButton && !selectionMode) {
        CollectionHeader(
            title = title,
            subtitle = "${FormatUtils.formatCount(count)} items",
            onBack = onBack,
            actions = {
                AppCircleButton(
                    iconRes = UmbraIcons.MagnifyingGlass,
                    contentDescription = "Search",
                    onClick = onOpenSearch,
                    modifier = Modifier.testTag("gallery_search_btn")
                )
                AppCircleButton(
                    iconRes = UmbraIcons.ArrowsDownUp,
                    contentDescription = "Sort and tools",
                    onClick = { onOpenSortMenu(sortAnchorBounds) },
                    modifier = Modifier
                        .onGloballyPositioned { sortAnchorBounds = it.boundsInRoot() }
                        .testTag("gallery_sort_btn")
                )
                AppCircleButton(
                    iconRes = UmbraIcons.CheckCircle,
                    contentDescription = "Select",
                    onClick = onToggleSelectMode,
                    modifier = Modifier.testTag("gallery_select_btn")
                )
            }
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.End
        ) {
            GalleryViewSegmentedControl(viewMode = viewMode, onSelectViewMode = onSelectViewMode)
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (showBackButton) {
                    AppCircleButton(
                        iconRes = UmbraIcons.CaretLeft,
                        contentDescription = "Back",
                        onClick = onBack
                    )
                }
                Text(
                    text = if (selectionMode) "$selectedCount selected" else title,
                    style = if (selectionMode) UmbraTextStyles.TitleL else UmbraTextStyles.PageTitleSerif,
                    color = theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (selectionMode) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppSurface(
                        shape = CircleShape,
                        tone = AppSurfaceTone.RAISED,
                        onClick = onSelectAll,
                        modifier = Modifier.height(40.dp)
                    ) {
                        Text(
                            text = "Select all",
                            style = UmbraTextStyles.BodyM,
                            fontWeight = FontWeight.Medium,
                            color = theme.textPrimary,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 14.dp)
                        )
                    }
                    AppSurface(
                        shape = CircleShape,
                        colorOverride = theme.accent,
                        borderColorOverride = theme.accent,
                        onClick = onToggleSelectMode,
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("gallery_done_btn")
                    ) {
                        Text(
                            text = "Done",
                            style = UmbraTextStyles.BodyM,
                            fontWeight = FontWeight.SemiBold,
                            color = theme.onAccent,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 16.dp)
                        )
                    }
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppCircleButton(
                        iconRes = UmbraIcons.MagnifyingGlass,
                        contentDescription = "Search",
                        onClick = onOpenSearch,
                        modifier = Modifier.testTag("gallery_search_btn")
                    )
                    AppCircleButton(
                        iconRes = UmbraIcons.ArrowsDownUp,
                        contentDescription = "Sort and tools",
                        onClick = { onOpenSortMenu(sortAnchorBounds) },
                        modifier = Modifier
                            .onGloballyPositioned { sortAnchorBounds = it.boundsInRoot() }
                            .testTag("gallery_sort_btn")
                    )
                    AppCircleButton(
                        iconRes = UmbraIcons.CheckCircle,
                        contentDescription = "Select",
                        onClick = onToggleSelectMode,
                        modifier = Modifier.testTag("gallery_select_btn")
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (title == "Gallery") "All media · ${FormatUtils.formatCount(count)} items"
                else "${FormatUtils.formatCount(count)} items",
                style = UmbraTextStyles.NumeralsTabularM,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            )

            GalleryViewSegmentedControl(viewMode = viewMode, onSelectViewMode = onSelectViewMode)
        }
    }
}

@Composable
private fun GalleryViewSegmentedControl(
    viewMode: GridViewMode,
    onSelectViewMode: (GridViewMode) -> Unit
) {
    val theme = LocalUmbraTheme.current
    AppSurface(
        shape = CircleShape,
        tone = AppSurfaceTone.RAISED,
        showTopHighlight = false,
        modifier = Modifier
            .width(132.dp)
            .height(40.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val modes = listOf(
                GridViewMode.GRID_3 to Pair(UmbraIcons.SquaresFour, "Grid view"),
                GridViewMode.MASONRY_2 to Pair(UmbraIcons.Masonry, "Masonry view"),
                GridViewMode.TIMELINE to Pair(UmbraIcons.CalendarBlank, "Timeline view")
            )
            modes.forEach { (mode, iconDesc) ->
                val selected = viewMode == mode || (mode == GridViewMode.GRID_3 && viewMode != GridViewMode.MASONRY_2 && viewMode != GridViewMode.TIMELINE)
                AppSurface(
                    shape = CircleShape,
                    colorOverride = if (selected) theme.accent else Color.Transparent,
                    borderColorOverride = Color.Transparent,
                    showTopHighlight = false,
                    onClick = { onSelectViewMode(mode) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    PhIcon(
                        resId = iconDesc.first,
                        contentDescription = iconDesc.second,
                        tint = if (selected) theme.onAccent else theme.textSecondary,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun MoveToAlbumDialog(
    albums: List<AlbumWithStats>,
    onDismiss: () -> Unit,
    onSelectAlbum: (Long?) -> Unit
) {
    val theme = LocalUmbraTheme.current
    OverlayBottomSheet(
        key = "move_to_album_sheet",
        onDismiss = onDismiss
    ) {
        Text(
            text = "Move to album",
            style = UmbraTextStyles.TitleM,
            color = theme.textPrimary
        )
        AppSurface(
            shape = RoundedCornerShape(16.dp),
            tone = AppSurfaceTone.RAISED,
            onClick = { onSelectAlbum(null) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Unsorted",
                style = UmbraTextStyles.BodyL,
                color = theme.textPrimary,
                modifier = Modifier.padding(14.dp)
            )
        }
        LazyColumn(
            modifier = Modifier.height(220.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(albums, key = { it.id }) { alb ->
                AppSurface(
                    shape = RoundedCornerShape(16.dp),
                    tone = AppSurfaceTone.RAISED,
                    onClick = { onSelectAlbum(alb.id) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = alb.name,
                            style = UmbraTextStyles.BodyL,
                            color = theme.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${alb.itemCount}",
                            style = UmbraTextStyles.NumeralsTabularM,
                            color = theme.textSecondary
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            AppSurface(
                shape = CircleShape,
                tone = AppSurfaceTone.RAISED,
                onClick = onDismiss
            ) {
                Text(
                    text = "Cancel",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}
