package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.example.data.db.MediaItem
import com.example.data.vault.VaultThumbKey
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Precision horizontal tick-dial scrubber for rapid photo navigation (§6):
 * - 56dp height, radius 20dp, surface 92%, gradient hairline border, zero shadow/blur
 * - Left 40dp squircle button (`SquaresFourDuotone`) opens the Quick panel / pull-up grid
 * - 1.5dp wide ticks spaced 12dp apart (14dp normal @28%, 20dp every 5th @60%), faded at edges
 * - Fixed 2dp x 28dp center needle with rounded top cap
 * - Adaptive stepping above ~600dp/s, fling deceleration + exact snap spring, 25ms rate-limited haptic ticks
 */
@Composable
fun DialSliderBar(
    totalCount: Int,
    currentIndex: Int,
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

    val currentIdxState by rememberUpdatedState(currentIndex)
    val currentTotalState by rememberUpdatedState(totalCount)
    val currentOnIndexSelected by rememberUpdatedState(onIndexSelected)
    val currentOnScrubbingChange by rememberUpdatedState(onScrubbingChange)

    val dialPos = remember { mutableFloatStateOf(currentIndex.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    var lastHapticTimeMs by remember { mutableLongStateOf(0L) }
    var lastReportedIdx by remember { mutableStateOf(currentIndex) }
    var settleJob by remember { mutableStateOf<Job?>(null) }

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

    fun emitHapticTickIfDue() {
        val now = System.currentTimeMillis()
        if (now - lastHapticTimeMs >= 25L) {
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
            lastReportedIdx = snapped
            emitHapticTickIfDue()
            currentOnIndexSelected(snapped)
        }
    }

    val barShape = RoundedCornerShape(20.dp)
    val borderBrush = remember(theme.isDark) {
        val base = if (theme.isDark) Color.White else Color.Black
        Brush.linearGradient(listOf(base.copy(alpha = 0.14f), base.copy(alpha = 0.04f)))
    }
    val fill = theme.surface.copy(alpha = 0.92f)
    val tickColor = if (theme.isDark) Color.White else theme.textPrimary
    val tickSpacingPx = with(density) { 12.dp.toPx() }
    val fastThresholdPxPerSec = with(density) { 600.dp.toPx() }
    val flingMinVelPxPerSec = with(density) { 240.dp.toPx() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(barShape)
            .background(fill, barShape)
            .border(BorderStroke(1.dp, borderBrush), barShape)
            .padding(horizontal = 8.dp)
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
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left 40dp squircle quick-grid button
        val gridBtnShape = RoundedCornerShape(14.dp)
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(gridBtnShape)
                .background(theme.surfaceRaised, gridBtnShape)
                .border(1.dp, theme.hairline, gridBtnShape)
                .clickable(onClick = {
                    haptics.tick()
                    onOpenQuickGrid()
                })
                .testTag("dial_quick_grid_btn"),
            contentAlignment = Alignment.Center
        ) {
            PhIcon(
                resId = UmbraIcons.SquaresFourDuotone,
                contentDescription = "Open pull-up grid",
                tint = theme.textPrimary,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Tick track + fixed center needle
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .pointerInput(totalCount) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        settleJob?.cancel()
                        isDragging = true
                        currentOnScrubbingChange(true)
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var prevTime = down.uptimeMillis

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                val velX = tracker.calculateVelocity().x
                                settleJob = scope.launch {
                                    val maxIdx = (currentTotalState - 1).coerceAtLeast(0).toFloat()
                                    if (abs(velX) > flingMinVelPxPerSec) {
                                        val speedDp = abs(velX) / density.density
                                        val maxMult = ceil(currentTotalState / 200.0).toInt().coerceAtLeast(1)
                                        val mult = if (abs(velX) > fastThresholdPxPerSec) {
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
                                    // Snap cleanly to nearest integer photo
                                    val targetIdx = dialPos.floatValue.roundToInt().coerceIn(0, (currentTotalState - 1).coerceAtLeast(0))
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
                                break
                            }

                            tracker.addPosition(change.uptimeMillis, change.position)
                            val dx = change.positionChange().x
                            val dtSec = ((change.uptimeMillis - prevTime).coerceAtLeast(1L)) / 1000f
                            prevTime = change.uptimeMillis
                            if (abs(dx) > 0.05f) {
                                val instVelPx = abs(dx) / dtSec
                                val maxMult = ceil(currentTotalState / 200.0).toInt().coerceAtLeast(1)
                                val mult = if (instVelPx > fastThresholdPxPerSec && currentTotalState > 200) {
                                    ((instVelPx / fastThresholdPxPerSec).roundToInt()).coerceIn(1, maxMult)
                                } else 1
                                val deltaTicks = (-dx / tickSpacingPx) * mult
                                applyDialPosition(dialPos.floatValue + deltaTicks)
                                change.consume()
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            ) {
                val centerX = size.width / 2f
                val centerY = size.height / 2f
                val tickW = 1.5.dp.toPx()
                val shortH = 14.dp.toPx()
                val tallH = 20.dp.toPx()
                val needleW = 2.dp.toPx()
                val needleH = 28.dp.toPx()

                val pos = dialPos.floatValue
                val halfVisibleTicks = ceil((size.width / 2f) / tickSpacingPx).toInt() + 2
                val minTick = maxOf(0, floor(pos).toInt() - halfVisibleTicks)
                val maxTick = minOf((totalCount - 1).coerceAtLeast(0), ceil(pos).toInt() + halfVisibleTicks)

                for (i in minTick..maxTick) {
                    val x = centerX + (i - pos) * tickSpacingPx
                    if (x < -tickW || x > size.width + tickW) continue
                    val isFifth = i % 5 == 0
                    val h = if (isFifth) tallH else shortH
                    val alpha = if (isFifth) 0.60f else 0.28f
                    drawRect(
                        color = tickColor.copy(alpha = alpha),
                        topLeft = Offset(x - tickW / 2f, centerY - h / 2f),
                        size = Size(tickW, h)
                    )
                }

                // Soft gradient edge fade mask on the ticks
                drawRect(
                    brush = Brush.horizontalGradient(
                        0.0f to Color.Transparent,
                        0.15f to Color.Black,
                        0.85f to Color.Black,
                        1.0f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )

                // Fixed solid needle (2dp wide x 28dp tall) with rounded top cap
                drawRoundRect(
                    color = tickColor,
                    topLeft = Offset(centerX - needleW / 2f, centerY - needleH / 2f),
                    size = Size(needleW, needleH),
                    cornerRadius = CornerRadius(needleW / 2f, needleW / 2f)
                )
            }
        }
    }
}

/**
 * Floating preview bubble rendered centered 12dp above the dial slider while dragging (§6).
 * Uses the cached 160/384px thumbnail tier, Sora 14sp counter, and Caption date.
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
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (theme.reduceMotion) 0 else 100, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(if (theme.reduceMotion) 0 else 100, easing = FastOutSlowInEasing)),
        modifier = modifier
    ) {
        AppSurface(
            shape = RoundedCornerShape(22.dp),
            tone = AppSurfaceTone.OPAQUE_SHEET
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = rememberAsyncImagePainter(
                        model = VaultThumbKey(item = item, targetTierPx = 384, version = thumbVersion)
                    ),
                    contentDescription = item.originalName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(theme.surfaceRaised)
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                )
                Column(
                    modifier = Modifier.padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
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
                        text = FormatUtils.formatFullDate(item.dateTaken),
                        style = UmbraTextStyles.Caption,
                        color = theme.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
