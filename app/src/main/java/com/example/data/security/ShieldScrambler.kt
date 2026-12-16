package com.example.data.security

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Shield storage scrambling/obfuscation utility.
 *
 * IMPORTANT SECURITY NOTE:
 * Shield is lightweight file-header scrambling/obfuscation, NOT cryptographic encryption.
 * It hides file signatures (magic bytes, EXIF, container headers) from media scanners,
 * file managers, and automated carving tools with near-zero CPU and zero extra RAM cost.
 * For true cryptographic protection against determined attackers with root or full device
 * access, users must enable the optional AES-256-GCM "Encrypt files" toggle.
 */
object ShieldScrambler {
    const val DEFAULT_SHIELD_REGION: Int = 65_536 // 64 KB
    const val SEED_BYTES: Int = 8

    private val secureRandom = SecureRandom()

    fun generateSeed(): ByteArray = ByteArray(SEED_BYTES).also { secureRandom.nextBytes(it) }

    fun generateOpaqueHexName(byteCount: Int = 16): String {
        val bytes = ByteArray(byteCount)
        secureRandom.nextBytes(bytes)
        val hexChars = CharArray(byteCount * 2)
        val digits = "0123456789abcdef"
        for (i in 0 until byteCount) {
            val v = bytes[i].toInt() and 0xFF
            hexChars[i * 2] = digits[v ushr 4]
            hexChars[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(hexChars)
    }

    fun seedFromBytes(seed: ByteArray): Long {
        if (seed.isEmpty()) return 0L
        var value = 0L
        val limit = minOf(seed.size, 8)
        for (i in 0 until limit) {
            value = value or ((seed[i].toLong() and 0xFFL) shl (i * 8))
        }
        return value
    }

    fun splitMix64(x: Long): Long {
        var z = x + 0x9E3779B97F4A7C15UL.toLong()
        z = (z xor (z ushr 30)) * 0xBF58476D1CE4E5B9UL.toLong()
        z = (z xor (z ushr 27)) * 0x94D049BB133111EBUL.toLong()
        return z xor (z ushr 31)
    }

    /**
     * Symmetric, O(1)-seekable position-based XOR across `[fileOffset, fileOffset + len)`.
     * Only bytes at file offsets `< shieldRegion` are transformed; bytes at or past
     * `shieldRegion` are left completely untouched.
     */
    fun xorInPlace(
        seedLong: Long,
        shieldRegion: Int,
        fileOffset: Long,
        buffer: ByteArray,
        bufOffset: Int = 0,
        len: Int = buffer.size - bufOffset
    ) {
        if (len <= 0 || shieldRegion <= 0 || fileOffset >= shieldRegion.toLong()) return
        val maxEndOffset = minOf(fileOffset + len.toLong(), shieldRegion.toLong())
        val scrambleCount = (maxEndOffset - fileOffset).toInt()
        if (scrambleCount <= 0) return

        var i = 0
        var pos = fileOffset

        // Align to 8-byte block boundary if starting mid-block
        val startRem = (pos and 7L).toInt()
        if (startRem != 0) {
            val keyBlock = splitMix64(seedLong xor (pos ushr 3))
            val firstSpan = minOf(8 - startRem, scrambleCount)
            for (k in 0 until firstSpan) {
                val shift = (startRem + k) shl 3
                val ksByte = ((keyBlock ushr shift) and 0xFFL).toInt()
                buffer[bufOffset + i] = (buffer[bufOffset + i].toInt() xor ksByte).toByte()
                i++
                pos++
            }
        }

        // Fast 8-byte block loop: one SplitMix64 call per 8 bytes
        while (i + 8 <= scrambleCount) {
            val keyBlock = splitMix64(seedLong xor (pos ushr 3))
            val idx = bufOffset + i
            buffer[idx] = (buffer[idx].toInt() xor (keyBlock.toInt() and 0xFF)).toByte()
            buffer[idx + 1] = (buffer[idx + 1].toInt() xor ((keyBlock ushr 8).toInt() and 0xFF)).toByte()
            buffer[idx + 2] = (buffer[idx + 2].toInt() xor ((keyBlock ushr 16).toInt() and 0xFF)).toByte()
            buffer[idx + 3] = (buffer[idx + 3].toInt() xor ((keyBlock ushr 24).toInt() and 0xFF)).toByte()
            buffer[idx + 4] = (buffer[idx + 4].toInt() xor ((keyBlock ushr 32).toInt() and 0xFF)).toByte()
            buffer[idx + 5] = (buffer[idx + 5].toInt() xor ((keyBlock ushr 40).toInt() and 0xFF)).toByte()
            buffer[idx + 6] = (buffer[idx + 6].toInt() xor ((keyBlock ushr 48).toInt() and 0xFF)).toByte()
            buffer[idx + 7] = (buffer[idx + 7].toInt() xor ((keyBlock ushr 56).toInt() and 0xFF)).toByte()
            i += 8
            pos += 8L
        }

        // Remaining tail bytes (< 8)
        if (i < scrambleCount) {
            val keyBlock = splitMix64(seedLong xor (pos ushr 3))
            var k = 0
            while (i < scrambleCount) {
                val ksByte = ((keyBlock ushr (k shl 3)) and 0xFFL).toInt()
                buffer[bufOffset + i] = (buffer[bufOffset + i].toInt() xor ksByte).toByte()
                i++
                k++
            }
        }
    }

    /**
     * Derives a deterministic opaque 32-hex key for thumbnails from an item UUID and tier,
     * so thumbnail names on disk never expose UUIDs or dimensions or extensions.
     */
    fun opaqueThumbHexName(uuid: String, tierPx: Int, schema: String = "q92"): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("umbra_thumb:${schema}:${uuid}:t${tierPx}".toByteArray(Charsets.UTF_8))
        val hexChars = CharArray(32)
        val digits = "0123456789abcdef"
        for (i in 0 until 16) {
            val v = digest[i].toInt() and 0xFF
            hexChars[i * 2] = digits[v ushr 4]
            hexChars[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(hexChars)
    }

    fun opaqueThumbSeed(uuid: String, tierPx: Int): Long {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("umbra_thumb_seed:${uuid}:t${tierPx}".toByteArray(Charsets.UTF_8))
        return seedFromBytes(digest)
    }

    /**
     * Computes SHA-256 over the first 64KB and last 64KB of a logical (unscrambled) file
     * using only a reusable 64KB buffer.
     */
    fun sha256HeadTail64K(
        totalSize: Long,
        readAt: (offset: Long, dest: ByteArray, len: Int) -> Int
    ): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        if (totalSize <= 0L) return digest.digest()
        val buf = ByteArray(DEFAULT_SHIELD_REGION)
        val headLen = minOf(totalSize, DEFAULT_SHIELD_REGION.toLong()).toInt()
        var headRead = 0
        while (headRead < headLen) {
            val r = readAt(headRead.toLong(), buf, headLen - headRead)
            if (r <= 0) break
            digest.update(buf, 0, r)
            headRead += r
        }
        if (totalSize > DEFAULT_SHIELD_REGION.toLong()) {
            val tailStart = maxOf(DEFAULT_SHIELD_REGION.toLong(), totalSize - DEFAULT_SHIELD_REGION.toLong())
            val tailLen = (totalSize - tailStart).toInt()
            var tailRead = 0
            while (tailRead < tailLen) {
                val r = readAt(tailStart + tailRead, buf, tailLen - tailRead)
                if (r <= 0) break
                digest.update(buf, 0, r)
                tailRead += r
            }
        }
        return digest.digest()
    }
}
