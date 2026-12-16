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
import com.example.data.db.StorageMode
import com.example.data.prefs.AdaptiveColorMode
import com.example.data.prefs.BackgroundMode
import com.example.data.prefs.DisguiseMode
import com.example.data.prefs.GridViewMode
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.ThumbnailQualityTier
import com.example.data.prefs.VaultSettings
import com.example.data.security.CryptoManager
import com.example.data.security.DeviceSecurityCheck
import com.example.data.security.DeviceSecurityReport
import com.example.data.security.DisguiseHelper
import com.example.data.security.PinKeypadHelper
import com.example.data.vault.CleanupReport
import com.example.data.vault.EditFilter
import com.example.data.vault.FilenameValidator
import com.example.data.vault.ImportProgressState
import com.example.data.vault.MediaDetailedMetadata
import com.example.data.vault.MigrationProgressState
import com.example.data.vault.SearchFilterEngine
import com.example.data.vault.SearchFilterState
import com.example.data.vault.TagRules
import com.example.data.vault.VaultSortKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object PinLockoutPolicy {
    fun lockoutDurationMs(failedAttempts: Int): Long = when {
        failedAttempts < 5 -> 0L
        failedAttempts == 5 -> 30_000L
        failedAttempts == 6 -> 60_000L
        failedAttempts == 7 -> 5 * 60_000L
        else -> 15 * 60_000L
    }
}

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
    val migrator = container.vaultShieldMigrator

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
    val migrationState: StateFlow<MigrationProgressState> = migrator.state

    private val _deviceSecurityReport = MutableStateFlow(DeviceSecurityCheck.inspect(application))
    val deviceSecurityReport: StateFlow<DeviceSecurityReport> = _deviceSecurityReport.asStateFlow()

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

    private val _freeDeviceBytes = MutableStateFlow(0L)
    val freeDeviceBytes: StateFlow<Long> = _freeDeviceBytes.asStateFlow()

    private val _thumbCacheBytes = MutableStateFlow(0L)
    val thumbCacheBytes: StateFlow<Long> = _thumbCacheBytes.asStateFlow()

    private val _searchFilterState = MutableStateFlow(SearchFilterState())
    val searchFilterState: StateFlow<SearchFilterState> = _searchFilterState.asStateFlow()

    private val _searchResults = MutableStateFlow<List<MediaItem>>(emptyList())
    val searchResults: StateFlow<List<MediaItem>> = _searchResults.asStateFlow()

    private var searchJob: Job? = null
    private var lastSearchQuery: String = ""

    private val pagedMediaCache = mutableMapOf<String, Flow<PagingData<MediaItem>>>()

    private var backgroundedAtMs: Long? = null
    private var initializedLockCheck = false
    private var shareSessionPendingCleanup = false
    @Volatile
    private var isVerifyingPin = false

    init {
        viewModelScope.launch {
            val snap = prefs.settingsFlow.first()
            if (!initializedLockCheck) {
                initializedLockCheck = true
                if (snap.pinEnabled && snap.pinHash.isNotEmpty()) {
                    _isLocked.value = true
                }
            }
            refreshStorageMetrics()
            withContext(Dispatchers.IO) {
                storage.clearShareAndCameraCache(snap.secureDeleteEnabled)
            }
            if (!prefs.isThumbQ92Migrated()) {
                val removed = withContext(Dispatchers.IO) {
                    storage.cleanupLegacyNonQ92Thumbs()
                }
                prefs.markThumbQ92Migrated()
                if (removed > 0) {
                    container.imageLoader.memoryCache?.clear()
                    _thumbVersion.value += 1
                    refreshStorageMetrics()
                }
            }
            migrator.scheduleOrResumeIfNeeded { migrated ->
                if (migrated > 0) {
                    refreshStorageMetrics()
                }
            }
        }

        // Single ViewModel search pipeline: 150ms debounce on text typing, immediate on filter changes, cancels previous job
        viewModelScope.launch {
            combine(_searchFilterState, allMedia, albumsWithStats) { filter, media, albs ->
                Triple(filter, media, albs)
            }.collect { (filter, media, albs) ->
                val queryChanged = filter.query != lastSearchQuery
                lastSearchQuery = filter.query
                searchJob?.cancel()
                if (!filter.hasAnyCriteria) {
                    _searchResults.value = emptyList()
                    return@collect
                }
                searchJob = launch {
                    if (queryChanged && filter.query.isNotBlank()) {
                        delay(150L)
                    }
                    val computed = withContext(Dispatchers.Default) {
                        SearchFilterEngine.filter(
                            allMedia = media,
                            albums = albs,
                            state = filter
                        )
                    }
                    _searchResults.value = computed
                }
            }
        }
    }

    fun refreshStorageMetrics() {
        viewModelScope.launch(Dispatchers.IO) {
            _freeDeviceBytes.value = runCatching { storage.availableInternalBytes() }.getOrDefault(0L)
            _thumbCacheBytes.value = runCatching { storage.calculateThumbCacheSize() }.getOrDefault(0L)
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
        _deviceSecurityReport.value = DeviceSecurityCheck.inspect(getApplication())
        if (shareSessionPendingCleanup) {
            shareSessionPendingCleanup = false
            viewModelScope.launch(Dispatchers.IO) {
                delay(1500L)
                storage.clearShareAndCameraCache(settings.value.secureDeleteEnabled)
            }
        }
    }

    fun lockNow() {
        if (settings.value.pinEnabled) {
            _isLocked.value = true
            val secureDelete = settings.value.secureDeleteEnabled
            viewModelScope.launch(Dispatchers.IO) {
                storage.clearShareAndCameraCache(secureDelete)
            }
            if (settings.value.secureCache) {
                storage.clearThumbCache(secureDelete)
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
        if (isVerifyingPin) return
        isVerifyingPin = true
        viewModelScope.launch {
            try {
                val result: Pair<Boolean, Long> = withContext(Dispatchers.Default) {
                    val s = prefs.getSnapshot()
                    val now = System.currentTimeMillis()
                    if (s.lockoutUntilMs > now) {
                        return@withContext false to (s.lockoutUntilMs - now)
                    }
                    val ok = CryptoManager.verifySecret(pin, s.pinSalt, s.pinHash)
                    if (ok) {
                        prefs.resetFailedAttempts()
                        true to 0L
                    } else {
                        val attempts = s.failedAttempts + 1
                        val lockoutMs = PinLockoutPolicy.lockoutDurationMs(attempts)
                        val until = if (lockoutMs > 0L) now + lockoutMs else 0L
                        prefs.recordFailedAttempt(attempts, until)
                        false to lockoutMs
                    }
                }
                if (result.first) {
                    _isLocked.value = false
                    refreshStorageMetrics()
                }
                onResult(result.first, result.second)
            } finally {
                isVerifyingPin = false
            }
        }
    }

    fun verifyPinRaw(pin: String, onResult: (Boolean) -> Unit) {
        if (isVerifyingPin) return
        isVerifyingPin = true
        viewModelScope.launch {
            try {
                val ok = withContext(Dispatchers.Default) {
                    val s = prefs.getSnapshot()
                    CryptoManager.verifySecret(pin, s.pinSalt, s.pinHash)
                }
                onResult(ok)
            } finally {
                isVerifyingPin = false
            }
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
            withContext(Dispatchers.Default) {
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
            val ok = withContext(Dispatchers.Default) {
                val s = prefs.getSnapshot()
                CryptoManager.verifySecret(answer.trim().lowercase(), s.recoveryAnswerSalt, s.recoveryAnswerHash)
            }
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
    fun observeMediaById(id: Long): Flow<MediaItem?> = repo.observeMediaById(id)

    fun updateSearchFilter(transform: (SearchFilterState) -> SearchFilterState) {
        _searchFilterState.value = transform(_searchFilterState.value)
    }

    fun setSearchQuery(query: String) {
        _searchFilterState.value = _searchFilterState.value.copy(query = query)
    }

    fun resetSearchFilters() {
        _searchFilterState.value = _searchFilterState.value.resetFilters()
    }

    fun clearSearchSession() {
        lastSearchQuery = ""
        searchJob?.cancel()
        _searchFilterState.value = SearchFilterState(sortKey = settings.value.gallerySortKey)
        _searchResults.value = emptyList()
    }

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
    fun setGallerySortKey(sortKey: VaultSortKey) = viewModelScope.launch { prefs.setGallerySortKey(sortKey) }
    fun setGalleryPinchColumns(cols: Int) = viewModelScope.launch { prefs.setGalleryPinchColumns(cols) }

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

    fun toggleShieldStorage(enable: Boolean) = viewModelScope.launch {
        prefs.setShieldStorageEnabled(enable)
        val snap = settings.value
        if (!snap.encryptFilesAtRest) {
            val targetMode = if (enable) StorageMode.SHIELD else StorageMode.PLAIN
            migrator.migrateToMode(targetMode) { migrated ->
                if (migrated > 0) {
                    viewModelScope.launch(Dispatchers.Main) {
                        container.imageLoader.memoryCache?.clear()
                        _thumbVersion.value += 1
                        refreshStorageMetrics()
                    }
                }
            }
        }
        showBanner(if (enable) "Shield storage enabled" else "Shield storage disabled")
    }

    fun setSecureDelete(enabled: Boolean) = viewModelScope.launch {
        prefs.setSecureDeleteEnabled(enabled)
        showBanner(if (enabled) "Secure delete enabled" else "Secure delete disabled")
    }

    fun dismissDeviceWarning() = viewModelScope.launch {
        prefs.setDeviceWarningDismissed(true)
    }

    fun markGalleryTipSeen() = viewModelScope.launch { prefs.markGalleryTipSeen() }
    fun markViewerActionsTipSeen() = viewModelScope.launch { prefs.markViewerActionsTipSeen() }
    fun resetFirstUseTips() = viewModelScope.launch {
        prefs.resetFirstUseTips()
        showBanner("Tips reset — they will appear once on next visit")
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
        refreshStorageMetrics()
        migrator.runIntegrityCheck()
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
        if (ids.isEmpty()) return@launch
        if (ids.size > 50) showBanner("Moving ${ids.size} items…")
        repo.moveMediaToAlbum(ids, albumId)
        showBanner(if (ids.size == 1) "Moved 1 item" else "Moved ${ids.size} items")
    }
    fun createAlbumAndMove(ids: List<Long>, albumName: String) = viewModelScope.launch {
        val clean = albumName.trim()
        if (clean.isEmpty() || ids.isEmpty()) return@launch
        if (ids.size > 50) showBanner("Moving ${ids.size} items…")
        val newAlbumId = withContext(Dispatchers.IO) {
            repo.createAlbum(clean).also { albId ->
                repo.moveMediaToAlbum(ids, albId)
            }
        }
        if (newAlbumId > 0L) {
            showBanner("Moved ${ids.size} item(s) to \"$clean\"")
        }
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
    fun bulkAddTag(
        mediaIds: List<Long>,
        tagRaw: String,
        onDone: ((Int) -> Unit)? = null
    ) = viewModelScope.launch {
        if (mediaIds.size > 20) showBanner("Tagging ${mediaIds.size} items…")
        val updated = repo.addTagToMultipleMedia(mediaIds, tagRaw)
        withContext(Dispatchers.Main) {
            onDone?.invoke(updated)
        }
    }
    fun bulkRemoveTag(
        mediaIds: List<Long>,
        tagRaw: String,
        onDone: ((Int) -> Unit)? = null
    ) = viewModelScope.launch {
        val updated = repo.removeTagFromMultipleMedia(mediaIds, tagRaw)
        withContext(Dispatchers.Main) {
            onDone?.invoke(updated)
        }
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
        showBlockingDialog: Boolean = true,
        onProgress: ((Int, Int) -> Unit)? = null,
        onComplete: ((exportedCount: Int, errorMessage: String?) -> Unit)? = null
    ) = viewModelScope.launch(Dispatchers.IO) {
        if (items.isEmpty()) {
            withContext(Dispatchers.Main) {
                onComplete?.invoke(0, "Nothing to export")
            }
            if (onComplete == null) showBanner("Nothing to export")
            return@launch
        }
        val useBlocking = showBlockingDialog &&
            (items.size > 1 || items.any { it.type == MediaType.VIDEO && it.size > 10L * 1024L * 1024L })
        if (useBlocking) {
            _taskProgress.value = VaultTaskProgress("Exporting to gallery…", 0, items.size)
        }
        var lastReportAt = 0L
        val exportedIds = runCatching {
            exporter.exportToGalleryDetailed(items) { cur, tot ->
                if (useBlocking) {
                    _taskProgress.value = VaultTaskProgress("Exporting to gallery…", cur, tot)
                }
                val now = System.currentTimeMillis()
                if (onProgress != null && (cur == 1 || cur == tot || now - lastReportAt >= 600L)) {
                    lastReportAt = now
                    onProgress(cur, tot)
                }
            }
        }.getOrElse { err ->
            if (useBlocking) _taskProgress.value = null
            withContext(Dispatchers.Main) {
                onComplete?.invoke(0, err.message ?: "Export failed")
            }
            if (onComplete == null) _taskError.value = err.message ?: "Export failed"
            return@launch
        }
        if (useBlocking) _taskProgress.value = null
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

    fun exportItemToUri(
        item: MediaItem,
        targetUri: Uri,
        removeAfterExport: Boolean = false,
        onComplete: ((Int, String?) -> Unit)? = null
    ) = viewModelScope.launch(Dispatchers.IO) {
        val ok = runCatching { exporter.exportItemToUri(item, targetUri) }.getOrDefault(false)
        if (!ok) {
            withContext(Dispatchers.Main) { onComplete?.invoke(0, "Could not save exported file") }
            if (onComplete == null) _taskError.value = "Could not save exported file"
            return@launch
        }
        if (removeAfterExport) {
            repo.moveToTrash(listOf(item.id))
        }
        withContext(Dispatchers.Main) { onComplete?.invoke(1, null) }
        if (onComplete == null) showBanner("Exported 1 item")
    }

    fun exportItemsToTreeUri(
        items: List<MediaItem>,
        treeUri: Uri,
        removeAfterExport: Boolean = false,
        onProgress: ((Int, Int) -> Unit)? = null,
        onComplete: ((Int, String?) -> Unit)? = null
    ) = viewModelScope.launch(Dispatchers.IO) {
        if (items.isEmpty()) {
            withContext(Dispatchers.Main) { onComplete?.invoke(0, "Nothing to export") }
            return@launch
        }
        _taskProgress.value = VaultTaskProgress("Exporting files…", 0, items.size)
        val exportedIds = runCatching {
            exporter.exportItemsToTreeUri(items, treeUri) { cur, tot ->
                _taskProgress.value = VaultTaskProgress("Exporting files…", cur, tot)
                onProgress?.invoke(cur, tot)
            }
        }.getOrElse { err ->
            _taskProgress.value = null
            withContext(Dispatchers.Main) { onComplete?.invoke(0, err.message ?: "Export failed") }
            return@launch
        }
        _taskProgress.value = null
        if (exportedIds.isEmpty()) {
            withContext(Dispatchers.Main) { onComplete?.invoke(0, "Could not export selected files") }
            return@launch
        }
        if (removeAfterExport) {
            repo.moveToTrash(exportedIds)
        }
        withContext(Dispatchers.Main) { onComplete?.invoke(exportedIds.size, null) }
        if (onComplete == null) showBanner("Exported ${exportedIds.size} item(s)")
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
                shieldEnabled = snap.shieldStorageEnabled,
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
        backgroundRef: String = ""
    ) = viewModelScope.launch {
        repo.createAlbum(name, description, colorTag, backgroundType, backgroundRef, null)
        showBanner("Album \"$name\" created")
    }

    fun updateAlbum(album: Album) = viewModelScope.launch { repo.updateAlbum(album) }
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
        flipVertical: Boolean = false,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        filter: EditFilter,
        filterIntensity: Float = 1f,
        cropNormalized: RectF? = null,
        overwrite: Boolean,
        onDone: (MediaItem?) -> Unit
    ) {
        viewModelScope.launch {
            val saved = repo.saveEditedImage(
                item = item,
                rotationDegrees = rotationDegrees,
                flipHorizontal = flipHorizontal,
                flipVertical = flipVertical,
                brightness = brightness,
                contrast = contrast,
                saturation = saturation,
                filter = filter,
                filterIntensity = filterIntensity,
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
                showBanner("Saved")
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
        viewModelScope.launch(Dispatchers.IO) {
            storage.clearThumbCache()
            withContext(Dispatchers.Main) {
                container.imageLoader.memoryCache?.clear()
                _thumbVersion.value += 1
            }
            refreshStorageMetrics()
            showBanner("Thumbnail cache cleared")
        }
    }

    fun resetEntireVault() = viewModelScope.launch {
        repo.resetEntireVault()
        container.imageLoader.memoryCache?.clear()
        _thumbVersion.value += 1
        _isLocked.value = false
        showBanner("Vault wiped and reset")
    }
}
