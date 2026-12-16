package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.example.R
import com.example.data.db.AlbumWithStats
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.vault.SearchDatePreset
import com.example.data.vault.SearchDurationPreset
import com.example.data.vault.SearchFilterEngine
import com.example.data.vault.SearchFilterState
import com.example.data.vault.SearchOrientationFilter
import com.example.data.vault.SearchSizePreset
import com.example.data.vault.SearchTypeFilter
import com.example.data.vault.VaultThumbKey
import com.example.ui.components.AppCircleButton
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.BatchAlbumCoverPickerSheet
import com.example.ui.components.BatchExportDialog
import com.example.ui.components.BatchMoveToAlbumSheet
import com.example.ui.components.BatchTagsSheet
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FormatUtils
import com.example.ui.components.GridPeekState
import com.example.ui.components.LocalOverlayController
import com.example.ui.components.LocalUmbraHaptics
import com.example.ui.components.MediaThumbnailBox
import com.example.ui.components.OverlayBottomSheet
import com.example.ui.components.OverlayDialog
import com.example.ui.components.PhIcon
import com.example.ui.components.SectionHeader
import com.example.ui.components.SelectionActionDock
import com.example.ui.components.SelectionTopBar
import com.example.ui.components.UmbraGridPeekHost
import com.example.ui.components.UmbraIcons
import com.example.ui.components.UmbraSwitch
import com.example.ui.components.gridPeekGesture
import com.example.ui.components.rememberGridPeekState
import com.example.ui.components.rememberSaveableSelectedIds
import com.example.ui.components.umbraGridInteractive
import com.example.ui.theme.InstrumentSerifFamily
import com.example.ui.theme.InterTightFontFamily
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.UmbraTextStyles
import com.example.ui.theme.UmbraGridLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun SearchScreen(
    allMedia: List<MediaItem>,
    filterState: SearchFilterState,
    results: List<MediaItem>,
    albums: List<AlbumWithStats>,
    allExistingTags: List<String> = emptyList(),
    recentSearches: List<String>,
    topTagNames: List<String> = emptyList(),
    thumbVersion: Int = 0,
    scrollToMediaId: Long? = null,
    scrollToNonce: Int = 0,
    selectionResetNonce: Int = 0,
    preservedSelectedIds: Set<Long>? = null,
    preservedSelectionNonce: Int = 0,
    onSelectionModeChange: (Boolean) -> Unit = {},
    onModalStateChange: (Boolean) -> Unit = {},
    onUpdateFilter: ((SearchFilterState) -> SearchFilterState) -> Unit,
    onSetQuery: (String) -> Unit,
    onResetFilters: () -> Unit,
    onCommitRecentSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    onBack: () -> Unit,
    onOpenMedia: (MediaItem, List<Long>) -> Unit,
    onCompareItems: (MediaItem, MediaItem) -> Unit = { _, _ -> },
    onQuickAddToAlbum: (MediaItem, Long?) -> Unit,
    onMoveToAlbum: (List<Long>, Long?) -> Unit = { _, _ -> },
    onCreateAlbumAndMove: (List<Long>, String) -> Unit = { _, _ -> },
    onDeleteItems: (List<Long>) -> Unit = {},
    onSetFavorites: (List<Long>, Boolean) -> Unit = { _, _ -> },
    onShareItems: (List<MediaItem>) -> Unit = {},
    onExportItems: (List<MediaItem>, Boolean) -> Unit = { _, _ -> },
    onBulkAddTag: (List<Long>, String) -> Unit = { _, _ -> },
    onSetAlbumCover: (Long, Long) -> Unit = { _, _ -> }
) {
    val theme = LocalUmbraTheme.current
    val overlay = LocalOverlayController.current
    val haptics = LocalUmbraHaptics.current
    val peekState = rememberGridPeekState()

    var circleMode by rememberSaveable { mutableStateOf(true) }
    var showAllFiltersSheet by remember { mutableStateOf(false) }
    var quickAddTarget by remember { mutableStateOf<MediaItem?>(null) }
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by rememberSaveableSelectedIds("search_sel_ids")
    var showMoveSheet by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showAddTagSheet by remember { mutableStateOf(false) }
    var showCoverPickerSheet by remember { mutableStateOf(false) }

    LaunchedEffect(selectionMode) {
        onSelectionModeChange(selectionMode)
        if (selectionMode && circleMode) {
            circleMode = false
        }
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

    val anyModalOpen = showAllFiltersSheet || quickAddTarget != null ||
        showMoveSheet || showExportDialog || showAddTagSheet || showCoverPickerSheet
    LaunchedEffect(anyModalOpen) {
        onModalStateChange(anyModalOpen)
    }

    BackHandler {
        when {
            showAllFiltersSheet -> showAllFiltersSheet = false
            showMoveSheet -> showMoveSheet = false
            showExportDialog -> showExportDialog = false
            showAddTagSheet -> showAddTagSheet = false
            showCoverPickerSheet -> showCoverPickerSheet = false
            selectionMode -> {
                selectionMode = false
                selectedIds = emptySet()
            }
            else -> onBack()
        }
    }

    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (!filterState.hasAnyCriteria) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    val albumNameMap = remember(albums) { albums.associate { it.id to it.name } }
    val isSearching = filterState.hasAnyCriteria

    // Category counts match SearchFilterEngine definitions 1:1 (Photos excludes GIFs)
    val photoCount = remember(allMedia) {
        allMedia.count { it.type == MediaType.IMAGE && !it.extension.equals("gif", ignoreCase = true) }
    }
    val videoCount = remember(allMedia) { allMedia.count { it.type == MediaType.VIDEO } }
    val gifCount = remember(allMedia) { allMedia.count { it.extension.equals("gif", ignoreCase = true) } }
    val favCount = remember(allMedia) { allMedia.count { it.isFavorite } }

    val orderedResultIds = remember(results) { results.map { it.id } }
    val resultById = remember(results) { results.associateBy { it.id } }

    LaunchedEffect(scrollToNonce) {
        if (scrollToNonce <= 0 || scrollToMediaId == null) return@LaunchedEffect
        val idx = results.indexOfFirst { it.id == scrollToMediaId }
        if (idx >= 0) {
            if (circleMode) listState.scrollToItem(idx / 2) else gridState.scrollToItem(idx)
        }
    }

    LaunchedEffect(results.size) {
        if (selectionMode) {
            val valid = results.map { it.id }.toSet()
            selectedIds = selectedIds.intersect(valid)
            if (selectedIds.isEmpty()) selectionMode = false
        }
    }

    fun toggleSelect(id: Long) {
        haptics.tick()
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
        if (selectedIds.isEmpty()) selectionMode = false
    }

    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val contentBottomPad = if (selectionMode) 96.dp + navBottomInset else 64.dp + 12.dp + navBottomInset + 24.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .displayCutoutPadding()
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            if (selectionMode) {
                SelectionTopBar(
                    selectedCount = selectedIds.size,
                    allSelected = results.isNotEmpty() && selectedIds.size >= results.size,
                    onClose = {
                        selectionMode = false
                        selectedIds = emptySet()
                    },
                    onToggleSelectAll = {
                        selectedIds = if (selectedIds.size >= results.size) emptySet() else orderedResultIds.toSet()
                    }
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .height(60.dp)
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AppCircleButton(
                            iconRes = UmbraIcons.CaretLeft,
                            contentDescription = "Back",
                            onClick = onBack,
                            size = 44.dp
                        )
                        Text(
                            text = "Search",
                            style = UmbraTextStyles.PageTitleSerif,
                            color = theme.textPrimary
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isSearching && results.isNotEmpty()) {
                            AppCircleButton(
                                iconRes = UmbraIcons.CheckCircle,
                                contentDescription = "Select",
                                onClick = {
                                    selectionMode = true
                                    circleMode = false
                                },
                                size = 44.dp,
                                modifier = Modifier.testTag("search_select_btn")
                            )
                        }
                        AppCircleButton(
                            iconRes = if (circleMode) UmbraIcons.SquaresFour else UmbraIcons.CirclesFour,
                            contentDescription = "Toggle circle or grid layout",
                            tint = if (!circleMode) theme.onAccent else theme.textPrimary,
                            containerColor = if (!circleMode) theme.accent else theme.surfaceRaised,
                            onClick = { circleMode = !circleMode },
                            size = 44.dp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 56dp rounded-28dp search field with magnifying glass, serif italic placeholder & clear button
            AppSurface(
                shape = RoundedCornerShape(28.dp),
                tone = AppSurfaceTone.RAISED,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 20.dp)
                    .height(56.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PhIcon(
                        resId = UmbraIcons.MagnifyingGlass,
                        contentDescription = null,
                        tint = theme.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (filterState.query.isEmpty()) {
                            Text(
                                text = UmbraTextStyles.serifWithItalic("Search your ", "vault"),
                                fontFamily = InstrumentSerifFamily,
                                fontSize = 22.sp,
                                lineHeight = 26.sp,
                                color = theme.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = filterState.query,
                            onValueChange = onSetQuery,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = theme.textPrimary,
                                fontSize = 16.sp,
                                lineHeight = 22.sp,
                                fontFamily = InterTightFontFamily,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(theme.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                if (filterState.query.isNotBlank()) onCommitRecentSearch(filterState.query)
                            }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .testTag("search_input")
                        )
                    }
                    if (filterState.query.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        AppCircleButton(
                            iconRes = UmbraIcons.Close,
                            contentDescription = "Clear search",
                            onClick = { onSetQuery("") },
                            size = 32.dp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Horizontal scrolling chip row: active filter chips (with ×) first, then Quick chips, then Filters pill with count badge
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
            ) {
                filterState.types.forEach { t ->
                    item(key = "active_type_${t.name}") {
                        DismissibleSearchChip(label = t.label) {
                            onUpdateFilter { it.copy(types = it.types - t) }
                        }
                    }
                }
                if (filterState.favoritesOnly) {
                    item(key = "active_fav") {
                        DismissibleSearchChip(label = "Favorites") {
                            onUpdateFilter { it.copy(favoritesOnly = false) }
                        }
                    }
                }
                filterState.albumIds.forEach { albId ->
                    item(key = "active_alb_$albId") {
                        DismissibleSearchChip(label = albumNameMap[albId] ?: "Album") {
                            onUpdateFilter { it.copy(albumIds = it.albumIds - albId) }
                        }
                    }
                }
                filterState.tags.forEach { tag ->
                    item(key = "active_tag_$tag") {
                        DismissibleSearchChip(label = "#$tag") {
                            onUpdateFilter { it.copy(tags = it.tags - tag) }
                        }
                    }
                }
                if (filterState.datePreset != SearchDatePreset.ANY) {
                    item(key = "active_date") {
                        val dateLabel = if (filterState.datePreset == SearchDatePreset.CUSTOM) {
                            formatCustomRangeLabel(filterState.customStartDateMs, filterState.customEndDateMs)
                        } else {
                            filterState.datePreset.label
                        }
                        DismissibleSearchChip(label = dateLabel) {
                            onUpdateFilter {
                                it.copy(
                                    datePreset = SearchDatePreset.ANY,
                                    customStartDateMs = null,
                                    customEndDateMs = null
                                )
                            }
                        }
                    }
                }
                filterState.orientations.forEach { orient ->
                    item(key = "active_orient_${orient.name}") {
                        DismissibleSearchChip(label = orient.label) {
                            onUpdateFilter { it.copy(orientations = it.orientations - orient) }
                        }
                    }
                }
                if (filterState.sizePreset != SearchSizePreset.ANY) {
                    item(key = "active_size") {
                        DismissibleSearchChip(label = filterState.sizePreset.label) {
                            onUpdateFilter { it.copy(sizePreset = SearchSizePreset.ANY) }
                        }
                    }
                }
                if (filterState.durationPreset != SearchDurationPreset.ANY) {
                    item(key = "active_duration") {
                        DismissibleSearchChip(label = filterState.durationPreset.label) {
                            onUpdateFilter { it.copy(durationPreset = SearchDurationPreset.ANY) }
                        }
                    }
                }

                // Quick chips — edit the exact same SearchFilterState and show selected white fill
                item(key = "quick_portrait") {
                    val selected = SearchOrientationFilter.PORTRAIT in filterState.orientations
                    SearchFilterChip36(
                        label = "Portrait",
                        selected = selected,
                        onClick = {
                            onUpdateFilter { st ->
                                val next = if (SearchOrientationFilter.PORTRAIT in st.orientations) {
                                    st.orientations - SearchOrientationFilter.PORTRAIT
                                } else {
                                    st.orientations + SearchOrientationFilter.PORTRAIT
                                }
                                st.copy(orientations = next)
                            }
                        }
                    )
                }
                item(key = "quick_landscape") {
                    val selected = SearchOrientationFilter.LANDSCAPE in filterState.orientations
                    SearchFilterChip36(
                        label = "Landscape",
                        selected = selected,
                        onClick = {
                            onUpdateFilter { st ->
                                val next = if (SearchOrientationFilter.LANDSCAPE in st.orientations) {
                                    st.orientations - SearchOrientationFilter.LANDSCAPE
                                } else {
                                    st.orientations + SearchOrientationFilter.LANDSCAPE
                                }
                                st.copy(orientations = next)
                            }
                        }
                    )
                }
                item(key = "quick_video") {
                    val selected = SearchTypeFilter.VIDEO in filterState.types
                    SearchFilterChip36(
                        label = "Video",
                        selected = selected,
                        onClick = {
                            onUpdateFilter { st ->
                                val next = if (SearchTypeFilter.VIDEO in st.types) {
                                    st.types - SearchTypeFilter.VIDEO
                                } else {
                                    st.types + SearchTypeFilter.VIDEO
                                }
                                st.copy(types = next)
                            }
                        }
                    )
                }
                item(key = "quick_recent") {
                    val selected = filterState.datePreset == SearchDatePreset.THIS_WEEK
                    SearchFilterChip36(
                        label = "Recent",
                        selected = selected,
                        onClick = {
                            onUpdateFilter { st ->
                                st.copy(
                                    datePreset = if (st.datePreset == SearchDatePreset.THIS_WEEK) {
                                        SearchDatePreset.ANY
                                    } else {
                                        SearchDatePreset.THIS_WEEK
                                    }
                                )
                            }
                        }
                    )
                }
                item(key = "quick_large") {
                    val selected = filterState.sizePreset == SearchSizePreset.OVER_10MB
                    SearchFilterChip36(
                        label = "Large",
                        selected = selected,
                        onClick = {
                            onUpdateFilter { st ->
                                st.copy(
                                    sizePreset = if (st.sizePreset == SearchSizePreset.OVER_10MB) {
                                        SearchSizePreset.ANY
                                    } else {
                                        SearchSizePreset.OVER_10MB
                                    }
                                )
                            }
                        }
                    )
                }

                // "Filters" pill with active filter count badge
                item(key = "filters_pill") {
                    val activeCount = filterState.activeFilterCount
                    val hasFilters = activeCount > 0
                    AppSurface(
                        shape = CircleShape,
                        colorOverride = if (hasFilters) theme.accent else theme.surfaceRaised,
                        borderColorOverride = if (hasFilters) theme.accent else theme.hairline,
                        onClick = { showAllFiltersSheet = true },
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("see_all_filters_btn")
                    ) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PhIcon(
                                resId = UmbraIcons.SlidersHorizontal,
                                contentDescription = null,
                                tint = if (hasFilters) theme.onAccent else theme.textPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Filters",
                                style = UmbraTextStyles.BodyM,
                                fontWeight = FontWeight.Medium,
                                color = if (hasFilters) theme.onAccent else theme.textPrimary
                            )
                            if (activeCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(theme.onAccent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = activeCount.toString(),
                                        fontFamily = SoraFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = theme.accent
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (!isSearching) {
                // Empty query discovery: Browse by category (2x2), Recent searches (max 6), Tags
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 4.dp,
                        bottom = contentBottomPad
                    ),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                ) {
                    item {
                        SectionHeader(title = "Browse by category")
                        Spacer(modifier = Modifier.height(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SearchCategoryTile(
                                    iconRes = UmbraIcons.ImageDuotone,
                                    label = "Photos",
                                    count = photoCount,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        onUpdateFilter { it.copy(types = setOf(SearchTypeFilter.PHOTO)) }
                                    }
                                )
                                SearchCategoryTile(
                                    iconRes = UmbraIcons.VideoCameraDuotone,
                                    label = "Videos",
                                    count = videoCount,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        onUpdateFilter { it.copy(types = setOf(SearchTypeFilter.VIDEO)) }
                                    }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SearchCategoryTile(
                                    iconRes = UmbraIcons.GifDuotone,
                                    label = "GIFs",
                                    count = gifCount,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        onUpdateFilter { it.copy(types = setOf(SearchTypeFilter.GIF)) }
                                    }
                                )
                                SearchCategoryTile(
                                    iconRes = UmbraIcons.HeartDuotone,
                                    label = "Favorites",
                                    count = favCount,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        onUpdateFilter { it.copy(favoritesOnly = true) }
                                    }
                                )
                            }
                        }
                    }

                    if (recentSearches.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = "Recent searches",
                                actionText = "Clear",
                                onAction = onClearRecentSearches
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                recentSearches.take(6).forEach { recent ->
                                    SearchFilterChip36(
                                        label = recent,
                                        selected = false,
                                        leadingIconRes = UmbraIcons.Clock,
                                        onClick = { onSetQuery(recent) }
                                    )
                                }
                            }
                        }
                    }

                    if (topTagNames.isNotEmpty()) {
                        item {
                            SectionHeader(title = "Tags")
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(topTagNames) { tag ->
                                    SearchFilterChip36(
                                        label = tag,
                                        selected = false,
                                        onClick = {
                                            onUpdateFilter { it.copy(tags = it.tags + tag) }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Results header line ("128 results" in Sora + "Clear filters")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectionMode) {
                        Text(
                            text = if (circleMode) "Tap or hold items to select" else "Tap or drag across items to select",
                            style = UmbraTextStyles.BodyM,
                            color = theme.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(
                                    SpanStyle(
                                        fontFamily = SoraFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                        color = theme.textPrimary
                                    )
                                ) {
                                    append(FormatUtils.formatCount(results.size))
                                }
                                withStyle(
                                    SpanStyle(
                                        fontFamily = InterTightFontFamily,
                                        color = theme.textSecondary
                                    )
                                ) {
                                    append(if (results.size == 1) " result" else " results")
                                }
                            },
                            fontSize = 14.sp,
                            maxLines = 1
                        )
                        if (filterState.activeFilterCount > 0 || filterState.query.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    onSetQuery("")
                                    onResetFilters()
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Clear filters",
                                    style = UmbraTextStyles.BodyM,
                                    fontWeight = FontWeight.Medium,
                                    color = theme.textPrimary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (results.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 84.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateView(
                            iconRes = UmbraIcons.MagnifyingGlass,
                            illustrationRes = R.drawable.ill_empty_search,
                            title = UmbraTextStyles.serifWithItalic("No ", "matches."),
                            subtitle = "Try another filename, date, or clear an active filter."
                        )
                    }
                } else if (circleMode) {
                    val rows = results.chunked(2)
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = peekState.activeItem == null,
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = contentBottomPad),
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                    ) {
                        items(rows) { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    CircularResultNode(
                                        item = pair[0],
                                        highlightQuery = filterState.query,
                                        isSelected = pair[0].id in selectedIds,
                                        selectionMode = selectionMode,
                                        peekState = peekState,
                                        thumbVersion = thumbVersion,
                                        onOpen = {
                                            if (selectionMode) toggleSelect(pair[0].id)
                                            else {
                                                if (filterState.query.isNotBlank()) onCommitRecentSearch(filterState.query)
                                                onOpenMedia(pair[0], orderedResultIds)
                                            }
                                        },
                                        onQuickAdd = { quickAddTarget = pair[0] },
                                        onEnterSelection = {
                                            circleMode = false
                                            selectionMode = true
                                            selectedIds = selectedIds + it.id
                                        }
                                    )
                                }
                                if (pair.size > 1) {
                                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                        CircularResultNode(
                                            item = pair[1],
                                            highlightQuery = filterState.query,
                                            isSelected = pair[1].id in selectedIds,
                                            selectionMode = selectionMode,
                                            peekState = peekState,
                                            thumbVersion = thumbVersion,
                                            onOpen = {
                                                if (selectionMode) toggleSelect(pair[1].id)
                                                else {
                                                    if (filterState.query.isNotBlank()) onCommitRecentSearch(filterState.query)
                                                    onOpenMedia(pair[1], orderedResultIds)
                                                }
                                            },
                                            onQuickAdd = { quickAddTarget = pair[1] },
                                            onEnterSelection = {
                                                circleMode = false
                                                selectionMode = true
                                                selectedIds = selectedIds + it.id
                                            }
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val cols = UmbraGridLayout.adaptiveGridColumns(maxWidth.value.toInt())
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(cols),
                            userScrollEnabled = peekState.activeItem == null,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = contentBottomPad),
                            modifier = Modifier
                                .fillMaxSize()
                                .umbraGridInteractive(
                                    gridState = gridState,
                                    orderedIds = orderedResultIds,
                                    itemsById = resultById,
                                    selectionMode = selectionMode,
                                    selectedIds = selectedIds,
                                    peekState = peekState,
                                    onTapItem = { item ->
                                        if (selectionMode) toggleSelect(item.id)
                                        else {
                                            if (filterState.query.isNotBlank()) onCommitRecentSearch(filterState.query)
                                            onOpenMedia(item, orderedResultIds)
                                        }
                                    },
                                    onSelectionModeChange = { selectionMode = it },
                                    onSelectedIdsChange = { selectedIds = it }
                                )
                        ) {
                            items(results, key = { it.id }, contentType = { "search_grid_item" }) { item ->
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

        val selectedItems = remember(results, selectedIds) {
            results.filter { it.id in selectedIds }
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
    }

    UmbraGridPeekHost(state = peekState, thumbVersion = thumbVersion)

    if (showAllFiltersSheet) {
        AllFiltersBottomSheet(
            state = filterState,
            allMedia = allMedia,
            albums = albums,
            availableTags = allExistingTags.ifEmpty { topTagNames },
            onDismiss = { showAllFiltersSheet = false },
            onApply = { updated ->
                onUpdateFilter { updated }
                showAllFiltersSheet = false
            }
        )
    }

    quickAddTarget?.let { media ->
        MoveToAlbumDialog(
            albums = albums,
            onDismiss = { quickAddTarget = null },
            onSelectAlbum = { albId ->
                onQuickAddToAlbum(media, albId)
                quickAddTarget = null
            }
        )
    }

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
        val selectedItems = results.filter { it.id in selectedIds }
        BatchExportDialog(
            selectedCount = selectedItems.size,
            onDismiss = { showExportDialog = false },
            onConfirmExport = { removeAfterExport ->
                showExportDialog = false
                selectionMode = false
                selectedIds = emptySet()
                onExportItems(selectedItems, removeAfterExport)
            }
        )
    }

    if (showAddTagSheet) {
        val selectedItems = results.filter { it.id in selectedIds }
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

    if (showCoverPickerSheet) {
        val selectedItems = results.filter { it.id in selectedIds }
        val target = selectedItems.firstOrNull()
        if (target != null) {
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
}

@Composable
private fun SearchFilterChip36(
    label: String,
    selected: Boolean,
    @DrawableRes leadingIconRes: Int? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalUmbraTheme.current
    val fill = if (selected) theme.accent else theme.surfaceRaised
    val border = if (selected) theme.accent else theme.hairline
    val contentColor = if (selected) theme.onAccent else theme.textPrimary
    AppSurface(
        shape = CircleShape,
        colorOverride = fill,
        borderColorOverride = border,
        onClick = onClick,
        modifier = modifier.height(36.dp)
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIconRes != null) {
                PhIcon(
                    resId = leadingIconRes,
                    contentDescription = null,
                    tint = if (selected) contentColor else theme.textSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = UmbraTextStyles.BodyM,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SearchCategoryTile(
    @DrawableRes iconRes: Int,
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    AppSurface(
        shape = RoundedCornerShape(24.dp),
        tone = AppSurfaceTone.SURFACE,
        onClick = onClick,
        modifier = modifier.height(72.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppSurface(
                shape = CircleShape,
                tone = AppSurfaceTone.RAISED,
                modifier = Modifier.size(40.dp)
            ) {
                PhIcon(
                    resId = iconRes,
                    contentDescription = label,
                    tint = theme.textPrimary,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = UmbraTextStyles.BodyLSemiBold,
                    color = theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = FormatUtils.formatCount(count),
                    style = UmbraTextStyles.NumeralsTabularM,
                    color = theme.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun DismissibleSearchChip(label: String, onRemove: () -> Unit) {
    val theme = LocalUmbraTheme.current
    AppSurface(
        shape = CircleShape,
        colorOverride = theme.accent,
        borderColorOverride = theme.accent,
        onClick = onRemove,
        modifier = Modifier.height(36.dp)
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = UmbraTextStyles.BodyM,
                fontWeight = FontWeight.SemiBold,
                color = theme.onAccent,
                maxLines = 1
            )
            PhIcon(
                resId = UmbraIcons.Close,
                contentDescription = "Remove $label",
                tint = theme.onAccent.copy(alpha = 0.72f),
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CircularResultNode(
    item: MediaItem,
    highlightQuery: String,
    isSelected: Boolean,
    selectionMode: Boolean,
    peekState: GridPeekState,
    thumbVersion: Int,
    onOpen: () -> Unit,
    onQuickAdd: () -> Unit,
    onEnterSelection: (MediaItem) -> Unit = {}
) {
    val theme = LocalUmbraTheme.current
    val baseName = remember(item.originalName) { item.originalName.substringBeforeLast('.') }
    val highlightedLabel = remember(baseName, highlightQuery, theme.textPrimary, theme.textSecondary) {
        buildHighlightedText(baseName, highlightQuery, theme.textPrimary, theme.textSecondary)
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(148.dp)) {
            Image(
                painter = rememberAsyncImagePainter(
                    model = VaultThumbKey(item = item, targetTierPx = 384, version = thumbVersion)
                ),
                contentDescription = item.originalName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(theme.surfaceRaised)
                    .border(
                        width = if (isSelected) 2.5.dp else 1.dp,
                        color = if (isSelected) theme.accent else theme.hairline,
                        shape = CircleShape
                    )
                    .gridPeekGesture(
                        item = item,
                        selectionMode = selectionMode,
                        peekState = peekState,
                        onTap = onOpen,
                        onEnterSelection = onEnterSelection,
                        onSelectionLongPress = { onEnterSelection(item) }
                    )
            )
            if (!selectionMode) {
                AppCircleButton(
                    iconRes = UmbraIcons.Plus,
                    contentDescription = "Quick add to album",
                    onClick = onQuickAdd,
                    size = 38.dp,
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            } else if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(theme.accent),
                    contentAlignment = Alignment.Center
                ) {
                    PhIcon(
                        resId = UmbraIcons.Check,
                        contentDescription = "Selected",
                        tint = theme.onAccent,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = highlightedLabel,
            style = UmbraTextStyles.Caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(136.dp)
        )
    }
}

private fun buildHighlightedText(
    source: String,
    query: String,
    matchColor: Color,
    defaultColor: Color
): AnnotatedString {
    val cleanQ = query.trim()
    if (cleanQ.isEmpty()) {
        return buildAnnotatedString {
            withStyle(SpanStyle(color = defaultColor)) { append(source) }
        }
    }
    val idx = source.indexOf(cleanQ, ignoreCase = true)
    if (idx < 0) {
        return buildAnnotatedString {
            withStyle(SpanStyle(color = defaultColor)) { append(source) }
        }
    }
    return buildAnnotatedString {
        withStyle(SpanStyle(color = defaultColor)) { append(source.substring(0, idx)) }
        withStyle(SpanStyle(color = matchColor, fontWeight = FontWeight.Bold)) {
            append(source.substring(idx, idx + cleanQ.length))
        }
        withStyle(SpanStyle(color = defaultColor)) { append(source.substring(idx + cleanQ.length)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AllFiltersBottomSheet(
    state: SearchFilterState,
    allMedia: List<MediaItem>,
    albums: List<AlbumWithStats>,
    availableTags: List<String>,
    onDismiss: () -> Unit,
    onApply: (SearchFilterState) -> Unit
) {
    var draft by remember(state) { mutableStateOf(state) }
    var showDatePicker by remember { mutableStateOf(false) }
    val theme = LocalUmbraTheme.current

    val liveMatches = remember(draft, allMedia, albums) {
        SearchFilterEngine.filter(
            allMedia = allMedia,
            albums = albums,
            state = draft
        )
    }
    val liveCountText = FormatUtils.formatCount(liveMatches.size)

    OverlayBottomSheet(
        key = "search_all_filters_sheet",
        onDismiss = onDismiss,
        footer = {
            AppSurface(
                shape = CircleShape,
                colorOverride = theme.accent,
                borderColorOverride = theme.accent,
                onClick = { onApply(draft) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("filters_apply_btn")
            ) {
                Text(
                    text = "Show $liveCountText ${if (liveMatches.size == 1) "result" else "results"}",
                    style = UmbraTextStyles.BodyLSemiBold,
                    color = theme.onAccent,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Filters", style = UmbraTextStyles.TitleL, color = theme.textPrimary)
            TextButton(onClick = { draft = draft.resetFilters() }) {
                Text("Reset", color = theme.textSecondary)
            }
        }

        // Type (multi-select, OR within group)
        Text("Type", style = UmbraTextStyles.Caption, color = theme.textSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SearchTypeFilter.entries) { t ->
                val selected = t in draft.types
                SearchFilterChip36(
                    label = t.label,
                    selected = selected,
                    onClick = {
                        val next = if (selected) draft.types - t else draft.types + t
                        draft = draft.copy(types = next)
                    }
                )
            }
        }

        // Favorites switch row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable { draft = draft.copy(favoritesOnly = !draft.favoritesOnly) }
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Favorites only",
                style = UmbraTextStyles.BodyL,
                color = theme.textPrimary
            )
            UmbraSwitch(
                checked = draft.favoritesOnly,
                onCheckedChange = { draft = draft.copy(favoritesOnly = it) }
            )
        }

        // Albums (multi-select, OR within group)
        if (albums.isNotEmpty()) {
            Text("Album", style = UmbraTextStyles.Caption, color = theme.textSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(albums, key = { it.id }) { alb ->
                    val selected = alb.id in draft.albumIds
                    SearchFilterChip36(
                        label = alb.name,
                        selected = selected,
                        onClick = {
                            val next = if (selected) draft.albumIds - alb.id else draft.albumIds + alb.id
                            draft = draft.copy(albumIds = next)
                        }
                    )
                }
            }
        }

        // Tags (multi-select chips, OR within group)
        if (availableTags.isNotEmpty()) {
            Text("Tags", style = UmbraTextStyles.Caption, color = theme.textSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                availableTags.forEach { tag ->
                    val selected = draft.tags.any { it.equals(tag, ignoreCase = true) }
                    SearchFilterChip36(
                        label = "#$tag",
                        selected = selected,
                        onClick = {
                            val next = if (selected) {
                                draft.tags.filterNot { it.equals(tag, ignoreCase = true) }.toSet()
                            } else {
                                draft.tags + tag
                            }
                            draft = draft.copy(tags = next)
                        }
                    )
                }
            }
        }

        // Orientation (multi-select, OR within group)
        Text("Orientation", style = UmbraTextStyles.Caption, color = theme.textSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SearchOrientationFilter.entries) { orient ->
                val selected = orient in draft.orientations
                SearchFilterChip36(
                    label = orient.label,
                    selected = selected,
                    onClick = {
                        val next = if (selected) draft.orientations - orient else draft.orientations + orient
                        draft = draft.copy(orientations = next)
                    }
                )
            }
        }

        // Date preset + Custom range picker trigger
        Text("Date", style = UmbraTextStyles.Caption, color = theme.textSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SearchDatePreset.entries) { preset ->
                SearchFilterChip36(
                    label = if (preset == SearchDatePreset.CUSTOM && draft.datePreset == SearchDatePreset.CUSTOM) {
                        formatCustomRangeLabel(draft.customStartDateMs, draft.customEndDateMs)
                    } else {
                        preset.label
                    },
                    selected = draft.datePreset == preset,
                    onClick = {
                        if (preset == SearchDatePreset.CUSTOM) {
                            showDatePicker = true
                        } else {
                            draft = draft.copy(
                                datePreset = preset,
                                customStartDateMs = null,
                                customEndDateMs = null
                            )
                        }
                    }
                )
            }
        }

        // Date range picker row
        AppSurface(
            shape = RoundedCornerShape(16.dp),
            tone = AppSurfaceTone.RAISED,
            onClick = { showDatePicker = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PhIcon(
                        resId = UmbraIcons.Clock,
                        contentDescription = null,
                        tint = theme.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (draft.datePreset == SearchDatePreset.CUSTOM) {
                            formatCustomRangeLabel(draft.customStartDateMs, draft.customEndDateMs)
                        } else {
                            "Pick custom date range"
                        },
                        style = UmbraTextStyles.BodyM,
                        color = theme.textPrimary
                    )
                }
                PhIcon(
                    resId = UmbraIcons.CaretRight,
                    contentDescription = null,
                    tint = theme.textTertiary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Size
        Text("Size", style = UmbraTextStyles.Caption, color = theme.textSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SearchSizePreset.entries) { sz ->
                SearchFilterChip36(
                    label = sz.label,
                    selected = draft.sizePreset == sz,
                    onClick = { draft = draft.copy(sizePreset = sz) }
                )
            }
        }

        // Duration (videos)
        Text("Duration (videos)", style = UmbraTextStyles.Caption, color = theme.textSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SearchDurationPreset.entries) { dur ->
                SearchFilterChip36(
                    label = dur.label,
                    selected = draft.durationPreset == dur,
                    onClick = { draft = draft.copy(durationPreset = dur) }
                )
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = draft.customStartDateMs,
            initialSelectedEndDateMillis = draft.customEndDateMs
        )
        OverlayDialog(
            key = "search_custom_date_picker",
            onDismiss = { showDatePicker = false }
        ) {
            Text("Custom date range", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
            DateRangePicker(
                state = pickerState,
                colors = DatePickerDefaults.colors(
                    containerColor = theme.surface,
                    titleContentColor = theme.textPrimary,
                    headlineContentColor = theme.textPrimary,
                    weekdayContentColor = theme.textSecondary,
                    subheadContentColor = theme.textSecondary,
                    dayContentColor = theme.textPrimary,
                    selectedDayContainerColor = theme.accent,
                    selectedDayContentColor = theme.onAccent,
                    todayContentColor = theme.accent,
                    todayDateBorderColor = theme.accent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", color = theme.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                AppSurface(
                    shape = CircleShape,
                    colorOverride = theme.accent,
                    borderColorOverride = theme.accent,
                    onClick = {
                        val s = pickerState.selectedStartDateMillis
                        val e = pickerState.selectedEndDateMillis?.let { it + (24L * 60L * 60L * 1000L - 1L) }
                        if (s != null || e != null) {
                            draft = draft.copy(
                                datePreset = SearchDatePreset.CUSTOM,
                                customStartDateMs = s,
                                customEndDateMs = e
                            )
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(
                        text = "Apply",
                        style = UmbraTextStyles.BodyM,
                        fontWeight = FontWeight.SemiBold,
                        color = theme.onAccent,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

private fun formatCustomRangeLabel(startMs: Long?, endMs: Long?): String {
    val fmt = SimpleDateFormat("MMM d", Locale.US)
    return when {
        startMs != null && endMs != null -> "${fmt.format(Date(startMs))} – ${fmt.format(Date(endMs))}"
        startMs != null -> "From ${fmt.format(Date(startMs))}"
        endMs != null -> "Until ${fmt.format(Date(endMs))}"
        else -> "Custom range"
    }
}
