package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.security.PinKeypadHelper
import com.example.ui.components.AppCheckboxRow
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.OverlayDialog
import com.example.ui.components.PhIcon
import com.example.ui.components.PinFlowMode
import com.example.ui.components.UmbraCrescentLogo
import com.example.ui.components.UmbraIcons
import com.example.ui.components.UmbraPinFlowDialog
import com.example.ui.theme.InstrumentSerifFamily
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Splash Screen:
 * Black screen; crescent fades & scales in quickly so cold launch stays under 800ms.
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(420L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        UmbraCrescentLogo(
            size = 88.dp,
            animateIn = true,
            twinkleSparkle = true
        )
    }
}

/**
 * Onboarding (3 pages on ambient-glow background):
 * Zero mention of biometrics; Set PIN opens scrambled dial keypad.
 */
@Composable
fun OnboardingScreen(
    onComplete: (pin: String?, pinLen: Int, scrambledLayout: String?, encryptAtRest: Boolean, recoveryQ: String?, recoveryA: String?) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val theme = LocalUmbraTheme.current

    var showPinSetupDialog by remember { mutableStateOf(false) }
    var encryptAtRest by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "UMBRA",
                style = UmbraTextStyles.Caption,
                color = theme.textSecondary,
                letterSpacing = 1.5.sp
            )
            TextButton(
                onClick = { onComplete(null, 4, null, encryptAtRest, null, null) },
                modifier = Modifier.testTag("onboarding_skip")
            ) {
                Text(
                    text = "Skip",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 56.dp, bottom = 84.dp)
        ) { page ->
            when (page) {
                0 -> OnboardingPage(
                    illustration = 0,
                    headlinePlain = "Your private ",
                    headlineItalic = "gallery.",
                    subtext = "A quiet vault kept strictly on this device, hidden from system galleries, file managers, and networks."
                )

                1 -> OnboardingPage(
                    illustration = 1,
                    headlinePlain = "Import once. ",
                    headlineItalic = "Hidden everywhere else.",
                    subtext = "Bring in photos, videos, or entire folders. Once copied securely, UMBRA offers to clean up public originals."
                )

                2 -> OnboardingPage(
                    illustration = 2,
                    headlinePlain = "You hold ",
                    headlineItalic = "the key.",
                    subtext = "Lock access with a scrambled PIN keypad, and optionally encrypt every file at rest with AES-256-GCM.",
                    extraContent = {
                        Spacer(modifier = Modifier.height(16.dp))
                        AppSurface(
                            shape = RoundedCornerShape(20.dp),
                            tone = AppSurfaceTone.SURFACE,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                AppCheckboxRow(
                                    label = "Encrypt imported media files (AES-256-GCM)",
                                    checked = encryptAtRest,
                                    onCheckedChange = { encryptAtRest = it }
                                )
                            }
                        }
                    }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) { idx ->
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(if (pagerState.currentPage == idx) 22.dp else 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (pagerState.currentPage == idx) theme.accent
                                else theme.textTertiary
                            )
                    )
                }
            }

            if (pagerState.currentPage < 2) {
                AppSurface(
                    shape = CircleShape,
                    colorOverride = theme.accent,
                    borderColorOverride = theme.accent,
                    onClick = {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("onboarding_next")
                ) {
                    Text(
                        text = "Continue",
                        style = UmbraTextStyles.BodyLSemiBold,
                        color = theme.onAccent,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp)
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppSurface(
                        shape = CircleShape,
                        tone = AppSurfaceTone.RAISED,
                        onClick = { showPinSetupDialog = true },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("onboarding_set_pin")
                    ) {
                        Text(
                            text = "Set PIN",
                            style = UmbraTextStyles.BodyM,
                            fontWeight = FontWeight.SemiBold,
                            color = theme.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 16.dp)
                        )
                    }
                    AppSurface(
                        shape = CircleShape,
                        colorOverride = theme.accent,
                        borderColorOverride = theme.accent,
                        onClick = { onComplete(null, 4, null, encryptAtRest, null, null) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("onboarding_get_started")
                    ) {
                        Text(
                            text = "Continue",
                            style = UmbraTextStyles.BodyM,
                            fontWeight = FontWeight.SemiBold,
                            color = theme.onAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 18.dp)
                        )
                    }
                }
            }
        }
        }
    }

    if (showPinSetupDialog) {
        UmbraPinFlowDialog(
            mode = PinFlowMode.SET_PIN,
            currentPinLength = 4,
            existingEncryptedLayout = "",
            reduceMotion = theme.reduceMotion,
            onDismiss = { showPinSetupDialog = false },
            onComplete = { pin, len, layout, q, a ->
                showPinSetupDialog = false
                onComplete(pin, len, layout.ifBlank { PinKeypadHelper.FALLBACK_LAYOUT }, encryptAtRest, q, a)
            }
        )
    }
}

@Composable
private fun OnboardingPage(
    illustration: Int,
    headlinePlain: String,
    headlineItalic: String,
    subtext: String,
    extraContent: (@Composable () -> Unit)? = null
) {
    val theme = LocalUmbraTheme.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompact = maxHeight < 520.dp
        val headSize = if (isCompact) 32.sp else 40.sp
        val headLineHeight = if (isCompact) 36.sp else 44.sp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center
        ) {
            Canvas(
                modifier = Modifier
                    .size(if (isCompact) 64.dp else 96.dp)
                    .padding(bottom = if (isCompact) 12.dp else 24.dp)
            ) {
            val stroke = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            val lineColor = theme.textPrimary.copy(alpha = 0.85f)
            val subtleColor = theme.textSecondary.copy(alpha = 0.45f)
            when (illustration) {
                0 -> {
                    drawRoundRect(
                        color = subtleColor,
                        topLeft = Offset(size.width * 0.14f, size.height * 0.18f),
                        size = Size(size.width * 0.56f, size.height * 0.64f),
                        cornerRadius = CornerRadius(14.dp.toPx()),
                        style = stroke
                    )
                    drawRoundRect(
                        color = lineColor,
                        topLeft = Offset(size.width * 0.30f, size.height * 0.28f),
                        size = Size(size.width * 0.56f, size.height * 0.56f),
                        cornerRadius = CornerRadius(14.dp.toPx()),
                        style = stroke
                    )
                    drawCircle(
                        color = lineColor,
                        radius = size.minDimension * 0.10f,
                        center = Offset(size.width * 0.58f, size.height * 0.54f),
                        style = stroke
                    )
                }
                1 -> {
                    drawRoundRect(
                        color = lineColor,
                        topLeft = Offset(size.width * 0.14f, size.height * 0.28f),
                        size = Size(size.width * 0.72f, size.height * 0.56f),
                        cornerRadius = CornerRadius(16.dp.toPx()),
                        style = stroke
                    )
                    val cx = size.width * 0.5f
                    drawLine(lineColor, Offset(cx, size.height * 0.12f), Offset(cx, size.height * 0.56f), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(lineColor, Offset(cx - 10.dp.toPx(), size.height * 0.44f), Offset(cx, size.height * 0.56f), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(lineColor, Offset(cx + 10.dp.toPx(), size.height * 0.44f), Offset(cx, size.height * 0.56f), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
                }
                else -> {
                    drawArc(
                        color = lineColor,
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(size.width * 0.28f, size.height * 0.14f),
                        size = Size(size.width * 0.44f, size.height * 0.40f),
                        style = stroke
                    )
                    drawRoundRect(
                        color = lineColor,
                        topLeft = Offset(size.width * 0.20f, size.height * 0.40f),
                        size = Size(size.width * 0.60f, size.height * 0.44f),
                        cornerRadius = CornerRadius(14.dp.toPx()),
                        style = stroke
                    )
                    drawCircle(
                        color = subtleColor,
                        radius = 5.dp.toPx(),
                        center = Offset(size.width * 0.5f, size.height * 0.62f)
                    )
                }
            }
        }

        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        fontFamily = InstrumentSerifFamily,
                        fontStyle = FontStyle.Normal,
                        fontWeight = FontWeight.Normal,
                        fontSize = headSize
                    )
                ) {
                    append(headlinePlain)
                }
                withStyle(
                    SpanStyle(
                        fontFamily = InstrumentSerifFamily,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Normal,
                        fontSize = headSize
                    )
                ) {
                    append(headlineItalic)
                }
            },
            lineHeight = headLineHeight,
            color = theme.textPrimary
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = subtext,
            style = UmbraTextStyles.BodyL,
            color = theme.textSecondary
        )

        extraContent?.invoke()
        }
    }
}

@Composable
fun UninstallWarningDialog(
    onDismiss: (dontShowAgain: Boolean) -> Unit
) {
    val theme = LocalUmbraTheme.current
    var dontShow by remember { mutableStateOf(false) }

    OverlayDialog(
        key = "uninstall_warning_dialog",
        onDismiss = { onDismiss(dontShow) }
    ) {
        AppSurface(
            shape = CircleShape,
            tone = AppSurfaceTone.RAISED,
            modifier = Modifier.size(48.dp)
        ) {
            PhIcon(
                resId = UmbraIcons.Shield,
                contentDescription = null,
                tint = theme.textPrimary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(24.dp)
            )
        }

        Text(
            text = "Vault notice",
            style = UmbraTextStyles.TitleM,
            color = theme.textPrimary
        )

        Text(
            text = "Media inside UMBRA stays strictly on this device and is deleted if you uninstall the app. Use Export or Encrypted Backup in Vault settings to back up important items.",
            style = UmbraTextStyles.BodyM,
            color = theme.textSecondary
        )

        AppCheckboxRow(
            label = "Don't show again",
            checked = dontShow,
            onCheckedChange = { dontShow = it }
        )

        AppSurface(
            shape = CircleShape,
            colorOverride = theme.accent,
            borderColorOverride = theme.accent,
            onClick = { onDismiss(dontShow) },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("uninstall_warning_ok")
        ) {
            Text(
                text = "Got it",
                style = UmbraTextStyles.BodyLSemiBold,
                color = theme.onAccent,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}
