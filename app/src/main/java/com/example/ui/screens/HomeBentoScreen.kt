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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.data.db.AlbumWithStats
import com.example.data.db.MediaItem
import com.example.data.prefs.VaultSettings
import com.example.data.vault.VaultThumbKey
import com.example.ui.components.AppCircleButton
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.FormatUtils
import com.example.ui.components.GlassCircleButton
import com.example.ui.components.GridPeekState
import com.example.ui.components.PhIcon
import com.example.ui.components.SectionHeader
import com.example.ui.components.UmbraCrescentLogo
import com.example.ui.components.UmbraGridPeekHost
import com.example.ui.components.UmbraIcons
import com.example.ui.components.UmbraSwitch
import com.example.ui.components.gridPeekGesture
import com.example.ui.components.rememberGridPeekState
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraTextStyles
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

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
    onScrollDirectionChange: (Boolean) -> Unit,
    onOpenGallery: () -> Unit,
    onOpenAlbums: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenCleanup: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenStorage: () -> Unit,
    onToggleTheme: () -> Unit,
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
    val weekday = remember { SimpleDateFormat("EEEE", Locale.getDefault()).format(Date()) }
    val latestPhoto = recentMedia.firstOrNull()

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomClearance),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // 1. Top Bar (56dp): left 36dp logo + PIN/Lock status pill; right 44dp Search button
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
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
                                text = if (settings.pinEnabled) "Unlocked" else "No PIN",
                                style = UmbraTextStyles.Caption,
                                color = theme.textPrimary
                            )
                        }
                    }
                }

                AppCircleButton(
                    iconRes = UmbraIcons.MagnifyingGlass,
                    contentDescription = "Search vault",
                    onClick = onOpenSearch,
                    modifier = Modifier.testTag("home_search_btn")
                )
            }
        }

        // 2. Greeting Block: Caption weekday + Instrument Serif "Your vault."
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "$weekday $partOfDay",
                    style = UmbraTextStyles.Caption,
                    color = theme.textSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = UmbraTextStyles.serifWithItalic("Your ", "vault."),
                    style = UmbraTextStyles.DisplaySerif,
                    color = theme.textPrimary
                )
            }
        }

        // 3. Library Hero Tile (full width, 168dp tall, static crisp cover)
        item {
            AppSurface(
                shape = RoundedCornerShape(24.dp),
                tone = AppSurfaceTone.SURFACE,
                onClick = onOpenGallery,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(168.dp)
                    .testTag("bento_library_tile")
            ) {
                if (latestPhoto != null) {
                    Image(
                        painter = rememberAsyncImagePainter(
                            model = VaultThumbKey(item = latestPhoto, targetTierPx = 768, version = thumbVersion)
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
                                        Color.Black.copy(alpha = 0.65f)
                                    )
                                )
                            )
                    )
                }

                val hasCover = latestPhoto != null
                val primaryOnTile = if (hasCover) Color(0xFFF5F5F7) else theme.textPrimary
                val secondaryOnTile = if (hasCover) Color(0xFFF5F5F7).copy(alpha = 0.78f) else theme.textSecondary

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
                            size = 36.dp,
                            overPhoto = true,
                            modifier = Modifier.align(Alignment.TopEnd)
                        )
                    } else {
                        AppCircleButton(
                            iconRes = UmbraIcons.ArrowUpRight,
                            contentDescription = "Open gallery",
                            onClick = onOpenGallery,
                            size = 36.dp,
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

        // 4. Two Tiles in a row (168dp tall, 12dp gap): Albums & Favorites
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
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
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp)
                    ) {
                        Text(
                            text = "Albums",
                            style = UmbraTextStyles.Caption,
                            color = theme.textSecondary,
                            modifier = Modifier.align(Alignment.TopStart)
                        )
                        AppCircleButton(
                            iconRes = UmbraIcons.ArrowUpRight,
                            contentDescription = "Open albums",
                            onClick = onOpenAlbums,
                            size = 36.dp,
                            modifier = Modifier.align(Alignment.TopEnd)
                        )

                        val coverItems = albums.mapNotNull { alb ->
                            alb.coverMediaId?.let { allMediaMap[it] }
                        }.take(3)
                        Row(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(top = 6.dp)
                        ) {
                            if (coverItems.isEmpty()) {
                                repeat(3) { idx ->
                                    Box(
                                        modifier = Modifier
                                            .offset(x = (idx * -10).dp)
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(theme.surfaceRaised)
                                            .border(1.dp, theme.hairline, RoundedCornerShape(14.dp))
                                    ) {
                                        if (idx == 0) {
                                            PhIcon(
                                                resId = UmbraIcons.StackDuotone,
                                                contentDescription = null,
                                                tint = theme.textSecondary,
                                                modifier = Modifier
                                                    .align(Alignment.Center)
                                                    .size(22.dp)
                                            )
                                        }
                                    }
                                }
                            } else {
                                coverItems.forEachIndexed { idx, media ->
                                    Image(
                                        painter = rememberAsyncImagePainter(
                                            model = VaultThumbKey(item = media, targetTierPx = 160, version = thumbVersion)
                                        ),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .offset(x = (idx * -10).dp)
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .border(1.5.dp, theme.surface, RoundedCornerShape(14.dp))
                                    )
                                }
                            }
                        }

                        Text(
                            text = "${albums.size} ${if (albums.size == 1) "album" else "albums"}",
                            style = UmbraTextStyles.BodyLSemiBold,
                            color = theme.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.BottomStart)
                        )
                    }
                }

                // Favorites tile (28dp duotone icon in 44dp circular tile)
                AppSurface(
                    shape = RoundedCornerShape(24.dp),
                    tone = AppSurfaceTone.SURFACE,
                    onClick = onOpenFavorites,
                    modifier = Modifier
                        .weight(1f)
                        .height(168.dp)
                        .testTag("bento_favorites_tile")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp)
                    ) {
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
                                    .size(28.dp)
                            )
                        }

                        AppCircleButton(
                            iconRes = UmbraIcons.ArrowUpRight,
                            contentDescription = "Open favorites",
                            onClick = onOpenFavorites,
                            size = 36.dp,
                            modifier = Modifier.align(Alignment.TopEnd)
                        )

                        Column(modifier = Modifier.align(Alignment.BottomStart)) {
                            Text(
                                text = FormatUtils.formatCount(favoriteCount),
                                style = UmbraTextStyles.NumeralsLarge,
                                color = theme.textPrimary
                            )
                            Text(
                                text = "Favorites",
                                style = UmbraTextStyles.BodyM,
                                color = theme.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 5. Recently imported: header + horizontal 72dp circular thumbnails or "Nothing imported yet."
        item {
            Column {
                Spacer(modifier = Modifier.height(8.dp))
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
                        shape = RoundedCornerShape(20.dp),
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
                                        peekEnabled = settings.previewOnLongPress,
                                        selectionMode = false,
                                        peekState = peekState,
                                        onTap = { onOpenMedia(media) },
                                        onOpenViewer = { onOpenMedia(media) }
                                    )
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
        }

        // 6. Storage & Appearance row (120dp tall)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                        Text(
                            text = "Storage",
                            style = UmbraTextStyles.Caption,
                            color = theme.textSecondary
                        )
                        Column {
                            Text(
                                text = "${FormatUtils.formatBytes(totalStorageBytes)} in vault",
                                style = UmbraTextStyles.NumeralsBodyM,
                                color = theme.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            val totalPool = (totalStorageBytes + freeDeviceBytes).coerceAtLeast(1L)
                            val ratio = (totalStorageBytes.toFloat() / totalPool.toFloat()).coerceIn(0.05f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(theme.surfaceRaised)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(ratio)
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(theme.accent)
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

                AppSurface(
                    shape = RoundedCornerShape(24.dp),
                    tone = AppSurfaceTone.SURFACE,
                    onClick = onToggleTheme,
                    modifier = Modifier
                        .weight(0.85f)
                        .height(120.dp)
                        .testTag("bento_theme_tile")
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
                            PhIcon(
                                resId = if (theme.isDark) UmbraIcons.Moon else UmbraIcons.Sun,
                                contentDescription = "Theme",
                                tint = theme.textPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                            UmbraSwitch(
                                checked = theme.isDark,
                                onCheckedChange = { onToggleTheme() }
                            )
                        }
                        Text(
                            text = if (theme.isDark) "Dark" else "Light",
                            style = UmbraTextStyles.BodyLSemiBold,
                            color = theme.textPrimary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // 7. Quick actions: 3 equal tiles (84dp tall): Search, Clean up, Trash
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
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
                    label = if (trashCount > 0) "Trash ($trashCount)" else "Trash",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bento_quick_trash"),
                    onClick = onOpenTrash
                )
            }
        }

        // 8. Primary CTA: full-width 56dp pill with pastel gradient
        item {
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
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
                        color = Color(0xFF0A0A0C)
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
