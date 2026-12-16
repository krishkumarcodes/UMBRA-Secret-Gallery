package com.example.data.vault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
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
import java.nio.ByteBuffer
import java.util.UUID

object TrashPolicy {
    const val RETENTION_MS: Long = 30L * 24L * 60L * 60L * 1000L

    fun cutoffTimestampMs(nowMs: Long = System.currentTimeMillis()): Long =
        nowMs - RETENTION_MS

    fun isExpired(trashedAtMs: Long?, nowMs: Long = System.currentTimeMillis()): Boolean =
        trashedAtMs != null && trashedAtMs < cutoffTimestampMs(nowMs)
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
                    "DATE_IMPORTED", "IMPORTED" -> dao.pagingAllActiveImported()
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
        @Suppress("UNUSED_PARAMETER") pin: String? = null
    ): Long {
        val album = Album(
            name = name.trim(),
            description = description.trim(),
            colorTag = colorTag,
            backgroundType = backgroundType,
            backgroundRef = backgroundRef,
            locked = false,
            pinHash = "",
            pinSalt = ""
        )
        return dao.insertAlbum(album)
    }

    suspend fun updateAlbum(album: Album) = dao.updateAlbum(album)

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

    suspend fun moveToTrash(ids: List<Long>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        ids.chunked(500).forEach { chunk ->
            dao.moveToTrash(chunk, now)
        }
    }

    suspend fun restoreFromTrash(ids: List<Long>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        ids.chunked(500).forEach { chunk ->
            dao.restoreFromTrash(chunk)
        }
    }

    suspend fun permanentlyDelete(items: List<MediaItem>) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val secure = prefs.getSnapshot().secureDeleteEnabled
        items.forEach { storage.deleteMediaFiles(it, secureDelete = secure) }
        items.map { it.id }.chunked(500).forEach { chunk ->
            dao.deleteMediaByIds(chunk)
        }
    }

    suspend fun emptyTrash() = withContext(Dispatchers.IO) {
        val all = dao.getAllMediaIncludingTrashedOnce().filter { it.isTrashed }
        permanentlyDelete(all)
    }

    suspend fun purgeExpiredTrash(): Int = withContext(Dispatchers.IO) {
        val cutoff = TrashPolicy.cutoffTimestampMs()
        val expired = dao.getExpiredTrash(cutoff)
        val secure = prefs.getSnapshot().secureDeleteEnabled
        expired.forEach { storage.deleteMediaFiles(it, secureDelete = secure) }
        dao.purgeExpiredTrash(cutoff)
    }

    suspend fun toggleFavorite(item: MediaItem) = withContext(Dispatchers.IO) {
        dao.setFavorites(listOf(item.id), !item.isFavorite)
    }

    suspend fun setFavorites(ids: List<Long>, favorite: Boolean) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        ids.chunked(500).forEach { chunk ->
            dao.setFavorites(chunk, favorite)
        }
    }

    suspend fun moveMediaToAlbum(ids: List<Long>, albumId: Long?) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        ids.chunked(500).forEach { chunk ->
            dao.moveMediaToAlbum(chunk, albumId)
        }
    }

    suspend fun renameMedia(mediaId: Long, newName: String) = withContext(Dispatchers.IO) {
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

    suspend fun addTagToMultipleMedia(mediaIds: List<Long>, tagRaw: String): Int = withContext(Dispatchers.IO) {
        val clean = TagRules.normalizeTag(tagRaw)
        if (clean.isEmpty() || mediaIds.isEmpty()) return@withContext 0
        dao.insertTag(Tag(name = clean))
        val tag = dao.getTagByName(clean)
        var updatedCount = 0
        for (mediaId in mediaIds) {
            val existing = dao.getMediaById(mediaId) ?: continue
            val currentTags = TagRules.parseTags(existing.tags)
            if (clean in currentTags || currentTags.size >= TagRules.MAX_TAGS_PER_ITEM) continue
            val nextTags = TagRules.normalizeTagList(currentTags + clean)
            dao.updateMediaTags(mediaId, nextTags.joinToString(","))
            if (tag != null) {
                dao.insertMediaTagCrossRef(MediaTagCrossRef(mediaId = mediaId, tagId = tag.id))
            }
            updatedCount++
        }
        updatedCount
    }

    suspend fun removeTagFromMultipleMedia(mediaIds: List<Long>, tagRaw: String): Int = withContext(Dispatchers.IO) {
        val clean = TagRules.normalizeTag(tagRaw)
        if (clean.isEmpty() || mediaIds.isEmpty()) return@withContext 0
        var updatedCount = 0
        for (mediaId in mediaIds) {
            val existing = dao.getMediaById(mediaId) ?: continue
            val currentTags = TagRules.parseTags(existing.tags)
            if (clean !in currentTags) continue
            val nextTags = currentTags.filterNot { it == clean }
            dao.updateMediaTags(mediaId, nextTags.joinToString(","))
            dao.clearTagsForMedia(mediaId)
            for (tName in nextTags) {
                val t = dao.getTagByName(tName) ?: continue
                dao.insertMediaTagCrossRef(MediaTagCrossRef(mediaId = mediaId, tagId = t.id))
            }
            updatedCount++
        }
        updatedCount
    }

    suspend fun removeLocationData(item: MediaItem): MediaItem? = withContext(Dispatchers.IO) {
        val secure = prefs.getSnapshot().secureDeleteEnabled
        val updated = metadataInspector.stripLocationData(item, secureDelete = secure) ?: return@withContext null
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
        flipVertical: Boolean = false,
        brightness: Float, // -100..100
        contrast: Float,   // -100..100
        saturation: Float, // -100..100
        filter: EditFilter,
        filterIntensity: Float = 1f,
        cropNormalized: RectF?, // 0..1
        overwriteOriginal: Boolean
    ): MediaItem? = withContext(Dispatchers.IO) {
        val access = storage.fileAccess
        if (!access.exists(item) || item.type != MediaType.IMAGE) return@withContext null
        val settings = prefs.getSnapshot()
        val targetMode = when {
            settings.encryptFilesAtRest -> com.example.data.db.StorageMode.AES
            settings.shieldStorageEnabled -> com.example.data.db.StorageMode.SHIELD
            else -> com.example.data.db.StorageMode.PLAIN
        }

        val tempPlainSource = access.createOpaqueWorkTempFile(item.extension.ifBlank { "jpg" })
        var tempEditOut: File? = null
        try {
            access.openInputStream(item).use { ins ->
                FileOutputStream(tempPlainSource).use { fos -> ins.copyTo(fos, 65_536) }
            }

            var originalBmp: Bitmap? = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(tempPlainSource)
                originalBmp = runCatching {
                    ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                }.getOrNull()
            }

            if (originalBmp == null) {
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val rawBmp = BitmapFactory.decodeFile(tempPlainSource.absolutePath, opts)
                    ?: return@withContext null
                val exifOrientation = runCatching {
                    ExifInterface(tempPlainSource.absolutePath)
                        .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                originalBmp = OriginalImageDecoder.rotateBitmapByExif(rawBmp, exifOrientation)
            }

            val matrix = Matrix().apply {
                val sx = if (flipHorizontal) -1f else 1f
                val sy = if (flipVertical) -1f else 1f
                if (sx != 1f || sy != 1f) postScale(sx, sy)
                if (rotationDegrees != 0f) postRotate(rotationDegrees)
            }
            val transformed = if (!matrix.isIdentity) {
                Bitmap.createBitmap(originalBmp, 0, 0, originalBmp.width, originalBmp.height, matrix, true).also {
                    if (it != originalBmp) originalBmp.recycle()
                }
            } else originalBmp

            val cropped = if (cropNormalized != null) {
                val l = (cropNormalized.left * transformed.width).toInt().coerceIn(0, transformed.width - 1)
                val t = (cropNormalized.top * transformed.height).toInt().coerceIn(0, transformed.height - 1)
                val w = (cropNormalized.width() * transformed.width).toInt().coerceIn(1, transformed.width - l)
                val h = (cropNormalized.height() * transformed.height).toInt().coerceIn(1, transformed.height - t)
                Bitmap.createBitmap(transformed, l, t, w, h).also {
                    if (it != transformed) transformed.recycle()
                }
            } else transformed

            val resultBmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && cropped.colorSpace != null) {
                Bitmap.createBitmap(
                    cropped.width,
                    cropped.height,
                    Bitmap.Config.ARGB_8888,
                    cropped.hasAlpha(),
                    cropped.colorSpace!!
                )
            } else {
                Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
            }
            val canvas = Canvas(resultBmp)
            val cmArray = EditorColorMath.buildColorMatrixArray(
                brightnessSlider = brightness,
                contrastSlider = contrast,
                saturationSlider = saturation,
                filter = filter,
                filterIntensity = filterIntensity
            )
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix(cmArray))
            }
            canvas.drawBitmap(cropped, 0f, 0f, paint)
            cropped.recycle()

            val targetUuid = if (overwriteOriginal) item.uuid else UUID.randomUUID().toString()
            val srcExt = item.extension.lowercase()
            val preservePng = srcExt == "png"
            val preserveWebp = srcExt == "webp"
            val outExt = when {
                preservePng -> "png"
                preserveWebp -> "webp"
                else -> "jpg"
            }
            val outMime = when {
                preservePng -> "image/png"
                preserveWebp -> "image/webp"
                else -> "image/jpeg"
            }
            val tempFile = access.createOpaqueWorkTempFile(outExt).also { tempEditOut = it }
            FileOutputStream(tempFile).use { fos ->
                when {
                    preservePng -> resultBmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                    preserveWebp -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            resultBmp.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 100, fos)
                        } else {
                            @Suppress("DEPRECATION")
                            resultBmp.compress(Bitmap.CompressFormat.WEBP, 100, fos)
                        }
                    }
                    else -> resultBmp.compress(Bitmap.CompressFormat.JPEG, 95, fos)
                }
            }
            resultBmp.recycle()

            if (!preservePng) {
                MediaMetadataInspector.copyPreserveExif(
                    sourcePath = tempPlainSource.absolutePath,
                    destPath = tempFile.absolutePath,
                    stripGps = settings.stripLocationOnImport
                )
            }

            if (overwriteOriginal) {
                storage.deleteThumbTiers(targetUuid, secureDelete = settings.secureDeleteEnabled)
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

            val oldSource = access.resolveExistingMediaFile(item)
            val written = access.writePlainFileToTargetModeAtomic(tempFile, targetMode)
            if (overwriteOriginal && oldSource != null && oldSource.absolutePath != written.file.absolutePath) {
                access.secureDeleteFile(oldSource, settings.secureDeleteEnabled)
            }

            if (overwriteOriginal) {
                item.copy(
                    mime = outMime,
                    extension = outExt,
                    size = written.plainSize,
                    width = meta.width,
                    height = meta.height,
                    hash = written.sha256,
                    phash = meta.phash,
                    dominantColor = meta.dominantColor,
                    paletteJson = meta.paletteJson,
                    encrypted = targetMode == com.example.data.db.StorageMode.AES,
                    storageMode = targetMode,
                    shieldSeed = written.shieldSeed,
                    shieldRegion = written.shieldRegion,
                    physicalName = written.physicalName
                ).also { dao.updateMedia(it) }
            } else {
                val baseName = item.originalName.substringBeforeLast('.')
                val newItem = item.copy(
                    id = 0,
                    uuid = targetUuid,
                    originalName = "${baseName}_edited.$outExt",
                    mime = outMime,
                    extension = outExt,
                    size = written.plainSize,
                    width = meta.width,
                    height = meta.height,
                    dateImported = System.currentTimeMillis(),
                    hash = written.sha256,
                    phash = meta.phash,
                    dominantColor = meta.dominantColor,
                    paletteJson = meta.paletteJson,
                    encrypted = targetMode == com.example.data.db.StorageMode.AES,
                    storageMode = targetMode,
                    shieldSeed = written.shieldSeed,
                    shieldRegion = written.shieldRegion,
                    physicalName = written.physicalName
                )
                val id = dao.insertMedia(newItem)
                newItem.copy(id = id)
            }
        } finally {
            access.secureDeleteFile(tempPlainSource, settings.secureDeleteEnabled)
            tempEditOut?.let { access.secureDeleteFile(it, settings.secureDeleteEnabled) }
        }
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
        val access = storage.fileAccess
        val settings = prefs.getSnapshot()
        val targetMode = when {
            settings.encryptFilesAtRest -> com.example.data.db.StorageMode.AES
            settings.shieldStorageEnabled -> com.example.data.db.StorageMode.SHIELD
            else -> com.example.data.db.StorageMode.PLAIN
        }
        val tempFile = access.createOpaqueWorkTempFile("jpg")
        try {
            FileOutputStream(tempFile).use { outBmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            outBmp.recycle()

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
            val written = access.writePlainFileToTargetModeAtomic(tempFile, targetMode)

            val saved = MediaItem(
                uuid = uuid,
                originalName = "${album.name}_collage.jpg",
                mime = "image/jpeg",
                type = MediaType.IMAGE,
                extension = "jpg",
                size = written.plainSize,
                width = width,
                height = height,
                dateTaken = System.currentTimeMillis(),
                dateImported = System.currentTimeMillis(),
                albumId = album.id,
                hash = written.sha256,
                phash = meta.phash,
                tags = "collage,${album.name.lowercase()}",
                dominantColor = meta.dominantColor,
                paletteJson = meta.paletteJson,
                encrypted = targetMode == com.example.data.db.StorageMode.AES,
                storageMode = targetMode,
                shieldSeed = written.shieldSeed,
                shieldRegion = written.shieldRegion,
                physicalName = written.physicalName
            )
            val id = dao.insertMedia(saved)
            saved.copy(id = id)
        } finally {
            access.secureDeleteFile(tempFile, settings.secureDeleteEnabled)
        }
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
        val access = storage.fileAccess
        val settings = prefs.getSnapshot()
        val targetMode = when {
            enable -> com.example.data.db.StorageMode.AES
            settings.shieldStorageEnabled -> com.example.data.db.StorageMode.SHIELD
            else -> com.example.data.db.StorageMode.PLAIN
        }
        val all = dao.getAllMediaIncludingTrashedOnce().filter {
            it.encrypted != enable || it.storageMode != targetMode || it.physicalName.isBlank()
        }
        val total = all.size
        var converted = 0
        for ((idx, item) in all.withIndex()) {
            onProgress(idx + 1, total)
            val oldFile = access.resolveExistingMediaFile(item) ?: continue
            val written = access.openInputStream(item).use { ins ->
                access.writeNewMediaFromStreamAtomic(
                    input = ins,
                    targetMode = targetMode
                )
            }
            dao.commitStorageMigrationRow(
                id = item.id,
                storageMode = written.storageMode,
                shieldSeed = written.shieldSeed,
                shieldRegion = written.shieldRegion,
                physicalName = written.physicalName,
                encrypted = enable,
                size = written.plainSize.takeIf { it > 0L } ?: item.size
            )
            if (oldFile.absolutePath != written.file.absolutePath) {
                access.secureDeleteFile(oldFile, settings.secureDeleteEnabled)
            }
            storage.deleteThumbTiers(item.uuid, secureDelete = settings.secureDeleteEnabled)
            converted++
        }
        prefs.setEncryptFilesAtRest(enable)
        converted
    }

    suspend fun resetEntireVault() = withContext(Dispatchers.IO) {
        val secure = runCatching { prefs.getSnapshot().secureDeleteEnabled }.getOrDefault(true)
        storage.fileAccess.wipeAllVaultStorage(secureDelete = secure)
        dao.wipeAllCollage()
        dao.wipeAllTags()
        dao.wipeAllMedia()
        dao.wipeAllAlbums()
        prefs.resetAllPreferences()
    }

    suspend fun createDownscaledBackgroundCopy(item: MediaItem): String? = withContext(Dispatchers.IO) {
        if (item.type != MediaType.IMAGE) return@withContext null
        val access = storage.fileAccess
        if (!access.exists(item)) return@withContext null
        val dest = File(storage.backgroundsDir, "bg_${com.example.data.security.ShieldScrambler.generateOpaqueHexName(12)}.jpg")
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            access.openProxyFd(item)?.use { pfd ->
                BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, bounds)
            } ?: access.openInputStream(item).use { s ->
                BitmapFactory.decodeStream(s, null, bounds)
            }
            val maxEdge = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            var inSample = 1
            while (maxEdge / (inSample * 2) >= 1440) {
                inSample *= 2
            }
            val decOpts = BitmapFactory.Options().apply { inSampleSize = inSample }
            val decoded = access.openProxyFd(item)?.use { pfd ->
                BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, decOpts)
            } ?: access.openInputStream(item).use { s ->
                BitmapFactory.decodeStream(s, null, decOpts)
            } ?: return@withContext null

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
            access.setOwnerFilePermissions(dest)
            scaled.recycle()
            dest.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    suspend fun copyCustomBackgroundImage(uri: Uri): String? = withContext(Dispatchers.IO) {
        val access = storage.fileAccess
        val dest = File(storage.backgroundsDir, "bg_${com.example.data.security.ShieldScrambler.generateOpaqueHexName(12)}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { output -> input.copyTo(output) }
        } ?: return@withContext null
        access.setOwnerFilePermissions(dest)
        dest.absolutePath
    }
}
