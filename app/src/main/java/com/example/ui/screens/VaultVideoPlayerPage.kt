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
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.db.MediaItem
import com.example.data.prefs.VaultSettings
import com.example.data.security.CryptoManager
import com.example.data.vault.VaultStorageManager
import com.example.ui.components.FormatUtils
import com.example.ui.components.GlassCircleButton
import com.example.ui.components.GlassSurface
import com.example.ui.components.LocalOverlayController
import com.example.ui.components.PhIcon
import com.example.ui.components.UmbraIcons
import com.example.ui.components.UmbraMenuItem
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun VaultVideoPlayerPage(
    item: MediaItem,
    storage: VaultStorageManager,
    settings: VaultSettings,
    isActivePage: Boolean,
    chromeVisible: Boolean,
    onTapToggleChrome: () -> Unit,
    onSavePosition: (Long) -> Unit,
    onEnterPip: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val theme = LocalUmbraTheme.current
    val overlay = LocalOverlayController.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var isPlaying by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(if (settings.resumePlayback) item.lastPlayedPosition else 0L) }
    var durationMs by remember { mutableLongStateOf(item.duration.coerceAtLeast(1L)) }
    var speed by remember { mutableFloatStateOf(settings.defaultPlaybackSpeed) }
    var loop by remember { mutableStateOf(settings.loopVideo) }
    var muted by remember { mutableStateOf(false) }
    var zoomMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var subtitleUri by remember { mutableStateOf<Uri?>(null) }
    var gestureHudText by remember { mutableStateOf<String?>(null) }
    var isLandscape by remember { mutableStateOf(false) }
    var selectedAudioTrackIdx by remember { mutableIntStateOf(0) }

    var speedButtonBounds by remember { mutableStateOf(Rect.Zero) }
    var audioButtonBounds by remember { mutableStateOf(Rect.Zero) }

    val subtitleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> subtitleUri = uri }

    val file = remember(item.id) { storage.mediaFileFor(item) }

    val exoPlayer = remember(item.id, subtitleUri, settings.hardwareDecoding) {
        val dataSourceFactory = if (item.encrypted) {
            DataSource.Factory { CryptoManager.EncryptedMedia3DataSource() }
        } else {
            DefaultDataSource.Factory(context)
        }
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        val renderersFactory = DefaultRenderersFactory(context).setMediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            val all = MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
            if (settings.hardwareDecoding) {
                val hw = all.filter { !it.softwareOnly }
                hw.ifEmpty { all }
            } else {
                val sw = all.filter { it.softwareOnly }
                sw.ifEmpty { all }
            }
        }
        ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                val builder = Media3Item.Builder().setUri(Uri.fromFile(file))
                subtitleUri?.let { sUri ->
                    val subConfig = Media3Item.SubtitleConfiguration.Builder(sUri)
                        .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build()
                    builder.setSubtitleConfigurations(listOf(subConfig))
                }
                setMediaItem(builder.build())
                repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                playbackParameters = PlaybackParameters(speed)
                prepare()
                if (settings.resumePlayback && item.lastPlayedPosition > 0L) {
                    seekTo(item.lastPlayedPosition)
                }
                playWhenReady = isActivePage
            }
    }

    LaunchedEffect(isActivePage) {
        exoPlayer.playWhenReady = isActivePage
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            isPlaying = exoPlayer.isPlaying
            currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (exoPlayer.duration > 0) durationMs = exoPlayer.duration
            delay(350L)
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            onSavePosition(exoPlayer.currentPosition)
            exoPlayer.release()
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onTapToggleChrome() },
                    onDoubleTap = { offset ->
                        val isLeft = offset.x < size.width / 2f
                        val target = if (isLeft) (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                        else (exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs)
                        exoPlayer.seekTo(target)
                        gestureHudText = if (isLeft) "-10s" else "+10s"
                    }
                )
            }
            .pointerInput(settings.gestureBrightnessVolume) {
                if (settings.gestureBrightnessVolume) {
                    detectVerticalDragGestures(
                        onDragEnd = { gestureHudText = null },
                        onDragCancel = { gestureHudText = null }
                    ) { change, dragAmount ->
                        val isLeft = change.position.x < size.width / 2f
                        if (isLeft && activity != null) {
                            val lp = activity.window.attributes
                            val cur = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                            val next = (cur - dragAmount / 700f).coerceIn(0.05f, 1f)
                            lp.screenBrightness = next
                            activity.window.attributes = lp
                            gestureHudText = "Brightness ${(next * 100).toInt()}%"
                        } else {
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            val delta = if (dragAmount < -18f) 1 else if (dragAmount > 18f) -1 else 0
                            if (delta != 0) {
                                val next = (curVol + delta).coerceIn(0, maxVol)
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                                gestureHudText = "Volume ${(next * 100 / maxVol.coerceAtLeast(1))}%"
                            }
                        }
                    }
                }
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = exoPlayer
                    resizeMode = zoomMode
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { pv ->
                pv.player = exoPlayer
                pv.resizeMode = zoomMode
            },
            modifier = Modifier.fillMaxSize()
        )

        gestureHudText?.let { hud ->
            GlassSurface(
                shape = CircleShape,
                overPhoto = true,
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = hud,
                    style = UmbraTextStyles.BodyM,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(tween(if (theme.reduceMotion) 0 else 120)),
            exit = fadeOut(tween(if (theme.reduceMotion) 0 else 120)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 88.dp)
        ) {
            GlassSurface(
                shape = RoundedCornerShape(24.dp),
                overPhoto = true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Slider(
                        value = currentPosMs.toFloat(),
                        onValueChange = { exoPlayer.seekTo(it.toLong()) },
                        valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${FormatUtils.formatDuration(currentPosMs)} / ${FormatUtils.formatDuration(durationMs)}",
                            style = UmbraTextStyles.NumeralsTabularM,
                            color = Color.White
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassCircleButton(
                                iconRes = UmbraIcons.Rewind,
                                contentDescription = "Back 10s",
                                size = 38.dp,
                                tint = Color.White,
                                overPhoto = true,
                                onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) }
                            )
                            GlassSurface(
                                shape = CircleShape,
                                tintOverride = Color.White,
                                borderColorOverride = Color.White,
                                onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                                modifier = Modifier.size(44.dp)
                            ) {
                                PhIcon(
                                    resId = if (isPlaying) UmbraIcons.Pause else UmbraIcons.Play,
                                    contentDescription = "Play or pause",
                                    tint = Color(0xFF0A0A0C),
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(22.dp)
                                )
                            }
                            GlassCircleButton(
                                iconRes = UmbraIcons.FastForward,
                                contentDescription = "Forward 10s",
                                size = 38.dp,
                                tint = Color.White,
                                overPhoto = true,
                                onClick = { exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs)) }
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                modifier = Modifier.onGloballyPositioned { speedButtonBounds = it.boundsInRoot() },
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
                                Text("${speed}x", style = UmbraTextStyles.NumeralsTabularM, color = Color.White)
                            }
                            GlassCircleButton(
                                iconRes = if (muted) UmbraIcons.SpeakerSlash else UmbraIcons.SpeakerHigh,
                                contentDescription = "Mute",
                                size = 36.dp,
                                tint = Color.White,
                                overPhoto = true,
                                onClick = {
                                    muted = !muted
                                    exoPlayer.volume = if (muted) 0f else 1f
                                }
                            )
                            GlassCircleButton(
                                iconRes = UmbraIcons.Repeat,
                                contentDescription = "Loop",
                                size = 36.dp,
                                tint = if (loop) Color.White else Color.White.copy(alpha = 0.5f),
                                overPhoto = true,
                                onClick = {
                                    loop = !loop
                                    exoPlayer.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { subtitleLauncher.launch(arrayOf("application/x-subrip", "text/vtt", "*/*")) }) {
                            PhIcon(UmbraIcons.Subtitles, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Subtitles", color = Color.White, style = UmbraTextStyles.Caption)
                        }
                        TextButton(
                            modifier = Modifier.onGloballyPositioned { audioButtonBounds = it.boundsInRoot() },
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
                                            onClick = { selectedAudioTrackIdx = idx }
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
                            PhIcon(UmbraIcons.Waveform, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Audio", color = Color.White, style = UmbraTextStyles.Caption)
                        }
                        TextButton(onClick = {
                            zoomMode = when (zoomMode) {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                        }) {
                            Text(
                                text = when (zoomMode) {
                                    AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Fill"
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
                                    else -> "Fit"
                                },
                                color = Color.White,
                                style = UmbraTextStyles.Caption
                            )
                        }
                        TextButton(onClick = {
                            isLandscape = !isLandscape
                            activity?.requestedOrientation = if (isLandscape) {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            }
                        }) {
                            PhIcon(UmbraIcons.ArrowsOut, "Fullscreen", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        TextButton(onClick = onEnterPip) {
                            PhIcon(UmbraIcons.PictureInPicture, "Picture-in-picture", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
