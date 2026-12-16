package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import coil.compose.rememberAsyncImagePainter
import com.example.R
import com.example.data.db.Album
import com.example.data.db.AlbumBgType
import com.example.data.db.AlbumWithStats
import com.example.data.db.CollageItem
import com.example.data.db.MediaItem
import com.example.data.prefs.VaultSettings
import com.example.data.vault.VaultSortComparators
import com.example.data.vault.VaultSortKey
import com.example.data.vault.VaultThumbKey
import com.example.ui.components.AppChip
import com.example.ui.components.AppCircleButton
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.BatchExportDialog
import com.example.ui.components.BatchMoveToAlbumSheet
import com.example.ui.components.BatchTagsSheet
import com.example.ui.components.CollectionHeader
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FormatUtils
import com.example.ui.components.GlassSurface
import com.example.ui.components.LocalOverlayController
import com.example.ui.components.LocalUmbraHaptics
import com.example.ui.components.MediaThumbnailBox
import com.example.ui.components.OverlayDialog
import com.example.ui.components.PhIcon
import com.example.ui.components.SelectionActionDock
import com.example.ui.components.SelectionTopBar
import com.example.ui.components.UmbraGridPeekHost
import com.example.ui.components.UmbraIcons
import com.example.ui.components.UmbraMenuItem
import com.example.ui.components.UmbraSliderRow
import com.example.ui.components.rememberGridPeekState
import com.example.ui.components.rememberSaveableSelectedIds
import com.example.ui.components.umbraGridInteractive
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraGridLayout
import com.example.ui.theme.UmbraTextStyles
import kotlin.math.roundToInt

enum class AlbumDetailMode { GRID, MASONRY, COLLAGE }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumDetailScreen(
    album: Album,
    allAlbums: List<AlbumWithStats>,
    allExistingTags: List<String> = emptyList(),
    topTagNames: List<String> = emptyList(),
    media: List<MediaItem>,
    collageItems: List<CollageItem>,
    settings: VaultSettings,
    thumbVersion: Int = 0,
    scrollToMediaId: Long? = null,
    scrollToNonce: Int = 0,
    selectionResetNonce: Int = 0,
    preservedSelectedIds: Set<Long>? = null,
    preservedSelectionNonce: Int = 0,
    onSelectionModeChange: (Boolean) -> Unit = {},
    onModalStateChange: (Boolean) -> Unit = {},
    onBack: () -> Unit,
    onOpenMedia: (MediaItem, List<Long>) -> Unit,
    onCompareItems: (MediaItem, MediaItem) -> Unit = { _, _ -> },
    onUpdateAlbum: (Album) -> Unit,
    onDeleteAlbum: (Boolean) -> Unit,
    onMergeAlbum: (Long) -> Unit,
    onExportToGallery: (List<MediaItem>, Boolean) -> Unit,
    onExportZip: (android.net.Uri) -> Unit,
    onAddCollageMedia: (Long) -> Unit,
    onAddCollageSticker: (String, String) -> Unit,
    onUpdateCollageItem: (CollageItem) -> Unit,
    onDeleteCollageItem: (Long) -> Unit,
    onExportCollage: (Map<Long, MediaItem>) -> Unit,
    onMoveToAlbum: (List<Long>, Long?) -> Unit = { _, _ -> },
    onCreateAlbumAndMove: (List<Long>, String) -> Unit = { _, _ -> },
    onSetFavorites: (List<Long>, Boolean) -> Unit = { _, _ -> },
    onBulkAddTag: (List<Long>, String) -> Unit = { _, _ -> },
    onSetAlbumCover: (Long, Long) -> Unit = { _, _ -> },
    onShareItems: (List<MediaItem>) -> Unit = {},
    onDeleteItems: (List<Long>) -> Unit = {}
) {
    val theme = LocalUmbraTheme.current
    val overlay = LocalOverlayController.current
    val haptics = LocalUmbraHaptics.current
    val peekState = rememberGridPeekState()

    var mode by rememberSaveable(album.id) { mutableStateOf(AlbumDetailMode.MASONRY) }
    var menuAnchorBounds by remember { mutableStateOf(Rect.Zero) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showCoverDialog by remember { mutableStateOf(false) }
    var showBgDialog by remember { mutableStateOf(false) }
    var showMergeDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showStickerDialog by remember { mutableStateOf(false) }
    var showAddPhotoToCollage by remember { mutableStateOf(false) }
    var sortNewest by rememberSaveable(album.id) { mutableStateOf(true) }
    var selectionMode by rememberSaveable(album.id) { mutableStateOf(false) }
    var selectedIds by rememberSaveableSelectedIds("album_sel_${album.id}")
    var showMoveSheet by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showAddTagSheet by remember { mutableStateOf(false) }

    LaunchedEffect(selectionMode) {
        onSelectionModeChange(selectionMode)
    }

    LaunchedEffect(selectionResetNonce) {
        if (selectionResetNonce > 0) {
            selectionMode = false
            selectedIds = emptySet()
            peekState.dismiss()
        }
    }

    LaunchedEffect(preservedSelectionNonce) {
        if (preservedSelectionNonce > 0 && !preservedSelectedIds.isNullOrEmpty()) {
            selectedIds = preservedSelectedIds
            selectionMode = true
        }
    }

    BackHandler {
        when {
            showMoveSheet -> showMoveSheet = false
            showExportDialog -> showExportDialog = false
            showAddTagSheet -> showAddTagSheet = false
            selectionMode -> {
                selectionMode = false
                selectedIds = emptySet()
            }
            else -> onBack()
        }
    }

    val anyModalOpen = showRenameDialog || showCoverDialog || showBgDialog ||
        showMergeDialog || showDeleteDialog || showStickerDialog ||
        showAddPhotoToCollage || showMoveSheet ||
        showExportDialog || showAddTagSheet
    LaunchedEffect(anyModalOpen) {
        onModalStateChange(anyModalOpen)
    }

    val zipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri?.let(onExportZip)
    }

    val sortedMedia = remember(media, sortNewest) {
        VaultSortComparators.sort(media, if (sortNewest) VaultSortKey.NEWEST else VaultSortKey.OLDEST)
    }
    val orderedIds = remember(sortedMedia) { sortedMedia.map { it.id } }
    val mediaMap = remember(media) { media.associateBy { it.id } }
    val gridState = rememberLazyGridState()
    val staggeredState = rememberLazyStaggeredGridState()
    val heroCollapseRangePx = with(LocalDensity.current) { 156.dp.toPx() }
    val heroCollapseFraction by remember(mode, heroCollapseRangePx) {
        derivedStateOf {
            if (mode == AlbumDetailMode.COLLAGE) 1f
            else {
                val idx = if (mode == AlbumDetailMode.MASONRY) staggeredState.firstVisibleItemIndex else gridState.firstVisibleItemIndex
                val off = if (mode == AlbumDetailMode.MASONRY) staggeredState.firstVisibleItemScrollOffset else gridState.firstVisibleItemScrollOffset
                if (idx > 0) 1f else (off / heroCollapseRangePx).coerceIn(0f, 1f)
            }
        }
    }
    val heroCoverItem = remember(album.coverMediaId, sortedMedia, mediaMap) {
        album.coverMediaId?.let { mediaMap[it] } ?: sortedMedia.firstOrNull()
    }
    val albumMetaText = remember(media) {
        val countLabel = "${FormatUtils.formatCount(media.size)} ${if (media.size == 1) "item" else "items"}"
        if (media.isEmpty()) countLabel
        else {
            val minD = media.minOf { it.dateTaken }
            val maxD = media.maxOf { it.dateTaken }
            "$countLabel · ${FormatUtils.formatMonthDay(minD)} – ${FormatUtils.formatMonthDay(maxD)}"
        }
    }

    LaunchedEffect(media.size) {
        if (selectionMode) {
            val valid = media.map { it.id }.toSet()
            selectedIds = selectedIds.intersect(valid)
            if (selectedIds.isEmpty()) selectionMode = false
        }
    }

    fun toggleSelect(id: Long) {
        haptics.tick()
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
        if (selectedIds.isEmpty()) selectionMode = false
    }

    LaunchedEffect(scrollToNonce) {
        if (scrollToNonce <= 0 || scrollToMediaId == null) return@LaunchedEffect
        val idx = sortedMedia.indexOfFirst { it.id == scrollToMediaId }
        if (idx >= 0) {
            when (mode) {
                AlbumDetailMode.GRID -> gridState.scrollToItem(idx)
                AlbumDetailMode.MASONRY -> staggeredState.scrollToItem(idx)
                AlbumDetailMode.COLLAGE -> Unit
            }
        }
    }

    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = if (selectionMode) navBottomInset + 96.dp else 64.dp + 12.dp + navBottomInset + 24.dp

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .displayCutoutPadding()
    ) {
        if (selectionMode) {
            SelectionTopBar(
                selectedCount = selectedIds.size,
                allSelected = sortedMedia.isNotEmpty() && selectedIds.size >= sortedMedia.size,
                onClose = {
                    selectionMode = false
                    selectedIds = emptySet()
                },
                onToggleSelectAll = {
                    selectedIds = if (selectedIds.size >= sortedMedia.size) emptySet() else orderedIds.toSet()
                }
            )
        } else if (mode == AlbumDetailMode.COLLAGE) {
            CollectionHeader(
                title = album.name,
                subtitle = albumMetaText,
                onBack = onBack,
                actions = {
                    AppCircleButton(
                        iconRes = UmbraIcons.DotsThree,
                        contentDescription = "Album options",
                        modifier = Modifier
                            .onGloballyPositioned { menuAnchorBounds = it.boundsInRoot() }
                            .testTag("album_detail_menu"),
                        onClick = {
                            overlay.showPopupMenu(
                                key = "album_detail_popup",
                                anchorBounds = menuAnchorBounds,
                                items = listOf(
                                    UmbraMenuItem(
                                        id = "rename",
                                        label = "Rename",
                                        iconRes = UmbraIcons.PencilSimple,
                                        onClick = { showRenameDialog = true }
                                    ),
                                    UmbraMenuItem(
                                        id = "cover",
                                        label = "Change cover",
                                        iconRes = UmbraIcons.ImageSquareDuotone,
                                        onClick = { showCoverDialog = true }
                                    ),
                                    UmbraMenuItem(
                                        id = "background",
                                        label = "Change background",
                                        iconRes = UmbraIcons.PaletteDuotone,
                                        onClick = { showBgDialog = true }
                                    ),
                                    UmbraMenuItem(
                                        id = "sort",
                                        label = if (sortNewest) "Sort: Oldest first" else "Sort: Newest first",
                                        iconRes = UmbraIcons.ArrowsDownUp,
                                        onClick = { sortNewest = !sortNewest }
                                    ),
                                    UmbraMenuItem(
                                        id = "merge",
                                        label = "Merge album",
                                        iconRes = UmbraIcons.StackDuotone,
                                        onClick = { showMergeDialog = true }
                                    ),
                                    UmbraMenuItem(
                                        id = "export_gallery",
                                        label = "Export to gallery",
                                        iconRes = UmbraIcons.Export,
                                        onClick = { onExportToGallery(sortedMedia, false) }
                                    ),
                                    UmbraMenuItem(
                                        id = "export_zip",
                                        label = "Export ZIP",
                                        iconRes = UmbraIcons.ArchiveBoxDuotone,
                                        onClick = { zipLauncher.launch("${album.name.replace(" ", "_")}.zip") }
                                    ),
                                    UmbraMenuItem(
                                        id = "delete",
                                        label = "Delete album",
                                        iconRes = UmbraIcons.Trash,
                                        isDestructive = true,
                                        dividerBefore = true,
                                        onClick = { showDeleteDialog = true }
                                    )
                                ),
                                onDismiss = {}
                            )
                        }
                    )
                }
            )
        } else {
            val heroHeight = lerp(216.dp, 64.dp, heroCollapseFraction)
            val heroAlpha = (1f - heroCollapseFraction * 1.35f).coerceIn(0f, 1f)
            val compactAlpha = ((heroCollapseFraction - 0.55f) / 0.45f).coerceIn(0f, 1f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (heroCollapseFraction < 0.85f) 16.dp else 0.dp)
                    .height(heroHeight)
                    .clip(RoundedCornerShape(if (heroCollapseFraction < 0.85f) 28.dp else 0.dp))
                    .background(if (heroCoverItem != null) Color.Black else theme.surface)
            ) {
                if (heroCoverItem != null && heroAlpha > 0.01f) {
                    Image(
                        painter = rememberAsyncImagePainter(
                            model = VaultThumbKey(item = heroCoverItem, targetTierPx = 1536, version = thumbVersion),
                            filterQuality = FilterQuality.High
                        ),
                        contentDescription = album.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = heroAlpha }
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = heroAlpha }
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.25f),
                                        Color.Black.copy(alpha = 0.15f),
                                        Color.Black.copy(alpha = 0.78f)
                                    )
                                )
                            )
                    )
                }

                // Expanded hero title + meta at bottom
                if (heroAlpha > 0.02f) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 20.dp, vertical = 18.dp)
                            .graphicsLayer { alpha = heroAlpha }
                    ) {
                        Text(
                            text = album.name,
                            style = UmbraTextStyles.PageTitleSerif,
                            color = if (heroCoverItem != null) Color.White else theme.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = albumMetaText,
                            style = UmbraTextStyles.NumeralsTabularM,
                            color = if (heroCoverItem != null) Color.White.copy(alpha = 0.82f) else theme.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Top bar actions + collapsed title
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppCircleButton(
                        iconRes = UmbraIcons.CaretLeft,
                        contentDescription = "Back",
                        onClick = onBack
                    )
                    Text(
                        text = album.name,
                        style = UmbraTextStyles.TitleM,
                        color = theme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp)
                            .graphicsLayer { alpha = compactAlpha }
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (sortedMedia.isNotEmpty()) {
                            AppCircleButton(
                                iconRes = UmbraIcons.CheckCircle,
                                contentDescription = "Select",
                                onClick = { selectionMode = true },
                                modifier = Modifier.testTag("album_select_btn")
                            )
                        }
                        AppCircleButton(
                            iconRes = UmbraIcons.DotsThree,
                            contentDescription = "Album options",
                            modifier = Modifier
                                .onGloballyPositioned { menuAnchorBounds = it.boundsInRoot() }
                                .testTag("album_detail_menu"),
                            onClick = {
                                overlay.showPopupMenu(
                                    key = "album_detail_popup",
                                    anchorBounds = menuAnchorBounds,
                                    items = listOf(
                                        UmbraMenuItem(
                                            id = "rename",
                                            label = "Rename",
                                            iconRes = UmbraIcons.PencilSimple,
                                            onClick = { showRenameDialog = true }
                                        ),
                                        UmbraMenuItem(
                                            id = "cover",
                                            label = "Change cover",
                                            iconRes = UmbraIcons.ImageSquareDuotone,
                                            onClick = { showCoverDialog = true }
                                        ),
                                        UmbraMenuItem(
                                            id = "background",
                                            label = "Change background",
                                            iconRes = UmbraIcons.PaletteDuotone,
                                            onClick = { showBgDialog = true }
                                        ),
                                        UmbraMenuItem(
                                            id = "sort",
                                            label = if (sortNewest) "Sort: Oldest first" else "Sort: Newest first",
                                            iconRes = UmbraIcons.ArrowsDownUp,
                                            onClick = { sortNewest = !sortNewest }
                                        ),
                                        UmbraMenuItem(
                                            id = "merge",
                                            label = "Merge album",
                                            iconRes = UmbraIcons.StackDuotone,
                                            onClick = { showMergeDialog = true }
                                        ),
                                        UmbraMenuItem(
                                            id = "export_gallery",
                                            label = "Export to gallery",
                                            iconRes = UmbraIcons.Export,
                                            onClick = { onExportToGallery(sortedMedia, false) }
                                        ),
                                        UmbraMenuItem(
                                            id = "export_zip",
                                            label = "Export ZIP",
                                            iconRes = UmbraIcons.ArchiveBoxDuotone,
                                            onClick = { zipLauncher.launch("${album.name.replace(" ", "_")}.zip") }
                                        ),
                                        UmbraMenuItem(
                                            id = "delete",
                                            label = "Delete album",
                                            iconRes = UmbraIcons.Trash,
                                            isDestructive = true,
                                            dividerBefore = true,
                                            onClick = { showDeleteDialog = true }
                                        )
                                    ),
                                    onDismiss = {}
                                )
                            }
                        )
                    }
                }
            }
        }

        // Compact segmented icon control: Grid / Masonry / Collage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            AppSurface(
                shape = CircleShape,
                tone = AppSurfaceTone.RAISED,
                showTopHighlight = false,
                modifier = Modifier
                    .width(156.dp)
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
                        AlbumDetailMode.GRID to UmbraIcons.SquaresFour,
                        AlbumDetailMode.MASONRY to UmbraIcons.Masonry,
                        AlbumDetailMode.COLLAGE to UmbraIcons.Sparkle
                    )
                    modes.forEach { (m, iconRes) ->
                        val selected = mode == m
                        AppSurface(
                            shape = CircleShape,
                            colorOverride = if (selected) theme.accent else Color.Transparent,
                            borderColorOverride = Color.Transparent,
                            showTopHighlight = false,
                            onClick = {
                                mode = m
                                if (m == AlbumDetailMode.COLLAGE && selectionMode) {
                                    selectionMode = false
                                    selectedIds = emptySet()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            PhIcon(
                                resId = iconRes,
                                contentDescription = m.name,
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

        Spacer(modifier = Modifier.height(8.dp))

        when (mode) {
            AlbumDetailMode.GRID -> {
                if (sortedMedia.isEmpty()) {
                    EmptyStateView(
                        iconRes = UmbraIcons.ImagesDuotone,
                        illustrationRes = R.drawable.ill_empty_media,
                        title = UmbraTextStyles.serifWithItalic("Album is ", "empty", "."),
                        subtitle = "Move items here from Gallery or import directly into ${album.name}."
                    )
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val gridCols = UmbraGridLayout.adaptiveGridColumns(maxWidth.value.toInt())
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(gridCols),
                            userScrollEnabled = peekState.activeItem == null,
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = bottomClearance),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .umbraGridInteractive(
                                    gridState = gridState,
                                    orderedIds = orderedIds,
                                    itemsById = mediaMap,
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
                            items(sortedMedia, key = { it.id }, contentType = { "album_grid_item" }) { item ->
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

            AlbumDetailMode.MASONRY -> {
                if (sortedMedia.isEmpty()) {
                    EmptyStateView(
                        iconRes = UmbraIcons.ImagesDuotone,
                        illustrationRes = R.drawable.ill_empty_media,
                        title = UmbraTextStyles.serifWithItalic("Album is ", "empty", "."),
                        subtitle = "Move items here from Gallery or import directly into ${album.name}."
                    )
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val masonryCols = UmbraGridLayout.adaptiveMasonryColumns(maxWidth.value.toInt())
                        LazyVerticalStaggeredGrid(
                            state = staggeredState,
                            columns = StaggeredGridCells.Fixed(masonryCols),
                            userScrollEnabled = peekState.activeItem == null,
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = bottomClearance),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalItemSpacing = 6.dp,
                            modifier = Modifier
                                .fillMaxSize()
                                .umbraGridInteractive(
                                    staggeredGridState = staggeredState,
                                    orderedIds = orderedIds,
                                    itemsById = mediaMap,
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
                            staggeredItems(sortedMedia, key = { it.id }, contentType = { "album_masonry_item" }) { item ->
                                val aspect = if (item.width > 0 && item.height > 0) {
                                    (item.width.toFloat() / item.height.toFloat()).coerceIn(0.6f, 1.45f)
                                } else if (item.id % 2L == 0L) 0.74f else 1.12f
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
            }

            AlbumDetailMode.COLLAGE -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 84.dp)
                    ) {
                        val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                        val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                        if (collageItems.isEmpty()) {
                            EmptyStateView(
                                iconRes = UmbraIcons.SparkleDuotone,
                                title = UmbraTextStyles.serifWithItalic("Empty ", "collage", "."),
                                subtitle = "Add photos or glass stickers below, then drag, pinch & rotate.",
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }

                        collageItems.forEach { ci ->
                            val itemMedia = ci.mediaId?.let { mediaMap[it] }
                            var posX by remember(ci.id, ci.x) { mutableFloatStateOf(ci.x) }
                            var posY by remember(ci.id, ci.y) { mutableFloatStateOf(ci.y) }
                            var scale by remember(ci.id, ci.scale) { mutableFloatStateOf(ci.scale) }
                            var rotation by remember(ci.id, ci.rotation) { mutableFloatStateOf(ci.rotation) }

                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (posX * canvasW - 140).roundToInt(),
                                            (posY * canvasH - 140).roundToInt()
                                        )
                                    }
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        rotationZ = rotation
                                    }
                                    .pointerInput(ci.id) {
                                        detectTransformGestures { _, pan, zoom, rot ->
                                            posX = (posX + pan.x / canvasW).coerceIn(0.05f, 0.95f)
                                            posY = (posY + pan.y / canvasH).coerceIn(0.05f, 0.95f)
                                            scale = (scale * zoom).coerceIn(0.45f, 2.8f)
                                            rotation = (rotation + rot) % 360f
                                            onUpdateCollageItem(
                                                ci.copy(x = posX, y = posY, scale = scale, rotation = rotation)
                                            )
                                        }
                                    }
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    if (itemMedia != null) {
                                        Box {
                                            Image(
                                                painter = rememberAsyncImagePainter(
                                                    model = VaultThumbKey(item = itemMedia, targetTierPx = 768, version = thumbVersion)
                                                ),
                                                contentDescription = itemMedia.originalName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(140.dp)
                                                    .clip(RoundedCornerShape(20.dp))
                                                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .minimumInteractiveComponentSize()
                                                    .clickable { onDeleteCollageItem(ci.id) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                GlassSurface(
                                                    shape = CircleShape,
                                                    overPhoto = true,
                                                    modifier = Modifier.size(26.dp)
                                                ) {
                                                    PhIcon(
                                                        resId = UmbraIcons.Close,
                                                        contentDescription = "Remove",
                                                        tint = Color.White,
                                                        modifier = Modifier
                                                            .align(Alignment.Center)
                                                            .size(12.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (ci.label.isNotBlank() || ci.emoji.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        GlassSurface(
                                            shape = CircleShape,
                                            overPhoto = true,
                                            onClick = { onDeleteCollageItem(ci.id) }
                                        ) {
                                            Text(
                                                text = "${ci.emoji} ${ci.label}".trim(),
                                                style = UmbraTextStyles.Caption,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Collage bottom floating glass toolbar (positioned cleanly above FloatingGlassNav)
                    GlassSurface(
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 86.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { showAddPhotoToCollage = true }) {
                                PhIcon(UmbraIcons.Plus, null, tint = theme.textPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Photo", color = theme.textPrimary)
                            }
                            TextButton(onClick = { showStickerDialog = true }) {
                                PhIcon(UmbraIcons.Sparkle, null, tint = theme.textPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sticker", color = theme.textPrimary)
                            }
                            TextButton(onClick = { onExportCollage(mediaMap) }) {
                                PhIcon(UmbraIcons.Export, null, tint = theme.textPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save", color = theme.textPrimary)
                            }
                        }
                    }
                }
            }
        }
    }

        val selectedItems = remember(sortedMedia, selectedIds) {
            sortedMedia.filter { it.id in selectedIds }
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
                    onSetAlbumCover(album.id, target.id)
                    selectionMode = false
                    selectedIds = emptySet()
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
    }

    UmbraGridPeekHost(state = peekState, thumbVersion = thumbVersion)

    if (showMoveSheet) {
        BatchMoveToAlbumSheet(
            selectedCount = selectedIds.size,
            albums = allAlbums,
            currentAlbumId = album.id,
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
        val selectedItems = sortedMedia.filter { it.id in selectedIds }
        BatchExportDialog(
            selectedCount = selectedItems.size,
            onDismiss = { showExportDialog = false },
            onConfirmExport = { removeAfterExport ->
                showExportDialog = false
                selectionMode = false
                selectedIds = emptySet()
                onExportToGallery(selectedItems, removeAfterExport)
            }
        )
    }

    if (showAddTagSheet) {
        val selectedItems = sortedMedia.filter { it.id in selectedIds }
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

    if (showRenameDialog) {
        var newName by remember { mutableStateOf(album.name) }
        OpaqueAlbumDialog(onDismiss = { showRenameDialog = false }) {
            Text("Rename album", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = theme.textPrimary,
                    unfocusedTextColor = theme.textPrimary,
                    focusedBorderColor = theme.accent,
                    unfocusedBorderColor = theme.hairline
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel", color = theme.textSecondary) }
                TextButton(onClick = {
                    if (newName.isNotBlank()) onUpdateAlbum(album.copy(name = newName.trim()))
                    showRenameDialog = false
                }) { Text("Save", color = theme.textPrimary) }
            }
        }
    }

    if (showCoverDialog) {
        OpaqueAlbumDialog(onDismiss = { showCoverDialog = false }) {
            Text("Pick album cover", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
            if (sortedMedia.isEmpty()) {
                Text("No media inside this album yet.", style = UmbraTextStyles.BodyM, color = theme.textSecondary)
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sortedMedia, key = { it.id }) { m ->
                        MediaThumbnailBox(
                            item = m,
                            cornerRadius = 14.dp,
                            showBadges = false,
                            thumbVersion = thumbVersion,
                            modifier = Modifier
                                .size(72.dp)
                                .clickable {
                                    onUpdateAlbum(album.copy(coverMediaId = m.id))
                                    showCoverDialog = false
                                }
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showCoverDialog = false }) { Text("Close", color = theme.textSecondary) }
            }
        }
    }

    if (showBgDialog) {
        var blur by remember { mutableFloatStateOf(album.blur) }
        var dim by remember { mutableFloatStateOf(album.dim) }
        var bgType by remember { mutableStateOf(album.backgroundType) }
        OpaqueAlbumDialog(onDismiss = { showBgDialog = false }) {
            Text("Album background", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val options = listOf(
                    AlbumBgType.INHERIT to "Default",
                    AlbumBgType.AURORA to "Ambient",
                    AlbumBgType.SOLID to "Solid"
                )
                items(options) { (type, lbl) ->
                    AppChip(
                        label = lbl,
                        selected = bgType == type,
                        onClick = {
                            bgType = type
                            onUpdateAlbum(album.copy(backgroundType = type, blur = blur, dim = dim))
                        }
                    )
                }
            }
            UmbraSliderRow(
                label = "Blur",
                valueText = "${blur.toInt()}",
                value = blur,
                valueRange = 0f..100f,
                onValueChange = {
                    blur = it
                    onUpdateAlbum(album.copy(backgroundType = bgType, blur = it, dim = dim))
                }
            )
            UmbraSliderRow(
                label = "Dim",
                valueText = "${dim.toInt()}%",
                value = dim,
                valueRange = 0f..80f,
                onValueChange = {
                    dim = it
                    onUpdateAlbum(album.copy(backgroundType = bgType, blur = blur, dim = it))
                }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = {
                    onUpdateAlbum(album.copy(backgroundType = AlbumBgType.INHERIT, blur = 24f, dim = 55f))
                    showBgDialog = false
                }) { Text("Reset", color = theme.textSecondary) }
                TextButton(onClick = { showBgDialog = false }) { Text("Done", color = theme.textPrimary) }
            }
        }
    }

    if (showMergeDialog) {
        val mergeTargets = allAlbums.filter { it.id != album.id }
        OpaqueAlbumDialog(onDismiss = { showMergeDialog = false }) {
            Text("Merge into album", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
            if (mergeTargets.isEmpty()) {
                Text("Create another album first.", style = UmbraTextStyles.BodyM, color = theme.textSecondary)
            } else {
                mergeTargets.forEach { target ->
                    AppSurface(
                        shape = RoundedCornerShape(16.dp),
                        tone = AppSurfaceTone.RAISED,
                        onClick = {
                            showMergeDialog = false
                            onMergeAlbum(target.id)
                            onBack()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = target.name,
                            style = UmbraTextStyles.BodyL,
                            color = theme.textPrimary,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showMergeDialog = false }) { Text("Cancel", color = theme.textSecondary) }
            }
        }
    }

    if (showDeleteDialog) {
        OpaqueAlbumDialog(onDismiss = { showDeleteDialog = false }) {
            Text("Delete \"${album.name}\"?", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
            Text(
                text = "Choose whether to keep photos in Unsorted or move them to Trash.",
                style = UmbraTextStyles.BodyM,
                color = theme.textSecondary
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { showDeleteDialog = false; onDeleteAlbum(false); onBack() }) {
                    Text("Keep media", color = theme.textPrimary)
                }
                TextButton(onClick = { showDeleteDialog = false; onDeleteAlbum(true); onBack() }) {
                    Text("Trash media", color = theme.destructive)
                }
            }
        }
    }

    if (showStickerDialog) {
        var label by remember { mutableStateOf("") }
        var emoji by remember { mutableStateOf("✨") }
        OpaqueAlbumDialog(onDismiss = { showStickerDialog = false }) {
            Text("Add glass sticker", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
            OutlinedTextField(
                value = emoji,
                onValueChange = { emoji = it.take(4) },
                label = { Text("Emoji") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = theme.textPrimary,
                    unfocusedTextColor = theme.textPrimary,
                    focusedBorderColor = theme.accent,
                    unfocusedBorderColor = theme.hairline,
                    focusedLabelColor = theme.textSecondary,
                    unfocusedLabelColor = theme.textSecondary
                ),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Label (e.g. Kyoto)") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = theme.textPrimary,
                    unfocusedTextColor = theme.textPrimary,
                    focusedBorderColor = theme.accent,
                    unfocusedBorderColor = theme.hairline,
                    focusedLabelColor = theme.textSecondary,
                    unfocusedLabelColor = theme.textSecondary
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showStickerDialog = false }) { Text("Cancel", color = theme.textSecondary) }
                TextButton(onClick = {
                    if (label.isNotBlank() || emoji.isNotBlank()) onAddCollageSticker(label, emoji)
                    showStickerDialog = false
                }) { Text("Add", color = theme.textPrimary) }
            }
        }
    }

    if (showAddPhotoToCollage) {
        OpaqueAlbumDialog(onDismiss = { showAddPhotoToCollage = false }) {
            Text("Add photo to collage", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
            if (sortedMedia.isEmpty()) {
                Text("No media inside this album yet.", style = UmbraTextStyles.BodyM, color = theme.textSecondary)
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sortedMedia, key = { it.id }) { m ->
                        MediaThumbnailBox(
                            item = m,
                            cornerRadius = 14.dp,
                            showBadges = false,
                            thumbVersion = thumbVersion,
                            modifier = Modifier
                                .size(78.dp)
                                .clickable {
                                    onAddCollageMedia(m.id)
                                    showAddPhotoToCollage = false
                                }
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showAddPhotoToCollage = false }) { Text("Close", color = theme.textSecondary) }
            }
        }
    }
}

@Composable
private fun OpaqueAlbumDialog(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    OverlayDialog(
        key = "album_detail_modal_dialog",
        onDismiss = onDismiss
    ) {
        content()
    }
}
