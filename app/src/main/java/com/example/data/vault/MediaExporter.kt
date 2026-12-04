package com.example.data.vault

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.db.Album
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.db.UmbraDao
import com.example.data.security.CryptoManager
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupManifest(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val albums: List<BackupAlbum> = emptyList(),
    val media: List<BackupMedia> = emptyList()
)

@Serializable
data class BackupAlbum(
    val oldId: Long,
    val name: String,
    val description: String,
    val colorTag: Int,
    val pinned: Boolean
)

@Serializable
data class BackupMedia(
    val uuid: String,
    val originalName: String,
    val mime: String,
    val type: String,
    val extension: String,
    val size: Long,
    val width: Int,
    val height: Int,
    val duration: Long,
    val dateTaken: Long,
    val dateImported: Long,
    val oldAlbumId: Long?,
    val isFavorite: Boolean,
    val hash: String,
    val phash: Long,
    val tags: String,
    val dominantColor: Int,
    val paletteJson: String
)

data class BackupRestoreSummary(
    val restoredCount: Int,
    val skippedDuplicates: Int
)

class MediaExporter(
    private val context: Context,
    private val dao: UmbraDao,
    private val storage: VaultStorageManager
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun exportToGallery(
        items: List<MediaItem>,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): Int = exportToGalleryDetailed(items, onProgress).size

    fun exportToGalleryDetailed(
        items: List<MediaItem>,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): List<Long> {
        val exportedIds = mutableListOf<Long>()
        val total = items.size
        for ((idx, item) in items.withIndex()) {
            onProgress(idx + 1, total)
            val source = storage.mediaFileFor(item)
            if (!source.exists()) continue

            val isVideo = item.type == MediaType.VIDEO
            val collection = if (isVideo) {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val subFolder = if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
            val dateTaken = item.dateTaken.takeIf { it > 0L } ?: item.dateImported
            val dateModifiedSec = (dateTaken / 1000L).coerceAtLeast(1L)

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, item.originalName)
                put(MediaStore.MediaColumns.MIME_TYPE, item.mime)
                put(MediaStore.MediaColumns.DATE_TAKEN, dateTaken)
                put(MediaStore.MediaColumns.DATE_ADDED, dateModifiedSec)
                put(MediaStore.MediaColumns.DATE_MODIFIED, dateModifiedSec)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "$subFolder/UMBRA Export")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val uri = context.contentResolver.insert(collection, values) ?: continue
            try {
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    CryptoManager.decryptFileToStream(source, os)
                } ?: throw IllegalStateException("Could not open gallery output stream")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    context.contentResolver.update(uri, values, null, null)
                }
                exportedIds.add(item.id)
            } catch (_: Exception) {
                runCatching { context.contentResolver.delete(uri, null, null) }
            }
        }
        return exportedIds
    }

    fun exportAlbumZipToUri(albumName: String, items: List<MediaItem>, targetUri: Uri): Int {
        var count = 0
        context.contentResolver.openOutputStream(targetUri)?.use { out ->
            ZipOutputStream(BufferedOutputStream(out)).use { zip ->
                val usedNames = mutableSetOf<String>()
                for (item in items) {
                    val file = storage.mediaFileFor(item)
                    if (!file.exists()) continue
                    var entryName = item.originalName.ifBlank { "${item.uuid}.${item.extension}" }
                    if (!usedNames.add(entryName)) {
                        entryName = "${item.uuid.take(6)}_$entryName"
                    }
                    zip.putNextEntry(ZipEntry(entryName))
                    CryptoManager.decryptFileToStream(file, zip)
                    zip.closeEntry()
                    count++
                }
            }
        }
        return count
    }

    fun prepareShareUri(item: MediaItem): Uri? {
        val file = storage.mediaFileFor(item)
        if (!file.exists()) return null
        val shareFile = File(storage.shareTempDir, item.originalName.ifBlank { "${item.uuid}.${item.extension}" })
        CryptoManager.decryptFileToTempFile(file, shareFile)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shareFile)
    }

    fun prepareMultipleShareUris(items: List<MediaItem>): ArrayList<Uri> {
        val list = ArrayList<Uri>()
        items.forEach { item ->
            prepareShareUri(item)?.let { list.add(it) }
        }
        return list
    }

    suspend fun exportEncryptedUmbraBackup(
        targetUri: Uri,
        password: String,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): Int {
        val albums = dao.getAllAlbumsOnce()
        val media = dao.getAllActiveMediaOnce()
        val manifest = BackupManifest(
            albums = albums.map {
                BackupAlbum(it.id, it.name, it.description, it.colorTag, it.pinned)
            },
            media = media.map {
                BackupMedia(
                    uuid = it.uuid,
                    originalName = it.originalName,
                    mime = it.mime,
                    type = it.type,
                    extension = it.extension,
                    size = it.size,
                    width = it.width,
                    height = it.height,
                    duration = it.duration,
                    dateTaken = it.dateTaken,
                    dateImported = it.dateImported,
                    oldAlbumId = it.albumId,
                    isFavorite = it.isFavorite,
                    hash = it.hash,
                    phash = it.phash,
                    tags = it.tags,
                    dominantColor = it.dominantColor,
                    paletteJson = it.paletteJson
                )
            }
        )

        val tempZip = File(context.cacheDir, "backup_plain_${UUID.randomUUID()}.zip")
        try {
            val total = media.size
            ZipOutputStream(BufferedOutputStream(FileOutputStream(tempZip))).use { zip ->
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write(json.encodeToString(manifest).toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                for ((index, item) in media.withIndex()) {
                    onProgress(index + 1, total)
                    val f = storage.mediaFileFor(item)
                    if (!f.exists()) continue
                    zip.putNextEntry(ZipEntry("media/${item.uuid}.${item.extension}"))
                    CryptoManager.decryptFileToStream(f, zip)
                    zip.closeEntry()
                }
            }

            context.contentResolver.openOutputStream(targetUri)?.use { os ->
                BufferedInputStream(FileInputStream(tempZip)).use { fis ->
                    CryptoManager.encryptBackupStream(fis, os, password)
                }
            } ?: throw IllegalStateException("Could not open backup output destination")
        } finally {
            tempZip.delete()
        }
        return media.size
    }

    suspend fun importEncryptedUmbraBackup(
        sourceUri: Uri,
        password: String,
        encryptAtRest: Boolean,
        thumbQuality: Int = 80,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): BackupRestoreSummary {
        val tempZip = File(context.cacheDir, "restore_plain_${UUID.randomUUID()}.zip")
        val tempExtractDir = File(context.cacheDir, "restore_extract_${UUID.randomUUID()}").apply { mkdirs() }
        var restored = 0
        var skippedDuplicates = 0
        try {
            // Decrypt backup FIRST so wrong password fails immediately before touching DB
            try {
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    BufferedOutputStream(FileOutputStream(tempZip)).use { fos ->
                        CryptoManager.decryptBackupStream(BufferedInputStream(input), fos, password)
                    }
                } ?: throw IllegalStateException("Cannot open backup file")
            } catch (e: Exception) {
                throw IllegalArgumentException("Wrong password or corrupted backup file", e)
            }

            ZipInputStream(BufferedInputStream(FileInputStream(tempZip))).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val outFile = File(tempExtractDir, entry.name)
                    if (!outFile.canonicalPath.startsWith(tempExtractDir.canonicalPath)) {
                        throw SecurityException("Invalid zip entry")
                    }
                    if (!entry.isDirectory) {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos -> zip.copyTo(fos) }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }

            val manifestFile = File(tempExtractDir, "manifest.json")
            if (!manifestFile.exists()) {
                throw IllegalArgumentException("Wrong password or corrupted backup file")
            }
            val manifest = json.decodeFromString<BackupManifest>(manifestFile.readText())

            val existingAlbumsByName = dao.getAllAlbumsOnce().associateBy { it.name.lowercase() }
            val albumIdMap = mutableMapOf<Long, Long>()
            for (alb in manifest.albums) {
                val existing = existingAlbumsByName[alb.name.lowercase()]
                val mappedId = existing?.id ?: dao.insertAlbum(
                    Album(
                        name = alb.name,
                        description = alb.description,
                        colorTag = alb.colorTag,
                        pinned = alb.pinned
                    )
                )
                albumIdMap[alb.oldId] = mappedId
            }

            val total = manifest.media.size
            for ((index, m) in manifest.media.withIndex()) {
                onProgress(index + 1, total)
                if (m.hash.isNotBlank() && dao.findByHash(m.hash) != null) {
                    skippedDuplicates++
                    continue
                }
                val extracted = File(tempExtractDir, "media/${m.uuid}.${m.extension}")
                if (!extracted.exists()) continue

                val newUuid = UUID.randomUUID().toString()
                val destFile = storage.mediaFileByUuid(newUuid, m.extension, encryptAtRest)
                if (encryptAtRest) {
                    CryptoManager.encryptFileInPlace(extracted, destFile)
                } else {
                    extracted.copyTo(destFile, overwrite = true)
                }
                val meta = storage.processMediaFile(
                    plainTempFile = extracted,
                    uuid = newUuid,
                    mime = m.mime,
                    type = m.type,
                    extension = m.extension,
                    encryptThumb = encryptAtRest,
                    thumbQuality = thumbQuality,
                    stripGps = false,
                    smartTagsEnabled = false
                )

                val newAlbumId = m.oldAlbumId?.let { albumIdMap[it] }
                dao.insertMedia(
                    MediaItem(
                        uuid = newUuid,
                        originalName = m.originalName,
                        mime = m.mime,
                        type = m.type,
                        extension = m.extension,
                        size = m.size,
                        width = m.width,
                        height = m.height,
                        duration = m.duration,
                        dateTaken = m.dateTaken,
                        dateImported = System.currentTimeMillis(),
                        albumId = newAlbumId,
                        isFavorite = m.isFavorite,
                        hash = m.hash,
                        phash = m.phash,
                        tags = m.tags,
                        dominantColor = m.dominantColor,
                        paletteJson = m.paletteJson.ifBlank { meta.paletteJson },
                        encrypted = encryptAtRest
                    )
                )
                restored++
            }
        } finally {
            tempZip.delete()
            tempExtractDir.deleteRecursively()
        }
        return BackupRestoreSummary(restoredCount = restored, skippedDuplicates = skippedDuplicates)
    }
}
