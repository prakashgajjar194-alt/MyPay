package com.MyPay.pos.totp

import com.MyPay.pos.BuildConfig
import com.MyPay.pos.security.SecurityUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class TotpFactor(
    val id: String,
    val friendlyName: String,
    val factorType: String = "totp",
    val status: String = "unverified",
    val createdAt: String = ""
) {
    val isVerified: Boolean get() = status.equals("verified", ignoreCase = true)
}

data class TotpEnrollment(
    val factorId: String,
    val friendlyName: String,
    val secret: String,
    val otpAuthUri: String,
    val qrCodeSvg: String = "",
    val isCloudBacked: Boolean = true
)

data class TotpVerificationResult(
    val accessToken: String = "",
    val refreshToken: String = "",
    val aal: String = "aal1",
    val isAal2: Boolean = false,
    val isLocalVerified: Boolean = false,
    val usedRecoveryCode: Boolean = false,
    val isServerVerifiedRecovery: Boolean = false,
    val remainingRecoveryCodes: Int = -1
)

data class TotpAalStatus(
    val currentLevel: String = "aal1",
    val nextLevel: String = "aal1"
) {
    val isAal2: Boolean get() = currentLevel.equals("aal2", ignoreCase = true)
}

data class CloudRecoveryVerifyResult(
    val ok: Boolean,
    val factorId: String = "",
    val remainingCount: Int = 0,
    val verifiedAt: Long = 0L
)

data class SensitiveActionAuthResult(
    val authorized: Boolean,
    val aal: String = "aal1",
    val mfaEnrolled: Boolean = false,
    val action: String = ""
)

data class SuperAdminAuthStatus(
    val isPlatformAdmin: Boolean = false,
    val role: String = "NONE",
    val isSuperAdmin: Boolean = false,
    val aal: String = "aal1",
    val isAal2: Boolean = false,
    val hasVerifiedTotp: Boolean = false,
    val needsMfaEnrollment: Boolean = false,
    val needsAal2Verify: Boolean = false,
    val canAccessSuperAdminPortal: Boolean = false,
    val canAccessDashboard: Boolean = false,
    val canAccessLimitedAdminConsole: Boolean = false,
    val remainingRecoveryCodes: Int = 0,
    val email: String = ""
)

/**
 * Canonical explicit allowlist for `authorize_sensitive_api_action` RPC.
 * Mirrors PostgreSQL server allowlists 1-to-1 (zero wildcard patterns).
 */
object SensitiveActionAllowlist {
    // 1. SUPER_ADMIN Exclusive Actions
    const val PLATFORM_ADMIN_DELETE_MERCHANT = "platform_admin_delete_merchant"
    const val PLATFORM_ADMIN_UPDATE_SBI = "platform_admin_update_sbi"
    const val PLATFORM_ADMIN_MANAGE_ADMINS = "platform_admin_manage_admins"
    const val PLATFORM_ADMIN_RESET_STORE = "platform_admin_reset_store"

    // 2. Platform Admin (SUPER_ADMIN or ADMIN) Actions
    const val PLATFORM_ADMIN_GENERATE_KEY = "platform_admin_generate_key"
    const val PLATFORM_ADMIN_ACTIVATE_PRO = "platform_admin_activate_pro"
    const val PLATFORM_ADMIN_EXTEND_MERCHANT = "platform_admin_extend_merchant"
    const val PLATFORM_ADMIN_TOGGLE_STATUS = "platform_admin_toggle_status"
    const val PLATFORM_ADMIN_MANAGE_PLAN = "platform_admin_manage_plan"
    const val PLATFORM_ADMIN_MANAGE_REFERRAL = "platform_admin_manage_referral"

    // 3. MFA Management Actions (AAL2 + Factor Ownership Required)
    const val MFA_RECOVERY_RESET = "mfa_recovery_reset"
    const val MFA_UNENROLL = "mfa_unenroll"

    // 4. Merchant Owner Sensitive Actions (Full Coverage)
    const val UPI_CHANGE = "upi_change"
    const val BANK_CHANGE = "bank_change"
    const val STAFF_INVITE = "staff_invite"
    const val STAFF_ROLE_CHANGE = "staff_role_change"
    const val STAFF_REVOKE = "staff_revoke"
    const val STAFF_DELETE = "staff_delete"
    const val SECURITY_PIN_CHANGE = "security_pin_change"
    const val TAX_CONFIG_CHANGE = "tax_config_change"
    const val PLAN_CHANGE = "plan_change"
    const val BUSINESS_DELETE = "business_delete"

    val superAdminExclusiveActions: Set<String> = setOf(
        PLATFORM_ADMIN_DELETE_MERCHANT,
        PLATFORM_ADMIN_UPDATE_SBI,
        PLATFORM_ADMIN_MANAGE_ADMINS,
        PLATFORM_ADMIN_RESET_STORE
    )

    val platformAdminActions: Set<String> = setOf(
        PLATFORM_ADMIN_GENERATE_KEY,
        PLATFORM_ADMIN_ACTIVATE_PRO,
        PLATFORM_ADMIN_EXTEND_MERCHANT,
        PLATFORM_ADMIN_TOGGLE_STATUS,
        PLATFORM_ADMIN_MANAGE_PLAN,
        PLATFORM_ADMIN_MANAGE_REFERRAL
    )

    val mfaManagementActions: Set<String> = setOf(
        MFA_RECOVERY_RESET,
        MFA_UNENROLL
    )

    val merchantSensitiveActions: Set<String> = setOf(
        UPI_CHANGE,
        BANK_CHANGE,
        STAFF_INVITE,
        STAFF_ROLE_CHANGE,
        STAFF_REVOKE,
        STAFF_DELETE,
        SECURITY_PIN_CHANGE,
        TAX_CONFIG_CHANGE,
        PLAN_CHANGE,
        BUSINESS_DELETE
    )

    val allAllowedActions: Set<String> =
        superAdminExclusiveActions + platformAdminActions + mfaManagementActions + merchantSensitiveActions

    fun isAllowed(action: String): Boolean = allAllowedActions.contains(action.trim().lowercase())
}

/**
 * Standalone Supabase Auth MFA (TOTP) + Server-Side Recovery Codes + Sensitive API Authorization service.
 */
class SupabaseTotpService(
    private val okHttpClient: OkHttpClient = defaultClient(),
    private val supabaseUrlProvider: () -> String = { BuildConfig.SUPABASE_URL },
    private val supabaseAnonKeyProvider: () -> String = { BuildConfig.SUPABASE_ANON_KEY }
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    companion object {
        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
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
    private fun restBaseUrl(): String = "${supabaseUrlProvider().trim().trimEnd('/')}/rest/v1"

    private fun parseError(raw: String, fallback: String): String {
        return try {
            val obj = JSONObject(raw)
            obj.optString("msg", "")
                .ifBlank { obj.optString("error_description", "") }
                .ifBlank { obj.optString("message", "") }
                .ifBlank { obj.optString("error", fallback) }
        } catch (_: Exception) {
            fallback
        }
    }

    suspend fun listFactors(accessToken: String): Result<List<TotpFactor>> = withContext(Dispatchers.IO) {
        val token = accessToken.trim()
        if (!isConfigured() || token.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Cloud auth session not available"))
        }
        try {
            val req = Request.Builder()
                .url("${authBaseUrl()}/factors")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty().trim()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException(parseError(raw, "HTTP ${resp.code}")))
                }
                val arr = when {
                    raw.startsWith("[") -> JSONArray(raw)
                    raw.startsWith("{") -> {
                        val obj = JSONObject(raw)
                        obj.optJSONArray("totp") ?: obj.optJSONArray("all") ?: JSONArray()
                    }
                    else -> JSONArray()
                }
                val result = mutableListOf<TotpFactor>()
                for (i in 0 until arr.length()) {
                    val f = arr.optJSONObject(i) ?: continue
                    val fType = f.optString("factor_type", "totp")
                    if (!fType.equals("totp", ignoreCase = true)) continue
                    val id = f.optString("id", "").trim()
                    if (id.isBlank()) continue
                    result.add(
                        TotpFactor(
                            id = id,
                            friendlyName = f.optString("friendly_name", "Authenticator App").ifBlank { "Authenticator App" },
                            factorType = fType,
                            status = f.optString("status", "unverified"),
                            createdAt = f.optString("created_at", "")
                        )
                    )
                }
                Result.success(result)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun enrollTotpFactor(
        accessToken: String,
        friendlyName: String = "MyPay Authenticator",
        issuer: String = "MyPayPOS"
    ): Result<TotpEnrollment> = withContext(Dispatchers.IO) {
        val token = accessToken.trim()
        if (!isConfigured() || token.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Cloud auth session not available"))
        }
        try {
            val payload = JSONObject().apply {
                put("factor_type", "totp")
                put("friendly_name", friendlyName.trim().ifBlank { "MyPay Authenticator" })
                put("issuer", issuer.trim().ifBlank { "MyPayPOS" })
            }
            val req = Request.Builder()
                .url("${authBaseUrl()}/factors")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException(parseError(raw, "TOTP enrollment failed")))
                }
                val obj = JSONObject(raw)
                val totpObj = obj.optJSONObject("totp") ?: obj
                val factorId = obj.optString("id", "").trim()
                val secret = totpObj.optString("secret", "").trim()
                val uri = totpObj.optString("uri", "").trim()
                val qrSvg = totpObj.optString("qr_code", "").trim()
                if (factorId.isBlank() || secret.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Invalid TOTP enroll response"))
                }
                val resolvedUri = uri.ifBlank {
                    TotpCryptoEngine.buildOtpAuthUri(
                        base32Secret = secret,
                        accountLabel = friendlyName,
                        issuer = issuer
                    )
                }
                Result.success(
                    TotpEnrollment(
                        factorId = factorId,
                        friendlyName = obj.optString("friendly_name", friendlyName).ifBlank { friendlyName },
                        secret = secret,
                        otpAuthUri = resolvedUri,
                        qrCodeSvg = qrSvg,
                        isCloudBacked = true
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun challengeAndVerify(
        accessToken: String,
        factorId: String,
        code: String
    ): Result<TotpVerificationResult> = withContext(Dispatchers.IO) {
        val token = accessToken.trim()
        val cleanFactorId = factorId.trim()
        val cleanCode = TotpCryptoEngine.normalizeDigits(code)
        if (cleanCode.length != 6) {
            return@withContext Result.failure(IllegalArgumentException("Enter valid 6-digit TOTP code"))
        }
        if (!isConfigured() || token.isBlank() || cleanFactorId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Missing cloud session or factor id"))
        }
        try {
            val key = supabaseAnonKeyProvider().trim()
            val challengeReq = Request.Builder()
                .url("${authBaseUrl()}/factors/$cleanFactorId/challenge")
                .addHeader("apikey", key)
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", "application/json")
                .post("{}".toRequestBody(jsonMedia))
                .build()
            var challengeId = ""
            okHttpClient.newCall(challengeReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException(parseError(raw, "MFA challenge failed")))
                }
                challengeId = JSONObject(raw).optString("id", "").trim()
            }
            if (challengeId.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Missing MFA challenge id"))
            }

            val verifyPayload = JSONObject().apply {
                put("challenge_id", challengeId)
                put("code", cleanCode)
            }
            val verifyReq = Request.Builder()
                .url("${authBaseUrl()}/factors/$cleanFactorId/verify")
                .addHeader("apikey", key)
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", "application/json")
                .post(verifyPayload.toString().toRequestBody(jsonMedia))
                .build()
            okHttpClient.newCall(verifyReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException(parseError(raw, "Invalid TOTP code")))
                }
                val obj = JSONObject(raw.ifBlank { "{}" })
                val newAccess = obj.optString("access_token", "").trim()
                val newRefresh = obj.optString("refresh_token", "").trim()
                val claims = if (newAccess.isNotBlank()) SecurityUtils.decodeJwtClaims(newAccess) else null
                val resolvedAal = claims?.aal?.ifBlank { "aal1" } ?: "aal1"
                val trulyAal2 = newAccess.isNotBlank() && resolvedAal.equals("aal2", ignoreCase = true)
                Result.success(
                    TotpVerificationResult(
                        accessToken = newAccess,
                        refreshToken = newRefresh,
                        aal = if (trulyAal2) "aal2" else resolvedAal,
                        isAal2 = trulyAal2,
                        isLocalVerified = false
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun unenrollFactor(accessToken: String, factorId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val token = accessToken.trim()
        val cleanFactorId = factorId.trim()
        if (!isConfigured() || token.isBlank() || cleanFactorId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Missing cloud session or factor id"))
        }
        try {
            val req = Request.Builder()
                .url("${authBaseUrl()}/factors/$cleanFactorId")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Authorization", "Bearer $token")
                .delete()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException(parseError(raw, "Failed to disable TOTP factor")))
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getAalStatus(accessToken: String): Result<TotpAalStatus> = withContext(Dispatchers.IO) {
        val token = accessToken.trim()
        if (token.isBlank()) {
            return@withContext Result.success(TotpAalStatus("aal1", "aal1"))
        }
        val jwtAal = SecurityUtils.decodeJwtClaims(token)?.aal.orEmpty().ifBlank { "aal1" }
        if (!isConfigured()) {
            return@withContext Result.success(TotpAalStatus(jwtAal, jwtAal))
        }
        try {
            val req = Request.Builder()
                .url("${authBaseUrl()}/factors/aal")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.success(TotpAalStatus(jwtAal, jwtAal))
                }
                val obj = JSONObject(resp.body?.string().orEmpty().ifBlank { "{}" })
                val current = obj.optString("current_level", jwtAal).ifBlank { jwtAal }
                val next = obj.optString("next_level", current).ifBlank { current }
                Result.success(TotpAalStatus(currentLevel = current, nextLevel = next))
            }
        } catch (_: Exception) {
            Result.success(TotpAalStatus(jwtAal, jwtAal))
        }
    }

    // ==================== SERVER-SIDE CLOUD RECOVERY CODES RPCs ====================

    suspend fun storeCloudRecoveryCodes(
        accessToken: String,
        factorId: String,
        salt: String,
        codeHashes: List<String>
    ): Result<Int> = withContext(Dispatchers.IO) {
        val token = accessToken.trim()
        val cleanFactorId = factorId.trim()
        val cleanSalt = salt.trim()
        if (!isConfigured() || token.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Cloud auth session not available"))
        }
        if (cleanFactorId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Verified TOTP factor ID is required"))
        }
        if (cleanSalt.length < 16) {
            return@withContext Result.failure(IllegalArgumentException("Recovery code salt must be at least 16 characters"))
        }
        if (codeHashes.size !in 4..16) {
            return@withContext Result.failure(IllegalArgumentException("Recovery code batch must contain 4 to 16 hashes"))
        }
        val hex64Regex = Regex("^[0-9a-f]{64}$")
        val normalizedHashes = LinkedHashSet<String>(codeHashes.size)
        for (rawHash in codeHashes) {
            val h = rawHash.trim().lowercase()
            if (!hex64Regex.matches(h)) {
                return@withContext Result.failure(IllegalArgumentException("Invalid SHA-256 recovery code hash format"))
            }
            if (!normalizedHashes.add(h)) {
                return@withContext Result.failure(IllegalArgumentException("Duplicate recovery code hash detected"))
            }
        }
        try {
            val payload = JSONObject().apply {
                put("p_factor_id", cleanFactorId)
                put("p_salt", cleanSalt)
                put("p_code_hashes", JSONArray().apply { normalizedHashes.forEach { put(it) } })
            }
            val req = Request.Builder()
                .url("${restBaseUrl()}/rpc/store_mfa_recovery_codes")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(SecurityException(parseError(raw, "Failed to store recovery codes (HTTP ${resp.code})")))
                }
                val obj = JSONObject(raw.ifBlank { "{}" })
                Result.success(obj.optInt("stored_count", codeHashes.size))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun verifyCloudRecoveryCode(
        accessToken: String,
        code: String
    ): Result<CloudRecoveryVerifyResult> = withContext(Dispatchers.IO) {
        val token = accessToken.trim()
        val normalized = TotpCryptoEngine.normalizeRecoveryCode(code)
        if (!isConfigured() || token.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Cloud auth session not available"))
        }
        if (normalized.length != 9) {
            return@withContext Result.failure(IllegalArgumentException("Invalid recovery code format"))
        }
        try {
            val payload = JSONObject().apply { put("p_code", normalized) }
            val req = Request.Builder()
                .url("${restBaseUrl()}/rpc/verify_mfa_recovery_code")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(SecurityException(parseError(raw, "Invalid or already used recovery code")))
                }
                val obj = JSONObject(raw.ifBlank { "{}" })
                val ok = obj.optBoolean("ok", false)
                if (!ok) {
                    val errCode = obj.optString("error_code", "INVALID_RECOVERY_CODE")
                    val errMsg = obj.optString("error_message", "").ifBlank {
                        if (errCode == "RATE_LIMITED") {
                            "Too many failed recovery code attempts. Please try again later."
                        } else {
                            "Invalid or already used recovery code"
                        }
                    }
                    return@withContext Result.failure(SecurityException("$errCode: $errMsg"))
                }
                Result.success(
                    CloudRecoveryVerifyResult(
                        ok = true,
                        factorId = obj.optString("factor_id", ""),
                        remainingCount = obj.optInt("remaining_count", 0).coerceAtLeast(0),
                        verifiedAt = obj.optLong("verified_at", System.currentTimeMillis())
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getCloudRecoveryCodeCount(accessToken: String): Result<Int> = withContext(Dispatchers.IO) {
        val token = accessToken.trim()
        if (!isConfigured() || token.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Cloud auth session not available"))
        }
        try {
            val req = Request.Builder()
                .url("${restBaseUrl()}/rpc/get_mfa_recovery_code_count")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", "application/json")
                .post("{}".toRequestBody(jsonMedia))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException(parseError(raw, "HTTP ${resp.code}")))
                }
                val obj = JSONObject(raw.ifBlank { "{}" })
                Result.success(obj.optInt("remaining_count", 0).coerceAtLeast(0))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun revokeCloudRecoveryCodes(
        accessToken: String,
        factorId: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        val token = accessToken.trim()
        val cleanFactorId = factorId.trim()
        if (!isConfigured() || token.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Cloud auth session not available"))
        }
        if (cleanFactorId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Verified TOTP factor ID is required"))
        }
        try {
            val payload = JSONObject().apply { put("p_factor_id", cleanFactorId) }
            val req = Request.Builder()
                .url("${restBaseUrl()}/rpc/revoke_mfa_recovery_codes")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(SecurityException(parseError(raw, "Failed to revoke recovery codes (HTTP ${resp.code})")))
                }
                val obj = JSONObject(raw.ifBlank { "{}" })
                Result.success(obj.optInt("revoked_count", 0).coerceAtLeast(0))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ==================== SERVER-SIDE SENSITIVE API AUTHORIZATION ====================

    suspend fun authorizeSensitiveAction(
        accessToken: String,
        action: String,
        merchantId: String = "",
        factorId: String = ""
    ): Result<SensitiveActionAuthResult> = withContext(Dispatchers.IO) {
        val token = accessToken.trim()
        val normalizedAction = action.trim().lowercase()
        if (!isConfigured() || token.isBlank()) {
            return@withContext Result.failure(SecurityException("Cloud auth session required for sensitive action"))
        }
        if (!SensitiveActionAllowlist.isAllowed(normalizedAction)) {
            return@withContext Result.failure(SecurityException("Action '$normalizedAction' is not in the sensitive action allowlist"))
        }
        if (normalizedAction in SensitiveActionAllowlist.mfaManagementActions && factorId.isBlank()) {
            return@withContext Result.failure(SecurityException("Verified factor_id is required for MFA management action '$normalizedAction'"))
        }
        try {
            val payload = JSONObject().apply {
                put("p_action", normalizedAction)
                if (merchantId.isNotBlank()) put("p_merchant_id", merchantId.trim()) else put("p_merchant_id", JSONObject.NULL)
                if (factorId.isNotBlank()) put("p_factor_id", factorId.trim()) else put("p_factor_id", JSONObject.NULL)
            }
            val req = Request.Builder()
                .url("${restBaseUrl()}/rpc/authorize_sensitive_api_action")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(SecurityException(parseError(raw, "Sensitive API authorization denied (HTTP ${resp.code})")))
                }
                val obj = JSONObject(raw.ifBlank { "{}" })
                val authorized = obj.optBoolean("authorized", false)
                if (!authorized) {
                    return@withContext Result.failure(SecurityException("Server denied sensitive API action"))
                }
                Result.success(
                    SensitiveActionAuthResult(
                        authorized = true,
                        aal = obj.optString("aal", "aal1"),
                        mfaEnrolled = obj.optBoolean("mfa_enrolled", false),
                        action = obj.optString("action", normalizedAction)
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Queries server-authoritative Super Admin bootstrap & first-login MFA status via
     * `get_super_admin_auth_status` RPC. Guarantees `canAccessDashboard` is TRUE ONLY when
     * active SUPER_ADMIN/ADMIN has BOTH a verified TOTP factor AND a server-signed AAL2 JWT.
     */
    suspend fun getSuperAdminAuthStatus(accessToken: String): Result<SuperAdminAuthStatus> = withContext(Dispatchers.IO) {
        val token = accessToken.trim()
        if (!isConfigured() || token.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Cloud auth session not available"))
        }
        try {
            val req = Request.Builder()
                .url("${restBaseUrl()}/rpc/get_super_admin_auth_status")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", "application/json")
                .post("{}".toRequestBody(jsonMedia))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException(parseError(raw, "Admin status check failed (HTTP ${resp.code})"))
                    )
                }
                val obj = JSONObject(raw.ifBlank { "{}" })
                val jwtClaims = SecurityUtils.decodeJwtClaims(token)
                val jwtIsAal2 = jwtClaims?.aal.equals("aal2", ignoreCase = true)
                val isAdmin = obj.optBoolean("is_platform_admin", false)
                val role = obj.optString("role", "NONE").trim().uppercase().ifBlank { "NONE" }
                val isSuperAdmin = isAdmin && role == "SUPER_ADMIN" && obj.optBoolean("is_super_admin", true)
                val isLimitedAdmin = isAdmin && (role == "SUPER_ADMIN" || role == "ADMIN")
                val hasVerifiedTotp = obj.optBoolean("has_verified_totp", false)
                val serverAal2 = obj.optBoolean("is_aal2", false) && jwtIsAal2
                val aal = if (serverAal2) "aal2" else obj.optString("aal", jwtClaims?.aal ?: "aal1")
                val serverAllowsPortal = obj.optBoolean(
                    "can_access_super_admin_portal",
                    obj.optBoolean("can_access_dashboard", false)
                )
                val canAccessPortal = serverAllowsPortal &&
                    isSuperAdmin &&
                    hasVerifiedTotp &&
                    serverAal2
                val canAccessLimitedConsole = obj.optBoolean("can_access_limited_admin_console", isLimitedAdmin && hasVerifiedTotp && serverAal2) &&
                    isLimitedAdmin &&
                    hasVerifiedTotp &&
                    serverAal2
                Result.success(
                    SuperAdminAuthStatus(
                        isPlatformAdmin = isAdmin,
                        role = role,
                        isSuperAdmin = isSuperAdmin,
                        aal = aal,
                        isAal2 = serverAal2,
                        hasVerifiedTotp = hasVerifiedTotp,
                        needsMfaEnrollment = isSuperAdmin && !hasVerifiedTotp,
                        needsAal2Verify = isSuperAdmin && hasVerifiedTotp && !serverAal2,
                        canAccessSuperAdminPortal = canAccessPortal,
                        canAccessDashboard = canAccessPortal,
                        canAccessLimitedAdminConsole = canAccessLimitedConsole,
                        remainingRecoveryCodes = obj.optInt("remaining_recovery_codes", 0).coerceAtLeast(0),
                        email = obj.optString("email", jwtClaims?.email.orEmpty())
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Calls server-side `reset_super_admin_totp_factor` RPC to unenroll lost/old TOTP factor(s)
     * from `auth.mfa_factors` for `auth.uid()`. Server enforces active `SUPER_ADMIN` role + fresh
     * Email OTP authentication proof (`amr: otp`), returning removed factor count.
     */
    suspend fun resetSuperAdminTotpFactor(accessToken: String): Result<Int> = withContext(Dispatchers.IO) {
        val token = accessToken.trim()
        if (!isConfigured() || token.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Cloud auth session not available"))
        }
        try {
            val req = Request.Builder()
                .url("${restBaseUrl()}/rpc/reset_super_admin_totp_factor")
                .addHeader("apikey", supabaseAnonKeyProvider().trim())
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", "application/json")
                .post("{}".toRequestBody(jsonMedia))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        SecurityException(parseError(raw, "Authenticator રીસેટ કરવામાં નિષ્ફળ (HTTP ${resp.code})"))
                    )
                }
                val obj = JSONObject(raw.ifBlank { "{}" })
                if (!obj.optBoolean("ok", true)) {
                    return@withContext Result.failure(
                        SecurityException(parseError(raw, "Authenticator રીસેટ કરવાની પરવાનગી નથી"))
                    )
                }
                Result.success(obj.optInt("removed_factors", 0).coerceAtLeast(0))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
