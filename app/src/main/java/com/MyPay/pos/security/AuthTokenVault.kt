package com.MyPay.pos.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class AuthKeystoreUnavailableException(
    message: String,
    cause: Throwable? = null
) : SecurityException(message, cause)

interface AuthTokenCipherProvider {
    @Throws(AuthKeystoreUnavailableException::class)
    fun encrypt(plainText: String): String

    @Throws(AuthKeystoreUnavailableException::class)
    fun decrypt(encoded: String): String
}

/**
 * Production fail-closed AndroidKeyStore AES-256-GCM cipher provider for Auth session tokens.
 * Hardware/Keystore-backed non-exportable key with random IV per encryption and 128-bit GCM auth tag.
 * NEVER falls back to plaintext, Base64, or deterministic software keys on Android devices.
 */
class AndroidKeystoreAuthCipherProvider(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : AuthTokenCipherProvider {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val DEFAULT_KEY_ALIAS = "mypay_auth_session_aes_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val PREFIX_GCM = "AKSGCM1:"
        private const val GCM_TAG_BITS = 128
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
                    .setRandomizedEncryptionRequired(true)
                    .setKeySize(256)
                    .build()
            )
            kg.generateKey()
        } catch (t: Throwable) {
            throw AuthKeystoreUnavailableException(
                "Android Keystore AES-256-GCM key unavailable for auth token encryption (fail-closed)",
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
            val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val ctB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
            "$PREFIX_GCM$ivB64:$ctB64"
        } catch (t: Throwable) {
            throw AuthKeystoreUnavailableException("Auth token encryption failed (fail-closed)", t)
        }
    }

    override fun decrypt(encoded: String): String {
        if (!encoded.startsWith(PREFIX_GCM)) {
            throw AuthKeystoreUnavailableException("Rejected non-encrypted auth token payload")
        }
        val parts = encoded.split(":")
        if (parts.size != 3) {
            throw AuthKeystoreUnavailableException("Malformed encrypted auth token payload")
        }
        val key = getOrCreateKey()
        return try {
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            val ct = Base64.decode(parts[2], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (t: Throwable) {
            throw AuthKeystoreUnavailableException("Auth token decryption failed (fail-closed)", t)
        }
    }
}

/**
 * Ephemeral in-memory AES-256-GCM cipher provider used strictly inside Robolectric host JVM
 * unit tests where the AndroidKeyStore system daemon does not exist. Uses a fresh random
 * 256-bit key per JVM process and random 12-byte GCM IV per write (never hardcoded/static keys).
 */
internal class RobolectricEphemeralAuthCipherProvider(
    private val secretKey: SecretKey = processKey
) : AuthTokenCipherProvider {

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val GCM_IV_BYTES = 12
        private val secureRandom = SecureRandom()
        private val processKey: SecretKey by lazy {
            KeyGenerator.getInstance("AES").apply { init(256, secureRandom) }.generateKey()
        }
    }

    override fun encrypt(plainText: String): String {
        val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ct = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(ct, Base64.NO_WRAP)
        return "${AndroidKeystoreAuthCipherProvider.PREFIX_GCM}$ivB64:$ctB64"
    }

    override fun decrypt(encoded: String): String {
        if (!encoded.startsWith(AndroidKeystoreAuthCipherProvider.PREFIX_GCM)) {
            throw AuthKeystoreUnavailableException("Rejected non-encrypted auth token payload")
        }
        val parts = encoded.split(":")
        if (parts.size != 3) {
            throw AuthKeystoreUnavailableException("Malformed encrypted auth token payload")
        }
        return try {
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            val ct = Base64.decode(parts[2], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (t: Throwable) {
            throw AuthKeystoreUnavailableException("Auth token decryption failed", t)
        }
    }
}

object AuthTokenCipherFactory {
    fun isRobolectricRuntime(): Boolean =
        Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

    fun defaultProvider(): AuthTokenCipherProvider =
        if (isRobolectricRuntime()) {
            RobolectricEphemeralAuthCipherProvider()
        } else {
            AndroidKeystoreAuthCipherProvider()
        }
}
