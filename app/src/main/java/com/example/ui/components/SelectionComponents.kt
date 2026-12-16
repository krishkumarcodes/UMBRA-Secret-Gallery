package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.AlbumWithStats
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.vault.TagRules
import com.example.ui.theme.InterTightFontFamily
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraTextStyles

private val SelectedIdsSaver: Saver<Set<Long>, LongArray> = Saver(
    save = { it.toLongArray() },
    restore = { it.toSet() }
)

@Composable
fun rememberSaveableSelectedIds(key: String? = null): MutableState<Set<Long>> {
    return rememberSaveable(key = key, stateSaver = SelectedIdsSaver) {
        mutableStateOf(emptySet())
    }
}

@Composable
fun SelectionTopBar(
    selectedCount: Int,
    allSelected: Boolean,
    onClose: () -> Unit,
    onToggleSelectAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalUmbraTheme.current
    val countLabel = remember(selectedCount) {
        buildAnnotatedString {
            withStyle(
                SpanStyle(
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp
                )
            ) {
                append(selectedCount.toString())
            }
            withStyle(
                SpanStyle(
                    fontFamily = InterTightFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp
                )
            ) {
                append(" selected")
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            AppCircleButton(
                iconRes = UmbraIcons.Close,
                contentDescription = "Exit selection",
                onClick = onClose,
                modifier = Modifier.testTag("selection_close_btn")
            )
            Text(
                text = countLabel,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics {
                    contentDescription = "selected, $selectedCount items"
                }
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        AppSurface(
            shape = CircleShape,
            tone = AppSurfaceTone.RAISED,
            onClick = onToggleSelectAll,
            modifier = Modifier
                .heightIn(min = 44.dp)
                .testTag("selection_toggle_all_btn")
        ) {
            Text(
                text = if (allSelected) "Select none" else "Select all",
                style = UmbraTextStyles.BodyM,
                fontWeight = FontWeight.Medium,
                color = theme.textPrimary,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
fun TimelineGroupCheckButton(
    allSelected: Boolean,
    groupLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalUmbraTheme.current
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics {
                contentDescription = if (allSelected) {
                    "Unselect all in $groupLabel"
                } else {
                    "Select all in $groupLabel"
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (allSelected) theme.accent else Color.Transparent, CircleShape)
                .border(
                    width = 1.5.dp,
                    color = if (allSelected) theme.accent else theme.textSecondary,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (allSelected) {
                PhIcon(
                    resId = UmbraIcons.Check,
                    contentDescription = null,
                    tint = theme.onAccent,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
fun SelectionActionDock(
    selectedItems: List<MediaItem>,
    onFavoriteToggle: () -> Unit,
    onOpenMoveSheet: () -> Unit,
    onShare: () -> Unit,
    onOpenExportDialog: () -> Unit,
    onOpenAddTagSheet: () -> Unit,
    onSetAlbumCover: () -> Unit,
    onCompare: (MediaItem, MediaItem) -> Unit,
    onSelectNone: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedItems.isEmpty()) return
    val theme = LocalUmbraTheme.current
    val overlay = LocalOverlayController.current
    val haptics = LocalUmbraHaptics.current

    val allFavorited = remember(selectedItems) { selectedItems.all { it.isFavorite } }
    val canSetCover = selectedItems.size == 1
    val canCompare = selectedItems.size == 2 && selectedItems.all { it.type == MediaType.IMAGE }
    var moreBounds by remember { mutableStateOf(Rect.Zero) }

    val dockShape = CircleShape
    val dockBorderBrush = remember(theme.isDark) {
        val base = if (theme.isDark) Color.White else Color.Black
        Brush.linearGradient(listOf(base.copy(alpha = 0.16f), base.copy(alpha = 0.04f)))
    }
    val dockHighlightBrush = remember(theme.isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (theme.isDark) 0.04f else 0.35f),
                Color.Transparent
            )
        )
    }
    val dockFill = theme.surface.copy(alpha = 0.94f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(64.dp)
                    .clip(dockShape)
                    .background(dockFill, dockShape)
                    .background(dockHighlightBrush, dockShape)
                    .border(BorderStroke(1.dp, dockBorderBrush), dockShape)
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SelectionDockIconButton(
                    iconRes = if (allFavorited) UmbraIcons.HeartFill else UmbraIcons.Heart,
                    contentDescription = if (allFavorited) "Unfavorite selected" else "Favorite selected",
                    tint = if (allFavorited) Color(0xFFFF5A6E) else theme.textPrimary.copy(alpha = 0.92f),
                    activeBackground = if (allFavorited) Color(0xFFFF5A6E).copy(alpha = 0.14f) else null,
                    onClick = {
                        haptics.tick()
                        onFavoriteToggle()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("selection_favorite_btn")
                )
                SelectionDockIconButton(
                    iconRes = UmbraIcons.FolderSimple,
                    contentDescription = "Move to album",
                    tint = theme.textPrimary.copy(alpha = 0.92f),
                    onClick = onOpenMoveSheet,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("selection_move_btn")
                )
                SelectionDockIconButton(
                    iconRes = UmbraIcons.ShareNetwork,
                    contentDescription = "Share selected",
                    tint = theme.textPrimary.copy(alpha = 0.92f),
                    onClick = onShare,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("selection_share_btn")
                )
                SelectionDockIconButton(
                    iconRes = UmbraIcons.Export,
                    contentDescription = "Export selected",
                    tint = theme.textPrimary.copy(alpha = 0.92f),
                    onClick = onOpenExportDialog,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("selection_export_btn")
                )
                SelectionDockIconButton(
                    iconRes = UmbraIcons.DotsThree,
                    contentDescription = "More selection actions",
                    tint = theme.textPrimary.copy(alpha = 0.92f),
                    onClick = {
                        val items = buildList {
                            add(
                                UmbraMenuItem(
                                    id = "sel_add_tag",
                                    label = "Add tag",
                                    iconRes = UmbraIcons.Tag,
                                    onClick = onOpenAddTagSheet
                                )
                            )
                            if (canSetCover) {
                                add(
                                    UmbraMenuItem(
                                        id = "sel_set_cover",
                                        label = "Set as album cover",
                                        iconRes = UmbraIcons.ImageSquare,
                                        onClick = onSetAlbumCover
                                    )
                                )
                            }
                            if (canCompare) {
                                add(
                                    UmbraMenuItem(
                                        id = "sel_compare",
                                        label = "Compare",
                                        iconRes = UmbraIcons.Columns,
                                        onClick = { onCompare(selectedItems[0], selectedItems[1]) }
                                    )
                                )
                            }
                            add(
                                UmbraMenuItem(
                                    id = "sel_none",
                                    label = "Select none",
                                    iconRes = UmbraIcons.Close,
                                    dividerBefore = true,
                                    onClick = onSelectNone
                                )
                            )
                        }
                        overlay.showPopupMenu(
                            key = "selection_more_menu",
                            anchorBounds = moreBounds,
                            items = items,
                            onDismiss = {}
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .onGloballyPositioned { moreBounds = it.boundsInRoot() }
                        .testTag("selection_more_btn")
                )
            }

            SelectionSeparateDeleteButton(
                contentDescription = "Move selected to Trash",
                fill = dockFill,
                highlightBrush = dockHighlightBrush,
                onClick = {
                    haptics.confirm()
                    onDelete()
                },
                modifier = Modifier.testTag("selection_delete_btn")
            )
        }
    }
}

@Composable
fun TrashSelectionDock(
    selectedCount: Int,
    allSelected: Boolean,
    onRestore: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onDeleteForever: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedCount <= 0) return
    val theme = LocalUmbraTheme.current
    val haptics = LocalUmbraHaptics.current

    val dockShape = CircleShape
    val dockBorderBrush = remember(theme.isDark) {
        val base = if (theme.isDark) Color.White else Color.Black
        Brush.linearGradient(listOf(base.copy(alpha = 0.16f), base.copy(alpha = 0.04f)))
    }
    val dockHighlightBrush = remember(theme.isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (theme.isDark) 0.04f else 0.35f),
                Color.Transparent
            )
        )
    }
    val dockFill = theme.surface.copy(alpha = 0.94f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(64.dp)
                .clip(dockShape)
                .background(dockFill, dockShape)
                .background(dockHighlightBrush, dockShape)
                .border(BorderStroke(1.dp, dockBorderBrush), dockShape)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        haptics.confirm()
                        onRestore()
                    }
                    .semantics { contentDescription = "Restore selected" }
                    .testTag("trash_restore_btn"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PhIcon(
                    resId = UmbraIcons.ArrowCounterClockwise,
                    contentDescription = null,
                    tint = theme.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Restore",
                    style = UmbraTextStyles.BodyM,
                    fontWeight = FontWeight.Medium,
                    color = theme.textPrimary,
                    maxLines = 1
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleSelectAll)
                    .semantics {
                        contentDescription = if (allSelected) "Select none" else "Select all"
                    }
                    .testTag("trash_select_all_btn"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PhIcon(
                    resId = UmbraIcons.CheckCircle,
                    contentDescription = null,
                    tint = theme.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (allSelected) "Select none" else "Select all",
                    style = UmbraTextStyles.BodyM,
                    fontWeight = FontWeight.Medium,
                    color = theme.textPrimary,
                    maxLines = 1
                )
            }
        }

        SelectionSeparateDeleteButton(
            contentDescription = "Delete forever",
            fill = dockFill,
            highlightBrush = dockHighlightBrush,
            onClick = {
                haptics.confirm()
                onDeleteForever()
            },
            modifier = Modifier.testTag("trash_delete_forever_btn")
        )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SelectionDockIconButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    tint: Color,
    activeBackground: Color? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalUmbraTheme.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !theme.reduceMotion) 0.92f else 1f,
        animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 100, easing = FastOutSlowInEasing),
        label = "sel_dock_btn_scale"
    )
    val keyRingColor = if (theme.isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.06f)

    Box(
        modifier = modifier
            .height(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(
                activeBackground ?: if (pressed) theme.surfaceRaised else Color.Transparent,
                CircleShape
            )
            .border(1.dp, keyRingColor, CircleShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        PhIcon(
            resId = iconRes,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(23.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SelectionSeparateDeleteButton(
    contentDescription: String,
    fill: Color,
    highlightBrush: Brush,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalUmbraTheme.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !theme.reduceMotion) 0.92f else 1f,
        animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 100, easing = FastOutSlowInEasing),
        label = "sel_del_btn_scale"
    )

    Box(
        modifier = modifier
            .size(64.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(fill, CircleShape)
            .background(highlightBrush, CircleShape)
            .background(
                Color(0xFFFF5A52).copy(alpha = if (pressed) 0.22f else 0.10f),
                CircleShape
            )
            .border(1.dp, Color(0xFFFF5A52).copy(alpha = 0.42f), CircleShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        PhIcon(
            resId = UmbraIcons.Trash,
            contentDescription = contentDescription,
            tint = Color(0xFFFF5A52),
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
fun BatchMoveToAlbumSheet(
    selectedCount: Int,
    albums: List<AlbumWithStats>,
    currentAlbumId: Long? = null,
    onDismiss: () -> Unit,
    onSelectAlbum: (Long?) -> Unit,
    onCreateAlbumAndMove: (String) -> Unit
) {
    val theme = LocalUmbraTheme.current
    var showCreateField by remember { mutableStateOf(false) }
    var newAlbumName by remember { mutableStateOf("") }

    OverlayBottomSheet(
        key = "batch_move_to_album_sheet",
        onDismiss = onDismiss
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Move to album",
                style = UmbraTextStyles.TitleL,
                color = theme.textPrimary
            )
            Text(
                text = "$selectedCount item${if (selectedCount == 1) "" else "s"}",
                style = UmbraTextStyles.NumeralsTabularM,
                color = theme.textSecondary
            )
        }

        // Inline "New album" creation row
        AppSurface(
            shape = RoundedCornerShape(16.dp),
            tone = AppSurfaceTone.RAISED,
            onClick = { showCreateField = !showCreateField },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PhIcon(
                    resId = UmbraIcons.FolderPlus,
                    contentDescription = null,
                    tint = theme.accent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "New album",
                    style = UmbraTextStyles.BodyL,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                PhIcon(
                    resId = if (showCreateField) UmbraIcons.Close else UmbraIcons.Plus,
                    contentDescription = null,
                    tint = theme.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        AnimatedVisibility(visible = showCreateField) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newAlbumName,
                    onValueChange = { if (it.length <= 40) newAlbumName = it },
                    placeholder = { Text("Album name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = theme.textPrimary,
                        unfocusedTextColor = theme.textPrimary,
                        focusedBorderColor = theme.accent,
                        unfocusedBorderColor = theme.hairline,
                        focusedPlaceholderColor = theme.textTertiary,
                        unfocusedPlaceholderColor = theme.textTertiary
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (newAlbumName.isNotBlank()) onCreateAlbumAndMove(newAlbumName.trim())
                    }),
                    modifier = Modifier.weight(1f)
                )
                AppSurface(
                    shape = CircleShape,
                    colorOverride = if (newAlbumName.isNotBlank()) theme.accent else theme.surfaceRaised,
                    borderColorOverride = if (newAlbumName.isNotBlank()) theme.accent else theme.hairline,
                    onClick = {
                        if (newAlbumName.isNotBlank()) onCreateAlbumAndMove(newAlbumName.trim())
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(
                        text = "Create",
                        style = UmbraTextStyles.BodyM,
                        fontWeight = FontWeight.SemiBold,
                        color = if (newAlbumName.isNotBlank()) theme.onAccent else theme.textSecondary,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 16.dp)
                    )
                }
            }
        }

        if (currentAlbumId != null) {
            AppSurface(
                shape = RoundedCornerShape(16.dp),
                tone = AppSurfaceTone.RAISED,
                onClick = { onSelectAlbum(null) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Unsorted (remove from album)",
                    style = UmbraTextStyles.BodyL,
                    color = theme.textPrimary,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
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
        }

        albums.filter { it.id != currentAlbumId }.forEach { alb ->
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
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${alb.itemCount}",
                        style = UmbraTextStyles.NumeralsTabularM,
                        color = theme.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun BatchExportDialog(
    selectedCount: Int,
    onDismiss: () -> Unit,
    onConfirmExport: (removeAfterExport: Boolean) -> Unit
) {
    val theme = LocalUmbraTheme.current
    var removeAfterExport by remember { mutableStateOf(false) }

    OverlayDialog(
        key = "batch_export_dialog",
        onDismiss = onDismiss
    ) {
        Text(
            text = "Export to phone gallery",
            style = UmbraTextStyles.TitleM,
            color = theme.textPrimary
        )
        Text(
            text = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                "Export $selectedCount selected item${if (selectedCount == 1) "" else "s"} to your phone gallery? Visible copies are saved to Pictures/UMBRA Export or Movies/UMBRA Export. Originals stay in UMBRA."
            } else {
                "Export $selectedCount selected item${if (selectedCount == 1) "" else "s"} using the system file picker? Originals stay in UMBRA unless removed below."
            },
            style = UmbraTextStyles.BodyM,
            color = theme.textSecondary
        )
        AppCheckboxRow(
            label = "Remove from UMBRA after export",
            checked = removeAfterExport,
            onCheckedChange = { removeAfterExport = it }
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = theme.textSecondary)
            }
            Spacer(modifier = Modifier.width(8.dp))
            AppSurface(
                shape = CircleShape,
                colorOverride = theme.accent,
                borderColorOverride = theme.accent,
                onClick = { onConfirmExport(removeAfterExport) }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchTagsSheet(
    selectedItems: List<MediaItem>,
    allExistingTags: List<String>,
    topTagNames: List<String>,
    onAddTagToSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    val overlay = LocalOverlayController.current
    var input by remember { mutableStateOf("") }
    var addedInSession by remember { mutableStateOf(emptyList<String>()) }

    fun submitTag(raw: String) {
        val clean = TagRules.normalizeTag(raw)
        if (clean.isEmpty()) return
        input = ""
        if (clean !in addedInSession) {
            addedInSession = addedInSession + clean
        }
        onAddTagToSelected(clean)
        overlay.showSnackbar("Added #$clean to ${selectedItems.size} item${if (selectedItems.size == 1) "" else "s"}")
    }

    val normalizedQuery = TagRules.normalizeTag(input)
    val autocompleteSuggestions = remember(normalizedQuery, allExistingTags) {
        if (normalizedQuery.isEmpty()) emptyList()
        else allExistingTags.filter { it.contains(normalizedQuery) }.take(8)
    }
    val popularSuggestions = remember(topTagNames, allExistingTags, addedInSession) {
        val base = topTagNames.ifEmpty { allExistingTags }
        base.filter { it !in addedInSession }.take(10)
    }

    OverlayBottomSheet(
        key = "batch_tags_sheet",
        onDismiss = onDismiss,
        footer = {
            AppSurface(
                shape = CircleShape,
                colorOverride = theme.accent,
                borderColorOverride = theme.accent,
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = "Done",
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
            Text("Add tag", style = UmbraTextStyles.TitleL, color = theme.textPrimary)
            Text(
                text = "${selectedItems.size} selected",
                style = UmbraTextStyles.NumeralsTabularM,
                color = theme.textSecondary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { if (it.length <= TagRules.MAX_TAG_LENGTH) input = it },
                placeholder = { Text("Tag name (max 24 chars)") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = theme.textPrimary,
                    unfocusedTextColor = theme.textPrimary,
                    focusedBorderColor = theme.accent,
                    unfocusedBorderColor = theme.hairline,
                    focusedPlaceholderColor = theme.textTertiary,
                    unfocusedPlaceholderColor = theme.textTertiary
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submitTag(input) }),
                modifier = Modifier.weight(1f)
            )
            AppSurface(
                shape = CircleShape,
                colorOverride = if (normalizedQuery.isNotEmpty()) theme.accent else theme.surfaceRaised,
                borderColorOverride = if (normalizedQuery.isNotEmpty()) theme.accent else theme.hairline,
                onClick = { submitTag(input) },
                modifier = Modifier.height(48.dp)
            ) {
                Text(
                    text = "Add",
                    style = UmbraTextStyles.BodyM,
                    fontWeight = FontWeight.SemiBold,
                    color = if (normalizedQuery.isNotEmpty()) theme.onAccent else theme.textSecondary,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 18.dp)
                )
            }
        }

        if (autocompleteSuggestions.isNotEmpty()) {
            Text("Matching tags", style = UmbraTextStyles.Caption, color = theme.textSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(autocompleteSuggestions, key = { it }) { sug ->
                    AppChip(label = sug, selected = false, onClick = { submitTag(sug) })
                }
            }
        }

        if (addedInSession.isNotEmpty()) {
            Text("Applied to selection", style = UmbraTextStyles.Caption, color = theme.textSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                addedInSession.forEach { tag ->
                    AppChip(label = "#$tag", selected = true, onClick = {})
                }
            }
        }

        if (popularSuggestions.isNotEmpty()) {
            Text("Most used", style = UmbraTextStyles.Caption, color = theme.textSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                popularSuggestions.forEach { sug ->
                    AppChip(
                        label = sug,
                        selected = false,
                        leadingIconRes = UmbraIcons.Plus,
                        onClick = { submitTag(sug) }
                    )
                }
            }
        }
    }
}

@Composable
fun BatchAlbumCoverPickerSheet(
    albums: List<AlbumWithStats>,
    onPickAlbum: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    OverlayBottomSheet(
        key = "batch_choose_cover_album",
        onDismiss = onDismiss
    ) {
        Text("Set as album cover", style = UmbraTextStyles.TitleL, color = theme.textPrimary)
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
                    onClick = { onPickAlbum(alb.id) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = alb.name,
                            style = UmbraTextStyles.BodyM,
                            fontWeight = FontWeight.Medium,
                            color = theme.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${alb.itemCount} items",
                            style = UmbraTextStyles.NumeralsTabularM,
                            color = theme.textSecondary
                        )
                    }
                }
            }
        }
    }
}
