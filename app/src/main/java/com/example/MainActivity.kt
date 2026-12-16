package com.example

import android.app.PictureInPictureParams
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.AlbumBgType
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.prefs.BackgroundMode
import com.example.data.prefs.ThemeMode
import com.example.data.security.PinKeypadHelper
import com.example.data.vault.ViewerSnapshotState
import com.example.ui.UmbraViewModel
import com.example.ui.VaultTaskProgress
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.FloatingGlassNav
import com.example.ui.components.LocalOverlayController
import com.example.ui.components.OverlayController
import com.example.ui.components.OverlayDialog
import com.example.ui.components.OverlayFullscreen
import com.example.ui.components.OverlayHost
import com.example.ui.components.UmbraBackground
import com.example.ui.components.UmbraTab
import com.example.ui.navigation.AppRoute
import com.example.ui.navigation.BackAction
import com.example.ui.navigation.NavSmartAlbum
import com.example.ui.navigation.TabNavigationController
import com.example.ui.navigation.TabNavigationUiState
import com.example.ui.navigation.TabNavigationUiStateSaver
import com.example.ui.screens.AlbumDetailScreen
import com.example.ui.screens.AlbumsScreen
import com.example.ui.screens.CleanupScreen
import com.example.ui.screens.CompareScreen
import com.example.ui.screens.CreateAlbumDialog
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.HomeBentoScreen
import com.example.ui.screens.ImportProgressOverlay
import com.example.ui.screens.ImportSourceDialog
import com.example.ui.screens.LockScreen
import com.example.ui.screens.MediaViewerScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsSection
import com.example.ui.screens.SmartAlbumType
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TrashScreen
import com.example.ui.screens.UninstallWarningDialog
import com.example.ui.screens.VaultAndSettingsScreen
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraTextStyles
import com.example.ui.theme.UmbraTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private fun SmartAlbumType.toNavSmartAlbum(): NavSmartAlbum = when (this) {
    SmartAlbumType.ALL -> NavSmartAlbum.ALL
    SmartAlbumType.FAVORITES -> NavSmartAlbum.FAVORITES
    SmartAlbumType.VIDEOS -> NavSmartAlbum.VIDEOS
    SmartAlbumType.PHOTOS -> NavSmartAlbum.PHOTOS
    SmartAlbumType.RECENT -> NavSmartAlbum.RECENT
    SmartAlbumType.GIFS -> NavSmartAlbum.GIFS
    SmartAlbumType.LARGE -> NavSmartAlbum.LARGE
    SmartAlbumType.TRASH -> NavSmartAlbum.TRASH
}

private fun NavSmartAlbum.toSmartAlbumType(): SmartAlbumType = when (this) {
    NavSmartAlbum.ALL -> SmartAlbumType.ALL
    NavSmartAlbum.FAVORITES -> SmartAlbumType.FAVORITES
    NavSmartAlbum.VIDEOS -> SmartAlbumType.VIDEOS
    NavSmartAlbum.PHOTOS -> SmartAlbumType.PHOTOS
    NavSmartAlbum.RECENT -> SmartAlbumType.RECENT
    NavSmartAlbum.GIFS -> SmartAlbumType.GIFS
    NavSmartAlbum.LARGE -> SmartAlbumType.LARGE
    NavSmartAlbum.TRASH -> SmartAlbumType.TRASH
}

class MainActivity : ComponentActivity() {

    private val viewModel: UmbraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        handleIncomingShareIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
            val hasCustomBg = settings.backgroundMode == BackgroundMode.CUSTOM_IMAGE &&
                settings.customBackgroundPath.isNotBlank()
            val sysDark = isSystemInDarkTheme()
            val isDark = when (settings.themeMode) {
                ThemeMode.DARK, ThemeMode.AMOLED -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> sysDark
            }

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    ) { isDark },
                    navigationBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    ) { isDark }
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                    @Suppress("DEPRECATION")
                    window.isStatusBarContrastEnforced = false
                }
            }

            LaunchedEffect(settings.flagSecure, isLocked) {
                if (settings.flagSecure || isLocked) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    setRecentsScreenshotEnabled(!isLocked)
                }
            }

            var showSplash by rememberSaveable { mutableStateOf(true) }
            val allowCustomBackground = !showSplash && settings.onboardingCompleted && !isLocked

            UmbraTheme(
                settings = settings,
                hasCustomImageBg = hasCustomBg && allowCustomBackground
            ) {
                val activeMedia by viewModel.activeMediaForTheme.collectAsStateWithLifecycle()
                LaunchedEffect(activeMedia?.id, activeMedia?.type, isLocked) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val isVideoReady = !isLocked && activeMedia?.type == MediaType.VIDEO
                        val hint = android.graphics.Rect().also {
                            window.decorView.getGlobalVisibleRect(it)
                        }
                        val paramsBuilder = PictureInPictureParams.Builder()
                            .setAspectRatio(Rational(16, 9))
                            .setAutoEnterEnabled(isVideoReady)
                            .setSeamlessResizeEnabled(true)
                        if (!hint.isEmpty) {
                            paramsBuilder.setSourceRectHint(hint)
                        }
                        setPictureInPictureParams(paramsBuilder.build())
                    }
                }

                UmbraRootApp(
                    viewModel = viewModel,
                    isLocked = isLocked,
                    showSplash = showSplash,
                    allowCustomBackground = allowCustomBackground,
                    onSplashFinished = { showSplash = false },
                    onEnterPip = {
                        val hint = android.graphics.Rect().also {
                            window.decorView.getGlobalVisibleRect(it)
                        }
                        val paramsBuilder = PictureInPictureParams.Builder()
                            .setAspectRatio(Rational(16, 9))
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            paramsBuilder
                                .setAutoEnterEnabled(true)
                                .setSeamlessResizeEnabled(true)
                        }
                        if (!hint.isEmpty) {
                            paramsBuilder.setSourceRectHint(hint)
                        }
                        enterPictureInPictureMode(paramsBuilder.build())
                    },
                    onExitApp = { finish() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackgrounded()
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForegrounded()
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        val uris = mutableListOf<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null) uris.add(uri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (list != null) uris.addAll(list)
            }
        }
        if (uris.isNotEmpty()) {
            val destId = viewModel.settings.value.defaultDestinationAlbumId.takeIf { it > 0 }
            viewModel.startImport(uris, destId)
        }
    }
}

@Composable
private fun UmbraRootApp(
    viewModel: UmbraViewModel,
    isLocked: Boolean,
    showSplash: Boolean,
    allowCustomBackground: Boolean,
    onSplashFinished: () -> Unit,
    onEnterPip: () -> Unit,
    onExitApp: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val allMedia by viewModel.allMedia.collectAsStateWithLifecycle()
    val trashed by viewModel.trashed.collectAsStateWithLifecycle()
    val recentMedia by viewModel.recentMedia.collectAsStateWithLifecycle()
    val albums by viewModel.albumsWithStats.collectAsStateWithLifecycle()
    val totalCount by viewModel.totalCount.collectAsStateWithLifecycle()
    val photoCount by viewModel.photoCount.collectAsStateWithLifecycle()
    val videoCount by viewModel.videoCount.collectAsStateWithLifecycle()
    val favoriteCount by viewModel.favoriteCount.collectAsStateWithLifecycle()
    val trashCount by viewModel.trashCount.collectAsStateWithLifecycle()
    val totalStorageBytes by viewModel.totalStorageBytes.collectAsStateWithLifecycle()
    val freeDeviceBytes by viewModel.freeDeviceBytes.collectAsStateWithLifecycle()
    val thumbCacheBytes by viewModel.thumbCacheBytes.collectAsStateWithLifecycle()
    val importState by viewModel.importState.collectAsStateWithLifecycle()
    val migrationState by viewModel.migrationState.collectAsStateWithLifecycle()
    val deviceSecurityReport by viewModel.deviceSecurityReport.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val taskProgress by viewModel.taskProgress.collectAsStateWithLifecycle()
    val taskError by viewModel.taskError.collectAsStateWithLifecycle()
    val thumbVersion by viewModel.thumbVersion.collectAsStateWithLifecycle()
    val cleanupReport by viewModel.cleanupReport.collectAsStateWithLifecycle()
    val isScanningCleanup by viewModel.isScanningCleanup.collectAsStateWithLifecycle()
    val searchFilterState by viewModel.searchFilterState.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()

    val allTags by viewModel.allTags.collectAsStateWithLifecycle()
    val topTagNames by viewModel.topTagNames.collectAsStateWithLifecycle()
    val allExistingTagNames = remember(allTags) { allTags.map { it.name } }
    val overlayController = remember { OverlayController() }
    val tabSaveableHolder = rememberSaveableStateHolder()

    var showUninstallWarning by remember { mutableStateOf(false) }
    var navState by rememberSaveable(stateSaver = TabNavigationUiStateSaver) {
        mutableStateOf(TabNavigationUiState())
    }
    var navVisible by remember { mutableStateOf(true) }
    var viewerReturnRoute by remember { mutableStateOf<AppRoute>(AppRoute.TabRoot) }
    var scrollBackMediaId by remember { mutableStateOf<Long?>(null) }
    var scrollBackNonce by remember { mutableIntStateOf(0) }
    var galleryPreservedSelection by remember { mutableStateOf<Set<Long>?>(null) }
    var gallerySelectionNonce by remember { mutableIntStateOf(0) }
    var compareReturnRoute by remember { mutableStateOf<AppRoute>(AppRoute.TabRoot) }
    var expandedSettingsSection by remember { mutableStateOf<SettingsSection?>(null) }
    var settingsNavNonce by remember { mutableLongStateOf(0L) }

    var activeSelectionMode by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showCreateAlbumDialog by remember { mutableStateOf(false) }
    var childModalOpen by remember(navState.currentTab, navState.route) { mutableStateOf(false) }
    var pendingImportAlbumId by remember { mutableStateOf<Long?>(null) }
    var pendingNewAlbumName by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingDeleteCountAttempt by remember { mutableIntStateOf(0) }

    // Pending SAF exports for Android 8-9 (API < 29) — zero storage permissions
    var pendingSafExportItem by remember { mutableStateOf<Triple<MediaItem, Boolean, ((Int, String?) -> Unit)?>?>(null) }
    var pendingSafExportBatch by remember { mutableStateOf<Pair<List<MediaItem>, Boolean>?>(null) }

    fun clearAllOverlaysAndModals() {
        overlayController.dismissAll()
        showImportDialog = false
        showCreateAlbumDialog = false
        showUninstallWarning = false
        childModalOpen = false
        activeSelectionMode = false
        navVisible = true
    }

    // Clear search filters & query cleanly whenever leaving Search (except when pushing Viewer/Compare on top)
    var previousRoute by remember { mutableStateOf(navState.route) }
    LaunchedEffect(navState.route) {
        val prev = previousRoute
        val next = navState.route
        if (prev == AppRoute.Search &&
            next != AppRoute.Search &&
            next !is AppRoute.Viewer &&
            next !is AppRoute.Compare
        ) {
            viewModel.clearSearchSession()
        }
        if (next != prev) {
            navVisible = true
        }
        previousRoute = next
    }

    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            overlayController.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    LaunchedEffect(navState.currentTab, navState.route, isLocked) {
        if (!isLocked && navState.route == AppRoute.TabRoot &&
            (navState.currentTab == UmbraTab.HOME || navState.currentTab == UmbraTab.VAULT)
        ) {
            viewModel.refreshStorageMetrics()
        }
    }

    fun applyVaultBackgroundWithFeedback(item: MediaItem) {
        viewModel.setCustomBackgroundFromVault(item) { ok, message, previous ->
            if (ok) {
                overlayController.showSnackbar(
                    message = "App background updated",
                    actionLabel = if (previous != null) "Undo" else null,
                    onAction = previous?.let { snap -> { viewModel.restoreBackgroundSnapshot(snap) } },
                    secondaryActionLabel = "Adjust",
                    onSecondaryAction = {
                        clearAllOverlaysAndModals()
                        expandedSettingsSection = SettingsSection.APPEARANCE
                        settingsNavNonce += 1L
                        navState = TabNavigationController.selectTab(navState, UmbraTab.VAULT)
                            .copy(hasSettingsSubpage = true)
                    },
                    durationMs = 4200L
                )
            } else {
                overlayController.showSnackbar(message)
            }
        }
    }

    fun openViewer(
        orderedIds: List<Long>,
        initialId: Long,
        fromRoute: AppRoute = navState.route,
        isTrash: Boolean = false
    ) {
        val snapshot = ViewerSnapshotState.create(orderedIds, initialId, isTrash = isTrash)
        if (snapshot.isEmpty) return
        viewerReturnRoute = fromRoute
        navState = TabNavigationController.pushRoute(
            navState,
            AppRoute.Viewer(snapshot = snapshot, returnRoute = fromRoute)
        )
    }

    fun popCurrentRoute() {
        when (val action = TabNavigationController.handleBack(navState, hasOverlayOrSelection = false)) {
            is BackAction.Popped -> navState = action.nextState
            BackAction.ExitApp -> onExitApp()
            BackAction.CloseOverlaysOrSelection -> clearAllOverlaysAndModals()
        }
    }

    LaunchedEffect(showSplash, settings.onboardingCompleted, settings.hideUninstallWarning) {
        if (!showSplash && settings.onboardingCompleted && !settings.hideUninstallWarning) {
            showUninstallWarning = true
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(100)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.startImport(uris, pendingImportAlbumId, pendingNewAlbumName)
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.importFolderTree(uri)
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.startImport(uris, pendingImportAlbumId, pendingNewAlbumName)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        val camFile = pendingCameraFile
        if (success && uri != null && camFile != null && camFile.length() > 0L) {
            viewModel.startImport(listOf(uri), pendingImportAlbumId, pendingNewAlbumName)
        } else if (camFile != null) {
            viewModel.storage.fileAccess.secureDeleteFile(camFile, settings.secureDeleteEnabled)
        }
        pendingCameraUri = null
        pendingCameraFile = null
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        val uri = pendingCameraUri
        val camFile = pendingCameraFile
        if (success && uri != null && camFile != null && camFile.length() > 0L) {
            viewModel.startImport(listOf(uri), pendingImportAlbumId, pendingNewAlbumName)
        } else if (camFile != null) {
            viewModel.storage.fileAccess.secureDeleteFile(camFile, settings.secureDeleteEnabled)
        }
        pendingCameraUri = null
        pendingCameraFile = null
    }

    fun launchCameraCapture(destAlbumId: Long?, newAlbumName: String?, isVideo: Boolean) {
        pendingImportAlbumId = destAlbumId
        pendingNewAlbumName = newAlbumName
        val file = viewModel.storage.fileAccess.createOpaqueCameraFile(isVideo = isVideo)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingCameraFile = file
        pendingCameraUri = uri
        val launched = runCatching {
            if (isVideo) {
                captureVideoLauncher.launch(uri)
            } else {
                takePictureLauncher.launch(uri)
            }
        }
        if (launched.isFailure) {
            viewModel.storage.fileAccess.secureDeleteFile(file, settings.secureDeleteEnabled)
            pendingCameraFile = null
            pendingCameraUri = null
            overlayController.showSnackbar("No camera app available on this device")
        }
    }

    val safExportSingleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val pending = pendingSafExportItem
        pendingSafExportItem = null
        if (uri != null && pending != null) {
            val (item, removeAfter, onDone) = pending
            viewModel.exportItemToUri(
                item = item,
                targetUri = uri,
                removeAfterExport = removeAfter,
                onComplete = { count, err ->
                    onDone?.invoke(count, err) ?: run {
                        overlayController.showSnackbar(err ?: "Exported 1 item")
                    }
                }
            )
        }
    }

    val safExportTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val pending = pendingSafExportBatch
        pendingSafExportBatch = null
        if (treeUri != null && pending != null) {
            val (items, removeAfter) = pending
            viewModel.exportItemsToTreeUri(
                items = items,
                treeUri = treeUri,
                removeAfterExport = removeAfter,
                onComplete = { count, err ->
                    overlayController.showSnackbar(
                        err ?: if (count == 1) "Exported 1 item" else "Exported $count items"
                    )
                }
            )
        }
    }

    val deleteRequestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val attempted = pendingDeleteCountAttempt
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            viewModel.showBanner("$attempted original(s) removed from public gallery")
        } else {
            viewModel.showBanner("0 originals removed — delete originals in your phone's gallery app")
        }
        viewModel.dismissImportResult()
    }

    fun removeOriginalsFromGallery(uris: List<Uri>) {
        if (uris.isEmpty()) {
            viewModel.dismissImportResult()
            return
        }
        pendingDeleteCountAttempt = uris.size
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val mediaStoreUris = uris.filter { u ->
                    u.authority == MediaStore.AUTHORITY || u.toString().contains("media")
                }
                if (mediaStoreUris.isNotEmpty()) {
                    val pi = MediaStore.createDeleteRequest(context.contentResolver, mediaStoreUris)
                    deleteRequestLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                    return
                }
            } catch (_: Exception) {
                // Fall through to ContentResolver / notice
            }
        }
        var deleted = 0
        var kept = 0
        uris.forEach { u ->
            val ok = runCatching { context.contentResolver.delete(u, null, null) > 0 }.getOrDefault(false)
            if (ok) deleted++ else kept++
        }
        val msg = if (kept > 0) {
            "$deleted original(s) removed, $kept kept — delete the original in your phone's gallery app"
        } else {
            "$deleted original(s) removed"
        }
        viewModel.showBanner(msg)
        viewModel.dismissImportResult()
    }

    fun trashWithUndo(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModel.moveToTrash(ids, showBanner = false)
        overlayController.showSnackbar(
            message = if (ids.size == 1) "1 moved to Trash" else "${ids.size} moved to Trash",
            actionLabel = "Undo",
            onAction = { viewModel.restoreFromTrash(ids, showBanner = false) }
        )
    }

    fun exportWithProgressSnackbar(items: List<MediaItem>, removeAfterExport: Boolean) {
        if (items.isEmpty()) {
            overlayController.showSnackbar("Nothing to export")
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            if (items.size == 1) {
                val single = items.first()
                pendingSafExportItem = Triple(single, removeAfterExport, null)
                safExportSingleLauncher.launch(single.originalName.ifBlank { "${single.uuid}.${single.extension}" })
            } else {
                pendingSafExportBatch = items to removeAfterExport
                safExportTreeLauncher.launch(null)
            }
            return
        }
        if (items.size > 1) {
            overlayController.showSnackbar("Exporting ${items.size} items…")
        }
        viewModel.exportItemsToGallery(
            items = items,
            removeAfterExport = removeAfterExport,
            showBlockingDialog = false,
            onProgress = { cur, tot ->
                if (tot > 1 && cur < tot) {
                    scope.launch {
                        overlayController.showSnackbar("Exporting $cur of $tot…")
                    }
                }
            },
            onComplete = { count, error ->
                if (error != null) {
                    overlayController.showSnackbar(error)
                } else {
                    overlayController.showSnackbar(
                        if (count == 1) "Exported 1 item to UMBRA Export"
                        else "Exported $count items to UMBRA Export"
                    )
                }
            }
        )
    }

    fun exportSingleFromViewer(item: MediaItem, removeAfterExport: Boolean, onDone: (Int, String?) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            pendingSafExportItem = Triple(item, removeAfterExport, onDone)
            safExportSingleLauncher.launch(item.originalName.ifBlank { "${item.uuid}.${item.extension}" })
            return
        }
        viewModel.exportItemsToGallery(
            items = listOf(item),
            removeAfterExport = removeAfterExport,
            onComplete = onDone
        )
    }

    fun shareMediaItems(items: List<MediaItem>) {
        if (items.isEmpty()) return
        if (items.size > 100) {
            overlayController.showSnackbar("You can share up to 100 items at once")
            return
        }
        scope.launch {
            if (items.size > 3) {
                overlayController.showSnackbar("Preparing ${items.size} items to share…")
            }
            if (items.size == 1) {
                val uri = withContext(Dispatchers.IO) {
                    viewModel.exporter.prepareShareUri(items.first())
                } ?: run {
                    overlayController.showSnackbar("Could not prepare item for sharing")
                    return@launch
                }
                viewModel.markShareDispatched()
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = items.first().mime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Share via"))
            } else {
                val uris = withContext(Dispatchers.IO) {
                    viewModel.exporter.prepareMultipleShareUris(items)
                }
                if (uris.isNotEmpty()) {
                    viewModel.markShareDispatched()
                    val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        type = "*/*"
                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share media"))
                } else {
                    overlayController.showSnackbar("Could not prepare selected items for sharing")
                }
            }
        }
    }

    val activeAlbumId = (navState.route as? AppRoute.AlbumDetail)?.albumId
    val activeAlbum = activeAlbumId?.let { id ->
        val a by viewModel.observeAlbum(id).collectAsStateWithLifecycle(initialValue = null)
        a
    }

    val allMediaMap = remember(allMedia) { allMedia.associateBy { it.id } }
    val trashedMap = remember(trashed) { trashed.associateBy { it.id } }

    CompositionLocalProvider(LocalOverlayController provides overlayController) {
        Box(modifier = Modifier.fillMaxSize()) {
            UmbraBackground(
                settings = settings,
                allowCustomImage = allowCustomBackground,
                albumBgType = activeAlbum?.backgroundType?.takeIf { it != AlbumBgType.INHERIT },
                albumBgRef = activeAlbum?.backgroundRef,
                albumBlur = activeAlbum?.takeIf { it.backgroundType != AlbumBgType.INHERIT }?.blur,
                albumDim = activeAlbum?.takeIf { it.backgroundType != AlbumBgType.INHERIT }?.dim
            )

            when {
                showSplash -> {
                    SplashScreen(onFinished = onSplashFinished)
                }

                !settings.onboardingCompleted -> {
                    OnboardingScreen(
                        onComplete = { pin, len, scrambledLayout, encrypt, recQ, recA ->
                            scope.launch {
                                if (pin != null) {
                                    viewModel.setPin(
                                        pin = pin,
                                        length = len,
                                        scrambledLayout = scrambledLayout ?: PinKeypadHelper.generateScrambledLayout(),
                                        recoveryQuestion = recQ,
                                        recoveryAnswer = recA
                                    )
                                }
                                if (encrypt) {
                                    viewModel.prefs.setEncryptFilesAtRest(true)
                                }
                                viewModel.prefs.setOnboardingCompleted(true)
                            }
                        }
                    )
                }

                isLocked -> {
                    LockScreen(
                        settings = settings,
                        onVerifyPin = viewModel::verifyPin,
                        onRecoveredUnlock = viewModel::unlockSuccess,
                        onVerifyRecovery = viewModel::verifyRecoveryAnswer,
                        onResetVault = viewModel::resetEntireVault
                    )
                }

                else -> {
                    val rootTheme = LocalUmbraTheme.current
                    val modalOpen = showImportDialog || showCreateAlbumDialog || showUninstallWarning ||
                        importState.isImporting || importState.isFinished || childModalOpen ||
                        taskProgress != null || taskError != null || overlayController.hasBlockingOverlay

                    // Root-tab BackHandler (sub-screens handle their own selection / sub-screen back cleanly)
                    BackHandler(enabled = navState.route == AppRoute.TabRoot && !navState.hasSettingsSubpage && !activeSelectionMode && !modalOpen) {
                        popCurrentRoute()
                    }

                    AnimatedContent(
                        targetState = navState.route,
                        contentKey = { r ->
                            when (r) {
                                AppRoute.TabRoot -> "tabs"
                                is AppRoute.AlbumDetail -> "album_${r.albumId}"
                                is AppRoute.SmartAlbum -> "smart_${r.type.name}"
                                AppRoute.Search -> "search"
                                AppRoute.Trash -> "trash"
                                AppRoute.Cleanup -> "cleanup"
                                is AppRoute.Viewer -> "viewer_${r.snapshot.isTrash}"
                                is AppRoute.Compare -> "compare_${r.itemAId}_${r.itemBId}"
                            }
                        },
                        transitionSpec = {
                            val dur = if (rootTheme.reduceMotion) 0 else 140
                            fadeIn(tween(dur, easing = FastOutSlowInEasing))
                                .togetherWith(fadeOut(tween(dur, easing = FastOutSlowInEasing)))
                        },
                        label = "umbra_route_transition"
                    ) { route ->
                        when (route) {
                            AppRoute.TabRoot -> {
                                // Pure 120ms crossfade between the 4 tabs — NO horizontal swipe pager (§2)
                                Crossfade(
                                    targetState = navState.currentTab,
                                    animationSpec = tween(if (rootTheme.reduceMotion) 0 else 120),
                                    label = "umbra_tab_crossfade"
                                ) { tab ->
                                    tabSaveableHolder.SaveableStateProvider(tab.name) {
                                        when (tab) {
                                            UmbraTab.HOME -> {
                                                HomeBentoScreen(
                                                    settings = settings,
                                                    totalCount = totalCount,
                                                    photoCount = photoCount,
                                                    videoCount = videoCount,
                                                    favoriteCount = favoriteCount,
                                                    trashCount = trashCount,
                                                    totalStorageBytes = totalStorageBytes,
                                                    freeDeviceBytes = freeDeviceBytes,
                                                    albums = albums,
                                                    recentMedia = recentMedia,
                                                    allMediaMap = allMediaMap,
                                                    thumbVersion = thumbVersion,
                                                    scrollToMediaId = if (viewerReturnRoute == AppRoute.TabRoot) scrollBackMediaId else null,
                                                    scrollToNonce = if (viewerReturnRoute == AppRoute.TabRoot) scrollBackNonce else 0,
                                                    scrollToTopNonce = if (navState.currentTab == UmbraTab.HOME) navState.scrollToTopNonce else 0,
                                                    onScrollDirectionChange = { navVisible = it },
                                                    onOpenGallery = {
                                                        navState = TabNavigationController.selectTab(
                                                            navState,
                                                            UmbraTab.GALLERY,
                                                            onClearOverlays = ::clearAllOverlaysAndModals
                                                        )
                                                    },
                                                    onOpenAlbums = {
                                                        navState = TabNavigationController.selectTab(
                                                            navState,
                                                            UmbraTab.ALBUMS,
                                                            onClearOverlays = ::clearAllOverlaysAndModals
                                                        )
                                                    },
                                                    onOpenFavorites = {
                                                        navState = TabNavigationController.pushRoute(
                                                            navState,
                                                            AppRoute.SmartAlbum(NavSmartAlbum.FAVORITES)
                                                        )
                                                    },
                                                    onOpenSearch = {
                                                        navState = TabNavigationController.pushRoute(navState, AppRoute.Search)
                                                    },
                                                    onOpenCleanup = {
                                                        navState = TabNavigationController.pushRoute(navState, AppRoute.Cleanup)
                                                    },
                                                    onOpenTrash = {
                                                        navState = TabNavigationController.pushRoute(navState, AppRoute.Trash)
                                                    },
                                                    onOpenSecurity = {
                                                        expandedSettingsSection = SettingsSection.SECURITY
                                                        settingsNavNonce += 1L
                                                        navState = TabNavigationController.selectTab(
                                                            navState,
                                                            UmbraTab.VAULT,
                                                            onClearOverlays = ::clearAllOverlaysAndModals
                                                        ).copy(hasSettingsSubpage = true)
                                                    },
                                                    onOpenStorage = {
                                                        expandedSettingsSection = SettingsSection.STORAGE
                                                        settingsNavNonce += 1L
                                                        navState = TabNavigationController.selectTab(
                                                            navState,
                                                            UmbraTab.VAULT,
                                                            onClearOverlays = ::clearAllOverlaysAndModals
                                                        ).copy(hasSettingsSubpage = true)
                                                    },
                                                    onImportClick = { showImportDialog = true },
                                                    onOpenMedia = { media ->
                                                        openViewer(recentMedia.map { it.id }, media.id, AppRoute.TabRoot)
                                                    }
                                                )
                                            }

                                            UmbraTab.GALLERY -> {
                                                GalleryScreen(
                                                    title = "Gallery",
                                                    media = allMedia,
                                                    pagedMediaProvider = { sortKey -> viewModel.pagedMedia(sortKey.name) },
                                                    totalItemCountOverride = totalCount,
                                                    thumbVersion = thumbVersion,
                                                    albums = albums,
                                                    allExistingTags = allExistingTagNames,
                                                    topTagNames = topTagNames,
                                                    initialMode = settings.defaultGridMode,
                                                    sortKey = settings.gallerySortKey,
                                                    onSortKeyChange = viewModel::setGallerySortKey,
                                                    onViewModeChange = viewModel::setDefaultGridMode,
                                                    initialPinchColumns = settings.galleryPinchColumns,
                                                    onPinchColumnsChange = viewModel::setGalleryPinchColumns,
                                                    scrollToMediaId = if (viewerReturnRoute == AppRoute.TabRoot) scrollBackMediaId else null,
                                                    scrollToNonce = if (viewerReturnRoute == AppRoute.TabRoot) scrollBackNonce else 0,
                                                    scrollToTopNonce = if (navState.currentTab == UmbraTab.GALLERY) navState.scrollToTopNonce else 0,
                                                    selectionResetNonce = navState.selectionResetNonce,
                                                    preservedSelectedIds = if (compareReturnRoute == AppRoute.TabRoot) galleryPreservedSelection else null,
                                                    preservedSelectionNonce = if (compareReturnRoute == AppRoute.TabRoot) gallerySelectionNonce else 0,
                                                    onScrollDirectionChange = { navVisible = it },
                                                    onSelectionModeChange = { activeSelectionMode = it },
                                                    onModalStateChange = { childModalOpen = it },
                                                    onOpenMedia = { media, orderedIds ->
                                                        openViewer(orderedIds, media.id, AppRoute.TabRoot)
                                                    },
                                                    onCompareItems = { itemA, itemB ->
                                                        compareReturnRoute = AppRoute.TabRoot
                                                        galleryPreservedSelection = setOf(itemA.id, itemB.id)
                                                        navState = TabNavigationController.pushRoute(
                                                            navState,
                                                            AppRoute.Compare(itemA.id, itemB.id, AppRoute.TabRoot)
                                                        )
                                                    },
                                                    onOpenCleanup = {
                                                        navState = TabNavigationController.pushRoute(navState, AppRoute.Cleanup)
                                                    },
                                                    onOpenSearch = {
                                                        navState = TabNavigationController.pushRoute(navState, AppRoute.Search)
                                                    },
                                                    onImportClick = { showImportDialog = true },
                                                    onMoveToAlbum = viewModel::moveMediaToAlbum,
                                                    onCreateAlbumAndMove = viewModel::createAlbumAndMove,
                                                    onSetFavorites = viewModel::setFavorites,
                                                    onShareItems = ::shareMediaItems,
                                                    onExportItems = ::exportWithProgressSnackbar,
                                                    onDeleteItems = ::trashWithUndo,
                                                    onBulkAddTag = { ids, tag -> viewModel.bulkAddTag(ids, tag) },
                                                    onSetAlbumCover = viewModel::setAlbumCover,
                                                    onSetAsBackground = ::applyVaultBackgroundWithFeedback,
                                                    showGalleryTip = !settings.tipGallerySeen,
                                                    onDismissGalleryTip = viewModel::markGalleryTipSeen
                                                )
                                            }

                                            UmbraTab.ALBUMS -> {
                                                AlbumsScreen(
                                                    albums = albums,
                                                    allMedia = allMedia,
                                                    trashCount = trashCount,
                                                    thumbVersion = thumbVersion,
                                                    scrollToTopNonce = if (navState.currentTab == UmbraTab.ALBUMS) navState.scrollToTopNonce else 0,
                                                    onModalStateChange = { childModalOpen = it },
                                                    onFocusCoverChange = { cover ->
                                                        viewModel.setActiveMediaForTheme(cover)
                                                    },
                                                    onOpenAlbum = { albumId ->
                                                        navState = TabNavigationController.pushRoute(
                                                            navState,
                                                            AppRoute.AlbumDetail(albumId)
                                                        )
                                                    },
                                                    onOpenSmartAlbum = { smart ->
                                                        val target = if (smart == SmartAlbumType.TRASH) {
                                                            AppRoute.Trash
                                                        } else {
                                                            AppRoute.SmartAlbum(smart.toNavSmartAlbum())
                                                        }
                                                        navState = TabNavigationController.pushRoute(navState, target)
                                                    },
                                                    onCreateAlbum = { name, desc, colorTag ->
                                                        viewModel.createAlbum(name, desc, colorTag)
                                                    },
                                                    onTogglePinAlbum = { alb ->
                                                        scope.launch {
                                                            val real = viewModel.repo.dao.getAlbumById(alb.id) ?: return@launch
                                                            viewModel.updateAlbum(real.copy(pinned = !real.pinned))
                                                            viewModel.showBanner(if (!real.pinned) "Pinned ${real.name}" else "Unpinned ${real.name}")
                                                        }
                                                    }
                                                )
                                            }

                                            UmbraTab.VAULT -> {
                                                VaultAndSettingsScreen(
                                                    settings = settings,
                                                    photoCount = photoCount,
                                                    videoCount = videoCount,
                                                    albumCount = albums.size,
                                                    totalStorageBytes = totalStorageBytes,
                                                    thumbCacheBytes = thumbCacheBytes,
                                                    freeDeviceBytes = freeDeviceBytes,
                                                    allMedia = allMedia,
                                                    albums = albums,
                                                    thumbVersion = thumbVersion,
                                                    migrationState = migrationState,
                                                    deviceSecurityReport = deviceSecurityReport,
                                                    initialExpandedSection = expandedSettingsSection,
                                                    settingsNavNonce = settingsNavNonce,
                                                    vaultSubpageResetNonce = navState.vaultSubpageResetNonce,
                                                    scrollToTopNonce = if (navState.currentTab == UmbraTab.VAULT) navState.scrollToTopNonce else 0,
                                                    onHasSubpageChange = { hasSub ->
                                                        navState = navState.copy(hasSettingsSubpage = hasSub)
                                                    },
                                                    onModalStateChange = { childModalOpen = it },
                                                    onImportClick = { showImportDialog = true },
                                                    onUpdateProfile = viewModel::setVaultProfile,
                                                    onSetProfileHeaderMedia = viewModel::setProfileHeaderMedia,
                                                    onVerifyPinRaw = viewModel::verifyPinRaw,
                                                    onSetPin = viewModel::setPin,
                                                    onDisablePin = viewModel::disablePin,
                                                    onSetAutoLock = viewModel::setAutoLockDelayMs,
                                                    onSetFlagSecure = viewModel::setFlagSecure,
                                                    onSetDisguise = viewModel::setDisguiseMode,
                                                    onToggleShieldStorage = viewModel::toggleShieldStorage,
                                                    onToggleEncryptAtRest = viewModel::toggleEncryptAtRest,
                                                    onSetSecureDelete = viewModel::setSecureDelete,
                                                    onDismissDeviceWarning = viewModel::dismissDeviceWarning,
                                                    onSetSecureCache = viewModel::setSecureCache,
                                                    onSetThemeMode = viewModel::setThemeMode,
                                                    onSetBackgroundMode = viewModel::setBackgroundMode,
                                                    onSetBackgroundBlur = viewModel::setBackgroundBlur,
                                                    onSetBackgroundDim = viewModel::setBackgroundDim,
                                                    onSetBackgroundParallax = viewModel::setBackgroundParallax,
                                                    onSetCustomBgFromUri = viewModel::setCustomBackgroundFromUri,
                                                    onSetCustomBgFromVault = ::applyVaultBackgroundWithFeedback,
                                                    onResetBackground = viewModel::resetBackgroundToDefault,
                                                    onSetDefaultGridMode = viewModel::setDefaultGridMode,
                                                    onSetReduceMotion = viewModel::setReduceMotion,
                                                    onSetDefaultViewerFill = viewModel::setDefaultViewerFill,
                                                    onSetHapticsEnabled = viewModel::setHapticsEnabled,
                                                    onResetFirstUseTips = viewModel::resetFirstUseTips,
                                                    onSetAutoPromptDelete = { v -> scope.launch { viewModel.prefs.setAutoPromptRemoveOriginals(v) } },
                                                    onSetSkipDuplicates = { v -> scope.launch { viewModel.prefs.setSkipDuplicates(v) } },
                                                    onSetStripLocation = { v -> scope.launch { viewModel.prefs.setStripLocationOnImport(v) } },
                                                    onSetAutoThumbQuality = viewModel::setAutoThumbnailQuality,
                                                    onSetThumbQualityTier = viewModel::setThumbnailQualityTier,
                                                    onSetSmartTags = { v -> scope.launch { viewModel.prefs.setSmartTagsEnabled(v) } },
                                                    onClearThumbCache = viewModel::clearThumbCache,
                                                    onExportAllToGallery = { exportWithProgressSnackbar(allMedia, false) },
                                                    onExportBackupUri = viewModel::exportUmbraBackup,
                                                    onImportBackupUri = viewModel::importUmbraBackup,
                                                    onSetDefaultSpeed = { sp -> scope.launch { viewModel.prefs.setDefaultPlaybackSpeed(sp) } },
                                                    onSetResumePlayback = { v -> scope.launch { viewModel.prefs.setResumePlayback(v) } },
                                                    onSetLoopVideo = { v -> scope.launch { viewModel.prefs.setLoopVideo(v) } },
                                                    onSetGestureBV = { v -> scope.launch { viewModel.prefs.setGestureBrightnessVolume(v) } },
                                                    onSetHardwareDecoding = { v -> scope.launch { viewModel.prefs.setHardwareDecoding(v) } },
                                                    onResetVault = viewModel::resetEntireVault
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            is AppRoute.AlbumDetail -> {
                                val alb = activeAlbum
                                val albMedia by viewModel.observeAlbumMedia(route.albumId).collectAsStateWithLifecycle(initialValue = emptyList())
                                val collage by viewModel.observeCollage(route.albumId).collectAsStateWithLifecycle(initialValue = emptyList())
                                if (alb != null) {
                                    AlbumDetailScreen(
                                        album = alb,
                                        allAlbums = albums,
                                        allExistingTags = allExistingTagNames,
                                        topTagNames = topTagNames,
                                        media = albMedia,
                                        collageItems = collage,
                                        settings = settings,
                                        thumbVersion = thumbVersion,
                                        scrollToMediaId = if (viewerReturnRoute == route) scrollBackMediaId else null,
                                        scrollToNonce = if (viewerReturnRoute == route) scrollBackNonce else 0,
                                        selectionResetNonce = navState.selectionResetNonce,
                                        preservedSelectedIds = if (compareReturnRoute == route) galleryPreservedSelection else null,
                                        preservedSelectionNonce = if (compareReturnRoute == route) gallerySelectionNonce else 0,
                                        onSelectionModeChange = { activeSelectionMode = it },
                                        onModalStateChange = { childModalOpen = it },
                                        onBack = { popCurrentRoute() },
                                        onOpenMedia = { media, orderedIds ->
                                            openViewer(orderedIds, media.id, route)
                                        },
                                        onCompareItems = { itemA, itemB ->
                                            compareReturnRoute = route
                                            galleryPreservedSelection = setOf(itemA.id, itemB.id)
                                            navState = TabNavigationController.pushRoute(
                                                navState,
                                                AppRoute.Compare(itemA.id, itemB.id, route)
                                            )
                                        },
                                        onUpdateAlbum = viewModel::updateAlbum,
                                        onDeleteAlbum = { delMedia -> viewModel.deleteAlbum(alb.id, delMedia) },
                                        onMergeAlbum = { targetId -> viewModel.mergeAlbums(alb.id, targetId) },
                                        onExportToGallery = ::exportWithProgressSnackbar,
                                        onExportZip = { uri -> viewModel.exportAlbumZip(alb.name, albMedia, uri) },
                                        onAddCollageMedia = { mediaId -> viewModel.addCollageMedia(alb.id, mediaId) },
                                        onAddCollageSticker = { lbl, emoji -> viewModel.addCollageSticker(alb.id, lbl, emoji) },
                                        onUpdateCollageItem = viewModel::updateCollageItem,
                                        onDeleteCollageItem = viewModel::deleteCollageItem,
                                        onExportCollage = { map -> viewModel.exportCollageAsImage(alb, collage, map) },
                                        onMoveToAlbum = viewModel::moveMediaToAlbum,
                                        onCreateAlbumAndMove = viewModel::createAlbumAndMove,
                                        onSetFavorites = viewModel::setFavorites,
                                        onBulkAddTag = { ids, tag -> viewModel.bulkAddTag(ids, tag) },
                                        onSetAlbumCover = viewModel::setAlbumCover,
                                        onShareItems = ::shareMediaItems,
                                        onDeleteItems = ::trashWithUndo
                                    )
                                } else {
                                    BackHandler { popCurrentRoute() }
                                }
                            }

                            is AppRoute.SmartAlbum -> {
                                val smartType = route.type.toSmartAlbumType()
                                val filtered = remember(smartType, allMedia) {
                                    smartType.filterMedia(allMedia)
                                }
                                GalleryScreen(
                                    title = smartType.title,
                                    media = filtered,
                                    pagedMediaProvider = null,
                                    thumbVersion = thumbVersion,
                                    albums = albums,
                                    allExistingTags = allExistingTagNames,
                                    topTagNames = topTagNames,
                                    initialMode = settings.defaultGridMode,
                                    sortKey = settings.gallerySortKey,
                                    onSortKeyChange = viewModel::setGallerySortKey,
                                    onViewModeChange = viewModel::setDefaultGridMode,
                                    initialPinchColumns = settings.galleryPinchColumns,
                                    onPinchColumnsChange = viewModel::setGalleryPinchColumns,
                                    scrollToMediaId = if (viewerReturnRoute == route) scrollBackMediaId else null,
                                    scrollToNonce = if (viewerReturnRoute == route) scrollBackNonce else 0,
                                    selectionResetNonce = navState.selectionResetNonce,
                                    preservedSelectedIds = if (compareReturnRoute == route) galleryPreservedSelection else null,
                                    preservedSelectionNonce = if (compareReturnRoute == route) gallerySelectionNonce else 0,
                                    showBackButton = true,
                                    onBack = { popCurrentRoute() },
                                    onScrollDirectionChange = { navVisible = it },
                                    onSelectionModeChange = { activeSelectionMode = it },
                                    onModalStateChange = { childModalOpen = it },
                                    onOpenMedia = { media, orderedIds ->
                                        openViewer(orderedIds, media.id, route)
                                    },
                                    onCompareItems = { itemA, itemB ->
                                        compareReturnRoute = route
                                        galleryPreservedSelection = setOf(itemA.id, itemB.id)
                                        navState = TabNavigationController.pushRoute(
                                            navState,
                                            AppRoute.Compare(itemA.id, itemB.id, route)
                                        )
                                    },
                                    onOpenCleanup = {
                                        navState = TabNavigationController.pushRoute(navState, AppRoute.Cleanup)
                                    },
                                    onOpenSearch = {
                                        navState = TabNavigationController.pushRoute(navState, AppRoute.Search)
                                    },
                                    onImportClick = { showImportDialog = true },
                                    onMoveToAlbum = viewModel::moveMediaToAlbum,
                                    onCreateAlbumAndMove = viewModel::createAlbumAndMove,
                                    onSetFavorites = viewModel::setFavorites,
                                    onShareItems = ::shareMediaItems,
                                    onExportItems = ::exportWithProgressSnackbar,
                                    onDeleteItems = ::trashWithUndo,
                                    onBulkAddTag = { ids, tag -> viewModel.bulkAddTag(ids, tag) },
                                    onSetAlbumCover = viewModel::setAlbumCover,
                                    onSetAsBackground = ::applyVaultBackgroundWithFeedback
                                )
                            }

                            AppRoute.Search -> {
                                SearchScreen(
                                    allMedia = allMedia,
                                    filterState = searchFilterState,
                                    results = searchResults,
                                    albums = albums,
                                    allExistingTags = allExistingTagNames,
                                    recentSearches = settings.recentSearches,
                                    topTagNames = topTagNames,
                                    thumbVersion = thumbVersion,
                                    scrollToMediaId = if (viewerReturnRoute == AppRoute.Search) scrollBackMediaId else null,
                                    scrollToNonce = if (viewerReturnRoute == AppRoute.Search) scrollBackNonce else 0,
                                    selectionResetNonce = navState.selectionResetNonce,
                                    preservedSelectedIds = if (compareReturnRoute == AppRoute.Search) galleryPreservedSelection else null,
                                    preservedSelectionNonce = if (compareReturnRoute == AppRoute.Search) gallerySelectionNonce else 0,
                                    onSelectionModeChange = { activeSelectionMode = it },
                                    onModalStateChange = { childModalOpen = it },
                                    onUpdateFilter = viewModel::updateSearchFilter,
                                    onSetQuery = viewModel::setSearchQuery,
                                    onResetFilters = viewModel::resetSearchFilters,
                                    onCommitRecentSearch = viewModel::addRecentSearch,
                                    onClearRecentSearches = viewModel::clearRecentSearches,
                                    onBack = { popCurrentRoute() },
                                    onOpenMedia = { media, orderedIds ->
                                        openViewer(orderedIds, media.id, AppRoute.Search)
                                    },
                                    onCompareItems = { itemA, itemB ->
                                        compareReturnRoute = AppRoute.Search
                                        galleryPreservedSelection = setOf(itemA.id, itemB.id)
                                        navState = TabNavigationController.pushRoute(
                                            navState,
                                            AppRoute.Compare(itemA.id, itemB.id, AppRoute.Search)
                                        )
                                    },
                                    onQuickAddToAlbum = { media, albId ->
                                        viewModel.moveMediaToAlbum(listOf(media.id), albId)
                                    },
                                    onMoveToAlbum = viewModel::moveMediaToAlbum,
                                    onCreateAlbumAndMove = viewModel::createAlbumAndMove,
                                    onDeleteItems = ::trashWithUndo,
                                    onSetFavorites = viewModel::setFavorites,
                                    onShareItems = ::shareMediaItems,
                                    onExportItems = ::exportWithProgressSnackbar,
                                    onBulkAddTag = { ids, tag -> viewModel.bulkAddTag(ids, tag) },
                                    onSetAlbumCover = viewModel::setAlbumCover
                                )
                            }

                            AppRoute.Trash -> {
                                TrashScreen(
                                    trashedItems = trashed,
                                    thumbVersion = thumbVersion,
                                    scrollToMediaId = if (viewerReturnRoute == AppRoute.Trash) scrollBackMediaId else null,
                                    scrollToNonce = if (viewerReturnRoute == AppRoute.Trash) scrollBackNonce else 0,
                                    selectionResetNonce = navState.selectionResetNonce,
                                    onSelectionModeChange = { activeSelectionMode = it },
                                    onBack = { popCurrentRoute() },
                                    onRestore = viewModel::restoreFromTrash,
                                    onDeleteForever = viewModel::permanentlyDelete,
                                    onEmptyTrash = viewModel::emptyTrash,
                                    onOpenMedia = { media, orderedIds ->
                                        openViewer(orderedIds, media.id, AppRoute.Trash, isTrash = true)
                                    }
                                )
                            }

                            AppRoute.Cleanup -> {
                                CleanupScreen(
                                    report = cleanupReport,
                                    isScanning = isScanningCleanup,
                                    thumbVersion = thumbVersion,
                                    onRunScan = viewModel::runCleanupScan,
                                    onBack = { popCurrentRoute() },
                                    onTrashItems = viewModel::moveToTrash,
                                    onOpenMedia = { media, orderedIds ->
                                        openViewer(orderedIds, media.id, AppRoute.Cleanup)
                                    }
                                )
                            }

                            is AppRoute.Viewer -> {
                                MediaViewerScreen(
                                    snapshot = route.snapshot,
                                    resolveItem = { id ->
                                        if (route.snapshot.isTrash) trashedMap[id] else allMediaMap[id]
                                    },
                                    observeItem = viewModel::observeMediaById,
                                    albums = albums,
                                    allExistingTags = allExistingTagNames,
                                    topTagNames = topTagNames,
                                    settings = settings,
                                    storage = viewModel.storage,
                                    thumbVersion = thumbVersion,
                                    onActiveItemChanged = viewModel::setActiveMediaForTheme,
                                    onBack = { lastViewedId ->
                                        scrollBackMediaId = lastViewedId
                                        scrollBackNonce += 1
                                        navState = navState.copy(route = route.returnRoute)
                                    },
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onDeleteItem = { item, _ ->
                                        val curViewer = (navState.route as? AppRoute.Viewer) ?: route
                                        val res = curViewer.snapshot.removeId(item.id)
                                        viewModel.moveToTrash(listOf(item.id), showBanner = false)
                                        navState = if (res.nextSnapshot.isEmpty) {
                                            navState.copy(route = curViewer.returnRoute)
                                        } else {
                                            navState.copy(route = curViewer.copy(snapshot = res.nextSnapshot))
                                        }
                                        overlayController.showSnackbar(
                                            message = "Moved to Trash",
                                            actionLabel = "Undo",
                                            onAction = {
                                                viewModel.restoreFromTrash(listOf(item.id), showBanner = false)
                                                val liveViewer = navState.route as? AppRoute.Viewer
                                                if (liveViewer != null && !liveViewer.snapshot.isTrash) {
                                                    val reinserted = liveViewer.snapshot.reinsertAt(item.id, res.removedIndex)
                                                    navState = navState.copy(route = liveViewer.copy(snapshot = reinserted))
                                                }
                                            }
                                        )
                                    },
                                    onRestoreTrashItem = { item, _ ->
                                        val curViewer = (navState.route as? AppRoute.Viewer) ?: route
                                        val res = curViewer.snapshot.removeId(item.id)
                                        viewModel.restoreFromTrash(listOf(item.id), showBanner = false)
                                        navState = if (res.nextSnapshot.isEmpty) {
                                            navState.copy(route = curViewer.returnRoute)
                                        } else {
                                            navState.copy(route = curViewer.copy(snapshot = res.nextSnapshot))
                                        }
                                        overlayController.showSnackbar("Restored to vault")
                                    },
                                    onDeleteForeverItem = { item, _ ->
                                        val curViewer = (navState.route as? AppRoute.Viewer) ?: route
                                        val res = curViewer.snapshot.removeId(item.id)
                                        viewModel.permanentlyDelete(listOf(item))
                                        navState = if (res.nextSnapshot.isEmpty) {
                                            navState.copy(route = curViewer.returnRoute)
                                        } else {
                                            navState.copy(route = curViewer.copy(snapshot = res.nextSnapshot))
                                        }
                                    },
                                    onShareItem = { shareMediaItems(listOf(it)) },
                                    onExportItem = ::exportSingleFromViewer,
                                    onRenameItemValidated = viewModel::renameMediaValidated,
                                    onUpdateTags = { id, list -> viewModel.updateMediaTags(id, list, silent = true) },
                                    onInspectDetails = viewModel::inspectMediaDetails,
                                    onRemoveLocationData = viewModel::removeLocationData,
                                    onSetAsBackground = ::applyVaultBackgroundWithFeedback,
                                    onSetAsAlbumCover = viewModel::setAlbumCover,
                                    onUpdatePlaybackPos = viewModel::updatePlaybackPosition,
                                    onSetDefaultViewerFill = viewModel::setDefaultViewerFill,
                                    onSaveEdit = viewModel::saveEditedImage,
                                    onEnterPip = onEnterPip,
                                    onToggleAllowScreenshots = viewModel::toggleAllowScreenshots,
                                    onDismissActionsTip = viewModel::markViewerActionsTipSeen
                                )
                            }

                            is AppRoute.Compare -> {
                                val itemA = allMediaMap[route.itemAId]
                                val itemB = allMediaMap[route.itemBId]
                                if (itemA == null || itemB == null) {
                                    LaunchedEffect(Unit) {
                                        navState = navState.copy(route = route.returnRoute)
                                    }
                                } else {
                                    CompareScreen(
                                        initialItemA = itemA,
                                        initialItemB = itemB,
                                        storage = viewModel.storage,
                                        thumbVersion = thumbVersion,
                                        onBack = {
                                            gallerySelectionNonce += 1
                                            navState = navState.copy(route = route.returnRoute)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Bottom nav & "+" remain visible on tab roots AND nested tab screens; hidden in Viewer/Compare/Lock/Selection/Overlays (§2)
                    FloatingGlassNav(
                        currentTab = navState.currentTab,
                        visible = navState.isBottomNavVisible(
                            scrolledVisible = navVisible,
                            hasBlockingOverlay = modalOpen,
                            selectionModeActive = activeSelectionMode
                        ),
                        onSelectTab = { targetTab ->
                            if (targetTab != UmbraTab.VAULT) {
                                expandedSettingsSection = null
                            }
                            navState = TabNavigationController.selectTab(
                                state = navState,
                                targetTab = targetTab,
                                onClearOverlays = ::clearAllOverlaysAndModals
                            )
                        },
                        onImportClick = { showImportDialog = true },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }

            if (showImportDialog) {
                ImportSourceDialog(
                    albums = albums,
                    defaultAlbumId = settings.defaultDestinationAlbumId,
                    stripLocation = settings.stripLocationOnImport,
                    onToggleStripLocation = { v -> scope.launch { viewModel.prefs.setStripLocationOnImport(v) } },
                    onDismiss = { showImportDialog = false },
                    onPickPhotosVideos = { albId, newName ->
                        showImportDialog = false
                        pendingImportAlbumId = albId
                        pendingNewAlbumName = newName
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    onPickFolder = {
                        showImportDialog = false
                        folderPickerLauncher.launch(null)
                    },
                    onPickFiles = { albId, newName ->
                        showImportDialog = false
                        pendingImportAlbumId = albId
                        pendingNewAlbumName = newName
                        filePickerLauncher.launch(arrayOf("*/*"))
                    },
                    onCaptureCamera = { albId, newName, isVideo ->
                        showImportDialog = false
                        launchCameraCapture(albId, newName, isVideo)
                    },
                    onImportFromClipboard = { albId, newName ->
                        showImportDialog = false
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clipUri = cb.primaryClip?.getItemAt(0)?.uri
                        if (clipUri != null) {
                            viewModel.startImport(listOf(clipUri), albId, newName)
                        } else {
                            viewModel.showBanner("No media URI in clipboard. You can also share directly to UMBRA.")
                        }
                    }
                )
            }

            if (showCreateAlbumDialog) {
                CreateAlbumDialog(
                    onDismiss = { showCreateAlbumDialog = false },
                    onCreate = { name, desc, colorTag ->
                        showCreateAlbumDialog = false
                        viewModel.createAlbum(name, desc, colorTag)
                    }
                )
            }

            ImportProgressOverlay(
                state = importState,
                onCancel = viewModel::cancelImport,
                onRunInBackground = { viewModel.dismissImportResult() },
                onRemoveOriginals = ::removeOriginalsFromGallery,
                onKeepOriginals = viewModel::dismissImportResult
            )

            if (showUninstallWarning) {
                UninstallWarningDialog(
                    onDismiss = { dontShow ->
                        showUninstallWarning = false
                        if (dontShow) {
                            scope.launch { viewModel.prefs.setHideUninstallWarning(true) }
                        }
                    }
                )
            }

            taskProgress?.let { progress ->
                VaultTaskProgressDialog(progress = progress)
            }

            taskError?.let { errorMsg ->
                VaultTaskErrorDialog(
                    message = errorMsg,
                    onDismiss = viewModel::clearTaskError
                )
            }

            OverlayHost(
                controller = overlayController,
                bottomNavOffsetDp = if (navState.route is AppRoute.Viewer) 152 else 92
            )
        }
    }
}

@Composable
private fun VaultTaskProgressDialog(progress: VaultTaskProgress) {
    val theme = LocalUmbraTheme.current
    OverlayFullscreen(
        key = "vault_task_progress",
        onDismiss = {}
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            AppSurface(
                shape = RoundedCornerShape(28.dp),
                tone = AppSurfaceTone.OPAQUE_SHEET,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 340.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = progress.title,
                        style = UmbraTextStyles.TitleM,
                        color = theme.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    if (progress.total > 0) {
                        val frac = (progress.current.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { frac },
                            color = theme.accent,
                            trackColor = theme.hairline,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                        Text(
                            text = "${progress.current} of ${progress.total} (${(frac * 100).toInt()}%)",
                            style = UmbraTextStyles.NumeralsTabularM,
                            color = theme.textSecondary
                        )
                    } else {
                        CircularProgressIndicator(color = theme.accent)
                        Text(
                            text = "Please wait…",
                            style = UmbraTextStyles.BodyM,
                            color = theme.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultTaskErrorDialog(
    message: String,
    onDismiss: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    OverlayDialog(
        key = "vault_task_error",
        onDismiss = onDismiss
    ) {
        Text("Action failed", style = UmbraTextStyles.TitleM, color = UmbraColors.Destructive)
        Text(message, style = UmbraTextStyles.BodyM, color = theme.textSecondary)
        Spacer(modifier = Modifier.height(4.dp))
        AppSurface(
            shape = CircleShape,
            colorOverride = theme.accent,
            borderColorOverride = theme.accent,
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Close",
                style = UmbraTextStyles.BodyLSemiBold,
                color = theme.onAccent,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(vertical = 12.dp)
            )
        }
    }
}
