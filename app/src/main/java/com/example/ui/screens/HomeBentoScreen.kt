package com.example.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.R
import com.example.data.db.AlbumWithStats
import com.example.data.db.MediaItem
import com.example.data.prefs.VaultSettings
import com.example.data.vault.VaultThumbKey
import com.example.ui.components.AppCircleButton
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.FormatUtils
import com.example.ui.components.GlassCircleButton
import com.example.ui.components.PhIcon
import com.example.ui.components.SectionHeader
import com.example.ui.components.UmbraCrescentLogo
import com.example.ui.components.UmbraGridPeekHost
import com.example.ui.components.UmbraIcons
import com.example.ui.components.gridPeekGesture
import com.example.ui.components.rememberGridPeekState
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraTextStyles
import java.util.Calendar

@Composable
fun HomeBentoScreen(
    settings: VaultSettings,
    totalCount: Int,
    photoCount: Int,
    videoCount: Int,
    favoriteCount: Int,
    trashCount: Int,
    totalStorageBytes: Long,
    freeDeviceBytes: Long,
    albums: List<AlbumWithStats>,
    recentMedia: List<MediaItem>,
    allMediaMap: Map<Long, MediaItem>,
    thumbVersion: Int = 0,
    scrollToMediaId: Long? = null,
    scrollToNonce: Int = 0,
    scrollToTopNonce: Int = 0,
    onScrollDirectionChange: (Boolean) -> Unit,
    onOpenGallery: () -> Unit,
    onOpenAlbums: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenCleanup: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenStorage: () -> Unit,
    onImportClick: () -> Unit,
    onOpenMedia: (MediaItem) -> Unit
) {
    val theme = LocalUmbraTheme.current
    val listState = rememberLazyListState()
    val recentRowState = rememberLazyListState()
    val peekState = rememberGridPeekState()

    LaunchedEffect(scrollToNonce) {
        if (scrollToNonce <= 0 || scrollToMediaId == null) return@LaunchedEffect
        val idx = recentMedia.indexOfFirst { it.id == scrollToMediaId }
        if (idx >= 0) recentRowState.scrollToItem(idx)
    }

    LaunchedEffect(scrollToTopNonce) {
        if (scrollToTopNonce <= 0) return@LaunchedEffect
        if (theme.reduceMotion) {
            listState.scrollToItem(0)
        } else {
            if (listState.firstVisibleItemIndex > 12) listState.scrollToItem(8)
            listState.animateScrollToItem(0)
        }
    }

    var previousIndex by remember { mutableIntStateOf(0) }
    var previousOffset by remember { mutableIntStateOf(0) }
    val scrollDelta by remember {
        derivedStateOf {
            val idx = listState.firstVisibleItemIndex
            val off = listState.firstVisibleItemScrollOffset
            val down = if (idx != previousIndex) idx > previousIndex else off > previousOffset + 14
            val up = if (idx != previousIndex) idx < previousIndex else off < previousOffset - 14
            previousIndex = idx
            previousOffset = off
            when {
                idx == 0 && off < 40 -> true
                down -> false
                up -> true
                else -> null
            }
        }
    }
    LaunchedEffect(scrollDelta) {
        scrollDelta?.let(onScrollDirectionChange)
    }

    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = 64.dp + 12.dp + navBottomInset + 28.dp

    val cal = remember { Calendar.getInstance() }
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val partOfDay = when {
        hour < 12 -> "morning"
        hour < 18 -> "afternoon"
        else -> "evening"
    }
    val weekday = remember { FormatUtils.formatWeekday() }
    val latestPhoto = recentMedia.firstOrNull()

    val albumsHeroCover = remember(albums, allMediaMap) {
        albums.firstNotNullOfOrNull { alb -> alb.coverMediaId?.let { allMediaMap[it] } }
    }
    val favoriteCover = remember(allMediaMap) {
        allMediaMap.values
            .asSequence()
            .filter { it.isFavorite && !it.isTrashed }
            .maxByOrNull { it.dateTaken }
    }

    LazyColumn(
        state = listState,
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomClearance),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .displayCutoutPadding()
    ) {
        // 1. Top Bar: 36dp logo + status chip on the left, circular 44dp Search button on the right (§8)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .height(56.dp)
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UmbraCrescentLogo(size = 36.dp)
                    AppSurface(
                        shape = CircleShape,
                        tone = AppSurfaceTone.SURFACE,
                        onClick = onOpenSecurity,
                        modifier = Modifier.testTag("home_status_pill")
                    ) {
                        val shieldIconRes = if (settings.encryptFilesAtRest) {
                            UmbraIcons.ShieldCheck
                        } else {
                            UmbraIcons.Shield
                        }
                        val shieldTint = when {
                            settings.encryptFilesAtRest -> theme.success
                            settings.shieldStorageEnabled -> theme.textPrimary
                            else -> theme.textTertiary
                        }
                        val shieldLabel = when {
                            settings.encryptFilesAtRest -> "AES"
                            settings.shieldStorageEnabled -> "Shield"
                            else -> "Standard"
                        }
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (settings.pinEnabled) theme.success else theme.textTertiary)
                            )
                            Text(
                                text = "$shieldLabel · ${if (settings.pinEnabled) "Unlocked" else "No PIN"}",
                                style = UmbraTextStyles.Caption,
                                color = theme.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            PhIcon(
                                resId = shieldIconRes,
                                contentDescription = shieldLabel,
                                tint = shieldTint,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                AppCircleButton(
                    iconRes = UmbraIcons.MagnifyingGlass,
                    contentDescription = "Search vault",
                    onClick = onOpenSearch,
                    size = 44.dp,
                    modifier = Modifier.testTag("home_search_btn")
                )
            }
        }

        // 2. Greeting Block: Caption weekday + Instrument Serif 44sp "Your vault."
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "$weekday $partOfDay",
                    style = UmbraTextStyles.Caption,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = UmbraTextStyles.serifWithItalic("Your ", "vault."),
                    style = UmbraTextStyles.displaySerif(44f),
                    color = theme.textPrimary
                )
            }
        }

        // 3. Library Hero Card (200dp tall, radius 28dp): crisp latest photo or calm two-tone illustration
        item {
            AppSurface(
                shape = RoundedCornerShape(28.dp),
                tone = AppSurfaceTone.SURFACE,
                onClick = onOpenGallery,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 20.dp)
                    .height(200.dp)
                    .testTag("bento_library_tile")
            ) {
                if (latestPhoto != null) {
                    Image(
                        painter = rememberAsyncImagePainter(
                            model = VaultThumbKey(
                                item = latestPhoto,
                                targetTierPx = 1536,
                                version = thumbVersion,
                                forceFullTier = true
                            ),
                            filterQuality = FilterQuality.High
                        ),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.08f),
                                        Color.Black.copy(alpha = 0.70f)
                                    )
                                )
                            )
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.ill_empty_media),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(theme.textTertiary.copy(alpha = 0.35f)),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 24.dp)
                            .size(120.dp)
                    )
                }

                val hasCover = latestPhoto != null
                val primaryOnTile = if (hasCover) Color(0xFFF5F5F7) else theme.textPrimary
                val secondaryOnTile = if (hasCover) Color(0xFFF5F5F7).copy(alpha = 0.80f) else theme.textSecondary

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp)
                ) {
                    if (hasCover) {
                        GlassCircleButton(
                            iconRes = UmbraIcons.ArrowUpRight,
                            contentDescription = "Open gallery",
                            onClick = onOpenGallery,
                            size = 44.dp,
                            overPhoto = true,
                            modifier = Modifier.align(Alignment.TopEnd)
                        )
                    } else {
                        AppCircleButton(
                            iconRes = UmbraIcons.ArrowUpRight,
                            contentDescription = "Open gallery",
                            onClick = onOpenGallery,
                            size = 44.dp,
                            modifier = Modifier.align(Alignment.TopEnd)
                        )
                    }

                    Column(modifier = Modifier.align(Alignment.BottomStart)) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = FormatUtils.formatCount(totalCount),
                                style = UmbraTextStyles.NumeralsLarge,
                                color = primaryOnTile
                            )
                            Text(
                                text = if (totalCount == 1) "item" else "items",
                                style = UmbraTextStyles.Caption,
                                color = secondaryOnTile,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                        }
                        Text(
                            text = "${FormatUtils.formatCount(photoCount)} photos · ${FormatUtils.formatCount(videoCount)} videos",
                            style = UmbraTextStyles.BodyM,
                            color = secondaryOnTile,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 4. Albums & Favorites tiles (168dp tall, 12dp gap; real cover image w/ gradient when available)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppSurface(
                    shape = RoundedCornerShape(24.dp),
                    tone = AppSurfaceTone.SURFACE,
                    onClick = onOpenAlbums,
                    modifier = Modifier
                        .weight(1f)
                        .height(168.dp)
                        .testTag("bento_albums_tile")
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (albumsHeroCover != null) {
                            Image(
                                painter = rememberAsyncImagePainter(
                                    model = VaultThumbKey(item = albumsHeroCover, targetTierPx = 768, version = thumbVersion)
                                ),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Black.copy(alpha = 0.12f),
                                                Color.Black.copy(alpha = 0.72f)
                                            )
                                        )
                                    )
                            )
                        }

                        val hasAlbCover = albumsHeroCover != null
                        val titleColor = if (hasAlbCover) Color(0xFFF5F5F7) else theme.textPrimary
                        val subColor = if (hasAlbCover) Color(0xFFF5F5F7).copy(alpha = 0.78f) else theme.textSecondary

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                        ) {
                            if (!hasAlbCover) {
                                AppSurface(
                                    shape = CircleShape,
                                    tone = AppSurfaceTone.RAISED,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .align(Alignment.TopStart)
                                ) {
                                    PhIcon(
                                        resId = UmbraIcons.StackDuotone,
                                        contentDescription = "Albums",
                                        tint = theme.textPrimary,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(24.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = "Albums",
                                    style = UmbraTextStyles.Caption,
                                    color = subColor,
                                    modifier = Modifier.align(Alignment.TopStart)
                                )
                            }

                            if (hasAlbCover) {
                                GlassCircleButton(
                                    iconRes = UmbraIcons.ArrowUpRight,
                                    contentDescription = "Open albums",
                                    onClick = onOpenAlbums,
                                    size = 44.dp,
                                    overPhoto = true,
                                    modifier = Modifier.align(Alignment.TopEnd)
                                )
                            } else {
                                AppCircleButton(
                                    iconRes = UmbraIcons.ArrowUpRight,
                                    contentDescription = "Open albums",
                                    onClick = onOpenAlbums,
                                    size = 44.dp,
                                    modifier = Modifier.align(Alignment.TopEnd)
                                )
                            }

                            Column(modifier = Modifier.align(Alignment.BottomStart)) {
                                if (!hasAlbCover) {
                                    val coverItems = albums.mapNotNull { alb ->
                                        alb.coverMediaId?.let { allMediaMap[it] }
                                    }.take(3)
                                    if (coverItems.isNotEmpty()) {
                                        Row(modifier = Modifier.padding(bottom = 6.dp)) {
                                            coverItems.forEachIndexed { idx, media ->
                                                Image(
                                                    painter = rememberAsyncImagePainter(
                                                        model = VaultThumbKey(item = media, targetTierPx = 160, version = thumbVersion)
                                                    ),
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .offset(x = (idx * -8).dp)
                                                        .size(28.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .border(1.dp, theme.surface, RoundedCornerShape(10.dp))
                                                )
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = FormatUtils.formatCount(albums.size),
                                    style = UmbraTextStyles.NumeralsLarge,
                                    color = titleColor
                                )
                                Text(
                                    text = if (albums.size == 1) "Album" else "Albums",
                                    style = UmbraTextStyles.BodyM,
                                    color = subColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Favorites tile (168dp tall, real cover if available, otherwise 44dp icon tile)
                AppSurface(
                    shape = RoundedCornerShape(24.dp),
                    tone = AppSurfaceTone.SURFACE,
                    onClick = onOpenFavorites,
                    modifier = Modifier
                        .weight(1f)
                        .height(168.dp)
                        .testTag("bento_favorites_tile")
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (favoriteCover != null) {
                            Image(
                                painter = rememberAsyncImagePainter(
                                    model = VaultThumbKey(item = favoriteCover, targetTierPx = 768, version = thumbVersion)
                                ),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Black.copy(alpha = 0.12f),
                                                Color.Black.copy(alpha = 0.72f)
                                            )
                                        )
                                    )
                            )
                        }

                        val hasFavCover = favoriteCover != null
                        val titleColor = if (hasFavCover) Color(0xFFF5F5F7) else theme.textPrimary
                        val subColor = if (hasFavCover) Color(0xFFF5F5F7).copy(alpha = 0.78f) else theme.textSecondary

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                        ) {
                            if (!hasFavCover) {
                                AppSurface(
                                    shape = CircleShape,
                                    tone = AppSurfaceTone.RAISED,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .align(Alignment.TopStart)
                                ) {
                                    PhIcon(
                                        resId = UmbraIcons.HeartDuotone,
                                        contentDescription = "Favorites",
                                        tint = theme.textPrimary,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(24.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = "Favorites",
                                    style = UmbraTextStyles.Caption,
                                    color = subColor,
                                    modifier = Modifier.align(Alignment.TopStart)
                                )
                            }

                            if (hasFavCover) {
                                GlassCircleButton(
                                    iconRes = UmbraIcons.ArrowUpRight,
                                    contentDescription = "Open favorites",
                                    onClick = onOpenFavorites,
                                    size = 44.dp,
                                    overPhoto = true,
                                    modifier = Modifier.align(Alignment.TopEnd)
                                )
                            } else {
                                AppCircleButton(
                                    iconRes = UmbraIcons.ArrowUpRight,
                                    contentDescription = "Open favorites",
                                    onClick = onOpenFavorites,
                                    size = 44.dp,
                                    modifier = Modifier.align(Alignment.TopEnd)
                                )
                            }

                            Column(modifier = Modifier.align(Alignment.BottomStart)) {
                                Text(
                                    text = FormatUtils.formatCount(favoriteCount),
                                    style = UmbraTextStyles.NumeralsLarge,
                                    color = titleColor
                                )
                                Text(
                                    text = "Favorites",
                                    style = UmbraTextStyles.BodyM,
                                    color = subColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Recently imported (28dp section gap above): clock header + "See all" + 72dp circular thumbnails
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(top = 16.dp)
            ) {
                SectionHeader(
                    title = "Recently imported",
                    actionText = if (recentMedia.isNotEmpty()) "See all" else null,
                    onAction = if (recentMedia.isNotEmpty()) onOpenGallery else null,
                    leadingIconRes = UmbraIcons.Clock,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (recentMedia.isEmpty()) {
                    AppSurface(
                        shape = RoundedCornerShape(24.dp),
                        tone = AppSurfaceTone.SURFACE,
                        onClick = onImportClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        Text(
                            text = "Nothing imported yet.",
                            style = UmbraTextStyles.BodyM,
                            color = theme.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        )
                    }
                } else {
                    LazyRow(
                        state = recentRowState,
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(recentMedia, key = { it.id }) { media ->
                            Image(
                                painter = rememberAsyncImagePainter(
                                    model = VaultThumbKey(item = media, targetTierPx = 384, version = thumbVersion)
                                ),
                                contentDescription = media.originalName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(theme.surfaceRaised)
                                    .border(1.dp, theme.hairline, CircleShape)
                                    .gridPeekGesture(
                                        item = media,
                                        selectionMode = false,
                                        peekState = peekState,
                                        onTap = { onOpenMedia(media) }
                                    )
                            )
                        }
                    }
                }
            }
        }

        // 6. Protection + Storage row (120dp tall, 12dp gap) (§8)
        item {
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Protection tile: shield icon, level name, 3-segment meter
                val segmentsFilled = when {
                    settings.encryptFilesAtRest && settings.pinEnabled -> 3
                    settings.shieldStorageEnabled && settings.pinEnabled -> 2
                    settings.shieldStorageEnabled || settings.pinEnabled -> 1
                    else -> 0
                }
                val levelTitle = when {
                    settings.encryptFilesAtRest -> "AES Shield"
                    settings.shieldStorageEnabled -> "Shield Vault"
                    settings.pinEnabled -> "PIN Guard"
                    else -> "Unsealed"
                }
                val meterColor = when (segmentsFilled) {
                    3 -> theme.success
                    2 -> theme.accent
                    1 -> UmbraColors.AmbientBlue
                    else -> theme.textTertiary
                }
                AppSurface(
                    shape = RoundedCornerShape(24.dp),
                    tone = AppSurfaceTone.SURFACE,
                    onClick = onOpenSecurity,
                    modifier = Modifier
                        .weight(1f)
                        .height(120.dp)
                        .testTag("bento_protection_tile")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Protection",
                                style = UmbraTextStyles.Caption,
                                color = theme.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            PhIcon(
                                resId = if (segmentsFilled >= 2) UmbraIcons.ShieldCheck else UmbraIcons.Shield,
                                contentDescription = levelTitle,
                                tint = meterColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = levelTitle,
                                style = UmbraTextStyles.BodyLSemiBold,
                                color = theme.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                repeat(3) { seg ->
                                    val filled = seg < segmentsFilled
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(6.dp)
                                            .clip(CircleShape)
                                            .background(if (filled) meterColor else theme.surfaceRaised)
                                    )
                                }
                            }
                        }
                    }
                }

                // Storage tile: segmented bar showing vault size vs free space in Sora
                AppSurface(
                    shape = RoundedCornerShape(24.dp),
                    tone = AppSurfaceTone.SURFACE,
                    onClick = onOpenStorage,
                    modifier = Modifier
                        .weight(1.15f)
                        .height(120.dp)
                        .testTag("bento_storage_tile")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Storage",
                                style = UmbraTextStyles.Caption,
                                color = theme.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            PhIcon(
                                resId = UmbraIcons.HardDrives,
                                contentDescription = null,
                                tint = theme.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "${FormatUtils.formatBytes(totalStorageBytes)} in vault",
                                style = UmbraTextStyles.NumeralsBodyM,
                                color = theme.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            val totalPool = (totalStorageBytes + freeDeviceBytes).coerceAtLeast(1L)
                            val vaultFraction = (totalStorageBytes.toFloat() / totalPool.toFloat()).coerceIn(0.06f, 0.94f)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(vaultFraction)
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(theme.accent)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight((1f - vaultFraction).coerceAtLeast(0.06f))
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(theme.surfaceRaised)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${FormatUtils.formatBytes(freeDeviceBytes)} free",
                                style = UmbraTextStyles.NumeralsTabularM,
                                color = theme.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 7. Quick actions: 3 equal tiles (84dp tall): Search, Clean up, Trash
        item {
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickActionTile(
                    iconRes = UmbraIcons.MagnifyingGlass,
                    label = "Search",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bento_quick_search"),
                    onClick = onOpenSearch
                )
                QuickActionTile(
                    iconRes = UmbraIcons.SparkleDuotone,
                    label = "Clean up",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bento_quick_cleanup"),
                    onClick = onOpenCleanup
                )
                QuickActionTile(
                    iconRes = UmbraIcons.TrashDuotone,
                    label = if (trashCount > 0) "Trash (${FormatUtils.formatCount(trashCount)})" else "Trash",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bento_quick_trash"),
                    onClick = onOpenTrash
                )
            }
        }

        // 8. Primary CTA: full-width 56dp pill with pastel gradient
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 20.dp)
                    .height(56.dp)
                    .clip(CircleShape)
                    .background(UmbraColors.CtaPastelGradient)
                    .clickable(onClick = onImportClick)
                    .testTag("bento_import_cta"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Import media",
                        style = UmbraTextStyles.BodyLSemiBold,
                        color = Color(0xFF0A0A0C),
                        maxLines = 1
                    )
                    PhIcon(
                        resId = UmbraIcons.Plus,
                        contentDescription = null,
                        tint = Color(0xFF0A0A0C),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    UmbraGridPeekHost(state = peekState, thumbVersion = thumbVersion)
}

@Composable
private fun QuickActionTile(
    @DrawableRes iconRes: Int,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    AppSurface(
        shape = RoundedCornerShape(24.dp),
        tone = AppSurfaceTone.SURFACE,
        onClick = onClick,
        modifier = modifier.height(84.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            PhIcon(
                resId = iconRes,
                contentDescription = label,
                tint = theme.textPrimary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = UmbraTextStyles.Caption,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
