package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.vault.VaultThumbKey
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt

private val EmberAccent = Color(0xFFFF6B4A)

private data class DialLabelMarker(
    val index: Int,
    val text: String,
    val key: Int,
    val textLayout: TextLayoutResult
)

/**
 * Timeline Dial slider v6:
 * - Two-level navigation card: 32-bar overview strip + fisheye ruler with month/number labels + ‹ › buttons
 * - 100dp height (64dp compact on <700dp screens), 28dp radius, 92% surface + top highlight + 1dp gradient hairline
 * - Top 36x4dp grab handle (tap or drag up) opens the Quick panel
 * - Fixed 2dp ember center marker (#FF6B4A) growing 40dp -> 48dp on touch with soft 12dp ember glow (25% alpha)
 * - Smooth GPU Canvas draw phase with zero per-frame allocations or recompositions
 */
@Composable
fun DialSliderBar(
    totalCount: Int,
    currentIndex: Int,
    items: List<MediaItem>,
    onIndexSelected: (Int) -> Unit,
    onScrubbingChange: (Boolean) -> Unit,
    onOpenQuickGrid: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (totalCount <= 1) return

    val theme = LocalUmbraTheme.current
    val haptics = LocalUmbraHaptics.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val isCompact = configuration.screenHeightDp < 700
    val textMeasurer = rememberTextMeasurer()

    val currentIdxState by rememberUpdatedState(currentIndex)
    val currentTotalState by rememberUpdatedState(totalCount)
    val currentItemsState by rememberUpdatedState(items)
    val currentOnIndexSelected by rememberUpdatedState(onIndexSelected)
    val currentOnScrubbingChange by rememberUpdatedState(onScrubbingChange)
    val currentOnOpenQuickGrid by rememberUpdatedState(onOpenQuickGrid)

    val dialPos = remember { mutableFloatStateOf(currentIndex.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    var lastHapticTimeMs by remember { mutableLongStateOf(0L) }
    var lastReportedIdx by remember { mutableStateOf(currentIndex) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var stepJob by remember { mutableStateOf<Job?>(null) }

    // Detect sort order so date-sorted collections show month boundaries ("Oct", "Nov", "Jan 2027")
    // while non-date sorts (Name, Size, Type) show item number milestones every 50 or 100 items.
    val sortModeInfo = remember(items) {
        if (items.size < 2) {
            Triple(true, true, items) // isDateSorted, useDateTaken
        } else {
            val ascTaken = (0 until items.lastIndex).all { items[it].dateTaken <= items[it + 1].dateTaken }
            val descTaken = (0 until items.lastIndex).all { items[it].dateTaken >= items[it + 1].dateTaken }
            val descImported = (0 until items.lastIndex).all { items[it].dateImported >= items[it + 1].dateImported }
            val ascImported = (0 until items.lastIndex).all { items[it].dateImported <= items[it + 1].dateImported }
            when {
                ascTaken || descTaken -> Triple(true, true, items)
                descImported || ascImported -> Triple(true, false, items)
                else -> Triple(false, true, items)
            }
        }
    }
    val isDateSorted = sortModeInfo.first
    val useDateTaken = sortModeInfo.second

    val labelTextStyle = remember {
        TextStyle(
            fontFamily = SoraFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 13.sp
        )
    }

    val labelData = remember(items, isDateSorted, useDateTaken, isCompact) {
        if (isCompact) {
            emptyList<DialLabelMarker>() to emptyMap<Int, Int>()
        } else if (isDateSorted) {
            val markers = mutableListOf<DialLabelMarker>()
            val monthKeyByIndex = mutableMapOf<Int, Int>()
            val cal = Calendar.getInstance()
            val dfMonth = SimpleDateFormat("MMM", Locale.getDefault())
            val dfJanYear = SimpleDateFormat("MMM yyyy", Locale.getDefault())
            var lastMonthKey = Int.MIN_VALUE

            items.forEachIndexed { idx, itm ->
                cal.timeInMillis = if (useDateTaken) itm.dateTaken else itm.dateImported
                val month = cal.get(Calendar.MONTH)
                val year = cal.get(Calendar.YEAR)
                val mKey = year * 12 + month
                monthKeyByIndex[idx] = mKey
                if (mKey != lastMonthKey) {
                    lastMonthKey = mKey
                    val text = if (month == Calendar.JANUARY) {
                        dfJanYear.format(cal.time)
                    } else {
                        dfMonth.format(cal.time)
                    }
                    markers.add(
                        DialLabelMarker(
                            index = idx,
                            text = text,
                            key = mKey,
                            textLayout = textMeasurer.measure(text = text, style = labelTextStyle)
                        )
                    )
                }
            }
            markers to monthKeyByIndex
        } else {
            val step = if (items.size > 500) 100 else 50
            val markers = mutableListOf<DialLabelMarker>()
            for (idx in items.indices) {
                val oneBased = idx + 1
                if (oneBased == 1 || oneBased % step == 0) {
                    val label = FormatUtils.formatCount(oneBased)
                    markers.add(
                        DialLabelMarker(
                            index = idx,
                            text = label,
                            key = oneBased,
                            textLayout = textMeasurer.measure(text = label, style = labelTextStyle)
                        )
                    )
                }
            }
            markers to emptyMap()
        }
    }
    val labels = labelData.first
    val monthKeyByIndex = labelData.second
    val boundaryIndexSet = remember(labels) { labels.map { it.index }.toSet() }
    val currentLabelsState by rememberUpdatedState(labels)
    val currentMonthMapState by rememberUpdatedState(monthKeyByIndex)

    LaunchedEffect(currentIndex) {
        if (!isDragging && abs(dialPos.floatValue - currentIndex.toFloat()) > 0.01f) {
            settleJob?.cancel()
            settleJob = scope.launch {
                val anim = Animatable(dialPos.floatValue)
                anim.animateTo(
                    targetValue = currentIndex.toFloat(),
                    animationSpec = if (theme.reduceMotion) {
                        tween(0)
                    } else {
                        spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.88f)
                    }
                ) {
                    dialPos.floatValue = value
                }
            }
        }
        lastReportedIdx = currentIndex
    }

    fun emitStepHaptic(oldIdx: Int, newIdx: Int) {
        val now = System.currentTimeMillis()
        val monthMap = currentMonthMapState
        val crossedMonth = monthMap.isNotEmpty() && monthMap[oldIdx] != null && monthMap[newIdx] != null &&
            monthMap[oldIdx] != monthMap[newIdx]
        if (crossedMonth) {
            lastHapticTimeMs = now
            haptics.bump()
        } else if (now - lastHapticTimeMs >= 25L) {
            lastHapticTimeMs = now
            haptics.tick()
        }
    }

    fun applyDialPosition(rawPos: Float) {
        val maxIdx = (currentTotalState - 1).coerceAtLeast(0).toFloat()
        val clamped = rawPos.coerceIn(0f, maxIdx)
        dialPos.floatValue = clamped
        val snapped = clamped.roundToInt().coerceIn(0, (currentTotalState - 1).coerceAtLeast(0))
        if (snapped != lastReportedIdx) {
            val prev = lastReportedIdx
            lastReportedIdx = snapped
            emitStepHaptic(prev, snapped)
            currentOnIndexSelected(snapped)
        }
    }

    val cardScale by animateFloatAsState(
        targetValue = if (isDragging && !theme.reduceMotion) 1.02f else 1f,
        animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 110, easing = FastOutSlowInEasing),
        label = "dial_card_scale"
    )
    val markerHeightDp by animateDpAsState(
        targetValue = if (isDragging) 48.dp else 40.dp,
        animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 110, easing = FastOutSlowInEasing),
        label = "dial_marker_height"
    )
    val glowAlpha by animateFloatAsState(
        targetValue = when {
            theme.reduceMotion -> 0f
            isDragging -> 0.34f
            else -> 0.25f
        },
        animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 120),
        label = "dial_ember_glow"
    )

    val cardShape = RoundedCornerShape(28.dp)
    val borderBrush = remember(theme.isDark) {
        val base = if (theme.isDark) Color.White else Color.Black
        Brush.linearGradient(listOf(base.copy(alpha = 0.16f), base.copy(alpha = 0.04f)))
    }
    val cardFill = theme.surface.copy(alpha = 0.92f)
    val highlightBrush = remember(theme.isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (theme.isDark) 0.04f else 0.35f),
                Color.Transparent
            )
        )
    }
    val grabHandleColor = if (theme.isDark) Color.White.copy(alpha = 0.30f) else Color.Black.copy(alpha = 0.22f)
    val doneBarColor = if (theme.isDark) Color.White else theme.textPrimary
    val remainingBarColor = if (theme.isDark) Color(0xFF3A3A40) else Color(0xFFD2D2DC)

    val tickSpacingPx = with(density) { 10.dp.toPx() }
    val fastThresholdPxPerSec = with(density) { 600.dp.toPx() }
    val flingMinVelPxPerSec = with(density) { 240.dp.toPx() }
    val tapSlopPx = with(density) { 8.dp.toPx() }
    val labelTapRadiusPx = with(density) { 22.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (isCompact) 84.dp else 104.dp)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .clip(cardShape)
            .background(cardFill, cardShape)
            .background(highlightBrush, cardShape)
            .border(BorderStroke(1.dp, borderBrush), cardShape)
            .semantics(mergeDescendants = false) {
                contentDescription = "Photo ${currentIndex + 1} of $totalCount"
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = currentIndex.toFloat(),
                    range = 0f..(totalCount - 1).coerceAtLeast(1).toFloat(),
                    steps = (totalCount - 2).coerceAtLeast(0)
                )
                setProgress { target ->
                    val targetIdx = target.roundToInt().coerceIn(0, totalCount - 1)
                    if (targetIdx != currentIdxState) {
                        dialPos.floatValue = targetIdx.toFloat()
                        currentOnIndexSelected(targetIdx)
                        true
                    } else false
                }
            }
    ) {
        // Grab handle with generous invisible hit zone (tap OR swipe up opens Quick panel)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .width(96.dp)
                .height(16.dp)
                .semantics {
                    role = Role.Button
                    contentDescription = "Open quick panel"
                }
                .testTag("dial_quick_grid_btn")
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var triggered = false
                        var dragY = 0f
                        val dragThresholdPx = -with(density) { 10.dp.toPx() }
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (!triggered && abs(change.position.x - down.position.x) < tapSlopPx &&
                                    abs(change.position.y - down.position.y) < tapSlopPx
                                ) {
                                    haptics.tick()
                                    currentOnOpenQuickGrid()
                                }
                                break
                            }
                            dragY += change.positionChange().y
                            if (!triggered && dragY <= dragThresholdPx) {
                                triggered = true
                                haptics.tick()
                                currentOnOpenQuickGrid()
                                change.consume()
                            }
                        }
                    }
                },
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 5.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(grabHandleColor)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = if (isCompact) 14.dp else 16.dp,
                    bottom = if (isCompact) 5.dp else 7.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 32-bar Segmented Progress Strip (coarse scrub / jump)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(if (isCompact) 9.dp else 12.dp)
                    .pointerInput(totalCount) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            settleJob?.cancel()
                            isDragging = true
                            currentOnScrubbingChange(true)
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val startIdx = ((down.position.x / w).coerceIn(0f, 1f) * (currentTotalState - 1)).roundToInt()
                            applyDialPosition(startIdx.toFloat())
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    isDragging = false
                                    currentOnScrubbingChange(false)
                                    break
                                }
                                val idx = ((change.position.x / w).coerceIn(0f, 1f) * (currentTotalState - 1)).roundToInt()
                                applyDialPosition(idx.toFloat())
                                change.consume()
                            }
                        }
                    }
            ) {
                val count = 32
                val gapPx = 2.5.dp.toPx()
                val totalGap = gapPx * (count - 1)
                val barW = ((size.width - totalGap) / count).coerceAtLeast(2.dp.toPx())
                val barH = size.height
                val radius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())

                val curIdx = dialPos.floatValue.roundToInt().coerceIn(0, (totalCount - 1).coerceAtLeast(0))
                val activeBar = if (totalCount <= 1) 0 else ((curIdx.toFloat() / (totalCount - 1).coerceAtLeast(1).toFloat()) * (count - 1)).roundToInt().coerceIn(0, count - 1)

                for (b in 0 until count) {
                    val dist = (activeBar - b).coerceAtLeast(0)
                    val color = when {
                        b == activeBar -> EmberAccent
                        b < activeBar -> {
                            val fade = (1f - (dist * 0.015f)).coerceIn(0.65f, 1f)
                            doneBarColor.copy(alpha = fade)
                        }
                        else -> remainingBarColor.copy(alpha = 0.72f)
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(b * (barW + gapPx), 0f),
                        size = Size(barW, barH),
                        cornerRadius = radius
                    )
                }
            }

            // Ruler Dial Row with ‹ › buttons & fisheye ticks + labels
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isCompact) 48.dp else 56.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DialStepButton(
                    iconRes = UmbraIcons.CaretLeft,
                    contentDescription = "Previous photo",
                    enabled = currentIndex > 0,
                    onStep = {
                        val cur = dialPos.floatValue.roundToInt()
                        if (cur > 0) {
                            applyDialPosition((cur - 1).toFloat())
                        }
                    }
                )

                Spacer(modifier = Modifier.width(2.dp))

                // Interactive Ruler Canvas with labels, fisheye ticks, gradient mask & ember center marker
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(totalCount, isCompact) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val rulerW = size.width.toFloat()
                                val rulerH = size.height.toFloat()
                                var movedPastSlop = false
                                var totalAbsDx = 0f

                                settleJob?.cancel()
                                val tracker = VelocityTracker()
                                tracker.addPosition(down.uptimeMillis, down.position)
                                var prevTime = down.uptimeMillis
                                val labelBandMaxY = if (!isCompact) 20.dp.toPx() else 0f

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break

                                    if (!change.pressed) {
                                        if (!movedPastSlop && !isCompact && down.position.y <= labelBandMaxY) {
                                            // Check if user tapped a month/milestone label (44dp tap target centered on label)
                                            val centerX = rulerW / 2f
                                            val pos = dialPos.floatValue
                                            val tappedLabel = currentLabelsState.minByOrNull { marker ->
                                                val lx = centerX + (marker.index - pos) * tickSpacingPx
                                                abs(lx - down.position.x)
                                            }
                                            if (tappedLabel != null) {
                                                val lx = centerX + (tappedLabel.index - pos) * tickSpacingPx
                                                if (abs(lx - down.position.x) <= labelTapRadiusPx) {
                                                    haptics.tick()
                                                    settleJob = scope.launch {
                                                        val anim = Animatable(dialPos.floatValue)
                                                        anim.animateTo(
                                                            targetValue = tappedLabel.index.toFloat(),
                                                            animationSpec = if (theme.reduceMotion) tween(0) else spring(
                                                                stiffness = Spring.StiffnessMediumLow,
                                                                dampingRatio = 0.85f
                                                            )
                                                        ) {
                                                            applyDialPosition(value)
                                                        }
                                                    }
                                                    break
                                                }
                                            }
                                        }

                                        if (movedPastSlop) {
                                            val velX = tracker.calculateVelocity().x
                                            settleJob = scope.launch {
                                                val maxIdx = (currentTotalState - 1).coerceAtLeast(0).toFloat()
                                                if (abs(velX) > flingMinVelPxPerSec) {
                                                    val speedDp = abs(velX) / density.density
                                                    val maxMult = ceil(currentTotalState / 200.0).toInt().coerceAtLeast(1)
                                                    val mult = if (abs(velX) > fastThresholdPxPerSec && currentTotalState > 200) {
                                                        (speedDp / 600f).roundToInt().coerceIn(1, maxMult)
                                                    } else 1
                                                    val tickVel = (-velX / tickSpacingPx) * mult
                                                    val decayAnim = Animatable(dialPos.floatValue)
                                                    decayAnim.animateDecay(
                                                        initialVelocity = tickVel,
                                                        animationSpec = exponentialDecay(frictionMultiplier = 2.8f)
                                                    ) {
                                                        val clamped = value.coerceIn(0f, maxIdx)
                                                        applyDialPosition(clamped)
                                                        if (value <= 0f || value >= maxIdx) {
                                                            scope.launch { decayAnim.stop() }
                                                        }
                                                    }
                                                }
                                                val targetIdx = dialPos.floatValue.roundToInt()
                                                    .coerceIn(0, (currentTotalState - 1).coerceAtLeast(0))
                                                val snapAnim = Animatable(dialPos.floatValue)
                                                snapAnim.animateTo(
                                                    targetValue = targetIdx.toFloat(),
                                                    animationSpec = if (theme.reduceMotion) tween(0) else spring(
                                                        stiffness = Spring.StiffnessMediumLow,
                                                        dampingRatio = 0.85f
                                                    )
                                                ) {
                                                    applyDialPosition(value)
                                                }
                                                isDragging = false
                                                currentOnScrubbingChange(false)
                                            }
                                        } else if (isDragging) {
                                            isDragging = false
                                            currentOnScrubbingChange(false)
                                        }
                                        break
                                    }

                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    val dx = change.positionChange().x
                                    val dtSec = ((change.uptimeMillis - prevTime).coerceAtLeast(1L)) / 1000f
                                    prevTime = change.uptimeMillis
                                    totalAbsDx += abs(dx)

                                    if (!movedPastSlop && totalAbsDx > tapSlopPx) {
                                        movedPastSlop = true
                                        isDragging = true
                                        currentOnScrubbingChange(true)
                                    }

                                    if (movedPastSlop && abs(dx) > 0.05f) {
                                        val instVelPx = abs(dx) / dtSec
                                        val maxMult = ceil(currentTotalState / 200.0).toInt().coerceAtLeast(1)
                                        val mult = if (instVelPx > fastThresholdPxPerSec && currentTotalState > 200) {
                                            ((instVelPx / fastThresholdPxPerSec).roundToInt()).coerceIn(1, maxMult)
                                        } else 1
                                        val deltaTicks = (-dx / tickSpacingPx) * mult
                                        applyDialPosition(dialPos.floatValue + deltaTicks)
                                        change.consume()
                                    } else if (rulerH > 0f && abs(change.position.x - down.position.x) > tapSlopPx) {
                                        change.consume()
                                    }
                                }
                            }
                        }
                ) {
                    val tickColor = if (theme.isDark) Color.White else theme.textPrimary
                    val labelDefaultColor = theme.textTertiary
                    val labelActiveColor = theme.textPrimary

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    ) {
                        val centerX = size.width / 2f
                        val labelBandH = if (isCompact) 0f else 15.dp.toPx()
                        val trackCenterY = labelBandH + (size.height - labelBandH) / 2f
                        val tickW = 1.5.dp.toPx()
                        val minTickH = 10.dp.toPx()
                        val maxTickH = if (isCompact) 30.dp.toPx() else 34.dp.toPx()
                        val centerMarkerW = 2.dp.toPx()
                        val centerMarkerH = markerHeightDp.toPx().coerceAtMost(size.height)

                        val pos = dialPos.floatValue
                        val halfVisibleTicks = ceil((size.width / 2f) / tickSpacingPx).toInt() + 3
                        val minTick = maxOf(0, floor(pos).toInt() - halfVisibleTicks)
                        val maxTick = minOf((totalCount - 1).coerceAtLeast(0), ceil(pos).toInt() + halfVisibleTicks)
                        val maxDist = (size.width / 2f).coerceAtLeast(1f)

                        // Smooth cosine fisheye curve for tick height & brightness
                        for (i in minTick..maxTick) {
                            val x = centerX + (i - pos) * tickSpacingPx
                            if (x < -tickW || x > size.width + tickW) continue

                            val normDist = (abs(x - centerX) / maxDist).coerceIn(0f, 1f)
                            val curve = ((1.0 + cos(normDist * Math.PI)) * 0.5).toFloat()

                            val isMilestone = !isCompact && boundaryIndexSet.contains(i)
                            val isFifth = i % 5 == 0
                            val baseBoost = when {
                                isMilestone -> 6.dp.toPx()
                                isFifth -> 3.dp.toPx()
                                else -> 0f
                            }
                            val h = (minTickH + baseBoost + (maxTickH - minTickH) * curve).coerceAtMost(size.height - labelBandH)
                            val alpha = (0.20f + 0.80f * curve + if (isFifth || isMilestone) 0.08f else 0f).coerceIn(0.20f, 1f)

                            drawRoundRect(
                                color = tickColor.copy(alpha = alpha),
                                topLeft = Offset(x - tickW / 2f, trackCenterY - h / 2f),
                                size = Size(tickW, h),
                                cornerRadius = CornerRadius(tickW / 2f, tickW / 2f)
                            )
                        }

                        // Month / Item Number Labels placed above ticks
                        if (!isCompact && labels.isNotEmpty()) {
                            val nearestMarker = labels.minByOrNull { abs(it.index - pos) }
                            var lastDrawnRightPx = Float.NEGATIVE_INFINITY
                            val minLabelGapPx = 10.dp.toPx()

                            for (marker in labels) {
                                if (marker.index < minTick - 4 || marker.index > maxTick + 4) continue
                                val x = centerX + (marker.index - pos) * tickSpacingPx
                                val textW = marker.textLayout.size.width.toFloat()
                                val leftPx = x - textW / 2f
                                if (leftPx < lastDrawnRightPx + minLabelGapPx) continue
                                if (leftPx + textW < 0f || leftPx > size.width) continue

                                val isNearest = nearestMarker?.key == marker.key && abs(marker.index - pos) < 12f
                                val labelColor = if (isNearest) labelActiveColor else labelDefaultColor
                                drawText(
                                    textLayoutResult = marker.textLayout,
                                    color = labelColor,
                                    topLeft = Offset(leftPx, 0f)
                                )
                                lastDrawnRightPx = leftPx + textW
                            }
                        }

                        // Soft horizontal gradient fade mask on left & right ends
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0.0f to Color.Transparent,
                                0.14f to Color.Black,
                                0.86f to Color.Black,
                                1.0f to Color.Transparent
                            ),
                            blendMode = BlendMode.DstIn
                        )

                        // Soft 12dp ember glow (25% opacity) behind the center needle (drawn post-mask so center never dims)
                        if (glowAlpha > 0.01f) {
                            val glowHalfW = 6.dp.toPx()
                            val markerTop = (trackCenterY - centerMarkerH / 2f).coerceAtLeast(2.dp.toPx())
                            drawRoundRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        EmberAccent.copy(alpha = glowAlpha),
                                        Color.Transparent
                                    ),
                                    startX = centerX - glowHalfW,
                                    endX = centerX + glowHalfW
                                ),
                                topLeft = Offset(centerX - glowHalfW, markerTop),
                                size = Size(glowHalfW * 2f, centerMarkerH.coerceAtMost(size.height - markerTop)),
                                cornerRadius = CornerRadius(glowHalfW, glowHalfW)
                            )
                        }

                        // Fixed ember center marker (2dp wide, 40dp -> 48dp on drag, rounded top cap)
                        val markerTop = (trackCenterY - centerMarkerH / 2f).coerceAtLeast(2.dp.toPx())
                        val markerDrawnH = centerMarkerH.coerceAtMost(size.height - markerTop)
                        drawRoundRect(
                            color = EmberAccent,
                            topLeft = Offset(centerX - centerMarkerW / 2f, markerTop),
                            size = Size(centerMarkerW, markerDrawnH),
                            cornerRadius = CornerRadius(centerMarkerW / 2f, centerMarkerW / 2f)
                        )
                        drawCircle(
                            color = EmberAccent,
                            radius = 2.dp.toPx(),
                            center = Offset(centerX, markerTop + 1.dp.toPx())
                        )
                    }
                }

                Spacer(modifier = Modifier.width(2.dp))

                DialStepButton(
                    iconRes = UmbraIcons.CaretRight,
                    contentDescription = "Next photo",
                    enabled = currentIndex < totalCount - 1,
                    onStep = {
                        val cur = dialPos.floatValue.roundToInt()
                        if (cur < currentTotalState - 1) {
                            applyDialPosition((cur + 1).toFloat())
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun DialStepButton(
    iconRes: Int,
    contentDescription: String,
    enabled: Boolean,
    onStep: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    val scope = rememberCoroutineScope()
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnStep by rememberUpdatedState(onStep)
    var isPressed by remember { mutableStateOf(false) }

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && currentEnabled && !theme.reduceMotion) 0.90f else 1f,
        animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 80),
        label = "dial_step_scale"
    )

    Box(
        modifier = Modifier
            .size(48.dp)
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!currentEnabled) return@awaitEachGesture
                    isPressed = true
                    currentOnStep()
                    val repeatJob = scope.launch {
                        val holdStart = System.currentTimeMillis()
                        delay(380L)
                        while (isActive && currentEnabled) {
                            currentOnStep()
                            val elapsed = System.currentTimeMillis() - holdStart
                            delay(if (elapsed >= 1500L) 40L else 120L)
                        }
                    }
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) break
                    }
                    repeatJob.cancel()
                    isPressed = false
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                    alpha = if (enabled) 1f else 0.30f
                }
                .clip(CircleShape)
                .background(theme.surfaceRaised, CircleShape)
                .border(1.dp, theme.hairline, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            PhIcon(
                resId = iconRes,
                contentDescription = null,
                tint = theme.textPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Floating preview bubble rendered centered 12dp above the dial slider while dragging (§1.5).
 */
@Composable
fun DialPreviewBubble(
    visible: Boolean,
    item: MediaItem,
    index: Int,
    totalCount: Int,
    thumbVersion: Int = 0,
    modifier: Modifier = Modifier
) {
    val theme = LocalUmbraTheme.current
    val context = androidx.compose.ui.platform.LocalContext.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (theme.reduceMotion) 0 else 100, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(if (theme.reduceMotion) 0 else 100, easing = FastOutSlowInEasing)),
        modifier = modifier
    ) {
        AppSurface(
            shape = RoundedCornerShape(22.dp),
            tone = AppSurfaceTone.OPAQUE_SHEET,
            modifier = Modifier.widthIn(min = 196.dp, max = 280.dp)
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val previewReq = remember(item.id, thumbVersion, context) {
                    ImageRequest.Builder(context)
                        .data(VaultThumbKey(item = item, targetTierPx = 768, version = thumbVersion))
                        .bitmapConfig(Bitmap.Config.ARGB_8888)
                        .precision(Precision.EXACT)
                        .crossfade(false)
                        .build()
                }
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(theme.surfaceRaised)
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                ) {
                    Image(
                        painter = rememberAsyncImagePainter(model = previewReq),
                        contentDescription = item.originalName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (item.type == MediaType.VIDEO) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.70f))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            PhIcon(
                                resId = UmbraIcons.Play,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier.padding(end = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "${FormatUtils.formatCount(index + 1)} / ${FormatUtils.formatCount(totalCount)}",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        color = theme.textPrimary
                    )
                    Text(
                        text = item.originalName,
                        style = UmbraTextStyles.Caption,
                        color = theme.textPrimary.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = FormatUtils.formatFullDate(item.dateTaken),
                        style = UmbraTextStyles.Caption,
                        color = theme.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
