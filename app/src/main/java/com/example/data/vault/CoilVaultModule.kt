package com.example.data.vault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.key.Keyer
import coil.memory.MemoryCache
import coil.request.Options
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.prefs.VaultPreferences
import kotlinx.coroutines.flow.first
import okio.buffer
import okio.source
import java.io.File

data class VaultThumbKey(
    val item: MediaItem,
    val targetTierPx: Int = 384,
    val version: Int = 0,
    val forceFullTier: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VaultThumbKey) return false
        return item.uuid == other.item.uuid &&
            item.encrypted == other.item.encrypted &&
            item.storageMode == other.item.storageMode &&
            item.physicalName == other.item.physicalName &&
            targetTierPx == other.targetTierPx &&
            version == other.version &&
            forceFullTier == other.forceFullTier
    }

    override fun hashCode(): Int {
        var result = item.uuid.hashCode()
        result = 31 * result + item.encrypted.hashCode()
        result = 31 * result + item.storageMode
        result = 31 * result + item.physicalName.hashCode()
        result = 31 * result + targetTierPx
        result = 31 * result + version
        result = 31 * result + forceFullTier.hashCode()
        return result
    }
}

data class VaultMediaKey(
    val item: MediaItem,
    val version: Int = 0
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VaultMediaKey) return false
        return item.uuid == other.item.uuid &&
            item.encrypted == other.item.encrypted &&
            item.storageMode == other.item.storageMode &&
            item.physicalName == other.item.physicalName &&
            version == other.version
    }

    override fun hashCode(): Int {
        var result = item.uuid.hashCode()
        result = 31 * result + item.encrypted.hashCode()
        result = 31 * result + item.storageMode
        result = 31 * result + item.physicalName.hashCode()
        result = 31 * result + version
        return result
    }
}

class VaultThumbKeyer : Keyer<VaultThumbKey> {
    override fun key(data: VaultThumbKey, options: Options): String {
        return "thumb_v4_${VaultStorageManager.THUMB_SCHEMA}_${data.item.uuid}_m${data.item.storageMode}_p${data.item.physicalName.take(8)}_t${data.targetTierPx}_v${data.version}_enc${data.item.encrypted}_f${data.forceFullTier}"
    }
}

class VaultMediaKeyer : Keyer<VaultMediaKey> {
    override fun key(data: VaultMediaKey, options: Options): String {
        return "media_v4_${data.item.uuid}_m${data.item.storageMode}_p${data.item.physicalName.take(8)}_v${data.version}_enc${data.item.encrypted}"
    }
}

class UmbraVaultFetcherFactory(
    private val context: Context,
    private val storage: VaultStorageManager,
    private val prefs: VaultPreferences
) : Fetcher.Factory<Any> {
    override fun create(data: Any, options: Options, imageLoader: ImageLoader): Fetcher? {
        return when (data) {
            is VaultThumbKey -> ThumbFetcher(context, storage, prefs, data)
            is VaultMediaKey -> FullMediaFetcher(context, storage, data.item)
            else -> null
        }
    }

    private class ThumbFetcher(
        private val context: Context,
        private val storage: VaultStorageManager,
        private val prefs: VaultPreferences,
        private val key: VaultThumbKey
    ) : Fetcher {
        override suspend fun fetch(): FetchResult? {
            val snap = prefs.settingsFlow.first()
            val maxTier = if (key.forceFullTier) 1536 else snap.effectiveMaxThumbTierPx
            val effectiveTier = storage.pickTierPx(key.targetTierPx, maxTier)
            val encryptThumb = snap.encryptFilesAtRest || snap.secureCache
            val webpQuality = if (key.forceFullTier) maxOf(snap.effectiveThumbQuality, 92) else snap.effectiveThumbQuality

            val result = storage.getOrBuildTierThumb(
                item = key.item,
                requestedTierPx = effectiveTier,
                encryptThumb = encryptThumb,
                webpQuality = webpQuality
            ) ?: return null

            val (file, encrypted, actualTier) = result
            val mime = if (file.name.endsWith(".jpg", ignoreCase = true)) "image/jpeg" else "image/webp"
            val stream = storage.openThumbStream(file, encrypted, key.item.uuid, actualTier)
            return SourceResult(
                source = coil.decode.ImageSource(stream.source().buffer(), context),
                mimeType = mime,
                dataSource = DataSource.DISK
            )
        }
    }

    private class FullMediaFetcher(
        private val context: Context,
        private val storage: VaultStorageManager,
        private val item: MediaItem
    ) : Fetcher {
        override suspend fun fetch(): FetchResult? {
            if (!storage.mediaExists(item)) return null

            if (item.type == MediaType.VIDEO) {
                val thumb = storage.loadThumbnailBitmap(item.uuid)
                if (thumb != null) {
                    return DrawableResult(
                        drawable = BitmapDrawable(context.resources, thumb),
                        isSampled = true,
                        dataSource = DataSource.DISK
                    )
                }
            }

            val stream = storage.fileAccess.openInputStream(item)
            return SourceResult(
                source = coil.decode.ImageSource(stream.source().buffer(), context),
                mimeType = item.mime,
                dataSource = DataSource.DISK
            )
        }
    }
}

fun buildUmbraImageLoader(
    context: Context,
    storage: VaultStorageManager,
    prefs: VaultPreferences
): ImageLoader {
    return ImageLoader.Builder(context)
        .bitmapConfig(Bitmap.Config.ARGB_8888)
        .allowRgb565(false)
        .memoryCache {
            MemoryCache.Builder(context)
                .maxSizePercent(0.25)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(File(context.cacheDir, "coil_image_cache"))
                .maxSizeBytes(128L * 1024L * 1024L)
                .build()
        }
        .components {
            add(VaultThumbKeyer())
            add(VaultMediaKeyer())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                add(ImageDecoderDecoder.Factory())
            } else {
                add(GifDecoder.Factory())
            }
            add(VideoFrameDecoder.Factory())
            add(UmbraVaultFetcherFactory(context, storage, prefs))
        }
        .crossfade(100)
        .build()
}
