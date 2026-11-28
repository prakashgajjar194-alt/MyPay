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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.bulkimport.BulkImportRowInput
import com.MyPay.pos.bulkimport.BulkImportSourceType
import com.MyPay.pos.bulkimport.BulkImportValidator
import com.MyPay.pos.bulkimport.RowValidationStatus
import com.MyPay.pos.bulkimport.SpreadsheetCodec
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.PlatformAdminStatus
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.ShopCatalogItem
import com.MyPay.pos.data.model.ShopCategoryCatalog
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.security.PlatformAdminRole
import com.MyPay.pos.ui.components.AppOverlayHostLayer
import com.MyPay.pos.ui.components.AppOverlayHostState
import com.MyPay.pos.ui.components.LocalAppOverlayHost
import com.MyPay.pos.ui.components.RichAddItemDialog
import com.MyPay.pos.ui.components.RichAddItemResult
import com.MyPay.pos.ui.localization.AppLocalization
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.screens.SettingsScreen
import com.MyPay.pos.ui.theme.MyApplicationTheme
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosUiState
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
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
import java.util.concurrent.ConcurrentHashMap

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h915dp")
class ShopTypeItemCategorySeparationTest {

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

    private class FakeSeparationBackend(
        private val email: String,
        private val uid: String,
        private val merchantId: String,
        private val shopType: String,
        private val isSuperAdmin: Boolean = false
    ) {
        val cloudGlobalCatalog = ConcurrentHashMap<String, JSONObject>()

        private fun buildJwt(): String {
            val header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
            val exp = (System.currentTimeMillis() / 1000L) + 3600L
            val aal = if (isSuperAdmin) "aal2" else "aal1"
            val payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(
                    """{"sub":"$uid","email":"$email","aal":"$aal","exp":$exp,"role":"authenticated"}"""
                        .toByteArray()
                )
            return "$header.$payload.sig"
        }

        private fun resp(req: okhttp3.Request, code: Int, body: String): Response =
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code in 200..299) "OK" else "ERR")
                .body(body.toResponseBody())
                .build()

        fun createClient(): OkHttpClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val method = req.method
                val bodyStr = req.body?.let { body ->
                    val buf = Buffer()
                    body.writeTo(buf)
                    buf.readUtf8()
                }.orEmpty()

                when {
                    path.endsWith("/auth/v1/token") -> {
                        val jwt = buildJwt()
                        resp(
                            req,
                            200,
                            """{"access_token":"$jwt","refresh_token":"ref-$uid","expires_in":3600,"user":{"id":"$uid","email":"$email"}}"""
                        )
                    }
                    path.endsWith("/auth/v1/user") ->
                        resp(req, 200, """{"id":"$uid","email":"$email"}""")
                    path.endsWith("/rpc/resolve_my_platform_admin") ->
                        if (isSuperAdmin) {
                            resp(req, 200, """{"is_platform_admin":true,"role":"SUPER_ADMIN","aal":"aal2"}""")
                        } else {
                            resp(req, 200, """{"is_platform_admin":false,"role":"NONE","aal":"aal1"}""")
                        }
                    path.endsWith("/rest/v1/merchant_users") -> {
                        val arr = JSONArray().put(
                            JSONObject().apply {
                                put("merchant_id", merchantId)
                                put("auth_user_id", uid)
                                put("role", MerchantRole.OWNER.name)
                                put("permissions", JSONObject().put("all", true))
                                put("full_name", "Owner")
                                put("is_active", true)
                            }
                        )
                        resp(req, 200, arr.toString())
                    }
                    path.endsWith("/rest/v1/merchants") -> {
                        val arr = JSONArray().put(
                            JSONObject().apply {
                                put("merchant_id", merchantId)
                                put("owner_auth_user_id", uid)
                                put("store_name", "શ્રી ગણેશ કિરાણા")
                                put("owner_name", "મહેશભાઈ")
                                put("mobile_number", "9876543210")
                                put("email", email)
                                put("upi_vpa", "ganesh@okaxis")
                                put("category", shopType)
                                put("shop_address", "રાજકોટ")
                            }
                        )
                        resp(req, 200, arr.toString())
                    }
                    path.endsWith("/rest/v1/global_shop_catalog_items") && method == "POST" -> {
                        val arr = if (bodyStr.trim().startsWith("[")) JSONArray(bodyStr) else JSONArray().put(JSONObject(bodyStr))
                        for (i in 0 until arr.length()) {
                            val row = arr.getJSONObject(i)
                            cloudGlobalCatalog["${row.optString("shop_type")}|${row.optString("item_id")}"] = row
                        }
                        resp(req, 201, "[]")
                    }
                    method == "GET" -> resp(req, 200, "[]")
                    else -> resp(req, 201, "[]")
                }
            })
            .build()
    }

    private fun attachAndSignIn(
        vm: PosViewModel,
        backend: FakeSeparationBackend,
        email: String
    ) {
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
            onCustomCatalogItemsPulled = { vm.handlePulledCustomCatalogItems(it) },
            onGlobalShopCatalogItemsPulled = { vm.handlePulledGlobalShopCatalogItems(it) },
            onStoreTaxConfigPulled = { vm.handlePulledStoreTaxConfig(it) },
            onProductTaxMetaPulled = { vm.handlePulledProductTaxMeta(it) },
            onTransactionTaxRecordsPulled = { vm.handlePulledTransactionTaxRecords(it) },
            localCustomCatalogProvider = { vm.uiState.value.customCatalogItems },
            localStoreTaxConfigProvider = { vm.uiState.value.storeTaxConfig },
            localProductTaxMetaProvider = { vm.uiState.value.productTaxMap },
            localTxTaxRecordsProvider = { vm.uiState.value.txTaxRecords },
            callbackDispatcher = Dispatchers.Unconfined
        )
        vm.signInWithSupabase(email, "Password123")
        waitUntil { !vm.uiState.value.authLoading && vm.uiState.value.currentScreen == AppScreen.DASHBOARD }
    }

    private fun waitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(25)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `ShopCategoryCatalog strictly separates Shop Types from Item Categories for all 12 shop types`() {
        for (option in ShopCategoryCatalog.defaultOptions) {
            assertTrue("displayName must be recognized as Shop Type", ShopCategoryCatalog.isShopTypeLabel(option.displayName))
            assertTrue("labelGu must be recognized as Shop Type", ShopCategoryCatalog.isShopTypeLabel(option.labelGu))
            assertTrue("labelEn must be recognized as Shop Type", ShopCategoryCatalog.isShopTypeLabel(option.labelEn))

            val itemCategories = ShopCategoryCatalog.defaultItemCategoriesForShopType(option.displayName)
            assertTrue("Item categories must be non-empty for ${option.displayName}", itemCategories.isNotEmpty())
            assertFalse(
                "Item categories for ${option.displayName} must NEVER contain the Shop Type displayName",
                itemCategories.any { it.equals(option.displayName, ignoreCase = true) }
            )
            assertFalse(
                "Item categories for ${option.displayName} must NEVER contain any Shop Type label",
                itemCategories.any { ShopCategoryCatalog.isShopTypeLabel(it) }
            )

            // Resolving a Shop Type label must map cleanly to the first default Item Category
            val resolved = ShopCategoryCatalog.resolveItemCategoryForShopType(option.displayName, option.displayName)
            assertEquals(itemCategories.first(), resolved)
            assertFalse(ShopCategoryCatalog.isShopTypeLabel(resolved))
        }

        // Exact check for Grocery & Medical item categories
        assertEquals(
            listOf("કરિયાણું", "તેલ", "કઠોળ", "મસાલા", "ડેરી", "નાસ્તો & પીણાં"),
            ShopCategoryCatalog.defaultItemCategoriesForShopType("Grocery, Kirana (Grocery Store)")
        )
        assertEquals(
            listOf("દવાઓ", "સીરપ", "ફર્સ્ટ એઇડ", "પેઇન રિલીફ", "હેલ્થ", "ડિવાઇસ", "હાઈજીન", "વિટામિન્સ"),
            ShopCategoryCatalog.defaultItemCategoriesForShopType("દવા, મેડિકલ (Medical Store)")
        )

        // Genuine Item Categories must NOT be flagged as Shop Types
        assertFalse(ShopCategoryCatalog.isShopTypeLabel("કરિયાણું"))
        assertFalse(ShopCategoryCatalog.isShopTypeLabel("તેલ"))
        assertFalse(ShopCategoryCatalog.isShopTypeLabel("મસાલા"))
        assertFalse(ShopCategoryCatalog.isShopTypeLabel("દવાઓ"))
        assertFalse(ShopCategoryCatalog.isShopTypeLabel("સીરપ"))
    }

    @Test
    fun `SpreadsheetCodec templates use Item Category header and genuine Item Categories while remaining backward compatible`() {
        assertEquals("Item Category", SpreadsheetCodec.TEMPLATE_HEADERS.first())

        val shopTypesToCheck = listOf(
            "Grocery, Kirana (Grocery Store)",
            "દવા, મેડિકલ (Medical Store)",
            "કપડાં, સાડી (Garment Store)",
            "મોબાઇલ, Accessories (Mobile Shop)"
        )

        for (shopType in shopTypesToCheck) {
            val xlsxBytes = SpreadsheetCodec.generateSampleXlsxTemplateForShopType(shopType)
            val parsedXlsx = SpreadsheetCodec.parseXlsx(ByteArrayInputStream(xlsxBytes))
            assertTrue("XLSX sample rows must exist for $shopType", parsedXlsx.isNotEmpty())
            assertTrue(
                "Every XLSX sample row for $shopType must use an Item Category, never a Shop Type",
                parsedXlsx.none { ShopCategoryCatalog.isShopTypeLabel(it.categoryName) }
            )

            val csvText = SpreadsheetCodec.generateSampleCsvTemplateForShopType(shopType)
            assertTrue(csvText.startsWith("Item Category,"))
            val parsedCsv = SpreadsheetCodec.parseCsvText(csvText)
            assertTrue("CSV sample rows must exist for $shopType", parsedCsv.isNotEmpty())
            assertTrue(
                "Every CSV sample row for $shopType must use an Item Category, never a Shop Type",
                parsedCsv.none { ShopCategoryCatalog.isShopTypeLabel(it.categoryName) }
            )
        }

        // Backward compatibility: legacy header names still map cleanly to Column 0
        val legacyHeaders = listOf("Category Name", "Category", "Sub-Category", "Item Category")
        for (header in legacyHeaders) {
            val csv = """
                $header,Item Name,Item Code / SKU,Barcode,HSN Code,GST Rate,Primary Unit,Secondary Unit,Purchase Price,Selling Price,Opening Stock,Minimum Stock,Description
                તેલ,સીંગતેલ 1L,OIL-1,,1508,5,Ltr,ml,150,180,10,2,Pure oil
            """.trimIndent()
            val rows = SpreadsheetCodec.parseCsvText(csv)
            assertEquals("Legacy header '$header' must parse 1 row", 1, rows.size)
            assertEquals("તેલ", rows.first().categoryName)
            assertEquals("સીંગતેલ 1L", rows.first().itemName)
        }
    }

    @Test
    fun `BulkImportValidator auto-resolves accidental Shop Type in column A to default Item Category and preserves blank error`() {
        val groceryShopType = "Grocery, Kirana (Grocery Store)"
        val rows = listOf(
            BulkImportRowInput(
                rowNumber = 2,
                categoryName = groceryShopType,
                itemName = "ખાંડ 1kg",
                itemCode = "SUG-1",
                barcode = "",
                hsnCode = "1701",
                gstRateRaw = "5",
                primaryUnit = "kg",
                secondaryUnit = "g",
                purchasePriceRaw = "38",
                sellingPriceRaw = "44",
                openingStockRaw = "50",
                minStockRaw = "10",
                description = ""
            ),
            BulkImportRowInput(
                rowNumber = 3,
                categoryName = "તેલ",
                itemName = "સીંગતેલ 1L",
                itemCode = "OIL-1",
                barcode = "",
                hsnCode = "1508",
                gstRateRaw = "5",
                primaryUnit = "Ltr",
                secondaryUnit = "ml",
                purchasePriceRaw = "150",
                sellingPriceRaw = "180",
                openingStockRaw = "20",
                minStockRaw = "5",
                description = ""
            ),
            BulkImportRowInput(
                rowNumber = 4,
                categoryName = "",
                itemName = "Missing Category Item",
                itemCode = "BAD-1",
                barcode = "",
                hsnCode = "",
                gstRateRaw = "0",
                primaryUnit = "Pcs",
                secondaryUnit = "",
                purchasePriceRaw = "10",
                sellingPriceRaw = "20",
                openingStockRaw = "5",
                minStockRaw = "1",
                description = ""
            )
        )

        val preview = BulkImportValidator.validateRows(
            rows = rows,
            existingCatalogItems = emptyList(),
            knownCategories = listOf(groceryShopType, "તેલ"),
            fileName = "test.csv",
            sourceType = BulkImportSourceType.CSV,
            shopType = groceryShopType
        )

        assertEquals(RowValidationStatus.NEW_ITEM, preview.rows[0].status)
        assertEquals("કરિયાણું", preview.rows[0].normalizedCategory)
        assertFalse(ShopCategoryCatalog.isShopTypeLabel(preview.rows[0].normalizedCategory))

        assertEquals(RowValidationStatus.NEW_ITEM, preview.rows[1].status)
        assertEquals("તેલ", preview.rows[1].normalizedCategory)

        assertEquals(RowValidationStatus.INVALID_DATA, preview.rows[2].status)
        assertTrue(preview.rows[2].validationErrors.any { it.contains("Category Name") })
    }

    @Test
    fun `SettingsScreen Shop Type dropdown displays Shop Types and NEVER mixes custom Item Categories`() {
        val groceryShopType = "Grocery, Kirana (Grocery Store)"
        val backend = FakeSeparationBackend(
            email = "settings@shop.in",
            uid = "uid-set-1",
            merchantId = "MER-SET-1",
            shopType = groceryShopType
        )
        val vm = PosViewModel(app)
        attachAndSignIn(vm, backend, "settings@shop.in")

        // Add custom Item Categories that must NEVER appear in the Store Settings Shop Type dropdown
        vm.addCustomInventoryCategory("ઓર્ગેનિક નાસ્તો")
        vm.addCustomInventoryCategory("તેલ")
        waitUntil { vm.uiState.value.customInventoryCategories.contains("ઓર્ગેનિક નાસ્તો") }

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
                        SettingsScreen(viewModel = vm, uiState = uiState)
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }

        composeRule.onNodeWithTag("settings_shop_type_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Shop Types must be visible in the dropdown
        composeRule.onNodeWithTag("settings_shop_type_option_$groceryShopType").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_shop_type_option_દવા, મેડિકલ (Medical Store)").assertExists()

        // Item Categories must NEVER leak into the Shop Type dropdown
        composeRule.onNodeWithTag("settings_shop_type_option_ઓર્ગેનિક નાસ્તો").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_shop_type_option_તેલ").assertDoesNotExist()

        vm.supabaseSyncManager.stopRealtimeSync()
    }

    @Test
    fun `RichAddItemDialog and PosViewModel never save Shop Type as Item Category across Merchant and Superadmin flows`() {
        val groceryShopType = "Grocery, Kirana (Grocery Store)"
        val backend = FakeSeparationBackend(
            email = "admin@shop.in",
            uid = "uid-sep-sa",
            merchantId = "MER-SEP-1",
            shopType = groceryShopType,
            isSuperAdmin = true
        )
        val vm = PosViewModel(app)
        attachAndSignIn(vm, backend, "admin@shop.in")

        // 1. RichAddItemDialog dropdown excludes Shop Type even if passed in categories/initialCategory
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
                            registeredShopCategory = groceryShopType,
                            categories = listOf(groceryShopType, "કરિયાણું", "તેલ", "મસાલા"),
                            initialCategory = groceryShopType,
                            onDismiss = {},
                            onSave = { true to it.nameGu }
                        )
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }

        composeRule.onNodeWithTag("add_item_category_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_item_category_option_કરિયાણું").assertIsDisplayed()
        composeRule.onNodeWithTag("add_item_category_option_તેલ").assertIsDisplayed()
        composeRule.onNodeWithTag("add_item_category_option_$groceryShopType").assertDoesNotExist()

        // 2. Merchant single + batch saves enforce genuine Item Category even if Shop Type is passed
        vm.addNewProduct(
            ProductItem(
                nameGu = "ટેસ્ટ ખાંડ",
                nameEn = "Test Sugar",
                category = groceryShopType,
                sellPrice = 45.0,
                costPrice = 38.0,
                stock = 10.0,
                unit = "કિલો (kg)"
            )
        )
        vm.addMerchantBatchProductsAndCatalogItems(
            items = listOf(
                RichAddItemResult(
                    nameGu = "Tirupati સીંગતેલ 1L",
                    nameEn = "Tirupati Oil 1L",
                    category = groceryShopType,
                    sellPrice = 195.0,
                    costPrice = 175.0,
                    primaryUnit = "લિટર (ltr)",
                    secondaryUnit = "",
                    conversionRate = 1.0,
                    taxIncluded = false,
                    openingStock = 5.0,
                    openingStockDateMillis = System.currentTimeMillis(),
                    lowStockAlert = 1.0,
                    hsnCode = "1508",
                    gstPercent = 5.0,
                    photoUri = "",
                    alsoAddToInventory = true
                )
            ),
            saveToCustomCatalog = true
        )
        waitUntil {
            val prods = runBlocking(Dispatchers.IO) { vm.repository.getProductList() }
            prods.any { it.nameGu == "ટેસ્ટ ખાંડ" } && prods.any { it.nameGu == "Tirupati સીંગતેલ 1L" }
        }
        val savedProducts: List<ProductItem> = runBlocking(Dispatchers.IO) { vm.repository.getProductList() }
        val sugar = savedProducts.first { it.nameGu == "ટેસ્ટ ખાંડ" }
        val oil = savedProducts.first { it.nameGu == "Tirupati સીંગતેલ 1L" }
        assertEquals("કરિયાણું", sugar.category)
        assertEquals("કરિયાણું", oil.category)
        assertFalse(ShopCategoryCatalog.isShopTypeLabel(sugar.category))
        assertFalse(ShopCategoryCatalog.isShopTypeLabel(oil.category))

        // 3. Superadmin global batch enforces genuine Item Category while keeping shopType intact
        val uiStateField = PosViewModel::class.java.getDeclaredField("_uiState")
        uiStateField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val stateFlow = uiStateField.get(vm) as MutableStateFlow<PosUiState>
        stateFlow.value = stateFlow.value.copy(
            isAdminLoggedIn = true,
            platformAdminStatus = PlatformAdminStatus(
                isPlatformAdmin = true,
                role = PlatformAdminRole.SUPER_ADMIN,
                isAal2 = true,
                aal = "aal2"
            )
        )
        vm.addGlobalShopCatalogItemsBatch(
            shopType = groceryShopType,
            items = listOf(
                ShopCatalogItem(
                    id = "glb_sep_1",
                    nameGu = "Gulab સીંગતેલ 1L",
                    nameEn = "Gulab Oil 1L",
                    category = groceryShopType,
                    sellPrice = 190.0,
                    costPrice = 170.0,
                    unit = "લિટર (ltr)",
                    shopType = groceryShopType
                )
            )
        )
        waitUntil { vm.uiState.value.globalShopCatalogItems.any { it.id == "glb_sep_1" } }
        val savedGlobal = vm.uiState.value.globalShopCatalogItems.first { it.id == "glb_sep_1" }
        assertEquals("કરિયાણું", savedGlobal.category)
        assertEquals(groceryShopType, savedGlobal.shopType)

        vm.supabaseSyncManager.stopRealtimeSync()
    }
}
