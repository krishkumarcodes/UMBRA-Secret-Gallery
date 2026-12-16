package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.security.PinKeypadHelper
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

val DialRedCrimson = Color(0xFFFF3B30)

@Composable
fun PinDotsRow(
    pinLength: Int,
    enteredCount: Int,
    isError: Boolean = false,
    isSuccess: Boolean = false,
    shakeOffsetPx: Float = 0f,
    reduceMotion: Boolean = false,
    modifier: Modifier = Modifier
) {
    val theme = LocalUmbraTheme.current
    val successAlpha by animateFloatAsState(
        targetValue = if (isSuccess) 0f else 1f,
        animationSpec = tween(220),
        label = "dots_success_fade"
    )

    Row(
        modifier = modifier
            .offset { IntOffset(shakeOffsetPx.roundToInt(), 0) }
            .graphicsLayer { alpha = successAlpha },
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(pinLength) { idx ->
            val filled = idx < enteredCount || isError || isSuccess
            val popScale = remember { Animatable(1f) }

            LaunchedEffect(idx < enteredCount, reduceMotion) {
                if (idx < enteredCount && !reduceMotion) {
                    popScale.snapTo(1f)
                    popScale.animateTo(1.25f, tween(85, easing = FastOutSlowInEasing))
                    popScale.animateTo(1.0f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium))
                } else {
                    popScale.snapTo(1f)
                }
            }

            val fillColor by animateColorAsState(
                targetValue = when {
                    isError -> DialRedCrimson
                    isSuccess -> theme.success
                    filled -> theme.accent
                    else -> Color.Transparent
                },
                animationSpec = tween(120),
                label = "dot_fill"
            )
            val ringColor by animateColorAsState(
                targetValue = when {
                    isError -> DialRedCrimson
                    isSuccess -> theme.success
                    filled -> theme.accent
                    else -> (if (theme.isDark) Color.White else Color.Black).copy(alpha = if (theme.isDark) 0.35f else 0.28f)
                },
                animationSpec = tween(120),
                label = "dot_ring"
            )

            Box(
                modifier = Modifier
                    .size(14.dp)
                    .graphicsLayer {
                        scaleX = popScale.value
                        scaleY = popScale.value
                    }
                    .clip(CircleShape)
                    .background(fillColor)
                    .border(1.5.dp, ringColor, CircleShape)
            )
        }
    }
}

/**
 * Scrambled 3x4 PIN Dial Keypad (Section 3.2 & 3.3):
 * - Grid: 3 rows x 3 cols (digits 0..8 of layout) + bottom row: [blank] [digit 9] [delete]
 * - Keys: 80dp circles (24dp H gap, 18dp V gap), or 68dp (18dp H, 12dp V) on compact screens (< 660dp)
 * - Press feedback: crimson #FF3B30 ripple expanding from touch point, red ring, 0.94 scale, 450ms fade back
 * - Honors Reduce motion (simple fade instead of ripple expansion & entrance spring)
 */
@Composable
fun UmbraPinDialPad(
    scrambledLayout: String,
    reduceMotion: Boolean,
    enabled: Boolean = true,
    animateEntrance: Boolean = true,
    onDigit: (Char) -> Unit,
    onDelete: () -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val validLayout = remember(scrambledLayout) {
        if (PinKeypadHelper.isValidLayout(scrambledLayout)) scrambledLayout else PinKeypadHelper.FALLBACK_LAYOUT
    }
    val currentOnDigit by rememberUpdatedState(onDigit)
    val currentOnDelete by rememberUpdatedState(onDelete)
    val currentOnClearAll by rememberUpdatedState(onClearAll)
    val deleteClick = remember { { currentOnDelete() } }
    val clearAllClick = remember { { currentOnClearAll() } }

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val compact = maxHeight < 390.dp || maxWidth < 310.dp
        val vGap = if (maxHeight < 280.dp) 8.dp else if (compact) 12.dp else 18.dp
        val maxKeyForHeight = ((maxHeight - vGap * 3f - 8.dp) / 4f).coerceAtLeast(48.dp)
        val keySize = if (compact) minOf(68.dp, maxKeyForHeight) else 80.dp
        val hGap = if (compact) 18.dp else 24.dp
        val fontSize = (keySize.value * 0.36f).coerceIn(18f, 30f).sp
        val digitStyle = remember { androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum") }

        Column(
            verticalArrangement = Arrangement.spacedBy(vGap),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            for (rowIndex in 0..2) {
                Row(horizontalArrangement = Arrangement.spacedBy(hGap)) {
                    for (colIndex in 0..2) {
                        val keyIdx = rowIndex * 3 + colIndex
                        val digit = validLayout[keyIdx]
                        val digitClick = remember(digit) { { currentOnDigit(digit) } }
                        DialKeyButton(
                            keySize = keySize,
                            index = keyIdx,
                            animateEntrance = animateEntrance,
                            reduceMotion = reduceMotion,
                            enabled = enabled,
                            testTag = "pin_key_$digit",
                            contentDesc = "Digit $digit",
                            onClick = digitClick
                        ) { textColor ->
                            Text(
                                text = digit.toString(),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = fontSize,
                                maxLines = 1,
                                style = digitStyle,
                                color = textColor
                            )
                        }
                    }
                }
            }

            // Bottom row: [empty space] [tenth digit] [delete]
            val tenthDigit = validLayout[9]
            val tenthDigitClick = remember(tenthDigit) { { currentOnDigit(tenthDigit) } }
            Row(
                horizontalArrangement = Arrangement.spacedBy(hGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.size(keySize))

                DialKeyButton(
                    keySize = keySize,
                    index = 9,
                    animateEntrance = animateEntrance,
                    reduceMotion = reduceMotion,
                    enabled = enabled,
                    testTag = "pin_key_$tenthDigit",
                    contentDesc = "Digit $tenthDigit",
                    onClick = tenthDigitClick
                ) { textColor ->
                    Text(
                        text = tenthDigit.toString(),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = fontSize,
                        maxLines = 1,
                        style = digitStyle,
                        color = textColor
                    )
                }

                DialKeyButton(
                    keySize = keySize,
                    index = 10,
                    animateEntrance = animateEntrance,
                    reduceMotion = reduceMotion,
                    enabled = enabled,
                    testTag = "pin_key_delete",
                    contentDesc = "Delete digit",
                    onClick = deleteClick,
                    onLongClick = clearAllClick
                ) { textColor ->
                    PhIcon(
                        resId = UmbraIcons.Backspace,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(if (compact) 24.dp else 26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DialKeyButton(
    keySize: Dp,
    index: Int,
    animateEntrance: Boolean,
    reduceMotion: Boolean,
    enabled: Boolean,
    testTag: String,
    contentDesc: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    content: @Composable (textColor: Color) -> Unit
) {
    val theme = LocalUmbraTheme.current
    val haptics = LocalUmbraHaptics.current
    val viewConfig = LocalViewConfiguration.current
    val scope = rememberCoroutineScope()
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)

    val enterScale = remember { Animatable(if (animateEntrance && !reduceMotion) 0.86f else 1f) }
    val enterAlpha = remember { Animatable(if (animateEntrance) 0f else 1f) }

    LaunchedEffect(animateEntrance, reduceMotion) {
        if (animateEntrance) {
            delay(index * 12L)
            if (reduceMotion) {
                enterScale.snapTo(1f)
                enterAlpha.animateTo(1f, tween(140))
            } else {
                launch { enterAlpha.animateTo(1f, tween(140, easing = FastOutSlowInEasing)) }
                launch { enterScale.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)) }
            }
        }
    }

    val flashProgress = remember { Animatable(0f) }
    val rippleProgress = remember { Animatable(0f) }
    val keyScale = remember { Animatable(1f) }
    var touchOrigin by remember { mutableStateOf<Offset?>(null) }
    var isPressedLight by remember { mutableStateOf(false) }
    var flashJob by remember { mutableStateOf<Job?>(null) }

    val baseRingBrush = remember(theme.isDark) {
        val c = if (theme.isDark) Color.White else Color.Black
        Brush.linearGradient(
            listOf(c.copy(alpha = if (theme.isDark) 0.16f else 0.12f), c.copy(alpha = 0.03f))
        )
    }

    // Never read flashProgress.value during composition: dark stays constant White;
    // light only toggles cleanly on discrete press state (zero per-frame recomposition).
    val contentTint = if (theme.isDark || isPressedLight) Color.White else theme.textPrimary

    Box(
        modifier = Modifier
            .size(keySize)
            .testTag(testTag)
            .semantics {
                role = Role.Button
                contentDescription = contentDesc
            }
            .graphicsLayer {
                val sc = enterScale.value * keyScale.value
                scaleX = sc
                scaleY = sc
                alpha = enterAlpha.value
            }
            .clip(CircleShape)
            .background(theme.surfaceRaised)
            .border(width = 1.dp, brush = baseRingBrush, shape = CircleShape)
            .pointerInput(enabled, reduceMotion) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    touchOrigin = down.position
                    haptics.tick()
                    if (!theme.isDark) isPressedLight = true

                    flashJob?.cancel()
                    flashJob = scope.launch {
                        flashProgress.snapTo(1f)
                        if (!reduceMotion) {
                            launch { keyScale.animateTo(0.94f, tween(60, easing = FastOutSlowInEasing)) }
                            launch {
                                rippleProgress.snapTo(0.22f)
                                rippleProgress.animateTo(1f, tween(170, easing = FastOutSlowInEasing))
                            }
                        } else {
                            rippleProgress.snapTo(1f)
                        }
                    }

                    var longPressed = false
                    var up = if (currentOnLongClick != null) {
                        withTimeoutOrNull(viewConfig.longPressTimeoutMillis) {
                            waitForUpOrCancellation()
                        }
                    } else {
                        waitForUpOrCancellation()
                    }
                    if (up == null && currentOnLongClick != null) {
                        longPressed = true
                        haptics.bump()
                        currentOnLongClick?.invoke()
                        up = waitForUpOrCancellation()
                    }

                    if (!longPressed && up != null) {
                        currentOnClick()
                    }

                    flashJob = scope.launch {
                        if (!reduceMotion) {
                            launch { keyScale.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)) }
                        }
                        flashProgress.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
                        isPressedLight = false
                        rippleProgress.snapTo(0f)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val f = flashProgress.value
            if (f > 0.005f) {
                if (reduceMotion) {
                    drawCircle(
                        color = DialRedCrimson.copy(alpha = 0.62f * f),
                        radius = size.maxDimension
                    )
                } else {
                    val origin = touchOrigin ?: Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = hypot(size.width, size.height) * 0.78f
                    val radius = maxRadius * rippleProgress.value.coerceIn(0.22f, 1f)
                    drawCircle(
                        color = DialRedCrimson.copy(alpha = 0.62f * f),
                        radius = radius,
                        center = origin
                    )
                }
                val strokePx = 1.5.dp.toPx()
                drawCircle(
                    color = DialRedCrimson.copy(alpha = 0.90f * f),
                    radius = (size.minDimension - strokePx) * 0.5f,
                    style = Stroke(width = strokePx)
                )
            }
        }
        content(contentTint)
    }
}

enum class PinFlowMode {
    SET_PIN,
    CHANGE_PIN,
    TURN_OFF_PIN,
    VERIFY_ONLY
}

/**
 * Full-screen opaque modal PIN setup / change / verify / turn-off flow (zero system keyboard!).
 * Always uses the scrambled dial keypad. Generates a new scrambled layout when creating/changing the PIN.
 */
@Composable
fun UmbraPinFlowDialog(
    mode: PinFlowMode,
    currentPinLength: Int,
    existingEncryptedLayout: String,
    reduceMotion: Boolean,
    titleOverride: String? = null,
    subtitleOverride: String? = null,
    skipRecoveryPrompt: Boolean = false,
    onVerifyCurrentPin: (pin: String, onResult: (Boolean) -> Unit) -> Unit = { _, cb -> cb(true) },
    onDismiss: () -> Unit,
    onComplete: (newPin: String?, newLength: Int, newLayout: String, recoveryQ: String?, recoveryA: String?) -> Unit
) {
    val theme = LocalUmbraTheme.current
    val haptics = LocalUmbraHaptics.current
    val scope = rememberCoroutineScope()

    val existingLayout = remember(existingEncryptedLayout) {
        PinKeypadHelper.decryptLayoutOrFallback(existingEncryptedLayout)
    }
    val generatedNewLayout = remember { PinKeypadHelper.generateScrambledLayout() }

    // Steps: 0 = Verify current, 1 = Enter new, 2 = Confirm new, 3 = Optional recovery Q&A (SET_PIN only)
    var step by remember(mode) {
        mutableIntStateOf(
            when (mode) {
                PinFlowMode.CHANGE_PIN, PinFlowMode.TURN_OFF_PIN, PinFlowMode.VERIFY_ONLY -> 0
                PinFlowMode.SET_PIN -> 1
            }
        )
    }
    var selectedLength by remember(mode, currentPinLength) {
        mutableIntStateOf(if (mode == PinFlowMode.SET_PIN) 4 else currentPinLength.coerceIn(4, 6))
    }
    var entered by remember { mutableStateOf("") }
    var firstNewPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isErrorState by remember { mutableStateOf(false) }
    var showRecoveryPrompt by remember { mutableStateOf(false) }
    var recoveryQuestion by remember { mutableStateOf("") }
    var recoveryAnswer by remember { mutableStateOf("") }
    val shakeX = remember { Animatable(0f) }

    val activePinLength = if (step == 0) currentPinLength else selectedLength
    val activeLayout = if (step == 0) existingLayout else generatedNewLayout

    fun triggerError(msg: String) {
        isErrorState = true
        errorMsg = msg
        haptics.error()
        scope.launch {
            if (!reduceMotion) {
                shakeX.animateTo(18f, tween(45))
                shakeX.animateTo(-16f, tween(45))
                shakeX.animateTo(10f, tween(45))
                shakeX.animateTo(0f, tween(45))
            }
            delay(550L)
            entered = ""
            isErrorState = false
        }
    }

    fun handleDigit(d: Char) {
        if (isErrorState || entered.length >= activePinLength) return
        val next = entered + d
        entered = next
        errorMsg = null
        if (next.length == activePinLength) {
            when (step) {
                0 -> {
                    onVerifyCurrentPin(next) { ok ->
                        if (ok) {
                            when (mode) {
                                PinFlowMode.TURN_OFF_PIN -> onComplete(null, currentPinLength, "", null, null)
                                PinFlowMode.VERIFY_ONLY -> onComplete(next, currentPinLength, existingLayout, null, null)
                                PinFlowMode.CHANGE_PIN -> {
                                    entered = ""
                                    step = 1
                                }
                                PinFlowMode.SET_PIN -> Unit
                            }
                        } else {
                            triggerError("Wrong PIN")
                        }
                    }
                }
                1 -> {
                    firstNewPin = next
                    entered = ""
                    step = 2
                }
                2 -> {
                    if (next == firstNewPin) {
                        if (mode == PinFlowMode.SET_PIN && !skipRecoveryPrompt) {
                            showRecoveryPrompt = true
                        } else {
                            onComplete(next, selectedLength, activeLayout, null, null)
                        }
                    } else {
                        triggerError("PINs do not match")
                        firstNewPin = ""
                        scope.launch {
                            delay(600L)
                            step = 1
                        }
                    }
                }
            }
        }
    }

    OverlayFullscreen(
        key = "pin_flow_overlay",
        onDismiss = onDismiss
    ) {
        BackHandler(onBack = onDismiss)
        DisableSensitiveFieldFeatures {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .protectFromTapjacking()
                    .background(theme.bg)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
            AppCircleButton(
                iconRes = UmbraIcons.Close,
                contentDescription = "Close",
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd)
            )

            if (!showRecoveryPrompt) {
                val headline = when {
                    titleOverride != null && step == 0 -> titleOverride
                    step == 0 && mode == PinFlowMode.TURN_OFF_PIN -> "Turn off PIN"
                    step == 0 -> "Enter current PIN"
                    step == 1 -> if (mode == PinFlowMode.CHANGE_PIN) "Create new PIN" else "Create your PIN"
                    else -> "Confirm your PIN"
                }
                val sub = when {
                    subtitleOverride != null && step == 0 -> subtitleOverride
                    step == 0 -> "Enter your $currentPinLength-digit PIN to continue"
                    step == 1 -> "Remember this keypad layout — it stays consistent"
                    else -> "Enter the same $selectedLength-digit PIN again"
                }

                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    val isLandscapeCompact = maxWidth > maxHeight && maxHeight < 480.dp
                    if (isLandscapeCompact) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 760.dp)
                                .padding(top = 40.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(0.45f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = headline,
                                    style = UmbraTextStyles.displaySerif(28f),
                                    color = theme.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = sub,
                                    style = UmbraTextStyles.Caption,
                                    color = theme.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                                if (step == 1 && (mode == PinFlowMode.SET_PIN || mode == PinFlowMode.CHANGE_PIN)) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(4, 6).forEach { len ->
                                            AppChip(
                                                label = "$len digits",
                                                selected = selectedLength == len,
                                                onClick = {
                                                    selectedLength = len
                                                    entered = ""
                                                    errorMsg = null
                                                }
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                PinDotsRow(
                                    pinLength = activePinLength,
                                    enteredCount = entered.length,
                                    isError = isErrorState,
                                    shakeOffsetPx = shakeX.value,
                                    reduceMotion = reduceMotion
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = errorMsg ?: " ",
                                    style = UmbraTextStyles.Caption,
                                    color = DialRedCrimson,
                                    textAlign = TextAlign.Center
                                )
                            }
                            UmbraPinDialPad(
                                scrambledLayout = activeLayout,
                                reduceMotion = reduceMotion,
                                enabled = !isErrorState,
                                animateEntrance = true,
                                onDigit = ::handleDigit,
                                onDelete = {
                                    if (entered.isNotEmpty() && !isErrorState) {
                                        entered = entered.dropLast(1)
                                    }
                                },
                                onClearAll = {
                                    if (!isErrorState) entered = ""
                                },
                                modifier = Modifier
                                    .weight(0.55f)
                                    .fillMaxHeight()
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 560.dp)
                                .padding(top = 48.dp, bottom = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = headline,
                                    style = UmbraTextStyles.displaySerif(32f),
                                    color = theme.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = sub,
                                    style = UmbraTextStyles.Caption,
                                    color = theme.textSecondary,
                                    textAlign = TextAlign.Center
                                )

                                // 4 / 6 digit segmented control on step 1
                                if (step == 1 && (mode == PinFlowMode.SET_PIN || mode == PinFlowMode.CHANGE_PIN)) {
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(4, 6).forEach { len ->
                                            AppChip(
                                                label = "$len digits",
                                                selected = selectedLength == len,
                                                onClick = {
                                                    selectedLength = len
                                                    entered = ""
                                                    errorMsg = null
                                                }
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(22.dp))
                                PinDotsRow(
                                    pinLength = activePinLength,
                                    enteredCount = entered.length,
                                    isError = isErrorState,
                                    shakeOffsetPx = shakeX.value,
                                    reduceMotion = reduceMotion
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = errorMsg ?: " ",
                                    style = UmbraTextStyles.Caption,
                                    color = DialRedCrimson
                                )
                            }

                            UmbraPinDialPad(
                                scrambledLayout = activeLayout,
                                reduceMotion = reduceMotion,
                                enabled = !isErrorState,
                                animateEntrance = true,
                                onDigit = ::handleDigit,
                                onDelete = {
                                    if (entered.isNotEmpty() && !isErrorState) {
                                        entered = entered.dropLast(1)
                                    }
                                },
                                onClearAll = {
                                    if (!isErrorState) entered = ""
                                },
                                modifier = Modifier.weight(1f)
                            )

                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            } else {
                // Optional recovery question card (never auto-opens keyboard unless user taps field)
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    AppSurface(
                        shape = RoundedCornerShape(28.dp),
                        tone = AppSurfaceTone.OPAQUE_SHEET,
                        modifier = Modifier
                            .widthIn(max = 380.dp)
                            .fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Recovery question",
                                style = UmbraTextStyles.TitleM,
                                color = theme.textPrimary
                            )
                            Text(
                                text = "Optional fallback if you ever forget your PIN.",
                                style = UmbraTextStyles.BodyM,
                                color = theme.textSecondary
                            )
                            val fieldColors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = theme.textPrimary,
                                unfocusedTextColor = theme.textPrimary,
                                focusedBorderColor = theme.accent,
                                unfocusedBorderColor = theme.hairline,
                                focusedLabelColor = theme.textSecondary,
                                unfocusedLabelColor = theme.textSecondary
                            )
                            OutlinedTextField(
                                value = recoveryQuestion,
                                onValueChange = { recoveryQuestion = it },
                                label = { Text("Security question (optional)") },
                                singleLine = true,
                                keyboardOptions = sensitivePinKeyboardOptions(KeyboardType.Text),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = recoveryAnswer,
                                onValueChange = { recoveryAnswer = it },
                                label = { Text("Answer (optional)") },
                                singleLine = true,
                                keyboardOptions = sensitivePinKeyboardOptions(KeyboardType.Password),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = {
                                        onComplete(firstNewPin, selectedLength, generatedNewLayout, null, null)
                                    }
                                ) {
                                    Text("Skip", color = theme.textSecondary)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                AppSurface(
                                    shape = CircleShape,
                                    colorOverride = theme.accent,
                                    borderColorOverride = theme.accent,
                                    onClick = {
                                        onComplete(
                                            firstNewPin,
                                            selectedLength,
                                            generatedNewLayout,
                                            recoveryQuestion.trim().takeIf { it.isNotBlank() },
                                            recoveryAnswer.trim().takeIf { it.isNotBlank() }
                                        )
                                    }
                                ) {
                                    Text(
                                        text = "Save",
                                        style = UmbraTextStyles.BodyM,
                                        fontWeight = FontWeight.SemiBold,
                                        color = theme.onAccent,
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}
