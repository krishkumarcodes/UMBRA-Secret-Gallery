package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import coil.compose.rememberAsyncImagePainter
import com.example.R
import com.example.data.db.AlbumWithStats
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.vault.VaultThumbKey
import com.example.ui.components.AppCircleButton
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FormatUtils
import com.example.ui.components.GlassSurface
import com.example.ui.components.OverlayDialog
import com.example.ui.components.PhIcon
import com.example.ui.components.SectionHeader
import com.example.ui.components.UmbraIcons
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraTextStyles
import kotlin.math.absoluteValue

enum class SmartAlbumType(val title: String, @DrawableRes val iconRes: Int) {
    ALL("All media", UmbraIcons.ImageSquareDuotone),
    FAVORITES("Favorites", UmbraIcons.HeartDuotone),
    VIDEOS("Videos", UmbraIcons.VideoCameraDuotone),
    PHOTOS("Photos", UmbraIcons.ImageDuotone),
    RECENT("Recent", UmbraIcons.Clock),
    GIFS("GIFs", UmbraIcons.GifDuotone),
    LARGE("Large files", UmbraIcons.HardDrivesDuotone),
    TRASH("Trash", UmbraIcons.TrashDuotone);

    fun filterMedia(allMedia: List<MediaItem>): List<MediaItem> = when (this) {
        ALL -> allMedia
        FAVORITES -> allMedia.filter { it.isFavorite }
        VIDEOS -> allMedia.filter { it.type == MediaType.VIDEO }
        PHOTOS -> allMedia.filter { it.type == MediaType.IMAGE && !it.extension.equals("gif", ignoreCase = true) }
        RECENT -> allMedia.take(25)
        GIFS -> allMedia.filter { it.extension.equals("gif", true) }
        LARGE -> allMedia.filter { it.size > 20L * 1024L * 1024L }
        TRASH -> emptyList()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumsScreen(
    albums: List<AlbumWithStats>,
    allMedia: List<MediaItem>,
    trashCount: Int,
    thumbVersion: Int = 0,
    scrollToTopNonce: Int = 0,
    onModalStateChange: (Boolean) -> Unit = {},
    onFocusCoverChange: (MediaItem?) -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenSmartAlbum: (SmartAlbumType) -> Unit,
    onCreateAlbum: (name: String, desc: String, colorTag: Int) -> Unit,
    onTogglePinAlbum: (AlbumWithStats) -> Unit
) {
    val theme = LocalUmbraTheme.current
    var carouselMode by remember { mutableStateOf(true) }
    var showCreateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(showCreateDialog) {
        onModalStateChange(showCreateDialog)
    }

    val mediaById = remember(allMedia) { allMedia.associateBy { it.id } }
    val mediaByAlbum = remember(allMedia) { allMedia.groupBy { it.albumId } }

    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = 64.dp + 12.dp + navBottomInset + 24.dp

    val smartCollections = remember {
        listOf(
            SmartAlbumType.ALL,
            SmartAlbumType.FAVORITES,
            SmartAlbumType.VIDEOS,
            SmartAlbumType.PHOTOS,
            SmartAlbumType.GIFS,
            SmartAlbumType.TRASH
        )
    }

    val isCompactHeight = LocalConfiguration.current.screenHeightDp < 700
    val albumsListState = rememberLazyListState()
    LaunchedEffect(scrollToTopNonce) {
        if (scrollToTopNonce <= 0) return@LaunchedEffect
        if (theme.reduceMotion) {
            albumsListState.scrollToItem(0)
        } else {
            if (albumsListState.firstVisibleItemIndex > 12) albumsListState.scrollToItem(6)
            albumsListState.animateScrollToItem(0)
        }
    }
    val collapseRangePx = with(LocalDensity.current) { 56.dp.toPx() }
    val titleCollapseFraction by remember(collapseRangePx) {
        derivedStateOf {
            if (albumsListState.firstVisibleItemIndex > 0) 1f
            else (albumsListState.firstVisibleItemScrollOffset / collapseRangePx).coerceIn(0f, 1f)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .displayCutoutPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .height(56.dp)
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Albums",
                style = UmbraTextStyles.PageTitleSerif,
                color = theme.textPrimary,
                modifier = Modifier.graphicsLayer {
                    val scale = 1f - (1f - 22f / 40f) * titleCollapseFraction
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    translationY = 4f * (1f - titleCollapseFraction)
                }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppCircleButton(
                    iconRes = if (carouselMode) UmbraIcons.SquaresFour else UmbraIcons.Rows,
                    contentDescription = "Switch album layout",
                    onClick = { carouselMode = !carouselMode },
                    modifier = Modifier.testTag("albums_view_toggle")
                )
                AppCircleButton(
                    iconRes = UmbraIcons.FolderPlus,
                    contentDescription = "New album",
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("albums_create_btn")
                )
            }
        }

        LazyColumn(
            state = albumsListState,
            contentPadding = PaddingValues(top = 4.dp, bottom = bottomClearance),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize()
        ) {
        if (albums.isEmpty()) {
            item(key = "albums_empty") {
                EmptyStateView(
                    iconRes = UmbraIcons.StackDuotone,
                    illustrationRes = R.drawable.ill_empty_albums,
                    title = UmbraTextStyles.serifWithItalic("Create your first ", "album."),
                    subtitle = "Group trips, private moments or build free-form collages.",
                    actionLabel = "New album",
                    onAction = { showCreateDialog = true },
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
        } else if (carouselMode) {
            item(key = "albums_carousel") {
                val pagerState = rememberPagerState(pageCount = { albums.size })
                val focusedAlbum = albums.getOrNull(pagerState.currentPage)
                val focusedItems = focusedAlbum?.let { mediaByAlbum[it.id].orEmpty() }.orEmpty()
                val focusedCover = focusedAlbum?.coverMediaId?.let { mediaById[it] } ?: focusedItems.firstOrNull()

                LaunchedEffect(focusedCover?.id) {
                    onFocusCoverChange(focusedCover)
                }

                Spacer(modifier = Modifier.height(12.dp))

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                ) {
                    val sidePadding = maxWidth * 0.14f
                    val carouselHeight = if (isCompactHeight) 340.dp else 440.dp
                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = sidePadding),
                        pageSpacing = 12.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(carouselHeight)
                    ) { page ->
                        val alb = albums[page]
                        val albMedia = mediaByAlbum[alb.id].orEmpty()
                        val cover = alb.coverMediaId?.let { mediaById[it] } ?: albMedia.firstOrNull()
                        val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
                        val scale = lerp(1f, 0.88f, pageOffset.coerceIn(0f, 1f))
                        val alphaVal = lerp(1f, 0.60f, pageOffset.coerceIn(0f, 1f))

                        val metaSpan = remember(albMedia, alb.itemCount) {
                            if (albMedia.isNotEmpty()) {
                                val minD = albMedia.minOf { it.dateTaken }
                                val maxD = albMedia.maxOf { it.dateTaken }
                                "${FormatUtils.formatMonthDay(minD)} – ${FormatUtils.formatMonthDay(maxD)} · ${alb.itemCount} items"
                            } else {
                                "${alb.itemCount} items"
                            }
                        }

                        AppSurface(
                            shape = RoundedCornerShape(32.dp),
                            tone = AppSurfaceTone.SURFACE,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = alphaVal
                                }
                                .combinedClickable(
                                    onClick = { onOpenAlbum(alb.id) },
                                    onLongClick = { onTogglePinAlbum(alb) }
                                )
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                if (cover != null) {
                                    Image(
                                        painter = rememberAsyncImagePainter(
                                            model = VaultThumbKey(item = cover, targetTierPx = 768, version = thumbVersion)
                                        ),
                                        contentDescription = alb.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(theme.surfaceRaised)
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    Color.Black.copy(alpha = 0.2f),
                                                    Color.Black.copy(alpha = 0.72f)
                                                )
                                            )
                                        )
                                )

                                if (alb.pinned) {
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        GlassSurface(shape = CircleShape, overPhoto = true) {
                                            PhIcon(
                                                resId = UmbraIcons.PushPin,
                                                contentDescription = "Pinned",
                                                tint = Color.White,
                                                modifier = Modifier
                                                    .padding(8.dp)
                                                    .size(16.dp)
                                            )
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(22.dp)
                                ) {
                                    if (albMedia.isNotEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .width(68.dp)
                                                .height(28.dp)
                                        ) {
                                            albMedia.take(3).forEachIndexed { idx, m ->
                                                Image(
                                                    painter = rememberAsyncImagePainter(
                                                        model = VaultThumbKey(item = m, targetTierPx = 160, version = thumbVersion)
                                                    ),
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .offset(x = (idx * 18).dp)
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .border(1.5.dp, Color.White, CircleShape)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(10.dp))
                                    }
                                    Text(
                                        text = alb.name,
                                        style = UmbraTextStyles.displaySerif(30f),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = metaSpan,
                                        style = UmbraTextStyles.BodyM.copy(fontFeatureSettings = "tnum"),
                                        color = Color.White.copy(alpha = 0.82f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (albums.size > 1) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val dotCount = albums.size.coerceAtMost(5)
                        val activeDot = pagerState.currentPage.coerceIn(0, dotCount - 1)
                        repeat(dotCount) { idx ->
                            val selected = idx == activeDot
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 3.dp)
                                    .size(if (selected) 7.dp else 5.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) theme.textPrimary else theme.textTertiary)
                            )
                        }
                    }
                }
            }
        } else {
            item(key = "albums_grid") {
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    albums.chunked(2).forEach { rowAlbums ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowAlbums.forEach { alb ->
                                val albMedia = mediaByAlbum[alb.id].orEmpty()
                                val cover = alb.coverMediaId?.let { mediaById[it] } ?: albMedia.firstOrNull()
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(top = 12.dp)
                                ) {
                                    if (alb.itemCount > 1) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopCenter)
                                                .fillMaxWidth(0.84f)
                                                .aspectRatio(0.95f)
                                                .offset(y = (-12).dp)
                                                .clip(RoundedCornerShape(22.dp))
                                                .background(theme.surfaceRaised.copy(alpha = 0.45f))
                                                .border(1.dp, theme.hairline.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopCenter)
                                                .fillMaxWidth(0.92f)
                                                .aspectRatio(0.90f)
                                                .offset(y = (-6).dp)
                                                .clip(RoundedCornerShape(23.dp))
                                                .background(theme.surfaceRaised.copy(alpha = 0.72f))
                                                .border(1.dp, theme.hairline.copy(alpha = 0.75f), RoundedCornerShape(23.dp))
                                        )
                                    }
                                    AppSurface(
                                        shape = RoundedCornerShape(24.dp),
                                        tone = AppSurfaceTone.SURFACE,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(0.8f)
                                            .combinedClickable(
                                                onClick = { onOpenAlbum(alb.id) },
                                                onLongClick = { onTogglePinAlbum(alb) }
                                            )
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            if (cover != null) {
                                                Image(
                                                    painter = rememberAsyncImagePainter(
                                                        model = VaultThumbKey(item = cover, targetTierPx = 768, version = thumbVersion)
                                                    ),
                                                    contentDescription = alb.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(theme.surfaceRaised)
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                                                        )
                                                    )
                                            )
                                            GlassSurface(
                                                shape = CircleShape,
                                                overPhoto = true,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(10.dp)
                                            ) {
                                                Text(
                                                    text = "${alb.itemCount}",
                                                    style = UmbraTextStyles.NumeralsTabularM,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                )
                                            }
                                            Text(
                                                text = alb.name,
                                                style = UmbraTextStyles.AlbumCardSerif,
                                                color = Color.White,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (rowAlbums.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Smart Collections: 2-column grid of compact tiles with 28dp duotone icon inside 44dp circular tile
        item(key = "smart_collections") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
            ) {
                Spacer(modifier = Modifier.height(28.dp))
                SectionHeader(
                    title = "Smart collections",
                    leadingIconRes = UmbraIcons.Sparkle,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                smartCollections.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { smart ->
                            val count = if (smart == SmartAlbumType.TRASH) trashCount else smart.filterMedia(allMedia).size
                            AppSurface(
                                shape = RoundedCornerShape(24.dp),
                                tone = AppSurfaceTone.SURFACE,
                                onClick = { onOpenSmartAlbum(smart) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(64.dp)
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
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        PhIcon(
                                            resId = smart.iconRes,
                                            contentDescription = smart.title,
                                            tint = if (smart == SmartAlbumType.TRASH && count > 0) theme.destructive else theme.textPrimary,
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .size(24.dp)
                                        )
                                    }
                                    Text(
                                        text = smart.title,
                                        style = UmbraTextStyles.BodyM,
                                        fontWeight = FontWeight.Medium,
                                        color = theme.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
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
                }
            }
            }
        }
        }
    }

    if (showCreateDialog) {
        CreateAlbumDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, desc, colorTag ->
                showCreateDialog = false
                onCreateAlbum(name, desc, colorTag)
            }
        )
    }
}

@Composable
fun CreateAlbumDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, desc: String, colorTag: Int) -> Unit
) {
    val theme = LocalUmbraTheme.current
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    OverlayDialog(
        key = "create_album_dialog",
        onDismiss = onDismiss
    ) {
        Text(
            text = "New album",
            style = UmbraTextStyles.TitleM,
            color = theme.textPrimary
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Album name") },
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
            value = desc,
            onValueChange = { desc = it },
            label = { Text("Description (optional)") },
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
        Spacer(modifier = Modifier.height(4.dp))
        val canCreate = name.isNotBlank()
        AppSurface(
            shape = CircleShape,
            colorOverride = if (canCreate) theme.accent else theme.surfaceRaised,
            borderColorOverride = if (canCreate) theme.accent else theme.hairline,
            onClick = {
                if (canCreate) {
                    onCreate(
                        name.trim(),
                        desc.trim(),
                        theme.textPrimary.toArgb()
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Create album",
                style = UmbraTextStyles.BodyLSemiBold,
                color = if (canCreate) theme.onAccent else theme.textTertiary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(vertical = 14.dp)
            )
        }
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text("Cancel", color = theme.textSecondary)
        }
    }
}
