package com.example.data.vault

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import androidx.exifinterface.media.ExifInterface
import com.example.data.db.Album
import com.example.data.db.MediaItem
import com.example.data.db.MediaType
import com.example.data.db.StorageMode
import com.example.data.db.UmbraDao
import com.example.data.prefs.VaultPreferences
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
import java.io.FilterInputStream
import java.io.InputStream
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
            val targetMode = when {
                settings.encryptFilesAtRest -> StorageMode.AES
                settings.shieldStorageEnabled -> StorageMode.SHIELD
                else -> StorageMode.PLAIN
            }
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
            val access = storage.fileAccess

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
                    var writtenResult: VaultFileAccess.AtomicWriteResult? = null
                    var importedSuccess = false

                    try {
                        val startNs = System.nanoTime()
                        var lastProgressUpdateNs = startNs

                        context.contentResolver.openInputStream(uri)?.use { rawInput ->
                            val cancelAwareInput = object : FilterInputStream(rawInput) {
                                override fun read(b: ByteArray, off: Int, len: Int): Int {
                                    if (!isActive) throw CancellationException()
                                    return super.read(b, off, len)
                                }
                            }
                            writtenResult = access.writeNewMediaFromStreamAtomic(
                                input = cancelAwareInput,
                                targetMode = targetMode,
                                onBytesProgress = { copiedBytes ->
                                    val nowNs = System.nanoTime()
                                    if (nowNs - lastProgressUpdateNs >= 100_000_000L) {
                                        lastProgressUpdateNs = nowNs
                                        val elapsedSec = ((nowNs - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                                        val speed = (copiedBytes / elapsedSec).toLong()
                                        _state.update { it.copy(bytesPerSecond = speed) }
                                    }
                                }
                            )
                        } ?: throw IllegalStateException("Cannot open URI: $uri")

                        var writeRes = writtenResult!!
                        if (settings.skipDuplicates && dao.findByHash(writeRes.sha256) != null) {
                            duplicatesSkipped++
                            access.secureDeleteFile(writeRes.file, settings.secureDeleteEnabled)
                            _state.update { it.copy(duplicatesSkipped = duplicatesSkipped) }
                            continue
                        }

                        var (mime, mediaType, extension) = storage.detectMimeAndType(
                            writeRes.headerSample,
                            declaredMime,
                            rawName
                        )

                        var item = MediaItem(
                            uuid = uuid,
                            originalName = rawName,
                            mime = mime,
                            type = mediaType,
                            extension = extension,
                            size = writeRes.plainSize.takeIf { it > 0 } ?: declaredSize,
                            width = 0,
                            height = 0,
                            duration = 0L,
                            dateTaken = System.currentTimeMillis(),
                            dateImported = System.currentTimeMillis(),
                            albumId = destinationAlbumId,
                            hash = writeRes.sha256,
                            encrypted = targetMode == StorageMode.AES,
                            storageMode = targetMode,
                            shieldSeed = writeRes.shieldSeed,
                            shieldRegion = writeRes.shieldRegion,
                            physicalName = writeRes.physicalName
                        )

                        // Strip GPS if requested for images via an opaque temp rewrite so original bytes never leak
                        if (settings.stripLocationOnImport && mediaType == MediaType.IMAGE) {
                            val gpsStripTemp = access.createOpaqueWorkTempFile(extension.ifBlank { "jpg" })
                            try {
                                access.openInputStream(item).use { ins ->
                                    gpsStripTemp.outputStream().use { out -> ins.copyTo(out, 65_536) }
                                }
                                val exif = ExifInterface(gpsStripTemp.absolutePath)
                                val hadGps = exif.latLong != null
                                if (hadGps) {
                                    MediaMetadataInspector.GPS_TAGS.forEach { tag -> exif.setAttribute(tag, null) }
                                    runCatching { exif.saveAttributes() }
                                    val rewritten = access.writePlainFileToTargetModeAtomic(gpsStripTemp, targetMode)
                                    access.secureDeleteFile(writeRes.file, settings.secureDeleteEnabled)
                                    writeRes = rewritten
                                    item = item.copy(
                                        size = rewritten.plainSize,
                                        hash = rewritten.sha256,
                                        shieldSeed = rewritten.shieldSeed,
                                        shieldRegion = rewritten.shieldRegion,
                                        physicalName = rewritten.physicalName,
                                        gpsLat = null,
                                        gpsLon = null
                                    )
                                }
                            } catch (_: Exception) {
                                // Keep original file cleanly if EXIF rewriting unsupported for this format
                            } finally {
                                access.secureDeleteFile(gpsStripTemp, settings.secureDeleteEnabled)
                            }
                        }

                        val metadata = storage.processVaultMediaItem(
                            item = item,
                            encryptThumb = settings.encryptFilesAtRest || settings.secureCache,
                            thumbQuality = settings.effectiveThumbQuality,
                            stripGpsNoticeOnly = settings.stripLocationOnImport,
                            smartTagsEnabled = settings.smartTagsEnabled
                        )

                        item = item.copy(
                            width = metadata.width,
                            height = metadata.height,
                            duration = metadata.durationMs,
                            dateTaken = metadata.dateTakenMs,
                            phash = metadata.phash,
                            tags = metadata.autoTags.joinToString(","),
                            dominantColor = metadata.dominantColor,
                            paletteJson = metadata.paletteJson,
                            gpsLat = metadata.gpsLat,
                            gpsLon = metadata.gpsLon,
                            blurScore = metadata.blurScore
                        )

                        val rowId = dao.insertMedia(item)
                        importedIds.add(rowId)
                        sourceUrisToDelete.add(uri)
                        importedSuccess = true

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
                        writtenResult?.file?.let { access.secureDeleteFile(it, settings.secureDeleteEnabled) }
                        throw e
                    } catch (_: Exception) {
                        writtenResult?.file?.let { access.secureDeleteFile(it, settings.secureDeleteEnabled) }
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
                access.clearTransientTempFiles(settings.secureDeleteEnabled)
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
