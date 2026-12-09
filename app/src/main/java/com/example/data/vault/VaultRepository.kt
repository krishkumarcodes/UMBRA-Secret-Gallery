package com.example.data.vault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.exifinterface.media.ExifInterface
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.example.data.db.Album
import com.example.data.db.AlbumWithStats
import com.example.data.db.CollageItem
import com.example.data.db.MediaItem
import com.example.data.db.MediaTagCrossRef
import com.example.data.db.MediaType
import com.example.data.db.Tag
import com.example.data.db.UmbraDao
import com.example.data.prefs.VaultPreferences
import com.example.data.security.CryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

enum class EditFilter(val label: String) {
    NONE("Original"),
    MONOCHROME("Noir"),
    WARM_FILM("Warm Film"),
    VIVID("Vivid"),
    MIDNIGHT("Midnight"),
    FADED("Fade"),
    CRISP("Crisp")
}

@Immutable
data class CleanupReport(
    val exactDuplicateGroups: List<List<MediaItem>>,
    val nearDuplicateGroups: List<List<MediaItem>>,
    val blurryItems: List<MediaItem>,
    val largeVideos: List<MediaItem>
)

class VaultRepository(
    private val context: Context,
    val dao: UmbraDao,
    val storage: VaultStorageManager,
    val prefs: VaultPreferences,
    val importer: MediaImporter,
    val exporter: MediaExporter
) {
    fun observeAllMedia(): Flow<List<MediaItem>> = dao.observeAllActiveMedia()
    fun observePagedMedia(sortKey: String = "NEWEST"): Flow<PagingData<MediaItem>> {
        return Pager(
            config = PagingConfig(
                pageSize = 60,
                prefetchDistance = 30,
                initialLoadSize = 90,
                enablePlaceholders = false
            ),
            pagingSourceFactory = {
                when (sortKey) {
                    "OLDEST" -> dao.pagingAllActiveOldest()
                    "NAME" -> dao.pagingAllActiveName()
                    "SIZE" -> dao.pagingAllActiveSize()
                    "IMPORTED" -> dao.pagingAllActiveImported()
                    "TYPE" -> dao.pagingAllActiveType()
                    else -> dao.pagingAllActiveMedia()
                }
            }
        ).flow
    }
    fun observeFavorites(): Flow<List<MediaItem>> = dao.observeFavorites()
    fun observeTrashed(): Flow<List<MediaItem>> = dao.observeTrashed()
    fun observeAlbumMedia(albumId: Long): Flow<List<MediaItem>> = dao.observeAlbumMedia(albumId)
    fun observeRecentMedia(limit: Int = 10): Flow<List<MediaItem>> = dao.observeRecentMedia(limit)
    fun observeMediaById(id: Long): Flow<MediaItem?> = dao.observeMediaById(id)
    fun observeAlbumsWithStats(): Flow<List<AlbumWithStats>> = dao.observeAlbumsWithStats()
    fun observeAlbumById(id: Long): Flow<Album?> = dao.observeAlbumById(id)
    fun observeCollageItems(albumId: Long): Flow<List<CollageItem>> = dao.observeCollageItems(albumId)
    fun observeAllTags(): Flow<List<Tag>> = dao.observeAllTags()
    fun observeTopTagNames(limit: Int = 8): Flow<List<String>> = dao.observeTopTagNames(limit)

    fun observeTotalCount(): Flow<Int> = dao.observeTotalCount()
    fun observePhotoCount(): Flow<Int> = dao.observePhotoCount()
    fun observeVideoCount(): Flow<Int> = dao.observeVideoCount()
    fun observeFavoriteCount(): Flow<Int> = dao.observeFavoriteCount()
    fun observeTrashCount(): Flow<Int> = dao.observeTrashCount()
    fun observeTotalStorageBytes(): Flow<Long> = dao.observeTotalStorageBytes()

    val metadataInspector: MediaMetadataInspector by lazy {
        MediaMetadataInspector(context, storage)
    }

    suspend fun createAlbum(
        name: String,
        description: String = "",
        colorTag: Int = 0xFF2C2C35.toInt(),
        backgroundType: String = "inherit",
        backgroundRef: String = "",
        pin: String? = null
    ): Long {
        val salt = if (!pin.isNullOrBlank()) CryptoManager.generateSalt() else ""
        val hash = if (!pin.isNullOrBlank()) CryptoManager.hashSecret(pin, salt) else ""
        val album = Album(
            name = name.trim(),
            description = description.trim(),
            colorTag = colorTag,
            backgroundType = backgroundType,
            backgroundRef = backgroundRef,
            locked = hash.isNotEmpty(),
            pinHash = hash,
            pinSalt = salt
        )
        return dao.insertAlbum(album)
    }

    suspend fun updateAlbum(album: Album) = dao.updateAlbum(album)

    suspend fun setAlbumPin(album: Album, pin: String?) {
        if (pin.isNullOrBlank()) {
            dao.updateAlbum(album.copy(locked = false, pinHash = "", pinSalt = ""))
        } else {
            val salt = CryptoManager.generateSalt()
            val hash = CryptoManager.hashSecret(pin, salt)
            dao.updateAlbum(album.copy(locked = true, pinHash = hash, pinSalt = salt))
        }
    }

    suspend fun deleteAlbum(albumId: Long, deleteMediaToo: Boolean) = withContext(Dispatchers.IO) {
        if (deleteMediaToo) {
            val all = dao.getAllActiveMediaOnce().filter { it.albumId == albumId }
            moveToTrash(all.map { it.id })
        } else {
            dao.detachMediaFromAlbum(albumId)
        }
        dao.clearCollageForAlbum(albumId)
        dao.deleteAlbumById(albumId)
    }

    suspend fun mergeAlbums(sourceAlbumId: Long, targetAlbumId: Long) = withContext(Dispatchers.IO) {
        val items = dao.getAllActiveMediaOnce().filter { it.albumId == sourceAlbumId }
        if (items.isNotEmpty()) {
            dao.moveMediaToAlbum(items.map { it.id }, targetAlbumId)
        }
        dao.clearCollageForAlbum(sourceAlbumId)
        dao.deleteAlbumById(sourceAlbumId)
    }

    suspend fun moveToTrash(ids: List<Long>) {
        if (ids.isEmpty()) return
        dao.moveToTrash(ids, System.currentTimeMillis())
    }

    suspend fun restoreFromTrash(ids: List<Long>) {
        if (ids.isEmpty()) return
        dao.restoreFromTrash(ids)
    }

    suspend fun permanentlyDelete(items: List<MediaItem>) = withContext(Dispatchers.IO) {
        items.forEach { storage.deleteMediaFiles(it) }
        dao.deleteMediaByIds(items.map { it.id })
    }

    suspend fun emptyTrash() = withContext(Dispatchers.IO) {
        val all = dao.getAllMediaIncludingTrashedOnce().filter { it.isTrashed }
        permanentlyDelete(all)
    }

    suspend fun purgeExpiredTrash(): Int = withContext(Dispatchers.IO) {
        val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24L * 60L * 60L * 1000L
        val expired = dao.getExpiredTrash(thirtyDaysAgo)
        expired.forEach { storage.deleteMediaFiles(it) }
        dao.purgeExpiredTrash(thirtyDaysAgo)
    }

    suspend fun toggleFavorite(item: MediaItem) {
        dao.setFavorites(listOf(item.id), !item.isFavorite)
    }

    suspend fun setFavorites(ids: List<Long>, favorite: Boolean) {
        if (ids.isNotEmpty()) dao.setFavorites(ids, favorite)
    }

    suspend fun moveMediaToAlbum(ids: List<Long>, albumId: Long?) {
        if (ids.isNotEmpty()) dao.moveMediaToAlbum(ids, albumId)
    }

    suspend fun setMediaLocked(ids: List<Long>, locked: Boolean) {
        if (ids.isNotEmpty()) dao.setMediaLocked(ids, locked)
    }

    suspend fun renameMedia(mediaId: Long, newName: String) {
        dao.renameMedia(mediaId, newName.trim())
    }

    suspend fun setTagsForMedia(mediaId: Long, tagsList: List<String>) = withContext(Dispatchers.IO) {
        val clean = TagRules.normalizeTagList(tagsList)
        dao.updateMediaTags(mediaId, clean.joinToString(","))
        dao.clearTagsForMedia(mediaId)
        for (name in clean) {
            dao.insertTag(Tag(name = name))
            val tag = dao.getTagByName(name)
            if (tag != null) {
                dao.insertMediaTagCrossRef(MediaTagCrossRef(mediaId = mediaId, tagId = tag.id))
            }
        }
    }

    suspend fun removeLocationData(item: MediaItem): MediaItem? = withContext(Dispatchers.IO) {
        val result = metadataInspector.stripLocationData(item) ?: return@withContext null
        val (newSize, newSha, _) = result
        val updated = item.copy(
            size = newSize,
            hash = newSha,
            gpsLat = null,
            gpsLon = null
        )
        dao.updateMedia(updated)
        updated
    }

    suspend fun updatePlaybackPosition(mediaId: Long, positionMs: Long) {
        dao.updatePlaybackPosition(mediaId, positionMs)
    }

    // Collage CRUD + Export
    suspend fun addCollageItem(item: CollageItem): Long = dao.insertCollageItem(item)
    suspend fun updateCollageItem(item: CollageItem) = dao.updateCollageItem(item)
    suspend fun deleteCollageItem(id: Long) = dao.deleteCollageItem(id)

    suspend fun saveEditedImage(
        item: MediaItem,
        rotationDegrees: Float,
        flipHorizontal: Boolean,
        brightness: Float, // -100..100
        contrast: Float,   // 0.5..2.0
        saturation: Float, // 0..2.0
        filter: EditFilter,
        cropNormalized: RectF?, // 0..1
        overwriteOriginal: Boolean
    ): MediaItem? = withContext(Dispatchers.IO) {
        val source = storage.mediaFileFor(item)
        if (!source.exists() || item.type != MediaType.IMAGE) return@withContext null

        val plainBytes = CryptoManager.openDecryptedInputStream(source).use { it.readBytes() }
        val rawBmp = BitmapFactory.decodeByteArray(plainBytes, 0, plainBytes.size) ?: return@withContext null
        val exifOrientation = runCatching {
            ExifInterface(ByteArrayInputStream(plainBytes))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val exifMatrix = Matrix().apply {
            when (exifOrientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> preScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> preScale(1f, -1f)
            }
        }
        val originalBmp = if (!exifMatrix.isIdentity) {
            Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, exifMatrix, true).also {
                if (it != rawBmp) rawBmp.recycle()
            }
        } else rawBmp

        val matrix = Matrix().apply {
            if (flipHorizontal) postScale(-1f, 1f)
            if (rotationDegrees != 0f) postRotate(rotationDegrees)
        }
        val transformed = Bitmap.createBitmap(originalBmp, 0, 0, originalBmp.width, originalBmp.height, matrix, true)

        val cropped = if (cropNormalized != null) {
            val l = (cropNormalized.left * transformed.width).toInt().coerceIn(0, transformed.width - 1)
            val t = (cropNormalized.top * transformed.height).toInt().coerceIn(0, transformed.height - 1)
            val w = (cropNormalized.width() * transformed.width).toInt().coerceIn(1, transformed.width - l)
            val h = (cropNormalized.height() * transformed.height).toInt().coerceIn(1, transformed.height - t)
            Bitmap.createBitmap(transformed, l, t, w, h)
        } else transformed

        val resultBmp = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(resultBmp)
        val cm = ColorMatrix()

        // Saturation
        val satMatrix = ColorMatrix().apply { setSaturation(saturation) }
        cm.postConcat(satMatrix)

        // Contrast & Brightness
        val translate = brightness * 2.55f + (1f - contrast) * 128f
        val bcMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(bcMatrix)

        // Preset filters
        when (filter) {
            EditFilter.NONE -> Unit
            EditFilter.MONOCHROME -> cm.postConcat(ColorMatrix().apply { setSaturation(0f) })
            EditFilter.WARM_FILM -> cm.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1.12f, 0f, 0f, 0f, 10f,
                        0f, 1.03f, 0f, 0f, 4f,
                        0f, 0f, 0.88f, 0f, -6f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            EditFilter.VIVID -> cm.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1.15f, 0f, 0.1f, 0f, 0f,
                        0f, 1.15f, 0f, 0f, 4f,
                        0.08f, 0f, 1.25f, 0f, 12f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            EditFilter.MIDNIGHT -> cm.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        0.85f, 0f, 0f, 0f, -8f,
                        0f, 0.92f, 0f, 0f, -4f,
                        0f, 0f, 1.18f, 0f, 16f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            EditFilter.FADED -> cm.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        0.86f, 0f, 0f, 0f, 22f,
                        0f, 0.86f, 0f, 0f, 20f,
                        0f, 0f, 0.86f, 0f, 24f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            EditFilter.CRISP -> cm.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1.22f, 0f, 0f, 0f, -18f,
                        0f, 1.22f, 0f, 0f, -18f,
                        0f, 0f, 1.22f, 0f, -18f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(cropped, 0f, 0f, paint)

        if (cropped != originalBmp) cropped.recycle()
        if (transformed != cropped) transformed.recycle()
        originalBmp.recycle()

        val settings = prefs.getSnapshot()
        val targetUuid = if (overwriteOriginal) item.uuid else UUID.randomUUID().toString()
        val preservePng = item.extension.equals("png", ignoreCase = true)
        val outExt = if (preservePng) "png" else "jpg"
        val outMime = if (preservePng) "image/png" else "image/jpeg"
        val tempFile = File(context.cacheDir, "edit_$targetUuid.$outExt")
        FileOutputStream(tempFile).use { fos ->
            if (preservePng) {
                resultBmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
            } else {
                resultBmp.compress(Bitmap.CompressFormat.JPEG, 96, fos)
            }
        }
        resultBmp.recycle()

        // Preserve EXIF tags from original source unless stripLocationOnImport is enabled
        if (!preservePng) {
            val tempOrigExif = if (item.encrypted) {
                File(context.cacheDir, "exif_src_${UUID.randomUUID()}.${item.extension.ifBlank { "jpg" }}").also { tmp ->
                    runCatching { CryptoManager.decryptFileToTempFile(source, tmp) }
                }
            } else null
            try {
                val exifSrcPath = (tempOrigExif ?: source).absolutePath
                MediaMetadataInspector.copyPreserveExif(
                    sourcePath = exifSrcPath,
                    destPath = tempFile.absolutePath,
                    stripGps = settings.stripLocationOnImport
                )
            } finally {
                tempOrigExif?.delete()
            }
        }

        val sha = storage.computeSha256(tempFile)
        if (overwriteOriginal) {
            storage.deleteThumbTiers(targetUuid)
        }
        val meta = storage.processMediaFile(
            plainTempFile = tempFile,
            uuid = targetUuid,
            mime = outMime,
            type = MediaType.IMAGE,
            extension = outExt,
            encryptThumb = settings.encryptFilesAtRest || settings.secureCache,
            thumbQuality = settings.effectiveThumbQuality,
            stripGps = settings.stripLocationOnImport,
            smartTagsEnabled = settings.smartTagsEnabled
        )

        val destFile = storage.mediaFileByUuid(targetUuid, outExt, settings.encryptFilesAtRest)
        val plainSize = tempFile.length()
        if (settings.encryptFilesAtRest) {
            FileInputStream(tempFile).use { CryptoManager.encryptStreamToFile(it, destFile, plainSize) }
            tempFile.delete()
        } else {
            tempFile.copyTo(destFile, overwrite = true)
            tempFile.delete()
        }
        if (overwriteOriginal && destFile.absolutePath != source.absolutePath && source.exists()) {
            source.delete()
        }

        val updated = if (overwriteOriginal) {
            item.copy(
                mime = outMime,
                extension = outExt,
                size = plainSize,
                width = meta.width,
                height = meta.height,
                hash = sha,
                phash = meta.phash,
                dominantColor = meta.dominantColor,
                paletteJson = meta.paletteJson,
                encrypted = settings.encryptFilesAtRest
            ).also { dao.updateMedia(it) }
        } else {
            val baseName = item.originalName.substringBeforeLast('.')
            val newItem = item.copy(
                id = 0,
                uuid = targetUuid,
                originalName = "${baseName}_edited.$outExt",
                mime = outMime,
                extension = outExt,
                size = plainSize,
                width = meta.width,
                height = meta.height,
                dateImported = System.currentTimeMillis(),
                hash = sha,
                phash = meta.phash,
                dominantColor = meta.dominantColor,
                paletteJson = meta.paletteJson,
                encrypted = settings.encryptFilesAtRest
            )
            val id = dao.insertMedia(newItem)
            newItem.copy(id = id)
        }
        updated
    }

    suspend fun exportCollageBitmap(
        album: Album,
        collageItems: List<CollageItem>,
        mediaMap: Map<Long, MediaItem>
    ): MediaItem? = withContext(Dispatchers.IO) {
        val width = 1080
        val height = 1620
        val outBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBmp)
        canvas.drawColor(0xFF0E0E14.toInt())

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 36f
            textAlign = Paint.Align.CENTER
        }
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x9916161C.toInt()
        }

        collageItems.sortedBy { it.z }.forEach { ci ->
            val cx = ci.x * width
            val cy = ci.y * height
            canvas.save()
            canvas.translate(cx, cy)
            canvas.rotate(ci.rotation)
            canvas.scale(ci.scale, ci.scale)

            val media = ci.mediaId?.let { mediaMap[it] }
            if (media != null) {
                val bmp = storage.loadThumbnailBitmap(media.uuid)
                if (bmp != null) {
                    val targetW = 360f
                    val targetH = targetW * (bmp.height.toFloat() / bmp.width.coerceAtLeast(1))
                    val rect = RectF(-targetW / 2f, -targetH / 2f, targetW / 2f, targetH / 2f)
                    canvas.drawBitmap(bmp, null, rect, paint)
                    bmp.recycle()
                }
            }
            if (ci.label.isNotBlank() || ci.emoji.isNotBlank()) {
                val txt = "${ci.emoji} ${ci.label}".trim()
                val tw = textPaint.measureText(txt)
                val pillRect = RectF(-tw / 2f - 28f, 110f, tw / 2f + 28f, 168f)
                canvas.drawRoundRect(pillRect, 28f, 28f, pillPaint)
                canvas.drawText(txt, 0f, 152f, textPaint)
            }
            canvas.restore()
        }

        val uuid = UUID.randomUUID().toString()
        val tempFile = File(context.cacheDir, "collage_$uuid.jpg")
        FileOutputStream(tempFile).use { outBmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        outBmp.recycle()

        val settings = prefs.getSnapshot()
        val sha = storage.computeSha256(tempFile)
        val meta = storage.processMediaFile(
            plainTempFile = tempFile,
            uuid = uuid,
            mime = "image/jpeg",
            type = MediaType.IMAGE,
            extension = "jpg",
            encryptThumb = settings.encryptFilesAtRest || settings.secureCache,
            thumbQuality = settings.effectiveThumbQuality,
            stripGps = false,
            smartTagsEnabled = true
        )
        val dest = storage.mediaFileByUuid(uuid, "jpg", settings.encryptFilesAtRest)
        val size = tempFile.length()
        if (settings.encryptFilesAtRest) {
            FileInputStream(tempFile).use { CryptoManager.encryptStreamToFile(it, dest, size) }
            tempFile.delete()
        } else {
            tempFile.copyTo(dest, overwrite = true)
            tempFile.delete()
        }

        val saved = MediaItem(
            uuid = uuid,
            originalName = "${album.name}_collage.jpg",
            mime = "image/jpeg",
            type = MediaType.IMAGE,
            extension = "jpg",
            size = size,
            width = width,
            height = height,
            dateTaken = System.currentTimeMillis(),
            dateImported = System.currentTimeMillis(),
            albumId = album.id,
            hash = sha,
            phash = meta.phash,
            tags = "collage,${album.name.lowercase()}",
            dominantColor = meta.dominantColor,
            paletteJson = meta.paletteJson,
            encrypted = settings.encryptFilesAtRest
        )
        val id = dao.insertMedia(saved)
        saved.copy(id = id)
    }

    suspend fun runCleanupScan(): CleanupReport = withContext(Dispatchers.IO) {
        val all = dao.getAllActiveMediaOnce()
        val exactGroups = all.filter { it.hash.isNotBlank() }
            .groupBy { it.hash }
            .values
            .filter { it.size > 1 }
            .toList()

        val visited = mutableSetOf<Long>()
        val nearGroups = mutableListOf<List<MediaItem>>()
        val images = all.filter { it.type == MediaType.IMAGE && it.phash != 0L }
        for (i in images.indices) {
            val a = images[i]
            if (a.id in visited) continue
            val group = mutableListOf(a)
            for (j in i + 1 until images.size) {
                val b = images[j]
                if (b.id in visited || a.hash == b.hash) continue
                if (VaultStorageManager.hammingDistance(a.phash, b.phash) <= 6) {
                    group.add(b)
                    visited.add(b.id)
                }
            }
            if (group.size > 1) {
                visited.add(a.id)
                nearGroups.add(group)
            }
        }

        val blurry = all.filter { it.type == MediaType.IMAGE && it.blurScore < 6.0f }
            .sortedBy { it.blurScore }
        val largeVideos = all.filter { it.type == MediaType.VIDEO && it.size > 35L * 1024L * 1024L }
            .sortedByDescending { it.size }

        CleanupReport(
            exactDuplicateGroups = exactGroups,
            nearDuplicateGroups = nearGroups,
            blurryItems = blurry,
            largeVideos = largeVideos
        )
    }

    suspend fun toggleAtRestEncryption(
        enable: Boolean,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): Int = withContext(Dispatchers.IO) {
        val all = dao.getAllMediaIncludingTrashedOnce().filter { it.encrypted != enable }
        val total = all.size
        var converted = 0
        for ((idx, item) in all.withIndex()) {
            onProgress(idx + 1, total)
            val oldFile = storage.mediaFileFor(item)
            if (!oldFile.exists()) continue
            val newFile = storage.mediaFileByUuid(item.uuid, item.extension, enable)
            if (enable) {
                val plainSize = CryptoManager.encryptFileInPlace(oldFile, newFile)
                oldFile.delete()
                dao.updateMedia(item.copy(encrypted = true, size = plainSize))
            } else {
                FileOutputStream(newFile).use { CryptoManager.decryptFileToStream(oldFile, it) }
                oldFile.delete()
                dao.updateMedia(item.copy(encrypted = false))
            }
            storage.deleteThumbTiers(item.uuid)
            converted++
        }
        prefs.setEncryptFilesAtRest(enable)
        converted
    }

    suspend fun resetEntireVault() = withContext(Dispatchers.IO) {
        storage.mediaDir.deleteRecursively()
        storage.thumbsDir.deleteRecursively()
        storage.backgroundsDir.deleteRecursively()
        storage.exportsDir.deleteRecursively()
        storage.mediaDir.mkdirs()
        storage.thumbsDir.mkdirs()
        storage.backgroundsDir.mkdirs()
        storage.exportsDir.mkdirs()
        storage.clearShareAndCameraCache()
        dao.wipeAllCollage()
        dao.wipeAllTags()
        dao.wipeAllMedia()
        dao.wipeAllAlbums()
        prefs.resetAllPreferences()
    }

    suspend fun createDownscaledBackgroundCopy(item: MediaItem): String? = withContext(Dispatchers.IO) {
        if (item.type != MediaType.IMAGE) return@withContext null
        val source = storage.mediaFileFor(item)
        if (!source.exists()) return@withContext null
        val dest = File(storage.backgroundsDir, "bg_vault_${item.uuid}_${System.currentTimeMillis()}.jpg")
        val tempPlain = if (item.encrypted) {
            File(context.cacheDir, "bg_dec_${UUID.randomUUID()}.${item.extension.ifBlank { "jpg" }}").also { tmp ->
                CryptoManager.decryptFileToTempFile(source, tmp)
            }
        } else null
        try {
            val plainFile = tempPlain ?: source
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(plainFile.absolutePath, opts)
            val maxEdge = maxOf(opts.outWidth, opts.outHeight).coerceAtLeast(1)
            var inSample = 1
            while (maxEdge / (inSample * 2) >= 1440) {
                inSample *= 2
            }
            val decoded = BitmapFactory.decodeFile(
                plainFile.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = inSample }
            ) ?: return@withContext null
            val longEdge = maxOf(decoded.width, decoded.height)
            val scaled = if (longEdge > 1440) {
                val ratio = 1440f / longEdge
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * ratio).toInt().coerceAtLeast(1),
                    (decoded.height * ratio).toInt().coerceAtLeast(1),
                    true
                ).also { if (it != decoded) decoded.recycle() }
            } else decoded
            FileOutputStream(dest).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, fos)
            }
            scaled.recycle()
            dest.absolutePath
        } catch (_: Exception) {
            null
        } finally {
            tempPlain?.delete()
        }
    }

    suspend fun copyCustomBackgroundImage(uri: Uri): String? = withContext(Dispatchers.IO) {
        val dest = File(storage.backgroundsDir, "custom_bg_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { output -> input.copyTo(output) }
        } ?: return@withContext null
        dest.absolutePath
    }
}
