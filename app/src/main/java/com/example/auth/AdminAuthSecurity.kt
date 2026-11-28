package com.example.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * وحدة أمان مصادقة الإدارة لتطبيق «خطابة مسيار».
 * تعتمد التحقق الآمن عبر PBKDF2-HMAC-SHA256 (متوافقة مع Android API 24+) ومقارنة ثابتة الزمن
 * دون تخزين أي كلمة مرور نصية صريحة داخل الكود المصدري.
 */
object AdminAuthSecurity {
    const val PRIMARY_ADMIN_EMAIL = "alyhr333@gmail.com"

    private const val PBKDF2_ITERATIONS = 100_000
    private const val DERIVED_KEY_BYTES = 32
    private const val BOOTSTRAP_SALT_HEX = "2626c76454adf071aa2eab75459bff8a"
    private const val BOOTSTRAP_HASH_HEX = "ef369870c261979c6abda5381f1982d55796b102ef3a17a434d8ee7ad9a6cd5c"

    fun isPrimaryAdminEmail(email: String?): Boolean {
        return email?.trim()?.lowercase(Locale.ROOT) == PRIMARY_ADMIN_EMAIL
    }

    fun verifyBootstrapAdminPassword(password: String): Boolean {
        if (password.isEmpty()) return false
        return verifyPassword(
            password = password,
            saltHex = BOOTSTRAP_SALT_HEX,
            expectedHashHex = BOOTSTRAP_HASH_HEX
        )
    }

    fun verifyStoredRecord(password: String, storedRecord: String): Boolean {
        val parts = storedRecord.trim().split(":")
        if (parts.size != 2) return false
        return verifyPassword(password, parts[0], parts[1])
    }

    fun createStoredPasswordRecord(newPassword: String): String {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val derived = pbkdf2HmacSha256(
            password = newPassword.toByteArray(Charsets.UTF_8),
            salt = salt,
            iterations = PBKDF2_ITERATIONS,
            keyLengthBytes = DERIVED_KEY_BYTES
        )
        return "${salt.toHexString()}:${derived.toHexString()}"
    }

    fun verifyPassword(password: String, saltHex: String, expectedHashHex: String): Boolean {
        val salt = hexToBytes(saltHex) ?: return false
        val expected = hexToBytes(expectedHashHex) ?: return false
        val actual = pbkdf2HmacSha256(
            password = password.toByteArray(Charsets.UTF_8),
            salt = salt,
            iterations = PBKDF2_ITERATIONS,
            keyLengthBytes = expected.size
        )
        return MessageDigest.isEqual(actual, expected)
    }

    private fun pbkdf2HmacSha256(
        password: ByteArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBytes: Int
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password, "HmacSHA256"))
        val hashLen = mac.macLength
        val blocks = (keyLengthBytes + hashLen - 1) / hashLen
        val output = ByteArray(blocks * hashLen)
        val intBlock = ByteArray(4)

        for (i in 1..blocks) {
            intBlock[0] = ((i ushr 24) and 0xFF).toByte()
            intBlock[1] = ((i ushr 16) and 0xFF).toByte()
            intBlock[2] = ((i ushr 8) and 0xFF).toByte()
            intBlock[3] = (i and 0xFF).toByte()

            mac.reset()
            mac.update(salt)
            mac.update(intBlock)
            var u = mac.doFinal()
            val t = u.copyOf()

            for (c in 1 until iterations) {
                mac.reset()
                u = mac.doFinal(u)
                for (j in t.indices) {
                    t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                }
            }
            System.arraycopy(t, 0, output, (i - 1) * hashLen, hashLen)
        }
        return output.copyOf(keyLengthBytes)
    }

    private fun ByteArray.toHexString(): String {
        val sb = StringBuilder(size * 2)
        for (b in this) {
            sb.append(String.format(Locale.ROOT, "%02x", b.toInt() and 0xFF))
        }
        return sb.toString()
    }

    private fun hexToBytes(hex: String): ByteArray? {
        val clean = hex.trim()
        if (clean.isEmpty() || clean.length % 2 != 0) return null
        val out = ByteArray(clean.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(clean[i * 2], 16)
            val lo = Character.digit(clean[i * 2 + 1], 16)
            if (hi == -1 || lo == -1) return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }
}
