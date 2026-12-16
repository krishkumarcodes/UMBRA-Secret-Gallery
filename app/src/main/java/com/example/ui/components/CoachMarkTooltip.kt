package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraTextStyles

enum class TooltipPointerEdge {
    TOP,
    BOTTOM
}

/**
 * Compact opaque coach-mark bubble with pointer arrow (12dp radius),
 * dismissible on tap, respecting the user's reduceMotion preference.
 */
@Composable
fun CoachMarkTooltip(
    visible: Boolean,
    text: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    pointerEdge: TooltipPointerEdge = TooltipPointerEdge.BOTTOM,
    testTag: String? = null
) {
    val theme = LocalUmbraTheme.current
    val duration = if (theme.reduceMotion) 0 else 160
    val shape = RoundedCornerShape(12.dp)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(duration)),
        exit = fadeOut(tween(duration)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .clickable(onClick = onDismiss)
        ) {
            if (pointerEdge == TooltipPointerEdge.TOP) {
                TooltipCaret(pointUp = true)
            }
            Box(
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .clip(shape)
                    .background(theme.surface, shape)
                    .border(1.dp, theme.hairline, shape)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = text,
                        style = UmbraTextStyles.BodyM,
                        color = theme.textPrimary,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "Got it",
                        style = UmbraTextStyles.Caption,
                        fontWeight = FontWeight.SemiBold,
                        color = theme.accent
                    )
                }
            }
            if (pointerEdge == TooltipPointerEdge.BOTTOM) {
                TooltipCaret(pointUp = false)
            }
        }
    }
}

@Composable
private fun TooltipCaret(pointUp: Boolean) {
    val theme = LocalUmbraTheme.current
    Canvas(modifier = Modifier.size(width = 16.dp, height = 8.dp)) {
        val w = size.width
        val h = size.height
        val fillPath = Path().apply {
            if (pointUp) {
                moveTo(0f, h)
                lineTo(w / 2f, 0f)
                lineTo(w, h)
            } else {
                moveTo(0f, 0f)
                lineTo(w / 2f, h)
                lineTo(w, 0f)
            }
            close()
        }
        drawPath(path = fillPath, color = theme.surface)
        val borderPath = Path().apply {
            if (pointUp) {
                moveTo(0f, h)
                lineTo(w / 2f, 0f)
                lineTo(w, h)
            } else {
                moveTo(0f, 0f)
                lineTo(w / 2f, h)
                lineTo(w, 0f)
            }
        }
        drawPath(
            path = borderPath,
            color = theme.hairline,
            style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}
