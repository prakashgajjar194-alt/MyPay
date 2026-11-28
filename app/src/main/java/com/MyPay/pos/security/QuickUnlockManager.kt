package com.MyPay.pos.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class QuickUnlockState(
    val isMpinConfigured: Boolean = false,
    val isBiometricEnabled: Boolean = false,
    val enrolledEmail: String = "",
    val enrolledStoreName: String = "",
    val enrolledMerchantId: String = "",
    val enrolledAuthUid: String = "",
    val failedAttempts: Int = 0,
    val lockoutUntilMs: Long = 0L
) {
    val hasAnyQuickUnlock: Boolean get() = isMpinConfigured || isBiometricEnabled
    fun isLockedOut(nowMs: Long = System.currentTimeMillis()): Boolean = lockoutUntilMs > nowMs
    fun remainingLockoutSeconds(nowMs: Long = System.currentTimeMillis()): Long =
        ((lockoutUntilMs - nowMs).coerceAtLeast(0L) + 999L) / 1000L
}

data class QuickUnlockCredentials(
    val authUid: String,
    val email: String,
    val password: String,
    val refreshToken: String,
    val merchantId: String,
    val storeName: String
)

sealed class QuickUnlockVerificationResult {
    data class Success(val credentials: QuickUnlockCredentials) : QuickUnlockVerificationResult()
    data class InvalidPin(val attemptsRemaining: Int) : QuickUnlockVerificationResult()
    data class LockedOut(val remainingSeconds: Long) : QuickUnlockVerificationResult()
    data object NotConfigured : QuickUnlockVerificationResult()
}

class QuickUnlockManager(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "mypay_quick_unlock_prefs"
        private const val KEYSTORE_ALIAS = "mypay_quick_unlock_aes_key_v1"
        private const val MAX_MPIN_ATTEMPTS = 5
        private const val LOCKOUT_DURATION_MS = 60_000L
        private const val GCM_TAG_BITS = 128
        private const val GCM_IV_BYTES = 12

        private const val KEY_MPIN_HASH = "mpin_hash"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_ENROLLED_EMAIL = "enrolled_email"
        private const val KEY_ENROLLED_STORE = "enrolled_store"
        private const val KEY_ENROLLED_MERCHANT_ID = "enrolled_merchant_id"
        private const val KEY_ENROLLED_AUTH_UID = "enrolled_auth_uid"
        private const val KEY_ENCRYPTED_CREDS = "encrypted_creds_b64"
        private const val KEY_ENCRYPTED_IV = "encrypted_iv_b64"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKOUT_UNTIL_MS = "lockout_until_ms"
    }

    fun getState(): QuickUnlockState {
        val mpinConfigured = !prefs.getString(KEY_MPIN_HASH, null).isNullOrBlank()
        val bioEnabled = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)
        return QuickUnlockState(
            isMpinConfigured = mpinConfigured,
            isBiometricEnabled = bioEnabled,
            enrolledEmail = prefs.getString(KEY_ENROLLED_EMAIL, "") ?: "",
            enrolledStoreName = prefs.getString(KEY_ENROLLED_STORE, "") ?: "",
            enrolledMerchantId = prefs.getString(KEY_ENROLLED_MERCHANT_ID, "") ?: "",
            enrolledAuthUid = prefs.getString(KEY_ENROLLED_AUTH_UID, "") ?: "",
            failedAttempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0),
            lockoutUntilMs = prefs.getLong(KEY_LOCKOUT_UNTIL_MS, 0L)
        )
    }

    fun hasEnrollmentFor(authUid: String, email: String = ""): Boolean {
        val st = getState()
        if (!st.hasAnyQuickUnlock) return false
        val uidMatch = authUid.isNotBlank() && st.enrolledAuthUid.equals(authUid.trim(), ignoreCase = true)
        val emailMatch = email.isNotBlank() && st.enrolledEmail.equals(email.trim(), ignoreCase = true)
        return uidMatch || emailMatch
    }

    fun enrollMpin(
        authUid: String,
        email: String,
        password: String,
        refreshToken: String,
        merchantId: String,
        storeName: String,
        pin: String,
        enableBiometric: Boolean? = null
    ): Boolean {
        val cleanPin = pin.trim()
        if (cleanPin.length != 4 || !cleanPin.all { it in '0'..'9' }) return false
        val cleanUid = authUid.trim()
        val cleanEmail = email.trim().lowercase()
        val identityKey = cleanUid.ifBlank { cleanEmail }
        val hash = SecurityUtils.hashQuickMpin(identityKey, cleanPin)

        val existingCreds = decryptCredentials()
        val resolvedPassword = password.ifBlank { existingCreds?.password.orEmpty() }
        val resolvedRefresh = refreshToken.ifBlank { existingCreds?.refreshToken.orEmpty() }

        val creds = QuickUnlockCredentials(
            authUid = cleanUid,
            email = cleanEmail,
            password = resolvedPassword,
            refreshToken = resolvedRefresh,
            merchantId = merchantId.trim(),
            storeName = storeName.trim()
        )
        val encryptedOk = saveEncryptedCredentials(creds)
        if (!encryptedOk) return false

        val bioFlag = enableBiometric ?: prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)
        prefs.edit()
            .putString(KEY_MPIN_HASH, hash)
            .putBoolean(KEY_BIOMETRIC_ENABLED, bioFlag)
            .putString(KEY_ENROLLED_AUTH_UID, cleanUid)
            .putString(KEY_ENROLLED_EMAIL, cleanEmail)
            .putString(KEY_ENROLLED_MERCHANT_ID, merchantId.trim())
            .putString(KEY_ENROLLED_STORE, storeName.trim())
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL_MS, 0L)
            .apply()
        return true
    }

    fun saveBiometricEnrollment(
        authUid: String,
        email: String,
        password: String,
        refreshToken: String,
        merchantId: String,
        storeName: String,
        enabled: Boolean
    ): QuickUnlockState {
        val existingCreds = decryptCredentials()
        val cleanUid = authUid.trim().ifBlank { existingCreds?.authUid.orEmpty() }
        val cleanEmail = email.trim().lowercase().ifBlank { existingCreds?.email.orEmpty() }
        val creds = QuickUnlockCredentials(
            authUid = cleanUid,
            email = cleanEmail,
            password = password.ifBlank { existingCreds?.password.orEmpty() },
            refreshToken = refreshToken.ifBlank { existingCreds?.refreshToken.orEmpty() },
            merchantId = merchantId.trim().ifBlank { existingCreds?.merchantId.orEmpty() },
            storeName = storeName.trim().ifBlank { existingCreds?.storeName.orEmpty() }
        )
        saveEncryptedCredentials(creds)
        prefs.edit()
            .putBoolean(KEY_BIOMETRIC_ENABLED, enabled)
            .putString(KEY_ENROLLED_AUTH_UID, cleanUid)
            .putString(KEY_ENROLLED_EMAIL, cleanEmail)
            .putString(KEY_ENROLLED_MERCHANT_ID, creds.merchantId)
            .putString(KEY_ENROLLED_STORE, creds.storeName)
            .apply()
        return getState()
    }

    fun setBiometricEnabled(enabled: Boolean): QuickUnlockState {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
        return getState()
    }

    fun updateSessionCredentials(
        authUid: String,
        email: String,
        refreshToken: String,
        merchantId: String,
        storeName: String,
        password: String? = null
    ) {
        val st = getState()
        if (!st.hasAnyQuickUnlock) return
        val existing = decryptCredentials()
        val updated = QuickUnlockCredentials(
            authUid = authUid.trim().ifBlank { existing?.authUid.orEmpty() },
            email = email.trim().lowercase().ifBlank { existing?.email.orEmpty() },
            password = password?.takeIf { it.isNotBlank() } ?: existing?.password.orEmpty(),
            refreshToken = refreshToken.trim().ifBlank { existing?.refreshToken.orEmpty() },
            merchantId = merchantId.trim().ifBlank { existing?.merchantId.orEmpty() },
            storeName = storeName.trim().ifBlank { existing?.storeName.orEmpty() }
        )
        if (saveEncryptedCredentials(updated)) {
            prefs.edit()
                .putString(KEY_ENROLLED_AUTH_UID, updated.authUid)
                .putString(KEY_ENROLLED_EMAIL, updated.email)
                .putString(KEY_ENROLLED_MERCHANT_ID, updated.merchantId)
                .putString(KEY_ENROLLED_STORE, updated.storeName)
                .apply()
        }
    }

    fun verifyMpin(rawPin: String, nowMs: Long = System.currentTimeMillis()): QuickUnlockVerificationResult {
        val storedHash = prefs.getString(KEY_MPIN_HASH, null)?.trim().orEmpty()
        if (storedHash.isBlank()) {
            return QuickUnlockVerificationResult.NotConfigured
        }
        val lockoutUntil = prefs.getLong(KEY_LOCKOUT_UNTIL_MS, 0L)
        if (lockoutUntil > nowMs) {
            val remSec = ((lockoutUntil - nowMs) + 999L) / 1000L
            return QuickUnlockVerificationResult.LockedOut(remSec)
        }
        val uid = prefs.getString(KEY_ENROLLED_AUTH_UID, "") ?: ""
        val email = prefs.getString(KEY_ENROLLED_EMAIL, "") ?: ""
        val identityKey = uid.ifBlank { email }
        val cleanPin = rawPin.trim()
        val candidateHash = SecurityUtils.hashQuickMpin(identityKey, cleanPin)

        if (candidateHash == storedHash) {
            val creds = decryptCredentials() ?: return QuickUnlockVerificationResult.NotConfigured
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_LOCKOUT_UNTIL_MS, 0L)
                .apply()
            return QuickUnlockVerificationResult.Success(creds)
        }

        val previousAttempts = if (lockoutUntil > 0L) 0 else prefs.getInt(KEY_FAILED_ATTEMPTS, 0)
        val newAttempts = previousAttempts + 1
        return if (newAttempts >= MAX_MPIN_ATTEMPTS) {
            val newLockoutUntil = nowMs + LOCKOUT_DURATION_MS
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, newAttempts)
                .putLong(KEY_LOCKOUT_UNTIL_MS, newLockoutUntil)
                .apply()
            QuickUnlockVerificationResult.LockedOut(LOCKOUT_DURATION_MS / 1000L)
        } else {
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, newAttempts)
                .putLong(KEY_LOCKOUT_UNTIL_MS, 0L)
                .apply()
            QuickUnlockVerificationResult.InvalidPin(MAX_MPIN_ATTEMPTS - newAttempts)
        }
    }

    fun unlockWithBiometric(): QuickUnlockCredentials? {
        if (!prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)) return null
        val creds = decryptCredentials() ?: return null
        prefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL_MS, 0L)
            .apply()
        return creds
    }

    fun clearEnrollment() {
        prefs.edit().clear().apply()
    }

    private fun saveEncryptedCredentials(creds: QuickUnlockCredentials): Boolean {
        return try {
            val json = JSONObject().apply {
                put("authUid", creds.authUid)
                put("email", creds.email)
                put("password", creds.password)
                put("refreshToken", creds.refreshToken)
                put("merchantId", creds.merchantId)
                put("storeName", creds.storeName)
            }.toString()
            val (key, isKeystoreBacked) = resolveSecretKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            if (isKeystoreBacked) {
                cipher.init(Cipher.ENCRYPT_MODE, key)
            } else {
                val iv = ByteArray(GCM_IV_BYTES)
                SecureRandom().nextBytes(iv)
                cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            }
            val ivBytes = cipher.iv
            val cipherBytes = cipher.doFinal(json.toByteArray(Charsets.UTF_8))
            prefs.edit()
                .putString(KEY_ENCRYPTED_IV, Base64.encodeToString(ivBytes, Base64.NO_WRAP))
                .putString(KEY_ENCRYPTED_CREDS, Base64.encodeToString(cipherBytes, Base64.NO_WRAP))
                .apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun decryptCredentials(): QuickUnlockCredentials? {
        val ivB64 = prefs.getString(KEY_ENCRYPTED_IV, null) ?: return null
        val dataB64 = prefs.getString(KEY_ENCRYPTED_CREDS, null) ?: return null
        return try {
            val ivBytes = Base64.decode(ivB64, Base64.NO_WRAP)
            val cipherBytes = Base64.decode(dataB64, Base64.NO_WRAP)
            val (key, _) = resolveSecretKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, ivBytes))
            val plainJson = String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
            val obj = JSONObject(plainJson)
            QuickUnlockCredentials(
                authUid = obj.optString("authUid", ""),
                email = obj.optString("email", ""),
                password = obj.optString("password", ""),
                refreshToken = obj.optString("refreshToken", ""),
                merchantId = obj.optString("merchantId", ""),
                storeName = obj.optString("storeName", "")
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveSecretKey(): Pair<SecretKey, Boolean> {
        try {
            val ks = KeyStore.getInstance("AndroidKeyStore")
            ks.load(null)
            val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
            if (existing != null) return existing to true
            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val spec = KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGen.init(spec)
            return keyGen.generateKey() to true
        } catch (_: Throwable) {
            // JVM / Robolectric fallback when AndroidKeyStore hardware provider is unavailable
            val seed = MessageDigest.getInstance("SHA-256")
                .digest("${context.packageName}:$KEYSTORE_ALIAS:jvm_fallback".toByteArray(Charsets.UTF_8))
            return SecretKeySpec(seed, "AES") to false
        }
    }
}
