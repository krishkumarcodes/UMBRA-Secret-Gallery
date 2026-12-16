package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraTextStyles
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign

enum class AppSurfaceTone {
    SURFACE,
    RAISED,
    OPAQUE_SHEET
}

fun SquircleShape(n: Float = 4.2f): Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val a = w / 2f
    val b = h / 2f
    val steps = 72
    for (i in 0..steps) {
        val theta = (2.0 * Math.PI * i) / steps
        val cosT = kotlin.math.cos(theta).toFloat()
        val sinT = kotlin.math.sin(theta).toFloat()
        val x = a + a * sign(cosT) * abs(cosT).pow(2f / n)
        val y = b + b * sign(sinT) * abs(sinT).pow(2f / n)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun Modifier.topEdgeHighlight(alpha: Float, enabled: Boolean): Modifier =
    if (!enabled) this else drawWithContent {
        drawContent()
        val strokePx = 1.dp.toPx()
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = alpha),
                    Color.Transparent
                )
            ),
            start = Offset(size.width * 0.16f, strokePx * 0.5f),
            end = Offset(size.width * 0.84f, strokePx * 0.5f),
            strokeWidth = strokePx
        )
    }

/**
 * Primary surface component across UMBRA:
 * Clip(shape) -> fill -> 1dp gradient hairline border (brighter top-left, fading bottom-right)
 * + subtle 4% white top-edge inner highlight on non-circular cards.
 */
@Composable
fun AppSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    tone: AppSurfaceTone = AppSurfaceTone.SURFACE,
    colorOverride: Color? = null,
    borderColorOverride: Color? = null,
    showTopHighlight: Boolean = (shape != CircleShape && borderColorOverride != Color.Transparent),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val theme = LocalUmbraTheme.current
    val haptics = LocalUmbraHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null && !theme.reduceMotion) 0.97f else 1f,
        animationSpec = tween(durationMillis = 80, easing = FastOutSlowInEasing),
        label = "app_surface_press"
    )

    val resolvedBaseColor = colorOverride ?: when (tone) {
        AppSurfaceTone.OPAQUE_SHEET -> theme.surface
        AppSurfaceTone.RAISED -> if (theme.hasCustomBackground) theme.surfaceRaised.copy(alpha = 0.88f) else theme.surfaceRaised
        AppSurfaceTone.SURFACE -> if (theme.hasCustomBackground) theme.surface.copy(alpha = 0.82f) else theme.surface
    }
    val finalColor = if (pressed && onClick != null && colorOverride == null) {
        if (tone == AppSurfaceTone.SURFACE) theme.surfaceRaised else resolvedBaseColor
    } else resolvedBaseColor

    val borderBrush = if (borderColorOverride != null) {
        Brush.linearGradient(listOf(borderColorOverride, borderColorOverride))
    } else {
        val topLeftAlpha = if (theme.isDark) 0.14f else 0.11f
        val bottomRightAlpha = if (theme.isDark) 0.03f else 0.03f
        val base = if (theme.isDark) Color.White else Color.Black
        Brush.linearGradient(
            colors = listOf(base.copy(alpha = topLeftAlpha), base.copy(alpha = bottomRightAlpha))
        )
    }

    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            role = Role.Button,
            onClick = {
                haptics.tick()
                onClick()
            }
        )
    } else Modifier

    val topHighlightAlpha = if (theme.isDark) 0.045f else 0.35f

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(finalColor, shape)
            .topEdgeHighlight(topHighlightAlpha, enabled = showTopHighlight)
            .border(BorderStroke(1.dp, borderBrush), shape)
            .then(clickMod)
    ) {
        CompositionLocalProvider(LocalContentColor provides theme.textPrimary) {
            content()
        }
    }
}

/**
 * GlassSurface strictly reserved for floating nav, photo/header circles, pills, and viewer bars.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    onClick: (() -> Unit)? = null,
    tintOverride: Color? = null,
    borderColorOverride: Color? = null,
    overPhoto: Boolean = false,
    showTopHighlight: Boolean = (shape != CircleShape && borderColorOverride != Color.Transparent),
    content: @Composable BoxScope.() -> Unit
) {
    val theme = LocalUmbraTheme.current
    val haptics = LocalUmbraHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null && !theme.reduceMotion) 0.97f else 1f,
        animationSpec = tween(durationMillis = 80, easing = FastOutSlowInEasing),
        label = "glass_press"
    )

    val fill = tintOverride ?: if (overPhoto) {
        Color(0xFF131316).copy(alpha = 0.86f)
    } else {
        theme.surface.copy(alpha = 0.92f)
    }

    val borderBrush = if (borderColorOverride != null) {
        Brush.linearGradient(listOf(borderColorOverride, borderColorOverride))
    } else if (overPhoto) {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.05f)))
    } else {
        val base = if (theme.isDark) Color.White else Color.Black
        Brush.linearGradient(listOf(base.copy(alpha = 0.14f), base.copy(alpha = 0.04f)))
    }

    val contentColor = if (overPhoto) Color(0xFFF5F5F7) else theme.textPrimary

    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            role = Role.Button,
            onClick = {
                haptics.tick()
                onClick()
            }
        )
    } else Modifier

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(fill, shape)
            .topEdgeHighlight(if (overPhoto || theme.isDark) 0.05f else 0.35f, enabled = showTopHighlight)
            .border(BorderStroke(1.dp, borderBrush), shape)
            .then(clickMod)
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

@Composable
fun PhIcon(
    @DrawableRes resId: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    Icon(
        painter = painterResource(id = resId),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier
    )
}

@Composable
fun AppCircleButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color? = null,
    containerColor: Color? = null
) {
    val theme = LocalUmbraTheme.current
    AppSurface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minWidth = size, minHeight = size)
            .size(size),
        shape = CircleShape,
        tone = AppSurfaceTone.RAISED,
        colorOverride = containerColor,
        onClick = onClick
    ) {
        PhIcon(
            resId = iconRes,
            contentDescription = contentDescription,
            tint = tint ?: theme.textPrimary,
            modifier = Modifier
                .align(Alignment.Center)
                .size(21.dp)
        )
    }
}

@Composable
fun AppCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color? = null,
    containerColor: Color? = null
) {
    val theme = LocalUmbraTheme.current
    AppSurface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minWidth = size, minHeight = size)
            .size(size),
        shape = CircleShape,
        tone = AppSurfaceTone.RAISED,
        colorOverride = containerColor,
        onClick = onClick
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint ?: theme.textPrimary,
            modifier = Modifier
                .align(Alignment.Center)
                .size(21.dp)
        )
    }
}

@Composable
fun GlassCircleButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color = Color(0xFFF5F5F7),
    overPhoto: Boolean = true
) {
    val theme = LocalUmbraTheme.current
    GlassSurface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minWidth = size, minHeight = size)
            .size(size),
        shape = CircleShape,
        overPhoto = overPhoto,
        onClick = onClick
    ) {
        PhIcon(
            resId = iconRes,
            contentDescription = contentDescription,
            tint = if (overPhoto) tint else theme.textPrimary,
            modifier = Modifier
                .align(Alignment.Center)
                .size(21.dp)
        )
    }
}

@Composable
fun GlassCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color = Color(0xFFF5F5F7),
    overPhoto: Boolean = true
) {
    val theme = LocalUmbraTheme.current
    GlassSurface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minWidth = size, minHeight = size)
            .size(size),
        shape = CircleShape,
        overPhoto = overPhoto,
        onClick = onClick
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (overPhoto) tint else theme.textPrimary,
            modifier = Modifier
                .align(Alignment.Center)
                .size(21.dp)
        )
    }
}

@Composable
fun AppChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes leadingIconRes: Int? = null
) {
    val theme = LocalUmbraTheme.current
    AppSurface(
        modifier = modifier.height(36.dp),
        shape = CircleShape,
        tone = AppSurfaceTone.RAISED,
        colorOverride = if (selected) theme.accent else null,
        borderColorOverride = if (selected) theme.accent else null,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 14.dp)
                .align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIconRes != null) {
                PhIcon(
                    resId = leadingIconRes,
                    contentDescription = null,
                    tint = if (selected) theme.onAccent else theme.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = UmbraTextStyles.BodyM,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) theme.onAccent else theme.textPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
fun AppCheckboxRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalUmbraTheme.current
    val haptics = LocalUmbraHaptics.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                haptics.tick()
                onCheckedChange(!checked)
            }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(if (checked) theme.accent else Color.Transparent)
                .border(
                    width = 1.5.dp,
                    color = if (checked) theme.accent else theme.textSecondary,
                    shape = RoundedCornerShape(7.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                PhIcon(
                    resId = UmbraIcons.Check,
                    contentDescription = null,
                    tint = theme.onAccent,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = UmbraTextStyles.BodyM,
            color = theme.textPrimary
        )
    }
}

@Composable
fun EmptyStateView(
    @DrawableRes iconRes: Int,
    title: AnnotatedString,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    @DrawableRes illustrationRes: Int? = null
) {
    val theme = LocalUmbraTheme.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (illustrationRes != null) {
            Image(
                painter = painterResource(id = illustrationRes),
                contentDescription = title.text,
                colorFilter = ColorFilter.tint(theme.textPrimary),
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(120.dp)
            )
        } else {
            AppSurface(
                shape = CircleShape,
                tone = AppSurfaceTone.RAISED,
                modifier = Modifier.size(72.dp)
            ) {
                PhIcon(
                    resId = iconRes,
                    contentDescription = title.text,
                    tint = theme.textPrimary,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(28.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = UmbraTextStyles.displaySerif(30f),
            color = theme.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = UmbraTextStyles.BodyM,
            color = theme.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 280.dp)
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(20.dp))
            AppSurface(
                shape = CircleShape,
                colorOverride = theme.accent,
                borderColorOverride = theme.accent,
                onClick = onAction
            ) {
                Text(
                    text = actionLabel,
                    style = UmbraTextStyles.BodyM,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.onAccent,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp)
                )
            }
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val theme = LocalUmbraTheme.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AppSurface(
            shape = CircleShape,
            tone = AppSurfaceTone.RAISED,
            modifier = Modifier.size(72.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = theme.textPrimary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = UmbraTextStyles.TitleM,
            color = theme.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = UmbraTextStyles.BodyM,
            color = theme.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 280.dp)
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(20.dp))
            AppSurface(
                shape = CircleShape,
                colorOverride = theme.accent,
                borderColorOverride = theme.accent,
                onClick = onAction
            ) {
                Text(
                    text = actionLabel,
                    style = UmbraTextStyles.BodyM,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.onAccent,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp)
                )
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    @DrawableRes leadingIconRes: Int? = null,
    modifier: Modifier = Modifier
) {
    val theme = LocalUmbraTheme.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (leadingIconRes != null) {
                PhIcon(
                    resId = leadingIconRes,
                    contentDescription = null,
                    tint = theme.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = title,
                style = UmbraTextStyles.TitleM,
                color = theme.textPrimary
            )
        }
        if (actionText != null && onAction != null) {
            Text(
                text = actionText,
                style = UmbraTextStyles.BodyM,
                color = theme.textSecondary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

/**
 * Custom UMBRA pill switch: 44x26dp subtle track, crisp 20dp white thumb, zero Material blobs.
 */
@Composable
fun UmbraSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val theme = LocalUmbraTheme.current
    val haptics = LocalUmbraHaptics.current
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 18.dp else 0.dp,
        animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 120, easing = FastOutSlowInEasing),
        label = "umbra_switch_thumb"
    )
    val trackColor = when {
        checked && theme.isDark -> Color.White.copy(alpha = 0.30f)
        checked && !theme.isDark -> theme.accent
        else -> theme.surfaceRaised
    }
    val borderColor = if (checked) {
        if (theme.isDark) Color.White.copy(alpha = 0.35f) else theme.accent
    } else {
        theme.hairline
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptics.tick()
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 26.dp)
                .clip(CircleShape)
                .background(trackColor)
                .border(1.dp, borderColor, CircleShape)
                .padding(3.dp)
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .then(
                        if (!theme.isDark && !checked) {
                            Modifier.border(1.dp, Color.Black.copy(alpha = 0.10f), CircleShape)
                        } else Modifier
                    )
            )
        }
    }
}

/**
 * Unified UMBRA Slider: 5dp rounded gradient track, crisp animated thumb with active drag halo,
 * and optional floating Sora value pill above the thumb (disable [showTopBubble] inside scrollable rows
 * where [UmbraSliderRow] elevates its inline value badge instead so nothing ever clips).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UmbraSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    bubbleText: String? = null,
    overPhoto: Boolean = false,
    showTopBubble: Boolean = true,
    onDragActiveChange: ((Boolean) -> Unit)? = null,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val theme = LocalUmbraTheme.current
    val haptics = LocalUmbraHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val isDragged by interactionSource.collectIsDraggedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val active = isDragged || isPressed
    val showBubble = showTopBubble && active && !bubbleText.isNullOrBlank()
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    LaunchedEffect(active) {
        onDragActiveChange?.invoke(active)
        if (active) haptics.tick()
    }

    val thumbSize by animateDpAsState(
        targetValue = if (active) 22.dp else 18.dp,
        animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 90),
        label = "umbra_slider_thumb"
    )
    val activeBrush = remember(overPhoto, theme.accent) {
        if (overPhoto) {
            Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.85f), Color.White))
        } else {
            Brush.horizontalGradient(listOf(theme.accent.copy(alpha = 0.82f), theme.accent))
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val totalW = maxWidth
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            interactionSource = interactionSource,
            thumb = {
                Box(
                    modifier = Modifier.size(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (active) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    if (overPhoto) Color.White.copy(alpha = 0.24f)
                                    else theme.accent.copy(alpha = 0.24f)
                                )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(thumbSize)
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(
                                width = 1.dp,
                                color = if (overPhoto || theme.isDark) Color.Black.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.16f),
                                shape = CircleShape
                            )
                    )
                }
            },
            track = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(if (overPhoto) Color.White.copy(alpha = 0.24f) else theme.hairline)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(activeBrush)
                    )
                }
            }
        )

        AnimatedVisibility(
            visible = showBubble,
            enter = fadeIn(tween(80)),
            exit = fadeOut(tween(120)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset {
                    val usablePx = (totalW.toPx() - 28.dp.toPx()).coerceAtLeast(1f)
                    val xCenter = (14.dp.toPx() + usablePx * fraction - 28.dp.toPx())
                        .coerceIn(0f, (totalW.toPx() - 56.dp.toPx()).coerceAtLeast(0f))
                    IntOffset(xCenter.roundToInt(), (-28).dp.roundToPx())
                }
        ) {
            Box(
                modifier = Modifier
                    .widthIn(min = 52.dp)
                    .clip(CircleShape)
                    .background(if (overPhoto) Color(0xFF1A1A1F) else theme.surfaceRaised)
                    .border(
                        1.dp,
                        if (overPhoto) Color.White.copy(alpha = 0.2f) else theme.hairline,
                        CircleShape
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = bubbleText.orEmpty(),
                    style = UmbraTextStyles.NumeralsTabularM,
                    color = if (overPhoto) Color.White else theme.textPrimary,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Refined UMBRA Slider Row: 5dp rounded track, crisp halo thumb, and inline highlighted Sora
 * tabular badge (eliminates edge clipping inside scrollable sheets/dialogs) with optional reset tap.
 */
@Composable
fun UmbraSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    isModified: Boolean = false,
    onReset: (() -> Unit)? = null
) {
    val theme = LocalUmbraTheme.current
    var isActive by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = UmbraTextStyles.BodyM,
                fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                color = theme.textPrimary
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        when {
                            isActive -> theme.accent
                            isModified -> theme.surfaceRaised
                            else -> Color.Transparent
                        }
                    )
                    .then(
                        if (isModified && !isActive) {
                            Modifier.border(1.dp, theme.hairline, CircleShape)
                        } else Modifier
                    )
                    .then(
                        if (onReset != null && isModified) {
                            Modifier.clickable(onClick = onReset)
                        } else Modifier
                    )
                    .padding(horizontal = if (isActive || isModified) 9.dp else 2.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = valueText,
                    style = UmbraTextStyles.NumeralsTabularM,
                    color = when {
                        isActive -> theme.onAccent
                        isModified -> theme.textPrimary
                        else -> theme.textSecondary
                    }
                )
            }
        }
        UmbraSlider(
            value = value,
            valueRange = valueRange,
            onValueChange = onValueChange,
            bubbleText = valueText,
            showTopBubble = false,
            onDragActiveChange = { isActive = it }
        )
    }
}

