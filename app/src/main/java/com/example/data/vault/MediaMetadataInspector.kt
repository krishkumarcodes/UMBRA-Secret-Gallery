package com.example.data.vault

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.exifinterface.media.ExifInterface
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.security.CryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.math.roundToInt

@Immutable
data class MediaDetailedMetadata(
    val mime: String,
    val sizeBytes: Long,
    val dateTakenMs: Long,
    val hasCaptureDate: Boolean,
    val dateModifiedMs: Long,
    val dateImportedMs: Long,
    val albumName: String,
    val isEncrypted: Boolean,
    val shortId: String,
    // Image
    val width: Int,
    val height: Int,
    val orientationLabel: String? = null,
    val colorSpace: String? = null,
    val bitDepth: String? = null,
    // Camera (EXIF)
    val make: String? = null,
    val model: String? = null,
    val lens: String? = null,
    val aperture: String? = null,
    val shutterSpeed: String? = null,
    val iso: String? = null,
    val focalLength: String? = null,
    val focalLength35mm: String? = null,
    val flash: String? = null,
    val whiteBalance: String? = null,
    val exposureMode: String? = null,
    val software: String? = null,
    // Location
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitudeMeters: Double? = null,
    // Video
    val durationMs: Long = 0L,
    val frameRate: String? = null,
    val videoCodec: String? = null,
    val bitrateBps: Long? = null,
    val audioCodec: String? = null,
    val sampleRateHz: Int? = null,
    val videoRotationDeg: Int? = null
)

object TagRules {
    const val MAX_TAG_LENGTH = 24
    const val MAX_TAGS_PER_ITEM = 20
    private val SMART_TAG_KEYWORDS = setOf("animated", "panorama", "cinema", "high-res", "long clip")

    fun normalizeTag(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.ROOT).replace(",", "")
        return if (cleaned.length > MAX_TAG_LENGTH) cleaned.take(MAX_TAG_LENGTH) else cleaned
    }

    fun normalizeTagList(tags: List<String>): List<String> {
        return tags.asSequence()
            .map(::normalizeTag)
            .filter { it.isNotBlank() }
            .distinct()
            .take(MAX_TAGS_PER_ITEM)
            .toList()
    }

    fun parseTags(csv: String): List<String> {
        if (csv.isBlank()) return emptyList()
        return normalizeTagList(csv.split(','))
    }

    fun isSmartTag(tag: String): Boolean = tag.lowercase(Locale.ROOT) in SMART_TAG_KEYWORDS
}

object FilenameValidator {
    private val INVALID_CHARS = Regex("[/\\\\:*?\"<>|\\u0000-\\u001F]")

    fun splitBaseAndExtension(item: MediaItem): Pair<String, String> {
        val name = item.originalName.trim()
        val dotIdx = name.lastIndexOf('.')
        return if (dotIdx > 0 && dotIdx < name.length - 1) {
            name.substring(0, dotIdx) to name.substring(dotIdx + 1)
        } else {
            val fallbackExt = item.extension.trimStart('.')
            name to fallbackExt
        }
    }

    fun buildValidatedName(baseInput: String, preservedExtension: String): String? {
        val cleanBase = baseInput.trim()
        if (cleanBase.isEmpty() || cleanBase == "." || cleanBase == "..") return null
        if (INVALID_CHARS.containsMatchIn(cleanBase)) return null
        val ext = preservedExtension.trim().trimStart('.')
        return if (ext.isNotEmpty()) "$cleanBase.$ext" else cleanBase
    }
}

class MediaMetadataInspector(
    private val context: Context,
    private val storage: VaultStorageManager
) {
    suspend fun inspect(item: MediaItem, albumName: String): MediaDetailedMetadata = withContext(Dispatchers.IO) {
        val access = storage.fileAccess
        val exists = access.exists(item)
        val dateModifiedMs = if (exists) access.lastModified(item) else item.dateImported
        var hasCaptureDate = item.dateTaken > 0L && item.dateTaken != item.dateImported
        var dateTakenMs = item.dateTaken.takeIf { it > 0L } ?: dateModifiedMs

        var width = item.width
        var height = item.height
        var orientationLabel: String? = null
        var colorSpace: String? = null
        var bitDepth: String? = null
        var make: String? = null
        var model: String? = null
        var lens: String? = null
        var aperture: String? = null
        var shutterSpeed: String? = null
        var iso: String? = null
        var focalLength: String? = null
        var focalLength35mm: String? = null
        var flash: String? = null
        var whiteBalance: String? = null
        var exposureMode: String? = null
        var software: String? = null
        var lat = item.gpsLat
        var lon = item.gpsLon
        var alt: Double? = null

        var durationMs = item.duration
        var frameRate: String? = null
        var videoCodec: String? = null
        var bitrateBps: Long? = null
        var audioCodec: String? = null
        var sampleRateHz: Int? = null
        var videoRotationDeg: Int? = null

        if (exists) {
            if (item.type == MediaType.IMAGE) {
                runCatching {
                    val pfd = if (access.effectiveStorageMode(item) != com.example.data.db.StorageMode.AES) {
                        access.openProxyFd(item)
                    } else null
                    val exif = if (pfd != null) {
                        pfd.use { ExifInterface(it.fileDescriptor) }
                    } else {
                        access.openInputStream(item).use { ExifInterface(it) }
                    }
                    parseExifDateTimeOriginalMillis(exif)?.let {
                        dateTakenMs = it
                        hasCaptureDate = true
                    }
                    val orient = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)
                    orientationLabel = formatOrientation(orient)
                    colorSpace = when (exif.getAttributeInt(ExifInterface.TAG_COLOR_SPACE, -1)) {
                        1 -> "sRGB"
                        2 -> "Adobe RGB"
                        65535 -> "Uncalibrated"
                        else -> null
                    }
                    val bits = exif.getAttributeInt(ExifInterface.TAG_BITS_PER_SAMPLE, -1)
                    if (bits > 0) bitDepth = "$bits-bit"

                    make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim()?.takeIf { it.isNotEmpty() }
                    model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim()?.takeIf { it.isNotEmpty() }
                    lens = exif.getAttribute(ExifInterface.TAG_LENS_MODEL)?.trim()?.takeIf { it.isNotEmpty() }
                        ?: exif.getAttribute(ExifInterface.TAG_LENS_MAKE)?.trim()?.takeIf { it.isNotEmpty() }
                    exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, -1.0).takeIf { it > 0.0 }?.let { f ->
                        aperture = if (f % 1.0 == 0.0) "f/${f.toInt()}" else String.format(Locale.US, "f/%.1f", f)
                    }
                    exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, -1.0).takeIf { it > 0.0 }?.let { exp ->
                        shutterSpeed = if (exp >= 1.0) {
                            String.format(Locale.US, "%.1f s", exp)
                        } else {
                            "1/${(1.0 / exp).roundToInt().coerceAtLeast(1)} s"
                        }
                    }
                    exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        iso = "ISO $it"
                    } ?: exif.getAttribute("ISOSpeedRatings")?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        iso = "ISO $it"
                    }
                    exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, -1.0).takeIf { it > 0.0 }?.let { fl ->
                        focalLength = if (fl % 1.0 == 0.0) "${fl.toInt()} mm" else String.format(Locale.US, "%.1f mm", fl)
                    }
                    exif.getAttributeInt(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, -1).takeIf { it > 0 }?.let { fl35 ->
                        focalLength35mm = "$fl35 mm (35mm eq.)"
                    }
                    exif.getAttributeInt(ExifInterface.TAG_FLASH, -1).takeIf { it >= 0 }?.let { flVal ->
                        flash = if ((flVal and 1) == 1) "Fired" else "Did not fire"
                    }
                    exif.getAttributeInt(ExifInterface.TAG_WHITE_BALANCE, -1).takeIf { it >= 0 }?.let { wb ->
                        whiteBalance = if (wb == 0) "Auto" else "Manual"
                    }
                    exif.getAttributeInt(ExifInterface.TAG_EXPOSURE_MODE, -1).takeIf { it >= 0 }?.let { em ->
                        exposureMode = when (em) {
                            0 -> "Auto"
                            1 -> "Manual"
                            2 -> "Auto bracket"
                            else -> null
                        }
                    }
                    software = exif.getAttribute(ExifInterface.TAG_SOFTWARE)?.trim()?.takeIf { it.isNotEmpty() }
                    exif.latLong?.let { coords ->
                        lat = coords[0]
                        lon = coords[1]
                    }
                    val hasAlt = exif.getAttribute(ExifInterface.TAG_GPS_ALTITUDE) != null
                    if (hasAlt) {
                        alt = exif.getAltitude(Double.NaN).takeIf { !it.isNaN() }
                    }
                }
            } else if (item.type == MediaType.VIDEO) {
                val retriever = MediaMetadataRetriever()
                var dataSource: android.media.MediaDataSource? = null
                try {
                    dataSource = access.openMediaDataSource(item)
                    if (dataSource != null) {
                        retriever.setDataSource(dataSource)
                        if (width <= 0) {
                            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                        }
                        if (height <= 0) {
                            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                        }
                        if (durationMs <= 0L) {
                            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        }
                        bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
                        videoRotationDeg = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                            ?.toFloatOrNull()
                            ?.takeIf { it > 0f }
                            ?.let { fps -> frameRate = formatFps(fps) }
                    }
                } catch (_: Exception) {
                } finally {
                    runCatching { dataSource?.close() }
                    runCatching { retriever.release() }
                }

                val extractor = MediaExtractor()
                var extractorPfd: android.os.ParcelFileDescriptor? = null
                try {
                    val mds = access.openMediaDataSource(item)
                    if (mds != null) {
                        extractor.setDataSource(mds)
                    } else {
                        extractorPfd = access.openProxyFd(item)
                        if (extractorPfd != null) {
                            extractor.setDataSource(extractorPfd.fileDescriptor)
                        }
                    }
                    for (i in 0 until extractor.trackCount) {
                        val fmt = extractor.getTrackFormat(i)
                        val trackMime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                        if (trackMime.startsWith("video/") && videoCodec == null) {
                            videoCodec = friendlyCodecName(trackMime)
                            if (frameRate == null && fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                                val fps = runCatching { fmt.getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrNull()
                                    ?: runCatching { fmt.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }.getOrNull()
                                if (fps != null && fps > 0f) frameRate = formatFps(fps)
                            }
                            if (bitrateBps == null && fmt.containsKey(MediaFormat.KEY_BIT_RATE)) {
                                bitrateBps = runCatching { fmt.getInteger(MediaFormat.KEY_BIT_RATE).toLong() }.getOrNull()
                            }
                        } else if (trackMime.startsWith("audio/") && audioCodec == null) {
                            audioCodec = friendlyCodecName(trackMime)
                            if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRateHz = runCatching { fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) }.getOrNull()
                            }
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    runCatching { extractor.release() }
                    runCatching { extractorPfd?.close() }
                }
            }
        }

        MediaDetailedMetadata(
            mime = item.mime,
            sizeBytes = item.size,
            dateTakenMs = dateTakenMs,
            hasCaptureDate = hasCaptureDate,
            dateModifiedMs = dateModifiedMs,
            dateImportedMs = item.dateImported,
            albumName = albumName,
            isEncrypted = item.encrypted,
            shortId = item.uuid.take(8).uppercase(Locale.US),
            width = width,
            height = height,
            orientationLabel = orientationLabel,
            colorSpace = colorSpace,
            bitDepth = bitDepth,
            make = make,
            model = model,
            lens = lens,
            aperture = aperture,
            shutterSpeed = shutterSpeed,
            iso = iso,
            focalLength = focalLength,
            focalLength35mm = focalLength35mm,
            flash = flash,
            whiteBalance = whiteBalance,
            exposureMode = exposureMode,
            software = software,
            latitude = lat,
            longitude = lon,
            altitudeMeters = alt,
            durationMs = durationMs,
            frameRate = frameRate,
            videoCodec = videoCodec,
            bitrateBps = bitrateBps,
            audioCodec = audioCodec,
            sampleRateHz = sampleRateHz,
            videoRotationDeg = videoRotationDeg
        )
    }

    /**
     * Removes all EXIF GPS tags safely via an opaque work file and atomic replacement through [VaultFileAccess].
     * Returns updated MediaItem if rewritten, or null on failure.
     */
    suspend fun stripLocationData(item: MediaItem, secureDelete: Boolean = true): MediaItem? = withContext(Dispatchers.IO) {
        if (item.type != MediaType.IMAGE) return@withContext null
        val access = storage.fileAccess
        if (!access.exists(item)) return@withContext null

        val tempPlain = access.createOpaqueWorkTempFile(item.extension.ifBlank { "jpg" })
        try {
            access.openInputStream(item).use { ins ->
                tempPlain.outputStream().use { out -> ins.copyTo(out, 65_536) }
            }
            val exif = ExifInterface(tempPlain.absolutePath)
            GPS_TAGS.forEach { tag -> exif.setAttribute(tag, null) }
            exif.saveAttributes()

            val targetMode = access.effectiveStorageMode(item)
            val written = access.writePlainFileToTargetModeAtomic(tempPlain, targetMode)
            val oldFile = access.resolveExistingMediaFile(item)
            if (oldFile != null && oldFile.absolutePath != written.file.absolutePath) {
                access.secureDeleteFile(oldFile, secureDelete)
            }
            item.copy(
                size = written.plainSize,
                hash = written.sha256,
                storageMode = written.storageMode,
                shieldSeed = written.shieldSeed,
                shieldRegion = written.shieldRegion,
                physicalName = written.physicalName,
                encrypted = written.storageMode == com.example.data.db.StorageMode.AES,
                gpsLat = null,
                gpsLon = null
            )
        } catch (_: Exception) {
            null
        } finally {
            access.secureDeleteFile(tempPlain, secureDelete)
        }
    }

    companion object {
        val GPS_TAGS = listOf(
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_PROCESSING_METHOD,
            ExifInterface.TAG_GPS_SPEED,
            ExifInterface.TAG_GPS_SPEED_REF,
            ExifInterface.TAG_GPS_TRACK,
            ExifInterface.TAG_GPS_IMG_DIRECTION,
            ExifInterface.TAG_GPS_MAP_DATUM
        )

        fun parseExifDateTimeOriginalMillis(exif: ExifInterface): Long? {
            val raw = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.trim()?.takeIf { it.isNotEmpty() }
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)?.trim()?.takeIf { it.isNotEmpty() }
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME)?.trim()?.takeIf { it.isNotEmpty() }
                ?: return null
            val offsetRaw = exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL)?.trim()?.takeIf { it.isNotEmpty() }
                ?: exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_DIGITIZED)?.trim()?.takeIf { it.isNotEmpty() }
                ?: exif.getAttribute(ExifInterface.TAG_OFFSET_TIME)?.trim()?.takeIf { it.isNotEmpty() }
            val normalized = raw.replace('-', ':')
            val sdf = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
            if (offsetRaw != null) {
                val tzId = if (offsetRaw.equals("Z", ignoreCase = true)) "UTC" else "GMT$offsetRaw"
                val tz = TimeZone.getTimeZone(tzId)
                if (tz.id == tzId || offsetRaw.equals("Z", ignoreCase = true)) {
                    sdf.timeZone = tz
                }
            }
            return runCatching { sdf.parse(normalized)?.time }.getOrNull()?.takeIf { it > 0L }
        }

        fun copyPreserveExif(sourcePath: String, destPath: String, stripGps: Boolean) {
            runCatching {
                val src = ExifInterface(sourcePath)
                val dst = ExifInterface(destPath)
                val tagsToCopy = listOf(
                    ExifInterface.TAG_DATETIME,
                    ExifInterface.TAG_DATETIME_ORIGINAL,
                    ExifInterface.TAG_DATETIME_DIGITIZED,
                    ExifInterface.TAG_MAKE,
                    ExifInterface.TAG_MODEL,
                    ExifInterface.TAG_LENS_MAKE,
                    ExifInterface.TAG_LENS_MODEL,
                    ExifInterface.TAG_LENS_SPECIFICATION,
                    ExifInterface.TAG_F_NUMBER,
                    ExifInterface.TAG_APERTURE_VALUE,
                    ExifInterface.TAG_EXPOSURE_TIME,
                    ExifInterface.TAG_SHUTTER_SPEED_VALUE,
                    ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                    ExifInterface.TAG_FOCAL_LENGTH,
                    ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
                    ExifInterface.TAG_FLASH,
                    ExifInterface.TAG_WHITE_BALANCE,
                    ExifInterface.TAG_EXPOSURE_MODE,
                    ExifInterface.TAG_COLOR_SPACE,
                    ExifInterface.TAG_SOFTWARE
                ) + if (!stripGps) GPS_TAGS else emptyList()

                tagsToCopy.forEach { tag ->
                    val v = src.getAttribute(tag)
                    if (v != null) dst.setAttribute(tag, v)
                }
                dst.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                dst.saveAttributes()
            }
        }

        private fun formatOrientation(orient: Int): String? = when (orient) {
            ExifInterface.ORIENTATION_NORMAL -> "Normal (0°)"
            ExifInterface.ORIENTATION_ROTATE_90 -> "Rotated 90°"
            ExifInterface.ORIENTATION_ROTATE_180 -> "Rotated 180°"
            ExifInterface.ORIENTATION_ROTATE_270 -> "Rotated 270°"
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> "Flipped horizontal"
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> "Flipped vertical"
            else -> null
        }

        private fun formatFps(fps: Float): String {
            val rounded = fps.roundToInt()
            return if (kotlin.math.abs(fps - rounded) < 0.08f) "$rounded fps"
            else String.format(Locale.US, "%.2f fps", fps)
        }

        private fun friendlyCodecName(mime: String): String = when {
            mime.contains("avc", true) || mime.contains("h264", true) -> "H.264 / AVC"
            mime.contains("hevc", true) || mime.contains("h265", true) -> "H.265 / HEVC"
            mime.contains("av01", true) -> "AV1"
            mime.contains("vp9", true) -> "VP9"
            mime.contains("vp8", true) -> "VP8"
            mime.contains("mp4a", true) || mime.contains("aac", true) -> "AAC"
            mime.contains("opus", true) -> "Opus"
            mime.contains("vorbis", true) -> "Vorbis"
            mime.contains("flac", true) -> "FLAC"
            mime.contains("mpeg", true) || mime.contains("mp3", true) -> "MP3"
            else -> mime.substringAfter('/').uppercase(Locale.US)
        }
    }
}
