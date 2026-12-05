package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.vault.VaultThumbKey
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Quick Panel = Quick Actions (Favorite, Tag, Delete) + Pull-up Neighbor Grid (§7).
 * Rendered through [OverlayFullscreen] so it is never cropped, with two spring-animated stages:
 * - Collapsed: ~200dp + bottom safe area
 * - Expanded: ~60% screen height showing the 4-column neighbor grid centered on [currentIndex].
 */
@Composable
fun ViewerQuickPanel(
    items: List<MediaItem>,
    currentIndex: Int,
    currentItem: MediaItem,
    isFavorite: Boolean,
    readOnlyTrashMode: Boolean,
    initialExpanded: Boolean,
    thumbVersion: Int = 0,
    onProgressChange: (Float) -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenTags: () -> Unit,
    onDelete: () -> Unit,
    onRestoreTrash: () -> Unit = {},
    onSelectIndex: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    val haptics = LocalUmbraHaptics.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val collapsedHeightDp = 204.dp + navBottom

    OverlayFullscreen(
        key = "viewer_quick_panel_${currentItem.id}",
        onDismiss = onDismiss
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            val screenHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val collapsedHeightPx = with(density) { collapsedHeightDp.toPx() }
            val expandedHeightPx = (screenHeightPx * 0.62f).coerceAtLeast(collapsedHeightPx + with(density) { 120.dp.toPx() })
            val targetStartPx = if (initialExpanded) expandedHeightPx else collapsedHeightPx

            val sheetHeightPx = remember { Animatable(0f) }

            suspend fun animateHeight(targetPx: Float, closeAfter: Boolean = false) {
                val spec = if (theme.reduceMotion) {
                    tween<Float>(0)
                } else {
                    spring(
                        stiffness = Spring.StiffnessMediumLow,
                        dampingRatio = 0.84f
                    )
                }
                sheetHeightPx.animateTo(targetPx, spec)
                if (closeAfter) onDismiss()
            }

            LaunchedEffect(Unit) {
                animateHeight(targetStartPx)
            }

            LaunchedEffect(sheetHeightPx.value) {
                val frac = (sheetHeightPx.value / expandedHeightPx).coerceIn(0f, 1f)
                onProgressChange(frac)
            }

            DisposableEffect(Unit) {
                onDispose { onProgressChange(0f) }
            }

            val isExpanded by remember {
                derivedStateOf { sheetHeightPx.value > (collapsedHeightPx + expandedHeightPx) * 0.5f }
            }

            val scrimAlpha = ((sheetHeightPx.value / expandedHeightPx).coerceIn(0f, 1f)) * 0.45f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        scope.launch { animateHeight(0f, closeAfter = true) }
                    }
            )

            val sheetHeightDp = with(density) { sheetHeightPx.value.coerceAtLeast(0f).toDp() }
            val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(sheetHeightDp)
                    .clip(sheetShape)
                    .background(theme.surface)
                    .border(1.dp, theme.hairline, sheetShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .padding(horizontal = 20.dp)
            ) {
                // Drag handle + Header area (supports drag between Collapsed/Expanded/Dismiss or tap toggle)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(collapsedHeightPx, expandedHeightPx) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    scope.launch {
                                        val h = sheetHeightPx.value
                                        when {
                                            h < collapsedHeightPx * 0.62f -> animateHeight(0f, closeAfter = true)
                                            h < (collapsedHeightPx + expandedHeightPx) * 0.5f -> animateHeight(collapsedHeightPx)
                                            else -> animateHeight(expandedHeightPx)
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        animateHeight(if (isExpanded) expandedHeightPx else collapsedHeightPx)
                                    }
                                }
                            ) { _, dragAmount ->
                                scope.launch {
                                    sheetHeightPx.snapTo((sheetHeightPx.value - dragAmount).coerceIn(0f, expandedHeightPx * 1.04f))
                                }
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                haptics.tick()
                                scope.launch {
                                    animateHeight(if (isExpanded) collapsedHeightPx else expandedHeightPx)
                                }
                            }
                            .padding(top = 10.dp, bottom = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(40.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(theme.textTertiary.copy(alpha = 0.45f))
                        )
                    }

                    // Title row: "Quick actions" + item name
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (readOnlyTrashMode) "Trash actions" else "Quick actions",
                            style = UmbraTextStyles.TitleM,
                            color = theme.textPrimary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = currentItem.originalName,
                            style = UmbraTextStyles.Caption,
                            color = theme.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Three equal 72dp squircle buttons (radius 22dp, surfaceRaised, 28dp duotone icons)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (readOnlyTrashMode) {
                        QuickActionTile(
                            iconRes = UmbraIcons.ArrowCounterClockwise,
                            label = "Restore",
                            tint = theme.textPrimary,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_panel_restore_btn"),
                            onClick = {
                                haptics.confirm()
                                onRestoreTrash()
                                scope.launch { animateHeight(0f, closeAfter = true) }
                            }
                        )
                        QuickActionTile(
                            iconRes = UmbraIcons.Trash,
                            label = "Delete forever",
                            tint = UmbraColors.Destructive,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_panel_delete_forever_btn"),
                            onClick = {
                                haptics.bump()
                                onDelete()
                                scope.launch { animateHeight(0f, closeAfter = true) }
                            }
                        )
                    } else {
                        QuickActionTile(
                            iconRes = if (isFavorite) UmbraIcons.HeartFill else UmbraIcons.HeartDuotone,
                            label = if (isFavorite) "Favorited" else "Favorite",
                            tint = if (isFavorite) UmbraColors.Destructive else theme.textPrimary,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_panel_fav_btn"),
                            onClick = {
                                haptics.tick()
                                onToggleFavorite()
                            }
                        )
                        QuickActionTile(
                            iconRes = UmbraIcons.TagDuotone,
                            label = "Tag",
                            tint = theme.textPrimary,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_panel_tag_btn"),
                            onClick = {
                                haptics.tick()
                                scope.launch {
                                    animateHeight(0f, closeAfter = true)
                                    onOpenTags()
                                }
                            }
                        )
                        QuickActionTile(
                            iconRes = UmbraIcons.TrashDuotone,
                            label = "Delete",
                            tint = UmbraColors.Destructive,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_panel_delete_btn"),
                            onClick = {
                                haptics.bump()
                                onDelete()
                            }
                        )
                    }
                }

                // Expanded Neighbor Grid (about 60 items around current, loading more both ways)
                if (sheetHeightPx.value > collapsedHeightPx + with(density) { 48.dp.toPx() }) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Nearby",
                            style = UmbraTextStyles.BodyLSemiBold,
                            color = theme.textPrimary
                        )
                        Text(
                            text = "${FormatUtils.formatCount(items.size)} items",
                            style = UmbraTextStyles.NumeralsTabularM,
                            color = theme.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    var windowStart by remember(currentIndex, items.size) {
                        mutableIntStateOf((currentIndex - 30).coerceAtLeast(0))
                    }
                    var windowEnd by remember(currentIndex, items.size) {
                        mutableIntStateOf((currentIndex + 30).coerceAtMost(items.lastIndex))
                    }

                    val windowIndices = remember(windowStart, windowEnd, items.size) {
                        if (items.isEmpty()) emptyList()
                        else (windowStart.coerceIn(0, items.lastIndex)..windowEnd.coerceIn(0, items.lastIndex)).toList()
                    }
                    val gridState = rememberLazyGridState()

                    // Expand window cleanly in both directions as user scrolls
                    LaunchedEffect(gridState.firstVisibleItemIndex, gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index) {
                        if (gridState.firstVisibleItemIndex < 8 && windowStart > 0) {
                            val add = minOf(32, windowStart)
                            windowStart -= add
                        }
                        val lastVis = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                        if (lastVis > windowIndices.size - 12 && windowEnd < items.lastIndex) {
                            windowEnd = (windowEnd + 32).coerceAtMost(items.lastIndex)
                        }
                    }

                    // Center on the current item when expanding
                    var didAutoCenter by remember { mutableStateOf(false) }
                    LaunchedEffect(isExpanded, windowIndices.size) {
                        if (isExpanded && !didAutoCenter && windowIndices.isNotEmpty()) {
                            didAutoCenter = true
                            val localIdx = (currentIndex - windowStart).coerceIn(0, windowIndices.lastIndex)
                            val centeredIdx = (localIdx - 4).coerceAtLeast(0)
                            gridState.scrollToItem(centeredIdx)
                        }
                    }

                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(4),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = navBottom + 16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        items(windowIndices, key = { idx -> items[idx].id }) { idx ->
                            val neighbor = items[idx]
                            val isCurrent = idx == currentIndex
                            val tileShape = RoundedCornerShape(16.dp)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(tileShape)
                                    .background(theme.surfaceRaised)
                                    .then(
                                        if (isCurrent) {
                                            Modifier.border(2.dp, Color.White, tileShape)
                                        } else {
                                            Modifier.border(1.dp, Color.White.copy(alpha = 0.06f), tileShape)
                                        }
                                    )
                                    .clickable {
                                        haptics.tick()
                                        onSelectIndex(idx)
                                        scope.launch { animateHeight(0f, closeAfter = true) }
                                    }
                            ) {
                                Image(
                                    painter = rememberAsyncImagePainter(
                                        model = VaultThumbKey(item = neighbor, targetTierPx = 384, version = thumbVersion)
                                    ),
                                    contentDescription = neighbor.originalName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (neighbor.type == MediaType.VIDEO) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(4.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.65f))
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = FormatUtils.formatDuration(neighbor.duration),
                                            style = UmbraTextStyles.NumeralsBadge,
                                            color = Color.White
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

@Composable
private fun QuickActionTile(
    @DrawableRes iconRes: Int,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .height(72.dp)
            .clip(shape)
            .background(theme.surfaceRaised, shape)
            .border(1.dp, theme.hairline, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        PhIcon(
            resId = iconRes,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(28.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = UmbraTextStyles.Caption,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
