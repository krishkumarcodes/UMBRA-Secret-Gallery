package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.prefs.VaultSettings
import com.example.data.security.PinKeypadHelper
import com.example.ui.components.AppSurface
import com.example.ui.components.DialRedCrimson
import com.example.ui.components.OverlayDialog
import com.example.ui.components.PinDotsRow
import com.example.ui.components.UmbraCrescentLogo
import com.example.ui.components.UmbraPinDialPad
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LockScreen(
    settings: VaultSettings,
    onVerifyPin: (String, (Boolean, Long) -> Unit) -> Unit,
    onRecoveredUnlock: () -> Unit,
    onVerifyRecovery: (String, (Boolean) -> Unit) -> Unit,
    onResetVault: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val theme = LocalUmbraTheme.current
    val scope = rememberCoroutineScope()

    val scrambledLayout = remember(settings.pinKeypadLayoutEnc) {
        PinKeypadHelper.decryptLayoutOrFallback(settings.pinKeypadLayoutEnc)
    }

    var enteredPin by remember { mutableStateOf("") }
    var failedAttemptsLocal by remember(settings.failedAttempts) { mutableIntStateOf(settings.failedAttempts) }
    var lockoutRemainingMs by remember {
        mutableLongStateOf((settings.lockoutUntilMs - System.currentTimeMillis()).coerceAtLeast(0L))
    }
    var isErrorState by remember { mutableStateOf(false) }
    var isUnlocking by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showForgotDialog by remember { mutableStateOf(false) }

    val shakeX = remember { Animatable(0f) }
    val dotsSlideY = remember { Animatable(if (settings.reduceMotion) 0f else -28f) }
    val dotsAlpha = remember { Animatable(if (settings.reduceMotion) 1f else 0f) }

    LaunchedEffect(Unit) {
        if (!settings.reduceMotion) {
            delay(80L)
            launch { dotsSlideY.animateTo(0f, tween(340, easing = FastOutSlowInEasing)) }
            launch { dotsAlpha.animateTo(1f, tween(260)) }
        }
    }

    LaunchedEffect(lockoutRemainingMs) {
        while (lockoutRemainingMs > 0L) {
            delay(1000L)
            lockoutRemainingMs = (lockoutRemainingMs - 1000L).coerceAtLeast(0L)
            if (lockoutRemainingMs == 0L) errorMessage = null
        }
    }

    fun formatCountdown(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(1L)
        val m = totalSec / 60L
        val s = totalSec % 60L
        return if (m > 0) String.format("%d:%02d", m, s) else "${s}s"
    }

    fun triggerWrongPinFeedback(lockMs: Long) {
        isErrorState = true
        failedAttemptsLocal += 1
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)

        if (lockMs > 0L) {
            lockoutRemainingMs = lockMs
            errorMessage = "Locked · ${formatCountdown(lockMs)}"
        } else {
            val left = (5 - failedAttemptsLocal).coerceAtLeast(1)
            errorMessage = "Wrong PIN · $left ${if (left == 1) "attempt" else "attempts"} left"
        }

        scope.launch {
            if (!settings.reduceMotion) {
                shakeX.animateTo(18f, tween(45))
                shakeX.animateTo(-16f, tween(45))
                shakeX.animateTo(10f, tween(45))
                shakeX.animateTo(-6f, tween(45))
                shakeX.animateTo(0f, tween(45))
            }
            delay(600L)
            enteredPin = ""
            isErrorState = false
        }
    }

    fun appendDigit(digit: Char) {
        if (lockoutRemainingMs > 0L || isErrorState || isUnlocking) return
        if (enteredPin.length >= settings.pinLength) return
        errorMessage = null
        val updated = enteredPin + digit
        enteredPin = updated
        if (updated.length == settings.pinLength) {
            onVerifyPin(updated) { ok, lockMs ->
                if (ok) {
                    isUnlocking = true
                } else {
                    triggerWrongPinFeedback(lockMs)
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top section: Logo with soft halo + Welcome back + Caption + Dots
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 12.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(112.dp)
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
                        size = 72.dp,
                        unlockPulse = isUnlocking
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = UmbraTextStyles.serifWithItalic("Welcome ", "back"),
                    style = UmbraTextStyles.displaySerif(34f),
                    color = theme.textPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (lockoutRemainingMs > 0L) {
                        "Locked · ${formatCountdown(lockoutRemainingMs)}"
                    } else {
                        "Enter your PIN to open UMBRA"
                    },
                    style = UmbraTextStyles.Caption,
                    color = if (lockoutRemainingMs > 0L) DialRedCrimson else theme.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                PinDotsRow(
                    pinLength = settings.pinLength,
                    enteredCount = enteredPin.length,
                    isError = isErrorState,
                    isSuccess = isUnlocking,
                    shakeOffsetPx = shakeX.value,
                    reduceMotion = settings.reduceMotion,
                    modifier = Modifier.graphicsLayer {
                        translationY = dotsSlideY.value
                        alpha = dotsAlpha.value
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = when {
                        lockoutRemainingMs > 0L -> "Too many attempts · try again in ${formatCountdown(lockoutRemainingMs)}"
                        errorMessage != null -> errorMessage!!
                        else -> " "
                    },
                    style = UmbraTextStyles.Caption,
                    color = DialRedCrimson,
                    textAlign = TextAlign.Center
                )
            }

            // Center: Scrambled 3x4 PIN Dial Keypad
            UmbraPinDialPad(
                scrambledLayout = scrambledLayout,
                reduceMotion = settings.reduceMotion,
                enabled = lockoutRemainingMs <= 0L && !isErrorState && !isUnlocking,
                animateEntrance = true,
                onDigit = ::appendDigit,
                onDelete = {
                    if (enteredPin.isNotEmpty() && !isErrorState && !isUnlocking) {
                        enteredPin = enteredPin.dropLast(1)
                    }
                },
                onClearAll = {
                    if (!isErrorState && !isUnlocking) {
                        enteredPin = ""
                    }
                },
                modifier = Modifier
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
                modifier = Modifier.fillMaxWidth()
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
