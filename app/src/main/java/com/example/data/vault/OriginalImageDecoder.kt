package com.example.data.vault

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.opengl.GLES20
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.example.BuildConfig
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.db.StorageMode
import com.example.data.security.CryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Reference-counted bounded cache holding at most [MAX_STAGE2_BITMAPS] full screen-fit bitmaps
 * across Viewer, Compare, Preview, Slideshow, and Editor.
 */
object ActiveBitmapPool {
    private const val MAX_STAGE2_BITMAPS = 3

    class PooledBitmap internal constructor(
        val key: String,
        val bitmap: Bitmap,
        val orientedWidth: Int,
        val orientedHeight: Int
    ) {
        internal var refCount: Int = 1
        internal var evicted: Boolean = false
    }

    private val lock = Any()
    private val cache = object : LinkedHashMap<String, PooledBitmap>(8, 0.75f, true) {}

    fun acquireCached(key: String): PooledBitmap? = synchronized(lock) {
        val existing = cache[key] ?: return null
        if (existing.bitmap.isRecycled) {
            cache.remove(key)
            return null
        }
        existing.refCount += 1
        existing
    }

    fun putAndAcquire(key: String, bitmap: Bitmap, orientedW: Int, orientedH: Int): PooledBitmap = synchronized(lock) {
        cache[key]?.let { prev ->
            if (!prev.bitmap.isRecycled && prev.bitmap === bitmap) {
                prev.refCount += 1
                return prev
            }
            prev.evicted = true
            cache.remove(key)
            if (prev.refCount <= 0 && !prev.bitmap.isRecycled) {
                prev.bitmap.recycle()
            }
        }
        val entry = PooledBitmap(key, bitmap, orientedW, orientedH)
        cache[key] = entry
        while (cache.size > MAX_STAGE2_BITMAPS) {
            val eldestKey = cache.keys.firstOrNull() ?: break
            if (eldestKey == key) break
            val eldest = cache.remove(eldestKey)
            if (eldest != null) {
                eldest.evicted = true
                if (eldest.refCount <= 0 && !eldest.bitmap.isRecycled) {
                    eldest.bitmap.recycle()
                }
            }
        }
        entry
    }

    fun release(entry: PooledBitmap?) {
        if (entry == null) return
        synchronized(lock) {
            entry.refCount = (entry.refCount - 1).coerceAtLeast(0)
            if (entry.evicted && entry.refCount == 0 && !entry.bitmap.isRecycled) {
                entry.bitmap.recycle()
            }
        }
    }

    fun clearAll() = synchronized(lock) {
        val values = cache.values.toList()
        cache.clear()
        values.forEach {
            it.evicted = true
            if (it.refCount == 0 && !it.bitmap.isRecycled) {
                it.bitmap.recycle()
            }
        }
    }
}

class OriginalImageSession(
    val orientedWidth: Int,
    val orientedHeight: Int,
    val rawWidth: Int,
    val rawHeight: Int,
    val exifOrientation: Int,
    private val regionDecoder: BitmapRegionDecoder?,
    private val proxyFd: ParcelFileDescriptor?,
    private val tempFile: File?,
    private val fileAccess: VaultFileAccess? = null
) {
    fun decodeRegionTile(
        u0: Float,
        v0: Float,
        u1: Float,
        v1: Float,
        sampleSize: Int
    ): Bitmap? {
        val decoder = regionDecoder ?: return null
        val rect = mapDisplayedUvToRawRect(u0, v0, u1, v1, rawWidth, rawHeight, exifOrientation)
        if (rect.width() <= 1 || rect.height() <= 1) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize.coerceAtLeast(1)
            inPreferredConfig = Bitmap.Config.ARGB_8888
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                inPreferredColorSpace = null
            }
        }
        val rawCrop = runCatching {
            synchronized(decoder) {
                decoder.decodeRegion(rect, opts)
            }
        }.getOrNull() ?: return null
        return OriginalImageDecoder.rotateBitmapByExif(rawCrop, exifOrientation)
    }

    fun close() {
        runCatching { regionDecoder?.recycle() }
        runCatching { proxyFd?.close() }
        tempFile?.let { f ->
            fileAccess?.secureDeleteFile(f, true) ?: f.delete()
        }
    }
}

object OriginalImageDecoder {
    private const val TAG = "UmbraQuality"
    private const val IN_MEMORY_DECRYPT_LIMIT = 96L * 1024L * 1024L
    private const val FALLBACK_MAX_TEXTURE = 4096

    @OptIn(ExperimentalCoroutinesApi::class)
    private val decodeDispatcher = Dispatchers.IO.limitedParallelism(2)

    private var cachedMaxTexture: Int? = null

    fun maxTextureSize(): Int {
        cachedMaxTexture?.let { return it }
        val maxSize = IntArray(1)
        runCatching {
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxSize, 0)
        }
        val resolved = maxSize[0].takeIf { it in 2048..16384 } ?: FALLBACK_MAX_TEXTURE
        cachedMaxTexture = resolved
        return resolved
    }

    fun debugLogStage(stage: Int, item: MediaItem, surface: String, details: String = "") {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "[$surface] stage=$stage item=${item.uuid} mode=${item.storageMode} $details")
        }
    }

    fun isAnimatedOrVector(item: MediaItem): Boolean {
        val ext = item.extension.lowercase()
        return ext == "gif" || ext == "svg" || item.mime.equals("image/gif", ignoreCase = true) ||
            item.mime.equals("image/svg+xml", ignoreCase = true)
    }

    /**
     * Stage 2: Exact target-size decode via [VaultFileAccess].
     * - For PLAIN and SHIELD: decodes directly via [VaultFileAccess.openProxyFd] (zero plaintext temp files,
     *   zero whole-file ByteArray loads), with stream fallback if proxy FDs are unavailable.
     * - For AES: keeps the unchanged encrypted decode path (<=96MB ByteArray, else opaque temp file deleted securely).
     */
    suspend fun decodeStage2ScreenFit(
        context: Context,
        storage: VaultStorageManager,
        item: MediaItem,
        thumbVersion: Int,
        targetBoxWidthPx: Int,
        targetBoxHeightPx: Int,
        allowHardware: Boolean = true,
        surface: String = "Viewer"
    ): ActiveBitmapPool.PooledBitmap? = withContext(decodeDispatcher) {
        if (item.type != MediaType.IMAGE || isAnimatedOrVector(item)) return@withContext null
        val access = storage.fileAccess
        if (!access.exists(item)) return@withContext null

        val boxW = targetBoxWidthPx.coerceAtLeast(64)
        val boxH = targetBoxHeightPx.coerceAtLeast(64)
        val poolKey = "${item.uuid}_m${item.storageMode}_v${thumbVersion}_${boxW}x${boxH}_hw${allowHardware}"
        ActiveBitmapPool.acquireCached(poolKey)?.let { cached ->
            debugLogStage(2, item, surface, "cacheHit ${cached.bitmap.width}x${cached.bitmap.height}")
            return@withContext cached
        }

        val maxTex = maxTextureSize()
        val mode = access.effectiveStorageMode(item)
        if (mode == StorageMode.AES) {
            return@withContext decodeStage2Aes(access, item, poolKey, boxW, boxH, maxTex, allowHardware, surface)
        }

        var decodedBitmap: Bitmap? = null
        var orientedW = item.width
        var orientedH = item.height

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            decodedBitmap = runCatching {
                val src = ImageDecoder.createSource {
                    val pfd = access.openProxyFd(item) ?: throw IOException("Proxy FD unavailable")
                    AssetFileDescriptor(pfd, 0, AssetFileDescriptor.UNKNOWN_LENGTH)
                }
                ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                    val ow = info.size.width.coerceAtLeast(1)
                    val oh = info.size.height.coerceAtLeast(1)
                    orientedW = ow
                    orientedH = oh
                    if (ow > boxW || oh > boxH || ow > maxTex || oh > maxTex) {
                        val fitRatio = min(
                            min(boxW.toFloat() / ow, boxH.toFloat() / oh),
                            min(maxTex.toFloat() / ow, maxTex.toFloat() / oh)
                        )
                        val dstW = (ow * fitRatio).roundToInt().coerceIn(1, maxTex)
                        val dstH = (oh * fitRatio).roundToInt().coerceIn(1, maxTex)
                        decoder.setTargetSize(dstW, dstH)
                    }
                    decoder.allocator = if (allowHardware) {
                        ImageDecoder.ALLOCATOR_HARDWARE
                    } else {
                        ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                }
            }.getOrNull()
        }

        if (decodedBitmap == null) {
            val exifOrient = runCatching {
                access.openProxyFd(item)?.use { pfd ->
                    ExifInterface(pfd.fileDescriptor)
                } ?: access.openInputStream(item).use { s ->
                    ExifInterface(s)
                }
            }.getOrNull()?.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            ) ?: ExifInterface.ORIENTATION_NORMAL

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            access.openProxyFd(item)?.use { pfd ->
                BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, bounds)
            } ?: access.openInputStream(item).use { s ->
                BitmapFactory.decodeStream(s, null, bounds)
            }

            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW > 0 && rawH > 0) {
                val swap = isSwappedOrientation(exifOrient)
                val ow = if (swap) rawH else rawW
                val oh = if (swap) rawW else rawH
                orientedW = ow
                orientedH = oh

                val targetRatio = if (ow <= boxW && oh <= boxH && ow <= maxTex && oh <= maxTex) {
                    1f
                } else {
                    min(
                        min(boxW.toFloat() / ow, boxH.toFloat() / oh),
                        min(maxTex.toFloat() / ow, maxTex.toFloat() / oh)
                    )
                }
                val dstW = (ow * targetRatio).roundToInt().coerceIn(1, maxTex)
                val dstH = (oh * targetRatio).roundToInt().coerceIn(1, maxTex)

                var sample = 1
                while ((ow / (sample * 2)) >= dstW * 2 && (oh / (sample * 2)) >= dstH * 2) {
                    sample *= 2
                }
                val decOpts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val rawBmp = access.openProxyFd(item)?.use { pfd ->
                    BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, decOpts)
                } ?: access.openInputStream(item).use { s ->
                    BitmapFactory.decodeStream(s, null, decOpts)
                }
                if (rawBmp != null) {
                    val rotated = rotateBitmapByExif(rawBmp, exifOrient)
                    decodedBitmap = if (rotated.width != dstW || rotated.height != dstH) {
                        Bitmap.createScaledBitmap(rotated, dstW, dstH, true).also {
                            if (it != rotated) rotated.recycle()
                        }
                    } else {
                        rotated
                    }
                }
            } else if (item.extension.lowercase() in VaultStorageManager.RAW_EXTENSIONS) {
                val rawThumb = runCatching {
                    val exif = access.openProxyFd(item)?.use { pfd ->
                        ExifInterface(pfd.fileDescriptor)
                    } ?: access.openInputStream(item).use { ExifInterface(it) }
                    exif.thumbnailBytes
                }.getOrNull()
                if (rawThumb != null) {
                    decodedBitmap = BitmapFactory.decodeByteArray(rawThumb, 0, rawThumb.size)
                    if (decodedBitmap != null) {
                        orientedW = decodedBitmap.width
                        orientedH = decodedBitmap.height
                    }
                }
            }
        }

        val finalBitmap = decodedBitmap ?: return@withContext null
        debugLogStage(
            2,
            item,
            surface,
            "decoded=${finalBitmap.width}x${finalBitmap.height} native=${orientedW}x${orientedH} cfg=${finalBitmap.config}"
        )
        ActiveBitmapPool.putAndAcquire(poolKey, finalBitmap, orientedW, orientedH)
    }

    private fun decodeStage2Aes(
        access: VaultFileAccess,
        item: MediaItem,
        poolKey: String,
        boxW: Int,
        boxH: Int,
        maxTex: Int,
        allowHardware: Boolean,
        surface: String
    ): ActiveBitmapPool.PooledBitmap? {
        val sourceFile = access.resolveExistingMediaFile(item) ?: return null
        var tempPlain: File? = null
        try {
            val plainSize = CryptoManager.readPlainSize(sourceFile)
            val plainBytes: ByteArray?
            val plainFile: File?
            if (plainSize <= IN_MEMORY_DECRYPT_LIMIT) {
                plainBytes = CryptoManager.decryptFileToBytes(sourceFile)
                plainFile = null
            } else {
                plainBytes = null
                plainFile = access.createOpaqueWorkTempFile("s2").also { tmp ->
                    tempPlain = tmp
                    CryptoManager.decryptFileToTempFile(sourceFile, tmp)
                }
            }

            var decodedBitmap: Bitmap? = null
            var orientedW = item.width
            var orientedH = item.height

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = if (plainBytes != null) {
                    ImageDecoder.createSource(ByteBuffer.wrap(plainBytes))
                } else {
                    ImageDecoder.createSource(plainFile!!)
                }
                decodedBitmap = runCatching {
                    ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                        val ow = info.size.width.coerceAtLeast(1)
                        val oh = info.size.height.coerceAtLeast(1)
                        orientedW = ow
                        orientedH = oh
                        if (ow > boxW || oh > boxH || ow > maxTex || oh > maxTex) {
                            val fitRatio = min(
                                min(boxW.toFloat() / ow, boxH.toFloat() / oh),
                                min(maxTex.toFloat() / ow, maxTex.toFloat() / oh)
                            )
                            val dstW = (ow * fitRatio).roundToInt().coerceIn(1, maxTex)
                            val dstH = (oh * fitRatio).roundToInt().coerceIn(1, maxTex)
                            decoder.setTargetSize(dstW, dstH)
                        }
                        decoder.allocator = if (allowHardware) {
                            ImageDecoder.ALLOCATOR_HARDWARE
                        } else {
                            ImageDecoder.ALLOCATOR_SOFTWARE
                        }
                    }
                }.getOrNull()
            }

            if (decodedBitmap == null) {
                val exifOrient = runCatching {
                    val exif = if (plainBytes != null) {
                        ExifInterface(ByteArrayInputStream(plainBytes))
                    } else {
                        ExifInterface(plainFile!!.absolutePath)
                    }
                    exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                if (plainBytes != null) {
                    BitmapFactory.decodeByteArray(plainBytes, 0, plainBytes.size, bounds)
                } else {
                    BitmapFactory.decodeFile(plainFile!!.absolutePath, bounds)
                }
                val rawW = bounds.outWidth
                val rawH = bounds.outHeight
                if (rawW > 0 && rawH > 0) {
                    val swap = isSwappedOrientation(exifOrient)
                    val ow = if (swap) rawH else rawW
                    val oh = if (swap) rawW else rawH
                    orientedW = ow
                    orientedH = oh

                    val targetRatio = if (ow <= boxW && oh <= boxH && ow <= maxTex && oh <= maxTex) {
                        1f
                    } else {
                        min(
                            min(boxW.toFloat() / ow, boxH.toFloat() / oh),
                            min(maxTex.toFloat() / ow, maxTex.toFloat() / oh)
                        )
                    }
                    val dstW = (ow * targetRatio).roundToInt().coerceIn(1, maxTex)
                    val dstH = (oh * targetRatio).roundToInt().coerceIn(1, maxTex)

                    var sample = 1
                    while ((ow / (sample * 2)) >= dstW * 2 && (oh / (sample * 2)) >= dstH * 2) {
                        sample *= 2
                    }
                    val decOpts = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val rawBmp = if (plainBytes != null) {
                        BitmapFactory.decodeByteArray(plainBytes, 0, plainBytes.size, decOpts)
                    } else {
                        BitmapFactory.decodeFile(plainFile!!.absolutePath, decOpts)
                    }
                    if (rawBmp != null) {
                        val rotated = rotateBitmapByExif(rawBmp, exifOrient)
                        decodedBitmap = if (rotated.width != dstW || rotated.height != dstH) {
                            Bitmap.createScaledBitmap(rotated, dstW, dstH, true).also {
                                if (it != rotated) rotated.recycle()
                            }
                        } else {
                            rotated
                        }
                    }
                }
            }

            val finalBitmap = decodedBitmap ?: return null
            debugLogStage(
                2,
                item,
                surface,
                "aes decoded=${finalBitmap.width}x${finalBitmap.height} native=${orientedW}x${orientedH}"
            )
            return ActiveBitmapPool.putAndAcquire(poolKey, finalBitmap, orientedW, orientedH)
        } finally {
            tempPlain?.let { access.secureDeleteFile(it, true) }
        }
    }

    /**
     * Opens a Stage 3 [OriginalImageSession] backed by [BitmapRegionDecoder] via [VaultFileAccess.openProxyFd]
     * for crisp 1:1 region tiles on zoom > 1.2x without loading whole files or writing plaintext temps.
     */
    suspend fun openRegionSession(
        context: Context,
        storage: VaultStorageManager,
        item: MediaItem
    ): OriginalImageSession? = withContext(decodeDispatcher) {
        if (item.type != MediaType.IMAGE || isAnimatedOrVector(item)) return@withContext null
        val access = storage.fileAccess
        if (!access.exists(item)) return@withContext null

        val mode = access.effectiveStorageMode(item)
        if (mode == StorageMode.AES) {
            return@withContext openRegionSessionAes(access, item)
        }

        var regionPfd: ParcelFileDescriptor? = null
        try {
            val exifOrient = runCatching {
                access.openProxyFd(item)?.use { pfd ->
                    ExifInterface(pfd.fileDescriptor)
                } ?: access.openInputStream(item).use { s ->
                    ExifInterface(s)
                }
            }.getOrNull()?.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            ) ?: ExifInterface.ORIENTATION_NORMAL

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            access.openProxyFd(item)?.use { pfd ->
                BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, bounds)
            } ?: access.openInputStream(item).use { s ->
                BitmapFactory.decodeStream(s, null, bounds)
            }
            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW <= 0 || rawH <= 0) return@withContext null

            regionPfd = access.openProxyFd(item)
            val decoder = runCatching {
                val pfd = regionPfd
                if (pfd != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        BitmapRegionDecoder.newInstance(pfd)
                    } else {
                        @Suppress("DEPRECATION")
                        BitmapRegionDecoder.newInstance(pfd.fileDescriptor, false)
                    }
                } else {
                    access.openInputStream(item).use { stream ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            BitmapRegionDecoder.newInstance(stream)
                        } else {
                            @Suppress("DEPRECATION")
                            BitmapRegionDecoder.newInstance(stream, false)
                        }
                    }
                }
            }.getOrNull()

            if (decoder == null) {
                runCatching { regionPfd?.close() }
                return@withContext null
            }

            val swap = isSwappedOrientation(exifOrient)
            OriginalImageSession(
                orientedWidth = if (swap) rawH else rawW,
                orientedHeight = if (swap) rawW else rawH,
                rawWidth = rawW,
                rawHeight = rawH,
                exifOrientation = exifOrient,
                regionDecoder = decoder,
                proxyFd = regionPfd,
                tempFile = null,
                fileAccess = access
            )
        } catch (_: Exception) {
            runCatching { regionPfd?.close() }
            null
        }
    }

    private fun openRegionSessionAes(access: VaultFileAccess, item: MediaItem): OriginalImageSession? {
        val sourceFile = access.resolveExistingMediaFile(item) ?: return null
        var tempPlain: File? = null
        try {
            val plainSize = CryptoManager.readPlainSize(sourceFile)
            val plainBytes: ByteArray?
            val plainFile: File?
            if (plainSize <= IN_MEMORY_DECRYPT_LIMIT) {
                plainBytes = CryptoManager.decryptFileToBytes(sourceFile)
                plainFile = null
            } else {
                plainBytes = null
                plainFile = access.createOpaqueWorkTempFile("s3").also { tmp ->
                    tempPlain = tmp
                    CryptoManager.decryptFileToTempFile(sourceFile, tmp)
                }
            }

            val exifOrient = runCatching {
                val exif = if (plainBytes != null) {
                    ExifInterface(ByteArrayInputStream(plainBytes))
                } else {
                    ExifInterface(plainFile!!.absolutePath)
                }
                exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (plainBytes != null) {
                BitmapFactory.decodeByteArray(plainBytes, 0, plainBytes.size, bounds)
            } else {
                BitmapFactory.decodeFile(plainFile!!.absolutePath, bounds)
            }
            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW <= 0 || rawH <= 0) {
                tempPlain?.let { access.secureDeleteFile(it, true) }
                return null
            }

            val decoder = runCatching {
                if (plainBytes != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        BitmapRegionDecoder.newInstance(ByteArrayInputStream(plainBytes))
                    } else {
                        @Suppress("DEPRECATION")
                        BitmapRegionDecoder.newInstance(ByteArrayInputStream(plainBytes), false)
                    }
                } else {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        BitmapRegionDecoder.newInstance(plainFile!!.absolutePath)
                    } else {
                        @Suppress("DEPRECATION")
                        BitmapRegionDecoder.newInstance(plainFile!!.absolutePath, false)
                    }
                }
            }.getOrNull()

            if (decoder == null) {
                tempPlain?.let { access.secureDeleteFile(it, true) }
                return null
            }

            val swap = isSwappedOrientation(exifOrient)
            return OriginalImageSession(
                orientedWidth = if (swap) rawH else rawW,
                orientedHeight = if (swap) rawW else rawH,
                rawWidth = rawW,
                rawHeight = rawH,
                exifOrientation = exifOrient,
                regionDecoder = decoder,
                proxyFd = null,
                tempFile = tempPlain,
                fileAccess = access
            )
        } catch (_: Exception) {
            tempPlain?.let { access.secureDeleteFile(it, true) }
            return null
        }
    }

    /**
     * Decodes a fast GPU-friendly CPU working bitmap (up to [maxLongEdgePx]) from the ORIGINAL
     * file for the photo editor (never from a lossy thumbnail).
     */
    suspend fun decodeEditorWorkingBitmap(
        context: Context,
        storage: VaultStorageManager,
        item: MediaItem,
        maxLongEdgePx: Int = 1440
    ): Bitmap? = withContext(decodeDispatcher) {
        val pooled = decodeStage2ScreenFit(
            context = context,
            storage = storage,
            item = item,
            thumbVersion = 0,
            targetBoxWidthPx = maxLongEdgePx,
            targetBoxHeightPx = maxLongEdgePx,
            allowHardware = false,
            surface = "Editor"
        ) ?: return@withContext null
        val copy = pooled.bitmap.copy(Bitmap.Config.ARGB_8888, false)
        ActiveBitmapPool.release(pooled)
        copy
    }

    fun rotateBitmapByExif(bmp: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return bmp
        }
        return runCatching {
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true).also {
                if (it != bmp) bmp.recycle()
            }
        }.getOrDefault(bmp)
    }

    fun isWideGamut(bitmap: Bitmap): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val cs = bitmap.colorSpace ?: return false
        return cs != ColorSpace.get(ColorSpace.Named.SRGB)
    }

    private fun isSwappedOrientation(exifOrient: Int): Boolean =
        exifOrient == ExifInterface.ORIENTATION_ROTATE_90 ||
            exifOrient == ExifInterface.ORIENTATION_ROTATE_270 ||
            exifOrient == ExifInterface.ORIENTATION_TRANSPOSE ||
            exifOrient == ExifInterface.ORIENTATION_TRANSVERSE
}

private fun mapDisplayedUvToRawRect(
    u0: Float,
    v0: Float,
    u1: Float,
    v1: Float,
    rawW: Int,
    rawH: Int,
    orientation: Int
): Rect {
    val (ru0, rv0, ru1, rv1) = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> floatArrayOf(v0, 1f - u1, v1, 1f - u0)
        ExifInterface.ORIENTATION_ROTATE_180 -> floatArrayOf(1f - u1, 1f - v1, 1f - u0, 1f - v0)
        ExifInterface.ORIENTATION_ROTATE_270 -> floatArrayOf(1f - v1, u0, 1f - v0, u1)
        else -> floatArrayOf(u0, v0, u1, v1)
    }
    val l = ru0.times(rawW).toInt().coerceIn(0, rawW - 1)
    val t = rv0.times(rawH).toInt().coerceIn(0, rawH - 1)
    val r = ceil(ru1 * rawW).toInt().coerceIn(l + 1, rawW)
    val b = ceil(rv1 * rawH).toInt().coerceIn(t + 1, rawH)
    return Rect(l, t, r, b)
}
