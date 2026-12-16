package com.example.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object CryptoManager {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val MASTER_KEY_ALIAS = "UmbraVaultMasterKey"
    private const val AES_GCM = "AES/GCM/NoPadding"
    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val GCM_TAG_BITS = 128
    private const val GCM_TAG_BYTES = 16
    private const val IV_BYTES = 12
    private const val MAGIC = 0x554D4252 // "UMBR"
    private const val CHUNK_SIZE = 256 * 1024 // 256 KB
    private const val HEADER_BYTES = 16 // magic(4) + chunkSize(4) + plainSize(8)

    private val secureRandom = SecureRandom()

    fun generateSalt(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun hashSecret(secret: String, saltBase64: String): String {
        val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
        val spec = PBEKeySpec(secret.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance(PBKDF2_ALGO)
        val derived = factory.generateSecret(spec).encoded
        return Base64.encodeToString(derived, Base64.NO_WRAP)
    }

    fun verifySecret(secret: String, saltBase64: String, expectedHashBase64: String): Boolean {
        if (saltBase64.isEmpty() || expectedHashBase64.isEmpty()) return false
        val actual = Base64.decode(hashSecret(secret, saltBase64), Base64.NO_WRAP)
        val expected = Base64.decode(expectedHashBase64, Base64.NO_WRAP)
        return MessageDigest.isEqual(actual, expected)
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = java.security.KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = javax.crypto.KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            MASTER_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun encryptBytes(plain: ByteArray): ByteArray {
        val key = getOrCreateMasterKey()
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain)
        val out = ByteBuffer.allocate(4 + iv.size + encrypted.size)
        out.putInt(iv.size)
        out.put(iv)
        out.put(encrypted)
        return out.array()
    }

    fun decryptBytes(payload: ByteArray): ByteArray {
        val buf = ByteBuffer.wrap(payload)
        val ivLen = buf.int
        val iv = ByteArray(ivLen)
        buf.get(iv)
        val encrypted = ByteArray(buf.remaining())
        buf.get(encrypted)
        val key = getOrCreateMasterKey()
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(encrypted)
    }

    /**
     * Encrypts [input] in 256KB AES-256-GCM chunks to [targetFile].
     * Returns total plaintext bytes written.
     */
    fun encryptStreamToFile(input: InputStream, targetFile: File, expectedPlainSize: Long = -1L): Long {
        val key = getOrCreateMasterKey()
        val buffer = ByteArray(CHUNK_SIZE)
        var totalPlain = 0L
        RandomAccessFile(targetFile, "rw").use { raf ->
            raf.setLength(0L)
            // Reserve 16-byte header
            raf.writeInt(MAGIC)
            raf.writeInt(CHUNK_SIZE)
            raf.writeLong(expectedPlainSize)

            while (true) {
                var read = 0
                while (read < CHUNK_SIZE) {
                    val r = input.read(buffer, read, CHUNK_SIZE - read)
                    if (r == -1) break
                    read += r
                }
                if (read <= 0) break
                totalPlain += read

                val cipher = Cipher.getInstance(AES_GCM)
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val iv = cipher.iv // 12 bytes
                val cipherBytes = cipher.doFinal(buffer, 0, read)
                raf.write(iv)
                raf.writeInt(cipherBytes.size)
                raf.write(cipherBytes)
            }
            // Write final plaintext size into header
            raf.seek(8L)
            raf.writeLong(totalPlain)
        }
        return totalPlain
    }

    fun encryptFileInPlace(sourceFile: File, targetFile: File): Long {
        FileInputStream(sourceFile).use { fis ->
            return encryptStreamToFile(fis, targetFile, sourceFile.length())
        }
    }

    fun isEncryptedVaultFile(file: File): Boolean {
        if (!file.exists() || file.length() < HEADER_BYTES) return false
        return try {
            DataInputStream(FileInputStream(file)).use { dis ->
                dis.readInt() == MAGIC
            }
        } catch (_: Exception) {
            false
        }
    }

    fun readPlainSize(file: File): Long {
        if (!isEncryptedVaultFile(file)) return file.length()
        return DataInputStream(FileInputStream(file)).use { dis ->
            dis.readInt() // magic
            dis.readInt() // chunkSize
            dis.readLong()
        }
    }

    fun decryptFileToStream(sourceFile: File, output: OutputStream) {
        if (!isEncryptedVaultFile(sourceFile)) {
            FileInputStream(sourceFile).use { it.copyTo(output, CHUNK_SIZE) }
            return
        }
        val key = getOrCreateMasterKey()
        DataInputStream(FileInputStream(sourceFile)).use { dis ->
            val magic = dis.readInt()
            if (magic != MAGIC) throw IOException("Invalid encrypted vault header")
            dis.readInt() // chunkSize
            dis.readLong() // totalPlainSize

            while (true) {
                val iv = ByteArray(IV_BYTES)
                try {
                    dis.readFully(iv)
                } catch (_: EOFException) {
                    break
                }
                val cipherLen = dis.readInt()
                val cipherBytes = ByteArray(cipherLen)
                dis.readFully(cipherBytes)

                val cipher = Cipher.getInstance(AES_GCM)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                val plain = cipher.doFinal(cipherBytes)
                output.write(plain)
            }
        }
    }

    fun decryptFileToBytes(sourceFile: File): ByteArray {
        val baos = ByteArrayOutputStream()
        decryptFileToStream(sourceFile, baos)
        return baos.toByteArray()
    }

    fun decryptFileToTempFile(sourceFile: File, tempFile: File): File {
        FileOutputStream(tempFile).use { fos ->
            decryptFileToStream(sourceFile, fos)
        }
        return tempFile
    }

    fun openDecryptedInputStream(sourceFile: File): InputStream {
        if (!isEncryptedVaultFile(sourceFile)) return FileInputStream(sourceFile)
        return ChunkedDecryptInputStream(sourceFile, getOrCreateMasterKey())
    }

    fun openEncryptedMediaDataSource(sourceFile: File): android.media.MediaDataSource {
        return EncryptedRandomAccessMediaDataSource(sourceFile)
    }

    /**
     * Password-based stream encryption for portable `.umbra` backup files.
     */
    fun derivePasswordKey(password: String, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance(PBKDF2_ALGO)
        val encoded = factory.generateSecret(spec).encoded
        return SecretKeySpec(encoded, "AES")
    }

    private const val BACKUP_MAGIC_V1 = 0x554D4242 // "UMBB"
    private const val BACKUP_MAGIC_V2 = 0x554D4232 // "UMB2"

    fun encryptBackupStream(input: InputStream, output: OutputStream, password: String) {
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val key = derivePasswordKey(password, salt)
        val digest = MessageDigest.getInstance("SHA-256")
        val dos = DataOutputStream(output)
        dos.writeInt(BACKUP_MAGIC_V2)
        dos.write(salt)
        val buf = ByteArray(CHUNK_SIZE)
        while (true) {
            var read = 0
            while (read < CHUNK_SIZE) {
                val r = input.read(buf, read, CHUNK_SIZE - read)
                if (r == -1) break
                read += r
            }
            if (read <= 0) break
            digest.update(buf, 0, read)
            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val enc = cipher.doFinal(buf, 0, read)
            dos.writeByte(1) // data chunk marker
            dos.write(iv)
            dos.writeInt(enc.size)
            dos.write(enc)
        }
        dos.writeByte(0) // EOF marker followed by plaintext SHA-256 checksum
        dos.write(digest.digest())
        dos.flush()
    }

    fun decryptBackupStream(input: InputStream, output: OutputStream, password: String) {
        val dis = DataInputStream(input)
        val magic = dis.readInt()
        when (magic) {
            BACKUP_MAGIC_V2 -> {
                val salt = ByteArray(16)
                dis.readFully(salt)
                val key = derivePasswordKey(password, salt)
                val digest = MessageDigest.getInstance("SHA-256")
                var sawEofMarker = false
                while (true) {
                    val marker = dis.readByte().toInt()
                    if (marker == 0) {
                        sawEofMarker = true
                        break
                    }
                    if (marker != 1) throw IOException("Corrupted .umbra backup chunk marker")
                    val iv = ByteArray(IV_BYTES)
                    dis.readFully(iv)
                    val encLen = dis.readInt()
                    if (encLen <= GCM_TAG_BYTES || encLen > CHUNK_SIZE + GCM_TAG_BYTES + 64) {
                        throw IOException("Invalid .umbra backup chunk length")
                    }
                    val enc = ByteArray(encLen)
                    dis.readFully(enc)
                    val cipher = Cipher.getInstance(AES_GCM)
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                    val plain = cipher.doFinal(enc)
                    digest.update(plain)
                    output.write(plain)
                }
                if (!sawEofMarker) throw IOException("Truncated .umbra backup stream")
                val expectedSha = ByteArray(32)
                dis.readFully(expectedSha)
                val actualSha = digest.digest()
                if (!MessageDigest.isEqual(actualSha, expectedSha)) {
                    throw IOException("Backup EOF checksum verification failed")
                }
                output.flush()
            }
            BACKUP_MAGIC_V1 -> {
                val salt = ByteArray(16)
                dis.readFully(salt)
                val key = derivePasswordKey(password, salt)
                while (true) {
                    val iv = ByteArray(IV_BYTES)
                    try {
                        dis.readFully(iv)
                    } catch (_: EOFException) {
                        break
                    }
                    val encLen = dis.readInt()
                    val enc = ByteArray(encLen)
                    dis.readFully(enc)
                    val cipher = Cipher.getInstance(AES_GCM)
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                    output.write(cipher.doFinal(enc))
                }
                output.flush()
            }
            else -> throw IOException("Invalid .umbra backup format")
        }
    }

    private class ChunkedDecryptInputStream(
        file: File,
        private val key: SecretKey
    ) : InputStream() {
        private val dis = DataInputStream(FileInputStream(file))
        private var currentChunk: ByteArray = ByteArray(0)
        private var chunkPos = 0

        init {
            val magic = dis.readInt()
            if (magic != MAGIC) throw IOException("Invalid encrypted file")
            dis.readInt() // chunkSize
            dis.readLong() // plainSize
        }

        private fun loadNextChunk(): Boolean {
            val iv = ByteArray(IV_BYTES)
            try {
                dis.readFully(iv)
            } catch (_: EOFException) {
                return false
            }
            val cipherLen = dis.readInt()
            val cipherBytes = ByteArray(cipherLen)
            dis.readFully(cipherBytes)
            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            currentChunk = cipher.doFinal(cipherBytes)
            chunkPos = 0
            return true
        }

        override fun read(): Int {
            if (chunkPos >= currentChunk.size && !loadNextChunk()) return -1
            return currentChunk[chunkPos++].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (chunkPos >= currentChunk.size && !loadNextChunk()) return -1
            val avail = minOf(len, currentChunk.size - chunkPos)
            System.arraycopy(currentChunk, chunkPos, b, off, avail)
            chunkPos += avail
            return avail
        }

        override fun close() {
            dis.close()
        }
    }

    /**
     * Media3 random-access DataSource for streaming encrypted vault videos at O(1) seek cost.
     */
    @UnstableApi
    class EncryptedMedia3DataSource : BaseDataSource(/* isNetwork = */ false) {
        private var raf: RandomAccessFile? = null
        private var uri: android.net.Uri? = null
        private var chunkSize: Int = CHUNK_SIZE
        private var plainSize: Long = 0L
        private var currentPosition: Long = 0L
        private var bytesRemaining: Long = 0L
        private var cachedChunkIndex: Long = -1L
        private var cachedPlainChunk: ByteArray = ByteArray(0)
        private var opened = false

        override fun open(dataSpec: DataSpec): Long {
            uri = dataSpec.uri
            transferInitializing(dataSpec)
            val path = dataSpec.uri.path ?: throw IOException("Missing file path")
            val file = File(path)
            val r = RandomAccessFile(file, "r")
            raf = r
            val magic = r.readInt()
            if (magic != MAGIC) throw IOException("Not an encrypted UMBRA file")
            chunkSize = r.readInt()
            plainSize = r.readLong()

            currentPosition = dataSpec.position
            if (currentPosition > plainSize) {
                throw IOException("Position out of range")
            }
            bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                minOf(dataSpec.length, plainSize - currentPosition)
            } else {
                plainSize - currentPosition
            }
            opened = true
            transferStarted(dataSpec)
            return bytesRemaining
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (bytesRemaining <= 0L) return C.RESULT_END_OF_INPUT

            val chunkIndex = currentPosition / chunkSize
            if (chunkIndex != cachedChunkIndex) {
                loadChunk(chunkIndex)
            }
            val inChunkOffset = (currentPosition % chunkSize).toInt()
            val availableInChunk = cachedPlainChunk.size - inChunkOffset
            if (availableInChunk <= 0) return C.RESULT_END_OF_INPUT

            val toRead = minOf(length.toLong(), bytesRemaining, availableInChunk.toLong()).toInt()
            System.arraycopy(cachedPlainChunk, inChunkOffset, buffer, offset, toRead)
            currentPosition += toRead
            bytesRemaining -= toRead
            bytesTransferred(toRead)
            return toRead
        }

        private fun loadChunk(chunkIndex: Long) {
            val r = raf ?: throw IOException("File closed")
            val encodedChunkStride = IV_BYTES.toLong() + 4L + chunkSize.toLong() + GCM_TAG_BYTES.toLong()
            val fileOffset = HEADER_BYTES.toLong() + chunkIndex * encodedChunkStride
            r.seek(fileOffset)
            val iv = ByteArray(IV_BYTES)
            r.readFully(iv)
            val cipherLen = r.readInt()
            val cipherBytes = ByteArray(cipherLen)
            r.readFully(cipherBytes)

            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            cachedPlainChunk = cipher.doFinal(cipherBytes)
            cachedChunkIndex = chunkIndex
        }

        override fun getUri(): android.net.Uri? = uri

        override fun close() {
            uri = null
            try {
                raf?.close()
            } finally {
                raf = null
                cachedChunkIndex = -1L
                cachedPlainChunk = ByteArray(0)
                if (opened) {
                    opened = false
                    transferEnded()
                }
            }
        }
    }

    private class EncryptedRandomAccessMediaDataSource(
        file: File
    ) : android.media.MediaDataSource() {
        private val raf = RandomAccessFile(file, "r")
        private val chunkSize: Int
        private val plainSize: Long
        private var cachedChunkIndex: Long = -1L
        private var cachedChunk: ByteArray = ByteArray(0)

        init {
            val magic = raf.readInt()
            if (magic != MAGIC) throw IOException("Not an encrypted UMBRA file")
            chunkSize = raf.readInt()
            plainSize = raf.readLong()
        }

        @Synchronized
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position < 0L || position >= plainSize) return -1
            if (size <= 0) return 0
            val totalAvail = minOf(size.toLong(), plainSize - position).toInt()
            var copied = 0
            var pos = position
            while (copied < totalAvail) {
                val chunkIndex = pos / chunkSize
                if (chunkIndex != cachedChunkIndex) {
                    val stride = IV_BYTES.toLong() + 4L + chunkSize.toLong() + GCM_TAG_BYTES.toLong()
                    raf.seek(HEADER_BYTES.toLong() + chunkIndex * stride)
                    val iv = ByteArray(IV_BYTES)
                    raf.readFully(iv)
                    val cipherLen = raf.readInt()
                    val cipherBytes = ByteArray(cipherLen)
                    raf.readFully(cipherBytes)
                    val cipher = Cipher.getInstance(AES_GCM)
                    cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
                    cachedChunk = cipher.doFinal(cipherBytes)
                    cachedChunkIndex = chunkIndex
                }
                val inChunk = (pos % chunkSize).toInt()
                val chunkAvail = cachedChunk.size - inChunk
                if (chunkAvail <= 0) break
                val step = minOf(totalAvail - copied, chunkAvail)
                System.arraycopy(cachedChunk, inChunk, buffer, offset + copied, step)
                copied += step
                pos += step
            }
            return if (copied > 0) copied else -1
        }

        @Synchronized
        override fun getSize(): Long = plainSize

        @Synchronized
        override fun close() {
            cachedChunk = ByteArray(0)
            cachedChunkIndex = -1L
            raf.close()
        }
    }
}
