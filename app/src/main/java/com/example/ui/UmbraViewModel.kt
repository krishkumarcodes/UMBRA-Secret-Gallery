package com.example.ui

import android.app.Application
import android.graphics.RectF
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.example.UmbraApplication
import com.example.data.db.Album
import com.example.data.db.AlbumWithStats
import com.example.data.db.CollageItem
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.db.Tag
import com.example.data.prefs.AdaptiveColorMode
import com.example.data.prefs.BackgroundMode
import com.example.data.prefs.DisguiseMode
import com.example.data.prefs.GridViewMode
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.ThumbnailQualityTier
import com.example.data.prefs.VaultSettings
import com.example.data.security.CryptoManager
import com.example.data.security.DisguiseHelper
import com.example.data.security.PinKeypadHelper
import com.example.data.vault.CleanupReport
import com.example.data.vault.EditFilter
import com.example.data.vault.FilenameValidator
import com.example.data.vault.ImportProgressState
import com.example.data.vault.MediaDetailedMetadata
import com.example.data.vault.TagRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class VaultTaskProgress(
    val title: String,
    val current: Int = 0,
    val total: Int = 0
)

@Immutable
data class BackgroundSnapshot(
    val mode: BackgroundMode,
    val path: String,
    val blur: Float,
    val dim: Float
)

class UmbraViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as UmbraApplication).container
    val repo = container.repository
    val prefs = container.prefs
    val storage = container.storageManager
    val importer = container.mediaImporter
    val exporter = container.mediaExporter

    val settings: StateFlow<VaultSettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, VaultSettings())

    val allMedia: StateFlow<List<MediaItem>> = repo.observeAllMedia()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favorites: StateFlow<List<MediaItem>> = repo.observeFavorites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trashed: StateFlow<List<MediaItem>> = repo.observeTrashed()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentMedia: StateFlow<List<MediaItem>> = repo.observeRecentMedia(12)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val albumsWithStats: StateFlow<List<AlbumWithStats>> = repo.observeAlbumsWithStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTags: StateFlow<List<Tag>> = repo.observeAllTags()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val topTagNames: StateFlow<List<String>> = repo.observeTopTagNames(8)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalCount: StateFlow<Int> = repo.observeTotalCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val photoCount: StateFlow<Int> = repo.observePhotoCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val videoCount: StateFlow<Int> = repo.observeVideoCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val favoriteCount: StateFlow<Int> = repo.observeFavoriteCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val trashCount: StateFlow<Int> = repo.observeTrashCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val totalStorageBytes: StateFlow<Long> = repo.observeTotalStorageBytes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val importState: StateFlow<ImportProgressState> = importer.state

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _activeMediaForTheme = MutableStateFlow<MediaItem?>(null)
    val activeMediaForTheme: StateFlow<MediaItem?> = _activeMediaForTheme.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _taskProgress = MutableStateFlow<VaultTaskProgress?>(null)
    val taskProgress: StateFlow<VaultTaskProgress?> = _taskProgress.asStateFlow()

    private val _taskError = MutableStateFlow<String?>(null)
    val taskError: StateFlow<String?> = _taskError.asStateFlow()

    private val _thumbVersion = MutableStateFlow(0)
    val thumbVersion: StateFlow<Int> = _thumbVersion.asStateFlow()

    private val _cleanupReport = MutableStateFlow<CleanupReport?>(null)
    val cleanupReport: StateFlow<CleanupReport?> = _cleanupReport.asStateFlow()

    private val _isScanningCleanup = MutableStateFlow(false)
    val isScanningCleanup: StateFlow<Boolean> = _isScanningCleanup.asStateFlow()

    private val pagedMediaCache = mutableMapOf<String, Flow<PagingData<MediaItem>>>()

    private var backgroundedAtMs: Long? = null
    private var initializedLockCheck = false
    private var shareSessionPendingCleanup = false

    init {
        viewModelScope.launch {
            val snap = prefs.settingsFlow.first()
            if (!initializedLockCheck) {
                initializedLockCheck = true
                if (snap.pinEnabled && snap.pinHash.isNotEmpty()) {
                    _isLocked.value = true
                }
            }
        }
    }

    fun pagedMedia(sortKey: String): Flow<PagingData<MediaItem>> {
        return pagedMediaCache.getOrPut(sortKey) {
            repo.observePagedMedia(sortKey).cachedIn(viewModelScope)
        }
    }

    fun markShareDispatched() {
        shareSessionPendingCleanup = true
    }

    fun onAppBackgrounded() {
        backgroundedAtMs = System.currentTimeMillis()
        viewModelScope.launch {
            val s = settings.value
            if (s.pinEnabled && s.autoLockDelayMs == 0L) {
                lockNow()
            }
        }
    }

    fun onAppForegrounded() {
        val s = settings.value
        val bgAt = backgroundedAtMs
        backgroundedAtMs = null
        if (s.pinEnabled && bgAt != null) {
            val elapsed = System.currentTimeMillis() - bgAt
            if (elapsed >= s.autoLockDelayMs) {
                lockNow()
            }
        }
        if (shareSessionPendingCleanup) {
            shareSessionPendingCleanup = false
            viewModelScope.launch(Dispatchers.IO) {
                delay(1500L)
                storage.shareTempDir.listFiles()?.forEach { it.delete() }
            }
        }
    }

    fun lockNow() {
        if (settings.value.pinEnabled) {
            _isLocked.value = true
            storage.clearShareAndCameraCache()
            if (settings.value.secureCache) {
                storage.clearThumbCache()
                container.imageLoader.memoryCache?.clear()
                _thumbVersion.value += 1
            }
        }
    }

    fun unlockSuccess() {
        _isLocked.value = false
        viewModelScope.launch { prefs.resetFailedAttempts() }
    }

    fun verifyPin(pin: String, onResult: (Boolean, Long) -> Unit) {
        viewModelScope.launch {
            val s = prefs.getSnapshot()
            val now = System.currentTimeMillis()
            if (s.lockoutUntilMs > now) {
                onResult(false, s.lockoutUntilMs - now)
                return@launch
            }
            val ok = CryptoManager.verifySecret(pin, s.pinSalt, s.pinHash)
            if (ok) {
                prefs.resetFailedAttempts()
                _isLocked.value = false
                onResult(true, 0L)
            } else {
                val attempts = s.failedAttempts + 1
                val lockoutMs = when {
                    attempts < 5 -> 0L
                    attempts == 5 -> 30_000L
                    attempts == 6 -> 60_000L
                    attempts == 7 -> 5 * 60_000L
                    else -> 15 * 60_000L
                }
                val until = if (lockoutMs > 0L) now + lockoutMs else 0L
                prefs.recordFailedAttempt(attempts, until)
                onResult(false, lockoutMs)
            }
        }
    }

    fun verifyPinRaw(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val s = prefs.getSnapshot()
            val ok = CryptoManager.verifySecret(pin, s.pinSalt, s.pinHash)
            onResult(ok)
        }
    }

    fun setPin(
        pin: String,
        length: Int,
        scrambledLayout: String = PinKeypadHelper.generateScrambledLayout(),
        recoveryQuestion: String? = null,
        recoveryAnswer: String? = null
    ) {
        viewModelScope.launch {
            val salt = CryptoManager.generateSalt()
            val hash = CryptoManager.hashSecret(pin, salt)
            val encryptedLayout = PinKeypadHelper.encryptLayout(scrambledLayout)
            prefs.setPinConfig(
                enabled = true,
                length = length,
                hash = hash,
                salt = salt,
                encryptedKeypadLayout = encryptedLayout
            )
            if (!recoveryQuestion.isNullOrBlank() && !recoveryAnswer.isNullOrBlank()) {
                val rSalt = CryptoManager.generateSalt()
                val rHash = CryptoManager.hashSecret(recoveryAnswer.trim().lowercase(), rSalt)
                prefs.setRecoveryQuestion(recoveryQuestion.trim(), rHash, rSalt)
            }
            showBanner("PIN protection enabled")
        }
    }

    fun disablePin() {
        viewModelScope.launch {
            prefs.disablePin()
            _isLocked.value = false
            showBanner("PIN lock disabled")
        }
    }

    fun verifyRecoveryAnswer(answer: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val s = prefs.getSnapshot()
            val ok = CryptoManager.verifySecret(answer.trim().lowercase(), s.recoveryAnswerSalt, s.recoveryAnswerHash)
            onResult(ok)
        }
    }

    fun setActiveMediaForTheme(item: MediaItem?) {
        _activeMediaForTheme.value = item
    }

    fun showBanner(message: String) {
        _statusBanner.value = message
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun clearTaskError() {
        _taskError.value = null
    }

    fun observeAlbumMedia(albumId: Long): Flow<List<MediaItem>> = repo.observeAlbumMedia(albumId)
    fun observeAlbum(albumId: Long): Flow<Album?> = repo.observeAlbumById(albumId)
    fun observeCollage(albumId: Long): Flow<List<CollageItem>> = repo.observeCollageItems(albumId)

    fun startImport(uris: List<Uri>, albumId: Long?, newAlbumName: String? = null) {
        importer.startImportUris(uris, albumId, newAlbumName)
    }

    fun importFolderTree(treeUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val (folderName, uris) = importer.collectUrisFromFolderTree(treeUri)
            if (uris.isEmpty()) {
                showBanner("No files found in selected folder")
            } else {
                importer.startImportUris(uris, albumId = null, newAlbumName = folderName)
            }
        }
    }

    fun dismissImportResult() = importer.dismissResult()
    fun cancelImport() = importer.cancelImport()

    fun toggleDarkLightTheme() {
        viewModelScope.launch {
            val current = settings.value.themeMode
            val next = if (current == ThemeMode.LIGHT) ThemeMode.DARK else ThemeMode.LIGHT
            prefs.setThemeMode(next)
        }
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefs.setThemeMode(mode) }
    fun setAdaptiveColorMode(mode: AdaptiveColorMode) = viewModelScope.launch { prefs.setAdaptiveColorMode(mode) }
    fun setBackgroundMode(mode: BackgroundMode) = viewModelScope.launch { prefs.setBackgroundMode(mode) }
    fun setBackgroundBlur(blur: Float) = viewModelScope.launch { prefs.setBackgroundBlur(blur) }
    fun setBackgroundDim(dim: Float) = viewModelScope.launch { prefs.setBackgroundDim(dim) }
    fun setBackgroundParallax(enabled: Boolean) = viewModelScope.launch { prefs.setBackgroundParallax(enabled) }
    fun setGlassIntensity(v: Float) = viewModelScope.launch { prefs.setGlassIntensity(v) }
    fun setAccentOverride(argb: Long?) = viewModelScope.launch { prefs.setAccentOverride(argb) }
    fun setDefaultGridMode(mode: GridViewMode) = viewModelScope.launch { prefs.setDefaultGridMode(mode) }
    fun setReduceMotion(enabled: Boolean) = viewModelScope.launch { prefs.setReduceMotion(enabled) }
    fun setDefaultViewerFill(fill: Boolean) = viewModelScope.launch { prefs.setDefaultViewerFill(fill) }
    fun setHapticsEnabled(enabled: Boolean) = viewModelScope.launch { prefs.setHapticsEnabled(enabled) }
    fun setPreviewOnLongPress(enabled: Boolean) = viewModelScope.launch { prefs.setPreviewOnLongPress(enabled) }

    fun setAutoThumbnailQuality(auto: Boolean) = viewModelScope.launch { prefs.setAutoThumbnailQuality(auto) }
    fun setThumbnailQualityTier(tier: ThumbnailQualityTier) = viewModelScope.launch { prefs.setThumbnailQualityTier(tier) }

    fun addRecentSearch(query: String) = viewModelScope.launch { prefs.addRecentSearch(query) }
    fun clearRecentSearches() = viewModelScope.launch { prefs.clearRecentSearches() }

    fun setAutoLockDelayMs(delayMs: Long) = viewModelScope.launch { prefs.setAutoLockDelayMs(delayMs) }
    fun setFlagSecure(enabled: Boolean) = viewModelScope.launch {
        prefs.setFlagSecure(enabled)
        showBanner(
            if (enabled) "In-app screenshots blocked (FLAG_SECURE)"
            else "In-app screenshots allowed"
        )
    }

    fun toggleAllowScreenshots() = setFlagSecure(!settings.value.flagSecure)
    fun setSecureCache(enabled: Boolean) = viewModelScope.launch { prefs.setSecureCache(enabled) }
    fun setDisguiseMode(mode: DisguiseMode) = viewModelScope.launch {
        prefs.setDisguiseMode(mode)
        DisguiseHelper.applyDisguise(getApplication(), mode)
        showBanner("Launcher icon updated — refresh may take a moment")
    }

    fun toggleEncryptAtRest(enable: Boolean) = viewModelScope.launch {
        val label = if (enable) "Encrypting vault files..." else "Decrypting vault files..."
        _taskProgress.value = VaultTaskProgress(label, 0, 0)
        val count = repo.toggleAtRestEncryption(enable) { cur, tot ->
            _taskProgress.value = VaultTaskProgress(label, cur, tot)
        }
        _taskProgress.value = null
        container.imageLoader.memoryCache?.clear()
        _thumbVersion.value += 1
        showBanner(if (enable) "Encrypted $count files (AES-256-GCM)" else "Decrypted $count files")
    }

    fun setVaultProfile(name: String, handle: String) = viewModelScope.launch {
        prefs.setVaultProfile(name.ifBlank { "My Vault" }, handle.ifBlank { "@local" })
    }

    fun setProfileHeaderMedia(id: Long) = viewModelScope.launch {
        prefs.setProfileHeaderMediaId(id)
        showBanner("Profile header updated")
    }

    fun setCustomBackgroundFromVault(
        item: MediaItem,
        onResult: (ok: Boolean, message: String, previous: BackgroundSnapshot?) -> Unit = { _, _, _ -> }
    ) = viewModelScope.launch {
        if (item.type != MediaType.IMAGE) {
            onResult(false, "Only images can be used as an app background", null)
            return@launch
        }
        val prev = settings.value.let {
            BackgroundSnapshot(it.backgroundMode, it.customBackgroundPath, it.backgroundBlur, it.backgroundDim)
        }
        val copiedPath = repo.createDownscaledBackgroundCopy(item)
        if (copiedPath != null) {
            prefs.setCustomBackgroundPath(copiedPath)
            prefs.setBackgroundMode(BackgroundMode.CUSTOM_IMAGE)
            prefs.setBackgroundBlur(24f)
            prefs.setBackgroundDim(55f)
            onResult(true, "Background updated", prev)
        } else {
            onResult(false, "Could not prepare background image", null)
        }
    }

    fun restoreBackgroundSnapshot(snapshot: BackgroundSnapshot) = viewModelScope.launch {
        prefs.setBackgroundMode(snapshot.mode)
        prefs.setCustomBackgroundPath(snapshot.path)
        prefs.setBackgroundBlur(snapshot.blur)
        prefs.setBackgroundDim(snapshot.dim)
    }

    fun setCustomBackgroundFromUri(uri: Uri) = viewModelScope.launch {
        val path = repo.copyCustomBackgroundImage(uri)
        if (path != null) {
            prefs.setCustomBackgroundPath(path)
            prefs.setBackgroundMode(BackgroundMode.CUSTOM_IMAGE)
            showBanner("Custom background applied")
        }
    }

    fun resetBackgroundToDefault() = viewModelScope.launch {
        prefs.setBackgroundMode(BackgroundMode.SOLID_VOID)
        prefs.setCustomBackgroundPath("")
        prefs.setBackgroundBlur(24f)
        prefs.setBackgroundDim(55f)
        prefs.setBackgroundParallax(true)
        showBanner("Background reset to default")
    }

    // Media Actions
    fun toggleFavorite(item: MediaItem) = viewModelScope.launch { repo.toggleFavorite(item) }
    fun setFavorites(ids: List<Long>, favorite: Boolean) = viewModelScope.launch { repo.setFavorites(ids, favorite) }
    fun moveToTrash(ids: List<Long>, showBanner: Boolean = true) = viewModelScope.launch {
        repo.moveToTrash(ids)
        if (showBanner) showBanner("Moved ${ids.size} item(s) to Trash")
    }
    fun restoreFromTrash(ids: List<Long>, showBanner: Boolean = true) = viewModelScope.launch {
        repo.restoreFromTrash(ids)
        if (showBanner) showBanner("Restored ${ids.size} item(s)")
    }
    fun permanentlyDelete(items: List<MediaItem>) = viewModelScope.launch {
        repo.permanentlyDelete(items)
        showBanner("Deleted ${items.size} item(s) permanently")
    }
    fun emptyTrash() = viewModelScope.launch {
        repo.emptyTrash()
        showBanner("Trash emptied")
    }
    fun moveMediaToAlbum(ids: List<Long>, albumId: Long?) = viewModelScope.launch {
        repo.moveMediaToAlbum(ids, albumId)
        showBanner("Moved ${ids.size} item(s)")
    }
    fun setMediaLocked(ids: List<Long>, locked: Boolean) = viewModelScope.launch {
        repo.setMediaLocked(ids, locked)
        showBanner(if (locked) "Locked ${ids.size} item(s)" else "Unlocked ${ids.size} item(s)")
    }
    fun renameMedia(mediaId: Long, newName: String) = viewModelScope.launch {
        repo.renameMedia(mediaId, newName)
        showBanner("Renamed to $newName")
    }
    fun renameMediaValidated(item: MediaItem, newBaseName: String, onResult: (String?) -> Unit) {
        val (_, ext) = FilenameValidator.splitBaseAndExtension(item)
        val validated = FilenameValidator.buildValidatedName(newBaseName, ext)
        if (validated == null) {
            onResult(null)
            return
        }
        viewModelScope.launch {
            repo.renameMedia(item.id, validated)
            onResult(validated)
        }
    }
    fun updateMediaTags(mediaId: Long, tags: List<String>, silent: Boolean = false) = viewModelScope.launch {
        repo.setTagsForMedia(mediaId, TagRules.normalizeTagList(tags))
        if (!silent) showBanner("Tags updated")
    }
    fun inspectMediaDetails(item: MediaItem, albumName: String, onResult: (MediaDetailedMetadata) -> Unit) {
        viewModelScope.launch {
            val details = repo.metadataInspector.inspect(item, albumName)
            onResult(details)
        }
    }
    fun removeLocationData(item: MediaItem, onDone: (MediaItem?) -> Unit) {
        viewModelScope.launch {
            val updated = repo.removeLocationData(item)
            onDone(updated)
        }
    }
    fun updatePlaybackPosition(mediaId: Long, posMs: Long) = viewModelScope.launch {
        repo.updatePlaybackPosition(mediaId, posMs)
    }

    fun exportItemsToGallery(
        items: List<MediaItem>,
        removeAfterExport: Boolean = false,
        onComplete: ((exportedCount: Int, errorMessage: String?) -> Unit)? = null
    ) = viewModelScope.launch(Dispatchers.IO) {
        if (items.isEmpty()) {
            withContext(Dispatchers.Main) {
                onComplete?.invoke(0, "Nothing to export")
            }
            if (onComplete == null) showBanner("Nothing to export")
            return@launch
        }
        val showBlockingProgress = items.size > 1 || items.any { it.type == MediaType.VIDEO && it.size > 10L * 1024L * 1024L }
        if (showBlockingProgress) {
            _taskProgress.value = VaultTaskProgress("Exporting to gallery…", 0, items.size)
        }
        val exportedIds = runCatching {
            exporter.exportToGalleryDetailed(items) { cur, tot ->
                if (showBlockingProgress) {
                    _taskProgress.value = VaultTaskProgress("Exporting to gallery…", cur, tot)
                }
            }
        }.getOrElse { err ->
            _taskProgress.value = null
            withContext(Dispatchers.Main) {
                onComplete?.invoke(0, err.message ?: "Export failed")
            }
            if (onComplete == null) _taskError.value = err.message ?: "Export failed"
            return@launch
        }
        _taskProgress.value = null
        if (exportedIds.isEmpty()) {
            withContext(Dispatchers.Main) {
                onComplete?.invoke(0, "Could not export selected media")
            }
            if (onComplete == null) _taskError.value = "Could not export selected media"
            return@launch
        }
        if (removeAfterExport) {
            repo.moveToTrash(exportedIds)
        }
        withContext(Dispatchers.Main) {
            onComplete?.invoke(exportedIds.size, null)
        }
        if (onComplete == null) {
            showBanner("Exported ${exportedIds.size} item(s) to UMBRA Export")
        }
    }

    fun exportAlbumZip(albumName: String, items: List<MediaItem>, targetUri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        _taskProgress.value = VaultTaskProgress("Creating ZIP archive...", 0, items.size)
        val count = exporter.exportAlbumZipToUri(albumName, items, targetUri)
        _taskProgress.value = null
        showBanner("Exported $count file(s) to ZIP")
    }

    fun exportUmbraBackup(targetUri: Uri, password: String) = viewModelScope.launch(Dispatchers.IO) {
        _taskProgress.value = VaultTaskProgress("Creating encrypted .umbra backup...", 0, 0)
        runCatching {
            val count = exporter.exportEncryptedUmbraBackup(targetUri, password) { cur, tot ->
                _taskProgress.value = VaultTaskProgress("Encrypting .umbra backup...", cur, tot)
            }
            _taskProgress.value = null
            showBanner("Encrypted backup saved ($count items)")
        }.onFailure { err ->
            _taskProgress.value = null
            _taskError.value = err.message ?: "Could not save encrypted backup"
        }
    }

    fun importUmbraBackup(sourceUri: Uri, password: String) = viewModelScope.launch(Dispatchers.IO) {
        _taskProgress.value = VaultTaskProgress("Decrypting .umbra backup...", 0, 0)
        runCatching {
            val snap = settings.value
            val summary = exporter.importEncryptedUmbraBackup(
                sourceUri = sourceUri,
                password = password,
                encryptAtRest = snap.encryptFilesAtRest,
                thumbQuality = snap.effectiveThumbQuality
            ) { cur, tot ->
                _taskProgress.value = VaultTaskProgress("Restoring backup...", cur, tot)
            }
            _taskProgress.value = null
            val skippedText = if (summary.skippedDuplicates > 0) ", skipped ${summary.skippedDuplicates} duplicates" else ""
            showBanner("Restored ${summary.restoredCount} item(s)$skippedText")
        }.onFailure { err ->
            _taskProgress.value = null
            _taskError.value = err.message ?: "Wrong password or corrupted backup file"
        }
    }

    // Album actions
    fun createAlbum(
        name: String,
        description: String = "",
        colorTag: Int = 0xFF2C2C35.toInt(),
        backgroundType: String = "inherit",
        backgroundRef: String = "",
        pin: String? = null
    ) = viewModelScope.launch {
        repo.createAlbum(name, description, colorTag, backgroundType, backgroundRef, pin)
        showBanner("Album \"$name\" created")
    }

    fun updateAlbum(album: Album) = viewModelScope.launch { repo.updateAlbum(album) }
    fun setAlbumPin(album: Album, pin: String?) = viewModelScope.launch { repo.setAlbumPin(album, pin) }
    fun deleteAlbum(albumId: Long, deleteMedia: Boolean) = viewModelScope.launch {
        repo.deleteAlbum(albumId, deleteMedia)
        showBanner("Album deleted")
    }
    fun mergeAlbums(sourceId: Long, targetId: Long) = viewModelScope.launch {
        repo.mergeAlbums(sourceId, targetId)
        showBanner("Albums merged")
    }
    fun setAlbumCover(albumId: Long, mediaId: Long) = viewModelScope.launch {
        val alb = repo.dao.getAlbumById(albumId) ?: return@launch
        repo.updateAlbum(alb.copy(coverMediaId = mediaId))
        showBanner("Album cover updated")
    }

    // Collage actions
    fun addCollageMedia(albumId: Long, mediaId: Long) = viewModelScope.launch {
        repo.addCollageItem(
            CollageItem(
                albumId = albumId,
                mediaId = mediaId,
                x = (0.25f + Math.random().toFloat() * 0.5f),
                y = (0.25f + Math.random().toFloat() * 0.5f),
                rotation = (-12f + Math.random().toFloat() * 24f),
                z = (System.currentTimeMillis() % 1000).toInt()
            )
        )
    }

    fun addCollageSticker(albumId: Long, label: String, emoji: String) = viewModelScope.launch {
        repo.addCollageItem(
            CollageItem(
                albumId = albumId,
                mediaId = null,
                x = 0.5f,
                y = 0.5f,
                label = label,
                emoji = emoji,
                z = (System.currentTimeMillis() % 1000).toInt() + 500
            )
        )
    }

    fun updateCollageItem(item: CollageItem) = viewModelScope.launch { repo.updateCollageItem(item) }
    fun deleteCollageItem(id: Long) = viewModelScope.launch { repo.deleteCollageItem(id) }
    fun exportCollageAsImage(album: Album, items: List<CollageItem>, mediaMap: Map<Long, MediaItem>) = viewModelScope.launch {
        val saved = repo.exportCollageBitmap(album, items, mediaMap)
        if (saved != null) showBanner("Collage saved to album")
    }

    fun saveEditedImage(
        item: MediaItem,
        rotationDegrees: Float,
        flipHorizontal: Boolean,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        filter: EditFilter,
        cropNormalized: RectF? = null,
        overwrite: Boolean,
        onDone: (MediaItem?) -> Unit
    ) {
        viewModelScope.launch {
            val saved = repo.saveEditedImage(
                item = item,
                rotationDegrees = rotationDegrees,
                flipHorizontal = flipHorizontal,
                brightness = brightness,
                contrast = contrast,
                saturation = saturation,
                filter = filter,
                cropNormalized = cropNormalized,
                overwriteOriginal = overwrite
            )
            if (saved != null && overwrite) {
                container.imageLoader.memoryCache?.clear()
                _thumbVersion.value += 1
            }
            withContext(Dispatchers.Main) {
                onDone(saved)
            }
            if (saved != null) {
                showBanner(if (overwrite) "Changes saved" else "Saved edited copy")
            } else {
                showBanner("Could not save edited photo")
            }
        }
    }

    fun runCleanupScan() {
        viewModelScope.launch {
            _isScanningCleanup.value = true
            _cleanupReport.value = repo.runCleanupScan()
            _isScanningCleanup.value = false
        }
    }

    fun clearThumbCache() {
        storage.clearThumbCache()
        container.imageLoader.memoryCache?.clear()
        _thumbVersion.value += 1
        showBanner("Thumbnail cache cleared")
    }

    fun resetEntireVault() = viewModelScope.launch {
        repo.resetEntireVault()
        container.imageLoader.memoryCache?.clear()
        _thumbVersion.value += 1
        _isLocked.value = false
        showBanner("Vault wiped and reset")
    }
}
