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
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.bulkimport.BulkImportRowInput
import com.MyPay.pos.bulkimport.BulkImportSourceType
import com.MyPay.pos.bulkimport.BulkImportValidator
import com.MyPay.pos.bulkimport.SpreadsheetCodec
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.GlobalShopItemCategory
import com.MyPay.pos.data.model.MerchantProfile
import com.MyPay.pos.data.model.PlatformAdminStatus
import com.MyPay.pos.data.model.ShopCategoryCatalog
import com.MyPay.pos.data.model.ShopCategoryOption
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.security.PlatformAdminRole
import com.MyPay.pos.ui.components.AppOverlayHostLayer
import com.MyPay.pos.ui.components.AppOverlayHostState
import com.MyPay.pos.ui.components.LocalAppOverlayHost
import com.MyPay.pos.ui.components.RichAddItemDialog
import com.MyPay.pos.ui.localization.AppLocalization
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.screens.AuthRegistrationScreen
import com.MyPay.pos.ui.screens.InventoryScreen
import com.MyPay.pos.ui.screens.SettingsScreen
import com.MyPay.pos.ui.screens.ShopItemListScreen
import com.MyPay.pos.ui.screens.SuperAdminScreen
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
import okhttp3.Request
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
import java.net.URLDecoder
import java.util.Base64
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class GlobalShopTypeAndItemCategoryTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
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

    private data class RecordedCall(
        val method: String,
        val path: String,
        val query: String,
        val body: String
    )

    private class FakeGlobalCatalogBackend(
        private val email: String,
        private val uid: String,
        private val merchantId: String,
        private val shopType: String,
        private val isSuperAdmin: Boolean = false
    ) {
        val shopCategoryRows = ConcurrentHashMap<String, JSONObject>()
        val itemCategoryRows = ConcurrentHashMap<String, JSONObject>()
        val shopCategoryWrites: MutableList<RecordedCall> = Collections.synchronizedList(mutableListOf())
        val itemCategoryWrites: MutableList<RecordedCall> = Collections.synchronizedList(mutableListOf())
        val rejectAdminWritesWith403 = AtomicBoolean(false)

        fun seedShopType(id: String, gu: String, en: String, sortOrder: Int = 200) {
            val display = if (gu.equals(en, ignoreCase = true)) en else "$gu ($en)"
            shopCategoryRows[id] = JSONObject().apply {
                put("id", id)
                put("display_name", display)
                put("category_name_gu", gu)
                put("category_name_en", en)
                put("is_active", true)
                put("sort_order", sortOrder)
                put("updated_at", System.currentTimeMillis())
            }
        }

        fun seedItemCategory(id: String, shopType: String, categoryName: String, sortOrder: Int = 1) {
            itemCategoryRows[id] = JSONObject().apply {
                put("id", id)
                put("shop_type", shopType)
                put("category_name", categoryName)
                put("is_active", true)
                put("sort_order", sortOrder)
                put("updated_at", System.currentTimeMillis())
            }
        }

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

        private fun resp(req: Request, code: Int, body: String): Response =
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code in 200..299) "OK" else "ERR")
                .body(body.toResponseBody())
                .build()

        private fun parseEqId(query: String): String {
            val raw = query.substringAfter("id=eq.", "").substringBefore("&")
            return runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
        }

        fun createClient(): OkHttpClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val query = req.url.encodedQuery.orEmpty()
                val method = req.method.uppercase()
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
                            resp(req, 200, """{"is_platform_admin":true,"role":"SUPER_ADMIN","aal":"aal2","is_aal2":true}""")
                        } else {
                            resp(req, 200, """{"is_platform_admin":false,"role":"NONE","aal":"aal1","is_aal2":false}""")
                        }
                    path.endsWith("/rest/v1/merchant_users") -> {
                        val arr = JSONArray().put(
                            JSONObject().apply {
                                put("merchant_id", merchantId)
                                put("auth_user_id", uid)
                                put("role", MerchantRole.OWNER.name)
                                put("permissions", JSONObject().put("all", true))
                                put("full_name", "Merchant Owner")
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
                                put("store_name", "શ્રી કૃષિ કેન્દ્ર")
                                put("owner_name", "પટેલભાઈ")
                                put("mobile_number", "9825011223")
                                put("email", email)
                                put("upi_vpa", "agro@okaxis")
                                put("category", shopType)
                                put("shop_address", "જૂનાગઢ")
                            }
                        )
                        resp(req, 200, arr.toString())
                    }
                    path.endsWith("/rest/v1/shop_categories") && method == "GET" -> {
                        val arr = JSONArray()
                        shopCategoryRows.values.sortedBy { it.optInt("sort_order", 0) }.forEach { arr.put(it) }
                        resp(req, 200, arr.toString())
                    }
                    path.endsWith("/rest/v1/shop_categories") && (method == "POST" || method == "DELETE") -> {
                        shopCategoryWrites.add(RecordedCall(method, path, query, bodyStr))
                        if (rejectAdminWritesWith403.get()) {
                            resp(req, 403, """{"message":"new row violates row-level security policy"}""")
                        } else {
                            if (method == "POST") {
                                val arr = if (bodyStr.trim().startsWith("[")) JSONArray(bodyStr) else JSONArray().put(JSONObject(bodyStr))
                                for (i in 0 until arr.length()) {
                                    val row = arr.getJSONObject(i)
                                    shopCategoryRows[row.optString("id")] = row
                                }
                            } else {
                                shopCategoryRows.remove(parseEqId(query))
                            }
                            resp(req, 201, "[]")
                        }
                    }
                    path.endsWith("/rest/v1/global_shop_item_categories") && method == "GET" -> {
                        val arr = JSONArray()
                        itemCategoryRows.values.sortedBy { it.optInt("sort_order", 0) }.forEach { arr.put(it) }
                        resp(req, 200, arr.toString())
                    }
                    path.endsWith("/rest/v1/global_shop_item_categories") && (method == "POST" || method == "DELETE") -> {
                        itemCategoryWrites.add(RecordedCall(method, path, query, bodyStr))
                        if (rejectAdminWritesWith403.get()) {
                            resp(req, 403, """{"message":"new row violates row-level security policy"}""")
                        } else {
                            if (method == "POST") {
                                val arr = if (bodyStr.trim().startsWith("[")) JSONArray(bodyStr) else JSONArray().put(JSONObject(bodyStr))
                                for (i in 0 until arr.length()) {
                                    val row = arr.getJSONObject(i)
                                    itemCategoryRows[row.optString("id")] = row
                                }
                            } else {
                                itemCategoryRows.remove(parseEqId(query))
                            }
                            resp(req, 201, "[]")
                        }
                    }
                    method == "GET" -> resp(req, 200, "[]")
                    else -> resp(req, 201, "[]")
                }
            })
            .build()
    }

    private fun attachAndSignIn(
        vm: PosViewModel,
        backend: FakeGlobalCatalogBackend,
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
            onShopCategoriesPulled = { vm.handlePulledShopCategories(it) },
            onGlobalShopItemCategoriesPulled = { vm.handlePulledGlobalShopItemCategories(it) },
            onCustomCatalogItemsPulled = { vm.handlePulledCustomCatalogItems(it) },
            onGlobalShopCatalogItemsPulled = { vm.handlePulledGlobalShopCatalogItems(it) },
            callbackDispatcher = Dispatchers.Unconfined
        )
        vm.signInWithSupabase(email, "Password123")
        waitUntil { !vm.uiState.value.authLoading && vm.uiState.value.currentScreen == AppScreen.DASHBOARD }
    }

    private fun mutateUiState(vm: PosViewModel, transform: (PosUiState) -> PosUiState) {
        val field = PosViewModel::class.java.getDeclaredField("_uiState")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val stateFlow = field.get(vm) as MutableStateFlow<PosUiState>
        stateFlow.value = transform(stateFlow.value)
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
    fun `Superadmin creates Global Shop Type and Global Item Categories via UI and syncs to cloud with strict separation`() {
        val backend = FakeGlobalCatalogBackend(
            email = "superadmin@mypay.pos",
            uid = "uid-sa-global-1",
            merchantId = "MER-SA-1",
            shopType = "Grocery, Kirana (Grocery Store)",
            isSuperAdmin = true
        )
        val vm = PosViewModel(app)
        attachAndSignIn(vm, backend, "superadmin@mypay.pos")
        mutateUiState(vm) {
            it.copy(
                isAdminLoggedIn = true,
                platformAdminStatus = PlatformAdminStatus(
                    isPlatformAdmin = true,
                    role = PlatformAdminRole.SUPER_ADMIN,
                    isAal2 = true,
                    aal = "aal2"
                )
            )
        }

        val enStrings = AppLocalization.forLanguage("en")
        composeRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalAppStrings provides enStrings) {
                    val state by vm.uiState.collectAsState()
                    SuperAdminScreen(
                        viewModel = vm,
                        uiState = state,
                        onBack = {},
                        onLogout = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Navigate to Tab 1 (Item Catalog)
        composeRule.onNodeWithTag("super_admin_tab_1").performScrollTo().performClick()
        composeRule.waitForIdle()

        // 1. Create a new Global Shop Type: "કૃષિ કેન્દ્ર (Agro Center)"
        composeRule.onNodeWithTag("admin_add_shop_type_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_shop_type_gu_input").performScrollTo().performTextInput("કૃષિ કેન્દ્ર")
        composeRule.onNodeWithTag("admin_shop_type_en_input").performScrollTo().performTextInput("Agro Center")
        composeRule.onNodeWithTag("admin_save_shop_type_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        val expectedShopType = "કૃષિ કેન્દ્ર (Agro Center)"
        assertTrue(
            "New Global Shop Type must be stored in uiState.shopCategories",
            vm.uiState.value.shopCategories.any { it.displayName == expectedShopType }
        )
        // Scroll back vertically to the shop-type section header, then horizontally to the newly created chip
        composeRule.onNodeWithTag("admin_add_shop_type_button").performScrollTo()
        composeRule.onNodeWithTag("admin_global_shop_type_chip_$expectedShopType")
            .performScrollTo()
            .assertExists()

        waitUntil { backend.shopCategoryWrites.any { it.method == "POST" } }
        val shopPost = backend.shopCategoryWrites.first { it.method == "POST" }
        assertTrue("Shop type upsert must target on_conflict=id", shopPost.query.contains("on_conflict=id"))
        assertTrue("Payload must contain English name", shopPost.body.contains("Agro Center"))
        assertTrue("Payload must contain Gujarati name", shopPost.body.contains("કૃષિ કેન્દ્ર"))

        // 2. Add Global Item Categories under "કૃષિ કેન્દ્ર (Agro Center)": બિયારણ, ખાતર, દવાઓ
        val agroItemCategories = listOf("બિયારણ", "ખાતર", "દવાઓ")
        agroItemCategories.forEach { catName ->
            composeRule.onNodeWithTag("admin_add_item_category_input").performScrollTo().performTextInput(catName)
            composeRule.onNodeWithTag("admin_save_item_category_button").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("admin_global_item_category_chip_$catName")
                .performScrollTo()
                .assertExists()
        }

        waitUntil { backend.itemCategoryWrites.count { it.method == "POST" } >= 3 }
        assertTrue(
            "All 3 Agro item categories must be saved in globalShopItemCategories",
            agroItemCategories.all { cat ->
                vm.uiState.value.globalShopItemCategories.any {
                    it.shopType == expectedShopType && it.categoryName == cat
                }
            }
        )
        assertTrue(
            "Item category upsert must target on_conflict=id",
            backend.itemCategoryWrites.any { it.query.contains("on_conflict=id") && it.body.contains("બિયારણ") }
        )

        // Tapping a global item category chip populates the form's Item Category input
        composeRule.onNodeWithTag("admin_global_item_categories_section").performScrollTo()
        composeRule.onNodeWithTag("admin_global_item_category_chip_ખાતર").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_global_item_category_input")
            .performScrollTo()
            .assertTextContains("ખાતર")

        // 3. Strict separation: attempting to add the Shop Type name itself as an Item Category MUST fail
        assertFalse(
            "Adding Shop Type displayName as Item Category must be rejected",
            vm.upsertGlobalShopItemCategory(expectedShopType, expectedShopType)
        )
        assertFalse(
            "Adding Shop Type English label as Item Category must be rejected",
            vm.upsertGlobalShopItemCategory(expectedShopType, "Agro Center")
        )
        assertFalse(
            "Global item categories must never contain Shop Type labels",
            vm.uiState.value.globalShopItemCategories.any {
                it.categoryName.equals(expectedShopType, ignoreCase = true) ||
                    it.categoryName.equals("Agro Center", ignoreCase = true)
            }
        )

        // 4. Delete one custom Global Item Category via chip delete icon
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_global_item_categories_row").performScrollTo()
        composeRule.onNodeWithTag("admin_delete_item_category_દવાઓ")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertFalse(
            "Deleted global item category must be removed from uiState (lastMsg=${vm.uiState.value.lastSuccessMessage})",
            vm.uiState.value.globalShopItemCategories.any { it.categoryName == "દવાઓ" }
        )
        waitUntil { backend.itemCategoryWrites.any { it.method == "DELETE" } }

        vm.supabaseSyncManager.stopRealtimeSync()
    }

    @Test
    fun `Agro Center merchant sees Agro Global Item Categories in Registration, Settings, Inventory, Item List, Dialog, and Bulk Templates while Grocery merchant is isolated`() {
        val agroShopType = "કૃષિ કેન્દ્ર (Agro Center)"
        val groceryShopType = "Grocery, Kirana (Grocery Store)"
        val customShopTypes = listOf(
            ShopCategoryOption(
                id = "shop_type_agro_center",
                labelGu = "કૃષિ કેન્દ્ર",
                labelEn = "Agro Center",
                isCustom = true,
                sortOrder = 200
            )
        )
        val agroGlobalItemCats = listOf(
            GlobalShopItemCategory(id = "gic_1", shopType = agroShopType, categoryName = "બિયારણ", sortOrder = 1),
            GlobalShopItemCategory(id = "gic_2", shopType = agroShopType, categoryName = "ખાતર", sortOrder = 2),
            GlobalShopItemCategory(id = "gic_3", shopType = agroShopType, categoryName = "દવાઓ", sortOrder = 3)
        )

        // 1. Catalog helper propagation & cross-shop isolation
        val agroCategoriesForShortName = ShopCategoryCatalog.defaultItemCategoriesForShopType(
            shopType = "Agro Center",
            globalItemCategories = agroGlobalItemCats
        )
        assertEquals(listOf("બિયારણ", "ખાતર", "દવાઓ"), agroCategoriesForShortName)
        assertFalse(agroCategoriesForShortName.any { it.contains("Agro Center", ignoreCase = true) })

        val groceryCategories = ShopCategoryCatalog.defaultItemCategoriesForShopType(
            shopType = groceryShopType,
            globalItemCategories = agroGlobalItemCats
        )
        assertFalse("Grocery must NOT see Agro બિયારણ", groceryCategories.contains("બિયારણ"))
        assertFalse("Grocery must NOT see Agro ખાતર", groceryCategories.contains("ખાતર"))
        assertTrue("Grocery keeps its own categories", groceryCategories.contains("કરિયાણું"))

        // 2. Bulk Excel (.xlsx) & CSV sample templates include Agro Global Item Categories & isolate Grocery
        val agroXlsxBytes = SpreadsheetCodec.generateSampleXlsxTemplateForShopType("Agro Center", agroGlobalItemCats)
        val parsedAgroXlsx = SpreadsheetCodec.parseXlsx(ByteArrayInputStream(agroXlsxBytes))
        assertEquals(listOf("બિયારણ", "ખાતર", "દવાઓ"), parsedAgroXlsx.map { it.categoryName })
        assertTrue(
            "Agro XLSX sample must NEVER put Shop Type in Column A",
            parsedAgroXlsx.none {
                ShopCategoryCatalog.isShopTypeLabel(it.categoryName, customShopTypes) ||
                    it.categoryName.equals("Agro Center", ignoreCase = true)
            }
        )

        val agroCsvText = SpreadsheetCodec.generateSampleCsvTemplateForShopType("Agro Center", agroGlobalItemCats)
        val parsedAgroCsv = SpreadsheetCodec.parseCsvText(agroCsvText)
        assertEquals(listOf("બિયારણ", "ખાતર", "દવાઓ"), parsedAgroCsv.map { it.categoryName })

        val groceryCsvText = SpreadsheetCodec.generateSampleCsvTemplateForShopType(groceryShopType, agroGlobalItemCats)
        val parsedGroceryCsv = SpreadsheetCodec.parseCsvText(groceryCsvText)
        assertTrue("Grocery CSV template must NEVER contain Agro categories", parsedGroceryCsv.none { it.categoryName in listOf("બિયારણ", "ખાતર") })

        // BulkImportValidator recognizes Agro global categories as known & auto-maps accidental Shop Type label
        val validation = BulkImportValidator.validateRows(
            rows = listOf(
                BulkImportRowInput(2, "બિયારણ", "કપાસ બિયારણ 450g", "SEED-1", "", "1209", "0", "pkt", "", "750", "850", "20", "5", ""),
                BulkImportRowInput(3, "Agro Center", "યુરિયા ખાતર 45kg", "FERT-1", "", "3102", "5", "bag", "", "260", "300", "30", "5", "")
            ),
            existingCatalogItems = emptyList(),
            knownCategories = emptyList(),
            fileName = "agro.csv",
            sourceType = BulkImportSourceType.CSV,
            shopType = "Agro Center",
            globalItemCategories = agroGlobalItemCats,
            extraShopTypes = customShopTypes
        )
        assertTrue("બિયારણ must be recognized as a known category (not new)", validation.newCategories.isEmpty())
        assertEquals("બિયારણ", validation.rows[0].normalizedCategory)
        assertEquals("બિયારણ", validation.rows[1].normalizedCategory)

        // 3. End-to-end cloud pull for an Agro Center merchant -> Registration, Settings, Dialog, Inventory, Item List
        val agroBackend = FakeGlobalCatalogBackend(
            email = "agro@shop.in",
            uid = "uid-agro-1",
            merchantId = "MER-AGRO-1",
            shopType = "Agro Center"
        ).apply {
            seedShopType("shop_type_agro_center", "કૃષિ કેન્દ્ર", "Agro Center", 200)
            seedItemCategory("gic_1", agroShopType, "બિયારણ", 1)
            seedItemCategory("gic_2", agroShopType, "ખાતર", 2)
            seedItemCategory("gic_3", agroShopType, "દવાઓ", 3)
        }
        val agroVm = PosViewModel(app)
        attachAndSignIn(agroVm, agroBackend, "agro@shop.in")
        waitUntil {
            agroVm.uiState.value.shopCategories.any { it.displayName == agroShopType } &&
                agroVm.uiState.value.globalShopItemCategories.size == 3
        }
        assertTrue(
            "Cloud pull must hydrate custom Global Shop Type for merchant",
            agroVm.uiState.value.shopCategories.any { it.displayName == agroShopType }
        )
        assertEquals(
            "Cloud pull must hydrate all 3 Global Item Categories for merchant",
            3,
            agroVm.uiState.value.globalShopItemCategories.size
        )

        val guStrings = AppLocalization.forLanguage("gu")
        val showScreen = MutableStateFlow("REG")

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                CompositionLocalProvider(
                    LocalAppStrings provides guStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val active by showScreen.collectAsState()
                        val uiState by agroVm.uiState.collectAsState()
                        when (active) {
                            "REG" -> AuthRegistrationScreen(
                                currentProfile = MerchantProfile(),
                                globalShopCategories = uiState.shopCategories,
                                onRegisterSuccess = { _, _, _, _, _, _, _, _, _, _ -> },
                                onLoginSuccess = { _, _ -> }
                            )
                            "SETTINGS" -> SettingsScreen(viewModel = agroVm, uiState = uiState)
                            "ADD_DIALOG" -> RichAddItemDialog(
                                registeredShopCategory = uiState.merchantProfile.category,
                                categories = ShopCategoryCatalog.buildItemCategoriesForShopType(
                                    shopType = uiState.merchantProfile.category,
                                    globalItemCategories = uiState.globalShopItemCategories,
                                    extraShopTypes = uiState.shopCategories
                                ),
                                globalItemCategories = uiState.globalShopItemCategories,
                                globalShopTypes = uiState.shopCategories,
                                onDismiss = {},
                                onSave = { true to it.nameGu }
                            )
                            "INVENTORY" -> InventoryScreen(viewModel = agroVm, uiState = uiState)
                            "ITEM_LIST" -> ShopItemListScreen(viewModel = agroVm, uiState = uiState, onBack = {})
                        }
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Verify Registration Shop Type dropdown
        composeRule.onNodeWithTag("reg_shop_category_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reg_shop_category_option_$agroShopType").assertExists()
        composeRule.onNodeWithTag("reg_shop_category_option_બિયારણ").assertDoesNotExist()
        composeRule.onNodeWithTag("reg_shop_category_option_ખાતર").assertDoesNotExist()
        composeRule.onNodeWithTag("reg_shop_category_option_$agroShopType").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Verify Settings Shop Type dropdown
        showScreen.value = "SETTINGS"
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_shop_type_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_shop_type_option_$agroShopType").assertExists()
        composeRule.onNodeWithTag("settings_shop_type_option_બિયારણ").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_shop_type_option_$agroShopType").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Verify RichAddItemDialog dropdown shows Agro Item Categories and NEVER shows Agro Shop Type
        showScreen.value = "ADD_DIALOG"
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_item_category_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_item_category_option_બિયારણ").assertIsDisplayed()
        composeRule.onNodeWithTag("add_item_category_option_ખાતર").assertIsDisplayed()
        composeRule.onNodeWithTag("add_item_category_option_દવાઓ").assertIsDisplayed()
        composeRule.onNodeWithTag("add_item_category_option_Agro Center").assertDoesNotExist()
        composeRule.onNodeWithTag("add_item_category_option_$agroShopType").assertDoesNotExist()

        // Verify InventoryScreen filter chips show Agro Global Item Categories
        showScreen.value = "INVENTORY"
        composeRule.waitForIdle()
        composeRule.onNodeWithText("બિયારણ").assertExists()
        composeRule.onNodeWithText("ખાતર").assertExists()
        composeRule.onNodeWithText("દવાઓ").assertExists()

        // Verify ShopItemListScreen filter chips show Agro Global Item Categories
        showScreen.value = "ITEM_LIST"
        composeRule.waitForIdle()
        composeRule.onNodeWithText("બિયારણ").assertExists()
        composeRule.onNodeWithText("ખાતર").assertExists()
        composeRule.onNodeWithText("દવાઓ").assertExists()

        agroVm.supabaseSyncManager.stopRealtimeSync()
    }

    @Test
    fun `Non-admin merchant session is strictly blocked from mutating Global Shop Types or Global Item Categories and HTTP 403 triggers rollback`() {
        val merchantBackend = FakeGlobalCatalogBackend(
            email = "merchant@shop.in",
            uid = "uid-merchant-only",
            merchantId = "MER-ONLY-1",
            shopType = "Grocery, Kirana (Grocery Store)",
            isSuperAdmin = false
        )
        val vm = PosViewModel(app)
        attachAndSignIn(vm, merchantBackend, "merchant@shop.in")

        val initialShopTypes = vm.uiState.value.shopCategories
        val initialItemCats = vm.uiState.value.globalShopItemCategories

        // Regular merchant MUST be blocked synchronously before any network write
        assertFalse(vm.upsertGlobalShopType("ઓટો પાર્ટ્સ", "Auto Parts Shop"))
        assertFalse(vm.upsertGlobalShopItemCategory("Auto Parts Shop", "ઓઇલ & લુબ્રિકન્ટ્સ"))
        assertFalse(
            vm.deleteGlobalShopType(
                ShopCategoryOption(id = "shop_type_auto", labelGu = "ઓટો", labelEn = "Auto", isCustom = true)
            )
        )
        assertFalse(
            vm.deleteGlobalShopItemCategory(
                GlobalShopItemCategory(id = "gic_x", shopType = "Auto", categoryName = "ઓઇલ")
            )
        )

        assertEquals(initialShopTypes, vm.uiState.value.shopCategories)
        assertEquals(initialItemCats, vm.uiState.value.globalShopItemCategories)
        assertTrue(
            "Blocked non-admin call should surface Super Admin authorization message",
            vm.uiState.value.lastSuccessMessage.orEmpty().contains("Super Admin", ignoreCase = true)
        )
        assertTrue("Non-admin must send zero shop_categories writes", merchantBackend.shopCategoryWrites.isEmpty())
        assertTrue("Non-admin must send zero global_shop_item_categories writes", merchantBackend.itemCategoryWrites.isEmpty())

        // Even if client-side state were elevated, server-side RLS HTTP 403 must roll back optimistic state
        merchantBackend.rejectAdminWritesWith403.set(true)
        mutateUiState(vm) {
            it.copy(
                isAdminLoggedIn = true,
                platformAdminStatus = PlatformAdminStatus(
                    isPlatformAdmin = true,
                    role = PlatformAdminRole.SUPER_ADMIN,
                    isAal2 = true,
                    aal = "aal2"
                )
            )
        }
        assertTrue(vm.upsertGlobalShopType("ઓટો પાર્ટ્સ", "Auto Parts Shop"))
        waitUntil {
            merchantBackend.shopCategoryWrites.isNotEmpty() &&
                vm.uiState.value.shopCategories.none { it.labelEn == "Auto Parts Shop" }
        }
        assertTrue(
            "HTTP 403 from Supabase RLS must roll back optimistic Global Shop Type",
            vm.uiState.value.shopCategories.none { it.labelEn == "Auto Parts Shop" }
        )

        assertTrue(vm.upsertGlobalShopItemCategory("Grocery, Kirana (Grocery Store)", "ઓર્ગેનિક"))
        waitUntil {
            merchantBackend.itemCategoryWrites.isNotEmpty() &&
                vm.uiState.value.globalShopItemCategories.none { it.categoryName == "ઓર્ગેનિક" }
        }
        assertTrue(
            "HTTP 403 from Supabase RLS must roll back optimistic Global Item Category",
            vm.uiState.value.globalShopItemCategories.none { it.categoryName == "ઓર્ગેનિક" }
        )

        vm.supabaseSyncManager.stopRealtimeSync()
    }
}
