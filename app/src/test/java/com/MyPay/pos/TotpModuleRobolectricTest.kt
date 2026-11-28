package com.MyPay.pos

import android.app.Application
import android.content.Context
import android.os.Looper
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows
import com.MyPay.pos.data.model.SubscriptionPlan
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.totp.AndroidKeystoreCipherProvider
import com.MyPay.pos.totp.EphemeralAesGcmCipherProvider
import com.MyPay.pos.totp.LocalTotpRecord
import com.MyPay.pos.totp.SensitiveActionAllowlist
import com.MyPay.pos.totp.SupabaseTotpService
import com.MyPay.pos.totp.TotpCryptoEngine
import com.MyPay.pos.totp.TotpKeystoreUnavailableException
import com.MyPay.pos.totp.TotpModuleController
import com.MyPay.pos.totp.TotpVaultStore
import com.MyPay.pos.totp.TotpVerificationResult
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Comprehensive security & concurrency test suite for the standalone TOTP 2FA Module:
 * 1. RFC 6238 / RFC 4648 crypto + Gujarati digit normalization.
 * 2. Local TOTP NEVER claims AAL2; main PosViewModel rejects local AAL2 elevation.
 * 3. Fail-closed AndroidKeyStore encryption (no Base64/plaintext fallback, zero bytes written on failure).
 * 4. Cloud Recovery Codes stored & verified strictly server-side via RPCs (atomic single-use).
 * 5. Main SupabaseAuthManager AAL2 session elevation + Super Admin Login AAL2 Enforcement +
 *    Server-side Sensitive API Authorization (`authorize_sensitive_api_action`).
 * 6. Logout & Session Expiry wipe all 2FA / AAL2 / Super Admin state cleanly.
 * 7. Concurrent 10-way OTP & Recovery Code replay attack tests (strictly 1 winner, 9 blocked).
 * 8. Multi-Device MFA Verification (Device A enrolls -> Device B clean login -> AAL2 + cross-device recovery sync).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TotpModuleRobolectricTest {

    private lateinit var app: Application
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences(TotpVaultStore.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_auth_session_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun buildTestJwt(
        sub: String,
        email: String = "user@mypay.test",
        aal: String = "aal1",
        expSec: Long = (System.currentTimeMillis() / 1000L) + 3600L
    ): String {
        val header = Base64.encodeToString(
            """{"alg":"HS256","typ":"JWT"}""".toByteArray(),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        val payload = Base64.encodeToString(
            JSONObject().apply {
                put("sub", sub)
                put("email", email)
                put("aal", aal)
                put("exp", expSec)
            }.toString().toByteArray(),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        return "$header.$payload.sig"
    }

    private fun readRequestBody(req: okhttp3.Request): String {
        val body = req.body ?: return ""
        val buf = Buffer()
        body.writeTo(buf)
        return buf.readUtf8()
    }

    private fun jsonResponse(req: okhttp3.Request, code: Int, body: String): Response =
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .body(body.toResponseBody(jsonMedia))
            .build()

    private fun waitUntil(
        maxWaitMs: Long = 5_000L,
        condition: () -> Boolean
    ) {
        val deadline = System.currentTimeMillis() + maxWaitMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(25)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    /**
     * In-memory faithful simulation of Supabase GoTrue MFA + PostgreSQL Security Definer RPCs:
     * - Enforces real TOTP code verification + replay tracking (last verified step per factor)
     * - Enforces AAL2 on `store_mfa_recovery_codes` and `authorize_sensitive_api_action`
     * - Enforces atomic single-use server-side SHA-256 verification on `verify_mfa_recovery_code`
     * - Supports Multi-Device & Platform Admin flows end-to-end
     */
    private inner class MockSupabaseMfaServer(
        private val userId: String,
        private val email: String,
        private val isPlatformAdmin: Boolean = false,
        private val adminRole: String = if (isPlatformAdmin) "super_admin" else "none",
        private val merchantId: String = "MER-SEC-01",
        private val merchantRole: String = "OWNER",
        private val fixedTimeMs: () -> Long = { 1_750_000_000_000L }
    ) {
        val aal1Token = buildTestJwt(sub = userId, email = email, aal = "aal1")
        val aal2Token = buildTestJwt(sub = userId, email = email, aal = "aal2")
        val refreshToken = "refresh-tok-$userId"

        private val lock = Any()
        var enrolledFactorId: String = ""
        var enrolledSecret: String = ""
        var factorVerified: Boolean = false
        var friendlyName: String = "MyPay Authenticator"
        private var lastVerifiedStep: Long = Long.MIN_VALUE

        // Server-side recovery code table simulation: codeHash -> used
        private var recoverySalt: String = ""
        private var recoveryFactorId: String = ""
        private val serverRecoveryCodes = LinkedHashMap<String, Boolean>()
        private var failedRecoveryAttempts: Int = 0
        val authorizedRpcCalls = mutableListOf<String>()
        val mutatedEndpoints = mutableListOf<String>()
        @Volatile
        var forceDenyAuthorizeRpc: Boolean = false

        val client: OkHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                val method = req.method
                val authHeader = req.header("Authorization").orEmpty()
                val bearerToken = authHeader.removePrefix("Bearer ").trim()
                val isAal2Req = bearerToken == aal2Token
                val isValidAuth = bearerToken == aal1Token || bearerToken == aal2Token
                val rawBody = readRequestBody(req)

                if (!isValidAuth && !url.contains("/auth/v1/token")) {
                    return@addInterceptor jsonResponse(req, 401, """{"error":"Unauthorized"}""")
                }

                when {
                    // Sign-in password -> always starts at AAL1
                    url.contains("/auth/v1/token") && method == "POST" -> {
                        jsonResponse(
                            req, 200,
                            JSONObject().apply {
                                put("access_token", aal1Token)
                                put("refresh_token", refreshToken)
                                put("expires_in", 3600)
                                put("user", JSONObject().apply {
                                    put("id", userId)
                                    put("email", email)
                                })
                            }.toString()
                        )
                    }

                    // Get current user (used for verifySession + listFactors)
                    url.endsWith("/auth/v1/user") && method == "GET" -> {
                        synchronized(lock) {
                            val factorsArr = JSONArray()
                            if (enrolledFactorId.isNotBlank()) {
                                factorsArr.put(JSONObject().apply {
                                    put("id", enrolledFactorId)
                                    put("friendly_name", friendlyName)
                                    put("factor_type", "totp")
                                    put("status", if (factorVerified) "verified" else "unverified")
                                    put("created_at", "2026-11-20T00:00:00Z")
                                })
                            }
                            jsonResponse(
                                req, 200,
                                JSONObject().apply {
                                    put("id", userId)
                                    put("email", email)
                                    put("factors", factorsArr)
                                }.toString()
                            )
                        }
                    }

                    // List MFA factors (GET /auth/v1/factors)
                    url.endsWith("/auth/v1/factors") && method == "GET" -> {
                        synchronized(lock) {
                            val factorsArr = JSONArray()
                            if (enrolledFactorId.isNotBlank()) {
                                factorsArr.put(JSONObject().apply {
                                    put("id", enrolledFactorId)
                                    put("friendly_name", friendlyName)
                                    put("factor_type", "totp")
                                    put("status", if (factorVerified) "verified" else "unverified")
                                    put("created_at", "2026-11-20T00:00:00Z")
                                })
                            }
                            jsonResponse(req, 200, factorsArr.toString())
                        }
                    }

                    // AAL Status
                    url.endsWith("/auth/v1/factors/aal") && method == "GET" -> {
                        synchronized(lock) {
                            val current = if (isAal2Req) "aal2" else "aal1"
                            val next = if (factorVerified) "aal2" else "aal1"
                            jsonResponse(
                                req, 200,
                                JSONObject().apply {
                                    put("current_level", current)
                                    put("next_level", next)
                                }.toString()
                            )
                        }
                    }

                    // Enroll factor
                    url.endsWith("/auth/v1/factors") && method == "POST" -> {
                        synchronized(lock) {
                            val json = JSONObject(rawBody)
                            friendlyName = json.optString("friendly_name", "MyPay Authenticator")
                            enrolledFactorId = "fac-cloud-$userId"
                            enrolledSecret = TotpCryptoEngine.generateBase32Secret()
                            factorVerified = false
                            lastVerifiedStep = Long.MIN_VALUE
                            val uri = TotpCryptoEngine.buildOtpAuthUri(enrolledSecret, email)
                            jsonResponse(
                                req, 200,
                                JSONObject().apply {
                                    put("id", enrolledFactorId)
                                    put("type", "totp")
                                    put("friendly_name", friendlyName)
                                    put("totp", JSONObject().apply {
                                        put("secret", enrolledSecret)
                                        put("uri", uri)
                                        put("qr_code", "")
                                    })
                                }.toString()
                            )
                        }
                    }

                    // Challenge
                    url.contains("/auth/v1/factors/") && url.endsWith("/challenge") && method == "POST" -> {
                        jsonResponse(req, 200, """{"id":"chal-001"}""")
                    }

                    // Verify TOTP factor (atomic replay check + elevates to AAL2)
                    url.contains("/auth/v1/factors/") && url.endsWith("/verify") && method == "POST" -> {
                        synchronized(lock) {
                            val json = JSONObject(rawBody)
                            val code = json.optString("code", "")
                            val matchedStep: Long? = TotpCryptoEngine.verifyCode(
                                base32Secret = enrolledSecret,
                                userCode = code,
                                timeMillis = fixedTimeMs(),
                                lastVerifiedStep = lastVerifiedStep
                            )
                            if (matchedStep == null) {
                                jsonResponse(req, 422, """{"error":"Invalid or replayed TOTP code"}""")
                            } else {
                                factorVerified = true
                                lastVerifiedStep = matchedStep
                                jsonResponse(
                                    req, 200,
                                    JSONObject().apply {
                                        put("access_token", aal2Token)
                                        put("refresh_token", "$refreshToken-aal2")
                                        put("token_type", "bearer")
                                        put("expires_in", 3600)
                                    }.toString()
                                )
                            }
                        }
                    }

                    // Unenroll factor
                    url.contains("/auth/v1/factors/") && method == "DELETE" -> {
                        synchronized(lock) {
                            enrolledFactorId = ""
                            enrolledSecret = ""
                            factorVerified = false
                            lastVerifiedStep = Long.MIN_VALUE
                            serverRecoveryCodes.clear()
                            jsonResponse(req, 200, """{"id":"deleted"}""")
                        }
                    }

                    // RPC: store_mfa_recovery_codes (AAL2 + Factor Ownership + Hash Format + Duplicate Protection!)
                    url.endsWith("/rest/v1/rpc/store_mfa_recovery_codes") && method == "POST" -> {
                        synchronized(lock) {
                            val json = JSONObject(rawBody)
                            val reqFactorId = json.optString("p_factor_id", "").trim()
                            val reqSalt = json.optString("p_salt", "").trim()
                            val hashes = json.optJSONArray("p_code_hashes") ?: JSONArray()
                            val hexRegex = Regex("^[0-9a-f]{64}$")
                            val parsedHashes = mutableListOf<String>()
                            var invalidHash = false
                            var duplicateHash = false
                            val seen = LinkedHashSet<String>()
                            for (i in 0 until hashes.length()) {
                                val h = hashes.optString(i, "").trim().lowercase()
                                if (!hexRegex.matches(h)) invalidHash = true
                                if (!seen.add(h)) duplicateHash = true
                                parsedHashes.add(h)
                            }
                            when {
                                !isAal2Req ->
                                    jsonResponse(req, 403, """{"message":"AAL2 MFA session required to store recovery codes"}""")
                                reqFactorId.isBlank() || !factorVerified || reqFactorId != enrolledFactorId ->
                                    jsonResponse(req, 403, """{"message":"FACTOR_OWNERSHIP_REQUIRED: Factor does not belong to current user or is not verified"}""")
                                reqSalt.length < 16 ->
                                    jsonResponse(req, 400, """{"message":"Recovery salt must be at least 16 characters"}""")
                                parsedHashes.size !in 4..16 ->
                                    jsonResponse(req, 400, """{"message":"Recovery code batch must contain between 4 and 16 hashes"}""")
                                invalidHash ->
                                    jsonResponse(req, 400, """{"message":"Recovery code hash must be a valid 64-character lowercase SHA-256 hex digest"}""")
                                duplicateHash ->
                                    jsonResponse(req, 409, """{"message":"Duplicate recovery code hashes are not allowed"}""")
                                else -> {
                                    recoverySalt = reqSalt
                                    recoveryFactorId = reqFactorId
                                    failedRecoveryAttempts = 0
                                    serverRecoveryCodes.clear()
                                    parsedHashes.forEach { serverRecoveryCodes[it] = false }
                                    jsonResponse(
                                        req, 200,
                                        JSONObject().apply {
                                            put("ok", true)
                                            put("stored_count", serverRecoveryCodes.size)
                                        }.toString()
                                    )
                                }
                            }
                        }
                    }

                    // RPC: revoke_mfa_recovery_codes (AAL2 + Factor Ownership required)
                    url.endsWith("/rest/v1/rpc/revoke_mfa_recovery_codes") && method == "POST" -> {
                        synchronized(lock) {
                            val json = JSONObject(rawBody)
                            val reqFactorId = json.optString("p_factor_id", "").trim()
                            if (!isAal2Req) {
                                jsonResponse(req, 403, """{"message":"AAL2_REQUIRED: Revoking recovery codes requires AAL2"}""")
                            } else if (reqFactorId.isBlank() || !factorVerified || reqFactorId != enrolledFactorId) {
                                jsonResponse(req, 403, """{"message":"FACTOR_OWNERSHIP_REQUIRED: Cannot revoke foreign factor recovery codes"}""")
                            } else {
                                val revoked = serverRecoveryCodes.size
                                serverRecoveryCodes.clear()
                                failedRecoveryAttempts = 0
                                jsonResponse(
                                    req, 200,
                                    JSONObject().apply {
                                        put("ok", true)
                                        put("factor_id", reqFactorId)
                                        put("revoked_count", revoked)
                                    }.toString()
                                )
                            }
                        }
                    }

                    // RPC: verify_mfa_recovery_code (atomic single-use + factor ownership + 5-attempt lockout)
                    url.endsWith("/rest/v1/rpc/verify_mfa_recovery_code") && method == "POST" -> {
                        synchronized(lock) {
                            if (failedRecoveryAttempts >= 5) {
                                jsonResponse(
                                    req, 200,
                                    JSONObject().apply {
                                        put("ok", false)
                                        put("verified", false)
                                        put("error_code", "RATE_LIMITED")
                                        put("error_message", "Too many failed recovery code attempts. Locked for 15 minutes.")
                                        put("attempts_remaining", 0)
                                    }.toString()
                                )
                            } else {
                                val json = JSONObject(rawBody)
                                val rawCode = json.optString("p_code", "")
                                val expectedHash = TotpCryptoEngine.hashRecoveryCode(rawCode, recoverySalt).lowercase()
                                val alreadyUsed = serverRecoveryCodes[expectedHash]
                                val ownsFactor = factorVerified && enrolledFactorId.isNotBlank() && recoveryFactorId == enrolledFactorId
                                if (!ownsFactor || alreadyUsed == null || alreadyUsed == true) {
                                    failedRecoveryAttempts += 1
                                    jsonResponse(
                                        req, 200,
                                        JSONObject().apply {
                                            put("ok", false)
                                            put("verified", false)
                                            put("error_code", "INVALID_RECOVERY_CODE")
                                            put("error_message", "Invalid or already used recovery code")
                                            put("attempts_remaining", (5 - failedRecoveryAttempts).coerceAtLeast(0))
                                        }.toString()
                                    )
                                } else {
                                    serverRecoveryCodes[expectedHash] = true
                                    failedRecoveryAttempts = 0
                                    val remaining = serverRecoveryCodes.values.count { !it }
                                    jsonResponse(
                                        req, 200,
                                        JSONObject().apply {
                                            put("ok", true)
                                            put("verified", true)
                                            put("aal", "aal1")
                                            put("is_aal2", false)
                                            put("factor_id", enrolledFactorId)
                                            put("remaining_count", remaining)
                                        }.toString()
                                    )
                                }
                            }
                        }
                    }

                    // RPC: get_mfa_recovery_code_count
                    url.endsWith("/rest/v1/rpc/get_mfa_recovery_code_count") && method == "POST" -> {
                        synchronized(lock) {
                            val remaining = serverRecoveryCodes.values.count { !it }
                            jsonResponse(
                                req, 200,
                                JSONObject().apply {
                                    put("remaining_count", remaining)
                                }.toString()
                            )
                        }
                    }

                    // RPC: authorize_sensitive_api_action (strict 4-group allowlist + role & factor ownership)
                    url.endsWith("/rest/v1/rpc/authorize_sensitive_api_action") && method == "POST" -> {
                        synchronized(lock) {
                            if (forceDenyAuthorizeRpc) {
                                return@addInterceptor jsonResponse(req, 403, """{"message":"FORCED_SERVER_DENY: Server denied sensitive action"}""")
                            }
                            val json = JSONObject(rawBody)
                            val action = json.optString("p_action", "").trim().lowercase()
                            val reqFactorId = json.optString("p_factor_id", "").trim()
                            val normAdminRole = adminRole.trim().uppercase()
                            val normMerchantRole = merchantRole.trim().uppercase()

                            when {
                                action in SensitiveActionAllowlist.superAdminExclusiveActions -> {
                                    if (!isPlatformAdmin || normAdminRole != "SUPER_ADMIN") {
                                        jsonResponse(req, 403, """{"message":"SUPER_ADMIN_REQUIRED: Action $action is restricted exclusively to SUPER_ADMIN"}""")
                                    } else if (!isAal2Req) {
                                        jsonResponse(req, 403, """{"message":"AAL2_REQUIRED: SUPER_ADMIN action requires verified AAL2 MFA"}""")
                                    } else {
                                        authorizedRpcCalls.add(action)
                                        jsonResponse(
                                            req, 200,
                                            JSONObject().apply {
                                                put("authorized", true)
                                                put("action", action)
                                                put("role", normAdminRole)
                                                put("aal", "aal2")
                                                put("mfa_enrolled", factorVerified)
                                            }.toString()
                                        )
                                    }
                                }
                                action in SensitiveActionAllowlist.platformAdminActions -> {
                                    if (!isPlatformAdmin || normAdminRole !in setOf("SUPER_ADMIN", "ADMIN")) {
                                        jsonResponse(req, 403, """{"message":"PLATFORM_ADMIN_REQUIRED: Action $action requires SUPER_ADMIN or ADMIN role"}""")
                                    } else if (!isAal2Req) {
                                        jsonResponse(req, 403, """{"message":"AAL2_REQUIRED: Platform Admin action requires verified AAL2 MFA"}""")
                                    } else {
                                        authorizedRpcCalls.add(action)
                                        jsonResponse(
                                            req, 200,
                                            JSONObject().apply {
                                                put("authorized", true)
                                                put("action", action)
                                                put("role", normAdminRole)
                                                put("aal", "aal2")
                                                put("mfa_enrolled", factorVerified)
                                            }.toString()
                                        )
                                    }
                                }
                                action in SensitiveActionAllowlist.mfaManagementActions -> {
                                    if (!isAal2Req) {
                                        jsonResponse(req, 403, """{"message":"AAL2_REQUIRED: MFA management requires verified AAL2 session"}""")
                                    } else if (reqFactorId.isBlank() || !factorVerified || reqFactorId != enrolledFactorId) {
                                        jsonResponse(req, 403, """{"message":"FACTOR_OWNERSHIP_REQUIRED: Target MFA factor is not owned or verified"}""")
                                    } else {
                                        authorizedRpcCalls.add(action)
                                        jsonResponse(
                                            req, 200,
                                            JSONObject().apply {
                                                put("authorized", true)
                                                put("action", action)
                                                put("factor_id", reqFactorId)
                                                put("aal", "aal2")
                                                put("mfa_enrolled", true)
                                            }.toString()
                                        )
                                    }
                                }
                                action in SensitiveActionAllowlist.merchantSensitiveActions -> {
                                    if (normMerchantRole != "OWNER") {
                                        jsonResponse(req, 403, """{"message":"OWNER_REQUIRED: Only merchant OWNER can perform $action"}""")
                                    } else if (factorVerified && !isAal2Req) {
                                        jsonResponse(req, 403, """{"message":"AAL2_REQUIRED: Sensitive merchant action requires AAL2 MFA"}""")
                                    } else {
                                        authorizedRpcCalls.add(action)
                                        jsonResponse(
                                            req, 200,
                                            JSONObject().apply {
                                                put("authorized", true)
                                                put("action", action)
                                                put("aal", if (isAal2Req) "aal2" else "aal1")
                                                put("mfa_enrolled", factorVerified)
                                            }.toString()
                                        )
                                    }
                                }
                                else ->
                                    jsonResponse(req, 403, """{"message":"UNKNOWN_ACTION_DENIED: Action '$action' is not on the server allowlist"}""")
                            }
                        }
                    }

                    // RPC: resolve_my_platform_admin (returns JSONObject matching SupabaseSyncManager)
                    url.endsWith("/rest/v1/rpc/resolve_my_platform_admin") && method == "POST" -> {
                        val aalStr = if (isAal2Req) "aal2" else "aal1"
                        jsonResponse(
                            req, 200,
                            JSONObject().apply {
                                put("is_platform_admin", isPlatformAdmin)
                                put("role", adminRole)
                                put("aal", aalStr)
                                put("is_aal2", isAal2Req)
                            }.toString()
                        )
                    }

                    // RPC / Edge Function: manage_platform_settings (GET is read-only; UPDATE requires SUPER_ADMIN + AAL2)
                    (url.endsWith("/rest/v1/rpc/manage_platform_settings") || url.contains("/functions/v1/manage_platform_settings")) && method == "POST" -> {
                        synchronized(lock) {
                            val json = JSONObject(rawBody.ifBlank { "{}" })
                            val act = json.optString("p_action", json.optString("action", "GET")).uppercase()
                            if (act == "UPDATE") {
                                if (!isPlatformAdmin || !adminRole.equals("SUPER_ADMIN", true) || !isAal2Req) {
                                    jsonResponse(req, 403, """{"error":"Forbidden: SUPER_ADMIN + AAL2 required"}""")
                                } else {
                                    mutatedEndpoints.add("manage_platform_settings")
                                    jsonResponse(req, 200, """{"ok":true}""")
                                }
                            } else {
                                jsonResponse(req, 200, """{"setting_key":"sbi_settlement","sbi_account":"","sbi_ifsc":"","sbi_branch":"","updated_at":0}""")
                            }
                        }
                    }

                    // RPC / Edge Function: manage_merchant_subscription
                    (url.endsWith("/rest/v1/rpc/manage_merchant_subscription") || url.contains("/functions/v1/manage_merchant_subscription")) && method == "POST" -> {
                        synchronized(lock) {
                            mutatedEndpoints.add("manage_merchant_subscription")
                            jsonResponse(req, 200, """{"ok":true}""")
                        }
                    }

                    // RPC / Edge Function: manage_license_payment
                    (url.endsWith("/rest/v1/rpc/manage_license_payment") || url.contains("/functions/v1/manage_license_payment")) && method == "POST" -> {
                        synchronized(lock) {
                            mutatedEndpoints.add("manage_license_payment")
                            jsonResponse(req, 200, """{"ok":true,"license_key":"1MONTH-MYPAY-7777","status":"SUBMITTED"}""")
                        }
                    }

                    // Edge Function: manage_merchant_user
                    (url.endsWith("/rest/v1/rpc/manage_merchant_user") || url.contains("/functions/v1/manage_merchant_user")) && method == "POST" -> {
                        synchronized(lock) {
                            val json = JSONObject(rawBody.ifBlank { "{}" })
                            val act = json.optString("p_action", json.optString("action", "LIST")).uppercase()
                            if (act != "LIST") {
                                mutatedEndpoints.add("manage_merchant_user:$act")
                            }
                            jsonResponse(req, 200, if (act == "LIST") "[]" else """{"ok":true}""")
                        }
                    }

                    // Direct REST writes to merchants / subscription_plans / referral_schemes
                    (url.contains("/rest/v1/merchants") || url.contains("/rest/v1/subscription_plans") || url.contains("/rest/v1/referral_schemes")) && method in setOf("POST", "PATCH", "DELETE") -> {
                        synchronized(lock) {
                            mutatedEndpoints.add("$method:${url.substringAfter("/rest/v1/").substringBefore("?")}")
                            jsonResponse(req, 200, "[]")
                        }
                    }

                    // Merchant users lookup (used by resolveMyMemberships)
                    url.contains("/rest/v1/merchant_users") && method == "GET" -> {
                        jsonResponse(
                            req, 200,
                            JSONArray().put(
                                JSONObject().apply {
                                    put("merchant_id", merchantId)
                                    put("auth_user_id", userId)
                                    put("role", merchantRole.uppercase())
                                    put("permissions", JSONObject())
                                    put("full_name", "Admin Owner")
                                    put("is_active", true)
                                }
                            ).toString()
                        )
                    }

                    // Merchants lookup (used by resolveMyMemberships)
                    url.contains("/rest/v1/merchants") && method == "GET" -> {
                        jsonResponse(
                            req, 200,
                            JSONArray().put(
                                JSONObject().apply {
                                    put("merchant_id", merchantId)
                                    put("store_name", "Security Test Store")
                                    put("owner_name", "Admin Owner")
                                    put("mobile_number", "9876543210")
                                    put("email", email)
                                    put("upi_vpa", "store@okaxis")
                                    put("status", "ACTIVE")
                                    put("active_plan", "Vyapar Pro")
                                    put("days_remaining", 30)
                                }
                            ).toString()
                        )
                    }

                    // Memberships lookup (legacy)
                    url.contains("/rest/v1/merchant_memberships") -> {
                        jsonResponse(
                            req, 200,
                            JSONArray().put(
                                JSONObject().apply {
                                    put("merchant_id", merchantId)
                                    put("auth_uid", userId)
                                    put("role", merchantRole.lowercase())
                                    put("is_active", true)
                                    put("merchants", JSONObject().apply {
                                        put("id", merchantId)
                                        put("store_name", "Security Test Store")
                                        put("owner_name", "Admin Owner")
                                    })
                                }
                            ).toString()
                        )
                    }

                    else -> jsonResponse(req, 200, "[]")
                }
            }
            .build()
    }

    // ==================== TEST 1: RFC 6238 CRYPTO & GUJARATI DIGITS ====================

    @Test
    fun `test1 RFC 6238 vectors, Base32 round-trip and Gujarati digit normalization`() {
        val secretBase32 = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
        assertEquals("287082", TotpCryptoEngine.generateCode(secretBase32, 59_000L))
        assertEquals("081804", TotpCryptoEngine.generateCode(secretBase32, 1_111_111_109_000L))
        assertEquals("050471", TotpCryptoEngine.generateCode(secretBase32, 1_111_111_111_000L))
        assertEquals("005924", TotpCryptoEngine.generateCode(secretBase32, 1_234_567_890_000L))
        assertEquals("279037", TotpCryptoEngine.generateCode(secretBase32, 2_000_000_000_000L))

        val generatedSecret = TotpCryptoEngine.generateBase32Secret()
        assertEquals(20, TotpCryptoEngine.decodeBase32(generatedSecret).size)
        assertEquals(generatedSecret, TotpCryptoEngine.encodeBase32(TotpCryptoEngine.decodeBase32(generatedSecret)))

        // Gujarati digits "૨૮૭૦૮૨" == "287082"
        val matched = TotpCryptoEngine.verifyCode(secretBase32, "૨૮૭ ૦૮૨", 59_000L)
        assertEquals(1L, matched)
    }

    // ==================== TEST 2: NO FALSE LOCAL AAL2 ====================

    @Test
    fun `test2 local TOTP never reports AAL2 and PosViewModel rejects local AAL2 elevation`() = runBlocking {
        var nowMs = 1_750_000_000_000L
        val offlineService = SupabaseTotpService(
            supabaseUrlProvider = { "" },
            supabaseAnonKeyProvider = { "" }
        )
        val testVault = TotpVaultStore(app, EphemeralAesGcmCipherProvider())
        val controller = TotpModuleController(
            context = app,
            cloudService = offlineService,
            vaultStore = testVault,
            clockMillis = { nowMs }
        )

        val enroll = controller.startEnrollment(
            accessToken = "",
            userKey = "uid-local-1",
            accountLabel = "local@mypay.in"
        ).getOrThrow()
        assertFalse(enroll.isCloudBacked)

        val enrollCode = TotpCryptoEngine.generateCode(enroll.secret, nowMs)
        val confirm = controller.confirmEnrollment(
            accessToken = "",
            userKey = "uid-local-1",
            verificationCode = enrollCode
        ).getOrThrow()

        // CRITICAL: Local enrollment MUST NEVER claim AAL2!
        assertFalse("Local confirm MUST NOT report isAal2=true", confirm.isAal2)
        assertEquals("aal1", confirm.aal)
        assertTrue(confirm.isLocalVerified)
        assertFalse("UI state MUST NOT display AAL2 for local TOTP", controller.uiState.value.aalStatus.isAal2)
        assertEquals("aal1", controller.uiState.value.aalStatus.currentLevel)
        assertTrue(controller.uiState.value.isLocalTotpVerified)

        // Advance time step & verify local OTP -> STILL strictly AAL1
        nowMs += 30_000L
        val nextCode = TotpCryptoEngine.generateCode(enroll.secret, nowMs)
        val verifyRes = controller.verifyCode(
            accessToken = "",
            userKey = "uid-local-1",
            inputCode = nextCode
        ).getOrThrow()
        assertFalse("Local verify MUST NOT report isAal2=true", verifyRes.isAal2)
        assertEquals("aal1", verifyRes.aal)
        assertTrue(verifyRes.isLocalVerified)

        // Main PosViewModel MUST reject local TOTP result from elevating AuthSession to AAL2
        val vm = PosViewModel(app)
        val elevated = vm.applyElevatedAal2Session(verifyRes)
        assertFalse("PosViewModel MUST reject local TOTP from elevating AAL2", elevated)
        assertFalse(vm.uiState.value.platformAdminStatus.isAal2)
        assertNull(vm.authManager.loadSavedSession())
    }

    // ==================== TEST 3: FAIL-CLOSED KEYSTORE ENCRYPTION ====================

    @Test
    fun `test3 fail-closed Keystore encryption rejects Base64 fallback and writes zero plaintext`() = runBlocking {
        // Production AndroidKeystoreCipherProvider in Robolectric JVM has no hardware AndroidKeyStore -> MUST FAIL CLOSED!
        val productionStore = TotpVaultStore(app, AndroidKeystoreCipherProvider("test_fail_closed_alias"))
        val record = LocalTotpRecord(
            userKey = "uid-fail-closed",
            factorId = "local-1",
            friendlyName = "Secure Vault",
            secret = "JBSWY3DPEHPK3PXP",
            isEnabled = true,
            isCloudBacked = false
        )

        val saveRes = productionStore.save(record)
        assertTrue("Save MUST fail closed when AndroidKeyStore is unavailable", saveRes.isFailure)
        assertTrue(saveRes.exceptionOrNull() is TotpKeystoreUnavailableException)

        // Verify ZERO bytes were written to SharedPreferences (no B64: or plaintext fallback!)
        val rawPrefs = app.getSharedPreferences(TotpVaultStore.PREFS_NAME, Context.MODE_PRIVATE).all
        assertTrue("SharedPreferences MUST remain completely empty on Keystore failure", rawPrefs.isEmpty())

        // Inject a forged legacy Base64/plaintext payload -> load() MUST reject it and return null
        val forgedB64 = "B64:" + Base64.encodeToString(
            """{"secret":"JBSWY3DPEHPK3PXP","isEnabled":true}""".toByteArray(),
            Base64.NO_WRAP
        )
        app.getSharedPreferences(TotpVaultStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("totp_vault::uid-fail-closed", forgedB64)
            .commit()

        assertNull("Legacy B64 plaintext payload MUST be rejected by fail-closed decrypt", productionStore.load("uid-fail-closed"))

        // Also verify real AES-GCM EphemeralCipherProvider encrypts ciphertext with GCM1: prefix (never plaintext)
        val gcmStore = TotpVaultStore(app, EphemeralAesGcmCipherProvider())
        assertTrue(gcmStore.save(record).isSuccess)
        val storedRaw = app.getSharedPreferences(TotpVaultStore.PREFS_NAME, Context.MODE_PRIVATE)
            .getString("totp_vault::uid-fail-closed", "").orEmpty()
        assertTrue("Stored value MUST use GCM1: encrypted envelope", storedRaw.startsWith("GCM1:"))
        assertFalse("Plaintext secret MUST NEVER appear in SharedPreferences", storedRaw.contains("JBSWY3DPEHPK3PXP"))
        assertEquals("JBSWY3DPEHPK3PXP", gcmStore.load("uid-fail-closed")?.secret)
    }

    // ==================== TEST 4: CLOUD RECOVERY CODES SERVER-SIDE VERIFICATION ====================

    @Test
    fun `test4 cloud recovery codes require AAL2 to store, verify atomically on server, and block reuse`() = runBlocking {
        val nowMs = 1_750_000_000_000L
        val server = MockSupabaseMfaServer(
            userId = "uid-cloud-rec",
            email = "merchant@mypay.in",
            fixedTimeMs = { nowMs }
        )
        val cloudService = SupabaseTotpService(
            okHttpClient = server.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )
        val controller = TotpModuleController(
            context = app,
            cloudService = cloudService,
            vaultStore = TotpVaultStore(app, EphemeralAesGcmCipherProvider()),
            clockMillis = { nowMs }
        )

        // Direct store attempt at AAL1 MUST fail closed (403) even with valid salt & 4 distinct hex hashes
        val aal1StoreRes = cloudService.storeCloudRecoveryCodes(
            accessToken = server.aal1Token,
            factorId = "fac-1",
            salt = "salt-1234567890abcdef",
            codeHashes = listOf("a".repeat(64), "b".repeat(64), "c".repeat(64), "d".repeat(64))
        )
        assertTrue("Storing recovery codes at AAL1 MUST be rejected by server", aal1StoreRes.isFailure)

        // Enroll + confirm TOTP -> elevates to AAL2 -> automatically stores 8 hashed recovery codes on server!
        val enroll = controller.startEnrollment(server.aal1Token, "uid-cloud-rec", "merchant@mypay.in").getOrThrow()
        assertTrue(enroll.isCloudBacked)
        val totpCode = TotpCryptoEngine.generateCode(enroll.secret, nowMs)
        val confirm = controller.confirmEnrollment(server.aal1Token, "uid-cloud-rec", totpCode).getOrThrow()
        assertTrue(confirm.isAal2)
        assertEquals(8, controller.uiState.value.generatedRecoveryCodes.size)
        assertEquals(8, controller.uiState.value.remainingRecoveryCodesCount)

        // Verify valid recovery code via server RPC -> succeeds, remaining drops to 7
        val firstRecovery = controller.uiState.value.generatedRecoveryCodes.first()
        val recVerify1 = controller.verifyCode(server.aal1Token, "uid-cloud-rec", firstRecovery)
        assertTrue("Valid cloud recovery code MUST succeed via server RPC", recVerify1.isSuccess)
        assertTrue(recVerify1.getOrThrow().isServerVerifiedRecovery)
        assertEquals(7, recVerify1.getOrThrow().remainingRecoveryCodes)
        assertEquals(7, controller.uiState.value.remainingRecoveryCodesCount)

        // Replay same recovery code -> server rejects (403) and controller NEVER falls back locally
        val recReplay = controller.verifyCode(server.aal1Token, "uid-cloud-rec", firstRecovery)
        assertTrue("Replayed cloud recovery code MUST fail closed", recReplay.isFailure)
        assertEquals(7, controller.uiState.value.remainingRecoveryCodesCount)
    }

    // ==================== TEST 5: MAIN AUTH MANAGER AAL2 + SUPER ADMIN + SENSITIVE API ====================

    @Test
    fun `test5 super admin login enforces AAL2, elevates main AuthManager, and gates sensitive APIs`() {
        val nowMs = 1_750_000_000_000L
        val server = MockSupabaseMfaServer(
            userId = "uid-super-admin",
            email = "superadmin@mypay.in",
            isPlatformAdmin = true,
            adminRole = "super_admin",
            fixedTimeMs = { nowMs }
        )

        val vm = PosViewModel(app)
        vm.authManager = SupabaseAuthManager(
            context = app,
            okHttpClient = server.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )
        vm.supabaseSyncManager = SupabaseSyncManager(
            context = app,
            repository = vm.repository,
            scope = kotlinx.coroutines.CoroutineScope(Dispatchers.Unconfined),
            accessTokenProvider = { vm.uiState.value.authSession?.accessToken.orEmpty() },
            authUidProvider = { vm.uiState.value.authSession?.authUid.orEmpty() },
            okHttpClient = server.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )
        val cloudTotpService = SupabaseTotpService(
            okHttpClient = server.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )
        vm.totpController = TotpModuleController(
            context = app,
            cloudService = cloudTotpService,
            vaultStore = TotpVaultStore(app, EphemeralAesGcmCipherProvider()),
            clockMillis = { nowMs }
        )

        // 1. Super Admin logs in at AAL1 (password only)
        vm.signInWithSupabase("superadmin@mypay.in", "StrongPass#2026")
        waitUntil { vm.uiState.value.isAuthenticated && vm.uiState.value.platformAdminStatus.isPlatformAdmin }

        assertTrue(vm.uiState.value.isAuthenticated)
        assertEquals("aal1", vm.uiState.value.authSession?.aal)
        assertTrue(vm.uiState.value.platformAdminStatus.isPlatformAdmin)
        assertFalse("Super Admin MUST NOT be logged into admin console at AAL1", vm.uiState.value.isAdminLoggedIn)

        // 2. Super Admin entry attempts at AAL1 MUST BE STRICTLY BLOCKED
        assertFalse("openAdminConsoleIfVerified MUST return false at AAL1", vm.openAdminConsoleIfVerified())
        assertNotEquals(AppScreen.SUPER_ADMIN, vm.uiState.value.currentScreen)
        assertTrue("AAL2 verification dialog MUST open on blocked entry", vm.uiState.value.isAdminPinDialogOpen)

        vm.navigateTo(AppScreen.SUPER_ADMIN)
        assertNotEquals("navigateTo(SUPER_ADMIN) MUST be blocked at AAL1", AppScreen.SUPER_ADMIN, vm.uiState.value.currentScreen)

        // 3. Server-side Sensitive API Authorization MUST reject AAL1 Super Admin call (403)
        val deniedApi = runBlocking(Dispatchers.IO) { vm.authorizeSensitiveApiAction("platform_admin_generate_key") }
        assertTrue("Server RPC MUST reject platform_admin action at AAL1", deniedApi.isFailure)

        // 4. Super Admin enrolls & verifies TOTP -> receives real server AAL2 JWT -> elevates main AuthManager!
        val verified = runBlocking(Dispatchers.IO) {
            val enroll = vm.totpController.startEnrollment(server.aal1Token, "uid-super-admin", "superadmin@mypay.in").getOrThrow()
            val validCode = TotpCryptoEngine.generateCode(enroll.secret, nowMs)
            vm.totpController.confirmEnrollment(server.aal1Token, "uid-super-admin", validCode).getOrThrow()
        }
        assertTrue(verified.isAal2)

        val elevatedOk = vm.applyElevatedAal2Session(verified)
        waitUntil { vm.uiState.value.platformAdminStatus.isAal2 }
        assertTrue("applyElevatedAal2Session MUST succeed with genuine AAL2 JWT", elevatedOk)
        assertEquals("aal2", vm.authManager.loadSavedSession()?.aal)
        assertTrue("Main AuthManager session MUST now be AAL2", vm.authManager.loadSavedSession()?.isAal2 == true)
        assertTrue("PosViewModel authSession MUST now be AAL2", vm.uiState.value.authSession?.isAal2 == true)

        // 5. Now Super Admin console entry succeeds & Sensitive Server API succeeds!
        assertTrue("openAdminConsoleIfVerified MUST succeed after AAL2", vm.openAdminConsoleIfVerified())
        assertEquals(AppScreen.SUPER_ADMIN, vm.uiState.value.currentScreen)
        assertTrue(vm.uiState.value.isAdminLoggedIn)

        val allowedAdminApi = runBlocking(Dispatchers.IO) { vm.authorizeSensitiveApiAction("platform_admin_generate_key") }
        assertTrue("Server RPC MUST authorize platform_admin action at AAL2", allowedAdminApi.getOrDefault(false))
        val allowedUpiApi = runBlocking(Dispatchers.IO) { vm.authorizeSensitiveApiAction("upi_change") }
        assertTrue("Server RPC MUST authorize merchant upi_change at AAL2", allowedUpiApi.getOrDefault(false))
        vm.supabaseSyncManager.stopRealtimeSync()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    // ==================== TEST 6: LOGOUT & SESSION EXPIRY 2FA STATE RESET ====================

    @Test
    fun `test6 logout and session expiry immediately reset TOTP controller state and Super Admin AAL2`() {
        var nowMs = 1_750_000_000_000L
        val server = MockSupabaseMfaServer(
            userId = "uid-reset-user",
            email = "admin@mypay.in",
            isPlatformAdmin = true,
            fixedTimeMs = { nowMs }
        )

        val vm = PosViewModel(app)
        vm.authManager = SupabaseAuthManager(
            context = app,
            okHttpClient = server.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )
        vm.supabaseSyncManager = SupabaseSyncManager(
            context = app,
            repository = vm.repository,
            scope = kotlinx.coroutines.CoroutineScope(Dispatchers.Unconfined),
            accessTokenProvider = { vm.uiState.value.authSession?.accessToken.orEmpty() },
            authUidProvider = { vm.uiState.value.authSession?.authUid.orEmpty() },
            okHttpClient = server.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )
        vm.totpController = TotpModuleController(
            context = app,
            cloudService = SupabaseTotpService(
                okHttpClient = server.client,
                supabaseUrlProvider = { "https://mock.supabase.co" },
                supabaseAnonKeyProvider = { "mock-anon-key" }
            ),
            vaultStore = TotpVaultStore(app, EphemeralAesGcmCipherProvider()),
            clockMillis = { nowMs }
        )

        // Sign in + elevate to AAL2
        vm.signInWithSupabase("admin@mypay.in", "StrongPass#2026")
        waitUntil { vm.uiState.value.isAuthenticated && vm.uiState.value.platformAdminStatus.isPlatformAdmin }
        val enroll = runBlocking(Dispatchers.IO) {
            vm.totpController.startEnrollment(server.aal1Token, "uid-reset-user", "admin@mypay.in").getOrThrow()
        }
        val verified = runBlocking(Dispatchers.IO) {
            vm.totpController.confirmEnrollment(
                server.aal1Token,
                "uid-reset-user",
                TotpCryptoEngine.generateCode(enroll.secret, nowMs)
            ).getOrThrow()
        }
        assertTrue(vm.applyElevatedAal2Session(verified))
        waitUntil { vm.uiState.value.platformAdminStatus.isAal2 }
        assertTrue(vm.openAdminConsoleIfVerified())
        assertTrue(vm.totpController.uiState.value.aalStatus.isAal2)
        assertTrue(vm.uiState.value.isAdminLoggedIn)

        // A. Trigger Session Expiry -> MUST wipe 2FA, AAL2, and Admin state immediately!
        vm.triggerSessionExpiredForTest("JWT expired")
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertFalse("Session expiry MUST clear isAuthenticated", vm.uiState.value.isAuthenticated)
        assertNull("Session expiry MUST clear authSession", vm.uiState.value.authSession)
        assertFalse("Session expiry MUST clear isAdminLoggedIn", vm.uiState.value.isAdminLoggedIn)
        assertFalse("Session expiry MUST clear platformAdminStatus.isAal2", vm.uiState.value.platformAdminStatus.isAal2)
        assertFalse("Session expiry MUST reset totpController AAL2", vm.totpController.uiState.value.aalStatus.isAal2)
        assertFalse("Session expiry MUST reset totpController isEnabled", vm.totpController.uiState.value.isEnabled)
        assertTrue("Session expiry MUST wipe recovery codes from memory", vm.totpController.uiState.value.generatedRecoveryCodes.isEmpty())
        assertEquals(AppScreen.AUTH_REGISTRATION, vm.uiState.value.currentScreen)

        // B. Re-login + elevate again -> call full logout() -> MUST wipe 2FA, AAL2, and AuthManager
        vm.signInWithSupabase("admin@mypay.in", "StrongPass#2026")
        waitUntil { vm.uiState.value.isAuthenticated }
        nowMs += 30_000L
        val verifyStep2 = runBlocking(Dispatchers.IO) {
            vm.totpController.refreshStatus(server.aal1Token, "uid-reset-user")
            vm.totpController.verifyCode(
                accessToken = server.aal1Token,
                userKey = "uid-reset-user",
                inputCode = TotpCryptoEngine.generateCode(enroll.secret, nowMs)
            ).getOrThrow()
        }
        assertTrue(verifyStep2.isAal2)
        assertTrue(vm.applyElevatedAal2Session(verifyStep2))
        waitUntil { vm.uiState.value.authSession?.isAal2 == true }
        assertTrue(vm.totpController.uiState.value.aalStatus.isAal2)

        vm.logout(clearQuickUnlock = true)
        waitUntil { !vm.uiState.value.isAuthenticated && !vm.uiState.value.isLoggingOut }
        assertFalse("Logout MUST clear isAuthenticated", vm.uiState.value.isAuthenticated)
        assertFalse("Logout MUST clear isAdminLoggedIn", vm.uiState.value.isAdminLoggedIn)
        assertFalse("Logout MUST reset totpController AAL2", vm.totpController.uiState.value.aalStatus.isAal2)
        assertFalse("Logout MUST reset totpController isEnabled", vm.totpController.uiState.value.isEnabled)
        assertNull("Logout MUST clear AuthManager saved session", vm.authManager.loadSavedSession())
        assertEquals(AppScreen.AUTH_REGISTRATION, vm.uiState.value.currentScreen)
        vm.supabaseSyncManager.stopRealtimeSync()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    // ==================== TEST 7: CONCURRENT OTP & RECOVERY CODE REPLAY ATTACKS ====================

    @Test
    fun `test7 concurrent 10-way OTP and recovery code verification permits strictly one winner`() = runBlocking {
        var nowMs = 1_750_000_000_000L
        val server = MockSupabaseMfaServer(
            userId = "uid-race-test",
            email = "race@mypay.in",
            fixedTimeMs = { nowMs }
        )
        val cloudService = SupabaseTotpService(
            okHttpClient = server.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )
        val controller = TotpModuleController(
            context = app,
            cloudService = cloudService,
            vaultStore = TotpVaultStore(app, EphemeralAesGcmCipherProvider()),
            clockMillis = { nowMs }
        )

        // Enroll + confirm initial TOTP
        val enroll = controller.startEnrollment(server.aal1Token, "uid-race-test", "race@mypay.in").getOrThrow()
        val initialCode = TotpCryptoEngine.generateCode(enroll.secret, nowMs)
        assertTrue(controller.confirmEnrollment(server.aal1Token, "uid-race-test", initialCode).isSuccess)
        val recoveryCode = controller.uiState.value.generatedRecoveryCodes.first()

        // 1. 10-way concurrent TOTP replay attack for the exact same 30s window OTP
        nowMs += 30_000L
        val targetOtp = TotpCryptoEngine.generateCode(enroll.secret, nowMs)
        val otpResults = (1..10).map {
            async(Dispatchers.Default) {
                controller.verifyCode(server.aal1Token, "uid-race-test", targetOtp)
            }
        }.awaitAll()

        val otpSuccesses = otpResults.count { it.isSuccess }
        val otpFailures = otpResults.count { it.isFailure }
        assertEquals("Exactly ONE concurrent OTP request may succeed (anti-replay)", 1, otpSuccesses)
        assertEquals("All 9 duplicate concurrent OTP requests MUST fail", 9, otpFailures)

        // 2. 10-way concurrent Recovery Code replay attack against server-side RPC
        val recResults = (1..10).map {
            async(Dispatchers.Default) {
                controller.verifyCode(server.aal1Token, "uid-race-test", recoveryCode)
            }
        }.awaitAll()

        val recSuccesses = recResults.count { it.isSuccess }
        val recFailures = recResults.count { it.isFailure }
        assertEquals("Exactly ONE concurrent Recovery Code request may succeed", 1, recSuccesses)
        assertEquals("All 9 duplicate concurrent Recovery Code requests MUST fail", 9, recFailures)
        assertEquals(7, controller.uiState.value.remainingRecoveryCodesCount)

        // 3. Also test 10-way concurrent LOCAL TOTP replay attack (Mutex serialization)
        var localNowMs = 1_760_000_000_000L
        val localController = TotpModuleController(
            context = app,
            cloudService = SupabaseTotpService(supabaseUrlProvider = { "" }, supabaseAnonKeyProvider = { "" }),
            vaultStore = TotpVaultStore(app, EphemeralAesGcmCipherProvider()),
            clockMillis = { localNowMs }
        )
        val localEnroll = localController.startEnrollment("", "uid-local-race", "local@race.test").getOrThrow()
        assertTrue(
            localController.confirmEnrollment(
                "",
                "uid-local-race",
                TotpCryptoEngine.generateCode(localEnroll.secret, localNowMs)
            ).isSuccess
        )
        localNowMs += 30_000L
        val localOtp = TotpCryptoEngine.generateCode(localEnroll.secret, localNowMs)
        val localRace = (1..10).map {
            async(Dispatchers.Default) {
                localController.verifyCode("", "uid-local-race", localOtp)
            }
        }.awaitAll()
        assertEquals("Exactly ONE concurrent local OTP verification may succeed", 1, localRace.count { it.isSuccess })
        assertEquals(9, localRace.count { it.isFailure })
    }

    // ==================== TEST 8: MULTI-DEVICE MFA VERIFICATION ====================

    @Test
    fun `test8 multi-device MFA restores cloud factor on Device B, elevates AuthManager to AAL2, and syncs recovery codes`() {
        var nowMs = 1_750_000_000_000L
        val sharedServer = MockSupabaseMfaServer(
            userId = "uid-multidevice",
            email = "owner@mypay.in",
            isPlatformAdmin = false,
            fixedTimeMs = { nowMs }
        )
        val sharedCloudService = SupabaseTotpService(
            okHttpClient = sharedServer.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )

        // --- DEVICE A: Enroll Cloud TOTP & generate 8 server-side recovery codes ---
        val deviceAController = TotpModuleController(
            context = app,
            cloudService = sharedCloudService,
            vaultStore = TotpVaultStore(app, EphemeralAesGcmCipherProvider()),
            clockMillis = { nowMs }
        )
        val enrollA = runBlocking(Dispatchers.IO) {
            deviceAController.startEnrollment(
                accessToken = sharedServer.aal1Token,
                userKey = "uid-multidevice",
                accountLabel = "owner@mypay.in",
                friendlyName = "Device A Authenticator"
            ).getOrThrow()
        }
        val confirmA = runBlocking(Dispatchers.IO) {
            deviceAController.confirmEnrollment(
                accessToken = sharedServer.aal1Token,
                userKey = "uid-multidevice",
                verificationCode = TotpCryptoEngine.generateCode(enrollA.secret, nowMs)
            ).getOrThrow()
        }
        assertTrue(confirmA.isAal2)
        val sharedRecoveryCodes = deviceAController.uiState.value.generatedRecoveryCodes
        assertEquals(8, sharedRecoveryCodes.size)

        // --- WIPE LOCAL STORAGE (Simulate Brand-New Clean Device B) ---
        app.getSharedPreferences(TotpVaultStore.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_auth_session_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val deviceBVm = PosViewModel(app)
        deviceBVm.authManager = SupabaseAuthManager(
            context = app,
            okHttpClient = sharedServer.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )
        deviceBVm.supabaseSyncManager = SupabaseSyncManager(
            context = app,
            repository = deviceBVm.repository,
            scope = kotlinx.coroutines.CoroutineScope(Dispatchers.Unconfined),
            accessTokenProvider = { deviceBVm.uiState.value.authSession?.accessToken.orEmpty() },
            authUidProvider = { deviceBVm.uiState.value.authSession?.authUid.orEmpty() },
            okHttpClient = sharedServer.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )
        deviceBVm.totpController = TotpModuleController(
            context = app,
            cloudService = sharedCloudService,
            vaultStore = TotpVaultStore(app, EphemeralAesGcmCipherProvider()),
            clockMillis = { nowMs }
        )

        // Device B logs in with email/password -> starts at AAL1
        deviceBVm.signInWithSupabase("owner@mypay.in", "OwnerPass#2026")
        waitUntil { deviceBVm.uiState.value.isAuthenticated }
        assertEquals("aal1", deviceBVm.uiState.value.authSession?.aal)

        // Device B refreshes MFA status from cloud -> automatically detects Device A's enrolled TOTP factor & 8 recovery codes!
        runBlocking(Dispatchers.IO) {
            deviceBVm.totpController.refreshStatus(sharedServer.aal1Token, "uid-multidevice")
        }
        val stateB = deviceBVm.totpController.uiState.value
        assertTrue("Device B MUST detect cloud MFA enabled", stateB.isEnabled)
        assertTrue("Device B MUST see cloud-backed factor", stateB.isCloudBacked)
        assertEquals("aal1", stateB.aalStatus.currentLevel)
        assertEquals("aal2", stateB.aalStatus.nextLevel)
        assertEquals(8, stateB.remainingRecoveryCodesCount)

        // Sensitive merchant action on Device B at AAL1 MUST be blocked by server (because MFA is enrolled!)
        assertTrue(
            "Sensitive UPI change MUST require AAL2 on Device B when MFA is enrolled",
            runBlocking(Dispatchers.IO) { deviceBVm.authorizeSensitiveApiAction("upi_change") }.isFailure
        )

        // Device B enters valid 6-digit TOTP code from authenticator -> elevates main AuthManager to AAL2!
        nowMs += 30_000L
        val totpOnB = TotpCryptoEngine.generateCode(enrollA.secret, nowMs)
        val verifyB = runBlocking(Dispatchers.IO) {
            deviceBVm.totpController.verifyCode(sharedServer.aal1Token, "uid-multidevice", totpOnB).getOrThrow()
        }
        assertTrue(verifyB.isAal2)
        assertTrue(deviceBVm.applyElevatedAal2Session(verifyB))
        waitUntil { deviceBVm.uiState.value.authSession?.isAal2 == true }
        assertTrue("Device B main AuthManager MUST persist AAL2 session", deviceBVm.authManager.loadSavedSession()?.isAal2 == true)
        assertTrue(
            "Sensitive UPI change MUST succeed on Device B after AAL2",
            runBlocking(Dispatchers.IO) { deviceBVm.authorizeSensitiveApiAction("upi_change") }.getOrDefault(false)
        )

        // Device B consumes recovery code #1 -> remaining count becomes 7 globally
        val usedCode = sharedRecoveryCodes[0]
        val recB = runBlocking(Dispatchers.IO) {
            deviceBVm.totpController.verifyCode(sharedServer.aal2Token, "uid-multidevice", usedCode).getOrThrow()
        }
        assertTrue(recB.isServerVerifiedRecovery)
        assertEquals(7, recB.remainingRecoveryCodes)

        // Device A refreshes & tries to reuse the exact same recovery code -> BLOCKED globally by server!
        runBlocking(Dispatchers.IO) {
            deviceAController.refreshStatus(sharedServer.aal2Token, "uid-multidevice")
        }
        assertEquals("Device A MUST see synced remaining count = 7", 7, deviceAController.uiState.value.remainingRecoveryCodesCount)
        val replayOnA = runBlocking(Dispatchers.IO) {
            deviceAController.verifyCode(sharedServer.aal2Token, "uid-multidevice", usedCode)
        }
        assertTrue("Device A MUST NOT be able to reuse recovery code consumed on Device B", replayOnA.isFailure)
        deviceBVm.supabaseSyncManager.stopRealtimeSync()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    // ==================== TEST 9: SUPER ADMIN ROLE DISTINCTION, ALLOWLIST & RPC ENFORCEMENT ====================

    @Test
    fun `test9 super admin role distinction, strict action allowlist, and server RPC enforcement on admin mutations`() {
        val nowMs = 1_750_000_000_000L

        fun buildVmForRole(userId: String, email: String, role: String): Pair<PosViewModel, MockSupabaseMfaServer> {
            app.getSharedPreferences(TotpVaultStore.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
            app.getSharedPreferences("mypay_auth_session_prefs", Context.MODE_PRIVATE).edit().clear().commit()
            app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()

            val srv = MockSupabaseMfaServer(
                userId = userId,
                email = email,
                isPlatformAdmin = true,
                adminRole = role,
                fixedTimeMs = { nowMs }
            )
            val vm = PosViewModel(app)
            vm.authManager = SupabaseAuthManager(
                context = app,
                okHttpClient = srv.client,
                supabaseUrlProvider = { "https://mock.supabase.co" },
                supabaseAnonKeyProvider = { "mock-anon-key" }
            )
            vm.supabaseSyncManager = SupabaseSyncManager(
                context = app,
                repository = vm.repository,
                scope = kotlinx.coroutines.CoroutineScope(Dispatchers.Unconfined),
                accessTokenProvider = { vm.uiState.value.authSession?.accessToken.orEmpty() },
                authUidProvider = { vm.uiState.value.authSession?.authUid.orEmpty() },
                okHttpClient = srv.client,
                supabaseUrlProvider = { "https://mock.supabase.co" },
                supabaseAnonKeyProvider = { "mock-anon-key" }
            )
            vm.totpController = TotpModuleController(
                context = app,
                cloudService = SupabaseTotpService(
                    okHttpClient = srv.client,
                    supabaseUrlProvider = { "https://mock.supabase.co" },
                    supabaseAnonKeyProvider = { "mock-anon-key" }
                ),
                vaultStore = TotpVaultStore(app, EphemeralAesGcmCipherProvider()),
                clockMillis = { nowMs }
            )
            vm.signInWithSupabase(email, "StrongPass#2026")
            waitUntil { vm.uiState.value.isAuthenticated && vm.uiState.value.platformAdminStatus.isPlatformAdmin }
            val verified = runBlocking(Dispatchers.IO) {
                val enroll = vm.totpController.startEnrollment(srv.aal1Token, userId, email).getOrThrow()
                vm.totpController.confirmEnrollment(
                    srv.aal1Token,
                    userId,
                    TotpCryptoEngine.generateCode(enroll.secret, nowMs)
                ).getOrThrow()
            }
            assertTrue(vm.applyElevatedAal2Session(verified))
            waitUntil { vm.uiState.value.authSession?.isAal2 == true && vm.uiState.value.platformAdminStatus.isAal2 }
            return vm to srv
        }

        // 1. SUPPORT role at AAL2 MUST NOT open Admin Console or authorize platform_admin actions!
        val (supportVm, supportSrv) = buildVmForRole("uid-support", "support@mypay.in", "SUPPORT")
        assertFalse("SUPPORT role MUST NOT enter Admin Console even at AAL2", supportVm.openAdminConsoleIfVerified())
        assertTrue(
            "SUPPORT role MUST be denied platform_admin_generate_key on server",
            runBlocking(Dispatchers.IO) {
                supportVm.authorizeSensitiveApiAction(SensitiveActionAllowlist.PLATFORM_ADMIN_GENERATE_KEY)
            }.isFailure
        )
        supportVm.supabaseSyncManager.stopRealtimeSync()

        // 2. ADMIN role at AAL2 -> allowed standard admin action, DENIED SUPER_ADMIN-exclusive destructive actions!
        val (adminVm, adminSrv) = buildVmForRole("uid-admin", "admin-role@mypay.in", "ADMIN")
        waitUntil { adminVm.uiState.value.platformAdminStatus.isAal2 }
        assertTrue("ADMIN role at AAL2 can enter Admin Console", adminVm.openAdminConsoleIfVerified())
        assertTrue(
            "ADMIN role at AAL2 allowed platform_admin_generate_key",
            runBlocking(Dispatchers.IO) {
                adminVm.authorizeSensitiveApiAction(SensitiveActionAllowlist.PLATFORM_ADMIN_GENERATE_KEY)
            }.getOrDefault(false)
        )
        assertTrue(
            "ADMIN role MUST be denied SUPER_ADMIN-exclusive delete_merchant",
            runBlocking(Dispatchers.IO) {
                adminVm.authorizeSensitiveApiAction(SensitiveActionAllowlist.PLATFORM_ADMIN_DELETE_MERCHANT)
            }.isFailure
        )
        assertTrue(
            "ADMIN role MUST be denied SUPER_ADMIN-exclusive update_sbi",
            runBlocking(Dispatchers.IO) {
                adminVm.authorizeSensitiveApiAction(SensitiveActionAllowlist.PLATFORM_ADMIN_UPDATE_SBI)
            }.isFailure
        )
        // Client mutation guard MUST also reject ADMIN calling adminUpdateSbi (no SBI change!)
        val beforeSbi = adminVm.uiState.value.sbiAccount
        adminVm.adminUpdateSbi("999988887777", "SBIN0009999", "Hack Branch")
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals("ADMIN role MUST NOT mutate SBI account", beforeSbi, adminVm.uiState.value.sbiAccount)
        adminVm.supabaseSyncManager.stopRealtimeSync()

        // 3. SUPER_ADMIN at AAL2 -> allowed exclusive actions, real mutation triggers server RPC, wildcard spoof DENIED!
        val (superVm, superSrv) = buildVmForRole("uid-super-only", "super@mypay.in", "SUPER_ADMIN")
        waitUntil { superVm.uiState.value.platformAdminStatus.isAal2 }
        assertTrue(superVm.openAdminConsoleIfVerified())

        // Wildcard spoofing MUST be rejected (strict allowlist, no LIKE 'platform_admin_%')
        assertTrue(
            "Unlisted wildcard action MUST be rejected even for SUPER_ADMIN at AAL2",
            runBlocking(Dispatchers.IO) {
                superVm.authorizeSensitiveApiAction("platform_admin_hack_anything")
            }.isFailure
        )
        assertTrue(
            "Unlisted MFA wildcard action MUST be rejected",
            runBlocking(Dispatchers.IO) {
                superVm.authorizeSensitiveApiAction("mfa_bypass_all")
            }.isFailure
        )

        // Calling real adminUpdateSbi mutation MUST hit server authorize_sensitive_api_action("platform_admin_update_sbi")
        superSrv.authorizedRpcCalls.clear()
        superVm.adminUpdateSbi("40911223344", "SBIN0001234", "Ahmedabad Main")
        waitUntil { superVm.uiState.value.sbiAccount == "40911223344" }
        assertTrue(
            "adminUpdateSbi MUST invoke server authorize_sensitive_api_action RPC",
            superSrv.authorizedRpcCalls.contains(SensitiveActionAllowlist.PLATFORM_ADMIN_UPDATE_SBI)
        )
        superVm.supabaseSyncManager.stopRealtimeSync()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    // ==================== TEST 10: MFA FACTOR OWNERSHIP, HASH VALIDATION & DUPLICATE PROTECTION ====================

    @Test
    fun `test10 MFA management ownership check, recovery factor ownership, hash validation, and duplicate rejection`() = runBlocking {
        val nowMs = 1_750_000_000_000L
        val server = MockSupabaseMfaServer(
            userId = "uid-owner-check",
            email = "owner-mfa@mypay.in",
            fixedTimeMs = { nowMs }
        )
        val cloudService = SupabaseTotpService(
            okHttpClient = server.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )
        val controller = TotpModuleController(
            context = app,
            cloudService = cloudService,
            vaultStore = TotpVaultStore(app, EphemeralAesGcmCipherProvider()),
            clockMillis = { nowMs }
        )

        // Enroll & confirm valid TOTP factor (now enrolledFactorId = "fac-cloud-uid-owner-check")
        val enroll = controller.startEnrollment(server.aal1Token, "uid-owner-check", "owner-mfa@mypay.in").getOrThrow()
        val confirm = controller.confirmEnrollment(
            server.aal1Token,
            "uid-owner-check",
            TotpCryptoEngine.generateCode(enroll.secret, nowMs)
        ).getOrThrow()
        assertTrue(confirm.isAal2)
        val validSalt = "0123456789abcdef0123456789abcdef"
        val validHashes = listOf("a".repeat(64), "b".repeat(64), "c".repeat(64), "d".repeat(64))

        // 1. Recovery Factor ID Ownership Verification -> foreign factor_id MUST be rejected by server (403)
        val foreignStore = cloudService.storeCloudRecoveryCodes(
            accessToken = server.aal2Token,
            factorId = "fac-foreign-victim-999",
            salt = validSalt,
            codeHashes = validHashes
        )
        assertTrue("Storing recovery codes for foreign factor_id MUST fail", foreignStore.isFailure)

        // 2. Hash Validation & Duplicate Protection (short salt, < 4 codes, non-hex hash, duplicate hashes)
        assertTrue(
            "Short salt (< 16 chars) MUST be rejected",
            cloudService.storeCloudRecoveryCodes(server.aal2Token, enroll.factorId, "short-salt", validHashes).isFailure
        )
        assertTrue(
            "Batch with fewer than 4 hashes MUST be rejected",
            cloudService.storeCloudRecoveryCodes(server.aal2Token, enroll.factorId, validSalt, validHashes.take(3)).isFailure
        )
        assertTrue(
            "Invalid non-hex / short hash MUST be rejected",
            cloudService.storeCloudRecoveryCodes(
                server.aal2Token, enroll.factorId, validSalt,
                listOf("z".repeat(64), "b".repeat(64), "c".repeat(64), "d".repeat(64))
            ).isFailure
        )
        assertTrue(
            "Duplicate hashes in same batch MUST be rejected",
            cloudService.storeCloudRecoveryCodes(
                server.aal2Token, enroll.factorId, validSalt,
                listOf("a".repeat(64), "a".repeat(64), "c".repeat(64), "d".repeat(64))
            ).isFailure
        )
        assertTrue(
            "Valid owned factor + 4 unique 64-hex hashes + 32-char salt MUST succeed",
            cloudService.storeCloudRecoveryCodes(server.aal2Token, enroll.factorId, validSalt, validHashes).isSuccess
        )

        // 3. MFA Management Ownership Check: mfa_unenroll & mfa_recovery_reset require owned verified factor_id + AAL2
        assertTrue(
            "mfa_unenroll with blank factorId MUST fail",
            cloudService.authorizeSensitiveAction(server.aal2Token, SensitiveActionAllowlist.MFA_UNENROLL, factorId = "").isFailure
        )
        assertTrue(
            "mfa_unenroll with foreign factorId MUST fail (403)",
            cloudService.authorizeSensitiveAction(server.aal2Token, SensitiveActionAllowlist.MFA_UNENROLL, factorId = "fac-other-user").isFailure
        )
        assertTrue(
            "mfa_recovery_reset with foreign factorId MUST fail (403)",
            cloudService.authorizeSensitiveAction(server.aal2Token, SensitiveActionAllowlist.MFA_RECOVERY_RESET, factorId = "fac-other-user").isFailure
        )
        assertTrue(
            "mfa_unenroll at AAL1 even with owned factor MUST fail (403)",
            cloudService.authorizeSensitiveAction(server.aal1Token, SensitiveActionAllowlist.MFA_UNENROLL, factorId = enroll.factorId).isFailure
        )
        assertTrue(
            "mfa_unenroll at AAL2 with owned verified factor MUST succeed",
            cloudService.authorizeSensitiveAction(server.aal2Token, SensitiveActionAllowlist.MFA_UNENROLL, factorId = enroll.factorId).isSuccess
        )

        // 4. TotpModuleController.disableTotp MUST fail closed at AAL1 and succeed only at AAL2!
        val disableAal1 = controller.disableTotp(server.aal1Token, "uid-owner-check")
        assertTrue("disableTotp MUST be blocked fail-closed at AAL1", disableAal1.isFailure)
        assertTrue("Factor MUST remain enabled after blocked AAL1 unenroll", server.factorVerified)

        val disableAal2 = controller.disableTotp(server.aal2Token, "uid-owner-check")
        assertTrue("disableTotp MUST succeed at AAL2 with owned factor", disableAal2.isSuccess)
        assertFalse("Factor MUST be unenrolled after AAL2 authorization", server.factorVerified)
    }

    // ==================== TEST 11: MERCHANT SENSITIVE ACTION COVERAGE & SQL SECURITY AUDIT ====================

    @Test
    fun `test11 full merchant owner sensitive action coverage and SQL migration security policy audit`() {
        val nowMs = 1_750_000_000_000L

        // A. Non-OWNER (MANAGER) MUST be denied ALL 10 merchant sensitive actions!
        val managerServer = MockSupabaseMfaServer(
            userId = "uid-manager",
            email = "manager@mypay.in",
            merchantRole = "MANAGER",
            fixedTimeMs = { nowMs }
        )
        val managerService = SupabaseTotpService(
            okHttpClient = managerServer.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )
        assertEquals(
            "Allowlist MUST contain all 10 merchant sensitive actions",
            10,
            SensitiveActionAllowlist.merchantSensitiveActions.size
        )
        runBlocking(Dispatchers.IO) {
            SensitiveActionAllowlist.merchantSensitiveActions.forEach { action ->
                val res = managerService.authorizeSensitiveAction(managerServer.aal2Token, action, "MER-SEC-01")
                assertTrue("MANAGER MUST be denied merchant action '$action'", res.isFailure)
            }
        }

        // B. Merchant OWNER with Cloud MFA enrolled -> ALL 10 denied at AAL1, ALL 10 authorized at AAL2!
        val ownerServer = MockSupabaseMfaServer(
            userId = "uid-merchant-owner",
            email = "owner-all@mypay.in",
            merchantRole = "OWNER",
            fixedTimeMs = { nowMs }
        )
        val ownerService = SupabaseTotpService(
            okHttpClient = ownerServer.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )
        val vm = PosViewModel(app)
        vm.authManager = SupabaseAuthManager(
            context = app,
            okHttpClient = ownerServer.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )
        vm.supabaseSyncManager = SupabaseSyncManager(
            context = app,
            repository = vm.repository,
            scope = kotlinx.coroutines.CoroutineScope(Dispatchers.Unconfined),
            accessTokenProvider = { vm.uiState.value.authSession?.accessToken.orEmpty() },
            authUidProvider = { vm.uiState.value.authSession?.authUid.orEmpty() },
            okHttpClient = ownerServer.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )
        vm.totpController = TotpModuleController(
            context = app,
            cloudService = ownerService,
            vaultStore = TotpVaultStore(app, EphemeralAesGcmCipherProvider()),
            clockMillis = { nowMs }
        )
        vm.signInWithSupabase("owner-all@mypay.in", "OwnerPass#2026")
        waitUntil { vm.uiState.value.isAuthenticated }

        // Enroll cloud MFA on server (now factorVerified = true, while vm session is still AAL1!)
        val verifiedOwner = runBlocking(Dispatchers.IO) {
            val enroll = vm.totpController.startEnrollment(ownerServer.aal1Token, "uid-merchant-owner", "owner-all@mypay.in").getOrThrow()
            vm.totpController.confirmEnrollment(
                ownerServer.aal1Token,
                "uid-merchant-owner",
                TotpCryptoEngine.generateCode(enroll.secret, nowMs)
            ).getOrThrow()
        }

        // At AAL1 with MFA enrolled: ALL 10 server actions denied + client UPI/PIN mutations blocked!
        runBlocking(Dispatchers.IO) {
            SensitiveActionAllowlist.merchantSensitiveActions.forEach { action ->
                val res = ownerService.authorizeSensitiveAction(ownerServer.aal1Token, action, "MER-SEC-01")
                assertTrue("OWNER at AAL1 with MFA enrolled MUST be denied '$action'", res.isFailure)
            }
        }
        val upiBlocked = vm.updateUpiWithSecurity("new@okaxis", "new@okaxis", "1234", "0000")
        assertFalse("updateUpiWithSecurity MUST fail closed at AAL1 when cloud MFA is enrolled", upiBlocked.first)
        val pinBlocked = vm.updateMerchantSecurityPin("1234", "5678", "5678")
        assertFalse("updateMerchantSecurityPin MUST fail closed at AAL1 when cloud MFA is enrolled", pinBlocked.first)

        // Elevate OWNER to AAL2 -> ALL 10 merchant sensitive actions MUST succeed!
        assertTrue(vm.applyElevatedAal2Session(verifiedOwner))
        waitUntil { vm.uiState.value.authSession?.isAal2 == true }
        runBlocking(Dispatchers.IO) {
            SensitiveActionAllowlist.merchantSensitiveActions.forEach { action ->
                val res = vm.authorizeSensitiveApiAction(action, "MER-SEC-01")
                assertTrue("OWNER at AAL2 MUST be authorized for '$action'", res.getOrDefault(false))
            }
        }

        // C. Static Security Audit of SQL Migration (Permissions REVOKE, Constraints, Strict Allowlist, Ownership)
        val migrationFile = listOf(
            File("../supabase/migrations/20261120_totp_recovery_and_aal2_security.sql"),
            File("supabase/migrations/20261120_totp_recovery_and_aal2_security.sql")
        ).firstOrNull { it.exists() }
        assertTrue("Hardened TOTP SQL migration file MUST exist", migrationFile != null)
        val sql = migrationFile!!.readText()

        assertTrue("SQL MUST REVOKE direct table privileges on user_mfa_recovery_codes",
            sql.contains("REVOKE ALL ON TABLE public.user_mfa_recovery_codes FROM PUBLIC, anon, authenticated;"))
        assertTrue("SQL MUST enable FORCE ROW LEVEL SECURITY",
            sql.contains("ALTER TABLE public.user_mfa_recovery_codes FORCE ROW LEVEL SECURITY;"))
        assertTrue("SQL MUST enforce UNIQUE (auth_user_id, code_hash)",
            sql.contains("CONSTRAINT uq_mfa_recovery_user_hash UNIQUE (auth_user_id, code_hash)"))
        assertTrue("SQL MUST enforce 64-char hex CHECK constraint on code_hash",
            sql.contains("CHECK (code_hash ~ '^[0-9a-f]{64}$')"))
        assertTrue("SQL MUST define owns_verified_totp_factor ownership verifier",
            sql.contains("CREATE OR REPLACE FUNCTION public.owns_verified_totp_factor("))
        assertTrue("SQL MUST REVOKE helper function execute from PUBLIC, anon, authenticated",
            sql.contains("REVOKE ALL ON FUNCTION public.is_aal2_session() FROM PUBLIC, anon, authenticated;") &&
                sql.contains("REVOKE ALL ON FUNCTION public.has_active_cloud_mfa() FROM PUBLIC, anon, authenticated;") &&
                sql.contains("REVOKE ALL ON FUNCTION public.owns_verified_totp_factor(TEXT) FROM PUBLIC, anon, authenticated;"))
        assertTrue("SQL MUST GRANT EXECUTE only on the 4 client RPCs to authenticated",
            sql.contains("GRANT EXECUTE ON FUNCTION public.authorize_sensitive_api_action(TEXT, TEXT, TEXT) TO authenticated;") &&
                sql.contains("GRANT EXECUTE ON FUNCTION public.store_mfa_recovery_codes(TEXT, TEXT, TEXT[]) TO authenticated;") &&
                sql.contains("GRANT EXECUTE ON FUNCTION public.verify_mfa_recovery_code(TEXT) TO authenticated;") &&
                sql.contains("GRANT EXECUTE ON FUNCTION public.get_mfa_recovery_code_count() TO authenticated;"))
        assertTrue("SQL MUST distinguish SUPER_ADMIN vs ADMIN via public.platform_admin_role()",
            sql.contains("public.platform_admin_role()"))
        assertFalse("SQL MUST NOT contain wildcard LIKE 'platform_admin_%'",
            sql.contains("LIKE 'platform_admin_%'"))
        assertFalse("SQL MUST NOT contain wildcard LIKE 'mfa_%'",
            sql.contains("LIKE 'mfa_%'"))

        vm.supabaseSyncManager.stopRealtimeSync()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    // ==================== TEST 12: RECOVERY CODE DEEP SECURITY (LOCKOUT, 256-BIT SALT, REGEN, REVOKE) ====================

    @Test
    fun `test12 recovery code deep security enforces 256-bit salt, 5-attempt lockout, non-AAL2, regeneration, and unenroll revocation`() = runBlocking {
        val nowMs = 1_750_000_000_000L

        // 1. Verify 256-bit SecureRandom salt generator
        val salt1 = TotpCryptoEngine.generateRecoverySalt()
        val salt2 = TotpCryptoEngine.generateRecoverySalt()
        assertEquals("Recovery salt MUST be 64 lowercase hex chars (256-bit)", 64, salt1.length)
        assertTrue("Recovery salt MUST be strict lowercase hex", Regex("^[0-9a-f]{64}$").matches(salt1))
        assertNotEquals("Each recovery salt MUST be unique", salt1, salt2)

        val server = MockSupabaseMfaServer(
            userId = "uid-rec-deep",
            email = "recovery@mypay.in",
            fixedTimeMs = { nowMs }
        )
        val cloudService = SupabaseTotpService(
            okHttpClient = server.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )
        val controller = TotpModuleController(
            context = app,
            cloudService = cloudService,
            vaultStore = TotpVaultStore(app, EphemeralAesGcmCipherProvider()),
            clockMillis = { nowMs }
        )

        // Enroll + confirm -> stores 8 recovery codes on server
        val enroll = controller.startEnrollment(server.aal1Token, "uid-rec-deep", "recovery@mypay.in").getOrThrow()
        assertTrue(controller.confirmEnrollment(server.aal1Token, "uid-rec-deep", TotpCryptoEngine.generateCode(enroll.secret, nowMs)).isSuccess)
        val originalCodes = controller.uiState.value.generatedRecoveryCodes
        assertEquals(8, originalCodes.size)

        // 2. Verify a valid recovery code NEVER grants or claims AAL2!
        val validVerify = controller.verifyCode(server.aal1Token, "uid-rec-deep", originalCodes[0]).getOrThrow()
        assertTrue(validVerify.isServerVerifiedRecovery)
        assertFalse("Recovery code verification MUST NEVER claim isAal2=true", validVerify.isAal2)
        assertEquals("Recovery code verification MUST remain aal1", "aal1", validVerify.aal)
        assertEquals(7, validVerify.remainingRecoveryCodes)

        // 3. Brute-force lockout: 5 consecutive invalid recovery attempts trigger RATE_LIMITED lockout!
        repeat(5) { attempt ->
            val bad = controller.verifyCode(server.aal1Token, "uid-rec-deep", "ZZZZ-999${attempt % 9}")
            assertTrue("Invalid recovery attempt #${attempt + 1} MUST fail", bad.isFailure)
        }
        // 6th attempt even with a VALID unused recovery code MUST be blocked by RATE_LIMITED lockout!
        val lockedValidAttempt = controller.verifyCode(server.aal1Token, "uid-rec-deep", originalCodes[1])
        assertTrue("Valid recovery code MUST be blocked while locked out", lockedValidAttempt.isFailure)
        assertTrue(
            "Lockout failure MUST report RATE_LIMITED",
            lockedValidAttempt.exceptionOrNull()?.message.orEmpty().contains("RATE_LIMITED", ignoreCase = true)
        )

        // 4. Regenerating recovery codes: BLOCKED at AAL1, SUCCEEDS at AAL2 (via mfa_recovery_reset), invalidates old codes & resets lockout!
        val regenAal1 = controller.regenerateRecoveryCodes(server.aal1Token, "uid-rec-deep")
        assertTrue("regenerateRecoveryCodes MUST be blocked at AAL1", regenAal1.isFailure)

        val regenAal2 = controller.regenerateRecoveryCodes(server.aal2Token, "uid-rec-deep")
        assertTrue("regenerateRecoveryCodes MUST succeed at AAL2", regenAal2.isSuccess)
        assertTrue(
            "regenerateRecoveryCodes MUST invoke server authorize_sensitive_api_action(mfa_recovery_reset)",
            server.authorizedRpcCalls.contains(SensitiveActionAllowlist.MFA_RECOVERY_RESET)
        )
        val freshCodes = regenAal2.getOrThrow()
        assertEquals(8, freshCodes.size)
        // Old unused code MUST now be rejected, new code MUST work
        assertTrue(
            "Old recovery code MUST be invalidated after regeneration",
            controller.verifyCode(server.aal1Token, "uid-rec-deep", originalCodes[2]).isFailure
        )
        val freshVerify = controller.verifyCode(server.aal1Token, "uid-rec-deep", freshCodes[0])
        assertTrue("Fresh regenerated recovery code MUST verify successfully", freshVerify.isSuccess)
        assertEquals(7, freshVerify.getOrThrow().remainingRecoveryCodes)

        // 5. Disabling TOTP at AAL2 MUST revoke all server recovery codes via revoke_mfa_recovery_codes (count -> 0)!
        val disableRes = controller.disableTotp(server.aal2Token, "uid-rec-deep")
        assertTrue("disableTotp at AAL2 MUST succeed", disableRes.isSuccess)
        assertEquals(
            "All server recovery codes MUST be purged upon TOTP unenroll",
            0,
            cloudService.getCloudRecoveryCodeCount(server.aal2Token).getOrThrow()
        )
    }

    // ==================== TEST 13: ACTUAL SENSITIVE MUTATION ENFORCEMENT END-TO-END ====================

    @Test
    fun `test13 actual sensitive mutation enforcement blocks denied mutations fail-closed and verifies server SQL + Edge Function gates`() {
        val nowMs = 1_750_000_000_000L
        val server = MockSupabaseMfaServer(
            userId = "uid-mut-enforce",
            email = "super-mut@mypay.in",
            isPlatformAdmin = true,
            adminRole = "SUPER_ADMIN",
            merchantId = "MER-MUT-01",
            merchantRole = "OWNER",
            fixedTimeMs = { nowMs }
        )

        val vm = PosViewModel(app)
        vm.authManager = SupabaseAuthManager(
            context = app,
            okHttpClient = server.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )
        vm.supabaseSyncManager = SupabaseSyncManager(
            context = app,
            repository = vm.repository,
            scope = kotlinx.coroutines.CoroutineScope(Dispatchers.Unconfined),
            accessTokenProvider = { vm.uiState.value.authSession?.accessToken.orEmpty() },
            authUidProvider = { vm.uiState.value.authSession?.authUid.orEmpty() },
            okHttpClient = server.client,
            supabaseUrlProvider = { "https://mock.supabase.co" },
            supabaseAnonKeyProvider = { "mock-anon-key" }
        )
        vm.totpController = TotpModuleController(
            context = app,
            cloudService = SupabaseTotpService(
                okHttpClient = server.client,
                supabaseUrlProvider = { "https://mock.supabase.co" },
                supabaseAnonKeyProvider = { "mock-anon-key" }
            ),
            vaultStore = TotpVaultStore(app, EphemeralAesGcmCipherProvider()),
            clockMillis = { nowMs }
        )

        // Sign in + elevate to SUPER_ADMIN AAL2
        vm.signInWithSupabase("super-mut@mypay.in", "StrongPass#2026")
        waitUntil {
            vm.uiState.value.isAuthenticated &&
                vm.uiState.value.platformAdminStatus.isPlatformAdmin &&
                vm.uiState.value.activeMembership != null
        }
        val verified = runBlocking(Dispatchers.IO) {
            val enroll = vm.totpController.startEnrollment(server.aal1Token, "uid-mut-enforce", "super-mut@mypay.in").getOrThrow()
            vm.totpController.confirmEnrollment(
                server.aal1Token,
                "uid-mut-enforce",
                TotpCryptoEngine.generateCode(enroll.secret, nowMs)
            ).getOrThrow()
        }
        assertTrue(vm.applyElevatedAal2Session(verified))
        waitUntil { vm.uiState.value.authSession?.isAal2 == true && vm.uiState.value.platformAdminStatus.isAal2 }

        // PART A: Force server authorize_sensitive_api_action to DENY -> ZERO actual mutations may fire & ZERO local state changes!
        server.forceDenyAuthorizeRpc = true
        server.mutatedEndpoints.clear()
        val beforeSbi = vm.uiState.value.sbiAccount
        val beforePlansCount = vm.subscriptionPlans.value.size
        val beforeReferralsCount = vm.referralSchemes.value.size
        val beforeUpi = vm.uiState.value.merchantProfile.upiVpa
        val beforePinHash = vm.uiState.value.merchantProfile.securityPinHash
        val testPlan = SubscriptionPlan("PLAN-TEST", "Pro Plan", 499.0, 30, "PRO", "Desc", listOf("All"))

        vm.adminUpdateSbi("999900001111", "SBIN0000999", "Denied Branch")
        vm.adminDeleteMerchant("MER-VICTIM-99")
        vm.adminCreatePlan("Blocked Plan", 999.0, 30, "NEW", "Desc", listOf("F1"))
        vm.adminAddReferralScheme("Blocked Ref", 5, 15, "Desc")
        vm.generateLicenseKey("1_MONTH")
        vm.updateLicenseInput("1MONTH-MYPAY-1234")
        vm.activateLicenseKey()
        vm.inviteOrUpdateStaff("staff@mypay.in", "Staff", MerchantRole.STAFF, emptyMap())
        vm.deactivateStaff("uid-staff-1")
        vm.confirmPlanPayment(testPlan, "UTR9988776655")
        val last4 = vm.uiState.value.merchantProfile.mobileNumber.filter { it in '0'..'9' }.takeLast(4).ifBlank { "0000" }
        vm.updateUpiWithSecurity("blocked@okaxis", "blocked@okaxis", "1234", last4)
        vm.updateMerchantSecurityPin("1234", "5678", "5678")
        Thread.sleep(150)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue(
            "When server denies authorize_sensitive_api_action, ZERO mutation endpoints may be called (got: ${server.mutatedEndpoints})",
            server.mutatedEndpoints.isEmpty()
        )
        assertEquals("Denied SBI update MUST NOT mutate local UI", beforeSbi, vm.uiState.value.sbiAccount)
        assertEquals("Denied Plan create MUST NOT mutate local plans", beforePlansCount, vm.subscriptionPlans.value.size)
        assertEquals("Denied Referral add MUST NOT mutate local referrals", beforeReferralsCount, vm.referralSchemes.value.size)
        assertEquals("Denied UPI change MUST NOT mutate local merchant UPI", beforeUpi, vm.uiState.value.merchantProfile.upiVpa)
        assertEquals("Denied PIN change MUST NOT mutate local PIN hash", beforePinHash, vm.uiState.value.merchantProfile.securityPinHash)

        // PART B: Allow server authorize_sensitive_api_action -> actual mutations execute AND invoke exact allowlisted actions!
        server.forceDenyAuthorizeRpc = false
        server.authorizedRpcCalls.clear()
        server.mutatedEndpoints.clear()

        vm.adminUpdateSbi("40911223355", "SBIN0001122", "Surat Main")
        vm.adminCreatePlan("Verified Pro", 599.0, 30, "PRO", "Desc", listOf("F1"))
        vm.adminAddReferralScheme("Verified Ref", 3, 15, "15 Days")
        vm.generateLicenseKey("1_MONTH")
        vm.confirmPlanPayment(testPlan, "UTR1122334455")
        vm.inviteOrUpdateStaff("cashier@mypay.in", "Cashier", MerchantRole.CASHIER, emptyMap())
        vm.deactivateStaff("uid-staff-2")
        vm.updateUpiWithSecurity("verified@okaxis", "verified@okaxis", "1234", last4)
        waitUntil {
            vm.uiState.value.sbiAccount == "40911223355" &&
                vm.uiState.value.merchantProfile.upiVpa == "verified@okaxis" &&
                server.authorizedRpcCalls.containsAll(
                    listOf(
                        SensitiveActionAllowlist.PLATFORM_ADMIN_UPDATE_SBI,
                        SensitiveActionAllowlist.PLATFORM_ADMIN_MANAGE_PLAN,
                        SensitiveActionAllowlist.PLATFORM_ADMIN_MANAGE_REFERRAL,
                        SensitiveActionAllowlist.PLATFORM_ADMIN_GENERATE_KEY,
                        SensitiveActionAllowlist.PLAN_CHANGE,
                        SensitiveActionAllowlist.STAFF_INVITE,
                        SensitiveActionAllowlist.STAFF_REVOKE,
                        SensitiveActionAllowlist.UPI_CHANGE
                    )
                )
        }
        assertEquals("Approved UPI update MUST persist after server approval", "verified@okaxis", vm.uiState.value.merchantProfile.upiVpa)
        assertTrue(
            "Approved mutations MUST invoke real backend endpoints",
            server.mutatedEndpoints.contains("manage_platform_settings") &&
                server.mutatedEndpoints.contains("manage_license_payment") &&
                server.mutatedEndpoints.any { it.startsWith("manage_merchant_user:") }
        )

        // PART C: Static Security Audit of ACTUAL Server Mutation SQL + Edge Functions
        fun readProjectFile(relPath: String): String {
            val f = listOf(File("../$relPath"), File(relPath)).firstOrNull { it.exists() }
            assertTrue("Required security file '$relPath' MUST exist", f != null)
            return f!!.readText()
        }

        val sql = readProjectFile("supabase/migrations/20261120_totp_recovery_and_aal2_security.sql")
        // Recovery deep security checks in SQL
        assertTrue("SQL MUST create user_mfa_recovery_attempts lockout table", sql.contains("CREATE TABLE IF NOT EXISTS public.user_mfa_recovery_attempts"))
        assertTrue("SQL MUST REVOKE all table privileges on user_mfa_recovery_attempts", sql.contains("REVOKE ALL ON TABLE public.user_mfa_recovery_attempts FROM PUBLIC, anon, authenticated;"))
        assertTrue("SQL MUST serialize recovery verification with pg_advisory_xact_lock", sql.contains("pg_advisory_xact_lock(hashtext('mfa_recovery:'"))
        assertTrue("SQL MUST enforce RATE_LIMITED lockout after failed recovery attempts", sql.contains("'RATE_LIMITED'"))
        assertTrue("SQL MUST expose revoke_mfa_recovery_codes RPC", sql.contains("CREATE OR REPLACE FUNCTION public.revoke_mfa_recovery_codes("))
        // Actual sensitive server mutations calling authorize_sensitive_api_action inside PostgreSQL
        assertTrue("SQL manage_platform_settings MUST enforce platform_admin_update_sbi", sql.contains("PERFORM public.authorize_sensitive_api_action('platform_admin_update_sbi'"))
        assertTrue("SQL manage_merchant_subscription MUST enforce platform_admin_delete_merchant", sql.contains("PERFORM public.authorize_sensitive_api_action('platform_admin_delete_merchant'"))
        assertTrue("SQL manage_license_payment MUST enforce plan_change on SUBMIT_UTR/REDEEM_KEY", sql.contains("PERFORM public.authorize_sensitive_api_action('plan_change'"))
        assertTrue("SQL manage_platform_admin MUST enforce platform_admin_manage_admins", sql.contains("PERFORM public.authorize_sensitive_api_action('platform_admin_manage_admins'"))
        assertTrue("SQL MUST install BEFORE UPDATE trigger trg_guard_merchant_sensitive_fields on merchants", sql.contains("CREATE TRIGGER trg_guard_merchant_sensitive_fields"))
        assertTrue("SQL merchant trigger MUST guard upi_vpa via upi_change", sql.contains("PERFORM public.authorize_sensitive_api_action('upi_change'"))
        assertTrue("SQL merchant trigger MUST guard security_pin_hash via security_pin_change", sql.contains("PERFORM public.authorize_sensitive_api_action('security_pin_change'"))
        assertTrue("SQL MUST install plan & referral table write triggers", sql.contains("CREATE TRIGGER trg_guard_subscription_plans_sensitive") && sql.contains("CREATE TRIGGER trg_guard_referral_schemes_sensitive"))

        // Edge Functions actual mutation enforcement audit
        val sharedSec = readProjectFile("supabase/functions/_shared/security.ts")
        val settingsFn = readProjectFile("supabase/functions/manage_platform_settings/index.ts")
        val staffFn = readProjectFile("supabase/functions/manage_merchant_user/index.ts")
        val licenseFn = readProjectFile("supabase/functions/manage_license_payment/index.ts")

        assertTrue("Edge _shared/security.ts MUST implement hasActiveCloudMfa", sharedSec.contains("export async function hasActiveCloudMfa("))
        assertTrue("Edge manage_platform_settings MUST restrict UPDATE strictly to SUPER_ADMIN", settingsFn.contains("admin.role !== \"SUPER_ADMIN\""))
        assertTrue("Edge manage_merchant_user MUST enforce hasActiveCloudMfa + isAal2 on staff mutations", staffFn.contains("hasActiveCloudMfa(actor)") && staffFn.contains("!actor.isAal2"))
        assertTrue("Edge manage_license_payment MUST enforce OWNER + hasActiveCloudMfa + isAal2 on plan_change", licenseFn.contains("member?.role !== \"OWNER\"") && licenseFn.contains("hasActiveCloudMfa(actor)"))

        vm.supabaseSyncManager.stopRealtimeSync()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `test12 email magic link fallback sends create_user false with super-admin-totp-reset redirect and resets TOTP factor`() = runBlocking {
        val uid = "uid-sa-magic-link"
        val email = "superadmin@mypay.in"
        val magicLinkJwt = buildTestJwt(sub = uid, email = email, aal = "aal1")
        var capturedOtpBody = ""
        var capturedRedirectTo = ""
        var resetRpcCalled = false

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val body = readRequestBody(req)
                when {
                    path.endsWith("/auth/v1/otp") -> {
                        capturedOtpBody = body
                        capturedRedirectTo = req.url.queryParameter("redirect_to").orEmpty()
                        jsonResponse(req, 200, "{}")
                    }
                    path.endsWith("/auth/v1/user") -> {
                        jsonResponse(req, 200, """{"id":"$uid","email":"$email"}""")
                    }
                    path.endsWith("/rest/v1/rpc/reset_super_admin_totp_factor") -> {
                        resetRpcCalled = true
                        jsonResponse(req, 200, """{"ok":true,"removed_factors":1,"next_stage":"FIRST_LOGIN_MFA_ENROLL","aal":"aal1"}""")
                    }
                    else -> jsonResponse(req, 200, "{}")
                }
            }
            .build()

        val authManager = SupabaseAuthManager(
            context = app,
            okHttpClient = client,
            supabaseUrlProvider = { "https://mock-magic.supabase.co" },
            supabaseAnonKeyProvider = { "anon-key" }
        )
        val totpService = SupabaseTotpService(
            okHttpClient = client,
            supabaseUrlProvider = { "https://mock-magic.supabase.co" },
            supabaseAnonKeyProvider = { "anon-key" }
        )

        val sendRes = authManager.sendSuperAdminTotpResetMagicLink(email)
        assertTrue("sendSuperAdminTotpResetMagicLink MUST succeed", sendRes.isSuccess)
        val otpJson = JSONObject(capturedOtpBody)
        assertEquals(email, otpJson.optString("email"))
        assertFalse("create_user MUST be false", otpJson.optBoolean("create_user", true))
        assertEquals(
            "redirect_to MUST be com.mypay.pos://auth/super-admin-totp-reset",
            SupabaseAuthManager.SUPER_ADMIN_TOTP_RESET_REDIRECT_URL,
            capturedRedirectTo
        )

        val callbackUri = "com.mypay.pos://auth/super-admin-totp-reset#access_token=$magicLinkJwt&refresh_token=ref-magic&type=magiclink"
        assertEquals(
            com.MyPay.pos.data.sync.AuthCallbackRoute.SUPER_ADMIN_TOTP_RESET,
            SupabaseAuthManager.classifyAuthCallbackUriString(callbackUri)
        )
        val sessionRes = authManager.completeAuthCallbackUri(callbackUri)
        assertTrue("Magic Link callback MUST parse into authenticated session", sessionRes.isSuccess)
        val session = sessionRes.getOrThrow()
        assertEquals(uid, session.authUid)
        assertFalse("Magic Link session MUST remain AAL1", session.isAal2)

        val resetRes = totpService.resetSuperAdminTotpFactor(session.accessToken)
        assertTrue("resetSuperAdminTotpFactor RPC MUST succeed", resetRes.isSuccess)
        assertTrue(resetRpcCalled)
        assertEquals(1, resetRes.getOrThrow())
    }
}
