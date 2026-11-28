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
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.bulkimport.SpreadsheetCodec
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.PlatformAdminStatus
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.ShopCatalogItem
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.security.PlatformAdminRole
import com.MyPay.pos.ui.components.AppOverlayHostLayer
import com.MyPay.pos.ui.components.AppOverlayHostState
import com.MyPay.pos.ui.components.LocalAppOverlayHost
import com.MyPay.pos.ui.components.MultiPackVariantCatalog
import com.MyPay.pos.ui.components.PosBuyModal
import com.MyPay.pos.ui.components.RichAddItemDialog
import com.MyPay.pos.ui.localization.AppLocalization
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.screens.InventoryScreen
import com.MyPay.pos.ui.screens.ShopItemListScreen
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.util.Base64
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h915dp")
class MultiBrandMultiPackRobolectricTest {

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

    private data class TestUser(
        val uid: String,
        val email: String,
        val merchantId: String,
        val shopCategory: String,
        val isSuperAdmin: Boolean = false
    )

    private class FakeMultiPackSupabaseBackend {
        val usersByEmail = ConcurrentHashMap<String, TestUser>()
        val usersByUid = ConcurrentHashMap<String, TestUser>()
        val cloudProducts = ConcurrentHashMap<String, MutableList<JSONObject>>()
        val cloudCustomCatalog = ConcurrentHashMap<String, MutableList<JSONObject>>()
        val cloudGlobalCatalog = ConcurrentHashMap<String, JSONObject>()
        val globalCatalogPostCount = AtomicInteger(0)

        fun register(user: TestUser) {
            usersByEmail[user.email.lowercase()] = user
            usersByUid[user.uid] = user
        }

        private fun buildJwt(user: TestUser): String {
            val header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
            val exp = (System.currentTimeMillis() / 1000L) + 3600L
            val aal = if (user.isSuperAdmin) "aal2" else "aal1"
            val payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(
                    """{"sub":"${user.uid}","email":"${user.email}","aal":"$aal","exp":$exp,"role":"authenticated"}"""
                        .toByteArray()
                )
            return "$header.$payload.sig"
        }

        private fun authenticate(req: okhttp3.Request): TestUser? {
            val auth = req.header("Authorization").orEmpty()
            if (!auth.startsWith("Bearer ")) return null
            val parts = auth.removePrefix("Bearer ").split(".")
            if (parts.size < 2) return null
            val payloadJson = String(Base64.getUrlDecoder().decode(parts[1]))
            val uid = JSONObject(payloadJson).optString("sub", "")
            return usersByUid[uid]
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

                    if (path.endsWith("/auth/v1/user")) {
                        val caller = authenticate(req) ?: return@Interceptor resp(req, 401, """{"message":"Unauthorized"}""")
                        return@Interceptor resp(req, 200, """{"id":"${caller.uid}","email":"${caller.email}"}""")
                    }

                    val caller = authenticate(req)
                        ?: return@Interceptor resp(req, 401, """{"message":"Unauthorized"}""")

                    if (path.endsWith("/rpc/resolve_my_platform_admin")) {
                        return@Interceptor if (caller.isSuperAdmin) {
                            resp(req, 200, """{"is_platform_admin":true,"role":"SUPER_ADMIN","aal":"aal2"}""")
                        } else {
                            resp(req, 200, """{"is_platform_admin":false,"role":"NONE","aal":"aal1"}""")
                        }
                    }

                    if (path.endsWith("/rest/v1/merchant_users")) {
                        val arr = JSONArray().put(
                            JSONObject().apply {
                                put("merchant_id", caller.merchantId)
                                put("auth_user_id", caller.uid)
                                put("role", MerchantRole.OWNER.name)
                                put("permissions", JSONObject().put("all", true))
                                put("full_name", "Owner")
                                put("is_active", true)
                            }
                        )
                        return@Interceptor resp(req, 200, arr.toString())
                    }

                    if (path.endsWith("/rest/v1/merchants")) {
                        val arr = JSONArray().put(
                            JSONObject().apply {
                                put("merchant_id", caller.merchantId)
                                put("owner_auth_user_id", caller.uid)
                                put("store_name", "શ્રી ગણેશ કિરાણા")
                                put("owner_name", "મહેશભાઈ")
                                put("mobile_number", "9876543210")
                                put("email", caller.email)
                                put("upi_vpa", "ganesh@okaxis")
                                put("category", caller.shopCategory)
                                put("shop_address", "રાજકોટ")
                            }
                        )
                        return@Interceptor resp(req, 200, arr.toString())
                    }

                    if (path.endsWith("/rest/v1/products")) {
                        return@Interceptor when (method) {
                            "GET" -> {
                                val arr = JSONArray()
                                cloudProducts[caller.merchantId].orEmpty().forEach { arr.put(it) }
                                resp(req, 200, arr.toString())
                            }
                            "POST" -> {
                                val arr = if (bodyStr.trim().startsWith("[")) JSONArray(bodyStr) else JSONArray().put(JSONObject(bodyStr))
                                val list = cloudProducts.computeIfAbsent(caller.merchantId) { Collections.synchronizedList(mutableListOf()) }
                                for (i in 0 until arr.length()) list.add(arr.getJSONObject(i))
                                resp(req, 201, "[]")
                            }
                            else -> resp(req, 200, "[]")
                        }
                    }

                    if (path.endsWith("/rest/v1/merchant_custom_catalog_items")) {
                        return@Interceptor when (method) {
                            "GET" -> {
                                val arr = JSONArray()
                                cloudCustomCatalog[caller.merchantId].orEmpty().forEach { arr.put(it) }
                                resp(req, 200, arr.toString())
                            }
                            "POST" -> {
                                val arr = if (bodyStr.trim().startsWith("[")) JSONArray(bodyStr) else JSONArray().put(JSONObject(bodyStr))
                                val list = cloudCustomCatalog.computeIfAbsent(caller.merchantId) { Collections.synchronizedList(mutableListOf()) }
                                for (i in 0 until arr.length()) list.add(arr.getJSONObject(i))
                                resp(req, 201, "[]")
                            }
                            else -> resp(req, 200, "[]")
                        }
                    }

                    if (path.endsWith("/rest/v1/global_shop_catalog_items")) {
                        return@Interceptor when (method) {
                            "GET" -> {
                                val shopTypeFilter = req.url.queryParameter("shop_type")?.removePrefix("eq.")
                                val arr = JSONArray()
                                cloudGlobalCatalog.values.forEach { row ->
                                    if (shopTypeFilter.isNullOrBlank() || row.optString("shop_type") == shopTypeFilter) {
                                        arr.put(row)
                                    }
                                }
                                resp(req, 200, arr.toString())
                            }
                            "POST" -> {
                                if (!caller.isSuperAdmin) {
                                    return@Interceptor resp(req, 403, """{"message":"Forbidden"}""")
                                }
                                globalCatalogPostCount.incrementAndGet()
                                val arr = if (bodyStr.trim().startsWith("[")) JSONArray(bodyStr) else JSONArray().put(JSONObject(bodyStr))
                                for (i in 0 until arr.length()) {
                                    val row = arr.getJSONObject(i)
                                    val key = "${row.optString("shop_type")}|${row.optString("item_id")}"
                                    cloudGlobalCatalog[key] = row
                                }
                                resp(req, 201, "[]")
                            }
                            else -> resp(req, 200, "[]")
                        }
                    }

                    if (method == "GET") resp(req, 200, "[]") else resp(req, 201, "[]")
                })
                .build()
        }
    }

    private fun attachBackend(vm: PosViewModel, backend: FakeMultiPackSupabaseBackend) {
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
            onGlobalShopCatalogItemsPulled = { pulled -> vm.handlePulledGlobalShopCatalogItems(pulled) },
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

    @Test
    fun `SpreadsheetCodec expands comma-separated pack sizes and Brands directive across CSV and XLSX without affecting plain rows`() {
        val csv = """
            Category Name,Item Name,Item Code / SKU,Barcode,HSN Code,GST Rate,Primary Unit,Secondary Unit,Purchase Price,Selling Price,Opening Stock,Minimum Stock,Description
            તેલ,સીંગતેલ,OIL-1,8901234567890,1508,5,"1L, 5L, 15kg",ml,150,180,10,2,"Brands: Tirupati, Gulab, Fortune; Pure groundnut oil"
            કરિયાણું,ખાંડ 1kg,SUG-1,8901001001001,1701,5,kg,g,38,44,50,10,Refined crystal sugar
        """.trimIndent()

        val expandedFromCsv = SpreadsheetCodec.parseCsvText(csv)
        // 3 brands x 3 sizes = 9 oil variants + 1 plain sugar row = 10 total rows
        assertEquals(10, expandedFromCsv.size)

        val oilNames = expandedFromCsv.take(9).map { it.itemName }
        assertTrue(oilNames.contains("Tirupati સીંગતેલ 1L"))
        assertTrue(oilNames.contains("Gulab સીંગતેલ 5L"))
        assertTrue(oilNames.contains("Fortune સીંગતેલ 15kg"))

        val fortune15kg = expandedFromCsv.first { it.itemName == "Fortune સીંગતેલ 15kg" }
        assertEquals("2700", fortune15kg.sellingPriceRaw) // 180 * 15
        assertEquals("2250", fortune15kg.purchasePriceRaw) // 150 * 15
        assertEquals("kg", fortune15kg.primaryUnit)
        assertFalse("Brands directive should be stripped cleanly", fortune15kg.description.contains("Brands:"))

        val plainSugar = expandedFromCsv.last()
        assertEquals("ખાંડ 1kg", plainSugar.itemName)
        assertEquals("44", plainSugar.sellingPriceRaw)
        assertEquals("8901001001001", plainSugar.barcode)

        // Verify XLSX round-trip produces identical expansion
        val xlsxBytes = SpreadsheetCodec.generateXlsxBytes(
            listOf(
                listOf("તેલ", "સીંગતેલ", "OIL-1", "", "1508", "5", "1L, 5L", "ml", "150", "180", "10", "2", "Brands: Tirupati, Gulab")
            )
        )
        val expandedFromXlsx = SpreadsheetCodec.parseXlsx(ByteArrayInputStream(xlsxBytes))
        assertEquals(4, expandedFromXlsx.size)
        assertEquals(
            listOf("Tirupati સીંગતેલ 1L", "Tirupati સીંગતેલ 5L", "Gulab સીંગતેલ 1L", "Gulab સીંગતેલ 5L"),
            expandedFromXlsx.map { it.itemName }
        )

        // Verify duplicate prefix prevention in single-item name formatter
        assertEquals("Tirupati સીંગતેલ", MultiPackVariantCatalog.formatBrandedItemName("Tirupati", "સીંગતેલ"))
        assertEquals("Tirupati સીંગતેલ", MultiPackVariantCatalog.formatBrandedItemName("Tirupati", "Tirupati સીંગતેલ"))
    }

    @Test
    fun `merchant Multi-Brand Multi-Pack creation saves strictly to merchant scope and leaves global catalog completely untouched`() {
        val backend = FakeMultiPackSupabaseBackend()
        val groceryCat = "કરિયાણું / પ્રોવિઝન"
        val merchantA = TestUser("uid-mer-a", "merchanta@shop.in", "MER-A-01", groceryCat, isSuperAdmin = false)
        backend.register(merchantA)

        val vm = PosViewModel(app)
        attachBackend(vm, backend)
        signInAndWait(vm, merchantA.email)

        val globalCountBefore = vm.uiState.value.globalShopCatalogItems.size
        val guStrings = AppLocalization.forLanguage("gu")

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                CompositionLocalProvider(
                    LocalAppStrings provides guStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        RichAddItemDialog(
                            registeredShopCategory = groceryCat,
                            categories = listOf(groceryCat, "તેલ"),
                            initialCategory = groceryCat,
                            initialUnit = "લિટર (ltr)",
                            showAlsoAddToInventoryToggle = true,
                            initialAlsoAddToInventory = true,
                            onDismiss = {},
                            onSaveMultiple = { batch ->
                                vm.addMerchantBatchProductsAndCatalogItems(
                                    items = batch,
                                    saveToCustomCatalog = true
                                )
                            },
                            onSave = { true to it.nameGu }
                        )
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }

        // Enter base item name and enable Multi-Brand & Multi-Pack toggle
        composeRule.onNodeWithTag("add_item_name_input").performTextInput("સીંગતેલ")
        composeRule.onNodeWithTag("add_item_multipack_switch").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Multi-select Tirupati & Gulab + 1L pack size
        composeRule.onNodeWithTag("multipack_brand_chip_Tirupati").performScrollTo().performClick()
        composeRule.onNodeWithTag("multipack_brand_chip_Gulab").performScrollTo().performClick()
        composeRule.onNodeWithTag("multipack_unit_family_Litre").performScrollTo().performClick()
        composeRule.onNodeWithTag("multipack_size_chip_1L").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Set company-wise individual selling prices (Tirupati = 195, Gulab = 185)
        composeRule.onNodeWithTag("multipack_variant_sell_0").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("multipack_variant_sell_0").performTextInput("195")
        composeRule.onNodeWithTag("multipack_variant_sell_1").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("multipack_variant_sell_1").performTextInput("185")
        composeRule.waitForIdle()

        // Verify dynamic save button text reflects 2 items and click Save
        composeRule.onNodeWithTag("add_item_save_button")
            .assertIsDisplayed()
            .assertTextContains("2 આઇટમ્સ એકસાથે સેવ કરો (Save 2 Items)", substring = true)
            .performClick()
        composeRule.waitForIdle()

        // Verify both variants saved strictly into Merchant A's products + customCatalogItems
        waitUntil { currentProducts(vm).size >= 2 }
        val savedProducts = currentProducts(vm)
        val tirupati = savedProducts.firstOrNull { it.nameGu == "Tirupati સીંગતેલ 1L" }
        val gulab = savedProducts.firstOrNull { it.nameGu == "Gulab સીંગતેલ 1L" }
        assertTrue("Tirupati variant must exist in Merchant A's inventory", tirupati != null)
        assertTrue("Gulab variant must exist in Merchant A's inventory", gulab != null)
        assertEquals(195.0, tirupati!!.sellPrice, 0.01)
        assertEquals(185.0, gulab!!.sellPrice, 0.01)

        assertTrue(
            "Tirupati variant must exist in Merchant A's customCatalogItems",
            vm.uiState.value.customCatalogItems.any { it.nameGu == "Tirupati સીંગતેલ 1L" }
        )
        assertTrue(
            "Gulab variant must exist in Merchant A's customCatalogItems",
            vm.uiState.value.customCatalogItems.any { it.nameGu == "Gulab સીંગતેલ 1L" }
        )

        // STRICT ISOLATION CHECK: Global catalog must be 100% untouched & zero cloud posts to global table
        assertEquals(globalCountBefore, vm.uiState.value.globalShopCatalogItems.size)
        assertEquals(0, backend.globalCatalogPostCount.get())
        assertTrue(backend.cloudGlobalCatalog.isEmpty())

        // Direct call to Superadmin global batch method by Merchant must be blocked
        vm.addGlobalShopCatalogItemsBatch(
            shopType = groceryCat,
            items = listOf(
                ShopCatalogItem(
                    id = "unauthorized_1",
                    nameGu = "Unauthorized Global Item",
                    nameEn = "Unauthorized Global Item",
                    category = groceryCat,
                    sellPrice = 100.0,
                    costPrice = 80.0,
                    unit = "kg"
                )
            )
        )
        Thread.sleep(150)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, backend.globalCatalogPostCount.get())
        assertTrue(backend.cloudGlobalCatalog.isEmpty())

        vm.supabaseSyncManager.stopRealtimeSync()
    }

    @Test
    fun `superadmin Multi-Brand Multi-Pack update populates global_shop_catalog_items and syncs only to matching shop-type merchants`() {
        val backend = FakeMultiPackSupabaseBackend()
        val groceryCat = "કરિયાણું / પ્રોવિઝન"
        val medicalCat = "મેડિકલ / ફાર્મસી"

        val superAdmin = TestUser("uid-sa-1", "admin@mypay.in", "MER-SA", groceryCat, isSuperAdmin = true)
        val groceryMerchant = TestUser("uid-mer-groc", "kirana@shop.in", "MER-GROC-1", groceryCat, isSuperAdmin = false)
        val medicalMerchant = TestUser("uid-mer-med", "pharma@shop.in", "MER-MED-1", medicalCat, isSuperAdmin = false)
        backend.register(superAdmin)
        backend.register(groceryMerchant)
        backend.register(medicalMerchant)

        // 1. Superadmin uploads 3 Multi-Brand & Multi-Pack variants for Grocery Shop Type
        val adminVm = PosViewModel(app)
        attachBackend(adminVm, backend)
        signInAndWait(adminVm, superAdmin.email)
        // Ensure verified AAL2 Superadmin session state
        val uiStateField = PosViewModel::class.java.getDeclaredField("_uiState")
        uiStateField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val stateFlow = uiStateField.get(adminVm) as kotlinx.coroutines.flow.MutableStateFlow<com.MyPay.pos.ui.viewmodel.PosUiState>
        stateFlow.value = stateFlow.value.copy(
            isAdminLoggedIn = true,
            platformAdminStatus = PlatformAdminStatus(
                isPlatformAdmin = true,
                role = PlatformAdminRole.SUPER_ADMIN,
                isAal2 = true,
                aal = "aal2"
            )
        )

        val globalVariants = listOf(
            ShopCatalogItem(
                id = "glb_tirupati_1l",
                nameGu = "Tirupati સીંગતેલ 1L",
                nameEn = "Tirupati Groundnut Oil 1L",
                category = "તેલ",
                sellPrice = 195.0,
                costPrice = 175.0,
                unit = "લિટર (ltr)",
                gstPercent = 5.0,
                hsnCode = "1508",
                barcode = "8901111000001",
                shopType = groceryCat
            ),
            ShopCatalogItem(
                id = "glb_gulab_1l",
                nameGu = "Gulab સીંગતેલ 1L",
                nameEn = "Gulab Groundnut Oil 1L",
                category = "તેલ",
                sellPrice = 188.0,
                costPrice = 168.0,
                unit = "લિટર (ltr)",
                gstPercent = 5.0,
                hsnCode = "1508",
                barcode = "8901111000002",
                shopType = groceryCat
            ),
            ShopCatalogItem(
                id = "glb_fortune_15kg",
                nameGu = "Fortune સીંગતેલ 15kg",
                nameEn = "Fortune Groundnut Oil 15kg",
                category = "તેલ",
                sellPrice = 2750.0,
                costPrice = 2500.0,
                unit = "કિલો (kg)",
                gstPercent = 5.0,
                hsnCode = "1508",
                barcode = "8901111000003",
                shopType = groceryCat
            )
        )
        adminVm.addGlobalShopCatalogItemsBatch(groceryCat, globalVariants)
        waitUntil { backend.cloudGlobalCatalog.size == 3 && adminVm.uiState.value.globalShopCatalogItems.size == 3 }
        assertEquals(3, backend.cloudGlobalCatalog.size)
        assertTrue(adminVm.uiState.value.globalShopCatalogItems.any { it.nameGu == "Tirupati સીંગતેલ 1L" && it.sellPrice == 195.0 })
        assertTrue(adminVm.uiState.value.globalShopCatalogItems.any { it.nameGu == "Fortune સીંગતેલ 15kg" && it.sellPrice == 2750.0 })
        adminVm.supabaseSyncManager.stopRealtimeSync()

        // 2. Matching Grocery Merchant syncs and automatically receives all 3 global variants
        clearLocalDeviceState()
        val groceryVm = PosViewModel(app)
        attachBackend(groceryVm, backend)
        signInAndWait(groceryVm, groceryMerchant.email)
        runBlocking(Dispatchers.IO) {
            groceryVm.supabaseSyncManager.pullGlobalShopCatalogItems(groceryCat)
        }
        waitUntil { groceryVm.uiState.value.globalShopCatalogItems.size == 3 }

        val groceryCatalog = groceryVm.getShopScopedCatalogItems()
        assertTrue("Grocery merchant must receive Tirupati 1L global variant", groceryCatalog.any { it.nameGu == "Tirupati સીંગતેલ 1L" })
        assertTrue("Grocery merchant must receive Gulab 1L global variant", groceryCatalog.any { it.nameGu == "Gulab સીંગતેલ 1L" })
        assertTrue("Grocery merchant must receive Fortune 15kg global variant", groceryCatalog.any { it.nameGu == "Fortune સીંગતેલ 15kg" })
        groceryVm.supabaseSyncManager.stopRealtimeSync()

        // 3. Non-matching Medical Merchant does NOT receive Grocery global items
        clearLocalDeviceState()
        val medicalVm = PosViewModel(app)
        attachBackend(medicalVm, backend)
        signInAndWait(medicalVm, medicalMerchant.email)
        runBlocking(Dispatchers.IO) {
            medicalVm.supabaseSyncManager.pullGlobalShopCatalogItems(medicalCat)
        }
        Thread.sleep(150)
        shadowOf(Looper.getMainLooper()).idle()

        val medicalCatalog = medicalVm.getShopScopedCatalogItems()
        assertFalse("Medical merchant must NOT see Grocery global oil items", medicalCatalog.any { it.nameGu == "Tirupati સીંગતેલ 1L" })
        assertFalse("Medical merchant must NOT see Grocery global oil items", medicalCatalog.any { it.nameGu == "Fortune સીંગતેલ 15kg" })
        medicalVm.supabaseSyncManager.stopRealtimeSync()
    }

    @Test
    fun `InventoryScreen top Multi-Brand button opens AddProductDialog in pre-enabled Multi-Pack mode and isolates merchant data`() {
        val backend = FakeMultiPackSupabaseBackend()
        val groceryCat = "કરિયાણું / પ્રોવિઝન"
        val merchantA = TestUser("uid-mer-inv", "inv@shop.in", "MER-INV-01", groceryCat, isSuperAdmin = false)
        backend.register(merchantA)

        val vm = PosViewModel(app)
        attachBackend(vm, backend)
        signInAndWait(vm, merchantA.email)
        val guStrings = AppLocalization.forLanguage("gu")

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                CompositionLocalProvider(
                    LocalAppStrings provides guStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val uiState by vm.uiState.collectAsState()
                        InventoryScreen(uiState = uiState, viewModel = vm)
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }

        // Both top creation buttons must be immediately visible without scrolling
        composeRule.onNodeWithTag("add_new_product_button").assertIsDisplayed()
        composeRule.onNodeWithTag("inventory_direct_multipack_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Dialog opens with Multi-Brand & Multi-Pack already enabled!
        composeRule.onNodeWithTag("add_product_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("add_item_brand_input").assertIsDisplayed()
        composeRule.onNodeWithTag("add_item_multipack_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("multipack_builder_section").performScrollTo().assertIsDisplayed()

        // Enter base item name, pick 2 brands + 1L pack, set prices, and batch save
        composeRule.onNodeWithTag("add_product_name_input").performScrollTo().performTextInput("સીંગતેલ")
        composeRule.onNodeWithTag("multipack_brand_chip_Tirupati").performScrollTo().performClick()
        composeRule.onNodeWithTag("multipack_brand_chip_Fortune").performScrollTo().performClick()
        composeRule.onNodeWithTag("multipack_unit_family_Litre").performScrollTo().performClick()
        composeRule.onNodeWithTag("multipack_size_chip_1L").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("multipack_variant_sell_0").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("multipack_variant_sell_0").performTextInput("195")
        composeRule.onNodeWithTag("multipack_variant_sell_1").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("multipack_variant_sell_1").performTextInput("180")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("save_product_button")
            .assertIsDisplayed()
            .assertTextContains("2 આઇટમ્સ એકસાથે સેવ કરો (Save 2 Items)", substring = true)
            .performClick()
        composeRule.waitForIdle()

        waitUntil { currentProducts(vm).size >= 2 }
        val products = currentProducts(vm)
        assertTrue(products.any { it.nameGu == "Tirupati સીંગતેલ 1L" && it.sellPrice == 195.0 })
        assertTrue(products.any { it.nameGu == "Fortune સીંગતેલ 1L" && it.sellPrice == 180.0 })
        assertEquals(0, backend.globalCatalogPostCount.get())
        assertTrue(backend.cloudGlobalCatalog.isEmpty())
        assertFalse(vm.uiState.value.pendingAddItemMultiPack)

        vm.supabaseSyncManager.stopRealtimeSync()
    }

    @Test
    fun `ShopItemListScreen top Add button and existing custom item edit mode both expose Multi-Brand Multi-Pack creator cleanly`() {
        val backend = FakeMultiPackSupabaseBackend()
        val groceryCat = "કરિયાણું / પ્રોવિઝન"
        val merchantA = TestUser("uid-mer-cat", "cat@shop.in", "MER-CAT-01", groceryCat, isSuperAdmin = false)
        backend.register(merchantA)

        val vm = PosViewModel(app)
        attachBackend(vm, backend)
        signInAndWait(vm, merchantA.email)

        // Create an existing merchant custom catalog item first
        val (createdOk, _) = vm.addCustomItemToCatalogList(
            nameGu = "કચ્છી બાસમતી ચોખા",
            nameEn = "Kutchhi Basmati Rice",
            category = groceryCat,
            sellPrice = 120.0,
            costPrice = 95.0,
            unit = "કિલો (kg)",
            defaultStock = 20.0,
            minStockAlert = 5.0,
            alsoAddToInventory = false
        )
        assertTrue(createdOk)
        val existingCustom = vm.uiState.value.customCatalogItems.first { it.nameGu == "કચ્છી બાસમતી ચોખા" }

        val guStrings = AppLocalization.forLanguage("gu")
        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                CompositionLocalProvider(
                    LocalAppStrings provides guStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val uiState by vm.uiState.collectAsState()
                        ShopItemListScreen(
                            uiState = uiState,
                            viewModel = vm,
                            onBack = {}
                        )
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }

        // 1. Old top-right "+ Add / Multi-Brand" button is removed; compact top "Add Item" card is immediately visible without scrolling
        composeRule.onNodeWithTag("item_list_top_add_item_button").assertDoesNotExist()
        composeRule.onNodeWithTag("item_list_bottom_add_item_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_catalog_item_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("add_item_brand_input").assertIsDisplayed()
        composeRule.onNodeWithTag("add_item_multipack_switch").performScrollTo().assertIsDisplayed()

        // Close blank dialog via top back button
        composeRule.onNodeWithTag("add_item_back_button").performClick()
        composeRule.waitForIdle()

        // 2. Search for the existing custom item and tap it to open Edit mode
        composeRule.onNodeWithTag("item_list_search_bar").performTextInput("Kutchhi")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("shop_item_list_lazy_column")
            .performScrollToNode(hasTestTag("catalog_item_card_${existingCustom.id}"))
        composeRule.onNodeWithTag("catalog_item_card_${existingCustom.id}").performClick()
        composeRule.waitForIdle()

        // Edit mode must show UPDATE button initially AND still expose Brand + Multi-Pack switch
        composeRule.onNodeWithTag("add_catalog_item_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("update_catalog_item_button").assertIsDisplayed()
        composeRule.onNodeWithTag("add_item_brand_input").assertIsDisplayed()
        composeRule.onNodeWithTag("add_item_multipack_switch").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Toggling Multi-Pack ON in edit mode hides UPDATE and switches footer to Batch Save
        composeRule.onNodeWithTag("update_catalog_item_button").assertDoesNotExist()
        composeRule.onNodeWithTag("multipack_builder_section").performScrollTo().assertIsDisplayed()

        // Pick brand Daawat + 5kg size and batch-save variant
        composeRule.onNodeWithTag("multipack_brand_chip_Daawat").performScrollTo().performClick()
        composeRule.onNodeWithTag("multipack_unit_family_kg").performScrollTo().performClick()
        composeRule.onNodeWithTag("multipack_size_chip_5kg").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("multipack_variant_sell_0").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("multipack_variant_sell_0").performTextInput("650")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("save_catalog_item_button")
            .assertIsDisplayed()
            .assertTextContains("1 આઇટમ્સ એકસાથે સેવ કરો (Save 1 Items)", substring = true)
            .performClick()
        composeRule.waitForIdle()

        waitUntil { currentProducts(vm).any { it.nameGu == "Daawat કચ્છી બાસમતી ચોખા 5kg" } }
        assertTrue(vm.uiState.value.customCatalogItems.any { it.nameGu == "Daawat કચ્છી બાસમતી ચોખા 5kg" && it.sellPrice == 650.0 })
        // Original item remains intact and Global Catalog remains 100% untouched
        assertTrue(vm.uiState.value.customCatalogItems.any { it.id == existingCustom.id && it.nameGu == "કચ્છી બાસમતી ચોખા" })
        assertEquals(0, backend.globalCatalogPostCount.get())
        assertTrue(backend.cloudGlobalCatalog.isEmpty())

        vm.supabaseSyncManager.stopRealtimeSync()
    }

    @Test
    fun `PosBuyModal new custom product mode exposes Multi-Brand Size shortcut and PosViewModel routes to pre-enabled Inventory dialog`() {
        val backend = FakeMultiPackSupabaseBackend()
        val groceryCat = "કરિયાણું / પ્રોવિઝન"
        val merchantA = TestUser("uid-mer-buy", "buy@shop.in", "MER-BUY-01", groceryCat, isSuperAdmin = false)
        backend.register(merchantA)

        val vm = PosViewModel(app)
        attachBackend(vm, backend)
        signInAndWait(vm, merchantA.email)
        vm.openBuyModal()
        assertTrue(vm.uiState.value.isBuyModalOpen)

        val guStrings = AppLocalization.forLanguage("gu")
        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                CompositionLocalProvider(
                    LocalAppStrings provides guStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PosBuyModal(
                            isOpen = true,
                            existingProducts = listOf(
                                ProductItem(
                                    id = 1L,
                                    nameGu = "ખાંડ",
                                    nameEn = "Sugar",
                                    category = groceryCat,
                                    sellPrice = 44.0,
                                    costPrice = 38.0,
                                    stock = 20.0,
                                    unit = "કિલો (kg)"
                                )
                            ),
                            availableCategories = listOf(groceryCat),
                            onOpenMultiPackCreator = { vm.openAddInventoryItemWithMultiPack() },
                            onStockIn = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
                            onDismiss = {}
                        )
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }

        // Switch from Existing Product to + New Product
        composeRule.onNodeWithText("+ ${guStrings.posNewProduct}").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Tap compact Multi-Brand / Size button
        composeRule.onNodeWithTag("buy_modal_open_multipack_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        // ViewModel cleanly closes Buy modal and opens Inventory AddProductDialog with Multi-Pack pre-enabled
        assertFalse(vm.uiState.value.isBuyModalOpen)
        assertEquals(AppScreen.INVENTORY, vm.uiState.value.currentScreen)
        assertTrue(vm.uiState.value.isAddItemSheetOpen)
        assertTrue(vm.uiState.value.pendingAddItemMultiPack)

        vm.supabaseSyncManager.stopRealtimeSync()
    }
}
