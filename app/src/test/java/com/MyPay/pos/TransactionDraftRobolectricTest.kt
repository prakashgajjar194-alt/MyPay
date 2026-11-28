package com.MyPay.pos

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.room.Query
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.db.TransactionDraftDao
import com.MyPay.pos.data.model.CartItem
import com.MyPay.pos.data.model.DraftCartCodec
import com.MyPay.pos.data.model.MerchantMembership
import com.MyPay.pos.data.model.OfflineSyncQueueItem
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.TransactionDraftEntity
import com.MyPay.pos.data.repository.PosRepository
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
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
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TransactionDraftRobolectricTest {

    private fun clearAllPrefs(app: Application) {
        listOf(
            "mypay_store_prefs",
            "mypay_auth_session_prefs",
            "mypay_pending_reg_prefs",
            "mypay_quick_unlock_prefs"
        ).forEach { name ->
            app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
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
    fun `transaction draft dao exposes zero unscoped queries and strictly enforces merchantScopeKey`() {
        val methods = TransactionDraftDao::class.java.declaredMethods
        assertTrue("TransactionDraftDao should declare scoped methods", methods.isNotEmpty())

        for (method in methods) {
            if (method.isSynthetic || method.isBridge) continue
            val queryAnn = method.getAnnotation(Query::class.java)
            if (queryAnn != null) {
                val sql = queryAnn.value.lowercase()
                assertTrue(
                    "TransactionDraftDao.${method.name} SQL must filter by merchantScopeKey: ${queryAnn.value}",
                    sql.contains("merchantscopekey")
                )
            }
            val paramNames = method.parameters.map { it.name }
            val hasScopeOrEntity = method.parameters.any {
                it.type == String::class.java || it.type == TransactionDraftEntity::class.java
            }
            assertTrue(
                "TransactionDraftDao.${method.name} must require scopeKey or scoped entity, params=$paramNames",
                hasScopeOrEntity
            )
        }
    }

    @Test
    fun `migration 4 to 5 creates transaction_drafts cleanly while preserving existing records`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_4_5_${UUID.randomUUID()}.db"
        try {
            // Create a v4 schema DB directly
            val config = SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS products (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                nameGu TEXT NOT NULL,
                                nameEn TEXT NOT NULL,
                                category TEXT NOT NULL,
                                sellPrice REAL NOT NULL,
                                costPrice REAL NOT NULL,
                                stock REAL NOT NULL,
                                unit TEXT NOT NULL,
                                minStockAlert REAL NOT NULL,
                                merchantScopeKey TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS transactions (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                customerName TEXT NOT NULL,
                                upiRef TEXT NOT NULL,
                                amount REAL NOT NULL,
                                type TEXT NOT NULL,
                                paymentMode TEXT NOT NULL,
                                timestamp INTEGER NOT NULL,
                                itemsSummary TEXT NOT NULL,
                                entryTitle TEXT NOT NULL,
                                merchantScopeKey TEXT NOT NULL,
                                isSynced INTEGER NOT NULL,
                                cloudId TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS customers (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                merchantScopeKey TEXT NOT NULL,
                                name TEXT NOT NULL,
                                phone TEXT NOT NULL,
                                email TEXT NOT NULL,
                                address TEXT NOT NULL,
                                gstNumber TEXT NOT NULL,
                                udharBalance REAL NOT NULL,
                                notes TEXT NOT NULL,
                                isActive INTEGER NOT NULL,
                                updatedAt INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS suppliers (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                merchantScopeKey TEXT NOT NULL,
                                name TEXT NOT NULL,
                                phone TEXT NOT NULL,
                                email TEXT NOT NULL,
                                address TEXT NOT NULL,
                                gstNumber TEXT NOT NULL,
                                balanceDue REAL NOT NULL,
                                notes TEXT NOT NULL,
                                isActive INTEGER NOT NULL,
                                updatedAt INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS stock_movements (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                merchantScopeKey TEXT NOT NULL,
                                productId INTEGER NOT NULL,
                                productName TEXT NOT NULL,
                                movementType TEXT NOT NULL,
                                quantity REAL NOT NULL,
                                unitCost REAL NOT NULL,
                                referenceId TEXT NOT NULL,
                                notes TEXT NOT NULL,
                                createdAt INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS offline_sync_queue (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                authUid TEXT NOT NULL,
                                merchantId TEXT NOT NULL,
                                scopeKey TEXT NOT NULL,
                                operationType TEXT NOT NULL,
                                tableName TEXT NOT NULL,
                                localRecordId INTEGER NOT NULL,
                                payloadJson TEXT NOT NULL,
                                createdAt INTEGER NOT NULL,
                                retryBlocked INTEGER NOT NULL,
                                lastError TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO transactions (
                                merchantScopeKey, type, customerName, amount, paymentMode,
                                timestamp, upiRef, itemsSummary, entryTitle, isSynced, cloudId
                            ) VALUES (
                                'uid-mig::MER-MIG', 'SELL', 'Pre-Migration Party', 250.0, 'Cash',
                                1700000000000, 'REF-1', 'Sugar', 'વેચાણ (રોકડ)', 0, 'MER-MIG_1'
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()

            val helper = FrameworkSQLiteOpenHelperFactory().create(config)
            helper.writableDatabase.close()
            helper.close()

            val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
                .addMigrations(
                    AppDatabase.MIGRATION_4_5,
                    AppDatabase.MIGRATION_5_6,
                    AppDatabase.MIGRATION_6_7,
                    AppDatabase.MIGRATION_7_8,
                    AppDatabase.MIGRATION_8_9,
                    AppDatabase.MIGRATION_9_10
                )
                .allowMainThreadQueries()
                .build()
            try {
                runBlocking {
                    val existingTx = roomDb.transactionDao().getUnsyncedTransactionsByScope("uid-mig::MER-MIG")
                    assertEquals(1, existingTx.size)
                    assertEquals("Pre-Migration Party", existingTx.first().customerName)

                    val draftId = roomDb.transactionDraftDao().insertDraftByScope(
                        TransactionDraftEntity(
                            draftUuid = "mig-draft-1",
                            merchantScopeKey = "uid-mig::MER-MIG",
                            customerName = "Draft Customer",
                            quickCollectAmount = 325.0,
                            quickCollectInputText = "325"
                        )
                    )
                    assertTrue(draftId > 0L)
                    val loaded = roomDb.transactionDraftDao().getDraftByIdAndScope(draftId, "uid-mig::MER-MIG")
                    assertNotNull(loaded)
                    assertEquals("Draft Customer", loaded?.customerName)
                    assertEquals("DRAFT", loaded?.status)
                }
            } finally {
                roomDb.close()
            }
        } finally {
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `draft auto-saves on cart customer notes quick-collect and survives logout and app restart`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        clearAllPrefs(app)

        val vm1 = PosViewModel(app)
        vm1.signInWithSupabase("draftshop_${UUID.randomUUID().toString().take(6)}@test.com", "password123")
        awaitCondition { vm1.uiState.value.isAuthenticated }

        val (mpinOk, _) = vm1.enrollLoginMpin("2580", "2580", enableBiometric = false)
        assertTrue(mpinOk)

        val scope = vm1.uiState.value.activeMerchantScopeKey
        assertTrue(scope.contains("::"))

        // Mutate Quick Collect, Customer, Notes, Payment Mode, and Cart
        val tea = ProductItem(
            id = 501L,
            merchantScopeKey = scope,
            nameGu = "ચા ૨૫૦ ગ્રામ",
            nameEn = "Tea 250g",
            category = "કરિયાણું",
            sellPrice = 120.0,
            costPrice = 95.0,
            stock = 15.0
        )
        vm1.addToCart(tea, qty = 2.0)
        vm1.updateDraftCustomerAndNotes("રમેશભાઈ પટેલ", "સાંજે ડિલિવરી")
        vm1.setSelectedPaymentMode("Cash")
        vm1.updateQuickCollectText("480")

        awaitCondition {
            val id = vm1.uiState.value.activeDraftId ?: return@awaitCondition false
            val row = runBlocking { vm1.repository.getDraftById(id, scope) } ?: return@awaitCondition false
            row.customerName == "રમેશભાઈ પટેલ" &&
                row.notes == "સાંજે ડિલિવરી" &&
                row.paymentMode == "Cash" &&
                row.quickCollectAmount == 480.0
        }

        val savedDraftId = vm1.uiState.value.activeDraftId
        assertNotNull(savedDraftId)
        val savedInDb = vm1.repository.getDraftById(savedDraftId!!, scope)
        assertNotNull(savedInDb)
        assertEquals("રમેશભાઈ પટેલ", savedInDb?.customerName)
        assertEquals("સાંજે ડિલિવરી", savedInDb?.notes)
        assertEquals("Cash", savedInDb?.paymentMode)
        assertEquals(480.0, savedInDb?.quickCollectAmount ?: 0.0, 0.01)
        val decodedCart = DraftCartCodec.decodeCart(savedInDb?.cartJson.orEmpty())
        assertEquals(2.0, decodedCart[501L]?.quantity ?: 0.0, 0.01)

        // No TransactionRecord was created before final bill generation!
        assertEquals(0, vm1.repository.getTransactionList().size)

        // Logout -> Draft MUST NOT be deleted from Room, while in-memory composer clears cleanly
        vm1.logout(clearQuickUnlock = false)
        awaitCondition { !vm1.uiState.value.isAuthenticated && !vm1.uiState.value.isLoggingOut }
        assertEquals(AppScreen.AUTH_REGISTRATION, vm1.uiState.value.currentScreen)
        assertTrue(vm1.uiState.value.cartItems.isEmpty())
        assertEquals("", vm1.uiState.value.pendingBillCustomerName)
        assertNull(vm1.uiState.value.activeDraftId)

        val stillInRoomAfterLogout = vm1.repository.getActiveDrafts(scope)
        assertEquals(1, stillInRoomAfterLogout.size)
        assertEquals("રમેશભાઈ પટેલ", stillInRoomAfterLogout.first().customerName)

        // Login again via MPIN -> Saved Draft restores automatically
        vm1.loginWithMpin("2580")
        awaitCondition {
            vm1.uiState.value.isAuthenticated &&
                vm1.uiState.value.activeDraftId == savedDraftId &&
                vm1.uiState.value.pendingBillCustomerName == "રમેશભાઈ પટેલ"
        }
        assertEquals("સાંજે ડિલિવરી", vm1.uiState.value.pendingBillNotes)
        assertEquals("Cash", vm1.uiState.value.selectedPaymentMode)
        assertEquals(2.0, vm1.uiState.value.cartItems[501L]?.quantity ?: 0.0, 0.01)

        // Cold App Restart -> new PosViewModel instance restores the active draft automatically
        val vmRestarted = PosViewModel(app)
        awaitCondition {
            vmRestarted.uiState.value.isAuthenticated &&
                vmRestarted.uiState.value.activeDraftId == savedDraftId &&
                vmRestarted.uiState.value.pendingBillCustomerName == "રમેશભાઈ પટેલ"
        }
        assertEquals("સાંજે ડિલિવરી", vmRestarted.uiState.value.pendingBillNotes)
        assertEquals(2.0, vmRestarted.uiState.value.cartItems[501L]?.quantity ?: 0.0, 0.01)
    }

    @Test
    fun `final bill generation converts draft atomically and blocks duplicate transactions`() = runBlocking {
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
                offlineSyncQueueDao = db.offlineSyncQueueDao(),
                transactionDraftDao = db.transactionDraftDao()
            )
            val scope = "uid-conv::MER-CONV"
            repo.setActiveScope(scope)

            val prodId = repo.insertProduct(
                ProductItem(nameGu = "ખાંડ", nameEn = "Sugar", category = "કરિયાણું", sellPrice = 45.0, costPrice = 38.0, stock = 10.0)
            )
            val product = repo.getProductById(prodId)!!
            val cart = mapOf(prodId to CartItem(product = product, quantity = 2.0))

            val savedDraft = repo.saveOrUpdateDraft(
                TransactionDraftEntity(
                    draftUuid = "draft-atomic-uuid-1",
                    merchantScopeKey = scope,
                    cartJson = DraftCartCodec.encodeCart(cart),
                    customerName = "કનુભાઈ",
                    notes = "Bill #101",
                    quickCollectAmount = 90.0,
                    quickCollectInputText = "90",
                    paymentMode = "UPI"
                ),
                scopeKey = scope
            )
            assertNotNull(savedDraft)

            // First final conversion succeeds and creates 1 TransactionRecord
            val (tx1, ok1) = repo.convertDraftToSaleTransaction(
                draftId = savedDraft!!.id,
                draftUuid = savedDraft.draftUuid,
                customerName = "કનુભાઈ",
                amount = 90.0,
                paymentMode = "UPI",
                cartItems = cart.values.toList(),
                notes = "Bill #101"
            )
            assertTrue(ok1)
            assertNotNull(tx1)
            assertEquals(1, repo.getTransactionList().size)
            assertEquals(0, repo.getActiveDrafts(scope).size)

            val convertedRow = repo.getDraftById(savedDraft.id, scope)
            assertEquals("CONVERTED", convertedRow?.status)
            assertEquals(tx1?.id, convertedRow?.convertedTransactionId)

            // Duplicate conversion attempt on the same draft ID / UUID MUST be rejected
            val (tx2, ok2) = repo.convertDraftToSaleTransaction(
                draftId = savedDraft.id,
                draftUuid = savedDraft.draftUuid,
                customerName = "કનુભાઈ",
                amount = 90.0,
                paymentMode = "UPI",
                cartItems = cart.values.toList(),
                notes = "Bill #101"
            )
            assertFalse(ok2)
            assertNull(tx2)
            assertEquals(1, repo.getTransactionList().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `multi-tenant draft isolation blocks cross-tenant reads updates conversions and deletes and separates drafts from pending sync`() = runBlocking {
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
                offlineSyncQueueDao = db.offlineSyncQueueDao(),
                transactionDraftDao = db.transactionDraftDao()
            )

            val scopeA = "uid-A::MER-101"
            val scopeB = "uid-B::MER-202"

            // Tenant A creates 1 Draft AND 1 completed Unsynced Transaction + Offline Queue entry
            repo.setActiveScope(scopeA)
            val draftA = repo.saveOrUpdateDraft(
                TransactionDraftEntity(
                    draftUuid = "tenant-a-draft-1",
                    merchantScopeKey = scopeA,
                    customerName = "Tenant A Draft Party",
                    quickCollectAmount = 750.0,
                    quickCollectInputText = "750"
                ),
                scopeKey = scopeA
            )!!
            val pendingTxA = repo.processSale("Tenant A Completed Sale", 500.0, "Cash")
            repo.enqueueOfflineSync(
                OfflineSyncQueueItem(
                    authUid = "uid-A",
                    merchantId = "MER-101",
                    scopeKey = scopeA,
                    operationType = "UPSERT",
                    tableName = "transactions",
                    localRecordId = pendingTxA.id,
                    payloadJson = "{}"
                )
            )

            // Verify Pending separation under Tenant A:
            // Saved Drafts only holds DRAFTs (1), Pending Sync holds completed unsynced txs (1) & queue (1)
            val draftsA = repo.getActiveDrafts(scopeA)
            val unsyncedA = repo.getUnsyncedTransactions(scopeA)
            val queueA = repo.getPendingOfflineQueue(scopeA)
            assertEquals(1, draftsA.size)
            assertEquals("Tenant A Draft Party", draftsA.first().customerName)
            assertEquals(1, unsyncedA.size)
            assertEquals("Tenant A Completed Sale", unsyncedA.first().customerName)
            assertEquals(1, queueA.size)

            // Tenant B logs in -> cannot see, fetch, update, or delete Tenant A's draft
            repo.setActiveScope(scopeB)
            assertEquals(0, repo.getActiveDrafts(scopeB).size)
            assertNull(repo.getDraftById(draftA.id, scopeB))
            assertEquals(0, repo.getUnsyncedTransactions(scopeB).size)
            assertEquals(0, repo.getPendingOfflineQueue(scopeB).size)

            // Even attempting delete or update with draftA.id under scopeB does nothing to Tenant A
            repo.deleteDraft(draftA.id, scopeB)
            repo.saveOrUpdateDraft(
                draftA.copy(customerName = "Hijacked By B"),
                scopeKey = scopeB
            )

            repo.setActiveScope(scopeA)
            val preservedA = repo.getDraftById(draftA.id, scopeA)
            assertNotNull(preservedA)
            assertEquals("Tenant A Draft Party", preservedA?.customerName)

            // Also verify ViewModel resumeDraft refuses cross-tenant draft even if passed directly
            val app = ApplicationProvider.getApplicationContext<Application>()
            clearAllPrefs(app)
            val vm = PosViewModel(app)
            vm.selectMembership(
                MerchantMembership(
                    merchantId = "MER-202",
                    role = MerchantRole.OWNER,
                    isActive = true,
                    storeName = "Tenant B Store"
                ),
                navigateToDashboard = false
            )
            vm.resumeDraft(preservedA!!, openSellModal = true)
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(vm.uiState.value.isSellModalOpen)
            assertNull(vm.uiState.value.activeDraftId)
        } finally {
            db.close()
        }
    }

    @Test
    fun `migrations 1 to 5 and 2 to 5 and 3 to 5 upgrade cleanly preserving transactions and queue`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1 -> 5
        val db1Name = "migration_1_5_${UUID.randomUUID()}.db"
        try {
            val config1 = SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(db1Name)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS products (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                nameGu TEXT NOT NULL,
                                nameEn TEXT NOT NULL,
                                category TEXT NOT NULL,
                                sellPrice REAL NOT NULL,
                                costPrice REAL NOT NULL,
                                stock REAL NOT NULL,
                                unit TEXT NOT NULL,
                                minStockAlert REAL NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS transactions (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                customerName TEXT NOT NULL,
                                upiRef TEXT NOT NULL,
                                amount REAL NOT NULL,
                                type TEXT NOT NULL,
                                paymentMode TEXT NOT NULL,
                                timestamp INTEGER NOT NULL,
                                itemsSummary TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO transactions (
                                customerName, upiRef, amount, type, paymentMode, timestamp, itemsSummary
                            ) VALUES ('V1 Customer', 'REF-V1', 120.0, 'SELL', 'Cash', 1700000000000, 'Tea')
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
            FrameworkSQLiteOpenHelperFactory().create(config1).apply {
                writableDatabase.close()
                close()
            }

            val room1 = Room.databaseBuilder(context, AppDatabase::class.java, db1Name)
                .addMigrations(
                    AppDatabase.MIGRATION_1_2,
                    AppDatabase.MIGRATION_2_3,
                    AppDatabase.MIGRATION_3_4,
                    AppDatabase.MIGRATION_4_5,
                    AppDatabase.MIGRATION_5_6,
                    AppDatabase.MIGRATION_6_7,
                    AppDatabase.MIGRATION_7_8,
                    AppDatabase.MIGRATION_8_9,
                    AppDatabase.MIGRATION_9_10
                )
                .allowMainThreadQueries()
                .build()
            try {
                runBlocking {
                    val migratedTxs = room1.transactionDao().getTransactionListByScope("unscoped")
                    assertEquals(1, migratedTxs.size)
                    assertEquals("V1 Customer", migratedTxs.first().customerName)
                    val draftId = room1.transactionDraftDao().insertDraftByScope(
                        TransactionDraftEntity(
                            draftUuid = "v1-to-v5-draft",
                            merchantScopeKey = "uid-1::MER-1",
                            customerName = "Post-V1 Draft",
                            discountAmount = 15.0
                        )
                    )
                    assertTrue(draftId > 0L)
                }
            } finally {
                room1.close()
            }
        } finally {
            context.deleteDatabase(db1Name)
        }

        // 2 -> 5
        val db2Name = "migration_2_5_${UUID.randomUUID()}.db"
        try {
            val config2 = SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(db2Name)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS products (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                nameGu TEXT NOT NULL,
                                nameEn TEXT NOT NULL,
                                category TEXT NOT NULL,
                                sellPrice REAL NOT NULL,
                                costPrice REAL NOT NULL,
                                stock REAL NOT NULL,
                                unit TEXT NOT NULL,
                                minStockAlert REAL NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS transactions (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                customerName TEXT NOT NULL,
                                upiRef TEXT NOT NULL,
                                amount REAL NOT NULL,
                                type TEXT NOT NULL,
                                paymentMode TEXT NOT NULL,
                                timestamp INTEGER NOT NULL,
                                itemsSummary TEXT NOT NULL,
                                entryTitle TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO transactions (
                                customerName, upiRef, amount, type, paymentMode, timestamp, itemsSummary, entryTitle
                            ) VALUES ('V2 Customer', 'REF-V2', 240.0, 'SELL', 'UPI', 1700000000000, 'Oil', 'વેચાણ આવક')
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
            FrameworkSQLiteOpenHelperFactory().create(config2).apply {
                writableDatabase.close()
                close()
            }

            val room2 = Room.databaseBuilder(context, AppDatabase::class.java, db2Name)
                .addMigrations(
                    AppDatabase.MIGRATION_2_3,
                    AppDatabase.MIGRATION_3_4,
                    AppDatabase.MIGRATION_4_5,
                    AppDatabase.MIGRATION_5_6,
                    AppDatabase.MIGRATION_6_7,
                    AppDatabase.MIGRATION_7_8,
                    AppDatabase.MIGRATION_8_9,
                    AppDatabase.MIGRATION_9_10
                )
                .allowMainThreadQueries()
                .build()
            try {
                runBlocking {
                    val migratedTxs = room2.transactionDao().getTransactionListByScope("unscoped")
                    assertEquals(1, migratedTxs.size)
                    assertEquals("V2 Customer", migratedTxs.first().customerName)
                }
            } finally {
                room2.close()
            }
        } finally {
            context.deleteDatabase(db2Name)
        }

        // 3 -> 5
        val db3Name = "migration_3_5_${UUID.randomUUID()}.db"
        try {
            val config3 = SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(db3Name)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS products (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                nameGu TEXT NOT NULL,
                                nameEn TEXT NOT NULL,
                                category TEXT NOT NULL,
                                sellPrice REAL NOT NULL,
                                costPrice REAL NOT NULL,
                                stock REAL NOT NULL,
                                unit TEXT NOT NULL,
                                minStockAlert REAL NOT NULL,
                                merchantScopeKey TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS transactions (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                customerName TEXT NOT NULL,
                                upiRef TEXT NOT NULL,
                                amount REAL NOT NULL,
                                type TEXT NOT NULL,
                                paymentMode TEXT NOT NULL,
                                timestamp INTEGER NOT NULL,
                                itemsSummary TEXT NOT NULL,
                                entryTitle TEXT NOT NULL,
                                merchantScopeKey TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        AppDatabase.MIGRATION_2_3.migrate(db)
                        db.execSQL(
                            """
                            INSERT INTO transactions (
                                customerName, upiRef, amount, type, paymentMode, timestamp, itemsSummary, entryTitle, merchantScopeKey
                            ) VALUES ('V3 Customer', 'REF-V3', 360.0, 'SELL', 'Cash', 1700000000000, 'Flour', 'વેચાણ આવક', 'uid-3::MER-3')
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO offline_sync_queue (
                                authUid, merchantId, scopeKey, operationType, tableName, localRecordId, payloadJson, createdAt, retryBlocked, lastError
                            ) VALUES ('uid-3', 'MER-3', 'uid-3::MER-3', 'UPSERT', 'transactions', 1, '{}', 1700000000000, 0, '')
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
            FrameworkSQLiteOpenHelperFactory().create(config3).apply {
                writableDatabase.close()
                close()
            }

            val room3 = Room.databaseBuilder(context, AppDatabase::class.java, db3Name)
                .addMigrations(
                    AppDatabase.MIGRATION_3_4,
                    AppDatabase.MIGRATION_4_5,
                    AppDatabase.MIGRATION_5_6,
                    AppDatabase.MIGRATION_6_7,
                    AppDatabase.MIGRATION_7_8,
                    AppDatabase.MIGRATION_8_9,
                    AppDatabase.MIGRATION_9_10
                )
                .allowMainThreadQueries()
                .build()
            try {
                runBlocking {
                    val migratedTxs = room3.transactionDao().getTransactionListByScope("uid-3::MER-3")
                    assertEquals(1, migratedTxs.size)
                    assertEquals("V3 Customer", migratedTxs.first().customerName)
                    val queue = room3.offlineSyncQueueDao().getPendingByScope("uid-3::MER-3")
                    assertEquals(1, queue.size)
                }
            } finally {
                room3.close()
            }
        } finally {
            context.deleteDatabase(db3Name)
        }

        // 5 (legacy cb2a053ad798510f4900d1707faf0b40 schema) -> 6
        val db5Name = "migration_5_6_${UUID.randomUUID()}.db"
        try {
            val config5 = SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(db5Name)
                .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS products (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                nameGu TEXT NOT NULL,
                                nameEn TEXT NOT NULL,
                                category TEXT NOT NULL,
                                sellPrice REAL NOT NULL,
                                costPrice REAL NOT NULL,
                                stock REAL NOT NULL,
                                unit TEXT NOT NULL,
                                minStockAlert REAL NOT NULL,
                                merchantScopeKey TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS transactions (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                customerName TEXT NOT NULL,
                                upiRef TEXT NOT NULL,
                                amount REAL NOT NULL,
                                type TEXT NOT NULL,
                                paymentMode TEXT NOT NULL,
                                timestamp INTEGER NOT NULL,
                                itemsSummary TEXT NOT NULL,
                                entryTitle TEXT NOT NULL,
                                merchantScopeKey TEXT NOT NULL,
                                isSynced INTEGER NOT NULL,
                                cloudId TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        AppDatabase.MIGRATION_2_3.migrate(db)
                        AppDatabase.MIGRATION_4_5.migrate(db)
                        db.execSQL(
                            """
                            INSERT INTO transactions (
                                customerName, upiRef, amount, type, paymentMode, timestamp, itemsSummary, entryTitle, merchantScopeKey, isSynced, cloudId
                            ) VALUES ('V5 Customer', 'REF-V5', 450.0, 'SELL', 'UPI', 1700000000000, 'Tea', 'વેચાણ આવક', 'uid-5::MER-5', 0, 'MER-5_1')
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO transaction_drafts (
                                draftUuid, merchantScopeKey, cartJson, customerName, notes, quickCollectAmount, quickCollectInputText, paymentMode, transactionType, status, convertedTransactionId, createdAt, updatedAt
                            ) VALUES
                            ('dup-v5-uuid', 'uid-5::MER-5', '{}', 'Older V5 Draft', 'n1', 100.0, '100', 'UPI', 'SELL', 'DRAFT', NULL, 1700000000000, 1700000000000),
                            ('dup-v5-uuid', 'uid-5::MER-5', '{}', 'Latest V5 Draft', 'n2', 200.0, '200', 'UPI', 'SELL', 'DRAFT', NULL, 1700000001000, 1700000001000)
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
            FrameworkSQLiteOpenHelperFactory().create(config5).apply {
                writableDatabase.close()
                close()
            }

            val room5 = Room.databaseBuilder(context, AppDatabase::class.java, db5Name)
                .addMigrations(
                    AppDatabase.MIGRATION_5_6,
                    AppDatabase.MIGRATION_6_7,
                    AppDatabase.MIGRATION_7_8,
                    AppDatabase.MIGRATION_8_9,
                    AppDatabase.MIGRATION_9_10
                )
                .allowMainThreadQueries()
                .build()
            try {
                runBlocking {
                    val txs = room5.transactionDao().getTransactionListByScope("uid-5::MER-5")
                    assertEquals(1, txs.size)
                    assertEquals("V5 Customer", txs.first().customerName)
                    val drafts = room5.transactionDraftDao().getActiveDraftsByScope("uid-5::MER-5")
                    assertEquals(1, drafts.size)
                    assertEquals("Latest V5 Draft", drafts.first().customerName)
                    assertEquals(0.0, drafts.first().discountAmount, 0.01)
                    assertEquals(1L, drafts.first().revision)
                }
            } finally {
                room5.close()
            }
        } finally {
            context.deleteDatabase(db5Name)
        }
    }

    @Test
    fun `database unique indices block duplicate sourceDraftUuid transactions and duplicate draftUuid drafts`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val scope = "uid-uniq::MER-UNIQ"
            val txDao = db.transactionDao()
            val draftDao = db.transactionDraftDao()

            // Duplicate non-null (merchantScopeKey, sourceDraftUuid) must throw SQLiteConstraintException
            txDao.insertTransaction(
                com.MyPay.pos.data.model.TransactionRecord(
                    customerName = "Party A",
                    upiRef = "UPI100",
                    amount = 100.0,
                    type = "SELL",
                    paymentMode = "UPI",
                    merchantScopeKey = scope,
                    sourceDraftUuid = "uuid-dup-tx-1"
                )
            )
            var threwTxConstraint = false
            try {
                txDao.insertTransaction(
                    com.MyPay.pos.data.model.TransactionRecord(
                        customerName = "Party A Duplicate",
                        upiRef = "UPI101",
                        amount = 100.0,
                        type = "SELL",
                        paymentMode = "UPI",
                        merchantScopeKey = scope,
                        sourceDraftUuid = "uuid-dup-tx-1"
                    )
                )
            } catch (_: android.database.sqlite.SQLiteConstraintException) {
                threwTxConstraint = true
            }
            assertTrue("Unique index (merchantScopeKey, sourceDraftUuid) must reject duplicates", threwTxConstraint)

            // Multiple legacy/non-draft transactions with null sourceDraftUuid must remain allowed
            txDao.insertTransaction(
                com.MyPay.pos.data.model.TransactionRecord(
                    customerName = "Legacy 1",
                    upiRef = "CSH1",
                    amount = 50.0,
                    type = "SELL",
                    paymentMode = "Cash",
                    merchantScopeKey = scope,
                    sourceDraftUuid = null
                )
            )
            txDao.insertTransaction(
                com.MyPay.pos.data.model.TransactionRecord(
                    customerName = "Legacy 2",
                    upiRef = "CSH2",
                    amount = 60.0,
                    type = "SELL",
                    paymentMode = "Cash",
                    merchantScopeKey = scope,
                    sourceDraftUuid = null
                )
            )

            // Duplicate (merchantScopeKey, draftUuid) must throw SQLiteConstraintException
            draftDao.insertDraftByScope(
                TransactionDraftEntity(
                    draftUuid = "uuid-dup-draft-1",
                    merchantScopeKey = scope,
                    customerName = "Draft 1"
                )
            )
            var threwDraftConstraint = false
            try {
                draftDao.insertDraftByScope(
                    TransactionDraftEntity(
                        draftUuid = "uuid-dup-draft-1",
                        merchantScopeKey = scope,
                        customerName = "Draft 1 Dup"
                    )
                )
            } catch (_: android.database.sqlite.SQLiteConstraintException) {
                threwDraftConstraint = true
            }
            assertTrue("Unique index (merchantScopeKey, draftUuid) must reject duplicate draftUuids", threwDraftConstraint)
        } finally {
            db.close()
        }
    }

    @Test
    fun `mid-conversion database failure rolls back transaction stock movements and udhar atomically`() = runBlocking {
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
                offlineSyncQueueDao = db.offlineSyncQueueDao(),
                transactionDraftDao = db.transactionDraftDao(),
                database = db
            )
            val scope = "uid-rb::MER-RB"
            repo.setActiveScope(scope)

            val prodId = repo.insertProduct(
                ProductItem(nameGu = "તેલ", nameEn = "Oil", category = "તેલ", sellPrice = 200.0, costPrice = 170.0, stock = 20.0)
            )
            val prod = repo.getProductById(prodId)!!
            val cart = mapOf(prodId to CartItem(product = prod, quantity = 3.0))

            val draft = repo.saveOrUpdateDraft(
                TransactionDraftEntity(
                    draftUuid = "rollback-draft-1",
                    merchantScopeKey = scope,
                    cartJson = DraftCartCodec.encodeCart(cart),
                    customerName = "મહેશભાઈ",
                    notes = "Urgent",
                    quickCollectAmount = 600.0,
                    discountAmount = 50.0,
                    paymentMode = "ઉધાર",
                    transactionType = "UDHAR"
                ),
                scopeKey = scope
            )!!

            // Simulate a mid-conversion crash inside Room transaction AFTER transaction + stock + udhar writes
            repo.onAfterTransactionInsertHook = {
                throw IllegalStateException("Simulated SQLite failure before commit")
            }

            val (failedTx, failedOk) = repo.convertDraftToUdharTransaction(
                draftId = draft.id,
                draftUuid = draft.draftUuid,
                customerName = "મહેશભાઈ",
                amount = 600.0,
                notes = "Urgent",
                cartItems = cart.values.toList(),
                discountAmount = 50.0
            )
            assertFalse(failedOk)
            assertNull(failedTx)

            // Verify 100% rollback across ALL tables
            assertEquals(0, repo.getTransactionList().size)
            assertEquals(20.0, repo.getProductById(prodId)!!.stock, 0.01)
            assertEquals(0, db.stockMovementDao().getStockMovementListByScope(scope).size)
            assertEquals(0, db.customerDao().getCustomerListByScope(scope).size)
            val intactDraft = repo.getDraftById(draft.id, scope)!!
            assertEquals("DRAFT", intactDraft.status)
            assertNull(intactDraft.convertedTransactionId)

            // Clear simulated crash hook and retry -> succeeds cleanly once with exact net total 550.0
            repo.onAfterTransactionInsertHook = null
            val (okTx, ok) = repo.convertDraftToUdharTransaction(
                draftId = draft.id,
                draftUuid = draft.draftUuid,
                customerName = "મહેશભાઈ",
                amount = 600.0,
                notes = "Urgent",
                cartItems = cart.values.toList(),
                discountAmount = 50.0
            )
            assertTrue(ok)
            assertNotNull(okTx)
            assertEquals(550.0, okTx!!.amount, 0.01)
            assertEquals(50.0, okTx.discountAmount, 0.01)
            assertEquals("rollback-draft-1", okTx.sourceDraftUuid)
            assertEquals(17.0, repo.getProductById(prodId)!!.stock, 0.01)
            assertEquals(1, db.stockMovementDao().getStockMovementListByScope(scope).size)
            assertEquals(550.0, db.customerDao().getCustomerListByScope(scope).first().udharBalance, 0.01)
            assertEquals("CONVERTED", repo.getDraftById(draft.id, scope)!!.status)
        } finally {
            db.close()
        }
    }

    @Test
    fun `concurrent double bill conversion produces strictly one transaction and single stock deduction`() = runBlocking {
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
                offlineSyncQueueDao = db.offlineSyncQueueDao(),
                transactionDraftDao = db.transactionDraftDao(),
                database = db
            )
            val scope = "uid-conc::MER-CONC"
            repo.setActiveScope(scope)

            val prodId = repo.insertProduct(
                ProductItem(nameGu = "ઘઉં", nameEn = "Wheat", category = "અનાજ", sellPrice = 50.0, costPrice = 40.0, stock = 12.0)
            )
            val prod = repo.getProductById(prodId)!!
            val cart = mapOf(prodId to CartItem(product = prod, quantity = 4.0))

            val draft = repo.saveOrUpdateDraft(
                TransactionDraftEntity(
                    draftUuid = "concurrent-draft-uuid-1",
                    merchantScopeKey = scope,
                    cartJson = DraftCartCodec.encodeCart(cart),
                    customerName = "કિશનભાઈ",
                    notes = "Fast click test",
                    quickCollectAmount = 200.0,
                    discountAmount = 20.0,
                    paymentMode = "Cash"
                ),
                scopeKey = scope
            )!!

            val results = coroutineScope {
                val c1 = async(kotlinx.coroutines.Dispatchers.Default) {
                    repo.convertDraftToSaleTransaction(
                        draftId = draft.id,
                        draftUuid = draft.draftUuid,
                        customerName = "કિશનભાઈ",
                        amount = 200.0,
                        paymentMode = "Cash",
                        cartItems = cart.values.toList(),
                        notes = "Fast click test",
                        discountAmount = 20.0
                    )
                }
                val c2 = async(kotlinx.coroutines.Dispatchers.Default) {
                    repo.convertDraftToSaleTransaction(
                        draftId = draft.id,
                        draftUuid = draft.draftUuid,
                        customerName = "કિશનભાઈ",
                        amount = 200.0,
                        paymentMode = "Cash",
                        cartItems = cart.values.toList(),
                        notes = "Fast click test",
                        discountAmount = 20.0
                    )
                }
                listOf(c1.await(), c2.await())
            }

            assertEquals(1, results.count { it.second && it.first != null })
            assertEquals(1, repo.getTransactionList().size)
            assertEquals(180.0, repo.getTransactionList().first().amount, 0.01)
            assertEquals(8.0, repo.getProductById(prodId)!!.stock, 0.01)
            assertEquals(1, db.stockMovementDao().getStockMovementListByScope(scope).size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `auto-save revision monotonicity blocks stale snapshot from overwriting newer draft`() = runBlocking {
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
                offlineSyncQueueDao = db.offlineSyncQueueDao(),
                transactionDraftDao = db.transactionDraftDao(),
                database = db
            )
            val scope = "uid-rev::MER-REV"
            repo.setActiveScope(scope)

            val rev5 = repo.saveOrUpdateDraftResult(
                TransactionDraftEntity(
                    draftUuid = "rev-uuid-1",
                    merchantScopeKey = scope,
                    customerName = "Latest Customer Rev5",
                    quickCollectAmount = 500.0,
                    discountAmount = 25.0,
                    revision = 5L
                ),
                scopeKey = scope
            ).getOrThrow()

            // Stale write with older revision = 2L must NOT overwrite revision 5
            repo.saveOrUpdateDraftResult(
                TransactionDraftEntity(
                    id = rev5.id,
                    draftUuid = "rev-uuid-1",
                    merchantScopeKey = scope,
                    customerName = "Stale Old Rev2",
                    quickCollectAmount = 100.0,
                    discountAmount = 0.0,
                    revision = 2L
                ),
                scopeKey = scope
            )

            val inDb = repo.getDraftById(rev5.id, scope)!!
            assertEquals("Latest Customer Rev5", inDb.customerName)
            assertEquals(500.0, inDb.quickCollectAmount, 0.01)
            assertEquals(25.0, inDb.discountAmount, 0.01)
            assertEquals(5L, inDb.revision)
        } finally {
            db.close()
        }
    }

    @Test
    fun `draft save failure preserves in-memory cart and notes until retry succeeds`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        clearAllPrefs(app)

        val vm = PosViewModel(app)
        vm.signInWithSupabase("savefail_${UUID.randomUUID().toString().take(6)}@test.com", "pass1234")
        awaitCondition { vm.uiState.value.isAuthenticated }
        val scope = vm.uiState.value.activeMerchantScopeKey

        val item = ProductItem(
            id = 888L,
            merchantScopeKey = scope,
            nameGu = "બાસમતી ચોખા",
            nameEn = "Basmati Rice",
            category = "અનાજ",
            sellPrice = 110.0,
            costPrice = 90.0,
            stock = 30.0
        )

        // Initial mutations succeed first
        vm.addToCart(item, 2.0)
        vm.updateDraftCustomerAndNotes("હરેશભાઈ", "સાંજનો ઓર્ડર")
        awaitCondition { vm.uiState.value.draftSaveStatus == "SAVED" && vm.uiState.value.activeDraftId != null }

        // Inject transient persistence error containing a secret on the next draft edit
        vm.repository.simulateNextDraftSaveError = "SQLite I/O busy password=SecretValue123"
        vm.updateDraftDiscountText("20")

        awaitCondition { vm.uiState.value.draftSaveStatus == "FAILED" }
        assertEquals("FAILED", vm.uiState.value.draftSaveStatus)
        assertFalse(vm.uiState.value.draftSaveError.orEmpty().contains("SecretValue123"))
        assertTrue(
            vm.uiState.value.auditLogs.any {
                it.action == com.MyPay.pos.data.model.DraftAuditActions.DRAFT_SAVE_FAILED
            }
        )

        // Crucial: UI cart, customer, notes, and discount MUST NOT be wiped on failure
        assertEquals(2.0, vm.uiState.value.cartItems[888L]?.quantity ?: 0.0, 0.01)
        assertEquals("હરેશભાઈ", vm.uiState.value.pendingBillCustomerName)
        assertEquals("સાંજનો ઓર્ડર", vm.uiState.value.pendingBillNotes)
        assertEquals(20.0, vm.uiState.value.draftDiscountAmount, 0.01)

        // Retry succeeds without losing anything
        vm.retryDraftSave()
        awaitCondition { vm.uiState.value.draftSaveStatus == "SAVED" && vm.uiState.value.activeDraftId != null }
        val persisted = vm.repository.getDraftById(vm.uiState.value.activeDraftId!!, scope)!!
        assertEquals("હરેશભાઈ", persisted.customerName)
        assertEquals(20.0, persisted.discountAmount, 0.01)
    }

    @Test
    fun `merchant switch isolates drafts biometric restores active draft and discarded draft stays discarded`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        clearAllPrefs(app)

        val vm = PosViewModel(app)
        val email = "switch_${UUID.randomUUID().toString().take(6)}@test.com"
        vm.signInWithSupabase(email, "password123")
        awaitCondition { vm.uiState.value.isAuthenticated }

        val (enrolled, _) = vm.enrollLoginMpin("1357", "1357", enableBiometric = true)
        assertTrue(enrolled)

        val merchantA = vm.uiState.value.activeMembership!!
        val scopeA = vm.uiState.value.activeMerchantScopeKey

        vm.updateDraftCustomerAndNotes("Merchant A Party", "A Notes")
        vm.updateQuickCollectText("350")
        awaitCondition {
            val id = vm.uiState.value.activeDraftId ?: return@awaitCondition false
            runBlocking { vm.repository.getDraftById(id, scopeA)?.customerName == "Merchant A Party" }
        }
        val draftAId = vm.uiState.value.activeDraftId!!
        assertTrue(
            vm.uiState.value.auditLogs.any {
                it.action == com.MyPay.pos.data.model.DraftAuditActions.DRAFT_CREATED
            }
        )

        // Switch to Merchant B -> previous composer clears and Merchant A draft stays strictly in scopeA
        val merchantB = MerchantMembership(
            merchantId = "MER-SWITCH-B",
            role = MerchantRole.OWNER,
            isActive = true,
            storeName = "Merchant B Store",
            ownerAuthUserId = vm.uiState.value.authSession!!.authUid
        )
        vm.selectMembership(merchantB, navigateToDashboard = false)
        shadowOf(Looper.getMainLooper()).idle()
        val scopeB = vm.uiState.value.activeMerchantScopeKey
        assertTrue(scopeB.endsWith("::MER-SWITCH-B"))
        assertEquals("", vm.uiState.value.pendingBillCustomerName)
        assertNull(vm.uiState.value.activeDraftId)
        assertEquals(0, vm.repository.getActiveDrafts(scopeB).size)

        // Switch back to Merchant A -> Draft A restores cleanly
        vm.selectMembership(merchantA, navigateToDashboard = false)
        awaitCondition { vm.uiState.value.activeDraftId == draftAId }
        assertEquals("Merchant A Party", vm.uiState.value.pendingBillCustomerName)

        // Logout & Unlock via Biometric Fingerprint -> Draft A still restores!
        vm.logout(clearQuickUnlock = false)
        awaitCondition { !vm.uiState.value.isAuthenticated && !vm.uiState.value.isLoggingOut }
        vm.loginWithBiometricSucceeded()
        awaitCondition {
            vm.uiState.value.isAuthenticated && vm.uiState.value.activeDraftId == draftAId
        }
        assertEquals("Merchant A Party", vm.uiState.value.pendingBillCustomerName)

        // Discard draft -> marked DISCARDED in DB and never restored after logout/restart
        vm.discardDraft(draftAId)
        awaitCondition {
            runBlocking { vm.repository.getDraftById(draftAId, scopeA)?.status == "DISCARDED" }
        }
        assertEquals(0, vm.repository.getActiveDrafts(scopeA).size)

        // Verify draft & security audit trail is populated and contains zero raw secrets/UTRs
        awaitCondition {
            vm.uiState.value.auditLogs.any {
                it.action == com.MyPay.pos.data.model.DraftAuditActions.DRAFT_DISCARDED
            }
        }
        val actions = vm.uiState.value.auditLogs.map { it.action }.toSet()
        assertTrue(actions.contains(com.MyPay.pos.data.model.DraftAuditActions.DRAFT_DISCARDED))
        vm.uiState.value.auditLogs.forEach { entry ->
            assertFalse(entry.targetId.contains("password=", ignoreCase = true))
            assertFalse(entry.targetId.contains("eyJ"))
        }

        vm.logout(clearQuickUnlock = false)
        awaitCondition { !vm.uiState.value.isAuthenticated && !vm.uiState.value.isLoggingOut }
        vm.loginWithBiometricSucceeded()
        awaitCondition { vm.uiState.value.isAuthenticated }
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(vm.uiState.value.activeDraftId)
        assertEquals("", vm.uiState.value.pendingBillCustomerName)
    }

    @Test
    fun `logout is blocked when draft save fails preserving session quick unlock and unsaved composer until save succeeds`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        clearAllPrefs(app)

        val vm = PosViewModel(app)
        vm.signInWithSupabase("p01logout_${UUID.randomUUID().toString().take(6)}@test.com", "password123")
        awaitCondition { vm.uiState.value.isAuthenticated }

        val (mpinOk, _) = vm.enrollLoginMpin("4321", "4321", enableBiometric = false)
        assertTrue(mpinOk)

        val scope = vm.uiState.value.activeMerchantScopeKey
        val item = ProductItem(
            id = 910L,
            merchantScopeKey = scope,
            nameGu = "દૂધ ૧ લિટર",
            nameEn = "Milk 1L",
            category = "ડેરી",
            sellPrice = 66.0,
            costPrice = 58.0,
            stock = 20.0
        )
        vm.addToCart(item, qty = 2.0)
        vm.updateDraftCustomerAndNotes("મહેશભાઈ", "સવારે ડિલિવરી")
        vm.updateDraftDiscountText("12")
        awaitCondition { vm.uiState.value.draftSaveStatus == "SAVED" && vm.uiState.value.activeDraftId != null }

        // Inject draft persistence failure right before logout even with clearQuickUnlock = true
        vm.repository.simulateNextDraftSaveError = "Disk full I/O error password=TopSecret99"
        vm.logout(clearQuickUnlock = true)

        awaitCondition { !vm.uiState.value.isLoggingOut && vm.uiState.value.draftSaveStatus == "FAILED" }

        // Logout MUST be aborted! Session, scope, screen, quick unlock & composer state stay 100% intact
        assertTrue(vm.uiState.value.isAuthenticated)
        assertFalse(vm.uiState.value.isLoggingOut)
        assertFalse(vm.uiState.value.authLoading)
        assertTrue(vm.uiState.value.currentScreen != AppScreen.AUTH_REGISTRATION)
        assertEquals(scope, vm.uiState.value.activeMerchantScopeKey)
        assertTrue(vm.uiState.value.quickUnlockState.isMpinConfigured)
        assertEquals(2.0, vm.uiState.value.cartItems[910L]?.quantity ?: 0.0, 0.01)
        assertEquals("મહેશભાઈ", vm.uiState.value.pendingBillCustomerName)
        assertEquals("સવારે ડિલિવરી", vm.uiState.value.pendingBillNotes)
        assertEquals(12.0, vm.uiState.value.draftDiscountAmount, 0.01)
        assertFalse(vm.uiState.value.draftSaveError.orEmpty().contains("TopSecret99"))

        // Once error clears, calling logout again flushes draft cleanly and completes logout
        vm.logout(clearQuickUnlock = false)
        awaitCondition { !vm.uiState.value.isAuthenticated && !vm.uiState.value.isLoggingOut }
        assertEquals(AppScreen.AUTH_REGISTRATION, vm.uiState.value.currentScreen)
        val savedDrafts = vm.repository.getActiveDrafts(scope)
        assertEquals(1, savedDrafts.size)
        assertEquals("મહેશભાઈ", savedDrafts.first().customerName)
        assertEquals(12.0, savedDrafts.first().discountAmount, 0.01)
    }

    @Test
    fun `insufficient stock blocks both sale and udhar draft conversion without deducting stock or creating transactions`() = runBlocking {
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
                offlineSyncQueueDao = db.offlineSyncQueueDao(),
                transactionDraftDao = db.transactionDraftDao(),
                database = db
            )
            val scope = "uid-stock::MER-STOCK"
            repo.setActiveScope(scope)

            val prodId = repo.insertProduct(
                ProductItem(nameGu = "તેલ ૧ લિટર", nameEn = "Oil 1L", category = "કરિયાણું", sellPrice = 160.0, costPrice = 140.0, stock = 2.0)
            )
            val prod = repo.getProductById(prodId)!!
            val overCart = mapOf(prodId to CartItem(product = prod, quantity = 5.0))

            val saleDraft = repo.saveOrUpdateDraft(
                TransactionDraftEntity(
                    draftUuid = "low-stock-sale-uuid",
                    merchantScopeKey = scope,
                    cartJson = DraftCartCodec.encodeCart(overCart),
                    customerName = "કેતનભાઈ",
                    quickCollectAmount = 800.0,
                    paymentMode = "UPI",
                    transactionType = "SELL"
                ),
                scopeKey = scope
            )!!

            val (saleTx, saleOk) = repo.convertDraftToSaleTransaction(
                draftId = saleDraft.id,
                draftUuid = saleDraft.draftUuid,
                customerName = "કેતનભાઈ",
                amount = 800.0,
                paymentMode = "UPI",
                cartItems = overCart.values.toList()
            )
            assertFalse(saleOk)
            assertNull(saleTx)
            assertEquals("INSUFFICIENT_STOCK", repo.lastConversionErrorCode)
            assertEquals(2.0, repo.getProductById(prodId)!!.stock, 0.01)
            assertEquals(0, repo.getTransactionList().size)
            assertEquals(0, repo.getStockMovementList().size)
            assertEquals("DRAFT", repo.getDraftById(saleDraft.id, scope)?.status)

            val udharDraft = repo.saveOrUpdateDraft(
                TransactionDraftEntity(
                    draftUuid = "low-stock-udhar-uuid",
                    merchantScopeKey = scope,
                    cartJson = DraftCartCodec.encodeCart(overCart),
                    customerName = "દિનેશભાઈ",
                    quickCollectAmount = 800.0,
                    paymentMode = "ઉધાર",
                    transactionType = "UDHAR"
                ),
                scopeKey = scope
            )!!

            val (udharTx, udharOk) = repo.convertDraftToUdharTransaction(
                draftId = udharDraft.id,
                draftUuid = udharDraft.draftUuid,
                customerName = "દિનેશભાઈ",
                amount = 800.0,
                cartItems = overCart.values.toList()
            )
            assertFalse(udharOk)
            assertNull(udharTx)
            assertEquals("INSUFFICIENT_STOCK", repo.lastConversionErrorCode)
            assertEquals(2.0, repo.getProductById(prodId)!!.stock, 0.01)
            assertEquals(0, repo.getTransactionList().size)
            assertEquals(0, repo.getCustomerList().size)
            assertEquals("DRAFT", repo.getDraftById(udharDraft.id, scope)?.status)
        } finally {
            db.close()
        }
    }

    @Test
    fun `multi-item cart rolls back atomically when second item has insufficient stock`() = runBlocking {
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
                offlineSyncQueueDao = db.offlineSyncQueueDao(),
                transactionDraftDao = db.transactionDraftDao(),
                database = db
            )
            val scope = "uid-atomic-stock::MER-ATOMIC"
            repo.setActiveScope(scope)

            val id1 = repo.insertProduct(ProductItem(nameGu = "ઘઉં", nameEn = "Wheat", category = "અનાજ", sellPrice = 40.0, costPrice = 32.0, stock = 10.0))
            val id2 = repo.insertProduct(ProductItem(nameGu = "કાજુ", nameEn = "Cashew", category = "ડ્રાયફ્રુટ", sellPrice = 800.0, costPrice = 650.0, stock = 1.0))
            val p1 = repo.getProductById(id1)!!
            val p2 = repo.getProductById(id2)!!

            val multiCart = mapOf(
                id1 to CartItem(p1, 3.0),
                id2 to CartItem(p2, 4.0) // exceeds p2.stock (1.0)
            )
            val draft = repo.saveOrUpdateDraft(
                TransactionDraftEntity(
                    draftUuid = "multi-atomic-rollback-uuid",
                    merchantScopeKey = scope,
                    cartJson = DraftCartCodec.encodeCart(multiCart),
                    customerName = "પરેશભાઈ",
                    quickCollectAmount = 3320.0
                ),
                scopeKey = scope
            )!!

            val (tx, ok) = repo.convertDraftToSaleTransaction(
                draftId = draft.id,
                draftUuid = draft.draftUuid,
                customerName = "પરેશભાઈ",
                amount = 3320.0,
                paymentMode = "Cash",
                cartItems = multiCart.values.toList()
            )
            assertFalse(ok)
            assertNull(tx)
            assertEquals("INSUFFICIENT_STOCK", repo.lastConversionErrorCode)
            // Item 1 stock MUST remain completely untouched (10.0, NOT 7.0)
            assertEquals(10.0, repo.getProductById(id1)!!.stock, 0.01)
            assertEquals(1.0, repo.getProductById(id2)!!.stock, 0.01)
            assertEquals(0, repo.getTransactionList().size)
            assertEquals(0, repo.getStockMovementList().size)
            assertEquals("DRAFT", repo.getDraftById(draft.id, scope)?.status)
        } finally {
            db.close()
        }
    }

    @Test
    fun `missing or cross-tenant deleted product blocks sale and udhar conversion cleanly`() = runBlocking {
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
                offlineSyncQueueDao = db.offlineSyncQueueDao(),
                transactionDraftDao = db.transactionDraftDao(),
                database = db
            )

            // Tenant A inserts a product, Tenant B tries to bill using Tenant A's product ID or a deleted ID
            val scopeA = "uid-A::MER-A"
            val scopeB = "uid-B::MER-B"
            repo.setActiveScope(scopeA)
            val prodAId = repo.insertProduct(ProductItem(nameGu = "કેસર કેરી", nameEn = "Kesar Mango", category = "ફળ", sellPrice = 200.0, costPrice = 150.0, stock = 20.0))
            val prodA = repo.getProductById(prodAId)!!

            repo.setActiveScope(scopeB)
            val crossTenantCart = mapOf(prodAId to CartItem(prodA, 2.0))
            val draftB = repo.saveOrUpdateDraft(
                TransactionDraftEntity(
                    draftUuid = "missing-prod-sale-uuid",
                    merchantScopeKey = scopeB,
                    cartJson = DraftCartCodec.encodeCart(crossTenantCart),
                    customerName = "B Customer",
                    quickCollectAmount = 400.0
                ),
                scopeKey = scopeB
            )!!

            val (saleTx, saleOk) = repo.convertDraftToSaleTransaction(
                draftId = draftB.id,
                draftUuid = draftB.draftUuid,
                customerName = "B Customer",
                amount = 400.0,
                paymentMode = "Cash",
                cartItems = crossTenantCart.values.toList()
            )
            assertFalse(saleOk)
            assertNull(saleTx)
            assertEquals("PRODUCT_NOT_FOUND", repo.lastConversionErrorCode)
            assertEquals(0, repo.getTransactionList().size)
            assertEquals("DRAFT", repo.getDraftById(draftB.id, scopeB)?.status)

            val (udharTx, udharOk) = repo.convertDraftToUdharTransaction(
                draftId = draftB.id,
                draftUuid = draftB.draftUuid,
                customerName = "B Customer",
                amount = 400.0,
                cartItems = crossTenantCart.values.toList()
            )
            assertFalse(udharOk)
            assertNull(udharTx)
            assertEquals("PRODUCT_NOT_FOUND", repo.lastConversionErrorCode)

            // Tenant A product stock must also remain untouched at 20.0
            repo.setActiveScope(scopeA)
            assertEquals(20.0, repo.getProductById(prodAId)!!.stock, 0.01)
        } finally {
            db.close()
        }
    }

    @Test
    fun `viewmodel addToCart and billing block exceeding stock and preserve composer state`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        clearAllPrefs(app)

        val vm = PosViewModel(app)
        vm.signInWithSupabase("cartstock_${UUID.randomUUID().toString().take(6)}@test.com", "password123")
        awaitCondition { vm.uiState.value.isAuthenticated }
        val scope = vm.uiState.value.activeMerchantScopeKey

        val prodId = vm.repository.insertProduct(
            ProductItem(
                merchantScopeKey = scope,
                nameGu = "ચણા દાળ",
                nameEn = "Chana Dal",
                category = "કરિયાણું",
                sellPrice = 90.0,
                costPrice = 70.0,
                stock = 2.0
            )
        )
        val savedProd = vm.repository.getProductById(prodId)!!

        // Adding 1 + 1 succeeds; adding 3rd unit is blocked
        vm.addToCart(savedProd, 1.0)
        vm.addToCart(savedProd, 1.0)
        assertEquals(2.0, vm.uiState.value.cartItems[prodId]?.quantity ?: 0.0, 0.01)

        vm.addToCart(savedProd, 1.0)
        assertEquals(2.0, vm.uiState.value.cartItems[prodId]?.quantity ?: 0.0, 0.01)
        assertTrue(vm.uiState.value.lastSuccessMessage.orEmpty().isNotBlank())

        // Zero-stock item cannot be added at all
        val outProd = ProductItem(
            id = 9999L,
            merchantScopeKey = scope,
            nameGu = "ખૂટી ગયેલ આઈટમ",
            nameEn = "Out Stock Item",
            category = "કરિયાણું",
            sellPrice = 50.0,
            costPrice = 40.0,
            stock = 0.0
        )
        vm.addToCart(outProd, 1.0)
        assertNull(vm.uiState.value.cartItems[9999L])

        // If stock drops in DB after cart addition, direct cash sale fails and keeps cart/draft intact
        vm.openSellModal()
        vm.repository.adjustStock(prodId, -1.0) // remaining DB stock = 1.0, cart wants 2.0
        vm.completeSaleDirectly("અજયભાઈ", "Cash", "notes")
        awaitCondition { vm.repository.lastConversionErrorCode == "INSUFFICIENT_STOCK" }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2.0, vm.uiState.value.cartItems[prodId]?.quantity ?: 0.0, 0.01)
        assertEquals(0, vm.repository.getTransactionList().size)
        assertEquals(1.0, vm.repository.getProductById(prodId)!!.stock, 0.01)
        assertTrue(vm.uiState.value.isSellModalOpen)
        assertTrue(vm.uiState.value.lastSuccessMessage.orEmpty().startsWith("⚠️"))

        // confirmBillToPos should also block redirect and keep Sell Modal open when cart exceeds latest stock
        val prodCollector = launch(Dispatchers.Unconfined) { vm.allProducts.collect {} }
        try {
            vm.repository.adjustStock(prodId, -1.0) // remaining DB stock = 0.0
            awaitCondition { vm.allProducts.value.firstOrNull { it.id == prodId }?.stock == 0.0 }
            vm.confirmBillToPos(customerName = "અજયભાઈ")
            assertTrue(vm.uiState.value.isSellModalOpen)
            assertTrue(vm.uiState.value.lastSuccessMessage.orEmpty().startsWith("⚠️"))
        } finally {
            prodCollector.cancel()
        }
    }
}
