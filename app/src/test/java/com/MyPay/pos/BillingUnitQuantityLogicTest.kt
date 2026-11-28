package com.MyPay.pos

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.BillItemsCodec
import com.MyPay.pos.data.model.BillingUnitCatalog
import com.MyPay.pos.data.model.BillingUnitFamily
import com.MyPay.pos.data.model.CartItem
import com.MyPay.pos.data.model.DraftCartCodec
import com.MyPay.pos.data.model.MerchantProfile
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.StoreTaxConfig
import com.MyPay.pos.data.model.TaxCalculator
import com.MyPay.pos.data.model.TransactionTaxRecord
import com.MyPay.pos.data.repository.PosRepository
import com.MyPay.pos.security.BluetoothThermalPrinterHelper
import com.MyPay.pos.ui.components.buildInvoicePrintHtml
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class BillingUnitQuantityLogicTest {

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

    @Test
    fun `kg presets include all gram and kilogram options with exact proportional base quantities`() {
        assertEquals(BillingUnitFamily.WEIGHT_KG, BillingUnitCatalog.classifyUnitFamily("કિલો (kg)"))
        assertEquals(BillingUnitFamily.WEIGHT_KG, BillingUnitCatalog.classifyUnitFamily("Kg"))

        val presets = BillingUnitCatalog.presetsForUnit("કિલો (Kg)")
        val labels = presets.map { it.label }

        val expectedGrams = listOf(
            "50 gm", "100 gm", "150 gm", "200 gm", "250 gm",
            "300 gm", "400 gm", "500 gm", "750 gm"
        )
        val expectedKgs = listOf(
            "1 Kg", "1.5 Kg", "2 Kg", "2.5 Kg", "3 Kg", "3.5 Kg", "4 Kg", "5 Kg",
            "10 Kg", "15 Kg", "20 Kg", "25 Kg", "30 Kg", "35 Kg", "40 Kg",
            "50 Kg", "60 Kg", "70 Kg", "80 Kg", "90 Kg", "100 Kg"
        )
        assertEquals(expectedGrams + expectedKgs, labels)

        val p500g = presets.first { it.label == "500 gm" }
        assertEquals(0.5, p500g.baseQuantity, 0.0001)
        assertEquals(25.0, BillingUnitCatalog.calculateLineTotal(50.0, p500g.baseQuantity), 0.01)

        val p150g = presets.first { it.label == "150 gm" }
        assertEquals(0.15, p150g.baseQuantity, 0.0001)
        assertEquals(7.5, BillingUnitCatalog.calculateLineTotal(50.0, p150g.baseQuantity), 0.01)

        val p100kg = presets.first { it.label == "100 Kg" }
        assertEquals(100.0, p100kg.baseQuantity, 0.0001)
        assertEquals(5000.0, BillingUnitCatalog.calculateLineTotal(50.0, p100kg.baseQuantity), 0.01)
    }

    @Test
    fun `litre presets include all ml and litre options with exact proportional base quantities`() {
        assertEquals(BillingUnitFamily.VOLUME_LITRE, BillingUnitCatalog.classifyUnitFamily("લિટર (ltr)"))
        assertEquals(BillingUnitFamily.VOLUME_LITRE, BillingUnitCatalog.classifyUnitFamily("Litre"))

        val presets = BillingUnitCatalog.presetsForUnit("લિટર (Litre)")
        val labels = presets.map { it.label }

        val expectedMl = listOf("50 ml", "100 ml", "200 ml", "250 ml", "500 ml", "750 ml")
        val expectedLtr = listOf(
            "1 Ltr", "1.5 Ltr", "2 Ltr", "2.5 Ltr", "3 Ltr", "4 Ltr", "5 Ltr",
            "10 Ltr", "15 Ltr", "20 Ltr", "25 Ltr", "30 Ltr", "40 Ltr", "50 Ltr"
        )
        assertEquals(expectedMl + expectedLtr, labels)

        val p250ml = presets.first { it.label == "250 ml" }
        assertEquals(0.25, p250ml.baseQuantity, 0.0001)
        assertEquals(15.0, BillingUnitCatalog.calculateLineTotal(60.0, p250ml.baseQuantity), 0.01)

        val p50ml = presets.first { it.label == "50 ml" }
        assertEquals(0.05, p50ml.baseQuantity, 0.0001)
        assertEquals(3.0, BillingUnitCatalog.calculateLineTotal(60.0, p50ml.baseQuantity), 0.01)
    }

    @Test
    fun `count presets for Tin, Pcs, Box provide standard counts and manual input supports custom values above presets`() {
        for (unit in listOf("ડબ્બો (Tin)", "નંગ (Pcs)", "બોક્સ (Box)")) {
            assertEquals(BillingUnitFamily.COUNT, BillingUnitCatalog.classifyUnitFamily(unit))
            val presets = BillingUnitCatalog.presetsForUnit(unit)
            assertEquals(
                listOf(1.0, 2.0, 3.0, 4.0, 5.0, 10.0, 15.0, 20.0, 25.0, 50.0),
                presets.map { it.baseQuantity }
            )
        }

        // Manual input > 100 Kg
        val over100Kg = BillingUnitCatalog.parseManualQuantity("125", "કિલો (Kg)")
        assertNotNull(over100Kg)
        assertEquals(125.0, over100Kg!!.baseQuantity, 0.0001)
        assertEquals("Kg", over100Kg.displayUnit)
        assertEquals(6250.0, BillingUnitCatalog.calculateLineTotal(50.0, over100Kg.baseQuantity), 0.01)

        // Manual input > 50 Litre
        val over50Ltr = BillingUnitCatalog.parseManualQuantity("65.5", "લિટર (Litre)")
        assertNotNull(over50Ltr)
        assertEquals(65.5, over50Ltr!!.baseQuantity, 0.0001)
        assertEquals("Ltr", over50Ltr.displayUnit)
        assertEquals(3930.0, BillingUnitCatalog.calculateLineTotal(60.0, over50Ltr.baseQuantity), 0.01)

        // Manual sub-unit typing (including Gujarati digits)
        val customGrams = BillingUnitCatalog.parseManualQuantity("૩૫૦ gm", "કિલો (Kg)")
        assertNotNull(customGrams)
        assertEquals(0.35, customGrams!!.baseQuantity, 0.0001)
        assertEquals(350.0, customGrams.displayQuantity, 0.0001)
        assertEquals("gm", customGrams.displayUnit)
        assertEquals(17.5, BillingUnitCatalog.calculateLineTotal(50.0, customGrams.baseQuantity), 0.01)

        val customMl = BillingUnitCatalog.parseManualQuantity("175 ml", "લિટર (Litre)")
        assertNotNull(customMl)
        assertEquals(0.175, customMl!!.baseQuantity, 0.0001)
        assertEquals(175.0, customMl.displayQuantity, 0.0001)
        assertEquals("ml", customMl.displayUnit)
        assertEquals(10.5, BillingUnitCatalog.calculateLineTotal(60.0, customMl.baseQuantity), 0.01)
    }

    @Test
    fun `viewmodel auto-sets unit from master, allows manual override, preserves draft metadata, and computes proportional totals`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        clearAllPrefs(app)
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("is_registered", true)
            .putString("store_name", "શ્રીજી કિરાણા")
            .putString("merchant_id", "MER-UNIT-TEST")
            .commit()

        val vm = PosViewModel(app)
        val sugar = ProductItem(
            id = 901L,
            nameGu = "ખાંડ",
            nameEn = "Sugar",
            category = "કરિયાણું",
            sellPrice = 50.0,
            costPrice = 42.0,
            stock = 200.0,
            unit = "કિલો (kg)"
        )
        val oil = ProductItem(
            id = 902L,
            nameGu = "સીંગતેલ",
            nameEn = "Groundnut Oil",
            category = "તેલ",
            sellPrice = 60.0,
            costPrice = 52.0,
            stock = 100.0,
            unit = "લિટર (ltr)"
        )

        // 1. Auto-set unit from item master on add
        vm.addToCart(sugar, 1.0)
        val initialSugar = vm.uiState.value.cartItems[901L]!!
        assertEquals("કિલો (kg)", initialSugar.effectiveUnit)
        assertEquals(50.0, initialSugar.totalCost, 0.01)

        // 2. Select 500 gm -> 50 * 0.5 = ₹25
        vm.updateCartItemUnitAndQuantity(
            product = sugar,
            selectedUnit = "કિલો (kg)",
            baseQuantity = 0.5,
            displayQuantity = 500.0,
            displayUnitLabel = "gm"
        )
        val halfKgSugar = vm.uiState.value.cartItems[901L]!!
        assertEquals(0.5, halfKgSugar.quantity, 0.0001)
        assertEquals(500.0, halfKgSugar.effectiveDisplayQuantity, 0.0001)
        assertEquals("gm", halfKgSugar.effectiveDisplayUnit)
        assertEquals(25.0, halfKgSugar.totalCost, 0.01)

        // 3. Add oil & pick 250 ml -> 60 * 0.25 = ₹15 (total = ₹40)
        vm.addToCart(oil, 1.0)
        vm.updateCartItemUnitAndQuantity(
            product = oil,
            selectedUnit = "લિટર (ltr)",
            baseQuantity = 0.25,
            displayQuantity = 250.0,
            displayUnitLabel = "ml"
        )
        assertEquals(40.0, vm.uiState.value.quickCollectAmount, 0.01)

        // 4. DraftCodec round-trip preserves selectedUnit, displayQuantity, and displayUnitLabel
        val encoded = DraftCartCodec.encodeCart(vm.uiState.value.cartItems)
        val decoded = DraftCartCodec.decodeCart(encoded)
        assertEquals(2, decoded.size)
        assertEquals(0.5, decoded[901L]!!.quantity, 0.0001)
        assertEquals(500.0, decoded[901L]!!.effectiveDisplayQuantity, 0.0001)
        assertEquals("gm", decoded[901L]!!.effectiveDisplayUnit)
        assertEquals(25.0, decoded[901L]!!.totalCost, 0.01)
        assertEquals(250.0, decoded[902L]!!.effectiveDisplayQuantity, 0.0001)
        assertEquals("ml", decoded[902L]!!.effectiveDisplayUnit)
        assertEquals(15.0, decoded[902L]!!.totalCost, 0.01)

        // 5. Manual unit override (change Oil from Litre to Tin with qty 2 -> ₹120)
        vm.updateCartItemUnitAndQuantity(
            product = oil,
            selectedUnit = "ડબ્બો (Tin)",
            baseQuantity = 2.0,
            displayQuantity = 2.0,
            displayUnitLabel = "Tin"
        )
        val tinOil = vm.uiState.value.cartItems[902L]!!
        assertEquals("ડબ્બો (Tin)", tinOil.effectiveUnit)
        assertEquals("Tin", tinOil.effectiveDisplayUnit)
        assertEquals(120.0, tinOil.totalCost, 0.01)
        assertEquals(145.0, vm.uiState.value.quickCollectAmount, 0.01)
    }

    @Test
    fun `sale persistence deducts fractional base stock and bill display plus invoice print show exact sub-unit labels`() = runBlocking {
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
            val scope = "uid-unit::MER-UNIT"
            repo.setActiveScope(scope)

            val sugarId = repo.insertProduct(
                ProductItem(
                    nameGu = "ખાંડ",
                    nameEn = "Sugar",
                    category = "કરિયાણું",
                    sellPrice = 50.0,
                    costPrice = 42.0,
                    stock = 10.0,
                    unit = "કિલો (kg)"
                )
            )
            val oilId = repo.insertProduct(
                ProductItem(
                    nameGu = "સીંગતેલ",
                    nameEn = "Oil",
                    category = "તેલ",
                    sellPrice = 60.0,
                    costPrice = 52.0,
                    stock = 5.0,
                    unit = "લિટર (ltr)"
                )
            )
            val sugar = repo.getProductById(sugarId)!!
            val oil = repo.getProductById(oilId)!!

            val cart = listOf(
                CartItem(
                    product = sugar,
                    quantity = 0.5,
                    selectedUnit = "કિલો (kg)",
                    displayQuantity = 500.0,
                    displayUnitLabel = "gm"
                ),
                CartItem(
                    product = oil,
                    quantity = 0.25,
                    selectedUnit = "લિટર (ltr)",
                    displayQuantity = 250.0,
                    displayUnitLabel = "ml"
                )
            )

            val total = cart.sumOf { it.totalCost }
            assertEquals(40.0, total, 0.01)

            val tx = repo.processSale(
                customerName = "મહેશભાઈ",
                amount = total,
                paymentMode = "Cash",
                cartItems = cart
            )
            assertNotNull(tx)
            assertEquals(40.0, tx!!.amount, 0.01)
            assertTrue("Expected 500 gm in itemsSummary: ${tx.itemsSummary}", tx.itemsSummary.contains("500 gm"))
            assertTrue("Expected 250 ml in itemsSummary: ${tx.itemsSummary}", tx.itemsSummary.contains("250 ml"))

            // Stock deducted in base units: 10.0 - 0.5 = 9.5 Kg, 5.0 - 0.25 = 4.75 Ltr
            assertEquals(9.5, repo.getProductById(sugarId)!!.stock, 0.001)
            assertEquals(4.75, repo.getProductById(oilId)!!.stock, 0.001)

            // Parsed bill summary preserves display unit labels and exact totals
            val parsed = BillItemsCodec.parse(tx.itemsSummary)
            assertEquals(2, parsed.items.size)
            assertEquals(500.0, parsed.items[0].quantity, 0.01)
            assertEquals("gm", parsed.items[0].unit)
            assertEquals(25.0, parsed.items[0].lineTotal, 0.01)
            assertEquals(250.0, parsed.items[1].quantity, 0.01)
            assertEquals("ml", parsed.items[1].unit)
            assertEquals(15.0, parsed.items[1].lineTotal, 0.01)

            // Tax breakdown & print HTML & Bluetooth thermal receipt all show "500 gm" and "250 ml"
            val taxBreakdown = TaxCalculator.calculateCartTax(
                cartItems = cart,
                manualAmount = 0.0,
                discountAmount = 0.0,
                productTaxMap = emptyMap(),
                storeTaxConfig = StoreTaxConfig(isGstEnabled = false),
                localizedName = { it.nameEn }
            )
            assertEquals(40.0, taxBreakdown.finalPayableTotal, 0.01)
            assertEquals("gm", taxBreakdown.itemLines[0].unit)
            assertEquals(500.0, taxBreakdown.itemLines[0].quantity, 0.01)
            assertEquals(25.0, taxBreakdown.itemLines[0].lineTotalWithTax, 0.01)

            val taxRecord = TransactionTaxRecord(
                txKey = tx.upiRef,
                invoiceNumber = "INV-101",
                taxableAmount = taxBreakdown.taxableAmount,
                itemLines = taxBreakdown.itemLines
            )
            val profile = MerchantProfile(
                storeName = "Hidden Store",
                shopAddress = "Rajkot",
                mobileNumber = "9898989898"
            )

            for (template in listOf("PREMIUM", "THERMAL", "BASIC")) {
                val html = buildInvoicePrintHtml(
                    template = template,
                    accentColorHex = 0xFF0F766EL,
                    invoiceNo = "INV-101",
                    dateText = "25 Nov 2026",
                    merchantProfile = profile,
                    customerName = "Maheshbhai",
                    customerPhone = "",
                    customerGstin = "",
                    taxRecord = taxRecord,
                    totalAmount = 40.0,
                    isUdhar = false,
                    footerNote = "Thank you"
                )
                if (template == "THERMAL") {
                    assertTrue("Template $template must show 500 gm", html.contains("500 gm"))
                    assertTrue("Template $template must show 250 ml", html.contains("250 ml"))
                } else {
                    assertTrue("Template $template must show 500 g (0.5 kg)", html.contains("500 g (0.5 kg)"))
                    assertTrue("Template $template must show 250 ml (0.25 Litre)", html.contains("250 ml (0.25 Litre)"))
                }
            }

            val escPosText = String(
                BluetoothThermalPrinterHelper.buildEscPosThermalBytes(
                    invoiceNo = "INV-101",
                    dateText = "25 Nov 2026",
                    merchantProfile = profile,
                    customerName = "Maheshbhai",
                    customerPhone = "",
                    customerGstin = "",
                    taxRecord = taxRecord,
                    totalAmount = 40.0,
                    isUdhar = false,
                    footerNote = "Thank you"
                ),
                Charsets.UTF_8
            )
            assertTrue("Thermal receipt must show 500 gm", escPosText.contains("500 gm"))
            assertTrue("Thermal receipt must show 250 ml", escPosText.contains("250 ml"))
        } finally {
            db.close()
        }
    }

    @Test
    fun `unit-smart picker presets, formatQuantityWithSubUnit, and setCartItemQuantity cover kg, litre, and tin including manual over-limit values`() {
        // 1. Verify picker preset lists
        assertEquals(
            listOf("50 g", "100 g", "150 g", "200 g", "250 g", "500 g", "750 g"),
            BillingUnitCatalog.pickerGramPresets.map { it.label }
        )
        assertEquals(
            listOf(
                "1 kg", "1.5 kg", "2 kg", "2.5 kg", "3 kg", "3.5 kg", "4 kg", "5 kg",
                "10 kg", "15 kg", "20 kg", "25 kg", "30 kg", "35 kg", "40 kg", "50 kg",
                "60 kg", "70 kg", "80 kg", "90 kg", "100 kg"
            ),
            BillingUnitCatalog.pickerKgPresets.map { it.label }
        )
        assertEquals(
            listOf("50 ml", "100 ml", "200 ml", "250 ml", "500 ml", "750 ml"),
            BillingUnitCatalog.pickerMlPresets.map { it.label }
        )
        assertEquals(
            listOf(
                "1 L", "1.5 L", "2 L", "2.5 L", "3 L", "4 L", "5 L",
                "10 L", "15 L", "20 L", "25 L", "30 L", "40 L", "50 L"
            ),
            BillingUnitCatalog.pickerLitrePresets.map { it.label }
        )
        assertEquals(
            listOf(0.5, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 10.0, 12.0, 15.0, 20.0, 25.0, 30.0, 50.0, 100.0),
            BillingUnitCatalog.pickerDiscretePresetsForUnit("ડબ્બો (Tin)").map { it.baseQuantity }
        )

        // 2. Verify formatQuantityWithSubUnit formatting
        assertEquals("500 g (0.5 kg)", BillItemsCodec.formatQuantityWithSubUnit(0.5, "kg"))
        assertEquals("500 g (0.5 kg)", BillItemsCodec.formatQuantityWithSubUnit(500.0, "gm"))
        assertEquals("250 ml (0.25 Litre)", BillItemsCodec.formatQuantityWithSubUnit(0.25, "Litre"))
        assertEquals("250 ml (0.25 Litre)", BillItemsCodec.formatQuantityWithSubUnit(250.0, "ml"))
        assertEquals("25 kg", BillItemsCodec.formatQuantityWithSubUnit(25.0, "કિલો (Kg)"))
        assertEquals("2 Tin", BillItemsCodec.formatQuantityWithSubUnit(2.0, "ડબ્બો (Tin)"))

        // 3. Verify PosViewModel.setCartItemQuantity for kg, Litre, and Tin (including >100 kg / >50 L / >100 Tin & decimal stock validation)
        val app = ApplicationProvider.getApplicationContext<Application>()
        clearAllPrefs(app)
        app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("is_registered", true)
            .putString("store_name", "શ્રીજી કિરાણા")
            .putString("merchant_id", "MER-SMART-QTY")
            .commit()

        val vm = PosViewModel(app)
        val rice = ProductItem(
            id = 911L,
            nameGu = "ચોખા",
            nameEn = "Rice",
            category = "કરિયાણું",
            sellPrice = 50.0,
            costPrice = 40.0,
            stock = 200.5,
            unit = "kg"
        )
        val milk = ProductItem(
            id = 912L,
            nameGu = "દૂધ",
            nameEn = "Milk",
            category = "ડેરી",
            sellPrice = 60.0,
            costPrice = 50.0,
            stock = 80.0,
            unit = "Litre"
        )
        val oilTin = ProductItem(
            id = 913L,
            nameGu = "તેલનો ડબ્બો",
            nameEn = "Oil Tin",
            category = "તેલ",
            sellPrice = 2400.0,
            costPrice = 2200.0,
            stock = 150.0,
            unit = "Tin"
        )

        // 500 g (0.5 kg) @ ₹50/kg = ₹25.0
        vm.setCartItemQuantity(rice, 0.5)
        val riceHalf = vm.uiState.value.cartItems[911L]!!
        assertEquals(0.5, riceHalf.quantity, 1e-6)
        assertEquals(25.0, riceHalf.totalCost, 0.01)
        assertEquals(500.0, riceHalf.effectiveDisplayQuantity, 0.01)
        assertEquals("gm", riceHalf.effectiveDisplayUnit)

        // Manual > 100 kg (125 kg @ ₹50/kg = ₹6250.0)
        vm.setCartItemQuantity(rice, 125.0)
        assertEquals(6250.0, vm.uiState.value.cartItems[911L]!!.totalCost, 0.01)

        // Exceeds fractional stock (201.0 > 200.5) -> rejected cleanly with "200.5" (NOT truncated to "200")
        vm.setCartItemQuantity(rice, 201.0)
        assertEquals(125.0, vm.uiState.value.cartItems[911L]!!.quantity, 1e-6)
        assertTrue(
            "Insufficient stock message must display fractional 200.5: ${vm.uiState.value.lastSuccessMessage}",
            vm.uiState.value.lastSuccessMessage?.contains("200.5") == true
        )

        // Litre preset (250 ml = 0.25 L @ ₹60/L = ₹15.0) and manual > 50 L (65 L @ ₹60/L = ₹3900.0)
        vm.setCartItemQuantity(milk, 0.25)
        assertEquals(15.0, vm.uiState.value.cartItems[912L]!!.totalCost, 0.01)
        vm.setCartItemQuantity(milk, 65.0)
        assertEquals(3900.0, vm.uiState.value.cartItems[912L]!!.totalCost, 0.01)

        // Tin preset (0.5 Tin = ₹1200.0) and manual > 100 Tin (120 Tin = ₹288000.0)
        vm.setCartItemQuantity(oilTin, 0.5)
        assertEquals(1200.0, vm.uiState.value.cartItems[913L]!!.totalCost, 0.01)
        vm.setCartItemQuantity(oilTin, 120.0)
        assertEquals(288000.0, vm.uiState.value.cartItems[913L]!!.totalCost, 0.01)

        // Format sale line remains parsable by BillItemsCodec.parse
        val saleLine = BillItemsCodec.formatSaleLine(riceHalf)
        val parsed = BillItemsCodec.parse(saleLine)
        assertEquals(1, parsed.items.size)
        assertEquals(500.0, parsed.items[0].quantity, 0.01)
        assertEquals(25.0, parsed.items[0].lineTotal, 0.01)
    }
}
