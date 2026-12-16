package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.displayCutoutPadding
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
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
import com.example.R
import com.example.data.db.AlbumWithStats
import com.example.data.db.MediaItem
import com.example.data.prefs.GridViewMode
import com.example.data.vault.VaultSortComparators
import com.example.data.vault.VaultSortKey
import com.example.ui.components.AppCircleButton
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.BatchAlbumCoverPickerSheet
import com.example.ui.components.BatchExportDialog
import com.example.ui.components.BatchMoveToAlbumSheet
import com.example.ui.components.BatchTagsSheet
import com.example.ui.components.CoachMarkTooltip
import com.example.ui.components.CollectionHeader
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FormatUtils
import com.example.ui.components.GlassSurface
import com.example.ui.components.LocalOverlayController
import com.example.ui.components.LocalUmbraHaptics
import com.example.ui.components.MediaThumbnailBox
import com.example.ui.components.OverlayBottomSheet
import com.example.ui.components.PhIcon
import com.example.ui.components.SelectionActionDock
import com.example.ui.components.SelectionTopBar
import com.example.ui.components.TimelineGroupCheckButton
import com.example.ui.components.TooltipPointerEdge
import com.example.ui.components.UmbraGridPeekHost
import com.example.ui.components.UmbraIcons
import com.example.ui.components.UmbraMenuItem
import com.example.ui.components.rememberGridPeekState
import com.example.ui.components.rememberSaveableSelectedIds
import com.example.ui.components.umbraGridInteractive
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.UmbraTextStyles
import com.example.ui.components.GridGestureStateMachine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryScreen(
    title: String = "Gallery",
    media: List<MediaItem>,
    pagedMediaProvider: ((VaultSortKey) -> Flow<PagingData<MediaItem>>)? = null,
    totalItemCountOverride: Int? = null,
    thumbVersion: Int = 0,
    albums: List<AlbumWithStats>,
    allExistingTags: List<String> = emptyList(),
    topTagNames: List<String> = emptyList(),
    initialMode: GridViewMode,
    sortKey: VaultSortKey = VaultSortKey.NEWEST,
    onSortKeyChange: (VaultSortKey) -> Unit = {},
    onViewModeChange: (GridViewMode) -> Unit = {},
    initialPinchColumns: Int = 3,
    onPinchColumnsChange: (Int) -> Unit = {},
    scrollToMediaId: Long? = null,
    scrollToNonce: Int = 0,
    scrollToTopNonce: Int = 0,
    selectionResetNonce: Int = 0,
    preservedSelectedIds: Set<Long>? = null,
    preservedSelectionNonce: Int = 0,
    showBackButton: Boolean = false,
    onBack: () -> Unit = {},
    onScrollDirectionChange: (Boolean) -> Unit,
    onSelectionModeChange: (Boolean) -> Unit = {},
    onModalStateChange: (Boolean) -> Unit = {},
    onOpenMedia: (MediaItem, List<Long>) -> Unit,
    onCompareItems: (MediaItem, MediaItem) -> Unit = { _, _ -> },
    onOpenCleanup: () -> Unit,
    onOpenSearch: () -> Unit,
    onImportClick: () -> Unit = {},
    onMoveToAlbum: (List<Long>, Long?) -> Unit,
    onCreateAlbumAndMove: (List<Long>, String) -> Unit = { _, _ -> },
    onSetFavorites: (List<Long>, Boolean) -> Unit,
    onShareItems: (List<MediaItem>) -> Unit,
    onExportItems: (List<MediaItem>, Boolean) -> Unit,
    onDeleteItems: (List<Long>) -> Unit,
    onBulkAddTag: (List<Long>, String) -> Unit = { _, _ -> },
    onSetAlbumCover: (Long, Long) -> Unit = { _, _ -> },
    onSetAsBackground: (MediaItem) -> Unit = {},
    showGalleryTip: Boolean = false,
    onDismissGalleryTip: () -> Unit = {}
) {
    val theme = LocalUmbraTheme.current
    val overlay = LocalOverlayController.current
    val haptics = LocalUmbraHaptics.current
    val scope = rememberCoroutineScope()
    val peekState = rememberGridPeekState()

    var localSortKey by rememberSaveable(sortKey) { mutableStateOf(sortKey) }
    LaunchedEffect(sortKey) { localSortKey = sortKey }

    var viewMode by rememberSaveable(initialMode) {
        mutableStateOf(
            when (initialMode) {
                GridViewMode.MASONRY_2 -> GridViewMode.MASONRY_2
                GridViewMode.TIMELINE -> GridViewMode.TIMELINE
                else -> GridViewMode.GRID_3
            }
        )
    }
    LaunchedEffect(initialMode) {
        viewMode = when (initialMode) {
            GridViewMode.MASONRY_2 -> GridViewMode.MASONRY_2
            GridViewMode.TIMELINE -> GridViewMode.TIMELINE
            else -> GridViewMode.GRID_3
        }
    }

    var pinchColumns by rememberSaveable(initialPinchColumns) {
        mutableIntStateOf(initialPinchColumns.coerceIn(2, 6))
    }
    LaunchedEffect(initialPinchColumns) {
        pinchColumns = initialPinchColumns.coerceIn(2, 6)
    }

    var selectionMode by rememberSaveable(title) { mutableStateOf(false) }
    var selectedIds by rememberSaveableSelectedIds("gallery_selected_ids_$title")
    var showMoveSheet by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showAddTagSheet by remember { mutableStateOf(false) }
    var showCoverPickerSheet by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(selectionMode) {
        onSelectionModeChange(selectionMode)
    }
    LaunchedEffect(selectionResetNonce) {
        if (selectionResetNonce > 0) {
            selectionMode = false
            selectedIds = emptySet()
            peekState.dismiss(toSelection = false)
        }
    }

    LaunchedEffect(preservedSelectionNonce) {
        if (preservedSelectionNonce > 0 && !preservedSelectedIds.isNullOrEmpty()) {
            selectedIds = preservedSelectedIds
            selectionMode = true
        }
    }

    val anyModalOpen = showMoveSheet || showExportDialog || showAddTagSheet || showCoverPickerSheet
    LaunchedEffect(anyModalOpen) {
        onModalStateChange(anyModalOpen)
    }

    val pagedFlow = remember(pagedMediaProvider, localSortKey) {
        pagedMediaProvider?.invoke(localSortKey)
    }
    val lazyPagingItems = pagedFlow?.collectAsLazyPagingItems()

    val sortedMedia = remember(media, localSortKey) {
        VaultSortComparators.sort(media, localSortKey)
    }
    val orderedIds = remember(sortedMedia) { sortedMedia.map { it.id } }
    val snapItems = lazyPagingItems?.itemSnapshotList?.items
    val itemsById = remember(sortedMedia, snapItems) {
        val map = HashMap<Long, MediaItem>(sortedMedia.size + (snapItems?.size ?: 0))
        sortedMedia.forEach { map[it.id] = it }
        snapItems?.forEach { map[it.id] = it }
        map
    }
    val selectedItems = remember(sortedMedia, itemsById, selectedIds) {
        if (selectedIds.isEmpty()) emptyList()
        else {
            val fromSorted = sortedMedia.filter { it.id in selectedIds }
            if (fromSorted.size == selectedIds.size) fromSorted
            else selectedIds.mapNotNull { itemsById[it] }
        }
    }

    val displayCount = totalItemCountOverride ?: if (lazyPagingItems != null) {
        maxOf(lazyPagingItems.itemCount, sortedMedia.size)
    } else sortedMedia.size

    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = 64.dp + 12.dp + navBottomInset + 24.dp

    val gridState = rememberLazyGridState()
    val staggeredState = rememberLazyStaggeredGridState()
    val collapseRangePx = with(LocalDensity.current) { 56.dp.toPx() }
    val titleCollapseFraction by remember(viewMode, collapseRangePx) {
        derivedStateOf {
            val idx = if (viewMode == GridViewMode.MASONRY_2) staggeredState.firstVisibleItemIndex else gridState.firstVisibleItemIndex
            val off = if (viewMode == GridViewMode.MASONRY_2) staggeredState.firstVisibleItemScrollOffset else gridState.firstVisibleItemScrollOffset
            if (idx > 0) 1f else (off / collapseRangePx).coerceIn(0f, 1f)
        }
    }

    val timelineGrouped = remember(sortedMedia) {
        sortedMedia.groupBy { FormatUtils.formatTimelineDay(it.dateTaken) }
    }

    LaunchedEffect(scrollToNonce) {
        if (scrollToNonce <= 0 || scrollToMediaId == null) return@LaunchedEffect
        when (viewMode) {
            GridViewMode.MASONRY_2 -> {
                val snapIdx = lazyPagingItems?.itemSnapshotList?.items?.indexOfFirst { it.id == scrollToMediaId }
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
                val snapIdx = lazyPagingItems?.itemSnapshotList?.items?.indexOfFirst { it.id == scrollToMediaId }
                val idx = if (snapIdx != null && snapIdx >= 0) snapIdx else sortedMedia.indexOfFirst { it.id == scrollToMediaId }
                if (idx >= 0) gridState.scrollToItem(idx)
            }
        }
    }

    LaunchedEffect(scrollToTopNonce) {
        if (scrollToTopNonce <= 0) return@LaunchedEffect
        if (viewMode == GridViewMode.MASONRY_2) {
            if (theme.reduceMotion) {
                staggeredState.scrollToItem(0)
            } else {
                if (staggeredState.firstVisibleItemIndex > 18) staggeredState.scrollToItem(12)
                staggeredState.animateScrollToItem(0)
            }
        } else {
            if (theme.reduceMotion) {
                gridState.scrollToItem(0)
            } else {
                if (gridState.firstVisibleItemIndex > 18) gridState.scrollToItem(12)
                gridState.animateScrollToItem(0)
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
        if (selectionMode) onScrollDirectionChange(false)
        else onScrollDirectionChange(scrollDir ?: true)
    }

    LaunchedEffect(sortedMedia) {
        if (selectionMode && sortedMedia.isNotEmpty() && selectedIds.isNotEmpty()) {
            val valid = sortedMedia.asSequence().map { it.id }.toSet()
            val pruned = selectedIds.intersect(valid)
            if (pruned != selectedIds) {
                selectedIds = pruned
                if (pruned.isEmpty()) selectionMode = false
            }
        }
    }

    BackHandler(enabled = selectionMode && !anyModalOpen) {
        selectionMode = false
        selectedIds = emptySet()
    }

    val pinchState = rememberTransformableState { zoomChange, _, _ ->
        if (zoomChange > 1.08f && pinchColumns > 2) {
            val next = (pinchColumns - 1).coerceIn(2, 6)
            pinchColumns = next
            onPinchColumnsChange(next)
            if (viewMode != GridViewMode.GRID_3) {
                viewMode = GridViewMode.GRID_3
                onViewModeChange(GridViewMode.GRID_3)
            }
        } else if (zoomChange < 0.92f && pinchColumns < 6) {
            val next = (pinchColumns + 1).coerceIn(2, 6)
            pinchColumns = next
            onPinchColumnsChange(next)
            if (viewMode != GridViewMode.GRID_3) {
                viewMode = GridViewMode.GRID_3
                onViewModeChange(GridViewMode.GRID_3)
            }
        }
    }

    fun toggleSelect(id: Long) {
        haptics.tick()
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .displayCutoutPadding()
            .transformable(state = pinchState)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (selectionMode) {
                val allSelected = orderedIds.isNotEmpty() && selectedIds.size >= orderedIds.size
                SelectionTopBar(
                    selectedCount = selectedIds.size,
                    allSelected = allSelected,
                    onClose = {
                        selectionMode = false
                        selectedIds = emptySet()
                    },
                    onToggleSelectAll = {
                        selectedIds = if (allSelected) emptySet() else orderedIds.toSet()
                    }
                )
            } else {
                GalleryTopControls(
                    title = title,
                    count = displayCount,
                    showBackButton = showBackButton,
                    viewMode = viewMode,
                    titleCollapseFraction = titleCollapseFraction,
                    onOpenSortMenu = { bounds ->
                        val items = VaultSortKey.entries.map { opt ->
                            UmbraMenuItem(
                                id = "sort_${opt.name}",
                                label = opt.label,
                                iconRes = if (opt == localSortKey) UmbraIcons.Check else UmbraIcons.ArrowsDownUp,
                                onClick = {
                                    localSortKey = opt
                                    onSortKeyChange(opt)
                                }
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
                    onEnterSelectMode = {
                        selectionMode = true
                    },
                    onSelectViewMode = { nextMode ->
                        viewMode = nextMode
                        onViewModeChange(nextMode)
                    }
                )
            }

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
                        illustrationRes = if (title.equals("Favorites", ignoreCase = true)) {
                            R.drawable.ill_empty_favorites
                        } else {
                            R.drawable.ill_empty_media
                        },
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
                            userScrollEnabled = peekState.activeItem == null,
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = bottomClearance),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalItemSpacing = 6.dp,
                            modifier = Modifier
                                .fillMaxSize()
                                .umbraGridInteractive(
                                    staggeredGridState = staggeredState,
                                    orderedIds = orderedIds,
                                    itemsById = itemsById,
                                    selectionMode = selectionMode,
                                    selectedIds = selectedIds,
                                    peekState = peekState,
                                    onTapItem = { item ->
                                        if (selectionMode) toggleSelect(item.id)
                                        else onOpenMedia(item, orderedIds)
                                    },
                                    onSelectionModeChange = { selectionMode = it },
                                    onSelectedIdsChange = { selectedIds = it }
                                )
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
                                    )
                                }
                            }
                        }
                    }

                    GridViewMode.TIMELINE -> {
                        val hasFastScroller = sortedMedia.size > 15
                        val timelineOrderedIds = remember(timelineGrouped) {
                            timelineGrouped.values.flatten().map { it.id }
                        }
                        val timelineRanges = remember(timelineGrouped) {
                            var cursor = 0
                            timelineGrouped.entries.map { (label, groupItems) ->
                                val start = cursor
                                cursor += 1 + groupItems.size
                                Triple(start until cursor, label, groupItems)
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
                                userScrollEnabled = peekState.activeItem == null,
                                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottomClearance),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .umbraGridInteractive(
                                        gridState = gridState,
                                        orderedIds = timelineOrderedIds,
                                        itemsById = itemsById,
                                        selectionMode = selectionMode,
                                        selectedIds = selectedIds,
                                        peekState = peekState,
                                        rightHandleGuardDp = if (hasFastScroller) GridGestureStateMachine.FAST_SCROLLER_GUARD_DP.dp else 0.dp,
                                        onTapItem = { item ->
                                            if (selectionMode) toggleSelect(item.id)
                                            else onOpenMedia(item, timelineOrderedIds)
                                        },
                                        onSelectionModeChange = { selectionMode = it },
                                        onSelectedIdsChange = { selectedIds = it }
                                    )
                            ) {
                                timelineGrouped.forEach { (dateLabel, groupItems) ->
                                    val groupIdSet = groupItems.asSequence().map { it.id }.toSet()
                                    val allGroupSelected = selectionMode && groupIdSet.isNotEmpty() && groupIdSet.all { it in selectedIds }
                                    item(key = "hdr_$dateLabel", contentType = { "timeline_header" }, span = { GridItemSpan(3) }) {
                                        TimelineDateHeaderRow(
                                            dateLabel = dateLabel,
                                            count = groupItems.size,
                                            selectionMode = selectionMode,
                                            allGroupSelected = allGroupSelected,
                                            onToggleGroup = {
                                                haptics.tick()
                                                selectedIds = if (allGroupSelected) {
                                                    selectedIds - groupIdSet
                                                } else {
                                                    selectedIds + groupIdSet
                                                }
                                            },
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
                                        )
                                    }
                                }
                            }

                            activeStickyGroup?.let { (_, stickyLabel, stickyItems) ->
                                val stickyIdSet = remember(stickyItems) { stickyItems.asSequence().map { it.id }.toSet() }
                                val allStickySelected = selectionMode && stickyIdSet.isNotEmpty() && stickyIdSet.all { it in selectedIds }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.TopCenter)
                                        .background(theme.bg)
                                ) {
                                    TimelineDateHeaderRow(
                                        dateLabel = stickyLabel,
                                        count = stickyItems.size,
                                        selectionMode = selectionMode,
                                        allGroupSelected = allStickySelected,
                                        onToggleGroup = {
                                            haptics.tick()
                                            selectedIds = if (allStickySelected) {
                                                selectedIds - stickyIdSet
                                            } else {
                                                selectedIds + stickyIdSet
                                            }
                                        },
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                                    )
                                    HorizontalDivider(color = theme.hairline, thickness = 0.5.dp)
                                }
                            }
                        }
                    }

                    else -> {
                        val cols = pinchColumns.coerceIn(2, 6)
                        val hasFastScroller = sortedMedia.size > 15
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(cols),
                            userScrollEnabled = peekState.activeItem == null,
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = bottomClearance),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .umbraGridInteractive(
                                    gridState = gridState,
                                    orderedIds = orderedIds,
                                    itemsById = itemsById,
                                    selectionMode = selectionMode,
                                    selectedIds = selectedIds,
                                    peekState = peekState,
                                    rightHandleGuardDp = if (hasFastScroller) GridGestureStateMachine.FAST_SCROLLER_GUARD_DP.dp else 0.dp,
                                    onTapItem = { item ->
                                        if (selectionMode) toggleSelect(item.id)
                                        else onOpenMedia(item, orderedIds)
                                    },
                                    onSelectionModeChange = { selectionMode = it },
                                    onSelectedIdsChange = { selectedIds = it }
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
                    val dateStr = FormatUtils.formatFastScrollDate(sortedMedia[idx].dateTaken)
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

        if (selectionMode && selectedItems.isNotEmpty()) {
            SelectionActionDock(
                selectedItems = selectedItems,
                onFavoriteToggle = {
                    val anyNotFav = selectedItems.any { !it.isFavorite }
                    onSetFavorites(selectedIds.toList(), anyNotFav)
                },
                onOpenMoveSheet = { showMoveSheet = true },
                onShare = {
                    if (selectedItems.size > 100) {
                        overlay.showSnackbar("You can share up to 100 items at once")
                    } else {
                        onShareItems(selectedItems)
                        selectionMode = false
                        selectedIds = emptySet()
                    }
                },
                onOpenExportDialog = { showExportDialog = true },
                onOpenAddTagSheet = { showAddTagSheet = true },
                onSetAlbumCover = {
                    val target = selectedItems.firstOrNull() ?: return@SelectionActionDock
                    val albId = target.albumId
                    if (albId != null) {
                        onSetAlbumCover(albId, target.id)
                        selectionMode = false
                        selectedIds = emptySet()
                    } else {
                        showCoverPickerSheet = true
                    }
                },
                onCompare = { a, b -> onCompareItems(a, b) },
                onSelectNone = { selectedIds = emptySet() },
                onDelete = {
                    val toDelete = selectedIds.toList()
                    selectionMode = false
                    selectedIds = emptySet()
                    onDeleteItems(toDelete)
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        CoachMarkTooltip(
            visible = showGalleryTip && !selectionMode && sortedMedia.isNotEmpty() && !showBackButton && !anyModalOpen,
            text = "Hold to preview. Keep holding and drag to select.",
            pointerEdge = TooltipPointerEdge.BOTTOM,
            onDismiss = onDismissGalleryTip,
            testTag = "gallery_coach_mark",
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 112.dp, start = 20.dp, end = 20.dp)
        )
    }

    UmbraGridPeekHost(state = peekState, thumbVersion = thumbVersion)

    if (showMoveSheet) {
        BatchMoveToAlbumSheet(
            selectedCount = selectedIds.size,
            albums = albums,
            onDismiss = { showMoveSheet = false },
            onSelectAlbum = { albId ->
                val ids = selectedIds.toList()
                showMoveSheet = false
                selectionMode = false
                selectedIds = emptySet()
                onMoveToAlbum(ids, albId)
            },
            onCreateAlbumAndMove = { newName ->
                val ids = selectedIds.toList()
                showMoveSheet = false
                selectionMode = false
                selectedIds = emptySet()
                onCreateAlbumAndMove(ids, newName)
            }
        )
    }

    if (showExportDialog) {
        BatchExportDialog(
            selectedCount = selectedIds.size,
            onDismiss = { showExportDialog = false },
            onConfirmExport = { removeAfterExport ->
                val toExport = selectedItems
                showExportDialog = false
                selectionMode = false
                selectedIds = emptySet()
                onExportItems(toExport, removeAfterExport)
            }
        )
    }

    if (showAddTagSheet) {
        BatchTagsSheet(
            selectedItems = selectedItems,
            allExistingTags = allExistingTags,
            topTagNames = topTagNames,
            onAddTagToSelected = { tag ->
                onBulkAddTag(selectedIds.toList(), tag)
            },
            onDismiss = { showAddTagSheet = false }
        )
    }

    if (showCoverPickerSheet && selectedItems.size == 1) {
        val target = selectedItems.first()
        BatchAlbumCoverPickerSheet(
            albums = albums,
            onPickAlbum = { albId ->
                showCoverPickerSheet = false
                onSetAlbumCover(albId, target.id)
                selectionMode = false
                selectedIds = emptySet()
            },
            onDismiss = { showCoverPickerSheet = false }
        )
    }
}

@Composable
private fun TimelineDateHeaderRow(
    dateLabel: String,
    count: Int,
    selectionMode: Boolean = false,
    allGroupSelected: Boolean = false,
    onToggleGroup: () -> Unit = {},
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
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                color = theme.textTertiary
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "$count",
                style = UmbraTextStyles.NumeralsTabularM,
                color = theme.textSecondary
            )
            if (selectionMode) {
                TimelineGroupCheckButton(
                    allSelected = allGroupSelected,
                    groupLabel = dateLabel,
                    onClick = onToggleGroup
                )
            }
        }
    }
}

@Composable
private fun GalleryTopControls(
    title: String,
    count: Int,
    showBackButton: Boolean,
    viewMode: GridViewMode,
    titleCollapseFraction: Float = 0f,
    onOpenSortMenu: (Rect) -> Unit,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onEnterSelectMode: () -> Unit,
    onSelectViewMode: (GridViewMode) -> Unit
) {
    val theme = LocalUmbraTheme.current
    var sortAnchorBounds by remember { mutableStateOf(Rect.Zero) }

    if (showBackButton) {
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
                    onClick = onEnterSelectMode,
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
            Text(
                text = title,
                style = UmbraTextStyles.PageTitleSerif,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        val scale = 1f - (1f - 22f / 40f) * titleCollapseFraction
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        translationY = 4f * (1f - titleCollapseFraction)
                    }
            )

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
                    onClick = onEnterSelectMode,
                    modifier = Modifier.testTag("gallery_select_btn")
                )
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
            .height(44.dp)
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
