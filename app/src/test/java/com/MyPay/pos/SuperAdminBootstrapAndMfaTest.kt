package com.MyPay.pos

import android.app.Application
import android.net.Uri
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.model.MerchantProfile
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.qr.QrCodeGenerator
import com.MyPay.pos.totp.SuperAdminAuthStage
import com.MyPay.pos.totp.SupabaseTotpService
import com.MyPay.pos.totp.TotpCryptoEngine
import com.MyPay.pos.totp.TotpModuleController
import com.MyPay.pos.totp.TotpVaultStore
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SuperAdminBootstrapAndMfaTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
    }

    private fun buildJwt(uid: String, email: String, aal: String): String {
        val header = Base64.encodeToString(
            """{"alg":"HS256","typ":"JWT"}""".toByteArray(),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        val exp = (System.currentTimeMillis() / 1000L) + 3600L
        val payload = Base64.encodeToString(
            """{"sub":"$uid","email":"$email","aal":"$aal","exp":$exp}""".toByteArray(),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        return "$header.$payload.sig"
    }

    private class MockSuperAdminServer(
        private val uid: String,
        private val email: String,
        private val adminRole: String,
        private val isPlatformAdmin: Boolean,
        initialEnrolled: Boolean = false
    ) {
        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        var factorId: String = if (initialEnrolled) "factor-sa-001" else ""
        var factorVerified: Boolean = initialEnrolled
        var secret: String = TotpCryptoEngine.generateBase32Secret(20)
        val emailOtpRequests = CopyOnWriteArrayList<Pair<String, Boolean>>()
        val emailOtpVerifyRequests = CopyOnWriteArrayList<Triple<String, String, String>>()
        val expectedEmailOtp: String = "654321"
        val passwordResetEmails = CopyOnWriteArrayList<String>()
        val passwordResetRedirects = CopyOnWriteArrayList<Pair<String, String>>()
        val updatedPasswords = CopyOnWriteArrayList<String>()
        val logoutCallCount = AtomicInteger(0)

        private fun readBody(req: Request): String {
            val body = req.body ?: return ""
            val buf = Buffer()
            body.writeTo(buf)
            return buf.readUtf8()
        }

        private fun jsonResp(req: Request, code: Int, json: String): Response =
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code in 200..299) "OK" else "ERR")
                .body(json.toResponseBody(jsonMedia))
                .build()

        fun jwt(aal: String, amrMethod: String = "password"): String {
            val header = Base64.encodeToString(
                """{"alg":"HS256","typ":"JWT"}""".toByteArray(),
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            val nowSec = System.currentTimeMillis() / 1000L
            val exp = nowSec + 3600L
            val payload = Base64.encodeToString(
                """{"sub":"$uid","email":"$email","aal":"$aal","amr":[{"method":"$amrMethod","timestamp":$nowSec}],"exp":$exp}""".toByteArray(),
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            return "$header.$payload.sig"
        }

        private fun decodeBearerPayload(req: Request): JSONObject? {
            val auth = req.header("Authorization").orEmpty().removePrefix("Bearer ").trim()
            val parts = auth.split(".")
            if (parts.size < 2) return null
            return runCatching {
                val decoded = String(Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))
                JSONObject(decoded)
            }.getOrNull()
        }

        private fun isBearerAal2(req: Request): Boolean =
            decodeBearerPayload(req)?.optString("aal").equals("aal2", ignoreCase = true)

        fun client(): OkHttpClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val method = req.method.uppercase()
                val body = readBody(req)
                val isAal2 = isBearerAal2(req)

                when {
                    path.endsWith("/auth/v1/token") && method == "POST" -> {
                        val aal1 = jwt("aal1")
                        jsonResp(
                            req, 200,
                            """{"access_token":"$aal1","refresh_token":"ref-1","expires_in":3600,"user":{"id":"$uid","email":"$email"}}"""
                        )
                    }
                    path.endsWith("/auth/v1/user") && method == "GET" -> {
                        jsonResp(req, 200, """{"id":"$uid","email":"$email"}""")
                    }
                    path.endsWith("/auth/v1/user") && method == "PUT" -> {
                        val newPwd = runCatching { JSONObject(body).optString("password") }.getOrDefault("")
                        updatedPasswords.add(newPwd)
                        jsonResp(req, 200, """{"id":"$uid","email":"$email"}""")
                    }
                    path.endsWith("/auth/v1/otp") && method == "POST" -> {
                        val obj = runCatching { JSONObject(body) }.getOrNull() ?: JSONObject()
                        val targetEmail = obj.optString("email", "")
                        val createUser = obj.optBoolean("create_user", true)
                        emailOtpRequests.add(targetEmail to createUser)
                        if (createUser) {
                            jsonResp(req, 400, """{"msg":"create_user must be false"}""")
                        } else {
                            jsonResp(req, 200, """{}""")
                        }
                    }
                    path.endsWith("/auth/v1/verify") && method == "POST" -> {
                        val obj = runCatching { JSONObject(body) }.getOrNull() ?: JSONObject()
                        val targetEmail = obj.optString("email", "")
                        val token = obj.optString("token", "")
                        val type = obj.optString("type", "")
                        emailOtpVerifyRequests.add(Triple(targetEmail, token, type))
                        if (type == "email" && targetEmail.equals(email, ignoreCase = true) && token == expectedEmailOtp) {
                            val verifiedJwt = jwt("aal1", amrMethod = "otp")
                            jsonResp(
                                req, 200,
                                """{"access_token":"$verifiedJwt","refresh_token":"ref-email-otp","expires_in":3600,"user":{"id":"$uid","email":"$email"}}"""
                            )
                        } else {
                            jsonResp(req, 403, """{"msg":"Token has expired or is invalid"}""")
                        }
                    }
                    path.endsWith("/auth/v1/recover") && method == "POST" -> {
                        val targetEmail = runCatching { JSONObject(body).optString("email") }.getOrDefault("")
                        val redirectTo = req.url.queryParameter("redirect_to").orEmpty()
                        passwordResetEmails.add(targetEmail)
                        passwordResetRedirects.add(targetEmail to redirectTo)
                        jsonResp(req, 200, """{"ok":true}""")
                    }
                    path.endsWith("/auth/v1/logout") && method == "POST" -> {
                        logoutCallCount.incrementAndGet()
                        jsonResp(req, 200, """{"ok":true}""")
                    }
                    path.endsWith("/auth/v1/factors") && method == "GET" -> {
                        val arr = JSONArray()
                        if (factorId.isNotBlank()) {
                            arr.put(JSONObject().apply {
                                put("id", factorId)
                                put("friendly_name", "MyPay Super Admin Authenticator")
                                put("factor_type", "totp")
                                put("status", if (factorVerified) "verified" else "unverified")
                            })
                        }
                        jsonResp(req, 200, arr.toString())
                    }
                    path.endsWith("/auth/v1/factors") && method == "POST" -> {
                        secret = TotpCryptoEngine.generateBase32Secret(20)
                        factorId = "factor-sa-new-1"
                        factorVerified = false
                        val uri = TotpCryptoEngine.buildOtpAuthUri(secret, email, "MyPayPOS SuperAdmin")
                        jsonResp(
                            req, 200,
                            """{"id":"$factorId","friendly_name":"MyPay Super Admin Authenticator","totp":{"secret":"$secret","uri":"$uri"}}"""
                        )
                    }
                    path.endsWith("/auth/v1/factors/aal") && method == "GET" -> {
                        val cur = if (isAal2) "aal2" else "aal1"
                        val nxt = if (factorVerified) "aal2" else "aal1"
                        jsonResp(req, 200, """{"current_level":"$cur","next_level":"$nxt"}""")
                    }
                    path.contains("/auth/v1/factors/") && path.endsWith("/challenge") && method == "POST" -> {
                        jsonResp(req, 200, """{"id":"chal-sa-001"}""")
                    }
                    path.contains("/auth/v1/factors/") && path.endsWith("/verify") && method == "POST" -> {
                        val code = runCatching { JSONObject(body).optString("code") }.getOrDefault("")
                        val valid = TotpCryptoEngine.verifyCode(secret, code) != null
                        if (!valid) {
                            jsonResp(req, 422, """{"msg":"Invalid TOTP code"}""")
                        } else {
                            factorVerified = true
                            val aal2 = jwt("aal2", amrMethod = "totp")
                            jsonResp(
                                req, 200,
                                """{"access_token":"$aal2","refresh_token":"ref-aal2","expires_in":3600,"user":{"id":"$uid","email":"$email"}}"""
                            )
                        }
                    }
                    path.endsWith("/rest/v1/rpc/get_super_admin_auth_status") && method == "POST" -> {
                        val isSuperAdmin = isPlatformAdmin && adminRole == "SUPER_ADMIN"
                        val isLimitedAdmin = isPlatformAdmin && (adminRole == "SUPER_ADMIN" || adminRole == "ADMIN")
                        jsonResp(
                            req, 200,
                            JSONObject().apply {
                                put("ok", true)
                                put("auth_user_id", uid)
                                put("email", email)
                                put("is_platform_admin", isPlatformAdmin)
                                put("role", adminRole)
                                put("is_super_admin", isSuperAdmin)
                                put("aal", if (isAal2) "aal2" else "aal1")
                                put("is_aal2", isAal2)
                                put("has_verified_totp", false)
                                put("needs_mfa_enrollment", false)
                                put("needs_aal2_verify", false)
                                put("can_access_super_admin_portal", isSuperAdmin)
                                put("can_access_dashboard", isSuperAdmin)
                                put("can_access_limited_admin_console", isLimitedAdmin)
                                put("remaining_recovery_codes", 0)
                            }.toString()
                        )
                    }
                    path.endsWith("/rest/v1/rpc/resolve_my_platform_admin") && method == "POST" -> {
                        jsonResp(
                            req, 200,
                            """{"is_platform_admin":$isPlatformAdmin,"role":"$adminRole","aal":"${if (isAal2) "aal2" else "aal1"}","is_aal2":$isAal2}"""
                        )
                    }
                    path.contains("/rest/v1/merchant_users") -> jsonResp(req, 200, "[]")
                    else -> jsonResp(req, 200, """{"ok":true}""")
                }
            })
            .build()
    }

    private fun buildVm(server: MockSuperAdminServer): PosViewModel {
        val baseUrl = "https://mock-bootstrap.supabase.co"
        val anonKey = "anon-bootstrap-test-key"
        val client = server.client()
        val vm = PosViewModel(app)
        val auth = SupabaseAuthManager(
            context = app,
            okHttpClient = client,
            supabaseUrlProvider = { baseUrl },
            supabaseAnonKeyProvider = { anonKey }
        )
        auth.clearSession()
        vm.authManager = auth
        vm.supabaseSyncManager = SupabaseSyncManager(
            context = app,
            repository = vm.repository,
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined),
            okHttpClient = client,
            supabaseUrlProvider = { baseUrl },
            supabaseAnonKeyProvider = { anonKey },
            accessTokenProvider = { vm.uiState.value.authSession?.accessToken.orEmpty() },
            authUidProvider = { vm.uiState.value.authSession?.authUid.orEmpty() },
            activeShopCategoryProvider = { vm.uiState.value.merchantProfile.category }
        )
        val totpSvc = SupabaseTotpService(
            okHttpClient = client,
            supabaseUrlProvider = { baseUrl },
            supabaseAnonKeyProvider = { anonKey }
        )
        vm.totpController = TotpModuleController(
            context = app,
            cloudService = totpSvc,
            vaultStore = TotpVaultStore(app)
        )
        return vm
    }

    @Test
    fun test1_initialSuperAdminBootstrapSqlSecurityAudit() {
        val candidates = listOf(
            File("supabase/migrations/20261121_super_admin_bootstrap_and_first_login_mfa.sql"),
            File("../supabase/migrations/20261121_super_admin_bootstrap_and_first_login_mfa.sql")
        )
        val sqlFile = candidates.firstOrNull { it.exists() }
        assertNotNull("Bootstrap SQL migration file must exist", sqlFile)
        val sql = sqlFile!!.readText()

        // Audit #1: Immutable singleton bootstrap table + ALL SUPER_ADMIN check (active or inactive)
        assertTrue("Must create immutable singleton public.platform_bootstrap_state",
            sql.contains("CREATE TABLE IF NOT EXISTS public.platform_bootstrap_state"))
        assertTrue("Must enforce singleton id = TRUE constraint",
            sql.contains("id BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (id = TRUE)"))
        assertTrue("Must attach BEFORE UPDATE OR DELETE immutability trigger",
            sql.contains("BEFORE UPDATE OR DELETE ON public.platform_bootstrap_state") &&
                sql.contains("EXECUTE FUNCTION public.prevent_bootstrap_state_mutation()"))
        assertTrue("Must check ALL SUPER_ADMIN records (active or inactive), never filtering by is_active = TRUE",
            sql.contains("WHERE pg_catalog.upper(pg_catalog.btrim(COALESCE(role, ''))) = 'SUPER_ADMIN'") &&
                !sql.contains("WHERE role = 'SUPER_ADMIN'\n    AND is_active = TRUE"))

        // Audit #2: Mandatory atomic audit logging (ZERO EXCEPTION WHEN OTHERS) + true operator identity
        assertFalse("Must NOT swallow audit log errors with EXCEPTION WHEN OTHERS",
            sql.contains("EXCEPTION WHEN OTHERS"))
        assertTrue("Must require public.audit_logs table to exist before bootstrap",
            sql.contains("IF pg_catalog.to_regclass('public.audit_logs') IS NULL THEN"))
        assertTrue("Must record true DB operator identity in after_data and never impersonate target v_user_id as actor_uid",
            sql.contains("'operator_session_user', session_user::text") &&
                sql.contains("'target_auth_user_id', v_user_id") &&
                sql.contains("v_audit_actor_uid"))

        // Audit #3: Postgres-only execution (blocks JWT/HTTP + revokes PUBLIC, anon, authenticated, service_role)
        assertTrue("Must define 3-arg bootstrap_initial_super_admin and drop old 2-arg signature",
            sql.contains("DROP FUNCTION IF EXISTS public.bootstrap_initial_super_admin(TEXT, TEXT);") &&
                sql.contains("CREATE OR REPLACE FUNCTION public.bootstrap_initial_super_admin("))
        assertTrue("Must block JWT & service_role HTTP callers inside bootstrap function",
            sql.contains("IF auth.uid() IS NOT NULL") &&
                sql.contains("request.jwt.claim.role") &&
                sql.contains("session_user NOT IN ('postgres', 'supabase_admin')"))
        assertTrue("Must require confirmed Supabase Auth email", sql.contains("IF v_email_confirmed_at IS NULL THEN"))
        assertTrue("Must REVOKE ALL from PUBLIC, anon, authenticated AND service_role on bootstrap function",
            sql.contains("REVOKE ALL ON FUNCTION public.bootstrap_initial_super_admin(TEXT, TEXT, TEXT) FROM PUBLIC, anon, authenticated;") &&
                sql.contains("REVOKE ALL ON FUNCTION public.bootstrap_initial_super_admin(TEXT, TEXT, TEXT) FROM service_role"))

        // Audit #4: Strict SUPER_ADMIN-only Super Admin Security Portal separate from limited ADMIN console
        assertTrue("Must define get_super_admin_auth_status RPC", sql.contains("CREATE OR REPLACE FUNCTION public.get_super_admin_auth_status()"))
        assertTrue("Must restrict can_access_super_admin_portal / can_access_dashboard strictly to SUPER_ADMIN + verified TOTP + AAL2",
            sql.contains("v_is_super_admin := COALESCE(v_is_active, FALSE) AND v_role = 'SUPER_ADMIN';") &&
                sql.contains("v_can_access_super_admin_portal := v_is_super_admin AND COALESCE(v_has_verified_totp, FALSE) AND v_is_aal2;") &&
                sql.contains("'can_access_super_admin_portal', v_can_access_super_admin_portal") &&
                sql.contains("'can_access_dashboard', v_can_access_super_admin_portal") &&
                sql.contains("'can_access_limited_admin_console', v_can_access_limited_admin_console"))
        assertTrue("Must expose needs_mfa_enrollment and needs_aal2_verify flags",
            sql.contains("'needs_mfa_enrollment'") && sql.contains("'needs_aal2_verify'"))
        assertTrue("Must GRANT EXECUTE on get_super_admin_auth_status to authenticated only",
            sql.contains("REVOKE ALL ON FUNCTION public.get_super_admin_auth_status() FROM PUBLIC, anon;") &&
                sql.contains("GRANT EXECUTE ON FUNCTION public.get_super_admin_auth_status() TO authenticated;"))

        // Audit #6: Strict SET search_path = '' hardening across ALL functions
        val searchPathEmptyCount = sql.lines().count { it.trim() == "SET search_path = ''" }
        assertEquals("All 3 functions in migration must use strict SET search_path = ''", 3, searchPathEmptyCount)
        assertFalse("Must NOT use broad SET search_path = public, auth", sql.contains("SET search_path = public, auth"))
    }

    @Test
    fun test2_superAdmin2StepLogin_emailPasswordThen6DigitEmailOtp_unlocksWithoutTotpOrAal2() = runBlocking {
        val srv = MockSuperAdminServer(
            uid = "uid-sa-first",
            email = "founder@mypay.in",
            adminRole = "SUPER_ADMIN",
            isPlatformAdmin = true,
            initialEnrolled = false
        )
        val vm = buildVm(srv)
        val ctrl = vm.superAdminAuthController

        // Step 1: Login with Email + Password -> verifies SUPER_ADMIN & auto-sends 6-digit Email OTP
        val loginRes = ctrl.loginSuperAdmin("founder@mypay.in", "StrongPass#2026")
        assertTrue("Super Admin login should succeed", loginRes.isSuccess)
        assertEquals(
            "Step 1 login MUST route directly to EMAIL_OTP_VERIFY (no QR/TOTP setup)",
            SuperAdminAuthStage.EMAIL_OTP_VERIFY,
            loginRes.getOrThrow()
        )
        assertTrue(
            "POST /auth/v1/otp MUST be called with create_user = false",
            srv.emailOtpRequests.any { (em, createUser) -> em == "founder@mypay.in" && !createUser }
        )
        assertEquals("founder@mypay.in", ctrl.uiState.value.otpSentTo)
        assertFalse("Dashboard MUST remain locked until 6-digit Email OTP is verified", ctrl.uiState.value.canAccessDashboard)
        assertFalse("isAdminLoggedIn MUST stay false before Email OTP verification", vm.uiState.value.isAdminLoggedIn)
        assertFalse("openAdminConsoleIfVerified MUST block dashboard before Email OTP", vm.openAdminConsoleIfVerified())

        // Step 2: Verify 6-digit Email OTP (POST /auth/v1/verify with type = "email") -> immediate unlock without AAL2!
        val verifyRes = ctrl.verifyEmailOtp("654321")
        assertTrue("Valid 6-digit Email OTP verification MUST succeed", verifyRes.isSuccess)
        assertTrue(
            "POST /auth/v1/verify MUST be called with type = email and 6-digit token",
            srv.emailOtpVerifyRequests.any { (em, tok, type) ->
                em == "founder@mypay.in" && tok == "654321" && type == "email"
            }
        )
        assertEquals(
            "Must unlock VERIFIED_UNLOCKED directly without AAL2 or TOTP",
            SuperAdminAuthStage.VERIFIED_UNLOCKED,
            ctrl.uiState.value.stage
        )
        assertTrue(ctrl.uiState.value.isEmailOtpVerified)
        assertTrue(ctrl.uiState.value.canAccessDashboard)
        assertTrue("isAdminLoggedIn MUST be true immediately after Email OTP verify", vm.uiState.value.isAdminLoggedIn)
        assertFalse("AAL2 is NOT required to unlock Super Admin Dashboard", verifyRes.getOrThrow().isAal2)
        assertTrue("openAdminConsoleIfVerified MUST succeed immediately without AAL2", vm.openAdminConsoleIfVerified())
        assertEquals(AppScreen.SUPER_ADMIN, vm.uiState.value.currentScreen)
    }

    @Test
    fun test3_emailOtpInvalidCodeRejected_resendEmailOtpWorks_andValidOtpUnlocksDashboard() = runBlocking {
        val srv = MockSuperAdminServer(
            uid = "uid-sa-return",
            email = "owner.sa@mypay.in",
            adminRole = "SUPER_ADMIN",
            isPlatformAdmin = true,
            initialEnrolled = true
        )
        val vm = buildVm(srv)
        val ctrl = vm.superAdminAuthController

        // Step 1: Returning Super Admin logs in -> sends Email OTP and lands on EMAIL_OTP_VERIFY
        val loginRes = ctrl.loginSuperAdmin("owner.sa@mypay.in", "StrongPass#2026")
        assertEquals(SuperAdminAuthStage.EMAIL_OTP_VERIFY, loginRes.getOrThrow())
        assertEquals(1, srv.emailOtpRequests.size)
        assertFalse("Dashboard MUST be locked before Email OTP", ctrl.uiState.value.canAccessDashboard)

        // Step 2: Wrong 6-digit OTP MUST be rejected and keep Dashboard locked
        val badVerify = ctrl.verifyEmailOtp("000000")
        assertTrue("Invalid Email OTP MUST fail", badVerify.isFailure)
        assertEquals(SuperAdminAuthStage.EMAIL_OTP_VERIFY, ctrl.uiState.value.stage)
        assertFalse(ctrl.uiState.value.canAccessDashboard)
        assertFalse(vm.uiState.value.isAdminLoggedIn)

        // Step 3: Resend Email OTP triggers fresh POST /auth/v1/otp (create_user = false)
        val resendRes = ctrl.resendEmailOtp()
        assertTrue("Resend Email OTP MUST succeed", resendRes.isSuccess)
        assertEquals(2, srv.emailOtpRequests.size)
        assertTrue(srv.emailOtpRequests.all { (em, createUser) -> em == "owner.sa@mypay.in" && !createUser })

        // Step 4: Valid 6-digit Email OTP unlocks Dashboard cleanly
        val okVerify = ctrl.verifyEmailOtp("654321")
        assertTrue("Valid Email OTP MUST succeed", okVerify.isSuccess)
        assertEquals(SuperAdminAuthStage.VERIFIED_UNLOCKED, ctrl.uiState.value.stage)
        assertTrue(ctrl.uiState.value.canAccessDashboard)
        assertTrue(vm.uiState.value.isAdminLoggedIn)
        assertTrue(vm.openAdminConsoleIfVerified())
        assertEquals(AppScreen.SUPER_ADMIN, vm.uiState.value.currentScreen)
    }

    @Test
    fun test4_nonAdminAndSupportBlocked_andPasswordResetPlusSignOutWipe() = runBlocking {
        // A. SUPPORT role MUST be blocked into ACCESS_DENIED
        val supportSrv = MockSuperAdminServer(
            uid = "uid-support-1",
            email = "support@mypay.in",
            adminRole = "SUPPORT",
            isPlatformAdmin = true,
            initialEnrolled = true
        )
        val supportVm = buildVm(supportSrv)
        val supportStage = supportVm.superAdminAuthController.loginSuperAdmin("support@mypay.in", "Pass123456").getOrThrow()
        assertEquals("SUPPORT MUST be routed to ACCESS_DENIED", SuperAdminAuthStage.ACCESS_DENIED, supportStage)
        assertFalse(supportVm.superAdminAuthController.uiState.value.canAccessDashboard)
        assertFalse(supportVm.openAdminConsoleIfVerified())

        // A2. Regular ADMIN role MUST ALSO be blocked from the SUPER_ADMIN-only Security Portal (Audit #4)
        val adminSrv = MockSuperAdminServer(
            uid = "uid-regular-admin-1",
            email = "ops.admin@mypay.in",
            adminRole = "ADMIN",
            isPlatformAdmin = true,
            initialEnrolled = true
        )
        val adminVm = buildVm(adminSrv)
        val adminStage = adminVm.superAdminAuthController.loginSuperAdmin("ops.admin@mypay.in", "Pass123456").getOrThrow()
        assertEquals("Regular ADMIN MUST be routed to ACCESS_DENIED in Super Admin Portal", SuperAdminAuthStage.ACCESS_DENIED, adminStage)
        assertFalse("Regular ADMIN MUST NEVER get canAccessDashboard in Super Admin Portal",
            adminVm.superAdminAuthController.uiState.value.canAccessDashboard)
        assertTrue("Error message must explain ADMIN is not permitted in Super Admin Portal",
            adminVm.superAdminAuthController.uiState.value.errorMessage.orEmpty().contains("ADMIN"))

        // B. Password Reset invokes real Supabase /auth/v1/recover
        supportVm.superAdminAuthController.openPasswordResetStage("founder@mypay.in")
        assertEquals(SuperAdminAuthStage.PASSWORD_RESET, supportVm.superAdminAuthController.uiState.value.stage)
        val resetRes = supportVm.superAdminAuthController.requestPasswordReset("founder@mypay.in")
        assertTrue("Password reset email request MUST succeed", resetRes.isSuccess)
        assertTrue("Supabase /auth/v1/recover MUST be called with target email", supportSrv.passwordResetEmails.contains("founder@mypay.in"))

        // C. Switch account sign out wipes all Super Admin & TOTP state
        supportVm.signOutSuperAdminForSwitchAccount()
        shadowOf(app.mainLooper).idle()
        Thread.sleep(100)
        shadowOf(app.mainLooper).idle()
        assertEquals(SuperAdminAuthStage.LOGIN, supportVm.superAdminAuthController.uiState.value.stage)
        assertFalse(supportVm.uiState.value.isAuthenticated)
        assertFalse(supportVm.uiState.value.isAdminLoggedIn)
    }

    private fun awaitCondition(timeoutMs: Long = 3000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(app.mainLooper).idle()
            if (predicate()) return
            Thread.sleep(25)
        }
        shadowOf(app.mainLooper).idle()
    }

    @Test
    fun test5_merchantHpGajjarBlockedFromSuperAdmin_andDedicatedPrakashSuperAdminLogin() = runBlocking {
        // Verify prakashgajjar194@gmail.com is NEVER pre-filled as default Merchant email
        assertEquals(
            "Default MerchantProfile email MUST be empty (never prakashgajjar194@gmail.com)",
            "",
            MerchantProfile().email
        )

        // 1. Merchant account (hpgajjar194@gmail.com) MUST be strictly rejected from Super Admin Portal
        val merchantSrv = MockSuperAdminServer(
            uid = "uid-merchant-hp",
            email = "hpgajjar194@gmail.com",
            adminRole = "NONE",
            isPlatformAdmin = false,
            initialEnrolled = false
        )
        val merchantVm = buildVm(merchantSrv)
        val deniedStage = merchantVm.superAdminAuthController
            .loginSuperAdmin("hpgajjar194@gmail.com", "MerchantPass#2026")
            .getOrThrow()

        assertEquals(
            "hpgajjar194@gmail.com MUST be blocked into ACCESS_DENIED on Super Admin Portal",
            SuperAdminAuthStage.ACCESS_DENIED,
            deniedStage
        )
        assertFalse("Merchant MUST NEVER gain Super Admin Dashboard access", merchantVm.superAdminAuthController.uiState.value.canAccessDashboard)
        assertFalse("Merchant MUST NEVER set isAdminLoggedIn", merchantVm.uiState.value.isAdminLoggedIn)
        assertFalse("Rejected Merchant session MUST be cleared from VM", merchantVm.uiState.value.isAuthenticated)
        assertFalse("openAdminConsoleIfVerified MUST remain blocked for Merchant", merchantVm.openAdminConsoleIfVerified())
        assertTrue("Rejected Merchant session MUST be signed out on server", merchantSrv.logoutCallCount.get() >= 1)
        assertEquals("Rejected Merchant session MUST be wiped from disk", null, merchantVm.authManager.loadSavedSession())

        // 2. Dedicated Super Admin (prakashgajjar194@gmail.com) logs in via 2-step Email+Password -> 6-digit Email OTP
        val superAdminSrv = MockSuperAdminServer(
            uid = "uid-sa-prakash",
            email = "prakashgajjar194@gmail.com",
            adminRole = "SUPER_ADMIN",
            isPlatformAdmin = true,
            initialEnrolled = false
        )
        val superAdminVm = buildVm(superAdminSrv)
        val saStage = superAdminVm.superAdminAuthController
            .loginSuperAdmin("prakashgajjar194@gmail.com", "SuperAdminPass#2026")
            .getOrThrow()

        assertEquals(
            "prakashgajjar194@gmail.com MUST enter EMAIL_OTP_VERIFY after password login",
            SuperAdminAuthStage.EMAIL_OTP_VERIFY,
            saStage
        )
        assertFalse("Super Admin Dashboard MUST stay locked before Email OTP", superAdminVm.superAdminAuthController.uiState.value.canAccessDashboard)

        val verifyRes = superAdminVm.superAdminAuthController.verifyEmailOtp("654321")
        assertTrue("Valid 6-digit Email OTP MUST unlock prakashgajjar194@gmail.com", verifyRes.isSuccess)
        assertEquals(SuperAdminAuthStage.VERIFIED_UNLOCKED, superAdminVm.superAdminAuthController.uiState.value.stage)
        assertTrue(superAdminVm.superAdminAuthController.uiState.value.canAccessDashboard)
        assertTrue(superAdminVm.uiState.value.isAdminLoggedIn)
        assertTrue(superAdminVm.openAdminConsoleIfVerified())
        assertEquals(AppScreen.SUPER_ADMIN, superAdminVm.uiState.value.currentScreen)
    }

    @Test
    fun test6_separatePasswordResetFlows_superAdminNeverRedirectsToMerchant_andRequiresEmailOtpAfterReset() = runBlocking {
        // === PART A: SUPER ADMIN DEDICATED PASSWORD RESET (prakashgajjar194@gmail.com) ===
        val saSrv = MockSuperAdminServer(
            uid = "uid-sa-prakash-reset",
            email = "prakashgajjar194@gmail.com",
            adminRole = "SUPER_ADMIN",
            isPlatformAdmin = true,
            initialEnrolled = false
        )
        val saVm = buildVm(saSrv)

        // 1. Requesting Super Admin Password Reset MUST use `com.mypay.pos://auth/super-admin-reset` (NEVER Merchant URL!)
        val saReqRes = saVm.superAdminAuthController.requestPasswordReset("prakashgajjar194@gmail.com")
        assertTrue("Super Admin password reset request MUST succeed", saReqRes.isSuccess)
        assertTrue(
            "Super Admin reset redirect_to MUST be com.mypay.pos://auth/super-admin-reset",
            saSrv.passwordResetRedirects.any { (em, redir) ->
                em == "prakashgajjar194@gmail.com" &&
                    redir == SupabaseAuthManager.SUPER_ADMIN_PASSWORD_RESET_REDIRECT_URL
            }
        )

        // 2. Opening Super Admin Reset deep link MUST route strictly to AppScreen.SUPER_ADMIN_AUTH (NEVER AUTH_REGISTRATION!)
        val saAal1Jwt = buildJwt("uid-sa-prakash-reset", "prakashgajjar194@gmail.com", "aal1")
        val saResetUri = Uri.parse(
            "${SupabaseAuthManager.SUPER_ADMIN_PASSWORD_RESET_REDIRECT_URL}#access_token=$saAal1Jwt&refresh_token=ref-sa-rec&type=recovery"
        )
        saVm.handleAuthCallbackUri(saResetUri)
        awaitCondition {
            saVm.superAdminAuthController.uiState.value.stage == SuperAdminAuthStage.PASSWORD_RESET_SET_NEW_PASSWORD
        }
        assertEquals(
            "Super Admin reset link MUST NEVER redirect to Merchant Login",
            AppScreen.SUPER_ADMIN_AUTH,
            saVm.uiState.value.currentScreen
        )
        assertEquals(
            SuperAdminAuthStage.PASSWORD_RESET_SET_NEW_PASSWORD,
            saVm.superAdminAuthController.uiState.value.stage
        )
        assertFalse("Dashboard MUST remain locked during password reset", saVm.superAdminAuthController.uiState.value.canAccessDashboard)

        // 3. Submitting New Password succeeds directly (no TOTP/AAL2 requirement) -> sends Email OTP & routes to EMAIL_OTP_VERIFY
        val saCompleteRes = saVm.superAdminAuthController.completeSuperAdminPasswordReset(
            "NewSuperPass#2026",
            "NewSuperPass#2026"
        )
        assertTrue("Super Admin password update MUST succeed without AAL2", saCompleteRes.isSuccess)
        assertTrue("PUT /auth/v1/user MUST receive new password", saSrv.updatedPasswords.contains("NewSuperPass#2026"))
        assertEquals(
            "After Super Admin password reset, MUST route to EMAIL_OTP_VERIFY",
            SuperAdminAuthStage.EMAIL_OTP_VERIFY,
            saCompleteRes.getOrThrow()
        )
        assertFalse("Dashboard MUST remain locked until 6-digit Email OTP is verified", saVm.superAdminAuthController.uiState.value.canAccessDashboard)

        // 3B. Verify 6-digit Email OTP -> immediately unlocks VERIFIED_UNLOCKED!
        val otpVerifyAfterReset = saVm.superAdminAuthController.verifyEmailOtp("654321")
        assertTrue("Email OTP after password reset MUST unlock Dashboard", otpVerifyAfterReset.isSuccess)
        assertEquals(SuperAdminAuthStage.VERIFIED_UNLOCKED, saVm.superAdminAuthController.uiState.value.stage)
        assertTrue(saVm.superAdminAuthController.uiState.value.canAccessDashboard)
        assertTrue(saVm.uiState.value.isAdminLoggedIn)

        // 4. Cross-flow guard: SUPER_ADMIN recovery link sent to Merchant Reset route MUST be rejected!
        val saOnMerchantResetUri = Uri.parse(
            "${SupabaseAuthManager.MERCHANT_PASSWORD_RESET_REDIRECT_URL}#access_token=$saAal1Jwt&refresh_token=ref-sa-m&type=recovery"
        )
        saVm.handleAuthCallbackUri(saOnMerchantResetUri)
        awaitCondition {
            saVm.uiState.value.merchantResetError?.contains("SUPER_ADMIN") == true
        }
        assertFalse(
            "SUPER_ADMIN MUST NOT be allowed to reset password via Merchant Reset flow",
            saVm.uiState.value.isMerchantResetSetPasswordOpen
        )
        assertTrue(
            "Error message MUST explain SUPER_ADMIN cannot use Merchant Reset flow",
            saVm.uiState.value.merchantResetError.orEmpty().contains("SUPER_ADMIN")
        )

        // === PART B: MERCHANT DEDICATED PASSWORD RESET (hpgajjar194@gmail.com) ===
        val mSrv = MockSuperAdminServer(
            uid = "uid-merchant-hp-reset",
            email = "hpgajjar194@gmail.com",
            adminRole = "NONE",
            isPlatformAdmin = false,
            initialEnrolled = false
        )
        val mVm = buildVm(mSrv)

        // 5. Requesting Merchant Password Reset MUST use `com.mypay.pos://auth/merchant-reset`
        mVm.requestMerchantPasswordReset("hpgajjar194@gmail.com")
        awaitCondition {
            mSrv.passwordResetRedirects.isNotEmpty()
        }
        assertTrue(
            "Merchant reset redirect_to MUST be com.mypay.pos://auth/merchant-reset",
            mSrv.passwordResetRedirects.any { (em, redir) ->
                em == "hpgajjar194@gmail.com" &&
                    redir == SupabaseAuthManager.MERCHANT_PASSWORD_RESET_REDIRECT_URL
            }
        )

        // 6. Opening Merchant Reset deep link stays strictly inside Merchant Login (`AUTH_REGISTRATION`)
        val mAal1Jwt = buildJwt("uid-merchant-hp-reset", "hpgajjar194@gmail.com", "aal1")
        val mResetUri = Uri.parse(
            "${SupabaseAuthManager.MERCHANT_PASSWORD_RESET_REDIRECT_URL}#access_token=$mAal1Jwt&refresh_token=ref-m-rec&type=recovery"
        )
        mVm.handleAuthCallbackUri(mResetUri)
        awaitCondition {
            mVm.uiState.value.isMerchantResetSetPasswordOpen
        }
        assertEquals(AppScreen.AUTH_REGISTRATION, mVm.uiState.value.currentScreen)
        assertTrue(mVm.uiState.value.isMerchantResetDialogOpen)
        assertTrue(mVm.uiState.value.isMerchantResetSetPasswordOpen)
        assertEquals("hpgajjar194@gmail.com", mVm.uiState.value.merchantResetRecoveryEmail)

        mVm.completeMerchantPasswordReset("NewMerchantPass#2026", "NewMerchantPass#2026")
        awaitCondition {
            mSrv.updatedPasswords.contains("NewMerchantPass#2026") && !mVm.uiState.value.isMerchantResetDialogOpen
        }
        assertTrue("Merchant PUT /auth/v1/user MUST succeed", mSrv.updatedPasswords.contains("NewMerchantPass#2026"))
        assertEquals(AppScreen.AUTH_REGISTRATION, mVm.uiState.value.currentScreen)

        // 7. Cross-flow guard: Merchant recovery token sent to Super Admin Reset route MUST be rejected into ACCESS_DENIED!
        val mOnSuperAdminResetUri = Uri.parse(
            "${SupabaseAuthManager.SUPER_ADMIN_PASSWORD_RESET_REDIRECT_URL}#access_token=$mAal1Jwt&refresh_token=ref-m-sa&type=recovery"
        )
        mVm.handleAuthCallbackUri(mOnSuperAdminResetUri)
        awaitCondition {
            mVm.superAdminAuthController.uiState.value.stage == SuperAdminAuthStage.ACCESS_DENIED
        }
        assertEquals(AppScreen.SUPER_ADMIN_AUTH, mVm.uiState.value.currentScreen)
        assertEquals(SuperAdminAuthStage.ACCESS_DENIED, mVm.superAdminAuthController.uiState.value.stage)
        assertFalse(mVm.superAdminAuthController.uiState.value.canAccessDashboard)
    }

    @Test
    fun test7_migration20261122SqlAudit_merchantRegistrationCannotCreateSuperAdmin() {
        val candidates = listOf(
            File("supabase/migrations/20261122_super_admin_merchant_separation_hardening.sql"),
            File("../supabase/migrations/20261122_super_admin_merchant_separation_hardening.sql")
        )
        val sqlFile = candidates.firstOrNull { it.exists() }
        assertNotNull("20261122 separation hardening SQL file must exist", sqlFile)
        val sql = sqlFile!!.readText()

        assertTrue(
            "Must constrain public.merchant_users.role so SUPER_ADMIN can never be stored",
            sql.contains("chk_merchant_users_role_no_super_admin") &&
                sql.contains("IN ('OWNER', 'MANAGER', 'CASHIER', 'STAFF')")
        )
        assertTrue(
            "Must FORCE RLS and REVOKE INSERT, UPDATE, DELETE on public.platform_admins from PUBLIC, anon, authenticated",
            sql.contains("ALTER TABLE public.platform_admins FORCE ROW LEVEL SECURITY;") &&
                sql.contains("REVOKE INSERT, UPDATE, DELETE ON TABLE public.platform_admins FROM PUBLIC, anon, authenticated;")
        )
        assertTrue(
            "Must attach strict BEFORE INSERT OR UPDATE guard trigger on public.platform_admins blocking direct client mutations & existing Merchants",
            sql.contains("CREATE OR REPLACE FUNCTION public.guard_platform_admins_strict()") &&
                sql.contains("BEFORE INSERT OR UPDATE ON public.platform_admins") &&
                sql.contains("Existing Merchant accounts cannot be assigned SUPER_ADMIN role")
        )
        assertTrue(
            "Must harden register_merchant_workspace to block SUPER_ADMIN callers and assign OWNER only",
            sql.contains("CREATE OR REPLACE FUNCTION public.register_merchant_workspace(") &&
                sql.contains("Dedicated SUPER_ADMIN accounts cannot register as a Merchant") &&
                sql.contains("'role', 'OWNER'")
        )
        assertTrue(
            "Must update bootstrap_initial_super_admin to refuse existing Merchant accounts",
            sql.contains("is already registered as a Merchant and cannot be bootstrapped as SUPER_ADMIN")
        )
        val searchPathEmptyCount = sql.lines().count { it.trim() == "SET search_path = ''" }
        assertEquals("All 4 functions in 20261122 migration MUST use strict SET search_path = ''", 4, searchPathEmptyCount)
    }
}
