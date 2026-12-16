package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.rememberAsyncImagePainter
import com.example.data.db.MediaItem
import com.example.data.prefs.VaultSettings
import com.example.data.vault.VaultThumbKey
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.FormatUtils
import com.example.ui.components.GlassCircleButton
import com.example.ui.components.GlassSurface
import com.example.ui.components.LocalOverlayController
import com.example.ui.components.LocalUmbraHaptics
import com.example.ui.components.PhIcon
import com.example.ui.components.UmbraIcons
import com.example.ui.components.UmbraMenuItem
import com.example.ui.components.UmbraSlider
import com.example.ui.components.ZoomableTransformState
import com.example.ui.components.rememberZoomableTransformState
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

private enum class VideoGestureAxis {
    PINCH,
    PAN,
    HORIZ_PAGER,
    VERT_DISMISS,
    VERT_PANEL,
    VERT_BRIGHTNESS,
    VERT_VOLUME
}

/**
 * Video page inside the viewer's HorizontalPager (§8):
 * - Uses ONE shared [exoPlayer] owned by [MediaViewerScreen]
 * - Shows cached 768px poster frame immediately until the first video frame renders
 * - Unified gesture arbitration: pinch zoom (1x..5x) + pan, double-tap L/R ±10s or center play/pause,
 *   single-tap chrome toggle, horizontal pager handoff, brightness/volume & swipe-down/up Quick panel
 * - Custom UmbraSlider seekbar + Sora 12sp times + centered 72dp Play button when paused & chrome hidden
 */
@OptIn(UnstableApi::class)
@Composable
fun VaultVideoPlayerPage(
    item: MediaItem,
    exoPlayer: ExoPlayer,
    settings: VaultSettings,
    thumbVersion: Int = 0,
    isActivePage: Boolean,
    isFirstFrameReady: Boolean,
    playbackError: String?,
    chromeVisible: Boolean,
    zoomState: ZoomableTransformState = rememberZoomableTransformState(item.id),
    subtitleUri: Uri?,
    onSubtitleSelected: (Uri?) -> Unit,
    onTapToggleChrome: () -> Unit,
    onInteractionActive: () -> Unit,
    onPagerDragStart: () -> Unit,
    onPagerDrag: (Float) -> Unit,
    onPagerDragEnd: (Float) -> Unit,
    onVerticalDismissDrag: (Float) -> Unit,
    onVerticalDismissEnd: (Float, Float) -> Unit,
    onVerticalPanelDragStart: () -> Unit = {},
    onVerticalPanelDrag: (Float) -> Unit = {},
    onVerticalPanelDragEnd: (Float, Float) -> Unit = { _, _ -> },
    onVerticalPanelSwipeUp: () -> Unit,
    topGuardPx: Float = 0f,
    bottomChromeGuardPx: Float = 0f,
    onExportVideo: () -> Unit,
    onEnterPip: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val theme = LocalUmbraTheme.current
    val overlay = LocalOverlayController.current
    val haptics = LocalUmbraHaptics.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var isPlaying by remember { mutableStateOf(false) }
    var currentPosMs by remember(item.id) { mutableLongStateOf(if (settings.resumePlayback) item.lastPlayedPosition else 0L) }
    var durationMs by remember(item.id) { mutableLongStateOf(item.duration.coerceAtLeast(1L)) }
    var isScrubbingSeek by remember { mutableStateOf(false) }
    var scrubPosMs by remember { mutableLongStateOf(0L) }

    var speed by remember { mutableFloatStateOf(settings.defaultPlaybackSpeed) }
    var loop by remember { mutableStateOf(settings.loopVideo) }
    var muted by remember { mutableStateOf(false) }
    var zoomMode by remember {
        mutableIntStateOf(
            if (settings.defaultViewerFill) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            else AspectRatioFrameLayout.RESIZE_MODE_FIT
        )
    }
    var gestureHudText by remember { mutableStateOf<String?>(null) }
    var seekSkipFeedback by remember { mutableStateOf<Boolean?>(null) } // false = -10s, true = +10s
    var isLandscape by remember { mutableStateOf(false) }
    var selectedAudioTrackIdx by remember { mutableIntStateOf(0) }

    var speedButtonBounds by remember { mutableStateOf(Rect.Zero) }
    var audioButtonBounds by remember { mutableStateOf(Rect.Zero) }

    val currentOnTap by rememberUpdatedState(onTapToggleChrome)
    val currentOnInteractionActive by rememberUpdatedState(onInteractionActive)
    val currentOnPagerStart by rememberUpdatedState(onPagerDragStart)
    val currentOnPagerDrag by rememberUpdatedState(onPagerDrag)
    val currentOnPagerEnd by rememberUpdatedState(onPagerDragEnd)
    val currentOnDismissDrag by rememberUpdatedState(onVerticalDismissDrag)
    val currentOnDismissEnd by rememberUpdatedState(onVerticalDismissEnd)
    val currentOnPanelDragStart by rememberUpdatedState(onVerticalPanelDragStart)
    val currentOnPanelDrag by rememberUpdatedState(onVerticalPanelDrag)
    val currentOnPanelDragEnd by rememberUpdatedState(onVerticalPanelDragEnd)
    val currentOnPanelSwipeUp by rememberUpdatedState(onVerticalPanelSwipeUp)

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE || event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                if (exoPlayer.isPlaying) exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val subtitleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> onSubtitleSelected(uri) }

    LaunchedEffect(seekSkipFeedback) {
        if (seekSkipFeedback != null) {
            delay(550L)
            seekSkipFeedback = null
        }
    }

    LaunchedEffect(isActivePage, exoPlayer) {
        if (isActivePage) {
            exoPlayer.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            exoPlayer.playbackParameters = PlaybackParameters(speed)
            exoPlayer.volume = if (muted) 0f else 1f
            while (isActivePage) {
                isPlaying = exoPlayer.isPlaying
                if (!isScrubbingSeek) {
                    currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                }
                if (exoPlayer.duration > 0) durationMs = exoPlayer.duration
                delay(220L)
            }
        } else {
            isPlaying = false
        }
    }

    DisposableEffect(item.id) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    var activeAnimJob by remember { mutableStateOf<Job?>(null) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val slopPx = with(density) { 8.dp.toPx() }
        val bottomGuardPx = max(with(density) { 24.dp.toPx() }, bottomChromeGuardPx)

        LaunchedEffect(item.id) {
            zoomState.minScale = 1f
            zoomState.maxScale = 5f
        }

        fun maxPanFor(s: Float): Pair<Float, Float> {
            return max(0f, boxW * (s - 1f) / 2f) to max(0f, boxH * (s - 1f) / 2f)
        }

        val gestureMod = Modifier.pointerInput(item.id, isActivePage, settings.gestureBrightnessVolume, topGuardPx, bottomGuardPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (down.position.y < topGuardPx || down.position.y > size.height - bottomGuardPx) return@awaitEachGesture
                activeAnimJob?.cancel()

                val center = Offset(size.width / 2f, size.height / 2f)
                val tracker = VelocityTracker()
                tracker.addPosition(down.uptimeMillis, down.position)

                var axis: VideoGestureAxis? = null
                var movedPastSlop = false
                var cumDx = 0f
                var cumDy = 0f
                var wasMultiTouch = false

                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) {
                        val lastUp = event.changes.firstOrNull()
                        val vel = tracker.calculateVelocity()
                        when (axis) {
                            VideoGestureAxis.PINCH, VideoGestureAxis.PAN -> {
                                activeAnimJob = scope.launch {
                                    val targetS = zoomState.scale.coerceIn(1f, 5f)
                                    val (mx, my) = maxPanFor(targetS)
                                    val tx = if (targetS <= 1.01f) 0f else zoomState.offsetX.coerceIn(-mx, mx)
                                    val ty = if (targetS <= 1.01f) 0f else zoomState.offsetY.coerceIn(-my, my)
                                    if (abs(targetS - zoomState.scale) > 0.01f || tx != zoomState.offsetX || ty != zoomState.offsetY) {
                                        val s0 = zoomState.scale
                                        val x0 = zoomState.offsetX
                                        val y0 = zoomState.offsetY
                                        val anim = Animatable(0f)
                                        anim.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.86f)) {
                                            zoomState.scale = s0 + (targetS - s0) * value
                                            zoomState.offsetX = x0 + (tx - x0) * value
                                            zoomState.offsetY = y0 + (ty - y0) * value
                                        }
                                    } else if (axis == VideoGestureAxis.PAN && hypot(vel.x, vel.y) > 180f) {
                                        val decay = exponentialDecay<Float>(frictionMultiplier = 2.6f)
                                        launch {
                                            Animatable(zoomState.offsetX).animateDecay(vel.x, decay) {
                                                zoomState.offsetX = value.coerceIn(-mx, mx)
                                            }
                                        }
                                        launch {
                                            Animatable(zoomState.offsetY).animateDecay(vel.y, decay) {
                                                zoomState.offsetY = value.coerceIn(-my, my)
                                            }
                                        }
                                    }
                                    zoomState.isInteracting = false
                                }
                            }
                            VideoGestureAxis.HORIZ_PAGER -> if (zoomState.isZoomed) currentOnPagerEnd(vel.x)
                            VideoGestureAxis.VERT_DISMISS -> currentOnDismissEnd(cumDy.coerceAtLeast(0f), vel.y)
                            VideoGestureAxis.VERT_PANEL -> currentOnPanelDragEnd((-cumDy).coerceAtLeast(0f), vel.y)
                            VideoGestureAxis.VERT_BRIGHTNESS, VideoGestureAxis.VERT_VOLUME -> {
                                gestureHudText = null
                            }
                            null -> {
                                if (!movedPastSlop && !wasMultiTouch && lastUp != null) {
                                    val tapPos = lastUp.position
                                    val secondDown = try {
                                        withTimeout(viewConfiguration.doubleTapTimeoutMillis) {
                                            awaitFirstDown(requireUnconsumed = false)
                                        }
                                    } catch (_: PointerEventTimeoutCancellationException) {
                                        null
                                    }
                                    if (secondDown == null) {
                                        currentOnTap()
                                    } else {
                                        var secondMoved = false
                                        while (true) {
                                            val ev2 = awaitPointerEvent()
                                            val ch2 = ev2.changes.firstOrNull { it.id == secondDown.id } ?: break
                                            if (hypot(ch2.position.x - secondDown.position.x, ch2.position.y - secondDown.position.y) > slopPx) {
                                                secondMoved = true
                                            }
                                            if (!ch2.pressed) {
                                                if (!secondMoved && isActivePage) {
                                                    val thirdW = size.width / 3f
                                                    when {
                                                        tapPos.x < thirdW -> {
                                                            haptics.tick()
                                                            val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                                            exoPlayer.seekTo(target)
                                                            currentPosMs = target
                                                            seekSkipFeedback = false
                                                        }
                                                        tapPos.x > thirdW * 2f -> {
                                                            haptics.tick()
                                                            val target = (exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs)
                                                            exoPlayer.seekTo(target)
                                                            currentPosMs = target
                                                            seekSkipFeedback = true
                                                        }
                                                        else -> {
                                                            haptics.tick()
                                                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                                        }
                                                    }
                                                }
                                                break
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        break
                    }

                    if (pressed.size >= 2) {
                        wasMultiTouch = true
                        axis = VideoGestureAxis.PINCH
                        zoomState.isInteracting = true
                        currentOnInteractionActive()
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        val centroid = event.calculateCentroid(useCurrent = false)
                        if (zoom != 1f || pan != Offset.Zero) {
                            val oldS = zoomState.scale
                            val newS = (oldS * zoom).coerceIn(0.85f, 5.75f)
                            val ratio = newS / oldS.coerceAtLeast(0.01f)
                            val (mx, my) = maxPanFor(newS)
                            val overscroll = with(density) { 36.dp.toPx() }
                            zoomState.scale = newS
                            zoomState.offsetX = (zoomState.offsetX * ratio + (centroid.x - center.x) * (1f - ratio) + pan.x)
                                .coerceIn(-mx - overscroll, mx + overscroll)
                            zoomState.offsetY = (zoomState.offsetY * ratio + (centroid.y - center.y) * (1f - ratio) + pan.y)
                                .coerceIn(-my - overscroll, my + overscroll)
                        }
                        pressed.forEach { it.consume() }
                        continue
                    }

                    val change = pressed.first()
                    tracker.addPosition(change.uptimeMillis, change.position)
                    val delta = if (wasMultiTouch && axis == VideoGestureAxis.PINCH) {
                        axis = if (zoomState.scale > 1.02f) VideoGestureAxis.PAN else null
                        wasMultiTouch = false
                        Offset.Zero
                    } else {
                        change.positionChange()
                    }
                    cumDx += delta.x
                    cumDy += delta.y

                    if (axis == null) {
                        if (hypot(cumDx, cumDy) > slopPx) {
                            movedPastSlop = true
                            val atRest = zoomState.scale <= 1.02f
                            val (mx, _) = maxPanFor(zoomState.scale)
                            axis = if (!atRest) {
                                val horiz = abs(cumDx) > abs(cumDy) * 1.15f
                                val atL = zoomState.offsetX >= mx - 1.5f && cumDx > 0f
                                val atR = zoomState.offsetX <= -mx + 1.5f && cumDx < 0f
                                if (horiz && (atL || atR)) {
                                    currentOnPagerStart()
                                    VideoGestureAxis.HORIZ_PAGER
                                } else {
                                    zoomState.isInteracting = true
                                    currentOnInteractionActive()
                                    VideoGestureAxis.PAN
                                }
                            } else {
                                if (abs(cumDy) > abs(cumDx) * 1.5f) {
                                    val xFrac = down.position.x / size.width.toFloat().coerceAtLeast(1f)
                                    when {
                                        settings.gestureBrightnessVolume && xFrac < 0.30f -> VideoGestureAxis.VERT_BRIGHTNESS
                                        settings.gestureBrightnessVolume && xFrac > 0.70f -> VideoGestureAxis.VERT_VOLUME
                                        cumDy > 0f -> VideoGestureAxis.VERT_DISMISS
                                        else -> {
                                            currentOnPanelDragStart()
                                            VideoGestureAxis.VERT_PANEL
                                        }
                                    }
                                } else {
                                    VideoGestureAxis.HORIZ_PAGER
                                    break
                                }
                            }
                            if (axis == VideoGestureAxis.HORIZ_PAGER && zoomState.isZoomed) currentOnPagerDrag(cumDx)
                            if (axis == VideoGestureAxis.VERT_DISMISS) currentOnDismissDrag(cumDy.coerceAtLeast(0f))
                            if (axis == VideoGestureAxis.VERT_PANEL) currentOnPanelDrag((-cumDy).coerceAtLeast(0f))
                            change.consume()
                        }
                    } else {
                        when (axis) {
                            VideoGestureAxis.PAN -> {
                                val (mx, my) = maxPanFor(zoomState.scale)
                                val atL = zoomState.offsetX >= mx - 1.5f && delta.x > 0f
                                val atR = zoomState.offsetX <= -mx + 1.5f && delta.x < 0f
                                if ((atL || atR) && abs(delta.x) > abs(delta.y) * 1.15f) {
                                    zoomState.offsetX = zoomState.offsetX.coerceIn(-mx, mx)
                                    axis = VideoGestureAxis.HORIZ_PAGER
                                    currentOnPagerStart()
                                    currentOnPagerDrag(delta.x)
                                } else {
                                    val overscroll = with(density) { 36.dp.toPx() }
                                    zoomState.offsetX = (zoomState.offsetX + delta.x).coerceIn(-mx - overscroll, mx + overscroll)
                                    zoomState.offsetY = (zoomState.offsetY + delta.y).coerceIn(-my - overscroll, my + overscroll)
                                }
                                change.consume()
                            }
                            VideoGestureAxis.HORIZ_PAGER -> {
                                if (zoomState.isZoomed) {
                                    currentOnPagerDrag(delta.x)
                                    change.consume()
                                }
                            }
                            VideoGestureAxis.VERT_DISMISS -> {
                                currentOnDismissDrag(cumDy.coerceAtLeast(0f))
                                change.consume()
                            }
                            VideoGestureAxis.VERT_PANEL -> {
                                currentOnPanelDrag((-cumDy).coerceAtLeast(0f))
                                change.consume()
                            }
                            VideoGestureAxis.VERT_BRIGHTNESS -> {
                                if (activity != null) {
                                    val lp = activity.window.attributes
                                    val cur = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                                    val next = (cur - delta.y / 700f).coerceIn(0.05f, 1f)
                                    lp.screenBrightness = next
                                    activity.window.attributes = lp
                                    gestureHudText = "Brightness ${(next * 100).toInt()}%"
                                }
                                change.consume()
                            }
                            VideoGestureAxis.VERT_VOLUME -> {
                                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                val dStep = if (delta.y < -18f) 1 else if (delta.y > 18f) -1 else 0
                                if (dStep != 0) {
                                    val next = (curVol + dStep).coerceIn(0, maxVol)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                                    gestureHudText = "Volume ${(next * 100 / maxVol.coerceAtLeast(1))}%"
                                }
                                change.consume()
                            }
                            VideoGestureAxis.PINCH -> change.consume()
                        }
                    }
                }
            }
        }

        // Video Surface + Poster overlay inside shared GPU transform layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(gestureMod)
                .graphicsLayer {
                    scaleX = zoomState.scale
                    scaleY = zoomState.scale
                    translationX = zoomState.offsetX
                    translationY = zoomState.offsetY
                },
            contentAlignment = Alignment.Center
        ) {
            if (isActivePage && playbackError == null) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                            player = exoPlayer
                            resizeMode = zoomMode
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { pv ->
                        if (pv.player !== exoPlayer) pv.player = exoPlayer
                        pv.resizeMode = zoomMode
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Cached 768px poster frame until first video frame renders (prevents blank/spinner flash)
            if (!isActivePage || !isFirstFrameReady || playbackError != null) {
                Image(
                    painter = rememberAsyncImagePainter(
                        model = VaultThumbKey(item = item, targetTierPx = 768, version = thumbVersion)
                    ),
                    contentDescription = item.originalName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Inline error state (§8): never crash, offer Export button
        if (isActivePage && playbackError != null) {
            AppSurface(
                shape = RoundedCornerShape(22.dp),
                tone = AppSurfaceTone.OPAQUE_SHEET,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PhIcon(
                        resId = UmbraIcons.Warning,
                        contentDescription = null,
                        tint = theme.textPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                    Text(
                        text = "Can't play this video",
                        style = UmbraTextStyles.TitleM,
                        color = theme.textPrimary
                    )
                    Text(
                        text = "This format isn't supported by this device's decoder.",
                        style = UmbraTextStyles.Caption,
                        color = theme.textSecondary
                    )
                    AppSurface(
                        shape = CircleShape,
                        colorOverride = theme.accent,
                        borderColorOverride = theme.accent,
                        onClick = onExportVideo,
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Text(
                            text = "Export to phone",
                            style = UmbraTextStyles.BodyM,
                            fontWeight = FontWeight.SemiBold,
                            color = theme.onAccent,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }

        // Centered 72dp play button when paused with chrome hidden (§8)
        AnimatedVisibility(
            visible = isActivePage && !isPlaying && !chromeVisible && playbackError == null,
            enter = fadeIn(tween(if (theme.reduceMotion) 0 else 120)),
            exit = fadeOut(tween(if (theme.reduceMotion) 0 else 120)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            GlassSurface(
                shape = CircleShape,
                overPhoto = true,
                onClick = {
                    haptics.tick()
                    exoPlayer.play()
                },
                modifier = Modifier
                    .size(72.dp)
                    .testTag("video_center_play_btn")
            ) {
                PhIcon(
                    resId = UmbraIcons.Play,
                    contentDescription = "Play video",
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(30.dp)
                )
            }
        }

        // Double-tap -10s / +10s indicator (§8)
        seekSkipFeedback?.let { isForward ->
            GlassSurface(
                shape = CircleShape,
                overPhoto = true,
                modifier = Modifier
                    .align(if (isForward) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 36.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PhIcon(
                        resId = if (isForward) UmbraIcons.FastForward else UmbraIcons.Rewind,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "10",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                }
            }
        }

        // Brightness / Volume HUD
        gestureHudText?.let { hud ->
            GlassSurface(
                shape = CircleShape,
                overPhoto = true,
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = hud,
                    style = UmbraTextStyles.NumeralsTabularM,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }

        // Video Controls Bar sitting cleanly in the dial-slider slot above the viewer dock (§5 & §8)
        val isCompactLandscape = LocalConfiguration.current.screenHeightDp < 480
        AnimatedVisibility(
            visible = isActivePage && chromeVisible && playbackError == null,
            enter = fadeIn(tween(if (theme.reduceMotion) 0 else 120)),
            exit = fadeOut(tween(if (theme.reduceMotion) 0 else 120)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = if (isCompactLandscape) 72.dp else 88.dp)
        ) {
            val panelShape = RoundedCornerShape(22.dp)
            val panelBorder = remember(theme.isDark) {
                val base = if (theme.isDark) Color.White else Color.Black
                Brush.linearGradient(listOf(base.copy(alpha = 0.14f), base.copy(alpha = 0.04f)))
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 620.dp)
                    .clip(panelShape)
                    .background(theme.surface.copy(alpha = 0.92f), panelShape)
                    .border(BorderStroke(1.dp, panelBorder), panelShape)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Primary row: 56dp squircle Play/Pause + current time + UmbraSlider seekbar + duration + Mute
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val playShape = RoundedCornerShape(18.dp)
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(playShape)
                            .background(theme.accent, playShape)
                            .clickable {
                                haptics.tick()
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            }
                            .testTag("video_play_pause_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        PhIcon(
                            resId = if (isPlaying) UmbraIcons.Pause else UmbraIcons.Play,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = theme.onAccent,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    val shownPos = if (isScrubbingSeek) scrubPosMs else currentPosMs
                    Text(
                        text = FormatUtils.formatDuration(shownPos),
                        style = UmbraTextStyles.NumeralsTabularM,
                        color = theme.textPrimary,
                        maxLines = 1
                    )

                    UmbraSlider(
                        value = shownPos.toFloat(),
                        onValueChange = { v ->
                            isScrubbingSeek = true
                            val pos = v.toLong().coerceIn(0L, durationMs)
                            scrubPosMs = pos
                            exoPlayer.seekTo(pos)
                        },
                        onValueChangeFinished = {
                            isScrubbingSeek = false
                            currentPosMs = scrubPosMs
                        },
                        valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                        bubbleText = FormatUtils.formatDuration(shownPos),
                        overPhoto = true,
                        showTopBubble = false,
                        modifier = Modifier.weight(1f)
                    )

                    Text(
                        text = FormatUtils.formatDuration(durationMs),
                        style = UmbraTextStyles.NumeralsTabularM,
                        color = theme.textSecondary,
                        maxLines = 1
                    )

                    GlassCircleButton(
                        iconRes = if (muted) UmbraIcons.SpeakerSlash else UmbraIcons.SpeakerHigh,
                        contentDescription = if (muted) "Unmute" else "Mute",
                        size = 38.dp,
                        tint = theme.textPrimary,
                        overPhoto = false,
                        onClick = {
                            muted = !muted
                            exoPlayer.volume = if (muted) 0f else 1f
                        }
                    )
                }

                // Secondary playback toggles (speed, loop, subtitles, audio track, fit/fill, fullscreen, PiP)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .onGloballyPositioned { speedButtonBounds = it.boundsInRoot() },
                        onClick = {
                            val speeds = listOf(0.25f, 0.5f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)
                            overlay.showPopupMenu(
                                key = "video_speed_${item.id}",
                                anchorBounds = speedButtonBounds,
                                items = speeds.map { sp ->
                                    UmbraMenuItem(
                                        id = "speed_$sp",
                                        label = "${sp}x",
                                        iconRes = if (sp == speed) UmbraIcons.Check else UmbraIcons.PlayCircleDuotone,
                                        onClick = {
                                            speed = sp
                                            exoPlayer.playbackParameters = PlaybackParameters(sp)
                                        }
                                    )
                                },
                                onDismiss = {}
                            )
                        }
                    ) {
                        Text(
                            text = "${speed}x",
                            style = UmbraTextStyles.NumeralsTabularM.copy(fontWeight = FontWeight.SemiBold),
                            color = theme.textPrimary,
                            maxLines = 1
                        )
                    }
                    TextButton(
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        onClick = {
                            loop = !loop
                            exoPlayer.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                        }
                    ) {
                        PhIcon(
                            UmbraIcons.Repeat,
                            "Loop",
                            tint = if (loop) theme.textPrimary else theme.textTertiary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    TextButton(
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        onClick = { subtitleLauncher.launch(arrayOf("application/x-subrip", "text/vtt", "*/*")) }
                    ) {
                        PhIcon(
                            UmbraIcons.Subtitles,
                            "Subtitles",
                            tint = if (subtitleUri != null) theme.textPrimary else theme.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    TextButton(
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .onGloballyPositioned { audioButtonBounds = it.boundsInRoot() },
                        onClick = {
                            val audioGroups = exoPlayer.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                            val menuItems = if (audioGroups.isEmpty()) {
                                listOf(
                                    UmbraMenuItem(
                                        id = "default_audio",
                                        label = "Default track",
                                        iconRes = UmbraIcons.Waveform,
                                        onClick = {}
                                    )
                                )
                            } else {
                                audioGroups.mapIndexed { idx, grp ->
                                    val lang = grp.getTrackFormat(0).language ?: "Track ${idx + 1}"
                                    UmbraMenuItem(
                                        id = "audio_$idx",
                                        label = lang,
                                        iconRes = if (idx == selectedAudioTrackIdx) UmbraIcons.Check else UmbraIcons.Waveform,
                                        onClick = {
                                            selectedAudioTrackIdx = idx
                                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                                .buildUpon()
                                                .setOverrideForType(TrackSelectionOverride(grp.mediaTrackGroup, 0))
                                                .build()
                                        }
                                    )
                                }
                            }
                            overlay.showPopupMenu(
                                key = "video_audio_${item.id}",
                                anchorBounds = audioButtonBounds,
                                items = menuItems,
                                onDismiss = {}
                            )
                        }
                    ) {
                        PhIcon(UmbraIcons.Waveform, "Audio track", tint = theme.textSecondary, modifier = Modifier.size(16.dp))
                    }
                    TextButton(
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        onClick = {
                            zoomMode = when (zoomMode) {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                        }
                    ) {
                        Text(
                            text = if (zoomMode == AspectRatioFrameLayout.RESIZE_MODE_ZOOM) "Fill" else "Fit",
                            style = UmbraTextStyles.Caption,
                            color = theme.textPrimary,
                            maxLines = 1
                        )
                    }
                    TextButton(
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        onClick = {
                            isLandscape = !isLandscape
                            activity?.requestedOrientation = if (isLandscape) {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            }
                        }
                    ) {
                        PhIcon(UmbraIcons.ArrowsOut, "Fullscreen", tint = theme.textSecondary, modifier = Modifier.size(16.dp))
                    }
                    TextButton(
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        onClick = onEnterPip
                    ) {
                        PhIcon(UmbraIcons.PictureInPicture, "Picture-in-picture", tint = theme.textSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
