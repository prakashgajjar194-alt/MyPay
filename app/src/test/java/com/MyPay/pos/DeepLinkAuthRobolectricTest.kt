package com.MyPay.pos

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Looper
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.repository.PosRepository
import com.MyPay.pos.data.sync.AuthCallbackException
import com.MyPay.pos.data.sync.SignUpOutcome
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.security.RegistrationFlowStatus
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DeepLinkAuthRobolectricTest {

    private fun buildTestJwt(
        sub: String = "uid-deeplink-1",
        email: String = "deeplink@shop.in",
        aal: String = "aal1",
        expOffsetSeconds: Long = 3600L
    ): String {
        val header = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val exp = (System.currentTimeMillis() / 1000L) + expOffsetSeconds
        val payloadJson = """{"sub":"$sub","email":"$email","aal":"$aal","exp":$exp,"role":"authenticated"}"""
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(payloadJson.toByteArray())
        return "$header.$payload.sig"
    }

    @Test
    fun `manifest registers singleTop MainActivity intent filter for com_mypay_pos auth callback only`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val pm = app.packageManager

        val validIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("com.mypay.pos://auth/callback#access_token=tok&refresh_token=ref&type=signup")
        ).addCategory(Intent.CATEGORY_BROWSABLE)

        @Suppress("DEPRECATION")
        val resolved = pm.queryIntentActivities(validIntent, PackageManager.MATCH_DEFAULT_ONLY)
        assertTrue(
            "Expected MainActivity to resolve com.mypay.pos://auth/callback",
            resolved.any { it.activityInfo.name == MainActivity::class.java.name }
        )

        val componentName = android.content.ComponentName(app, MainActivity::class.java)
        @Suppress("DEPRECATION")
        val activityInfo = pm.getActivityInfo(componentName, 0)
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TOP, activityInfo.launchMode)

        val invalidIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("com.mypay.pos://untrusted/steal_token")
        ).addCategory(Intent.CATEGORY_BROWSABLE)
        @Suppress("DEPRECATION")
        val unresolved = pm.queryIntentActivities(invalidIntent, PackageManager.MATCH_DEFAULT_ONLY)
        assertFalse(
            "Untrusted host/path must not match auth callback intent-filter",
            unresolved.any { it.activityInfo.name == MainActivity::class.java.name }
        )
    }

    @Test
    fun `main activity captures auth deep link in onCreate and onNewIntent while ignoring unrelated uris`() {
        val coldUri = Uri.parse("com.mypay.pos://auth/callback#access_token=jwt-cold&refresh_token=ref-cold&type=signup")
        val coldIntent = Intent(Intent.ACTION_VIEW, coldUri)

        val controller = Robolectric.buildActivity(MainActivity::class.java, coldIntent).create()
        val activity = controller.get()
        assertEquals(coldUri, activity.pendingDeepLinkUri)

        // Ignored URI does not overwrite pending auth callback
        controller.newIntent(Intent(Intent.ACTION_VIEW, Uri.parse("com.mypay.pos://other/screen")))
        assertEquals(coldUri, activity.pendingDeepLinkUri)

        // Valid onNewIntent replaces/updates the deep link intent & URI
        val warmUri = Uri.parse("com.mypay.pos://auth/callback?token_hash=hash-999&type=signup")
        val warmIntent = Intent(Intent.ACTION_VIEW, warmUri)
        controller.newIntent(warmIntent)
        assertEquals(warmUri, activity.intent?.data)
        assertEquals(warmUri, activity.pendingDeepLinkUri)
    }

    @Test
    fun `deep link parser handles implicit fragment, token_hash verify, PKCE code exchange, expired tokens, and errors`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("mypay_auth_session_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val validJwt = buildTestJwt(sub = "uid-imp-1", email = "imp@shop.in")
        val pkceJwt = buildTestJwt(sub = "uid-pkce-2", email = "pkce@shop.in")
        val otpJwt = buildTestJwt(sub = "uid-otp-3", email = "otp@shop.in")
        val refreshedJwt = buildTestJwt(sub = "uid-ref-4", email = "refreshed@shop.in")

        var capturedSignUpJson = ""
        var capturedVerifyJson = ""
        var capturedPkceJson = ""

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val grantType = req.url.queryParameter("grant_type").orEmpty()
                val rawBody = okio.Buffer().also { req.body?.writeTo(it) }.readUtf8()

                val (code, respBody) = when {
                    path.endsWith("/auth/v1/signup") -> {
                        capturedSignUpJson = rawBody
                        200 to """{"id":"uid-pkce-2","email":"pkce@shop.in","confirmation_sent_at":"2026-11-15T10:00:00Z","identities":[{"id":"id-pkce"}]}"""
                    }
                    path.endsWith("/auth/v1/verify") -> {
                        capturedVerifyJson = rawBody
                        200 to """{"access_token":"$otpJwt","refresh_token":"ref-otp","expires_in":3600,"user":{"id":"uid-otp-3","email":"otp@shop.in"}}"""
                    }
                    path.endsWith("/auth/v1/token") && grantType == "pkce" -> {
                        capturedPkceJson = rawBody
                        200 to """{"access_token":"$pkceJwt","refresh_token":"ref-pkce","expires_in":3600,"user":{"id":"uid-pkce-2","email":"pkce@shop.in"}}"""
                    }
                    path.endsWith("/auth/v1/token") && grantType == "refresh_token" -> {
                        200 to """{"access_token":"$refreshedJwt","refresh_token":"ref-new-4","expires_in":3600,"user":{"id":"uid-ref-4","email":"refreshed@shop.in"}}"""
                    }
                    else -> 400 to """{"error":"unexpected endpoint"}"""
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("Mock")
                    .body(respBody.toResponseBody(null))
                    .build()
            }
            .build()

        val authMgr = SupabaseAuthManager(
            context = context,
            okHttpClient = mockClient,
            supabaseUrlProvider = { "https://demo-pos.supabase.co" },
            supabaseAnonKeyProvider = { "test-anon-key" }
        )

        // 1. Implicit fragment parsing & session import
        val implicitUri = "com.mypay.pos://auth/callback#access_token=$validJwt&expires_in=3600&refresh_token=ref-imp-1&token_type=bearer&type=signup"
        val parsedParams = SupabaseAuthManager.parseAuthCallbackUri(implicitUri)
        assertEquals(validJwt, parsedParams.accessToken)
        assertEquals("ref-imp-1", parsedParams.refreshToken)
        assertEquals("signup", parsedParams.verifyType)

        val impRes = authMgr.completeAuthCallbackUri(implicitUri)
        assertTrue(impRes.isSuccess)
        assertEquals("uid-imp-1", impRes.getOrThrow().authUid)
        assertEquals("imp@shop.in", authMgr.loadSavedSession()?.email)
        assertEquals("ref-imp-1", authMgr.loadSavedSession()?.refreshToken)

        // 2. PKCE signUp sends S256 challenge & saves verifier; ?code= exchanges verifier once
        val pkceSignUp = authMgr.signUp(
            email = "pkce@shop.in",
            password = "Password123!",
            displayName = "PKCE Owner",
            usePkce = true
        )
        assertTrue(pkceSignUp.getOrNull() is SignUpOutcome.PendingEmailVerification)
        val signUpObj = JSONObject(capturedSignUpJson)
        assertEquals("s256", signUpObj.optString("code_challenge_method"))
        assertTrue(signUpObj.optString("code_challenge").isNotBlank())

        val pkceCallbackRes = authMgr.completeAuthCallbackUri("com.mypay.pos://auth/callback?code=auth-code-xyz")
        assertTrue(pkceCallbackRes.isSuccess)
        assertEquals("uid-pkce-2", pkceCallbackRes.getOrThrow().authUid)
        val pkceReqObj = JSONObject(capturedPkceJson)
        assertEquals("auth-code-xyz", pkceReqObj.optString("auth_code"))
        assertTrue(pkceReqObj.optString("code_verifier").isNotBlank())
        assertEquals("", authMgr.consumePkceCodeVerifier())

        // 3. Token hash verification (?token_hash=...&type=signup)
        val otpRes = authMgr.completeAuthCallbackUri("com.mypay.pos://auth/callback?token_hash=thash-456&type=signup")
        assertTrue(otpRes.isSuccess)
        assertEquals("uid-otp-3", otpRes.getOrThrow().authUid)
        val verifyObj = JSONObject(capturedVerifyJson)
        assertEquals("thash-456", verifyObj.optString("token_hash"))
        assertEquals("signup", verifyObj.optString("type"))

        // 4. Expired access_token without refresh fails; with refresh_token refreshes cleanly
        val expiredJwt = buildTestJwt(sub = "uid-exp", expOffsetSeconds = -300L)
        val expiredFail = authMgr.completeAuthCallbackUri("com.mypay.pos://auth/callback#access_token=$expiredJwt")
        assertTrue(expiredFail.isFailure)
        assertTrue((expiredFail.exceptionOrNull() as? AuthCallbackException)?.isExplicitError == true)

        val expiredRefreshed = authMgr.completeAuthCallbackUri("com.mypay.pos://auth/callback#access_token=$expiredJwt&refresh_token=ref-old")
        assertTrue(expiredRefreshed.isSuccess)
        assertEquals("uid-ref-4", expiredRefreshed.getOrThrow().authUid)

        // 5. Explicit error in fragment surfaces AuthCallbackException(isExplicitError = true)
        val errRes = authMgr.completeAuthCallbackUri(
            "com.mypay.pos://auth/callback#error=access_denied&error_code=otp_expired&error_description=Email+link+is+invalid+or+has+expired"
        )
        assertTrue(errRes.isFailure)
        val ex = errRes.exceptionOrNull() as? AuthCallbackException
        assertNotNull(ex)
        assertTrue(ex?.isExplicitError == true)
        assertEquals("Email link is invalid or has expired", ex?.message)
    }

    @Test
    fun `cold launch auth deep link imports session completes pending registration once and beats splash timer race`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_auth_session_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_pending_reg_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_quick_unlock_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        var registerRpcCalls = 0
        val dlJwt = buildTestJwt(sub = "uid-dl-99", email = "deeplink-owner@shop.in")

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val (code, respBody) = when {
                    path.endsWith("/auth/v1/signup") -> {
                        200 to """{"id":"uid-dl-99","email":"deeplink-owner@shop.in","confirmation_sent_at":"2026-11-15T10:00:00Z","identities":[{"id":"id-dl"}]}"""
                    }
                    path.endsWith("/rpc/resolve_my_platform_admin") -> {
                        200 to """{"is_platform_admin":false,"admin_role":"NONE","aal":"aal1"}"""
                    }
                    path.endsWith("/rpc/resolve_my_memberships") -> {
                        if (registerRpcCalls == 0) 200 to "[]" else {
                            200 to """[{"merchant_id":"MER-DL-99","role":"OWNER","is_active":true,"store_name":"DeepLink Mart","owner_name":"Owner DL","mobile_number":"9876543210","email":"deeplink-owner@shop.in","upi_vpa":"dl@okaxis","category":"કરિયાણું / પ્રોવિઝન"}]"""
                        }
                    }
                    path.endsWith("/rpc/register_merchant_workspace") -> {
                        registerRpcCalls++
                        200 to """{"ok":true,"merchant_id":"MER-DL-99","role":"OWNER"}"""
                    }
                    else -> 200 to "[]"
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("OK")
                    .body(respBody.toResponseBody(null))
                    .build()
            }
            .build()

        fun wireMockVm(vm: PosViewModel) {
            val db = AppDatabase.getDatabase(app, vm.viewModelScope)
            val repo = PosRepository(
                productDao = db.productDao(),
                transactionDao = db.transactionDao(),
                customerDao = db.customerDao(),
                supplierDao = db.supplierDao(),
                stockMovementDao = db.stockMovementDao(),
                offlineSyncQueueDao = db.offlineSyncQueueDao()
            )
            vm.authManager = SupabaseAuthManager(
                context = app,
                okHttpClient = mockClient,
                supabaseUrlProvider = { "https://demo-pos.supabase.co" },
                supabaseAnonKeyProvider = { "test-anon-key" }
            )
            vm.supabaseSyncManager = SupabaseSyncManager(
                context = app,
                repository = repo,
                scope = vm.viewModelScope,
                okHttpClient = mockClient,
                supabaseUrlProvider = { "https://demo-pos.supabase.co" },
                supabaseAnonKeyProvider = { "test-anon-key" },
                accessTokenProvider = { vm.uiState.value.authSession?.accessToken.orEmpty() },
                authUidProvider = { vm.uiState.value.authSession?.authUid.orEmpty() },
                activeShopCategoryProvider = { vm.uiState.value.merchantProfile.category },
                activeMerchantIdProvider = { vm.uiState.value.activeMembership?.merchantId.orEmpty() },
                activeMembershipsProvider = { vm.uiState.value.memberships },
                callbackDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
            )
        }

        fun awaitIdle(vm: PosViewModel) {
            val deadline = System.currentTimeMillis() + 5_000L
            do {
                shadowOf(Looper.getMainLooper()).idle()
                if (!vm.uiState.value.authLoading) break
                Thread.sleep(20)
            } while (System.currentTimeMillis() < deadline)
            shadowOf(Looper.getMainLooper()).idle()
        }

        // Step 1: User submits registration -> PENDING_EMAIL_VERIFICATION
        val vmInitial = PosViewModel(app)
        wireMockVm(vmInitial)
        vmInitial.registerStore(
            storeName = "DeepLink Mart",
            ownerName = "Owner DL",
            mobileNumber = "9876543210",
            email = "deeplink-owner@shop.in",
            upiId = "dl@okaxis",
            category = "કરિયાણું / પ્રોવિઝન",
            securityPin = "4567",
            password = "SecretPassword123"
        )
        awaitIdle(vmInitial)
        assertEquals(RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION, vmInitial.uiState.value.registrationStatus)
        assertEquals(0, registerRpcCalls)

        // Step 2: Simulate cold launch from clicking verification email deep link while on SPLASH
        val vmColdLaunch = PosViewModel(app)
        wireMockVm(vmColdLaunch)
        assertEquals(AppScreen.SPLASH, vmColdLaunch.uiState.value.currentScreen)

        val callbackUri = Uri.parse(
            "com.mypay.pos://auth/callback#access_token=$dlJwt&refresh_token=ref-dl-99&expires_in=3600&token_type=bearer&type=signup"
        )
        vmColdLaunch.handleAuthCallbackUri(callbackUri)
        // Fire SplashScreen completion right away to simulate the timer race
        vmColdLaunch.onSplashFinished()
        awaitIdle(vmColdLaunch)

        assertEquals(1, registerRpcCalls)
        assertTrue(vmColdLaunch.uiState.value.isAuthenticated)
        assertEquals("MER-DL-99", vmColdLaunch.uiState.value.activeMembership?.merchantId)
        assertEquals(AppScreen.DASHBOARD, vmColdLaunch.uiState.value.currentScreen)
        assertEquals(RegistrationFlowStatus.COMPLETED, vmColdLaunch.uiState.value.registrationStatus)
        assertNull(vmColdLaunch.uiState.value.authError)
        assertNull(vmColdLaunch.pendingRegistrationStore.loadPending())

        // Fire splash again to confirm DASHBOARD is never clobbered
        vmColdLaunch.onSplashFinished()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(AppScreen.DASHBOARD, vmColdLaunch.uiState.value.currentScreen)
        assertEquals(1, registerRpcCalls)
    }

    @Test
    fun `deep link error callback exits splash cleanly and preserves pending registration for resend`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_auth_session_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_pending_reg_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val vm = PosViewModel(app)
        vm.authManager = SupabaseAuthManager(
            context = app,
            supabaseUrlProvider = { "https://demo-pos.supabase.co" },
            supabaseAnonKeyProvider = { "test-anon-key" }
        )
        vm.pendingRegistrationStore.savePending(
            com.MyPay.pos.security.PendingRegistrationData(
                email = "retry@shop.in",
                storeName = "Retry Store",
                ownerName = "Owner",
                mobileNumber = "9876543210",
                upiVpa = "retry@okaxis",
                category = "Grocery"
            )
        )

        val errUri = Uri.parse(
            "com.mypay.pos://auth/callback#error=access_denied&error_code=otp_expired&error_description=Email+link+is+invalid+or+has+expired"
        )
        vm.handleAuthCallbackUri(errUri)
        val deadline = System.currentTimeMillis() + 5_000L
        do {
            shadowOf(Looper.getMainLooper()).idle()
            if (!vm.uiState.value.authLoading) break
            Thread.sleep(20)
        } while (System.currentTimeMillis() < deadline)

        assertEquals(AppScreen.AUTH_REGISTRATION, vm.uiState.value.currentScreen)
        assertEquals("Email link is invalid or has expired", vm.uiState.value.authError)
        assertNotNull(vm.pendingRegistrationStore.loadPending())
        assertFalse(vm.uiState.value.isAuthenticated)
    }
}
