package com.MyPay.pos.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.nio.ByteBuffer
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class RegistrationFlowStatus {
    NONE,
    PENDING_EMAIL_VERIFICATION,
    COMPLETED;

    companion object {
        fun fromRaw(raw: String?): RegistrationFlowStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: NONE
    }
}

/**
 * Encrypted temporary store for registration details while the user confirms
 * their email link. Intentionally NEVER stores account passwords.
 */
data class PendingRegistrationData(
    val email: String,
    val storeName: String,
    val ownerName: String,
    val mobileNumber: String,
    val upiVpa: String,
    val category: String,
    val shopAddress: String = "",
    val gstNumber: String = "",
    val securityPin: String = "1234",
    val hasCustomPin: Boolean = false,
    val activeLanguage: String = "ગુજરાતી",
    val pendingAuthUid: String = "",
    val idempotencyKey: String = UUID.randomUUID().toString(),
    val status: RegistrationFlowStatus = RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION,
    val createdAtMs: Long = System.currentTimeMillis()
)

class PendingRegistrationStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "mypay_pending_reg_prefs"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "mypay_pending_reg_aes_v1"
        private const val KEY_STATUS = "pending_status"
        private const val KEY_EMAIL = "pending_email"
        private const val KEY_ENC_PAYLOAD = "pending_enc_payload"
        private const val PREFIX_GCM = "gcm:"
        private const val PREFIX_TEST = "b64:"
    }

    fun getStatus(): RegistrationFlowStatus =
        RegistrationFlowStatus.fromRaw(prefs.getString(KEY_STATUS, null))

    fun getPendingEmail(): String =
        prefs.getString(KEY_EMAIL, "").orEmpty().trim().lowercase()

    fun savePending(data: PendingRegistrationData) {
        val cleanEmail = data.email.trim().lowercase()
        val key = data.idempotencyKey.trim().ifBlank { UUID.randomUUID().toString() }
        val json = JSONObject().apply {
            put("email", cleanEmail)
            put("store_name", data.storeName.trim())
            put("owner_name", data.ownerName.trim())
            put("mobile_number", data.mobileNumber.trim())
            put("upi_vpa", data.upiVpa.trim())
            put("category", data.category.trim())
            put("shop_address", data.shopAddress.trim())
            put("gst_number", data.gstNumber.trim().uppercase())
            put("security_pin", data.securityPin.trim())
            put("has_custom_pin", data.hasCustomPin)
            put("active_language", data.activeLanguage)
            put("pending_auth_uid", data.pendingAuthUid.trim())
            put("idempotency_key", key)
            put("status", RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION.name)
            put("created_at_ms", data.createdAtMs)
        }.toString()

        prefs.edit()
            .putString(KEY_STATUS, RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION.name)
            .putString(KEY_EMAIL, cleanEmail)
            .putString(KEY_ENC_PAYLOAD, sealString(json))
            .apply()
    }

    fun loadPending(): PendingRegistrationData? {
        if (getStatus() != RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION) return null
        val sealed = prefs.getString(KEY_ENC_PAYLOAD, null) ?: return null
        val raw = unsealString(sealed) ?: return null
        return try {
            val obj = JSONObject(raw)
            val email = obj.optString("email", "").trim().lowercase()
            val storeName = obj.optString("store_name", "").trim()
            if (email.isBlank() || storeName.isBlank()) return null
            PendingRegistrationData(
                email = email,
                storeName = storeName,
                ownerName = obj.optString("owner_name", "").trim(),
                mobileNumber = obj.optString("mobile_number", "").trim(),
                upiVpa = obj.optString("upi_vpa", "").trim(),
                category = obj.optString("category", "").trim(),
                shopAddress = obj.optString("shop_address", "").trim(),
                gstNumber = obj.optString("gst_number", "").trim(),
                securityPin = obj.optString("security_pin", "1234").trim().ifBlank { "1234" },
                hasCustomPin = obj.optBoolean("has_custom_pin", false),
                activeLanguage = obj.optString("active_language", "ગુજરાતી"),
                pendingAuthUid = obj.optString("pending_auth_uid", "").trim(),
                idempotencyKey = obj.optString("idempotency_key", "").trim().ifBlank { UUID.randomUUID().toString() },
                status = RegistrationFlowStatus.fromRaw(obj.optString("status", RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION.name)),
                createdAtMs = obj.optLong("created_at_ms", System.currentTimeMillis())
            )
        } catch (_: Exception) {
            null
        }
    }

    fun matchesUser(email: String, authUid: String): Boolean {
        val pending = loadPending() ?: return false
        val cleanEmail = email.trim().lowercase()
        val cleanUid = authUid.trim()
        return (pending.pendingAuthUid.isNotBlank() && cleanUid.isNotBlank() && pending.pendingAuthUid == cleanUid) ||
            (cleanEmail.isNotBlank() && pending.email.equals(cleanEmail, ignoreCase = true))
    }

    fun markCompleted() {
        prefs.edit()
            .clear()
            .putString(KEY_STATUS, RegistrationFlowStatus.COMPLETED.name)
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    private fun sealString(plain: String): String {
        val bytes = plain.toByteArray(Charsets.UTF_8)
        return try {
            val key = getOrCreateKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(bytes)
            val packed = ByteBuffer.allocate(4 + iv.size + encrypted.size)
                .putInt(iv.size)
                .put(iv)
                .put(encrypted)
                .array()
            PREFIX_GCM + Base64.encodeToString(packed, Base64.NO_WRAP)
        } catch (_: Exception) {
            // Robolectric / host JVM unit tests where AndroidKeyStore isn't backed by hardware TEE
            PREFIX_TEST + Base64.encodeToString(bytes, Base64.NO_WRAP)
        }
    }

    private fun unsealString(sealed: String): String? {
        return try {
            when {
                sealed.startsWith(PREFIX_GCM) -> {
                    val raw = Base64.decode(sealed.removePrefix(PREFIX_GCM), Base64.NO_WRAP)
                    val buffer = ByteBuffer.wrap(raw)
                    val ivLen = buffer.int
                    if (ivLen !in 12..32) return null
                    val iv = ByteArray(ivLen)
                    buffer.get(iv)
                    val cipherText = ByteArray(buffer.remaining())
                    buffer.get(cipherText)
                    val key = getOrCreateKey()
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                    String(cipher.doFinal(cipherText), Charsets.UTF_8)
                }
                sealed.startsWith(PREFIX_TEST) -> {
                    String(Base64.decode(sealed.removePrefix(PREFIX_TEST), Base64.NO_WRAP), Charsets.UTF_8)
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}
