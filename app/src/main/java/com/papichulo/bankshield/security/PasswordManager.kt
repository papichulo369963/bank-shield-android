package com.papichulo.bankshield.security

import android.content.Context

sealed class VerificationResult {
    data object Success : VerificationResult()
    data class Failed(val attemptsRemaining: Int) : VerificationResult()
    data object LockedOut : VerificationResult()
    data object NotConfigured : VerificationResult()
}

/**
 * Manages the Master Password lifecycle and brute-force lockout counter (3 failures -> lockNow).
 */
class PasswordManager(context: Context) {

    private val prefs = EncryptedPrefsProvider.getPrefs(context, PREFS_NAME)

    fun isPasswordSet(): Boolean {
        val hash = prefs.getString(KEY_HASH, null)
        val salt = prefs.getString(KEY_SALT, null)
        return !hash.isNullOrEmpty() && !salt.isNullOrEmpty()
    }

    fun setPassword(rawPassword: String) {
        require(rawPassword.length >= 4) { "La contraseña debe tener al menos 4 caracteres." }
        val hashed = PasswordHasher.hash(rawPassword)
        prefs.edit()
            .putString(KEY_HASH, hashed.hashBase64)
            .putString(KEY_SALT, hashed.saltBase64)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .apply()
    }

    fun verifyPassword(rawPassword: String): VerificationResult {
        val hash = prefs.getString(KEY_HASH, null)
        val salt = prefs.getString(KEY_SALT, null)
        if (hash.isNullOrEmpty() || salt.isNullOrEmpty()) {
            return VerificationResult.NotConfigured
        }

        return if (PasswordHasher.verify(rawPassword, hash, salt)) {
            resetFailures()
            VerificationResult.Success
        } else {
            val failures = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
            if (failures >= MAX_ATTEMPTS) {
                prefs.edit().putInt(KEY_FAILED_ATTEMPTS, 0).apply()
                VerificationResult.LockedOut
            } else {
                prefs.edit().putInt(KEY_FAILED_ATTEMPTS, failures).apply()
                VerificationResult.Failed(MAX_ATTEMPTS - failures)
            }
        }
    }

    fun resetFailures() {
        prefs.edit().putInt(KEY_FAILED_ATTEMPTS, 0).apply()
    }

    companion object {
        private const val PREFS_NAME = "bank_shield_auth"
        private const val KEY_HASH = "master_hash"
        private const val KEY_SALT = "master_salt"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        const val MAX_ATTEMPTS = 3
    }
}
