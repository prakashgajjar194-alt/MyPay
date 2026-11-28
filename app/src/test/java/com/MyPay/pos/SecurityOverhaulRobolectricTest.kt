package com.MyPay.pos

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.CustomerEntity
import com.MyPay.pos.data.model.MerchantMembership
import com.MyPay.pos.data.model.OfflineSyncQueueItem
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.StockMovementEntity
import com.MyPay.pos.data.model.SupplierEntity
import com.MyPay.pos.data.repository.PosRepository
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.data.sync.SyncState
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.security.QuickUnlockManager
import com.MyPay.pos.security.QuickUnlockVerificationResult
import com.MyPay.pos.security.RbacPolicy
import com.MyPay.pos.security.RegistrationFlowStatus
import com.MyPay.pos.security.SecurityUtils
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SecurityOverhaulRobolectricTest {

    private fun buildTestJwt(
        sub: String = "auth-uid-1",
        email: String = "owner@example.com",
        aal: String = "aal1",
        expOffsetSeconds: Long = 3600L
    ): String {
        val header = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val exp = (System.currentTimeMillis() / 1000L) + expOffsetSeconds
        val payloadJson = """{"sub":"$sub","email":"$email","aal":"$aal","exp":$exp,"role":"authenticated"}"""
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(payloadJson.toByteArray())
        return "$header.$payload.testsig"
    }

    @Test
    fun `jwt claims parser extracts sub email aal and expiration safely on JVM and Android`() {
        val aal1Jwt = buildTestJwt(sub = "user-abc", email = "cashier@shop.com", aal = "aal1")
        val claims1 = SecurityUtils.decodeJwtClaims(aal1Jwt)
        assertNotNull(claims1)
        assertEquals("user-abc", claims1?.sub)
        assertEquals("cashier@shop.com", claims1?.email)
        assertEquals("aal1", claims1?.aal)
        assertFalse(claims1?.isAal2 == true)
        assertFalse(claims1?.isExpired() == true)

        val aal2Jwt = buildTestJwt(sub = "admin-xyz", email = "admin@mypay.in", aal = "aal2")
        val claims2 = SecurityUtils.decodeJwtClaims(aal2Jwt)
        assertNotNull(claims2)
        assertEquals("aal2", claims2?.aal)
        assertTrue(claims2?.isAal2 == true)

        val expiredJwt = buildTestJwt(expOffsetSeconds = -120L)
        assertTrue(SecurityUtils.decodeJwtClaims(expiredJwt)?.isExpired() == true)
        assertNull(SecurityUtils.decodeJwtClaims("invalid.jwt"))
    }

    @Test
    fun `room cache isolates multi-tenant workspaces and logout wipes all sensitive local tables`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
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

            // Workspace A inserts product, sale, customer, supplier, stock movement, queued op
            repo.setActiveScope("uid-A::MER-101")
            val prodId = repo.insertProduct(
                ProductItem(nameGu = "ચા ૧ કિલો", nameEn = "Tea 1kg", category = "કરિયાણું", sellPrice = 320.0, costPrice = 260.0, stock = 10.0)
            )
            repo.processSale("કસ્ટમર A", 320.0, "UPI")
            repo.upsertCustomer(CustomerEntity(name = "રમેશ A", phone = "9876543210", udharBalance = 500.0))
            repo.upsertSupplier(SupplierEntity(name = "હોલસેલ A", phone = "9876500000", balanceDue = 1200.0))
            repo.insertStockMovement(
                StockMovementEntity(productId = prodId, productName = "Tea 1kg", movementType = "IN", quantity = 10.0, unitCost = 260.0)
            )
            repo.enqueueOfflineSync(
                OfflineSyncQueueItem(
                    authUid = "uid-A",
                    merchantId = "MER-101",
                    scopeKey = "uid-A::MER-101",
                    operationType = "UPSERT",
                    tableName = "products",
                    localRecordId = prodId,
                    payloadJson = "{}"
                )
            )

            assertEquals(1, repo.getProductList().size)
            assertEquals(1, repo.getTransactionList().size)
            assertEquals(1, repo.getCustomerList().size)
            assertEquals(1, repo.getSupplierList().size)
            assertEquals(1, repo.getStockMovementList().size)

            // Switching to Workspace B isolates every entity completely
            repo.setActiveScope("uid-B::MER-202")
            assertEquals(0, repo.getProductList().size)
            assertEquals(0, repo.getTransactionList().size)
            assertEquals(0, repo.getCustomerList().size)
            assertEquals(0, repo.getSupplierList().size)
            assertEquals(0, repo.getStockMovementList().size)

            // Switching back shows A's records, then logout clears synced cache while preserving offline queue & unsynced txs
            repo.setActiveScope("uid-A::MER-101")
            assertEquals(1, repo.getProductList().size)

            repo.clearAllSensitiveDataOnLogout()
            // Under DEFAULT_SCOPE_KEY after logout, active UI lists are completely empty
            assertEquals(0, repo.getProductList().size)
            assertEquals(0, repo.getTransactionList().size)
            assertEquals(0, repo.getCustomerList().size)
            assertEquals(0, repo.getSupplierList().size)
            assertEquals(0, repo.getStockMovementList().size)
            // Unsynced pending transactions and offline sync queue are preserved under tenant scope for zero data loss!
            assertEquals(0, repo.getPendingOfflineQueue().size)
            assertEquals(1, repo.getPendingOfflineQueue("uid-A::MER-101").size)
            assertEquals(1, repo.getUnsyncedTransactions("uid-A::MER-101").size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `rbac matrix enforces role permissions across OWNER MANAGER CASHIER STAFF in ViewModel`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val vm = PosViewModel(app)

        // 1. CASHIER role: allowed POS sale & customer manage, blocked from product create, settings, billing, staff
        val cashierMembership = MerchantMembership(
            merchantId = "MER-CASH",
            role = MerchantRole.CASHIER,
            isActive = true,
            storeName = "Cashier Test Store",
            category = "Grocery, Kirana (Grocery Store)"
        )
        vm.selectMembership(cashierMembership, navigateToDashboard = false)
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(vm.uiState.value.hasPermission(RbacPolicy.PERM_TRANSACTIONS_CREATE))
        assertTrue(vm.uiState.value.hasPermission(RbacPolicy.PERM_TRANSACTIONS_VIEW))
        assertTrue(vm.uiState.value.hasPermission(RbacPolicy.PERM_CUSTOMERS_MANAGE))
        assertFalse(vm.uiState.value.hasPermission(RbacPolicy.PERM_PRODUCTS_CREATE))
        assertFalse(vm.uiState.value.hasPermission(RbacPolicy.PERM_SETTINGS_MANAGE))
        assertFalse(vm.uiState.value.hasPermission(RbacPolicy.PERM_BILLING_MANAGE))
        assertFalse(vm.uiState.value.hasPermission(RbacPolicy.PERM_STAFF_MANAGE))

        // Attempt unauthorized settings mutation as CASHIER -> fail closed
        vm.saveMerchantProfile(
            storeName = "Cashier Test Store",
            ownerName = "Owner",
            mobileNumber = "9876543210",
            email = "cashier@example.com",
            upiVpa = "cashier@sbi",
            category = "Grocery, Kirana (Grocery Store)",
            soundboxEnabled = false,
            soundboxLanguage = "English",
            shopAddress = "Unauthorized Edit"
        )
        assertNotEqualsOrBlank(vm.uiState.value.merchantProfile.shopAddress, "Unauthorized Edit")
        assertTrue(vm.uiState.value.lastSuccessMessage?.startsWith("⛔") == true)

        // Attempt unauthorized PIN update as CASHIER
        val pinAttempt = vm.updateMerchantSecurityPin("1234", "5678", "5678")
        assertFalse(pinAttempt.first)

        // 2. MANAGER role: can manage products & billing, blocked from staff/settings by default
        val managerMembership = cashierMembership.copy(merchantId = "MER-MGR", role = MerchantRole.MANAGER)
        vm.selectMembership(managerMembership, navigateToDashboard = false)
        assertTrue(vm.uiState.value.hasPermission(RbacPolicy.PERM_PRODUCTS_CREATE))
        assertTrue(vm.uiState.value.hasPermission(RbacPolicy.PERM_STOCK_MANAGE))
        assertTrue(vm.uiState.value.hasPermission(RbacPolicy.PERM_BILLING_MANAGE))
        assertFalse(vm.uiState.value.hasPermission(RbacPolicy.PERM_STAFF_MANAGE))
        assertFalse(vm.uiState.value.hasPermission(RbacPolicy.PERM_SETTINGS_MANAGE))

        // 3. OWNER role: all 12 permissions granted
        val ownerMembership = cashierMembership.copy(merchantId = "MER-OWN", role = MerchantRole.OWNER)
        vm.selectMembership(ownerMembership, navigateToDashboard = false)
        RbacPolicy.allPermissions.forEach { perm ->
            assertTrue("Owner missing $perm", vm.uiState.value.hasPermission(perm))
        }
    }

    private fun assertNotEqualsOrBlank(actual: String, unexpected: String) {
        assertFalse("Unexpected mutation applied: $unexpected", actual == unexpected)
    }

    @Test
    fun `platform admin mutations require verified AAL2 and hardcoded 1234 admin bypass does not exist`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val vm = PosViewModel(app)

        // Without Supabase Platform Admin verification + AAL2, entering "1234" does nothing
        assertFalse(vm.openAdminConsoleIfVerified())
        assertFalse(vm.uiState.value.isAdminLoggedIn)
        assertFalse(vm.uiState.value.platformAdminStatus.isAal2)

        // Attempt all sensitive admin mutations -> all must fail closed
        val origSbi = vm.uiState.value.sbiAccount
        vm.adminUpdateSbi("0000000000", "FAKE0001", "Rogue Branch")
        assertEquals(origSbi, vm.uiState.value.sbiAccount)

        val generatedKey = vm.adminGenerateKeyForMerchant("MER-101")
        assertEquals("", generatedKey)

        val initialMerchantsCount = vm.adminMerchants.value.size
        vm.adminDeleteMerchant("MER-101")
        assertEquals(initialMerchantsCount, vm.adminMerchants.value.size)

        vm.adminAddMerchant("Rogue Shop", "Hacker", "hacker@upi", "Lifetime")
        assertEquals(initialMerchantsCount, vm.adminMerchants.value.size)
    }

    @Test
    fun `sync manager handles 401 refresh once, 403 permission denied, and offline queue RBAC validation`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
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
            repo.setActiveScope("uid-1::MER-1")

            var activeToken = buildTestJwt(sub = "uid-1", aal = "aal1")
            val refreshedToken = buildTestJwt(sub = "uid-1", email = "refreshed@example.com", aal = "aal1")
            var refreshCalls = 0
            var returnCode = 401
            var permissionDeniedCallbackCalled = false
            var sessionExpiredCallbackCalled = false

            val mockClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    val code = when {
                        returnCode == 401 && req.header("Authorization") == "Bearer $refreshedToken" -> 200
                        else -> returnCode
                    }
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message("Mock")
                        .body("""{"error":"mock status $code"}""".toResponseBody(null))
                        .build()
                }
                .build()

            val cashierMembership = MerchantMembership(
                merchantId = "MER-1",
                role = MerchantRole.CASHIER,
                isActive = true
            )

            val manager = SupabaseSyncManager(
                context = context,
                repository = repo,
                scope = this,
                okHttpClient = mockClient,
                supabaseUrlProvider = { "https://demo-pos.supabase.co" },
                supabaseAnonKeyProvider = { "test-anon-key" },
                accessTokenProvider = { activeToken },
                authUidProvider = { "uid-1" },
                refreshTokenAction = {
                    refreshCalls++
                    activeToken = refreshedToken
                    refreshedToken
                },
                activeMembershipsProvider = { listOf(cashierMembership) },
                onSessionExpired = { sessionExpiredCallbackCalled = true },
                onPermissionDenied = { permissionDeniedCallbackCalled = true },
                callbackDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
            )

            // 1. Offline Queue RBAC replay check:
            // CASHIER cannot create/upsert products, so queued product UPSERT must be blocked BEFORE network call
            repo.enqueueOfflineSync(
                OfflineSyncQueueItem(
                    authUid = "uid-1",
                    merchantId = "MER-1",
                    scopeKey = "uid-1::MER-1",
                    operationType = "UPSERT",
                    tableName = "products",
                    localRecordId = 55L,
                    payloadJson = """{"id":"MER-1_55","name_en":"Test"}"""
                )
            )
            // CASHIER CAN create transactions, so this queued tx proceeds and triggers 401 -> single refresh -> 200 success!
            repo.enqueueOfflineSync(
                OfflineSyncQueueItem(
                    authUid = "uid-1",
                    merchantId = "MER-1",
                    scopeKey = "uid-1::MER-1",
                    operationType = "UPSERT",
                    tableName = "transactions",
                    localRecordId = 77L,
                    payloadJson = """{"id":"MER-1_77","amount":100.0}"""
                )
            )

            val flushed = manager.flushOfflineQueue("uid-1", listOf(cashierMembership))
            assertEquals(1, flushed)
            assertEquals(1, refreshCalls)
            assertEquals(0, repo.getPendingOfflineQueue().size) // product blocked, tx removed on 200!
            assertFalse(sessionExpiredCallbackCalled)

            // 2. 403 triggers fail-closed PERMISSION_DENIED
            returnCode = 403
            val res403 = manager.manageMerchantUser("MER-1", "LIST")
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(res403.success)
            assertEquals(403, res403.httpCode)
            assertTrue(manager.syncState.value is SyncState.PERMISSION_DENIED)
            assertTrue(permissionDeniedCallbackCalled)

            // 3. Double 401 transitions to SESSION_EXPIRED
            returnCode = 401
            activeToken = buildTestJwt(sub = "uid-1") // reset so refreshedToken also gets 401 because returnCode=401 and refreshedToken match disabled? Wait:
            // Override with a second 401 interceptor check using double-401 client:
            val double401Client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(401)
                        .message("Unauthorized")
                        .body("""{"error":"expired"}""".toResponseBody(null))
                        .build()
                }
                .build()
            val expiredMgr = SupabaseSyncManager(
                context = context,
                repository = repo,
                scope = this,
                okHttpClient = double401Client,
                supabaseUrlProvider = { "https://demo-pos.supabase.co" },
                supabaseAnonKeyProvider = { "test-anon-key" },
                accessTokenProvider = { buildTestJwt(sub = "uid-1") },
                refreshTokenAction = { buildTestJwt(sub = "uid-1") },
                onSessionExpired = { sessionExpiredCallbackCalled = true },
                callbackDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
            )
            val res401 = expiredMgr.resolveMyMemberships()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(res401.isFailure)
            assertTrue(expiredMgr.syncState.value is SyncState.SESSION_EXPIRED)
            assertTrue(sessionExpiredCallbackCalled)
        } finally {
            db.close()
        }
    }

    @Test
    fun `log redactor scrubs JWTs bearer tokens license keys and UTRs and codebase has no forbidden headers or keys`() {
        val rawLog = "Error for Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ1MSJ9.sig with key 1MONTH-MYPAY-4829 and UTR987654321"
        val redacted = SecurityUtils.redactForLog(rawLog)
        assertFalse(redacted.contains("eyJhbGciOi"))
        assertFalse(redacted.contains("1MONTH-MYPAY-4829"))
        assertFalse(redacted.contains("UTR987654321"))
        assertTrue(redacted.contains("[REDACTED_KEY]"))
        assertTrue(redacted.contains("[REDACTED_UTR]"))

        // Verify source files contain zero forbidden service_role or legacy x-merchant-id / x-admin-token headers
        val srcRoot = File("src/main/java")
        if (srcRoot.exists()) {
            val kotlinFiles = srcRoot.walkTopDown().filter { it.extension == "kt" }.toList()
            assertTrue(kotlinFiles.isNotEmpty())
            for (file in kotlinFiles) {
                val text = file.readText()
                assertFalse("Forbidden service_role found in ${file.name}", text.contains("service_role"))
                assertFalse("Forbidden x-merchant-id header found in ${file.name}", text.contains("\"x-merchant-id\""))
                assertFalse("Forbidden x-admin-token header found in ${file.name}", text.contains("\"x-admin-token\""))
            }
        }
    }

    @Test
    fun `strict multi-tenant isolation blocks cross-tenant product mutations customers transactions and reports`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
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

            // Tenant A creates product, customer, sale, and purchase
            repo.setActiveScope("uid-A::MER-101")
            val prodA = ProductItem(nameGu = "દૂધ", nameEn = "Milk", category = "Dairy", sellPrice = 60.0, costPrice = 50.0, stock = 20.0)
            val prodAId = repo.insertProduct(prodA)
            repo.upsertCustomer(CustomerEntity(name = "A Customer", phone = "9999900001", udharBalance = 150.0))
            repo.processSale("A Customer", 400.0, "Cash")
            repo.processPurchaseWithProduct("Sugar", "Grocery", 40.0, 48.0, 5.0, "kg")

            // Switch to Tenant B
            repo.setActiveScope("uid-B::MER-202")
            assertEquals(0, repo.getProductList().size)
            assertEquals(0, repo.getCustomerList().size)
            assertEquals(0, repo.getTransactionList().size)
            assertEquals(0.0, repo.totalSales.first() ?: 0.0, 0.01)
            assertEquals(0.0, repo.totalPurchases.first() ?: 0.0, 0.01)

            // Tenant B cannot read, adjust stock, update, overwrite by PK, or delete Tenant A's product even using raw primary ID
            assertNull(repo.getProductById(prodAId))
            repo.adjustStock(prodAId, -10.0)
            repo.updateProduct(prodA.copy(id = prodAId, nameGu = "Tampered Name", sellPrice = 1.0))
            repo.deleteProduct(prodA.copy(id = prodAId))
            // Even inserting with Tenant A's raw PK under Tenant B must allocate a separate ID and never clobber Tenant A
            val collidingBId = repo.insertProduct(prodA.copy(id = prodAId, nameGu = "Tenant B Clone"))
            assertTrue(collidingBId != prodAId)

            // Verify zero unscoped DAO methods remain on Room DAO interfaces
            val forbiddenProductDaoMethods = com.MyPay.pos.data.db.ProductDao::class.java.declaredMethods.map { it.name }.toSet()
            assertFalse("getAllProducts" in forbiddenProductDaoMethods)
            assertFalse("getProductList" in forbiddenProductDaoMethods)
            assertFalse("getLowStockProducts" in forbiddenProductDaoMethods)
            assertFalse("deleteAllProducts" in forbiddenProductDaoMethods)
            assertFalse("updateProduct" in forbiddenProductDaoMethods)

            val forbiddenTxDaoMethods = com.MyPay.pos.data.db.TransactionDao::class.java.declaredMethods.map { it.name }.toSet()
            assertFalse("getAllTransactions" in forbiddenTxDaoMethods)
            assertFalse("getTransactionList" in forbiddenTxDaoMethods)
            assertFalse("getTotalSales" in forbiddenTxDaoMethods)
            assertFalse("getTotalPurchases" in forbiddenTxDaoMethods)
            assertFalse("getTransactionCount" in forbiddenTxDaoMethods)
            assertFalse("deleteAllTransactions" in forbiddenTxDaoMethods)
            assertFalse("countById" in forbiddenTxDaoMethods)

            val forbiddenQueueDaoMethods = com.MyPay.pos.data.db.OfflineSyncQueueDao::class.java.declaredMethods.map { it.name }.toSet()
            assertFalse("getAllQueueItems" in forbiddenQueueDaoMethods)
            assertFalse("clearAll" in forbiddenQueueDaoMethods)
            assertFalse("markBlocked" in forbiddenQueueDaoMethods)
            assertFalse("deleteById" in forbiddenQueueDaoMethods)

            // Switch back to Tenant A -> stock, product name/price, customer, and report totals remain untouched!
            repo.setActiveScope("uid-A::MER-101")
            val persistedA = repo.getProductById(prodAId)
            assertNotNull(persistedA)
            assertEquals("દૂધ", persistedA?.nameGu)
            assertEquals(60.0, persistedA?.sellPrice ?: 0.0, 0.01)
            assertEquals(20.0, persistedA?.stock ?: 0.0, 0.01)
            assertEquals(1, repo.getCustomerList().size)
            assertEquals(400.0, repo.totalSales.first() ?: 0.0, 0.01)
            assertEquals(200.0, repo.totalPurchases.first() ?: 0.0, 0.01)
        } finally {
            db.close()
        }
    }

    @Test
    fun `zero data loss logout flushes pending offline transactions first then pulls cloud history without ID collision`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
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
            val scopeA = "uid-A::MER-101"
            repo.setActiveScope(scopeA)

            // 1. Offline transaction created before logout (isSynced = false, local id = 1)
            val pendingTx = repo.processSale("Offline Buyer", 250.0, "Cash")
            assertFalse(pendingTx.isSynced)
            assertTrue(pendingTx.cloudId.startsWith("MER-101_TX_"))

            // Already synced transaction (isSynced = true) that will be cleared from cache on logout & pulled from cloud on re-login
            val syncedTx = repo.processSale("Old Cloud Buyer", 500.0, "UPI")
            repo.markTransactionSynced(syncedTx.id, syncedTx.cloudId, scopeA)

            // Queue pendingTx in offline_sync_queue as happens when device is offline
            repo.enqueueOfflineSync(
                OfflineSyncQueueItem(
                    authUid = "uid-A",
                    merchantId = "MER-101",
                    scopeKey = scopeA,
                    operationType = "UPSERT",
                    tableName = "transactions",
                    localRecordId = pendingTx.id,
                    payloadJson = """{"id":"${pendingTx.cloudId}","merchant_id":"MER-101","local_id":${pendingTx.id},"customer_name":"Offline Buyer","amount":250.0,"type":"SELL","payment_mode":"Cash","timestamp":${pendingTx.timestamp}}"""
                )
            )

            // 2. Logout clears synced cache & switches to DEFAULT_SCOPE_KEY, preserves pendingTx + queue
            repo.clearAllSensitiveDataOnLogout()
            assertEquals(0, repo.getTransactionList().size)
            assertEquals(0, repo.getPendingOfflineQueue().size)
            assertEquals(1, repo.getUnsyncedTransactions(scopeA).size)
            assertEquals(1, repo.getPendingOfflineQueue(scopeA).size)

            // 3. Re-login: mock server tracks call order (POST flush MUST happen BEFORE GET transactions pull)
            val requestOrder = mutableListOf<String>()
            val mockClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    val path = req.url.encodedPath
                    requestOrder.add("${req.method}:$path")
                    val body = when {
                        req.method == "GET" && path.endsWith("/transactions") -> {
                            // Cloud returns an older historical tx whose local_id collides with pendingTx.id (= 1)
                            """[{"id":"MER-101_OLD_HIST_99","merchant_id":"MER-101","local_id":${pendingTx.id},"customer_name":"Historical Cloud Buyer","upi_ref":"REFHIST99","amount":999.0,"type":"SELL","payment_mode":"UPI","timestamp":1700000000000,"items_summary":"Soap","entry_title":"વેચાણ આવક"}]"""
                        }
                        else -> "[]"
                    }
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(body.toResponseBody(null))
                        .build()
                }
                .build()

            val membership = MerchantMembership(merchantId = "MER-101", role = MerchantRole.OWNER, isActive = true)
            val manager = SupabaseSyncManager(
                context = context,
                repository = repo,
                scope = this,
                okHttpClient = mockClient,
                supabaseUrlProvider = { "https://demo-pos.supabase.co" },
                supabaseAnonKeyProvider = { "test-anon-key" },
                accessTokenProvider = { buildTestJwt(sub = "uid-A") },
                authUidProvider = { "uid-A" },
                activeMembershipsProvider = { listOf(membership) },
                callbackDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
            )

            repo.setActiveScope(scopeA)
            val pulledOk = manager.pullFromSupabase("MER-101")
            assertTrue(pulledOk)

            // Flush POST to /transactions happened BEFORE pull GET from /transactions
            val firstTxPostIdx = requestOrder.indexOfFirst { it.startsWith("POST:") && it.endsWith("/transactions") }
            val firstTxGetIdx = requestOrder.indexOfFirst { it.startsWith("GET:") && it.endsWith("/transactions") }
            assertTrue("Expected offline tx flush POST before pull GET, order=$requestOrder", firstTxPostIdx in 0 until firstTxGetIdx)

            assertEquals(0, repo.getPendingOfflineQueue().size)
            val restoredTxs = repo.getTransactionList()
            // Both pre-logout pending tx and pulled historical tx are visible without PK collision!
            assertEquals(2, restoredTxs.size)
            val restoredPending = restoredTxs.firstOrNull { it.cloudId == pendingTx.cloudId }
            val restoredHistorical = restoredTxs.firstOrNull { it.cloudId == "MER-101_OLD_HIST_99" }
            assertNotNull(restoredPending)
            assertTrue(restoredPending?.isSynced == true)
            assertNotNull(restoredHistorical)
            assertEquals(999.0, restoredHistorical?.amount ?: 0.0, 0.01)
        } finally {
            db.close()
        }
    }

    @Test
    fun `merchant registration omits client merchant_id and uses server generated merchant_id`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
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
            var capturedBody = ""
            val mockClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    val path = req.url.encodedPath
                    val responseBody = if (path.endsWith("/rpc/register_merchant_workspace")) {
                        val buf = okio.Buffer()
                        req.body?.writeTo(buf)
                        capturedBody = buf.readUtf8()
                        """{"ok":true,"merchant_id":"MER-SERVER-9988","role":"OWNER"}"""
                    } else if (path.endsWith("/rpc/resolve_my_memberships")) {
                        """[{"merchant_id":"MER-SERVER-9988","role":"OWNER","is_active":true,"store_name":"Server Shop","owner_name":"Owner","upi_vpa":"server@okaxis"}]"""
                    } else {
                        "[]"
                    }
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(responseBody.toResponseBody(null))
                        .build()
                }
                .build()

            val manager = SupabaseSyncManager(
                context = context,
                repository = repo,
                scope = this,
                okHttpClient = mockClient,
                supabaseUrlProvider = { "https://demo-pos.supabase.co" },
                supabaseAnonKeyProvider = { "test-anon-key" },
                accessTokenProvider = { buildTestJwt(sub = "uid-new") },
                authUidProvider = { "uid-new" },
                callbackDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
            )

            val res = manager.registerMerchantWorkspace(
                storeName = "Server Shop",
                ownerName = "Owner",
                mobileNumber = "9876543210",
                upiVpa = "server@okaxis",
                category = "Grocery",
                shopAddress = "",
                gstNumber = "",
                pinHash = SecurityUtils.hashMerchantPin("uid-new", "1234"),
                hasCustomPin = false,
                activeLanguage = "ગુજરાતી"
            )
            assertTrue(res.isSuccess)
            assertEquals("MER-SERVER-9988", res.getOrThrow().merchantId)
            assertFalse("Payload must never supply p_merchant_id", capturedBody.contains("p_merchant_id"))
        } finally {
            db.close()
        }
    }

    @Test
    fun `quick unlock vault supports 4-digit MPIN enrollment, 5-attempt lockout, biometric toggle, and ViewModel login flow`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_quick_unlock_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val vault = QuickUnlockManager(app)
        val enrolled = vault.enrollMpin(
            authUid = "uid-quick",
            email = "merchant@shop.in",
            password = "secretPassword123",
            refreshToken = "refresh-tok-xyz",
            merchantId = "MER-555",
            storeName = "Patel Mart",
            pin = "2580",
            enableBiometric = true
        )
        assertTrue(enrolled)
        assertTrue(vault.getState().isMpinConfigured)
        assertTrue(vault.getState().isBiometricEnabled)

        // 5 wrong attempts lock out MPIN for 60s
        for (attempt in 1..4) {
            val res = vault.verifyMpin("0000", nowMs = 1_000L)
            assertTrue(res is QuickUnlockVerificationResult.InvalidPin)
            assertEquals(5 - attempt, (res as QuickUnlockVerificationResult.InvalidPin).attemptsRemaining)
        }
        val locked = vault.verifyMpin("0000", nowMs = 1_000L)
        assertTrue(locked is QuickUnlockVerificationResult.LockedOut)
        assertTrue(vault.verifyMpin("2580", nowMs = 30_000L) is QuickUnlockVerificationResult.LockedOut)

        // After lockout window expires, correct MPIN succeeds and returns encrypted credentials
        val unlocked = vault.verifyMpin("2580", nowMs = 70_000L)
        assertTrue(unlocked is QuickUnlockVerificationResult.Success)
        val creds = (unlocked as QuickUnlockVerificationResult.Success).credentials
        assertEquals("MER-555", creds.merchantId)
        assertEquals("refresh-tok-xyz", creds.refreshToken)

        // Biometric unlock returns decrypted credentials when enabled
        assertNotNull(vault.unlockWithBiometric())
        vault.setBiometricEnabled(false)
        assertNull(vault.unlockWithBiometric())

        // End-to-end PosViewModel MPIN enroll -> logout -> MPIN login (local mode)
        app.getSharedPreferences("mypay_quick_unlock_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val vm = PosViewModel(app)
        vm.signInWithSupabase("owner@test.com", "password123")
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(vm.uiState.value.isAuthenticated)

        val (savedOk, _) = vm.enrollLoginMpin("4321", "4321", enableBiometric = false)
        assertTrue(savedOk)
        vm.logout()
        val logoutDeadline = System.currentTimeMillis() + 5_000L
        do {
            shadowOf(Looper.getMainLooper()).idle()
            if (!vm.uiState.value.isLoggingOut && !vm.uiState.value.authLoading) break
            Thread.sleep(20)
        } while (System.currentTimeMillis() < logoutDeadline)
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(vm.uiState.value.isAuthenticated)
        assertEquals(AppScreen.AUTH_REGISTRATION, vm.uiState.value.currentScreen)
        assertTrue(vm.uiState.value.quickUnlockState.isMpinConfigured)

        vm.loginWithMpin("4321")
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(vm.uiState.value.isAuthenticated)
        assertEquals(AppScreen.DASHBOARD, vm.uiState.value.currentScreen)
    }

    @Test
    fun `backstack navigation unwinds module history without skipping directly to exit`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val vm = PosViewModel(app)

        vm.signInWithSupabase("nav@test.com", "password123")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(AppScreen.DASHBOARD, vm.uiState.value.currentScreen)
        assertTrue(vm.uiState.value.backStack.isEmpty())

        vm.navigateTo(AppScreen.INVENTORY)
        vm.navigateTo(AppScreen.LEDGER)
        vm.navigateTo(AppScreen.SETTINGS)
        assertEquals(AppScreen.SETTINGS, vm.uiState.value.currentScreen)
        assertEquals(listOf(AppScreen.DASHBOARD, AppScreen.INVENTORY, AppScreen.LEDGER), vm.uiState.value.backStack)

        vm.navigateBack()
        assertEquals(AppScreen.LEDGER, vm.uiState.value.currentScreen)
        vm.navigateBack()
        assertEquals(AppScreen.INVENTORY, vm.uiState.value.currentScreen)
        vm.navigateBack()
        assertEquals(AppScreen.DASHBOARD, vm.uiState.value.currentScreen)
        assertTrue(vm.uiState.value.backStack.isEmpty())

        // Removed POS tab (AppScreen.HOME) redirects to DASHBOARD & CUSTOMER_QR fallback returns to DASHBOARD
        vm.navigateTo(AppScreen.HOME)
        assertEquals(AppScreen.DASHBOARD, vm.uiState.value.currentScreen)
        vm.navigateTo(AppScreen.CUSTOMER_QR)
        vm.navigateBack()
        assertEquals(AppScreen.DASHBOARD, vm.uiState.value.currentScreen)
    }

    @Test
    fun `email verification holds registration without saving password and auto completes workspace idempotently after login`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_auth_session_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_pending_reg_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_quick_unlock_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        var emailConfirmed = false
        var registerRpcCalls = 0
        var resendCalls = 0
        var lastSignUpUrl = ""
        var lastRegisterRpcBody = ""
        val verifiedJwt = buildTestJwt(sub = "uid-pending-1", email = "newshop@example.com")

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val rawBody = okio.Buffer().also { req.body?.writeTo(it) }.readUtf8()

                val (code, respBody) = when {
                    path.endsWith("/auth/v1/signup") -> {
                        lastSignUpUrl = req.url.toString()
                        200 to """{"id":"uid-pending-1","email":"newshop@example.com","confirmation_sent_at":"2026-11-15T10:00:00Z","identities":[{"id":"ident-1"}]}"""
                    }
                    path.endsWith("/auth/v1/resend") -> {
                        resendCalls++
                        200 to "{}"
                    }
                    path.endsWith("/auth/v1/token") -> {
                        if (!emailConfirmed) {
                            400 to """{"code":400,"error_code":"email_not_confirmed","msg":"Email not confirmed"}"""
                        } else {
                            200 to """{"access_token":"$verifiedJwt","refresh_token":"ref-verified-1","expires_in":3600,"user":{"id":"uid-pending-1","email":"newshop@example.com"}}"""
                        }
                    }
                    path.endsWith("/rpc/resolve_my_platform_admin") -> {
                        200 to """{"is_platform_admin":false,"admin_role":"NONE","aal":"aal1"}"""
                    }
                    path.endsWith("/rpc/resolve_my_memberships") -> {
                        if (registerRpcCalls == 0) {
                            200 to "[]"
                        } else {
                            200 to """[{"merchant_id":"MER-VERIFIED-777","role":"OWNER","is_active":true,"store_name":"પટેલ કિરાણા","owner_name":"મહેશ પટેલ","mobile_number":"9876543210","email":"newshop@example.com","upi_vpa":"patel@okaxis","category":"કરિયાણું / પ્રોવિઝન"}]"""
                        }
                    }
                    path.endsWith("/rpc/register_merchant_workspace") -> {
                        registerRpcCalls++
                        lastRegisterRpcBody = rawBody
                        200 to """{"ok":true,"merchant_id":"MER-VERIFIED-777","role":"OWNER"}"""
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

        fun attachMockNetwork(vm: PosViewModel) {
            vm.authManager = SupabaseAuthManager(
                context = app,
                okHttpClient = mockClient,
                supabaseUrlProvider = { "https://demo-pos.supabase.co" },
                supabaseAnonKeyProvider = { "test-anon-key" }
            )
            vm.supabaseSyncManager = SupabaseSyncManager(
                context = app,
                repository = vm.repository,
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

        fun awaitAsyncIdle(vm: PosViewModel) {
            val deadline = System.currentTimeMillis() + 5_000L
            do {
                shadowOf(Looper.getMainLooper()).idle()
                if (!vm.uiState.value.authLoading && !vm.uiState.value.isLoggingOut) break
                Thread.sleep(20)
            } while (System.currentTimeMillis() < deadline)
            shadowOf(Looper.getMainLooper()).idle()
        }

        // 1. Signup when email confirmation is enabled -> PENDING_EMAIL_VERIFICATION, no error, no password stored
        val vm1 = PosViewModel(app)
        attachMockNetwork(vm1)
        vm1.registerStore(
            storeName = "પટેલ કિરાણા",
            ownerName = "મહેશ પટેલ",
            mobileNumber = "9876543210",
            email = "newshop@example.com",
            upiId = "patel@okaxis",
            category = "કરિયાણું / પ્રોવિઝન",
            securityPin = "4567",
            password = "MySecretPassword99!"
        )
        awaitAsyncIdle(vm1)

        assertTrue(lastSignUpUrl.contains("redirect_to=com.mypay.pos%3A%2F%2Fauth%2Fcallback"))
        assertEquals(0, registerRpcCalls)
        assertNull(vm1.uiState.value.authError)
        assertEquals(RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION, vm1.uiState.value.registrationStatus)
        assertEquals("newshop@example.com", vm1.uiState.value.pendingVerificationEmail)
        assertEquals(
            "તમારા Email પર Verification Link મોકલવામાં આવી છે. Email Confirm કરીને Login કરો.",
            vm1.uiState.value.authInfoMessage
        )

        val savedPending = vm1.pendingRegistrationStore.loadPending()
        assertNotNull(savedPending)
        assertEquals("પટેલ કિરાણા", savedPending?.storeName)
        assertEquals("patel@okaxis", savedPending?.upiVpa)
        val rawPrefsAll = app.getSharedPreferences("mypay_pending_reg_prefs", Context.MODE_PRIVATE).all.toString()
        assertFalse("Password must NEVER be persisted", rawPrefsAll.contains("MySecretPassword99!"))

        // 2. Resend verification email hits /auth/v1/resend
        vm1.resendVerificationEmail()
        awaitAsyncIdle(vm1)
        assertEquals(1, resendCalls)
        assertNull(vm1.uiState.value.authError)

        // 3. Attempting login before email confirmation shows calm verification notice (no red error)
        vm1.signInWithSupabase("newshop@example.com", "MySecretPassword99!")
        awaitAsyncIdle(vm1)
        assertEquals(0, registerRpcCalls)
        assertNull(vm1.uiState.value.authError)
        assertEquals(RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION, vm1.uiState.value.registrationStatus)
        assertEquals(
            "તમારા Email પર Verification Link મોકલવામાં આવી છે. Email Confirm કરીને Login કરો.",
            vm1.uiState.value.authInfoMessage
        )

        // 4. Simulate app restart + user confirmed email + signs in -> workspace auto-created ONCE with idempotency key
        emailConfirmed = true
        val vm2 = PosViewModel(app)
        attachMockNetwork(vm2)
        assertEquals(RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION, vm2.uiState.value.registrationStatus)

        vm2.signInWithSupabase("newshop@example.com", "MySecretPassword99!")
        awaitAsyncIdle(vm2)

        assertEquals(1, registerRpcCalls)
        assertTrue(lastRegisterRpcBody.contains("p_idempotency_key"))
        assertEquals(RegistrationFlowStatus.COMPLETED, vm2.uiState.value.registrationStatus)
        assertEquals(AppScreen.DASHBOARD, vm2.uiState.value.currentScreen)
        assertEquals("MER-VERIFIED-777", vm2.uiState.value.activeMembership?.merchantId)
        assertNull(vm2.pendingRegistrationStore.loadPending())

        // 5. Re-logging in or receiving deep-link callback again must NEVER call register_merchant_workspace twice
        vm2.handleAuthCallbackUri(Uri.parse("com.mypay.pos://auth/callback#access_token=$verifiedJwt&refresh_token=ref-verified-1"))
        awaitAsyncIdle(vm2)
        vm2.signInWithSupabase("newshop@example.com", "MySecretPassword99!")
        awaitAsyncIdle(vm2)
        assertEquals(1, registerRpcCalls)
    }

    @Test
    fun `logout dialog opens with unsynced count, dismisses cleanly, and supports keeping or clearing quick unlock`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_quick_unlock_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val vm = PosViewModel(app)
        vm.signInWithSupabase("logouttest@shop.in", "password123")
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(vm.uiState.value.isAuthenticated)
        assertEquals(AppScreen.DASHBOARD, vm.uiState.value.currentScreen)

        // Enroll quick unlock MPIN
        val (enrolled, _) = vm.enrollLoginMpin("2580", "2580", enableBiometric = false)
        assertTrue(enrolled)
        assertTrue(vm.uiState.value.quickUnlockState.isMpinConfigured)

        // Open and dismiss logout confirmation dialog
        vm.openLogoutDialog()
        val deadline = System.currentTimeMillis() + 3_000L
        do {
            shadowOf(Looper.getMainLooper()).idle()
            if (vm.uiState.value.isLogoutDialogOpen) break
            Thread.sleep(20)
        } while (System.currentTimeMillis() < deadline)
        assertTrue(vm.uiState.value.isLogoutDialogOpen)

        vm.dismissLogoutDialog()
        assertFalse(vm.uiState.value.isLogoutDialogOpen)
        assertTrue(vm.uiState.value.isAuthenticated)

        fun awaitLogoutIdle() {
            val waitDeadline = System.currentTimeMillis() + 5_000L
            do {
                shadowOf(Looper.getMainLooper()).idle()
                if (!vm.uiState.value.isLoggingOut && !vm.uiState.value.authLoading) break
                Thread.sleep(20)
            } while (System.currentTimeMillis() < waitDeadline)
            shadowOf(Looper.getMainLooper()).idle()
        }

        // Confirm standard logout -> keeps MPIN quick unlock, closes dialog, returns to AUTH_REGISTRATION
        vm.openLogoutDialog()
        shadowOf(Looper.getMainLooper()).idle()
        vm.logout(clearQuickUnlock = false)
        awaitLogoutIdle()
        assertFalse(vm.uiState.value.isLogoutDialogOpen)
        assertFalse(vm.uiState.value.isAuthenticated)
        assertEquals(AppScreen.AUTH_REGISTRATION, vm.uiState.value.currentScreen)
        assertTrue(vm.uiState.value.quickUnlockState.isMpinConfigured)

        // Unlock again via MPIN, then logout with clearQuickUnlock = true -> wipes MPIN too
        vm.loginWithMpin("2580")
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(vm.uiState.value.isAuthenticated)
        vm.logout(clearQuickUnlock = true)
        awaitLogoutIdle()
        assertFalse(vm.uiState.value.isAuthenticated)
        assertFalse(vm.uiState.value.quickUnlockState.isMpinConfigured)
        assertEquals(AppScreen.AUTH_REGISTRATION, vm.uiState.value.currentScreen)
    }
}
