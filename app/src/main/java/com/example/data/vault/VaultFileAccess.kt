package com.example.data.vault

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.ProxyFileDescriptorCallback
import android.os.StatFs
import android.os.storage.StorageManager
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.example.data.db.MediaItem
import com.example.data.db.StorageMode
import com.example.data.security.CryptoManager
import com.example.data.security.ShieldScrambler
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Single central file access layer for UMBRA Vault.
 *
 * Every read, write, metadata inspection, thumbnail decode, video playback, share, export,
 * backup, restore, and secure delete MUST go through [VaultFileAccess]. No other class should
 * construct or open raw vault paths.
 *
 * Storage layout:
 * - Root: `Context.noBackupFilesDir/vault` (excluded from backups/transfers by Android OS)
 * - Media files: `media/<2hex>/<2hex>/<32-char crypto-random hex>` (no file extension)
 * - Thumbnails: `thumbs/{s|e}/<2hex>/<2hex>/<32-char deterministic opaque hex>` (full-file scrambled or AES)
 * - Legacy v0.7.x reads (`filesDir/vault/...` with `<uuid>.<ext>`) remain supported until migrated.
 */
class VaultFileAccess(private val context: Context) {

    val vaultRoot: File = File(context.noBackupFilesDir, "vault").apply { ensurePrivateDir(this) }
    val mediaDir: File = File(vaultRoot, "media").apply { ensurePrivateDir(this) }
    val thumbsDir: File = File(vaultRoot, "thumbs").apply { ensurePrivateDir(this) }
    val backgroundsDir: File = File(vaultRoot, "backgrounds").apply { ensurePrivateDir(this) }
    val exportsDir: File = File(vaultRoot, "exports").apply { ensurePrivateDir(this) }

    // Legacy v0.7.x locations under filesDir (kept read/delete compatible during migration)
    val legacyVaultRoot: File = File(context.filesDir, "vault")
    val legacyMediaDir: File = File(legacyVaultRoot, "media")
    val legacyThumbsDir: File = File(legacyVaultRoot, "thumbs")
    val legacyBackgroundsDir: File = File(legacyVaultRoot, "backgrounds")
    val legacyExportsDir: File = File(legacyVaultRoot, "exports")

    val shareTempDir: File = File(context.cacheDir, "share_temp").apply { ensurePrivateDir(this) }
    val cameraTempDir: File = File(context.cacheDir, "camera_temp").apply { ensurePrivateDir(this) }
    val workTempDir: File = File(context.cacheDir, "vault_work_temp").apply { ensurePrivateDir(this) }

    private val secureRandom = SecureRandom()

    private val proxyThread: HandlerThread by lazy {
        HandlerThread("UmbraProxyFd").apply { start() }
    }
    private val proxyHandler: Handler by lazy { Handler(proxyThread.looper) }

    init {
        ensureNoMedia(vaultRoot)
        ensureNoMedia(mediaDir)
        ensureNoMedia(thumbsDir)
    }

    fun ensurePrivateLayout() {
        ensurePrivateDir(vaultRoot)
        ensurePrivateDir(mediaDir)
        ensurePrivateDir(thumbsDir)
        ensurePrivateDir(backgroundsDir)
        ensurePrivateDir(exportsDir)
        ensurePrivateDir(shareTempDir)
        ensurePrivateDir(cameraTempDir)
        ensurePrivateDir(workTempDir)
        ensureNoMedia(vaultRoot)
        ensureNoMedia(mediaDir)
        ensureNoMedia(thumbsDir)
    }

    fun ensureNoMedia(dir: File) {
        runCatching {
            val nomedia = File(dir, ".nomedia")
            if (!nomedia.exists()) {
                nomedia.createNewFile()
                setOwnerFilePermissions(nomedia)
            }
        }
    }

    fun ensurePrivateDir(dir: File): File {
        if (!dir.exists()) {
            dir.mkdirs()
        }
        setOwnerDirPermissions(dir)
        return dir
    }

    fun setOwnerDirPermissions(dir: File) {
        runCatching {
            Os.chmod(dir.absolutePath, 0b111_000_000) // 0700
        }
    }

    fun setOwnerFilePermissions(file: File) {
        runCatching {
            Os.chmod(file.absolutePath, 0b110_000_000) // 0600
        }
    }

    fun shardedMediaFile(physicalName: String): File {
        require(physicalName.length >= 4) { "Invalid opaque physicalName" }
        val p1 = physicalName.substring(0, 2)
        val p2 = physicalName.substring(2, 4)
        val dir1 = ensurePrivateDir(File(mediaDir, p1))
        val dir2 = ensurePrivateDir(File(dir1, p2))
        return File(dir2, physicalName)
    }

    fun generateNewPhysicalName(): String = ShieldScrambler.generateOpaqueHexName(16)

    fun shardedThumbFile(uuid: String, tierPx: Int, encrypted: Boolean, schema: String = VaultStorageManager.THUMB_SCHEMA): File {
        val hex = ShieldScrambler.opaqueThumbHexName(uuid, tierPx, schema)
        val bucket = if (encrypted) "e" else "s"
        val bucketDir = ensurePrivateDir(File(thumbsDir, bucket))
        val dir1 = ensurePrivateDir(File(bucketDir, hex.substring(0, 2)))
        val dir2 = ensurePrivateDir(File(dir1, hex.substring(2, 4)))
        return File(dir2, hex)
    }

    fun resolveExistingMediaFile(item: MediaItem): File? {
        if (item.physicalName.isNotBlank()) {
            val sharded = runCatching { shardedMediaFile(item.physicalName) }.getOrNull()
            if (sharded != null && sharded.exists()) return sharded
        }
        val legacyExt = item.extension.takeIf { it.isNotBlank() } ?: "bin"
        val legacyNames = buildList {
            if (item.encrypted || item.storageMode == StorageMode.AES) {
                add("${item.uuid}.enc")
                add("${item.uuid}.$legacyExt")
            } else {
                add("${item.uuid}.$legacyExt")
                add("${item.uuid}.enc")
            }
        }
        for (name in legacyNames) {
            val fLegacy = File(legacyMediaDir, name)
            if (fLegacy.exists()) return fLegacy
            val fNewRoot = File(mediaDir, name)
            if (fNewRoot.exists()) return fNewRoot
        }
        return null
    }

    fun exists(item: MediaItem): Boolean = resolveExistingMediaFile(item) != null

    fun effectiveStorageMode(item: MediaItem): Int {
        val file = resolveExistingMediaFile(item)
        if (item.storageMode == StorageMode.AES || item.encrypted) return StorageMode.AES
        if (file != null && CryptoManager.isEncryptedVaultFile(file)) return StorageMode.AES
        if (item.storageMode == StorageMode.SHIELD && item.shieldSeed.isNotEmpty()) return StorageMode.SHIELD
        return StorageMode.PLAIN
    }

    fun logicalSize(item: MediaItem): Long {
        val file = resolveExistingMediaFile(item) ?: return item.size
        return if (effectiveStorageMode(item) == StorageMode.AES) {
            CryptoManager.readPlainSize(file)
        } else {
            file.length()
        }
    }

    fun lastModified(item: MediaItem): Long {
        val file = resolveExistingMediaFile(item)
        return file?.lastModified()?.takeIf { it > 0L } ?: item.dateImported
    }

    fun mediaUriFor(item: MediaItem): Uri? {
        val file = resolveExistingMediaFile(item) ?: return null
        return Uri.fromFile(file)
    }

    /**
     * Sequential InputStream returning the original, unscrambled/decrypted bytes.
     * Uses bounded buffers; never reads the entire file into RAM.
     */
    fun openInputStream(item: MediaItem): InputStream {
        val file = resolveExistingMediaFile(item)
            ?: throw IOException("Vault media missing for ${item.uuid}")
        return when (effectiveStorageMode(item)) {
            StorageMode.AES -> CryptoManager.openDecryptedInputStream(file)
            StorageMode.SHIELD -> ShieldInputStream(
                file = file,
                seedLong = ShieldScrambler.seedFromBytes(item.shieldSeed),
                shieldRegion = item.shieldRegion
            )
            else -> BufferedInputStream(FileInputStream(file), 65_536)
        }
    }

    fun openRandomAccess(item: MediaItem): VaultRandomAccess? {
        val file = resolveExistingMediaFile(item) ?: return null
        return when (effectiveStorageMode(item)) {
            StorageMode.AES -> AesVaultRandomAccess(file)
            StorageMode.SHIELD -> ChannelVaultRandomAccess(
                file = file,
                isShield = true,
                seedLong = ShieldScrambler.seedFromBytes(item.shieldSeed),
                shieldRegion = item.shieldRegion
            )
            else -> ChannelVaultRandomAccess(
                file = file,
                isShield = false,
                seedLong = 0L,
                shieldRegion = 0
            )
        }
    }

    fun readRange(
        item: MediaItem,
        offset: Long,
        dest: ByteArray,
        destOffset: Int = 0,
        length: Int = dest.size - destOffset
    ): Int {
        openRandomAccess(item)?.use { ra ->
            return ra.readAt(offset, dest, destOffset, length)
        }
        return -1
    }

    /**
     * Opens a seekable proxy [ParcelFileDescriptor] via [StorageManager.openProxyFileDescriptor]
     * on a dedicated [HandlerThread], backed by [FileChannel] (PLAIN/SHIELD) or seekable chunk
     * reader (AES). Returns null if the platform cannot open a proxy FD.
     *
     * Never writes plaintext/unscrambled temp files to disk and never loads whole files into RAM.
     */
    fun openProxyFd(item: MediaItem): ParcelFileDescriptor? {
        val ra = openRandomAccess(item) ?: return null
        val sm = context.getSystemService(StorageManager::class.java)
        if (sm == null) {
            runCatching { ra.close() }
            return null
        }
        return try {
            val callback = object : ProxyFileDescriptorCallback() {
                override fun onGetSize(): Long = ra.size

                override fun onRead(offset: Long, size: Int, data: ByteArray): Int {
                    if (offset < 0L || offset >= ra.size) return 0
                    if (size <= 0) return 0
                    return try {
                        val read = ra.readAt(offset, data, 0, size)
                        if (read < 0) 0 else read
                    } catch (e: IOException) {
                        throw ErrnoException("onRead", OsConstants.EIO, e)
                    }
                }

                override fun onRelease() {
                    runCatching { ra.close() }
                }
            }
            sm.openProxyFileDescriptor(
                ParcelFileDescriptor.MODE_READ_ONLY,
                callback,
                proxyHandler
            )
        } catch (_: Throwable) {
            runCatching { ra.close() }
            null
        }
    }

    fun openMediaDataSource(item: MediaItem): android.media.MediaDataSource? {
        val file = resolveExistingMediaFile(item) ?: return null
        return when (effectiveStorageMode(item)) {
            StorageMode.AES -> CryptoManager.openEncryptedMediaDataSource(file)
            StorageMode.SHIELD -> ShieldMediaDataSource(
                file = file,
                isShield = true,
                seedLong = ShieldScrambler.seedFromBytes(item.shieldSeed),
                shieldRegion = item.shieldRegion
            )
            else -> ShieldMediaDataSource(
                file = file,
                isShield = false,
                seedLong = 0L,
                shieldRegion = 0
            )
        }
    }

    @UnstableApi
    fun createMedia3DataSourceFactory(item: MediaItem): DataSource.Factory {
        val mode = effectiveStorageMode(item)
        if (mode == StorageMode.AES) {
            return DataSource.Factory { CryptoManager.EncryptedMedia3DataSource() }
        }
        val seedLong = ShieldScrambler.seedFromBytes(item.shieldSeed)
        val region = item.shieldRegion
        val isShield = mode == StorageMode.SHIELD
        return DataSource.Factory {
            ShieldMedia3DataSource(
                isShield = isShield,
                seedLong = seedLong,
                shieldRegion = region
            )
        }
    }

    fun copyMediaToOutputStream(item: MediaItem, output: java.io.OutputStream) {
        openInputStream(item).use { input ->
            val buf = ByteArray(128 * 1024)
            while (true) {
                val r = input.read(buf)
                if (r <= 0) break
                output.write(buf, 0, r)
            }
            output.flush()
        }
    }

    data class AtomicWriteResult(
        val physicalName: String,
        val file: File,
        val storageMode: Int,
        val shieldSeed: ByteArray,
        val shieldRegion: Int,
        val plainSize: Long,
        val sha256: String,
        val headerSample: ByteArray
    )

    /**
     * Streams [input] into an opaque, sharded vault file using an in-directory temp file and
     * atomic rename. Computes original-bytes SHA-256 and header sample in the same pass.
     */
    fun writeNewMediaFromStreamAtomic(
        input: InputStream,
        targetMode: Int,
        shieldRegion: Int = ShieldScrambler.DEFAULT_SHIELD_REGION,
        onBytesProgress: ((Long) -> Unit)? = null
    ): AtomicWriteResult {
        ensurePrivateLayout()
        val physicalName = generateNewPhysicalName()
        val targetFile = shardedMediaFile(physicalName)
        val parentDir = targetFile.parentFile!!
        val tmpFile = File(parentDir, ".tmp_${ShieldScrambler.generateOpaqueHexName(8)}")

        val seedBytes = if (targetMode == StorageMode.SHIELD) ShieldScrambler.generateSeed() else ByteArray(0)
        val seedLong = ShieldScrambler.seedFromBytes(seedBytes)
        val effectiveRegion = if (targetMode == StorageMode.SHIELD) shieldRegion else 0

        val digest = MessageDigest.getInstance("SHA-256")
        var totalPlain = 0L
        var headerSample = ByteArray(0)

        try {
            if (targetMode == StorageMode.AES) {
                val hashingInput = object : InputStream() {
                    override fun read(): Int {
                        val b = input.read()
                        if (b >= 0) {
                            val single = byteArrayOf(b.toByte())
                            digest.update(single, 0, 1)
                            if (headerSample.isEmpty()) headerSample = single
                            totalPlain++
                            onBytesProgress?.invoke(totalPlain)
                        }
                        return b
                    }

                    override fun read(b: ByteArray, off: Int, len: Int): Int {
                        val r = input.read(b, off, len)
                        if (r > 0) {
                            if (headerSample.isEmpty()) {
                                headerSample = b.copyOfRange(off, off + minOf(r, 64))
                            }
                            digest.update(b, off, r)
                            totalPlain += r
                            onBytesProgress?.invoke(totalPlain)
                        }
                        return r
                    }
                }
                CryptoManager.encryptStreamToFile(hashingInput, tmpFile, -1L)
                setOwnerFilePermissions(tmpFile)
            } else {
                val buffer = ByteArray(64 * 1024)
                FileOutputStream(tmpFile).use { fos ->
                    while (true) {
                        val r = input.read(buffer)
                        if (r <= 0) break
                        if (headerSample.isEmpty()) {
                            headerSample = buffer.copyOf(minOf(r, 64))
                        }
                        digest.update(buffer, 0, r)
                        if (targetMode == StorageMode.SHIELD && totalPlain < effectiveRegion.toLong()) {
                            ShieldScrambler.xorInPlace(seedLong, effectiveRegion, totalPlain, buffer, 0, r)
                        }
                        fos.write(buffer, 0, r)
                        totalPlain += r
                        onBytesProgress?.invoke(totalPlain)
                    }
                    fos.flush()
                    runCatching { fos.fd.sync() }
                }
                setOwnerFilePermissions(tmpFile)
            }

            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                setOwnerFilePermissions(targetFile)
                tmpFile.delete()
            } else {
                setOwnerFilePermissions(targetFile)
            }

            return AtomicWriteResult(
                physicalName = physicalName,
                file = targetFile,
                storageMode = targetMode,
                shieldSeed = seedBytes,
                shieldRegion = effectiveRegion.takeIf { targetMode == StorageMode.SHIELD }
                    ?: ShieldScrambler.DEFAULT_SHIELD_REGION,
                plainSize = totalPlain,
                sha256 = digest.digest().joinToString("") { "%02x".format(it) },
                headerSample = headerSample
            )
        } catch (t: Throwable) {
            tmpFile.delete()
            targetFile.delete()
            throw t
        }
    }

    /**
     * Re-writes an existing [MediaItem] cleanly into its own sharded file (e.g. after GPS strip or edit),
     * reading from [plainSourceFile] and updating atomically.
     */
    fun writePlainFileToTargetModeAtomic(
        plainSourceFile: File,
        targetMode: Int,
        shieldRegion: Int = ShieldScrambler.DEFAULT_SHIELD_REGION
    ): AtomicWriteResult {
        FileInputStream(plainSourceFile).use { fis ->
            return writeNewMediaFromStreamAtomic(fis, targetMode, shieldRegion)
        }
    }

    // --- Thumbnails (opaque sharded, full-file Shield scrambled OR AES encrypted) ---

    fun existingThumbInfo(uuid: String, tierPx: Int): Pair<File, Boolean>? {
        val shardedShield = shardedThumbFile(uuid, tierPx, encrypted = false)
        if (shardedShield.exists() && shardedShield.length() > 0L) return shardedShield to false
        val shardedAes = shardedThumbFile(uuid, tierPx, encrypted = true)
        if (shardedAes.exists() && shardedAes.length() > 0L) return shardedAes to true

        // Legacy locations in noBackup thumbsDir or legacy filesDir/vault/thumbs
        val schema = VaultStorageManager.THUMB_SCHEMA
        for (dir in listOf(thumbsDir, legacyThumbsDir)) {
            val plain = File(dir, "${uuid}_${schema}_t${tierPx}.webp")
            if (plain.exists() && plain.length() > 0L) return plain to false
            val enc = File(dir, "${uuid}_${schema}_t${tierPx}.thm.enc")
            if (enc.exists() && enc.length() > 0L) return enc to true
        }
        return null
    }

    fun isLegacyPlainThumb(file: File): Boolean =
        file.name.endsWith(".webp", ignoreCase = true) || file.name.endsWith(".jpg", ignoreCase = true)

    fun isLegacyEncryptedThumb(file: File): Boolean =
        file.name.endsWith(".thm.enc", ignoreCase = true)

    fun openThumbInputStream(file: File, encrypted: Boolean, uuid: String, tierPx: Int): InputStream {
        if (encrypted) {
            val bytes = CryptoManager.decryptBytes(file.readBytes())
            return java.io.ByteArrayInputStream(bytes)
        }
        if (isLegacyPlainThumb(file)) {
            return BufferedInputStream(FileInputStream(file), 32_768)
        }
        val seedLong = ShieldScrambler.opaqueThumbSeed(uuid, tierPx)
        return ShieldInputStream(file, seedLong, Int.MAX_VALUE)
    }

    fun writeThumbAtomic(
        rawBytes: ByteArray,
        uuid: String,
        tierPx: Int,
        encryptThumb: Boolean
    ): File {
        ensurePrivateDir(thumbsDir)
        ensureNoMedia(thumbsDir)
        val target = shardedThumbFile(uuid, tierPx, encrypted = encryptThumb)
        val tmp = File(target.parentFile!!, ".tmp_${ShieldScrambler.generateOpaqueHexName(6)}")
        try {
            if (encryptThumb) {
                val enc = CryptoManager.encryptBytes(rawBytes)
                FileOutputStream(tmp).use {
                    it.write(enc)
                    it.flush()
                    runCatching { it.fd.sync() }
                }
            } else {
                val scrambled = rawBytes.copyOf()
                val seedLong = ShieldScrambler.opaqueThumbSeed(uuid, tierPx)
                ShieldScrambler.xorInPlace(seedLong, Int.MAX_VALUE, 0L, scrambled, 0, scrambled.size)
                FileOutputStream(tmp).use {
                    it.write(scrambled)
                    it.flush()
                    runCatching { it.fd.sync() }
                }
            }
            setOwnerFilePermissions(tmp)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                setOwnerFilePermissions(target)
                tmp.delete()
            } else {
                setOwnerFilePermissions(target)
            }
            return target
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    fun deleteThumbTiers(uuid: String, secureDelete: Boolean) {
        for (tier in VaultStorageManager.THUMB_TIERS) {
            secureDeleteFile(shardedThumbFile(uuid, tier, encrypted = false), secureDelete)
            secureDeleteFile(shardedThumbFile(uuid, tier, encrypted = true), secureDelete)
            for (dir in listOf(thumbsDir, legacyThumbsDir)) {
                secureDeleteFile(File(dir, "${uuid}_${VaultStorageManager.THUMB_SCHEMA}_t${tier}.webp"), secureDelete)
                secureDeleteFile(File(dir, "${uuid}_${VaultStorageManager.THUMB_SCHEMA}_t${tier}.thm.enc"), secureDelete)
                secureDeleteFile(File(dir, "${uuid}_t${tier}.webp"), secureDelete)
                secureDeleteFile(File(dir, "${uuid}_t${tier}.thm.enc"), secureDelete)
            }
        }
        for (dir in listOf(thumbsDir, legacyThumbsDir)) {
            secureDeleteFile(File(dir, "$uuid.jpg"), secureDelete)
            secureDeleteFile(File(dir, "$uuid.thm.enc"), secureDelete)
        }
    }

    fun calculateDirectoryBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { f ->
            if (f.isFile && f.name != ".nomedia") {
                total += f.length()
            }
        }
        return total
    }

    fun clearThumbs(secureDelete: Boolean) {
        clearDirectoryContents(thumbsDir, secureDelete, keepNoMedia = true)
        clearDirectoryContents(legacyThumbsDir, secureDelete, keepNoMedia = false)
    }

    fun clearDirectoryContents(dir: File, secureDelete: Boolean, keepNoMedia: Boolean = false) {
        if (!dir.exists()) return
        dir.listFiles()?.forEach { child ->
            if (keepNoMedia && child.name == ".nomedia") return@forEach
            if (child.isDirectory) {
                clearDirectoryContents(child, secureDelete, keepNoMedia = false)
                child.delete()
            } else {
                secureDeleteFile(child, secureDelete)
            }
        }
    }

    // --- Opaque Cache Temp Files & Hardening Cleanup ---

    fun createOpaqueShareFile(extension: String?): File {
        ensurePrivateDir(shareTempDir)
        val ext = extension?.trim()?.trimStart('.')?.takeIf { it.isNotBlank() && it.length <= 6 }
        val base = ShieldScrambler.generateOpaqueHexName(16)
        val name = if (ext != null) "$base.$ext" else base
        return File(shareTempDir, name).also { setOwnerFilePermissions(it) }
    }

    fun createOpaqueCameraFile(isVideo: Boolean = false): File {
        ensurePrivateDir(cameraTempDir)
        val ext = if (isVideo) "mp4" else "jpg"
        val name = "${ShieldScrambler.generateOpaqueHexName(16)}.$ext"
        return File(cameraTempDir, name).also { setOwnerFilePermissions(it) }
    }

    fun createOpaqueWorkTempFile(suffix: String = "tmp"): File {
        ensurePrivateDir(workTempDir)
        val clean = suffix.trimStart('.').takeIf { it.isNotBlank() } ?: "tmp"
        val name = "${ShieldScrambler.generateOpaqueHexName(16)}.$clean"
        return File(workTempDir, name)
    }

    fun clearTransientTempFiles(secureDelete: Boolean = true) {
        clearDirectoryContents(shareTempDir, secureDelete)
        clearDirectoryContents(cameraTempDir, secureDelete)
        clearDirectoryContents(workTempDir, secureDelete)
        // Clean any legacy direct cacheDir temps from older builds
        context.cacheDir.listFiles()?.forEach { f ->
            if (f.isFile && (
                    f.name.startsWith("import_tmp_") ||
                        f.name.startsWith("stage2_tmp_") ||
                        f.name.startsWith("stage3_tmp_") ||
                        f.name.startsWith("thumb_dec_") ||
                        f.name.startsWith("inspect_") ||
                        f.name.startsWith("strip_gps_") ||
                        f.name.startsWith("edit_") ||
                        f.name.startsWith("exif_src_") ||
                        f.name.startsWith("collage_") ||
                        f.name.startsWith("bg_dec_") ||
                        f.name.startsWith("backup_plain_") ||
                        f.name.startsWith("restore_plain_")
                    )
            ) {
                secureDeleteFile(f, secureDelete)
            } else if (f.isDirectory && f.name.startsWith("restore_extract_")) {
                clearDirectoryContents(f, secureDelete)
                f.delete()
            }
        }
    }

    /**
     * Best-effort shredding before deletion:
     * Overwrites `min(fileSize, 64KB)` bytes with cryptographically random bytes, flushes/syncs,
     * truncates file to 0 length, and deletes. Note that flash-based SSD/UFS wear-leveling means
     * hardware controllers may retain remapped physical pages.
     */
    fun secureDeleteFile(file: File, enabled: Boolean): Boolean {
        if (!file.exists()) return true
        if (!enabled || !file.isFile) {
            return runCatching { file.delete() }.getOrDefault(false)
        }
        runCatching {
            RandomAccessFile(file, "rw").use { raf ->
                val len = raf.length()
                val overwriteTotal = minOf(len, ShieldScrambler.DEFAULT_SHIELD_REGION.toLong()).toInt()
                if (overwriteTotal > 0) {
                    val noise = ByteArray(minOf(overwriteTotal, 16_384))
                    var written = 0
                    raf.seek(0L)
                    while (written < overwriteTotal) {
                        val step = minOf(noise.size, overwriteTotal - written)
                        secureRandom.nextBytes(noise)
                        raf.write(noise, 0, step)
                        written += step
                    }
                    runCatching { raf.fd.sync() }
                }
                raf.setLength(0L)
                runCatching { raf.fd.sync() }
            }
        }
        return runCatching { file.delete() }.getOrDefault(false)
    }

    fun availableInternalBytes(): Long {
        val stat = StatFs(vaultRoot.absolutePath)
        return stat.availableBytes
    }

    fun totalDeviceInternalBytes(): Long {
        val stat = StatFs(vaultRoot.absolutePath)
        return stat.totalBytes
    }

    /**
     * Collects all leaf media files in the sharded `noBackupFilesDir/vault/media` tree.
     */
    fun listAllShardedMediaFiles(): List<File> {
        if (!mediaDir.exists()) return emptyList()
        val out = mutableListOf<File>()
        mediaDir.walkTopDown().forEach { f ->
            if (f.isFile && f.name != ".nomedia" && !f.name.startsWith(".tmp_")) {
                out.add(f)
            }
        }
        return out
    }

    fun wipeAllVaultStorage(secureDelete: Boolean) {
        clearDirectoryContents(mediaDir, secureDelete, keepNoMedia = true)
        clearDirectoryContents(thumbsDir, secureDelete, keepNoMedia = true)
        clearDirectoryContents(backgroundsDir, secureDelete)
        clearDirectoryContents(exportsDir, secureDelete)
        clearDirectoryContents(legacyVaultRoot, secureDelete)
        legacyVaultRoot.deleteRecursively()
        clearTransientTempFiles(secureDelete)
        ensurePrivateLayout()
    }

    // --- Stream & RandomAccess implementations ---

    interface VaultRandomAccess : Closeable {
        val size: Long
        fun readAt(offset: Long, dest: ByteArray, destOffset: Int, length: Int): Int
    }

    private class ChannelVaultRandomAccess(
        file: File,
        private val isShield: Boolean,
        private val seedLong: Long,
        private val shieldRegion: Int
    ) : VaultRandomAccess {
        private val raf = RandomAccessFile(file, "r")
        private val channel: FileChannel = raf.channel
        override val size: Long = file.length()

        override fun readAt(offset: Long, dest: ByteArray, destOffset: Int, length: Int): Int {
            if (offset < 0L || offset >= size || length <= 0) return -1
            val maxReadable = minOf(length.toLong(), size - offset).toInt()
            val bb = ByteBuffer.wrap(dest, destOffset, maxReadable)
            var totalRead = 0
            var pos = offset
            while (totalRead < maxReadable) {
                val n = channel.read(bb, pos)
                if (n <= 0) break
                totalRead += n
                pos += n
            }
            if (totalRead <= 0) return -1
            if (isShield && offset < shieldRegion.toLong()) {
                ShieldScrambler.xorInPlace(seedLong, shieldRegion, offset, dest, destOffset, totalRead)
            }
            return totalRead
        }

        override fun close() {
            runCatching { channel.close() }
            runCatching { raf.close() }
        }
    }

    private class AesVaultRandomAccess(file: File) : VaultRandomAccess {
        private val ds = CryptoManager.openEncryptedMediaDataSource(file)
        override val size: Long = ds.size

        override fun readAt(offset: Long, dest: ByteArray, destOffset: Int, length: Int): Int {
            return ds.readAt(offset, dest, destOffset, length)
        }

        override fun close() {
            ds.close()
        }
    }

    class ShieldInputStream(
        file: File,
        private val seedLong: Long,
        private val shieldRegion: Int
    ) : InputStream() {
        private val fis = BufferedInputStream(FileInputStream(file), 65_536)
        private var offset: Long = 0L
        private val oneByte = ByteArray(1)

        override fun read(): Int {
            val r = read(oneByte, 0, 1)
            return if (r == -1) -1 else (oneByte[0].toInt() and 0xFF)
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            val r = fis.read(b, off, len)
            if (r <= 0) return r
            if (offset < shieldRegion.toLong()) {
                ShieldScrambler.xorInPlace(seedLong, shieldRegion, offset, b, off, r)
            }
            offset += r.toLong()
            return r
        }

        override fun close() {
            fis.close()
        }
    }

    private class ShieldMediaDataSource(
        file: File,
        private val isShield: Boolean,
        private val seedLong: Long,
        private val shieldRegion: Int
    ) : android.media.MediaDataSource() {
        private val raf = RandomAccessFile(file, "r")
        private val channel: FileChannel = raf.channel
        private val totalSize: Long = file.length()

        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position < 0L || position >= totalSize) return -1
            if (size <= 0) return 0
            val toRead = minOf(size.toLong(), totalSize - position).toInt()
            val bb = ByteBuffer.wrap(buffer, offset, toRead)
            var copied = 0
            var pos = position
            while (copied < toRead) {
                val n = channel.read(bb, pos)
                if (n <= 0) break
                copied += n
                pos += n
            }
            if (copied <= 0) return -1
            if (isShield && position < shieldRegion.toLong()) {
                ShieldScrambler.xorInPlace(seedLong, shieldRegion, position, buffer, offset, copied)
            }
            return copied
        }

        override fun getSize(): Long = totalSize

        override fun close() {
            runCatching { channel.close() }
            runCatching { raf.close() }
        }
    }

    /**
     * O(1)-seekable Media3 [DataSource] reading directly via [FileChannel] and unscrambling bytes
     * below [shieldRegion] on the fly with zero extra memory allocation.
     */
    @UnstableApi
    class ShieldMedia3DataSource(
        private val isShield: Boolean,
        private val seedLong: Long,
        private val shieldRegion: Int
    ) : BaseDataSource(/* isNetwork = */ false) {
        private var raf: RandomAccessFile? = null
        private var channel: FileChannel? = null
        private var uri: Uri? = null
        private var fileSize: Long = 0L
        private var currentPos: Long = 0L
        private var bytesRemaining: Long = 0L
        private var opened = false

        override fun open(dataSpec: DataSpec): Long {
            uri = dataSpec.uri
            transferInitializing(dataSpec)
            val path = dataSpec.uri.path ?: throw IOException("Missing media path")
            val file = File(path)
            val r = RandomAccessFile(file, "r")
            raf = r
            channel = r.channel
            fileSize = file.length()
            if (dataSpec.position > fileSize) {
                throw EOFException("Seek position beyond EOF")
            }
            currentPos = dataSpec.position
            bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                minOf(dataSpec.length, fileSize - currentPos)
            } else {
                fileSize - currentPos
            }
            opened = true
            transferStarted(dataSpec)
            return bytesRemaining
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (bytesRemaining <= 0L) return C.RESULT_END_OF_INPUT
            val ch = channel ?: throw IOException("Channel closed")
            val toRead = minOf(length.toLong(), bytesRemaining).toInt()
            val n = ch.read(ByteBuffer.wrap(buffer, offset, toRead), currentPos)
            if (n <= 0) return C.RESULT_END_OF_INPUT
            if (isShield && currentPos < shieldRegion.toLong()) {
                ShieldScrambler.xorInPlace(seedLong, shieldRegion, currentPos, buffer, offset, n)
            }
            currentPos += n.toLong()
            bytesRemaining -= n.toLong()
            bytesTransferred(n)
            return n
        }

        override fun getUri(): Uri? = uri

        override fun close() {
            uri = null
            runCatching { channel?.close() }
            runCatching { raf?.close() }
            channel = null
            raf = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }
}
