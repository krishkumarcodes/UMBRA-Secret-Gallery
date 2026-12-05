package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.vault.VaultThumbKey
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraTextStyles
import kotlin.math.hypot

@Stable
class GridPeekState {
    var activeItem by mutableStateOf<MediaItem?>(null)
    var dragDeltaY by mutableFloatStateOf(0f)
    var slideOpenReady by mutableStateOf(false)

    fun dismiss() {
        activeItem = null
        dragDeltaY = 0f
        slideOpenReady = false
    }
}

@Composable
fun rememberGridPeekState(): GridPeekState = remember { GridPeekState() }

/**
 * Unified grid tile touch handler:
 * - Outside selection mode: tap opens item; pressing & holding 300ms (without moving past touch slop)
 *   triggers [GridPeekState] with [UmbraHaptics.bump]; releasing dismisses peek, OR sliding up >= 60dp
 *   while holding and releasing opens the full viewer on that item.
 * - Inside selection mode: tap toggles selection; long-press calls [onSelectionLongPress] if supplied.
 */
@Composable
fun Modifier.gridPeekGesture(
    item: MediaItem,
    peekEnabled: Boolean,
    selectionMode: Boolean,
    peekState: GridPeekState,
    onTap: () -> Unit,
    onOpenViewer: (MediaItem) -> Unit,
    onSelectionLongPress: (() -> Unit)? = null
): Modifier {
    val haptics = LocalUmbraHaptics.current
    val density = LocalDensity.current
    val openThresholdPx = remember(density) { with(density) { 60.dp.toPx() } }
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnOpenViewer by rememberUpdatedState(onOpenViewer)
    val currentOnSelLong by rememberUpdatedState(onSelectionLongPress)
    val currentItem by rememberUpdatedState(item)

    return this.pointerInput(item.id, peekEnabled, selectionMode) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val startPos = down.position
            var peeking = false
            var movedPastSlop = false

            if (!selectionMode && peekEnabled) {
                var releasedEarly = false
                try {
                    withTimeout(300L) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                // Released before 300ms: treat as tap if didn't scroll
                                releasedEarly = true
                                break
                            }
                            val dist = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                            if (dist > touchSlop) {
                                movedPastSlop = true
                                break
                            }
                        }
                    }
                    if (releasedEarly) {
                        if (!movedPastSlop) currentOnTap()
                        return@awaitEachGesture
                    }
                    // If user scrolled before 300ms, let parent grid scroll naturally
                    if (movedPastSlop) return@awaitEachGesture
                } catch (_: PointerEventTimeoutCancellationException) {
                    // 300ms elapsed without moving past slop -> Activate Peek!
                    peeking = true
                    haptics.bump()
                    peekState.activeItem = currentItem
                    peekState.dragDeltaY = 0f
                    peekState.slideOpenReady = false
                }

                if (peeking) {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.pressed) {
                            change.consume()
                            val dy = change.position.y - startPos.y
                            peekState.dragDeltaY = dy
                            val nowReady = dy <= -openThresholdPx
                            if (nowReady != peekState.slideOpenReady) {
                                peekState.slideOpenReady = nowReady
                                if (nowReady) haptics.tick()
                            }
                        } else {
                            val shouldOpen = peekState.slideOpenReady
                            val target = currentItem
                            peekState.dismiss()
                            if (shouldOpen) {
                                haptics.confirm()
                                currentOnOpenViewer(target)
                            }
                            return@awaitEachGesture
                        }
                    }
                    peekState.dismiss()
                }
            } else {
                // Selection mode OR peek disabled -> regular tap + optional selection long press
                var triggeredLong = false
                if (selectionMode && currentOnSelLong != null) {
                    var releasedEarly = false
                    try {
                        withTimeout(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    releasedEarly = true
                                    break
                                }
                                val dist = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                                if (dist > touchSlop) {
                                    movedPastSlop = true
                                    break
                                }
                            }
                        }
                    } catch (_: PointerEventTimeoutCancellationException) {
                        triggeredLong = true
                        currentOnSelLong?.invoke()
                    }
                    if (releasedEarly) {
                        if (!movedPastSlop) currentOnTap()
                        return@awaitEachGesture
                    }
                    if (movedPastSlop) return@awaitEachGesture
                }
                if (!triggeredLong) {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val dist = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                        if (dist > touchSlop) movedPastSlop = true
                        if (!change.pressed) {
                            if (!movedPastSlop) currentOnTap()
                            break
                        }
                    }
                }
            }
        }
    }
}

/**
 * Centered 85%-width peek preview card over a 55% black scrim (120ms scale+fade).
 * Uses the cached 768px tier immediately, displays filename & date caption, and hints slide-up.
 */
@Composable
fun UmbraGridPeekHost(
    state: GridPeekState,
    thumbVersion: Int = 0
) {
    val item = state.activeItem ?: return
    val theme = LocalUmbraTheme.current
    val enterAnim = remember(item.id) { Animatable(if (theme.reduceMotion) 1f else 0f) }

    LaunchedEffect(item.id) {
        if (!theme.reduceMotion) {
            enterAnim.animateTo(1f, tween(durationMillis = 120, easing = FastOutSlowInEasing))
        }
    }

    OverlayFullscreen(
        key = "grid_peek_preview_${item.id}",
        onDismiss = { state.dismiss() }
    ) {
        val ratio = remember(item.id, item.width, item.height) {
            if (item.width > 0 && item.height > 0) {
                (item.width.toFloat() / item.height.toFloat()).coerceIn(0.55f, 1.85f)
            } else 1f
        }
        val liftPx = (state.dragDeltaY.coerceIn(-160f, 30f)) * 0.35f

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f * enterAnim.value))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .graphicsLayer {
                        val s = 0.92f + 0.08f * enterAnim.value + (if (state.slideOpenReady) 0.02f else 0f)
                        scaleX = s
                        scaleY = s
                        translationY = liftPx
                        alpha = enterAnim.value
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Upward slide indicator pill above preview card
                GlassSurface(
                    shape = CircleShape,
                    overPhoto = true,
                    tintOverride = if (state.slideOpenReady) Color.White else null,
                    borderColorOverride = if (state.slideOpenReady) Color.White else null
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PhIcon(
                            resId = UmbraIcons.ArrowUpRight,
                            contentDescription = null,
                            tint = if (state.slideOpenReady) Color(0xFF0A0A0C) else Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (state.slideOpenReady) "Release to open" else "Slide up to open",
                            style = UmbraTextStyles.Caption,
                            fontWeight = FontWeight.Medium,
                            color = if (state.slideOpenReady) Color(0xFF0A0A0C) else Color.White
                        )
                    }
                }

                AppSurface(
                    shape = RoundedCornerShape(28.dp),
                    tone = AppSurfaceTone.OPAQUE_SHEET,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(ratio)
                                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                                .background(Color.Black)
                        ) {
                            Image(
                                painter = rememberAsyncImagePainter(
                                    model = VaultThumbKey(item = item, targetTierPx = 768, version = thumbVersion)
                                ),
                                contentDescription = item.originalName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (item.type == MediaType.VIDEO) {
                                GlassSurface(
                                    shape = CircleShape,
                                    overPhoto = true,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        PhIcon(
                                            resId = UmbraIcons.Play,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = FormatUtils.formatDuration(item.duration),
                                            style = UmbraTextStyles.NumeralsBadge,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = item.originalName,
                                style = UmbraTextStyles.BodyM,
                                fontWeight = FontWeight.SemiBold,
                                color = theme.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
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
    }
}
