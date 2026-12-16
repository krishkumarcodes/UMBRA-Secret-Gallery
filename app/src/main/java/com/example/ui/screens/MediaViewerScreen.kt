package com.example.ui.screens

import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import coil.imageLoader
import coil.request.Disposable
import coil.request.ImageRequest
import com.example.BuildConfig
import com.example.data.db.AlbumWithStats
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.prefs.VaultSettings
import com.example.data.vault.EditFilter
import com.example.data.vault.FilenameValidator
import com.example.data.vault.MediaDetailedMetadata
import com.example.data.vault.VaultStorageManager
import com.example.data.vault.VaultThumbKey
import com.example.data.vault.ViewerSnapshotState
import com.example.ui.components.AppCheckboxRow
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.CoachMarkTooltip
import com.example.ui.components.FormatUtils
import com.example.ui.components.GlassCircleButton
import com.example.ui.components.GlassSurface
import com.example.ui.components.LocalOverlayController
import com.example.ui.components.LocalUmbraHaptics
import com.example.ui.components.OverlayBottomSheet
import com.example.ui.components.OverlayDialog
import com.example.ui.components.PhIcon
import com.example.ui.components.TooltipPointerEdge
import com.example.ui.components.UmbraIcons
import com.example.ui.components.UmbraMenuItem
import com.example.ui.components.ViewerQuickPanel
import com.example.ui.components.ZoomableImage
import com.example.ui.components.ZoomableTransformState
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(UnstableApi::class)
@Composable
fun MediaViewerScreen(
    snapshot: ViewerSnapshotState,
    resolveItem: (Long) -> MediaItem?,
    observeItem: (Long) -> Flow<MediaItem?>,
    albums: List<AlbumWithStats>,
    allExistingTags: List<String>,
    topTagNames: List<String>,
    settings: VaultSettings,
    storage: VaultStorageManager,
    thumbVersion: Int = 0,
    onActiveItemChanged: (MediaItem?) -> Unit,
    onBack: (Long?) -> Unit,
    onToggleFavorite: (MediaItem) -> Unit,
    onDeleteItem: (MediaItem, Int) -> Unit,
    onRestoreTrashItem: (MediaItem, Int) -> Unit = { _, _ -> },
    onDeleteForeverItem: (MediaItem, Int) -> Unit = { _, _ -> },
    onShareItem: (MediaItem) -> Unit,
    onExportItem: (item: MediaItem, removeAfterExport: Boolean, onDone: (Int, String?) -> Unit) -> Unit,
    onRenameItemValidated: (item: MediaItem, newBaseName: String, onDone: (String?) -> Unit) -> Unit,
    onUpdateTags: (Long, List<String>) -> Unit,
    onInspectDetails: (MediaItem, String, (MediaDetailedMetadata) -> Unit) -> Unit,
    onRemoveLocationData: (MediaItem, (MediaItem?) -> Unit) -> Unit,
    onSetAsBackground: (MediaItem) -> Unit,
    onSetAsAlbumCover: (Long, Long) -> Unit,
    onUpdatePlaybackPos: (Long, Long) -> Unit,
    onSetDefaultViewerFill: (Boolean) -> Unit = {},
    onSaveEdit: (
        item: MediaItem,
        rotation: Float,
        flipH: Boolean,
        flipV: Boolean,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        filter: EditFilter,
        filterIntensity: Float,
        cropNormalized: RectF?,
        overwrite: Boolean,
        onDone: (MediaItem?) -> Unit
    ) -> Unit,
    onEnterPip: () -> Unit,
    onToggleAllowScreenshots: () -> Unit,
    onDismissActionsTip: () -> Unit = {}
) {
    val currentOnBack by rememberUpdatedState(onBack)
    if (snapshot.isEmpty) {
        LaunchedEffect(Unit) { currentOnBack(null) }
        return
    }

    val context = LocalContext.current
    val density = LocalDensity.current
    val theme = LocalUmbraTheme.current
    val overlay = LocalOverlayController.current
    val haptics = LocalUmbraHaptics.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val readOnlyTrashMode = snapshot.isTrash

    val pagerState = rememberPagerState(
        initialPage = snapshot.anchorIndex.coerceIn(0, snapshot.orderedIds.lastIndex),
        pageCount = { snapshot.orderedIds.size }
    )

    // Synchronize pager ONLY when orderedIds explicitly mutates via Delete/Trash/Restore/Undo (§1.5–6)
    var lastOrderedIds by remember { mutableStateOf(snapshot.orderedIds) }
    LaunchedEffect(snapshot.orderedIds) {
        if (snapshot.orderedIds != lastOrderedIds) {
            lastOrderedIds = snapshot.orderedIds
            if (snapshot.orderedIds.isNotEmpty()) {
                val targetPage = snapshot.anchorIndex.coerceIn(0, snapshot.orderedIds.lastIndex)
                pagerState.scrollToPage(targetPage)
            }
        }
    }

    // Single source of truth for the current item: settledPage (§1.5)
    val settledIndex = pagerState.settledPage.coerceIn(0, snapshot.orderedIds.lastIndex)
    val settledMediaId = snapshot.orderedIds[settledIndex]
    val observedCurrent by observeItem(settledMediaId).collectAsStateWithLifecycle(
        initialValue = resolveItem(settledMediaId)
    )
    val currentItem = observedCurrent ?: resolveItem(settledMediaId)

    // Debug assertion on settle (§1.8)
    LaunchedEffect(pagerState.settledPage, snapshot.orderedIds, currentItem?.id) {
        if (BuildConfig.DEBUG && !pagerState.isScrollInProgress && currentItem != null) {
            val expectedId = snapshot.orderedIds.getOrNull(pagerState.settledPage)
            if (expectedId != currentItem.id) {
                Log.e(
                    "UmbraViewer",
                    "Snapshot mismatch at page=${pagerState.settledPage}: expected=$expectedId actual=${currentItem.id}"
                )
                error("Viewer snapshot mismatch: page=${pagerState.settledPage} expected=$expectedId actual=${currentItem.id}")
            }
        }
    }

    if (currentItem == null) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black))
        return
    }

    var isClosing by remember { mutableStateOf(false) }
    val dragDismissAnim = remember { Animatable(0f) }
    val closingScale = remember { Animatable(1f) }
    val closingAlpha = remember { Animatable(1f) }

    fun triggerAnimatedClose(exitId: Long? = settledMediaId) {
        if (isClosing) return
        isClosing = true
        if (theme.reduceMotion) {
            currentOnBack(exitId)
        } else {
            scope.launch {
                launch { closingScale.animateTo(0.85f, tween(200, easing = FastOutSlowInEasing)) }
                launch { closingAlpha.animateTo(0f, tween(200, easing = FastOutSlowInEasing)) }
                delay(190L)
                currentOnBack(exitId)
            }
        }
    }

    LaunchedEffect(currentItem.id) {
        onActiveItemChanged(currentItem)
    }

    // Optimistic favorite override + 150ms pop scale per item
    var optimisticFavOverrides by remember { mutableStateOf<Map<Long, Boolean>>(emptyMap()) }
    LaunchedEffect(currentItem.id, currentItem.isFavorite) {
        if (optimisticFavOverrides[currentItem.id] == currentItem.isFavorite) {
            optimisticFavOverrides = optimisticFavOverrides - currentItem.id
        }
    }
    val isCurrentFav = optimisticFavOverrides[currentItem.id] ?: currentItem.isFavorite
    val heartScale = remember(currentItem.id) { Animatable(1f) }
    LaunchedEffect(isCurrentFav) {
        if (isCurrentFav && !theme.reduceMotion) {
            heartScale.snapTo(0.82f)
            heartScale.animateTo(1.22f, tween(75, easing = FastOutSlowInEasing))
            heartScale.animateTo(1f, tween(75, easing = FastOutSlowInEasing))
        } else {
            heartScale.snapTo(1f)
        }
    }

    var chromeVisible by remember { mutableStateOf(true) }
    var showDetailsSheet by remember { mutableStateOf(false) }
    var showTagsSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showDeleteForeverConfirm by remember { mutableStateOf(false) }
    var showCoverAlbumPicker by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    var slideshowActive by remember { mutableStateOf(false) }
    var quickPanelOpen by remember { mutableStateOf(false) }
    var isLiveDraggingPanel by remember { mutableStateOf(false) }
    var liveDragUpPx by remember { mutableFloatStateOf(0f) }
    var liveDragVelY by remember { mutableFloatStateOf(0f) }
    var quickPanelProgress by remember { mutableFloatStateOf(0f) }

    BackHandler(enabled = !showEditor && !slideshowActive && !quickPanelOpen) {
        triggerAnimatedClose(settledMediaId)
    }

    LaunchedEffect(quickPanelOpen) {
        if (quickPanelOpen && !settings.tipViewerActionsSeen) {
            onDismissActionsTip()
        }
    }

    var viewerFillMode by remember(settings.defaultViewerFill) { mutableStateOf(settings.defaultViewerFill) }
    val pageRotations = remember { mutableStateMapOf<Long, Int>() }
    val pageZoomStates = remember { mutableStateMapOf<Long, ZoomableTransformState>() }
    val subtitleUris = remember { mutableStateMapOf<Long, Uri?>() }

    // Reset zoom & view-only rotation on offscreen pages
    LaunchedEffect(settledMediaId) {
        pageZoomStates.entries.toList().forEach { (id, zState) ->
            if (id != settledMediaId) zState.reset()
        }
        pageRotations.keys.toList().forEach { id ->
            if (id != settledMediaId) pageRotations.remove(id)
        }
    }

    val isCurrentZoomed = pageZoomStates[settledMediaId]?.isZoomed == true

    // Neighbor 768px preloading & canceling distant requests (keep <= 3 pages active)
    val preloadRequests = remember { mutableMapOf<Long, Disposable>() }
    LaunchedEffect(settledIndex, snapshot.orderedIds, thumbVersion) {
        val activeRange = ((settledIndex - 1).coerceAtLeast(0))..((settledIndex + 1).coerceAtMost(snapshot.orderedIds.lastIndex))
        val keepIds = activeRange.mapTo(HashSet()) { snapshot.orderedIds[it] }
        preloadRequests.keys.filter { it !in keepIds }.forEach { oldId ->
            preloadRequests.remove(oldId)?.dispose()
        }
        listOf(settledIndex - 1, settledIndex + 1).forEach { neighborIdx ->
            val neighborId = snapshot.orderedIds.getOrNull(neighborIdx) ?: return@forEach
            val neighbor = resolveItem(neighborId) ?: return@forEach
            if (!preloadRequests.containsKey(neighborId)) {
                val req = ImageRequest.Builder(context)
                    .data(VaultThumbKey(item = neighbor, targetTierPx = 768, version = thumbVersion))
                    .build()
                preloadRequests[neighborId] = context.imageLoader.enqueue(req)
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            preloadRequests.values.forEach { it.dispose() }
            preloadRequests.clear()
        }
    }

    // One shared Media3 ExoPlayer reused across all video pages
    val exoPlayer = remember(settings.hardwareDecoding) {
        val renderersFactory = DefaultRenderersFactory(context).setExtensionRendererMode(
            if (settings.hardwareDecoding) DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
            else DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        )
        ExoPlayer.Builder(context, renderersFactory).build()
    }
    var isFirstFrameReady by remember { mutableStateOf(false) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var preparedVideoId by remember { mutableLongStateOf(-1L) }
    var preparedSubtitleUri by remember { mutableStateOf<Uri?>(null) }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isFirstFrameReady = true
            }

            override fun onPlayerError(error: PlaybackException) {
                playbackError = error.localizedMessage ?: "Unsupported video format"
            }
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                if (exoPlayer.isPlaying) {
                    exoPlayer.pause()
                    if (preparedVideoId > 0L) {
                        onUpdatePlaybackPos(preparedVideoId, exoPlayer.currentPosition.coerceAtLeast(0L))
                    }
                }
            }
        }
        exoPlayer.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            if (preparedVideoId > 0L) {
                onUpdatePlaybackPos(preparedVideoId, exoPlayer.currentPosition.coerceAtLeast(0L))
            }
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Attach / pause / save position on page settle & modal open
    val currentSubUri = subtitleUris[currentItem.id]
    LaunchedEffect(
        currentItem.id,
        currentItem.type,
        pagerState.isScrollInProgress,
        quickPanelOpen,
        isLiveDraggingPanel,
        showEditor,
        slideshowActive,
        currentSubUri
    ) {
        val scrollingOrModal = pagerState.isScrollInProgress ||
            quickPanelOpen ||
            isLiveDraggingPanel ||
            showEditor ||
            slideshowActive
        if (currentItem.type == MediaType.VIDEO) {
            if (scrollingOrModal) {
                if (preparedVideoId == currentItem.id && exoPlayer.isPlaying) {
                    exoPlayer.pause()
                    onUpdatePlaybackPos(currentItem.id, exoPlayer.currentPosition.coerceAtLeast(0L))
                }
            } else {
                val switchingVideo = preparedVideoId != currentItem.id
                val subtitleChanged = preparedSubtitleUri != currentSubUri
                if (switchingVideo || subtitleChanged) {
                    if (preparedVideoId > 0L && switchingVideo) {
                        onUpdatePlaybackPos(preparedVideoId, exoPlayer.currentPosition.coerceAtLeast(0L))
                    }
                    val resumeAt = if (subtitleChanged && !switchingVideo) {
                        exoPlayer.currentPosition.coerceAtLeast(0L)
                    } else if (settings.resumePlayback && currentItem.lastPlayedPosition > 0L) {
                        currentItem.lastPlayedPosition
                    } else {
                        0L
                    }
                    val uri = storage.fileAccess.mediaUriFor(currentItem)
                    if (uri == null) {
                        playbackError = "Vault video file is missing"
                        isFirstFrameReady = false
                    } else {
                        val mItemBuilder = Media3Item.Builder().setUri(uri)
                        if (currentSubUri != null) {
                            val subConfig = Media3Item.SubtitleConfiguration.Builder(currentSubUri)
                                .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                                .build()
                            mItemBuilder.setSubtitleConfigurations(listOf(subConfig))
                        }
                        val factory = DefaultMediaSourceFactory(
                            storage.fileAccess.createMedia3DataSourceFactory(currentItem)
                        )
                        isFirstFrameReady = false
                        playbackError = null
                        exoPlayer.setMediaSource(factory.createMediaSource(mItemBuilder.build()))
                        exoPlayer.prepare()
                        if (resumeAt > 0L) exoPlayer.seekTo(resumeAt)
                        exoPlayer.playWhenReady = true
                        preparedVideoId = currentItem.id
                        preparedSubtitleUri = currentSubUri
                    }
                }
            }
        } else {
            if (preparedVideoId > 0L) {
                onUpdatePlaybackPos(preparedVideoId, exoPlayer.currentPosition.coerceAtLeast(0L))
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                preparedVideoId = -1L
                preparedSubtitleUri = null
            }
            isFirstFrameReady = false
            playbackError = null
        }
    }

    var moreButtonBounds by remember { mutableStateOf(Rect.Zero) }
    var tooltipLabel by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tooltipLabel) {
        if (tooltipLabel != null) {
            delay(1500L)
            tooltipLabel = null
        }
    }

    val dismissDistPx = with(density) { 120.dp.toPx() }
    val dismissVelPx = with(density) { 750.dp.toPx() }
    val dismissMaxFadePx = with(density) { 360.dp.toPx() }
    val quickPanelLiftPx = with(density) { 32.dp.toPx() }

    val handleDismissDrag: (Float) -> Unit = { dy ->
        scope.launch {
            dragDismissAnim.snapTo(dy.coerceAtLeast(0f))
        }
    }
    val handleDismissEnd: (Float, Float) -> Unit = { totalDy, velY ->
        if (totalDy > dismissDistPx || velY > dismissVelPx) {
            triggerAnimatedClose(settledMediaId)
        } else {
            scope.launch {
                dragDismissAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f)
                )
            }
        }
    }

    val isCompactHeight = LocalConfiguration.current.screenHeightDp < 480
    val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val topGuardPx = if (chromeVisible && !showEditor && !slideshowActive) {
        statusBarTopPx + with(density) { 68.dp.toPx() }
    } else 0f
    val bottomChromeGuardPx = if (chromeVisible && !showEditor && !slideshowActive) {
        val baseStackDp = if (isCompactHeight) 114.dp else 132.dp
        val extraVideoDp = if (currentItem.type == MediaType.VIDEO) 100.dp else 0.dp
        navBarBottomPx + with(density) { (baseStackDp + extraVideoDp).toPx() }
    } else {
        with(density) { 24.dp.toPx() }
    }

    val dismissFrac = (dragDismissAnim.value / dismissMaxFadePx).coerceIn(0f, 1f)
    val bgAlpha = ((1f - dismissFrac) * closingAlpha.value).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = bgAlpha))
    ) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            pageSpacing = 16.dp,
            userScrollEnabled = !isCurrentZoomed &&
                !quickPanelOpen &&
                !isLiveDraggingPanel &&
                !showEditor &&
                !slideshowActive &&
                dragDismissAnim.value == 0f,
            key = { idx -> snapshot.orderedIds[idx] },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val dismissScale = 1f - 0.15f * dismissFrac
                    val panelScale = 1f - 0.06f * quickPanelProgress
                    val totalScale = dismissScale * panelScale * closingScale.value
                    scaleX = totalScale
                    scaleY = totalScale
                    alpha = closingAlpha.value
                    translationY = dragDismissAnim.value - quickPanelLiftPx * quickPanelProgress
                }
                .semantics {
                    stateDescription = "Photo ${settledIndex + 1} of ${snapshot.orderedIds.size}"
                    customActions = buildList {
                        if (settledIndex < snapshot.orderedIds.lastIndex) {
                            add(
                                CustomAccessibilityAction("Next item") {
                                    scope.launch { pagerState.animateScrollToPage(settledIndex + 1) }
                                    true
                                }
                            )
                        }
                        if (settledIndex > 0) {
                            add(
                                CustomAccessibilityAction("Previous item") {
                                    scope.launch { pagerState.animateScrollToPage(settledIndex - 1) }
                                    true
                                }
                            )
                        }
                    }
                }
                .testTag("viewer_pager")
        ) { page ->
            val pageMediaId = snapshot.orderedIds[page]
            key(pageMediaId) {
                val pageObserved by observeItem(pageMediaId).collectAsStateWithLifecycle(
                    initialValue = resolveItem(pageMediaId)
                )
                val item = pageObserved ?: resolveItem(pageMediaId)
                if (item == null) {
                    Box(modifier = Modifier.fillMaxSize())
                } else {
                    val pageZoomState = remember(pageMediaId) {
                        pageZoomStates.getOrPut(pageMediaId) { ZoomableTransformState() }
                    }
                    val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                        .coerceIn(-1f, 1f)
                    val absOffset = abs(pageOffset)
                    val depthScale = if (theme.reduceMotion) 1f else (1f - 0.06f * absOffset)
                    val depthAlpha = 1f - 0.40f * absOffset

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = depthScale
                                scaleY = depthScale
                                alpha = depthAlpha
                            }
                    ) {
                        if (item.type == MediaType.VIDEO) {
                            VaultVideoPlayerPage(
                                item = item,
                                exoPlayer = exoPlayer,
                                settings = settings,
                                thumbVersion = thumbVersion,
                                isActivePage = page == pagerState.settledPage &&
                                    !quickPanelOpen &&
                                    !showEditor &&
                                    !slideshowActive,
                                isFirstFrameReady = isFirstFrameReady,
                                playbackError = playbackError,
                                chromeVisible = chromeVisible && !showEditor && !slideshowActive,
                                zoomState = pageZoomState,
                                subtitleUri = subtitleUris[item.id],
                                onSubtitleSelected = { uri -> subtitleUris[item.id] = uri },
                                onTapToggleChrome = { chromeVisible = !chromeVisible },
                                onInteractionActive = { if (chromeVisible) chromeVisible = false },
                                onPagerDragStart = {},
                                onPagerDrag = {},
                                onPagerDragEnd = {},
                                onVerticalDismissDrag = handleDismissDrag,
                                onVerticalDismissEnd = handleDismissEnd,
                                onVerticalPanelDragStart = {
                                    liveDragUpPx = 0f
                                    liveDragVelY = 0f
                                    isLiveDraggingPanel = true
                                    quickPanelOpen = true
                                },
                                onVerticalPanelDrag = { upwardPx ->
                                    liveDragUpPx = upwardPx
                                },
                                onVerticalPanelDragEnd = { upwardPx, velY ->
                                    liveDragUpPx = upwardPx
                                    liveDragVelY = velY
                                    isLiveDraggingPanel = false
                                },
                                onVerticalPanelSwipeUp = {
                                    liveDragUpPx = 0f
                                    liveDragVelY = 0f
                                    isLiveDraggingPanel = false
                                    quickPanelOpen = true
                                },
                                topGuardPx = topGuardPx,
                                bottomChromeGuardPx = bottomChromeGuardPx,
                                onExportVideo = { showExportDialog = true },
                                onEnterPip = onEnterPip
                            )
                        } else {
                            ZoomableImage(
                                item = item,
                                thumbVersion = thumbVersion,
                                storage = storage,
                                isSettled = (page == pagerState.settledPage) && !pagerState.isScrollInProgress,
                                isFillMode = viewerFillMode,
                                viewRotationDeg = pageRotations[item.id] ?: 0,
                                state = pageZoomState,
                                maxZoomLimit = 8f,
                                verticalGesturesEnabled = true,
                                edgeHandoffEnabled = false,
                                deferFullResUntilSettledOrZoomed = true,
                                enableTapAndDoubleTap = true,
                                previewTierPx = 1536,
                                onSingleTap = { chromeVisible = !chromeVisible },
                                onInteractionActive = { if (chromeVisible) chromeVisible = false },
                                onPagerDragStart = {},
                                onPagerDrag = {},
                                onPagerDragEnd = {},
                                onVerticalDismissDrag = handleDismissDrag,
                                onVerticalDismissEnd = handleDismissEnd,
                                onVerticalPanelDragStart = {
                                    liveDragUpPx = 0f
                                    liveDragVelY = 0f
                                    isLiveDraggingPanel = true
                                    quickPanelOpen = true
                                },
                                onVerticalPanelDrag = { upwardPx ->
                                    liveDragUpPx = upwardPx
                                },
                                onVerticalPanelDragEnd = { upwardPx, velY ->
                                    liveDragUpPx = upwardPx
                                    liveDragVelY = velY
                                    isLiveDraggingPanel = false
                                },
                                onVerticalPanelSwipeUp = {
                                    liveDragUpPx = 0f
                                    liveDragVelY = 0f
                                    isLiveDraggingPanel = false
                                    quickPanelOpen = true
                                },
                                topGuardPx = topGuardPx,
                                bottomChromeGuardPx = bottomChromeGuardPx
                            )
                        }
                    }
                }
            }
        }

        // Top soft gradient scrim + Top Bar
        AnimatedVisibility(
            visible = chromeVisible && !showEditor && !slideshowActive,
            enter = fadeIn(tween(if (theme.reduceMotion) 0 else 120)),
            exit = fadeOut(tween(if (theme.reduceMotion) 0 else 120)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassCircleButton(
                        iconRes = UmbraIcons.CaretLeft,
                        contentDescription = "Back",
                        tint = Color.White,
                        overPhoto = true,
                        modifier = Modifier.testTag("viewer_back_btn"),
                        onClick = { triggerAnimatedClose(settledMediaId) }
                    )

                    GlassSurface(
                        shape = CircleShape,
                        overPhoto = true,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(horizontal = 10.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = currentItem.originalName,
                                style = UmbraTextStyles.BodyM,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 170.dp)
                            )
                            Text(
                                text = FormatUtils.formatFullDate(currentItem.dateTaken),
                                style = UmbraTextStyles.Caption.copy(
                                    fontFamily = SoraFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = Color.White.copy(alpha = 0.7f),
                                maxLines = 1
                            )
                        }
                    }

                    if (!readOnlyTrashMode) {
                        GlassCircleButton(
                            iconRes = UmbraIcons.DotsThree,
                            contentDescription = "More options",
                            tint = Color.White,
                            overPhoto = true,
                            modifier = Modifier
                                .onGloballyPositioned { moreButtonBounds = it.boundsInRoot() }
                                .testTag("viewer_more_btn"),
                            onClick = {
                                val menuItems = buildList {
                                    add(
                                        UmbraMenuItem(
                                            id = "slideshow",
                                            label = "Start slideshow",
                                            iconRes = UmbraIcons.PlayCircleDuotone,
                                            onClick = { slideshowActive = true }
                                        )
                                    )
                                    if (currentItem.type == MediaType.IMAGE) {
                                        add(
                                            UmbraMenuItem(
                                                id = "edit",
                                                label = "Edit photo",
                                                iconRes = UmbraIcons.PencilSimple,
                                                onClick = { showEditor = true }
                                            )
                                        )
                                        add(
                                            UmbraMenuItem(
                                                id = "rotate_view",
                                                label = "Rotate view",
                                                iconRes = UmbraIcons.ArrowClockwise,
                                                onClick = {
                                                    val curDeg = pageRotations[currentItem.id] ?: 0
                                                    pageRotations[currentItem.id] = (curDeg + 90) % 360
                                                    pageZoomStates[currentItem.id]?.reset()
                                                }
                                            )
                                        )
                                        add(
                                            UmbraMenuItem(
                                                id = "fit_fill",
                                                label = if (viewerFillMode) "Fit to screen" else "Fill screen",
                                                iconRes = if (viewerFillMode) UmbraIcons.CornersIn else UmbraIcons.CornersOut,
                                                onClick = {
                                                    val nextFill = !viewerFillMode
                                                    viewerFillMode = nextFill
                                                    onSetDefaultViewerFill(nextFill)
                                                }
                                            )
                                        )
                                    }
                                    add(
                                        UmbraMenuItem(
                                            id = "set_bg",
                                            label = "Set as app background",
                                            iconRes = UmbraIcons.ImageDuotone,
                                            dividerBefore = true,
                                            onClick = {
                                                if (currentItem.type == MediaType.IMAGE) {
                                                    onSetAsBackground(currentItem)
                                                } else {
                                                    overlay.showSnackbar("Only images can be used as an app background")
                                                }
                                            }
                                        )
                                    )
                                    add(
                                        UmbraMenuItem(
                                            id = "set_cover",
                                            label = "Set as album cover",
                                            iconRes = UmbraIcons.FolderStar,
                                            onClick = {
                                                val albId = currentItem.albumId
                                                if (albId != null) {
                                                    onSetAsAlbumCover(albId, currentItem.id)
                                                    overlay.showSnackbar("Cover updated")
                                                } else {
                                                    showCoverAlbumPicker = true
                                                }
                                            }
                                        )
                                    )
                                    add(
                                        UmbraMenuItem(
                                            id = "rename",
                                            label = "Rename",
                                            iconRes = UmbraIcons.TextAa,
                                            dividerBefore = true,
                                            onClick = { showRenameDialog = true }
                                        )
                                    )
                                    add(
                                        UmbraMenuItem(
                                            id = "export",
                                            label = "Export to phone gallery",
                                            iconRes = UmbraIcons.Export,
                                            onClick = { showExportDialog = true }
                                        )
                                    )
                                    add(
                                        UmbraMenuItem(
                                            id = "screenshots",
                                            label = if (settings.flagSecure) "Allow in-app screenshots" else "Block in-app screenshots",
                                            iconRes = UmbraIcons.Shield,
                                            dividerBefore = true,
                                            onClick = onToggleAllowScreenshots
                                        )
                                    )
                                }
                                overlay.showPopupMenu(
                                    key = "viewer_more_${currentItem.id}",
                                    anchorBounds = moreButtonBounds,
                                    items = menuItems,
                                    onDismiss = {}
                                )
                            }
                        )
                    } else {
                        Spacer(modifier = Modifier.size(44.dp))
                    }
                }
            }
        }

        // Bottom Controls Stack (§4.1): gradient scrim + handle pill (10dp above dock) + 64dp dock
        AnimatedVisibility(
            visible = chromeVisible && !showEditor && !slideshowActive,
            enter = fadeIn(tween(if (theme.reduceMotion) 0 else 120)),
            exit = fadeOut(tween(if (theme.reduceMotion) 0 else 120)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                        )
                    )
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(
                        start = 20.dp,
                        end = 20.dp,
                        top = if (isCompactHeight) 12.dp else 24.dp,
                        bottom = if (isCompactHeight) 8.dp else 12.dp
                    )
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    tooltipLabel?.let { tip ->
                        AppSurface(
                            shape = CircleShape,
                            tone = AppSurfaceTone.OPAQUE_SHEET
                        ) {
                            Text(
                                text = tip,
                                style = UmbraTextStyles.Caption,
                                fontWeight = FontWeight.Medium,
                                color = theme.textPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    val showActionsCoach = !readOnlyTrashMode &&
                        !quickPanelOpen &&
                        !settings.tipViewerActionsSeen

                    if (showActionsCoach) {
                        CoachMarkTooltip(
                            visible = true,
                            text = "Swipe up for overview",
                            pointerEdge = TooltipPointerEdge.BOTTOM,
                            onDismiss = onDismissActionsTip,
                            testTag = "viewer_actions_coach_mark",
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }

                    if (currentItem.type == MediaType.VIDEO) {
                        // Reserve slot height so VaultVideoPlayerPage controls sit cleanly above handle & dock
                        Spacer(modifier = Modifier.height(if (isCompactHeight) 84.dp else 98.dp))
                    }

                    // Overview handle pill (40×5dp, white 35%, radius 3dp + tiny 16dp caret-up) 10dp above dock (§4.1)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable {
                                haptics.tick()
                                liveDragUpPx = 0f
                                liveDragVelY = 0f
                                isLiveDraggingPanel = false
                                quickPanelOpen = true
                            }
                            .pointerInput(Unit) {
                                val tracker = VelocityTracker()
                                var cumUp = 0f
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        tracker.resetTracking()
                                        cumUp = 0f
                                        liveDragUpPx = 0f
                                        liveDragVelY = 0f
                                        isLiveDraggingPanel = true
                                        quickPanelOpen = true
                                    },
                                    onDragEnd = {
                                        val velY = tracker.calculateVelocity().y
                                        liveDragUpPx = cumUp.coerceAtLeast(0f)
                                        liveDragVelY = velY
                                        isLiveDraggingPanel = false
                                    },
                                    onDragCancel = {
                                        liveDragUpPx = 0f
                                        liveDragVelY = 0f
                                        isLiveDraggingPanel = false
                                    }
                                ) { change, dragAmount ->
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    cumUp = (cumUp - dragAmount).coerceAtLeast(0f)
                                    liveDragUpPx = cumUp
                                    change.consume()
                                }
                            }
                            .padding(horizontal = 20.dp, vertical = 4.dp)
                            .semantics { contentDescription = "Open overview" }
                            .testTag("viewer_overview_handle")
                    ) {
                        PhIcon(
                            resId = UmbraIcons.CaretUp,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.70f),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .width(40.dp)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color.White.copy(alpha = 0.35f))
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    val dockShape = CircleShape
                    val dockBorderBrush = remember(theme.isDark) {
                        val base = if (theme.isDark) Color.White else Color.Black
                        Brush.linearGradient(listOf(base.copy(alpha = 0.16f), base.copy(alpha = 0.04f)))
                    }
                    val dockHighlightBrush = remember(theme.isDark) {
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (theme.isDark) 0.04f else 0.35f),
                                Color.Transparent
                            )
                        )
                    }
                    val dockFill = theme.surface.copy(alpha = 0.92f)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (readOnlyTrashMode) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(64.dp)
                                    .clip(dockShape)
                                    .background(dockFill, dockShape)
                                    .background(dockHighlightBrush, dockShape)
                                    .border(BorderStroke(1.dp, dockBorderBrush), dockShape)
                                    .clickable {
                                        haptics.confirm()
                                        onRestoreTrashItem(currentItem, settledIndex)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PhIcon(
                                        resId = UmbraIcons.ArrowCounterClockwise,
                                        contentDescription = "Restore",
                                        tint = theme.textPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = "Restore",
                                        style = UmbraTextStyles.BodyLSemiBold,
                                        color = theme.textPrimary
                                    )
                                }
                            }

                            ViewerSeparateCircleButton(
                                iconRes = UmbraIcons.Trash,
                                contentDescription = "Delete forever",
                                tint = Color(0xFFFF5A52),
                                fill = dockFill,
                                highlightBrush = dockHighlightBrush,
                                onLongPress = { tooltipLabel = "Delete forever" },
                                onClick = { showDeleteForeverConfirm = true }
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(64.dp)
                                    .clip(dockShape)
                                    .background(dockFill, dockShape)
                                    .background(dockHighlightBrush, dockShape)
                                    .border(BorderStroke(1.dp, dockBorderBrush), dockShape)
                                    .padding(horizontal = 6.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                DockCircularIconButton(
                                    iconRes = if (isCurrentFav) UmbraIcons.HeartFill else UmbraIcons.Heart,
                                    contentDescription = if (isCurrentFav) "Remove favorite" else "Favorite",
                                    tint = if (isCurrentFav) Color(0xFFFF5A6E) else theme.textPrimary.copy(alpha = 0.90f),
                                    iconScale = heartScale.value,
                                    activeBackground = if (isCurrentFav) Color(0xFFFF5A6E).copy(alpha = 0.14f) else null,
                                    modifier = Modifier.weight(1f),
                                    onLongPress = { tooltipLabel = "Favorite" },
                                    onClick = {
                                        haptics.tick()
                                        optimisticFavOverrides = optimisticFavOverrides + (currentItem.id to !isCurrentFav)
                                        onToggleFavorite(currentItem)
                                    }
                                )
                                DockCircularIconButton(
                                    iconRes = UmbraIcons.Info,
                                    contentDescription = "Details",
                                    tint = theme.textPrimary.copy(alpha = 0.90f),
                                    modifier = Modifier.weight(1f),
                                    onLongPress = { tooltipLabel = "Info" },
                                    onClick = { showDetailsSheet = true }
                                )
                                DockCircularIconButton(
                                    iconRes = UmbraIcons.Tag,
                                    contentDescription = "Tags",
                                    tint = theme.textPrimary.copy(alpha = 0.90f),
                                    modifier = Modifier.weight(1f),
                                    onLongPress = { tooltipLabel = "Tags" },
                                    onClick = { showTagsSheet = true }
                                )
                                DockCircularIconButton(
                                    iconRes = UmbraIcons.ShareNetwork,
                                    contentDescription = "Share",
                                    tint = theme.textPrimary.copy(alpha = 0.90f),
                                    modifier = Modifier.weight(1f),
                                    onLongPress = { tooltipLabel = "Share" },
                                    onClick = { onShareItem(currentItem) }
                                )
                                val canEdit = currentItem.type == MediaType.IMAGE
                                DockCircularIconButton(
                                    iconRes = UmbraIcons.SlidersHorizontal,
                                    contentDescription = "Edit",
                                    tint = if (canEdit) theme.textPrimary.copy(alpha = 0.90f) else theme.textTertiary.copy(alpha = 0.45f),
                                    modifier = Modifier.weight(1f),
                                    onLongPress = { tooltipLabel = if (canEdit) "Edit" else "Photos only" },
                                    onClick = {
                                        if (canEdit) {
                                            showEditor = true
                                        } else {
                                            overlay.showSnackbar("Editing is only available for photos")
                                        }
                                    }
                                )
                            }

                            ViewerSeparateCircleButton(
                                iconRes = UmbraIcons.Trash,
                                contentDescription = "Move to Trash",
                                tint = Color(0xFFFF5A52),
                                fill = dockFill,
                                highlightBrush = dockHighlightBrush,
                                onLongPress = { tooltipLabel = "Move to Trash" },
                                onClick = {
                                    haptics.confirm()
                                    onDeleteItem(currentItem, settledIndex)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (quickPanelOpen) {
        ViewerQuickPanel(
            orderedIds = snapshot.orderedIds,
            resolveItem = resolveItem,
            currentIndex = settledIndex,
            currentItem = currentItem,
            isFavorite = isCurrentFav,
            readOnlyTrashMode = readOnlyTrashMode,
            isLiveDragging = isLiveDraggingPanel,
            liveDragUpPx = liveDragUpPx,
            liveDragVelocityY = liveDragVelY,
            thumbVersion = thumbVersion,
            onProgressChange = { frac -> quickPanelProgress = frac },
            onToggleFavorite = {
                optimisticFavOverrides = optimisticFavOverrides + (currentItem.id to !isCurrentFav)
                onToggleFavorite(currentItem)
            },
            onOpenTags = {
                quickPanelOpen = false
                quickPanelProgress = 0f
                showTagsSheet = true
            },
            onDelete = {
                if (readOnlyTrashMode) {
                    quickPanelOpen = false
                    quickPanelProgress = 0f
                    showDeleteForeverConfirm = true
                } else {
                    onDeleteItem(currentItem, settledIndex)
                }
            },
            onRestoreTrash = {
                quickPanelOpen = false
                quickPanelProgress = 0f
                onRestoreTrashItem(currentItem, settledIndex)
            },
            onSelectIndex = { idx ->
                quickPanelOpen = false
                quickPanelProgress = 0f
                scope.launch {
                    pagerState.scrollToPage(idx.coerceIn(0, snapshot.orderedIds.lastIndex))
                }
            },
            onDismiss = {
                quickPanelOpen = false
                isLiveDraggingPanel = false
                liveDragUpPx = 0f
                liveDragVelY = 0f
                quickPanelProgress = 0f
            }
        )
    }

    if (showEditor && currentItem.type == MediaType.IMAGE) {
        MediaEditorOverlay(
            item = currentItem,
            storage = storage,
            thumbVersion = thumbVersion,
            onDismiss = { showEditor = false },
            onSave = { rot, flipH, flipV, bri, con, sat, filter, filterIntensity, cropRect, overwrite ->
                onSaveEdit(currentItem, rot, flipH, flipV, bri, con, sat, filter, filterIntensity, cropRect, overwrite) {
                    showEditor = false
                }
            }
        )
    }

    if (slideshowActive) {
        val slideshowItems = remember(snapshot.orderedIds) {
            snapshot.orderedIds.mapNotNull { resolveItem(it) }
        }
        SlideshowOverlay(
            items = slideshowItems,
            startIndex = settledIndex,
            storage = storage,
            thumbVersion = thumbVersion,
            onDismiss = { slideshowActive = false }
        )
    }

    if (showDetailsSheet) {
        val albumName = currentItem.albumId?.let { id -> albums.find { it.id == id }?.name } ?: "Unsorted"
        MediaDetailsSheet(
            item = currentItem,
            albumName = albumName,
            settings = settings,
            thumbVersion = thumbVersion,
            onInspect = onInspectDetails,
            onRemoveLocationData = onRemoveLocationData,
            onOpenTagsSheet = { showTagsSheet = true },
            onDismiss = { showDetailsSheet = false }
        )
    }

    if (showTagsSheet) {
        MediaTagsSheet(
            item = currentItem,
            allExistingTags = allExistingTags,
            topTagNames = topTagNames,
            onUpdateTags = onUpdateTags,
            onDismiss = { showTagsSheet = false }
        )
    }

    if (showRenameDialog) {
        val (initialBase, ext) = remember(currentItem.id, currentItem.originalName) {
            FilenameValidator.splitBaseAndExtension(currentItem)
        }
        var baseName by remember(currentItem.id) { mutableStateOf(initialBase) }
        var renameError by remember { mutableStateOf<String?>(null) }

        OverlayDialog(
            key = "viewer_rename_${currentItem.id}",
            onDismiss = { showRenameDialog = false }
        ) {
            Text("Rename file", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
            OutlinedTextField(
                value = baseName,
                onValueChange = {
                    baseName = it
                    renameError = null
                },
                label = { Text(if (ext.isNotEmpty()) "Name (.$ext preserved)" else "File name") },
                singleLine = true,
                isError = renameError != null,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = theme.textPrimary,
                    unfocusedTextColor = theme.textPrimary,
                    focusedBorderColor = theme.accent,
                    unfocusedBorderColor = theme.hairline,
                    focusedLabelColor = theme.textSecondary,
                    unfocusedLabelColor = theme.textSecondary
                ),
                modifier = Modifier.fillMaxWidth()
            )
            renameError?.let { err ->
                Text(err, style = UmbraTextStyles.Caption, color = UmbraColors.Destructive)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel", color = theme.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                AppSurface(
                    shape = CircleShape,
                    colorOverride = theme.accent,
                    borderColorOverride = theme.accent,
                    onClick = {
                        onRenameItemValidated(currentItem, baseName) { validated ->
                            if (validated != null) {
                                showRenameDialog = false
                                overlay.showSnackbar("Renamed to $validated")
                            } else {
                                renameError = "Enter a valid file name without / \\ : * ? \" < > |"
                            }
                        }
                    }
                ) {
                    Text(
                        text = "Save",
                        style = UmbraTextStyles.BodyM,
                        fontWeight = FontWeight.SemiBold,
                        color = theme.onAccent,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    if (showExportDialog) {
        var removeAfterExport by remember(currentItem.id) { mutableStateOf(false) }
        val exportHint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "A visible copy is saved to Pictures/UMBRA Export (photos) or Movies/UMBRA Export (videos). The original stays in UMBRA."
        } else {
            "Choose where to save a copy using your device's file picker. The original stays in UMBRA."
        }
        OverlayDialog(
            key = "viewer_export_${currentItem.id}",
            onDismiss = { showExportDialog = false }
        ) {
            Text(
                text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) "Export to phone gallery" else "Save copy",
                style = UmbraTextStyles.TitleM,
                color = theme.textPrimary
            )
            Text(
                text = exportHint,
                style = UmbraTextStyles.BodyM,
                color = theme.textSecondary
            )
            AppCheckboxRow(
                label = "Remove from UMBRA after export",
                checked = removeAfterExport,
                onCheckedChange = { removeAfterExport = it }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showExportDialog = false }) {
                    Text("Cancel", color = theme.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                AppSurface(
                    shape = CircleShape,
                    colorOverride = theme.accent,
                    borderColorOverride = theme.accent,
                    onClick = {
                        val removeFlag = removeAfterExport
                        showExportDialog = false
                        onExportItem(currentItem, removeFlag) { count, err ->
                            if (err != null) {
                                overlay.showSnackbar(err)
                            } else if (count > 0) {
                                overlay.showSnackbar(if (removeFlag) "Exported and moved to Trash" else "Exported")
                            }
                        }
                    }
                ) {
                    Text(
                        text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) "Export" else "Choose location",
                        style = UmbraTextStyles.BodyM,
                        fontWeight = FontWeight.SemiBold,
                        color = theme.onAccent,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    if (showDeleteForeverConfirm) {
        OverlayDialog(
            key = "viewer_delete_forever_${currentItem.id}",
            onDismiss = { showDeleteForeverConfirm = false }
        ) {
            Text("Delete forever?", style = UmbraTextStyles.TitleM, color = UmbraColors.Destructive)
            Text(
                text = "This file will be wiped permanently from your device and cannot be recovered.",
                style = UmbraTextStyles.BodyM,
                color = theme.textSecondary
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showDeleteForeverConfirm = false }) {
                    Text("Cancel", color = theme.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                AppSurface(
                    shape = CircleShape,
                    colorOverride = UmbraColors.Destructive,
                    borderColorOverride = UmbraColors.Destructive,
                    onClick = {
                        showDeleteForeverConfirm = false
                        haptics.confirm()
                        onDeleteForeverItem(currentItem, settledIndex)
                    }
                ) {
                    Text(
                        text = "Delete forever",
                        style = UmbraTextStyles.BodyM,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    if (showCoverAlbumPicker) {
        OverlayBottomSheet(
            key = "viewer_choose_cover_album",
            onDismiss = { showCoverAlbumPicker = false }
        ) {
            Text("Choose album", style = UmbraTextStyles.TitleL, color = theme.textPrimary)
            if (albums.isEmpty()) {
                Text(
                    text = "Create an album first to set a cover.",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary
                )
            } else {
                albums.forEach { alb ->
                    AppSurface(
                        shape = RoundedCornerShape(16.dp),
                        tone = AppSurfaceTone.RAISED,
                        onClick = {
                            onSetAsAlbumCover(alb.id, currentItem.id)
                            showCoverAlbumPicker = false
                            overlay.showSnackbar("Cover updated")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(alb.name, style = UmbraTextStyles.BodyM, fontWeight = FontWeight.Medium, color = theme.textPrimary)
                            Text("${alb.itemCount} items", style = UmbraTextStyles.NumeralsTabularM, color = theme.textSecondary)
                        }
                    }
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DockCircularIconButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    tint: Color,
    iconScale: Float = 1f,
    activeBackground: Color? = null,
    modifier: Modifier = Modifier,
    onLongPress: () -> Unit,
    onClick: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !theme.reduceMotion) 0.92f else 1f,
        animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 100, easing = FastOutSlowInEasing),
        label = "dock_btn_scale"
    )
    val shape = CircleShape
    val keyRingColor = if (theme.isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.06f)

    Box(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongPress
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .clip(shape)
                .background(
                    activeBackground ?: if (pressed) theme.surfaceRaised else Color.Transparent,
                    shape
                )
                .border(1.dp, keyRingColor, shape),
            contentAlignment = Alignment.Center
        ) {
            PhIcon(
                resId = iconRes,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
            )
        }
    }
}

@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ViewerSeparateCircleButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    tint: Color,
    fill: Color,
    highlightBrush: Brush,
    onLongPress: () -> Unit,
    onClick: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    val haptics = LocalUmbraHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !theme.reduceMotion) 0.92f else 1f,
        animationSpec = tween(durationMillis = if (theme.reduceMotion) 0 else 100, easing = FastOutSlowInEasing),
        label = "viewer_delete_scale"
    )
    val shape = CircleShape

    Box(
        modifier = Modifier
            .size(64.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(fill, shape)
            .background(highlightBrush, shape)
            .background(if (pressed) Color(0xFFFF5A52).copy(alpha = 0.14f) else Color.Transparent, shape)
            .border(1.dp, Color(0xFFFF5A52).copy(alpha = 0.35f), shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptics.tick()
                    onClick()
                },
                onLongClick = onLongPress
            ),
        contentAlignment = Alignment.Center
    ) {
        PhIcon(
            resId = iconRes,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
    }
}
