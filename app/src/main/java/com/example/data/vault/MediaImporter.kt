package com.example.data.vault

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.data.db.Album
import com.example.data.db.MediaItem
import com.example.data.db.UmbraDao
import com.example.data.prefs.VaultPreferences
import com.example.data.security.CryptoManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

data class ImportProgressState(
    val isImporting: Boolean = false,
    val isFinished: Boolean = false,
    val isCancelled: Boolean = false,
    val current: Int = 0,
    val total: Int = 0,
    val currentFileName: String = "",
    val currentThumbUuid: String? = null,
    val bytesPerSecond: Long = 0L,
    val importedCount: Int = 0,
    val duplicatesSkipped: Int = 0,
    val failedCount: Int = 0,
    val importedIds: List<Long> = emptyList(),
    val sourceUrisForDeletion: List<Uri> = emptyList(),
    val targetAlbumName: String = "Unsorted",
    val lowStorageWarning: String? = null,
    val errorMessage: String? = null
)

class MediaImporter(
    private val context: Context,
    private val dao: UmbraDao,
    private val storage: VaultStorageManager,
    private val prefs: VaultPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    private val _state = MutableStateFlow(ImportProgressState())
    val state: StateFlow<ImportProgressState> = _state.asStateFlow()

    fun dismissResult() {
        _state.value = ImportProgressState()
    }

    fun cancelImport() {
        activeJob?.cancel()
        _state.update { it.copy(isImporting = false, isCancelled = true, isFinished = true) }
    }

    fun startImportUris(
        uris: List<Uri>,
        albumId: Long?, // null = Unsorted
        newAlbumName: String? = null,
        runInForegroundService: Boolean = true
    ) {
        if (uris.isEmpty()) return
        activeJob?.cancel()

        if (runInForegroundService) {
            runCatching {
                val intent = Intent(context, ImportForegroundService::class.java)
                context.startForegroundService(intent)
            }
        }

        activeJob = scope.launch {
            val settings = prefs.getSnapshot()
            var destinationAlbumId = albumId
            var albumDisplayName = "Unsorted"

            if (!newAlbumName.isNullOrBlank()) {
                val newAlbum = Album(name = newAlbumName.trim())
                destinationAlbumId = dao.insertAlbum(newAlbum)
                albumDisplayName = newAlbum.name
            } else if (destinationAlbumId != null && destinationAlbumId > 0) {
                albumDisplayName = dao.getAlbumById(destinationAlbumId)?.name ?: "Album"
            } else {
                destinationAlbumId = null
            }

            // Remember last destination
            prefs.setDefaultDestinationAlbumId(destinationAlbumId ?: -1L)

            val availBytes = storage.availableInternalBytes()
            val lowStorageMsg = if (availBytes < 250L * 1024L * 1024L) {
                "Low device storage (${availBytes / (1024 * 1024)} MB free). Large imports may fail."
            } else null

            _state.value = ImportProgressState(
                isImporting = true,
                total = uris.size,
                targetAlbumName = albumDisplayName,
                lowStorageWarning = lowStorageMsg
            )

            val importedIds = mutableListOf<Long>()
            val sourceUrisToDelete = mutableListOf<Uri>()
            var duplicatesSkipped = 0
            var failedCount = 0
            val buffer = ByteArray(1024 * 1024) // 1MB streaming buffer for 4GB+ videos

            try {
                for ((index, uri) in uris.withIndex()) {
                    if (!isActive) throw CancellationException()

                    val (rawName, declaredMime, declaredSize) = resolveUriInfo(uri)
                    _state.update {
                        it.copy(
                            current = index + 1,
                            currentFileName = rawName
                        )
                    }

                    val uuid = UUID.randomUUID().toString()
                    val tempPlainFile = File(context.cacheDir, "import_tmp_$uuid")
                    var importedSuccess = false

                    try {
                        val digest = MessageDigest.getInstance("SHA-256")
                        var copiedBytes = 0L
                        val startNs = System.nanoTime()
                        var headerSample = ByteArray(0)

                        context.contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(tempPlainFile).use { output ->
                                while (true) {
                                    if (!isActive) throw CancellationException()
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    if (headerSample.isEmpty()) {
                                        headerSample = buffer.copyOf(minOf(read, 64))
                                    }
                                    output.write(buffer, 0, read)
                                    digest.update(buffer, 0, read)
                                    copiedBytes += read
                                    val elapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                                    val speed = (copiedBytes / elapsedSec).toLong()
                                    _state.update { it.copy(bytesPerSecond = speed) }
                                }
                            }
                        } ?: throw IllegalStateException("Cannot open URI: $uri")

                        val sha256 = digest.digest().joinToString("") { "%02x".format(it) }

                        if (settings.skipDuplicates && dao.findByHash(sha256) != null) {
                            duplicatesSkipped++
                            tempPlainFile.delete()
                            _state.update { it.copy(duplicatesSkipped = duplicatesSkipped) }
                            continue
                        }

                        val (mime, mediaType, extension) = storage.detectMimeAndType(headerSample, declaredMime, rawName)
                        val metadata = storage.processMediaFile(
                            plainTempFile = tempPlainFile,
                            uuid = uuid,
                            mime = mime,
                            type = mediaType,
                            extension = extension,
                            encryptThumb = settings.encryptFilesAtRest || settings.secureCache,
                            thumbQuality = settings.effectiveThumbQuality,
                            stripGps = settings.stripLocationOnImport,
                            smartTagsEnabled = settings.smartTagsEnabled
                        )

                        val destFile = storage.mediaFileByUuid(uuid, extension, settings.encryptFilesAtRest)
                        if (settings.encryptFilesAtRest) {
                            FileInputStream(tempPlainFile).use { fis ->
                                CryptoManager.encryptStreamToFile(fis, destFile, copiedBytes)
                            }
                            tempPlainFile.delete()
                        } else {
                            if (!tempPlainFile.renameTo(destFile)) {
                                tempPlainFile.copyTo(destFile, overwrite = true)
                                tempPlainFile.delete()
                            }
                        }

                        val item = MediaItem(
                            uuid = uuid,
                            originalName = rawName,
                            mime = mime,
                            type = mediaType,
                            extension = extension,
                            size = copiedBytes.takeIf { it > 0 } ?: declaredSize,
                            width = metadata.width,
                            height = metadata.height,
                            duration = metadata.durationMs,
                            dateTaken = metadata.dateTakenMs,
                            dateImported = System.currentTimeMillis(),
                            albumId = destinationAlbumId,
                            hash = sha256,
                            phash = metadata.phash,
                            tags = metadata.autoTags.joinToString(","),
                            dominantColor = metadata.dominantColor,
                            paletteJson = metadata.paletteJson,
                            encrypted = settings.encryptFilesAtRest,
                            gpsLat = metadata.gpsLat,
                            gpsLon = metadata.gpsLon,
                            blurScore = metadata.blurScore
                        )
                        val rowId = dao.insertMedia(item)
                        importedIds.add(rowId)
                        sourceUrisToDelete.add(uri)
                        importedSuccess = true

                        // Set cover if album had none
                        if (destinationAlbumId != null) {
                            val album = dao.getAlbumById(destinationAlbumId)
                            if (album != null && album.coverMediaId == null) {
                                dao.updateAlbum(album.copy(coverMediaId = rowId))
                            }
                        }

                        _state.update {
                            it.copy(
                                importedCount = importedIds.size,
                                currentThumbUuid = uuid,
                                importedIds = importedIds.toList()
                            )
                        }
                    } catch (e: CancellationException) {
                        tempPlainFile.delete()
                        throw e
                    } catch (_: Exception) {
                        tempPlainFile.delete()
                        if (!importedSuccess) failedCount++
                    }
                }

                _state.update {
                    it.copy(
                        isImporting = false,
                        isFinished = true,
                        importedCount = importedIds.size,
                        duplicatesSkipped = duplicatesSkipped,
                        failedCount = failedCount,
                        importedIds = importedIds.toList(),
                        sourceUrisForDeletion = if (settings.autoPromptRemoveOriginals) sourceUrisToDelete.toList() else emptyList()
                    )
                }
            } catch (_: CancellationException) {
                _state.update {
                    it.copy(
                        isImporting = false,
                        isCancelled = true,
                        isFinished = true,
                        importedCount = importedIds.size,
                        duplicatesSkipped = duplicatesSkipped,
                        importedIds = importedIds.toList()
                    )
                }
            } finally {
                runCatching {
                    context.stopService(Intent(context, ImportForegroundService::class.java))
                }
            }
        }
    }

    fun collectUrisFromFolderTree(treeUri: Uri): Pair<String, List<Uri>> {
        val docTree = DocumentFile.fromTreeUri(context, treeUri)
        val folderName = docTree?.name ?: "Imported Folder"
        val collected = mutableListOf<Uri>()
        fun walk(dir: DocumentFile?) {
            dir?.listFiles()?.forEach { file ->
                if (file.isDirectory) {
                    walk(file)
                } else if (file.isFile) {
                    collected.add(file.uri)
                }
            }
        }
        walk(docTree)
        return folderName to collected
    }

    private fun resolveUriInfo(uri: Uri): Triple<String, String?, Long> {
        var name = "media_${System.currentTimeMillis()}"
        var size = 0L
        val mime = context.contentResolver.getType(uri)
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        return Triple(name, mime, size)
    }
}
