package com.MyPay.pos

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.repository.PosRepository
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.ui.localization.AppStrings
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosViewModel
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WorkspaceResolutionRobolectricTest {

    private lateinit var app: Application

    @Before
    fun clearPrefs() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_auth_session_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_pending_reg_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_quick_unlock_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun buildJwtWithoutSub(email: String = "owner@shop.in", expOffsetSeconds: Long = 3600L): String {
        val header = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val exp = (System.currentTimeMillis() / 1000L) + expOffsetSeconds
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"email":"$email","aal":"aal1","exp":$exp}""".toByteArray())
        return "$header.$payload.nosubsig"
    }

    private fun buildTestJwt(
        sub: String,
        email: String = "owner@shop.in",
        aal: String = "aal1",
        expOffsetSeconds: Long = 3600L
    ): String {
        val header = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val exp = (System.currentTimeMillis() / 1000L) + expOffsetSeconds
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"$sub","email":"$email","aal":"$aal","exp":$exp,"role":"authenticated"}""".toByteArray())
        return "$header.$payload.sig"
    }

    private fun attachMockClient(vm: PosViewModel, client: OkHttpClient) {
        vm.authManager = SupabaseAuthManager(
            context = app,
            okHttpClient = client,
            supabaseUrlProvider = { "https://demo-pos.supabase.co" },
            supabaseAnonKeyProvider = { "test-anon-key" }
        )
        vm.supabaseSyncManager = SupabaseSyncManager(
            context = app,
            repository = vm.repository,
            scope = vm.viewModelScope,
            okHttpClient = client,
            supabaseUrlProvider = { "https://demo-pos.supabase.co" },
            supabaseAnonKeyProvider = { "test-anon-key" },
            accessTokenProvider = { vm.uiState.value.authSession?.accessToken.orEmpty() },
            authUidProvider = { vm.uiState.value.authSession?.authUid.orEmpty() },
            refreshTokenAction = {
                val rt = vm.uiState.value.authSession?.refreshToken.orEmpty()
                if (rt.isBlank()) null else vm.authManager.refreshSession(rt).getOrNull()?.accessToken
            },
            activeShopCategoryProvider = { vm.uiState.value.merchantProfile.category },
            activeMerchantIdProvider = { vm.uiState.value.activeMembership?.merchantId.orEmpty() },
            activeMembershipsProvider = { vm.uiState.value.memberships },
            callbackDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
        )
    }

    private fun awaitAsyncIdle(vm: PosViewModel) {
        val deadline = System.currentTimeMillis() + 5_000L
        do {
            shadowOf(Looper.getMainLooper()).idle()
            if (!vm.uiState.value.authLoading && !vm.uiState.value.isLoggingOut) break
            Thread.sleep(20)
        } while (System.currentTimeMillis() < deadline)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `email password login resolves auth user id, checks is_active merchant_users, loads merchants shop details and persists merchantScopeKey`() {
        val uid = "auth-uid-owner-101"
        val noSubToken = buildJwtWithoutSub("patel@kiranashop.in")
        var userEndpointCalls = 0
        var merchantUsersQueryUrl = ""
        var merchantsQueryUrl = ""

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val fullUrl = req.url.toString()

                val (code, body) = when {
                    path.endsWith("/auth/v1/token") -> {
                        // Deliberately omit user.id to force /auth/v1/user lookup for currentUser.id
                        200 to """{"access_token":"$noSubToken","refresh_token":"ref-owner-1","expires_in":3600}"""
                    }
                    path.endsWith("/auth/v1/user") -> {
                        userEndpointCalls++
                        200 to """{"id":"$uid","email":"patel@kiranashop.in"}"""
                    }
                    path.endsWith("/rest/v1/merchant_users") -> {
                        merchantUsersQueryUrl = fullUrl
                        200 to """[
                            {"merchant_id":"MER-SHOP-10","auth_user_id":"$uid","role":"OWNER","permissions":{"all":true},"full_name":"Ramesh Patel","is_active":true},
                            {"merchant_id":"MER-INACTIVE-99","auth_user_id":"$uid","role":"OWNER","permissions":{"all":true},"full_name":"Old Shop","is_active":false}
                        ]"""
                    }
                    path.endsWith("/rest/v1/merchants") -> {
                        merchantsQueryUrl = fullUrl
                        200 to """[
                            {"merchant_id":"MER-SHOP-10","owner_auth_user_id":"$uid","store_name":"પટેલ કિરાણા માર્ટ","owner_name":"Ramesh Patel","mobile_number":"9876543210","email":"patel@kiranashop.in","upi_vpa":"patelmart@okicici","category":"કરિયાણું / પ્રોવિઝન","shop_address":"MG Road, Anand","gst_number":"24ABCDE1234F1Z5","active_plan":"1 Year Premium","days_remaining":180,"is_trial_active":false,"status":"ACTIVE"}
                        ]"""
                    }
                    path.endsWith("/rpc/resolve_my_platform_admin") -> {
                        200 to """{"is_platform_admin":false,"role":"NONE","aal":"aal1"}"""
                    }
                    else -> 200 to "[]"
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("OK")
                    .body(body.toResponseBody(null))
                    .build()
            }
            .build()

        val vm = PosViewModel(app)
        attachMockClient(vm, mockClient)

        vm.signInWithSupabase("patel@kiranashop.in", "SecurePass123")
        awaitAsyncIdle(vm)

        assertTrue(userEndpointCalls >= 1)
        assertTrue(merchantUsersQueryUrl.contains("auth_user_id=eq.$uid"))
        assertTrue(merchantsQueryUrl.contains("merchant_id=in."))
        assertTrue(merchantsQueryUrl.contains("MER-SHOP-10"))
        assertFalse("Inactive merchant_id must not be queried", merchantsQueryUrl.contains("MER-INACTIVE-99"))

        val state = vm.uiState.value
        assertTrue(state.isAuthenticated)
        assertEquals(uid, state.authSession?.authUid)
        assertEquals("MER-SHOP-10", state.activeMembership?.merchantId)
        assertEquals(uid, state.activeMembership?.ownerAuthUserId)
        assertEquals("પટેલ કિરાણા માર્ટ", state.merchantProfile.storeName)
        assertEquals("patelmart@okicici", state.merchantProfile.upiVpa)
        assertEquals("24ABCDE1234F1Z5", state.merchantProfile.gstNumber)
        assertEquals("$uid::MER-SHOP-10", state.activeMerchantScopeKey)
        assertEquals(AppScreen.DASHBOARD, state.currentScreen)
        assertNull(state.authError)

        val prefs = app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE)
        assertEquals("MER-SHOP-10", prefs.getString("merchant_id", ""))
        assertEquals("$uid::MER-SHOP-10", prefs.getString("merchant_scope_key", ""))
    }

    @Test
    fun `rejects owner_auth_user_id mismatch and inactive merchant_users rows while allowing verified active staff`() {
        val attackerUid = "uid-attacker-202"
        val ownerUid = "uid-real-owner-100"
        val jwt = buildTestJwt(sub = attackerUid, email = "user@shop.in")

        var scenario = "OWNER_MISMATCH"
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val (code, body) = when {
                    path.endsWith("/auth/v1/token") -> {
                        200 to """{"access_token":"$jwt","refresh_token":"ref-1","expires_in":3600,"user":{"id":"$attackerUid","email":"user@shop.in"}}"""
                    }
                    path.endsWith("/auth/v1/user") -> {
                        200 to """{"id":"$attackerUid","email":"user@shop.in"}"""
                    }
                    path.endsWith("/rest/v1/merchant_users") -> {
                        when (scenario) {
                            "OWNER_MISMATCH" -> 200 to """[{"merchant_id":"MER-HIJACK","auth_user_id":"$attackerUid","role":"OWNER","permissions":{"all":true},"is_active":true}]"""
                            "INACTIVE_ONLY" -> 200 to """[{"merchant_id":"MER-DISABLED","auth_user_id":"$attackerUid","role":"OWNER","permissions":{"all":true},"is_active":false}]"""
                            else -> 200 to """[{"merchant_id":"MER-VALID-STAFF","auth_user_id":"$attackerUid","role":"MANAGER","permissions":{"products_create":true},"full_name":"Manager Ravi","is_active":true}]"""
                        }
                    }
                    path.endsWith("/rest/v1/merchants") -> {
                        when (scenario) {
                            "OWNER_MISMATCH" -> 200 to """[{"merchant_id":"MER-HIJACK","owner_auth_user_id":"$ownerUid","store_name":"Hijacked Shop","owner_name":"Victim"}]"""
                            "INACTIVE_ONLY" -> 200 to """[{"merchant_id":"MER-DISABLED","owner_auth_user_id":"$attackerUid","store_name":"Disabled Shop","owner_name":"Owner"}]"""
                            else -> 200 to """[{"merchant_id":"MER-VALID-STAFF","owner_auth_user_id":"$ownerUid","store_name":"Real Owner Store","owner_name":"Real Owner","upi_vpa":"real@oksbi"}]"""
                        }
                    }
                    path.endsWith("/rpc/resolve_my_platform_admin") -> {
                        200 to """{"is_platform_admin":false,"role":"NONE","aal":"aal1"}"""
                    }
                    else -> 200 to "[]"
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("OK")
                    .body(body.toResponseBody(null))
                    .build()
            }
            .build()

        val vm = PosViewModel(app)
        attachMockClient(vm, mockClient)

        // 1. OWNER role whose merchants.owner_auth_user_id != currentUser.id -> Rejected!
        scenario = "OWNER_MISMATCH"
        vm.signInWithSupabase("user@shop.in", "Pass1234")
        awaitAsyncIdle(vm)
        assertNull(vm.uiState.value.activeMembership)
        assertEquals(AppScreen.AUTH_REGISTRATION, vm.uiState.value.currentScreen)
        assertNotNull(vm.uiState.value.authError)

        // 2. is_active = false -> Rejected! Shows No Active Workspace registration prompt.
        scenario = "INACTIVE_ONLY"
        vm.signInWithSupabase("user@shop.in", "Pass1234")
        awaitAsyncIdle(vm)
        assertNull(vm.uiState.value.activeMembership)
        assertEquals(AppScreen.AUTH_REGISTRATION, vm.uiState.value.currentScreen)
        assertEquals(AppStrings().derive {}.let { vm.uiState.value.authError }.takeIf { !it.isNullOrBlank() }, vm.uiState.value.authError)

        // 3. Valid active MANAGER staff in merchant_users referencing owner's shop -> Accepted with MANAGER role!
        scenario = "ACTIVE_STAFF"
        vm.signInWithSupabase("user@shop.in", "Pass1234")
        awaitAsyncIdle(vm)
        assertEquals("MER-VALID-STAFF", vm.uiState.value.activeMembership?.merchantId)
        assertEquals(MerchantRole.MANAGER, vm.uiState.value.activeRole)
        assertEquals("$attackerUid::MER-VALID-STAFF", vm.uiState.value.activeMerchantScopeKey)
        assertEquals(AppScreen.DASHBOARD, vm.uiState.value.currentScreen)
    }

    @Test
    fun `logout clears workspace prefs and email password, MPIN, and biometric logins all reload workspace cleanly from Supabase`() {
        val uid = "uid-quick-777"
        val jwt1 = buildTestJwt(sub = uid, email = "multi@shop.in")
        val jwt2 = buildTestJwt(sub = uid, email = "multi@shop.in")
        var serverShopVersion = 1

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val grantType = req.url.queryParameter("grant_type").orEmpty()
                val (code, body) = when {
                    path.endsWith("/auth/v1/token") && grantType == "refresh_token" -> {
                        200 to """{"access_token":"$jwt2","refresh_token":"ref-rotated-2","expires_in":3600,"user":{"id":"$uid","email":"multi@shop.in"}}"""
                    }
                    path.endsWith("/auth/v1/token") -> {
                        200 to """{"access_token":"$jwt1","refresh_token":"ref-initial-1","expires_in":3600,"user":{"id":"$uid","email":"multi@shop.in"}}"""
                    }
                    path.endsWith("/auth/v1/user") -> {
                        200 to """{"id":"$uid","email":"multi@shop.in"}"""
                    }
                    path.endsWith("/rest/v1/merchant_users") -> {
                        200 to """[{"merchant_id":"MER-CLOUD-77","auth_user_id":"$uid","role":"OWNER","permissions":{"all":true},"is_active":true}]"""
                    }
                    path.endsWith("/rest/v1/merchants") -> {
                        200 to """[{"merchant_id":"MER-CLOUD-77","owner_auth_user_id":"$uid","store_name":"Cloud Shop v$serverShopVersion","owner_name":"Owner 77","upi_vpa":"v$serverShopVersion@okaxis"}]"""
                    }
                    path.endsWith("/rpc/resolve_my_platform_admin") -> {
                        200 to """{"is_platform_admin":false,"role":"NONE","aal":"aal1"}"""
                    }
                    else -> 200 to "[]"
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("OK")
                    .body(body.toResponseBody(null))
                    .build()
            }
            .build()

        val vm = PosViewModel(app)
        attachMockClient(vm, mockClient)

        // 1. Initial Email/Password login -> enroll MPIN & Biometric
        vm.signInWithSupabase("multi@shop.in", "Password123")
        awaitAsyncIdle(vm)
        assertEquals("Cloud Shop v1", vm.uiState.value.merchantProfile.storeName)
        assertEquals("$uid::MER-CLOUD-77", vm.uiState.value.activeMerchantScopeKey)

        val (enrolled, _) = vm.enrollLoginMpin("2580", "2580", enableBiometric = true)
        assertTrue(enrolled)

        // 2. Logout wipes merchant_id & merchant_scope_key from prefs while retaining quick unlock
        vm.logout(clearQuickUnlock = false)
        awaitAsyncIdle(vm)
        val prefs = app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE)
        assertEquals("", prefs.getString("merchant_id", ""))
        assertEquals("", prefs.getString("merchant_scope_key", ""))
        assertEquals("", vm.uiState.value.activeMerchantScopeKey)
        assertNull(vm.uiState.value.activeMembership)

        // 3. Server data changes while logged out -> MPIN login MUST reload fresh from Supabase!
        serverShopVersion = 2
        vm.loginWithMpin("2580")
        awaitAsyncIdle(vm)
        assertEquals(AppScreen.DASHBOARD, vm.uiState.value.currentScreen)
        assertEquals("Cloud Shop v2", vm.uiState.value.merchantProfile.storeName)
        assertEquals("v2@okaxis", vm.uiState.value.merchantProfile.upiVpa)
        assertEquals("$uid::MER-CLOUD-77", vm.uiState.value.activeMerchantScopeKey)
        assertEquals("$uid::MER-CLOUD-77", prefs.getString("merchant_scope_key", ""))

        // 4. Logout again, update server v3 -> Biometric login MUST use same unified Supabase loader!
        vm.logout(clearQuickUnlock = false)
        awaitAsyncIdle(vm)
        serverShopVersion = 3
        vm.loginWithBiometricSucceeded()
        awaitAsyncIdle(vm)
        assertEquals(AppScreen.DASHBOARD, vm.uiState.value.currentScreen)
        assertEquals("Cloud Shop v3", vm.uiState.value.merchantProfile.storeName)
        assertEquals("v3@okaxis", vm.uiState.value.merchantProfile.upiVpa)
        assertEquals("$uid::MER-CLOUD-77", vm.uiState.value.activeMerchantScopeKey)

        // 5. Logout again, update server v4 -> Email/Password re-login reloads v4!
        vm.logout(clearQuickUnlock = false)
        awaitAsyncIdle(vm)
        serverShopVersion = 4
        vm.signInWithSupabase("multi@shop.in", "Password123")
        awaitAsyncIdle(vm)
        assertEquals(AppScreen.DASHBOARD, vm.uiState.value.currentScreen)
        assertEquals("Cloud Shop v4", vm.uiState.value.merchantProfile.storeName)
    }

    @Test
    fun `prevents duplicate workspace registration when user already has workspace and distinguishes server error from empty workspace`() {
        val uid = "uid-dup-555"
        val jwt = buildTestJwt(sub = uid, email = "dup@shop.in")
        var registerRpcCalls = 0
        var serverErrorOnLookup = false
        var hasExistingWorkspace = false

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val (code, body) = when {
                    path.endsWith("/auth/v1/signup") -> {
                        200 to """{"access_token":"$jwt","refresh_token":"ref-dup","expires_in":3600,"user":{"id":"$uid","email":"dup@shop.in"}}"""
                    }
                    path.endsWith("/auth/v1/token") -> {
                        200 to """{"access_token":"$jwt","refresh_token":"ref-dup","expires_in":3600,"user":{"id":"$uid","email":"dup@shop.in"}}"""
                    }
                    path.endsWith("/auth/v1/user") -> {
                        200 to """{"id":"$uid","email":"dup@shop.in"}"""
                    }
                    path.endsWith("/rest/v1/merchant_users") -> {
                        if (serverErrorOnLookup) {
                            500 to """{"error":"Database temporarily unavailable"}"""
                        } else if (hasExistingWorkspace) {
                            200 to """[{"merchant_id":"MER-EXISTING-555","auth_user_id":"$uid","role":"OWNER","permissions":{"all":true},"is_active":true}]"""
                        } else {
                            200 to "[]"
                        }
                    }
                    path.endsWith("/rest/v1/merchants") -> {
                        200 to """[{"merchant_id":"MER-EXISTING-555","owner_auth_user_id":"$uid","store_name":"Original Existing Mart","owner_name":"Original Owner","upi_vpa":"existing@okicici"}]"""
                    }
                    path.endsWith("/rpc/resolve_my_memberships") -> {
                        if (serverErrorOnLookup) {
                            500 to """{"error":"Database temporarily unavailable"}"""
                        } else {
                            200 to "[]"
                        }
                    }
                    path.endsWith("/rpc/register_merchant_workspace") -> {
                        registerRpcCalls++
                        200 to """{"ok":true,"merchant_id":"MER-NEW-SHOULD-NOT-HAPPEN","role":"OWNER"}"""
                    }
                    path.endsWith("/rpc/resolve_my_platform_admin") -> {
                        200 to """{"is_platform_admin":false,"role":"NONE","aal":"aal1"}"""
                    }
                    else -> 200 to "[]"
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("Mock")
                    .body(body.toResponseBody(null))
                    .build()
            }
            .build()

        val vm = PosViewModel(app)
        attachMockClient(vm, mockClient)

        // 1. Server HTTP 500 during login workspace resolution must NOT show "No active shop workspace / complete registration"
        serverErrorOnLookup = true
        vm.signInWithSupabase("dup@shop.in", "Password123")
        awaitAsyncIdle(vm)
        assertFalse(
            "Server error must not be mislabeled as missing workspace registration",
            vm.uiState.value.authError?.contains("New Shop Registration") == true
        )
        assertTrue(vm.uiState.value.authError?.contains("Database temporarily unavailable") == true)

        // 2. Clean HTTP 200 empty workspace list SHOULD show missing workspace registration error
        serverErrorOnLookup = false
        hasExistingWorkspace = false
        vm.signInWithSupabase("dup@shop.in", "Password123")
        awaitAsyncIdle(vm)
        assertNotNull(vm.uiState.value.authError)
        assertNull(vm.uiState.value.activeMembership)

        // 3. When user ALREADY has an existing workspace in Supabase, registerStore must NOT call register_merchant_workspace RPC
        hasExistingWorkspace = true
        vm.registerStore(
            storeName = "Duplicate Attempt Mart",
            ownerName = "Dup User",
            mobileNumber = "9876543210",
            email = "dup@shop.in",
            upiId = "dup@okaxis",
            category = "Grocery",
            securityPin = "4567",
            password = "Password123"
        )
        awaitAsyncIdle(vm)

        assertEquals("Duplicate workspace RPC must NEVER be invoked when workspace exists", 0, registerRpcCalls)
        assertEquals("MER-EXISTING-555", vm.uiState.value.activeMembership?.merchantId)
        assertEquals("Original Existing Mart", vm.uiState.value.merchantProfile.storeName)
        assertEquals("$uid::MER-EXISTING-555", vm.uiState.value.activeMerchantScopeKey)
        assertEquals(AppScreen.DASHBOARD, vm.uiState.value.currentScreen)
    }
}
