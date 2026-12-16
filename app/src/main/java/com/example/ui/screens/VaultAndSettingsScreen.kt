package com.example.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.example.BuildConfig
import com.example.data.db.AlbumWithStats
import com.example.data.db.MediaItem
import com.example.data.db.StorageMode
import com.example.data.prefs.BackgroundMode
import com.example.data.prefs.DisguiseMode
import com.example.data.prefs.GridViewMode
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.ThumbnailQualityTier
import com.example.data.prefs.VaultSettings
import com.example.data.security.DeviceSecurityReport
import com.example.data.vault.MigrationProgressState
import com.example.data.vault.VaultThumbKey
import com.example.ui.components.AppChip
import com.example.ui.components.AppCircleButton
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
import com.example.ui.components.DisableSensitiveFieldFeatures
import com.example.ui.components.FormatUtils
import com.example.ui.components.OverlayDialog
import com.example.ui.components.PhIcon
import com.example.ui.components.PinFlowMode
import com.example.ui.components.SquircleShape
import com.example.ui.components.UmbraCrescentLogo
import com.example.ui.components.UmbraIcons
import com.example.ui.components.UmbraPinFlowDialog
import com.example.ui.components.UmbraSliderRow
import com.example.ui.components.UmbraSwitch
import com.example.ui.components.sensitivePinKeyboardOptions
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class SettingsSection(
    val title: String,
    val subtitle: String,
    @DrawableRes val iconRes: Int
) {
    SECURITY("Security & lock", "PIN lock, encryption, screenshots", UmbraIcons.LockKeyDuotone),
    APPEARANCE("Appearance", "Theme, background, layout", UmbraIcons.PaletteDuotone),
    STORAGE("Import & storage", "Duplicates, metadata, cache & usage", UmbraIcons.HardDrivesDuotone),
    BACKUP("Backup & export", "Restore to gallery, .umbra backup", UmbraIcons.ArchiveBoxDuotone),
    PLAYBACK("Playback", "Speed, resume, gestures, decoding", UmbraIcons.PlayCircleDuotone),
    ABOUT("About", "Offline by design, changelog, reset", UmbraIcons.InfoDuotone)
}

@Composable
fun VaultAndSettingsScreen(
    settings: VaultSettings,
    photoCount: Int,
    videoCount: Int,
    albumCount: Int,
    totalStorageBytes: Long,
    thumbCacheBytes: Long,
    freeDeviceBytes: Long = 0L,
    allMedia: List<MediaItem>,
    albums: List<AlbumWithStats>,
    thumbVersion: Int = 0,
    migrationState: MigrationProgressState = MigrationProgressState(),
    deviceSecurityReport: DeviceSecurityReport = DeviceSecurityReport(false, false, false),
    initialExpandedSection: SettingsSection? = null,
    settingsNavNonce: Long = 0L,
    vaultSubpageResetNonce: Int = 0,
    scrollToTopNonce: Int = 0,
    onHasSubpageChange: (Boolean) -> Unit = {},
    onModalStateChange: (Boolean) -> Unit = {},
    onImportClick: () -> Unit,
    onUpdateProfile: (String, String) -> Unit,
    onSetProfileHeaderMedia: (Long) -> Unit,
    onVerifyPinRaw: (String, (Boolean) -> Unit) -> Unit,
    onSetPin: (String, Int, String, String?, String?) -> Unit,
    onDisablePin: () -> Unit,
    onSetAutoLock: (Long) -> Unit,
    onSetFlagSecure: (Boolean) -> Unit,
    onSetDisguise: (DisguiseMode) -> Unit,
    onToggleShieldStorage: (Boolean) -> Unit = {},
    onToggleEncryptAtRest: (Boolean) -> Unit,
    onSetSecureDelete: (Boolean) -> Unit = {},
    onDismissDeviceWarning: () -> Unit = {},
    onSetSecureCache: (Boolean) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetBackgroundMode: (BackgroundMode) -> Unit,
    onSetBackgroundBlur: (Float) -> Unit,
    onSetBackgroundDim: (Float) -> Unit,
    onSetBackgroundParallax: (Boolean) -> Unit,
    onSetCustomBgFromUri: (Uri) -> Unit,
    onSetCustomBgFromVault: (MediaItem) -> Unit,
    onResetBackground: () -> Unit,
    onSetDefaultGridMode: (GridViewMode) -> Unit,
    onSetReduceMotion: (Boolean) -> Unit,
    onSetDefaultViewerFill: (Boolean) -> Unit = {},
    onSetHapticsEnabled: (Boolean) -> Unit = {},
    onResetFirstUseTips: () -> Unit = {},
    onSetAutoPromptDelete: (Boolean) -> Unit,
    onSetSkipDuplicates: (Boolean) -> Unit,
    onSetStripLocation: (Boolean) -> Unit,
    onSetAutoThumbQuality: (Boolean) -> Unit,
    onSetThumbQualityTier: (ThumbnailQualityTier) -> Unit,
    onSetSmartTags: (Boolean) -> Unit,
    onClearThumbCache: () -> Unit,
    onExportAllToGallery: () -> Unit,
    onExportBackupUri: (Uri, String) -> Unit,
    onImportBackupUri: (Uri, String) -> Unit,
    onSetDefaultSpeed: (Float) -> Unit,
    onSetResumePlayback: (Boolean) -> Unit,
    onSetLoopVideo: (Boolean) -> Unit,
    onSetGestureBV: (Boolean) -> Unit,
    onSetHardwareDecoding: (Boolean) -> Unit,
    onResetVault: () -> Unit
) {
    val theme = LocalUmbraTheme.current

    var activeSection by remember(initialExpandedSection) { mutableStateOf(initialExpandedSection) }
    var showEditProfile by remember { mutableStateOf(false) }
    var activePinFlowMode by remember { mutableStateOf<PinFlowMode?>(null) }
    var pendingEncryptConfirm by remember { mutableStateOf<Boolean?>(null) }
    var pendingShieldDisableConfirm by remember { mutableStateOf(false) }
    var showProtectionLearnMore by remember { mutableStateOf(false) }
    var showBackupPassDialog by remember { mutableStateOf<Boolean?>(null) }
    var pendingBackupUri by remember { mutableStateOf<Uri?>(null) }
    var showChangelog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showVaultBgPicker by remember { mutableStateOf(false) }

    val anyModalOpen = showEditProfile || activePinFlowMode != null || pendingEncryptConfirm != null ||
        pendingShieldDisableConfirm || showProtectionLearnMore ||
        showBackupPassDialog != null || showChangelog || showResetConfirm || showVaultBgPicker
    LaunchedEffect(anyModalOpen) {
        onModalStateChange(anyModalOpen)
    }

    val customBgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(onSetCustomBgFromUri) }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            pendingBackupUri = uri
            showBackupPassDialog = true
        }
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingBackupUri = uri
            showBackupPassDialog = false
        }
    }

    LaunchedEffect(activeSection) {
        onHasSubpageChange(activeSection != null)
    }

    LaunchedEffect(initialExpandedSection, settingsNavNonce) {
        if (initialExpandedSection != null) activeSection = initialExpandedSection
    }

    LaunchedEffect(vaultSubpageResetNonce) {
        if (vaultSubpageResetNonce > 0) activeSection = null
    }

    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPad = 64.dp + 12.dp + navBarInset + 28.dp

    if (activeSection != null) {
        val currentSec = activeSection!!
        BackHandler { activeSection = null }
        val subpageListState = rememberLazyListState()
        LaunchedEffect(currentSec) {
            subpageListState.scrollToItem(0)
        }
        LaunchedEffect(scrollToTopNonce) {
            if (scrollToTopNonce <= 0) return@LaunchedEffect
            if (theme.reduceMotion) {
                subpageListState.scrollToItem(0)
            } else {
                subpageListState.animateScrollToItem(0)
            }
        }

        val sectionHeroSummary = remember(
            currentSec,
            settings,
            totalStorageBytes,
            thumbCacheBytes,
            photoCount,
            videoCount
        ) {
            when (currentSec) {
                SettingsSection.SECURITY -> {
                    val pinText = if (settings.pinEnabled) "PIN on" else "PIN off"
                    val storageText = when {
                        settings.encryptFilesAtRest -> "AES-256-GCM on"
                        settings.shieldStorageEnabled -> "Shield on"
                        else -> "Standard storage"
                    }
                    "$pinText · $storageText"
                }
                SettingsSection.APPEARANCE -> {
                    val themeLbl = settings.themeMode.name.lowercase().replaceFirstChar { it.uppercase() }
                    val bgLbl = if (settings.backgroundMode == BackgroundMode.CUSTOM_IMAGE) "Custom background" else "Ambient glow"
                    "$themeLbl theme · $bgLbl"
                }
                SettingsSection.STORAGE -> {
                    "${FormatUtils.formatBytes(totalStorageBytes)} stored · ${FormatUtils.formatBytes(thumbCacheBytes)} cache"
                }
                SettingsSection.BACKUP -> {
                    "${FormatUtils.formatCount(photoCount + videoCount)} vault items ready for offline backup"
                }
                SettingsSection.PLAYBACK -> {
                    "${settings.defaultPlaybackSpeed}x speed · ${if (settings.hardwareDecoding) "Hardware decode" else "Software decode"}"
                }
                SettingsSection.ABOUT -> {
                    "v${BuildConfig.VERSION_NAME} (${BuildConfig.BUILD_TAG}) · 100% offline"
                }
            }
        }

        LazyColumn(
            state = subpageListState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .displayCutoutPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = listBottomPad),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .height(56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AppCircleButton(
                        iconRes = UmbraIcons.CaretLeft,
                        contentDescription = "Back",
                        onClick = { activeSection = null }
                    )
                    Text(
                        text = currentSec.title,
                        style = UmbraTextStyles.SettingsTitle,
                        color = theme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // UI Upgrade #5: Compact hero header at top of each settings page
            item {
                AppSurface(
                    shape = RoundedCornerShape(24.dp),
                    tone = AppSurfaceTone.SURFACE,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .testTag("settings_hero_${currentSec.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AppSurface(
                            shape = CircleShape,
                            tone = AppSurfaceTone.RAISED,
                            modifier = Modifier.size(44.dp)
                        ) {
                            PhIcon(
                                resId = currentSec.iconRes,
                                contentDescription = currentSec.title,
                                tint = theme.textPrimary,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentSec.title,
                                style = UmbraTextStyles.TitleM,
                                color = theme.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = sectionHeroSummary,
                                style = UmbraTextStyles.BodyM,
                                color = theme.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            item {
                Box(modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
                when (currentSec) {
                    SettingsSection.SECURITY -> SecuritySettingsPage(
                        settings = settings,
                        migrationState = migrationState,
                        deviceSecurityReport = deviceSecurityReport,
                        onDismissDeviceWarning = onDismissDeviceWarning,
                        onSetPinClick = { activePinFlowMode = PinFlowMode.SET_PIN },
                        onChangePinClick = { activePinFlowMode = PinFlowMode.CHANGE_PIN },
                        onTurnOffPinClick = { activePinFlowMode = PinFlowMode.TURN_OFF_PIN },
                        onSetAutoLock = onSetAutoLock,
                        onSetFlagSecure = onSetFlagSecure,
                        onSetDisguise = onSetDisguise,
                        onRequestToggleShield = { enable ->
                            if (!enable && !settings.encryptFilesAtRest && allMedia.isNotEmpty()) {
                                pendingShieldDisableConfirm = true
                            } else {
                                onToggleShieldStorage(enable)
                            }
                        },
                        onRequestToggleEncryptAtRest = { enable ->
                            if (allMedia.isNotEmpty()) {
                                pendingEncryptConfirm = enable
                            } else {
                                onToggleEncryptAtRest(enable)
                            }
                        },
                        onSetSecureDelete = onSetSecureDelete,
                        onOpenLearnMore = { showProtectionLearnMore = true },
                        onSetSecureCache = onSetSecureCache
                    )

                    SettingsSection.APPEARANCE -> AppearanceSettingsPage(
                        settings = settings,
                        onSetThemeMode = onSetThemeMode,
                        onSetBackgroundMode = onSetBackgroundMode,
                        onPickPhonePhoto = {
                            customBgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onPickVaultPhoto = { showVaultBgPicker = true },
                        onResetBackground = onResetBackground,
                        onSetBackgroundBlur = onSetBackgroundBlur,
                        onSetBackgroundDim = onSetBackgroundDim,
                        onSetBackgroundParallax = onSetBackgroundParallax,
                        onSetDefaultGridMode = onSetDefaultGridMode,
                        onSetReduceMotion = onSetReduceMotion,
                        onSetDefaultViewerFill = onSetDefaultViewerFill,
                        onSetHapticsEnabled = onSetHapticsEnabled,
                        onResetFirstUseTips = onResetFirstUseTips
                    )

                    SettingsSection.STORAGE -> StorageSettingsPage(
                        settings = settings,
                        totalStorageBytes = totalStorageBytes,
                        thumbCacheBytes = thumbCacheBytes,
                        freeDeviceBytes = freeDeviceBytes,
                        albums = albums,
                        onSetAutoPromptDelete = onSetAutoPromptDelete,
                        onSetSkipDuplicates = onSetSkipDuplicates,
                        onSetStripLocation = onSetStripLocation,
                        onSetSmartTags = onSetSmartTags,
                        onSetAutoThumbQuality = onSetAutoThumbQuality,
                        onSetThumbQualityTier = onSetThumbQualityTier,
                        onClearThumbCache = onClearThumbCache
                    )

                    SettingsSection.BACKUP -> BackupSettingsPage(
                        onExportAllToGallery = onExportAllToGallery,
                        onExportUmbra = {
                            backupExportLauncher.launch("UMBRA_Backup_${System.currentTimeMillis()}.umbra")
                        },
                        onRestoreUmbra = {
                            backupImportLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                        }
                    )

                    SettingsSection.PLAYBACK -> PlaybackSettingsPage(
                        settings = settings,
                        onSetDefaultSpeed = onSetDefaultSpeed,
                        onSetResumePlayback = onSetResumePlayback,
                        onSetLoopVideo = onSetLoopVideo,
                        onSetGestureBV = onSetGestureBV,
                        onSetHardwareDecoding = onSetHardwareDecoding
                    )

                    SettingsSection.ABOUT -> AboutSettingsPage(
                        onOpenChangelog = { showChangelog = true },
                        onRequestReset = { showResetConfirm = true }
                    )
                }
                }
            }
        }
    } else {
        val headerPhoto = remember(settings.profileHeaderMediaId, allMedia) {
            allMedia.find { it.id == settings.profileHeaderMediaId }
        }
        val squircle = remember { SquircleShape() }
        val vaultListState = rememberLazyListState()
        LaunchedEffect(scrollToTopNonce) {
            if (scrollToTopNonce <= 0) return@LaunchedEffect
            if (theme.reduceMotion) {
                vaultListState.scrollToItem(0)
            } else {
                vaultListState.animateScrollToItem(0)
            }
        }
        val collapseRangePx = with(LocalDensity.current) { 56.dp.toPx() }
        val titleCollapseFraction by remember(collapseRangePx) {
            derivedStateOf {
                if (vaultListState.firstVisibleItemIndex > 0) 1f
                else (vaultListState.firstVisibleItemScrollOffset / collapseRangePx).coerceIn(0f, 1f)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .displayCutoutPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // UI Upgrade #1: Collapsing large title 40sp -> 22sp via GPU graphicsLayer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .padding(horizontal = 20.dp)
                    .height(52.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "Vault",
                    style = UmbraTextStyles.PageTitleSerif,
                    color = theme.textPrimary,
                    modifier = Modifier.graphicsLayer {
                        val frac = titleCollapseFraction
                        val scale = 1f - (1f - 22f / 40f) * frac
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        translationY = 4f * (1f - frac)
                    }
                )
            }

            LazyColumn(
                state = vaultListState,
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = listBottomPad),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {

            // Profile Card
            item {
                AppSurface(
                    shape = RoundedCornerShape(28.dp),
                    tone = AppSurfaceTone.SURFACE,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            if (headerPhoto != null) {
                                Image(
                                    painter = rememberAsyncImagePainter(
                                        model = VaultThumbKey(item = headerPhoto, targetTierPx = 384, version = thumbVersion)
                                    ),
                                    contentDescription = "Vault avatar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(squircle)
                                        .clickable { showEditProfile = true }
                                )
                            } else {
                                UmbraCrescentLogo(
                                    size = 72.dp,
                                    modifier = Modifier.clickable { showEditProfile = true }
                                )
                            }

                            AppSurface(
                                shape = CircleShape,
                                tone = AppSurfaceTone.RAISED,
                                onClick = { showEditProfile = true },
                                modifier = Modifier.testTag("edit_vault_profile_btn")
                            ) {
                                Text(
                                    text = "Edit",
                                    style = UmbraTextStyles.BodyM,
                                    fontWeight = FontWeight.Medium,
                                    color = theme.textPrimary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = settings.vaultName,
                            style = UmbraTextStyles.TitleXL,
                            color = theme.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = settings.vaultHandle,
                            style = UmbraTextStyles.BodyM,
                            color = theme.textSecondary,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (settings.encryptFilesAtRest) {
                                "Private offline vault encrypted locally on this device."
                            } else {
                                "Private offline vault stored privately on this device."
                            },
                            style = UmbraTextStyles.BodyM,
                            color = theme.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(18.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProfileStatCell(
                                value = FormatUtils.formatCount(photoCount),
                                label = "Photos",
                                modifier = Modifier.weight(1f)
                            )
                            VerticalDivider(
                                color = theme.hairline,
                                thickness = 1.dp,
                                modifier = Modifier.fillMaxHeight().padding(vertical = 4.dp)
                            )
                            ProfileStatCell(
                                value = FormatUtils.formatCount(videoCount),
                                label = "Videos",
                                modifier = Modifier.weight(1f)
                            )
                            VerticalDivider(
                                color = theme.hairline,
                                thickness = 1.dp,
                                modifier = Modifier.fillMaxHeight().padding(vertical = 4.dp)
                            )
                            ProfileStatCell(
                                value = FormatUtils.formatCount(albumCount),
                                label = "Albums",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(CircleShape)
                                .background(UmbraColors.CtaPastelGradient)
                                .clickable(onClick = onImportClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Import media",
                                    style = UmbraTextStyles.BodyLSemiBold,
                                    color = Color(0xFF0A0A0C)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                PhIcon(
                                    resId = UmbraIcons.Plus,
                                    contentDescription = null,
                                    tint = Color(0xFF0A0A0C),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Inset-Grouped Settings Container (36dp icon tiles, crisp 1-line subtitles per §8)
            item {
                AppSurface(
                    shape = RoundedCornerShape(24.dp),
                    tone = AppSurfaceTone.SURFACE,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsSection.entries.forEachIndexed { index, section ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(68.dp)
                                    .clickable { activeSection = section }
                                    .padding(horizontal = 16.dp)
                                    .testTag("settings_card_${section.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppSurface(
                                    shape = squircle,
                                    tone = AppSurfaceTone.RAISED,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    PhIcon(
                                        resId = section.iconRes,
                                        contentDescription = section.title,
                                        tint = theme.textPrimary,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = section.title,
                                        style = UmbraTextStyles.BodyLSemiBold,
                                        color = theme.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = section.subtitle,
                                        style = UmbraTextStyles.BodyM,
                                        color = theme.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                PhIcon(
                                    resId = UmbraIcons.CaretRight,
                                    contentDescription = null,
                                    tint = theme.textTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (index < SettingsSection.entries.lastIndex) {
                                HorizontalDivider(
                                    color = theme.hairline,
                                    thickness = 1.dp,
                                    modifier = Modifier.padding(start = 66.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }

    // Edit Vault Profile (rename vault, handle, change avatar image)
    if (showEditProfile) {
        var name by remember { mutableStateOf(settings.vaultName) }
        var handle by remember { mutableStateOf(settings.vaultHandle) }
        SettingsModalDialog(key = "settings_edit_profile", onDismiss = { showEditProfile = false }) {
            Text("Edit vault profile", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Vault name") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = theme.textPrimary,
                    unfocusedTextColor = theme.textPrimary,
                    focusedBorderColor = theme.accent,
                    unfocusedBorderColor = theme.hairline
                ),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = handle,
                onValueChange = { handle = it },
                label = { Text("Handle") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = theme.textPrimary,
                    unfocusedTextColor = theme.textPrimary,
                    focusedBorderColor = theme.accent,
                    unfocusedBorderColor = theme.hairline
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Text("Avatar image", style = UmbraTextStyles.Caption, color = theme.textSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = if (settings.profileHeaderMediaId <= 0L) 2.dp else 1.dp,
                                color = if (settings.profileHeaderMediaId <= 0L) theme.accent else theme.hairline,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { onSetProfileHeaderMedia(-1L) },
                        contentAlignment = Alignment.Center
                    ) {
                        UmbraCrescentLogo(size = 44.dp)
                    }
                }
                items(allMedia.take(24), key = { it.id }) { m ->
                    val selected = settings.profileHeaderMediaId == m.id
                    Image(
                        painter = rememberAsyncImagePainter(
                            model = VaultThumbKey(item = m, targetTierPx = 160, version = thumbVersion)
                        ),
                        contentDescription = m.originalName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) theme.accent else theme.hairline,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { onSetProfileHeaderMedia(m.id) }
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showEditProfile = false }) { Text("Cancel", color = theme.textSecondary) }
                Spacer(modifier = Modifier.width(8.dp))
                PrimaryPillButton("Save") {
                    onUpdateProfile(name, handle)
                    showEditProfile = false
                }
            }
        }
    }

    // Scrambled PIN Dial Setup / Change / Turn-Off Flow (Zero system keyboard)
    activePinFlowMode?.let { mode ->
        UmbraPinFlowDialog(
            mode = mode,
            currentPinLength = settings.pinLength,
            existingEncryptedLayout = settings.pinKeypadLayoutEnc,
            reduceMotion = theme.reduceMotion,
            onVerifyCurrentPin = onVerifyPinRaw,
            onDismiss = { activePinFlowMode = null },
            onComplete = { newPin, newLen, newLayout, recQ, recA ->
                when (mode) {
                    PinFlowMode.SET_PIN, PinFlowMode.CHANGE_PIN -> {
                        if (!newPin.isNullOrBlank()) {
                            onSetPin(newPin, newLen, newLayout, recQ, recA)
                        }
                    }
                    PinFlowMode.TURN_OFF_PIN -> onDisablePin()
                    PinFlowMode.VERIFY_ONLY -> Unit
                }
                activePinFlowMode = null
            }
        )
    }

    // Encryption toggle warning dialog
    pendingEncryptConfirm?.let { enable ->
        SettingsModalDialog(key = "settings_encrypt_confirm", onDismiss = { pendingEncryptConfirm = null }) {
            Text(
                text = if (enable) "Encrypt existing files?" else "Decrypt vault files?",
                style = UmbraTextStyles.TitleM,
                color = theme.textPrimary
            )
            Text(
                text = if (enable) {
                    "Encrypting existing files with AES-256-GCM takes time on large libraries. You can keep using UMBRA once finished."
                } else {
                    "Decrypting existing files takes time on large libraries. Files remain inside private offline app storage."
                },
                style = UmbraTextStyles.BodyM,
                color = theme.textSecondary
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { pendingEncryptConfirm = null }) {
                    Text("Cancel", color = theme.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                PrimaryPillButton(if (enable) "Encrypt" else "Decrypt") {
                    pendingEncryptConfirm = null
                    onToggleEncryptAtRest(enable)
                }
            }
        }
    }

    // .umbra Backup / Restore passphrase modal (Export enforces min 6 chars + matching confirm)
    showBackupPassDialog?.let { isExport ->
        var pass by remember { mutableStateOf("") }
        var confirmPass by remember { mutableStateOf("") }
        var showPass by remember { mutableStateOf(false) }
        var validationError by remember { mutableStateOf<String?>(null) }

        SettingsModalDialog(key = "settings_backup_pass", onDismiss = { showBackupPassDialog = null }) {
            Text(
                text = if (isExport) "Encrypt .umbra backup" else "Restore .umbra backup",
                style = UmbraTextStyles.TitleM,
                color = theme.textPrimary
            )
            if (isExport) {
                Text(
                    text = "Choose a backup password (minimum 6 characters). If lost, the backup cannot be recovered.",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary
                )
            } else {
                Text(
                    text = "Enter the passphrase used to encrypt this .umbra archive.",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary
                )
            }
            DisableSensitiveFieldFeatures {
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it; validationError = null },
                    label = { Text("Backup passphrase") },
                    singleLine = true,
                    keyboardOptions = sensitivePinKeyboardOptions(KeyboardType.Password),
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPass = !showPass }) {
                            PhIcon(
                                resId = if (showPass) UmbraIcons.EyeSlash else UmbraIcons.Eye,
                                contentDescription = if (showPass) "Hide passphrase" else "Show passphrase",
                                tint = theme.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = theme.textPrimary,
                        unfocusedTextColor = theme.textPrimary,
                        focusedBorderColor = theme.accent,
                        unfocusedBorderColor = theme.hairline
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (isExport) {
                    OutlinedTextField(
                        value = confirmPass,
                        onValueChange = { confirmPass = it; validationError = null },
                        label = { Text("Confirm passphrase") },
                        singleLine = true,
                        keyboardOptions = sensitivePinKeyboardOptions(KeyboardType.Password),
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = theme.textPrimary,
                            unfocusedTextColor = theme.textPrimary,
                            focusedBorderColor = theme.accent,
                            unfocusedBorderColor = theme.hairline
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            validationError?.let { err ->
                Text(err, style = UmbraTextStyles.Caption, color = UmbraColors.Destructive)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showBackupPassDialog = null }) {
                    Text("Cancel", color = theme.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                PrimaryPillButton(if (isExport) "Export" else "Restore") {
                    val uri = pendingBackupUri
                    if (uri == null) {
                        showBackupPassDialog = null
                    } else if (isExport) {
                        when {
                            pass.length < 6 -> validationError = "Password must be at least 6 characters"
                            pass != confirmPass -> validationError = "Passwords do not match"
                            else -> {
                                onExportBackupUri(uri, pass)
                                showBackupPassDialog = null
                            }
                        }
                    } else {
                        if (pass.isEmpty()) {
                            validationError = "Enter your backup passphrase"
                        } else {
                            onImportBackupUri(uri, pass)
                            showBackupPassDialog = null
                        }
                    }
                }
            }
        }
    }

    if (showVaultBgPicker) {
        SettingsModalDialog(key = "settings_vault_bg_picker", onDismiss = { showVaultBgPicker = false }) {
            Text("Pick background from vault", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
            if (allMedia.isEmpty()) {
                Text("No items in vault yet.", style = UmbraTextStyles.BodyM, color = theme.textSecondary)
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(allMedia.take(30), key = { it.id }) { m ->
                        Image(
                            painter = rememberAsyncImagePainter(
                                model = VaultThumbKey(item = m, targetTierPx = 384, version = thumbVersion)
                            ),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onSetCustomBgFromVault(m)
                                    showVaultBgPicker = false
                                }
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showVaultBgPicker = false }) { Text("Close", color = theme.textSecondary) }
            }
        }
    }

    if (showChangelog) {
        SettingsModalDialog(key = "settings_changelog", onDismiss = { showChangelog = false }) {
            Text("Changelog", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
            Column(
                modifier = Modifier
                    .height(260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "v0.9.0 (${BuildConfig.BUILD_TAG})\n" +
                        "• Frozen immutable viewer ID snapshot with key(mediaId) pages and settledPage tracking — eliminates shuffling during swipes, favorites, imports, or deletions\n" +
                        "• Rebuilt Half/Full Overview panel with 1:1 finger swipe-up from photo, handle pill, quick Favorite/Tag/Delete actions & date-grouped 4-column jump grid (dial slider removed)\n" +
                        "• Unified TabNavigationController: tapping any bottom tab from anywhere closes overlays, exits selection, pops nested routes & jumps cleanly to the tab root (120ms crossfade, no swipe)\n" +
                        "• Cohesive grid gesture state machine: 280ms hold to peek + 14dp drag to enter range selection (no toggle needed) with 16dp/28dp edge guards\n" +
                        "• Zero storage, media, camera, or internet permissions in manifest + build-time verification\n" +
                        "• ViewModel-backed accent/case-insensitive AND/OR Search & Filters + full UI token upgrade across Home, Gallery, Albums, Vault & sheets",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textPrimary
                )
                HorizontalDivider(color = theme.hairline)
                Text(
                    text = "v0.8.0 (build12)\n" +
                        "• Shield storage (default ON): opaque 32-hex filenames in two-level sharded no-backup folders, owner-only 0600/0700 permissions, .nomedia & counter-based SplitMix64 header scrambling with zero extra RAM\n" +
                        "• Central VaultFileAccess layer across images, tiled zoom, EXIF, Media3 video, thumbnails, editor, compare, slideshow, share, export & backups\n" +
                        "• Atomic resumable background storage migrator + best-effort Secure delete (64KB random overwrite, truncate, sync)\n" +
                        "• Extra hardening: tapjacking/overlay blocking on PIN/Details/Location, API 33+ locked recents concealment, private lock-screen notifications, PIN autofill/clipboard disabled & inline device warning\n" +
                        "• UI polish: collapsing 40sp->22sp titles, stacked album covers & collapsible album hero, 5 illustrated empty states, refined video pills, compact settings hero headers, first-use tips & crisp Home hero",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary
                )
                HorizontalDivider(color = theme.hairline)
                Text(
                    text = "v0.7.0 (build11)\n" +
                        "• Zero-lag PIN keypad (draw-phase animations, synchronous rapid-tap input) & instant off-thread PBKDF2 unlock\n" +
                        "• Dedicated cached geometric Lock Screen pattern (custom wallpapers appear inside the unlocked app only; scrambled 0–9 keypad unchanged)\n" +
                        "• Streamlined locking: removed redundant per-item and per-album locks while keeping the primary Vault PIN lock\n" +
                        "• R8 full mode, Baseline Profile, Room v3 FTS4 search + WAL, hardened .umbra v2 SHA-256 backups, async storage/bitmap I/O & Porcelain contrast polish",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary
                )
                HorizontalDivider(color = theme.hairline)
                Text(
                    text = "v0.6.0 (build10)\n" +
                        "• Unified Hold-to-Peek + Hold-and-Drag selection across all grids (Gallery, Albums, Smart Collections, Search, Recent, Trash), with edge auto-scroll, Timeline group toggle, circular selection dock + round Delete, Undo Trash & >1.2× responsive action menus\n" +
                        "• Original-quality image pipeline (screen-fit exact decode + tiled region decoding above 1.2× zoom, wide-gamut ColorSpace preservation, ARGB_8888 92%-WebP thumbnail tiers + lazy background upgrade)\n" +
                        "• Polished Timeline Dial slider (no overlap/clipping, 44dp+ touch targets, instant preview bubble) & Preview card (88%×68% viewport fit, info capsule, zero blur)\n" +
                        "• Redesigned edge-to-edge Photo Editor (top bar, flexible canvas, hold-to-compare, Crop/Adjust/Filters+intensity/Rotate panels, 64dp circular dock + Reset, full-resolution lossless/JPEG-95 Save sheet)",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary
                )
                HorizontalDivider(color = theme.hairline)
                Text(
                    text = "v0.5.3 (build9)\n" +
                        "• Hold-and-drag range selection across Gallery (Grid, Masonry, Timeline), Album detail, Search & Trash with automatic edge scrolling — seamlessly coexists with Hold-to-Peek\n" +
                        "• Native original-quality photo rendering (Coil ORIGINAL + ARGB_8888, up to 3072px base & 2560px zoomed tiles) and >=90–92% high-resolution grid/peek thumbnails\n" +
                        "• Redesigned tabbed darkroom Photo Editor (Adjust, Filters with live previews, Crop) with unclipped padded crop handles & aspect-locked dragging\n" +
                        "• Enhanced Timeline Dial slider (32-bar progress strip & grab handle on all screen sizes, 48dp step buttons, 768px preview bubble) and unclipped UmbraSlider",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary
                )
                HorizontalDivider(color = theme.hairline)
                Text(
                    text = "v0.5.0 (build6)\n" +
                        "• Rebuilt HorizontalPager photo & video viewer with 16dp gap, depth scale, edge rubber-band & neighbor preloading\n" +
                        "• Rebuilt ZoomableImage (centroid pinch 1×–8×, clamped pan + fling, double-tap Fill/2.5×, tiled >4096px decoding, zoom-edge pager handoff)\n" +
                        "• Precision Dial slider with Sora preview bubble, adaptive speed & 25ms haptic ticks\n" +
                        "• Pull-up Quick panel (Favorite/Tag/Delete + 4-column Nearby grid), Rotate view & Fit/Fill memory\n" +
                        "• Single shared Media3 ExoPlayer with custom seekbar, ±10s double-tap skip & inline error export\n" +
                        "• Long-press peek preview in all grids, two-photo Compare mode (Side-by-side & Reveal slider), custom UmbraSwitch/UmbraSlider & Viewer settings",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary
                )
                HorizontalDivider(color = theme.hairline)
                Text(
                    text = "v0.4.0 (build5)\n" +
                        "• True edge-to-edge full-screen system bar handling & centralized in-app OverlayHost\n" +
                        "• Redesigned photo & video viewer with rename, tags, EXIF details, GPS scrub, background Undo & quick edits\n" +
                        "• Redesigned Trash grid with 30-day countdown badges & daily offline auto-purge worker\n" +
                        "• Uniform 48dp icon-led popup menus, Sora tabular numerals, debounced search & R8 optimization\n" +
                        "• Custom silver-crescent adaptive launcher icon & Android splash screen",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textPrimary
                )
                HorizontalDivider(color = theme.hairline)
                Text(
                    text = "v0.3.0 (build4)\n" +
                        "• 100% offline lock-down (removed all network permissions & telemetry)\n" +
                        "• Scrambled fixed PIN dial keypad with crimson touch ripple & spring animations\n" +
                        "• Completely removed biometric unlock paths\n" +
                        "• Fixed Import to UMBRA sheet clipping & audited every modal and settings row\n" +
                        "• Tiered WebP thumbnail engine (160/384/768/1536px) + Paging 3 smooth scrolling\n" +
                        "• Unified bundled Phosphor icon set, Instrument Serif / Inter Tight typography, refined silver crescent mark\n" +
                        "• Redesigned Search panel with category tiles, recent searches & multi-filter sheet",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary
                )
                HorizontalDivider(color = theme.hairline)
                Text(
                    text = "v0.2.0 (build3)\n" +
                        "• Obsidian & Porcelain visual system with Inter Tight & Instrument Serif typography\n" +
                        "• Rebuilt clipped AppSurface & GlassSurface cards with zero rectangular bleed\n" +
                        "• Opaque Import sheet, centered Vault notice, cleaner Gallery & Albums carousel\n" +
                        "• Monochrome crescent-eclipse adaptive launcher icon",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary
                )
                HorizontalDivider(color = theme.hairline)
                Text(
                    text = "v0.1.1 (build2)\n" +
                        "• Added Allow In-App Screenshots toggle in Security settings and Media Viewer",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary
                )
                HorizontalDivider(color = theme.hairline)
                Text(
                    text = "v0.1.0 (build1)\n" +
                        "• Initial private offline vault with AES-256-GCM encryption, Media3 player, albums & search",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                PrimaryPillButton("Close") { showChangelog = false }
            }
        }
    }

    if (showResetConfirm) {
        SettingsModalDialog(key = "settings_reset_confirm", onDismiss = { showResetConfirm = false }) {
            Text("Wipe entire vault?", style = UmbraTextStyles.TitleM, color = UmbraColors.Destructive)
            Text(
                text = "This permanently deletes every photo, video, album, and setting inside UMBRA.",
                style = UmbraTextStyles.BodyM,
                color = theme.textSecondary
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel", color = theme.textSecondary) }
                Spacer(modifier = Modifier.width(8.dp))
                AppSurface(
                    shape = CircleShape,
                    colorOverride = UmbraColors.Destructive,
                    borderColorOverride = UmbraColors.Destructive,
                    onClick = {
                        showResetConfirm = false
                        onResetVault()
                    }
                ) {
                    Text(
                        text = "Wipe everything",
                        style = UmbraTextStyles.BodyM,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    if (pendingShieldDisableConfirm) {
        SettingsModalDialog(
            key = "settings_shield_disable_confirm",
            onDismiss = { pendingShieldDisableConfirm = false }
        ) {
            Text(
                text = "Turn off Shield storage?",
                style = UmbraTextStyles.TitleM,
                color = theme.textPrimary
            )
            Text(
                text = "This lowers storage protection and migrates existing files back to standard plain private files in the background.",
                style = UmbraTextStyles.BodyM,
                color = theme.textSecondary
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { pendingShieldDisableConfirm = false }) {
                    Text("Keep Shield", color = theme.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                PrimaryPillButton("Turn off") {
                    pendingShieldDisableConfirm = false
                    onToggleShieldStorage(false)
                }
            }
        }
    }

    if (showProtectionLearnMore) {
        SettingsModalDialog(
            key = "settings_protection_learn_more",
            onDismiss = { showProtectionLearnMore = false }
        ) {
            Text(
                text = "How Storage protection works",
                style = UmbraTextStyles.TitleM,
                color = theme.textPrimary
            )
            Column(
                modifier = Modifier
                    .height(270.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Standard\nFiles stay inside Android's private app storage without extensions, but keep readable file headers.",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary
                )
                HorizontalDivider(color = theme.hairline)
                Text(
                    text = "Shield (default)\nShield is fast obfuscation, not encryption. Each file gets a random opaque name in sharded no-backup folders and its first 64 KB header is scrambled on the fly. This stops casual inspection, media scanners, file managers, file-type detection, and cloud backups with virtually zero memory or speed cost.",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textPrimary
                )
                HorizontalDivider(color = theme.hairline)
                Text(
                    text = "Encrypt files (AES-256-GCM)\nOptional cryptographic protection. Shield does not protect against someone with root or full device access; only Encrypt files helps there. Opening large encrypted files takes more time and memory.",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary
                )
                HorizontalDivider(color = theme.hairline)
                Text(
                    text = "Secure delete\nOverwrites file headers with random bytes and truncates to zero length before deleting. Note: flash storage (UFS/SSD) wear-leveling means deleted data blocks can remain briefly until reclaimed; turn on Encrypt files for full protection.",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                PrimaryPillButton("Got it") { showProtectionLearnMore = false }
            }
        }
    }
}

@Composable
private fun SecuritySettingsPage(
    settings: VaultSettings,
    migrationState: MigrationProgressState,
    deviceSecurityReport: DeviceSecurityReport,
    onDismissDeviceWarning: () -> Unit,
    onSetPinClick: () -> Unit,
    onChangePinClick: () -> Unit,
    onTurnOffPinClick: () -> Unit,
    onSetAutoLock: (Long) -> Unit,
    onSetFlagSecure: (Boolean) -> Unit,
    onSetDisguise: (DisguiseMode) -> Unit,
    onRequestToggleShield: (Boolean) -> Unit,
    onRequestToggleEncryptAtRest: (Boolean) -> Unit,
    onSetSecureDelete: (Boolean) -> Unit,
    onOpenLearnMore: () -> Unit,
    onSetSecureCache: (Boolean) -> Unit
) {
    val theme = LocalUmbraTheme.current
    val protectionLevel = when {
        settings.encryptFilesAtRest -> 3
        settings.shieldStorageEnabled -> 2
        else -> 1
    }
    val protectionChipLabel = when (protectionLevel) {
        3 -> "Encrypted"
        2 -> "Shield"
        else -> "Standard"
    }
    val protectionSummary = when (protectionLevel) {
        3 -> "Full AES-256-GCM file encryption active for media at rest."
        2 -> "Opaque sharded files and scrambled headers active with zero slowdown."
        else -> "Private app storage without header scrambling or encryption."
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Non-blocking inline device warning when root / test-keys / debugger / debuggable is detected
        if (deviceSecurityReport.shouldShowWarning && !settings.deviceWarningDismissed) {
            AppSurface(
                shape = RoundedCornerShape(24.dp),
                tone = AppSurfaceTone.SURFACE,
                borderColorOverride = UmbraColors.Destructive.copy(alpha = 0.35f),
                modifier = Modifier.testTag("device_security_warning_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingLeadingIconTile(
                            iconRes = UmbraIcons.Warning,
                            tint = UmbraColors.Destructive
                        )
                        Text(
                            text = "This device looks modified. Shield protects against other apps, not against someone with full device access. Turn on Encrypt files for stronger protection.",
                            style = UmbraTextStyles.BodyM,
                            color = theme.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismissDeviceWarning) {
                            Text("Dismiss", color = theme.textSecondary)
                        }
                    }
                }
            }
        }

        // New "Storage protection" group at top of Security & lock
        AppSurface(
            shape = RoundedCornerShape(24.dp),
            tone = AppSurfaceTone.SURFACE,
            modifier = Modifier.testTag("storage_protection_group")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 1. Protection card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AppSurface(
                            shape = CircleShape,
                            tone = AppSurfaceTone.RAISED,
                            modifier = Modifier.size(44.dp)
                        ) {
                            PhIcon(
                                resId = UmbraIcons.ShieldCheckDuotone,
                                contentDescription = "Storage protection",
                                tint = theme.textPrimary,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Storage protection",
                                    style = UmbraTextStyles.BodyLSemiBold,
                                    color = theme.textPrimary
                                )
                                AppSurface(
                                    shape = CircleShape,
                                    tone = AppSurfaceTone.RAISED,
                                    modifier = Modifier.testTag("storage_protection_chip")
                                ) {
                                    Text(
                                        text = protectionChipLabel,
                                        style = UmbraTextStyles.Caption,
                                        color = theme.textPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = protectionSummary,
                                style = UmbraTextStyles.BodyM,
                                color = theme.textSecondary
                            )
                        }
                    }

                    // 3-segment level meter (filled up to current level, muted gray after)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(3) { idx ->
                            val filled = idx < protectionLevel
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (filled) theme.textPrimary else theme.textTertiary.copy(alpha = 0.28f)
                                    )
                            )
                        }
                    }

                    // Live background migration status + thin progress bar
                    if (migrationState.isRunning && migrationState.total > 0) {
                        val targetNoun = if (migrationState.targetMode == StorageMode.PLAIN) "Updating" else "Protecting"
                        val frac = (migrationState.processed.toFloat() / migrationState.total.toFloat()).coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "$targetNoun ${FormatUtils.formatCount(migrationState.processed)} of ${FormatUtils.formatCount(migrationState.total)} files",
                                style = UmbraTextStyles.NumeralsTabularM,
                                color = theme.textSecondary
                            )
                            LinearProgressIndicator(
                                progress = { frac },
                                color = theme.textPrimary,
                                trackColor = theme.hairline,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(CircleShape)
                            )
                        }
                    } else if (!migrationState.errorMessage.isNullOrBlank()) {
                        Text(
                            text = migrationState.errorMessage,
                            style = UmbraTextStyles.Caption,
                            color = UmbraColors.Destructive
                        )
                    } else if ((migrationState.lastIntegrityReport?.missingFiles ?: 0) > 0) {
                        val missing = migrationState.lastIntegrityReport?.missingFiles ?: 0
                        Text(
                            text = "Integrity notice: $missing vault file(s) missing on disk",
                            style = UmbraTextStyles.Caption,
                            color = UmbraColors.Destructive
                        )
                    }
                }

                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                GroupedSwitchRow(
                    title = "Shield storage",
                    subtitle = "Random file names and scrambled headers so other apps and scanners can't recognize your media. Fast, no extra memory.",
                    checked = settings.shieldStorageEnabled,
                    iconRes = UmbraIcons.Shield,
                    onCheckedChange = onRequestToggleShield,
                    testTag = "shield_storage_switch"
                )
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                GroupedSwitchRow(
                    title = "Encrypt files (AES-256-GCM)",
                    subtitle = "Strongest protection. Opening large files takes more time and memory.",
                    checked = settings.encryptFilesAtRest,
                    iconRes = UmbraIcons.ShieldCheck,
                    onCheckedChange = onRequestToggleEncryptAtRest,
                    testTag = "encrypt_files_switch"
                )
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                GroupedSwitchRow(
                    title = "Secure delete",
                    subtitle = "Overwrites file headers before deleting.",
                    checked = settings.secureDeleteEnabled,
                    iconRes = UmbraIcons.Trash,
                    onCheckedChange = onSetSecureDelete,
                    testTag = "secure_delete_switch"
                )
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenLearnMore)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("storage_protection_learn_more"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingLeadingIconTile(iconRes = UmbraIcons.Info)
                        Text(
                            text = "Learn more",
                            style = UmbraTextStyles.BodyLSemiBold,
                            color = theme.textPrimary
                        )
                    }
                    PhIcon(
                        resId = UmbraIcons.CaretRight,
                        contentDescription = null,
                        tint = theme.textTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        AppSurface(shape = RoundedCornerShape(24.dp), tone = AppSurfaceTone.SURFACE) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!settings.pinEnabled) {
                    GroupedActionRow(
                        title = "Set PIN",
                        subtitle = "Protect UMBRA with a scrambled 4 or 6-digit keypad",
                        actionLabel = "Set PIN",
                        iconRes = UmbraIcons.LockKey,
                        onClick = onSetPinClick
                    )
                } else {
                    GroupedActionRow(
                        title = "Change PIN (${settings.pinLength} digits)",
                        subtitle = "Generates a fresh scrambled keypad layout",
                        actionLabel = "Change",
                        iconRes = UmbraIcons.LockKey,
                        onClick = onChangePinClick
                    )
                    HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                    GroupedActionRow(
                        title = "Turn off PIN",
                        subtitle = "Require current PIN to disable lock screen",
                        actionLabel = "Turn off",
                        iconRes = UmbraIcons.LockOpen,
                        onClick = onTurnOffPinClick
                    )
                }
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                GroupedSwitchRow(
                    title = "Allow in-app screenshots",
                    subtitle = if (!settings.flagSecure) "Screenshots allowed inside UMBRA" else "Blocked by FLAG_SECURE",
                    checked = !settings.flagSecure,
                    iconRes = UmbraIcons.Eye,
                    onCheckedChange = { allow -> onSetFlagSecure(!allow) },
                    testTag = "allow_screenshots_switch"
                )
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                GroupedSwitchRow(
                    title = "Secure thumbnail cache",
                    subtitle = "Clears cached thumbnails whenever UMBRA locks",
                    checked = settings.secureCache,
                    iconRes = UmbraIcons.Images,
                    onCheckedChange = onSetSecureCache
                )
            }
        }

        AppSurface(shape = RoundedCornerShape(24.dp), tone = AppSurfaceTone.SURFACE) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingHeaderWithIcon(iconRes = UmbraIcons.Clock, title = "Auto-lock delay")
                Text(
                    text = "Locks the vault automatically after leaving UMBRA.",
                    style = UmbraTextStyles.Caption,
                    color = theme.textSecondary
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val delays = listOf(0L to "Immediate", 15_000L to "15s", 60_000L to "1m", 300_000L to "5m")
                    items(delays) { (ms, lbl) ->
                        AppChip(lbl, settings.autoLockDelayMs == ms, onClick = { onSetAutoLock(ms) })
                    }
                }
                HorizontalDivider(color = theme.hairline)
                SettingHeaderWithIcon(iconRes = UmbraIcons.EyeSlash, title = "Disguise launcher icon")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DisguiseMode.entries) { d ->
                        val label = d.name.lowercase().replaceFirstChar { it.uppercase() }
                        AppChip(label, settings.disguiseMode == d, onClick = { onSetDisguise(d) })
                    }
                }
                Text(
                    text = "Launcher icon refresh may take a moment depending on your home screen.",
                    style = UmbraTextStyles.Caption,
                    color = theme.textSecondary
                )
            }
        }
    }
}

@Composable
private fun AppearanceSettingsPage(
    settings: VaultSettings,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetBackgroundMode: (BackgroundMode) -> Unit,
    onPickPhonePhoto: () -> Unit,
    onPickVaultPhoto: () -> Unit,
    onResetBackground: () -> Unit,
    onSetBackgroundBlur: (Float) -> Unit,
    onSetBackgroundDim: (Float) -> Unit,
    onSetBackgroundParallax: (Boolean) -> Unit,
    onSetDefaultGridMode: (GridViewMode) -> Unit,
    onSetReduceMotion: (Boolean) -> Unit,
    onSetDefaultViewerFill: (Boolean) -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit,
    onResetFirstUseTips: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AppSurface(shape = RoundedCornerShape(24.dp), tone = AppSurfaceTone.SURFACE) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingHeaderWithIcon(iconRes = UmbraIcons.Palette, title = "Theme")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ThemeMode.entries) { m ->
                        val lbl = m.name.lowercase().replaceFirstChar { it.uppercase() }
                        AppChip(lbl, settings.themeMode == m, onClick = { onSetThemeMode(m) })
                    }
                }

                HorizontalDivider(color = theme.hairline)

                SettingHeaderWithIcon(iconRes = UmbraIcons.Image, title = "Background")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppChip(
                        label = "Ambient glow",
                        selected = settings.backgroundMode != BackgroundMode.CUSTOM_IMAGE,
                        onClick = { onSetBackgroundMode(BackgroundMode.SOLID_VOID) }
                    )
                    AppChip(
                        label = "Custom image",
                        selected = settings.backgroundMode == BackgroundMode.CUSTOM_IMAGE,
                        onClick = { onSetBackgroundMode(BackgroundMode.CUSTOM_IMAGE) }
                    )
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { AppChip("Phone photo", false, onPickPhonePhoto) }
                    item { AppChip("Vault photo", false, onPickVaultPhoto) }
                    item { AppChip("Reset", false, onResetBackground) }
                }

                if (settings.customBackgroundPath.isNotBlank()) {
                    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, settings.customBackgroundPath) {
                        value = withContext(Dispatchers.IO) {
                            runCatching {
                                val path = settings.customBackgroundPath
                                val file = File(path)
                                if (!file.exists()) return@runCatching null
                                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                BitmapFactory.decodeFile(path, opts)
                                val maxDim = maxOf(opts.outWidth, opts.outHeight)
                                val sample = if (maxDim > 800) {
                                    var s = 1
                                    while (maxDim / (s * 2) >= 400) s *= 2
                                    s
                                } else 1
                                BitmapFactory.Options().apply {
                                    inSampleSize = sample
                                    inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
                                }.let { BitmapFactory.decodeFile(path, it) }
                            }.getOrNull()
                        }
                    }
                    bitmap?.let { bmp ->
                        val dimAlpha = if (theme.isDark) {
                            (settings.backgroundDim / 100f).coerceIn(0.35f, 0.85f)
                        } else {
                            (0.55f + (settings.backgroundDim / 100f) * 0.35f).coerceIn(0.55f, 0.90f)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .clip(RoundedCornerShape(18.dp))
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Background preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && settings.backgroundBlur > 0f) {
                                            Modifier.blur((settings.backgroundBlur * 0.45f).dp)
                                        } else Modifier
                                    )
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        if (theme.isDark) Color.Black.copy(alpha = dimAlpha)
                                        else Color.White.copy(alpha = dimAlpha)
                                    )
                            )
                            Text(
                                text = "Live preview · Text contrast preserved",
                                style = UmbraTextStyles.BodyM,
                                color = theme.textPrimary,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(12.dp)
                            )
                        }
                    }
                }

                UmbraSliderRow("Blur", "${settings.backgroundBlur.toInt()}", settings.backgroundBlur, 0f..100f, onSetBackgroundBlur)
                UmbraSliderRow("Dim", "${settings.backgroundDim.toInt()}%", settings.backgroundDim, 0f..80f, onSetBackgroundDim)
            }
        }

        AppSurface(shape = RoundedCornerShape(24.dp), tone = AppSurfaceTone.SURFACE) {
            Column(modifier = Modifier.fillMaxWidth()) {
                GroupedSwitchRow("Background parallax", settings.backgroundParallax, onSetBackgroundParallax, iconRes = UmbraIcons.Sparkle)
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                GroupedSwitchRow("Reduce motion", settings.reduceMotion, onSetReduceMotion, iconRes = UmbraIcons.ArrowsOut)
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingHeaderWithIcon(iconRes = UmbraIcons.SquaresFour, title = "Default gallery layout")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val layoutModes = listOf(
                            GridViewMode.GRID_3 to "Grid",
                            GridViewMode.MASONRY_2 to "Masonry",
                            GridViewMode.TIMELINE to "Timeline"
                        )
                        items(layoutModes) { (gm, lbl) ->
                            AppChip(lbl, settings.defaultGridMode == gm, onClick = { onSetDefaultGridMode(gm) })
                        }
                    }
                }
            }
        }

        // Viewer group (§12): Default view mode, Haptic feedback, Preview on long-press
        AppSurface(shape = RoundedCornerShape(24.dp), tone = AppSurfaceTone.SURFACE) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Viewer",
                    style = UmbraTextStyles.TitleM,
                    color = theme.textPrimary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingLeadingIconTile(iconRes = UmbraIcons.CornersOut)
                        Column {
                            Text(
                                text = "Default view mode",
                                style = UmbraTextStyles.BodyLSemiBold,
                                color = theme.textPrimary
                            )
                            Text(
                                text = if (settings.defaultViewerFill) "Fill screen" else "Fit inside screen",
                                style = UmbraTextStyles.BodyM,
                                color = theme.textSecondary
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppChip(
                            label = "Fit",
                            selected = !settings.defaultViewerFill,
                            onClick = { onSetDefaultViewerFill(false) }
                        )
                        AppChip(
                            label = "Fill",
                            selected = settings.defaultViewerFill,
                            onClick = { onSetDefaultViewerFill(true) }
                        )
                    }
                }
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                GroupedSwitchRow(
                    title = "Haptic feedback",
                    subtitle = "Keypad taps, heart pop, hold preview & edges",
                    checked = settings.hapticsEnabled,
                    onCheckedChange = onSetHapticsEnabled,
                    iconRes = UmbraIcons.Vibrate,
                    testTag = "haptics_enabled_switch"
                )
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                GroupedActionRow(
                    title = "Reset tips",
                    subtitle = "Show Gallery and Viewer coach-mark hints again",
                    actionLabel = "Reset",
                    iconRes = UmbraIcons.Sparkle,
                    onClick = onResetFirstUseTips
                )
            }
        }
    }
}

@Composable
private fun StorageSettingsPage(
    settings: VaultSettings,
    totalStorageBytes: Long,
    thumbCacheBytes: Long,
    freeDeviceBytes: Long,
    albums: List<AlbumWithStats>,
    onSetAutoPromptDelete: (Boolean) -> Unit,
    onSetSkipDuplicates: (Boolean) -> Unit,
    onSetStripLocation: (Boolean) -> Unit,
    onSetSmartTags: (Boolean) -> Unit,
    onSetAutoThumbQuality: (Boolean) -> Unit,
    onSetThumbQualityTier: (ThumbnailQualityTier) -> Unit,
    onClearThumbCache: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AppSurface(shape = RoundedCornerShape(24.dp), tone = AppSurfaceTone.SURFACE) {
            Column(modifier = Modifier.fillMaxWidth()) {
                GroupedSwitchRow(
                    title = "Prompt to delete phone originals",
                    subtitle = "Offer to remove source files after secure copy",
                    checked = settings.autoPromptRemoveOriginals,
                    onCheckedChange = onSetAutoPromptDelete,
                    iconRes = UmbraIcons.Trash
                )
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                GroupedSwitchRow(
                    title = "Skip exact duplicates (SHA-256)",
                    subtitle = "Avoid storing identical files twice",
                    checked = settings.skipDuplicates,
                    onCheckedChange = onSetSkipDuplicates,
                    iconRes = UmbraIcons.CheckCircle
                )
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                GroupedSwitchRow(
                    title = "Strip GPS location on import",
                    subtitle = "Removes EXIF GPS from photos (videos excluded)",
                    checked = settings.stripLocationOnImport,
                    iconRes = UmbraIcons.LockKey,
                    onCheckedChange = onSetStripLocation
                )
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                GroupedSwitchRow(
                    title = "Smart search tags",
                    subtitle = "100% offline on-device image labeling",
                    checked = settings.smartTagsEnabled,
                    iconRes = UmbraIcons.Sparkle,
                    onCheckedChange = onSetSmartTags
                )
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                GroupedSwitchRow(
                    title = "Auto thumbnail quality",
                    subtitle = if (settings.autoThumbnailQuality) {
                        "Adaptive 92% WebP tiers (160 / 384 / 768 / 1536px)"
                    } else {
                        "Manual cap: ${settings.thumbnailQualityTier.label}"
                    },
                    checked = settings.autoThumbnailQuality,
                    iconRes = UmbraIcons.ImageSquare,
                    onCheckedChange = onSetAutoThumbQuality
                )
                if (!settings.autoThumbnailQuality) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThumbnailQualityTier.entries.forEach { tier ->
                            AppChip(
                                label = tier.label,
                                selected = settings.thumbnailQualityTier == tier,
                                onClick = { onSetThumbQualityTier(tier) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        AppSurface(shape = RoundedCornerShape(24.dp), tone = AppSurfaceTone.SURFACE) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingHeaderWithIcon(iconRes = UmbraIcons.HardDrives, title = "Storage breakdown")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Media files", style = UmbraTextStyles.BodyM, color = theme.textSecondary)
                    Text(FormatUtils.formatBytes(totalStorageBytes), style = UmbraTextStyles.NumeralsTabularM, color = theme.textPrimary)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Thumbnail cache", style = UmbraTextStyles.BodyM, color = theme.textSecondary)
                    Text(FormatUtils.formatBytes(thumbCacheBytes), style = UmbraTextStyles.NumeralsTabularM, color = theme.textPrimary)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Free on device", style = UmbraTextStyles.BodyM, color = theme.textSecondary)
                    Text(FormatUtils.formatBytes(freeDeviceBytes), style = UmbraTextStyles.NumeralsTabularM, color = theme.textPrimary)
                }
                if (albums.isNotEmpty()) {
                    HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(vertical = 4.dp))
                    albums.forEach { alb ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = alb.name,
                                style = UmbraTextStyles.BodyM,
                                color = theme.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 12.dp)
                            )
                            Text(FormatUtils.formatBytes(alb.totalSize), style = UmbraTextStyles.NumeralsTabularM, color = theme.textPrimary)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                GroupedActionRow(
                    title = "Clear thumbnail cache",
                    actionLabel = "Clear",
                    iconRes = UmbraIcons.ArrowCounterClockwise,
                    onClick = onClearThumbCache,
                    horizontalPadding = 0.dp
                )
            }
        }
    }
}

@Composable
private fun BackupSettingsPage(
    onExportAllToGallery: () -> Unit,
    onExportUmbra: () -> Unit,
    onRestoreUmbra: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AppSurface(shape = RoundedCornerShape(24.dp), tone = AppSurfaceTone.SURFACE) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Local vault — uninstalling UMBRA erases all stored media unless exported or backed up.",
                    style = UmbraTextStyles.BodyM,
                    color = UmbraColors.Destructive,
                    modifier = Modifier.padding(16.dp)
                )
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                GroupedActionRow(
                    title = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        "Export all to Pictures/UMBRA Export"
                    } else {
                        "Export all to chosen folder"
                    },
                    subtitle = "Restores photos & videos with original names and dates",
                    actionLabel = "Export",
                    iconRes = UmbraIcons.Export,
                    onClick = onExportAllToGallery
                )
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                GroupedActionRow(
                    title = "Export encrypted .umbra backup",
                    subtitle = "Creates a password-protected AES-256-GCM archive",
                    actionLabel = "Backup",
                    iconRes = UmbraIcons.ArchiveBox,
                    onClick = onExportUmbra
                )
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                GroupedActionRow(
                    title = "Restore from .umbra backup",
                    subtitle = "Merges media into your vault and skips duplicates",
                    actionLabel = "Restore",
                    iconRes = UmbraIcons.ArrowCounterClockwise,
                    onClick = onRestoreUmbra
                )
            }
        }
    }
}

@Composable
private fun PlaybackSettingsPage(
    settings: VaultSettings,
    onSetDefaultSpeed: (Float) -> Unit,
    onSetResumePlayback: (Boolean) -> Unit,
    onSetLoopVideo: (Boolean) -> Unit,
    onSetGestureBV: (Boolean) -> Unit,
    onSetHardwareDecoding: (Boolean) -> Unit
) {
    val theme = LocalUmbraTheme.current
    AppSurface(shape = RoundedCornerShape(24.dp), tone = AppSurfaceTone.SURFACE) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingHeaderWithIcon(iconRes = UmbraIcons.PlayCircle, title = "Default speed · ${settings.defaultPlaybackSpeed}x")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f)) { sp ->
                        AppChip("${sp}x", settings.defaultPlaybackSpeed == sp, onClick = { onSetDefaultSpeed(sp) })
                    }
                }
            }
            HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
            GroupedSwitchRow("Resume last position", settings.resumePlayback, onSetResumePlayback, iconRes = UmbraIcons.Clock)
            HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
            GroupedSwitchRow("Loop videos by default", settings.loopVideo, onSetLoopVideo, iconRes = UmbraIcons.Repeat)
            HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
            GroupedSwitchRow("Brightness & volume swipe gestures", settings.gestureBrightnessVolume, onSetGestureBV, iconRes = UmbraIcons.SlidersHorizontal)
            HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
            GroupedSwitchRow("Prefer hardware video decoding", settings.hardwareDecoding, onSetHardwareDecoding, iconRes = UmbraIcons.Waveform)
        }
    }
}

@Composable
private fun AboutSettingsPage(
    onOpenChangelog: () -> Unit,
    onRequestReset: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AppSurface(shape = RoundedCornerShape(24.dp), tone = AppSurfaceTone.SURFACE) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                UmbraCrescentLogo(size = 72.dp)
                Text(
                    text = "UMBRA",
                    style = UmbraTextStyles.TitleXL,
                    color = theme.textPrimary
                )
                Text(
                    text = "Keep it in the dark.",
                    style = UmbraTextStyles.displaySerif(20f, italic = true),
                    color = theme.textSecondary,
                    textAlign = TextAlign.Center
                )
                AppSurface(
                    shape = CircleShape,
                    tone = AppSurfaceTone.RAISED
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.BUILD_TAG}) · Code ${BuildConfig.VERSION_CODE}",
                        style = UmbraTextStyles.NumeralsTabularM,
                        color = theme.textPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    PhIcon(
                        resId = UmbraIcons.LockKey,
                        contentDescription = null,
                        tint = theme.success,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Offline by design — zero internet permissions, zero telemetry",
                        style = UmbraTextStyles.Caption,
                        color = theme.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        AppSurface(shape = RoundedCornerShape(24.dp), tone = AppSurfaceTone.SURFACE) {
            Column(modifier = Modifier.fillMaxWidth()) {
                GroupedActionRow(
                    title = "What's new in v${BuildConfig.VERSION_NAME}",
                    subtitle = "Viewer snapshot fix, tab navigation, rebuilt Overview & UI pass",
                    actionLabel = "Changelog",
                    onClick = onOpenChangelog,
                    iconRes = UmbraIcons.TextAa
                )
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                Text(
                    text = "Secure delete overwrites file headers and truncates before removing files, though flash storage wear-leveling cannot guarantee full erasure of old blocks. Enable Encrypt files for full cryptographic protection.",
                    style = UmbraTextStyles.Caption,
                    color = theme.textSecondary,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        AppSurface(
            shape = RoundedCornerShape(24.dp),
            tone = AppSurfaceTone.SURFACE,
            borderColorOverride = UmbraColors.Destructive.copy(alpha = 0.28f)
        ) {
            GroupedActionRow(
                title = "Reset entire vault",
                subtitle = "Permanently erase all stored media, albums, and settings",
                actionLabel = "Reset",
                onClick = onRequestReset,
                destructive = true,
                iconRes = UmbraIcons.Trash
            )
        }
    }
}

@Composable
private fun SettingLeadingIconTile(
    @DrawableRes iconRes: Int,
    tint: Color? = null
) {
    val theme = LocalUmbraTheme.current
    val squircle = remember { SquircleShape() }
    AppSurface(
        shape = squircle,
        tone = AppSurfaceTone.RAISED,
        modifier = Modifier.size(36.dp)
    ) {
        PhIcon(
            resId = iconRes,
            contentDescription = null,
            tint = tint ?: theme.textPrimary,
            modifier = Modifier
                .align(Alignment.Center)
                .size(20.dp)
        )
    }
}

@Composable
private fun SettingHeaderWithIcon(
    @DrawableRes iconRes: Int,
    title: String
) {
    val theme = LocalUmbraTheme.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingLeadingIconTile(iconRes = iconRes)
        Text(title, style = UmbraTextStyles.BodyLSemiBold, color = theme.textPrimary)
    }
}

@Composable
private fun ProfileStatCell(value: String, label: String, modifier: Modifier = Modifier) {
    val theme = LocalUmbraTheme.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = UmbraTextStyles.NumeralsLarge.copy(fontSize = 20.sp),
            color = theme.textPrimary,
            maxLines = 1
        )
        Text(
            text = label,
            style = UmbraTextStyles.Caption,
            color = theme.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun GroupedSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    @DrawableRes iconRes: Int? = null,
    testTag: String? = null
) {
    val theme = LocalUmbraTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (iconRes != null) {
            SettingLeadingIconTile(iconRes = iconRes)
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = UmbraTextStyles.BodyLSemiBold,
                color = theme.textPrimary
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        UmbraSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}

/**
 * Multi-line action row: never truncates main label (Section 4.5).
 */
@Composable
private fun GroupedActionRow(
    title: String,
    actionLabel: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    destructive: Boolean = false,
    @DrawableRes iconRes: Int? = null,
    horizontalPadding: Dp = 16.dp
) {
    val theme = LocalUmbraTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (iconRes != null) {
            SettingLeadingIconTile(
                iconRes = iconRes,
                tint = if (destructive) UmbraColors.Destructive else theme.textPrimary
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = UmbraTextStyles.BodyLSemiBold,
                color = if (destructive) UmbraColors.Destructive else theme.textPrimary
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = UmbraTextStyles.BodyM,
                    color = theme.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        AppSurface(
            shape = CircleShape,
            tone = AppSurfaceTone.RAISED,
            onClick = onClick
        ) {
            Text(
                text = actionLabel,
                style = UmbraTextStyles.BodyM,
                fontWeight = FontWeight.Medium,
                color = if (destructive) UmbraColors.Destructive else theme.textPrimary,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
private fun SettingsModalDialog(
    key: String,
    onDismiss: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    OverlayDialog(
        key = key,
        onDismiss = onDismiss,
        content = content
    )
}

@Composable
private fun PrimaryPillButton(label: String, onClick: () -> Unit) {
    val theme = LocalUmbraTheme.current
    AppSurface(
        shape = CircleShape,
        colorOverride = theme.accent,
        borderColorOverride = theme.accent,
        onClick = onClick
    ) {
        Text(
            text = label,
            style = UmbraTextStyles.BodyM,
            fontWeight = FontWeight.SemiBold,
            color = theme.onAccent,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
        )
    }
}
