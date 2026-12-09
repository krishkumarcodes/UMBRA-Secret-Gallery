package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.data.db.AlbumWithStats
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.vault.VaultThumbKey
import com.example.ui.components.AppCheckboxRow
import com.example.ui.components.AppChip
import com.example.ui.components.AppCircleButton
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCircleButton
import com.example.ui.components.GlassSurface
import com.example.ui.components.GridPeekState
import com.example.ui.components.LocalUmbraHaptics
import com.example.ui.components.MediaThumbnailBox
import com.example.ui.components.OverlayBottomSheet
import com.example.ui.components.PhIcon
import com.example.ui.components.SectionHeader
import com.example.ui.components.UmbraGridPeekHost
import com.example.ui.components.UmbraIcons
import com.example.ui.components.gridPeekGesture
import com.example.ui.components.rememberGridPeekState
import com.example.ui.components.umbraGridInteractive
import com.example.ui.theme.InstrumentSerifFamily
import com.example.ui.theme.InterTightFontFamily
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SearchDateRange(val label: String, val windowMs: Long?) {
    ANY("All time", null),
    WEEK("Last 7 days", 7L * 24 * 60 * 60 * 1000L),
    MONTH("Last 30 days", 30L * 24 * 60 * 60 * 1000L),
    YEAR("Past year", 365L * 24 * 60 * 60 * 1000L)
}

enum class SearchDurationFilter(val label: String) {
    ANY("Any length"),
    SHORT("Under 30s"),
    MEDIUM("30s – 2m"),
    LONG("Over 2m")
}

data class SearchFilterState(
    val typeFilter: String? = null, // "image" | "video"
    val gifOnly: Boolean = false,
    val orientationFilter: String? = null, // "portrait" | "landscape" | "square"
    val selectedTag: String? = null,
    val albumId: Long? = null,
    val favoritesOnly: Boolean = false,
    val dateRange: SearchDateRange = SearchDateRange.ANY,
    val durationFilter: SearchDurationFilter = SearchDurationFilter.ANY,
    val minSizeMb: Int = 0
) {
    val hasActiveFilters: Boolean
        get() = typeFilter != null ||
            gifOnly ||
            orientationFilter != null ||
            selectedTag != null ||
            albumId != null ||
            favoritesOnly ||
            dateRange != SearchDateRange.ANY ||
            durationFilter != SearchDurationFilter.ANY ||
            minSizeMb > 0
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun SearchScreen(
    allMedia: List<MediaItem>,
    albums: List<AlbumWithStats>,
    recentSearches: List<String>,
    topTagNames: List<String> = emptyList(),
    smartTagsEnabled: Boolean,
    thumbVersion: Int = 0,
    previewOnLongPress: Boolean = true,
    scrollToMediaId: Long? = null,
    scrollToNonce: Int = 0,
    onCommitRecentSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    onBack: () -> Unit,
    onOpenMedia: (MediaItem, List<Long>) -> Unit,
    onQuickAddToAlbum: (MediaItem, Long?) -> Unit,
    onDeleteItems: (List<Long>) -> Unit = {},
    onSetFavorites: (List<Long>, Boolean) -> Unit = { _, _ -> },
    onShareItems: (List<MediaItem>) -> Unit = {}
) {
    val theme = LocalUmbraTheme.current
    val haptics = LocalUmbraHaptics.current
    val peekState = rememberGridPeekState()
    var query by remember { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }
    LaunchedEffect(query) {
        if (query.isBlank()) {
            debouncedQuery = ""
        } else {
            delay(150)
            debouncedQuery = query
        }
    }
    var filterState by remember { mutableStateOf(SearchFilterState()) }
    var circleMode by remember { mutableStateOf(true) }
    var showAllFiltersSheet by remember { mutableStateOf(false) }
    var quickAddTarget by remember { mutableStateOf<MediaItem?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }

    BackHandler {
        if (selectionMode) {
            selectionMode = false
            selectedIds = emptySet()
        } else {
            onBack()
        }
    }

    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val albumNameMap = remember(albums) { albums.associate { it.id to it.name } }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    val isSearching = debouncedQuery.isNotBlank() || query.isNotBlank() || filterState.hasActiveFilters

    val photoCount = remember(allMedia) { allMedia.count { it.type == MediaType.IMAGE } }
    val videoCount = remember(allMedia) { allMedia.count { it.type == MediaType.VIDEO } }
    val gifCount = remember(allMedia) { allMedia.count { it.extension.equals("gif", true) } }
    val favCount = remember(allMedia) { allMedia.count { it.isFavorite } }

    val results = remember(allMedia, debouncedQuery, filterState, albumNameMap, smartTagsEnabled) {
        if (debouncedQuery.isBlank() && !filterState.hasActiveFilters) return@remember emptyList()
        val q = debouncedQuery.trim().lowercase()
        val now = System.currentTimeMillis()
        allMedia.filter { item ->
            val albumName = item.albumId?.let { albumNameMap[it] }?.lowercase().orEmpty()
            val dateText = dateFmt.format(Date(item.dateTaken)).lowercase()
            val typeWords = buildString {
                if (item.type == MediaType.VIDEO) append("video ")
                if (item.type == MediaType.IMAGE) append("photo image ")
                if (item.extension.equals("gif", true)) append("gif ")
                append(item.extension.lowercase())
            }
            val matchesQuery = q.isEmpty() ||
                item.originalName.lowercase().contains(q) ||
                albumName.contains(q) ||
                dateText.contains(q) ||
                typeWords.contains(q) ||
                item.tags.lowercase().contains(q)

            val matchesType = filterState.typeFilter == null || item.type == filterState.typeFilter
            val matchesGif = !filterState.gifOnly || item.extension.equals("gif", true)
            val matchesAlbum = filterState.albumId == null || item.albumId == filterState.albumId
            val matchesFav = !filterState.favoritesOnly || item.isFavorite
            val matchesSize = item.size >= filterState.minSizeMb.toLong() * 1024L * 1024L
            val matchesTag = filterState.selectedTag == null ||
                item.tags.split(',').any { it.trim().equals(filterState.selectedTag, ignoreCase = true) }
            val matchesDate = filterState.dateRange.windowMs?.let { win ->
                item.dateTaken >= (now - win)
            } ?: true
            val matchesDuration = when (filterState.durationFilter) {
                SearchDurationFilter.ANY -> true
                SearchDurationFilter.SHORT -> item.type == MediaType.VIDEO && item.duration < 30_000L
                SearchDurationFilter.MEDIUM -> item.type == MediaType.VIDEO && item.duration in 30_000L..120_000L
                SearchDurationFilter.LONG -> item.type == MediaType.VIDEO && item.duration > 120_000L
            }
            val matchesOrient = when (filterState.orientationFilter) {
                "portrait" -> item.height > item.width
                "landscape" -> item.width > item.height
                "square" -> item.width > 0 && kotlin.math.abs(item.width - item.height) < (item.width * 0.15f)
                else -> true
            }

            matchesQuery && matchesType && matchesGif && matchesAlbum && matchesFav &&
                matchesSize && matchesTag && matchesDate && matchesDuration && matchesOrient
        }
    }

    val orderedResultIds = remember(results) { results.map { it.id } }
    val resultById = remember(results) { results.associateBy { it.id } }

    LaunchedEffect(scrollToNonce) {
        if (scrollToNonce <= 0 || scrollToMediaId == null) return@LaunchedEffect
        val idx = results.indexOfFirst { it.id == scrollToMediaId }
        if (idx >= 0) {
            if (circleMode) listState.scrollToItem(idx / 2) else gridState.scrollToItem(idx)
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
            .background(theme.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: Back left, Select + layout toggle right (Circles <-> Grid)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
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
                        onClick = {
                            if (selectionMode) {
                                selectionMode = false
                                selectedIds = emptySet()
                            } else onBack()
                        }
                    )
                    Text(
                        text = if (selectionMode) "${selectedIds.size} selected" else "Search",
                        style = if (selectionMode) UmbraTextStyles.TitleM else UmbraTextStyles.PageTitleSerif,
                        color = theme.textPrimary
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isSearching && results.isNotEmpty() && !selectionMode) {
                        AppCircleButton(
                            iconRes = UmbraIcons.CheckCircle,
                            contentDescription = "Select",
                            onClick = { selectionMode = true },
                            modifier = Modifier.testTag("search_select_btn")
                        )
                    } else if (selectionMode && results.isNotEmpty()) {
                        AppSurface(
                            shape = CircleShape,
                            tone = AppSurfaceTone.RAISED,
                            onClick = { selectedIds = orderedResultIds.toSet() }
                        ) {
                            Text(
                                text = "Select all",
                                style = UmbraTextStyles.BodyM,
                                color = theme.textPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                    AppCircleButton(
                        iconRes = if (circleMode) UmbraIcons.SquaresFour else UmbraIcons.CirclesFour,
                        contentDescription = "Toggle circle or grid layout",
                        tint = if (!circleMode) theme.onAccent else theme.textPrimary,
                        containerColor = if (!circleMode) theme.accent else theme.surfaceRaised,
                        onClick = { circleMode = !circleMode }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Large wide glass-style rounded search field (28dp radius, auto-focus, blinking caret, Instrument Serif placeholder)
            AppSurface(
                shape = RoundedCornerShape(28.dp),
                tone = AppSurfaceTone.RAISED,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .heightIn(min = 56.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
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
                        if (query.isEmpty()) {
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
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = theme.textPrimary,
                                fontSize = 18.sp,
                                lineHeight = 24.sp,
                                fontFamily = InterTightFontFamily,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(theme.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                if (query.isNotBlank()) onCommitRecentSearch(query)
                            }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .testTag("search_input")
                        )
                    }
                    if (query.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        AppCircleButton(
                            iconRes = UmbraIcons.Close,
                            contentDescription = "Clear search",
                            onClick = { query = "" },
                            size = 32.dp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Active dismissible filter chips + "See all filters"
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                filterState.typeFilter?.let { t ->
                    DismissibleSearchChip(label = if (t == MediaType.IMAGE) "photos" else "videos") {
                        filterState = filterState.copy(typeFilter = null)
                    }
                }
                if (filterState.gifOnly) {
                    DismissibleSearchChip(label = "GIFs") { filterState = filterState.copy(gifOnly = false) }
                }
                filterState.orientationFilter?.let { o ->
                    DismissibleSearchChip(label = o) { filterState = filterState.copy(orientationFilter = null) }
                }
                filterState.albumId?.let { aId ->
                    DismissibleSearchChip(label = albumNameMap[aId] ?: "Album") {
                        filterState = filterState.copy(albumId = null)
                    }
                }
                if (filterState.dateRange != SearchDateRange.ANY) {
                    DismissibleSearchChip(label = filterState.dateRange.label) {
                        filterState = filterState.copy(dateRange = SearchDateRange.ANY)
                    }
                }
                if (filterState.durationFilter != SearchDurationFilter.ANY) {
                    DismissibleSearchChip(label = filterState.durationFilter.label) {
                        filterState = filterState.copy(durationFilter = SearchDurationFilter.ANY)
                    }
                }
                filterState.selectedTag?.let { tag ->
                    DismissibleSearchChip(label = "#$tag") { filterState = filterState.copy(selectedTag = null) }
                }
                if (filterState.favoritesOnly) {
                    DismissibleSearchChip(label = "favorites") { filterState = filterState.copy(favoritesOnly = false) }
                }
                if (filterState.minSizeMb > 0) {
                    DismissibleSearchChip(label = ">${filterState.minSizeMb} MB") {
                        filterState = filterState.copy(minSizeMb = 0)
                    }
                }
                AppSurface(
                    shape = CircleShape,
                    tone = AppSurfaceTone.RAISED,
                    onClick = { showAllFiltersSheet = true },
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("see_all_filters_btn")
                ) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PhIcon(
                            resId = UmbraIcons.SlidersHorizontal,
                            contentDescription = null,
                            tint = theme.textPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("See all filters", style = UmbraTextStyles.BodyM, color = theme.textPrimary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (!isSearching) {
                // Empty field discovery sections: Browse by category (2x2), Recent searches, Quick filters
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.fillMaxSize()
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
                                        filterState = filterState.copy(typeFilter = MediaType.IMAGE, gifOnly = false)
                                    }
                                )
                                SearchCategoryTile(
                                    iconRes = UmbraIcons.VideoCameraDuotone,
                                    label = "Videos",
                                    count = videoCount,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        filterState = filterState.copy(typeFilter = MediaType.VIDEO, gifOnly = false)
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
                                        filterState = filterState.copy(gifOnly = true, typeFilter = null)
                                    }
                                )
                                SearchCategoryTile(
                                    iconRes = UmbraIcons.HeartDuotone,
                                    label = "Favorites",
                                    count = favCount,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        filterState = filterState.copy(favoritesOnly = true)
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
                                    AppChip(
                                        label = recent,
                                        selected = false,
                                        leadingIconRes = UmbraIcons.Clock,
                                        onClick = { query = recent }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        SectionHeader(title = "Quick filters")
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val quick = listOf("Portrait", "Landscape", "Video", "Recent", "Large")
                            items(quick) { qLabel ->
                                AppChip(
                                    label = qLabel,
                                    selected = false,
                                    onClick = {
                                        when (qLabel) {
                                            "Portrait" -> filterState = filterState.copy(orientationFilter = "portrait")
                                            "Landscape" -> filterState = filterState.copy(orientationFilter = "landscape")
                                            "Video" -> filterState = filterState.copy(typeFilter = MediaType.VIDEO)
                                            "Recent" -> filterState = filterState.copy(dateRange = SearchDateRange.WEEK)
                                            "Large" -> filterState = filterState.copy(minSizeMb = 20)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    if (topTagNames.isNotEmpty()) {
                        item {
                            SectionHeader(title = "Tags")
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(topTagNames) { tag ->
                                    AppChip(
                                        label = tag,
                                        selected = false,
                                        onClick = { filterState = filterState.copy(selectedTag = tag) }
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (results.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyStateView(
                        iconRes = UmbraIcons.MagnifyingGlass,
                        title = UmbraTextStyles.serifWithItalic("No ", "matches."),
                        subtitle = "Try another filename, date, or clear an active filter."
                    )
                }
            } else {
                // Result count / selection hint header
                Text(
                    text = if (selectionMode) {
                        if (circleMode) "Tap or hold items to select" else "Tap or drag across items to select"
                    } else {
                        "${results.size} ${if (results.size == 1) "result" else "results"}"
                    },
                    style = UmbraTextStyles.NumeralsTabularM,
                    color = theme.textSecondary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))

                if (circleMode) {
                    val rows = results.chunked(2)
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = if (selectionMode) 96.dp else 28.dp),
                        modifier = Modifier.fillMaxSize()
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
                                        highlightQuery = query,
                                        isSelected = pair[0].id in selectedIds,
                                        selectionMode = selectionMode,
                                        peekEnabled = previewOnLongPress,
                                        peekState = peekState,
                                        thumbVersion = thumbVersion,
                                        onOpen = {
                                            if (selectionMode) toggleSelect(pair[0].id)
                                            else {
                                                if (query.isNotBlank()) onCommitRecentSearch(query)
                                                onOpenMedia(pair[0], orderedResultIds)
                                            }
                                        },
                                        onOpenViewer = {
                                            if (query.isNotBlank()) onCommitRecentSearch(query)
                                            onOpenMedia(it, orderedResultIds)
                                        },
                                        onQuickAdd = { quickAddTarget = pair[0] },
                                        onEnterSelection = {
                                            selectionMode = true
                                            selectedIds = selectedIds + it.id
                                        }
                                    )
                                }
                                if (pair.size > 1) {
                                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                        CircularResultNode(
                                            item = pair[1],
                                            highlightQuery = query,
                                            isSelected = pair[1].id in selectedIds,
                                            selectionMode = selectionMode,
                                            peekEnabled = previewOnLongPress,
                                            peekState = peekState,
                                            thumbVersion = thumbVersion,
                                            onOpen = {
                                                if (selectionMode) toggleSelect(pair[1].id)
                                                else {
                                                    if (query.isNotBlank()) onCommitRecentSearch(query)
                                                    onOpenMedia(pair[1], orderedResultIds)
                                                }
                                            },
                                            onOpenViewer = {
                                                if (query.isNotBlank()) onCommitRecentSearch(query)
                                                onOpenMedia(it, orderedResultIds)
                                            },
                                            onQuickAdd = { quickAddTarget = pair[1] },
                                            onEnterSelection = {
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
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = if (selectionMode) 96.dp else 24.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .umbraGridInteractive(
                                gridState = gridState,
                                orderedIds = orderedResultIds,
                                itemsById = resultById,
                                peekEnabled = previewOnLongPress,
                                selectionMode = selectionMode,
                                selectedIds = selectedIds,
                                peekState = peekState,
                                onTapItem = { item ->
                                    if (selectionMode) toggleSelect(item.id)
                                    else {
                                        if (query.isNotBlank()) onCommitRecentSearch(query)
                                        onOpenMedia(item, orderedResultIds)
                                    }
                                },
                                onOpenViewer = {
                                    if (query.isNotBlank()) onCommitRecentSearch(query)
                                    onOpenMedia(it, orderedResultIds)
                                },
                                onSelectionModeChange = { selectionMode = it },
                                onSelectedIdsChange = { selectedIds = it }
                            )
                    ) {
                        items(results, key = { it.id }) { item ->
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

        // Selection action bar when user long-presses search results
        if (selectionMode) {
            val selectedItems = results.filter { it.id in selectedIds }
            GlassSurface(
                shape = RoundedCornerShape(32.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                    GlassCircleButton(
                        iconRes = UmbraIcons.Close,
                        contentDescription = "Done",
                        overPhoto = false,
                        onClick = {
                            selectionMode = false
                            selectedIds = emptySet()
                        }
                    )
                }
            }
        }
    }

    UmbraGridPeekHost(state = peekState, thumbVersion = thumbVersion)

    if (showAllFiltersSheet) {
        AllFiltersBottomSheet(
            state = filterState,
            albums = albums,
            topTagNames = topTagNames,
            onDismiss = { showAllFiltersSheet = false },
            onApply = {
                filterState = it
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
        shape = RoundedCornerShape(20.dp),
        tone = AppSurfaceTone.SURFACE,
        onClick = onClick,
        modifier = modifier.height(72.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AppSurface(
                shape = CircleShape,
                tone = AppSurfaceTone.RAISED,
                modifier = Modifier.size(44.dp)
            ) {
                PhIcon(
                    resId = iconRes,
                    contentDescription = label,
                    tint = theme.textPrimary,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(28.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = UmbraTextStyles.BodyM,
                    fontWeight = FontWeight.Medium,
                    color = theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$count",
                    style = UmbraTextStyles.NumeralsTabularM,
                    color = theme.textSecondary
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
        tone = AppSurfaceTone.RAISED,
        onClick = onRemove,
        modifier = Modifier.height(36.dp)
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = UmbraTextStyles.BodyM, color = theme.textPrimary)
            Spacer(modifier = Modifier.width(6.dp))
            PhIcon(
                resId = UmbraIcons.Close,
                contentDescription = "Remove $label",
                tint = theme.textSecondary,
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
    peekEnabled: Boolean,
    peekState: GridPeekState,
    thumbVersion: Int,
    onOpen: () -> Unit,
    onOpenViewer: (MediaItem) -> Unit,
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
                    .border(if (isSelected) 2.5.dp else 1.dp, if (isSelected) theme.accent else theme.hairline, CircleShape)
                    .gridPeekGesture(
                        item = item,
                        peekEnabled = peekEnabled,
                        selectionMode = selectionMode,
                        peekState = peekState,
                        onTap = onOpen,
                        onOpenViewer = onOpenViewer,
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

@Composable
private fun AllFiltersBottomSheet(
    state: SearchFilterState,
    albums: List<AlbumWithStats>,
    topTagNames: List<String>,
    onDismiss: () -> Unit,
    onApply: (SearchFilterState) -> Unit
) {
    var draft by remember { mutableStateOf(state) }
    val theme = LocalUmbraTheme.current

    OverlayBottomSheet(
        key = "search_all_filters_sheet",
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { draft = SearchFilterState() }) {
                    Text("Reset", color = theme.textSecondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = theme.textSecondary)
                    }
                    AppSurface(
                        shape = CircleShape,
                        colorOverride = theme.accent,
                        borderColorOverride = theme.accent,
                        onClick = { onApply(draft) }
                    ) {
                        Text(
                            text = "Apply",
                            style = UmbraTextStyles.BodyM,
                            fontWeight = FontWeight.SemiBold,
                            color = theme.onAccent,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    ) {
        Text("Search filters", style = UmbraTextStyles.TitleL, color = theme.textPrimary)

        Text("Type", style = UmbraTextStyles.Caption, color = theme.textSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                AppChip(
                    label = "All",
                    selected = draft.typeFilter == null && !draft.gifOnly,
                    onClick = { draft = draft.copy(typeFilter = null, gifOnly = false) }
                )
            }
            item {
                AppChip(
                    label = "Photos",
                    selected = draft.typeFilter == MediaType.IMAGE && !draft.gifOnly,
                    onClick = { draft = draft.copy(typeFilter = MediaType.IMAGE, gifOnly = false) }
                )
            }
            item {
                AppChip(
                    label = "Videos",
                    selected = draft.typeFilter == MediaType.VIDEO,
                    onClick = { draft = draft.copy(typeFilter = MediaType.VIDEO, gifOnly = false) }
                )
            }
            item {
                AppChip(
                    label = "GIFs",
                    selected = draft.gifOnly,
                    onClick = { draft = draft.copy(typeFilter = null, gifOnly = true) }
                )
            }
        }

        if (albums.isNotEmpty()) {
            Text("Album", style = UmbraTextStyles.Caption, color = theme.textSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    AppChip(
                        label = "Any album",
                        selected = draft.albumId == null,
                        onClick = { draft = draft.copy(albumId = null) }
                    )
                }
                items(albums, key = { it.id }) { alb ->
                    AppChip(
                        label = alb.name,
                        selected = draft.albumId == alb.id,
                        onClick = { draft = draft.copy(albumId = alb.id) }
                    )
                }
            }
        }

        Text("Date range", style = UmbraTextStyles.Caption, color = theme.textSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SearchDateRange.entries) { dr ->
                AppChip(
                    label = dr.label,
                    selected = draft.dateRange == dr,
                    onClick = { draft = draft.copy(dateRange = dr) }
                )
            }
        }

        Text("Orientation", style = UmbraTextStyles.Caption, color = theme.textSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val orients = listOf(null to "Any", "portrait" to "Portrait", "landscape" to "Landscape", "square" to "Square")
            items(orients) { (o, lbl) ->
                AppChip(
                    label = lbl,
                    selected = draft.orientationFilter == o,
                    onClick = { draft = draft.copy(orientationFilter = o) }
                )
            }
        }

        Text("Duration (videos)", style = UmbraTextStyles.Caption, color = theme.textSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SearchDurationFilter.entries) { dur ->
                AppChip(
                    label = dur.label,
                    selected = draft.durationFilter == dur,
                    onClick = { draft = draft.copy(durationFilter = dur) }
                )
            }
        }

        Text("Minimum file size", style = UmbraTextStyles.Caption, color = theme.textSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val sizes = listOf(0 to "Any", 5 to "> 5 MB", 20 to "> 20 MB", 100 to "> 100 MB")
            items(sizes) { (mb, lbl) ->
                AppChip(
                    label = lbl,
                    selected = draft.minSizeMb == mb,
                    onClick = { draft = draft.copy(minSizeMb = mb) }
                )
            }
        }

        if (topTagNames.isNotEmpty()) {
            Text("Tags", style = UmbraTextStyles.Caption, color = theme.textSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    AppChip(
                        label = "Any tag",
                        selected = draft.selectedTag == null,
                        onClick = { draft = draft.copy(selectedTag = null) }
                    )
                }
                items(topTagNames) { tag ->
                    AppChip(
                        label = tag,
                        selected = draft.selectedTag == tag,
                        onClick = { draft = draft.copy(selectedTag = if (draft.selectedTag == tag) null else tag) }
                    )
                }
            }
        }

        AppCheckboxRow(
            label = "Favorites only",
            checked = draft.favoritesOnly,
            onCheckedChange = { draft = draft.copy(favoritesOnly = it) }
        )
    }
}
