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
import com.example.data.security.CryptoManager
import kotlinx.coroutines.flow.first
import okio.buffer
import okio.source
import java.io.ByteArrayInputStream
import java.io.File

data class VaultThumbKey(
    val item: MediaItem,
    val targetTierPx: Int = 384,
    val version: Int = 0
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VaultThumbKey) return false
        return item.uuid == other.item.uuid &&
            item.encrypted == other.item.encrypted &&
            targetTierPx == other.targetTierPx &&
            version == other.version
    }

    override fun hashCode(): Int {
        var result = item.uuid.hashCode()
        result = 31 * result + item.encrypted.hashCode()
        result = 31 * result + targetTierPx
        result = 31 * result + version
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
            version == other.version
    }

    override fun hashCode(): Int {
        var result = item.uuid.hashCode()
        result = 31 * result + item.encrypted.hashCode()
        result = 31 * result + version
        return result
    }
}

class VaultThumbKeyer : Keyer<VaultThumbKey> {
    override fun key(data: VaultThumbKey, options: Options): String {
        return "thumb_v2_${data.item.uuid}_t${data.targetTierPx}_v${data.version}_enc${data.item.encrypted}"
    }
}

class VaultMediaKeyer : Keyer<VaultMediaKey> {
    override fun key(data: VaultMediaKey, options: Options): String {
        return "media_${data.item.uuid}_v${data.version}_enc${data.item.encrypted}"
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
            val maxTier = snap.effectiveMaxThumbTierPx
            val effectiveTier = storage.pickTierPx(key.targetTierPx, maxTier)
            val encryptThumb = snap.encryptFilesAtRest || snap.secureCache
            val webpQuality = snap.effectiveThumbQuality

            val result = storage.getOrBuildTierThumb(
                item = key.item,
                requestedTierPx = effectiveTier,
                encryptThumb = encryptThumb,
                webpQuality = webpQuality
            ) ?: return null

            val (file, encrypted) = result
            val mime = if (file.extension == "jpg") "image/jpeg" else "image/webp"
            return if (encrypted) {
                val decrypted = CryptoManager.decryptBytes(file.readBytes())
                SourceResult(
                    source = coil.decode.ImageSource(ByteArrayInputStream(decrypted).source().buffer(), context),
                    mimeType = mime,
                    dataSource = DataSource.DISK
                )
            } else {
                SourceResult(
                    source = coil.decode.ImageSource(file.inputStream().source().buffer(), context),
                    mimeType = mime,
                    dataSource = DataSource.DISK
                )
            }
        }
    }

    private class FullMediaFetcher(
        private val context: Context,
        private val storage: VaultStorageManager,
        private val item: MediaItem
    ) : Fetcher {
        override suspend fun fetch(): FetchResult? {
            val file = storage.mediaFileFor(item)
            if (!file.exists()) return null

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

            if (!item.encrypted) {
                return SourceResult(
                    source = coil.decode.ImageSource(file.inputStream().source().buffer(), context),
                    mimeType = item.mime,
                    dataSource = DataSource.DISK
                )
            }

            val stream = CryptoManager.openDecryptedInputStream(file)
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
