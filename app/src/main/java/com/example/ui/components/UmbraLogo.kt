package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.InterTightFontFamily
import com.example.ui.theme.LocalUmbraTheme
import kotlin.math.cos
import kotlin.math.sin

/**
 * Refined UMBRA Monochrome Crescent-Eclipse Logo (Section 10):
 * - Deep black tile with subtle diagonal gradient (#17171C -> #050507) + 1dp gradient hairline border
 * - Faint soft white ~6% radial halo behind the crescent
 * - Crescent filled with linear silver-white gradient (#FFFFFF top -> #BFC3CC lower tip)
 * - Thin 1dp bright inner-edge arc highlight along the crescent curve
 * - Tiny four-point sparkle near the upper tip (~70% opacity)
 * - Optional 500ms entrance animation + single sparkle twinkle (splash screen) and unlock pulse
 */
@Composable
fun UmbraCrescentLogo(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    animateIn: Boolean = false,
    twinkleSparkle: Boolean = false,
    unlockPulse: Boolean = false
) {
    val progress = remember { Animatable(if (animateIn) 0f else 1f) }
    val sparkleScale = remember { Animatable(if (twinkleSparkle) 0.4f else 1f) }
    val sparkleAlpha = remember { Animatable(if (twinkleSparkle) 0f else 0.70f) }
    val pulseScale = remember { Animatable(1f) }

    LaunchedEffect(animateIn, twinkleSparkle) {
        if (animateIn) {
            progress.snapTo(0f)
            progress.animateTo(1f, animationSpec = tween(500, easing = FastOutSlowInEasing))
            if (twinkleSparkle) {
                sparkleAlpha.animateTo(0.95f, animationSpec = tween(180))
                sparkleScale.animateTo(1.4f, animationSpec = tween(180, easing = FastOutSlowInEasing))
                sparkleScale.animateTo(1.0f, animationSpec = tween(220, easing = FastOutSlowInEasing))
                sparkleAlpha.animateTo(0.70f, animationSpec = tween(180))
            }
        } else {
            progress.snapTo(1f)
            sparkleScale.snapTo(1f)
            sparkleAlpha.snapTo(0.70f)
        }
    }

    LaunchedEffect(unlockPulse) {
        if (unlockPulse) {
            pulseScale.animateTo(1.08f, animationSpec = tween(140, easing = FastOutSlowInEasing))
            pulseScale.animateTo(1.0f, animationSpec = tween(180, easing = FastOutSlowInEasing))
        }
    }

    val squircle = remember { SquircleShape() }
    val tileGradient = remember {
        Brush.linearGradient(
            colors = listOf(Color(0xFF17171C), Color(0xFF050507))
        )
    }
    val borderBrush = remember {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.16f),
                Color.White.copy(alpha = 0.04f)
            )
        )
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val baseScale = if (animateIn) (0.86f + 0.14f * progress.value) else 1f
                scaleX = baseScale * pulseScale.value
                scaleY = baseScale * pulseScale.value
                alpha = if (animateIn) progress.value else 1f
            }
            .clip(squircle)
            .background(tileGradient)
            .border(width = 1.dp, brush = borderBrush, shape = squircle),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val p = progress.value
            val radius = w * 0.285f
            val center = Offset(w * 0.465f, h * 0.485f)

            // Subtle 6% radial white halo behind crescent
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.06f * p),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius * 1.55f
                ),
                radius = radius * 1.55f,
                center = center
            )

            // Exact crescent via PathOperation.Difference
            val outerCircle = Path().apply {
                addOval(
                    Rect(
                        left = center.x - radius,
                        top = center.y - radius,
                        right = center.x + radius,
                        bottom = center.y + radius
                    )
                )
            }
            val cutRadius = radius * 0.90f
            val cutCenter = Offset(center.x + radius * 0.34f, center.y + radius * 0.30f)
            val innerCut = Path().apply {
                addOval(
                    Rect(
                        left = cutCenter.x - cutRadius,
                        top = cutCenter.y - cutRadius,
                        right = cutCenter.x + cutRadius,
                        bottom = cutCenter.y + cutRadius
                    )
                )
            }
            val crescentPath = Path.combine(PathOperation.Difference, outerCircle, innerCut)

            drawPath(
                path = crescentPath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFFFFFFF).copy(alpha = p),
                        Color(0xFFBFC3CC).copy(alpha = p)
                    ),
                    start = Offset(center.x - radius, center.y - radius),
                    end = Offset(center.x + radius, center.y + radius)
                )
            )

            // Thin bright inner-edge arc highlight along crescent curve
            val highlightStroke = (w * 0.015f).coerceAtLeast(1.dp.toPx())
            drawArc(
                color = Color.White.copy(alpha = 0.42f * p),
                startAngle = 152f,
                sweepAngle = 112f,
                useCenter = false,
                topLeft = Offset(
                    cutCenter.x - cutRadius,
                    cutCenter.y - cutRadius
                ),
                size = androidx.compose.ui.geometry.Size(cutRadius * 2f, cutRadius * 2f),
                style = Stroke(width = highlightStroke, cap = StrokeCap.Round)
            )

            // Tiny 4-point sparkle near upper tip (~70% opacity)
            val spX = center.x + radius * 0.62f
            val spY = center.y - radius * 0.68f
            val spR = w * 0.052f * sparkleScale.value
            val spIn = spR * 0.24f
            val spAlpha = sparkleAlpha.value
            if (spAlpha > 0.01f && spR > 0.5f) {
                val sparklePath = Path().apply {
                    for (i in 0 until 8) {
                        val angle = (i * Math.PI / 4.0) - Math.PI / 2.0
                        val rad = if (i % 2 == 0) spR else spIn
                        val px = spX + (rad * cos(angle)).toFloat()
                        val py = spY + (rad * sin(angle)).toFloat()
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                drawPath(
                    path = sparklePath,
                    color = Color.White.copy(alpha = spAlpha)
                )
            }
        }
    }
}

@Composable
fun UmbraWordmark(
    modifier: Modifier = Modifier,
    color: Color = LocalUmbraTheme.current.textPrimary,
    fontSizeSp: Float = 20f
) {
    Text(
        text = "UMBRA",
        color = color,
        fontFamily = InterTightFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = fontSizeSp.sp,
        letterSpacing = 2.sp,
        modifier = modifier
    )
}
