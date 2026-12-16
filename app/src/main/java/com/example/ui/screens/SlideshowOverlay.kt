package com.example.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size as CoilSize
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.vault.ActiveBitmapPool
import com.example.data.vault.OriginalImageDecoder
import com.example.data.vault.VaultMediaKey
import com.example.data.vault.VaultStorageManager
import com.example.data.vault.VaultThumbKey
import com.example.ui.components.GlassCircleButton
import com.example.ui.components.GlassSurface
import com.example.ui.components.OverlayFullscreen
import com.example.ui.components.PhIcon
import com.example.ui.components.UmbraIcons
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun SlideshowOverlay(
    items: List<MediaItem>,
    startIndex: Int,
    storage: VaultStorageManager,
    thumbVersion: Int,
    onDismiss: () -> Unit
) {
    if (items.isEmpty()) {
        onDismiss()
        return
    }
    val context = LocalContext.current
    val activity = context as? Activity
    val theme = LocalUmbraTheme.current

    // Keep screen awake during active slideshow
    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var shuffle by remember { mutableStateOf(false) }
    var loop by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(true) }
    var paused by remember { mutableStateOf(false) }
    var photoDurationMs by remember { mutableLongStateOf(4000L) }
    var hudVisible by remember { mutableStateOf(true) }

    val orderedItems = remember(items, shuffle, startIndex) {
        if (!shuffle) {
            items
        } else {
            val safeStart = startIndex.coerceIn(0, items.lastIndex)
            val first = items[safeStart]
            listOf(first) + items.filterNot { it.id == first.id }.shuffled()
        }
    }

    var cursor by remember(orderedItems) {
        mutableIntStateOf(if (shuffle) 0 else startIndex.coerceIn(0, items.lastIndex))
    }
    val currentItem = orderedItems.getOrNull(cursor) ?: orderedItems.first()

    fun advanceNext() {
        if (cursor + 1 < orderedItems.size) {
            cursor += 1
        } else if (loop) {
            cursor = 0
        } else {
            onDismiss()
        }
    }

    fun goPrev() {
        if (cursor > 0) {
            cursor -= 1
        } else if (loop) {
            cursor = orderedItems.lastIndex
        }
    }

    // Auto-hide HUD after 2.5s when playing
    LaunchedEffect(hudVisible, paused, cursor) {
        if (hudVisible && !paused) {
            delay(2500L)
            hudVisible = false
        }
    }

    // Auto-advance for photos & GIFs
    LaunchedEffect(currentItem.id, paused, photoDurationMs, loop) {
        if (!paused && currentItem.type != MediaType.VIDEO) {
            val waitMs = if (currentItem.extension.equals("gif", ignoreCase = true)) {
                2600L
            } else {
                photoDurationMs
            }
            delay(waitMs)
            advanceNext()
        }
    }

    OverlayFullscreen(
        key = "slideshow_overlay",
        onDismiss = onDismiss
    ) {
        BackHandler(onBack = onDismiss)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures { hudVisible = !hudVisible }
                }
                .pointerInput(Unit) {
                    var totalDown = 0f
                    detectVerticalDragGestures(
                        onDragEnd = { totalDown = 0f },
                        onDragCancel = { totalDown = 0f }
                    ) { _, dy ->
                        totalDown += dy
                        if (totalDown > 140f) onDismiss()
                    }
                }
        ) {
            AnimatedContent(
                targetState = currentItem,
                transitionSpec = {
                    val dur = if (theme.reduceMotion) 120 else 400
                    fadeIn(tween(dur)) togetherWith fadeOut(tween(dur))
                },
                label = "slideshow_crossfade",
                modifier = Modifier.fillMaxSize()
            ) { item ->
                // Soft scaled 160px thumbnail background dimmed 50% (no expensive live blur)
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = rememberAsyncImagePainter(
                            model = VaultThumbKey(item = item, targetTierPx = 160, version = thumbVersion)
                        ),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.25f
                                scaleY = 1.25f
                                alpha = 0.50f
                            }
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.40f))
                    )

                    if (item.type == MediaType.VIDEO) {
                        SlideshowVideoStage(
                            item = item,
                            storage = storage,
                            muted = muted,
                            paused = paused,
                            onCompleted = { advanceNext() }
                        )
                    } else {
                        val zoomAnim = remember(item.id) { Animatable(1f) }
                        LaunchedEffect(item.id, paused, theme.reduceMotion) {
                            if (!paused && !theme.reduceMotion) {
                                zoomAnim.animateTo(
                                    targetValue = 1.05f,
                                    animationSpec = tween(
                                        durationMillis = photoDurationMs.toInt(),
                                        easing = LinearEasing
                                    )
                                )
                            }
                        }
                        val isAnimatedOrVector = remember(item.id, item.extension, item.mime) {
                            OriginalImageDecoder.isAnimatedOrVector(item)
                        }
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoomAnim.value
                                    scaleY = zoomAnim.value
                                }
                        ) {
                            val boxWInt = constraints.maxWidth.coerceAtLeast(64)
                            val boxHInt = constraints.maxHeight.coerceAtLeast(64)

                            Image(
                                painter = rememberAsyncImagePainter(
                                    model = VaultThumbKey(
                                        item = item,
                                        targetTierPx = 1536,
                                        version = thumbVersion,
                                        forceFullTier = true
                                    )
                                ),
                                contentDescription = item.originalName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )

                            if (isAnimatedOrVector) {
                                val slideRequest = remember(item.id, thumbVersion, context) {
                                    ImageRequest.Builder(context)
                                        .data(VaultMediaKey(item = item, version = thumbVersion))
                                        .size(CoilSize.ORIGINAL)
                                        .precision(Precision.EXACT)
                                        .bitmapConfig(Bitmap.Config.ARGB_8888)
                                        .crossfade(false)
                                        .build()
                                }
                                Image(
                                    painter = rememberAsyncImagePainter(model = slideRequest),
                                    contentDescription = item.originalName,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                var stage2Entry by remember(item.id, thumbVersion) {
                                    mutableStateOf<ActiveBitmapPool.PooledBitmap?>(null)
                                }
                                DisposableEffect(item.id, thumbVersion) {
                                    onDispose {
                                        ActiveBitmapPool.release(stage2Entry)
                                        stage2Entry = null
                                    }
                                }
                                LaunchedEffect(item.id, thumbVersion, boxWInt, boxHInt) {
                                    val decoded = OriginalImageDecoder.decodeStage2ScreenFit(
                                        context = context,
                                        storage = storage,
                                        item = item,
                                        thumbVersion = thumbVersion,
                                        targetBoxWidthPx = boxWInt,
                                        targetBoxHeightPx = boxHInt,
                                        allowHardware = true,
                                        surface = "Slideshow"
                                    )
                                    if (decoded != null) {
                                        val prev = stage2Entry
                                        stage2Entry = decoded
                                        if (prev != null && prev !== decoded) ActiveBitmapPool.release(prev)
                                    }
                                }
                                val entry = stage2Entry
                                val ready = entry != null && !entry.bitmap.isRecycled
                                val stage2Alpha by animateFloatAsState(
                                    targetValue = if (ready) 1f else 0f,
                                    animationSpec = tween(if (theme.reduceMotion) 0 else 100),
                                    label = "slideshow_stage2_alpha"
                                )
                                if (ready) {
                                    Image(
                                        bitmap = entry.bitmap.asImageBitmap(),
                                        contentDescription = item.originalName,
                                        contentScale = ContentScale.Fit,
                                        filterQuality = FilterQuality.High,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer { alpha = stage2Alpha }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Compact auto-hiding HUD
            AnimatedVisibility(
                visible = hudVisible,
                enter = fadeIn(tween(140)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Top header with filename + Close
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .displayCutoutPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassSurface(shape = CircleShape, overPhoto = true) {
                            Text(
                                text = "${cursor + 1} / ${orderedItems.size} · ${currentItem.originalName}",
                                style = UmbraTextStyles.NumeralsTabularM,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                        GlassCircleButton(
                            iconRes = UmbraIcons.Close,
                            contentDescription = "Close slideshow",
                            tint = Color.White,
                            overPhoto = true,
                            onClick = onDismiss
                        )
                    }

                    // Bottom compact controls
                    GlassSurface(
                        shape = RoundedCornerShape(24.dp),
                        overPhoto = true,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .displayCutoutPadding()
                            .padding(horizontal = 20.dp, vertical = 24.dp)
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                GlassCircleButton(
                                    iconRes = UmbraIcons.CaretLeft,
                                    contentDescription = "Previous",
                                    tint = Color.White,
                                    overPhoto = true,
                                    onClick = {
                                        hudVisible = true
                                        goPrev()
                                    }
                                )
                                GlassCircleButton(
                                    iconRes = if (paused) UmbraIcons.Play else UmbraIcons.Pause,
                                    contentDescription = if (paused) "Play" else "Pause",
                                    tint = Color.White,
                                    overPhoto = true,
                                    size = 52.dp,
                                    onClick = {
                                        hudVisible = true
                                        paused = !paused
                                    }
                                )
                                GlassCircleButton(
                                    iconRes = UmbraIcons.CaretRight,
                                    contentDescription = "Next",
                                    tint = Color.White,
                                    overPhoto = true,
                                    onClick = {
                                        hudVisible = true
                                        advanceNext()
                                    }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(3000L to "3s", 5000L to "5s", 8000L to "8s").forEach { (ms, lbl) ->
                                        val selected = photoDurationMs == ms
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(CircleShape)
                                                .clickable {
                                                    hudVisible = true
                                                    photoDurationMs = ms
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(if (selected) Color.White else Color.White.copy(alpha = 0.14f))
                                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = lbl,
                                                    style = UmbraTextStyles.NumeralsTabularM,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (selected) Color(0xFF0A0A0C) else Color.White
                                                )
                                            }
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (currentItem.type == MediaType.VIDEO) {
                                        GlassCircleButton(
                                            iconRes = if (muted) UmbraIcons.SpeakerSlash else UmbraIcons.SpeakerHigh,
                                            contentDescription = if (muted) "Unmute" else "Mute",
                                            tint = Color.White,
                                            overPhoto = true,
                                            size = 38.dp,
                                            onClick = {
                                                hudVisible = true
                                                muted = !muted
                                            }
                                        )
                                    }
                                    SlideshowTogglePill(
                                        label = "Loop",
                                        active = loop,
                                        onClick = {
                                            hudVisible = true
                                            loop = !loop
                                        }
                                    )
                                    SlideshowTogglePill(
                                        label = "Shuffle",
                                        active = shuffle,
                                        onClick = {
                                            hudVisible = true
                                            shuffle = !shuffle
                                        }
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

@Composable
private fun SlideshowTogglePill(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (active) Color.White else Color.White.copy(alpha = 0.14f))
                .border(1.dp, Color.White.copy(alpha = if (active) 1f else 0.18f), CircleShape)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                style = UmbraTextStyles.Caption,
                fontWeight = FontWeight.SemiBold,
                color = if (active) Color(0xFF0A0A0C) else Color.White
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun SlideshowVideoStage(
    item: MediaItem,
    storage: VaultStorageManager,
    muted: Boolean,
    paused: Boolean,
    onCompleted: () -> Unit
) {
    val context = LocalContext.current
    val uri = remember(item.id, item.physicalName, item.storageMode) {
        storage.fileAccess.mediaUriFor(item)
    }
    val player = remember(item.id, uri) {
        val dataSourceFactory = storage.fileAccess.createMedia3DataSourceFactory(item)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                if (uri != null) {
                    setMediaItem(Media3Item.fromUri(uri))
                    prepare()
                }
                volume = if (muted) 0f else 1f
                playWhenReady = !paused && uri != null
            }
    }

    LaunchedEffect(muted) { player.volume = if (muted) 0f else 1f }
    LaunchedEffect(paused) { player.playWhenReady = !paused }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    onCompleted()
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                this.player = player
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}
