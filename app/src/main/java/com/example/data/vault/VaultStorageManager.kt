package com.example.data.vault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.StatFs
import androidx.exifinterface.media.ExifInterface
import androidx.palette.graphics.Palette
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.security.CryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

@Serializable
data class ExtractedPalette(
    val vibrant: Int = 0xFF2C2C35.toInt(),
    val muted: Int = 0xFF52525E.toInt(),
    val dominant: Int = 0xFF16161C.toInt()
)

class VaultStorageManager(private val context: Context) {

    val vaultRoot: File = File(context.filesDir, "vault").apply { mkdirs() }
    val mediaDir: File = File(vaultRoot, "media").apply { mkdirs() }
    val thumbsDir: File = File(vaultRoot, "thumbs").apply { mkdirs() }
    val backgroundsDir: File = File(vaultRoot, "backgrounds").apply { mkdirs() }
    val exportsDir: File = File(vaultRoot, "exports").apply { mkdirs() }
    val shareTempDir: File = File(context.cacheDir, "share_temp").apply { mkdirs() }
    val cameraTempDir: File = File(context.cacheDir, "camera_temp").apply { mkdirs() }

    private val json = Json { ignoreUnknownKeys = true }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val thumbDecodeDispatcher = Dispatchers.IO.limitedParallelism(3)
    private val tierLocks = ConcurrentHashMap<String, Mutex>()

    fun mediaFileFor(item: MediaItem): File {
        val name = if (item.encrypted) "${item.uuid}.enc" else {
            val ext = item.extension.takeIf { it.isNotBlank() } ?: "bin"
            "${item.uuid}.$ext"
        }
        return File(mediaDir, name)
    }

    fun mediaFileByUuid(uuid: String, extension: String, encrypted: Boolean): File {
        val name = if (encrypted) "$uuid.enc" else {
            val ext = extension.takeIf { it.isNotBlank() } ?: "bin"
            "$uuid.$ext"
        }
        return File(mediaDir, name)
    }

    fun pickTierPx(requestedPx: Int, maxTierPx: Int = 1536): Int {
        val allowed = THUMB_TIERS.filter { it <= maxTierPx }.ifEmpty { listOf(160) }
        return allowed.firstOrNull { it >= requestedPx } ?: allowed.last()
    }

    fun tierThumbFile(uuid: String, tierPx: Int, encrypted: Boolean): File {
        return File(
            thumbsDir,
            if (encrypted) "${uuid}_${THUMB_SCHEMA}_t${tierPx}.thm.enc" else "${uuid}_${THUMB_SCHEMA}_t${tierPx}.webp"
        )
    }

    fun existingTierThumbFile(uuid: String, tierPx: Int): Pair<File, Boolean>? {
        val plain = File(thumbsDir, "${uuid}_${THUMB_SCHEMA}_t${tierPx}.webp")
        if (plain.exists() && plain.length() > 0L) return plain to false
        val enc = File(thumbsDir, "${uuid}_${THUMB_SCHEMA}_t${tierPx}.thm.enc")
        if (enc.exists() && enc.length() > 0L) return enc to true
        return null
    }

    fun bestAvailableSmallerTierFile(uuid: String, upToTierPx: Int = 1536): Pair<File, Boolean>? {
        for (tier in THUMB_TIERS.filter { it <= upToTierPx }.sortedDescending()) {
            existingTierThumbFile(uuid, tier)?.let { return it }
        }
        // Fallback to legacy v0.2–v0.5.2 thumbnail files if present
        for (tier in THUMB_TIERS.filter { it <= upToTierPx }.sortedDescending()) {
            val legPlain = File(thumbsDir, "${uuid}_t${tier}.webp")
            if (legPlain.exists() && legPlain.length() > 0L) return legPlain to false
            val legEnc = File(thumbsDir, "${uuid}_t${tier}.thm.enc")
            if (legEnc.exists() && legEnc.length() > 0L) return legEnc to true
        }
        val legacyPlain = File(thumbsDir, "$uuid.jpg")
        if (legacyPlain.exists() && legacyPlain.length() > 0L) return legacyPlain to false
        val legacyEnc = File(thumbsDir, "$uuid.thm.enc")
        if (legacyEnc.exists() && legacyEnc.length() > 0L) return legacyEnc to true
        return null
    }

    fun availableInternalBytes(): Long {
        val stat = StatFs(vaultRoot.absolutePath)
        return stat.availableBytes
    }

    fun totalDeviceInternalBytes(): Long {
        val stat = StatFs(vaultRoot.absolutePath)
        return stat.totalBytes
    }

    fun calculateThumbCacheSize(): Long {
        return thumbsDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    fun clearThumbCache() {
        thumbsDir.listFiles()?.forEach { it.delete() }
    }

    fun deleteThumbTiers(uuid: String) {
        for (tier in THUMB_TIERS) {
            File(thumbsDir, "${uuid}_${THUMB_SCHEMA}_t${tier}.webp").delete()
            File(thumbsDir, "${uuid}_${THUMB_SCHEMA}_t${tier}.thm.enc").delete()
            File(thumbsDir, "${uuid}_t${tier}.webp").delete()
            File(thumbsDir, "${uuid}_t${tier}.thm.enc").delete()
        }
        File(thumbsDir, "$uuid.jpg").delete()
        File(thumbsDir, "$uuid.thm.enc").delete()
    }

    fun clearShareAndCameraCache() {
        shareTempDir.listFiles()?.forEach { it.delete() }
        cameraTempDir.listFiles()?.forEach { it.delete() }
    }

    fun deleteMediaFiles(item: MediaItem) {
        mediaFileFor(item).delete()
        deleteThumbTiers(item.uuid)
    }

    fun detectMimeAndType(headerBytes: ByteArray, declaredMime: String?, fileName: String): Triple<String, String, String> {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val detectedMime = sniffMagicMime(headerBytes)
            ?: declaredMime?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: extensionToMime(ext)

        val type = when {
            detectedMime.startsWith("image/") || ext in RAW_EXTENSIONS || ext in IMAGE_EXTENSIONS -> MediaType.IMAGE
            detectedMime.startsWith("video/") || ext in VIDEO_EXTENSIONS -> MediaType.VIDEO
            else -> MediaType.OTHER
        }
        val finalExt = ext.ifBlank { mimeToExtension(detectedMime) }
        return Triple(detectedMime, type, finalExt)
    }

    private fun sniffMagicMime(b: ByteArray): String? {
        if (b.size < 12) return null
        if (b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() && b[2] == 0xFF.toByte()) return "image/jpeg"
        if (b[0] == 0x89.toByte() && b[1] == 0x50.toByte() && b[2] == 0x4E.toByte() && b[3] == 0x47.toByte()) return "image/png"
        if (b[0] == 0x47.toByte() && b[1] == 0x49.toByte() && b[2] == 0x46.toByte()) return "image/gif"
        if (b[0] == 0x52.toByte() && b[1] == 0x49.toByte() && b[2] == 0x46.toByte() && b[3] == 0x46.toByte() &&
            b[8] == 0x57.toByte() && b[9] == 0x45.toByte() && b[10] == 0x42.toByte() && b[11] == 0x50.toByte()
        ) return "image/webp"
        if (b[0] == 0x52.toByte() && b[1] == 0x49.toByte() && b[2] == 0x46.toByte() && b[3] == 0x46.toByte() &&
            b[8] == 0x41.toByte() && b[9] == 0x56.toByte() && b[10] == 0x49.toByte()
        ) return "video/x-msvideo"
        if (b[0] == 0x42.toByte() && b[1] == 0x4D.toByte()) return "image/bmp"
        if (b[0] == 0x1A.toByte() && b[1] == 0x45.toByte() && b[2] == 0xDF.toByte() && b[3] == 0xA3.toByte()) return "video/x-matroska"
        if (b[4] == 0x66.toByte() && b[5] == 0x74.toByte() && b[6] == 0x79.toByte() && b[7] == 0x70.toByte()) {
            val brand = String(b, 8, 4, Charsets.US_ASCII)
            return when (brand) {
                "heic", "heix", "hevc", "hevx", "mif1", "msf1" -> "image/heic"
                "avif", "avis" -> "image/avif"
                "qt  " -> "video/quicktime"
                else -> "video/mp4"
            }
        }
        return null
    }

    data class ProcessedMetadata(
        val width: Int,
        val height: Int,
        val durationMs: Long,
        val dateTakenMs: Long,
        val gpsLat: Double?,
        val gpsLon: Double?,
        val phash: Long,
        val blurScore: Float,
        val dominantColor: Int,
        val paletteJson: String,
        val autoTags: List<String>
    )

    /**
     * Extracts metadata + generates the initial ~160px WebP thumbnail immediately during import
     * so freshly imported items appear without waiting. Larger tiers (384, 768, 1536) build lazily on demand.
     */
    fun processMediaFile(
        plainTempFile: File,
        uuid: String,
        mime: String,
        type: String,
        extension: String,
        encryptThumb: Boolean,
        thumbQuality: Int,
        stripGps: Boolean,
        smartTagsEnabled: Boolean
    ): ProcessedMetadata {
        var width = 0
        var height = 0
        var durationMs = 0L
        var dateTakenMs = plainTempFile.lastModified().takeIf { it > 0 } ?: System.currentTimeMillis()
        var gpsLat: Double? = null
        var gpsLon: Double? = null
        var baseThumb: Bitmap? = null

        if (type == MediaType.IMAGE) {
            try {
                val exif = ExifInterface(plainTempFile.absolutePath)
                MediaMetadataInspector.parseExifDateTimeOriginalMillis(exif)?.let { dateTakenMs = it }
                exif.latLong?.let {
                    if (!stripGps) {
                        gpsLat = it[0]
                        gpsLon = it[1]
                    }
                }
                if (stripGps) {
                    exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, null)
                    exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, null)
                    exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, null)
                    exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, null)
                    runCatching { exif.saveAttributes() }
                }
                val orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(plainTempFile.absolutePath, opts)
                width = opts.outWidth
                height = opts.outHeight
                if (width > 0 && height > 0) {
                    baseThumb = decodeTargetScaledBitmap(plainTempFile, 160, orientation)
                } else if (extension in RAW_EXTENSIONS) {
                    val rawThumb = exif.thumbnailBytes
                    if (rawThumb != null) {
                        val decoded = BitmapFactory.decodeByteArray(rawThumb, 0, rawThumb.size)
                        if (decoded != null) {
                            width = decoded.width
                            height = decoded.height
                            baseThumb = scaleDown(decoded, 160)
                            if (baseThumb != decoded) decoded.recycle()
                        }
                    }
                }
            } catch (_: Exception) {
                // Silent fallback for SVG/ICO/unrecognized image containers
            }
        } else if (type == MediaType.VIDEO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(plainTempFile.absolutePath)
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val frameUs = videoPosterTimestampUs(durationMs)
                val rawFrame = extractScaledVideoFrame(retriever, frameUs, 160)
                if (rawFrame != null) {
                    baseThumb = scaleDown(rawFrame, 160)
                    if (baseThumb != rawFrame) rawFrame.recycle()
                }
            } catch (_: Exception) {
            } finally {
                runCatching { retriever.release() }
            }
        }

        var phash = 0L
        var blurScore = 1.0f
        var extractedPalette = ExtractedPalette()
        val autoTags = mutableListOf<String>()

        if (baseThumb != null) {
            saveTierThumbnail(baseThumb, uuid, 160, encryptThumb, thumbQuality)
            phash = computeDHash(baseThumb)
            blurScore = computeSharpnessScore(baseThumb)
            extractedPalette = extractPalette(baseThumb)
            if (smartTagsEnabled) {
                autoTags.addAll(deriveSmartTags(width, height, type, extension, durationMs))
            }
            baseThumb.recycle()
        }

        return ProcessedMetadata(
            width = width,
            height = height,
            durationMs = durationMs,
            dateTakenMs = dateTakenMs,
            gpsLat = gpsLat,
            gpsLon = gpsLon,
            phash = phash,
            blurScore = blurScore,
            dominantColor = extractedPalette.dominant,
            paletteJson = json.encodeToString(extractedPalette),
            autoTags = autoTags.distinct()
        )
    }

    /**
     * Lazily returns or builds the requested WebP tier thumbnail (~160, ~384, ~768, ~1536)
     * off the main thread on a bounded 3-worker pool. Never decodes a full 50MP original into memory.
     */
    suspend fun getOrBuildTierThumb(
        item: MediaItem,
        requestedTierPx: Int,
        encryptThumb: Boolean,
        webpQuality: Int
    ): Pair<File, Boolean>? {
        val tier = pickTierPx(requestedTierPx, maxTierPx = 1536)
        existingTierThumbFile(item.uuid, tier)?.let { return it }

        val lockKey = "${item.uuid}_$tier"
        val mutex = tierLocks.computeIfAbsent(lockKey) { Mutex() }

        return withContext(thumbDecodeDispatcher) {
            mutex.withLock {
                existingTierThumbFile(item.uuid, tier)?.let { return@withLock it }

                val source = mediaFileFor(item)
                if (!source.exists()) {
                    return@withLock bestAvailableSmallerTierFile(item.uuid)
                }

                var tempPlain: File? = null
                try {
                    val plainFile = if (item.encrypted) {
                        File(context.cacheDir, "thumb_dec_${item.uuid}_$tier").also { tmp ->
                            tempPlain = tmp
                            CryptoManager.decryptFileToTempFile(source, tmp)
                        }
                    } else source

                    val decoded: Bitmap? = when (item.type) {
                        MediaType.IMAGE -> {
                            val exifOrientation = runCatching {
                                ExifInterface(plainFile.absolutePath)
                                    .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                            decodeTargetScaledBitmap(plainFile, tier, exifOrientation)
                                ?: run {
                                    if (item.extension.lowercase() in RAW_EXTENSIONS) {
                                        val rawBytes = runCatching { ExifInterface(plainFile.absolutePath).thumbnailBytes }.getOrNull()
                                        rawBytes?.let { b ->
                                            BitmapFactory.decodeByteArray(b, 0, b.size)?.let { bmp ->
                                                scaleDown(bmp, tier).also { if (it != bmp) bmp.recycle() }
                                            }
                                        }
                                    } else null
                                }
                        }
                        MediaType.VIDEO -> {
                            val retriever = MediaMetadataRetriever()
                            try {
                                retriever.setDataSource(plainFile.absolutePath)
                                val frameUs = videoPosterTimestampUs(item.duration)
                                extractScaledVideoFrame(retriever, frameUs, tier)?.let { raw ->
                                    scaleDown(raw, tier).also { if (it != raw) raw.recycle() }
                                }
                            } catch (_: Exception) {
                                null
                            } finally {
                                runCatching { retriever.release() }
                            }
                        }
                        else -> null
                    }

                    if (decoded != null) {
                        saveTierThumbnail(decoded, item.uuid, tier, encryptThumb, webpQuality)
                        decoded.recycle()
                        existingTierThumbFile(item.uuid, tier)
                    } else {
                        bestAvailableSmallerTierFile(item.uuid)
                    }
                } catch (_: Exception) {
                    bestAvailableSmallerTierFile(item.uuid)
                } finally {
                    tempPlain?.delete()
                    tierLocks.remove(lockKey, mutex)
                }
            }
        }
    }

    fun saveTierThumbnail(
        bitmap: Bitmap,
        uuid: String,
        tierPx: Int,
        encryptThumb: Boolean,
        quality: Int
    ) {
        val target = tierThumbFile(uuid, tierPx, encryptThumb)
        val tmp = File(thumbsDir, "${target.name}.tmp")
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        val clampedQuality = quality.coerceIn(75, 96)

        if (encryptThumb) {
            val baos = ByteArrayOutputStream()
            bitmap.compress(format, clampedQuality, baos)
            val encrypted = CryptoManager.encryptBytes(baos.toByteArray())
            FileOutputStream(tmp).use { it.write(encrypted) }
        } else {
            FileOutputStream(tmp).use { fos ->
                bitmap.compress(format, clampedQuality, fos)
            }
        }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    fun loadThumbnailBitmap(uuid: String): Bitmap? {
        val found = bestAvailableSmallerTierFile(uuid) ?: return null
        val (file, encrypted) = found
        return if (encrypted) {
            runCatching {
                val decrypted = CryptoManager.decryptBytes(file.readBytes())
                BitmapFactory.decodeByteArray(decrypted, 0, decrypted.size)
            }.getOrNull()
        } else {
            BitmapFactory.decodeFile(file.absolutePath)
        }
    }

    private fun videoPosterTimestampUs(durationMs: Long): Long {
        if (durationMs <= 1000L) return 0L
        val tenPercentMs = (durationMs * 0.10f).toLong().coerceIn(800L, 10_000L)
        return tenPercentMs * 1000L
    }

    private fun extractScaledVideoFrame(
        retriever: MediaMetadataRetriever,
        frameUs: Long,
        maxDim: Int
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            runCatching {
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                if (w > 0 && h > 0) {
                    val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h, 1f)
                    val dstW = (w * ratio).toInt().coerceAtLeast(1)
                    val dstH = (h * ratio).toInt().coerceAtLeast(1)
                    val scaled = retriever.getScaledFrameAtTime(
                        frameUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        dstW,
                        dstH
                    )
                    if (scaled != null) return scaled
                }
            }
        }
        return retriever.getFrameAtTime(frameUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
    }

    private fun decodeTargetScaledBitmap(file: File, targetMaxPx: Int, exifOrientation: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val src = ImageDecoder.createSource(file)
                ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                    val origW = info.size.width
                    val origH = info.size.height
                    if (origW > 0 && origH > 0) {
                        val ratio = minOf(targetMaxPx.toFloat() / origW, targetMaxPx.toFloat() / origH, 1f)
                        val dstW = (origW * ratio).toInt().coerceAtLeast(1)
                        val dstH = (origH * ratio).toInt().coerceAtLeast(1)
                        decoder.setTargetSize(dstW, dstH)
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }.getOrNull()
            if (decoded != null) return decoded
        }

        val sampled = decodeSampledBitmap(file, targetMaxPx, targetMaxPx) ?: return null
        val rotated = applyExifRotation(sampled, exifOrientation)
        val finalBmp = scaleDown(rotated, targetMaxPx)
        if (finalBmp != rotated) rotated.recycle()
        return finalBmp
    }

    private fun decodeSampledBitmap(file: File, reqWidth: Int, reqHeight: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var inSampleSize = 1
        if (opts.outHeight > reqHeight || opts.outWidth > reqWidth) {
            val halfHeight = opts.outHeight / 2
            val halfWidth = opts.outWidth / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    }

    private fun applyExifRotation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
            if (it != bitmap) bitmap.recycle()
        }
    }

    private fun scaleDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        return Bitmap.createScaledBitmap(bitmap, (w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1), true)
    }

    private fun computeDHash(bitmap: Bitmap): Long {
        val scaled = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val p1 = luminance(scaled.getPixel(x, y))
                val p2 = luminance(scaled.getPixel(x + 1, y))
                if (p1 > p2) {
                    hash = hash or (1L shl bit)
                }
                bit++
            }
        }
        if (scaled != bitmap) scaled.recycle()
        return hash
    }

    private fun computeSharpnessScore(bitmap: Bitmap): Float {
        val small = Bitmap.createScaledBitmap(bitmap, 64, 64, true)
        var edgeSum = 0.0
        var count = 0
        for (y in 1 until 63) {
            for (x in 1 until 63) {
                val c = luminance(small.getPixel(x, y))
                val l = luminance(small.getPixel(x - 1, y))
                val r = luminance(small.getPixel(x + 1, y))
                val u = luminance(small.getPixel(x, y - 1))
                val d = luminance(small.getPixel(x, y + 1))
                val lap = abs(4 * c - l - r - u - d)
                edgeSum += lap
                count++
            }
        }
        if (small != bitmap) small.recycle()
        return (edgeSum / count.coerceAtLeast(1)).toFloat()
    }

    private fun luminance(pixel: Int): Int {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        return (299 * r + 587 * g + 114 * b) / 1000
    }

    fun extractPalette(bitmap: Bitmap): ExtractedPalette {
        return try {
            val palette = Palette.from(bitmap).generate()
            ExtractedPalette(
                vibrant = palette.getVibrantColor(palette.getLightVibrantColor(0xFF2C2C35.toInt())),
                muted = palette.getMutedColor(palette.getDarkVibrantColor(0xFF52525E.toInt())),
                dominant = palette.getDominantColor(0xFF16161C.toInt())
            )
        } catch (_: Exception) {
            ExtractedPalette()
        }
    }

    fun parsePalette(paletteJson: String): ExtractedPalette {
        return runCatching { json.decodeFromString<ExtractedPalette>(paletteJson) }
            .getOrDefault(ExtractedPalette())
    }

    /**
     * Derives genuinely useful, non-redundant smart tags only (never junk property tags like
     * "photo", "video", "portrait", "landscape", "raw", or color names).
     */
    private fun deriveSmartTags(
        width: Int,
        height: Int,
        type: String,
        ext: String,
        durationMs: Long
    ): List<String> {
        val tags = mutableListOf<String>()
        if (ext.equals("gif", ignoreCase = true)) tags.add("animated")
        if (width > 0 && height > 0) {
            val ratio = width.toFloat() / height.toFloat()
            if (type == MediaType.IMAGE && ratio > 2.25f) {
                tags.add("panorama")
            } else if (type == MediaType.VIDEO && ratio > 2.05f) {
                tags.add("cinema")
            }
            if (type == MediaType.IMAGE && width.toLong() * height.toLong() >= 12_000_000L) {
                tags.add("high-res")
            }
        }
        if (type == MediaType.VIDEO && durationMs >= 180_000L) tags.add("long clip")
        return tags
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(256 * 1024)
        FileInputStream(file).use { fis ->
            while (true) {
                val read = fis.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val THUMB_SCHEMA = "q92"
        val THUMB_TIERS = listOf(160, 384, 768, 1536)
        val RAW_EXTENSIONS = setOf("dng", "cr2", "cr3", "nef", "arw", "orf", "rw2", "raf", "pef")
        val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "avif", "bmp", "tif", "tiff", "ico", "svg", "jxl")
        val VIDEO_EXTENSIONS = setOf("mp4", "m4v", "mov", "mkv", "webm", "3gp", "avi", "ts", "mpeg", "mpg", "flv", "wmv", "ogv")

        fun extensionToMime(ext: String): String = when (ext.lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "heic", "heif" -> "image/heic"
            "avif" -> "image/avif"
            "bmp" -> "image/bmp"
            "tif", "tiff" -> "image/tiff"
            "svg" -> "image/svg+xml"
            "ico" -> "image/x-icon"
            "dng" -> "image/x-adobe-dng"
            "mp4", "m4v" -> "video/mp4"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "3gp" -> "video/3gpp"
            "avi" -> "video/x-msvideo"
            "ts" -> "video/mp2t"
            "mpg", "mpeg" -> "video/mpeg"
            else -> "application/octet-stream"
        }

        fun mimeToExtension(mime: String): String = when {
            mime.contains("jpeg") -> "jpg"
            mime.contains("png") -> "png"
            mime.contains("gif") -> "gif"
            mime.contains("webp") -> "webp"
            mime.contains("heic") || mime.contains("heif") -> "heic"
            mime.contains("avif") -> "avif"
            mime.contains("mp4") -> "mp4"
            mime.contains("quicktime") -> "mov"
            mime.contains("matroska") -> "mkv"
            mime.contains("webm") -> "webm"
            else -> "bin"
        }

        fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)
    }
}
