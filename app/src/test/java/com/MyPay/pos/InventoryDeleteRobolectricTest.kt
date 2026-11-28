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
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.ProductTaxMeta
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.security.RbacPolicy
import com.MyPay.pos.ui.components.AppOverlayHostLayer
import com.MyPay.pos.ui.components.AppOverlayHostState
import com.MyPay.pos.ui.components.LocalAppOverlayHost
import com.MyPay.pos.ui.localization.AppLocalization
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.screens.InventoryScreen
import com.MyPay.pos.ui.theme.MyApplicationTheme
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.Base64
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h915dp")
class InventoryDeleteRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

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

    private data class TestAccount(
        val uid: String,
        val email: String,
        val merchantId: String,
        val role: MerchantRole,
        val permissions: Map<String, Boolean> = emptyMap()
    )

    private class FakeDeleteSupabaseBackend(
        val merchantId: String = "MER-DEL-01",
        val shopCategory: String = "કરિયાણું / પ્રોવિઝન"
    ) {
        val isOnline = AtomicBoolean(true)
        val accountsByEmail = ConcurrentHashMap<String, TestAccount>()
        val accountsByUid = ConcurrentHashMap<String, TestAccount>()
        val cloudProducts = ConcurrentHashMap<Long, JSONObject>()
        val cloudCustomCatalog = ConcurrentHashMap<String, JSONObject>()
        val cloudTaxMeta = ConcurrentHashMap<String, JSONObject>()
        val deletedProductLocalIds = Collections.synchronizedList(mutableListOf<Long>())
        val deletedCustomCatalogIds = Collections.synchronizedList(mutableListOf<String>())

        fun register(account: TestAccount) {
            accountsByEmail[account.email.lowercase()] = account
            accountsByUid[account.uid] = account
        }

        private fun buildJwt(account: TestAccount): String {
            val header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
            val exp = (System.currentTimeMillis() / 1000L) + 3600L
            val payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(
                    """{"sub":"${account.uid}","email":"${account.email}","aal":"aal1","exp":$exp,"role":"authenticated"}"""
                        .toByteArray()
                )
            return "$header.$payload.sig"
        }

        private fun authenticate(req: okhttp3.Request): TestAccount? {
            val auth = req.header("Authorization").orEmpty()
            if (!auth.startsWith("Bearer ")) return null
            val parts = auth.removePrefix("Bearer ").split(".")
            if (parts.size < 2) return null
            val payloadJson = String(Base64.getUrlDecoder().decode(parts[1]))
            val uid = JSONObject(payloadJson).optString("sub", "")
            return accountsByUid[uid]
        }

        private fun resp(req: okhttp3.Request, code: Int, body: String): Response {
            return Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code in 200..299) "OK" else "ERR")
                .body(body.toResponseBody())
                .build()
        }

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

                    if (path.endsWith("/auth/v1/token")) {
                        val json = JSONObject(bodyStr.ifBlank { "{}" })
                        val email = json.optString("email", "").lowercase()
                        val account = accountsByEmail[email]
                            ?: return@Interceptor resp(req, 400, """{"error":"invalid_grant"}""")
                        val jwt = buildJwt(account)
                        return@Interceptor resp(
                            req,
                            200,
                            """{"access_token":"$jwt","refresh_token":"ref-${account.uid}","expires_in":3600,"user":{"id":"${account.uid}","email":"${account.email}"}}"""
                        )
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
                                put("full_name", caller.role.name)
                                put("is_active", true)
                            }
                        )
                        return@Interceptor resp(req, 200, arr.toString())
                    }

                    if (path.endsWith("/rest/v1/merchants")) {
                        val arr = JSONArray().put(
                            JSONObject().apply {
                                put("merchant_id", merchantId)
                                put("owner_auth_user_id", accountsByUid.values.firstOrNull { it.role == MerchantRole.OWNER }?.uid ?: caller.uid)
                                put("store_name", "શ્રી ગણેશ કિરાણા")
                                put("owner_name", "રમેશભાઈ")
                                put("mobile_number", "9876543210")
                                put("email", caller.email)
                                put("upi_vpa", "ganesh@okaxis")
                                put("category", shopCategory)
                                put("shop_address", "અમદાવાદ")
                            }
                        )
                        return@Interceptor resp(req, 200, arr.toString())
                    }

                    if (path.endsWith("/rest/v1/products")) {
                        return@Interceptor when (method) {
                            "GET" -> {
                                val arr = JSONArray()
                                cloudProducts.values.forEach { arr.put(it) }
                                resp(req, 200, arr.toString())
                            }
                            "POST" -> {
                                val arr = if (bodyStr.trim().startsWith("[")) JSONArray(bodyStr) else JSONArray().put(JSONObject(bodyStr))
                                for (i in 0 until arr.length()) {
                                    val row = arr.getJSONObject(i)
                                    val localId = row.optLong("local_id", 0L)
                                    if (localId > 0L) cloudProducts[localId] = row
                                }
                                resp(req, 201, "[]")
                            }
                            "DELETE" -> {
                                val localId = req.url.queryParameter("local_id")?.removePrefix("eq.")?.toLongOrNull()
                                if (localId != null) {
                                    cloudProducts.remove(localId)
                                    deletedProductLocalIds.add(localId)
                                }
                                resp(req, 204, "")
                            }
                            else -> resp(req, 200, "[]")
                        }
                    }

                    if (path.endsWith("/rest/v1/merchant_custom_catalog_items")) {
                        return@Interceptor when (method) {
                            "GET" -> {
                                val arr = JSONArray()
                                cloudCustomCatalog.values.forEach { arr.put(it) }
                                resp(req, 200, arr.toString())
                            }
                            "POST" -> {
                                val arr = if (bodyStr.trim().startsWith("[")) JSONArray(bodyStr) else JSONArray().put(JSONObject(bodyStr))
                                for (i in 0 until arr.length()) {
                                    val row = arr.getJSONObject(i)
                                    val itemId = row.optString("item_id", "")
                                    if (itemId.isNotBlank()) cloudCustomCatalog[itemId] = row
                                }
                                resp(req, 201, "[]")
                            }
                            "DELETE" -> {
                                val itemId = req.url.queryParameter("item_id")?.removePrefix("eq.").orEmpty()
                                if (itemId.isNotBlank()) {
                                    cloudCustomCatalog.remove(itemId)
                                    deletedCustomCatalogIds.add(itemId)
                                }
                                resp(req, 204, "")
                            }
                            else -> resp(req, 200, "[]")
                        }
                    }

                    if (path.endsWith("/rest/v1/product_tax_meta")) {
                        return@Interceptor when (method) {
                            "GET" -> {
                                val arr = JSONArray()
                                cloudTaxMeta.values.forEach { arr.put(it) }
                                resp(req, 200, arr.toString())
                            }
                            "POST" -> {
                                val arr = if (bodyStr.trim().startsWith("[")) JSONArray(bodyStr) else JSONArray().put(JSONObject(bodyStr))
                                for (i in 0 until arr.length()) {
                                    val row = arr.getJSONObject(i)
                                    val key = row.optString("item_key", "")
                                    if (key.isNotBlank()) cloudTaxMeta[key] = row
                                }
                                resp(req, 201, "[]")
                            }
                            "DELETE" -> {
                                val key = req.url.queryParameter("item_key")?.removePrefix("eq.").orEmpty()
                                if (key.isNotBlank()) cloudTaxMeta.remove(key)
                                resp(req, 204, "")
                            }
                            else -> resp(req, 200, "[]")
                        }
                    }

                    if (method == "GET") resp(req, 200, "[]") else resp(req, 201, "[]")
                })
                .build()
        }
    }

    private fun attachBackend(vm: PosViewModel, backend: FakeDeleteSupabaseBackend) {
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
            refreshTokenAction = { null },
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
        Thread.sleep(100)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun currentProducts(vm: PosViewModel): List<ProductItem> =
        runBlocking(Dispatchers.IO) { vm.repository.getProductList() }

    private fun currentTransactions(vm: PosViewModel) =
        runBlocking(Dispatchers.IO) { vm.repository.getTransactionList() }

    @Test
    fun `removing inventory item via confirmation dialog cleans cart and tax meta while preserving past bills`() {
        val backend = FakeDeleteSupabaseBackend()
        val owner = TestAccount("uid-owner-del1", "owner1@shop.in", backend.merchantId, MerchantRole.OWNER)
        backend.register(owner)

        val vm = PosViewModel(app)
        attachBackend(vm, backend)
        signInAndWait(vm, owner.email)

        // 1. Add inventory item with GST tax metadata
        val initialProduct = ProductItem(
            nameGu = "બાસમતી ચોખા",
            nameEn = "Basmati Rice",
            category = backend.shopCategory,
            sellPrice = 120.0,
            costPrice = 95.0,
            stock = 12.5,
            unit = "કિલો (Kg)",
            minStockAlert = 2.0,
            gstPercent = 5.0,
            hsnCode = "1006"
        )
        vm.addNewProduct(
            product = initialProduct,
            taxMeta = ProductTaxMeta(
                itemKey = ProductTaxMeta.buildNameKey(initialProduct.nameGu, initialProduct.category),
                gstPercent = 5.0,
                hsnCode = "1006",
                primaryUnit = "કિલો (Kg)"
            )
        )
        waitUntil { currentProducts(vm).any { it.nameEn == "Basmati Rice" } }
        val savedProduct = currentProducts(vm).first { it.nameEn == "Basmati Rice" }

        // 2. Complete a past sale so there is a real TransactionRecord referencing this item
        vm.addToCart(savedProduct, 2.5)
        vm.simulatePaymentSuccess(paymentMode = "CASH", customerNameOverride = "મહેશભાઈ")
        waitUntil { currentTransactions(vm).isNotEmpty() }
        val txBeforeDelete = currentTransactions(vm)
        val txCountBeforeDelete = txBeforeDelete.size
        val pastTxAmount = txBeforeDelete.first().amount
        assertEquals(300.0, pastTxAmount, 0.01)

        // 3. Re-add item to active cart so cart cleanup on deletion is also verified
        waitUntil { currentProducts(vm).firstOrNull { it.id == savedProduct.id }?.stock == 10.0 }
        val updatedProduct = currentProducts(vm).first { it.id == savedProduct.id }
        vm.addToCart(updatedProduct, 1.5)
        assertTrue(
            "Product must be in active cart before deletion",
            vm.uiState.value.cartItems.containsKey(updatedProduct.id)
        )

        // 4. Render InventoryScreen and tap the item's Delete icon button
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
                        InventoryScreen(viewModel = vm, uiState = state)
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("delete_inventory_item_${updatedProduct.id}")
                .fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("delete_inventory_item_${updatedProduct.id}").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // 5. Verify confirmation dialog details and confirm removal
        composeRule.onNodeWithTag("confirm_delete_inventory_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Past bills, invoices, and ledger records will remain completely unaffected.").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_delete_inventory_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // 6. Verify Room + active cart + tax meta cleanup + confirmation message + past bill intact
        waitUntil { currentProducts(vm).none { it.id == updatedProduct.id } }

        val remainingProducts = currentProducts(vm)
        assertTrue("Deleted product must be removed from Room", remainingProducts.none { it.id == updatedProduct.id })
        assertFalse("Deleted product must be removed from active cart", vm.uiState.value.cartItems.containsKey(updatedProduct.id))
        assertTrue(
            "ProductTaxMeta for deleted product should be cleaned up",
            vm.uiState.value.productTaxMap.values.none { it.productId == updatedProduct.id }
        )
        assertNotNull("Success confirmation message should be emitted", vm.uiState.value.lastSuccessMessage)

        val txAfterDelete = currentTransactions(vm)
        assertEquals("Past transactions must remain completely unaffected", txCountBeforeDelete, txAfterDelete.size)
        assertEquals(pastTxAmount, txAfterDelete.first().amount, 0.01)

        vm.supabaseSyncManager.stopRealtimeSync()
    }

    @Test
    fun `edit inventory item dialog exposes remove item action and deletes on confirm`() {
        val backend = FakeDeleteSupabaseBackend()
        val owner = TestAccount("uid-owner-del2", "owner2@shop.in", backend.merchantId, MerchantRole.OWNER)
        backend.register(owner)

        val vm = PosViewModel(app)
        attachBackend(vm, backend)
        signInAndWait(vm, owner.email)

        vm.addNewProduct(
            ProductItem(
                nameGu = "તુવેર દાળ",
                nameEn = "Toor Dal",
                category = backend.shopCategory,
                sellPrice = 150.0,
                costPrice = 120.0,
                stock = 8.0,
                unit = "કિલો (Kg)"
            )
        )
        waitUntil { currentProducts(vm).any { it.nameEn == "Toor Dal" } }
        val product = currentProducts(vm).first { it.nameEn == "Toor Dal" }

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
                        InventoryScreen(viewModel = vm, uiState = state)
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("edit_inventory_item_${product.id}")
                .fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("edit_inventory_item_${product.id}").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_inventory_item_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("edit_dialog_delete_inventory_item_${product.id}").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_inventory_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_delete_inventory_button").performClick()
        composeRule.waitForIdle()

        waitUntil { currentProducts(vm).none { it.id == product.id } }
        assertTrue(currentProducts(vm).none { it.id == product.id })

        vm.supabaseSyncManager.stopRealtimeSync()
    }

    @Test
    fun `rbac prevents unauthorized staff from seeing delete button or deleting inventory items`() {
        val backend = FakeDeleteSupabaseBackend()
        val owner = TestAccount("uid-owner-rbac", "owner-rbac@shop.in", backend.merchantId, MerchantRole.OWNER)
        val staff = TestAccount(
            uid = "uid-staff-rbac",
            email = "staff-rbac@shop.in",
            merchantId = backend.merchantId,
            role = MerchantRole.STAFF,
            permissions = mapOf(
                RbacPolicy.PERM_PRODUCTS_CREATE to false,
                RbacPolicy.PERM_PRODUCTS_UPDATE to false,
                RbacPolicy.PERM_PRODUCTS_DELETE to false,
                RbacPolicy.PERM_STOCK_MANAGE to false
            )
        )
        backend.register(owner)
        backend.register(staff)

        // Seed product as owner on cloud first
        val ownerVm = PosViewModel(app)
        attachBackend(ownerVm, backend)
        signInAndWait(ownerVm, owner.email)
        ownerVm.addNewProduct(
            ProductItem(
                nameGu = "સીંગતેલ ૧ લિટર",
                nameEn = "Groundnut Oil 1L",
                category = backend.shopCategory,
                sellPrice = 210.0,
                costPrice = 185.0,
                stock = 15.0,
                unit = "લિટર (L)"
            )
        )
        waitUntil { backend.cloudProducts.isNotEmpty() }
        ownerVm.supabaseSyncManager.stopRealtimeSync()

        // Sign in as restricted staff on fresh device state
        clearLocalDeviceState()
        val staffVm = PosViewModel(app)
        attachBackend(staffVm, backend)
        signInAndWait(staffVm, staff.email)

        waitUntil { currentProducts(staffVm).any { it.nameEn == "Groundnut Oil 1L" } }
        val product = currentProducts(staffVm).first { it.nameEn == "Groundnut Oil 1L" }

        val enStrings = AppLocalization.forLanguage("en")
        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                val state by staffVm.uiState.collectAsState()
                CompositionLocalProvider(
                    LocalAppStrings provides enStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        InventoryScreen(viewModel = staffVm, uiState = state)
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("inventory_item_${product.id}")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // UI button must NOT exist for unauthorized staff
        composeRule.onNodeWithTag("delete_inventory_item_${product.id}").assertDoesNotExist()

        // Direct ViewModel call must also be blocked by RBAC
        staffVm.deleteInventoryItem(product)
        Thread.sleep(150)
        shadowOf(Looper.getMainLooper()).idle()

        val stillPresent = currentProducts(staffVm)
        assertTrue("Unauthorized staff must NOT be able to delete inventory items", stillPresent.any { it.id == product.id })

        staffVm.supabaseSyncManager.stopRealtimeSync()
    }

    @Test
    fun `offline inventory delete enqueues cloud DELETE, prevents pull resurrection, and flushes on reconnect`() {
        val backend = FakeDeleteSupabaseBackend()
        val owner = TestAccount("uid-owner-off", "owner-off@shop.in", backend.merchantId, MerchantRole.OWNER)
        backend.register(owner)

        val vm = PosViewModel(app)
        attachBackend(vm, backend)
        signInAndWait(vm, owner.email)

        // 1. Add custom catalog item + inventory item while online
        val (addedOk, _) = vm.addCustomItemToCatalogList(
            nameGu = "દેશી ગોળ",
            nameEn = "Desi Jaggery",
            category = backend.shopCategory,
            sellPrice = 95.0,
            costPrice = 72.0,
            unit = "કિલો (Kg)",
            defaultStock = 20.0,
            minStockAlert = 3.0,
            alsoAddToInventory = true
        )
        assertTrue("Custom item creation should succeed", addedOk)

        waitUntil {
            currentProducts(vm).any { it.nameEn == "Desi Jaggery" } &&
                backend.cloudProducts.isNotEmpty() &&
                backend.cloudCustomCatalog.isNotEmpty()
        }
        val product = currentProducts(vm).first { it.nameEn == "Desi Jaggery" }
        val scope = vm.repository.activeScopeKey.value
        assertTrue("Product should exist in cloud before offline delete", backend.cloudProducts.containsKey(product.id))

        // 2. Go OFFLINE and delete the inventory item
        backend.isOnline.set(false)
        vm.deleteInventoryItem(product)

        waitUntil {
            currentProducts(vm).none { it.id == product.id } &&
                runBlocking(Dispatchers.IO) { vm.repository.getPendingOfflineQueue(scope) }
                    .any { it.tableName == "products" && it.operationType == "DELETE" && it.localRecordId == product.id }
        }

        val queuedBeforeReconnect = runBlocking(Dispatchers.IO) { vm.repository.getPendingOfflineQueue(scope) }
        val productDeleteQueueItem = queuedBeforeReconnect.firstOrNull {
            it.tableName == "products" && it.operationType == "DELETE" && it.localRecordId == product.id
        }
        assertNotNull("Offline delete must enqueue a DELETE item for products", productDeleteQueueItem)
        assertTrue(
            "Product should still be in cloud until device reconnects",
            backend.cloudProducts.containsKey(product.id)
        )

        // 3. Simulate pullFromSupabase running while DELETE is still pending -> MUST NOT resurrect!
        runBlocking(Dispatchers.IO) {
            vm.repository.mergePulledProducts(
                pulled = listOf(product.copy(merchantScopeKey = scope)),
                scopeKey = scope
            )
        }
        val productsAfterPullWhilePending = currentProducts(vm)
        assertTrue(
            "Cloud pull must NOT resurrect a product with a pending offline DELETE",
            productsAfterPullWhilePending.none { it.id == product.id }
        )

        // 4. Reconnect and flush offline queue -> Supabase receives DELETE and queue empties
        backend.isOnline.set(true)
        runBlocking(Dispatchers.IO) {
            vm.supabaseSyncManager.flushOfflineQueue(
                currentAuthUid = owner.uid,
                activeMemberships = vm.uiState.value.memberships,
                targetScopeKey = scope
            )
        }

        val remainingQueue = runBlocking(Dispatchers.IO) { vm.repository.getPendingOfflineQueue(scope) }
        assertTrue("Offline queue must be empty after reconnect flush", remainingQueue.isEmpty())
        assertTrue(
            "Cloud backend must have received DELETE for product local_id",
            backend.deletedProductLocalIds.contains(product.id)
        )
        assertFalse(
            "Cloud products table must no longer contain the deleted product",
            backend.cloudProducts.containsKey(product.id)
        )
        val linkedCatalogId = product.catalogItemId.orEmpty()
        if (linkedCatalogId.isNotBlank()) {
            assertFalse(
                "Linked custom catalog row should also be cleaned up in cloud",
                backend.cloudCustomCatalog.containsKey(linkedCatalogId)
            )
        }

        vm.supabaseSyncManager.stopRealtimeSync()
    }
}
