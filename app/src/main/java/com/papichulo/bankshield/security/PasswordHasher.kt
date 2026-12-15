package com.papichulo.bankshield.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Pure JVM PBKDF2WithHmacSHA256 password hasher with per-password random salt
 * and constant-time comparison.
 */
object PasswordHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    data class HashedPassword(
        val hashBase64: String,
        val saltBase64: String
    )

    fun hash(rawPassword: String): HashedPassword {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val derived = deriveKey(rawPassword, salt)
        val encoder = Base64.getEncoder()
        return HashedPassword(
            hashBase64 = encoder.encodeToString(derived),
            saltBase64 = encoder.encodeToString(salt)
        )
    }

    fun verify(rawPassword: String, expectedHashBase64: String, saltBase64: String): Boolean {
        if (rawPassword.isEmpty() || expectedHashBase64.isEmpty() || saltBase64.isEmpty()) {
            return false
        }
        return try {
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(saltBase64)
            val expectedHash = decoder.decode(expectedHashBase64)
            val actualHash = deriveKey(rawPassword, salt)
            MessageDigest.isEqual(actualHash, expectedHash)
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun deriveKey(rawPassword: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(rawPassword.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
