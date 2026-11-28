package com.MyPay.pos.totp

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class TotpKeystoreUnavailableException(
    message: String,
    cause: Throwable? = null
) : SecurityException(message, cause)

interface TotpCipherProvider {
    @Throws(TotpKeystoreUnavailableException::class)
    fun encrypt(plainText: String): String

    @Throws(TotpKeystoreUnavailableException::class)
    fun decrypt(encoded: String): String
}

/**
 * Production Fail-Closed AndroidKeyStore AES-256-GCM cipher provider.
 * NEVER falls back to unencrypted Base64 or plaintext.
 */
class AndroidKeystoreCipherProvider(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : TotpCipherProvider {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "mypay_totp_module_aes_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFIX_GCM = "GCM1:"
    }

    private fun getOrCreateKey(): SecretKey {
        return try {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = ks.getKey(keyAlias, null) as? SecretKey
            if (existing != null) return existing
            val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            kg.init(
                KeyGenParameterSpec.Builder(
                    keyAlias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            kg.generateKey()
        } catch (t: Throwable) {
            throw TotpKeystoreUnavailableException(
                "Android Keystore AES-256-GCM is unavailable (fail-closed)",
                t
            )
        }
    }

    override fun encrypt(plainText: String): String {
        val key = getOrCreateKey()
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val ctB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            "$PREFIX_GCM$ivB64:$ctB64"
        } catch (t: Throwable) {
            throw TotpKeystoreUnavailableException("Keystore encryption failed (fail-closed)", t)
        }
    }

    override fun decrypt(encoded: String): String {
        if (!encoded.startsWith(PREFIX_GCM)) {
            throw TotpKeystoreUnavailableException("Rejected unencrypted or legacy vault payload (fail-closed)")
        }
        val parts = encoded.split(":")
        if (parts.size != 3) {
            throw TotpKeystoreUnavailableException("Corrupted encrypted vault payload")
        }
        val key = getOrCreateKey()
        return try {
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            val ct = Base64.decode(parts[2], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (t: Throwable) {
            throw TotpKeystoreUnavailableException("Keystore decryption failed (fail-closed)", t)
        }
    }
}

/**
 * Ephemeral JVM AES-256-GCM cipher provider strictly for unit/Robolectric tests where AndroidKeyStore
 * daemon is absent. Production code MUST always use [AndroidKeystoreCipherProvider].
 */
internal class EphemeralAesGcmCipherProvider : TotpCipherProvider {
    private val secretKey: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    override fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(cipher.doFinal(plainText.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        return "GCM1:$ivB64:$ctB64"
    }

    override fun decrypt(encoded: String): String {
        if (!encoded.startsWith("GCM1:")) {
            throw TotpKeystoreUnavailableException("Rejected unencrypted vault payload")
        }
        val parts = encoded.split(":")
        if (parts.size != 3) throw TotpKeystoreUnavailableException("Corrupted payload")
        val iv = Base64.decode(parts[1], Base64.NO_WRAP)
        val ct = Base64.decode(parts[2], Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ct), Charsets.UTF_8)
    }
}

data class LocalTotpRecord(
    val userKey: String,
    val factorId: String,
    val friendlyName: String,
    val secret: String,
    val isEnabled: Boolean,
    val isCloudBacked: Boolean,
    val lastVerifiedStep: Long = Long.MIN_VALUE,
    val recoveryCodeSalt: String = "",
    val recoveryCodeHashes: List<String> = emptyList(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Isolated per-user Fail-Closed encrypted storage for the standalone TOTP module.
 * Rejects any plaintext or Base64 fallback and refuses to write secrets if Keystore encryption fails.
 */
class TotpVaultStore(
    context: Context,
    private val cipherProvider: TotpCipherProvider = AndroidKeystoreCipherProvider()
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        const val PREFS_NAME = "mypay_totp_module_prefs"
    }

    private fun prefKey(userKey: String): String {
        val clean = userKey.trim().ifBlank { "local_default" }
        return "totp_vault::$clean"
    }

    fun load(userKey: String): LocalTotpRecord? {
        val raw = prefs.getString(prefKey(userKey), null) ?: return null
        val decrypted = runCatching { cipherProvider.decrypt(raw) }.getOrNull() ?: return null
        return try {
            val obj = JSONObject(decrypted)
            val hashesArr = obj.optJSONArray("recoveryCodeHashes") ?: JSONArray()
            val hashes = mutableListOf<String>()
            for (i in 0 until hashesArr.length()) {
                val h = hashesArr.optString(i, "")
                if (h.isNotBlank()) hashes.add(h)
            }
            LocalTotpRecord(
                userKey = obj.optString("userKey", userKey),
                factorId = obj.optString("factorId", ""),
                friendlyName = obj.optString("friendlyName", "MyPay Authenticator"),
                secret = obj.optString("secret", ""),
                isEnabled = obj.optBoolean("isEnabled", false),
                isCloudBacked = obj.optBoolean("isCloudBacked", false),
                lastVerifiedStep = obj.optLong("lastVerifiedStep", Long.MIN_VALUE),
                recoveryCodeSalt = obj.optString("recoveryCodeSalt", ""),
                recoveryCodeHashes = hashes,
                updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Encrypts and persists the TOTP record using Fail-Closed Keystore AES-256-GCM.
     * Returns Failure (without touching SharedPreferences) if hardware/Keystore encryption fails.
     */
    fun save(record: LocalTotpRecord): Result<Unit> {
        val obj = JSONObject().apply {
            put("userKey", record.userKey)
            put("factorId", record.factorId)
            put("friendlyName", record.friendlyName)
            put("secret", record.secret)
            put("isEnabled", record.isEnabled)
            put("isCloudBacked", record.isCloudBacked)
            put("lastVerifiedStep", record.lastVerifiedStep)
            put("recoveryCodeSalt", record.recoveryCodeSalt)
            put("recoveryCodeHashes", JSONArray().apply { record.recoveryCodeHashes.forEach { put(it) } })
            put("updatedAtMillis", System.currentTimeMillis())
        }
        return try {
            val encoded = cipherProvider.encrypt(obj.toString())
            if (!encoded.startsWith("GCM1:")) {
                throw TotpKeystoreUnavailableException("Cipher output missing GCM1 header")
            }
            prefs.edit().putString(prefKey(record.userKey), encoded).commit()
            Result.success(Unit)
        } catch (e: TotpKeystoreUnavailableException) {
            Result.failure(e)
        } catch (t: Throwable) {
            Result.failure(TotpKeystoreUnavailableException("Secure vault write failed (fail-closed)", t))
        }
    }

    fun clear(userKey: String) {
        prefs.edit().remove(prefKey(userKey)).commit()
    }
}
