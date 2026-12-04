package com.example.ui.screens

import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.data.db.AlbumWithStats
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.prefs.VaultSettings
import com.example.data.vault.EditFilter
import com.example.data.vault.FilenameValidator
import com.example.data.vault.MediaDetailedMetadata
import com.example.data.vault.VaultMediaKey
import com.example.data.vault.VaultStorageManager
import com.example.ui.components.AppCheckboxRow
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.FormatUtils
import com.example.ui.components.GlassCircleButton
import com.example.ui.components.GlassSurface
import com.example.ui.components.LocalOverlayController
import com.example.ui.components.OverlayBottomSheet
import com.example.ui.components.OverlayDialog
import com.example.ui.components.PhIcon
import com.example.ui.components.UmbraIcons
import com.example.ui.components.UmbraMenuItem
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun MediaViewerScreen(
    items: List<MediaItem>,
    initialMediaId: Long,
    albums: List<AlbumWithStats>,
    allExistingTags: List<String>,
    topTagNames: List<String>,
    settings: VaultSettings,
    storage: VaultStorageManager,
    thumbVersion: Int = 0,
    readOnlyTrashMode: Boolean = false,
    onActiveItemChanged: (MediaItem?) -> Unit,
    onBack: () -> Unit,
    onToggleFavorite: (MediaItem) -> Unit,
    onDeleteItem: (MediaItem) -> Unit,
    onRestoreTrashItem: (MediaItem) -> Unit = {},
    onDeleteForeverItem: (MediaItem) -> Unit = {},
    onShareItem: (MediaItem) -> Unit,
    onExportItem: (item: MediaItem, removeAfterExport: Boolean, onDone: (Int, String?) -> Unit) -> Unit,
    onRenameItemValidated: (item: MediaItem, newBaseName: String, onDone: (String?) -> Unit) -> Unit,
    onUpdateTags: (Long, List<String>) -> Unit,
    onInspectDetails: (MediaItem, String, (MediaDetailedMetadata) -> Unit) -> Unit,
    onRemoveLocationData: (MediaItem, (MediaItem?) -> Unit) -> Unit,
    onSetAsBackground: (MediaItem) -> Unit,
    onSetAsAlbumCover: (Long, Long) -> Unit,
    onUpdatePlaybackPos: (Long, Long) -> Unit,
    onSaveEdit: (
        item: MediaItem,
        rotation: Float,
        flipH: Boolean,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        filter: EditFilter,
        cropNormalized: RectF?,
        overwrite: Boolean,
        onDone: (MediaItem?) -> Unit
    ) -> Unit,
    onEnterPip: () -> Unit,
    onToggleAllowScreenshots: () -> Unit
) {
    BackHandler { onBack() }

    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val startIndex = remember(initialMediaId) {
        items.indexOfFirst { it.id == initialMediaId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = startIndex.coerceIn(0, items.lastIndex), pageCount = { items.size })
    val theme = LocalUmbraTheme.current
    val overlay = LocalOverlayController.current
    val haptic = LocalHapticFeedback.current

    val currentItem = items.getOrNull(pagerState.currentPage) ?: items.first()
    LaunchedEffect(currentItem.id) {
        onActiveItemChanged(currentItem)
    }

    // Optimistic favorite override + 150ms pop scale per item
    var optimisticFavOverrides by remember { mutableStateOf<Map<Long, Boolean>>(emptyMap()) }
    LaunchedEffect(currentItem.id, currentItem.isFavorite) {
        if (optimisticFavOverrides[currentItem.id] == currentItem.isFavorite) {
            optimisticFavOverrides = optimisticFavOverrides - currentItem.id
        }
    }
    val isCurrentFav = optimisticFavOverrides[currentItem.id] ?: currentItem.isFavorite
    val heartScale = remember(currentItem.id) { Animatable(1f) }
    LaunchedEffect(isCurrentFav) {
        if (isCurrentFav && !theme.reduceMotion) {
            heartScale.snapTo(0.82f)
            heartScale.animateTo(1.22f, tween(75, easing = FastOutSlowInEasing))
            heartScale.animateTo(1f, tween(75, easing = FastOutSlowInEasing))
        } else {
            heartScale.snapTo(1f)
        }
    }

    var chromeVisible by remember { mutableStateOf(true) }
    var showDetailsSheet by remember { mutableStateOf(false) }
    var showTagsSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showDeleteForeverConfirm by remember { mutableStateOf(false) }
    var showCoverAlbumPicker by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    var slideshowActive by remember { mutableStateOf(false) }
    var dragDismissY by remember { mutableFloatStateOf(0f) }
    var moreButtonBounds by remember { mutableStateOf(Rect.Zero) }
    var tooltipLabel by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(tooltipLabel) {
        if (tooltipLabel != null) {
            delay(1500L)
            tooltipLabel = null
        }
    }

    val bgAlpha = (1f - (dragDismissY / 600f).coerceIn(0f, 0.7f))

    // Opaque black full-screen background (nothing below bleeds through except during drag dismiss)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = bgAlpha))
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, dragDismissY.roundToInt()) }
                .graphicsLayer {
                    val s = (1f - (dragDismissY / 1500f).coerceIn(0f, 0.25f))
                    scaleX = s
                    scaleY = s
                }
        ) { page ->
            val item = items[page]
            if (item.type == MediaType.VIDEO) {
                VaultVideoPlayerPage(
                    item = item,
                    storage = storage,
                    settings = settings,
                    isActivePage = page == pagerState.currentPage,
                    chromeVisible = chromeVisible && !showEditor && !slideshowActive,
                    onTapToggleChrome = { chromeVisible = !chromeVisible },
                    onSavePosition = { pos -> onUpdatePlaybackPos(item.id, pos) },
                    onEnterPip = onEnterPip
                )
            } else {
                ZoomablePhotoPage(
                    item = item,
                    thumbVersion = thumbVersion,
                    onTap = { chromeVisible = !chromeVisible },
                    onSwipeDown = { dy ->
                        dragDismissY = (dragDismissY + dy).coerceAtLeast(0f)
                        if (dragDismissY > 240f) onBack()
                    },
                    onSwipeDownRelease = { dragDismissY = 0f },
                    onSwipeUpDetails = { showDetailsSheet = true }
                )
            }
        }

        // Top soft gradient scrim + Top Bar (kept identical in layout per Section 2.1)
        AnimatedVisibility(
            visible = chromeVisible && !showEditor && !slideshowActive,
            enter = fadeIn(tween(if (theme.reduceMotion) 0 else 120)),
            exit = fadeOut(tween(if (theme.reduceMotion) 0 else 120)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassCircleButton(
                        iconRes = UmbraIcons.CaretLeft,
                        contentDescription = "Back",
                        tint = Color.White,
                        overPhoto = true,
                        onClick = onBack
                    )

                    GlassSurface(
                        shape = CircleShape,
                        overPhoto = true,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(horizontal = 10.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = currentItem.originalName,
                                style = UmbraTextStyles.BodyM,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 170.dp)
                            )
                            Text(
                                text = FormatUtils.formatFullDate(currentItem.dateTaken),
                                style = UmbraTextStyles.Caption,
                                color = Color.White.copy(alpha = 0.7f),
                                maxLines = 1
                            )
                        }
                    }

                    if (!readOnlyTrashMode) {
                        GlassCircleButton(
                            iconRes = UmbraIcons.DotsThree,
                            contentDescription = "More options",
                            tint = Color.White,
                            overPhoto = true,
                            modifier = Modifier.onGloballyPositioned { moreButtonBounds = it.boundsInRoot() },
                            onClick = {
                                val menuItems = buildList {
                                    add(
                                        UmbraMenuItem(
                                            id = "slideshow",
                                            label = "Start slideshow",
                                            iconRes = UmbraIcons.PlayCircleDuotone,
                                            onClick = { slideshowActive = true }
                                        )
                                    )
                                    if (currentItem.type == MediaType.IMAGE) {
                                        add(
                                            UmbraMenuItem(
                                                id = "edit",
                                                label = "Edit photo",
                                                iconRes = UmbraIcons.PencilSimple,
                                                onClick = { showEditor = true }
                                            )
                                        )
                                    }
                                    add(
                                        UmbraMenuItem(
                                            id = "set_bg",
                                            label = "Set as app background",
                                            iconRes = UmbraIcons.ImageDuotone,
                                            dividerBefore = true,
                                            onClick = {
                                                if (currentItem.type == MediaType.IMAGE) {
                                                    onSetAsBackground(currentItem)
                                                } else {
                                                    overlay.showSnackbar("Only images can be used as an app background")
                                                }
                                            }
                                        )
                                    )
                                    add(
                                        UmbraMenuItem(
                                            id = "set_cover",
                                            label = "Set as album cover",
                                            iconRes = UmbraIcons.FolderStar,
                                            onClick = {
                                                val albId = currentItem.albumId
                                                if (albId != null) {
                                                    onSetAsAlbumCover(albId, currentItem.id)
                                                    overlay.showSnackbar("Cover updated")
                                                } else {
                                                    showCoverAlbumPicker = true
                                                }
                                            }
                                        )
                                    )
                                    add(
                                        UmbraMenuItem(
                                            id = "rename",
                                            label = "Rename",
                                            iconRes = UmbraIcons.TextAa,
                                            dividerBefore = true,
                                            onClick = { showRenameDialog = true }
                                        )
                                    )
                                    add(
                                        UmbraMenuItem(
                                            id = "export",
                                            label = "Export to phone gallery",
                                            iconRes = UmbraIcons.Export,
                                            onClick = { showExportDialog = true }
                                        )
                                    )
                                    add(
                                        UmbraMenuItem(
                                            id = "screenshots",
                                            label = if (settings.flagSecure) "Allow in-app screenshots" else "Block in-app screenshots",
                                            iconRes = UmbraIcons.Shield,
                                            dividerBefore = true,
                                            onClick = onToggleAllowScreenshots
                                        )
                                    )
                                }
                                overlay.showPopupMenu(
                                    key = "viewer_more_${currentItem.id}",
                                    anchorBounds = moreButtonBounds,
                                    items = menuItems,
                                    onDismiss = {}
                                )
                            }
                        )
                    } else {
                        Spacer(modifier = Modifier.size(44.dp))
                    }
                }
            }
        }

        // Bottom Controls (Section 2.2: 64dp squircle action dock + separate 64x64dp red Delete squircle)
        AnimatedVisibility(
            visible = chromeVisible && !showEditor && !slideshowActive,
            enter = fadeIn(tween(if (theme.reduceMotion) 0 else 120)),
            exit = fadeOut(tween(if (theme.reduceMotion) 0 else 120)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 12.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tooltipLabel?.let { tip ->
                    AppSurface(
                        shape = CircleShape,
                        tone = AppSurfaceTone.OPAQUE_SHEET
                    ) {
                        Text(
                            text = tip,
                            style = UmbraTextStyles.Caption,
                            fontWeight = FontWeight.Medium,
                            color = theme.textPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                val dockShape = RoundedCornerShape(24.dp)
                val dockBorderBrush = remember(theme.isDark) {
                    val base = if (theme.isDark) Color.White else Color.Black
                    Brush.linearGradient(listOf(base.copy(alpha = 0.14f), base.copy(alpha = 0.04f)))
                }
                val dockFill = theme.surface.copy(alpha = 0.92f)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (readOnlyTrashMode) {
                        // Read-only Trash dock: Restore action on left, separate Delete forever red squircle on right
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                                .clip(dockShape)
                                .background(dockFill, dockShape)
                                .border(BorderStroke(1.dp, dockBorderBrush), dockShape)
                                .clickable { onRestoreTrashItem(currentItem) },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PhIcon(
                                    resId = UmbraIcons.ArrowCounterClockwise,
                                    contentDescription = "Restore",
                                    tint = theme.textPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "Restore",
                                    style = UmbraTextStyles.BodyLSemiBold,
                                    color = theme.textPrimary
                                )
                            }
                        }

                        ViewerSeparateSquircleButton(
                            iconRes = UmbraIcons.Trash,
                            contentDescription = "Delete forever",
                            tint = UmbraColors.Destructive,
                            fill = dockFill,
                            borderBrush = dockBorderBrush,
                            onLongPress = { tooltipLabel = "Delete forever" },
                            onClick = { showDeleteForeverConfirm = true }
                        )
                    } else {
                        // Left Action Dock: 5 equal 48dp squircle icon-only slots
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                                .clip(dockShape)
                                .background(dockFill, dockShape)
                                .border(BorderStroke(1.dp, dockBorderBrush), dockShape)
                                .padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DockSquircleIconButton(
                                iconRes = if (isCurrentFav) UmbraIcons.HeartFill else UmbraIcons.Heart,
                                contentDescription = if (isCurrentFav) "Remove favorite" else "Favorite",
                                tint = if (isCurrentFav) UmbraColors.Destructive else theme.textPrimary,
                                iconScale = heartScale.value,
                                onLongPress = { tooltipLabel = "Favorite" },
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    optimisticFavOverrides = optimisticFavOverrides + (currentItem.id to !isCurrentFav)
                                    onToggleFavorite(currentItem)
                                }
                            )
                            DockSquircleIconButton(
                                iconRes = UmbraIcons.Info,
                                contentDescription = "Details",
                                tint = theme.textPrimary,
                                onLongPress = { tooltipLabel = "Info" },
                                onClick = { showDetailsSheet = true }
                            )
                            DockSquircleIconButton(
                                iconRes = UmbraIcons.Sparkle,
                                contentDescription = "Tags",
                                tint = theme.textPrimary,
                                onLongPress = { tooltipLabel = "Tags" },
                                onClick = { showTagsSheet = true }
                            )
                            DockSquircleIconButton(
                                iconRes = UmbraIcons.ShareNetwork,
                                contentDescription = "Share",
                                tint = theme.textPrimary,
                                onLongPress = { tooltipLabel = "Share" },
                                onClick = { onShareItem(currentItem) }
                            )
                            val canEdit = currentItem.type == MediaType.IMAGE
                            DockSquircleIconButton(
                                iconRes = UmbraIcons.PencilSimple,
                                contentDescription = "Edit",
                                tint = if (canEdit) theme.textPrimary else theme.textTertiary.copy(alpha = 0.45f),
                                onLongPress = { tooltipLabel = if (canEdit) "Edit" else "Photos only" },
                                onClick = {
                                    if (canEdit) {
                                        showEditor = true
                                    } else {
                                        overlay.showSnackbar("Editing is only available for photos")
                                    }
                                }
                            )
                        }

                        // Right Separate 64x64dp Delete Squircle
                        ViewerSeparateSquircleButton(
                            iconRes = UmbraIcons.Trash,
                            contentDescription = "Move to Trash",
                            tint = UmbraColors.Destructive,
                            fill = dockFill,
                            borderBrush = dockBorderBrush,
                            onLongPress = { tooltipLabel = "Move to Trash" },
                            onClick = { onDeleteItem(currentItem) }
                        )
                    }
                }
            }
        }
    }

    if (showEditor && currentItem.type == MediaType.IMAGE) {
        MediaEditorOverlay(
            item = currentItem,
            thumbVersion = thumbVersion,
            onDismiss = { showEditor = false },
            onSave = { rot, flipH, bri, con, sat, filter, cropRect, overwrite ->
                onSaveEdit(currentItem, rot, flipH, bri, con, sat, filter, cropRect, overwrite) {
                    showEditor = false
                }
            }
        )
    }

    if (slideshowActive) {
        SlideshowOverlay(
            items = items,
            startIndex = pagerState.currentPage,
            storage = storage,
            thumbVersion = thumbVersion,
            onDismiss = { slideshowActive = false }
        )
    }

    if (showDetailsSheet) {
        val albumName = currentItem.albumId?.let { id -> albums.find { it.id == id }?.name } ?: "Unsorted"
        MediaDetailsSheet(
            item = currentItem,
            albumName = albumName,
            settings = settings,
            thumbVersion = thumbVersion,
            onInspect = onInspectDetails,
            onRemoveLocationData = onRemoveLocationData,
            onOpenTagsSheet = { showTagsSheet = true },
            onDismiss = { showDetailsSheet = false }
        )
    }

    if (showTagsSheet) {
        MediaTagsSheet(
            item = currentItem,
            allExistingTags = allExistingTags,
            topTagNames = topTagNames,
            onUpdateTags = onUpdateTags,
            onDismiss = { showTagsSheet = false }
        )
    }

    if (showRenameDialog) {
        val (initialBase, ext) = remember(currentItem.id, currentItem.originalName) {
            FilenameValidator.splitBaseAndExtension(currentItem)
        }
        var baseName by remember(currentItem.id) { mutableStateOf(initialBase) }
        var renameError by remember { mutableStateOf<String?>(null) }

        OverlayDialog(
            key = "viewer_rename_${currentItem.id}",
            onDismiss = { showRenameDialog = false }
        ) {
            Text("Rename file", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
            OutlinedTextField(
                value = baseName,
                onValueChange = {
                    baseName = it
                    renameError = null
                },
                label = { Text(if (ext.isNotEmpty()) "Name (.$ext preserved)" else "File name") },
                singleLine = true,
                isError = renameError != null,
                modifier = Modifier.fillMaxWidth()
            )
            renameError?.let { err ->
                Text(err, style = UmbraTextStyles.Caption, color = UmbraColors.Destructive)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel", color = theme.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                AppSurface(
                    shape = CircleShape,
                    colorOverride = theme.accent,
                    borderColorOverride = theme.accent,
                    onClick = {
                        onRenameItemValidated(currentItem, baseName) { validated ->
                            if (validated != null) {
                                showRenameDialog = false
                                overlay.showSnackbar("Renamed to $validated")
                            } else {
                                renameError = "Enter a valid file name without / \\ : * ? \" < > |"
                            }
                        }
                    }
                ) {
                    Text(
                        text = "Save",
                        style = UmbraTextStyles.BodyM,
                        fontWeight = FontWeight.SemiBold,
                        color = theme.onAccent,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    if (showExportDialog) {
        var removeAfterExport by remember(currentItem.id) { mutableStateOf(false) }
        OverlayDialog(
            key = "viewer_export_${currentItem.id}",
            onDismiss = { showExportDialog = false }
        ) {
            Text("Export to phone gallery", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
            Text(
                text = "Export to your phone gallery? A visible copy is saved to Pictures/UMBRA Export (photos) or Movies/UMBRA Export (videos). The original stays in UMBRA.",
                style = UmbraTextStyles.BodyM,
                color = theme.textSecondary
            )
            AppCheckboxRow(
                label = "Remove from UMBRA after export",
                checked = removeAfterExport,
                onCheckedChange = { removeAfterExport = it }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showExportDialog = false }) {
                    Text("Cancel", color = theme.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                AppSurface(
                    shape = CircleShape,
                    colorOverride = theme.accent,
                    borderColorOverride = theme.accent,
                    onClick = {
                        val removeFlag = removeAfterExport
                        showExportDialog = false
                        onExportItem(currentItem, removeFlag) { count, err ->
                            if (err != null) {
                                overlay.showSnackbar(err)
                            } else if (count > 0) {
                                overlay.showSnackbar(if (removeFlag) "Exported and moved to Trash" else "Exported")
                            }
                        }
                    }
                ) {
                    Text(
                        text = "Export",
                        style = UmbraTextStyles.BodyM,
                        fontWeight = FontWeight.SemiBold,
                        color = theme.onAccent,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    if (showDeleteForeverConfirm) {
        OverlayDialog(
            key = "viewer_delete_forever_${currentItem.id}",
            onDismiss = { showDeleteForeverConfirm = false }
        ) {
            Text("Delete forever?", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
            Text(
                text = "This file will be wiped permanently from your device and cannot be recovered.",
                style = UmbraTextStyles.BodyM,
                color = theme.textSecondary
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showDeleteForeverConfirm = false }) {
                    Text("Cancel", color = theme.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                AppSurface(
                    shape = CircleShape,
                    colorOverride = UmbraColors.Destructive,
                    borderColorOverride = UmbraColors.Destructive,
                    onClick = {
                        showDeleteForeverConfirm = false
                        onDeleteForeverItem(currentItem)
                    }
                ) {
                    Text(
                        text = "Delete forever",
                        style = UmbraTextStyles.BodyM,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    if (showCoverAlbumPicker) {
        OverlayBottomSheet(
            key = "viewer_choose_cover_album",
            onDismiss = { showCoverAlbumPicker = false }
        ) {
            Text("Choose album", style = UmbraTextStyles.TitleL, color = theme.textPrimary)
            if (albums.isEmpty()) {
                Text(
                    text = "Create an album first to set a cover.",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary
                )
            } else {
                albums.forEach { alb ->
                    AppSurface(
                        shape = RoundedCornerShape(16.dp),
                        tone = AppSurfaceTone.RAISED,
                        onClick = {
                            onSetAsAlbumCover(alb.id, currentItem.id)
                            showCoverAlbumPicker = false
                            overlay.showSnackbar("Cover updated")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(alb.name, style = UmbraTextStyles.BodyM, fontWeight = FontWeight.Medium, color = theme.textPrimary)
                            Text("${alb.itemCount} items", style = UmbraTextStyles.NumeralsTabularM, color = theme.textSecondary)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DockSquircleIconButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    tint: Color,
    iconScale: Float = 1f,
    onLongPress: () -> Unit,
    onClick: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale = if (pressed && !theme.reduceMotion) 0.94f else 1f
    val squircle = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(squircle)
            .background(if (pressed) theme.surfaceRaised else Color.Transparent, squircle)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongPress
            ),
        contentAlignment = Alignment.Center
    ) {
        PhIcon(
            resId = iconRes,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ViewerSeparateSquircleButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    tint: Color,
    fill: Color,
    borderBrush: Brush,
    onLongPress: () -> Unit,
    onClick: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = if (pressed && !theme.reduceMotion) 0.94f else 1f
    val shape = RoundedCornerShape(24.dp)

    Box(
        modifier = Modifier
            .size(64.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (pressed) theme.surfaceRaised else fill, shape)
            .border(BorderStroke(1.dp, borderBrush), shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
                onLongClick = onLongPress
            ),
        contentAlignment = Alignment.Center
    ) {
        PhIcon(
            resId = iconRes,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun ZoomablePhotoPage(
    item: MediaItem,
    thumbVersion: Int,
    onTap: () -> Unit,
    onSwipeDown: (Float) -> Unit,
    onSwipeDownRelease: () -> Unit,
    onSwipeUpDetails: () -> Unit
) {
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var offsetX by remember(item.id) { mutableFloatStateOf(0f) }
    var offsetY by remember(item.id) { mutableFloatStateOf(0f) }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, 5f)
        scale = nextScale
        if (nextScale > 1.02f) {
            offsetX += panChange.x
            offsetY += panChange.y
        } else {
            offsetX = 0f
            offsetY = 0f
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .transformable(state = transformState)
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offsetX = 0f
                            offsetY = 0f
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            }
            .pointerInput(item.id, scale) {
                if (scale <= 1.05f) {
                    detectVerticalDragGestures(
                        onDragEnd = { onSwipeDownRelease() },
                        onDragCancel = { onSwipeDownRelease() }
                    ) { _, dragAmount ->
                        if (dragAmount > 0f) {
                            onSwipeDown(dragAmount)
                        } else if (dragAmount < -28f) {
                            onSwipeUpDetails()
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = rememberAsyncImagePainter(model = VaultMediaKey(item = item, version = thumbVersion)),
            contentDescription = item.originalName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetX
                    translationY = offsetY
                }
        )
    }
}
