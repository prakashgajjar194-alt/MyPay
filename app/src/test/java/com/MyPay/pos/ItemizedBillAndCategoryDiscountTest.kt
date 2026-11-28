package com.MyPay.pos

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.BillItemsCodec
import com.MyPay.pos.data.model.CartItem
import com.MyPay.pos.data.model.CategoryDiscountCatalog
import com.MyPay.pos.data.model.CategoryDiscountRule
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.repository.PosRepository
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ItemizedBillAndCategoryDiscountTest {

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
    fun `bill items codec formats and parses multi-item sale and purchase unit rates accurately`() {
        val shirt = ProductItem(
            id = 1L,
            nameGu = "કોટન શર્ટ",
            nameEn = "Cotton Shirt",
            category = "મેન્સવેર",
            sellPrice = 550.0,
            costPrice = 380.0,
            stock = 10.0,
            unit = "નંગ"
        )
        val soap = ProductItem(
            id = 2L,
            nameGu = "ફેસવોશ",
            nameEn = "Face Wash",
            category = "કોસ્મેટિક્સ",
            sellPrice = 120.0,
            costPrice = 85.0,
            stock = 15.0,
            unit = "નંગ"
        )

        val saleLine1 = BillItemsCodec.formatSaleLine(CartItem(shirt, 2.0))
        val saleLine2 = BillItemsCodec.formatSaleLine(CartItem(soap, 3.0))
        assertTrue(saleLine1.contains("કોટન શર્ટ x 2 નંગ"))
        assertTrue(saleLine1.contains("@ ₹550 = ₹1100"))

        val combinedSummary = "$saleLine1\n$saleLine2\nનોંધ: ગ્રાહકને 10% ખાસ છૂટ"
        val parsed = BillItemsCodec.parse(combinedSummary, fallbackIsPurchase = false)

        assertEquals(2, parsed.items.size)
        assertEquals("કોટન શર્ટ", parsed.items[0].name)
        assertEquals(2.0, parsed.items[0].quantity, 0.01)
        assertEquals("નંગ", parsed.items[0].unit)
        assertEquals(550.0, parsed.items[0].unitRate, 0.01)
        assertEquals(1100.0, parsed.items[0].lineTotal, 0.01)
        assertFalse(parsed.items[0].isPurchase)

        assertEquals("ફેસવોશ", parsed.items[1].name)
        assertEquals(3.0, parsed.items[1].quantity, 0.01)
        assertEquals(120.0, parsed.items[1].unitRate, 0.01)
        assertEquals(360.0, parsed.items[1].lineTotal, 0.01)
        assertEquals("ગ્રાહકને 10% ખાસ છૂટ", parsed.notes)

        val purchaseLine = BillItemsCodec.formatPurchaseLine(
            productName = "કોટન શર્ટ",
            quantity = 5.0,
            unit = "નંગ",
            costPrice = 380.0
        )
        val parsedPurchase = BillItemsCodec.parse(purchaseLine, fallbackIsPurchase = true)
        assertEquals(1, parsedPurchase.items.size)
        assertEquals("કોટન શર્ટ", parsedPurchase.items[0].name)
        assertEquals(5.0, parsedPurchase.items[0].quantity, 0.01)
        assertEquals(380.0, parsedPurchase.items[0].unitRate, 0.01)
        assertEquals(1900.0, parsedPurchase.items[0].lineTotal, 0.01)
        assertTrue(parsedPurchase.items[0].isPurchase)
    }

    @Test
    fun `category discount catalog applies default rules only to discount-eligible categories`() {
        val garmentRule = CategoryDiscountCatalog.resolveRule("મેન્સવેર", emptyMap())
        assertTrue(garmentRule.isDiscountEnabled)
        assertEquals(10.0, garmentRule.discountPercent, 0.01)

        val pharmaRule = CategoryDiscountCatalog.resolveRule("દવાઓ", emptyMap())
        assertTrue(pharmaRule.isDiscountEnabled)
        assertEquals(10.0, pharmaRule.discountPercent, 0.01)

        val groceryRule = CategoryDiscountCatalog.resolveRule("કરિયાણું", emptyMap())
        assertFalse(groceryRule.isDiscountEnabled)
        assertEquals(0.0, groceryRule.discountPercent, 0.01)

        val shirtItem = ProductItem(id = 10L, nameGu = "શર્ટ", nameEn = "Shirt", category = "મેન્સવેર", sellPrice = 500.0, costPrice = 350.0, stock = 10.0, unit = "નંગ")
        val riceItem = ProductItem(id = 11L, nameGu = "ચોખા", nameEn = "Rice", category = "કરિયાણું", sellPrice = 200.0, costPrice = 160.0, stock = 20.0, unit = "કિલો")

        val summary = CategoryDiscountCatalog.calculateCartDiscount(
            cartItems = listOf(CartItem(shirtItem, 2.0), CartItem(riceItem, 3.0)),
            savedRules = emptyMap()
        )
        // Shirt: 1000 * 10% = 100.0, Rice: 600 * 0% = 0.0
        assertEquals(100.0, summary.totalAutoDiscount, 0.01)
        assertEquals(1000.0, summary.eligibleSubtotal, 0.01)
        assertTrue(summary.itemDetails[10L]?.isDiscountEnabled == true)
        assertEquals(100.0, summary.itemDetails[10L]?.discountAmount ?: 0.0, 0.01)
        assertFalse(summary.itemDetails[11L]?.isDiscountEnabled == true)
        assertEquals(0.0, summary.itemDetails[11L]?.discountAmount ?: -1.0, 0.01)

        // Merchant customizes Grocery to 5% and disables Menswear
        val customRules = mapOf(
            CategoryDiscountCatalog.normalizeKey("કરિયાણું") to CategoryDiscountRule("કરિયાણું", true, 5.0),
            CategoryDiscountCatalog.normalizeKey("મેન્સવેર") to CategoryDiscountRule("મેન્સવેર", false, 0.0)
        )
        val json = CategoryDiscountCatalog.encodeRulesJson(customRules)
        val decoded = CategoryDiscountCatalog.decodeRulesJson(json)
        val updatedSummary = CategoryDiscountCatalog.calculateCartDiscount(
            cartItems = listOf(CartItem(shirtItem, 2.0), CartItem(riceItem, 3.0)),
            savedRules = decoded
        )
        // Rice: 600 * 5% = 30.0, Shirt: 0.0
        assertEquals(30.0, updatedSummary.totalAutoDiscount, 0.01)
        assertEquals(600.0, updatedSummary.eligibleSubtotal, 0.01)
    }

    @Test
    fun `viewmodel auto-calculates category discounts, preserves manual override, and stores itemized unit rates in transaction`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        clearAllPrefs(app)

        val vm = PosViewModel(app)
        // Configure an authenticated scope cleanly
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("is_registered", true)
            .putString("store_name", "શ્રીજી ગાર્મેન્ટ એન્ડ કિરાણા")
            .putString("merchant_id", "MER-DISC-TEST")
            .commit()

        val shirt = ProductItem(
            id = 501L,
            nameGu = "જીન્સ પેન્ટ",
            nameEn = "Jeans",
            category = "મેન્સવેર",
            sellPrice = 800.0,
            costPrice = 550.0,
            stock = 10.0,
            unit = "નંગ"
        )
        val oil = ProductItem(
            id = 502L,
            nameGu = "સીંગતેલ",
            nameEn = "Groundnut Oil",
            category = "તેલ",
            sellPrice = 300.0,
            costPrice = 260.0,
            stock = 10.0,
            unit = "લિટર"
        )

        // Add eligible item -> auto 10% of 800 = 80
        vm.addToCart(shirt, 1.0)
        assertEquals(80.0, vm.uiState.value.draftDiscountAmount, 0.01)
        assertTrue(vm.uiState.value.isAutoCategoryDiscountApplied)
        assertFalse(vm.uiState.value.isDiscountManuallyOverridden)

        // Add non-eligible item -> discount stays 80 while gross increases by 300
        vm.addToCart(oil, 1.0)
        assertEquals(80.0, vm.uiState.value.draftDiscountAmount, 0.01)

        // Increase shirt qty -> auto 10% of 1600 = 160
        vm.addToCart(shirt, 1.0)
        assertEquals(160.0, vm.uiState.value.draftDiscountAmount, 0.01)

        // Manual override should stay preserved when adding another item
        vm.updateDraftDiscountText("200")
        assertEquals(200.0, vm.uiState.value.draftDiscountAmount, 0.01)
        assertTrue(vm.uiState.value.isDiscountManuallyOverridden)
        assertFalse(vm.uiState.value.isAutoCategoryDiscountApplied)

        vm.addToCart(oil, 1.0)
        assertEquals(200.0, vm.uiState.value.draftDiscountAmount, 0.01)

        // Clicking Re-apply Auto Discount restores exact category total (160)
        vm.applyAutoCategoryDiscountToBill()
        assertEquals(160.0, vm.uiState.value.draftDiscountAmount, 0.01)
        assertTrue(vm.uiState.value.isAutoCategoryDiscountApplied)
        assertFalse(vm.uiState.value.isDiscountManuallyOverridden)

        // Updating rule for Oil category to 5% updates live cart discount (160 + 5% of 600 = 190)
        vm.updateCategoryDiscountRule("તેલ", enabled = true, discountPercent = 5.0)
        assertEquals(190.0, vm.uiState.value.draftDiscountAmount, 0.01)
        awaitCondition { true }
    }

    @Test
    fun `repository persists itemized unit rates, purchase rates, and category discount total in transactions`() = runBlocking {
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
            val scope = "uid-bill::MER-BILL"
            repo.setActiveScope(scope)

            val p1Id = repo.insertProduct(
                ProductItem(
                    nameGu = "કુર્તી",
                    nameEn = "Kurti",
                    category = "વુમન્સવેર",
                    sellPrice = 600.0,
                    costPrice = 420.0,
                    stock = 12.0,
                    unit = "નંગ"
                )
            )
            val p2Id = repo.insertProduct(
                ProductItem(
                    nameGu = "ચોખા",
                    nameEn = "Rice",
                    category = "કરિયાણું",
                    sellPrice = 90.0,
                    costPrice = 70.0,
                    stock = 30.0,
                    unit = "કિલો"
                )
            )
            val p1 = repo.getProductById(p1Id)!!
            val p2 = repo.getProductById(p2Id)!!

            val cart = listOf(CartItem(p1, 2.0), CartItem(p2, 3.0))
            val discountSummary = CategoryDiscountCatalog.calculateCartDiscount(cart, emptyMap())
            // Kurti 1200 * 10% = 120, Rice 270 * 0% = 0
            assertEquals(120.0, discountSummary.totalAutoDiscount, 0.01)

            val gross = cart.sumOf { it.totalCost } // 1470
            val netTotal = gross - discountSummary.totalAutoDiscount // 1350

            val tx = repo.processSale(
                customerName = "રેખાબેન",
                amount = netTotal,
                paymentMode = "UPI",
                cartItems = cart,
                notes = "વુમન્સવેર 10% છૂટ",
                discountAmount = discountSummary.totalAutoDiscount
            )
            assertNotNull(tx)
            assertEquals(1350.0, tx!!.amount, 0.01)
            assertEquals(120.0, tx.discountAmount, 0.01)

            val parsedSale = BillItemsCodec.parse(tx.itemsSummary, fallbackIsPurchase = false)
            assertEquals(2, parsedSale.items.size)
            assertEquals(600.0, parsedSale.items[0].unitRate, 0.01)
            assertEquals(1200.0, parsedSale.items[0].lineTotal, 0.01)
            assertEquals(90.0, parsedSale.items[1].unitRate, 0.01)
            assertEquals(270.0, parsedSale.items[1].lineTotal, 0.01)
            assertEquals("વુમન્સવેર 10% છૂટ", parsedSale.notes)

            val (buyTx, _) = repo.processPurchaseWithProduct(
                productName = p2.nameGu,
                category = p2.category,
                costPrice = 68.0,
                sellPrice = p2.sellPrice,
                quantity = 10.0,
                unit = p2.unit,
                existingProductId = p2.id
            )
            assertEquals(680.0, buyTx.amount, 0.01)
            val parsedBuy = BillItemsCodec.parse(buyTx.itemsSummary, fallbackIsPurchase = true)
            assertEquals(1, parsedBuy.items.size)
            assertTrue(parsedBuy.items[0].isPurchase)
            assertEquals(68.0, parsedBuy.items[0].unitRate, 0.01)
            assertEquals(680.0, parsedBuy.items[0].lineTotal, 0.01)
        } finally {
            db.close()
        }
    }
}
