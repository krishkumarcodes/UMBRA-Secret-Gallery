package com.example.data.vault

import android.os.Process
import androidx.compose.runtime.Immutable
import com.example.data.db.MediaItem
import com.example.data.db.StorageMode
import com.example.data.db.UmbraDao
import com.example.data.prefs.VaultPreferences
import com.example.data.security.ShieldScrambler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield

@Immutable
data class VaultIntegrityReport(
    val totalRows: Int = 0,
    val missingFiles: Int = 0,
    val orphanFiles: Int = 0,
    val checkedAtMs: Long = 0L
)

@Immutable
data class MigrationProgressState(
    val isRunning: Boolean = false,
    val processed: Int = 0,
    val total: Int = 0,
    val targetMode: Int = StorageMode.SHIELD,
    val failedCount: Int = 0,
    val errorMessage: String? = null,
    val lastIntegrityReport: VaultIntegrityReport? = null
)

/**
 * Resumable, low-priority atomic background migrator for UMBRA vault storage modes:
 * - Upgrades v0.7.x unsharded PLAIN/legacy files into sharded Shield (or AES) storage
 * - Switches between Standard (PLAIN), Shield (SHIELD), and AES-256-GCM (AES) on toggle
 * - Checks free internal storage before each batch
 * - Verifies size + 64KB head/tail SHA-256 of the newly written file BEFORE committing Room + deleting old file
 * - Runs an end-of-pass integrity check for missing/orphan files without crashing
 */
class VaultShieldMigrator(
    private val dao: UmbraDao,
    private val fileAccess: VaultFileAccess,
    private val storage: VaultStorageManager,
    private val prefs: VaultPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val runMutex = Mutex()
    private var activeJob: Job? = null

    private val _state = MutableStateFlow(MigrationProgressState())
    val state: StateFlow<MigrationProgressState> = _state.asStateFlow()

    /**
     * Checks current user preferences and resumes any incomplete migration automatically
     * (for example after updating from v0.7.x or after a process kill mid-migration).
     */
    fun scheduleOrResumeIfNeeded(onAllDone: ((migratedCount: Int) -> Unit)? = null) {
        scope.launch {
            val snap = prefs.getSnapshot()
            val desiredMode = when {
                snap.encryptFilesAtRest -> StorageMode.AES
                snap.shieldStorageEnabled -> StorageMode.SHIELD
                else -> StorageMode.PLAIN
            }
            val pending = dao.countMediaNeedingStorageMigration(desiredMode)
            if (pending > 0) {
                startMigrationInternal(desiredMode, onAllDone)
            } else {
                cleanupEmptyLegacyDirsIfSafe()
                val report = runIntegrityCheckInternal()
                _state.value = _state.value.copy(
                    targetMode = desiredMode,
                    lastIntegrityReport = report
                )
            }
        }
    }

    fun migrateToMode(
        targetMode: Int,
        onComplete: ((migratedCount: Int) -> Unit)? = null
    ): Job {
        activeJob?.cancel()
        val job = scope.launch {
            startMigrationInternal(targetMode, onComplete)
        }
        activeJob = job
        return job
    }

    fun cancel() {
        activeJob?.cancel()
        activeJob = null
    }

    suspend fun runIntegrityCheck(): VaultIntegrityReport {
        val report = runIntegrityCheckInternal()
        _state.value = _state.value.copy(lastIntegrityReport = report)
        return report
    }

    private suspend fun startMigrationInternal(
        targetMode: Int,
        onComplete: ((migratedCount: Int) -> Unit)?
    ) {
        runMutex.withLock {
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
            val totalPending = dao.countMediaNeedingStorageMigration(targetMode)
            if (totalPending <= 0) {
                cleanupEmptyLegacyDirsIfSafe()
                val report = runIntegrityCheckInternal()
                _state.value = MigrationProgressState(
                    isRunning = false,
                    processed = 0,
                    total = 0,
                    targetMode = targetMode,
                    lastIntegrityReport = report
                )
                onComplete?.invoke(0)
                return
            }

            _state.value = MigrationProgressState(
                isRunning = true,
                processed = 0,
                total = totalPending,
                targetMode = targetMode,
                failedCount = 0,
                errorMessage = null,
                lastIntegrityReport = _state.value.lastIntegrityReport
            )

            val snap = prefs.getSnapshot()
            val secureDelete = snap.secureDeleteEnabled
            val failedIds = HashSet<Long>()
            var processed = 0
            var failed = 0
            var lowSpaceError: String? = null

            try {
                while (true) {
                    val batch = dao.getMediaNeedingStorageMigration(targetMode, BATCH_SIZE)
                        .filter { it.id !in failedIds }
                    if (batch.isEmpty()) break

                    // Check free space before every batch (need headroom for batch + 64MB buffer)
                    val availableBytes = fileAccess.availableInternalBytes()
                    val largestBatchItem = batch.maxOfOrNull { it.size.coerceAtLeast(0L) } ?: 0L
                    val requiredHeadroom = maxOf(MIN_FREE_BYTES, largestBatchItem + 32L * 1024L * 1024L)
                    if (availableBytes in 1L until requiredHeadroom) {
                        lowSpaceError = "Paused after $processed of $totalPending files (low storage space)."
                        break
                    }

                    for (item in batch) {
                        yield()
                        val ok = migrateSingleItemAtomic(item, targetMode, secureDelete)
                        if (ok) {
                            processed++
                        } else {
                            failed++
                            failedIds.add(item.id)
                        }
                        _state.value = _state.value.copy(
                            processed = processed,
                            total = totalPending.coerceAtLeast(processed + failed),
                            failedCount = failed
                        )
                    }
                }
            } catch (ce: CancellationException) {
                _state.value = _state.value.copy(isRunning = false)
                throw ce
            } finally {
                runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT) }
            }

            cleanupEmptyLegacyDirsIfSafe()
            val report = runIntegrityCheckInternal()
            val finalErr = lowSpaceError ?: if (failed > 0) {
                "$failed file(s) kept in previous format due to read/write error."
            } else {
                null
            }
            _state.value = MigrationProgressState(
                isRunning = false,
                processed = processed,
                total = totalPending,
                targetMode = targetMode,
                failedCount = failed,
                errorMessage = finalErr,
                lastIntegrityReport = report
            )
            onComplete?.invoke(processed)
        }
    }

    /**
     * Atomically migrates one [MediaItem] to [targetMode].
     * Returns true if the item is now stored cleanly in [targetMode] with a sharded physicalName.
     * On any failure, leaves the old file and Room row completely intact.
     */
    suspend fun migrateSingleItemAtomic(
        item: MediaItem,
        targetMode: Int,
        secureDelete: Boolean
    ): Boolean {
        val oldFile = fileAccess.resolveExistingMediaFile(item) ?: return false
        val oldSize = fileAccess.logicalSize(item)
        var newFileToCleanupOnAbort: java.io.File? = null

        return try {
            val oldHash = computeHeadTailSha256(item, oldSize) ?: return false

            val writeResult = fileAccess.openInputStream(item).use { input ->
                fileAccess.writeNewMediaFromStreamAtomic(
                    input = input,
                    targetMode = targetMode,
                    shieldRegion = ShieldScrambler.DEFAULT_SHIELD_REGION
                )
            }
            newFileToCleanupOnAbort = writeResult.file

            val candidate = item.copy(
                storageMode = writeResult.storageMode,
                encrypted = writeResult.storageMode == StorageMode.AES,
                shieldSeed = writeResult.shieldSeed,
                shieldRegion = writeResult.shieldRegion,
                physicalName = writeResult.physicalName
            )

            val verifiedSize = fileAccess.logicalSize(candidate)
            if (verifiedSize != oldSize) {
                fileAccess.secureDeleteFile(writeResult.file, secureDelete)
                return false
            }
            val verifiedHash = computeHeadTailSha256(candidate, oldSize)
            if (verifiedHash == null || !verifiedHash.contentEquals(oldHash)) {
                fileAccess.secureDeleteFile(writeResult.file, secureDelete)
                return false
            }

            // Commit Room metadata transactionally BEFORE removing the old file
            dao.commitStorageMigrationRow(
                id = item.id,
                storageMode = writeResult.storageMode,
                shieldSeed = writeResult.shieldSeed,
                shieldRegion = writeResult.shieldRegion,
                physicalName = writeResult.physicalName,
                encrypted = writeResult.storageMode == StorageMode.AES,
                size = writeResult.plainSize.takeIf { it > 0L } ?: oldSize
            )
            newFileToCleanupOnAbort = null

            // Secure-delete old file only if it's distinct from the new sharded file
            if (oldFile.canonicalPath != writeResult.file.canonicalPath) {
                fileAccess.secureDeleteFile(oldFile, secureDelete)
            }

            // Remove legacy/mode-mismatched thumbnails so thumbs live in sharded opaque buckets
            val wasLegacyOrModeSwitch = item.physicalName.isBlank() ||
                (item.encrypted != (targetMode == StorageMode.AES))
            if (wasLegacyOrModeSwitch) {
                storage.deleteThumbTiers(item.uuid, secureDelete)
            }
            true
        } catch (ce: CancellationException) {
            newFileToCleanupOnAbort?.let { fileAccess.secureDeleteFile(it, secureDelete) }
            throw ce
        } catch (_: Throwable) {
            newFileToCleanupOnAbort?.let { fileAccess.secureDeleteFile(it, secureDelete) }
            false
        }
    }

    private fun computeHeadTailSha256(item: MediaItem, logicalSize: Long): ByteArray? {
        return fileAccess.openRandomAccess(item)?.use { ra ->
            ShieldScrambler.sha256HeadTail64K(logicalSize) { offset, buf, len ->
                ra.readAt(offset, buf, 0, len)
            }
        }
    }

    private suspend fun runIntegrityCheckInternal(): VaultIntegrityReport {
        val allRows = dao.getAllMediaIncludingTrashedOnce()
        var missing = 0
        for (row in allRows) {
            if (fileAccess.resolveExistingMediaFile(row) == null) {
                missing++
            }
        }
        val knownPhysicalNames = dao.getAllPhysicalNames().toSet()
        val physicalFiles = fileAccess.listAllShardedMediaFiles()
        var orphans = 0
        for (file in physicalFiles) {
            // Only count sharded 32-hex files in sharded subdirs not tracked by any DB row
            if (file.name.length == 32 && file.name !in knownPhysicalNames) {
                orphans++
            }
        }
        return VaultIntegrityReport(
            totalRows = allRows.size,
            missingFiles = missing,
            orphanFiles = orphans,
            checkedAtMs = System.currentTimeMillis()
        )
    }

    private fun cleanupEmptyLegacyDirsIfSafe() {
        runCatching {
            val legacyMedia = fileAccess.legacyMediaDir
            if (legacyMedia.exists()) {
                val hasRealMedia = legacyMedia.listFiles()?.any { it.name != ".nomedia" } == true
                if (!hasRealMedia) {
                    fileAccess.clearDirectoryContents(legacyMedia, secureDelete = false)
                    legacyMedia.delete()
                }
            }
            val legacyThumbs = fileAccess.legacyThumbsDir
            if (legacyThumbs.exists()) {
                val hasThumbs = legacyThumbs.listFiles()?.any { it.name != ".nomedia" } == true
                if (!hasThumbs) {
                    fileAccess.clearDirectoryContents(legacyThumbs, secureDelete = false)
                    legacyThumbs.delete()
                }
            }
        }
    }

    companion object {
        private const val BATCH_SIZE = 8
        private const val MIN_FREE_BYTES = 128L * 1024L * 1024L
    }
}
