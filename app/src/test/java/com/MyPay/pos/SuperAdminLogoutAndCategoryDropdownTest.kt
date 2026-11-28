package com.MyPay.pos

import android.app.Application
import android.os.Looper
import android.util.Base64
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.model.MerchantProfile
import com.MyPay.pos.data.model.ShopCategoryCatalog
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.totp.EphemeralAesGcmCipherProvider
import com.MyPay.pos.totp.SuperAdminAuthStage
import com.MyPay.pos.totp.SupabaseTotpService
import com.MyPay.pos.totp.TotpCryptoEngine
import com.MyPay.pos.totp.TotpModuleController
import com.MyPay.pos.totp.TotpVaultStore
import com.MyPay.pos.ui.localization.AppLocalization
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.screens.AuthRegistrationScreen
import com.MyPay.pos.ui.screens.SuperAdminAuthScreen
import com.MyPay.pos.ui.screens.SuperAdminScreen
import com.MyPay.pos.ui.theme.MyApplicationTheme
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SuperAdminLogoutAndCategoryDropdownTest {

    @get:Rule
    val composeRule = createComposeRule()

    private class MockSuperAdminLogoutServer(
        private val uid: String = "uid-sa-logout-01",
        private val email: String = "superadmin@mypay.pos"
    ) {
        private val jsonMedia = "application/json; charset=utf-8".toMediaType()
        val expectedEmailOtp: String = "654321"
        val otpSendCount = AtomicInteger(0)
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

        private fun jwt(aal: String): String {
            val header = Base64.encodeToString(
                """{"alg":"HS256","typ":"JWT"}""".toByteArray(),
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            val nowSec = System.currentTimeMillis() / 1000L
            val exp = nowSec + 3600L
            val payload = Base64.encodeToString(
                """{"sub":"$uid","email":"$email","aal":"$aal","exp":$exp}""".toByteArray(),
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            return "$header.$payload.sig"
        }

        fun client(): OkHttpClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val method = req.method.uppercase()
                val body = readBody(req)

                when {
                    path.endsWith("/auth/v1/token") && method == "POST" -> {
                        val aal1 = jwt("aal1")
                        jsonResp(
                            req, 200,
                            """{"access_token":"$aal1","refresh_token":"ref-1","expires_in":3600,"user":{"id":"$uid","email":"$email"}}"""
                        )
                    }
                    path.endsWith("/auth/v1/otp") && method == "POST" -> {
                        val obj = runCatching { JSONObject(body) }.getOrNull() ?: JSONObject()
                        if (obj.optBoolean("create_user", true)) {
                            jsonResp(req, 400, """{"msg":"create_user must be false"}""")
                        } else {
                            otpSendCount.incrementAndGet()
                            jsonResp(req, 200, """{}""")
                        }
                    }
                    path.endsWith("/auth/v1/verify") && method == "POST" -> {
                        val obj = runCatching { JSONObject(body) }.getOrNull() ?: JSONObject()
                        val token = obj.optString("token", "")
                        val type = obj.optString("type", "")
                        if (type == "email" && token == expectedEmailOtp) {
                            val verifiedJwt = jwt("aal1")
                            jsonResp(
                                req, 200,
                                """{"access_token":"$verifiedJwt","refresh_token":"ref-otp","expires_in":3600,"user":{"id":"$uid","email":"$email"}}"""
                            )
                        } else {
                            jsonResp(req, 403, """{"msg":"Invalid email OTP"}""")
                        }
                    }
                    path.endsWith("/auth/v1/user") && method == "GET" -> {
                        jsonResp(req, 200, """{"id":"$uid","email":"$email"}""")
                    }
                    path.endsWith("/auth/v1/logout") && method == "POST" -> {
                        logoutCallCount.incrementAndGet()
                        jsonResp(req, 200, """{"ok":true}""")
                    }
                    path.endsWith("/rest/v1/rpc/get_super_admin_auth_status") && method == "POST" -> {
                        jsonResp(
                            req, 200,
                            JSONObject().apply {
                                put("ok", true)
                                put("auth_user_id", uid)
                                put("email", email)
                                put("is_platform_admin", true)
                                put("role", "SUPER_ADMIN")
                                put("is_super_admin", true)
                                put("aal", "aal1")
                                put("is_aal2", false)
                                put("has_verified_totp", false)
                                put("needs_mfa_enrollment", false)
                                put("needs_aal2_verify", false)
                                put("can_access_super_admin_portal", true)
                                put("can_access_dashboard", true)
                                put("can_access_limited_admin_console", true)
                                put("remaining_recovery_codes", 0)
                            }.toString()
                        )
                    }
                    path.endsWith("/rest/v1/rpc/resolve_my_platform_admin") && method == "POST" -> {
                        jsonResp(
                            req, 200,
                            """{"is_platform_admin":true,"role":"SUPER_ADMIN","aal":"aal1","is_aal2":false}"""
                        )
                    }
                    path.contains("/rest/v1/merchant_users") -> jsonResp(req, 200, "[]")
                    else -> jsonResp(req, 200, """{"ok":true}""")
                }
            })
            .build()
    }

    private fun buildAuthenticatedSuperAdminVm(server: MockSuperAdminLogoutServer): PosViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val baseUrl = "https://mock-sa-logout.supabase.co"
        val anonKey = "anon-sa-logout-key"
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

        // Complete 2-step Super Admin login (Email+Password -> 6-digit Email OTP -> VERIFIED_UNLOCKED)
        runBlocking {
            val loginRes = vm.superAdminAuthController.loginSuperAdmin("superadmin@mypay.pos", "StrongAdminPass#2026")
            assertTrue("Super Admin login must succeed", loginRes.isSuccess)
            assertEquals(SuperAdminAuthStage.EMAIL_OTP_VERIFY, loginRes.getOrThrow())
            val verifyRes = vm.superAdminAuthController.verifyEmailOtp(server.expectedEmailOtp)
            assertTrue("Super Admin Email OTP verify must succeed", verifyRes.isSuccess)
            assertTrue("openAdminConsoleIfVerified must unlock dashboard without AAL2", vm.openAdminConsoleIfVerified())
        }
        shadowOf(Looper.getMainLooper()).idle()
        return vm
    }

    private fun waitUntil(timeoutMs: Long, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(20)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `confirming logout in SuperAdminScreen clears isAdminLoggedIn and resets SuperAdmin session state`() {
        val server = MockSuperAdminLogoutServer()
        val vm = buildAuthenticatedSuperAdminVm(server)
        val enStrings = AppLocalization.forLanguage("en")

        assertTrue("Precondition: Super Admin should be logged in", vm.uiState.value.isAdminLoggedIn)
        assertTrue(
            "Precondition: SuperAdminAuthController should unlock dashboard without AAL2",
            vm.superAdminAuthController.uiState.value.canAccessDashboard
        )

        composeRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalAppStrings provides enStrings) {
                    val state by vm.uiState.collectAsState()
                    SuperAdminScreen(
                        viewModel = vm,
                        uiState = state,
                        onBack = {},
                        onLogout = { vm.signOutSuperAdminForSwitchAccount() }
                    )
                }
            }
        }

        composeRule.waitForIdle()

        // Step 1: Click top-bar logout button and verify confirmation dialog appears
        composeRule.onNodeWithTag("super_admin_logout_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Super Admin Logout").assertIsDisplayed()
        composeRule.onNodeWithText(
            "શું તમે Super Admin Portal માંથી Logout કરવા માંગો છો? ફરીથી પ્રવેશવા માટે Password અને Email OTP જરૂરી રહેશે."
        ).assertIsDisplayed()

        // Step 2: Cancel keeps session active
        composeRule.onNodeWithTag("super_admin_logout_cancel_button").performClick()
        composeRule.waitForIdle()
        assertTrue("Canceling logout dialog must keep isAdminLoggedIn true", vm.uiState.value.isAdminLoggedIn)
        assertTrue("Canceling logout dialog must keep SuperAdmin unlocked", vm.superAdminAuthController.uiState.value.canAccessDashboard)

        // Step 3: Re-open and confirm logout
        composeRule.onNodeWithTag("super_admin_logout_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("super_admin_logout_confirm_button").performClick()
        composeRule.waitForIdle()

        waitUntil(5000L) {
            !vm.uiState.value.isAdminLoggedIn && server.logoutCallCount.get() >= 1
        }

        assertFalse("isAdminLoggedIn must be cleared after confirming logout", vm.uiState.value.isAdminLoggedIn)
        assertFalse("platformAdminStatus.isPlatformAdmin must be reset", vm.uiState.value.platformAdminStatus.isPlatformAdmin)
        assertNull("authSession must be cleared after logout", vm.uiState.value.authSession)
        assertFalse(
            "superAdminAuthController canAccessDashboard must be reset",
            vm.superAdminAuthController.uiState.value.canAccessDashboard
        )
        assertEquals(
            "superAdminAuthController stage must return to LOGIN",
            SuperAdminAuthStage.LOGIN,
            vm.superAdminAuthController.uiState.value.stage
        )
        assertEquals(
            "currentScreen must return to SUPER_ADMIN_AUTH",
            AppScreen.SUPER_ADMIN_AUTH,
            vm.uiState.value.currentScreen
        )
        assertTrue("Supabase /auth/v1/logout should be invoked to revoke session token", server.logoutCallCount.get() >= 1)
    }

    @Test
    fun `email OTP verified Super Admin sees unlocked verified banner and enabled action buttons when isAal2 is false`() {
        val server = MockSuperAdminLogoutServer(uid = "uid-sa-unlocked", email = "unlocked@mypay.pos")
        val vm = buildAuthenticatedSuperAdminVm(server)
        val enStrings = AppLocalization.forLanguage("en")

        // Precondition: Email-OTP-verified Super Admin with isAdminLoggedIn = true and platformAdminStatus.isAal2 = false
        assertTrue("Precondition: isAdminLoggedIn must be true", vm.uiState.value.isAdminLoggedIn)
        assertFalse("Precondition: platformAdminStatus.isAal2 must be false", vm.uiState.value.platformAdminStatus.isAal2)

        composeRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalAppStrings provides enStrings) {
                    val state by vm.uiState.collectAsState()
                    SuperAdminScreen(
                        viewModel = vm,
                        uiState = state,
                        onBack = {},
                        onLogout = { vm.signOutSuperAdminForSwitchAccount() }
                    )
                }
            }
        }

        composeRule.waitForIdle()

        // Green verified banner shown; stale AAL1 lock banner & Verify MFA button completely hidden
        composeRule.onNodeWithTag("admin_aal2_banner").assertIsDisplayed()
        composeRule.onNodeWithText("🛡️ Super Admin Session Verified").assertIsDisplayed()
        composeRule.onNodeWithText("All privileged actions audited in Supabase audit_logs.").assertIsDisplayed()
        composeRule.onNodeWithText("⚠️ AAL1 Session — Admin Mutations Locked").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_verify_aal2_button").assertDoesNotExist()

        // Merchant action buttons must be enabled in Tab 0 even though isAal2 is false
        composeRule.onAllNodesWithText("+30D").onFirst().performScrollTo().assertIsEnabled()
        composeRule.onAllNodesWithText("+90D").onFirst().performScrollTo().assertIsEnabled()
        composeRule.onAllNodesWithText("+1Yr").onFirst().performScrollTo().assertIsEnabled()

        // Switch to Tab 2 (Key Generator) and verify license key generator button is enabled
        composeRule.onNodeWithTag("super_admin_tab_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("generate_license_button").performScrollTo().assertIsEnabled()

        // Switch to Tab 5 (Logs & Reset) and verify Clear Ledger / Factory Reset are enabled
        composeRule.onNodeWithTag("super_admin_tab_5").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Clear Ledger").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithText("Factory Reset").performScrollTo().assertIsEnabled()
    }

    @Test
    fun `bottom logout button in SuperAdminScreen opens confirmation dialog and triggers callback`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PosViewModel(app)
        val enStrings = AppLocalization.forLanguage("en")
        val logoutConfirmed = AtomicBoolean(false)

        composeRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalAppStrings provides enStrings) {
                    val state by vm.uiState.collectAsState()
                    SuperAdminScreen(
                        viewModel = vm,
                        uiState = state,
                        onBack = {},
                        onLogout = { logoutConfirmed.set(true) }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("super_admin_bottom_logout_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Super Admin Logout").assertIsDisplayed()
        composeRule.onNodeWithTag("super_admin_logout_confirm_button").performClick()
        composeRule.waitForIdle()

        assertTrue("Confirming bottom logout button dialog must invoke onLogout", logoutConfirmed.get())
    }

    @Test
    fun `merchant registration shop category dropdown selects standard and custom categories`() {
        val enStrings = AppLocalization.forLanguage("en")
        var submittedCategory: String? = null

        composeRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalAppStrings provides enStrings) {
                    AuthRegistrationScreen(
                        currentProfile = MerchantProfile(),
                        onRegisterSuccess = { _, _, _, _, _, category, _, _, _, _ ->
                            submittedCategory = category
                        },
                        onLoginSuccess = { _, _ -> }
                    )
                }
            }
        }

        composeRule.waitForIdle()

        // Fill required registration fields
        composeRule.onNodeWithTag("reg_shop_name_input").performScrollTo().performTextInput("Shree Organic Mart")
        composeRule.onNodeWithTag("reg_owner_name_input").performScrollTo().performTextInput("Kishor Patel")
        composeRule.onNodeWithTag("reg_mobile_input").performScrollTo().performTextInput("9825223119")
        composeRule.onNodeWithTag("reg_email_input").performScrollTo().performTextInput("owner@organicmart.in")
        composeRule.onNodeWithTag("reg_password_input").performScrollTo().performTextInput("SecurePass#123")
        composeRule.onNodeWithTag("reg_upi_input").performScrollTo().performTextInput("organicmart@okaxis")
        composeRule.onNodeWithTag("reg_security_pin_input").performScrollTo().performTextInput("1234")
        composeRule.waitForIdle()

        // Open Shop Category dropdown and select a standard category
        composeRule.onNodeWithTag("reg_shop_category_dropdown")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        val medicalCategory = ShopCategoryCatalog.defaultCategoryNames[3]
        composeRule.onNodeWithTag("reg_shop_category_option_$medicalCategory")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reg_shop_category_dropdown")
            .assertTextContains(enStrings.localizedShopCategory(medicalCategory))

        // Open dropdown again and choose Custom Category sentinel
        composeRule.onNodeWithTag("reg_shop_category_dropdown").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reg_shop_category_option___CUSTOM_CATEGORY__")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        // Custom category OutlinedTextField must appear and submit its trimmed value as finalCategory
        composeRule.onNodeWithTag("reg_custom_category_input")
            .performScrollTo()
            .assertIsDisplayed()
            .performTextInput("Organic Dairy")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("submit_registration_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        assertEquals("Organic Dairy", submittedCategory)
    }

    @Test
    fun `email OTP screen shows 10-minute validity banner, supports resend, and auto-verifies on 6th digit`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val server = MockSuperAdminLogoutServer(uid = "uid-sa-autosubmit", email = "autosubmit@mypay.pos")
        val baseUrl = "https://mock-sa-autosubmit.supabase.co"
        val anonKey = "anon-sa-autosubmit-key"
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

        runBlocking {
            val loginRes = vm.superAdminAuthController.loginSuperAdmin("autosubmit@mypay.pos", "StrongAdminPass#2026")
            assertTrue(loginRes.isSuccess)
            assertEquals(SuperAdminAuthStage.EMAIL_OTP_VERIFY, loginRes.getOrThrow())
        }
        shadowOf(Looper.getMainLooper()).idle()

        val unlocked = AtomicBoolean(false)
        val enStrings = AppLocalization.forLanguage("en")

        composeRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalAppStrings provides enStrings) {
                    val state by vm.uiState.collectAsState()
                    SuperAdminAuthScreen(
                        controller = vm.superAdminAuthController,
                        currentSession = state.authSession,
                        onBack = {},
                        onSignOutForSwitchAccount = {},
                        onUnlockedDashboard = { unlocked.set(true) }
                    )
                }
            }
        }

        composeRule.waitForIdle()

        // 10-minute validity banner & Resend Email OTP button must be visible (no 30s TOTP countdown or QR)
        composeRule.onNodeWithTag("super_admin_email_otp_validity_banner")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("super_admin_resend_email_otp_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        composeRule.waitUntil(5000L) {
            shadowOf(Looper.getMainLooper()).idle()
            server.otpSendCount.get() >= 2 && !vm.superAdminAuthController.uiState.value.isLoading
        }
        composeRule.waitForIdle()

        // Typing the 6-digit Email OTP auto-triggers verification without clicking Verify button
        composeRule.onNodeWithTag("super_admin_verify_otp_input")
            .performScrollTo()
            .performTextInput(server.expectedEmailOtp)

        composeRule.waitUntil(5000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.superAdminAuthController.uiState.value.canAccessDashboard && unlocked.get()
        }
        composeRule.waitForIdle()

        assertEquals(
            "Typing 6th Email OTP digit must auto-verify and unlock dashboard",
            SuperAdminAuthStage.VERIFIED_UNLOCKED,
            vm.superAdminAuthController.uiState.value.stage
        )
        assertTrue("isAdminLoggedIn must become true", vm.uiState.value.isAdminLoggedIn)
        assertTrue("onUnlockedDashboard callback must fire automatically", unlocked.get())
    }

    @Test
    fun `totp grace window accepts +-2 steps while preserving lastVerifiedStep replay protection`() = runBlocking {
        val secret = TotpCryptoEngine.generateBase32Secret(20)
        val baseTimeMs = 1_750_000_080_000L // clean middle of a 30s step
        val currentStep = TotpCryptoEngine.currentTimeStep(baseTimeMs)

        val minus2Code = TotpCryptoEngine.generateCode(secret, baseTimeMs - 60_000L)
        val minus1Code = TotpCryptoEngine.generateCode(secret, baseTimeMs - 30_000L)
        val plus2Code = TotpCryptoEngine.generateCode(secret, baseTimeMs + 60_000L)
        val minus3Code = TotpCryptoEngine.generateCode(secret, baseTimeMs - 90_000L)
        val plus3Code = TotpCryptoEngine.generateCode(secret, baseTimeMs + 90_000L)

        // Default windowSteps is now 2 (±2 steps = up to 90s grace window)
        assertEquals(2, TotpCryptoEngine.DEFAULT_WINDOW_STEPS)
        assertEquals(currentStep - 2L, TotpCryptoEngine.verifyCode(secret, minus2Code, timeMillis = baseTimeMs))
        assertEquals(currentStep - 1L, TotpCryptoEngine.verifyCode(secret, minus1Code, timeMillis = baseTimeMs))
        assertEquals(currentStep + 2L, TotpCryptoEngine.verifyCode(secret, plus2Code, timeMillis = baseTimeMs))
        assertNull("Step -3 must remain outside ±2 grace window", TotpCryptoEngine.verifyCode(secret, minus3Code, timeMillis = baseTimeMs))
        assertNull("Step +3 must remain outside ±2 grace window", TotpCryptoEngine.verifyCode(secret, plus3Code, timeMillis = baseTimeMs))

        // Replay protection: once currentStep is verified, currentStep and older (-1, -2) steps MUST be rejected
        assertNull(
            "Replaying step -2 after currentStep verified must be blocked",
            TotpCryptoEngine.verifyCode(secret, minus2Code, timeMillis = baseTimeMs, lastVerifiedStep = currentStep)
        )
        assertNull(
            "Replaying step -1 after currentStep verified must be blocked",
            TotpCryptoEngine.verifyCode(secret, minus1Code, timeMillis = baseTimeMs, lastVerifiedStep = currentStep)
        )

        // Also verify via TotpModuleController local flow
        val app = ApplicationProvider.getApplicationContext<Application>()
        var nowMs = baseTimeMs
        val offlineService = SupabaseTotpService(supabaseUrlProvider = { "" }, supabaseAnonKeyProvider = { "" })
        val controller = TotpModuleController(
            context = app,
            cloudService = offlineService,
            vaultStore = TotpVaultStore(app, EphemeralAesGcmCipherProvider()),
            clockMillis = { nowMs }
        )
        val enrolled = controller.startEnrollment(userKey = "uid-skew-grace", accountLabel = "skew@mypay.pos").getOrThrow()
        val enrollCode = TotpCryptoEngine.generateCode(enrolled.secret, nowMs - 60_000L) // -2 step accepted on enroll
        assertTrue(controller.confirmEnrollment(userKey = "uid-skew-grace", verificationCode = enrollCode).isSuccess)

        // Advance clock by 90s so an OTP generated 60s earlier (-2 steps) is still newer than lastVerifiedStep
        nowMs += 90_000L
        val delayedOtp = TotpCryptoEngine.generateCode(enrolled.secret, nowMs - 60_000L)
        assertTrue("Local verify should accept -2 step code within grace window", controller.verifyCode(userKey = "uid-skew-grace", inputCode = delayedOtp).isSuccess)
        assertTrue("Replaying the same -2 step code must fail", controller.verifyCode(userKey = "uid-skew-grace", inputCode = delayedOtp).isFailure)
    }

    @Test
    fun `pullSuperAdminGlobalData loads all 6 datasets without merchantId, maps shop_categories columns, clears empty merchants, and works via Refresh button`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        val merchantsPayload = java.util.concurrent.atomic.AtomicReference(
            """[{"merchant_id":"M-LIVE-01","store_name":"Live Kirana","owner_name":"Ramesh","mobile_number":"9825000001","email":"live@kirana.in","upi_vpa":"live@okaxis","category":"Kirana","active_plan":"Vyapar Pro","is_trial_active":false,"days_remaining":45,"referral_count":2,"status":"ACTIVE"}]"""
        )
        val merchantsHitCount = AtomicInteger(0)
        val plansHitCount = AtomicInteger(0)
        val referralsHitCount = AtomicInteger(0)
        val sbiHitCount = AtomicInteger(0)
        val categoriesHitCount = AtomicInteger(0)
        val auditHitCount = AtomicInteger(0)

        val pulledMerchants = java.util.concurrent.atomic.AtomicReference<List<com.MyPay.pos.data.model.AdminMerchantAudit>>(emptyList())
        val pulledPlans = java.util.concurrent.atomic.AtomicReference<List<com.MyPay.pos.data.model.SubscriptionPlan>>(emptyList())
        val pulledReferrals = java.util.concurrent.atomic.AtomicReference<List<com.MyPay.pos.data.model.ReferralScheme>>(emptyList())
        val pulledSbi = java.util.concurrent.atomic.AtomicReference<com.MyPay.pos.data.model.PlatformSbiSettings?>(null)
        val pulledCategories = java.util.concurrent.atomic.AtomicReference<List<com.MyPay.pos.data.model.ShopCategoryOption>>(emptyList())
        val pulledAudits = java.util.concurrent.atomic.AtomicReference<List<com.MyPay.pos.data.model.AuditLogEntry>>(emptyList())

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                fun resp(json: String) = Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(json.toResponseBody(jsonMedia)).build()
                when {
                    path.endsWith("/rest/v1/merchants") -> {
                        merchantsHitCount.incrementAndGet()
                        resp(merchantsPayload.get())
                    }
                    path.endsWith("/rest/v1/subscription_plans") -> {
                        plansHitCount.incrementAndGet()
                        resp("""[{"id":"plan_pro","name":"Vyapar Pro","price":499,"duration_days":90,"badge":"POPULAR","description":"Full POS","features":["Cloud"]}]""")
                    }
                    path.endsWith("/rest/v1/referral_schemes") -> {
                        referralsHitCount.incrementAndGet()
                        resp("""[{"id":"ref_1","title":"Refer 3","target_referrals":3,"reward_days":30,"reward_description":"Free 30 days","is_active":true}]""")
                    }
                    path.endsWith("/functions/v1/manage_platform_settings") ||
                        path.endsWith("/rest/v1/rpc/manage_platform_settings") -> {
                        sbiHitCount.incrementAndGet()
                        resp("""{"setting_key":"sbi_settlement","sbi_account":"39988776655","sbi_ifsc":"SBIN0001234","sbi_branch":"Ahmedabad Main"}""")
                    }
                    path.endsWith("/rest/v1/shop_categories") -> {
                        categoriesHitCount.incrementAndGet()
                        resp(
                            """[
                                {"id":"cat1","category_name":"Kirana Store","category_name_gu":"કરિયાણાની દુકાન","category_name_en":"Kirana Store","is_active":true,"sort_order":1},
                                {"id":"cat2","category_name":"Dairy Parlour","is_active":true,"sort_order":2}
                            ]"""
                        )
                    }
                    path.endsWith("/rest/v1/audit_logs") -> {
                        auditHitCount.incrementAndGet()
                        resp("""[{"id":"aud-1","actor_uid":"uid-sa","actor_role":"SUPER_ADMIN","action":"LOGIN_OTP","target_table":"platform_admins","target_id":"uid-sa","merchant_id":"","status":"SUCCESS","created_at":1750000000000}]""")
                    }
                    else -> resp("[]")
                }
            }
            .build()

        val vm = PosViewModel(app)
        val baseUrl = "https://mock-sa-global.supabase.co"
        val anonKey = "anon-sa-global-key"
        val syncManager = SupabaseSyncManager(
            context = app,
            repository = vm.repository,
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined),
            okHttpClient = client,
            supabaseUrlProvider = { baseUrl },
            supabaseAnonKeyProvider = { anonKey },
            accessTokenProvider = { "valid-super-admin-jwt" },
            authUidProvider = { "uid-sa-global" },
            activeShopCategoryProvider = { "" },
            onPlansPulled = { pulledPlans.set(it) },
            onReferralsPulled = { pulledReferrals.set(it) },
            onPlatformSettingsPulled = { pulledSbi.set(it) },
            onAdminMerchantsPulled = { pulledMerchants.set(it) },
            onShopCategoriesPulled = { pulledCategories.set(it) },
            onAuditLogsPulled = { pulledAudits.set(it) },
            callbackDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
        )
        vm.supabaseSyncManager = syncManager

        // 1. Dedicated Super Admin has NO merchantId, yet pullSuperAdminGlobalData() pulls all 6 datasets!
        runBlocking {
            assertTrue("pullSuperAdminGlobalData must succeed without merchantId", syncManager.pullSuperAdminGlobalData())
        }
        assertEquals(1, merchantsHitCount.get())
        assertEquals(1, plansHitCount.get())
        assertEquals(1, referralsHitCount.get())
        assertEquals(1, sbiHitCount.get())
        assertEquals(1, categoriesHitCount.get())
        assertEquals(1, auditHitCount.get())

        assertEquals(1, pulledMerchants.get().size)
        assertEquals("Live Kirana", pulledMerchants.get().first().storeName)
        assertEquals(1, pulledPlans.get().size)
        assertEquals(1, pulledReferrals.get().size)
        assertEquals("39988776655", pulledSbi.get()?.sbiAccount)
        assertEquals(1, pulledAudits.get().size)

        // 2. shop_categories column mapping: category_name_gu / category_name_en + category_name fallback
        val cats = pulledCategories.get()
        assertEquals(2, cats.size)
        assertEquals("કરિયાણાની દુકાન", cats[0].labelGu)
        assertEquals("Kirana Store", cats[0].labelEn)
        assertEquals("Dairy Parlour", cats[1].labelGu)
        assertEquals("Dairy Parlour", cats[1].labelEn)

        // 3. Deleting the last merchant returns [] -> pullAdminMerchantsInternal MUST clear UI list (emptyList)
        merchantsPayload.set("[]")
        runBlocking {
            assertTrue(syncManager.pullAdminMerchantsInternal())
        }
        assertTrue("Empty server response must clear cached admin merchants", pulledMerchants.get().isEmpty())

        // 4. Clicking Refresh button in SuperAdminScreen top bar triggers pullSuperAdminGlobalData()
        val enStrings = AppLocalization.forLanguage("en")
        composeRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalAppStrings provides enStrings) {
                    val state by vm.uiState.collectAsState()
                    SuperAdminScreen(
                        viewModel = vm,
                        uiState = state,
                        onBack = {},
                        onLogout = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val beforeRefreshHits = plansHitCount.get()
        composeRule.onNodeWithTag("super_admin_refresh_button")
            .assertIsDisplayed()
            .performClick()

        composeRule.waitUntil(5000L) {
            shadowOf(Looper.getMainLooper()).idle()
            plansHitCount.get() > beforeRefreshHits && auditHitCount.get() >= 2
        }
        assertTrue("Manual Refresh button must invoke pullSuperAdminGlobalData()", plansHitCount.get() > beforeRefreshHits)
    }

    @Test
    fun `SBI uses RPC directly without blank reset, license duration clears old key and sends p_license_key, and confirmed revenue card renders`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        val sbiRpcPaths = java.util.Collections.synchronizedList(mutableListOf<String>())
        val licensePayloads = java.util.Collections.synchronizedList(mutableListOf<String>())
        val returnBlankSbi = java.util.concurrent.atomic.AtomicBoolean(false)
        val return404ForRevenueRpc = java.util.concurrent.atomic.AtomicBoolean(false)

        val pulledSbi = java.util.concurrent.atomic.AtomicReference<com.MyPay.pos.data.model.PlatformSbiSettings?>(null)
        val pulledRevenue = java.util.concurrent.atomic.AtomicReference<Pair<Double, Int>>(0.0 to 0)

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val bodyStr = req.body?.let { body ->
                    val buf = okio.Buffer()
                    body.writeTo(buf)
                    buf.readUtf8()
                }.orEmpty()
                fun resp(json: String, code: Int = 200) = Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(code).message(if (code == 200) "OK" else "ERR")
                    .body(json.toResponseBody(jsonMedia)).build()

                when {
                    path.contains("manage_platform_settings") -> {
                        sbiRpcPaths.add(path)
                        if (returnBlankSbi.get()) {
                            resp("""{"setting_key":"sbi_settlement","sbi_account":"","sbi_ifsc":"","sbi_branch":""}""")
                        } else {
                            resp("""{"setting_key":"sbi_settlement","sbi_account":"44556677889","sbi_ifsc":"SBIN0007788","sbi_branch":"Rajkot Main"}""")
                        }
                    }
                    path.endsWith("/rest/v1/rpc/get_super_admin_revenue_summary") -> {
                        if (return404ForRevenueRpc.get()) {
                            resp("""{"message":"Not Found"}""", 404)
                        } else {
                            resp("""{"confirmed_amount":1998.0,"confirmed_count":3}""")
                        }
                    }
                    path.endsWith("/rest/v1/license_payments_and_keys") -> {
                        resp(
                            """[
                                {"amount":499,"status":"CONFIRMED","record_type":"UTR_PAYMENT"},
                                {"amount":999,"status":"PAID","record_type":"UTR_PAYMENT"},
                                {"amount":500,"status":"SUBMITTED","record_type":"UTR_PAYMENT"}
                            ]"""
                        )
                    }
                    path.contains("manage_license_payment") -> {
                        licensePayloads.add(bodyStr)
                        val obj = org.json.JSONObject(bodyStr)
                        val requestedKey = obj.optString("p_license_key", "FALLBACK-KEY")
                        resp("""{"ok":true,"license_key":"$requestedKey"}""")
                    }
                    else -> resp("[]")
                }
            }
            .build()

        val vm = PosViewModel(app)
        val syncManager = SupabaseSyncManager(
            context = app,
            repository = vm.repository,
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined),
            okHttpClient = client,
            supabaseUrlProvider = { "https://mock-sa-fixes.supabase.co" },
            supabaseAnonKeyProvider = { "anon-sa-fixes" },
            accessTokenProvider = { "valid-super-admin-jwt" },
            authUidProvider = { "uid-sa-fixes" },
            onPlatformSettingsPulled = { pulledSbi.set(it) },
            onRevenueSummaryPulled = { amt, cnt -> pulledRevenue.set(amt to cnt) },
            callbackDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
        )

        // 1. SBI update & pull MUST hit /rest/v1/rpc/manage_platform_settings directly (never /functions/v1/)
        runBlocking {
            val updateRes = syncManager.updatePlatformSettingsViaEndpoint(
                com.MyPay.pos.data.model.PlatformSbiSettings("sbi_settlement", "44556677889", "SBIN0007788", "Rajkot Main")
            )
            assertTrue("Direct RPC SBI update must succeed", updateRes.success)
            assertTrue("Direct RPC SBI pull must succeed", syncManager.pullPlatformSettingsViaEndpoint())
        }
        assertTrue(
            "All manage_platform_settings calls must go directly to /rest/v1/rpc/manage_platform_settings",
            sbiRpcPaths.isNotEmpty() && sbiRpcPaths.all { it.endsWith("/rest/v1/rpc/manage_platform_settings") }
        )
        assertEquals("44556677889", pulledSbi.get()?.sbiAccount)

        // Blank sbi_account from server must NEVER overwrite previously saved SBI settings
        returnBlankSbi.set(true)
        runBlocking {
            assertTrue(syncManager.pullPlatformSettingsViaEndpoint())
        }
        assertEquals("Saved SBI account must remain intact on blank pull", "44556677889", pulledSbi.get()?.sbiAccount)

        // 2. Revenue summary: RPC path + fallback sum of confirmed/paid rows
        runBlocking {
            val rpcPair = syncManager.pullSuperAdminRevenueSummary()
            assertEquals(1998.0, rpcPair.first, 0.01)
            assertEquals(3, rpcPair.second)
        }
        assertEquals(1998.0, pulledRevenue.get().first, 0.01)
        assertEquals(3, pulledRevenue.get().second)

        return404ForRevenueRpc.set(true)
        runBlocking {
            val fallbackPair = syncManager.pullSuperAdminRevenueSummary()
            assertEquals(1498.0, fallbackPair.first, 0.01)
            assertEquals(2, fallbackPair.second)
        }

        // 3. License key generator endpoint passes exact duration-prefixed p_license_key
        runBlocking {
            val res = syncManager.generateLicenseKeyViaEndpoint(
                planId = "3_MONTH",
                planName = "3 Months Pro",
                durationDays = 90,
                amount = 499.0,
                licenseKey = "3MONTH-MYPAY-4321"
            )
            assertTrue(res.isSuccess)
            assertEquals("3MONTH-MYPAY-4321", res.getOrNull())
        }
        assertTrue(
            "Server payload must include p_license_key",
            licensePayloads.any { it.contains("\"p_license_key\":\"3MONTH-MYPAY-4321\"") }
        )

        // 4. UI verification: Confirmed Revenue side-by-side with Merchants, duration tap clears old key, Top bar aligned
        val uiStateField = PosViewModel::class.java.getDeclaredField("_uiState")
        uiStateField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val uiStateFlow = uiStateField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.MyPay.pos.ui.viewmodel.PosUiState>
        uiStateFlow.value = uiStateFlow.value.copy(
            isAdminLoggedIn = true,
            confirmedSubscriptionAmount = 1998.0,
            confirmedSubscriptionCount = 3,
            platformAdminStatus = com.MyPay.pos.data.model.PlatformAdminStatus(
                isPlatformAdmin = true,
                role = com.MyPay.pos.security.PlatformAdminRole.SUPER_ADMIN,
                aal = "aal2",
                isAal2 = true
            )
        )

        val enStrings = AppLocalization.forLanguage("en")
        composeRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalAppStrings provides enStrings) {
                    val state by vm.uiState.collectAsState()
                    SuperAdminScreen(
                        viewModel = vm,
                        uiState = state,
                        onBack = {},
                        onLogout = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("super_admin_top_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("super_admin_verified_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_metric_confirmed_revenue_card").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_metric_merchants_card").assertIsDisplayed()
        composeRule.onNodeWithText("Subscriber Confirmed Amount").assertIsDisplayed()
        composeRule.onNodeWithText("₹1998").assertIsDisplayed()
        composeRule.onNodeWithText("3 Confirmed Plans").assertIsDisplayed()

        // Switch to Tab 2 (Key Generator) to test License Key Generator
        composeRule.onNodeWithTag("super_admin_tab_2")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        // Generate 1 Month key, verify box appears, then tap 3 Months -> old key box MUST clear immediately
        composeRule.onNodeWithTag("generate_license_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("generated_license_key_box")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("license_duration_3_MONTH")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("generated_license_key_box").assertDoesNotExist()
        assertEquals("", vm.uiState.value.generatedLicenseKey)

        // Generating after selecting 3 Months must produce a 3MONTH-MYPAY- prefixed key
        composeRule.onNodeWithTag("generate_license_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("generated_license_key_box")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("3MONTH-MYPAY-", substring = true).assertExists()
    }

    @Test
    fun `switching between all 6 Super Admin tabs renders each section cleanly and handles UTR queue RPCs`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        val capturedLicenseActions = java.util.Collections.synchronizedList(mutableListOf<String>())
        val pulledUtrList = java.util.concurrent.atomic.AtomicReference<List<com.MyPay.pos.data.model.UtrPaymentReviewItem>>(emptyList())

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val bodyStr = req.body?.let { body ->
                    val buf = okio.Buffer()
                    body.writeTo(buf)
                    buf.readUtf8()
                }.orEmpty()
                fun resp(json: String) = Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(json.toResponseBody(jsonMedia)).build()

                when {
                    path.endsWith("/rest/v1/rpc/manage_license_payment") -> {
                        val obj = org.json.JSONObject(bodyStr)
                        val action = obj.optString("p_action", "")
                        capturedLicenseActions.add("$action:${obj.optString("p_license_key", "")}:${obj.optString("p_merchant_id", "")}")
                        when (action) {
                            "LIST_UTR" -> resp(
                                """[
                                    {"id":"UTR-101","merchant_id":"M-EXP-1","store_name":"Patel Mart","owner_name":"Kiran","mobile_number":"9825112233","plan_id":"plan_pro","plan_name":"1 Year Pro","amount":999,"duration_days":365,"utr_number":"428910023456","status":"SUBMITTED","created_at":1750000000000}
                                ]"""
                            )
                            else -> resp("""{"ok":true,"status":"$action"}""")
                        }
                    }
                    else -> resp("[]")
                }
            }
            .build()

        val vm = PosViewModel(app)
        val syncManager = SupabaseSyncManager(
            context = app,
            repository = vm.repository,
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined),
            okHttpClient = client,
            supabaseUrlProvider = { "https://mock-sa-tabs.supabase.co" },
            supabaseAnonKeyProvider = { "anon-sa-tabs" },
            accessTokenProvider = { "valid-super-admin-jwt" },
            authUidProvider = { "uid-sa-tabs" },
            onUtrPaymentsPulled = { pulledUtrList.set(it) },
            callbackDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
        )

        // Verify backend UTR list + Approve/Reject RPCs
        runBlocking {
            val list = syncManager.pullUtrPaymentsList()
            assertEquals(1, list.size)
            assertEquals("UTR-101", list.first().id)
            assertEquals("428910023456", list.first().utrNumber)

            val approveRes = syncManager.reviewUtrPaymentViaEndpoint("UTR-101", "M-EXP-1", approve = true)
            assertTrue(approveRes.success)
            val rejectRes = syncManager.reviewUtrPaymentViaEndpoint("UTR-101", "M-EXP-1", approve = false, reason = "Invalid UTR")
            assertTrue(rejectRes.success)
        }
        assertTrue(capturedLicenseActions.any { it.startsWith("LIST_UTR:") })
        assertTrue(capturedLicenseActions.any { it == "APPROVE_UTR:UTR-101:M-EXP-1" })
        assertTrue(capturedLicenseActions.any { it == "REJECT_UTR:UTR-101:M-EXP-1" })

        // Seed verified Super Admin UI state with an expiring merchant, pending UTR, and audit log
        val uiStateField = PosViewModel::class.java.getDeclaredField("_uiState")
        uiStateField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val uiStateFlow = uiStateField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.MyPay.pos.ui.viewmodel.PosUiState>
        uiStateFlow.value = uiStateFlow.value.copy(
            isAdminLoggedIn = true,
            confirmedSubscriptionAmount = 2499.0,
            confirmedSubscriptionCount = 4,
            utrPaymentQueue = pulledUtrList.get(),
            auditLogs = listOf(
                com.MyPay.pos.data.model.AuditLogEntry(
                    id = "aud-tab-1",
                    actorAuthUid = "uid-sa",
                    actorRole = "SUPER_ADMIN",
                    action = "APPROVE_UTR",
                    targetTable = "license_payments_and_keys",
                    targetId = "UTR-101",
                    merchantId = "M-EXP-1",
                    status = "SUCCESS",
                    createdAt = 1750000000000L
                )
            ),
            platformAdminStatus = com.MyPay.pos.data.model.PlatformAdminStatus(
                isPlatformAdmin = true,
                role = com.MyPay.pos.security.PlatformAdminRole.SUPER_ADMIN,
                aal = "aal2",
                isAal2 = true
            )
        )

        val merchantsField = PosViewModel::class.java.getDeclaredField("_adminMerchants")
        merchantsField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val merchantsFlow = merchantsField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<List<com.MyPay.pos.data.model.AdminMerchantAudit>>
        merchantsFlow.value = listOf(
            com.MyPay.pos.data.model.AdminMerchantAudit(
                id = "M-EXP-1",
                storeName = "Patel Mart",
                ownerName = "Kiran",
                mobileNumber = "9825112233",
                upiId = "patel@okaxis",
                category = "Kirana",
                plan = "7-Day Free Trial",
                isTrial = true,
                expiry = "3 days left",
                daysRemaining = 3,
                referrals = 1,
                status = "ACTIVE"
            )
        )

        val enStrings = AppLocalization.forLanguage("en")
        composeRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalAppStrings provides enStrings) {
                    val state by vm.uiState.collectAsState()
                    SuperAdminScreen(
                        viewModel = vm,
                        uiState = state,
                        onBack = {},
                        onLogout = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Verify exact 6-tab order: Merchants, Item Catalog, Key Generator, Plans, Referrals, Audit & Reset
        composeRule.onNodeWithTag("super_admin_tab_row").assertIsDisplayed()
        composeRule.onNodeWithTag("super_admin_tab_0").performScrollTo().assertTextContains("Merchants")
        composeRule.onNodeWithTag("super_admin_tab_1").performScrollTo().assertTextContains("Item Catalog")
        composeRule.onNodeWithTag("super_admin_tab_2").performScrollTo().assertTextContains("Key Generator")
        composeRule.onNodeWithTag("super_admin_tab_3").performScrollTo().assertTextContains("Plans")
        composeRule.onNodeWithTag("super_admin_tab_4").performScrollTo().assertTextContains("Referrals")
        composeRule.onNodeWithTag("super_admin_tab_5").performScrollTo().assertTextContains("Audit & Reset")
        composeRule.onNodeWithTag("super_admin_tab_6").assertDoesNotExist()
        composeRule.onNodeWithTag("super_admin_tab_utr_badge").assertDoesNotExist()

        // Tab 0 — Merchants (default): Expiring filter + WhatsApp Remind visible
        composeRule.onNodeWithTag("admin_merchant_audit_table").assertIsDisplayed()
        composeRule.onNodeWithTag("merchant_filter_EXPIRING").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("merchant_whatsapp_remind_M-EXP-1").performScrollTo().assertIsDisplayed()

        // Tab 1 — Item Catalog (Global Shop-Type Master Item List Upload)
        composeRule.onNodeWithTag("super_admin_tab_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_global_catalog_upload_card").performScrollTo().assertIsDisplayed()

        // Tab 2 — Key Generator (Pending UTR Approvals card removed; only License Generator remains)
        composeRule.onNodeWithTag("super_admin_tab_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_utr_approvals_card").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_utr_pending_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_license_generator_card").performScrollTo().assertIsDisplayed()

        // Tab 3 — Plans
        composeRule.onNodeWithTag("super_admin_tab_3").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_plans_card").performScrollTo().assertIsDisplayed()

        // Tab 4 — Referrals (SBI Bank tab removed completely)
        composeRule.onNodeWithTag("super_admin_tab_4").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_referrals_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("admin_sbi_card").assertDoesNotExist()

        // Tab 5 — Audit & Reset
        composeRule.onNodeWithTag("super_admin_tab_5").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_audit_logs_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("admin_system_reset_card").performScrollTo().assertIsDisplayed()

        // Bottom logout button stays pinned across tabs
        composeRule.onNodeWithTag("super_admin_bottom_logout_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `SBI settlement update parses server response, guards stale pulls, surfaces PG errors, and shows dismissible banner`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        val capturedUpdateBodies = java.util.Collections.synchronizedList(mutableListOf<String>())
        val pulledSbiHistory = java.util.Collections.synchronizedList(mutableListOf<com.MyPay.pos.data.model.PlatformSbiSettings>())
        val failNextUpdate = java.util.concurrent.atomic.AtomicBoolean(false)
        val returnOlderPull = java.util.concurrent.atomic.AtomicBoolean(false)

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val bodyStr = req.body?.let { body ->
                    val buf = okio.Buffer()
                    body.writeTo(buf)
                    buf.readUtf8()
                }.orEmpty()
                fun resp(json: String, code: Int = 200) = Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(code).message(if (code in 200..299) "OK" else "ERR")
                    .body(json.toResponseBody(jsonMedia)).build()

                when {
                    path.endsWith("/rest/v1/rpc/manage_platform_settings") -> {
                        val obj = org.json.JSONObject(bodyStr)
                        val action = obj.optString("p_action", "")
                        if (action == "UPDATE") {
                            capturedUpdateBodies.add(bodyStr)
                            if (failNextUpdate.get()) {
                                resp(
                                    """{"message":"Super Admin session expired","hint":"Re-verify 6-digit Email OTP"}""",
                                    403
                                )
                            } else {
                                resp(
                                    """{
                                        "setting_key":"sbi_settlement",
                                        "sbi_account":"${obj.optString("p_sbi_account")}",
                                        "sbi_ifsc":"${obj.optString("p_sbi_ifsc")}",
                                        "sbi_branch":"${obj.optString("p_sbi_branch")} (Verified)",
                                        "updated_at":"2026-11-23T05:00:00Z"
                                    }"""
                                )
                            }
                        } else {
                            if (returnOlderPull.get()) {
                                resp(
                                    """{
                                        "setting_key":"sbi_settlement",
                                        "sbi_account":"1111111111",
                                        "sbi_ifsc":"SBIN0000001",
                                        "sbi_branch":"Old Stale Branch",
                                        "updated_at":"2026-11-23T04:00:00Z"
                                    }"""
                                )
                            } else {
                                resp(
                                    """{
                                        "setting_key":"sbi_settlement",
                                        "sbi_account":"77889900112",
                                        "sbi_ifsc":"SBIN0005566",
                                        "sbi_branch":"Vadodara Main (Verified)",
                                        "updated_at":"2026-11-23T05:00:00Z"
                                    }"""
                                )
                            }
                        }
                    }
                    else -> resp("[]")
                }
            }
            .build()

        val vm = PosViewModel(app)
        val syncManager = SupabaseSyncManager(
            context = app,
            repository = vm.repository,
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined),
            okHttpClient = client,
            supabaseUrlProvider = { "https://mock-sbi-fix.supabase.co" },
            supabaseAnonKeyProvider = { "anon-sbi-fix" },
            accessTokenProvider = { "valid-super-admin-jwt" },
            authUidProvider = { "uid-sbi-fix" },
            onPlatformSettingsPulled = { pulledSbiHistory.add(it) },
            callbackDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
        )

        // 1. Update uppercases IFSC, immediately invokes onPlatformSettingsPulled with server-confirmed values
        runBlocking {
            val res = syncManager.updatePlatformSettingsViaEndpoint(
                com.MyPay.pos.data.model.PlatformSbiSettings("sbi_settlement", " 77889900112 ", " sbin0005566 ", " Vadodara Main ")
            )
            assertTrue(res.ok)
            assertEquals("SBI settings saved", res.message)
        }
        assertTrue(capturedUpdateBodies.first().contains("\"p_sbi_ifsc\":\"SBIN0005566\""))
        assertEquals(1, pulledSbiHistory.size)
        assertEquals("77889900112", pulledSbiHistory.last().sbiAccount)
        assertEquals("SBIN0005566", pulledSbiHistory.last().sbiIfsc)
        assertEquals("Vadodara Main (Verified)", pulledSbiHistory.last().sbiBranch)

        // 2. Older background pull MUST NOT overwrite newer SBI settings
        returnOlderPull.set(true)
        runBlocking {
            assertTrue(syncManager.pullPlatformSettingsViaEndpoint())
        }
        assertEquals("Older pull must be ignored by timestamp guard", 1, pulledSbiHistory.size)
        assertEquals("77889900112", pulledSbiHistory.last().sbiAccount)

        // 3. Non-2xx response extracts PostgreSQL message + hint cleanly
        failNextUpdate.set(true)
        runBlocking {
            val errRes = syncManager.updatePlatformSettingsViaEndpoint(
                com.MyPay.pos.data.model.PlatformSbiSettings("sbi_settlement", "9999999999", "sbin0009999", "Test")
            )
            assertFalse(errRes.ok)
            assertTrue("Expected PG message in error: ${errRes.message}", errRes.message.contains("Super Admin session expired"))
            assertTrue("Expected PG hint in error: ${errRes.message}", errRes.message.contains("Re-verify 6-digit Email OTP"))
        }

        // 4. UI verification: status/error banner renders, dismisses, and SBI edit fields preserve user typing across recompositions
        val uiStateField = PosViewModel::class.java.getDeclaredField("_uiState")
        uiStateField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val uiStateFlow = uiStateField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.MyPay.pos.ui.viewmodel.PosUiState>
        uiStateFlow.value = uiStateFlow.value.copy(
            isAdminLoggedIn = true,
            sbiAccount = "77889900112",
            sbiIfsc = "SBIN0005566",
            sbiBranch = "Vadodara Main",
            lastSuccessMessage = "⛔ SBI Update Failed: Super Admin session expired (Re-verify 6-digit Email OTP)",
            platformAdminStatus = com.MyPay.pos.data.model.PlatformAdminStatus(
                isPlatformAdmin = true,
                role = com.MyPay.pos.security.PlatformAdminRole.SUPER_ADMIN,
                aal = "aal1",
                isAal2 = false
            )
        )

        val enStrings = AppLocalization.forLanguage("en")
        composeRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalAppStrings provides enStrings) {
                    val state by vm.uiState.collectAsState()
                    SuperAdminScreen(
                        viewModel = vm,
                        uiState = state,
                        onBack = {},
                        onLogout = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Error banner visible at top of active tab and dismissible
        composeRule.onNodeWithTag("super_admin_status_banner").assertIsDisplayed()
        composeRule.onNodeWithText("⛔ SBI Update Failed: Super Admin session expired", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("super_admin_status_banner_dismiss").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("super_admin_status_banner").assertDoesNotExist()

        // SBI Bank tab is removed from SuperAdminScreen; Tab 4 is now Referrals
        composeRule.onNodeWithTag("admin_sbi_card").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_sbi_edit_button").assertDoesNotExist()

        // Simulate background recomposition updating status message and verify success banner renders
        uiStateFlow.value = uiStateFlow.value.copy(
            sbiAccount = "99998888777",
            lastSuccessMessage = "✅ SBI settings saved"
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("super_admin_status_banner").assertIsDisplayed()
        composeRule.onNodeWithText("✅ SBI settings saved").assertIsDisplayed()
    }
}
