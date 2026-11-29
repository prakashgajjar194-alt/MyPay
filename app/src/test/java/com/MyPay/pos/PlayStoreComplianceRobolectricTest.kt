package com.MyPay.pos

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.MerchantMembership
import com.MyPay.pos.data.model.MerchantProfile
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.data.sync.AuthSession
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.security.PlatformAdminRole
import com.MyPay.pos.ui.components.AppOverlayHostLayer
import com.MyPay.pos.ui.components.AppOverlayHostState
import com.MyPay.pos.ui.components.DeleteAccountConfirmationDialog
import com.MyPay.pos.ui.components.LocalAppOverlayHost
import com.MyPay.pos.ui.localization.AppLocalization
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.screens.AuthRegistrationScreen
import com.MyPay.pos.ui.screens.PlansScreen
import com.MyPay.pos.ui.screens.SettingsScreen
import com.MyPay.pos.ui.theme.MyApplicationTheme
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosViewModel
import com.MyPay.pos.util.LegalLinksConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PlayStoreComplianceRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        clearAllPrefs()
        clearSingletonDb()
    }

    @After
    fun tearDown() {
        clearAllPrefs()
        clearSingletonDb()
    }

    private fun clearAllPrefs() {
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_auth_session_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_pending_reg_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_quick_unlock_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun clearSingletonDb() {
        val db = AppDatabase.getDatabase(app, CoroutineScope(Dispatchers.IO))
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
        }
    }

    private fun buildTestJwt(
        sub: String,
        email: String = "owner@mypay.in",
        expOffsetSeconds: Long = 3600L
    ): String {
        val header = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val exp = (System.currentTimeMillis() / 1000L) + expOffsetSeconds
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"$sub","email":"$email","aal":"aal1","exp":$exp,"role":"authenticated"}""".toByteArray())
        return "$header.$payload.testsig"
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
            callbackDispatcher = Dispatchers.Unconfined
        )
    }

    private fun seedAuthenticatedMerchantSession(
        vm: PosViewModel,
        uid: String = "uid-owner-101",
        merchantId: String = "merch-101",
        email: String = "owner@mypay.in"
    ): String {
        val jwt = buildTestJwt(sub = uid, email = email)
        val session = AuthSession(
            accessToken = jwt,
            refreshToken = "refresh-token-101",
            expiresAtEpochMs = System.currentTimeMillis() + 3600_000L,
            authUid = uid,
            email = email,
            aal = "aal1"
        )
        val scopeKey = "$uid::$merchantId"
        vm.authManager.saveSession(session)
        vm.quickUnlockManager.enrollMpin(
            pin = "2580",
            authUid = uid,
            email = email,
            refreshToken = "refresh-token-101",
            merchantId = merchantId,
            storeName = "Shree Ganesh Kirana",
            enableBiometric = false,
            password = "CorrectPassword123!"
        )

        val membership = MerchantMembership(
            merchantId = merchantId,
            storeName = "Shree Ganesh Kirana",
            ownerName = "Ramesh Patel",
            role = MerchantRole.OWNER
        )

        runBlocking(Dispatchers.IO) {
            vm.repository.setActiveScope(scopeKey)
            vm.repository.insertProduct(
                ProductItem(
                    nameEn = "Basmati Rice",
                    nameGu = "બાસમતી ચોખા",
                    category = "અનાજ",
                    costPrice = 90.0,
                    sellPrice = 110.0,
                    stock = 25.0,
                    unit = "kg",
                    merchantScopeKey = scopeKey
                )
            )
            vm.repository.insertTransaction(
                TransactionRecord(
                    customerName = "Walk-in",
                    upiRef = "TX-UNSYNCED-1",
                    amount = 220.0,
                    type = "SELL",
                    paymentMode = "CASH",
                    isSynced = false,
                    merchantScopeKey = scopeKey
                )
            )
        }

        // Seed ViewModel state via selectMembership / reflection-free public flow
        val uiStateField = PosViewModel::class.java.getDeclaredField("_uiState")
        uiStateField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val flow = uiStateField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.MyPay.pos.ui.viewmodel.PosUiState>
        flow.value = flow.value.copy(
            currentScreen = AppScreen.SETTINGS,
            isAuthenticated = true,
            authSession = session,
            memberships = listOf(membership),
            activeMembership = membership,
            activeMerchantScopeKey = scopeKey,
            activeRole = MerchantRole.OWNER,
            quickUnlockState = vm.quickUnlockManager.getState(),
            merchantProfile = MerchantProfile(
                storeName = "Shree Ganesh Kirana",
                ownerName = "Ramesh Patel",
                email = email,
                mobileNumber = "9876543210",
                upiVpa = "ganesh@okicici",
                activeLanguage = "en",
                isRegistered = true
            )
        )
        return scopeKey
    }

    @Test
    fun `password re-authentication is strictly required before delete_user_account executes`() {
        val vm = PosViewModel(app)
        val calledPaths = CopyOnWriteArrayList<String>()

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                calledPaths.add(path)
                val (code, body) = when {
                    path.endsWith("/auth/v1/token") -> 400 to """{"error":"invalid_grant","error_description":"Invalid login credentials"}"""
                    else -> 200 to """{"ok":true}"""
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("Mock")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        attachMockClient(vm, mockClient)
        vm.networkOnlineChecker = { true }
        val scopeKey = seedAuthenticatedMerchantSession(vm)

        // 1. Blank password must fail locally without hitting any endpoint
        val blankLatch = CountDownLatch(1)
        var blankOk = true
        vm.deleteCurrentUserAccount("   ") { ok, _ ->
            blankOk = ok
            blankLatch.countDown()
        }
        assertTrue(blankLatch.await(3, TimeUnit.SECONDS))
        assertFalse(blankOk)
        assertTrue("Blank password must not call server", calledPaths.isEmpty())

        // 2. Wrong password must fail at signInWithPassword and NEVER call delete_user_account
        val wrongLatch = CountDownLatch(1)
        var wrongOk = true
        var wrongMsg = ""
        vm.deleteCurrentUserAccount("WrongPassword!") { ok, msg ->
            wrongOk = ok
            wrongMsg = msg
            wrongLatch.countDown()
        }
        val deadline = System.currentTimeMillis() + 5_000L
        while (wrongLatch.count > 0 && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertTrue(wrongLatch.await(1, TimeUnit.SECONDS))
        assertFalse(wrongOk)
        assertTrue(wrongMsg.contains("Invalid login credentials", ignoreCase = true))
        assertTrue("Re-auth token endpoint must be called", calledPaths.any { it.endsWith("/auth/v1/token") })
        assertFalse("delete_user_account must NEVER run when password re-auth fails", calledPaths.any { it.contains("delete_user_account") })

        // Local session & unsynced data must remain intact after failed password
        assertTrue(vm.uiState.value.isAuthenticated)
        assertNotNull(vm.authManager.loadSavedSession())
        assertTrue(vm.quickUnlockManager.getState().hasAnyQuickUnlock)
        val remainingTx = runBlocking(Dispatchers.IO) { vm.repository.getUnsyncedTransactions(scopeKey) }
        assertEquals(1, remainingTx.size)
    }

    @Test
    fun `offline account deletion fails safely without wiping unsynced data or credentials`() {
        val vm = PosViewModel(app)
        val calledPaths = CopyOnWriteArrayList<String>()

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                calledPaths.add(req.url.encodedPath)
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("""{"ok":true}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        attachMockClient(vm, mockClient)
        vm.networkOnlineChecker = { false } // Explicitly offline
        val scopeKey = seedAuthenticatedMerchantSession(vm)

        val latch = CountDownLatch(1)
        var resultOk = true
        var resultMsg = ""
        vm.deleteCurrentUserAccount("CorrectPassword123!") { ok, msg ->
            resultOk = ok
            resultMsg = msg
            latch.countDown()
        }

        assertTrue(latch.await(3, TimeUnit.SECONDS))
        assertFalse(resultOk)
        assertTrue(resultMsg.contains("internet", ignoreCase = true))
        assertNotNull(vm.uiState.value.deleteAccountError)
        assertTrue("Offline deletion must not make network calls", calledPaths.isEmpty())

        // Verify unsynced data, auth vault, quick-unlock, and authenticated session are untouched
        assertTrue(vm.uiState.value.isAuthenticated)
        assertEquals(AppScreen.SETTINGS, vm.uiState.value.currentScreen)
        assertNotNull(vm.authManager.loadSavedSession())
        assertTrue(vm.quickUnlockManager.getState().hasAnyQuickUnlock)
        val unsyncedTx = runBlocking(Dispatchers.IO) { vm.repository.getUnsyncedTransactions(scopeKey) }
        assertEquals(1, unsyncedTx.size)
    }

    @Test
    fun `successful account deletion wipes local scope data auth vault quick unlock and resets to logged out`() {
        val vm = PosViewModel(app)
        val calledPaths = CopyOnWriteArrayList<String>()
        val freshJwt = buildTestJwt(sub = "uid-owner-101", email = "owner@mypay.in")
        var deleteAuthHeader = ""

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                calledPaths.add(path)
                when {
                    path.endsWith("/auth/v1/token") -> {
                        val body = """
                            {
                              "access_token": "$freshJwt",
                              "refresh_token": "fresh-refresh-101",
                              "expires_in": 3600,
                              "user": { "id": "uid-owner-101", "email": "owner@mypay.in" }
                            }
                        """.trimIndent()
                        Response.Builder()
                            .request(req)
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(body.toResponseBody("application/json".toMediaType()))
                            .build()
                    }
                    path.endsWith("/functions/v1/delete_user_account") -> {
                        deleteAuthHeader = req.header("Authorization").orEmpty()
                        Response.Builder()
                            .request(req)
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body("""{"ok":true,"deletedScope":"OWNER_WORKSPACE","deletedMerchantCount":1}""".toResponseBody("application/json".toMediaType()))
                            .build()
                    }
                    else -> {
                        Response.Builder()
                            .request(req)
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body("{}".toResponseBody("application/json".toMediaType()))
                            .build()
                    }
                }
            }
            .build()

        attachMockClient(vm, mockClient)
        vm.networkOnlineChecker = { true }
        val scopeKey = seedAuthenticatedMerchantSession(vm)

        val latch = CountDownLatch(1)
        var resultOk = false
        var resultMsg = ""
        vm.deleteCurrentUserAccount("CorrectPassword123!") { ok, msg ->
            resultOk = ok
            resultMsg = msg
            latch.countDown()
        }

        val deadline = System.currentTimeMillis() + 6_000L
        while (latch.count > 0 && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertTrue(latch.await(1, TimeUnit.SECONDS))
        assertTrue("Deletion must succeed: $resultMsg", resultOk)

        // Verify strict ordering: re-auth first, then delete_user_account with verified JWT
        val tokenIdx = calledPaths.indexOfFirst { it.endsWith("/auth/v1/token") }
        val deleteIdx = calledPaths.indexOfFirst { it.endsWith("/functions/v1/delete_user_account") }
        assertTrue("Re-auth must occur before delete_user_account", tokenIdx >= 0 && deleteIdx > tokenIdx)
        assertEquals("Bearer $freshJwt", deleteAuthHeader)

        // Verify ALL local data, auth vault, quick-unlock, and UI state are wiped and logged out
        assertFalse(vm.uiState.value.isAuthenticated)
        assertNull(vm.uiState.value.authSession)
        assertEquals(AppScreen.AUTH_REGISTRATION, vm.uiState.value.currentScreen)
        assertNull("AuthTokenVault session must be wiped", vm.authManager.loadSavedSession())
        assertFalse("QuickUnlock PIN/Biometric must be wiped", vm.quickUnlockManager.getState().hasAnyQuickUnlock)
        assertTrue(vm.uiState.value.authInfoMessage.orEmpty().contains("deleted", ignoreCase = true))

        val db = AppDatabase.getDatabase(app, CoroutineScope(Dispatchers.IO))
        val remainingProducts = runBlocking(Dispatchers.IO) { db.productDao().getProductsByScope(scopeKey).first() }
        val remainingTransactions = runBlocking(Dispatchers.IO) { db.transactionDao().getTransactionsByScope(scopeKey).first() }
        assertTrue("Local products must be wiped on account deletion", remainingProducts.isEmpty())
        assertTrue("Local transactions must be wiped on account deletion", remainingTransactions.isEmpty())
    }

    @Test
    fun `super admin account cannot be deleted from merchant app`() {
        val vm = PosViewModel(app)
        vm.networkOnlineChecker = { true }
        seedAuthenticatedMerchantSession(vm)

        val uiStateField = PosViewModel::class.java.getDeclaredField("_uiState")
        uiStateField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val flow = uiStateField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.MyPay.pos.ui.viewmodel.PosUiState>
        flow.value = flow.value.copy(
            isAdminLoggedIn = true,
            platformAdminStatus = flow.value.platformAdminStatus.copy(
                isPlatformAdmin = true,
                role = PlatformAdminRole.SUPER_ADMIN
            )
        )

        var okResult = true
        vm.deleteCurrentUserAccount("AnyPassword123!") { ok, _ -> okResult = ok }
        assertFalse(okResult)
        assertTrue(vm.uiState.value.deleteAccountError.orEmpty().contains("Super Admin", ignoreCase = true))
    }

    @Test
    fun `privacy policy links and offline in-app summary dialog render cleanly in AuthRegistrationScreen`() {
        val enStrings = AppLocalization.forLanguage("en")
        assertTrue(LegalLinksConfig.PRIVACY_POLICY_URL.startsWith("https://"))
        assertTrue(LegalLinksConfig.ACCOUNT_DELETION_WEB_URL.startsWith("https://"))

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                CompositionLocalProvider(
                    LocalAppStrings provides enStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AuthRegistrationScreen(
                            currentProfile = MerchantProfile(activeLanguage = "en"),
                            onRegisterSuccess = { _, _, _, _, _, _, _, _, _, _ -> },
                            onLoginSuccess = { _, _ -> }
                        )
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_privacy_policy_section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("auth_privacy_policy_link").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("auth_privacy_summary_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Verify offline Privacy Summary modal & disclosures render cleanly
        composeRule.onNodeWithTag("privacy_policy_summary_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_disclosure_camera").assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_disclosure_contacts").assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_summary_open_browser_button").assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_summary_close_button").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `privacy policy section and delete account confirmation dialog render cleanly in SettingsScreen`() {
        val vm = PosViewModel(app)
        seedAuthenticatedMerchantSession(vm)
        val enStrings = AppLocalization.forLanguage("en")

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                val state by vm.uiState.collectAsState()
                CompositionLocalProvider(
                    LocalAppStrings provides enStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        SettingsScreen(viewModel = vm, uiState = state)
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_privacy_legal_section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_privacy_policy_browser_button").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_privacy_policy_summary_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("privacy_policy_summary_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_summary_open_browser_button").assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_summary_close_button").performClick()
        composeRule.waitForIdle()

        // Open Delete Account confirmation dialog from Settings
        composeRule.onNodeWithTag("settings_delete_account_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("delete_account_confirmation_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("delete_account_warning_banner").assertIsDisplayed()
        // Red delete button must remain disabled until password + DELETE + checkbox are all completed
        composeRule.onNodeWithTag("confirm_delete_account_button").assertIsNotEnabled()
    }

    @Test
    fun `delete account confirmation dialog enables submit only after password DELETE word and checkbox`() {
        val enStrings = AppLocalization.forLanguage("en")
        var submittedPassword = ""

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                CompositionLocalProvider(
                    LocalAppStrings provides enStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        DeleteAccountConfirmationDialog(
                            accountEmail = "owner@mypay.in",
                            activeRole = MerchantRole.OWNER,
                            isDeleting = false,
                            errorMessage = null,
                            onClearError = {},
                            onConfirmDelete = { submittedPassword = it },
                            onDismiss = {}
                        )
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_account_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("delete_account_password_input").performScrollTo().performTextInput("MySecret123!")
        composeRule.onNodeWithTag("confirm_delete_account_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("delete_account_confirm_word_input").performScrollTo().performTextInput("DELETE")
        composeRule.onNodeWithTag("confirm_delete_account_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("delete_account_confirm_checkbox").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("confirm_delete_account_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("MySecret123!", submittedPassword)
    }

    @Test
    fun `plans screen removes in-app UPI UTR checkout while keeping active plan free trial referral and license cards`() {
        val vm = PosViewModel(app)
        val enStrings = AppLocalization.forLanguage("en")
        val paidPlans = vm.subscriptionPlans.value.filter { it.price > 0.0 }
        assertTrue("Expected default paid subscription plans", paidPlans.isNotEmpty())

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                val state by vm.uiState.collectAsState()
                CompositionLocalProvider(
                    LocalAppStrings provides enStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PlansScreen(
                            viewModel = vm,
                            uiState = state,
                            onOpenAdminConsole = {}
                        )
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("active_plan_card").performScrollTo().assertIsDisplayed()
        // Paid plans display informational tier badge without any UPI/UTR checkout
        val firstPaid = paidPlans.first()
        composeRule.onNodeWithTag("plan_status_badge_${firstPaid.id}").performScrollTo().assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Pay via UPI", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("UPI / NetBanking", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("UTR", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("SBI Settlement", substring = true, ignoreCase = true).fetchSemanticsNodes().size)

        // Referral & License Key Activation cards remain intact
        composeRule.onNodeWithTag("referral_program_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("license_activation_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("activate_license_button").performScrollTo().assertIsDisplayed()
    }
}
