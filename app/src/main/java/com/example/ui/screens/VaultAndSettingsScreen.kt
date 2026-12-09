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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.BuildConfig
import com.example.UmbraApplication
import com.example.data.db.AlbumWithStats
import com.example.data.db.MediaItem
import com.example.data.prefs.BackgroundMode
import com.example.data.prefs.DisguiseMode
import com.example.data.prefs.GridViewMode
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.ThumbnailQualityTier
import com.example.data.prefs.VaultSettings
import com.example.data.vault.VaultThumbKey
import com.example.ui.components.AppChip
import com.example.ui.components.AppCircleButton
import com.example.ui.components.AppSurface
import com.example.ui.components.AppSurfaceTone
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
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraColors
import com.example.ui.theme.UmbraTextStyles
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
    allMedia: List<MediaItem>,
    albums: List<AlbumWithStats>,
    thumbVersion: Int = 0,
    initialExpandedSection: SettingsSection? = null,
    settingsNavNonce: Long = 0L,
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
    onToggleEncryptAtRest: (Boolean) -> Unit,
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
    onSetPreviewOnLongPress: (Boolean) -> Unit = {},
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
    val context = LocalContext.current
    val storage = remember(context) {
        (context.applicationContext as UmbraApplication).container.storageManager
    }

    var activeSection by remember(initialExpandedSection) { mutableStateOf(initialExpandedSection) }
    var showEditProfile by remember { mutableStateOf(false) }
    var activePinFlowMode by remember { mutableStateOf<PinFlowMode?>(null) }
    var pendingEncryptConfirm by remember { mutableStateOf<Boolean?>(null) }
    var showBackupPassDialog by remember { mutableStateOf<Boolean?>(null) }
    var pendingBackupUri by remember { mutableStateOf<Uri?>(null) }
    var showChangelog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showVaultBgPicker by remember { mutableStateOf(false) }

    val anyModalOpen = showEditProfile || activePinFlowMode != null || pendingEncryptConfirm != null ||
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

    LaunchedEffect(initialExpandedSection, settingsNavNonce) {
        if (initialExpandedSection != null) activeSection = initialExpandedSection
    }

    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPad = 64.dp + 12.dp + navBarInset + 28.dp

    if (activeSection != null) {
        val currentSec = activeSection!!
        BackHandler { activeSection = null }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = listBottomPad),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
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

            item {
                when (currentSec) {
                    SettingsSection.SECURITY -> SecuritySettingsPage(
                        settings = settings,
                        onSetPinClick = { activePinFlowMode = PinFlowMode.SET_PIN },
                        onChangePinClick = { activePinFlowMode = PinFlowMode.CHANGE_PIN },
                        onTurnOffPinClick = { activePinFlowMode = PinFlowMode.TURN_OFF_PIN },
                        onSetAutoLock = onSetAutoLock,
                        onSetFlagSecure = onSetFlagSecure,
                        onSetDisguise = onSetDisguise,
                        onRequestToggleEncryptAtRest = { enable ->
                            if (allMedia.isNotEmpty()) {
                                pendingEncryptConfirm = enable
                            } else {
                                onToggleEncryptAtRest(enable)
                            }
                        },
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
                        onSetPreviewOnLongPress = onSetPreviewOnLongPress
                    )

                    SettingsSection.STORAGE -> StorageSettingsPage(
                        settings = settings,
                        totalStorageBytes = totalStorageBytes,
                        thumbCacheBytes = thumbCacheBytes,
                        freeDeviceBytes = storage.availableInternalBytes(),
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
    } else {
        val headerPhoto = remember(settings.profileHeaderMediaId, allMedia) {
            allMedia.find { it.id == settings.profileHeaderMediaId }
        }
        val squircle = remember { SquircleShape() }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = listBottomPad),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                Text(
                    text = "Vault",
                    style = UmbraTextStyles.PageTitleSerif,
                    color = theme.textPrimary
                )
            }

            // Profile Card
            item {
                AppSurface(
                    shape = RoundedCornerShape(28.dp),
                    tone = AppSurfaceTone.SURFACE,
                    modifier = Modifier.fillMaxWidth()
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

            // Inset-Grouped Settings Container (28dp duotone icons inside 44dp circular tiles)
            item {
                AppSurface(
                    shape = RoundedCornerShape(24.dp),
                    tone = AppSurfaceTone.SURFACE,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsSection.entries.forEachIndexed { index, section ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(72.dp)
                                    .clickable { activeSection = section }
                                    .padding(horizontal = 16.dp)
                                    .testTag("settings_card_${section.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppSurface(
                                    shape = CircleShape,
                                    tone = AppSurfaceTone.RAISED,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    PhIcon(
                                        resId = section.iconRes,
                                        contentDescription = section.title,
                                        tint = theme.textPrimary,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(28.dp)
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
                                    modifier = Modifier.padding(start = 74.dp)
                                )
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
            OutlinedTextField(
                value = pass,
                onValueChange = { pass = it; validationError = null },
                label = { Text("Backup passphrase") },
                singleLine = true,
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
                    text = "v0.5.3 (${BuildConfig.BUILD_TAG})\n" +
                        "• Hold-and-drag range selection across Gallery (Grid, Masonry, Timeline), Album detail, Search & Trash with automatic edge scrolling — seamlessly coexists with Hold-to-Peek\n" +
                        "• Native original-quality photo rendering (Coil ORIGINAL + ARGB_8888, up to 3072px base & 2560px zoomed tiles) and >=90–92% high-resolution grid/peek thumbnails\n" +
                        "• Redesigned tabbed darkroom Photo Editor (Adjust, Filters with live previews, Crop) with unclipped padded crop handles & aspect-locked dragging\n" +
                        "• Enhanced Timeline Dial slider (32-bar progress strip & grab handle on all screen sizes, 48dp step buttons, 768px preview bubble) and unclipped UmbraSlider",
                    style = UmbraTextStyles.BodyM,
                    color = theme.textPrimary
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
}

@Composable
private fun SecuritySettingsPage(
    settings: VaultSettings,
    onSetPinClick: () -> Unit,
    onChangePinClick: () -> Unit,
    onTurnOffPinClick: () -> Unit,
    onSetAutoLock: (Long) -> Unit,
    onSetFlagSecure: (Boolean) -> Unit,
    onSetDisguise: (DisguiseMode) -> Unit,
    onRequestToggleEncryptAtRest: (Boolean) -> Unit,
    onSetSecureCache: (Boolean) -> Unit
) {
    val theme = LocalUmbraTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AppSurface(shape = RoundedCornerShape(24.dp), tone = AppSurfaceTone.SURFACE) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!settings.pinEnabled) {
                    GroupedActionRow(
                        title = "Set PIN",
                        subtitle = "Protect UMBRA with a scrambled 4 or 6-digit dial",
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
                    title = "Encrypt files (AES-256-GCM)",
                    subtitle = "Encrypts media stored in vault storage",
                    checked = settings.encryptFilesAtRest,
                    iconRes = UmbraIcons.ShieldCheck,
                    onCheckedChange = onRequestToggleEncryptAtRest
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
    onSetPreviewOnLongPress: (Boolean) -> Unit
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

                if (settings.customBackgroundPath.isNotBlank() && File(settings.customBackgroundPath).exists()) {
                    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, settings.customBackgroundPath) {
                        value = runCatching { BitmapFactory.decodeFile(settings.customBackgroundPath) }.getOrNull()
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
                    subtitle = "Dial ticks, keypad taps, heart pop & edges",
                    checked = settings.hapticsEnabled,
                    onCheckedChange = onSetHapticsEnabled,
                    iconRes = UmbraIcons.Vibrate,
                    testTag = "haptics_enabled_switch"
                )
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                GroupedSwitchRow(
                    title = "Preview on long-press",
                    subtitle = "Hold a thumbnail in any grid to peek",
                    checked = settings.previewOnLongPress,
                    onCheckedChange = onSetPreviewOnLongPress,
                    iconRes = UmbraIcons.Eye,
                    testTag = "preview_long_press_switch"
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
                GroupedSwitchRow("Prompt to delete phone originals", settings.autoPromptRemoveOriginals, onSetAutoPromptDelete, iconRes = UmbraIcons.Trash)
                HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
                GroupedSwitchRow("Skip exact duplicates (SHA-256)", settings.skipDuplicates, onSetSkipDuplicates, iconRes = UmbraIcons.CheckCircle)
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
                    title = "Export all to Pictures/UMBRA Export",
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
    AppSurface(shape = RoundedCornerShape(24.dp), tone = AppSurfaceTone.SURFACE) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingLeadingIconTile(iconRes = UmbraIcons.Info)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("UMBRA v${BuildConfig.VERSION_NAME} (${BuildConfig.BUILD_TAG})", style = UmbraTextStyles.TitleM, color = theme.textPrimary)
                    Text("Private local media vault · Keystore AES-256-GCM", style = UmbraTextStyles.BodyM, color = theme.textSecondary)
                }
            }
            HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingLeadingIconTile(iconRes = UmbraIcons.LockKey, tint = theme.success)
                Text(
                    text = "Offline by design — UMBRA has no internet access.",
                    style = UmbraTextStyles.BodyM,
                    fontWeight = FontWeight.Medium,
                    color = theme.textPrimary
                )
            }
            HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
            GroupedActionRow("Changelog", "Open", onClick = onOpenChangelog, iconRes = UmbraIcons.TextAa)
            HorizontalDivider(color = theme.hairline, modifier = Modifier.padding(horizontal = 16.dp))
            GroupedActionRow("Reset entire vault", "Reset", onClick = onRequestReset, destructive = true, iconRes = UmbraIcons.Trash)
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
            style = UmbraTextStyles.NumeralsLarge.copy(fontSize = androidx.compose.ui.unit.TextUnit(20f, androidx.compose.ui.unit.TextUnitType.Sp)),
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
