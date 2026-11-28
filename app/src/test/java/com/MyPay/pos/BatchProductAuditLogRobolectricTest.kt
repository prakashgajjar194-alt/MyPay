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
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.BatchProductAuditLogEntity
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.ui.components.AppOverlayHostLayer
import com.MyPay.pos.ui.components.AppOverlayHostState
import com.MyPay.pos.ui.components.LocalAppOverlayHost
import com.MyPay.pos.ui.components.RichAddItemResult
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class BatchProductAuditLogRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        clearLocalDeviceState(clearDatabase = true)
    }

    @After
    fun tearDown() {
        clearLocalDeviceState(clearDatabase = true)
    }

    private fun clearLocalDeviceState(clearDatabase: Boolean) {
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_auth_session_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_pending_reg_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("mypay_quick_unlock_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        if (clearDatabase) {
            val db = AppDatabase.getDatabase(app, CoroutineScope(Dispatchers.IO))
            runBlocking(Dispatchers.IO) {
                db.clearAllTables()
            }
        }
    }

    private data class AuditTestUser(
        val uid: String,
        val email: String,
        val merchantId: String,
        val shopCategory: String
    )

    private class FakeAuditSupabaseBackend {
        val usersByEmail = ConcurrentHashMap<String, AuditTestUser>()
        val usersByUid = ConcurrentHashMap<String, AuditTestUser>()

        fun register(user: AuditTestUser) {
            usersByEmail[user.email.lowercase()] = user
            usersByUid[user.uid] = user
        }

        private fun buildJwt(user: AuditTestUser): String {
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

        private fun authenticate(req: okhttp3.Request): AuditTestUser? {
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
                        return@Interceptor resp(req, 200, """{"is_platform_admin":false,"role":"NONE","aal":"aal1"}""")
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
                                put("store_name", "મહેશ કિરાણા")
                                put("owner_name", "મહેશભાઈ")
                                put("mobile_number", "9876543210")
                                put("email", caller.email)
                                put("upi_vpa", "mahesh@okaxis")
                                put("category", caller.shopCategory)
                                put("shop_address", "અમદાવાદ")
                            }
                        )
                        return@Interceptor resp(req, 200, arr.toString())
                    }

                    if (method == "GET") resp(req, 200, "[]") else resp(req, 201, "[]")
                })
                .build()
        }
    }

    private fun attachBackend(vm: PosViewModel, backend: FakeAuditSupabaseBackend) {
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

    private fun sampleBatchItem(name: String, sellPrice: Double, category: String): RichAddItemResult {
        return RichAddItemResult(
            nameGu = name,
            nameEn = name,
            category = category,
            sellPrice = sellPrice,
            costPrice = sellPrice * 0.85,
            primaryUnit = "લિટર (ltr)",
            secondaryUnit = "",
            conversionRate = 1.0,
            taxIncluded = true,
            openingStock = 10.0,
            lowStockAlert = 2.0,
            openingStockDateMillis = 0L,
            hsnCode = "",
            gstPercent = 0.0,
            photoUri = "",
            alsoAddToInventory = true
        )
    }

    @Test
    fun `batch product creations record timestamp, variant count, and triggering screen to local SQLite and render in InventoryScreen audit dialog`() {
        val backend = FakeAuditSupabaseBackend()
        val groceryCat = "કરિયાણું / પ્રોવિઝન"
        val merchantA = AuditTestUser("uid-audit-1", "audit1@shop.in", "MER-AUDIT-1", groceryCat)
        backend.register(merchantA)

        val vm = PosViewModel(app)
        attachBackend(vm, backend)
        signInAndWait(vm, merchantA.email)

        val beforeMillis = System.currentTimeMillis()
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

        // 1. Trigger a 2-variant batch creation directly from InventoryScreen UI
        composeRule.onNodeWithTag("inventory_direct_multipack_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_product_name_input").performScrollTo().performTextInput("સીંગતેલ")
        composeRule.onNodeWithTag("multipack_brand_chip_Tirupati").performScrollTo().performClick()
        composeRule.onNodeWithTag("multipack_brand_chip_Gulab").performScrollTo().performClick()
        composeRule.onNodeWithTag("multipack_unit_family_Litre").performScrollTo().performClick()
        composeRule.onNodeWithTag("multipack_size_chip_1L").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("multipack_variant_sell_0").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("multipack_variant_sell_0").performTextInput("195")
        composeRule.onNodeWithTag("multipack_variant_sell_1").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("multipack_variant_sell_1").performTextInput("185")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_product_button").performClick()
        composeRule.waitForIdle()

        waitUntil {
            runBlocking(Dispatchers.IO) { vm.getMerchantBatchProductAuditLogs().size } == 1
        }

        // 2. Trigger a 1-variant batch from SHOP_ITEM_LIST_EDIT and a 3-variant batch routed from POS_BUY_MODAL
        vm.addMerchantBatchProductsAndCatalogItems(
            items = listOf(sampleBatchItem("Daawat બાસમતી 5kg", 650.0, groceryCat)),
            saveToCustomCatalog = true,
            triggeringScreen = "SHOP_ITEM_LIST_EDIT"
        )
        vm.openAddInventoryItemWithMultiPack(triggeringScreen = "POS_BUY_MODAL")
        assertEquals("POS_BUY_MODAL", vm.uiState.value.pendingAddItemTriggerScreen)
        vm.addMerchantBatchProductsAndCatalogItems(
            items = listOf(
                sampleBatchItem("Amul ઘી 500ml", 340.0, groceryCat),
                sampleBatchItem("Amul ઘી 1L", 660.0, groceryCat),
                sampleBatchItem("Patanjali ઘી 1L", 640.0, groceryCat)
            ),
            saveToCustomCatalog = false,
            triggeringScreen = vm.uiState.value.pendingAddItemTriggerScreen
        )

        waitUntil {
            runBlocking(Dispatchers.IO) { vm.getMerchantBatchProductAuditLogs().size } == 3
        }

        val logs = runBlocking(Dispatchers.IO) { vm.getMerchantBatchProductAuditLogs() }
        assertEquals(3, logs.size)

        val inventoryLog = logs.first { it.triggeringScreen == "INVENTORY" }
        val editLog = logs.first { it.triggeringScreen == "SHOP_ITEM_LIST_EDIT" }
        val buyModalLog = logs.first { it.triggeringScreen == "POS_BUY_MODAL" }

        assertEquals(2, inventoryLog.variantsCreated)
        assertEquals(1, editLog.variantsCreated)
        assertEquals(3, buyModalLog.variantsCreated)
        assertTrue(editLog.savedToCustomCatalog)
        assertTrue(logs.all { it.createdAt >= beforeMillis })
        assertTrue(logs.all { it.merchantId == merchantA.merchantId })
        assertTrue(logs.all { it.merchantScopeKey == vm.uiState.value.activeMerchantScopeKey })

        // 3. Open the merchant-only Audit Log dialog in InventoryScreen and verify entries render cleanly
        composeRule.onNodeWithTag("inventory_batch_audit_log_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("batch_audit_log_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("batch_audit_log_list").assertIsDisplayed()
        composeRule.onNodeWithText("+2 variants").assertIsDisplayed()
        composeRule.onNodeWithText("+3 variants").assertIsDisplayed()
        composeRule.onNodeWithText("Purchase / Stock-In").assertIsDisplayed()
        composeRule.onNodeWithText("Shop Item List (Edit)").assertIsDisplayed()

        composeRule.onNodeWithTag("close_batch_audit_log_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("batch_audit_log_dialog").assertDoesNotExist()

        vm.supabaseSyncManager.stopRealtimeSync()
    }

    @Test
    fun `batch product audit logs enforce strict merchant-only isolation across accounts, SuperAdmin console, and signed-out state`() {
        val backend = FakeAuditSupabaseBackend()
        val groceryCat = "કરિયાણું / પ્રોવિઝન"
        val merchantA = AuditTestUser("uid-iso-a", "isoa@shop.in", "MER-ISO-A", groceryCat)
        val merchantB = AuditTestUser("uid-iso-b", "isob@shop.in", "MER-ISO-B", groceryCat)
        backend.register(merchantA)
        backend.register(merchantB)

        // 1. Merchant A logs a 2-variant batch
        val vmA = PosViewModel(app)
        attachBackend(vmA, backend)
        signInAndWait(vmA, merchantA.email)
        vmA.addMerchantBatchProductsAndCatalogItems(
            items = listOf(
                sampleBatchItem("Tirupati તેલ 1L", 195.0, groceryCat),
                sampleBatchItem("Tirupati તેલ 5L", 950.0, groceryCat)
            ),
            saveToCustomCatalog = true,
            triggeringScreen = "INVENTORY"
        )
        waitUntil {
            runBlocking(Dispatchers.IO) { vmA.getMerchantBatchProductAuditLogs().size } == 1
        }
        val merchantALogs = runBlocking(Dispatchers.IO) { vmA.getMerchantBatchProductAuditLogs() }
        assertEquals(1, merchantALogs.size)
        assertEquals(2, merchantALogs.first().variantsCreated)

        // 2. Super Admin screen context MUST NOT access merchant-private batch audit logs
        val uiStateField = PosViewModel::class.java.getDeclaredField("_uiState")
        uiStateField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val stateFlowA = uiStateField.get(vmA) as kotlinx.coroutines.flow.MutableStateFlow<com.MyPay.pos.ui.viewmodel.PosUiState>
        stateFlowA.value = stateFlowA.value.copy(currentScreen = AppScreen.SUPER_ADMIN)
        assertTrue(
            "Super Admin screen must not read merchant-private batch audit logs",
            runBlocking(Dispatchers.IO) { vmA.getMerchantBatchProductAuditLogs() }.isEmpty()
        )

        // 3. Unauthenticated state MUST NOT read merchant-private batch audit logs
        stateFlowA.value = stateFlowA.value.copy(
            currentScreen = AppScreen.INVENTORY,
            isAuthenticated = false
        )
        assertTrue(
            "Unauthenticated state must not read merchant-private batch audit logs",
            runBlocking(Dispatchers.IO) { vmA.getMerchantBatchProductAuditLogs() }.isEmpty()
        )
        vmA.supabaseSyncManager.stopRealtimeSync()

        // 4. Switch to Merchant B on the SAME SQLite database (do NOT clear database!)
        clearLocalDeviceState(clearDatabase = false)
        val vmB = PosViewModel(app)
        attachBackend(vmB, backend)
        signInAndWait(vmB, merchantB.email)

        // Merchant B MUST see zero logs from Merchant A
        val merchantBInitialLogs = runBlocking(Dispatchers.IO) { vmB.getMerchantBatchProductAuditLogs() }
        assertTrue("Merchant B must never see Merchant A's audit logs", merchantBInitialLogs.isEmpty())

        // Merchant B creates its own 3-variant batch
        vmB.addMerchantBatchProductsAndCatalogItems(
            items = listOf(
                sampleBatchItem("Fortune તેલ 1L", 180.0, groceryCat),
                sampleBatchItem("Fortune તેલ 2L", 355.0, groceryCat),
                sampleBatchItem("Fortune તેલ 5L", 880.0, groceryCat)
            ),
            saveToCustomCatalog = false,
            triggeringScreen = "SHOP_ITEM_LIST"
        )
        waitUntil {
            runBlocking(Dispatchers.IO) { vmB.getMerchantBatchProductAuditLogs().size } == 1
        }
        val merchantBLogs = runBlocking(Dispatchers.IO) { vmB.getMerchantBatchProductAuditLogs() }
        assertEquals(1, merchantBLogs.size)
        assertEquals(3, merchantBLogs.first().variantsCreated)
        assertEquals("SHOP_ITEM_LIST", merchantBLogs.first().triggeringScreen)
        assertEquals(merchantB.merchantId, merchantBLogs.first().merchantId)
        vmB.supabaseSyncManager.stopRealtimeSync()

        // 5. Switch back to Merchant A on the SAME SQLite database -> sees ONLY its own 2-variant log
        clearLocalDeviceState(clearDatabase = false)
        val vmAReloaded = PosViewModel(app)
        attachBackend(vmAReloaded, backend)
        signInAndWait(vmAReloaded, merchantA.email)
        val merchantAReloadedLogs = runBlocking(Dispatchers.IO) { vmAReloaded.getMerchantBatchProductAuditLogs() }
        assertEquals(1, merchantAReloadedLogs.size)
        assertEquals(2, merchantAReloadedLogs.first().variantsCreated)
        assertEquals(merchantA.merchantId, merchantAReloadedLogs.first().merchantId)
        vmAReloaded.supabaseSyncManager.stopRealtimeSync()
    }

    @Test
    fun `Room MIGRATION_9_10 creates batch_product_audit_logs non-destructively and preserves existing v9 data`() {
        val dbName = "test_migration_v9_v10_${System.nanoTime()}.db"
        try {
            val config = SupportSQLiteOpenHelper.Configuration.builder(app)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(9) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE `products` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `merchantScopeKey` TEXT NOT NULL,
                                `nameGu` TEXT NOT NULL,
                                `nameEn` TEXT NOT NULL,
                                `category` TEXT NOT NULL,
                                `sellPrice` REAL NOT NULL,
                                `costPrice` REAL NOT NULL,
                                `stock` REAL NOT NULL,
                                `unit` TEXT NOT NULL,
                                `minStockAlert` REAL NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE `transactions` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `merchantScopeKey` TEXT NOT NULL,
                                `customerName` TEXT NOT NULL,
                                `upiRef` TEXT NOT NULL,
                                `amount` REAL NOT NULL,
                                `type` TEXT NOT NULL,
                                `paymentMode` TEXT NOT NULL,
                                `timestamp` INTEGER NOT NULL,
                                `itemsSummary` TEXT NOT NULL,
                                `entryTitle` TEXT NOT NULL,
                                `isSynced` INTEGER NOT NULL,
                                `cloudId` TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        AppDatabase.MIGRATION_2_3.migrate(db)
                        AppDatabase.MIGRATION_4_5.migrate(db)
                        AppDatabase.MIGRATION_5_6.migrate(db)
                        AppDatabase.MIGRATION_6_7.migrate(db)
                        AppDatabase.MIGRATION_7_8.migrate(db)
                        AppDatabase.MIGRATION_8_9.migrate(db)

                        db.execSQL(
                            """
                            INSERT INTO `products` (
                                `merchantScopeKey`, `nameGu`, `nameEn`, `category`,
                                `sellPrice`, `costPrice`, `stock`, `unit`, `minStockAlert`
                            ) VALUES (
                                'uid-v9::MER-V9', 'Legacy Oil 1L', 'Legacy Oil 1L', 'તેલ',
                                190.0, 170.0, 15.0, 'લિટર (ltr)', 3.0
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()

            FrameworkSQLiteOpenHelperFactory().create(config).apply {
                writableDatabase.close()
                close()
            }

            val roomDb = Room.databaseBuilder(app, AppDatabase::class.java, dbName)
                .addMigrations(AppDatabase.MIGRATION_9_10)
                .allowMainThreadQueries()
                .build()
            try {
                runBlocking {
                    // Existing v9 product survived intact
                    val existingProducts = roomDb.productDao().getProductListByScope("uid-v9::MER-V9")
                    assertEquals(1, existingProducts.size)
                    assertEquals("Legacy Oil 1L", existingProducts.first().nameGu)

                    // New batch_product_audit_logs table works with scope isolation
                    val now = System.currentTimeMillis()
                    roomDb.batchProductAuditLogDao().insertAuditLog(
                        BatchProductAuditLogEntity(
                            merchantScopeKey = "uid-v9::MER-V9",
                            merchantId = "MER-V9",
                            variantsCreated = 4,
                            triggeringScreen = "INVENTORY",
                            itemSummary = "Tirupati 1L, Gulab 1L (+2 more)",
                            savedToCustomCatalog = true,
                            createdAt = now
                        )
                    )
                    val ownLogs = roomDb.batchProductAuditLogDao().getAuditLogsListByScope("uid-v9::MER-V9")
                    val otherMerchantLogs = roomDb.batchProductAuditLogDao().getAuditLogsListByScope("uid-other::MER-OTHER")
                    assertEquals(1, ownLogs.size)
                    assertEquals(4, ownLogs.first().variantsCreated)
                    assertEquals("INVENTORY", ownLogs.first().triggeringScreen)
                    assertEquals(now, ownLogs.first().createdAt)
                    assertTrue(otherMerchantLogs.isEmpty())
                }
            } finally {
                roomDb.close()
            }
        } finally {
            app.deleteDatabase(dbName)
        }
    }
}
