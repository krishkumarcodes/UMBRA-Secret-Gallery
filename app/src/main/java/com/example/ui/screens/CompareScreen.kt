package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.MediaItem
import com.example.data.vault.VaultStorageManager
import com.example.ui.components.FormatUtils
import com.example.ui.components.GlassCircleButton
import com.example.ui.components.GlassSurface
import com.example.ui.components.LocalUmbraHaptics
import com.example.ui.components.PhIcon
import com.example.ui.components.UmbraIcons
import com.example.ui.components.ZoomableImage
import com.example.ui.components.rememberZoomableTransformState
import com.example.ui.theme.InstrumentSerifFamily
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.SoraFontFamily
import kotlin.math.roundToInt

private enum class CompareLayoutMode {
    SIDE_BY_SIDE,
    REVEAL_SLIDER
}

/**
 * Full-screen two-photo comparison viewer (§11):
 * - Side by side (auto L/R for portrait first photo, T/B for landscape)
 * - Reveal slider with draggable divider handle
 * - Linked zoom/pan/double-tap ON by default with top-right link toggle
 * - Bottom compact Sora metadata chips + centered Swap button
 */
@Composable
fun CompareScreen(
    initialItemA: MediaItem,
    initialItemB: MediaItem,
    storage: VaultStorageManager,
    thumbVersion: Int = 0,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val theme = LocalUmbraTheme.current
    val haptics = LocalUmbraHaptics.current
    val density = LocalDensity.current

    var itemA by remember(initialItemA.id, initialItemB.id) { mutableStateOf(initialItemA) }
    var itemB by remember(initialItemA.id, initialItemB.id) { mutableStateOf(initialItemB) }
    var mode by remember { mutableStateOf(CompareLayoutMode.SIDE_BY_SIDE) }
    var linkedZoom by remember { mutableStateOf(true) }
    var splitFraction by remember { mutableFloatStateOf(0.5f) }

    val sharedZoom = rememberZoomableTransformState("compare_linked")
    val zoomA = rememberZoomableTransformState("compare_a")
    val zoomB = rememberZoomableTransformState("compare_b")

    val effectiveZoomA = if (linkedZoom || mode == CompareLayoutMode.REVEAL_SLIDER) sharedZoom else zoomA
    val effectiveZoomB = if (linkedZoom || mode == CompareLayoutMode.REVEAL_SLIDER) sharedZoom else zoomB

    val cfg = LocalConfiguration.current
    val isLandscapeScreen = cfg.screenWidthDp > cfg.screenHeightDp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top bar: Back button, centered Instrument Serif "Compare", segmented toggle + link toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            GlassCircleButton(
                iconRes = UmbraIcons.CaretLeft,
                contentDescription = "Back",
                tint = Color.White,
                overPhoto = true,
                onClick = onBack
            )

            Text(
                text = "Compare",
                fontFamily = InstrumentSerifFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 28.sp,
                lineHeight = 32.sp,
                color = Color.White,
                maxLines = 1
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Segmented Side-by-side / Reveal slider toggle
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF18181C), CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        .padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SegmentedModeButton(
                        iconRes = UmbraIcons.SplitHorizontal,
                        contentDescription = "Side by side",
                        selected = mode == CompareLayoutMode.SIDE_BY_SIDE,
                        testTag = "compare_mode_side_by_side",
                        onClick = {
                            haptics.tick()
                            mode = CompareLayoutMode.SIDE_BY_SIDE
                        }
                    )
                    SegmentedModeButton(
                        iconRes = UmbraIcons.ArrowsLeftRight,
                        contentDescription = "Reveal slider",
                        selected = mode == CompareLayoutMode.REVEAL_SLIDER,
                        testTag = "compare_mode_reveal",
                        onClick = {
                            haptics.tick()
                            mode = CompareLayoutMode.REVEAL_SLIDER
                        }
                    )
                }

                // Link / Unlink zoom toggle
                GlassCircleButton(
                    iconRes = if (linkedZoom) UmbraIcons.Link else UmbraIcons.LinkBreak,
                    contentDescription = if (linkedZoom) "Unlink zoom" else "Link zoom",
                    tint = if (linkedZoom) Color.White else Color.White.copy(alpha = 0.55f),
                    overPhoto = true,
                    modifier = Modifier.testTag("compare_link_btn"),
                    onClick = {
                        haptics.tick()
                        val next = !linkedZoom
                        if (!next) {
                            zoomA.scale = sharedZoom.scale
                            zoomA.offsetX = sharedZoom.offsetX
                            zoomA.offsetY = sharedZoom.offsetY
                            zoomB.scale = sharedZoom.scale
                            zoomB.offsetX = sharedZoom.offsetX
                            zoomB.offsetY = sharedZoom.offsetY
                        } else {
                            sharedZoom.scale = zoomA.scale
                            sharedZoom.offsetX = zoomA.offsetX
                            sharedZoom.offsetY = zoomA.offsetY
                        }
                        linkedZoom = next
                    }
                )
            }
        }

        // Main Comparison Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            if (mode == CompareLayoutMode.SIDE_BY_SIDE) {
                val portraitFirst = itemA.height > itemA.width && itemA.width > 0 && itemA.height > 0
                if (portraitFirst || isLandscapeScreen) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ComparePanel(
                            item = itemA,
                            label = "A",
                            zoomState = effectiveZoomA,
                            storage = storage,
                            thumbVersion = thumbVersion,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        ComparePanel(
                            item = itemB,
                            label = "B",
                            zoomState = effectiveZoomB,
                            storage = storage,
                            thumbVersion = thumbVersion,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ComparePanel(
                            item = itemA,
                            label = "A",
                            zoomState = effectiveZoomA,
                            storage = storage,
                            thumbVersion = thumbVersion,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                        ComparePanel(
                            item = itemB,
                            label = "B",
                            zoomState = effectiveZoomB,
                            storage = storage,
                            thumbVersion = thumbVersion,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }
                }
            } else {
                // Reveal Slider Mode
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black)
                ) {
                    val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    val dividerX = widthPx * splitFraction
                    val revealShape = remember(splitFraction) {
                        GenericShape { size, _ ->
                            addRect(Rect(0f, 0f, size.width * splitFraction, size.height))
                        }
                    }

                    // Bottom image B (right half visible)
                    ZoomableImage(
                        item = itemB,
                        thumbVersion = thumbVersion,
                        storage = storage,
                        isSettled = true,
                        state = sharedZoom,
                        verticalGesturesEnabled = false,
                        edgeHandoffEnabled = false,
                        deferFullResUntilSettledOrZoomed = false,
                        enableTapAndDoubleTap = true,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Top image A clipped left of divider
                    ZoomableImage(
                        item = itemA,
                        thumbVersion = thumbVersion,
                        storage = storage,
                        isSettled = true,
                        state = sharedZoom,
                        verticalGesturesEnabled = false,
                        edgeHandoffEnabled = false,
                        deferFullResUntilSettledOrZoomed = false,
                        enableTapAndDoubleTap = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(revealShape)
                    )

                    val chipAlphaA by animateFloatAsState(
                        targetValue = if (splitFraction < 0.14f) 0.25f else 1f,
                        animationSpec = tween(120),
                        label = "chip_a_alpha"
                    )
                    val chipAlphaB by animateFloatAsState(
                        targetValue = if (splitFraction > 0.86f) 0.25f else 1f,
                        animationSpec = tween(120),
                        label = "chip_b_alpha"
                    )

                    CompareLabelChip(
                        label = "A",
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                            .graphicsLayer { alpha = chipAlphaA }
                    )
                    CompareLabelChip(
                        label = "B",
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .graphicsLayer { alpha = chipAlphaB }
                    )

                    // Draggable divider line + 36->42dp animated grip handle (48dp touch width)
                    var isDraggingDivider by remember { mutableStateOf(false) }
                    val gripSize by animateDpAsState(
                        targetValue = if (isDraggingDivider) 42.dp else 36.dp,
                        animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 100),
                        label = "compare_grip_size"
                    )
                    val touchHalfPx = with(density) { 24.dp.toPx() }
                    Box(
                        modifier = Modifier
                            .offset { IntOffset((dividerX - touchHalfPx).roundToInt(), 0) }
                            .width(48.dp)
                            .fillMaxHeight()
                            .pointerInput(widthPx) {
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        isDraggingDivider = true
                                        haptics.tick()
                                    },
                                    onDragEnd = { isDraggingDivider = false },
                                    onDragCancel = { isDraggingDivider = false }
                                ) { change, dragAmount ->
                                    change.consume()
                                    splitFraction = (splitFraction + dragAmount / widthPx).coerceIn(0.06f, 0.94f)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(if (isDraggingDivider) 2.5.dp else 2.dp)
                                .fillMaxHeight()
                                .background(Color.White.copy(alpha = if (isDraggingDivider) 1f else 0.9f))
                        )
                        if (isDraggingDivider) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.22f))
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(gripSize)
                                .clip(CircleShape)
                                .background(Color.White, CircleShape)
                                .border(BorderStroke(1.dp, Color.Black.copy(alpha = 0.25f)), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            PhIcon(
                                resId = UmbraIcons.ArrowsLeftRight,
                                contentDescription = "Drag compare divider",
                                tint = Color(0xFF0A0A0C),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom Metadata Info Row + Swap Button (§11)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CompareMetaChip(
                tag = "A",
                item = itemA,
                modifier = Modifier.weight(1f)
            )

            GlassCircleButton(
                iconRes = UmbraIcons.Swap,
                contentDescription = "Swap photos",
                tint = Color.White,
                overPhoto = true,
                modifier = Modifier.testTag("compare_swap_btn"),
                onClick = {
                    haptics.tick()
                    val prevA = itemA
                    itemA = itemB
                    itemB = prevA
                    if (!linkedZoom) {
                        val s = zoomA.scale; val x = zoomA.offsetX; val y = zoomA.offsetY
                        zoomA.scale = zoomB.scale; zoomA.offsetX = zoomB.offsetX; zoomA.offsetY = zoomB.offsetY
                        zoomB.scale = s; zoomB.offsetX = x; zoomB.offsetY = y
                    }
                }
            )

            CompareMetaChip(
                tag = "B",
                item = itemB,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ComparePanel(
    item: MediaItem,
    label: String,
    zoomState: com.example.ui.components.ZoomableTransformState,
    storage: VaultStorageManager,
    thumbVersion: Int,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0D0D10))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
    ) {
        ZoomableImage(
            item = item,
            thumbVersion = thumbVersion,
            storage = storage,
            isSettled = true,
            state = zoomState,
            verticalGesturesEnabled = false,
            edgeHandoffEnabled = false,
            deferFullResUntilSettledOrZoomed = false,
            enableTapAndDoubleTap = true,
            modifier = Modifier.fillMaxSize()
        )
        CompareLabelChip(
            label = label,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        )
    }
}

@Composable
private fun CompareLabelChip(
    label: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF131316).copy(alpha = 0.90f), RoundedCornerShape(10.dp))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            fontFamily = SoraFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            style = TextStyle(fontFeatureSettings = "tnum"),
            color = Color.White
        )
    }
}

@Composable
private fun CompareMetaChip(
    tag: String,
    item: MediaItem,
    modifier: Modifier = Modifier
) {
    val dateShort = remember(item.dateTaken) {
        FormatUtils.formatShortDateComma(item.dateTaken)
    }
    val resText = if (item.width > 0 && item.height > 0) "${item.width}×${item.height}" else "—"
    GlassSurface(
        shape = RoundedCornerShape(16.dp),
        overPhoto = true,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "$tag · $resText",
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${FormatUtils.formatBytes(item.size)} · $dateShort",
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SegmentedModeButton(
    iconRes: Int,
    contentDescription: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(width = 44.dp, height = 38.dp)
            .clip(CircleShape)
            .background(if (selected) Color.White else Color.Transparent, CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        PhIcon(
            resId = iconRes,
            contentDescription = contentDescription,
            tint = if (selected) Color(0xFF0A0A0C) else Color.White.copy(alpha = 0.72f),
            modifier = Modifier.size(18.dp)
        )
    }
}
