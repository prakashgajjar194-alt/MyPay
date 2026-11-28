package com.MyPay.pos

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.OfflineSyncQueueItem
import com.MyPay.pos.data.model.ProductTaxMeta
import com.MyPay.pos.data.model.StoreTaxConfig
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.data.sync.SyncState
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.security.RbacPolicy
import com.MyPay.pos.security.SecurityUtils
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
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
import java.io.IOException
import java.net.URLDecoder
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * End-to-end Robolectric verification of all 6 Supabase Cloud Sync, Invoice RPC,
 * Offline Queue Auto-Sync, Multi-Device Restore, and RBAC Permission & Security integrations.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CloudSyncAndSecurityRobolectricTest {

    private lateinit var app: Application

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        clearLocalDeviceState()
    }

    @After
    fun tearDown() {
        clearLocalDeviceState()
    }

    private fun clearLocalDeviceState() {
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_auth_session_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_pending_reg_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_quick_unlock_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val db = AppDatabase.getDatabase(app, CoroutineScope(Dispatchers.IO))
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
        }
    }

    private data class MockUserAccount(
        val uid: String,
        val email: String,
        val merchantId: String,
        val role: MerchantRole,
        val permissions: Map<String, Boolean> = emptyMap(),
        val fullName: String = role.name
    )

    /**
     * Stateful in-memory Supabase PostgREST + RPC + RLS/RBAC test double.
     * Enforces role permissions per table & RPC just like Supabase Postgres RLS policies,
     * and supports toggling online/offline state for auto-reconnect sync verification.
     */
    private class FakeSupabaseBackend(
        val merchantId: String = "MER-CLOUD-01",
        val storeName: String = "શ્રી કૃષ્ણ સુપર માર્કેટ",
        val shopCategory: String = "કરિયાણું / પ્રોવિઝન"
    ) {
        val isOnline = AtomicBoolean(true)
        val accountsByEmail = ConcurrentHashMap<String, MockUserAccount>()
        val accountsByUid = ConcurrentHashMap<String, MockUserAccount>()
        val tables = ConcurrentHashMap<String, ConcurrentHashMap<String, JSONObject>>()
        val rejectedWritePaths = java.util.Collections.synchronizedList(mutableListOf<String>())
        val invoiceRpcLock = Any()

        init {
            listOf(
                "products",
                "customers",
                "suppliers",
                "transactions",
                "stock_movements",
                "merchant_custom_catalog_items",
                "merchant_tax_configs",
                "product_tax_meta",
                "transaction_tax_records"
            ).forEach { tables[it] = ConcurrentHashMap() }
        }

        fun registerAccount(account: MockUserAccount) {
            accountsByEmail[account.email.lowercase()] = account
            accountsByUid[account.uid] = account
        }

        fun buildJwt(account: MockUserAccount): String {
            val header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
            val exp = (System.currentTimeMillis() / 1000L) + 3600L
            val payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(
                    """{"sub":"${account.uid}","email":"${account.email}","aal":"aal1","exp":$exp,"role":"authenticated"}"""
                        .toByteArray()
                )
            return "$header.$payload.fakesig"
        }

        fun tableRows(table: String): List<JSONObject> = tables[table]?.values?.toList().orEmpty()

        fun createClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    val req = chain.request()
                    if (!isOnline.get()) {
                        throw IOException("Simulated offline network")
                    }
                    val path = req.url.encodedPath
                    val method = req.method
                    val bodyStr = req.body?.let { body ->
                        val buf = Buffer()
                        body.writeTo(buf)
                        buf.readUtf8()
                    }.orEmpty()

                    // Auth endpoints
                    if (path.endsWith("/auth/v1/token")) {
                        val json = JSONObject(bodyStr.ifBlank { "{}" })
                        val email = json.optString("email", "").lowercase()
                        val account = accountsByEmail[email]
                            ?: return@Interceptor response(req, 400, """{"error":"invalid_grant"}""")
                        val jwt = buildJwt(account)
                        return@Interceptor response(
                            req,
                            200,
                            """{"access_token":"$jwt","refresh_token":"ref-${account.uid}","expires_in":3600,"user":{"id":"${account.uid}","email":"${account.email}"}}"""
                        )
                    }
                    if (path.endsWith("/auth/v1/logout")) {
                        return@Interceptor response(req, 204, "")
                    }
                    if (path.endsWith("/auth/v1/user")) {
                        val account = authenticate(req)
                            ?: return@Interceptor response(req, 401, """{"message":"Unauthorized"}""")
                        return@Interceptor response(req, 200, """{"id":"${account.uid}","email":"${account.email}"}""")
                    }

                    // All REST & RPC endpoints require valid Bearer JWT
                    val caller = authenticate(req)
                        ?: return@Interceptor response(req, 401, """{"message":"Unauthorized"}""")

                    if (path.endsWith("/rpc/resolve_my_platform_admin")) {
                        return@Interceptor response(req, 200, """{"is_platform_admin":false,"role":"NONE","aal":"aal1"}""")
                    }

                    if (path.endsWith("/rpc/reserve_next_invoice_number")) {
                        return@Interceptor handleReserveInvoiceRpc(req, caller, bodyStr)
                    }

                    if (path.endsWith("/rest/v1/merchant_users")) {
                        val permJson = JSONObject().apply {
                            if (caller.role == MerchantRole.OWNER) {
                                put("all", true)
                            } else {
                                caller.permissions.forEach { (k, v) -> put(k, v) }
                            }
                        }
                        val arr = JSONArray().put(
                            JSONObject().apply {
                                put("merchant_id", caller.merchantId)
                                put("auth_user_id", caller.uid)
                                put("role", caller.role.name)
                                put("permissions", permJson)
                                put("full_name", caller.fullName)
                                put("is_active", true)
                            }
                        )
                        return@Interceptor response(req, 200, arr.toString())
                    }

                    if (path.endsWith("/rest/v1/merchants")) {
                        val arr = JSONArray().put(
                            JSONObject().apply {
                                put("merchant_id", merchantId)
                                put("owner_auth_user_id", accountsByUid.values.firstOrNull { it.role == MerchantRole.OWNER }?.uid ?: caller.uid)
                                put("store_name", storeName)
                                put("owner_name", "પ્રકાશભાઈ")
                                put("mobile_number", "9876543210")
                                put("email", caller.email)
                                put("upi_vpa", "krishnamart@okaxis")
                                put("category", shopCategory)
                                put("shop_address", "અમદાવાદ, ગુજરાત")
                                put("gst_number", "24ABCDE1234F1Z5")
                                put("active_plan", "Pro")
                                put("days_remaining", 30)
                                put("is_trial_active", false)
                                put("status", "ACTIVE")
                            }
                        )
                        return@Interceptor response(req, 200, arr.toString())
                    }

                    val tableName = path.substringAfter("/rest/v1/", "").substringBefore("/")
                    val store = tables[tableName]
                    if (store == null) {
                        return@Interceptor response(req, 200, "[]")
                    }

                    when (method) {
                        "GET" -> {
                            val merchantFilter = req.url.queryParameter("merchant_id")
                                ?.removePrefix("eq.")
                                ?.let { URLDecoder.decode(it, "UTF-8") }
                            val rows = store.values.filter { row ->
                                val rowMerchant = row.optString("merchant_id", "")
                                (merchantFilter.isNullOrBlank() || rowMerchant == merchantFilter) &&
                                    rowMerchant == caller.merchantId
                            }
                            val arr = JSONArray()
                            rows.forEach { arr.put(JSONObject(it.toString())) }
                            response(req, 200, arr.toString())
                        }
                        "POST", "PATCH" -> {
                            val requiredPerm = RbacPolicy.requiredPermissionForSync(tableName, "UPSERT")
                            if (requiredPerm != null && !hasCallerPerm(caller, requiredPerm)) {
                                rejectedWritePaths.add("$method:$tableName:${caller.role.name}")
                                return@Interceptor response(
                                    req,
                                    403,
                                    """{"code":"42501","message":"new row violates row-level security policy ($requiredPerm)"}"""
                                )
                            }
                            val keyCol = req.url.queryParameter("on_conflict")
                                ?: if (tableName == "merchant_tax_configs") "merchant_id" else "id"
                            val payloadArr = if (bodyStr.trim().startsWith("[")) {
                                JSONArray(bodyStr)
                            } else {
                                JSONArray().put(JSONObject(bodyStr.ifBlank { "{}" }))
                            }
                            for (i in 0 until payloadArr.length()) {
                                val row = payloadArr.optJSONObject(i) ?: continue
                                if (row.optString("merchant_id", "") != caller.merchantId) {
                                    rejectedWritePaths.add("TENANT:$tableName:${caller.role.name}")
                                    return@Interceptor response(req, 403, """{"code":"42501","message":"Cross-tenant write blocked"}""")
                                }
                                val pk = row.optString(keyCol, "").ifBlank { "${caller.merchantId}_$i" }
                                store[pk] = JSONObject(row.toString())
                            }
                            response(req, 201, "[]")
                        }
                        "DELETE" -> {
                            val requiredPerm = RbacPolicy.requiredPermissionForSync(tableName, "DELETE")
                            if (requiredPerm != null && !hasCallerPerm(caller, requiredPerm)) {
                                rejectedWritePaths.add("DELETE:$tableName:${caller.role.name}")
                                return@Interceptor response(req, 403, """{"code":"42501","message":"Delete denied ($requiredPerm)"}""")
                            }
                            val localIdFilter = req.url.queryParameter("local_id")?.removePrefix("eq.")?.toLongOrNull()
                            if (localIdFilter != null) {
                                store.entries.removeIf {
                                    it.value.optString("merchant_id") == caller.merchantId &&
                                        it.value.optLong("local_id", -1L) == localIdFilter
                                }
                            }
                            response(req, 204, "")
                        }
                        else -> response(req, 200, "[]")
                    }
                })
                .build()
        }

        private fun handleReserveInvoiceRpc(
            req: okhttp3.Request,
            caller: MockUserAccount,
            bodyStr: String
        ): Response {
            val payload = JSONObject(bodyStr.ifBlank { "{}" })
            val targetMerchant = payload.optString("p_merchant_id", "").trim()
            val requestedPrefix = payload.optString("p_prefix", "").trim()
            if (targetMerchant != caller.merchantId ||
                !hasCallerPerm(caller, RbacPolicy.PERM_TRANSACTIONS_CREATE)
            ) {
                rejectedWritePaths.add("RPC:reserve_next_invoice_number:${caller.role.name}")
                return response(req, 403, """{"message":"Forbidden: transactions_create permission required"}""")
            }
            synchronized(invoiceRpcLock) {
                val taxStore = tables["merchant_tax_configs"]!!
                val existing = taxStore[targetMerchant]
                val currentPrefix = existing?.optString("invoice_prefix", "")
                    ?.takeIf { it.isNotBlank() }
                    ?: requestedPrefix.ifBlank { "INV" }
                val effectivePrefix = if (requestedPrefix.isNotBlank()) requestedPrefix else currentPrefix
                val allocated = (existing?.optInt("next_invoice_number", 1) ?: 1).coerceAtLeast(1)
                val nextNum = allocated + 1
                val updatedRow = JSONObject(existing?.toString() ?: "{}").apply {
                    put("merchant_id", targetMerchant)
                    if (!has("is_gst_enabled")) put("is_gst_enabled", true)
                    if (!has("default_gst_percent")) put("default_gst_percent", 0.0)
                    if (!has("default_tax_included")) put("default_tax_included", true)
                    if (!has("supply_type")) put("supply_type", "INTRA_STATE")
                    if (!has("apply_default_gst_to_all_items")) put("apply_default_gst_to_all_items", false)
                    if (!has("default_invoice_template")) put("default_invoice_template", "PREMIUM")
                    if (!has("invoice_theme_color_hex")) put("invoice_theme_color_hex", 0xFF1D4ED8L)
                    put("invoice_prefix", effectivePrefix)
                    put("next_invoice_number", nextNum)
                    put("updated_at", System.currentTimeMillis())
                }
                taxStore[targetMerchant] = updatedRow
                val respObj = JSONObject().apply {
                    put("ok", true)
                    put("merchant_id", targetMerchant)
                    put("invoice_prefix", effectivePrefix)
                    put("allocated_number", allocated)
                    put("next_invoice_number", nextNum)
                    put("invoice_number", "$effectivePrefix-$allocated")
                }
                return response(req, 200, respObj.toString())
            }
        }

        private fun hasCallerPerm(caller: MockUserAccount, permission: String): Boolean {
            return RbacPolicy.hasPermission(caller.role.name, caller.permissions, permission)
        }

        private fun authenticate(req: okhttp3.Request): MockUserAccount? {
            val authHeader = req.header("Authorization").orEmpty()
            val jwt = authHeader.removePrefix("Bearer ").trim()
            if (jwt.isBlank()) return null
            val claims = SecurityUtils.decodeJwtClaims(jwt) ?: return null
            return accountsByUid[claims.sub]
        }

        private fun response(req: okhttp3.Request, code: Int, body: String): Response {
            return Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code in 200..299) "OK" else "Error")
                .body(body.toResponseBody(null))
                .build()
        }
    }

    private fun attachBackend(vm: PosViewModel, backend: FakeSupabaseBackend) {
        val client = backend.createClient()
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
            onCustomCatalogItemsPulled = { pulled -> vm.handlePulledCustomCatalogItems(pulled) },
            onStoreTaxConfigPulled = { pulled -> vm.handlePulledStoreTaxConfig(pulled) },
            onProductTaxMetaPulled = { pulled -> vm.handlePulledProductTaxMeta(pulled) },
            onTransactionTaxRecordsPulled = { pulled -> vm.handlePulledTransactionTaxRecords(pulled) },
            localCustomCatalogProvider = { vm.uiState.value.customCatalogItems },
            localStoreTaxConfigProvider = { vm.uiState.value.storeTaxConfig },
            localProductTaxMetaProvider = { vm.uiState.value.productTaxMap },
            localTxTaxRecordsProvider = { vm.uiState.value.txTaxRecords },
            onPermissionDenied = { msg ->
                // Verify callback propagates without crash
                assertTrue(msg.isNotBlank())
            },
            callbackDispatcher = Dispatchers.Unconfined
        )
    }

    private fun waitUntil(timeoutMs: Long = 6_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(25)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun signInAndWait(vm: PosViewModel, email: String) {
        vm.signInWithSupabase(email, "Password123")
        waitUntil {
            !vm.uiState.value.authLoading && vm.uiState.value.currentScreen == AppScreen.DASHBOARD
        }
        // Allow initial cloud pull to settle
        Thread.sleep(150)
        shadowOf(Looper.getMainLooper()).idle()
    }

    // ==================== 1. CUSTOM CATALOG CLOUD SYNC ====================

    @Test
    fun `1 custom catalog cloud sync - custom item added on Device A appears on Device B`() {
        val backend = FakeSupabaseBackend()
        val owner = MockUserAccount("uid-owner-1", "owner@shop.in", backend.merchantId, MerchantRole.OWNER)
        val manager = MockUserAccount("uid-mgr-1", "manager@shop.in", backend.merchantId, MerchantRole.MANAGER)
        backend.registerAccount(owner)
        backend.registerAccount(manager)

        // Device A: Owner logs in and adds a custom catalog item
        val deviceA = PosViewModel(app)
        attachBackend(deviceA, backend)
        signInAndWait(deviceA, owner.email)

        val (ok, _) = deviceA.addCustomItemToCatalogList(
            nameGu = "દેશી ગોળ ૧ કિલો",
            nameEn = "Desi Jaggery 1kg",
            category = backend.shopCategory,
            sellPrice = 110.0,
            costPrice = 85.0,
            unit = "કિલો (Kg)",
            defaultStock = 25.0,
            minStockAlert = 5.0,
            alsoAddToInventory = false,
            gstPercent = 5.0,
            taxIncluded = false,
            hsnCode = "1701",
            photoUri = "file:///storage/jaggery.jpg"
        )
        assertTrue("Custom item add should succeed", ok)

        waitUntil { backend.tableRows("merchant_custom_catalog_items").isNotEmpty() }
        assertEquals(1, backend.tableRows("merchant_custom_catalog_items").size)
        deviceA.supabaseSyncManager.stopRealtimeSync()

        // Device B: Fresh device state (cleared prefs & DB), Manager signs in to same merchant
        clearLocalDeviceState()
        val deviceB = PosViewModel(app)
        attachBackend(deviceB, backend)
        signInAndWait(deviceB, manager.email)

        waitUntil {
            deviceB.uiState.value.customCatalogItems.any { it.nameGu == "દેશી ગોળ ૧ કિલો" }
        }

        val syncedItem = deviceB.uiState.value.customCatalogItems.firstOrNull { it.nameGu == "દેશી ગોળ ૧ કિલો" }
        assertNotNull("Custom item must appear on Device B after cloud pull", syncedItem)
        assertEquals("Desi Jaggery 1kg", syncedItem!!.nameEn)
        assertEquals(110.0, syncedItem.sellPrice, 0.01)
        assertEquals(5.0, syncedItem.gstPercent, 0.01)
        assertEquals("1701", syncedItem.hsnCode)
        assertEquals("file:///storage/jaggery.jpg", syncedItem.photoUri)
        assertTrue(
            "Shop scoped catalog list on Device B should include synced custom item",
            deviceB.getShopScopedCatalogItems().any { it.nameGu == "દેશી ગોળ ૧ કિલો" }
        )
        deviceB.supabaseSyncManager.stopRealtimeSync()
    }

    // ==================== 2. GST TAX SYNC ====================

    @Test
    fun `2 gst tax sync - store tax config, product GST HSN, and transaction tax details sync to Device B`() {
        val backend = FakeSupabaseBackend()
        val owner = MockUserAccount("uid-owner-2", "owner2@shop.in", backend.merchantId, MerchantRole.OWNER)
        backend.registerAccount(owner)

        // Device A: Owner sets store GST config, adds GST product, and completes a sale
        val deviceA = PosViewModel(app)
        attachBackend(deviceA, backend)
        signInAndWait(deviceA, owner.email)

        deviceA.updateStoreTaxConfig(
            StoreTaxConfig(
                isGstEnabled = true,
                defaultGstPercent = 12.0,
                defaultTaxIncluded = false,
                supplyType = "INTRA_STATE",
                applyDefaultGstToAllItems = false,
                invoicePrefix = "GST26",
                nextInvoiceNumber = 101,
                defaultInvoiceTemplate = "PREMIUM",
                invoiceThemeColorHex = 0xFF1D4ED8L
            )
        )
        waitUntil { backend.tableRows("merchant_tax_configs").isNotEmpty() }

        deviceA.addCustomItemToCatalogList(
            nameGu = "પ્રીમિયમ ઘી ૧ લિટર",
            nameEn = "Premium Ghee 1L",
            category = backend.shopCategory,
            sellPrice = 500.0,
            costPrice = 420.0,
            unit = "લિટર (L)",
            defaultStock = 20.0,
            alsoAddToInventory = true,
            gstPercent = 18.0,
            taxIncluded = false,
            hsnCode = "0405"
        )
        waitUntil {
            runBlocking(Dispatchers.IO) { deviceA.repository.getProductList() }.any { it.nameGu == "પ્રીમિયમ ઘી ૧ લિટર" }
        }
        val gheeProduct = runBlocking(Dispatchers.IO) { deviceA.repository.getProductList() }
            .first { it.nameGu == "પ્રીમિયમ ઘી ૧ લિટર" }

        deviceA.addToCart(gheeProduct, 2.0)
        deviceA.simulatePaymentSuccess(paymentMode = "UPI", customerNameOverride = "રમેશ પટેલ")

        waitUntil {
            backend.tableRows("transactions").isNotEmpty() &&
                backend.tableRows("transaction_tax_records").isNotEmpty() &&
                backend.tableRows("product_tax_meta").isNotEmpty()
        }

        val localTaxRec = deviceA.uiState.value.txTaxRecords.values.firstOrNull()
        assertNotNull("Transaction tax record should be created locally", localTaxRec)
        assertEquals("GST26-101", localTaxRec!!.invoiceNumber)
        assertEquals(180.0, localTaxRec.totalGstAmount, 0.05) // 18% on ₹1000 exclusive = ₹180 (₹90 CGST + ₹90 SGST)
        assertEquals(90.0, localTaxRec.cgstAmount, 0.05)
        assertEquals(90.0, localTaxRec.sgstAmount, 0.05)
        deviceA.supabaseSyncManager.stopRealtimeSync()

        // Device B: Fresh login pulls StoreTaxConfig + ProductTaxMeta + TransactionTaxRecords
        clearLocalDeviceState()
        val deviceB = PosViewModel(app)
        attachBackend(deviceB, backend)
        signInAndWait(deviceB, owner.email)

        waitUntil {
            deviceB.uiState.value.storeTaxConfig.invoicePrefix == "GST26" &&
                deviceB.uiState.value.productTaxMap.isNotEmpty() &&
                deviceB.uiState.value.txTaxRecords.isNotEmpty()
        }

        val syncedCfg = deviceB.uiState.value.storeTaxConfig
        assertEquals("GST26", syncedCfg.invoicePrefix)
        assertEquals(12.0, syncedCfg.defaultGstPercent, 0.01)
        assertTrue("Invoice counter should reflect post-RPC value >= 102", syncedCfg.nextInvoiceNumber >= 102)

        val syncedMeta = deviceB.uiState.value.productTaxMap.values.firstOrNull { it.hsnCode == "0405" }
        assertNotNull("Product GST/HSN meta must sync to Device B", syncedMeta)
        assertEquals(18.0, syncedMeta!!.gstPercent, 0.01)
        assertFalse(syncedMeta.taxIncluded)

        val syncedTxTax = deviceB.uiState.value.txTaxRecords.values.firstOrNull { it.invoiceNumber == "GST26-101" }
        assertNotNull("Transaction GST breakdown must sync to Device B", syncedTxTax)
        assertEquals(90.0, syncedTxTax!!.cgstAmount, 0.05)
        assertEquals(90.0, syncedTxTax.sgstAmount, 0.05)
        assertEquals(180.0, syncedTxTax.totalGstAmount, 0.05)
        assertEquals("0405", syncedTxTax.itemLines.firstOrNull()?.hsnCode)
        deviceB.supabaseSyncManager.stopRealtimeSync()
    }

    // ==================== 3. INVOICE RPC ====================

    @Test
    fun `3 invoice rpc - reserve_next_invoice_number allocates unique numbers across devices and falls back offline`() {
        val backend = FakeSupabaseBackend()
        val owner = MockUserAccount("uid-owner-3", "owner3@shop.in", backend.merchantId, MerchantRole.OWNER)
        val cashier = MockUserAccount("uid-cashier-3", "cashier3@shop.in", backend.merchantId, MerchantRole.CASHIER)
        backend.registerAccount(owner)
        backend.registerAccount(cashier)

        // Device A (Owner) completes Sale #1 -> INV-1
        val deviceA = PosViewModel(app)
        attachBackend(deviceA, backend)
        signInAndWait(deviceA, owner.email)

        deviceA.updateQuickCollectText("250")
        deviceA.simulatePaymentSuccess("CASH", "Customer A1")
        waitUntil { deviceA.uiState.value.txTaxRecords.values.any { it.invoiceNumber == "INV-1" } }
        val inv1 = deviceA.uiState.value.txTaxRecords.values.first { it.invoiceNumber == "INV-1" }.invoiceNumber

        // Device B (Cashier on fresh device) completes Sale #2 -> INV-2 (server-allocated, no collision!)
        deviceA.supabaseSyncManager.stopRealtimeSync()
        clearLocalDeviceState()
        val deviceB = PosViewModel(app)
        attachBackend(deviceB, backend)
        signInAndWait(deviceB, cashier.email)

        deviceB.updateQuickCollectText("400")
        deviceB.simulatePaymentSuccess("UPI", "Customer B2")
        waitUntil { deviceB.uiState.value.txTaxRecords.values.any { it.invoiceNumber == "INV-2" } }
        val inv2 = deviceB.uiState.value.txTaxRecords.values.first { it.invoiceNumber == "INV-2" }.invoiceNumber

        // Direct RPC call allocates INV-3 cleanly
        val rpc3 = runBlocking {
            deviceB.supabaseSyncManager.reserveNextInvoiceNumber(backend.merchantId, "INV")
        }
        assertTrue("Direct RPC call should succeed", rpc3.isSuccess)
        val inv3 = rpc3.getOrThrow().invoiceNumber
        assertEquals("INV-3", inv3)
        assertEquals(4, rpc3.getOrThrow().nextInvoiceNumber)

        val uniqueInvoices = setOf(inv1, inv2, inv3)
        assertEquals("All server-allocated invoice numbers must be strictly unique", 3, uniqueInvoices.size)

        // Offline fallback: when network drops, sale still completes with local sequential number
        backend.isOnline.set(false)
        deviceB.updateQuickCollectText("180")
        deviceB.simulatePaymentSuccess("CASH", "Offline Walk-In")
        waitUntil {
            val tx = runBlocking(Dispatchers.IO) { deviceB.repository.getTransactionList() }
                .firstOrNull { it.customerName == "Offline Walk-In" }
            tx != null && (deviceB.uiState.value.txTaxRecords.containsKey(tx.upiRef) ||
                deviceB.uiState.value.txTaxRecords.containsKey("id::${tx.id}"))
        }
        val offlineTx = runBlocking(Dispatchers.IO) { deviceB.repository.getTransactionList() }
            .first { it.customerName == "Offline Walk-In" }
        val offlineRec = deviceB.uiState.value.txTaxRecords[offlineTx.upiRef]
            ?: deviceB.uiState.value.txTaxRecords["id::${offlineTx.id}"]
        assertNotNull("Offline sale must still get a fallback invoice record", offlineRec)
        assertTrue("Fallback invoice number should start with INV-", offlineRec!!.invoiceNumber.startsWith("INV-"))
        deviceB.supabaseSyncManager.stopRealtimeSync()
    }

    // ==================== 4. OFFLINE QUEUE AUTO-SYNC ====================

    @Test
    fun `4 offline queue sync - pending transactions, catalog, and GST records auto-sync when internet returns`() {
        val backend = FakeSupabaseBackend()
        val owner = MockUserAccount("uid-owner-4", "owner4@shop.in", backend.merchantId, MerchantRole.OWNER)
        backend.registerAccount(owner)

        val vm = PosViewModel(app)
        attachBackend(vm, backend)
        signInAndWait(vm, owner.email)
        val scope = vm.uiState.value.activeMerchantScopeKey

        // Simulate internet disconnect
        backend.isOnline.set(false)

        // Create multiple record types offline
        vm.updateStoreTaxConfig(
            StoreTaxConfig(
                isGstEnabled = true,
                defaultGstPercent = 5.0,
                invoicePrefix = "OFF",
                nextInvoiceNumber = 10
            )
        )
        vm.addCustomItemToCatalogList(
            nameGu = "ઓર્ગેનિક તુવેર દાળ",
            nameEn = "Organic Toor Dal",
            category = backend.shopCategory,
            sellPrice = 160.0,
            costPrice = 130.0,
            gstPercent = 5.0,
            hsnCode = "0713",
            alsoAddToInventory = false
        )
        vm.saveProductTaxMeta(
            ProductTaxMeta(
                itemKey = ProductTaxMeta.buildNameKey("બાસમતી ચોખા", backend.shopCategory),
                productId = 99L,
                gstPercent = 12.0,
                taxIncluded = true,
                hsnCode = "1006"
            ),
            productId = 99L
        )
        vm.updateQuickCollectText("320")
        vm.simulatePaymentSuccess("CASH", "Offline Buyer")

        // Verify records are queued in offline_sync_queue while offline
        waitUntil {
            val status = runBlocking(Dispatchers.IO) { vm.repository.getScopeSyncStatus(scope) }
            val queuedTables = runBlocking(Dispatchers.IO) { vm.repository.getPendingOfflineQueue(scope) }
                .map { it.tableName }.toSet()
            !status.allSynced &&
                queuedTables.contains("merchant_tax_configs") &&
                queuedTables.contains("merchant_custom_catalog_items") &&
                queuedTables.contains("product_tax_meta") &&
                queuedTables.contains("transaction_tax_records")
        }

        val queuedBeforeReconnect = runBlocking(Dispatchers.IO) { vm.repository.getPendingOfflineQueue(scope) }
        val queuedTableSet = queuedBeforeReconnect.map { it.tableName }.toSet()
        assertTrue("merchant_tax_configs must be queued offline", queuedTableSet.contains("merchant_tax_configs"))
        assertTrue("merchant_custom_catalog_items must be queued offline", queuedTableSet.contains("merchant_custom_catalog_items"))
        assertTrue("product_tax_meta must be queued offline", queuedTableSet.contains("product_tax_meta"))
        assertTrue("transaction_tax_records must be queued offline", queuedTableSet.contains("transaction_tax_records"))
        assertTrue("Cloud transactions should still be empty while offline", backend.tableRows("transactions").isEmpty())

        // Internet returns -> ConnectivityManager callback triggers onNetworkAvailable()
        backend.isOnline.set(true)
        vm.supabaseSyncManager.onNetworkAvailable(backend.merchantId)

        waitUntil(timeoutMs = 8_000L) {
            val status = runBlocking(Dispatchers.IO) { vm.repository.getScopeSyncStatus(scope) }
            status.allSynced &&
                backend.tableRows("transactions").isNotEmpty() &&
                backend.tableRows("merchant_custom_catalog_items").isNotEmpty() &&
                backend.tableRows("merchant_tax_configs").isNotEmpty() &&
                backend.tableRows("product_tax_meta").isNotEmpty() &&
                backend.tableRows("transaction_tax_records").isNotEmpty()
        }

        val finalStatus = runBlocking(Dispatchers.IO) { vm.repository.getScopeSyncStatus(scope) }
        assertTrue("All offline queued items & transactions must be synced after reconnect", finalStatus.allSynced)
        assertEquals(0, finalStatus.pendingQueueCount)
        assertEquals(0, finalStatus.unsyncedTransactionsCount)
        assertTrue(backend.tableRows("transactions").any { it.optString("customer_name") == "Offline Buyer" })
        assertTrue(backend.tableRows("merchant_custom_catalog_items").any { it.optString("name_gu") == "ઓર્ગેનિક તુવેર દાળ" })
        assertTrue(backend.tableRows("merchant_tax_configs").any { it.optString("invoice_prefix") == "OFF" })
        assertTrue(backend.tableRows("product_tax_meta").any { it.optString("hsn_code") == "1006" })
        assertTrue(backend.tableRows("transaction_tax_records").isNotEmpty())
        vm.supabaseSyncManager.stopRealtimeSync()
    }

    // ==================== 5. MULTI-DEVICE RESTORE ====================

    @Test
    fun `5 multi-device restore - logout and re-login restores products, customers, transactions, catalog, and GST data`() {
        val backend = FakeSupabaseBackend()
        val owner = MockUserAccount("uid-owner-5", "owner5@shop.in", backend.merchantId, MerchantRole.OWNER)
        backend.registerAccount(owner)

        val deviceA = PosViewModel(app)
        attachBackend(deviceA, backend)
        signInAndWait(deviceA, owner.email)
        val scope = deviceA.uiState.value.activeMerchantScopeKey

        // Populate rich merchant state on Device A
        deviceA.updateStoreTaxConfig(
            StoreTaxConfig(
                isGstEnabled = true,
                defaultGstPercent = 18.0,
                invoicePrefix = "RST",
                nextInvoiceNumber = 1
            )
        )
        deviceA.addCustomItemToCatalogList(
            nameGu = "કાજુ ૫૦૦ ગ્રામ",
            nameEn = "Cashew 500g",
            category = backend.shopCategory,
            sellPrice = 450.0,
            costPrice = 360.0,
            defaultStock = 15.0,
            alsoAddToInventory = true,
            gstPercent = 12.0,
            taxIncluded = true,
            hsnCode = "0801"
        )
        deviceA.saveDirectoryContact(
            name = "મહેશ પટેલ",
            phone = "9876500001",
            saveAsCustomer = true,
            saveAsSupplier = false
        )
        waitUntil {
            runBlocking(Dispatchers.IO) { deviceA.repository.getProductList() }.any { it.nameGu == "કાજુ ૫૦૦ ગ્રામ" } &&
                runBlocking(Dispatchers.IO) { deviceA.repository.getCustomerList() }.any { it.name == "મહેશ પટેલ" }
        }
        val cashew = runBlocking(Dispatchers.IO) { deviceA.repository.getProductList() }
            .first { it.nameGu == "કાજુ ૫૦૦ ગ્રામ" }
        deviceA.addToCart(cashew, 1.0)
        deviceA.simulatePaymentSuccess("UPI", "મહેશ પટેલ")

        waitUntil {
            val status = runBlocking(Dispatchers.IO) { deviceA.repository.getScopeSyncStatus(scope) }
            status.allSynced &&
                backend.tableRows("products").isNotEmpty() &&
                backend.tableRows("customers").isNotEmpty() &&
                backend.tableRows("transactions").isNotEmpty() &&
                backend.tableRows("merchant_custom_catalog_items").isNotEmpty() &&
                backend.tableRows("transaction_tax_records").isNotEmpty()
        }

        // Logout on Device A (clears synced cache & prefs)
        deviceA.logout()
        waitUntil {
            !deviceA.uiState.value.isLoggingOut &&
                deviceA.uiState.value.currentScreen == AppScreen.AUTH_REGISTRATION
        }
        assertTrue(deviceA.uiState.value.customCatalogItems.isEmpty())
        assertTrue(deviceA.uiState.value.txTaxRecords.isEmpty())

        // Re-login on same device (Device A) -> restores full state from cloud
        signInAndWait(deviceA, owner.email)
        waitUntil {
            runBlocking(Dispatchers.IO) { deviceA.repository.getProductList() }.any { it.nameGu == "કાજુ ૫૦૦ ગ્રામ" } &&
                runBlocking(Dispatchers.IO) { deviceA.repository.getCustomerList() }.any { it.name == "મહેશ પટેલ" } &&
                runBlocking(Dispatchers.IO) { deviceA.repository.getTransactionList() }.any { it.customerName == "મહેશ પટેલ" } &&
                deviceA.uiState.value.customCatalogItems.any { it.nameGu == "કાજુ ૫૦૦ ગ્રામ" } &&
                deviceA.uiState.value.storeTaxConfig.invoicePrefix == "RST" &&
                deviceA.uiState.value.txTaxRecords.values.any { it.invoiceNumber == "RST-1" }
        }
        assertTrue(runBlocking(Dispatchers.IO) { deviceA.repository.getProductList() }.any { it.nameGu == "કાજુ ૫૦૦ ગ્રામ" })
        assertTrue(runBlocking(Dispatchers.IO) { deviceA.repository.getCustomerList() }.any { it.name == "મહેશ પટેલ" })
        assertTrue(runBlocking(Dispatchers.IO) { deviceA.repository.getTransactionList() }.any { it.customerName == "મહેશ પટેલ" })
        assertTrue(deviceA.uiState.value.customCatalogItems.any { it.nameGu == "કાજુ ૫૦૦ ગ્રામ" })
        assertEquals("RST", deviceA.uiState.value.storeTaxConfig.invoicePrefix)
        assertTrue(deviceA.uiState.value.productTaxMap.values.any { it.hsnCode == "0801" })
        assertTrue(deviceA.uiState.value.txTaxRecords.values.any { it.invoiceNumber == "RST-1" })
        deviceA.supabaseSyncManager.stopRealtimeSync()

        // Also login on completely fresh Device B -> full dataset restored
        clearLocalDeviceState()
        val deviceB = PosViewModel(app)
        attachBackend(deviceB, backend)
        signInAndWait(deviceB, owner.email)
        waitUntil {
            runBlocking(Dispatchers.IO) { deviceB.repository.getProductList() }.any { it.nameGu == "કાજુ ૫૦૦ ગ્રામ" } &&
                deviceB.uiState.value.customCatalogItems.any { it.nameGu == "કાજુ ૫૦૦ ગ્રામ" } &&
                deviceB.uiState.value.txTaxRecords.values.any { it.invoiceNumber == "RST-1" }
        }
        assertEquals("RST", deviceB.uiState.value.storeTaxConfig.invoicePrefix)
        assertTrue(deviceB.uiState.value.productTaxMap.values.any { it.hsnCode == "0801" })
        deviceB.supabaseSyncManager.stopRealtimeSync()
    }

    // ==================== 6. PERMISSION & SECURITY TESTING (RBAC) ====================

    @Test
    fun `6 permission and security - Owner, Manager, Cashier, and Staff RBAC enforced on reads, writes, RPC, and queue`() {
        // A. Verify RbacPolicy sync permission mapping contract
        assertEquals(RbacPolicy.PERM_PRODUCTS_CREATE, RbacPolicy.requiredPermissionForSync("merchant_custom_catalog_items", "INSERT"))
        assertEquals(RbacPolicy.PERM_PRODUCTS_UPDATE, RbacPolicy.requiredPermissionForSync("merchant_custom_catalog_items", "UPDATE"))
        assertEquals(RbacPolicy.PERM_PRODUCTS_DELETE, RbacPolicy.requiredPermissionForSync("merchant_custom_catalog_items", "DELETE"))
        assertEquals(RbacPolicy.PERM_SETTINGS_MANAGE, RbacPolicy.requiredPermissionForSync("merchant_tax_configs", "UPSERT"))
        assertEquals(RbacPolicy.PERM_PRODUCTS_UPDATE, RbacPolicy.requiredPermissionForSync("product_tax_meta", "UPSERT"))
        assertEquals(RbacPolicy.PERM_TRANSACTIONS_CREATE, RbacPolicy.requiredPermissionForSync("transaction_tax_records", "UPSERT"))
        assertEquals(RbacPolicy.PERM_TRANSACTIONS_CREATE, RbacPolicy.requiredPermissionForSync("reserve_next_invoice_number", "RPC"))

        val backend = FakeSupabaseBackend(merchantId = "MER-SEC-01")
        val owner = MockUserAccount("uid-sec-owner", "sec-owner@shop.in", backend.merchantId, MerchantRole.OWNER)
        val manager = MockUserAccount("uid-sec-mgr", "sec-mgr@shop.in", backend.merchantId, MerchantRole.MANAGER)
        val cashier = MockUserAccount("uid-sec-cashier", "sec-cashier@shop.in", backend.merchantId, MerchantRole.CASHIER)
        val staff = MockUserAccount("uid-sec-staff", "sec-staff@shop.in", backend.merchantId, MerchantRole.STAFF)
        listOf(owner, manager, cashier, staff).forEach { backend.registerAccount(it) }

        // 1) OWNER: Full read/write + settings_manage + invoice RPC
        val ownerVm = PosViewModel(app)
        attachBackend(ownerVm, backend)
        signInAndWait(ownerVm, owner.email)

        ownerVm.updateStoreTaxConfig(
            StoreTaxConfig(isGstEnabled = true, defaultGstPercent = 5.0, invoicePrefix = "SEC", nextInvoiceNumber = 1)
        )
        val (ownerCatOk, _) = ownerVm.addCustomItemToCatalogList(
            nameGu = "માલિક સ્પેશિયલ ચા",
            category = backend.shopCategory,
            sellPrice = 200.0,
            gstPercent = 5.0,
            hsnCode = "0902"
        )
        assertTrue("Owner must be allowed to add custom catalog item", ownerCatOk)
        val ownerRpc = runBlocking { ownerVm.supabaseSyncManager.reserveNextInvoiceNumber(backend.merchantId, "SEC") }
        assertTrue("Owner must be allowed to reserve invoice number", ownerRpc.isSuccess)
        assertEquals("SEC-1", ownerRpc.getOrThrow().invoiceNumber)
        waitUntil {
            backend.tableRows("merchant_tax_configs").isNotEmpty() &&
                backend.tableRows("merchant_custom_catalog_items").isNotEmpty()
        }
        ownerVm.supabaseSyncManager.stopRealtimeSync()

        // 2) MANAGER: Allowed products_create, products_update, transactions_create; DENIED settings_manage
        clearLocalDeviceState()
        val mgrVm = PosViewModel(app)
        attachBackend(mgrVm, backend)
        signInAndWait(mgrVm, manager.email)
        waitUntil { mgrVm.uiState.value.storeTaxConfig.invoicePrefix == "SEC" }

        assertTrue("Manager can read synced custom catalog", mgrVm.uiState.value.customCatalogItems.any { it.nameGu == "માલિક સ્પેશિયલ ચા" })
        val (mgrCatOk, _) = mgrVm.addCustomItemToCatalogList(
            nameGu = "મેનેજર ખાંડ",
            category = backend.shopCategory,
            sellPrice = 48.0,
            gstPercent = 5.0
        )
        assertTrue("Manager must be allowed to create custom catalog items", mgrCatOk)
        val mgrRpc = runBlocking { mgrVm.supabaseSyncManager.reserveNextInvoiceNumber(backend.merchantId, "SEC") }
        assertTrue("Manager must be allowed to reserve invoice number", mgrRpc.isSuccess)
        assertEquals("SEC-2", mgrRpc.getOrThrow().invoiceNumber)

        // Manager tries to mutate StoreTaxConfig -> DENIED by RBAC
        mgrVm.updateStoreTaxConfig(StoreTaxConfig(invoicePrefix = "HACK", defaultGstPercent = 28.0))
        assertEquals("Manager must NOT overwrite storeTaxConfig", "SEC", mgrVm.uiState.value.storeTaxConfig.invoicePrefix)

        // Forged offline queue item for merchant_tax_configs as Manager -> blocked before hitting server
        val mgrScope = mgrVm.uiState.value.activeMerchantScopeKey
        runBlocking(Dispatchers.IO) {
            mgrVm.repository.enqueueOfflineSync(
                OfflineSyncQueueItem(
                    authUid = manager.uid,
                    merchantId = backend.merchantId,
                    scopeKey = mgrScope,
                    operationType = "UPSERT",
                    tableName = "merchant_tax_configs",
                    localRecordId = 1L,
                    payloadJson = JSONObject().put("merchant_id", backend.merchantId).put("invoice_prefix", "HACK").toString()
                )
            )
            mgrVm.supabaseSyncManager.pullFromSupabase(backend.merchantId)
        }
        val mgrQueueAfter = runBlocking(Dispatchers.IO) { mgrVm.repository.getAllOfflineQueue(mgrScope) }
        assertTrue(
            "Queued merchant_tax_configs write by Manager must be blocked with Permission denied",
            mgrQueueAfter.any { it.tableName == "merchant_tax_configs" && it.retryBlocked && it.lastError.contains("Permission denied") }
        )
        assertEquals(
            "Cloud tax config prefix must remain untouched by Manager",
            "SEC",
            backend.tableRows("merchant_tax_configs").first().optString("invoice_prefix")
        )
        mgrVm.supabaseSyncManager.stopRealtimeSync()

        // 3) CASHIER: Allowed sales & invoice RPC; DENIED custom catalog, product_tax_meta, settings_manage
        clearLocalDeviceState()
        val cashierVm = PosViewModel(app)
        attachBackend(cashierVm, backend)
        signInAndWait(cashierVm, cashier.email)
        waitUntil { cashierVm.uiState.value.storeTaxConfig.invoicePrefix == "SEC" }

        val cashierRpc = runBlocking { cashierVm.supabaseSyncManager.reserveNextInvoiceNumber(backend.merchantId, "SEC") }
        assertTrue("Cashier must be allowed to reserve invoice number", cashierRpc.isSuccess)
        assertEquals("SEC-3", cashierRpc.getOrThrow().invoiceNumber)

        val (cashierCatOk, _) = cashierVm.addCustomItemToCatalogList(
            nameGu = "કેશિયર અનધિકૃત વસ્તુ",
            category = backend.shopCategory,
            sellPrice = 50.0
        )
        assertFalse("Cashier must be denied products_create", cashierCatOk)

        val taxMapBeforeCashier = cashierVm.uiState.value.productTaxMap.size
        cashierVm.saveProductTaxMeta(ProductTaxMeta(itemKey = "illegal::key", gstPercent = 28.0, hsnCode = "9999"))
        assertEquals("Cashier must be denied product_tax_meta write", taxMapBeforeCashier, cashierVm.uiState.value.productTaxMap.size)

        cashierVm.updateStoreTaxConfig(StoreTaxConfig(invoicePrefix = "CSH"))
        assertEquals("Cashier must be denied storeTaxConfig update", "SEC", cashierVm.uiState.value.storeTaxConfig.invoicePrefix)
        cashierVm.supabaseSyncManager.stopRealtimeSync()

        // 4) STAFF: Allowed read & product_tax_meta (products_update); DENIED products_create, settings_manage, transactions_create & RPC
        clearLocalDeviceState()
        val staffVm = PosViewModel(app)
        attachBackend(staffVm, backend)
        signInAndWait(staffVm, staff.email)
        waitUntil { staffVm.uiState.value.storeTaxConfig.invoicePrefix == "SEC" }

        // Staff CAN read cloud data
        assertTrue("Staff must be able to read custom catalog items", staffVm.uiState.value.customCatalogItems.any { it.nameGu == "માલિક સ્પેશિયલ ચા" })

        // Staff CAN update product_tax_meta (has products_update)
        staffVm.saveProductTaxMeta(
            ProductTaxMeta(
                itemKey = ProductTaxMeta.buildNameKey("માલિક સ્પેશિયલ ચા", backend.shopCategory),
                gstPercent = 12.0,
                hsnCode = "0902"
            )
        )
        waitUntil { backend.tableRows("product_tax_meta").any { it.optDouble("gst_percent") == 12.0 } }
        assertTrue("Staff must be allowed to update product_tax_meta", backend.tableRows("product_tax_meta").any { it.optDouble("gst_percent") == 12.0 })

        // Staff DENIED products_create
        val (staffCatOk, _) = staffVm.addCustomItemToCatalogList(
            nameGu = "સ્ટાફ અનધિકૃત વસ્તુ",
            category = backend.shopCategory,
            sellPrice = 99.0
        )
        assertFalse("Staff must be denied products_create", staffCatOk)

        // Staff DENIED settings_manage
        staffVm.updateStoreTaxConfig(StoreTaxConfig(invoicePrefix = "STF"))
        assertEquals("Staff must be denied settings_manage", "SEC", staffVm.uiState.value.storeTaxConfig.invoicePrefix)

        // Staff DENIED reserve_next_invoice_number RPC (transactions_create)
        val staffRpc = runBlocking { staffVm.supabaseSyncManager.reserveNextInvoiceNumber(backend.merchantId, "SEC") }
        assertTrue("Staff must be denied reserve_next_invoice_number RPC", staffRpc.isFailure)
        assertTrue(staffRpc.exceptionOrNull() is SecurityException)
        assertTrue(staffVm.supabaseSyncManager.syncState.value is SyncState.PERMISSION_DENIED)

        // Staff DENIED queued transactions & transaction_tax_records replay
        val staffScope = staffVm.uiState.value.activeMerchantScopeKey
        runBlocking(Dispatchers.IO) {
            staffVm.repository.enqueueOfflineSync(
                OfflineSyncQueueItem(
                    authUid = staff.uid,
                    merchantId = backend.merchantId,
                    scopeKey = staffScope,
                    operationType = "UPSERT",
                    tableName = "transaction_tax_records",
                    localRecordId = 55L,
                    payloadJson = JSONObject().put("id", "${backend.merchantId}_forged").put("merchant_id", backend.merchantId).toString()
                )
            )
            staffVm.supabaseSyncManager.pullFromSupabase(backend.merchantId)
        }
        val staffQueueAfter = runBlocking(Dispatchers.IO) { staffVm.repository.getAllOfflineQueue(staffScope) }
        assertTrue(
            "Queued transaction_tax_records write by Staff must be blocked with Permission denied",
            staffQueueAfter.any { it.tableName == "transaction_tax_records" && it.retryBlocked && it.lastError.contains("Permission denied") }
        )
        assertTrue(
            "Cloud transaction_tax_records must remain empty after Staff unauthorized attempt",
            backend.tableRows("transaction_tax_records").isEmpty()
        )
        staffVm.supabaseSyncManager.stopRealtimeSync()
    }
}
