package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.ui.theme.InterTightFontFamily
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Immutable
data class UmbraMenuItem(
    val id: String,
    val label: String,
    @DrawableRes val iconRes: Int,
    val isDestructive: Boolean = false,
    val dividerBefore: Boolean = false,
    val onClick: () -> Unit
)

@Immutable
data class UmbraSnackbarData(
    val id: Long = System.nanoTime(),
    val message: String,
    @DrawableRes val iconRes: Int = UmbraIcons.Info,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
    val secondaryActionLabel: String? = null,
    val onSecondaryAction: (() -> Unit)? = null,
    val durationMs: Long = 3000L
)

sealed interface OverlayEntry {
    val key: String
    val dismissOnScrim: Boolean

    data class BottomSheet(
        override val key: String,
        override val dismissOnScrim: Boolean = true,
        val onDismiss: () -> Unit,
        val footer: (@Composable () -> Unit)? = null,
        val content: @Composable ColumnScope.() -> Unit
    ) : OverlayEntry

    data class Dialog(
        override val key: String,
        override val dismissOnScrim: Boolean = true,
        val onDismiss: () -> Unit,
        val content: @Composable ColumnScope.() -> Unit
    ) : OverlayEntry

    data class PopupMenu(
        override val key: String,
        val anchorBounds: Rect,
        val items: List<UmbraMenuItem>,
        val onDismiss: () -> Unit
    ) : OverlayEntry {
        override val dismissOnScrim: Boolean = true
    }

    data class Fullscreen(
        override val key: String,
        override val dismissOnScrim: Boolean = false,
        val onDismiss: () -> Unit,
        val content: @Composable () -> Unit
    ) : OverlayEntry
}

@Stable
class OverlayController {
    internal val stack = mutableStateListOf<OverlayEntry>()
    var snackbar by mutableStateOf<UmbraSnackbarData?>(null)
        private set

    /** True whenever a sheet, dialog, or fullscreen overlay is active (hides bottom nav & '+'). */
    val hasBlockingOverlay: Boolean
        get() = stack.any {
            it is OverlayEntry.BottomSheet ||
                it is OverlayEntry.Dialog ||
                it is OverlayEntry.Fullscreen
        }

    val hasAnyOverlay: Boolean
        get() = stack.isNotEmpty()

    fun showBottomSheet(
        key: String = "sheet_${System.nanoTime()}",
        dismissOnScrim: Boolean = true,
        onDismiss: () -> Unit,
        footer: (@Composable () -> Unit)? = null,
        content: @Composable ColumnScope.() -> Unit
    ) {
        dismiss(key)
        stack.add(OverlayEntry.BottomSheet(key, dismissOnScrim, onDismiss, footer, content))
    }

    fun showDialog(
        key: String = "dialog_${System.nanoTime()}",
        dismissOnScrim: Boolean = true,
        onDismiss: () -> Unit,
        content: @Composable ColumnScope.() -> Unit
    ) {
        dismiss(key)
        stack.add(OverlayEntry.Dialog(key, dismissOnScrim, onDismiss, content))
    }

    fun showPopupMenu(
        key: String = "menu_${System.nanoTime()}",
        anchorBounds: Rect,
        items: List<UmbraMenuItem>,
        onDismiss: () -> Unit
    ) {
        dismiss(key)
        stack.add(OverlayEntry.PopupMenu(key, anchorBounds, items, onDismiss))
    }

    fun showFullscreen(
        key: String = "fullscreen_${System.nanoTime()}",
        onDismiss: () -> Unit,
        content: @Composable () -> Unit
    ) {
        dismiss(key)
        stack.add(OverlayEntry.Fullscreen(key, false, onDismiss, content))
    }

    fun dismiss(key: String) {
        stack.removeAll { it.key == key }
    }

    fun dismissTop(): Boolean {
        val top = stack.lastOrNull() ?: return false
        stack.removeAt(stack.lastIndex)
        when (top) {
            is OverlayEntry.BottomSheet -> top.onDismiss()
            is OverlayEntry.Dialog -> top.onDismiss()
            is OverlayEntry.PopupMenu -> top.onDismiss()
            is OverlayEntry.Fullscreen -> top.onDismiss()
        }
        return true
    }

    fun dismissAll() {
        while (stack.isNotEmpty()) {
            dismissTop()
        }
        dismissSnackbar()
    }

    fun showSnackbar(
        message: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
        secondaryActionLabel: String? = null,
        onSecondaryAction: (() -> Unit)? = null,
        durationMs: Long = 3000L,
        @DrawableRes iconRes: Int = UmbraIcons.Info
    ) {
        snackbar = UmbraSnackbarData(
            message = message,
            iconRes = iconRes,
            actionLabel = actionLabel,
            onAction = onAction,
            secondaryActionLabel = secondaryActionLabel,
            onSecondaryAction = onSecondaryAction,
            durationMs = durationMs
        )
    }

    fun dismissSnackbar() {
        snackbar = null
    }
}

val LocalOverlayController = compositionLocalOf { OverlayController() }

/**
 * Convenience composable that registers its overlay entry into [LocalOverlayController]
 * while composed and removes it automatically when left composition.
 */
@Composable
fun OverlayBottomSheet(
    key: String,
    dismissOnScrim: Boolean = true,
    onDismiss: () -> Unit,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val controller = LocalOverlayController.current
    val currentOnDismiss by rememberUpdatedStateCompat(onDismiss)
    val currentFooter by rememberUpdatedStateCompat(footer)
    val currentContent by rememberUpdatedStateCompat(content)
    androidx.compose.runtime.DisposableEffect(key) {
        controller.showBottomSheet(
            key = key,
            dismissOnScrim = dismissOnScrim,
            onDismiss = { currentOnDismiss() },
            footer = { currentFooter?.invoke() },
            content = { currentContent() }
        )
        onDispose { controller.dismiss(key) }
    }
}

@Composable
fun OverlayDialog(
    key: String,
    dismissOnScrim: Boolean = true,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val controller = LocalOverlayController.current
    val currentOnDismiss by rememberUpdatedStateCompat(onDismiss)
    val currentContent by rememberUpdatedStateCompat(content)
    androidx.compose.runtime.DisposableEffect(key) {
        controller.showDialog(
            key = key,
            dismissOnScrim = dismissOnScrim,
            onDismiss = { currentOnDismiss() },
            content = { currentContent() }
        )
        onDispose { controller.dismiss(key) }
    }
}

@Composable
fun OverlayFullscreen(
    key: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    val controller = LocalOverlayController.current
    val currentOnDismiss by rememberUpdatedStateCompat(onDismiss)
    val currentContent by rememberUpdatedStateCompat(content)
    androidx.compose.runtime.DisposableEffect(key) {
        controller.showFullscreen(
            key = key,
            onDismiss = { currentOnDismiss() },
            content = { currentContent() }
        )
        onDispose { controller.dismiss(key) }
    }
}

@Composable
private fun <T> rememberUpdatedStateCompat(newValue: T): androidx.compose.runtime.State<T> =
    androidx.compose.runtime.rememberUpdatedState(newValue)

/**
 * Single root-level OverlayHost inside MainActivity's edge-to-edge Box.
 * Scrims cover status bar AND navigation bar areas completely so nothing is ever cropped.
 */
@Composable
fun OverlayHost(
    controller: OverlayController,
    bottomNavOffsetDp: Int = 88,
    modifier: Modifier = Modifier
) {
    val theme = LocalUmbraTheme.current
    val density = LocalDensity.current
    val statusTopPx = WindowInsets.statusBars.getTop(density)
    val navBottomPx = WindowInsets.navigationBars.getBottom(density)

    val top = controller.stack.lastOrNull()

    // Dismiss top overlay on hardware/system back
    androidx.activity.compose.BackHandler(enabled = top != null) {
        controller.dismissTop()
    }

    CompositionLocalProvider(LocalTextStyle provides UmbraTextStyles.BodyM) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .zIndex(50f)
        ) {
        controller.stack.forEachIndexed { index, entry ->
            when (entry) {
                is OverlayEntry.BottomSheet -> {
                    InAppBottomSheetHost(
                        entry = entry,
                        statusTopPx = statusTopPx,
                        reduceMotion = theme.reduceMotion,
                        onDismiss = {
                            controller.dismiss(entry.key)
                            entry.onDismiss()
                        }
                    )
                }
                is OverlayEntry.Dialog -> {
                    InAppDialogHost(
                        entry = entry,
                        reduceMotion = theme.reduceMotion,
                        onDismiss = {
                            controller.dismiss(entry.key)
                            entry.onDismiss()
                        }
                    )
                }
                is OverlayEntry.PopupMenu -> {
                    InAppPopupMenuHost(
                        entry = entry,
                        statusTopPx = statusTopPx,
                        navBottomPx = navBottomPx,
                        reduceMotion = theme.reduceMotion,
                        onDismiss = {
                            controller.dismiss(entry.key)
                            entry.onDismiss()
                        }
                    )
                }
                is OverlayEntry.Fullscreen -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        entry.content()
                    }
                }
            }
        }

        // Floating Snackbar above nav/dock with 12dp gap
        val snack = controller.snackbar
        LaunchedEffect(snack?.id) {
            if (snack != null) {
                delay(snack.durationMs)
                if (controller.snackbar?.id == snack.id) {
                    controller.dismissSnackbar()
                }
            }
        }

        val snackEnterDur = if (theme.reduceMotion) 0 else 180
        val snackExitDur = if (theme.reduceMotion) 0 else 120
        AnimatedVisibility(
            visible = snack != null,
            enter = fadeIn(tween(snackEnterDur)) + slideInVertically(tween(snackEnterDur)) { it / 2 },
            exit = fadeOut(tween(snackExitDur)) + slideOutVertically(tween(snackExitDur)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    bottom = (if (controller.hasBlockingOverlay) 24 else bottomNavOffsetDp).dp
                )
        ) {
            if (snack != null) {
                AppSurface(
                    shape = RoundedCornerShape(20.dp),
                    tone = AppSurfaceTone.OPAQUE_SHEET,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PhIcon(
                            resId = snack.iconRes,
                            contentDescription = null,
                            tint = theme.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = snack.message,
                            fontFamily = InterTightFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                            color = theme.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (snack.secondaryActionLabel != null && snack.onSecondaryAction != null) {
                            Text(
                                text = snack.secondaryActionLabel,
                                fontFamily = InterTightFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = theme.textSecondary,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable {
                                        val act = snack.onSecondaryAction
                                        controller.dismissSnackbar()
                                        act()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                        if (snack.actionLabel != null && snack.onAction != null) {
                            Text(
                                text = snack.actionLabel,
                                fontFamily = InterTightFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (theme.isDark) Color.White else theme.textPrimary,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable {
                                        val act = snack.onAction
                                        controller.dismissSnackbar()
                                        act()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun InAppBottomSheetHost(
    entry: OverlayEntry.BottomSheet,
    statusTopPx: Int,
    reduceMotion: Boolean,
    onDismiss: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    val density = LocalDensity.current
    var dragOffsetPx by remember(entry.key) { mutableFloatStateOf(0f) }
    val enterAnim = remember(entry.key) { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(entry.key) {
        if (!reduceMotion) {
            enterAnim.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.60f * enterAnim.value))
            .pointerInput(entry.dismissOnScrim) {
                detectTapGestures {
                    if (entry.dismissOnScrim) onDismiss()
                }
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        val statusTopDp = with(density) { statusTopPx.toDp() }
        val maxSheetHeight = (maxHeight - statusTopDp - 24.dp).coerceAtLeast(240.dp)
        val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        val borderBrush = remember(theme.isDark) {
            val base = if (theme.isDark) Color.White else Color.Black
            Brush.linearGradient(listOf(base.copy(alpha = 0.14f), base.copy(alpha = 0.03f)))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .heightIn(max = maxSheetHeight)
                .graphicsLayer {
                    val slidePx = (1f - enterAnim.value) * 140f
                    translationY = slidePx + dragOffsetPx
                    alpha = enterAnim.value
                }
                .clip(sheetShape)
                .background(theme.surface)
                .border(BorderStroke(1.dp, borderBrush), sheetShape)
                .pointerInput(Unit) {
                    // Consume taps inside sheet so scrim doesn't dismiss
                    detectTapGestures { }
                }
        ) {
            // Drag handle area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(entry.dismissOnScrim) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (dragOffsetPx > 140f && entry.dismissOnScrim) {
                                    onDismiss()
                                } else {
                                    dragOffsetPx = 0f
                                }
                            },
                            onDragCancel = { dragOffsetPx = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                dragOffsetPx = (dragOffsetPx + dragAmount).coerceAtLeast(0f)
                            }
                        )
                    }
                    .padding(top = 12.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(theme.textTertiary.copy(alpha = 0.45f))
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .then(
                        if (entry.footer == null) {
                            Modifier
                                .navigationBarsPadding()
                                .padding(bottom = 24.dp)
                        } else {
                            Modifier.padding(bottom = 12.dp)
                        }
                    ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = entry.content
            )

            if (entry.footer != null) {
                HorizontalDivider(color = theme.hairline, thickness = 0.5.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(theme.surface)
                        .padding(horizontal = 24.dp, vertical = 14.dp)
                        .navigationBarsPadding()
                        .padding(bottom = 10.dp)
                ) {
                    entry.footer.invoke()
                }
            }
        }
    }
}

@Composable
private fun InAppDialogHost(
    entry: OverlayEntry.Dialog,
    reduceMotion: Boolean,
    onDismiss: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    val enterAnim = remember(entry.key) { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(entry.key) {
        if (!reduceMotion) {
            enterAnim.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.60f * enterAnim.value))
            .pointerInput(entry.dismissOnScrim) {
                detectTapGestures {
                    if (entry.dismissOnScrim) onDismiss()
                }
            }
            .displayCutoutPadding()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        AppSurface(
            shape = RoundedCornerShape(28.dp),
            tone = AppSurfaceTone.OPAQUE_SHEET,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .graphicsLayer {
                    val s = 0.94f + 0.06f * enterAnim.value
                    scaleX = s
                    scaleY = s
                    alpha = enterAnim.value
                }
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = entry.content
            )
        }
    }
}

@Composable
private fun InAppPopupMenuHost(
    entry: OverlayEntry.PopupMenu,
    statusTopPx: Int,
    navBottomPx: Int,
    reduceMotion: Boolean,
    onDismiss: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    val density = LocalDensity.current
    val enterAnim = remember(entry.key) { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(entry.key) {
        if (!reduceMotion) {
            enterAnim.animateTo(1f, tween(120, easing = FastOutSlowInEasing))
        }
    }

    var menuSize by remember(entry.key) { mutableStateOf(IntSize.Zero) }
    val edgeMarginPx = with(density) { 16.dp.roundToPx() }
    val gapPx = with(density) { 8.dp.roundToPx() }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        val screenWPx = with(density) { maxWidth.roundToPx() }
        val screenHPx = with(density) { maxHeight.roundToPx() }
        val maxMenuWidthDp = (maxWidth - 32.dp).coerceAtLeast(220.dp)

        val anchor = entry.anchorBounds
        val minY = statusTopPx + edgeMarginPx
        val maxY = (screenHPx - navBottomPx - edgeMarginPx).coerceAtLeast(minY + 120)

        val menuW = menuSize.width.coerceAtLeast(with(density) { 220.dp.roundToPx() })
        val menuH = menuSize.height

        val targetX = if (anchor.center.x > screenWPx / 2f) {
            (anchor.right.roundToInt() - menuW)
        } else {
            anchor.left.roundToInt()
        }.coerceIn(edgeMarginPx, (screenWPx - edgeMarginPx - menuW).coerceAtLeast(edgeMarginPx))

        val fitsBelow = anchor.bottom.roundToInt() + gapPx + menuH <= maxY
        val targetY = if (fitsBelow || menuH == 0) {
            (anchor.bottom.roundToInt() + gapPx).coerceIn(minY, (maxY - menuH).coerceAtLeast(minY))
        } else {
            (anchor.top.roundToInt() - gapPx - menuH).coerceIn(minY, (maxY - menuH).coerceAtLeast(minY))
        }

        val originX = if (anchor.center.x > screenWPx / 2f) 1f else 0f
        val originY = if (fitsBelow) 0f else 1f

        AppSurface(
            shape = RoundedCornerShape(20.dp),
            tone = AppSurfaceTone.OPAQUE_SHEET,
            modifier = Modifier
                .offset { IntOffset(targetX, targetY) }
                .widthIn(min = 220.dp, max = maxMenuWidthDp)
                .onSizeChanged { menuSize = it }
                .graphicsLayer {
                    val s = 0.92f + 0.08f * enterAnim.value
                    scaleX = s
                    scaleY = s
                    alpha = enterAnim.value
                    transformOrigin = TransformOrigin(originX, originY)
                }
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            Column(
                modifier = Modifier.padding(8.dp)
            ) {
                entry.items.forEachIndexed { index, item ->
                    if (item.dividerBefore && index > 0) {
                        HorizontalDivider(
                            color = theme.hairline,
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    val itemColor = if (item.isDestructive) UmbraColors.Destructive else theme.textPrimary
                    val iconColor = if (item.isDestructive) UmbraColors.Destructive else theme.textSecondary
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onDismiss()
                                item.onClick()
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PhIcon(
                            resId = item.iconRes,
                            contentDescription = null,
                            tint = iconColor,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = item.label,
                            fontFamily = InterTightFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            color = itemColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
