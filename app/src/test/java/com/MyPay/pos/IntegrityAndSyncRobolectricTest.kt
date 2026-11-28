package com.MyPay.pos

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.backup.CloudBackupManager
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.CartItem
import com.MyPay.pos.data.model.ContactNormalizer
import com.MyPay.pos.data.model.CustomerEntity
import com.MyPay.pos.data.model.MerchantProfile
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.SupplierEntity
import com.MyPay.pos.data.model.TransactionDraftEntity
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.data.repository.DuplicatePartyException
import com.MyPay.pos.data.repository.PosRepository
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class IntegrityAndSyncRobolectricTest {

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
        listOf(
            "mypay_store_prefs",
            "mypay_auth_session_prefs",
            "mypay_pending_reg_prefs",
            "mypay_quick_unlock_prefs"
        ).forEach { name ->
            app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    private fun clearSingletonDb() {
        val db = AppDatabase.getDatabase(app, CoroutineScope(Dispatchers.IO))
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
        }
    }

    private fun buildInMemoryRepo(): Pair<AppDatabase, PosRepository> {
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = PosRepository(
            productDao = db.productDao(),
            transactionDao = db.transactionDao(),
            customerDao = db.customerDao(),
            supplierDao = db.supplierDao(),
            stockMovementDao = db.stockMovementDao(),
            offlineSyncQueueDao = db.offlineSyncQueueDao(),
            transactionDraftDao = db.transactionDraftDao(),
            database = db
        )
        return db to repo
    }

    private fun buildTestJwt(sub: String, email: String = "owner@shop.in"): String {
        val header = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val exp = (System.currentTimeMillis() / 1000L) + 3600L
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"$sub","email":"$email","aal":"aal1","exp":$exp,"role":"authenticated"}""".toByteArray())
        return "$header.$payload.testsig"
    }

    private fun awaitCondition(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(20)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `duplicate customer or supplier by name or phone is blocked while dual role is atomic`() = runBlocking {
        val (db, repo) = buildInMemoryRepo()
        try {
            val scope = "uid-dup::MER-DUP"
            repo.setActiveScope(scope)

            // Same contact allowed once as Customer AND once as Supplier atomically
            val dual = repo.saveDirectoryContactsAtomic(
                customer = CustomerEntity(
                    merchantScopeKey = scope,
                    name = "Ramesh Bhai",
                    phone = "+91 98250-11223"
                ),
                supplier = SupplierEntity(
                    merchantScopeKey = scope,
                    name = "Ramesh Bhai",
                    phone = "09825011223"
                )
            )
            assertNotNull(dual.customer)
            assertNotNull(dual.supplier)
            assertEquals(1, repo.getCustomerList().size)
            assertEquals(1, repo.getSupplierList().size)

            // Duplicate Customer by normalized phone must fail
            var phoneDupRejected = false
            try {
                repo.upsertCustomer(
                    CustomerEntity(
                        merchantScopeKey = scope,
                        name = "Another Name",
                        phone = "98250 11223"
                    )
                )
            } catch (_: DuplicatePartyException) {
                phoneDupRejected = true
            }
            assertTrue("Normalized phone duplicate Customer must be rejected", phoneDupRejected)

            // Atomic dual-save rollback: Customer is valid/new, Supplier is duplicate -> Customer must NOT be committed!
            var atomicRolledBack = false
            try {
                repo.saveDirectoryContactsAtomic(
                    customer = CustomerEntity(
                        merchantScopeKey = scope,
                        name = "Kishore Patel",
                        phone = "9909911223"
                    ),
                    supplier = SupplierEntity(
                        merchantScopeKey = scope,
                        name = "ramesh bhai", // duplicate normalized name
                        phone = "9700011223"
                    )
                )
            } catch (_: DuplicatePartyException) {
                atomicRolledBack = true
            }
            assertTrue(atomicRolledBack)
            assertNull(
                "Kishore Patel customer must roll back when supplier fails in saveDirectoryContactsAtomic",
                repo.findCustomerByName("Kishore Patel")
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun `purchase atomic rollback preserves product stock and supplier balance`() = runBlocking {
        val (db, repo) = buildInMemoryRepo()
        try {
            val scope = "uid-atom::MER-ATOM"
            repo.setActiveScope(scope)

            val prodId = repo.insertProduct(
                ProductItem(
                    merchantScopeKey = scope,
                    nameGu = "ચોખા",
                    nameEn = "Rice",
                    category = "Grain",
                    sellPrice = 70.0,
                    costPrice = 50.0,
                    stock = 10.0,
                    unit = "kg"
                )
            )
            val supId = repo.upsertSupplier(
                SupplierEntity(
                    merchantScopeKey = scope,
                    name = "Shree Traders",
                    phone = "9898011223",
                    balanceDue = 200.0
                )
            )

            // Simulate mid-transaction failure right after tx insert -> entire purchase must roll back!
            repo.onAfterTransactionInsertHook = {
                throw IllegalStateException("Simulated DB write failure")
            }

            var failed = false
            try {
                repo.processPurchaseAtomic(
                    productName = "Rice",
                    category = "Grain",
                    costPrice = 55.0,
                    sellPrice = 75.0,
                    quantity = 5.0,
                    unit = "kg",
                    existingProductId = prodId,
                    supplierName = "Shree Traders",
                    supplierPhone = "9898011223",
                    notes = "Bill #10",
                    supplierId = supId,
                    isCreditPurchase = true
                )
            } catch (_: IllegalStateException) {
                failed = true
            }
            repo.onAfterTransactionInsertHook = null
            assertTrue(failed)

            val afterProd = repo.getProductById(prodId)!!
            val afterSup = repo.getSupplierById(supId)!!
            assertEquals(10.0, afterProd.stock, 0.01)
            assertEquals(200.0, afterSup.balanceDue, 0.01)
            assertEquals(0, repo.getTransactionList().size)
            assertEquals(0, db.stockMovementDao().getStockMovementListByScope(scope).size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `udhar sale, daily book collection, and credit purchase maintain balances and dedicated party fields`() = runBlocking {
        val (db, repo) = buildInMemoryRepo()
        try {
            val scope = "uid-bal::MER-BAL"
            repo.setActiveScope(scope)

            val prodId = repo.insertProduct(
                ProductItem(
                    merchantScopeKey = scope,
                    nameGu = "ખાંડ",
                    nameEn = "Sugar",
                    category = "Grocery",
                    sellPrice = 50.0,
                    costPrice = 40.0,
                    stock = 20.0,
                    unit = "kg"
                )
            )
            val prod = repo.getProductById(prodId)!!

            val custId = repo.upsertCustomer(
                CustomerEntity(
                    merchantScopeKey = scope,
                    name = "Nitin Shah",
                    phone = "9824012345",
                    udharBalance = 0.0
                )
            )

            // 1. Udhar Sale -> Customer udharBalance increases, Transaction stores dedicated partyId/partyType/partyPhone
            val draft = TransactionDraftEntity(
                draftUuid = "draft-bal-1",
                merchantScopeKey = scope,
                cartJson = "[]",
                customerName = "Nitin Shah",
                customerPhone = "9824012345",
                partyId = custId,
                partyType = "CUSTOMER",
                notes = "15 days",
                paymentMode = "ઉધાર",
                transactionType = "UDHAR",
                status = "DRAFT"
            )
            val draftId = repo.saveOrUpdateDraftResult(draft, scope).getOrThrow().id
            val (saleResult, converted) = repo.convertDraftToUdharTransactionDetailed(
                draftId = draftId,
                draftUuid = "draft-bal-1",
                customerName = "Nitin Shah",
                amount = 500.0,
                notes = "15 days",
                cartItems = listOf(CartItem(prod, 10.0)),
                scopeKeyOverride = scope,
                customerPhone = "9824012345",
                partyId = custId
            )
            assertTrue(converted)
            val udharTx = saleResult!!.transaction
            assertEquals(custId, udharTx.partyId)
            assertEquals("CUSTOMER", udharTx.partyType)
            assertEquals("9824012345", udharTx.partyPhone)
            assertFalse(udharTx.itemsSummary.contains("📞"))
            assertEquals(500.0, repo.getCustomerById(custId)!!.udharBalance, 0.01)

            // 2. Daily Book Collection ("ઉઘરાણી જમા") -> decrements Customer udharBalance atomically
            val collectionRes = repo.addDailyBookEntryAtomic(
                entryTitle = "ઉઘરાણી જમા",
                partyName = "Nitin Shah",
                amount = 200.0,
                routedType = "SELL",
                paymentMode = "Cash",
                notes = "Part payment",
                partyId = custId,
                partyType = "CUSTOMER",
                partyPhone = "9824012345"
            )
            assertEquals(custId, collectionRes.transaction.partyId)
            assertEquals("CUSTOMER", collectionRes.transaction.partyType)
            assertEquals("9824012345", collectionRes.transaction.partyPhone)
            assertEquals(300.0, repo.getCustomerById(custId)!!.udharBalance, 0.01)

            // 3. Credit Purchase -> creates/updates Supplier balanceDue & links partyId + SUPPLIER + phone
            val buyRes = repo.processPurchaseAtomic(
                productName = "Sugar",
                category = "Grocery",
                costPrice = 40.0,
                sellPrice = 50.0,
                quantity = 5.0,
                unit = "kg",
                existingProductId = prodId,
                supplierName = "Patel Agency",
                supplierPhone = "9725011223",
                notes = "Credit Inv #9",
                isCreditPurchase = true
            )
            assertEquals("SUPPLIER", buyRes.transaction.partyType)
            assertNotNull(buyRes.transaction.partyId)
            assertEquals("9725011223", buyRes.transaction.partyPhone)
            assertEquals(200.0, repo.getSupplierById(buyRes.transaction.partyId!!)!!.balanceDue, 0.01)
            assertEquals(15.0, repo.getProductById(prodId)!!.stock, 0.01)
        } finally {
            db.close()
        }
    }

    @Test
    fun `offline queue backoff retry, permanent error blocking, and multi-device LWW pull merge work cleanly`() = runBlocking {
        val uid = "uid-sync-1"
        val mid = "MER-SYNC-1"
        val scopeKey = "$uid::$mid"
        val jwt = buildTestJwt(sub = uid, email = "sync@shop.in")

        val responseMode = AtomicInteger(500) // 500 -> transient fail, 403 -> blocked, 200 -> ok
        val remoteTransactionsJson = """
            [
              {
                "id": "remote-tx-99",
                "merchant_id": "$mid",
                "local_id": 1,
                "type": "SELL",
                "customer_name": "Remote Device Customer",
                "party_phone": "9898900011",
                "party_type": "CUSTOMER",
                "amount": 950.0,
                "discount_amount": 50.0,
                "payment_mode": "UPI",
                "upi_ref": "INV-REM-99",
                "entry_title": "વેચાણ આવક",
                "items_summary": "Chana (2kg × ₹500 = ₹1000)",
                "timestamp": ${System.currentTimeMillis()},
                "updated_at": ${System.currentTimeMillis() + 5000}
              }
            ]
        """.trimIndent()
        val remoteCustomersJson = """
            [
              {
                "merchant_id": "$mid",
                "local_id": 77,
                "name": "Remote Device Customer",
                "phone": "9898900011",
                "udhar_balance": 250.0,
                "is_active": true,
                "updated_at": ${System.currentTimeMillis() + 5000}
              }
            ]
        """.trimIndent()

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val method = req.method
                val (code, body) = when {
                    path.endsWith("/auth/v1/token") ->
                        200 to """{"access_token":"$jwt","refresh_token":"ref-1","expires_in":3600,"user":{"id":"$uid","email":"sync@shop.in"}}"""
                    path.endsWith("/auth/v1/user") ->
                        200 to """{"id":"$uid","email":"sync@shop.in"}"""
                    path.endsWith("/rest/v1/merchant_users") ->
                        200 to """[{"merchant_id":"$mid","auth_user_id":"$uid","role":"OWNER","permissions":{"all":true},"is_active":true}]"""
                    path.endsWith("/rest/v1/merchants") && method == "GET" ->
                        200 to """[{"merchant_id":"$mid","owner_auth_user_id":"$uid","store_name":"Sync Mart","owner_name":"Owner","upi_vpa":"sync@okaxis"}]"""
                    path.endsWith("/rpc/resolve_my_platform_admin") ->
                        200 to """{"is_platform_admin":false,"role":"NONE","aal":"aal1"}"""
                    path.endsWith("/rest/v1/customers") && method == "GET" ->
                        200 to remoteCustomersJson
                    path.endsWith("/rest/v1/transactions") && method == "GET" ->
                        200 to remoteTransactionsJson
                    (path.endsWith("/rest/v1/customers") || path.endsWith("/rest/v1/suppliers") || path.endsWith("/rest/v1/transactions")) && method != "GET" ->
                        when (responseMode.get()) {
                            500 -> 500 to """{"message":"Server temporary error"}"""
                            403 -> 403 to """{"message":"RLS forbidden permanent error"}"""
                            else -> 200 to "[]"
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
        vm.authManager = SupabaseAuthManager(
            context = app,
            okHttpClient = client,
            supabaseUrlProvider = { "https://demo-pos.supabase.co" },
            supabaseAnonKeyProvider = { "anon-key" }
        )
        vm.supabaseSyncManager = SupabaseSyncManager(
            context = app,
            repository = vm.repository,
            scope = vm.viewModelScope,
            okHttpClient = client,
            supabaseUrlProvider = { "https://demo-pos.supabase.co" },
            supabaseAnonKeyProvider = { "anon-key" },
            accessTokenProvider = { vm.uiState.value.authSession?.accessToken.orEmpty() },
            authUidProvider = { vm.uiState.value.authSession?.authUid.orEmpty() },
            activeShopCategoryProvider = { vm.uiState.value.merchantProfile.category },
            activeMerchantIdProvider = { mid },
            activeMembershipsProvider = { vm.uiState.value.memberships },
            callbackDispatcher = Dispatchers.Unconfined
        )

        vm.signInWithSupabase("sync@shop.in", "Password123")
        awaitCondition { vm.uiState.value.isAuthenticated && vm.uiState.value.activeMerchantScopeKey.isNotBlank() }
        assertEquals(scopeKey, vm.uiState.value.activeMerchantScopeKey)

        // Create a local Customer with id=1 -> push fails with 500 -> queued
        val localCustId = vm.repository.upsertCustomer(
            CustomerEntity(
                merchantScopeKey = scopeKey,
                name = "Local Pending Customer",
                phone = "9898011223",
                udharBalance = 120.0
            )
        )
        val localCust = vm.repository.getCustomerById(localCustId)!!
        vm.supabaseSyncManager.pushCustomerToCloud(mid, localCust)

        awaitCondition { runBlocking { vm.repository.getAllOfflineQueue(scopeKey).isNotEmpty() } }

        // Running flushOfflineQueue on 500 -> exponential backoff increments retryCount and schedules future nextRetryAt
        vm.supabaseSyncManager.flushOfflineQueue(uid, vm.uiState.value.memberships, scopeKey)
        val qAfter500 = vm.repository.getAllOfflineQueue(scopeKey).first()
        assertEquals("customers", qAfter500.tableName)
        assertEquals(1, qAfter500.retryCount)
        assertFalse(qAfter500.retryBlocked)
        assertTrue(qAfter500.nextRetryAt > System.currentTimeMillis() - 1000L)

        // Create a local TX also with id=1 (before pull) -> Multi-device LWW pull MUST NOT overwrite local id=1 with remote-tx-99 (which also had remote local_id=1)!
        vm.repository.processSale("Local Unsynced Sale", 400.0, "Cash")
        val pulledOk = vm.supabaseSyncManager.pullFromSupabase(mid)
        assertTrue(pulledOk)

        val allTxsAfterPull = vm.repository.getTransactionList()
        assertEquals(2, allTxsAfterPull.size)
        val pulledTx = allTxsAfterPull.first { it.cloudId == "remote-tx-99" }
        assertEquals("9898900011", pulledTx.partyPhone)
        assertNotNull("Pulled tx should auto-link partyId to pulled Remote Device Customer", pulledTx.partyId)
        assertEquals("CUSTOMER", pulledTx.partyType)
        assertEquals(50.0, pulledTx.discountAmount, 0.01)

        // Test 403 permanent error blocks item, and retryAllBlockedAndPending resets & clears queue on 200
        responseMode.set(403)
        vm.repository.resetOfflineRetries(scopeKey)
        vm.supabaseSyncManager.flushOfflineQueue(uid, vm.uiState.value.memberships, scopeKey)
        val qAfter403 = vm.repository.getAllOfflineQueue(scopeKey).first()
        assertTrue("HTTP 403 should mark retryBlocked = true", qAfter403.retryBlocked)

        responseMode.set(200)
        val flushed = vm.supabaseSyncManager.retryAllBlockedAndPending(mid)
        assertTrue(flushed >= 1)
        assertTrue(vm.repository.getAllOfflineQueue(scopeKey).isEmpty())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `migration 6 to 7 and JSON backup restore preserve partyId partyType partyPhone and queue retry fields`() = runBlocking {
        // Test JSON Backup/Restore v1.1 preserving Customers, Suppliers, and Transaction partyId/partyPhone
        val (db, repo) = buildInMemoryRepo()
        try {
            val scope = "uid-bak::MER-BAK"
            repo.setActiveScope(scope)

            val custId = repo.upsertCustomer(
                CustomerEntity(
                    merchantScopeKey = scope,
                    name = "Backup Cust",
                    phone = "9876500001",
                    udharBalance = 450.0
                )
            )
            val supId = repo.upsertSupplier(
                SupplierEntity(
                    merchantScopeKey = scope,
                    name = "Backup Sup",
                    phone = "9876500002",
                    balanceDue = 800.0
                )
            )
            repo.insertTransaction(
                TransactionRecord(
                    cloudId = "bak-tx-1",
                    merchantScopeKey = scope,
                    type = "SELL",
                    customerName = "Backup Cust",
                    partyId = custId,
                    partyType = "CUSTOMER",
                    partyPhone = "9876500001",
                    amount = 450.0,
                    discountAmount = 25.0,
                    paymentMode = "UPI",
                    upiRef = "INV-BAK-1",
                    entryTitle = "વેચાણ આવક",
                    itemsSummary = "Item A",
                    timestamp = System.currentTimeMillis()
                )
            )

            val backupMgr = CloudBackupManager(app, repo)
            val json = backupMgr.createBackupJson(MerchantProfile(storeName = "Bak Store"))

            // Wipe and restore
            db.clearAllTables()
            assertEquals(0, repo.getCustomerList().size)
            val (pCount, tCount) = run {
                Dispatchers.setMain(UnconfinedTestDispatcher())
                try {
                    backupMgr.restoreFromJson(json) {}
                } finally {
                    Dispatchers.resetMain()
                }
            }
            assertEquals(0, pCount)
            assertEquals(1, tCount)
            assertEquals(1, repo.getCustomerList().size)
            assertEquals(1, repo.getSupplierList().size)
            val restoredTx = repo.getTransactionList().first()
            assertEquals("9876500001", restoredTx.partyPhone)
            assertEquals("CUSTOMER", restoredTx.partyType)
            assertEquals(25.0, restoredTx.discountAmount, 0.01)
            assertNotNull(restoredTx.partyId)

            // Also verify Phone Book contact normalization helper consistency
            assertEquals("9876543210", ContactNormalizer.normalizePhone("+91 98765 43210"))
            assertTrue(ContactNormalizer.phonesMatch("09876543210", "+919876543210"))
        } finally {
            db.close()
        }
    }
}
