package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.prefs.VaultSettings
import com.example.data.security.PinKeypadHelper
import com.example.ui.components.AppSurface
import com.example.ui.components.DialRedCrimson
import com.example.ui.components.DisableAutofillOnHostView
import com.example.ui.components.DisableSensitiveFieldFeatures
import com.example.ui.components.LocalUmbraHaptics
import com.example.ui.components.OverlayDialog
import com.example.ui.components.PinDotsRow
import com.example.ui.components.UmbraCrescentLogo
import com.example.ui.components.UmbraPinDialPad
import com.example.ui.components.protectFromTapjacking
import com.example.ui.components.sensitivePinKeyboardOptions
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LockScreen(
    settings: VaultSettings,
    onVerifyPin: (String, (Boolean, Long) -> Unit) -> Unit,
    onRecoveredUnlock: () -> Unit,
    onVerifyRecovery: (String, (Boolean) -> Unit) -> Unit,
    onResetVault: () -> Unit
) {
    val haptics = LocalUmbraHaptics.current
    val theme = LocalUmbraTheme.current
    val scope = rememberCoroutineScope()

    val scrambledLayout = remember(settings.pinKeypadLayoutEnc) {
        PinKeypadHelper.decryptLayoutOrFallback(settings.pinKeypadLayoutEnc)
    }

    val enteredPinState = remember { mutableStateOf("") }
    var enteredPin by enteredPinState
    var failedAttemptsLocal by remember(settings.failedAttempts) { mutableIntStateOf(settings.failedAttempts) }
    val lockoutRemainingState = remember {
        mutableLongStateOf((settings.lockoutUntilMs - System.currentTimeMillis()).coerceAtLeast(0L))
    }
    var lockoutRemainingMs by lockoutRemainingState
    val isErrorStateHolder = remember { mutableStateOf(false) }
    var isErrorState by isErrorStateHolder
    val isUnlockingStateHolder = remember { mutableStateOf(false) }
    var isUnlocking by isUnlockingStateHolder
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showForgotDialog by remember { mutableStateOf(false) }

    val shakeX = remember { Animatable(0f) }
    val dotsSlideY = remember { Animatable(if (settings.reduceMotion) 0f else -24f) }
    val dotsAlpha = remember { Animatable(if (settings.reduceMotion) 1f else 0f) }

    LaunchedEffect(Unit) {
        if (!settings.reduceMotion) {
            launch { dotsSlideY.animateTo(0f, tween(280, easing = FastOutSlowInEasing)) }
            launch { dotsAlpha.animateTo(1f, tween(220)) }
        }
    }

    LaunchedEffect(lockoutRemainingMs) {
        while (lockoutRemainingMs > 0L) {
            delay(1000L)
            lockoutRemainingMs = (lockoutRemainingMs - 1000L).coerceAtLeast(0L)
            if (lockoutRemainingMs == 0L) errorMessage = null
        }
    }

    val currentPinLength by rememberUpdatedState(settings.pinLength)
    val currentReduceMotion by rememberUpdatedState(settings.reduceMotion)
    val currentOnVerifyPin by rememberUpdatedState(onVerifyPin)

    fun triggerWrongPinFeedback(lockMs: Long) {
        isErrorStateHolder.value = true
        failedAttemptsLocal += 1
        haptics.error()

        if (lockMs > 0L) {
            lockoutRemainingState.longValue = lockMs
            errorMessage = "Locked · ${formatLockCountdown(lockMs)}"
        } else {
            val left = (5 - failedAttemptsLocal).coerceAtLeast(1)
            errorMessage = "Wrong PIN · $left ${if (left == 1) "attempt" else "attempts"} left"
        }

        scope.launch {
            if (!currentReduceMotion) {
                shakeX.animateTo(18f, tween(45))
                shakeX.animateTo(-16f, tween(45))
                shakeX.animateTo(10f, tween(45))
                shakeX.animateTo(-6f, tween(45))
                shakeX.animateTo(0f, tween(45))
            }
            delay(520L)
            enteredPinState.value = ""
            isErrorStateHolder.value = false
        }
    }

    val onDigitStable = remember {
        { digit: Char ->
            if (lockoutRemainingState.longValue <= 0L && !isErrorStateHolder.value && !isUnlockingStateHolder.value) {
                val prev = enteredPinState.value
                if (prev.length < currentPinLength) {
                    errorMessage = null
                    val updated = prev + digit
                    enteredPinState.value = updated
                    if (updated.length == currentPinLength) {
                        currentOnVerifyPin(updated) { ok, lockMs ->
                            if (ok) {
                                isUnlockingStateHolder.value = true
                            } else {
                                triggerWrongPinFeedback(lockMs)
                            }
                        }
                    }
                }
            }
        }
    }

    val onDeleteStable = remember {
        {
            if (enteredPinState.value.isNotEmpty() && !isErrorStateHolder.value && !isUnlockingStateHolder.value) {
                enteredPinState.value = enteredPinState.value.dropLast(1)
            }
        }
    }

    val onClearAllStable = remember {
        {
            if (!isErrorStateHolder.value && !isUnlockingStateHolder.value) {
                enteredPinState.value = ""
            }
        }
    }

    val dialEnabled = lockoutRemainingMs <= 0L && !isErrorState && !isUnlocking

    DisableAutofillOnHostView()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .protectFromTapjacking()
    ) {
        // Dedicated geometric vault lock pattern (custom wallpaper is strictly restricted to inside the vault)
        LockPatternBackground(isDark = theme.isDark)

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            val isCompactLandscape = maxWidth > maxHeight && maxHeight < 480.dp
            val isCompactPortrait = maxHeight < 640.dp
            if (isCompactLandscape) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.44f)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        LockHeader(
                            compact = true,
                            pinLength = settings.pinLength,
                            enteredCount = enteredPin.length,
                            lockoutRemainingMs = lockoutRemainingMs,
                            isErrorState = isErrorState,
                            isUnlocking = isUnlocking,
                            errorMessage = errorMessage,
                            shakeOffsetPx = shakeX.value,
                            dotsSlideY = dotsSlideY.value,
                            dotsAlpha = dotsAlpha.value,
                            reduceMotion = settings.reduceMotion
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(
                            onClick = { showForgotDialog = true },
                            modifier = Modifier.testTag("forgot_pin_btn")
                        ) {
                            Text(
                                text = "Forgot PIN?",
                                style = UmbraTextStyles.BodyM,
                                color = theme.textSecondary
                            )
                        }
                    }
                    PinPadSection(
                        scrambledLayout = scrambledLayout,
                        reduceMotion = settings.reduceMotion,
                        enabled = dialEnabled,
                        onDigit = onDigitStable,
                        onDelete = onDeleteStable,
                        onClearAll = onClearAllStable,
                        padModifier = Modifier
                            .weight(0.56f)
                            .fillMaxSize()
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 560.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    LockHeader(
                        compact = isCompactPortrait,
                        pinLength = settings.pinLength,
                        enteredCount = enteredPin.length,
                        lockoutRemainingMs = lockoutRemainingMs,
                        isErrorState = isErrorState,
                        isUnlocking = isUnlocking,
                        errorMessage = errorMessage,
                        shakeOffsetPx = shakeX.value,
                        dotsSlideY = dotsSlideY.value,
                        dotsAlpha = dotsAlpha.value,
                        reduceMotion = settings.reduceMotion
                    )
                    PinPadSection(
                        scrambledLayout = scrambledLayout,
                        reduceMotion = settings.reduceMotion,
                        enabled = dialEnabled,
                        onDigit = onDigitStable,
                        onDelete = onDeleteStable,
                        onClearAll = onClearAllStable,
                        padModifier = Modifier
                            .weight(1f)
                            .padding(vertical = 8.dp)
                    )
                    TextButton(
                        onClick = { showForgotDialog = true },
                        modifier = Modifier.testTag("forgot_pin_btn")
                    ) {
                        Text(
                            text = "Forgot PIN?",
                            style = UmbraTextStyles.BodyM,
                            color = theme.textSecondary
                        )
                    }
                }
            }
        }
    }

    if (showForgotDialog) {
        ForgotPinDialog(
            recoveryQuestion = settings.recoveryQuestion,
            onDismiss = { showForgotDialog = false },
            onVerifyRecovery = onVerifyRecovery,
            onResetVault = {
                showForgotDialog = false
                onResetVault()
            },
            onRecoveredUnlock = {
                showForgotDialog = false
                onRecoveredUnlock()
            }
        )
    }
}

@Composable
private fun LockPatternBackground(isDark: Boolean) {
    val baseBg = if (isDark) UmbraColors.DarkBg else UmbraColors.LightBg
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(baseBg)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val dialCenter = Offset(w * 0.5f, h * 0.58f)
                val ringColor = if (isDark) Color.White else Color.Black
                val ringAlpha = if (isDark) 0.055f else 0.050f
                val dotAlpha = if (isDark) 0.05f else 0.045f

                val topGlowBrush = Brush.radialGradient(
                    colors = listOf(
                        UmbraColors.AmbientBlue.copy(alpha = if (isDark) 0.09f else 0.10f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 0.14f),
                    radius = w * 0.85f
                )
                val bottomGlowBrush = Brush.radialGradient(
                    colors = listOf(
                        UmbraColors.AmbientPink.copy(alpha = if (isDark) 0.07f else 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.88f, h * 0.88f),
                    radius = w * 0.78f
                )

                val minSide = minOf(w, h)
                val radii = floatArrayOf(
                    minSide * 0.34f,
                    minSide * 0.48f,
                    minSide * 0.64f,
                    minSide * 0.82f
                )
                val outerRing = radii[2]
                val innerTickR = outerRing - 8.dp.toPx()
                val outerTickR = outerRing + 8.dp.toPx()
                val strokeThin = 1.dp.toPx()
                val tickAngles = FloatArray(12) { i -> (i * 30f) * (PI.toFloat() / 180f) }

                val spacing = 26.dp.toPx()
                val dotRadius = 1.1.dp.toPx()

                onDrawBehind {
                    drawRect(brush = topGlowBrush)
                    drawRect(brush = bottomGlowBrush)

                    // Subtle geometric dot lattice with radial fade away from dial center
                    var y = spacing * 0.5f
                    while (y < h) {
                        var x = spacing * 0.5f
                        while (x < w) {
                            val dx = (x - dialCenter.x) / w
                            val dy = (y - dialCenter.y) / h
                            val distSq = dx * dx + dy * dy
                            if (distSq in 0.03f..0.48f) {
                                val fade = 1f - ((distSq - 0.03f) / 0.45f)
                                drawCircle(
                                    color = ringColor.copy(alpha = dotAlpha * fade),
                                    radius = dotRadius,
                                    center = Offset(x, y)
                                )
                            }
                            x += spacing
                        }
                        y += spacing
                    }

                    // Precision concentric vault rings
                    radii.forEachIndexed { idx, r ->
                        val alphaMul = when (idx) {
                            0 -> 0.85f
                            1 -> 1.0f
                            2 -> 0.75f
                            else -> 0.45f
                        }
                        drawCircle(
                            color = ringColor.copy(alpha = ringAlpha * alphaMul),
                            radius = r,
                            center = dialCenter,
                            style = Stroke(width = strokeThin)
                        )
                    }

                    // 12 radial precision dial ticks
                    tickAngles.forEach { rad ->
                        val cosA = cos(rad)
                        val sinA = sin(rad)
                        drawLine(
                            color = ringColor.copy(alpha = ringAlpha * 1.4f),
                            start = Offset(dialCenter.x + cosA * innerTickR, dialCenter.y + sinA * innerTickR),
                            end = Offset(dialCenter.x + cosA * outerTickR, dialCenter.y + sinA * outerTickR),
                            strokeWidth = strokeThin
                        )
                    }
                }
            }
    )
}

@Composable
private fun LockHeader(
    compact: Boolean,
    pinLength: Int,
    enteredCount: Int,
    lockoutRemainingMs: Long,
    isErrorState: Boolean,
    isUnlocking: Boolean,
    errorMessage: String?,
    shakeOffsetPx: Float,
    dotsSlideY: Float,
    dotsAlpha: Float,
    reduceMotion: Boolean
) {
    val theme = LocalUmbraTheme.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(top = if (compact) 4.dp else 12.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(if (compact) 80.dp else 112.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                (if (theme.isDark) Color.White else Color.Black).copy(alpha = 0.08f),
                                Color.Transparent
                            )
                        )
                    )
            )
            UmbraCrescentLogo(
                size = if (compact) 52.dp else 72.dp,
                unlockPulse = isUnlocking
            )
        }

        Spacer(modifier = Modifier.height(if (compact) 6.dp else 10.dp))

        Text(
            text = UmbraTextStyles.serifWithItalic("Welcome ", "back"),
            style = UmbraTextStyles.displaySerif(if (compact) 28f else 34f),
            color = theme.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (lockoutRemainingMs > 0L) {
                "Locked · ${formatLockCountdown(lockoutRemainingMs)}"
            } else {
                "Enter your PIN to open UMBRA"
            },
            style = if (lockoutRemainingMs > 0L) UmbraTextStyles.NumeralsTabularM else UmbraTextStyles.Caption,
            color = if (lockoutRemainingMs > 0L) DialRedCrimson else theme.textSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(if (compact) 12.dp else 20.dp))

        PinDotsRow(
            pinLength = pinLength,
            enteredCount = enteredCount,
            isError = isErrorState,
            isSuccess = isUnlocking,
            shakeOffsetPx = shakeOffsetPx,
            reduceMotion = reduceMotion,
            modifier = Modifier.graphicsLayer {
                translationY = dotsSlideY
                alpha = dotsAlpha
            }
        )

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = when {
                lockoutRemainingMs > 0L -> "Too many attempts · try again in ${formatLockCountdown(lockoutRemainingMs)}"
                errorMessage != null -> errorMessage
                else -> " "
            },
            style = if (lockoutRemainingMs > 0L || errorMessage != null) {
                UmbraTextStyles.NumeralsTabularM
            } else {
                UmbraTextStyles.Caption
            },
            color = DialRedCrimson,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun PinPadSection(
    scrambledLayout: String,
    reduceMotion: Boolean,
    enabled: Boolean,
    onDigit: (Char) -> Unit,
    onDelete: () -> Unit,
    onClearAll: () -> Unit,
    padModifier: Modifier
) {
    UmbraPinDialPad(
        scrambledLayout = scrambledLayout,
        reduceMotion = reduceMotion,
        enabled = enabled,
        animateEntrance = true,
        onDigit = onDigit,
        onDelete = onDelete,
        onClearAll = onClearAll,
        modifier = padModifier
    )
}

private fun formatLockCountdown(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(1L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return if (m > 0) String.format(Locale.US, "%d:%02d", m, s) else "${s}s"
}

@Composable
private fun ForgotPinDialog(
    recoveryQuestion: String,
    onDismiss: () -> Unit,
    onVerifyRecovery: (String, (Boolean) -> Unit) -> Unit,
    onResetVault: () -> Unit,
    onRecoveredUnlock: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    var answer by remember { mutableStateOf("") }
    var confirmReset by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    OverlayDialog(
        key = "forgot_pin_dialog",
        onDismiss = onDismiss
    ) {
        DisableSensitiveFieldFeatures {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Vault recovery", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
                if (recoveryQuestion.isNotBlank() && !confirmReset) {
                    Text(
                        text = recoveryQuestion,
                        style = UmbraTextStyles.BodyM,
                        color = theme.textSecondary
                    )
                    OutlinedTextField(
                        value = answer,
                        onValueChange = { answer = it },
                        label = { Text("Security answer") },
                        singleLine = true,
                        keyboardOptions = sensitivePinKeyboardOptions(KeyboardType.Password),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = theme.textPrimary,
                            unfocusedTextColor = theme.textPrimary,
                            focusedBorderColor = theme.accent,
                            unfocusedBorderColor = theme.hairline,
                            focusedLabelColor = theme.textSecondary,
                            unfocusedLabelColor = theme.textSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .protectFromTapjacking()
                    )
            error?.let { Text(it, style = UmbraTextStyles.Caption, color = UmbraColors.Destructive) }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { confirmReset = true }) {
                    Text("Reset vault", color = UmbraColors.Destructive)
                }
                AppSurface(
                    shape = CircleShape,
                    colorOverride = theme.accent,
                    borderColorOverride = theme.accent,
                    onClick = {
                        onVerifyRecovery(answer) { ok ->
                            if (ok) onRecoveredUnlock() else error = "Incorrect answer"
                        }
                    }
                ) {
                    Text(
                        text = "Unlock",
                        style = UmbraTextStyles.BodyM,
                        fontWeight = FontWeight.SemiBold,
                        color = theme.onAccent,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        } else {
            Text(
                text = "No recovery answer verified. Resetting the vault permanently erases all stored media, albums, and settings.",
                style = UmbraTextStyles.BodyM,
                color = theme.textSecondary
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel", color = theme.textSecondary) }
                Spacer(modifier = Modifier.width(8.dp))
                AppSurface(
                    shape = CircleShape,
                    colorOverride = UmbraColors.Destructive,
                    borderColorOverride = UmbraColors.Destructive,
                    onClick = onResetVault
                ) {
                    Text(
                        text = "Erase & reset",
                        style = UmbraTextStyles.BodyM,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        }
            }
        }
    }
}
