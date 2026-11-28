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
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.CartItem
import com.MyPay.pos.data.model.CustomerEntity
import com.MyPay.pos.data.model.DailyBookTitleRouter
import com.MyPay.pos.data.model.LedgerAccountingEngine
import com.MyPay.pos.data.model.MerchantMembership
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.SupplierEntity
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.data.repository.PosRepository
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.security.RbacPolicy
import com.MyPay.pos.ui.components.AppOverlayHostLayer
import com.MyPay.pos.ui.components.AppOverlayHostState
import com.MyPay.pos.ui.components.LocalAppOverlayHost
import com.MyPay.pos.ui.components.PosSellModal
import com.MyPay.pos.ui.localization.AppLocalization
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.screens.LedgerScreen
import com.MyPay.pos.ui.theme.MyApplicationTheme
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LedgerAccountingFixesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun buildTestDbAndRepo(): Pair<AppDatabase, PosRepository> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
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
            database = db,
            merchantCatalogDao = db.merchantCatalogDao(),
            bulkImportHistoryDao = db.bulkImportHistoryDao()
        )
        return db to repo
    }

    @Test
    fun `pos and daily book udhar sales both classify as SELL plus udhar and are excluded from rojmel cash purant`() = runBlocking {
        val (db, repo) = buildTestDbAndRepo()
        try {
            repo.setActiveScope("merchant_a::acct_1")
            val prodId = repo.insertProduct(
                ProductItem(
                    nameGu = "તેલ (Oil 1L)",
                    nameEn = "Oil 1L",
                    category = "તેલ",
                    sellPrice = 150.0,
                    costPrice = 130.0,
                    stock = 10.0,
                    unit = "L"
                )
            )
            val prod = repo.getProductById(prodId)!!

            // 1. POS Udhar Sale
            val posUdharTx = repo.processUdharSale(
                customerName = "કિશોરભાઈ",
                amount = 300.0,
                cartItems = listOf(CartItem(prod, 2.0))
            )
            assertEquals("SELL", posUdharTx.type)
            assertEquals("ઉધાર", posUdharTx.paymentMode)
            assertTrue(LedgerAccountingEngine.isCustomerUdharSale(posUdharTx))
            assertFalse(LedgerAccountingEngine.isCashOrUpiFlow(posUdharTx))

            // 2. Daily Book Udhar Sale
            val routing = DailyBookTitleRouter.resolveRoutingForTitle("ઉધાર વેચાણ")
            assertEquals("SELL", routing.routedType)
            val dbUdharRes = repo.addDailyBookEntryAtomic(
                entryTitle = "ઉધાર વેચાણ",
                partyName = "કિશોરભાઈ",
                amount = 200.0,
                routedType = routing.routedType,
                paymentMode = "ઉધાર",
                notes = "Daily book credit sale"
            )
            assertEquals("SELL", dbUdharRes.transaction.type)
            assertEquals("ઉધાર", dbUdharRes.transaction.paymentMode)
            assertTrue(LedgerAccountingEngine.isCustomerUdharSale(dbUdharRes.transaction))
            assertFalse(LedgerAccountingEngine.isCashOrUpiFlow(dbUdharRes.transaction))

            // 3. Also verify legacy BUY row for "ઉધાર વેચાણ" is still recognized as customer udhar sale & excluded from supplier purchase
            val legacyRow = TransactionRecord(
                id = 999L,
                customerName = "કિશોરભાઈ",
                upiRef = "LEG1",
                amount = 100.0,
                type = "BUY",
                paymentMode = "ઉધાર",
                entryTitle = "ઉધાર વેચાણ"
            )
            assertTrue(LedgerAccountingEngine.isCustomerUdharSale(legacyRow))
            assertFalse(LedgerAccountingEngine.isSupplierUdharPurchase(legacyRow))
            assertFalse(LedgerAccountingEngine.isCashOrUpiFlow(legacyRow))

            // 4. Add a Cash sale today (₹450) and verify Rojmel cash purant strictly excludes ₹500 Udhar sales
            val cashSale = repo.processSale(
                customerName = "Walk-in",
                amount = 450.0,
                paymentMode = "Cash"
            )
            assertTrue(LedgerAccountingEngine.isCashOrUpiFlow(cashSale))

            val todayCal = Calendar.getInstance()
            val (start, end) = LedgerAccountingEngine.dayBoundsMillis(todayCal)
            val rojmel = LedgerAccountingEngine.computeRojmelForDay(repo.getTransactionList(), start, end)

            assertEquals(0.0, rojmel.openingBalance, 0.01)
            assertEquals(450.0, rojmel.cashInflow, 0.01)
            assertEquals(0.0, rojmel.cashOutflow, 0.01)
            assertEquals(450.0, rojmel.closingBalance, 0.01)
            assertEquals(500.0, rojmel.todayCreditUdharTotal, 0.01)
            assertEquals(1, rojmel.jamaCashTransactions.size)
            assertEquals(0, rojmel.udharCashTransactions.size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `rojmel carries forward prior day closing balance as next day opening balance`() {
        val day1Cal = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 10, 11, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val day2Cal = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 11, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val transactions = listOf(
            // Day 1: +1000 Cash Sale, -300 Cash Expense, +500 Udhar Sale (excluded) -> Day 1 Closing = +700
            TransactionRecord(
                id = 1, customerName = "C1", upiRef = "R1", amount = 1000.0,
                type = "SELL", paymentMode = "Cash", timestamp = day1Cal.timeInMillis, entryTitle = "વેચાણ આવક"
            ),
            TransactionRecord(
                id = 2, customerName = "Shop Rent", upiRef = "R2", amount = 300.0,
                type = "BUY", paymentMode = "Cash", timestamp = day1Cal.timeInMillis + 1000, entryTitle = "દુકાન ખર્ચ"
            ),
            TransactionRecord(
                id = 3, customerName = "C2", upiRef = "R3", amount = 500.0,
                type = "SELL", paymentMode = "ઉધાર", timestamp = day1Cal.timeInMillis + 2000, entryTitle = "ઉધાર વેચાણ"
            ),
            // Day 2: +400 UPI Collection, -150 Cash Outflow, +250 Udhar Sale (excluded)
            // Expected Day 2: Opening = 700, Inflow = 400, Outflow = 150, Closing = 700 + 400 - 150 = 950, Credit Badge = 250
            TransactionRecord(
                id = 4, customerName = "C2", upiRef = "R4", amount = 400.0,
                type = "SELL", paymentMode = "UPI", timestamp = day2Cal.timeInMillis, entryTitle = "ઉઘરાણી જમા"
            ),
            TransactionRecord(
                id = 5, customerName = "Tea", upiRef = "R5", amount = 150.0,
                type = "BUY", paymentMode = "Cash", timestamp = day2Cal.timeInMillis + 1000, entryTitle = "દુકાન ખર્ચ"
            ),
            TransactionRecord(
                id = 6, customerName = "C3", upiRef = "R6", amount = 250.0,
                type = "SELL", paymentMode = "Credit", timestamp = day2Cal.timeInMillis + 2000, entryTitle = "ઉધાર વેચાણ"
            )
        )

        val (day1Start, day1End) = LedgerAccountingEngine.dayBoundsMillis(day1Cal)
        val rojmelDay1 = LedgerAccountingEngine.computeRojmelForDay(transactions, day1Start, day1End)
        assertEquals(0.0, rojmelDay1.openingBalance, 0.01)
        assertEquals(1000.0, rojmelDay1.cashInflow, 0.01)
        assertEquals(300.0, rojmelDay1.cashOutflow, 0.01)
        assertEquals(700.0, rojmelDay1.closingBalance, 0.01)
        assertEquals(500.0, rojmelDay1.todayCreditUdharTotal, 0.01)

        val (day2Start, day2End) = LedgerAccountingEngine.dayBoundsMillis(day2Cal)
        val rojmelDay2 = LedgerAccountingEngine.computeRojmelForDay(transactions, day2Start, day2End)
        assertEquals(700.0, rojmelDay2.openingBalance, 0.01)
        assertEquals(400.0, rojmelDay2.cashInflow, 0.01)
        assertEquals(150.0, rojmelDay2.cashOutflow, 0.01)
        assertEquals(950.0, rojmelDay2.closingBalance, 0.01)
        assertEquals(250.0, rojmelDay2.todayCreditUdharTotal, 0.01)
    }

    @Test
    fun `customer udhar plus collection nets to zero and cash sales have zero unpaid balance impact`() = runBlocking {
        val (db, repo) = buildTestDbAndRepo()
        try {
            repo.setActiveScope("merchant_a::acct_1")

            // 1. POS Udhar Sale ₹500 to મહેશભાઈ
            val udharTx = repo.processUdharSale(
                customerName = "મહેશભાઈ",
                amount = 500.0,
                customerPhone = "9876543210"
            )
            assertEquals("SELL", udharTx.type)
            assertEquals("ઉધાર", udharTx.paymentMode)

            // 2. Settled Cash Sale ₹350 to મહેશભાઈ (must NOT affect unpaid balance!)
            val cashTx = repo.processSale(
                customerName = "મહેશભાઈ",
                amount = 350.0,
                paymentMode = "Cash",
                customerPhone = "9876543210"
            )
            assertEquals("SELL", cashTx.type)
            assertEquals("Cash", cashTx.paymentMode)

            val custBeforeCollection = db.customerDao().getCustomerListByScope("merchant_a::acct_1").single()
            assertEquals(500.0, custBeforeCollection.udharBalance, 0.01)

            // 3. Collection ₹500 via UPI ("ઉઘરાણી જમા") -> MUST net to ₹0 instead of double-counting SELL+SELL!
            val collRouting = DailyBookTitleRouter.resolveRoutingForTitle("ઉઘરાણી જમા")
            val collRes = repo.addDailyBookEntryAtomic(
                entryTitle = "ઉઘરાણી જમા",
                partyName = "મહેશભાઈ",
                amount = 500.0,
                routedType = collRouting.routedType,
                paymentMode = "UPI",
                notes = "Full udhar settlement",
                partyId = custBeforeCollection.id,
                partyType = "CUSTOMER",
                partyPhone = "9876543210"
            )
            assertEquals("SELL", collRes.transaction.type)
            assertTrue(LedgerAccountingEngine.isCustomerCollection(collRes.transaction))

            val custAfterCollection = db.customerDao().getCustomerListByScope("merchant_a::acct_1").single()
            assertEquals(0.0, custAfterCollection.udharBalance, 0.01)

            // 4. Verify Khatavahi summary matches Parties Tab (₹0 due) & retains ₹350 Cash sale in settled history
            val partyTx = repo.getTransactionList()
            val khatavahi = LedgerAccountingEngine.computePartyLedger(
                partyTransactions = partyTx,
                customer = custAfterCollection,
                supplier = null
            )
            assertFalse(khatavahi.isSupplierAccount)
            assertEquals(500.0, khatavahi.totalUdharOrPayable, 0.01)
            assertEquals(500.0, khatavahi.totalJamaOrPaid, 0.01)
            assertEquals(0.0, khatavahi.netBalanceDue, 0.01)
            assertEquals(1, khatavahi.settledHistoryEntries.size)
            assertEquals(350.0, khatavahi.settledHistoryEntries.single().amount, 0.01)

            // 5. Opening balance reconciliation check (manual ₹1200 opening balance - ₹400 collection = ₹800)
            val openingCust = CustomerEntity(
                id = 55L, merchantScopeKey = "merchant_a::acct_1", name = "જયેશ", udharBalance = 800.0
            )
            val openingCollTx = TransactionRecord(
                id = 77L, customerName = "જયેશ", upiRef = "COL1", amount = 400.0,
                type = "SELL", paymentMode = "UPI", entryTitle = "ઉઘરાણી જમા", partyId = 55L, partyType = "CUSTOMER"
            )
            val reconciled = LedgerAccountingEngine.computePartyLedger(listOf(openingCollTx), customer = openingCust)
            assertEquals(1200.0, reconciled.openingBalance, 0.01)
            assertEquals(800.0, reconciled.netBalanceDue, 0.01)
        } finally {
            db.close()
        }
    }

    @Test
    fun `supplier udhar purchase routes strictly to supplier entity and never creates duplicate customer`() = runBlocking {
        val (db, repo) = buildTestDbAndRepo()
        try {
            repo.setActiveScope("merchant_a::acct_1")

            // 1. Daily Book Supplier Credit Purchase ("માલ ખરીદી" with paymentMode = "ઉધાર")
            val routing = DailyBookTitleRouter.resolveRoutingForTitle("માલ ખરીદી")
            assertEquals("BUY", routing.routedType)

            val creditPurchaseRes = repo.addDailyBookEntryAtomic(
                entryTitle = "માલ ખરીદી",
                partyName = "પટેલ હોલસેલ ટ્રેડર્સ",
                amount = 2500.0,
                routedType = routing.routedType,
                paymentMode = "ઉધાર",
                notes = "Wholesale stock on 15d credit",
                partyPhone = "9825011122"
            )

            assertEquals("BUY", creditPurchaseRes.transaction.type)
            assertEquals("SUPPLIER", creditPurchaseRes.transaction.partyType)
            assertTrue(LedgerAccountingEngine.isSupplierUdharPurchase(creditPurchaseRes.transaction))
            assertFalse(LedgerAccountingEngine.isCustomerUdharSale(creditPurchaseRes.transaction))
            assertNotNull(creditPurchaseRes.updatedSupplier)
            assertEquals(2500.0, creditPurchaseRes.updatedSupplier!!.balanceDue, 0.01)

            // MUST NOT auto-create a duplicate CustomerEntity!
            val customers = db.customerDao().getCustomerListByScope("merchant_a::acct_1")
            assertTrue("Expected zero auto-created customers for supplier credit purchase", customers.isEmpty())

            val suppliers = db.supplierDao().getSupplierListByScope("merchant_a::acct_1")
            assertEquals(1, suppliers.size)
            assertEquals("પટેલ હોલસેલ ટ્રેડર્સ", suppliers.single().name)
            assertEquals(2500.0, suppliers.single().balanceDue, 0.01)

            // 2. Supplier Payment ₹1000 via Bank/UPI decrements Supplier balanceDue to ₹1500
            val paymentRes = repo.addDailyBookEntryAtomic(
                entryTitle = "સપ્લાયર ચુકવણી",
                partyName = "પટેલ હોલસેલ ટ્રેડર્સ",
                amount = 1000.0,
                routedType = "BUY",
                paymentMode = "UPI",
                notes = "Part payment",
                partyId = suppliers.single().id,
                partyType = "SUPPLIER"
            )
            assertTrue(LedgerAccountingEngine.isSupplierPayment(paymentRes.transaction))
            val updatedSup = db.supplierDao().getSupplierById(suppliers.single().id, "merchant_a::acct_1")!!
            assertEquals(1500.0, updatedSup.balanceDue, 0.01)

            // 3. Verify Khatavahi matches Supplier Parties Tab balance (₹1500 payable)
            val supKhatavahi = LedgerAccountingEngine.computePartyLedger(
                partyTransactions = repo.getTransactionList(),
                customer = null,
                supplier = updatedSup
            )
            assertTrue(supKhatavahi.isSupplierAccount)
            assertEquals(2500.0, supKhatavahi.totalUdharOrPayable, 0.01)
            assertEquals(1000.0, supKhatavahi.totalJamaOrPaid, 0.01)
            assertEquals(1500.0, supKhatavahi.netBalanceDue, 0.01)
        } finally {
            db.close()
        }
    }

    @Test
    fun `deleting or editing credit transactions reverses party balances atomically and preserves scope isolation`() = runBlocking {
        val (db, repo) = buildTestDbAndRepo()
        try {
            repo.setActiveScope("merchant_a::acct_1")

            // 1. Customer Udhar Sale ₹600 -> Customer balance = ₹600
            val udharTx = repo.processUdharSale(
                customerName = "નિલેશભાઈ",
                amount = 600.0,
                customerPhone = "9900112233"
            )
            val custId = udharTx.partyId!!
            assertEquals(600.0, db.customerDao().getCustomerById(custId, "merchant_a::acct_1")!!.udharBalance, 0.01)

            // 2. Edit transaction amount from ₹600 -> ₹900 atomically -> Customer balance becomes ₹900
            val editRes = repo.updateTransactionAtomic(udharTx.copy(amount = 900.0))
            assertNotNull(editRes.transaction)
            assertEquals(1, editRes.affectedCustomers.size)
            assertEquals(900.0, db.customerDao().getCustomerById(custId, "merchant_a::acct_1")!!.udharBalance, 0.01)

            // 3. Delete the ₹900 Udhar Sale atomically -> Customer balance reverses back to ₹0
            val delRes = repo.deleteTransactionAtomic(udharTx.id)
            assertNotNull(delRes.transaction)
            assertEquals(1, delRes.affectedCustomers.size)
            assertEquals(0.0, db.customerDao().getCustomerById(custId, "merchant_a::acct_1")!!.udharBalance, 0.01)
            assertTrue(repo.getTransactionList().isEmpty())

            // 4. Supplier Udhar Purchase ₹1800 -> Supplier balanceDue = ₹1800 -> Delete reverses to ₹0
            val supTxRes = repo.addDailyBookEntryAtomic(
                entryTitle = "માલ ખરીદી",
                partyName = "શ્રીજી ડિસ્ટ્રીબ્યુટર્સ",
                amount = 1800.0,
                routedType = "BUY",
                paymentMode = "ઉધાર",
                notes = "Credit stock"
            )
            val supId = supTxRes.updatedSupplier!!.id
            assertEquals(1800.0, db.supplierDao().getSupplierById(supId, "merchant_a::acct_1")!!.balanceDue, 0.01)

            // Scope isolation: another merchant scope cannot delete merchant_a's transaction
            val wrongScopeDel = repo.deleteTransactionAtomic(supTxRes.transaction.id, scopeKey = "merchant_b::acct_2")
            assertEquals(null, wrongScopeDel.transaction)
            assertEquals(1800.0, db.supplierDao().getSupplierById(supId, "merchant_a::acct_1")!!.balanceDue, 0.01)

            // Authorized scope delete reverses Supplier balanceDue back to ₹0
            val supDelRes = repo.deleteTransactionAtomic(supTxRes.transaction.id)
            assertNotNull(supDelRes.transaction)
            assertEquals(1, supDelRes.affectedSuppliers.size)
            assertEquals(0.0, db.supplierDao().getSupplierById(supId, "merchant_a::acct_1")!!.balanceDue, 0.01)

            // RBAC policy check remains intact
            assertEquals(RbacPolicy.PERM_STAFF_MANAGE, RbacPolicy.requiredPermissionForSync("transactions", "DELETE"))
            assertEquals(RbacPolicy.PERM_TRANSACTIONS_CREATE, RbacPolicy.requiredPermissionForSync("transactions", "UPSERT"))
        } finally {
            db.close()
        }
    }

    @Test
    fun `daily book custom date syncs rojmel date and rojmel displays udhar entries while keeping cash purant strictly cash only`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val vm = PosViewModel(app)
        vm.selectMembership(
            MerchantMembership(
                merchantId = "MER-TEST-ROJMEL-SYNC",
                role = MerchantRole.OWNER,
                isActive = true,
                storeName = "Rojmel Test Store",
                category = "Grocery, Kirana (Grocery Store)"
            ),
            navigateToDashboard = false
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(
            "Expected active OWNER membership to have PERM_TRANSACTIONS_CREATE",
            vm.uiState.value.hasPermission(RbacPolicy.PERM_TRANSACTIONS_CREATE)
        )
        val guStrings = AppLocalization.forLanguage("gu")
        val dayDateFormatter = SimpleDateFormat("dd MMM, yyyy (EEE)", Locale.ENGLISH)
        val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val expectedYesterdayLabel = dayDateFormatter.format(yesterdayCal.time).toEnglishDigits()

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                val state by vm.uiState.collectAsState()
                CompositionLocalProvider(
                    LocalAppStrings provides guStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LedgerScreen(viewModel = vm, uiState = state)
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }

        composeRule.waitForIdle()

        // 1. Verify duplicate header "+ Add Entry" button is removed and FAB is displayed
        composeRule.onNodeWithTag("ledger_header_add_entry_button").assertDoesNotExist()
        composeRule.onNodeWithTag("daily_book_add_entry_button").assertIsDisplayed()

        // Navigate Daily Book to Yesterday (custom past date)
        composeRule.onNodeWithTag("daily_book_prev_day_button").performClick()
        composeRule.waitForIdle()

        // 2. Add a Cash Sale (₹1000) on yesterday via AddDailyBookEntryDialog
        composeRule.onNodeWithTag("daily_book_add_entry_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("title_preset_વેચાણ આવક").performScrollTo().performClick()
        composeRule.onNodeWithTag("daily_book_party_input").performScrollTo().performTextInput("રોકડ ગ્રાહક")
        composeRule.onNodeWithTag("daily_book_amount_input").performScrollTo().performTextInput("1000")
        composeRule.onNodeWithTag("save_daily_book_entry_button").performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 6_000) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.allTransactions.value.any { it.customerName == "રોકડ ગ્રાહક" }
        }
        composeRule.waitForIdle()

        // 3. Add an Udhar Credit Sale (₹650) on the same custom date via AddDailyBookEntryDialog
        composeRule.onNodeWithTag("daily_book_add_entry_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("title_preset_ઉધાર વેચાણ").performScrollTo().performClick()
        composeRule.onNodeWithTag("daily_book_party_input").performScrollTo().performTextInput("રમેશભાઈ પટેલ")
        composeRule.onNodeWithTag("daily_book_amount_input").performScrollTo().performTextInput("650")
        composeRule.onNodeWithTag("save_daily_book_entry_button").performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 6_000) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.allTransactions.value.any { it.customerName == "રમેશભાઈ પટેલ" }
        }
        composeRule.waitForIdle()

        // 4. Switch directly to Rojmel tab without changing Rojmel's date manually
        composeRule.onNodeWithTag("tab_ROJMEL").performClick()
        composeRule.waitForIdle()

        // Rojmel date MUST already be synchronized to Yesterday
        composeRule.onNodeWithTag("rojmel_date_label")
            .assertIsDisplayed()
            .assertTextContains(expectedYesterdayLabel)

        // Cash Purant (closingBalance) MUST remain strictly cash-only (₹1000, NOT ₹1650 or ₹350)
        composeRule.onNodeWithTag("rojmel_today_inflow").assertTextContains("₹1000")
        composeRule.onNodeWithTag("rojmel_today_outflow").assertTextContains("₹0")
        composeRule.onNodeWithTag("rojmel_closing_balance").assertTextContains("₹1000")
        composeRule.onNodeWithTag("rojmel_credit_info_badge").assertIsDisplayed()
        composeRule.onNodeWithText("ઉધાર: ₹650").assertIsDisplayed()

        // Both the Cash entry and the non-cash Udhar credit entry MUST be visible in Rojmel
        val cashTx = vm.allTransactions.value.first { it.customerName == "રોકડ ગ્રાહક" }
        val udharTx = vm.allTransactions.value.first { it.customerName == "રમેશભાઈ પટેલ" }
        composeRule.onNodeWithTag("rojmel_entry_${cashTx.id}").assertIsDisplayed()
        composeRule.onNodeWithTag("rojmel_entry_${udharTx.id}").assertIsDisplayed()
        composeRule.onNodeWithText("રમેશભાઈ પટેલ").assertIsDisplayed()
        assertTrue(
            "Expected non-cash badge '(બિન-રોકડ)' on Rojmel Udhar entry",
            composeRule.onAllNodesWithText("(બિન-રોકડ)", substring = true).fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    fun `split bill 5000 as 2200 Cash plus 2800 Udhar maintains exact accounting across Rojmel Khatavahi Parties Sales and Inventory Stock`() = runBlocking {
        val (db, repo) = buildTestDbAndRepo()
        try {
            repo.setActiveScope("merchant_a::acct_1")

            // Seed product with 20 stock @ ₹1,000 each
            val prodId = db.productDao().insertProduct(
                ProductItem(
                    nameGu = "બાસમતી ચોખા (25kg)",
                    nameEn = "Basmati Rice 25kg",
                    category = "અનાજ",
                    costPrice = 850.0,
                    sellPrice = 1000.0,
                    stock = 20.0,
                    unit = "બેગ",
                    merchantScopeKey = "merchant_a::acct_1"
                )
            )
            val savedProd = db.productDao().getProductById(prodId, "merchant_a::acct_1")!!
            val cart = listOf(CartItem(product = savedProd, quantity = 5.0)) // ₹5,000 total

            // Validation guardrails: blank customer, Walk-in customer, invalid split amounts, and invalid mode MUST fail cleanly
            var rejectedWalkIn = false
            try {
                repo.processSplitBillSaleAtomic(
                    customerName = "Walk-in Customer",
                    totalAmount = 5000.0,
                    paidNowAmount = 2200.0,
                    paidMode = "Cash",
                    cartItems = cart
                )
            } catch (_: IllegalArgumentException) {
                rejectedWalkIn = true
            }
            assertTrue("Expected Walk-in customer to be rejected for split Udhar bill", rejectedWalkIn)

            var rejectedFullPaid = false
            try {
                repo.processSplitBillSaleAtomic(
                    customerName = "મહેશભાઈ શાહ",
                    totalAmount = 5000.0,
                    paidNowAmount = 5000.0,
                    paidMode = "Cash",
                    cartItems = cart
                )
            } catch (_: IllegalArgumentException) {
                rejectedFullPaid = true
            }
            assertTrue("Expected paidNow == totalAmount to be rejected", rejectedFullPaid)

            // Stock must remain untouched (20.0) after rejected attempts
            assertEquals(20.0, db.productDao().getProductById(prodId, "merchant_a::acct_1")!!.stock, 0.001)

            // Execute valid ₹5,000 split bill: ₹2,200 Cash + ₹2,800 Udhar
            val split = repo.processSplitBillSaleAtomic(
                customerName = "મહેશભાઈ શાહ",
                totalAmount = 5000.0,
                paidNowAmount = 2200.0,
                paidMode = "Cash",
                cartItems = cart,
                notes = "15 દિવસમાં બાકી આપશે",
                customerPhone = "9825012345"
            )

            // 1. Inventory stock deducted ONCE (20 - 5 = 15, NOT 10)
            val prodAfter = db.productDao().getProductById(prodId, "merchant_a::acct_1")!!
            assertEquals(15.0, prodAfter.stock, 0.001)
            assertEquals(1, split.stockMovements.size)
            assertEquals(-5.0, split.stockMovements.single().quantity, 0.001)

            // 2. Linked transactions share billRef prefix (-P1 and -P2) and exact amounts
            val paidTx = split.paidTransaction
            val udharTx = split.udharTransaction
            assertTrue(paidTx.upiRef.endsWith("-P1"))
            assertTrue(udharTx.upiRef.endsWith("-P2"))
            assertEquals(paidTx.upiRef.removeSuffix("-P1"), udharTx.upiRef.removeSuffix("-P2"))
            assertEquals("SELL", paidTx.type)
            assertEquals("Cash", paidTx.paymentMode)
            assertEquals(2200.0, paidTx.amount, 0.01)
            assertEquals("SELL", udharTx.type)
            assertEquals("ઉધાર", udharTx.paymentMode)
            assertEquals(2800.0, udharTx.amount, 0.01)
            assertEquals(paidTx.partyId, udharTx.partyId)
            assertEquals("CUSTOMER", paidTx.partyType)
            assertEquals("CUSTOMER", udharTx.partyType)
            assertFalse("Paid leg must NOT be classified as a customer Udhar collection", LedgerAccountingEngine.isCustomerCollection(paidTx))
            assertFalse("Paid leg must NOT be classified as an Udhar sale", LedgerAccountingEngine.isCustomerUdharSale(paidTx))
            assertTrue("Udhar leg MUST be classified as a customer Udhar sale", LedgerAccountingEngine.isCustomerUdharSale(udharTx))
            assertEquals(0.0, LedgerAccountingEngine.customerBalanceDelta(paidTx), 0.01)
            assertEquals(2800.0, LedgerAccountingEngine.customerBalanceDelta(udharTx), 0.01)

            // 3. Dashboard / Reports Total Sales = ₹2,200 + ₹2,800 = ₹5,000 exact
            val allTxs = repo.getTransactionList()
            assertEquals(2, allTxs.size)
            assertEquals(5000.0, allTxs.filter { it.type == "SELL" }.sumOf { it.amount }, 0.01)

            // 4. Parties List customer udharBalance = ₹2,800 exact
            val customer = db.customerDao().getCustomerById(split.updatedCustomer!!.id, "merchant_a::acct_1")!!
            assertEquals("મહેશભાઈ શાહ", customer.name)
            assertEquals("9825012345", customer.phone)
            assertEquals(2800.0, customer.udharBalance, 0.01)

            // 5. Rojmel Cash Purant = +₹2,200 exact; Non-Cash Udhar Credit = ₹2,800
            val (dayStart, dayEnd) = LedgerAccountingEngine.dayBoundsMillis(Calendar.getInstance())
            val rojmel = LedgerAccountingEngine.computeRojmelForDay(allTxs, dayStart, dayEnd)
            assertEquals(0.0, rojmel.openingBalance, 0.01)
            assertEquals(2200.0, rojmel.cashInflow, 0.01)
            assertEquals(0.0, rojmel.cashOutflow, 0.01)
            assertEquals(2200.0, rojmel.closingBalance, 0.01)
            assertEquals(2800.0, rojmel.todayCreditUdharTotal, 0.01)
            assertEquals(1, rojmel.jamaCashTransactions.size)
            assertEquals(paidTx.id, rojmel.jamaCashTransactions.single().id)
            assertEquals(1, rojmel.todayCreditTransactions.size)
            assertEquals(udharTx.id, rojmel.todayCreditTransactions.single().id)

            // 6. Khatavahi Party Ledger: opening = ₹0, Udhar = ₹2,800, Collections = ₹0, Net Due = ₹2,800, Settled = [paidTx]
            val khatavahi = LedgerAccountingEngine.computePartyLedger(
                partyTransactions = allTxs,
                customer = customer,
                supplier = null
            )
            assertFalse(khatavahi.isSupplierAccount)
            assertEquals(0.0, khatavahi.openingBalance, 0.01)
            assertEquals(2800.0, khatavahi.totalUdharOrPayable, 0.01)
            assertEquals(0.0, khatavahi.totalJamaOrPaid, 0.01)
            assertEquals(2800.0, khatavahi.netBalanceDue, 0.01)
            assertEquals(1, khatavahi.debitEntries.size)
            assertEquals(udharTx.id, khatavahi.debitEntries.single().id)
            assertTrue(khatavahi.creditEntries.isEmpty())
            assertEquals(1, khatavahi.settledHistoryEntries.size)
            assertEquals(paidTx.id, khatavahi.settledHistoryEntries.single().id)
        } finally {
            db.close()
        }
    }

    @Test
    fun `PosSellModal split payment UI submits 5000 bill as 2200 UPI plus 2800 Udhar with zero mismatch`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val vm = PosViewModel(app)
        vm.selectMembership(
            MerchantMembership(
                merchantId = "MER-TEST-SPLIT-UI",
                role = MerchantRole.OWNER,
                isActive = true,
                storeName = "Split Test Store",
                category = "Grocery, Kirana (Grocery Store)"
            ),
            navigateToDashboard = false
        )
        shadowOf(Looper.getMainLooper()).idle()
        vm.openSellModal()
        shadowOf(Looper.getMainLooper()).idle()

        val guStrings = AppLocalization.forLanguage("gu")

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                val state by vm.uiState.collectAsState()
                val products by vm.allProducts.collectAsState()
                val customers by vm.allCustomers.collectAsState()
                @Suppress("UNUSED_VARIABLE")
                val transactions by vm.allTransactions.collectAsState()
                CompositionLocalProvider(
                    LocalAppStrings provides guStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PosSellModal(
                            isOpen = state.isSellModalOpen,
                            products = products,
                            cartItems = state.cartItems,
                            savedCustomers = customers,
                            onAddToCart = { item, qty -> vm.addToCart(item, qty) },
                            onRemoveFromCart = { id -> vm.removeFromCart(id) },
                            onProceedUdhar = { _, _, _, _, _ -> },
                            onCompleteSaleDirectly = { _, _, _, _, _, _ -> },
                            onCompleteSplitSale = { customer, paidNow, paidMode, notes, phone, partyId, manualAmt ->
                                vm.completeSplitSale(
                                    customerName = customer,
                                    paidNowAmount = paidNow,
                                    paidMode = paidMode,
                                    notes = notes,
                                    customerPhone = phone,
                                    partyId = partyId,
                                    manualAmount = manualAmt
                                )
                            },
                            onDismiss = { vm.closeSellModal() }
                        )
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }

        composeRule.waitForIdle()

        // Enter customer name & ₹5,000 manual bill amount
        composeRule.onNodeWithTag("bill_customer_name_input").performScrollTo().performTextInput("કિશોરભાઈ પટેલ")
        composeRule.onNodeWithTag("bill_manual_amount_input").performScrollTo().performTextInput("5000")
        composeRule.waitForIdle()

        // Expand Part Cash/UPI + Part Udhar section
        composeRule.onNodeWithTag("split_payment_toggle_switch").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Enter ₹2,200 Paid Now and switch mode to UPI
        composeRule.onNodeWithTag("split_paid_now_input").performScrollTo().performTextInput("2200")
        composeRule.onNodeWithTag("split_mode_UPI").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Verify live Remaining Udhar pill shows ₹2800
        composeRule.onNodeWithTag("split_remaining_udhar_badge")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("₹2800")

        // Submit Split Bill
        composeRule.onNodeWithTag("save_split_bill_button").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 6_000) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.allTransactions.value.count { it.customerName == "કિશોરભાઈ પટેલ" } == 2
        }
        composeRule.waitForIdle()

        val txs = vm.allTransactions.value.filter { it.customerName == "કિશોરભાઈ પટેલ" }
        assertEquals(2, txs.size)
        assertEquals(5000.0, txs.sumOf { it.amount }, 0.01)
        val paidTx = txs.first { it.paymentMode == "UPI" }
        val udharTx = txs.first { it.paymentMode == "ઉધાર" }
        assertEquals(2200.0, paidTx.amount, 0.01)
        assertEquals(2800.0, udharTx.amount, 0.01)

        val cust = vm.allCustomers.value.first { it.name == "કિશોરભાઈ પટેલ" }
        assertEquals(2800.0, cust.udharBalance, 0.01)

        val (dayStart, dayEnd) = LedgerAccountingEngine.dayBoundsMillis(Calendar.getInstance())
        val rojmel = LedgerAccountingEngine.computeRojmelForDay(txs, dayStart, dayEnd)
        assertEquals(2200.0, rojmel.cashInflow, 0.01)
        assertEquals(2200.0, rojmel.closingBalance, 0.01)
        assertEquals(2800.0, rojmel.todayCreditUdharTotal, 0.01)

        val khatavahi = LedgerAccountingEngine.computePartyLedger(txs, customer = cust)
        assertEquals(0.0, khatavahi.openingBalance, 0.01)
        assertEquals(2800.0, khatavahi.netBalanceDue, 0.01)
    }
}
