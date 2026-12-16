package com.example.data.prefs

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.vault.VaultSortKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.umbraDataStore: DataStore<Preferences> by preferencesDataStore(name = "umbra_prefs")

enum class ThemeMode { DARK, LIGHT, SYSTEM, AMOLED }
enum class AdaptiveColorMode { ON, SUBTLE, OFF }
enum class BackgroundMode { SOLID_VOID, AURORA, DYNAMIC, CUSTOM_IMAGE }
enum class GridViewMode { GRID_3, GRID_4, MASONRY_2, TIMELINE, CARDS }
enum class DisguiseMode { NONE, CALCULATOR, NOTES }

enum class ThumbnailQualityTier(val label: String, val webpQuality: Int, val maxTierPx: Int) {
    LOW("80% · 512", 80, 512),
    MEDIUM("88% · 1024", 88, 1024),
    HIGH("92% · 1536", 92, 1536)
}

@Immutable
data class VaultSettings(
    val onboardingCompleted: Boolean = false,
    val hideUninstallWarning: Boolean = false,
    val vaultName: String = "My Vault",
    val vaultHandle: String = "@local",
    val profileHeaderMediaId: Long = -1L,
    // Security (PIN only; biometric completely removed)
    val pinEnabled: Boolean = false,
    val pinLength: Int = 4,
    val pinHash: String = "",
    val pinSalt: String = "",
    val pinKeypadLayoutEnc: String = "",
    val autoLockDelayMs: Long = 0L, // 0 = immediate
    val flagSecure: Boolean = true,
    val disguiseMode: DisguiseMode = DisguiseMode.NONE,
    val encryptFilesAtRest: Boolean = false,
    val shieldStorageEnabled: Boolean = true,
    val secureDeleteEnabled: Boolean = true,
    val secureCache: Boolean = true,
    val deviceWarningDismissed: Boolean = false,
    val recoveryQuestion: String = "",
    val recoveryAnswerHash: String = "",
    val recoveryAnswerSalt: String = "",
    val failedAttempts: Int = 0,
    val lockoutUntilMs: Long = 0L,
    // Appearance
    val themeMode: ThemeMode = ThemeMode.DARK,
    val adaptiveColorMode: AdaptiveColorMode = AdaptiveColorMode.ON,
    val backgroundMode: BackgroundMode = BackgroundMode.SOLID_VOID,
    val customBackgroundPath: String = "",
    val backgroundBlur: Float = 24f, // 0..100
    val backgroundDim: Float = 55f,  // 0..80
    val backgroundParallax: Boolean = true,
    val glassIntensity: Float = 0.72f, // 0.3..1.0
    val accentOverrideArgb: Long? = null,
    val defaultGridMode: GridViewMode = GridViewMode.GRID_3,
    val reduceMotion: Boolean = false,
    val defaultViewerFill: Boolean = false, // false = Fit, true = Fill
    val hapticsEnabled: Boolean = true,
    val gallerySortKey: VaultSortKey = VaultSortKey.NEWEST,
    val galleryPinchColumns: Int = 3,
    // Import & Storage
    val defaultDestinationAlbumId: Long = -1L, // -1 = Unsorted
    val autoPromptRemoveOriginals: Boolean = true,
    val skipDuplicates: Boolean = true,
    val stripLocationOnImport: Boolean = false,
    val autoThumbnailQuality: Boolean = true,
    val thumbnailQualityTier: ThumbnailQualityTier = ThumbnailQualityTier.HIGH,
    // Playback
    val defaultPlaybackSpeed: Float = 1.0f,
    val resumePlayback: Boolean = true,
    val loopVideo: Boolean = false,
    val gestureBrightnessVolume: Boolean = true,
    val hardwareDecoding: Boolean = true,
    // Search
    val smartTagsEnabled: Boolean = true,
    val recentSearches: List<String> = emptyList(),
    // First-use tips
    val tipGallerySeen: Boolean = false,
    val tipViewerActionsSeen: Boolean = false
) {
    val effectiveThumbQuality: Int
        get() = if (autoThumbnailQuality) 92 else thumbnailQualityTier.webpQuality

    val effectiveMaxThumbTierPx: Int
        get() = if (autoThumbnailQuality) 1536 else thumbnailQualityTier.maxTierPx
}

class VaultPreferences(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val HIDE_UNINSTALL_WARNING = booleanPreferencesKey("hide_uninstall_warning")
        val VAULT_NAME = stringPreferencesKey("vault_name")
        val VAULT_HANDLE = stringPreferencesKey("vault_handle")
        val PROFILE_HEADER_MEDIA_ID = longPreferencesKey("profile_header_media_id")

        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val PIN_LENGTH = intPreferencesKey("pin_length")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val PIN_KEYPAD_LAYOUT_ENC = stringPreferencesKey("pin_keypad_layout_enc")
        val AUTO_LOCK_DELAY = longPreferencesKey("auto_lock_delay")
        val FLAG_SECURE = booleanPreferencesKey("flag_secure")
        val DISGUISE_MODE = stringPreferencesKey("disguise_mode")
        val ENCRYPT_FILES = booleanPreferencesKey("encrypt_files")
        val SHIELD_STORAGE = booleanPreferencesKey("shield_storage_enabled")
        val SECURE_DELETE = booleanPreferencesKey("secure_delete_enabled")
        val SECURE_CACHE = booleanPreferencesKey("secure_cache")
        val DEVICE_WARNING_DISMISSED = booleanPreferencesKey("device_warning_dismissed")
        val RECOVERY_QUESTION = stringPreferencesKey("recovery_question")
        val RECOVERY_ANSWER_HASH = stringPreferencesKey("recovery_answer_hash")
        val RECOVERY_ANSWER_SALT = stringPreferencesKey("recovery_answer_salt")
        val FAILED_ATTEMPTS = intPreferencesKey("failed_attempts")
        val LOCKOUT_UNTIL = longPreferencesKey("lockout_until")

        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ADAPTIVE_COLOR = stringPreferencesKey("adaptive_color")
        val BACKGROUND_MODE = stringPreferencesKey("background_mode")
        val CUSTOM_BG_PATH = stringPreferencesKey("custom_bg_path")
        val BG_BLUR = floatPreferencesKey("bg_blur")
        val BG_DIM = floatPreferencesKey("bg_dim")
        val BG_PARALLAX = booleanPreferencesKey("bg_parallax")
        val GLASS_INTENSITY = floatPreferencesKey("glass_intensity")
        val ACCENT_OVERRIDE = longPreferencesKey("accent_override")
        val DEFAULT_GRID_MODE = stringPreferencesKey("default_grid_mode")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val DEFAULT_VIEWER_FILL = booleanPreferencesKey("default_viewer_fill")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val GALLERY_SORT_KEY = stringPreferencesKey("gallery_sort_key")
        val GALLERY_PINCH_COLUMNS = intPreferencesKey("gallery_pinch_columns")

        val DEFAULT_DEST_ALBUM = longPreferencesKey("default_dest_album")
        val AUTO_PROMPT_DELETE = booleanPreferencesKey("auto_prompt_delete")
        val SKIP_DUPLICATES = booleanPreferencesKey("skip_duplicates")
        val STRIP_LOCATION = booleanPreferencesKey("strip_location")
        val AUTO_THUMB_QUALITY = booleanPreferencesKey("auto_thumb_quality")
        val THUMB_QUALITY_TIER = stringPreferencesKey("thumb_quality_tier")

        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val RESUME_PLAYBACK = booleanPreferencesKey("resume_playback")
        val LOOP_VIDEO = booleanPreferencesKey("loop_video")
        val GESTURE_BV = booleanPreferencesKey("gesture_bv")
        val HARDWARE_DEC = booleanPreferencesKey("hardware_dec")
        val SMART_TAGS = booleanPreferencesKey("smart_tags")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches_json")
        val THUMB_Q92_MIGRATED = booleanPreferencesKey("thumb_q92_migrated_v7")
        val TIP_GALLERY_SEEN = booleanPreferencesKey("tip_gallery_seen_v10")
        val TIP_VIEWER_ACTIONS_SEEN = booleanPreferencesKey("tip_viewer_actions_seen_v9")
    }

    val settingsFlow: Flow<VaultSettings> = context.umbraDataStore.data.map { p ->
        val recentList = p[Keys.RECENT_SEARCHES]?.let { raw ->
            runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull()
        } ?: emptyList()

        VaultSettings(
            onboardingCompleted = p[Keys.ONBOARDING_DONE] ?: false,
            hideUninstallWarning = p[Keys.HIDE_UNINSTALL_WARNING] ?: false,
            vaultName = p[Keys.VAULT_NAME] ?: "My Vault",
            vaultHandle = p[Keys.VAULT_HANDLE] ?: "@local",
            profileHeaderMediaId = p[Keys.PROFILE_HEADER_MEDIA_ID] ?: -1L,
            pinEnabled = p[Keys.PIN_ENABLED] ?: false,
            pinLength = p[Keys.PIN_LENGTH] ?: 4,
            pinHash = p[Keys.PIN_HASH] ?: "",
            pinSalt = p[Keys.PIN_SALT] ?: "",
            pinKeypadLayoutEnc = p[Keys.PIN_KEYPAD_LAYOUT_ENC] ?: "",
            autoLockDelayMs = p[Keys.AUTO_LOCK_DELAY] ?: 0L,
            flagSecure = p[Keys.FLAG_SECURE] ?: true,
            disguiseMode = p[Keys.DISGUISE_MODE]?.let { runCatching { DisguiseMode.valueOf(it) }.getOrNull() } ?: DisguiseMode.NONE,
            encryptFilesAtRest = p[Keys.ENCRYPT_FILES] ?: false,
            shieldStorageEnabled = p[Keys.SHIELD_STORAGE] ?: true,
            secureDeleteEnabled = p[Keys.SECURE_DELETE] ?: true,
            secureCache = p[Keys.SECURE_CACHE] ?: true,
            deviceWarningDismissed = p[Keys.DEVICE_WARNING_DISMISSED] ?: false,
            recoveryQuestion = p[Keys.RECOVERY_QUESTION] ?: "",
            recoveryAnswerHash = p[Keys.RECOVERY_ANSWER_HASH] ?: "",
            recoveryAnswerSalt = p[Keys.RECOVERY_ANSWER_SALT] ?: "",
            failedAttempts = p[Keys.FAILED_ATTEMPTS] ?: 0,
            lockoutUntilMs = p[Keys.LOCKOUT_UNTIL] ?: 0L,
            themeMode = p[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
            adaptiveColorMode = p[Keys.ADAPTIVE_COLOR]?.let { runCatching { AdaptiveColorMode.valueOf(it) }.getOrNull() } ?: AdaptiveColorMode.ON,
            backgroundMode = p[Keys.BACKGROUND_MODE]?.let { runCatching { BackgroundMode.valueOf(it) }.getOrNull() } ?: BackgroundMode.SOLID_VOID,
            customBackgroundPath = p[Keys.CUSTOM_BG_PATH] ?: "",
            backgroundBlur = p[Keys.BG_BLUR] ?: 24f,
            backgroundDim = p[Keys.BG_DIM] ?: 55f,
            backgroundParallax = p[Keys.BG_PARALLAX] ?: true,
            glassIntensity = p[Keys.GLASS_INTENSITY] ?: 0.72f,
            accentOverrideArgb = p[Keys.ACCENT_OVERRIDE],
            defaultGridMode = p[Keys.DEFAULT_GRID_MODE]?.let { runCatching { GridViewMode.valueOf(it) }.getOrNull() } ?: GridViewMode.GRID_3,
            reduceMotion = p[Keys.REDUCE_MOTION] ?: false,
            defaultViewerFill = p[Keys.DEFAULT_VIEWER_FILL] ?: false,
            hapticsEnabled = p[Keys.HAPTICS_ENABLED] ?: true,
            gallerySortKey = p[Keys.GALLERY_SORT_KEY]?.let { runCatching { com.example.data.vault.VaultSortKey.valueOf(it) }.getOrNull() }
                ?: com.example.data.vault.VaultSortKey.NEWEST,
            galleryPinchColumns = (p[Keys.GALLERY_PINCH_COLUMNS] ?: 3).coerceIn(2, 6),
            defaultDestinationAlbumId = p[Keys.DEFAULT_DEST_ALBUM] ?: -1L,
            autoPromptRemoveOriginals = p[Keys.AUTO_PROMPT_DELETE] ?: true,
            skipDuplicates = p[Keys.SKIP_DUPLICATES] ?: true,
            stripLocationOnImport = p[Keys.STRIP_LOCATION] ?: false,
            autoThumbnailQuality = p[Keys.AUTO_THUMB_QUALITY] ?: true,
            thumbnailQualityTier = p[Keys.THUMB_QUALITY_TIER]?.let {
                runCatching { ThumbnailQualityTier.valueOf(it) }.getOrNull()
            } ?: ThumbnailQualityTier.HIGH,
            defaultPlaybackSpeed = p[Keys.DEFAULT_SPEED] ?: 1.0f,
            resumePlayback = p[Keys.RESUME_PLAYBACK] ?: true,
            loopVideo = p[Keys.LOOP_VIDEO] ?: false,
            gestureBrightnessVolume = p[Keys.GESTURE_BV] ?: true,
            hardwareDecoding = p[Keys.HARDWARE_DEC] ?: true,
            smartTagsEnabled = p[Keys.SMART_TAGS] ?: true,
            recentSearches = recentList,
            tipGallerySeen = p[Keys.TIP_GALLERY_SEEN] ?: false,
            tipViewerActionsSeen = p[Keys.TIP_VIEWER_ACTIONS_SEEN] ?: false
        )
    }

    suspend fun getSnapshot(): VaultSettings = settingsFlow.first()

    suspend fun setOnboardingCompleted(done: Boolean) = edit { it[Keys.ONBOARDING_DONE] = done }
    suspend fun setHideUninstallWarning(hide: Boolean) = edit { it[Keys.HIDE_UNINSTALL_WARNING] = hide }
    suspend fun setVaultProfile(name: String, handle: String) = edit {
        it[Keys.VAULT_NAME] = name
        it[Keys.VAULT_HANDLE] = handle
    }
    suspend fun setProfileHeaderMediaId(id: Long) = edit { it[Keys.PROFILE_HEADER_MEDIA_ID] = id }

    suspend fun setPinConfig(
        enabled: Boolean,
        length: Int,
        hash: String,
        salt: String,
        encryptedKeypadLayout: String
    ) = edit {
        it[Keys.PIN_ENABLED] = enabled
        it[Keys.PIN_LENGTH] = length
        it[Keys.PIN_HASH] = hash
        it[Keys.PIN_SALT] = salt
        it[Keys.PIN_KEYPAD_LAYOUT_ENC] = encryptedKeypadLayout
        it[Keys.FAILED_ATTEMPTS] = 0
        it[Keys.LOCKOUT_UNTIL] = 0L
    }

    suspend fun disablePin() = edit {
        it[Keys.PIN_ENABLED] = false
        it[Keys.PIN_HASH] = ""
        it[Keys.PIN_SALT] = ""
        it[Keys.PIN_KEYPAD_LAYOUT_ENC] = ""
        it[Keys.FAILED_ATTEMPTS] = 0
        it[Keys.LOCKOUT_UNTIL] = 0L
    }

    suspend fun setAutoLockDelayMs(delayMs: Long) = edit { it[Keys.AUTO_LOCK_DELAY] = delayMs }
    suspend fun setFlagSecure(enabled: Boolean) = edit { it[Keys.FLAG_SECURE] = enabled }
    suspend fun setDisguiseMode(mode: DisguiseMode) = edit { it[Keys.DISGUISE_MODE] = mode.name }
    suspend fun setEncryptFilesAtRest(enabled: Boolean) = edit { it[Keys.ENCRYPT_FILES] = enabled }
    suspend fun setShieldStorageEnabled(enabled: Boolean) = edit { it[Keys.SHIELD_STORAGE] = enabled }
    suspend fun setSecureDeleteEnabled(enabled: Boolean) = edit { it[Keys.SECURE_DELETE] = enabled }
    suspend fun setSecureCache(enabled: Boolean) = edit { it[Keys.SECURE_CACHE] = enabled }
    suspend fun setDeviceWarningDismissed(dismissed: Boolean) = edit { it[Keys.DEVICE_WARNING_DISMISSED] = dismissed }

    suspend fun setRecoveryQuestion(question: String, answerHash: String, answerSalt: String) = edit {
        it[Keys.RECOVERY_QUESTION] = question
        it[Keys.RECOVERY_ANSWER_HASH] = answerHash
        it[Keys.RECOVERY_ANSWER_SALT] = answerSalt
    }

    suspend fun recordFailedAttempt(attempts: Int, lockoutUntilMs: Long) = edit {
        it[Keys.FAILED_ATTEMPTS] = attempts
        it[Keys.LOCKOUT_UNTIL] = lockoutUntilMs
    }

    suspend fun resetFailedAttempts() = edit {
        it[Keys.FAILED_ATTEMPTS] = 0
        it[Keys.LOCKOUT_UNTIL] = 0L
    }

    suspend fun setThemeMode(mode: ThemeMode) = edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun setAdaptiveColorMode(mode: AdaptiveColorMode) = edit { it[Keys.ADAPTIVE_COLOR] = mode.name }
    suspend fun setBackgroundMode(mode: BackgroundMode) = edit { it[Keys.BACKGROUND_MODE] = mode.name }
    suspend fun setCustomBackgroundPath(path: String) = edit { it[Keys.CUSTOM_BG_PATH] = path }
    suspend fun setBackgroundBlur(blur: Float) = edit { it[Keys.BG_BLUR] = blur.coerceIn(0f, 100f) }
    suspend fun setBackgroundDim(dim: Float) = edit { it[Keys.BG_DIM] = dim.coerceIn(0f, 80f) }
    suspend fun setBackgroundParallax(enabled: Boolean) = edit { it[Keys.BG_PARALLAX] = enabled }
    suspend fun setGlassIntensity(intensity: Float) = edit { it[Keys.GLASS_INTENSITY] = intensity.coerceIn(0.25f, 1.0f) }
    suspend fun setAccentOverride(argb: Long?) = edit {
        if (argb == null) it.remove(Keys.ACCENT_OVERRIDE) else it[Keys.ACCENT_OVERRIDE] = argb
    }
    suspend fun setDefaultGridMode(mode: GridViewMode) = edit { it[Keys.DEFAULT_GRID_MODE] = mode.name }
    suspend fun setReduceMotion(enabled: Boolean) = edit { it[Keys.REDUCE_MOTION] = enabled }
    suspend fun setDefaultViewerFill(fill: Boolean) = edit { it[Keys.DEFAULT_VIEWER_FILL] = fill }
    suspend fun setHapticsEnabled(enabled: Boolean) = edit { it[Keys.HAPTICS_ENABLED] = enabled }
    suspend fun setGallerySortKey(sortKey: com.example.data.vault.VaultSortKey) = edit { it[Keys.GALLERY_SORT_KEY] = sortKey.name }
    suspend fun setGalleryPinchColumns(cols: Int) = edit { it[Keys.GALLERY_PINCH_COLUMNS] = cols.coerceIn(2, 6) }

    suspend fun setDefaultDestinationAlbumId(albumId: Long) = edit { it[Keys.DEFAULT_DEST_ALBUM] = albumId }
    suspend fun setAutoPromptRemoveOriginals(enabled: Boolean) = edit { it[Keys.AUTO_PROMPT_DELETE] = enabled }
    suspend fun setSkipDuplicates(enabled: Boolean) = edit { it[Keys.SKIP_DUPLICATES] = enabled }
    suspend fun setStripLocationOnImport(enabled: Boolean) = edit { it[Keys.STRIP_LOCATION] = enabled }
    suspend fun setAutoThumbnailQuality(auto: Boolean) = edit { it[Keys.AUTO_THUMB_QUALITY] = auto }
    suspend fun setThumbnailQualityTier(tier: ThumbnailQualityTier) = edit { it[Keys.THUMB_QUALITY_TIER] = tier.name }

    suspend fun setDefaultPlaybackSpeed(speed: Float) = edit { it[Keys.DEFAULT_SPEED] = speed }
    suspend fun setResumePlayback(enabled: Boolean) = edit { it[Keys.RESUME_PLAYBACK] = enabled }
    suspend fun setLoopVideo(enabled: Boolean) = edit { it[Keys.LOOP_VIDEO] = enabled }
    suspend fun setGestureBrightnessVolume(enabled: Boolean) = edit { it[Keys.GESTURE_BV] = enabled }
    suspend fun setHardwareDecoding(enabled: Boolean) = edit { it[Keys.HARDWARE_DEC] = enabled }
    suspend fun setSmartTagsEnabled(enabled: Boolean) = edit { it[Keys.SMART_TAGS] = enabled }

    suspend fun addRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        edit { p ->
            val existing = p[Keys.RECENT_SEARCHES]?.let { raw ->
                runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull()
            } ?: emptyList()
            val updated = (listOf(clean) + existing.filterNot { it.equals(clean, ignoreCase = true) }).take(6)
            p[Keys.RECENT_SEARCHES] = json.encodeToString(updated)
        }
    }

    suspend fun clearRecentSearches() = edit { it[Keys.RECENT_SEARCHES] = "[]" }

    suspend fun isThumbQ92Migrated(): Boolean {
        return context.umbraDataStore.data.map { it[Keys.THUMB_Q92_MIGRATED] ?: false }.first()
    }

    suspend fun markThumbQ92Migrated() = edit { it[Keys.THUMB_Q92_MIGRATED] = true }

    suspend fun markGalleryTipSeen() = edit { it[Keys.TIP_GALLERY_SEEN] = true }
    suspend fun markViewerActionsTipSeen() = edit { it[Keys.TIP_VIEWER_ACTIONS_SEEN] = true }
    suspend fun resetFirstUseTips() = edit {
        it[Keys.TIP_GALLERY_SEEN] = false
        it[Keys.TIP_VIEWER_ACTIONS_SEEN] = false
    }

    suspend fun resetAllPreferences() {
        context.umbraDataStore.edit { it.clear() }
    }

    private suspend inline fun edit(crossinline block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.umbraDataStore.edit { block(it) }
    }
}
