package com.example.data.security

import android.util.Base64
import java.security.SecureRandom
import kotlin.math.abs

/**
 * Manages the scrambled 10-digit PIN keypad layout.
 * Generated once via SecureRandom when creating/changing the PIN, encrypted with the AndroidKeyStore master key,
 * and persisted so the user learns a consistent spatial layout rather than reshuffling every attempt.
 */
object PinKeypadHelper {
    const val FALLBACK_LAYOUT = "7392618450"
    private val FORBIDDEN_ROWS = setOf("123", "456", "789", "321", "654", "987", "012", "210", "780")
    private val secureRandom = SecureRandom()

    fun generateScrambledLayout(): String {
        val digits = ('0'..'9').toMutableList()
        repeat(200) {
            // Fisher-Yates shuffle with SecureRandom
            for (i in digits.size - 1 downTo 1) {
                val j = secureRandom.nextInt(i + 1)
                val tmp = digits[i]
                digits[i] = digits[j]
                digits[j] = tmp
            }
            val candidate = digits.joinToString("")
            if (isValidLayout(candidate)) return candidate
        }
        return FALLBACK_LAYOUT
    }

    fun isValidLayout(layout: String): Boolean {
        if (layout.length != 10) return false
        if (layout.toSet().size != 10 || !layout.all { it in '0'..'9' }) return false

        val row1 = layout.substring(0, 3)
        val row2 = layout.substring(3, 6)
        val row3 = layout.substring(6, 9)
        if (row1 in FORBIDDEN_ROWS || row2 in FORBIDDEN_ROWS || row3 in FORBIDDEN_ROWS) return false

        // Reject any run of 3 consecutive ascending or descending digits in reading order
        for (i in 0..7) {
            val a = layout[i].digitToInt()
            val b = layout[i + 1].digitToInt()
            val c = layout[i + 2].digitToInt()
            if ((b - a == 1 && c - b == 1) || (b - a == -1 && c - b == -1)) {
                return false
            }
        }
        return true
    }

    fun encryptLayout(layout: String): String {
        val valid = if (isValidLayout(layout)) layout else FALLBACK_LAYOUT
        val enc = CryptoManager.encryptBytes(valid.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(enc, Base64.NO_WRAP)
    }

    fun decryptLayoutOrFallback(encryptedBase64: String): String {
        if (encryptedBase64.isBlank()) return FALLBACK_LAYOUT
        return runCatching {
            val raw = Base64.decode(encryptedBase64, Base64.NO_WRAP)
            val plain = String(CryptoManager.decryptBytes(raw), Charsets.UTF_8)
            if (isValidLayout(plain)) plain else FALLBACK_LAYOUT
        }.getOrDefault(FALLBACK_LAYOUT)
    }
}
