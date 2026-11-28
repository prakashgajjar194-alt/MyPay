package com.MyPay.pos

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.DEFAULT_SCOPE_KEY
import com.MyPay.pos.data.model.MerchantMembership
import com.MyPay.pos.data.model.OfflineSyncQueueItem
import com.MyPay.pos.data.repository.PosRepository
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.data.sync.SyncState
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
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
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class OfflineLogoutSyncRobolectricTest {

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
        val db = AppDatabase.getDatabase(app, kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO))
        runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            db.clearAllTables()
        }
    }

    private fun buildTestJwt(
        sub: String,
        email: String = "owner@shop.in",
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
            callbackDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
        )
    }

    private fun awaitAsyncIdle(vm: PosViewModel) {
        val deadline = System.currentTimeMillis() + 6_000L
        do {
            shadowOf(Looper.getMainLooper()).idle()
            if (!vm.uiState.value.authLoading && !vm.uiState.value.isLoggingOut) break
            Thread.sleep(20)
        } while (System.currentTimeMillis() < deadline)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `logout captures scope before clearing, holds login screen until cleanup completes, and guards concurrent logins`() {
        val uid = "uid-seq-101"
        val mid = "MER-SEQ-101"
        val expectedScope = "$uid::$mid"
        val jwt = buildTestJwt(sub = uid, email = "seq@shop.in")

        val logoutStartedLatch = CountDownLatch(1)
        val allowSignOutToFinish = CountDownLatch(1)

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                if (path.endsWith("/auth/v1/logout")) {
                    logoutStartedLatch.countDown()
                    allowSignOutToFinish.await(3, TimeUnit.SECONDS)
                    return@addInterceptor Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(204)
                        .message("No Content")
                        .body("".toResponseBody(null))
                        .build()
                }
                val (code, body) = when {
                    path.endsWith("/auth/v1/token") ->
                        200 to """{"access_token":"$jwt","refresh_token":"ref-seq","expires_in":3600,"user":{"id":"$uid","email":"seq@shop.in"}}"""
                    path.endsWith("/auth/v1/user") ->
                        200 to """{"id":"$uid","email":"seq@shop.in"}"""
                    path.endsWith("/rest/v1/merchant_users") ->
                        200 to """[{"merchant_id":"$mid","auth_user_id":"$uid","role":"OWNER","permissions":{"all":true},"is_active":true}]"""
                    path.endsWith("/rest/v1/merchants") ->
                        200 to """[{"merchant_id":"$mid","owner_auth_user_id":"$uid","store_name":"Seq Mart","owner_name":"Seq Owner","upi_vpa":"seq@okaxis"}]"""
                    path.endsWith("/rpc/resolve_my_platform_admin") ->
                        200 to """{"is_platform_admin":false,"role":"NONE","aal":"aal1"}"""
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

        vm.signInWithSupabase("seq@shop.in", "Password123")
        awaitAsyncIdle(vm)
        assertEquals(AppScreen.DASHBOARD, vm.uiState.value.currentScreen)
        assertEquals(expectedScope, vm.uiState.value.activeMerchantScopeKey)

        // Seed synced + unsynced transactions for expectedScope
        runBlocking {
            val syncedTx = vm.repository.processSale("Synced Customer", 100.0, "Cash")
            vm.repository.markTransactionSynced(syncedTx.id, syncedTx.cloudId, expectedScope)
            val unsyncedTx = vm.repository.processSale("Unsynced Customer", 350.0, "UPI")
            vm.repository.enqueueOfflineSync(
                OfflineSyncQueueItem(
                    authUid = uid,
                    merchantId = mid,
                    scopeKey = expectedScope,
                    operationType = "UPSERT",
                    tableName = "transactions",
                    localRecordId = unsyncedTx.id,
                    payloadJson = """{"id":"${unsyncedTx.cloudId}","merchant_id":"$mid","local_id":${unsyncedTx.id},"amount":350.0}"""
                )
            )
            assertEquals(2, vm.repository.getTransactionList().size)
        }

        // Start logout -> signOut pauses on allowSignOutToFinish
        vm.logout(clearQuickUnlock = true)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Sign-out network call should begin asynchronously", logoutStartedLatch.await(3, TimeUnit.SECONDS))

        // Login screen MUST NOT be active yet while cleanup is still running!
        assertTrue(vm.uiState.value.isLoggingOut)
        assertTrue(vm.uiState.value.authLoading)
        assertFalse(vm.uiState.value.currentScreen == AppScreen.AUTH_REGISTRATION)

        // Concurrent login attempt while isLoggingOut == true must be ignored
        vm.signInWithSupabase("other@shop.in", "Password123")
        assertTrue(vm.uiState.value.isLoggingOut)

        // Release signOut -> cleanup finishes using capturedScope -> Login Screen activates afterwards
        allowSignOutToFinish.countDown()
        awaitAsyncIdle(vm)

        assertFalse(vm.uiState.value.isLoggingOut)
        assertFalse(vm.uiState.value.isAuthenticated)
        assertEquals(AppScreen.AUTH_REGISTRATION, vm.uiState.value.currentScreen)
        assertEquals("", vm.uiState.value.activeMerchantScopeKey)
        assertEquals(DEFAULT_SCOPE_KEY, vm.repository.currentScopeKey())

        // Synced cache deleted, unsynced transaction and pending queue strictly preserved under expectedScope!
        runBlocking {
            val remainingAll = vm.repository.allTransactions.let {
                vm.repository.setActiveScope(expectedScope)
                val list = vm.repository.getTransactionList()
                vm.repository.setActiveScope(DEFAULT_SCOPE_KEY)
                list
            }
            assertEquals(1, remainingAll.size)
            assertFalse(remainingAll.first().isSynced)
            assertEquals(350.0, remainingAll.first().amount, 0.01)
            assertEquals(1, vm.repository.getUnsyncedTransactions(expectedScope).size)
            assertEquals(1, vm.repository.getPendingOfflineQueue(expectedScope).size)
        }
    }

    @Test
    fun `capturedScope cleanup works even when active scope shifted and deleteAllTransactions never wipes unsynced`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = PosRepository(
                productDao = db.productDao(),
                transactionDao = db.transactionDao(),
                customerDao = db.customerDao(),
                supplierDao = db.supplierDao(),
                stockMovementDao = db.stockMovementDao(),
                offlineSyncQueueDao = db.offlineSyncQueueDao()
            )
            val scopeA = "uid-cap-A::MER-CAP-1"
            repo.setActiveScope(scopeA)

            val syncedTx = repo.processSale("Synced A", 120.0, "Cash")
            repo.markTransactionSynced(syncedTx.id, syncedTx.cloudId, scopeA)
            val unsyncedTx = repo.processSale("Unsynced A", 450.0, "UPI")
            repo.enqueueOfflineSync(
                OfflineSyncQueueItem(
                    authUid = "uid-cap-A",
                    merchantId = "MER-CAP-1",
                    scopeKey = scopeA,
                    operationType = "UPSERT",
                    tableName = "transactions",
                    localRecordId = unsyncedTx.id,
                    payloadJson = "{}"
                )
            )
            // Duplicate enqueue for same record must deduplicate instead of stacking
            repo.enqueueOfflineSync(
                OfflineSyncQueueItem(
                    authUid = "uid-cap-A",
                    merchantId = "MER-CAP-1",
                    scopeKey = scopeA,
                    operationType = "UPSERT",
                    tableName = "transactions",
                    localRecordId = unsyncedTx.id,
                    payloadJson = "{}"
                )
            )
            assertEquals(1, repo.getPendingOfflineQueue(scopeA).size)

            // deleteAllTransactions must only delete synced transactions, never unsynced ones
            repo.deleteAllTransactions()
            assertEquals(1, repo.getTransactionList().size)
            assertEquals(unsyncedTx.id, repo.getTransactionList().first().id)

            // Re-insert synced row and simulate _activeScopeKey drifting before async clear finishes
            val syncedTx2 = repo.processSale("Synced A2", 80.0, "Cash")
            repo.markTransactionSynced(syncedTx2.id, syncedTx2.cloudId, scopeA)
            repo.setActiveScope(DEFAULT_SCOPE_KEY)

            // Cleanup with explicit capturedScopeKey cleans scopeA synced cache even when current _activeScopeKey is DEFAULT!
            repo.clearAllSensitiveDataOnLogout(capturedScopeKey = scopeA)

            assertEquals(DEFAULT_SCOPE_KEY, repo.currentScopeKey())
            val status = repo.getScopeSyncStatus(scopeA)
            assertEquals(1, status.unsyncedTransactionsCount)
            assertEquals(1, status.pendingQueueCount)
            assertEquals(1, status.distinctPendingCount)
            assertFalse(status.allSynced)

            repo.setActiveScope(scopeA)
            val afterList = repo.getTransactionList()
            assertEquals(1, afterList.size)
            assertFalse(afterList.first().isSynced)
            assertEquals(450.0, afterList.first().amount, 0.01)
        } finally {
            db.close()
        }
    }

    @Test
    fun `isSynced becomes true ONLY after HTTP 200 and cross-merchant re-login never shows another merchant pending txs`() {
        val uidA = "uid-merchant-A"
        val midA = "MER-ALPHA-1"
        val scopeA = "$uidA::$midA"
        val jwtA = buildTestJwt(sub = uidA, email = "alpha@shop.in")

        val uidB = "uid-merchant-B"
        val midB = "MER-BETA-2"
        val scopeB = "$uidB::$midB"
        val jwtB = buildTestJwt(sub = uidB, email = "beta@shop.in")

        var txPostStatusCode = 500
        val postedMerchantIds = mutableListOf<String>()

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val bodyText = okio.Buffer().also { req.body?.writeTo(it) }.readUtf8()

                val (code, respBody) = when {
                    path.endsWith("/auth/v1/logout") -> 204 to ""
                    path.endsWith("/auth/v1/token") -> {
                        if (bodyText.contains("alpha@shop.in")) {
                            200 to """{"access_token":"$jwtA","refresh_token":"ref-A","expires_in":3600,"user":{"id":"$uidA","email":"alpha@shop.in"}}"""
                        } else {
                            200 to """{"access_token":"$jwtB","refresh_token":"ref-B","expires_in":3600,"user":{"id":"$uidB","email":"beta@shop.in"}}"""
                        }
                    }
                    path.endsWith("/auth/v1/user") -> {
                        val authHeader = req.header("Authorization").orEmpty()
                        if (authHeader.contains(jwtA)) {
                            200 to """{"id":"$uidA","email":"alpha@shop.in"}"""
                        } else {
                            200 to """{"id":"$uidB","email":"beta@shop.in"}"""
                        }
                    }
                    path.endsWith("/rest/v1/merchant_users") -> {
                        if (req.url.toString().contains(uidA)) {
                            200 to """[{"merchant_id":"$midA","auth_user_id":"$uidA","role":"OWNER","permissions":{"all":true},"is_active":true}]"""
                        } else {
                            200 to """[{"merchant_id":"$midB","auth_user_id":"$uidB","role":"OWNER","permissions":{"all":true},"is_active":true}]"""
                        }
                    }
                    path.endsWith("/rest/v1/merchants") -> {
                        if (req.url.toString().contains(midA)) {
                            200 to """[{"merchant_id":"$midA","owner_auth_user_id":"$uidA","store_name":"Alpha Store","owner_name":"Owner A","upi_vpa":"alpha@okicici"}]"""
                        } else {
                            200 to """[{"merchant_id":"$midB","owner_auth_user_id":"$uidB","store_name":"Beta Store","owner_name":"Owner B","upi_vpa":"beta@oksbi"}]"""
                        }
                    }
                    path.endsWith("/rest/v1/transactions") && req.method == "POST" -> {
                        if (bodyText.contains(midA)) postedMerchantIds.add(midA)
                        if (bodyText.contains(midB)) postedMerchantIds.add(midB)
                        txPostStatusCode to if (txPostStatusCode >= 400) """{"error":"Server sync error"}""" else "[]"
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
                    .body(respBody.toResponseBody(null))
                    .build()
            }
            .build()

        val vm = PosViewModel(app)
        attachMockClient(vm, mockClient)

        // 1. Merchant A logs in and creates an offline transaction while server returns HTTP 500
        vm.signInWithSupabase("alpha@shop.in", "Password123")
        awaitAsyncIdle(vm)
        assertEquals(scopeA, vm.uiState.value.activeMerchantScopeKey)

        txPostStatusCode = 500
        runBlocking {
            val offlineTx = vm.repository.processSale("Offline Alpha", 777.0, "Cash")
            val pushOk = vm.supabaseSyncManager.pushTransactionImmediate(midA, offlineTx, scopeA)
            assertFalse(pushOk)

            // isSynced MUST stay false on 500 and item MUST be in queue + transaction table
            val unsyncedA = vm.repository.getUnsyncedTransactions(scopeA)
            val queueA = vm.repository.getPendingOfflineQueue(scopeA)
            assertEquals(1, unsyncedA.size)
            assertFalse(unsyncedA.first().isSynced)
            assertEquals(1, queueA.size)

            // Sync pull cannot mark SyncState.SYNCED while pending queue / unsynced transactions remain!
            vm.supabaseSyncManager.pullFromSupabase(midA)
            assertFalse(vm.supabaseSyncManager.syncState.value is SyncState.SYNCED)
            assertFalse(vm.supabaseSyncManager.pendingSyncStatus.value.allSynced)
        }

        // 2. Merchant A logs out cleanly
        vm.logout(clearQuickUnlock = true)
        awaitAsyncIdle(vm)
        assertEquals(AppScreen.AUTH_REGISTRATION, vm.uiState.value.currentScreen)

        // 3. Merchant B logs in -> MUST NOT see or flush Merchant A's pending transactions or queue items!
        txPostStatusCode = 200
        postedMerchantIds.clear()
        vm.signInWithSupabase("beta@shop.in", "Password123")
        awaitAsyncIdle(vm)

        assertEquals(scopeB, vm.uiState.value.activeMerchantScopeKey)
        runBlocking {
            assertEquals(0, vm.repository.getTransactionList().size)
            assertEquals(0, vm.repository.getPendingOfflineQueue(scopeB).size)
            assertEquals(0, vm.uiState.value.pendingSyncCount)
            assertTrue("Merchant B login must never flush Merchant A records", midA !in postedMerchantIds)
            // Merchant A's pending data is STILL safely untouched
            assertEquals(1, vm.repository.getUnsyncedTransactions(scopeA).size)
            assertEquals(1, vm.repository.getPendingOfflineQueue(scopeA).size)
        }

        // 4. Merchant B logs out, Merchant A logs back in -> old scope restored, unsynced tx loaded & synced to HTTP 200!
        vm.logout(clearQuickUnlock = true)
        awaitAsyncIdle(vm)

        postedMerchantIds.clear()
        vm.signInWithSupabase("alpha@shop.in", "Password123")
        awaitAsyncIdle(vm)
        assertEquals(scopeA, vm.uiState.value.activeMerchantScopeKey)

        // Wait briefly for startRealtimeSync() background pull/flush to complete under Dispatchers.IO
        runBlocking {
            val deadline = System.currentTimeMillis() + 5_000L
            while (System.currentTimeMillis() < deadline) {
                val st = vm.repository.getScopeSyncStatus(scopeA)
                if (st.allSynced) break
                Thread.sleep(25)
            }
            val finalStatus = vm.repository.getScopeSyncStatus(scopeA)
            assertTrue("Expected both queue and tx to be synced after HTTP 200 re-login sync, status=$finalStatus", finalStatus.allSynced)
            assertEquals(0, finalStatus.unsyncedTransactionsCount)
            assertEquals(0, finalStatus.pendingQueueCount)
            assertTrue(midA in postedMerchantIds)

            val restoredTxs = vm.repository.getTransactionList()
            assertEquals(1, restoredTxs.size)
            assertTrue(restoredTxs.first().isSynced)
            assertEquals(777.0, restoredTxs.first().amount, 0.01)
            assertNotNull(restoredTxs.first().cloudId)
            assertTrue(vm.supabaseSyncManager.syncState.value is SyncState.SYNCED)
        }
    }
}
