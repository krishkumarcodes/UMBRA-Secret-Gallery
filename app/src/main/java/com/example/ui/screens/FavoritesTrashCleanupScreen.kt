package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.MediaItem
import com.example.data.vault.CleanupReport
import com.example.ui.components.AppCircleButton
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.CollectionHeader
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FormatUtils
import com.example.ui.components.GridPeekState
import com.example.ui.components.LocalUmbraHaptics
import com.example.ui.components.MediaThumbnailBox
import com.example.ui.components.OverlayDialog
import com.example.ui.components.PhIcon
import com.example.ui.components.SelectionTopBar
import com.example.ui.components.TrashSelectionDock
import com.example.ui.components.UmbraGridPeekHost
import com.example.ui.components.UmbraIcons
import com.example.ui.components.gridPeekGesture
import com.example.ui.components.rememberGridPeekState
import com.example.ui.components.rememberSaveableSelectedIds
import com.example.ui.components.umbraGridInteractive
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraGridLayout
import com.example.ui.theme.UmbraTextStyles

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrashScreen(
    trashedItems: List<MediaItem>,
    thumbVersion: Int = 0,
    scrollToMediaId: Long? = null,
    scrollToNonce: Int = 0,
    selectionResetNonce: Int = 0,
    onSelectionModeChange: (Boolean) -> Unit = {},
    onBack: () -> Unit,
    onRestore: (List<Long>) -> Unit,
    onDeleteForever: (List<MediaItem>) -> Unit,
    onEmptyTrash: () -> Unit,
    onOpenMedia: (MediaItem, List<Long>) -> Unit
) {
    val theme = LocalUmbraTheme.current
    val haptics = LocalUmbraHaptics.current
    val peekState = rememberGridPeekState()
    val gridState = rememberLazyGridState()
    val orderedIds = remember(trashedItems) { trashedItems.map { it.id } }
    val itemsById = remember(trashedItems) { trashedItems.associateBy { it.id } }

    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by rememberSaveableSelectedIds("trash_selected_ids")
    var showInfoBanner by remember { mutableStateOf(true) }
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmDeleteSelected by remember { mutableStateOf<List<MediaItem>?>(null) }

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

    LaunchedEffect(scrollToNonce) {
        if (scrollToNonce <= 0 || scrollToMediaId == null) return@LaunchedEffect
        val idx = trashedItems.indexOfFirst { it.id == scrollToMediaId }
        if (idx >= 0) gridState.scrollToItem(idx)
    }

    BackHandler {
        if (selectionMode) {
            selectionMode = false
            selectedIds = emptySet()
        } else {
            onBack()
        }
    }

    LaunchedEffect(trashedItems.size) {
        if (trashedItems.isEmpty()) {
            selectionMode = false
            selectedIds = emptySet()
        } else {
            val validIds = trashedItems.map { it.id }.toSet()
            selectedIds = selectedIds.intersect(validIds)
            if (selectedIds.isEmpty()) selectionMode = false
        }
    }

    fun toggleSelect(id: Long) {
        haptics.tick()
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
        if (selectedIds.isEmpty()) selectionMode = false
    }

    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val gridBottomPad = if (selectionMode) 96.dp + navBottomInset else 64.dp + 12.dp + navBottomInset + 24.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .displayCutoutPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (selectionMode) {
                val allSelected = trashedItems.isNotEmpty() && selectedIds.size >= trashedItems.size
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
                CollectionHeader(
                    title = "Trash",
                    subtitle = "${FormatUtils.formatCount(trashedItems.size)} items · deleted forever after 30 days",
                    onBack = onBack,
                    actions = {
                        if (trashedItems.isNotEmpty()) {
                            AppCircleButton(
                                iconRes = UmbraIcons.CheckCircle,
                                contentDescription = "Select",
                                onClick = { selectionMode = true },
                                modifier = Modifier.testTag("trash_select_btn")
                            )
                        }
                        val canEmpty = trashedItems.isNotEmpty()
                        AppSurface(
                            shape = CircleShape,
                            tone = AppSurfaceTone.RAISED,
                            borderColorOverride = if (canEmpty) {
                                UmbraColors.Destructive.copy(alpha = 0.48f)
                            } else {
                                theme.hairline
                            },
                            onClick = if (canEmpty) { { confirmEmpty = true } } else null,
                            modifier = Modifier.testTag("trash_empty_btn")
                        ) {
                            Text(
                                text = "Empty",
                                style = UmbraTextStyles.BodyM,
                                fontWeight = FontWeight.SemiBold,
                                color = if (canEmpty) UmbraColors.Destructive else theme.textTertiary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                            )
                        }
                    }
                )
            }

            if (trashedItems.isNotEmpty() && showInfoBanner) {
                AppSurface(
                    shape = RoundedCornerShape(18.dp),
                    tone = AppSurfaceTone.SURFACE,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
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
                            text = "Items are removed automatically after 30 days.",
                            style = UmbraTextStyles.BodyM,
                            color = theme.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        AppCircleButton(
                            iconRes = UmbraIcons.Close,
                            contentDescription = "Dismiss",
                            onClick = { showInfoBanner = false },
                            size = 32.dp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (trashedItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(bottom = 84.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateView(
                        iconRes = UmbraIcons.TrashSparkleDuotone,
                        illustrationRes = R.drawable.ill_empty_trash,
                        title = UmbraTextStyles.serifWithItalic("Trash is ", "empty", "."),
                        subtitle = "Deleted photos and videos stay here for 30 days before they are removed permanently."
                    )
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
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = gridBottomPad),
                        modifier = Modifier
                            .fillMaxSize()
                            .umbraGridInteractive(
                                gridState = gridState,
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
                        items(trashedItems, key = { it.id }, contentType = { "trash_item" }) { item ->
                            val daysLeft = FormatUtils.trashDaysRemaining(item.trashedAt)
                            MediaThumbnailBox(
                                item = item,
                                cornerRadius = 16.dp,
                                isSelected = item.id in selectedIds,
                                selectionMode = selectionMode,
                                daysLeftBadge = daysLeft,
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

        if (selectionMode && selectedIds.isNotEmpty()) {
            val selectedItems = trashedItems.filter { it.id in selectedIds }
            val allSelected = selectedIds.size >= trashedItems.size && trashedItems.isNotEmpty()
            TrashSelectionDock(
                selectedCount = selectedIds.size,
                allSelected = allSelected,
                onRestore = {
                    onRestore(selectedIds.toList())
                    selectionMode = false
                    selectedIds = emptySet()
                },
                onToggleSelectAll = {
                    selectedIds = if (allSelected) emptySet() else orderedIds.toSet()
                },
                onDeleteForever = { confirmDeleteSelected = selectedItems },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }

    UmbraGridPeekHost(state = peekState, thumbVersion = thumbVersion)

    if (confirmEmpty) {
        OverlayDialog(
            key = "confirm_empty_trash",
            onDismiss = { confirmEmpty = false }
        ) {
            Text("Empty trash?", style = UmbraTextStyles.TitleM, color = UmbraColors.Destructive)
            Text(
                text = "Permanently remove all ${trashedItems.size} item(s) from your vault? This cannot be undone.",
                style = UmbraTextStyles.BodyM,
                color = theme.textSecondary
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { confirmEmpty = false }) {
                    Text("Cancel", color = theme.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                AppSurface(
                    shape = CircleShape,
                    colorOverride = UmbraColors.Destructive,
                    borderColorOverride = UmbraColors.Destructive,
                    onClick = {
                        confirmEmpty = false
                        onEmptyTrash()
                    }
                ) {
                    Text(
                        text = "Delete forever",
                        style = UmbraTextStyles.BodyM,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    confirmDeleteSelected?.let { itemsToErase ->
        OverlayDialog(
            key = "confirm_delete_trash_selected",
            onDismiss = { confirmDeleteSelected = null }
        ) {
            Text("Delete forever?", style = UmbraTextStyles.TitleM, color = UmbraColors.Destructive)
            Text(
                text = "Permanently delete ${itemsToErase.size} selected item(s)? This cannot be undone.",
                style = UmbraTextStyles.BodyM,
                color = theme.textSecondary
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { confirmDeleteSelected = null }) {
                    Text("Cancel", color = theme.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                AppSurface(
                    shape = CircleShape,
                    colorOverride = UmbraColors.Destructive,
                    borderColorOverride = UmbraColors.Destructive,
                    onClick = {
                        confirmDeleteSelected = null
                        selectionMode = false
                        selectedIds = emptySet()
                        onDeleteForever(itemsToErase)
                    }
                ) {
                    Text(
                        text = "Delete forever",
                        style = UmbraTextStyles.BodyM,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun CleanupScreen(
    report: CleanupReport?,
    isScanning: Boolean,
    thumbVersion: Int = 0,
    onRunScan: () -> Unit,
    onBack: () -> Unit,
    onTrashItems: (List<Long>) -> Unit,
    onOpenMedia: (MediaItem, List<Long>) -> Unit
) {
    BackHandler { onBack() }
    val theme = LocalUmbraTheme.current
    val peekState = rememberGridPeekState()
    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = 64.dp + 12.dp + navBottomInset + 24.dp

    LaunchedEffect(Unit) {
        onRunScan()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .displayCutoutPadding()
    ) {
        val cleanupSubtitle = when {
            isScanning || report == null -> "Scanning hashes, sharpness & large files"
            else -> {
                val issueCount = report.exactDuplicateGroups.size +
                    report.nearDuplicateGroups.size +
                    report.blurryItems.size +
                    report.largeVideos.size
                if (issueCount == 0) "Vault is tidy" else "$issueCount suggestion group(s) found"
            }
        }

        CollectionHeader(
            title = "Clean up",
            subtitle = cleanupSubtitle,
            onBack = onBack,
            actions = {
                AppSurface(
                    shape = CircleShape,
                    tone = AppSurfaceTone.RAISED,
                    onClick = onRunScan
                ) {
                    Text(
                        text = "Rescan",
                        style = UmbraTextStyles.BodyM,
                        color = theme.textPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(6.dp))

        if (isScanning || report == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = bottomClearance),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = theme.accent)
                    Text(
                        text = "Scanning hashes, sharpness & large files…",
                        style = UmbraTextStyles.BodyM,
                        color = theme.textSecondary
                    )
                }
            }
        } else {
            val allClean = report.exactDuplicateGroups.isEmpty() &&
                report.nearDuplicateGroups.isEmpty() &&
                report.blurryItems.isEmpty() &&
                report.largeVideos.isEmpty()

            if (allClean) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomClearance),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateView(
                        iconRes = UmbraIcons.SparkleDuotone,
                        title = UmbraTextStyles.serifWithItalic("Vault is ", "tidy", "."),
                        subtitle = "No duplicates, blurry shots, or oversized files detected."
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = bottomClearance)
                ) {
                    item {
                        CleanupGroupCard(
                            title = "Exact duplicates",
                            subtitle = "${report.exactDuplicateGroups.size} group(s) found",
                            groups = report.exactDuplicateGroups,
                            thumbVersion = thumbVersion,
                            peekState = peekState,
                            onKeepBest = { group ->
                                val best = group.maxByOrNull { it.size }
                                val toTrash = group.filter { it.id != best?.id }.map { it.id }
                                onTrashItems(toTrash)
                                onRunScan()
                            },
                            onOpenMedia = onOpenMedia
                        )
                    }
                    item {
                        CleanupGroupCard(
                            title = "Similar shots",
                            subtitle = "${report.nearDuplicateGroups.size} similar group(s)",
                            groups = report.nearDuplicateGroups,
                            thumbVersion = thumbVersion,
                            peekState = peekState,
                            onKeepBest = { group ->
                                val best = group.maxByOrNull { it.blurScore * it.size }
                                val toTrash = group.filter { it.id != best?.id }.map { it.id }
                                onTrashItems(toTrash)
                                onRunScan()
                            },
                            onOpenMedia = onOpenMedia
                        )
                    }
                    if (report.blurryItems.isNotEmpty()) {
                        item {
                            AppSurface(
                                shape = RoundedCornerShape(24.dp),
                                tone = AppSurfaceTone.SURFACE,
                                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = "Low sharpness",
                                                style = UmbraTextStyles.BodyLSemiBold,
                                                color = theme.textPrimary
                                            )
                                            Text(
                                                text = "${report.blurryItems.size} item(s)",
                                                style = UmbraTextStyles.NumeralsTabularM,
                                                color = theme.textSecondary
                                            )
                                        }
                                        AppSurface(
                                            shape = CircleShape,
                                            tone = AppSurfaceTone.RAISED,
                                            onClick = {
                                                onTrashItems(report.blurryItems.map { it.id })
                                                onRunScan()
                                            }
                                        ) {
                                            Text(
                                                text = "Trash all",
                                                style = UmbraTextStyles.BodyM,
                                                color = UmbraColors.Destructive,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                            )
                                        }
                                    }
                                    val blurryIds = remember(report.blurryItems) { report.blurryItems.map { it.id } }
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(report.blurryItems, key = { it.id }) { m ->
                                            MediaThumbnailBox(
                                                item = m,
                                                cornerRadius = 16.dp,
                                                thumbVersion = thumbVersion,
                                                modifier = Modifier
                                                    .size(84.dp)
                                                    .gridPeekGesture(
                                                        item = m,
                                                        selectionMode = false,
                                                        peekState = peekState,
                                                        onTap = { onOpenMedia(m, blurryIds) }
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (report.largeVideos.isNotEmpty()) {
                        item {
                            val largeIds = remember(report.largeVideos) { report.largeVideos.map { it.id } }
                            AppSurface(
                                shape = RoundedCornerShape(24.dp),
                                tone = AppSurfaceTone.SURFACE,
                                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Large videos (>35 MB)",
                                        style = UmbraTextStyles.BodyLSemiBold,
                                        color = theme.textPrimary
                                    )
                                    report.largeVideos.forEach { vid ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onOpenMedia(vid, largeIds) }
                                                .padding(vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = vid.originalName,
                                                style = UmbraTextStyles.BodyM,
                                                color = theme.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 12.dp)
                                            )
                                            Text(
                                                text = FormatUtils.formatBytes(vid.size),
                                                style = UmbraTextStyles.NumeralsTabularM,
                                                color = theme.textSecondary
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

    UmbraGridPeekHost(state = peekState, thumbVersion = thumbVersion)
}

@Composable
private fun CleanupGroupCard(
    title: String,
    subtitle: String,
    groups: List<List<MediaItem>>,
    thumbVersion: Int,
    peekState: GridPeekState,
    onKeepBest: (List<MediaItem>) -> Unit,
    onOpenMedia: (MediaItem, List<Long>) -> Unit
) {
    val theme = LocalUmbraTheme.current
    AppSurface(
        shape = RoundedCornerShape(24.dp),
        tone = AppSurfaceTone.SURFACE,
        modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = title, style = UmbraTextStyles.BodyLSemiBold, color = theme.textPrimary)
            Text(text = subtitle, style = UmbraTextStyles.NumeralsTabularM, color = theme.textSecondary)
            if (groups.isEmpty()) {
                Text(
                    text = "Nothing to clean here.",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textTertiary
                )
            } else {
                groups.forEach { grp ->
                    val grpIds = remember(grp) { grp.map { it.id } }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(grp, key = { it.id }) { m ->
                                MediaThumbnailBox(
                                    item = m,
                                    cornerRadius = 16.dp,
                                    thumbVersion = thumbVersion,
                                    modifier = Modifier
                                        .size(82.dp)
                                        .gridPeekGesture(
                                            item = m,
                                            selectionMode = false,
                                            peekState = peekState,
                                            onTap = { onOpenMedia(m, grpIds) }
                                        )
                                )
                            }
                        }
                        AppSurface(
                            shape = CircleShape,
                            colorOverride = theme.accent,
                            borderColorOverride = theme.accent,
                            onClick = { onKeepBest(grp) }
                        ) {
                            Text(
                                text = "Keep best & trash ${grp.size - 1}",
                                style = UmbraTextStyles.BodyM,
                                fontWeight = FontWeight.SemiBold,
                                color = theme.onAccent,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
