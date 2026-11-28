package com.MyPay.pos

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.ProductTaxMeta
import com.MyPay.pos.data.model.StoreTaxConfig
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.security.RbacPolicy
import com.MyPay.pos.security.SecurityUtils
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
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
import java.io.IOException
import java.net.URLDecoder
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 7 End-to-End Functional Tests:
 * 1. Custom Catalog Item Add / Edit / Delete (with cloud + multi-device sync).
 * 2. GST Configuration Save & Reload after Logout / Re-Login.
 * 3. Product HSN & GST Rate Sync across devices.
 * 4. Invoice Number Auto Generation & Duplicate Prevention (concurrent + multi-device RPC).
 * 5. Offline Transaction followed by Automatic Online Sync.
 * 6. Login on Second Device & Full Data Restore.
 * 7. Multi-Tenant Isolation (Merchant A cannot access or mutate Merchant B's data, and vice versa).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class FunctionalCloudSyncTest {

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

    private data class TenantMerchant(
        val merchantId: String,
        val storeName: String,
        val ownerName: String,
        val shopCategory: String = "કરિયાણું / પ્રોવિઝન",
        val upiVpa: String = "shop@okaxis"
    )

    private data class TenantUser(
        val uid: String,
        val email: String,
        val merchantId: String,
        val role: MerchantRole,
        val permissions: Map<String, Boolean> = emptyMap()
    )

    /**
     * Multi-tenant stateful Supabase PostgREST + RPC + RLS test server.
     * Supports multiple isolated merchants simultaneously and enforces Postgres-equivalent
     * tenant & RBAC RLS policies on SELECT, INSERT/UPDATE, DELETE, and RPC calls.
     */
    private class MultiTenantSupabaseServer {
        val isOnline = AtomicBoolean(true)
        val merchants = ConcurrentHashMap<String, TenantMerchant>()
        val usersByEmail = ConcurrentHashMap<String, TenantUser>()
        val usersByUid = ConcurrentHashMap<String, TenantUser>()
        val tables = ConcurrentHashMap<String, ConcurrentHashMap<String, JSONObject>>()
        private val invoiceLocks = ConcurrentHashMap<String, Any>()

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

        fun addMerchant(merchant: TenantMerchant) {
            merchants[merchant.merchantId] = merchant
            invoiceLocks.putIfAbsent(merchant.merchantId, Any())
        }

        fun addUser(user: TenantUser) {
            usersByEmail[user.email.lowercase()] = user
            usersByUid[user.uid] = user
        }

        fun buildJwt(user: TenantUser): String {
            val header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
            val exp = (System.currentTimeMillis() / 1000L) + 3600L
            val payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(
                    """{"sub":"${user.uid}","email":"${user.email}","aal":"aal1","exp":$exp,"role":"authenticated"}"""
                        .toByteArray()
                )
            return "$header.$payload.sig"
        }

        fun rowsForMerchant(table: String, merchantId: String): List<JSONObject> =
            tables[table]?.values?.filter { it.optString("merchant_id") == merchantId }.orEmpty()

        fun createClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    val req = chain.request()
                    if (!isOnline.get()) {
                        throw IOException("Network offline")
                    }
                    val path = req.url.encodedPath
                    val method = req.method
                    val bodyStr = req.body?.let { body ->
                        val buf = Buffer()
                        body.writeTo(buf)
                        buf.readUtf8()
                    }.orEmpty()

                    if (path.endsWith("/auth/v1/token")) {
                        val json = JSONObject(bodyStr.ifBlank { "{}" })
                        val email = json.optString("email", "").lowercase()
                        val user = usersByEmail[email]
                            ?: return@Interceptor resp(req, 400, """{"error":"invalid_grant"}""")
                        val jwt = buildJwt(user)
                        return@Interceptor resp(
                            req,
                            200,
                            """{"access_token":"$jwt","refresh_token":"ref-${user.uid}","expires_in":3600,"user":{"id":"${user.uid}","email":"${user.email}"}}"""
                        )
                    }
                    if (path.endsWith("/auth/v1/logout")) {
                        return@Interceptor resp(req, 204, "")
                    }
                    if (path.endsWith("/auth/v1/user")) {
                        val caller = authenticate(req) ?: return@Interceptor resp(req, 401, """{"message":"Unauthorized"}""")
                        return@Interceptor resp(req, 200, """{"id":"${caller.uid}","email":"${caller.email}"}""")
                    }

                    val caller = authenticate(req)
                        ?: return@Interceptor resp(req, 401, """{"message":"Unauthorized"}""")

                    if (path.endsWith("/rpc/resolve_my_platform_admin")) {
                        return@Interceptor resp(req, 200, """{"is_platform_admin":false,"role":"NONE","aal":"aal1"}""")
                    }

                    if (path.endsWith("/rpc/reserve_next_invoice_number")) {
                        return@Interceptor handleInvoiceRpc(req, caller, bodyStr)
                    }

                    if (path.endsWith("/rest/v1/merchant_users")) {
                        val permObj = JSONObject().apply {
                            if (caller.role == MerchantRole.OWNER) put("all", true)
                            else caller.permissions.forEach { (k, v) -> put(k, v) }
                        }
                        val arr = JSONArray().put(
                            JSONObject().apply {
                                put("merchant_id", caller.merchantId)
                                put("auth_user_id", caller.uid)
                                put("role", caller.role.name)
                                put("permissions", permObj)
                                put("full_name", caller.role.name)
                                put("is_active", true)
                            }
                        )
                        return@Interceptor resp(req, 200, arr.toString())
                    }

                    if (path.endsWith("/rest/v1/merchants")) {
                        val m = merchants[caller.merchantId]
                            ?: return@Interceptor resp(req, 200, "[]")
                        val ownerUid = usersByUid.values
                            .firstOrNull { it.merchantId == m.merchantId && it.role == MerchantRole.OWNER }?.uid ?: caller.uid
                        val arr = JSONArray().put(
                            JSONObject().apply {
                                put("merchant_id", m.merchantId)
                                put("owner_auth_user_id", ownerUid)
                                put("store_name", m.storeName)
                                put("owner_name", m.ownerName)
                                put("mobile_number", "9876543210")
                                put("email", caller.email)
                                put("upi_vpa", m.upiVpa)
                                put("category", m.shopCategory)
                                put("shop_address", "અમદાવાદ")
                                put("gst_number", "24ABCDE1234F1Z5")
                                put("active_plan", "Pro")
                                put("days_remaining", 30)
                                put("is_trial_active", false)
                                put("status", "ACTIVE")
                            }
                        )
                        return@Interceptor resp(req, 200, arr.toString())
                    }

                    val tableName = path.substringAfter("/rest/v1/", "").substringBefore("/")
                    val store = tables[tableName] ?: return@Interceptor resp(req, 200, "[]")

                    when (method) {
                        "GET" -> {
                            val requestedMerchant = req.url.queryParameter("merchant_id")
                                ?.removePrefix("eq.")
                                ?.let { URLDecoder.decode(it, "UTF-8") }
                            // Strict RLS SELECT: only rows belonging to caller's own merchant_id are ever visible
                            val visible = store.values.filter { row ->
                                val rowMid = row.optString("merchant_id", "")
                                rowMid == caller.merchantId &&
                                    (requestedMerchant.isNullOrBlank() || rowMid == requestedMerchant)
                            }
                            val arr = JSONArray()
                            visible.forEach { arr.put(JSONObject(it.toString())) }
                            resp(req, 200, arr.toString())
                        }
                        "POST", "PATCH" -> {
                            val reqPerm = RbacPolicy.requiredPermissionForSync(tableName, "UPSERT")
                            if (reqPerm != null && !RbacPolicy.hasPermission(caller.role.name, caller.permissions, reqPerm)) {
                                return@Interceptor resp(req, 403, """{"code":"42501","message":"RLS write denied ($reqPerm)"}""")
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
                                // Strict RLS tenant isolation check
                                if (row.optString("merchant_id", "") != caller.merchantId) {
                                    return@Interceptor resp(req, 403, """{"code":"42501","message":"Cross-tenant write blocked"}""")
                                }
                                val pk = row.optString(keyCol, "").ifBlank { "${caller.merchantId}_$i" }
                                store[pk] = JSONObject(row.toString())
                            }
                            resp(req, 201, "[]")
                        }
                        "DELETE" -> {
                            val reqPerm = RbacPolicy.requiredPermissionForSync(tableName, "DELETE")
                            if (reqPerm != null && !RbacPolicy.hasPermission(caller.role.name, caller.permissions, reqPerm)) {
                                return@Interceptor resp(req, 403, """{"code":"42501","message":"RLS delete denied ($reqPerm)"}""")
                            }
                            val targetMerchant = req.url.queryParameter("merchant_id")
                                ?.removePrefix("eq.")
                                ?.let { URLDecoder.decode(it, "UTF-8") }
                                .orEmpty()
                            if (targetMerchant.isNotBlank() && targetMerchant != caller.merchantId) {
                                return@Interceptor resp(req, 403, """{"code":"42501","message":"Cross-tenant delete blocked"}""")
                            }
                            val itemIdParam = req.url.queryParameter("item_id")
                                ?.removePrefix("eq.")
                                ?.let { URLDecoder.decode(it, "UTF-8") }
                            val idParam = req.url.queryParameter("id")
                                ?.removePrefix("eq.")
                                ?.let { URLDecoder.decode(it, "UTF-8") }
                            val localIdParam = req.url.queryParameter("local_id")?.removePrefix("eq.")?.toLongOrNull()

                            store.entries.removeIf { (_, row) ->
                                row.optString("merchant_id") == caller.merchantId && (
                                    (!itemIdParam.isNullOrBlank() && row.optString("item_id") == itemIdParam) ||
                                        (!idParam.isNullOrBlank() && row.optString("id") == idParam) ||
                                        (localIdParam != null && row.optLong("local_id", -1L) == localIdParam)
                                    )
                            }
                            resp(req, 204, "")
                        }
                        else -> resp(req, 200, "[]")
                    }
                })
                .build()
        }

        private fun handleInvoiceRpc(req: Request, caller: TenantUser, bodyStr: String): Response {
            val payload = JSONObject(bodyStr.ifBlank { "{}" })
            val targetMid = payload.optString("p_merchant_id", "").trim()
            val reqPrefix = payload.optString("p_prefix", "").trim()
            if (targetMid != caller.merchantId) {
                return resp(req, 403, """{"code":"42501","message":"Cross-tenant invoice RPC blocked"}""")
            }
            if (!RbacPolicy.hasPermission(caller.role.name, caller.permissions, RbacPolicy.PERM_TRANSACTIONS_CREATE)) {
                return resp(req, 403, """{"code":"42501","message":"Forbidden: transactions_create required"}""")
            }
            val lock = invoiceLocks.computeIfAbsent(targetMid) { Any() }
            synchronized(lock) {
                val taxStore = tables["merchant_tax_configs"]!!
                val existing = taxStore[targetMid]
                val effectivePrefix = reqPrefix.ifBlank {
                    existing?.optString("invoice_prefix", "")?.takeIf { it.isNotBlank() } ?: "INV"
                }
                val allocated = (existing?.optInt("next_invoice_number", 1) ?: 1).coerceAtLeast(1)
                val nextNum = allocated + 1
                val updated = JSONObject(existing?.toString() ?: "{}").apply {
                    put("merchant_id", targetMid)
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
                taxStore[targetMid] = updated
                val res = JSONObject().apply {
                    put("ok", true)
                    put("merchant_id", targetMid)
                    put("invoice_prefix", effectivePrefix)
                    put("allocated_number", allocated)
                    put("next_invoice_number", nextNum)
                    put("invoice_number", "$effectivePrefix-$allocated")
                }
                return resp(req, 200, res.toString())
            }
        }

        private fun authenticate(req: Request): TenantUser? {
            val token = req.header("Authorization").orEmpty().removePrefix("Bearer ").trim()
            if (token.isBlank()) return null
            val sub = SecurityUtils.decodeJwtClaims(token)?.sub.orEmpty()
            return usersByUid[sub]
        }

        private fun resp(req: Request, code: Int, body: String): Response =
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code in 200..299) "OK" else "Error")
                .body(body.toResponseBody(null))
                .build()
    }

    private fun attachServer(vm: PosViewModel, server: MultiTenantSupabaseServer) {
        val client = server.createClient()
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
            callbackDispatcher = Dispatchers.Unconfined
        )
    }

    private fun waitUntil(timeoutMs: Long = 6_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(25)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun signIn(vm: PosViewModel, email: String) {
        vm.signInWithSupabase(email, "Password123")
        waitUntil { !vm.uiState.value.authLoading && vm.uiState.value.currentScreen == AppScreen.DASHBOARD }
        Thread.sleep(150)
        shadowOf(Looper.getMainLooper()).idle()
    }

    // ==================== FUNCTIONAL TEST 1: Custom Catalog Add / Edit / Delete ====================

    @Test
    fun `functional 1 - custom catalog item add, edit, and delete sync cleanly across devices`() {
        val server = MultiTenantSupabaseServer()
        val merchant = TenantMerchant("MER-F1", "શ્રીજી સુપરમાર્ટ", "પ્રકાશભાઈ")
        val owner = TenantUser("uid-f1-owner", "f1@shop.in", merchant.merchantId, MerchantRole.OWNER)
        server.addMerchant(merchant)
        server.addUser(owner)

        val deviceA = PosViewModel(app)
        attachServer(deviceA, server)
        signIn(deviceA, owner.email)

        // 1A. ADD Custom Catalog Item
        val (addedOk, _) = deviceA.addCustomItemToCatalogList(
            nameGu = "ઓર્ગેનિક મધ ૫૦૦ ગ્રામ",
            nameEn = "Organic Honey 500g",
            category = merchant.shopCategory,
            sellPrice = 240.0,
            costPrice = 180.0,
            unit = "બોટલ (Bottle)",
            gstPercent = 5.0,
            taxIncluded = false,
            hsnCode = "0409"
        )
        assertTrue("Custom item ADD must succeed", addedOk)
        val createdItem = deviceA.uiState.value.customCatalogItems.firstOrNull { it.nameGu == "ઓર્ગેનિક મધ ૫૦૦ ગ્રામ" }
        assertNotNull("Added custom item must exist in local UI state", createdItem)
        waitUntil { server.rowsForMerchant("merchant_custom_catalog_items", merchant.merchantId).size == 1 }
        assertEquals(1, server.rowsForMerchant("merchant_custom_catalog_items", merchant.merchantId).size)

        // 1B. EDIT Custom Catalog Item
        val (editedOk, _) = deviceA.updateCustomCatalogItem(
            itemId = createdItem!!.id,
            nameGu = "શુદ્ધ ઓર્ગેનિક મધ ૧ કિલો",
            nameEn = "Pure Organic Honey 1kg",
            category = merchant.shopCategory,
            sellPrice = 460.0,
            costPrice = 350.0,
            unit = "કિલો (Kg)",
            gstPercent = 12.0,
            taxIncluded = true,
            hsnCode = "040900"
        )
        assertTrue("Custom item EDIT must succeed", editedOk)
        val editedLocal = deviceA.uiState.value.customCatalogItems.first { it.id == createdItem.id }
        assertEquals("શુદ્ધ ઓર્ગેનિક મધ ૧ કિલો", editedLocal.nameGu)
        assertEquals(460.0, editedLocal.sellPrice, 0.01)
        assertEquals(12.0, editedLocal.gstPercent, 0.01)
        assertEquals("040900", editedLocal.hsnCode)

        waitUntil {
            server.rowsForMerchant("merchant_custom_catalog_items", merchant.merchantId)
                .any { it.optString("name_gu") == "શુદ્ધ ઓર્ગેનિક મધ ૧ કિલો" && it.optDouble("sell_price") == 460.0 }
        }
        assertEquals(1, server.rowsForMerchant("merchant_custom_catalog_items", merchant.merchantId).size)

        // Verify Device B sees the EDITED version
        deviceA.supabaseSyncManager.stopRealtimeSync()
        clearLocalDeviceState()
        val deviceB = PosViewModel(app)
        attachServer(deviceB, server)
        signIn(deviceB, owner.email)
        waitUntil { deviceB.uiState.value.customCatalogItems.any { it.id == createdItem.id } }
        val onDeviceB = deviceB.uiState.value.customCatalogItems.first { it.id == createdItem.id }
        assertEquals("શુદ્ધ ઓર્ગેનિક મધ ૧ કિલો", onDeviceB.nameGu)
        assertEquals(460.0, onDeviceB.sellPrice, 0.01)
        assertEquals("040900", onDeviceB.hsnCode)

        // 1C. DELETE Custom Catalog Item on Device B -> syncs to cloud -> disappears on Device A
        val (deletedOk, _) = deviceB.deleteCustomCatalogItem(createdItem.id)
        assertTrue("Custom item DELETE must succeed", deletedOk)
        assertTrue(deviceB.uiState.value.customCatalogItems.none { it.id == createdItem.id })
        waitUntil { server.rowsForMerchant("merchant_custom_catalog_items", merchant.merchantId).isEmpty() }
        assertTrue("Cloud custom catalog table must be empty after DELETE", server.rowsForMerchant("merchant_custom_catalog_items", merchant.merchantId).isEmpty())

        // Re-pull on a fresh session -> deleted item stays gone
        deviceB.supabaseSyncManager.stopRealtimeSync()
        clearLocalDeviceState()
        val deviceC = PosViewModel(app)
        attachServer(deviceC, server)
        signIn(deviceC, owner.email)
        assertTrue("Deleted custom catalog item must not reappear after re-login", deviceC.uiState.value.customCatalogItems.isEmpty())
        deviceC.supabaseSyncManager.stopRealtimeSync()
    }

    // ==================== FUNCTIONAL TEST 2: GST Config Save & Reload After Re-Login ====================

    @Test
    fun `functional 2 - GST configuration saves to cloud and reloads identically after logout and re-login`() {
        val server = MultiTenantSupabaseServer()
        val merchant = TenantMerchant("MER-F2", "ગુજરાત ટ્રેડર્સ", "રમેશભાઈ")
        val owner = TenantUser("uid-f2-owner", "f2@shop.in", merchant.merchantId, MerchantRole.OWNER)
        server.addMerchant(merchant)
        server.addUser(owner)

        val vm = PosViewModel(app)
        attachServer(vm, server)
        signIn(vm, owner.email)

        val expectedConfig = StoreTaxConfig(
            isGstEnabled = true,
            defaultGstPercent = 12.0,
            defaultTaxIncluded = false,
            supplyType = "INTER_STATE",
            applyDefaultGstToAllItems = true,
            invoicePrefix = "GJ26",
            nextInvoiceNumber = 50,
            defaultInvoiceTemplate = "THERMAL",
            invoiceThemeColorHex = 0xFF0F766EL
        )
        vm.updateStoreTaxConfig(expectedConfig)
        waitUntil {
            server.rowsForMerchant("merchant_tax_configs", merchant.merchantId)
                .any { it.optString("invoice_prefix") == "GJ26" }
        }

        // Logout completely
        vm.logout()
        waitUntil { !vm.uiState.value.isLoggingOut && vm.uiState.value.currentScreen == AppScreen.AUTH_REGISTRATION }

        // Re-login and confirm GST configuration loads identically from cloud
        signIn(vm, owner.email)
        waitUntil { vm.uiState.value.storeTaxConfig.invoicePrefix == "GJ26" }

        val reloaded = vm.uiState.value.storeTaxConfig
        assertEquals(expectedConfig.isGstEnabled, reloaded.isGstEnabled)
        assertEquals(expectedConfig.defaultGstPercent, reloaded.defaultGstPercent, 0.01)
        assertEquals(expectedConfig.defaultTaxIncluded, reloaded.defaultTaxIncluded)
        assertEquals(expectedConfig.supplyType, reloaded.supplyType)
        assertEquals(expectedConfig.applyDefaultGstToAllItems, reloaded.applyDefaultGstToAllItems)
        assertEquals(expectedConfig.invoicePrefix, reloaded.invoicePrefix)
        assertEquals(expectedConfig.nextInvoiceNumber, reloaded.nextInvoiceNumber)
        assertEquals(expectedConfig.defaultInvoiceTemplate, reloaded.defaultInvoiceTemplate)
        assertEquals(expectedConfig.invoiceThemeColorHex, reloaded.invoiceThemeColorHex)
        vm.supabaseSyncManager.stopRealtimeSync()
    }

    // ==================== FUNCTIONAL TEST 3: Product HSN & GST Rate Sync ====================

    @Test
    fun `functional 3 - product HSN code and GST rate sync and update across devices`() {
        val server = MultiTenantSupabaseServer()
        val merchant = TenantMerchant("MER-F3", "પટેલ ઇલેક્ટ્રોનિક્સ", "કિરણભાઈ", shopCategory = "મોબાઈલ અને ઇલેક્ટ્રોનિક્સ")
        val owner = TenantUser("uid-f3-owner", "f3@shop.in", merchant.merchantId, MerchantRole.OWNER)
        server.addMerchant(merchant)
        server.addUser(owner)

        val deviceA = PosViewModel(app)
        attachServer(deviceA, server)
        signIn(deviceA, owner.email)

        val itemKey = ProductTaxMeta.buildNameKey("સ્માર્ટફોન ચાર્જર", merchant.shopCategory)
        deviceA.saveProductTaxMeta(
            ProductTaxMeta(
                itemKey = itemKey,
                productId = 7L,
                gstPercent = 18.0,
                taxIncluded = false,
                hsnCode = "8504",
                primaryUnit = "નંગ (Pcs)",
                secondaryUnit = "બોક્સ (Box)",
                conversionRate = 10.0
            ),
            productId = 7L
        )
        waitUntil { server.rowsForMerchant("product_tax_meta", merchant.merchantId).any { it.optString("hsn_code") == "8504" } }

        // Update GST Rate & HSN
        deviceA.saveProductTaxMeta(
            ProductTaxMeta(
                itemKey = itemKey,
                productId = 7L,
                gstPercent = 28.0,
                taxIncluded = true,
                hsnCode = "850440",
                primaryUnit = "નંગ (Pcs)",
                secondaryUnit = "બોક્સ (Box)",
                conversionRate = 12.0
            ),
            productId = 7L
        )
        waitUntil {
            server.rowsForMerchant("product_tax_meta", merchant.merchantId)
                .any { it.optString("hsn_code") == "850440" && it.optDouble("gst_percent") == 28.0 }
        }
        deviceA.supabaseSyncManager.stopRealtimeSync()

        // Verify Device B receives updated HSN & GST rate
        clearLocalDeviceState()
        val deviceB = PosViewModel(app)
        attachServer(deviceB, server)
        signIn(deviceB, owner.email)
        waitUntil { deviceB.uiState.value.productTaxMap[itemKey]?.hsnCode == "850440" }

        val synced = deviceB.uiState.value.productTaxMap[itemKey]
        assertNotNull("Product tax metadata must sync to Device B", synced)
        assertEquals(28.0, synced!!.gstPercent, 0.01)
        assertEquals("850440", synced.hsnCode)
        assertTrue(synced.taxIncluded)
        assertEquals("બોક્સ (Box)", synced.secondaryUnit)
        assertEquals(12.0, synced.conversionRate, 0.01)
        deviceB.supabaseSyncManager.stopRealtimeSync()
    }

    // ==================== FUNCTIONAL TEST 4: Invoice Auto Generation & Duplicate Prevention ====================

    @Test
    fun `functional 4 - invoice number auto generation prevents duplicates under concurrent multi-device requests`() {
        val server = MultiTenantSupabaseServer()
        val merchant = TenantMerchant("MER-F4", "અંબિકા સ્ટોર્સ", "જયેશભાઈ")
        val owner = TenantUser("uid-f4-owner", "f4@shop.in", merchant.merchantId, MerchantRole.OWNER)
        val cashier = TenantUser("uid-f4-cashier", "f4-cashier@shop.in", merchant.merchantId, MerchantRole.CASHIER)
        server.addMerchant(merchant)
        server.addUser(owner)
        server.addUser(cashier)

        val vmOwner = PosViewModel(app)
        attachServer(vmOwner, server)
        signIn(vmOwner, owner.email)

        vmOwner.updateStoreTaxConfig(StoreTaxConfig(invoicePrefix = "MYP", nextInvoiceNumber = 1))
        waitUntil { server.rowsForMerchant("merchant_tax_configs", merchant.merchantId).isNotEmpty() }

        // Execute 6 concurrent RPC calls simulating simultaneous checkouts
        val concurrentAllocated = runBlocking {
            (1..6).map {
                async(Dispatchers.IO) {
                    vmOwner.supabaseSyncManager.reserveNextInvoiceNumber(merchant.merchantId, "MYP")
                        .getOrThrow().invoiceNumber
                }
            }.awaitAll()
        }
        assertEquals("All 6 concurrent RPC calls must produce distinct invoice numbers", 6, concurrentAllocated.toSet().size)
        assertEquals(
            setOf("MYP-1", "MYP-2", "MYP-3", "MYP-4", "MYP-5", "MYP-6"),
            concurrentAllocated.toSet()
        )

        // Real POS sale on Device A -> MYP-7
        vmOwner.updateQuickCollectText("500")
        vmOwner.simulatePaymentSuccess("UPI", "Customer 7")
        waitUntil { vmOwner.uiState.value.txTaxRecords.values.any { it.invoiceNumber == "MYP-7" } }
        vmOwner.supabaseSyncManager.stopRealtimeSync()

        // Real POS sale on Device B (Cashier) -> MYP-8 (zero duplicate!)
        clearLocalDeviceState()
        val vmCashier = PosViewModel(app)
        attachServer(vmCashier, server)
        signIn(vmCashier, cashier.email)
        waitUntil { vmCashier.uiState.value.storeTaxConfig.invoicePrefix == "MYP" }

        vmCashier.updateQuickCollectText("750")
        vmCashier.simulatePaymentSuccess("CASH", "Customer 8")
        waitUntil { vmCashier.uiState.value.txTaxRecords.values.any { it.invoiceNumber == "MYP-8" } }

        val allCloudInvoices = server.rowsForMerchant("transaction_tax_records", merchant.merchantId)
            .map { it.optString("invoice_number") }
        assertTrue(allCloudInvoices.contains("MYP-7"))
        assertTrue(allCloudInvoices.contains("MYP-8"))
        assertEquals("Server next_invoice_number should advance to 9", 9, server.rowsForMerchant("merchant_tax_configs", merchant.merchantId).first().optInt("next_invoice_number"))
        vmCashier.supabaseSyncManager.stopRealtimeSync()
    }

    // ==================== FUNCTIONAL TEST 5: Offline Transaction -> Online Auto Sync ====================

    @Test
    fun `functional 5 - offline transactions save locally and auto-sync when internet reconnects`() {
        val server = MultiTenantSupabaseServer()
        val merchant = TenantMerchant("MER-F5", "સુરત કિરાણા", "નિલેશભાઈ")
        val owner = TenantUser("uid-f5-owner", "f5@shop.in", merchant.merchantId, MerchantRole.OWNER)
        server.addMerchant(merchant)
        server.addUser(owner)

        val vm = PosViewModel(app)
        attachServer(vm, server)
        signIn(vm, owner.email)
        val scope = vm.uiState.value.activeMerchantScopeKey

        // Go OFFLINE
        server.isOnline.set(false)

        vm.updateQuickCollectText("180")
        vm.simulatePaymentSuccess("CASH", "ઓફલાઇન ગ્રાહક ૧")
        waitUntil {
            runBlocking(Dispatchers.IO) { vm.repository.getTransactionList() }
                .any { it.customerName == "ઓફલાઇન ગ્રાહક ૧" }
        }

        vm.updateQuickCollectText("340")
        vm.simulatePaymentSuccess("UPI", "ઓફલાઇન ગ્રાહક ૨")
        waitUntil {
            runBlocking(Dispatchers.IO) { vm.repository.getTransactionList() }.size >= 2 &&
                runBlocking(Dispatchers.IO) { vm.repository.getScopeSyncStatus(scope) }.unsyncedTransactionsCount >= 2
        }

        val offlineStatus = runBlocking(Dispatchers.IO) { vm.repository.getScopeSyncStatus(scope) }
        assertFalse("Offline transactions must show pending sync", offlineStatus.allSynced)
        assertEquals(2, offlineStatus.unsyncedTransactionsCount)
        assertTrue("Cloud must still have 0 transactions while offline", server.rowsForMerchant("transactions", merchant.merchantId).isEmpty())

        // Come BACK ONLINE -> Connectivity callback triggers onNetworkAvailable()
        server.isOnline.set(true)
        vm.supabaseSyncManager.onNetworkAvailable(merchant.merchantId)

        waitUntil(timeoutMs = 8_000L) {
            val status = runBlocking(Dispatchers.IO) { vm.repository.getScopeSyncStatus(scope) }
            status.allSynced &&
                server.rowsForMerchant("transactions", merchant.merchantId).size == 2 &&
                server.rowsForMerchant("transaction_tax_records", merchant.merchantId).size == 2
        }

        val syncedStatus = runBlocking(Dispatchers.IO) { vm.repository.getScopeSyncStatus(scope) }
        assertTrue("All offline transactions & tax records must sync automatically online", syncedStatus.allSynced)
        assertEquals(0, syncedStatus.unsyncedTransactionsCount)
        assertEquals(0, syncedStatus.pendingQueueCount)
        val localTxs = runBlocking(Dispatchers.IO) { vm.repository.getTransactionList() }
        assertTrue("Every local transaction must be marked isSynced=true", localTxs.all { it.isSynced })
        assertEquals(2, server.rowsForMerchant("transactions", merchant.merchantId).size)
        vm.supabaseSyncManager.stopRealtimeSync()
    }

    // ==================== FUNCTIONAL TEST 6: Login on Second Device -> Full Data Restore ====================

    @Test
    fun `functional 6 - logging into a second device restores full merchant dataset cleanly`() {
        val server = MultiTenantSupabaseServer()
        val merchant = TenantMerchant("MER-F6", "રાજકોટ પ્રોવિઝન", "હિતેશભાઈ")
        val owner = TenantUser("uid-f6-owner", "f6@shop.in", merchant.merchantId, MerchantRole.OWNER)
        server.addMerchant(merchant)
        server.addUser(owner)

        // Device 1 populates full store dataset
        val device1 = PosViewModel(app)
        attachServer(device1, server)
        signIn(device1, owner.email)
        val scope = device1.uiState.value.activeMerchantScopeKey

        device1.updateStoreTaxConfig(StoreTaxConfig(isGstEnabled = true, defaultGstPercent = 5.0, invoicePrefix = "DEV", nextInvoiceNumber = 1))
        device1.addCustomItemToCatalogList(
            nameGu = "સિંગતેલ ૧૫ કિલો ડબ્બો",
            nameEn = "Groundnut Oil 15kg Tin",
            category = merchant.shopCategory,
            sellPrice = 2650.0,
            costPrice = 2450.0,
            defaultStock = 12.0,
            alsoAddToInventory = true,
            gstPercent = 5.0,
            taxIncluded = false,
            hsnCode = "1508"
        )
        device1.saveDirectoryContact(name = "સુરેશ પટેલ", phone = "9825011111", saveAsCustomer = true, saveAsSupplier = false)
        device1.saveDirectoryContact(name = "રાજકોટ ઓઇલ મિલ", phone = "9825022222", saveAsCustomer = false, saveAsSupplier = true)

        waitUntil {
            runBlocking(Dispatchers.IO) { device1.repository.getProductList() }.isNotEmpty() &&
                runBlocking(Dispatchers.IO) { device1.repository.getCustomerList() }.isNotEmpty() &&
                runBlocking(Dispatchers.IO) { device1.repository.getSupplierList() }.isNotEmpty()
        }
        val oilProduct = runBlocking(Dispatchers.IO) { device1.repository.getProductList() }.first()
        device1.addToCart(oilProduct, 1.0)
        device1.simulatePaymentSuccess("UPI", "સુરેશ પટેલ")

        waitUntil {
            runBlocking(Dispatchers.IO) { device1.repository.getScopeSyncStatus(scope) }.allSynced &&
                server.rowsForMerchant("products", merchant.merchantId).isNotEmpty() &&
                server.rowsForMerchant("customers", merchant.merchantId).isNotEmpty() &&
                server.rowsForMerchant("suppliers", merchant.merchantId).isNotEmpty() &&
                server.rowsForMerchant("transactions", merchant.merchantId).isNotEmpty() &&
                server.rowsForMerchant("merchant_custom_catalog_items", merchant.merchantId).isNotEmpty() &&
                server.rowsForMerchant("transaction_tax_records", merchant.merchantId).isNotEmpty()
        }
        device1.supabaseSyncManager.stopRealtimeSync()

        // Completely wipe local storage to simulate brand-new Device 2
        clearLocalDeviceState()
        val device2 = PosViewModel(app)
        attachServer(device2, server)
        signIn(device2, owner.email)

        waitUntil(timeoutMs = 8_000L) {
            runBlocking(Dispatchers.IO) { device2.repository.getProductList() }.any { it.nameGu == "સિંગતેલ ૧૫ કિલો ડબ્બો" } &&
                runBlocking(Dispatchers.IO) { device2.repository.getCustomerList() }.any { it.name == "સુરેશ પટેલ" } &&
                runBlocking(Dispatchers.IO) { device2.repository.getSupplierList() }.any { it.name == "રાજકોટ ઓઇલ મિલ" } &&
                runBlocking(Dispatchers.IO) { device2.repository.getTransactionList() }.any { it.customerName == "સુરેશ પટેલ" } &&
                device2.uiState.value.customCatalogItems.any { it.nameGu == "સિંગતેલ ૧૫ કિલો ડબ્બો" } &&
                device2.uiState.value.storeTaxConfig.invoicePrefix == "DEV" &&
                device2.uiState.value.txTaxRecords.values.any { it.invoiceNumber == "DEV-1" }
        }

        assertTrue(runBlocking(Dispatchers.IO) { device2.repository.getProductList() }.any { it.nameGu == "સિંગતેલ ૧૫ કિલો ડબ્બો" })
        assertTrue(runBlocking(Dispatchers.IO) { device2.repository.getCustomerList() }.any { it.name == "સુરેશ પટેલ" })
        assertTrue(runBlocking(Dispatchers.IO) { device2.repository.getSupplierList() }.any { it.name == "રાજકોટ ઓઇલ મિલ" })
        assertTrue(runBlocking(Dispatchers.IO) { device2.repository.getTransactionList() }.any { it.customerName == "સુરેશ પટેલ" })
        assertTrue(device2.uiState.value.customCatalogItems.any { it.nameGu == "સિંગતેલ ૧૫ કિલો ડબ્બો" })
        assertEquals("DEV", device2.uiState.value.storeTaxConfig.invoicePrefix)
        assertTrue(device2.uiState.value.productTaxMap.values.any { it.hsnCode == "1508" })
        val restoredTaxRec = device2.uiState.value.txTaxRecords.values.first { it.invoiceNumber == "DEV-1" }
        assertTrue("Restored GST breakdown must have positive totalGstAmount", restoredTaxRec.totalGstAmount > 0.0)
        device2.supabaseSyncManager.stopRealtimeSync()
    }

    // ==================== FUNCTIONAL TEST 7: Strict Multi-Tenant Merchant Isolation ====================

    @Test
    fun `functional 7 - merchant A cannot read, write, delete, or allocate invoices for merchant B`() {
        val server = MultiTenantSupabaseServer()
        val merchantA = TenantMerchant("MER-TENANT-A", "મર્ચન્ટ A સ્ટોર", "માલિક A", upiVpa = "storea@okaxis")
        val merchantB = TenantMerchant("MER-TENANT-B", "મર્ચન્ટ B સ્ટોર", "માલિક B", upiVpa = "storeb@okaxis")
        val ownerA = TenantUser("uid-tenant-a", "ownera@shopa.in", merchantA.merchantId, MerchantRole.OWNER)
        val ownerB = TenantUser("uid-tenant-b", "ownerb@shopb.in", merchantB.merchantId, MerchantRole.OWNER)
        server.addMerchant(merchantA)
        server.addMerchant(merchantB)
        server.addUser(ownerA)
        server.addUser(ownerB)

        // 1. Merchant A creates sensitive data & syncs to cloud
        val vmA = PosViewModel(app)
        attachServer(vmA, server)
        signIn(vmA, ownerA.email)
        val scopeA = vmA.uiState.value.activeMerchantScopeKey

        vmA.updateStoreTaxConfig(StoreTaxConfig(isGstEnabled = true, defaultGstPercent = 18.0, invoicePrefix = "MERA", nextInvoiceNumber = 1))
        vmA.addCustomItemToCatalogList(
            nameGu = "માલિક A સીક્રેટ ચોખા",
            category = merchantA.shopCategory,
            sellPrice = 999.0,
            alsoAddToInventory = true,
            gstPercent = 18.0,
            hsnCode = "1006"
        )
        vmA.saveDirectoryContact(name = "ગ્રાહક A પ્રાઇવેટ", phone = "9000000001", saveAsCustomer = true, saveAsSupplier = false)
        waitUntil { runBlocking(Dispatchers.IO) { vmA.repository.getProductList() }.isNotEmpty() }
        vmA.updateQuickCollectText("999")
        vmA.simulatePaymentSuccess("UPI", "ગ્રાહક A પ્રાઇવેટ")

        waitUntil {
            runBlocking(Dispatchers.IO) { vmA.repository.getScopeSyncStatus(scopeA) }.allSynced &&
                server.rowsForMerchant("products", merchantA.merchantId).isNotEmpty() &&
                server.rowsForMerchant("customers", merchantA.merchantId).isNotEmpty() &&
                server.rowsForMerchant("transactions", merchantA.merchantId).isNotEmpty() &&
                server.rowsForMerchant("merchant_custom_catalog_items", merchantA.merchantId).isNotEmpty() &&
                server.rowsForMerchant("transaction_tax_records", merchantA.merchantId).isNotEmpty()
        }

        // Logout Merchant A on the SAME device to also verify zero local leakage
        vmA.logout()
        waitUntil { !vmA.uiState.value.isLoggingOut && vmA.uiState.value.currentScreen == AppScreen.AUTH_REGISTRATION }

        // 2. Merchant B logs in on the SAME device and creates own distinct data
        signIn(vmA, ownerB.email)
        val scopeB = vmA.uiState.value.activeMerchantScopeKey
        assertFalse("Merchant B must have a distinct scope key from Merchant A", scopeA == scopeB)

        // Verify Merchant B sees ZERO data from Merchant A (neither local nor cloud!)
        val bProducts = runBlocking(Dispatchers.IO) { vmA.repository.getProductList() }
        val bCustomers = runBlocking(Dispatchers.IO) { vmA.repository.getCustomerList() }
        val bTransactions = runBlocking(Dispatchers.IO) { vmA.repository.getTransactionList() }
        assertTrue("Merchant B must see 0 products of Merchant A", bProducts.none { it.nameGu.contains("માલિક A") })
        assertTrue("Merchant B must see 0 customers of Merchant A", bCustomers.none { it.name.contains("ગ્રાહક A") })
        assertTrue("Merchant B must see 0 transactions of Merchant A", bTransactions.none { it.customerName.contains("ગ્રાહક A") })
        assertTrue("Merchant B must see 0 custom catalog items of Merchant A", vmA.uiState.value.customCatalogItems.none { it.nameGu.contains("માલિક A") })
        assertFalse("Merchant B must NOT receive Merchant A's tax prefix", vmA.uiState.value.storeTaxConfig.invoicePrefix == "MERA")
        assertTrue("Merchant B must see 0 tx tax records of Merchant A", vmA.uiState.value.txTaxRecords.values.none { it.invoiceNumber.startsWith("MERA-") })

        // 3. Direct Cross-Tenant Cloud Attacks using Merchant B's valid JWT targeting Merchant A
        val client = server.createClient()
        val jwtB = vmA.uiState.value.authSession!!.accessToken
        val jsonMedia = "application/json; charset=utf-8".toMediaType()

        // 3a. Cross-tenant GET on every table returns empty [] (RLS isolates rows)
        val tablesToProbe = listOf(
            "products", "customers", "transactions",
            "merchant_custom_catalog_items", "merchant_tax_configs",
            "product_tax_meta", "transaction_tax_records"
        )
        for (tbl in tablesToProbe) {
            val getReq = Request.Builder()
                .url("https://demo-pos.supabase.co/rest/v1/$tbl?merchant_id=eq.${merchantA.merchantId}&select=*")
                .addHeader("Authorization", "Bearer $jwtB")
                .addHeader("apikey", "test-anon-key")
                .get()
                .build()
            client.newCall(getReq).execute().use { res ->
                assertEquals(200, res.code)
                val arr = JSONArray(res.body?.string().orEmpty())
                assertEquals("Cross-tenant SELECT on $tbl must return 0 rows for Merchant B", 0, arr.length())
            }
        }

        // 3b. Cross-tenant UPSERT targeting Merchant A's tax config -> HTTP 403
        val spoofPayload = JSONArray().put(
            JSONObject().put("merchant_id", merchantA.merchantId).put("invoice_prefix", "HACKED")
        )
        val postReq = Request.Builder()
            .url("https://demo-pos.supabase.co/rest/v1/merchant_tax_configs?on_conflict=merchant_id")
            .addHeader("Authorization", "Bearer $jwtB")
            .addHeader("apikey", "test-anon-key")
            .post(spoofPayload.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(postReq).execute().use { res ->
            assertEquals("Cross-tenant UPSERT must be rejected with HTTP 403", 403, res.code)
        }
        assertEquals(
            "Merchant A's tax config must remain untouched after cross-tenant write attempt",
            "MERA",
            server.rowsForMerchant("merchant_tax_configs", merchantA.merchantId).first().optString("invoice_prefix")
        )

        // 3c. Cross-tenant DELETE targeting Merchant A's custom catalog -> HTTP 403
        val merchantACatItemId = server.rowsForMerchant("merchant_custom_catalog_items", merchantA.merchantId).first().optString("item_id")
        val delReq = Request.Builder()
            .url("https://demo-pos.supabase.co/rest/v1/merchant_custom_catalog_items?merchant_id=eq.${merchantA.merchantId}&item_id=eq.$merchantACatItemId")
            .addHeader("Authorization", "Bearer $jwtB")
            .addHeader("apikey", "test-anon-key")
            .delete()
            .build()
        client.newCall(delReq).execute().use { res ->
            assertEquals("Cross-tenant DELETE must be rejected with HTTP 403", 403, res.code)
        }
        assertEquals(
            "Merchant A's custom catalog item must remain intact after cross-tenant delete attempt",
            1,
            server.rowsForMerchant("merchant_custom_catalog_items", merchantA.merchantId).size
        )

        // 3d. Cross-tenant RPC reserve_next_invoice_number targeting Merchant A -> Failure
        val crossTenantRpc = runBlocking {
            vmA.supabaseSyncManager.reserveNextInvoiceNumber(merchantA.merchantId, "HACK")
        }
        assertTrue("Cross-tenant invoice RPC must fail", crossTenantRpc.isFailure)
        assertEquals(
            "Merchant A's invoice counter must not advance from Merchant B's RPC call",
            2,
            server.rowsForMerchant("merchant_tax_configs", merchantA.merchantId).first().optInt("next_invoice_number")
        )
        assertNull(
            "Merchant B must not have any Merchant A record in txTaxRecords",
            vmA.uiState.value.txTaxRecords.values.firstOrNull { it.invoiceNumber == "MERA-1" }
        )

        vmA.supabaseSyncManager.stopRealtimeSync()
    }
}
