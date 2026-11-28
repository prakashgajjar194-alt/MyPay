package com.MyPay.pos.data.sync

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.MyPay.pos.BuildConfig
import com.MyPay.pos.security.AndroidKeystoreAuthCipherProvider
import com.MyPay.pos.security.AuthKeystoreUnavailableException
import com.MyPay.pos.security.AuthTokenCipherFactory
import com.MyPay.pos.security.AuthTokenCipherProvider
import com.MyPay.pos.security.JwtClaims
import com.MyPay.pos.security.SecurityUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

data class AuthSession(
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAtEpochMs: Long = 0L,
    val authUid: String = "",
    val email: String = "",
    val aal: String = "aal1"
) {
    val isAuthenticated: Boolean get() = accessToken.isNotBlank() && authUid.isNotBlank()
    val isAal2: Boolean get() = aal.equals("aal2", ignoreCase = true)
    fun isExpiredOrExpiring(nowMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtEpochMs > 0L && nowMs >= (expiresAtEpochMs - 30_000L)
}

data class AuthCallbackParams(
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresInSec: Long = 3600L,
    val expiresAtSec: Long = 0L,
    val tokenType: String = "",
    val tokenHash: String = "",
    val verifyType: String = "",
    val authCode: String = "",
    val error: String = "",
    val errorCode: String = "",
    val errorDescription: String = ""
) {
    val hasExplicitError: Boolean
        get() = error.isNotBlank() || errorCode.isNotBlank() || errorDescription.isNotBlank()
}

class AuthCallbackException(
    val isExplicitError: Boolean,
    message: String
) : IllegalStateException(message)

sealed class SignUpOutcome {
    data class Authenticated(val session: AuthSession) : SignUpOutcome()
    data class PendingEmailVerification(
        val email: String,
        val authUid: String = "",
        val redirectUrl: String = DEFAULT_AUTH_REDIRECT_URL
    ) : SignUpOutcome()

    companion object {
        const val DEFAULT_AUTH_REDIRECT_URL = "com.mypay.pos://auth/callback"
    }
}

class EmailNotConfirmedException(message: String) : IllegalStateException(message)

enum class AuthCallbackRoute {
    MERCHANT_SIGNUP_CALLBACK,
    MERCHANT_PASSWORD_RESET,
    SUPER_ADMIN_PASSWORD_RESET,
    SUPER_ADMIN_TOTP_RESET,
    UNKNOWN
}

class AuthHttpStatusException(val httpCode: Int, message: String) : IllegalStateException(message)

data class AccountDeletionResult(
    val deletedScope: String,
    val deletedMerchantCount: Int = 0
)

class SupabaseAuthManager(
    context: Context,
    private val okHttpClient: OkHttpClient = defaultAuthClient(),
    private val supabaseUrlProvider: () -> String = { BuildConfig.SUPABASE_URL },
    private val supabaseAnonKeyProvider: () -> String = { BuildConfig.SUPABASE_ANON_KEY },
    private val cipherProvider: AuthTokenCipherProvider = AuthTokenCipherFactory.defaultProvider()
) {
    private val tag = "SupabaseAuthManager"
    private val prefs = context.getSharedPreferences(AUTH_PREFS_NAME, Context.MODE_PRIVATE)
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    companion object {
        const val AUTH_PREFS_NAME = "mypay_auth_session_prefs"
        const val DEFAULT_AUTH_REDIRECT_URL = SignUpOutcome.DEFAULT_AUTH_REDIRECT_URL
        const val MERCHANT_PASSWORD_RESET_REDIRECT_URL = "com.mypay.pos://auth/merchant-reset"
        const val SUPER_ADMIN_PASSWORD_RESET_REDIRECT_URL = "com.mypay.pos://auth/super-admin-reset"
        const val SUPER_ADMIN_TOTP_RESET_REDIRECT_URL = "com.mypay.pos://auth/super-admin-totp-reset"
        const val DEEP_LINK_SCHEME = "com.mypay.pos"
        const val DEEP_LINK_HOST = "auth"
        const val DEEP_LINK_PATH = "/callback"
        const val DEEP_LINK_MERCHANT_RESET_PATH = "/merchant-reset"
        const val DEEP_LINK_SUPER_ADMIN_RESET_PATH = "/super-admin-reset"
        const val DEEP_LINK_SUPER_ADMIN_TOTP_RESET_PATH = "/super-admin-totp-reset"

        internal const val KEY_ENC_SESSION = "enc_auth_session_v1"
        internal const val KEY_ENC_PKCE_VERIFIER = "enc_pkce_code_verifier_v1"
        private const val KEY_STORAGE_VERSION = "auth_storage_version"
        private const val CURRENT_STORAGE_VERSION = 1

        // Legacy plaintext keys (migrated automatically and scrubbed on first load/save)
        private const val LEGACY_KEY_ACCESS_TOKEN = "access_token"
        private const val LEGACY_KEY_REFRESH_TOKEN = "refresh_token"
        private const val LEGACY_KEY_AUTH_UID = "auth_uid"
        private const val LEGACY_KEY_AUTH_EMAIL = "auth_email"
        private const val LEGACY_KEY_AUTH_AAL = "auth_aal"
        private const val LEGACY_KEY_EXPIRES_AT_MS = "expires_at_ms"
        private const val LEGACY_KEY_PKCE_VERIFIER = "pkce_code_verifier"

        fun classifyAuthCallbackUri(uri: Uri?): AuthCallbackRoute {
            if (uri == null) return AuthCallbackRoute.UNKNOWN
            val schemeOk = uri.scheme.equals(DEEP_LINK_SCHEME, ignoreCase = true)
            val hostOk = uri.host.equals(DEEP_LINK_HOST, ignoreCase = true)
            if (!schemeOk || !hostOk) return AuthCallbackRoute.UNKNOWN
            return when (uri.path?.trimEnd('/').orEmpty().lowercase()) {
                DEEP_LINK_PATH -> AuthCallbackRoute.MERCHANT_SIGNUP_CALLBACK
                DEEP_LINK_MERCHANT_RESET_PATH -> AuthCallbackRoute.MERCHANT_PASSWORD_RESET
                DEEP_LINK_SUPER_ADMIN_RESET_PATH -> AuthCallbackRoute.SUPER_ADMIN_PASSWORD_RESET
                DEEP_LINK_SUPER_ADMIN_TOTP_RESET_PATH -> AuthCallbackRoute.SUPER_ADMIN_TOTP_RESET
                else -> AuthCallbackRoute.UNKNOWN
            }
        }

        fun classifyAuthCallbackUriString(uriString: String?): AuthCallbackRoute {
            if (uriString.isNullOrBlank()) return AuthCallbackRoute.UNKNOWN
            return try {
                val parsed = java.net.URI(uriString)
                val schemeOk = parsed.scheme.equals(DEEP_LINK_SCHEME, ignoreCase = true)
                val hostOk = parsed.host.equals(DEEP_LINK_HOST, ignoreCase = true)
                if (!schemeOk || !hostOk) return AuthCallbackRoute.UNKNOWN
                when (parsed.path?.trimEnd('/').orEmpty().lowercase()) {
                    DEEP_LINK_PATH -> AuthCallbackRoute.MERCHANT_SIGNUP_CALLBACK
                    DEEP_LINK_MERCHANT_RESET_PATH -> AuthCallbackRoute.MERCHANT_PASSWORD_RESET
                    DEEP_LINK_SUPER_ADMIN_RESET_PATH -> AuthCallbackRoute.SUPER_ADMIN_PASSWORD_RESET
                    DEEP_LINK_SUPER_ADMIN_TOTP_RESET_PATH -> AuthCallbackRoute.SUPER_ADMIN_TOTP_RESET
                    else -> AuthCallbackRoute.UNKNOWN
                }
            } catch (_: Exception) {
                AuthCallbackRoute.UNKNOWN
            }
        }

        fun isAuthCallbackUri(uri: Uri?): Boolean = classifyAuthCallbackUri(uri) != AuthCallbackRoute.UNKNOWN

        fun isAuthCallbackUriString(uriString: String?): Boolean =
            classifyAuthCallbackUriString(uriString) != AuthCallbackRoute.UNKNOWN

        fun parseAuthCallbackUri(uriString: String): AuthCallbackParams {
            val parsedUri = java.net.URI(uriString)
            val params = mutableMapOf<String, String>()
            fun parsePairs(part: String?) {
                if (part.isNullOrBlank()) return
                part.split("&").forEach { pair ->
                    if (pair.isBlank()) return@forEach
                    val idx = pair.indexOf('=')
                    if (idx > 0) {
                        val k = java.net.URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                        val v = java.net.URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                        params[k] = v
                    }
                }
            }
            parsePairs(parsedUri.rawQuery)
            parsePairs(parsedUri.rawFragment)

            return AuthCallbackParams(
                accessToken = params["access_token"].orEmpty().trim(),
                refreshToken = params["refresh_token"].orEmpty().trim(),
                expiresInSec = params["expires_in"]?.toLongOrNull() ?: 3600L,
                expiresAtSec = params["expires_at"]?.toLongOrNull() ?: 0L,
                tokenType = params["token_type"].orEmpty().trim(),
                tokenHash = params["token_hash"].orEmpty().trim(),
                verifyType = params["type"].orEmpty().trim(),
                authCode = params["code"].orEmpty().trim(),
                error = params["error"].orEmpty().trim(),
                errorCode = params["error_code"].orEmpty().trim(),
                errorDescription = params["error_description"].orEmpty().trim()
            )
        }

        private fun defaultAuthClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun isConfigured(): Boolean {
        val url = supabaseUrlProvider().trim().trimEnd('/')
        val key = supabaseAnonKeyProvider().trim()
        if (url.isBlank() || key.isBlank()) return false
        if (url.contains("your-project-id", ignoreCase = true)) return false
        if (key.contains("your-supabase-anon-key", ignoreCase = true)) return false
        return url.startsWith("https://") || url.startsWith("http://")
    }

    private fun authBaseUrl(): String = "${supabaseUrlProvider().trim().trimEnd('/')}/auth/v1"

    private fun functionsBaseUrl(): String = "${supabaseUrlProvider().trim().trimEnd('/')}/functions/v1"

    private fun buildSessionFromFields(
        access: String,
        refresh: String,
        uid: String,
        email: String,
        aal: String,
        expiresAt: Long
    ): AuthSession? {
        val cleanAccess = access.trim()
        val cleanUid = uid.trim()
        if (cleanAccess.isBlank() || cleanUid.isBlank()) return null
        val claims = SecurityUtils.decodeJwtClaims(cleanAccess)
        return AuthSession(
            accessToken = cleanAccess,
            refreshToken = refresh.trim(),
            expiresAtEpochMs = expiresAt,
            authUid = claims?.sub?.takeIf { it.isNotBlank() } ?: cleanUid,
            email = claims?.email?.takeIf { it.isNotBlank() } ?: email.trim(),
            aal = claims?.aal ?: aal.trim().ifBlank { "aal1" }
        )
    }

    private fun serializeSessionJson(session: AuthSession): String =
        JSONObject().apply {
            put("access_token", session.accessToken)
            put("refresh_token", session.refreshToken)
            put("auth_uid", session.authUid)
            put("auth_email", session.email)
            put("auth_aal", session.aal)
            put("expires_at_ms", session.expiresAtEpochMs)
        }.toString()

    private fun hasAnyLegacyPlaintextKeys(): Boolean =
        prefs.contains(LEGACY_KEY_ACCESS_TOKEN) ||
            prefs.contains(LEGACY_KEY_REFRESH_TOKEN) ||
            prefs.contains(LEGACY_KEY_AUTH_UID) ||
            prefs.contains(LEGACY_KEY_AUTH_EMAIL) ||
            prefs.contains(LEGACY_KEY_AUTH_AAL) ||
            prefs.contains(LEGACY_KEY_EXPIRES_AT_MS)

    private fun android.content.SharedPreferences.Editor.removeLegacyPlaintextSessionKeys():
        android.content.SharedPreferences.Editor = this
            .remove(LEGACY_KEY_ACCESS_TOKEN)
            .remove(LEGACY_KEY_REFRESH_TOKEN)
            .remove(LEGACY_KEY_AUTH_UID)
            .remove(LEGACY_KEY_AUTH_EMAIL)
            .remove(LEGACY_KEY_AUTH_AAL)
            .remove(LEGACY_KEY_EXPIRES_AT_MS)

    /**
     * Loads the saved [AuthSession] from AndroidKeyStore-encrypted SharedPreferences.
     * Transparently migrates legacy plaintext sessions in-place and immediately scrubs
     * all legacy plaintext keys so existing Login and Offline Sync work without interruption.
     */
    fun loadSavedSession(): AuthSession? {
        val encrypted = prefs.getString(KEY_ENC_SESSION, null)
        if (!encrypted.isNullOrBlank()) {
            val decrypted = try {
                cipherProvider.decrypt(encrypted)
            } catch (e: AuthKeystoreUnavailableException) {
                Log.w(tag, "Encrypted auth session could not be decrypted; clearing unreadable ciphertext")
                prefs.edit()
                    .remove(KEY_ENC_SESSION)
                    .removeLegacyPlaintextSessionKeys()
                    .commit()
                return null
            } catch (_: Throwable) {
                prefs.edit()
                    .remove(KEY_ENC_SESSION)
                    .removeLegacyPlaintextSessionKeys()
                    .commit()
                return null
            }
            if (hasAnyLegacyPlaintextKeys()) {
                prefs.edit().removeLegacyPlaintextSessionKeys().commit()
            }
            return try {
                val obj = JSONObject(decrypted)
                buildSessionFromFields(
                    access = obj.optString("access_token", ""),
                    refresh = obj.optString("refresh_token", ""),
                    uid = obj.optString("auth_uid", ""),
                    email = obj.optString("auth_email", ""),
                    aal = obj.optString("auth_aal", "aal1"),
                    expiresAt = obj.optLong("expires_at_ms", 0L)
                )
            } catch (_: Exception) {
                prefs.edit().remove(KEY_ENC_SESSION).commit()
                null
            }
        }

        // Seamless one-time migration from legacy plaintext SharedPreferences
        val legacyAccess = prefs.getString(LEGACY_KEY_ACCESS_TOKEN, null)?.trim().orEmpty()
        val legacyRefresh = prefs.getString(LEGACY_KEY_REFRESH_TOKEN, null)?.trim().orEmpty()
        val legacyUid = prefs.getString(LEGACY_KEY_AUTH_UID, null)?.trim().orEmpty()
        val legacyEmail = prefs.getString(LEGACY_KEY_AUTH_EMAIL, null)?.trim().orEmpty()
        val legacyAal = prefs.getString(LEGACY_KEY_AUTH_AAL, "aal1")?.trim().orEmpty().ifBlank { "aal1" }
        val legacyExpiresAt = prefs.getLong(LEGACY_KEY_EXPIRES_AT_MS, 0L)
        val migrated = buildSessionFromFields(
            access = legacyAccess,
            refresh = legacyRefresh,
            uid = legacyUid,
            email = legacyEmail,
            aal = legacyAal,
            expiresAt = legacyExpiresAt
        ) ?: return null

        try {
            val encoded = cipherProvider.encrypt(serializeSessionJson(migrated))
            if (encoded.startsWith(AndroidKeystoreAuthCipherProvider.PREFIX_GCM)) {
                prefs.edit()
                    .putString(KEY_ENC_SESSION, encoded)
                    .putInt(KEY_STORAGE_VERSION, CURRENT_STORAGE_VERSION)
                    .removeLegacyPlaintextSessionKeys()
                    .commit()
            }
        } catch (e: AuthKeystoreUnavailableException) {
            Log.w(tag, "Legacy auth session encryption migration deferred: ${SecurityUtils.redactForLog(e.message.orEmpty())}")
        }
        return migrated
    }

    /**
     * Encrypts and persists [AuthSession] using AndroidKeyStore AES-256-GCM.
     * Fail-closed: NEVER writes plaintext tokens to SharedPreferences if Keystore encryption fails,
     * and always scrubs any legacy plaintext keys.
     */
    fun saveSession(session: AuthSession) {
        val payload = serializeSessionJson(session)
        try {
            val encoded = cipherProvider.encrypt(payload)
            if (!encoded.startsWith(AndroidKeystoreAuthCipherProvider.PREFIX_GCM)) {
                throw AuthKeystoreUnavailableException("Encrypted session missing AKSGCM1 header")
            }
            prefs.edit()
                .putString(KEY_ENC_SESSION, encoded)
                .putInt(KEY_STORAGE_VERSION, CURRENT_STORAGE_VERSION)
                .removeLegacyPlaintextSessionKeys()
                .commit()
        } catch (e: AuthKeystoreUnavailableException) {
            Log.e(tag, "Failed to encrypt auth session (fail-closed; plaintext write blocked): ${SecurityUtils.redactForLog(e.message.orEmpty())}")
            prefs.edit()
                .remove(KEY_ENC_SESSION)
                .removeLegacyPlaintextSessionKeys()
                .commit()
        } catch (t: Throwable) {
            Log.e(tag, "Unexpected auth session encryption error (fail-closed): ${SecurityUtils.redactForLog(t.message.orEmpty())}")
            prefs.edit()
                .remove(KEY_ENC_SESSION)
                .removeLegacyPlaintextSessionKeys()
                .commit()
        }
    }

    fun clearSession() {
        prefs.edit().clear().commit()
    }

    /**
     * Strictly persists a newly elevated Supabase AAL2 session returned after server-side MFA verification.
     * Rejects blank, malformed, or non-AAL2 tokens so local/offline TOTP checks can NEVER forge AAL2.
     */
    fun persistElevatedAal2Session(
        accessToken: String,
        refreshToken: String,
        fallbackEmail: String = ""
    ): Result<AuthSession> {
        val cleanAccess = accessToken.trim()
        if (cleanAccess.isBlank()) {
            return Result.failure(SecurityException("Missing server access token for AAL2 elevation"))
        }
        val claims = SecurityUtils.decodeJwtClaims(cleanAccess)
            ?: return Result.failure(SecurityException("Invalid JWT token: unable to verify AAL2 claim"))
        if (!claims.aal.equals("aal2", ignoreCase = true)) {
            return Result.failure(SecurityException("Server JWT is not AAL2 (actual aal=${claims.aal})"))
        }
        val existing = loadSavedSession()
        val resolvedUid = claims.sub.ifBlank { existing?.authUid.orEmpty() }
        if (resolvedUid.isBlank()) {
            return Result.failure(SecurityException("AAL2 JWT missing subject claim"))
        }
        val resolvedEmail = claims.email.ifBlank { fallbackEmail.trim() }.ifBlank { existing?.email.orEmpty() }
        val resolvedRefresh = refreshToken.trim().ifBlank { existing?.refreshToken.orEmpty() }
        val expiresAtMs = if (claims.expEpochSeconds > 0L) claims.expEpochSeconds * 1000L else System.currentTimeMillis() + 3600_000L
        val elevated = AuthSession(
            accessToken = cleanAccess,
            refreshToken = resolvedRefresh,
            expiresAtEpochMs = expiresAtMs,
            authUid = resolvedUid,
            email = resolvedEmail,
            aal = "aal2"
        )
        saveSession(elevated)
        return Result.success(elevated)
    }

    fun generatePkceCodeVerifier(): String {
        val bytes = ByteArray(48)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun computeS256CodeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun savePkceCodeVerifier(verifier: String) {
        val clean = verifier.trim()
        if (clean.isBlank()) {
            prefs.edit()
                .remove(KEY_ENC_PKCE_VERIFIER)
                .remove(LEGACY_KEY_PKCE_VERIFIER)
                .commit()
            return
        }
        try {
            val encoded = cipherProvider.encrypt(clean)
            if (!encoded.startsWith(AndroidKeystoreAuthCipherProvider.PREFIX_GCM)) {
                throw AuthKeystoreUnavailableException("Encrypted PKCE verifier missing AKSGCM1 header")
            }
            prefs.edit()
                .putString(KEY_ENC_PKCE_VERIFIER, encoded)
                .remove(LEGACY_KEY_PKCE_VERIFIER)
                .commit()
        } catch (e: AuthKeystoreUnavailableException) {
            Log.e(tag, "Failed to encrypt PKCE verifier (fail-closed): ${SecurityUtils.redactForLog(e.message.orEmpty())}")
            prefs.edit()
                .remove(KEY_ENC_PKCE_VERIFIER)
                .remove(LEGACY_KEY_PKCE_VERIFIER)
                .commit()
        }
    }

    fun consumePkceCodeVerifier(): String {
        val encrypted = prefs.getString(KEY_ENC_PKCE_VERIFIER, null)
        val legacy = prefs.getString(LEGACY_KEY_PKCE_VERIFIER, null)
        if (!encrypted.isNullOrBlank() || !legacy.isNullOrBlank()) {
            prefs.edit()
                .remove(KEY_ENC_PKCE_VERIFIER)
                .remove(LEGACY_KEY_PKCE_VERIFIER)
                .commit()
        }
        if (!encrypted.isNullOrBlank()) {
            return runCatching { cipherProvider.decrypt(encrypted).trim() }.getOrDefault("")
        }
        return legacy.orEmpty().trim()
    }

    suspend fun signUp(
        email: String,
        password: String,
        displayName: String = "",
        redirectUrl: String = DEFAULT_AUTH_REDIRECT_URL,
        usePkce: Boolean = false
    ): Result<SignUpOutcome> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Supabase is not configured. Add SUPABASE_URL and SUPABASE_ANON_KEY in Secrets."))
        }
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return@withContext Result.failure(IllegalArgumentException("Valid email is required"))
        }
        if (password.length < 6) {
            return@withContext Result.failure(IllegalArgumentException("Password must be at least 6 characters"))
        }
        try {
            val payload = JSONObject().apply {
                put("email", cleanEmail)
                put("password", password)
                if (displayName.isNotBlank()) {
                    put("data", JSONObject().apply { put("display_name", displayName.trim()) })
                }
                if (usePkce) {
                    val verifier = generatePkceCodeVerifier()
                    savePkceCodeVerifier(verifier)
                    put("code_challenge", computeS256CodeChallenge(verifier))
                    put("code_challenge_method", "s256")
                }
            }
            val encodedRedirect = java.net.URLEncoder.encode(redirectUrl, "UTF-8")
            val req = Request.Builder()
                .url("${authBaseUrl()}/signup?redirect_to=$encodedRedirect")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = parseErrorMessage(raw, "Signup failed (HTTP ${resp.code})")
                    if (isEmailNotConfirmedRaw(raw, errMsg)) {
                        return@withContext Result.success(
                            SignUpOutcome.PendingEmailVerification(
                                email = cleanEmail,
                                redirectUrl = redirectUrl
                            )
                        )
                    }
                    return@withContext Result.failure(IllegalStateException(errMsg))
                }
                val parsed = parseOrFetchSessionResponse(raw, cleanEmail)
                if (parsed != null) {
                    val verified = ensureCurrentUserId(parsed).getOrElse {
                        return@withContext Result.failure(it)
                    }
                    saveSession(verified)
                    return@withContext Result.success(SignUpOutcome.Authenticated(verified))
                }

                val rootObj = runCatching { JSONObject(raw) }.getOrNull()
                val userObj = rootObj?.optJSONObject("user") ?: rootObj
                val identitiesArr = userObj?.optJSONArray("identities")
                val confirmationSentAt = userObj?.optString("confirmation_sent_at", "").orEmpty()
                // Supabase returns empty identities=[] without confirmation_sent_at if account is already registered & confirmed
                if (identitiesArr != null && identitiesArr.length() == 0 && confirmationSentAt.isBlank()) {
                    return@withContext Result.failure(
                        IllegalStateException("Account already exists for this email. Please login.")
                    )
                }

                val uid = userObj?.optString("id", "").orEmpty().trim()
                Result.success(
                    SignUpOutcome.PendingEmailVerification(
                        email = cleanEmail,
                        authUid = uid,
                        redirectUrl = redirectUrl
                    )
                )
            }
        } catch (e: Exception) {
            Log.w(tag, "Auth signup error: ${SecurityUtils.redactForLog(e.message.orEmpty())}")
            Result.failure(e)
        }
    }

    suspend fun resendVerificationEmail(
        email: String,
        redirectUrl: String = DEFAULT_AUTH_REDIRECT_URL
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Supabase is not configured."))
        }
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return@withContext Result.failure(IllegalArgumentException("Valid email is required"))
        }
        try {
            val payload = JSONObject().apply {
                put("type", "signup")
                put("email", cleanEmail)
            }
            val encodedRedirect = java.net.URLEncoder.encode(redirectUrl, "UTF-8")
            val req = Request.Builder()
                .url("${authBaseUrl()}/resend?redirect_to=$encodedRedirect")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException(parseErrorMessage(raw, "Could not resend verification email (HTTP ${resp.code})"))
                    )
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun completeAuthCallbackUri(
        uriString: String,
        pkceVerifierOverride: String = ""
    ): Result<AuthSession> = withContext(Dispatchers.IO) {
        if (uriString.isBlank()) {
            return@withContext Result.failure(AuthCallbackException(true, "Empty callback URI"))
        }
        if (!isAuthCallbackUriString(uriString)) {
            return@withContext Result.failure(AuthCallbackException(true, "Unsupported auth callback URI"))
        }
        try {
            val cb = parseAuthCallbackUri(uriString)

            if (cb.hasExplicitError && cb.accessToken.isBlank()) {
                val errText = cb.errorDescription
                    .ifBlank { cb.errorCode }
                    .ifBlank { cb.error }
                return@withContext Result.failure(AuthCallbackException(true, errText))
            }

            if (cb.accessToken.isNotBlank()) {
                val claims = SecurityUtils.decodeJwtClaims(cb.accessToken)
                val nowMs = System.currentTimeMillis()
                val nowSec = nowMs / 1000L
                val expSec = claims?.expEpochSeconds ?: 0L
                val expMs = when {
                    expSec > 0L -> expSec * 1000L
                    cb.expiresAtSec > 0L -> cb.expiresAtSec * 1000L
                    else -> nowMs + (cb.expiresInSec * 1000L)
                }
                val isTokenExpired = claims?.isExpired(nowSec) == true || (expMs > 0L && nowMs >= expMs)
                if (isTokenExpired) {
                    if (cb.refreshToken.isNotBlank() && isConfigured()) {
                        return@withContext refreshSession(cb.refreshToken)
                    }
                    return@withContext Result.failure(
                        AuthCallbackException(
                            isExplicitError = true,
                            message = "Verification session expired. Please sign in with Email & Password."
                        )
                    )
                }

                var uid = claims?.sub.orEmpty()
                var email = claims?.email.orEmpty()
                val aal = claims?.aal ?: "aal1"
                if (uid.isBlank() && isConfigured()) {
                    val userClaims = fetchUserClaims(cb.accessToken).getOrNull()
                    if (userClaims != null) {
                        uid = userClaims.sub
                        if (email.isBlank()) email = userClaims.email
                    }
                }
                if (uid.isBlank()) {
                    return@withContext Result.failure(
                        AuthCallbackException(true, "Missing user identity in callback session")
                    )
                }
                val session = AuthSession(
                    accessToken = cb.accessToken,
                    refreshToken = cb.refreshToken,
                    expiresAtEpochMs = expMs,
                    authUid = uid,
                    email = email,
                    aal = aal
                )
                saveSession(session)
                return@withContext Result.success(session)
            }

            if (cb.authCode.isNotBlank()) {
                val verifier = pkceVerifierOverride.trim().ifBlank { consumePkceCodeVerifier() }
                if (verifier.isNotBlank() && isConfigured()) {
                    return@withContext signInWithPkceCode(cb.authCode, verifier)
                }
                return@withContext Result.failure(
                    AuthCallbackException(
                        isExplicitError = false,
                        message = "Email confirmed. Please sign in with Email & Password."
                    )
                )
            }

            if (cb.tokenHash.isNotBlank() && isConfigured()) {
                val verifyType = cb.verifyType.ifBlank { "signup" }
                val verifyPayload = JSONObject().apply {
                    put("token_hash", cb.tokenHash)
                    put("type", verifyType)
                }
                val req = Request.Builder()
                    .url("${authBaseUrl()}/verify")
                    .addHeader("apikey", supabaseAnonKeyProvider().trim())
                    .addHeader("Content-Type", "application/json")
                    .post(verifyPayload.toString().toRequestBody(jsonMediaType))
                    .build()
                okHttpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            AuthCallbackException(
                                isExplicitError = true,
                                message = parseErrorMessage(raw, "Email verification failed (HTTP ${resp.code})")
                            )
                        )
                    }
                    val parsed = parseOrFetchSessionResponse(raw, "")
                        ?: return@withContext Result.failure(
                            AuthCallbackException(
                                isExplicitError = false,
                                message = "Email confirmed. Please sign in with Email & Password."
                            )
                        )
                    saveSession(parsed)
                    return@withContext Result.success(parsed)
                }
            }

            Result.failure(
                AuthCallbackException(
                    isExplicitError = false,
                    message = "Email confirmation completed. Please sign in to continue."
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signInWithPkceCode(
        authCode: String,
        codeVerifier: String
    ): Result<AuthSession> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Supabase is not configured."))
        }
        val cleanCode = authCode.trim()
        val cleanVerifier = codeVerifier.trim()
        if (cleanCode.isBlank() || cleanVerifier.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Authorization code and verifier are required"))
        }
        try {
            val payload = JSONObject().apply {
                put("auth_code", cleanCode)
                put("code_verifier", cleanVerifier)
            }
            val req = Request.Builder()
                .url("${authBaseUrl()}/token?grant_type=pkce")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        AuthCallbackException(
                            isExplicitError = true,
                            message = parseErrorMessage(raw, "PKCE code exchange failed (HTTP ${resp.code})")
                        )
                    )
                }
                val parsed = parseOrFetchSessionResponse(raw, "")
                    ?: return@withContext Result.failure(
                        AuthCallbackException(true, "Invalid PKCE session response")
                    )
                saveSession(parsed)
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signInWithPassword(
        email: String,
        password: String
    ): Result<AuthSession> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Supabase is not configured. Add SUPABASE_URL and SUPABASE_ANON_KEY in Secrets."))
        }
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || password.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Email and password required"))
        }
        try {
            val payload = JSONObject().apply {
                put("email", cleanEmail)
                put("password", password)
            }
            val req = Request.Builder()
                .url("${authBaseUrl()}/token?grant_type=password")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = parseErrorMessage(raw, "Login failed (HTTP ${resp.code})")
                    if (isEmailNotConfirmedRaw(raw, errMsg)) {
                        return@withContext Result.failure(EmailNotConfirmedException(errMsg))
                    }
                    return@withContext Result.failure(IllegalStateException(errMsg))
                }
                val parsed = parseOrFetchSessionResponse(raw, cleanEmail)
                    ?: return@withContext Result.failure(IllegalStateException("Invalid auth response or missing user id from server"))
                val verified = ensureCurrentUserId(parsed).getOrElse {
                    return@withContext Result.failure(it)
                }
                saveSession(verified)
                Result.success(verified)
            }
        } catch (e: Exception) {
            Log.w(tag, "Auth login error: ${SecurityUtils.redactForLog(e.message.orEmpty())}")
            Result.failure(e)
        }
    }

    private fun isEmailNotConfirmedRaw(raw: String, parsedMsg: String): Boolean {
        val combined = "$raw $parsedMsg".lowercase()
        return combined.contains("email not confirmed") ||
            combined.contains("email_not_confirmed") ||
            combined.contains("confirm your email")
    }

    suspend fun refreshSession(refreshToken: String): Result<AuthSession> = withContext(Dispatchers.IO) {
        if (!isConfigured() || refreshToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("No refresh token available"))
        }
        try {
            val payload = JSONObject().apply { put("refresh_token", refreshToken.trim()) }
            val req = Request.Builder()
                .url("${authBaseUrl()}/token?grant_type=refresh_token")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    clearSession()
                    return@withContext Result.failure(IllegalStateException("Session expired (HTTP ${resp.code})"))
                }
                val parsed = parseOrFetchSessionResponse(raw, "")
                    ?: return@withContext Result.failure(IllegalStateException("Invalid refresh session"))
                saveSession(parsed)
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Log.w(tag, "Token refresh error: ${SecurityUtils.redactForLog(e.message.orEmpty())}")
            Result.failure(e)
        }
    }

    suspend fun ensureCurrentUserId(session: AuthSession): Result<AuthSession> = withContext(Dispatchers.IO) {
        if (session.accessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Missing access token"))
        }
        if (!isConfigured()) {
            return@withContext if (session.authUid.isNotBlank()) {
                Result.success(session)
            } else {
                Result.failure(IllegalStateException("Missing authenticated user id"))
            }
        }

        val claimsRes = fetchUserClaims(session.accessToken)
        if (claimsRes.isSuccess) {
            val claims = claimsRes.getOrThrow()
            val verifiedUid = claims.sub.trim()
            if (verifiedUid.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Supabase currentUser.id is blank"))
            }
            if (session.authUid.isNotBlank() && !verifiedUid.equals(session.authUid.trim(), ignoreCase = true)) {
                clearSession()
                return@withContext Result.failure(IllegalStateException("Authenticated user identity mismatch"))
            }
            val verified = session.copy(
                authUid = verifiedUid,
                email = claims.email.trim().ifBlank { session.email },
                aal = claims.aal.ifBlank { session.aal }
            )
            saveSession(verified)
            return@withContext Result.success(verified)
        }

        val err = claimsRes.exceptionOrNull()
        if (err is AuthHttpStatusException && (err.httpCode == 401 || err.httpCode == 403)) {
            clearSession()
            return@withContext Result.failure(err)
        }
        if (session.authUid.isNotBlank()) {
            return@withContext Result.success(session)
        }
        Result.failure(err ?: IllegalStateException("Could not resolve Supabase Auth user ID (currentUser.id)"))
    }

    suspend fun fetchUserClaims(accessToken: String): Result<JwtClaims> = withContext(Dispatchers.IO) {
        if (!isConfigured() || accessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("No active session"))
        }
        try {
            val req = Request.Builder()
                .url("${authBaseUrl()}/user")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Authorization", "Bearer ${accessToken.trim()}")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        AuthHttpStatusException(resp.code, parseErrorMessage(raw, "User check failed HTTP ${resp.code}"))
                    )
                }
                val obj = try {
                    JSONObject(raw)
                } catch (_: Exception) {
                    return@withContext Result.failure(IllegalStateException("Invalid user profile response from server"))
                }
                val jwtClaims = SecurityUtils.decodeJwtClaims(accessToken)
                val uid = obj.optString("id", "").trim().ifBlank { jwtClaims?.sub.orEmpty() }
                if (uid.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Missing user id"))
                }
                Result.success(
                    JwtClaims(
                        sub = uid,
                        email = obj.optString("email", jwtClaims?.email.orEmpty()),
                        aal = jwtClaims?.aal ?: "aal1",
                        expEpochSeconds = jwtClaims?.expEpochSeconds ?: 0L
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun verifyTotpForAal2(accessToken: String, code: String): Result<AuthSession> = withContext(Dispatchers.IO) {
        val cleanCode = code.trim()
        if (cleanCode.length != 6 || !cleanCode.all { it.isDigit() }) {
            return@withContext Result.failure(IllegalArgumentException("Enter valid 6-digit MFA TOTP code"))
        }
        if (!isConfigured() || accessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Sign in first"))
        }
        try {
            val key = supabaseAnonKeyProvider().trim()
            val factorsReq = Request.Builder()
                .url("${authBaseUrl()}/factors")
                .addHeader("apikey", key)
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()
            var factorId = ""
            okHttpClient.newCall(factorsReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Could not query MFA factors (HTTP ${resp.code})"))
                }
                val raw = resp.body?.string().orEmpty().trim()
                val arr = try {
                    if (raw.startsWith("[")) JSONArray(raw) else JSONObject(raw).optJSONArray("totp") ?: JSONArray()
                } catch (_: Exception) {
                    JSONArray()
                }
                for (i in 0 until arr.length()) {
                    val f = arr.optJSONObject(i) ?: continue
                    if (f.optString("status") == "verified" && f.optString("factor_type", "totp") == "totp") {
                        factorId = f.optString("id", "")
                        break
                    }
                }
            }
            if (factorId.isBlank()) {
                return@withContext Result.failure(IllegalStateException("No verified TOTP MFA factor enrolled on this account"))
            }

            val chalReq = Request.Builder()
                .url("${authBaseUrl()}/factors/$factorId/challenge")
                .addHeader("apikey", key)
                .addHeader("Authorization", "Bearer $accessToken")
                .addHeader("Content-Type", "application/json")
                .post("{}".toRequestBody(jsonMediaType))
                .build()

            var challengeId = ""
            okHttpClient.newCall(chalReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException(parseErrorMessage(raw, "MFA challenge failed")))
                }
                challengeId = try {
                    JSONObject(raw).optString("id", "")
                } catch (_: Exception) {
                    ""
                }
            }
            if (challengeId.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Missing MFA challenge id"))
            }

            val verifyPayload = JSONObject().apply {
                put("challenge_id", challengeId)
                put("code", cleanCode)
            }
            val verifyReq = Request.Builder()
                .url("${authBaseUrl()}/factors/$factorId/verify")
                .addHeader("apikey", key)
                .addHeader("Authorization", "Bearer $accessToken")
                .addHeader("Content-Type", "application/json")
                .post(verifyPayload.toString().toRequestBody(jsonMediaType))
                .build()

            okHttpClient.newCall(verifyReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException(parseErrorMessage(raw, "MFA verification failed")))
                }
                val parsed = parseSessionResponse(raw, "")
                    ?: return@withContext Result.failure(IllegalStateException("Invalid AAL2 session response"))
                saveSession(parsed)
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Triggers dedicated Merchant Password Reset email -> redirects strictly to `com.mypay.pos://auth/merchant-reset`.
     */
    suspend fun sendMerchantPasswordResetEmail(email: String): Result<Unit> =
        sendPasswordResetEmail(email = email, redirectUrl = MERCHANT_PASSWORD_RESET_REDIRECT_URL)

    /**
     * Triggers dedicated Super Admin Password Reset email -> redirects strictly to `com.mypay.pos://auth/super-admin-reset`.
     * NEVER redirects to Merchant Login.
     */
    suspend fun sendSuperAdminPasswordResetEmail(email: String): Result<Unit> =
        sendPasswordResetEmail(email = email, redirectUrl = SUPER_ADMIN_PASSWORD_RESET_REDIRECT_URL)

    /**
     * Triggers Supabase Auth password reset email (`POST /auth/v1/recover`).
     * Note: After resetting password, Super Admin accounts still strictly require AAL2 MFA verification.
     */
    suspend fun sendPasswordResetEmail(
        email: String,
        redirectUrl: String = MERCHANT_PASSWORD_RESET_REDIRECT_URL
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Supabase is not configured."))
        }
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return@withContext Result.failure(IllegalArgumentException("Valid email is required"))
        }
        try {
            val payload = JSONObject().apply {
                put("email", cleanEmail)
            }
            val encodedRedirect = java.net.URLEncoder.encode(redirectUrl, "UTF-8")
            val req = Request.Builder()
                .url("${authBaseUrl()}/recover?redirect_to=$encodedRedirect")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException(parseErrorMessage(raw, "Password reset request failed (HTTP ${resp.code})"))
                    )
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Log.w(tag, "Password reset error: ${SecurityUtils.redactForLog(e.message.orEmpty())}")
            Result.failure(e)
        }
    }

    /**
     * Triggers a Supabase Email Magic Link (`POST /auth/v1/otp` with `create_user = false`
     * and `redirect_to = com.mypay.pos://auth/super-admin-totp-reset`) so a Super Admin who
     * lost their Authenticator device can tap "Sign in" in their email, unenroll the old TOTP
     * factor via `reset_super_admin_totp_factor()`, and immediately scan a fresh QR code.
     */
    suspend fun sendSuperAdminTotpResetMagicLink(
        email: String,
        redirectUrl: String = SUPER_ADMIN_TOTP_RESET_REDIRECT_URL
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Supabase is not configured."))
        }
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return@withContext Result.failure(IllegalArgumentException("Valid email is required"))
        }
        try {
            val payload = JSONObject().apply {
                put("email", cleanEmail)
                put("create_user", false)
            }
            val encodedRedirect = java.net.URLEncoder.encode(redirectUrl, "UTF-8")
            val req = Request.Builder()
                .url("${authBaseUrl()}/otp?redirect_to=$encodedRedirect")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException(parseErrorMessage(raw, "Email Reset લિંક મોકલવામાં નિષ્ફળ (HTTP ${resp.code})"))
                    )
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Log.w(tag, "Send Super Admin TOTP reset magic link error: ${SecurityUtils.redactForLog(e.message.orEmpty())}")
            Result.failure(e)
        }
    }

    /**
     * Step 2 of Super Admin 2-Step Login: Sends a 6-digit Email OTP via Supabase Auth
     * (`POST /auth/v1/otp` with `create_user = false`) to an existing verified Super Admin email.
     */
    suspend fun sendSuperAdminEmailOtp(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Supabase is not configured."))
        }
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return@withContext Result.failure(IllegalArgumentException("Valid Super Admin email is required"))
        }
        try {
            val payload = JSONObject().apply {
                put("email", cleanEmail)
                put("create_user", false)
            }
            val req = Request.Builder()
                .url("${authBaseUrl()}/otp")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException(parseErrorMessage(raw, "Email OTP મોકલવામાં નિષ્ફળ (HTTP ${resp.code})"))
                    )
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Log.w(tag, "Send Super Admin Email OTP error: ${SecurityUtils.redactForLog(e.message.orEmpty())}")
            Result.failure(e)
        }
    }

    /**
     * Step 2 of Super Admin 2-Step Login: Verifies the 6-digit Email OTP via Supabase Auth
     * (`POST /auth/v1/verify` with `type = "email"`) and persists the verified session.
     */
    suspend fun verifySuperAdminEmailOtp(
        email: String,
        otpToken: String
    ): Result<AuthSession> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Supabase is not configured."))
        }
        val cleanEmail = email.trim().lowercase()
        val cleanToken = otpToken.trim().filter { it in '0'..'9' }
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return@withContext Result.failure(IllegalArgumentException("Valid Super Admin email is required"))
        }
        if (cleanToken.length != 6) {
            return@withContext Result.failure(IllegalArgumentException("6 અંકનો માન્ય Email OTP દાખલ કરો"))
        }
        try {
            val payload = JSONObject().apply {
                put("email", cleanEmail)
                put("token", cleanToken)
                put("type", "email")
            }
            val req = Request.Builder()
                .url("${authBaseUrl()}/verify")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException(parseErrorMessage(raw, "Email OTP અમાન્ય અથવા સમાપ્ત થયો છે (HTTP ${resp.code})"))
                    )
                }
                val session = parseOrFetchSessionResponse(raw, cleanEmail)
                    ?: return@withContext Result.failure(
                        IllegalStateException("Email OTP ચકાસાયેલ છે પરંતુ માન્ય સત્ર મળ્યું નથી. ફરીથી પ્રયાસ કરો.")
                    )
                saveSession(session)
                Result.success(session)
            }
        } catch (e: Exception) {
            Log.w(tag, "Verify Super Admin Email OTP error: ${SecurityUtils.redactForLog(e.message.orEmpty())}")
            Result.failure(e)
        }
    }

    /**
     * Updates authenticated user password via Supabase Auth (`PUT /auth/v1/user`).
     */
    suspend fun updatePassword(
        accessToken: String,
        newPassword: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val token = accessToken.trim()
        if (!isConfigured() || token.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Active auth session required"))
        }
        if (newPassword.length < 8) {
            return@withContext Result.failure(IllegalArgumentException("New password must be at least 8 characters"))
        }
        try {
            val payload = JSONObject().apply { put("password", newPassword) }
            val req = Request.Builder()
                .url("${authBaseUrl()}/user")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", "application/json")
                .put(payload.toString().toRequestBody(jsonMediaType))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException(parseErrorMessage(raw, "Password update failed (HTTP ${resp.code})"))
                    )
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signOut(accessToken: String): Boolean = withContext(Dispatchers.IO) {
        clearSession()
        if (!isConfigured() || accessToken.isBlank()) return@withContext true
        try {
            val req = Request.Builder()
                .url("${authBaseUrl()}/logout")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Authorization", "Bearer ${accessToken.trim()}")
                .post("".toRequestBody(null))
                .build()
            okHttpClient.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            true
        }
    }

    /**
     * Permanently deletes the currently authenticated user account on Supabase:
     * 1. Re-authenticates first via [signInWithPassword] to prevent unauthorized deletion on an unlocked phone.
     * 2. Invokes the `delete_user_account` Edge Function with the newly verified Bearer JWT.
     * 3. Returns [AccountDeletionResult] (`OWNER_WORKSPACE` or `STAFF_ACCOUNT`) on server confirmation.
     */
    suspend fun deleteCurrentUserAccount(
        email: String,
        password: String
    ): Result<AccountDeletionResult> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(
                IllegalStateException("Supabase cloud connection is not configured.")
            )
        }
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return@withContext Result.failure(
                IllegalArgumentException("Valid account email is required to delete account.")
            )
        }
        if (password.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("Account password is required to verify your identity.")
            )
        }

        // Step 1: Mandatory password re-authentication before destructive deletion
        val reauthRes = signInWithPassword(cleanEmail, password)
        val verifiedSession = reauthRes.getOrElse { err ->
            return@withContext Result.failure(
                IllegalStateException(
                    err.message?.takeIf { it.isNotBlank() }
                        ?: "Password verification failed. Please check your password and try again."
                )
            )
        }

        // Step 2: Invoke privileged delete_user_account Edge Function with verified JWT
        try {
            val req = Request.Builder()
                .url("${functionsBaseUrl()}/delete_user_account")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Authorization", "Bearer ${verifiedSession.accessToken}")
                .addHeader("Content-Type", "application/json")
                .post("{}".toRequestBody(jsonMediaType))
                .build()

            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = parseErrorMessage(raw, "Account deletion failed (HTTP ${resp.code})")
                    return@withContext Result.failure(AuthHttpStatusException(resp.code, errMsg))
                }
                val obj = runCatching { JSONObject(raw) }.getOrNull()
                if (obj == null || !obj.optBoolean("ok", false)) {
                    val errMsg = parseErrorMessage(raw, "Account deletion was not confirmed by server.")
                    return@withContext Result.failure(IllegalStateException(errMsg))
                }
                val scope = obj.optString("deletedScope", "STAFF_ACCOUNT").ifBlank { "STAFF_ACCOUNT" }
                val count = obj.optInt("deletedMerchantCount", 0)
                Result.success(AccountDeletionResult(deletedScope = scope, deletedMerchantCount = count))
            }
        } catch (e: Exception) {
            Log.w(tag, "Account deletion request error: ${SecurityUtils.redactForLog(e.message.orEmpty())}")
            Result.failure(e)
        }
    }

    private suspend fun parseOrFetchSessionResponse(rawJson: String, fallbackEmail: String): AuthSession? {
        val obj = try {
            JSONObject(rawJson)
        } catch (_: Exception) {
            return null
        }
        val sessionObj = if (obj.has("session") && !obj.isNull("session")) obj.optJSONObject("session") ?: obj else obj
        val access = sessionObj.optString("access_token", "").trim()
        if (access.isBlank()) return null
        val refresh = sessionObj.optString("refresh_token", "").trim()
        val expiresInSec = sessionObj.optLong("expires_in", 3600L)
        val claims = SecurityUtils.decodeJwtClaims(access)
        val userObj = sessionObj.optJSONObject("user") ?: obj.optJSONObject("user")
        var uid = claims?.sub?.takeIf { it.isNotBlank() } ?: userObj?.optString("id", "").orEmpty().trim()
        var email = claims?.email?.takeIf { it.isNotBlank() }
            ?: userObj?.optString("email", "").orEmpty().ifBlank { fallbackEmail }
        var aal = claims?.aal ?: "aal1"

        if (uid.isBlank() && isConfigured()) {
            val fetched = fetchUserClaims(access).getOrNull()
            if (fetched != null) {
                uid = fetched.sub.trim()
                if (email.isBlank()) email = fetched.email
                if (fetched.aal.isNotBlank()) aal = fetched.aal
            }
        }
        if (uid.isBlank()) return null

        val expSec = claims?.expEpochSeconds ?: 0L
        val expMs = if (expSec > 0L) {
            expSec * 1000L
        } else {
            System.currentTimeMillis() + (expiresInSec * 1000L)
        }
        return AuthSession(
            accessToken = access,
            refreshToken = refresh,
            expiresAtEpochMs = expMs,
            authUid = uid,
            email = email,
            aal = aal
        )
    }

    private fun parseSessionResponse(rawJson: String, fallbackEmail: String): AuthSession? {
        val obj = try {
            JSONObject(rawJson)
        } catch (_: Exception) {
            return null
        }
        val sessionObj = if (obj.has("session") && !obj.isNull("session")) obj.optJSONObject("session") ?: obj else obj
        val access = sessionObj.optString("access_token", "").trim()
        if (access.isBlank()) return null
        val refresh = sessionObj.optString("refresh_token", "").trim()
        val expiresInSec = sessionObj.optLong("expires_in", 3600L)
        val claims = SecurityUtils.decodeJwtClaims(access)
        val userObj = sessionObj.optJSONObject("user") ?: obj.optJSONObject("user")
        val uid = claims?.sub?.takeIf { it.isNotBlank() } ?: userObj?.optString("id", "").orEmpty()
        if (uid.isBlank()) return null
        val email = claims?.email?.takeIf { it.isNotBlank() }
            ?: userObj?.optString("email", "").orEmpty().ifBlank { fallbackEmail }
        val aal = claims?.aal ?: "aal1"
        val expSec = claims?.expEpochSeconds ?: 0L
        val expMs = if (expSec > 0L) {
            expSec * 1000L
        } else {
            System.currentTimeMillis() + (expiresInSec * 1000L)
        }
        return AuthSession(
            accessToken = access,
            refreshToken = refresh,
            expiresAtEpochMs = expMs,
            authUid = uid,
            email = email,
            aal = aal
        )
    }

    private fun parseErrorMessage(raw: String, fallback: String): String {
        return try {
            val obj = JSONObject(raw)
            obj.optString("msg").ifBlank {
                obj.optString("error_description").ifBlank {
                    obj.optString("message").ifBlank {
                        obj.optString("error").ifBlank { fallback }
                    }
                }
            }
        } catch (_: Exception) {
            fallback
        }
    }
}
