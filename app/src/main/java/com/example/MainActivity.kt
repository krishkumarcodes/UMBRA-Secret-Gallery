package com.example

import android.Manifest
import android.app.PictureInPictureParams
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.AlbumBgType
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.prefs.BackgroundMode
import com.example.data.prefs.ThemeMode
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
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

sealed interface UmbraDestination {
    data object Tabs : UmbraDestination
    data class AlbumDetail(val albumId: Long) : UmbraDestination
    data class SmartAlbum(val type: SmartAlbumType) : UmbraDestination
    data object Search : UmbraDestination
    data object Trash : UmbraDestination
    data object Cleanup : UmbraDestination
    data class Viewer(
        val itemIds: List<Long>,
        val initialId: Long,
        val isTrash: Boolean = false
    ) : UmbraDestination
    data class Compare(
        val itemAId: Long,
        val itemBId: Long
    ) : UmbraDestination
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

            LaunchedEffect(settings.flagSecure) {
                if (settings.flagSecure) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            UmbraTheme(
                settings = settings,
                hasCustomImageBg = hasCustomBg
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
                    }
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
    onEnterPip: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val allMedia by viewModel.allMedia.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val trashed by viewModel.trashed.collectAsStateWithLifecycle()
    val recentMedia by viewModel.recentMedia.collectAsStateWithLifecycle()
    val albums by viewModel.albumsWithStats.collectAsStateWithLifecycle()
    val totalCount by viewModel.totalCount.collectAsStateWithLifecycle()
    val photoCount by viewModel.photoCount.collectAsStateWithLifecycle()
    val videoCount by viewModel.videoCount.collectAsStateWithLifecycle()
    val favoriteCount by viewModel.favoriteCount.collectAsStateWithLifecycle()
    val trashCount by viewModel.trashCount.collectAsStateWithLifecycle()
    val totalStorageBytes by viewModel.totalStorageBytes.collectAsStateWithLifecycle()
    val importState by viewModel.importState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val taskProgress by viewModel.taskProgress.collectAsStateWithLifecycle()
    val taskError by viewModel.taskError.collectAsStateWithLifecycle()
    val thumbVersion by viewModel.thumbVersion.collectAsStateWithLifecycle()
    val cleanupReport by viewModel.cleanupReport.collectAsStateWithLifecycle()
    val isScanningCleanup by viewModel.isScanningCleanup.collectAsStateWithLifecycle()

    val allTags by viewModel.allTags.collectAsStateWithLifecycle()
    val topTagNames by viewModel.topTagNames.collectAsStateWithLifecycle()
    val allExistingTagNames = remember(allTags) { allTags.map { it.name } }
    val overlayController = remember { OverlayController() }

    var showSplash by remember { mutableStateOf(true) }
    var showUninstallWarning by remember { mutableStateOf(false) }
    var currentTab by remember { mutableStateOf(UmbraTab.HOME) }
    var navVisible by remember { mutableStateOf(true) }
    var destination by remember { mutableStateOf<UmbraDestination>(UmbraDestination.Tabs) }
    var viewerReturnDest by remember { mutableStateOf<UmbraDestination>(UmbraDestination.Tabs) }
    var scrollBackMediaId by remember { mutableStateOf<Long?>(null) }
    var scrollBackNonce by remember { mutableIntStateOf(0) }
    var galleryPreservedSelection by remember { mutableStateOf<Set<Long>?>(null) }
    var gallerySelectionNonce by remember { mutableIntStateOf(0) }
    var expandedSettingsSection by remember { mutableStateOf<SettingsSection?>(null) }
    var settingsNavNonce by remember { mutableLongStateOf(0L) }

    var showImportDialog by remember { mutableStateOf(false) }
    var showCreateAlbumDialog by remember { mutableStateOf(false) }
    var childModalOpen by remember(currentTab, destination) { mutableStateOf(false) }
    var pendingImportAlbumId by remember { mutableStateOf<Long?>(null) }
    var pendingNewAlbumName by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingDeleteCountAttempt by remember { mutableStateOf(0) }

    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            overlayController.showSnackbar(msg)
            viewModel.clearBanner()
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
                        expandedSettingsSection = SettingsSection.APPEARANCE
                        settingsNavNonce += 1L
                        navVisible = true
                        currentTab = UmbraTab.VAULT
                        destination = UmbraDestination.Tabs
                    },
                    durationMs = 4200L
                )
            } else {
                overlayController.showSnackbar(message)
            }
        }
    }

    fun openViewer(itemsList: List<Long>, initialId: Long, fromDest: UmbraDestination = destination, isTrash: Boolean = false) {
        viewerReturnDest = fromDest
        destination = UmbraDestination.Viewer(itemsList, initialId, isTrash = isTrash)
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
        if (success && uri != null) {
            viewModel.startImport(listOf(uri), pendingImportAlbumId, pendingNewAlbumName)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val file = File(viewModel.storage.cameraTempDir, "cap_${UUID.randomUUID()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            viewModel.showBanner("Camera permission denied")
        }
    }

    fun launchCameraCapture(destAlbumId: Long?, newAlbumName: String?) {
        pendingImportAlbumId = destAlbumId
        pendingNewAlbumName = newAlbumName
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            val file = File(viewModel.storage.cameraTempDir, "cap_${UUID.randomUUID()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val deleteRequestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val attempted = pendingDeleteCountAttempt
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            viewModel.showBanner("$attempted original(s) removed from public gallery")
        } else {
            viewModel.showBanner("0 originals removed, $attempted kept in public gallery")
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
                // Fall through
            }
        }
        var deleted = 0
        var kept = 0
        uris.forEach { u ->
            val ok = runCatching { context.contentResolver.delete(u, null, null) > 0 }.getOrDefault(false)
            if (ok) deleted++ else kept++
        }
        viewModel.showBanner("$deleted original(s) removed, $kept kept")
        viewModel.dismissImportResult()
    }

    fun shareMediaItems(items: List<MediaItem>) {
        if (items.isEmpty()) return
        scope.launch {
            if (items.size == 1) {
                val uri = viewModel.exporter.prepareShareUri(items.first()) ?: return@launch
                viewModel.markShareDispatched()
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = items.first().mime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Share via"))
            } else {
                val uris = viewModel.exporter.prepareMultipleShareUris(items)
                if (uris.isNotEmpty()) {
                    viewModel.markShareDispatched()
                    val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        type = "*/*"
                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share media"))
                }
            }
        }
    }

    val activeAlbumId = (destination as? UmbraDestination.AlbumDetail)?.albumId
    val activeAlbum = activeAlbumId?.let { id ->
        val a by viewModel.observeAlbum(id).collectAsStateWithLifecycle(initialValue = null)
        a
    }

    val allMediaMap = remember(allMedia) { allMedia.associateBy { it.id } }

    CompositionLocalProvider(LocalOverlayController provides overlayController) {
        Box(modifier = Modifier.fillMaxSize()) {
            UmbraBackground(
                settings = settings,
                albumBgType = activeAlbum?.backgroundType?.takeIf { it != AlbumBgType.INHERIT },
                albumBgRef = activeAlbum?.backgroundRef,
                albumBlur = activeAlbum?.takeIf { it.backgroundType != AlbumBgType.INHERIT }?.blur,
                albumDim = activeAlbum?.takeIf { it.backgroundType != AlbumBgType.INHERIT }?.dim
            )

        when {
            showSplash -> {
                SplashScreen(onFinished = { showSplash = false })
            }

            !settings.onboardingCompleted -> {
                OnboardingScreen(
                    onComplete = { pin, len, scrambledLayout, encrypt, recQ, recA ->
                        scope.launch {
                            if (pin != null) {
                                viewModel.setPin(
                                    pin = pin,
                                    length = len,
                                    scrambledLayout = scrambledLayout ?: com.example.data.security.PinKeypadHelper.generateScrambledLayout(),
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
                when (val dest = destination) {
                    UmbraDestination.Tabs -> {
                        when (currentTab) {
                            UmbraTab.HOME -> {
                                HomeBentoScreen(
                                    settings = settings,
                                    totalCount = totalCount,
                                    photoCount = photoCount,
                                    videoCount = videoCount,
                                    favoriteCount = favoriteCount,
                                    trashCount = trashCount,
                                    totalStorageBytes = totalStorageBytes,
                                    freeDeviceBytes = viewModel.storage.availableInternalBytes(),
                                    albums = albums,
                                    recentMedia = recentMedia,
                                    allMediaMap = allMediaMap,
                                    thumbVersion = thumbVersion,
                                    scrollToMediaId = if (viewerReturnDest == UmbraDestination.Tabs) scrollBackMediaId else null,
                                    scrollToNonce = if (viewerReturnDest == UmbraDestination.Tabs) scrollBackNonce else 0,
                                    onScrollDirectionChange = { navVisible = it },
                                    onOpenGallery = {
                                        navVisible = true
                                        currentTab = UmbraTab.GALLERY
                                    },
                                    onOpenAlbums = {
                                        navVisible = true
                                        currentTab = UmbraTab.ALBUMS
                                    },
                                    onOpenFavorites = { destination = UmbraDestination.SmartAlbum(SmartAlbumType.FAVORITES) },
                                    onOpenSearch = { destination = UmbraDestination.Search },
                                    onOpenCleanup = { destination = UmbraDestination.Cleanup },
                                    onOpenTrash = { destination = UmbraDestination.Trash },
                                    onOpenSecurity = {
                                        expandedSettingsSection = SettingsSection.SECURITY
                                        settingsNavNonce += 1L
                                        navVisible = true
                                        currentTab = UmbraTab.VAULT
                                    },
                                    onOpenStorage = {
                                        expandedSettingsSection = SettingsSection.STORAGE
                                        settingsNavNonce += 1L
                                        navVisible = true
                                        currentTab = UmbraTab.VAULT
                                    },
                                    onToggleTheme = viewModel::toggleDarkLightTheme,
                                    onImportClick = { showImportDialog = true },
                                    onOpenMedia = { media ->
                                        openViewer(recentMedia.map { it.id }, media.id, UmbraDestination.Tabs)
                                    }
                                )
                            }

                            UmbraTab.GALLERY -> {
                                GalleryScreen(
                                    title = "Gallery",
                                    media = allMedia,
                                    pagedMediaProvider = { sortOpt -> viewModel.pagedMedia(sortOpt.name) },
                                    totalItemCountOverride = totalCount,
                                    thumbVersion = thumbVersion,
                                    albums = albums,
                                    initialMode = settings.defaultGridMode,
                                    previewOnLongPress = settings.previewOnLongPress,
                                    scrollToMediaId = if (viewerReturnDest == UmbraDestination.Tabs) scrollBackMediaId else null,
                                    scrollToNonce = if (viewerReturnDest == UmbraDestination.Tabs) scrollBackNonce else 0,
                                    preservedSelectedIds = galleryPreservedSelection,
                                    preservedSelectionNonce = gallerySelectionNonce,
                                    onScrollDirectionChange = { navVisible = it },
                                    onModalStateChange = { childModalOpen = it },
                                    onOpenMedia = { media, orderedIds ->
                                        openViewer(orderedIds, media.id, UmbraDestination.Tabs)
                                    },
                                    onCompareItems = { itemA, itemB ->
                                        galleryPreservedSelection = setOf(itemA.id, itemB.id)
                                        destination = UmbraDestination.Compare(itemA.id, itemB.id)
                                    },
                                    onOpenCleanup = { destination = UmbraDestination.Cleanup },
                                    onOpenSearch = { destination = UmbraDestination.Search },
                                    onImportClick = { showImportDialog = true },
                                    onMoveToAlbum = viewModel::moveMediaToAlbum,
                                    onSetFavorites = viewModel::setFavorites,
                                    onShareItems = ::shareMediaItems,
                                    onExportItems = { itemsToExport -> viewModel.exportItemsToGallery(itemsToExport) },
                                    onDeleteItems = viewModel::moveToTrash,
                                    onLockItems = viewModel::setMediaLocked,
                                    onSetAsBackground = ::applyVaultBackgroundWithFeedback
                                )
                            }

                            UmbraTab.ALBUMS -> {
                                AlbumsScreen(
                                    albums = albums,
                                    allMedia = allMedia,
                                    trashCount = trashCount,
                                    thumbVersion = thumbVersion,
                                    onModalStateChange = { childModalOpen = it },
                                    onFocusCoverChange = { cover ->
                                        viewModel.setActiveMediaForTheme(cover)
                                    },
                                    onOpenAlbum = { albumId ->
                                        destination = UmbraDestination.AlbumDetail(albumId)
                                    },
                                    onOpenSmartAlbum = { smart ->
                                        destination = if (smart == SmartAlbumType.TRASH) {
                                            UmbraDestination.Trash
                                        } else {
                                            UmbraDestination.SmartAlbum(smart)
                                        }
                                    },
                                    onCreateAlbum = { name, desc, colorTag, pin ->
                                        viewModel.createAlbum(name, desc, colorTag, pin = pin)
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
                                    thumbCacheBytes = viewModel.storage.calculateThumbCacheSize(),
                                    allMedia = allMedia,
                                    albums = albums,
                                    thumbVersion = thumbVersion,
                                    initialExpandedSection = expandedSettingsSection,
                                    settingsNavNonce = settingsNavNonce,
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
                                    onToggleEncryptAtRest = viewModel::toggleEncryptAtRest,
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
                                    onSetPreviewOnLongPress = viewModel::setPreviewOnLongPress,
                                    onSetAutoPromptDelete = { v -> scope.launch { viewModel.prefs.setAutoPromptRemoveOriginals(v) } },
                                    onSetSkipDuplicates = { v -> scope.launch { viewModel.prefs.setSkipDuplicates(v) } },
                                    onSetStripLocation = { v -> scope.launch { viewModel.prefs.setStripLocationOnImport(v) } },
                                    onSetAutoThumbQuality = viewModel::setAutoThumbnailQuality,
                                    onSetThumbQualityTier = viewModel::setThumbnailQualityTier,
                                    onSetSmartTags = { v -> scope.launch { viewModel.prefs.setSmartTagsEnabled(v) } },
                                    onClearThumbCache = viewModel::clearThumbCache,
                                    onExportAllToGallery = { viewModel.exportItemsToGallery(allMedia) },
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

                    is UmbraDestination.AlbumDetail -> {
                        val alb = activeAlbum
                        val albMedia by viewModel.observeAlbumMedia(dest.albumId).collectAsStateWithLifecycle(initialValue = emptyList())
                        val collage by viewModel.observeCollage(dest.albumId).collectAsStateWithLifecycle(initialValue = emptyList())
                        if (alb != null) {
                            AlbumDetailScreen(
                                album = alb,
                                allAlbums = albums,
                                media = albMedia,
                                collageItems = collage,
                                settings = settings,
                                thumbVersion = thumbVersion,
                                scrollToMediaId = if (viewerReturnDest == dest) scrollBackMediaId else null,
                                scrollToNonce = if (viewerReturnDest == dest) scrollBackNonce else 0,
                                onModalStateChange = { childModalOpen = it },
                                onBack = { destination = UmbraDestination.Tabs },
                                onOpenMedia = { media, orderedIds ->
                                    openViewer(orderedIds, media.id, dest)
                                },
                                onUpdateAlbum = viewModel::updateAlbum,
                                onSetAlbumPin = viewModel::setAlbumPin,
                                onDeleteAlbum = { delMedia -> viewModel.deleteAlbum(alb.id, delMedia) },
                                onMergeAlbum = { targetId -> viewModel.mergeAlbums(alb.id, targetId) },
                                onExportToGallery = { itemsToExport -> viewModel.exportItemsToGallery(itemsToExport) },
                                onExportZip = { uri -> viewModel.exportAlbumZip(alb.name, albMedia, uri) },
                                onAddCollageMedia = { mediaId -> viewModel.addCollageMedia(alb.id, mediaId) },
                                onAddCollageSticker = { lbl, emoji -> viewModel.addCollageSticker(alb.id, lbl, emoji) },
                                onUpdateCollageItem = viewModel::updateCollageItem,
                                onDeleteCollageItem = viewModel::deleteCollageItem,
                                onExportCollage = { map -> viewModel.exportCollageAsImage(alb, collage, map) },
                                onMoveToAlbum = viewModel::moveMediaToAlbum,
                                onSetFavorites = viewModel::setFavorites,
                                onShareItems = ::shareMediaItems,
                                onDeleteItems = viewModel::moveToTrash
                            )
                        } else {
                            BackHandler { destination = UmbraDestination.Tabs }
                        }
                    }

                    is UmbraDestination.SmartAlbum -> {
                        BackHandler { destination = UmbraDestination.Tabs }
                        val filtered = remember(dest.type, allMedia, favorites) {
                            when (dest.type) {
                                SmartAlbumType.ALL -> allMedia
                                SmartAlbumType.FAVORITES -> favorites
                                SmartAlbumType.VIDEOS -> allMedia.filter { it.type == MediaType.VIDEO }
                                SmartAlbumType.PHOTOS -> allMedia.filter { it.type == MediaType.IMAGE }
                                SmartAlbumType.RECENT -> allMedia.take(25)
                                SmartAlbumType.GIFS -> allMedia.filter { it.extension.equals("gif", true) }
                                SmartAlbumType.LARGE -> allMedia.filter { it.size > 20L * 1024L * 1024L }
                                SmartAlbumType.TRASH -> emptyList()
                            }
                        }
                        GalleryScreen(
                            title = dest.type.title,
                            media = filtered,
                            pagedMediaProvider = null,
                            thumbVersion = thumbVersion,
                            albums = albums,
                            initialMode = settings.defaultGridMode,
                            previewOnLongPress = settings.previewOnLongPress,
                            scrollToMediaId = if (viewerReturnDest == dest) scrollBackMediaId else null,
                            scrollToNonce = if (viewerReturnDest == dest) scrollBackNonce else 0,
                            showBackButton = true,
                            onBack = { destination = UmbraDestination.Tabs },
                            onScrollDirectionChange = {},
                            onModalStateChange = { childModalOpen = it },
                            onOpenMedia = { media, orderedIds ->
                                openViewer(orderedIds, media.id, dest)
                            },
                            onOpenCleanup = { destination = UmbraDestination.Cleanup },
                            onOpenSearch = { destination = UmbraDestination.Search },
                            onImportClick = { showImportDialog = true },
                            onMoveToAlbum = viewModel::moveMediaToAlbum,
                            onSetFavorites = viewModel::setFavorites,
                            onShareItems = ::shareMediaItems,
                            onExportItems = { itemsToExport -> viewModel.exportItemsToGallery(itemsToExport) },
                            onDeleteItems = viewModel::moveToTrash,
                            onLockItems = viewModel::setMediaLocked,
                            onSetAsBackground = ::applyVaultBackgroundWithFeedback
                        )
                    }

                    UmbraDestination.Search -> {
                        SearchScreen(
                            allMedia = allMedia,
                            albums = albums,
                            recentSearches = settings.recentSearches,
                            topTagNames = topTagNames,
                            smartTagsEnabled = settings.smartTagsEnabled,
                            thumbVersion = thumbVersion,
                            previewOnLongPress = settings.previewOnLongPress,
                            scrollToMediaId = if (viewerReturnDest == UmbraDestination.Search) scrollBackMediaId else null,
                            scrollToNonce = if (viewerReturnDest == UmbraDestination.Search) scrollBackNonce else 0,
                            onCommitRecentSearch = viewModel::addRecentSearch,
                            onClearRecentSearches = viewModel::clearRecentSearches,
                            onBack = { destination = UmbraDestination.Tabs },
                            onOpenMedia = { media, orderedIds ->
                                openViewer(orderedIds, media.id, UmbraDestination.Search)
                            },
                            onQuickAddToAlbum = { media, albId ->
                                viewModel.moveMediaToAlbum(listOf(media.id), albId)
                            },
                            onDeleteItems = viewModel::moveToTrash,
                            onSetFavorites = viewModel::setFavorites,
                            onShareItems = ::shareMediaItems
                        )
                    }

                    UmbraDestination.Trash -> {
                        TrashScreen(
                            trashedItems = trashed,
                            thumbVersion = thumbVersion,
                            previewOnLongPress = settings.previewOnLongPress,
                            scrollToMediaId = if (viewerReturnDest == UmbraDestination.Trash) scrollBackMediaId else null,
                            scrollToNonce = if (viewerReturnDest == UmbraDestination.Trash) scrollBackNonce else 0,
                            onBack = { destination = UmbraDestination.Tabs },
                            onRestore = viewModel::restoreFromTrash,
                            onDeleteForever = viewModel::permanentlyDelete,
                            onEmptyTrash = viewModel::emptyTrash,
                            onOpenMedia = { media, orderedIds ->
                                openViewer(orderedIds, media.id, UmbraDestination.Trash, isTrash = true)
                            }
                        )
                    }

                    UmbraDestination.Cleanup -> {
                        CleanupScreen(
                            report = cleanupReport,
                            isScanning = isScanningCleanup,
                            thumbVersion = thumbVersion,
                            previewOnLongPress = settings.previewOnLongPress,
                            onRunScan = viewModel::runCleanupScan,
                            onBack = { destination = UmbraDestination.Tabs },
                            onTrashItems = viewModel::moveToTrash,
                            onOpenMedia = { media, orderedIds ->
                                openViewer(orderedIds, media.id, UmbraDestination.Cleanup)
                            }
                        )
                    }

                    is UmbraDestination.Viewer -> {
                        val viewerItems = remember(dest.itemIds, allMedia, trashed) {
                            val pool = if (dest.isTrash) trashed.associateBy { it.id } else allMedia.associateBy { it.id }
                            dest.itemIds.mapNotNull { pool[it] }
                        }
                        if (viewerItems.isEmpty()) {
                            LaunchedEffect(Unit) {
                                destination = viewerReturnDest
                            }
                        } else {
                            MediaViewerScreen(
                                items = viewerItems,
                                initialMediaId = dest.initialId,
                                albums = albums,
                                allExistingTags = allExistingTagNames,
                                topTagNames = topTagNames,
                                settings = settings,
                                storage = viewModel.storage,
                                thumbVersion = thumbVersion,
                                readOnlyTrashMode = dest.isTrash,
                                onActiveItemChanged = viewModel::setActiveMediaForTheme,
                                onBack = { lastViewedId ->
                                    scrollBackMediaId = lastViewedId
                                    scrollBackNonce += 1
                                    destination = viewerReturnDest
                                },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onDeleteItem = { item ->
                                    val remaining = dest.itemIds.filter { it != item.id }
                                    viewModel.moveToTrash(listOf(item.id), showBanner = false)
                                    if (remaining.isEmpty()) {
                                        destination = viewerReturnDest
                                    } else {
                                        val oldIdx = dest.itemIds.indexOf(item.id).coerceAtLeast(0)
                                        val nextId = remaining[oldIdx.coerceAtMost(remaining.lastIndex)]
                                        destination = dest.copy(itemIds = remaining, initialId = nextId)
                                    }
                                    overlayController.showSnackbar(
                                        message = "Moved to Trash",
                                        actionLabel = "Undo",
                                        onAction = {
                                            viewModel.restoreFromTrash(listOf(item.id), showBanner = false)
                                        }
                                    )
                                },
                                onRestoreTrashItem = { item ->
                                    val remaining = dest.itemIds.filter { it != item.id }
                                    viewModel.restoreFromTrash(listOf(item.id), showBanner = false)
                                    if (remaining.isEmpty()) {
                                        destination = viewerReturnDest
                                    } else {
                                        val oldIdx = dest.itemIds.indexOf(item.id).coerceAtLeast(0)
                                        val nextId = remaining[oldIdx.coerceAtMost(remaining.lastIndex)]
                                        destination = dest.copy(itemIds = remaining, initialId = nextId)
                                    }
                                    overlayController.showSnackbar("Restored to vault")
                                },
                                onDeleteForeverItem = { item ->
                                    val remaining = dest.itemIds.filter { it != item.id }
                                    viewModel.permanentlyDelete(listOf(item))
                                    if (remaining.isEmpty()) {
                                        destination = viewerReturnDest
                                    } else {
                                        val oldIdx = dest.itemIds.indexOf(item.id).coerceAtLeast(0)
                                        val nextId = remaining[oldIdx.coerceAtMost(remaining.lastIndex)]
                                        destination = dest.copy(itemIds = remaining, initialId = nextId)
                                    }
                                },
                                onShareItem = { shareMediaItems(listOf(it)) },
                                onExportItem = { item, removeAfterExport, onDone ->
                                    viewModel.exportItemsToGallery(
                                        items = listOf(item),
                                        removeAfterExport = removeAfterExport,
                                        onComplete = onDone
                                    )
                                },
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
                                onToggleAllowScreenshots = viewModel::toggleAllowScreenshots
                            )
                        }
                    }

                    is UmbraDestination.Compare -> {
                        val itemA = allMediaMap[dest.itemAId]
                        val itemB = allMediaMap[dest.itemBId]
                        if (itemA == null || itemB == null) {
                            LaunchedEffect(Unit) {
                                destination = UmbraDestination.Tabs
                            }
                        } else {
                            CompareScreen(
                                initialItemA = itemA,
                                initialItemB = itemB,
                                storage = viewModel.storage,
                                thumbVersion = thumbVersion,
                                onBack = {
                                    gallerySelectionNonce += 1
                                    destination = UmbraDestination.Tabs
                                }
                            )
                        }
                    }
                }

                val modalOpen = showImportDialog || showCreateAlbumDialog || showUninstallWarning ||
                    importState.isImporting || importState.isFinished || childModalOpen ||
                    taskProgress != null || taskError != null || overlayController.hasBlockingOverlay
                if (destination == UmbraDestination.Tabs) {
                    FloatingGlassNav(
                        currentTab = currentTab,
                        visible = navVisible && !modalOpen,
                        onSelectTab = {
                            if (it != UmbraTab.VAULT) expandedSettingsSection = null
                            navVisible = true
                            currentTab = it
                        },
                        onImportClick = { showImportDialog = true },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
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
                onCaptureCamera = { albId, newName ->
                    showImportDialog = false
                    launchCameraCapture(albId, newName)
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
                onCreate = { name, desc, colorTag, pin ->
                    showCreateAlbumDialog = false
                    viewModel.createAlbum(name, desc, colorTag, pin = pin)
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

        // Global progress dialog for long vault operations (AES encryption/decryption, gallery export, .umbra backup/restore)
        taskProgress?.let { progress ->
            VaultTaskProgressDialog(progress = progress)
        }

        // Global error modal for backup/restore failures
        taskError?.let { errorMsg ->
            VaultTaskErrorDialog(
                message = errorMsg,
                onDismiss = viewModel::clearTaskError
            )
        }

        // Root-level OverlayHost handles all sheets, dialogs, popups, fullscreen overlays & floating snackbar
        OverlayHost(
            controller = overlayController,
            bottomNavOffsetDp = if (destination is UmbraDestination.Viewer) 152 else 92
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
