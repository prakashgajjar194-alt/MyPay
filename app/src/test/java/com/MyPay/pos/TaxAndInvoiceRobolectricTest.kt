package com.MyPay.pos

import android.Manifest
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.FileOutputStream
import com.MyPay.pos.data.model.BillItemTaxLine
import com.MyPay.pos.data.model.CartItem
import com.MyPay.pos.data.model.GstTaxCatalog
import com.MyPay.pos.data.model.MerchantProfile
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.ProductTaxMeta
import com.MyPay.pos.data.model.ProductTaxMetaCodec
import com.MyPay.pos.data.model.ShopCatalogItem
import com.MyPay.pos.data.model.ShopMasterCatalog
import com.MyPay.pos.data.model.StoreTaxConfig
import com.MyPay.pos.data.model.StoreTaxConfigCodec
import com.MyPay.pos.data.model.TaxCalculator
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.data.model.TransactionTaxRecord
import com.MyPay.pos.data.model.TransactionTaxRecordCodec
import com.MyPay.pos.security.AppPermissionsManager
import com.MyPay.pos.security.BluetoothThermalPrinterHelper
import com.MyPay.pos.security.PairedBluetoothPrinter
import com.MyPay.pos.ui.components.buildInvoicePrintHtml
import com.MyPay.pos.ui.components.computeInSampleSize
import com.MyPay.pos.ui.components.decodeSampledThumbnail
import com.MyPay.pos.ui.components.drawBasicInvoiceCanvas
import com.MyPay.pos.ui.components.drawPremiumInvoiceCanvas
import com.MyPay.pos.ui.components.drawThermalInvoiceCanvas
import com.MyPay.pos.ui.components.persistItemPhotoToInternalStorage
import com.MyPay.pos.ui.screens.buildBusinessReportPrintHtml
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
class TaxAndInvoiceRobolectricTest {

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

    private inline fun awaitCondition(timeoutMs: Long = 8_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(25)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `gst tax catalog defines all 10 slabs with expected cgst sgst igst breakdowns`() {
        val expectedRates = listOf(0.0, 0.1, 0.25, 3.0, 5.0, 6.0, 7.5, 12.0, 18.0, 28.0)
        assertEquals(expectedRates.size, GstTaxCatalog.slabs.size)
        assertEquals(expectedRates, GstTaxCatalog.slabs.map { it.ratePercent })

        assertEquals("No GST", GstTaxCatalog.breakdownLabel(0.0))
        assertEquals("2.5% CGST + 2.5% SGST/UT GST ; 5% IGST", GstTaxCatalog.breakdownLabel(5.0))
        assertEquals("9% CGST + 9% SGST/UT GST ; 18% IGST", GstTaxCatalog.breakdownLabel(18.0))
        assertEquals("14% CGST + 14% SGST/UT GST ; 28% IGST", GstTaxCatalog.breakdownLabel(28.0))
    }

    @Test
    fun `tax calculator splits tax included prices adds tax excluded amounts and handles intra vs inter state`() {
        // 1. Tax-included 18% GST on 1180 -> Taxable 1000, GST 180 (CGST 90 + SGST 90), Total 1180
        val intraIncl = TaxCalculator.calculateLineTax(
            productId = 1L,
            name = "Cooking Oil",
            hsnCode = "1507",
            unit = "ltr",
            quantity = 1.0,
            unitRate = 1180.0,
            lineNetAmountBeforeExtraTax = 1180.0,
            gstPercent = 18.0,
            taxIncluded = true,
            isInterState = false
        )
        assertEquals(1000.0, intraIncl.taxableAmount, 0.01)
        assertEquals(180.0, intraIncl.gstAmount, 0.01)
        assertEquals(90.0, intraIncl.cgstAmount, 0.01)
        assertEquals(90.0, intraIncl.sgstAmount, 0.01)
        assertEquals(0.0, intraIncl.igstAmount, 0.01)
        assertEquals(1180.0, intraIncl.lineTotalWithTax, 0.01)

        // 2. Tax-excluded 12% GST inter-state on 500 -> Taxable 500, IGST 60, Total 560
        val interExcl = TaxCalculator.calculateLineTax(
            productId = 2L,
            name = "Hardware Tool",
            hsnCode = "8205",
            unit = "pcs",
            quantity = 1.0,
            unitRate = 500.0,
            lineNetAmountBeforeExtraTax = 500.0,
            gstPercent = 12.0,
            taxIncluded = false,
            isInterState = true
        )
        assertEquals(500.0, interExcl.taxableAmount, 0.01)
        assertEquals(60.0, interExcl.gstAmount, 0.01)
        assertEquals(0.0, interExcl.cgstAmount, 0.01)
        assertEquals(0.0, interExcl.sgstAmount, 0.01)
        assertEquals(60.0, interExcl.igstAmount, 0.01)
        assertEquals(560.0, interExcl.lineTotalWithTax, 0.01)

        // 3. Multi-item cart breakdown with proportional discount and mixed tax-included / tax-excluded items
        val p1 = ProductItem(id = 10L, nameGu = "Item A", nameEn = "Item A", category = "કરિયાણું", sellPrice = 118.0, costPrice = 90.0, stock = 10.0, unit = "pcs")
        val p2 = ProductItem(id = 20L, nameGu = "Item B", nameEn = "Item B", category = "કરિયાણું", sellPrice = 200.0, costPrice = 150.0, stock = 10.0, unit = "pcs")
        val taxMap = mapOf(
            "id::10" to ProductTaxMeta(itemKey = "id::10", productId = 10L, gstPercent = 18.0, taxIncluded = true, hsnCode = "1001"),
            "id::20" to ProductTaxMeta(itemKey = "id::20", productId = 20L, gstPercent = 5.0, taxIncluded = false, hsnCode = "1002")
        )
        val cart = listOf(CartItem(p1, 1.0), CartItem(p2, 1.0)) // gross = 318
        val cfg = StoreTaxConfig(isGstEnabled = true, defaultGstPercent = 0.0, supplyType = "INTRA_STATE")
        val breakdown = TaxCalculator.calculateCartTax(
            cartItems = cart,
            manualAmount = 0.0,
            discountAmount = 0.0,
            productTaxMap = taxMap,
            storeTaxConfig = cfg
        )
        assertEquals(318.0, breakdown.grossSubtotal, 0.01)
        assertEquals(300.0, breakdown.taxableAmount, 0.01) // 100 + 200
        assertEquals(18.0, breakdown.includedTaxInBill, 0.01)
        assertEquals(10.0, breakdown.extraTaxToAddToBill, 0.01) // 5% of 200
        assertEquals(28.0, breakdown.totalGstAmount, 0.01)
        assertEquals(328.0, breakdown.finalPayableTotal, 0.01) // 318 + 10 extra tax
    }

    @Test
    fun `amount to words and slab report builder handle indian numbering and legacy zero tax rows`() {
        assertEquals("Zero rupees only", TaxCalculator.amountToEnglishWords(0.0))
        assertEquals("Five Hundred rupees only", TaxCalculator.amountToEnglishWords(500.0))
        assertEquals("Twelve Thousand Three Hundred Forty Five rupees only", TaxCalculator.amountToEnglishWords(12345.0))
        assertEquals("Two Lakh Fifty Thousand rupees only", TaxCalculator.amountToEnglishWords(250000.0))
        assertEquals("One Crore rupees only", TaxCalculator.amountToEnglishWords(10000000.0))

        val txs = listOf(
            TransactionRecord(id = 1L, customerName = "C1", upiRef = "REF1", amount = 1050.0, type = "SELL", paymentMode = "UPI"),
            TransactionRecord(id = 2L, customerName = "C2", upiRef = "REF2", amount = 500.0, type = "SELL", paymentMode = "Cash"),
            TransactionRecord(id = 3L, customerName = "Sup", upiRef = "BUY1", amount = 900.0, type = "BUY", paymentMode = "Cash")
        )
        val taxRecords = mapOf(
            "REF1" to TransactionTaxRecord(
                txKey = "REF1",
                invoiceNumber = "INV-1",
                taxableAmount = 1000.0,
                cgstAmount = 25.0,
                sgstAmount = 25.0,
                totalGstAmount = 50.0,
                itemLines = listOf(
                    BillItemTaxLine(
                        productId = 1L,
                        name = "Tea",
                        gstPercent = 5.0,
                        taxableAmount = 1000.0,
                        cgstAmount = 25.0,
                        sgstAmount = 25.0,
                        gstAmount = 50.0,
                        lineTotalWithTax = 1050.0
                    )
                )
            )
        )

        val rows = TaxCalculator.buildSlabReportRows(txs, taxRecords)
        assertEquals(2, rows.size)
        val zeroRow = rows.first { it.gstPercent == 0.0 }
        val fiveRow = rows.first { it.gstPercent == 5.0 }
        assertEquals(500.0, zeroRow.taxableAmount, 0.01)
        assertEquals(0.0, zeroRow.totalTaxAmount, 0.01)
        assertEquals(1, zeroRow.invoiceCount)

        assertEquals(1000.0, fiveRow.taxableAmount, 0.01)
        assertEquals(25.0, fiveRow.cgstAmount, 0.01)
        assertEquals(25.0, fiveRow.sgstAmount, 0.01)
        assertEquals(50.0, fiveRow.totalTaxAmount, 0.01)
        assertEquals(1, fiveRow.invoiceCount)
    }

    @Test
    fun `tax codecs and catalog item json serialization preserve all fields accurately`() {
        val metaMap = mapOf(
            "id::77" to ProductTaxMeta(
                itemKey = "id::77",
                productId = 77L,
                gstPercent = 18.0,
                taxIncluded = false,
                hsnCode = "8504",
                primaryUnit = "નંગ (pcs)",
                secondaryUnit = "બોક્સ (box)",
                conversionRate = 12.0,
                openingStockDateMillis = 1730000000000L,
                photoUri = "file:///data/user/0/com.MyPay.pos/files/item_photos/item.jpg"
            )
        )
        val decodedMeta = ProductTaxMetaCodec.decodeMap(ProductTaxMetaCodec.encodeMap(metaMap))
        assertEquals(metaMap["id::77"], decodedMeta["id::77"])

        val storeCfg = StoreTaxConfig(
            isGstEnabled = true,
            defaultGstPercent = 12.0,
            defaultTaxIncluded = false,
            supplyType = "INTER_STATE",
            applyDefaultGstToAllItems = true,
            invoicePrefix = "GST",
            nextInvoiceNumber = 42,
            defaultInvoiceTemplate = "THERMAL",
            invoiceThemeColorHex = 0xFF0F766EL
        )
        val decodedCfg = StoreTaxConfigCodec.decode(StoreTaxConfigCodec.encode(storeCfg))
        assertEquals(storeCfg, decodedCfg)

        val txMap = mapOf(
            "UPI-99" to TransactionTaxRecord(
                txKey = "UPI-99",
                invoiceNumber = "GST-42",
                customerGstin = "24AABCU9603R1ZM",
                taxableAmount = 1000.0,
                igstAmount = 180.0,
                totalGstAmount = 180.0,
                gstRateSummary = "18%",
                isInterState = true,
                itemLines = listOf(
                    BillItemTaxLine(
                        productId = 77L,
                        name = "Adapter",
                        hsnCode = "8504",
                        unit = "pcs",
                        quantity = 2.0,
                        unitRate = 500.0,
                        gstPercent = 18.0,
                        taxIncluded = false,
                        taxableAmount = 1000.0,
                        igstAmount = 180.0,
                        gstAmount = 180.0,
                        lineTotalWithTax = 1180.0
                    )
                )
            )
        )
        val decodedTxMap = TransactionTaxRecordCodec.decodeMap(TransactionTaxRecordCodec.encodeMap(txMap))
        assertEquals(txMap["UPI-99"], decodedTxMap["UPI-99"])

        val customCatalogItem = ShopCatalogItem(
            id = "cust_1",
            nameGu = "ટેસ્ટ આઇટમ",
            nameEn = "Test Item",
            category = "કરિયાણું",
            sellPrice = 120.0,
            costPrice = 95.0,
            unit = "નંગ (pcs)",
            defaultStock = 25.0,
            minStockAlert = 5.0,
            isCustom = true,
            gstPercent = 5.0,
            taxIncluded = false,
            hsnCode = "1905",
            secondaryUnit = "બોક્સ (box)",
            conversionRate = 10.0,
            openingStockDateMillis = 1730000000000L,
            photoUri = "content://photo/1"
        )
        val decodedCatalog = ShopMasterCatalog.decodeCustomItemsJson(
            ShopMasterCatalog.encodeCustomItemsJson(listOf(customCatalogItem))
        )
        assertEquals(1, decodedCatalog.size)
        assertEquals(customCatalogItem, decodedCatalog.first())
    }

    @Test
    fun `viewmodel persists gst setup computes bill extra gst and records invoice number sequentially`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        clearAllPrefs(app)

        val vm = PosViewModel(app)
        vm.registerStore(
            storeName = "રાધે સુપર માર્કેટ",
            ownerName = "કિશોરભાઈ",
            mobileNumber = "9825223119",
            email = "radhe@test.com",
            upiId = "radhe@okicici",
            category = "Grocery, Kirana (Grocery Store)"
        )
        awaitCondition { vm.repository.getProductList().isNotEmpty() }

        vm.updateStoreTaxConfig(
            StoreTaxConfig(
                isGstEnabled = true,
                defaultGstPercent = 5.0,
                defaultTaxIncluded = false,
                supplyType = "INTRA_STATE",
                applyDefaultGstToAllItems = false,
                invoicePrefix = "INV",
                nextInvoiceNumber = 1
            ),
            showToast = false
        )

        val addResult = vm.addCustomItemToCatalogList(
            nameGu = "પ્રીમિયમ ઘી 1L",
            nameEn = "Premium Ghee 1L",
            category = "કરિયાણું",
            sellPrice = 500.0,
            costPrice = 430.0,
            unit = "બોટલ (bottle)",
            defaultStock = 20.0,
            minStockAlert = 4.0,
            alsoAddToInventory = true,
            gstPercent = 12.0,
            taxIncluded = false,
            hsnCode = "0405",
            secondaryUnit = "બોક્સ (box)",
            conversionRate = 6.0
        )
        assertTrue(addResult.first)
        awaitCondition { vm.repository.getProductList().any { it.nameGu == "પ્રીમિયમ ઘી 1L" } }

        val product = vm.repository.getProductList().first { it.nameGu == "પ્રીમિયમ ઘી 1L" }
        val resolvedMeta = TaxCalculator.resolveProductMeta(product, vm.uiState.value.productTaxMap)
        assertNotNull(resolvedMeta)
        assertEquals(12.0, resolvedMeta!!.gstPercent, 0.01)
        assertFalse(resolvedMeta.taxIncluded)
        assertEquals("0405", resolvedMeta.hsnCode)

        // Add 1 qty to cart -> price 500 + 12% extra GST (60) = 560 final total
        vm.addToCart(product)
        shadowOf(Looper.getMainLooper()).idle()

        vm.completeSaleDirectly(
            customerName = "Kishorbhai Surat",
            paymentMode = "UPI",
            customerPhone = "9825223119"
        )
        awaitCondition {
            vm.uiState.value.txTaxRecords.isNotEmpty() &&
                vm.repository.getTransactionList().any { it.customerName == "Kishorbhai Surat" }
        }

        val txs = vm.repository.getTransactionList()
        val savedTx = txs.firstOrNull { it.customerName == "Kishorbhai Surat" }
        assertNotNull(
            "Expected Kishorbhai Surat tx; err=${vm.repository.lastConversionErrorCode}, msg=${vm.uiState.value.lastSuccessMessage}, txs=${txs.map { it.customerName }}",
            savedTx
        )
        assertEquals(560.0, savedTx!!.amount, 0.01)

        val txTax = vm.uiState.value.txTaxRecords[savedTx.upiRef]
            ?: vm.uiState.value.txTaxRecords["id::${savedTx.id}"]
        assertNotNull(txTax)
        assertEquals("INV-1", txTax!!.invoiceNumber)
        assertEquals(500.0, txTax.taxableAmount, 0.01)
        assertEquals(30.0, txTax.cgstAmount, 0.01)
        assertEquals(30.0, txTax.sgstAmount, 0.01)
        assertEquals(60.0, txTax.totalGstAmount, 0.01)
        assertEquals(2, vm.uiState.value.storeTaxConfig.nextInvoiceNumber)

        // Updating invoice details (e.g., Customer GSTIN) persists cleanly
        vm.updateTransactionTaxRecord(savedTx, txTax.copy(customerGstin = "24AAACR5055K1Z1"))
        val updatedTax = vm.uiState.value.txTaxRecords[savedTx.upiRef]
        assertEquals("24AAACR5055K1Z1", updatedTax?.customerGstin)

        // Reload ViewModel and ensure config + tax records persist
        shadowOf(Looper.getMainLooper()).idle()
        val reloadedVm = PosViewModel(app)
        awaitCondition {
            reloadedVm.uiState.value.storeTaxConfig.nextInvoiceNumber == 2 &&
                reloadedVm.uiState.value.txTaxRecords[savedTx.upiRef]?.customerGstin == "24AAACR5055K1Z1"
        }
        assertEquals(2, reloadedVm.uiState.value.storeTaxConfig.nextInvoiceNumber)
        assertEquals("24AAACR5055K1Z1", reloadedVm.uiState.value.txTaxRecords[savedTx.upiRef]?.customerGstin)
    }

    @Test
    fun `invoice print html and pdf match premium thermal and basic templates without exposing storeName`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val secretStoreName = "SECRET_PRIVATE_STORE_TITLE"
        val profile = MerchantProfile(
            storeName = secretStoreName,
            ownerName = "Kishorbhai",
            mobileNumber = "9825223119",
            shopAddress = "Nathpura 385560",
            gstNumber = "24AABCU9603R1ZM"
        )
        val taxRecord = TransactionTaxRecord(
            txKey = "REF-100",
            invoiceNumber = "INV-1",
            customerGstin = "24AAACR5055K1Z1",
            taxableAmount = 476.19,
            cgstAmount = 11.90,
            sgstAmount = 11.91,
            totalGstAmount = 23.81,
            isInterState = false,
            itemLines = listOf(
                BillItemTaxLine(
                    productId = 1L,
                    name = "Groundnut Oil 1L",
                    hsnCode = "1508",
                    unit = "ltr",
                    quantity = 2.0,
                    unitRate = 250.0,
                    gstPercent = 5.0,
                    taxIncluded = true,
                    taxableAmount = 476.19,
                    cgstAmount = 11.90,
                    sgstAmount = 11.91,
                    gstAmount = 23.81,
                    lineTotalWithTax = 500.0
                )
            )
        )

        val premiumHtml = buildInvoicePrintHtml(
            template = "PREMIUM",
            accentColorHex = 0xFF0F766EL,
            invoiceNo = "INV-1",
            dateText = "17 Nov 2026",
            merchantProfile = profile,
            customerName = "Kishorbhai Surat",
            customerPhone = "9825223119",
            customerGstin = "24AAACR5055K1Z1",
            taxRecord = taxRecord,
            totalAmount = 500.0,
            isUdhar = false,
            footerNote = "Thank you for the business."
        )
        assertTrue(premiumHtml.contains("-webkit-print-color-adjust: exact !important;"))
        assertTrue(premiumHtml.contains("#0F766E"))
        assertTrue(premiumHtml.contains("Bill and Ship To"))
        assertTrue(premiumHtml.contains("class=\"stamp\">PAID</div>"))
        assertTrue(premiumHtml.contains("AUTHORISED SIGNATURE"))
        assertTrue(premiumHtml.contains("THIS IS A DIGITALLY CREATED INVOICE"))
        assertTrue(premiumHtml.contains("CGST"))
        assertTrue(premiumHtml.contains("SGST / UT GST"))
        assertFalse("Store name must never appear in invoice print HTML", premiumHtml.contains(secretStoreName))

        val thermalHtml = buildInvoicePrintHtml(
            template = "THERMAL",
            accentColorHex = 0xFFDC2626L,
            invoiceNo = "INV-1",
            dateText = "17 Nov 2026",
            merchantProfile = profile,
            customerName = "Kishorbhai Surat",
            customerPhone = "9825223119",
            customerGstin = "",
            taxRecord = taxRecord,
            totalAmount = 500.0,
            isUdhar = true,
            footerNote = "Thank you for the business."
        )
        assertTrue(thermalHtml.contains("size: 58mm auto"))
        assertTrue(thermalHtml.contains("monospace"))
        assertTrue(thermalHtml.contains("Net Amount 500"))
        assertTrue(thermalHtml.contains("UDHAR ₹500"))
        assertFalse(thermalHtml.contains(secretStoreName))

        val basicHtml = buildInvoicePrintHtml(
            template = "BASIC",
            accentColorHex = 0xFFDC2626L,
            invoiceNo = "INV-1",
            dateText = "17 Nov 2026",
            merchantProfile = profile,
            customerName = "Kishorbhai Surat",
            customerPhone = "9825223119",
            customerGstin = "",
            taxRecord = taxRecord,
            totalAmount = 500.0,
            isUdhar = false,
            footerNote = "Thank you for the business."
        )
        assertTrue(basicHtml.contains("border: 2px solid #1E293B"))
        assertTrue(basicHtml.contains("Total Amount"))
        assertFalse(basicHtml.contains("class=\"stamp\""))
        assertFalse(basicHtml.contains(secretStoreName))

        // Verify all 3 PDF Canvas drawers execute cleanly without errors (both PAID & UDHAR)
        val a4Bitmap = Bitmap.createBitmap(595, 842, Bitmap.Config.ARGB_8888)
        drawPremiumInvoiceCanvas(
            c = Canvas(a4Bitmap),
            accentColorHex = 0xFF0F766EL,
            invoiceNo = "INV-1",
            dateText = "17 Nov 2026",
            merchantProfile = profile,
            customerName = "Kishorbhai Surat",
            customerPhone = "9825223119",
            customerGstin = "24AAACR5055K1Z1",
            taxRecord = taxRecord,
            totalAmount = 500.0,
            isUdhar = false,
            footerNote = "Thank you for the business."
        )
        drawBasicInvoiceCanvas(
            c = Canvas(a4Bitmap),
            invoiceNo = "INV-1",
            dateText = "17 Nov 2026",
            merchantProfile = profile,
            customerName = "Kishorbhai Surat",
            customerPhone = "9825223119",
            customerGstin = "24AAACR5055K1Z1",
            taxRecord = taxRecord,
            totalAmount = 500.0,
            isUdhar = true,
            footerNote = "Thank you for the business."
        )
        val thermalBitmap = Bitmap.createBitmap(216, 420, Bitmap.Config.ARGB_8888)
        drawThermalInvoiceCanvas(
            c = Canvas(thermalBitmap),
            invoiceNo = "INV-1",
            dateText = "17 Nov 2026",
            merchantProfile = profile,
            customerName = "Kishorbhai Surat",
            customerPhone = "9825223119",
            customerGstin = "24AAACR5055K1Z1",
            taxRecord = taxRecord,
            totalAmount = 500.0,
            isUdhar = true
        )
        assertNotNull(app)
    }

    @Test
    fun `business report print html renders colored kpi cards and gst slab breakdown`() {
        val txs = listOf(
            TransactionRecord(id = 1L, customerName = "Rameshbhai", upiRef = "R1", amount = 1050.0, type = "SELL", paymentMode = "UPI")
        )
        val taxRecords = mapOf(
            "R1" to TransactionTaxRecord(
                txKey = "R1",
                invoiceNumber = "INV-1",
                taxableAmount = 1000.0,
                cgstAmount = 25.0,
                sgstAmount = 25.0,
                totalGstAmount = 50.0,
                itemLines = listOf(
                    BillItemTaxLine(
                        productId = 1L,
                        name = "Tea 1kg",
                        gstPercent = 5.0,
                        taxableAmount = 1000.0,
                        cgstAmount = 25.0,
                        sgstAmount = 25.0,
                        gstAmount = 50.0,
                        lineTotalWithTax = 1050.0
                    )
                )
            )
        )

        val html = buildBusinessReportPrintHtml(
            reportTitle = "Business Reports",
            shopCategoryLabel = "Grocery, Kirana",
            periodKey = "MONTH",
            activeTab = "TAX",
            periodSales = 1050.0,
            periodPurchases = 600.0,
            periodProfit = 450.0,
            pendingUdharTotal = 200.0,
            periodTransactions = txs,
            txTaxRecords = taxRecords,
            storeTaxConfig = StoreTaxConfig(isGstEnabled = true, defaultGstPercent = 5.0, invoicePrefix = "INV"),
            shopProducts = emptyList(),
            customers = emptyList(),
            suppliers = emptyList(),
            generatedAtText = "17 Nov 2026, 07:10 PM"
        )

        assertTrue(html.contains("-webkit-print-color-adjust: exact !important;"))
        assertTrue(html.contains("GST / Tax Report"))
        assertTrue(html.contains("5% GST"))
        assertTrue(html.contains("Output GST"))
        assertTrue(html.contains("#E7F8ED"))
        assertTrue(html.contains("#E8F1FF"))
    }

    @Test
    fun `permissions manager covers all required features without prohibited storage permissions and esc pos builder hides storeName`() {
        val app = ApplicationProvider.getApplicationContext<Application>()

        // API 34 runtime permissions list
        val api34Perms = AppPermissionsManager.allRequestableRuntimePermissions(sdkInt = 34).toSet()
        assertTrue(Manifest.permission.BLUETOOTH_CONNECT in api34Perms)
        assertTrue(Manifest.permission.BLUETOOTH_SCAN in api34Perms)
        assertTrue(Manifest.permission.CAMERA in api34Perms)
        assertTrue(Manifest.permission.READ_CONTACTS in api34Perms)
        assertTrue(Manifest.permission.POST_NOTIFICATIONS in api34Perms)
        // Google Play Policy: no broad storage / media permissions
        assertFalse("android.permission.READ_EXTERNAL_STORAGE" in api34Perms)
        assertFalse("android.permission.WRITE_EXTERNAL_STORAGE" in api34Perms)
        assertFalse("android.permission.READ_MEDIA_IMAGES" in api34Perms)

        // API 30 runtime permissions skip API 31+ Bluetooth & API 33+ Notifications
        val api30Perms = AppPermissionsManager.allRequestableRuntimePermissions(sdkInt = 30).toSet()
        assertTrue(Manifest.permission.CAMERA in api30Perms)
        assertTrue(Manifest.permission.READ_CONTACTS in api30Perms)
        assertFalse(Manifest.permission.BLUETOOTH_CONNECT in api30Perms)
        assertFalse(Manifest.permission.POST_NOTIFICATIONS in api30Perms)

        // All 7 feature categories registered
        val ids = AppPermissionsManager.featurePermissions(sdkInt = 34).map { it.id }.toSet()
        assertEquals(
            setOf("internet", "bluetooth", "camera", "gallery", "contacts", "notifications", "biometric"),
            ids
        )

        // Bluetooth printer persistence & ESC/POS receipt output
        BluetoothThermalPrinterHelper.savePrinter(app, PairedBluetoothPrinter("RPP02N-58mm", "00:11:22:33:44:55"))
        val saved = BluetoothThermalPrinterHelper.getSavedPrinter(app)
        assertNotNull(saved)
        assertEquals("RPP02N-58mm", saved?.name)
        assertEquals("00:11:22:33:44:55", saved?.address)
        BluetoothThermalPrinterHelper.savePrinter(app, null)
        assertEquals(null, BluetoothThermalPrinterHelper.getSavedPrinter(app))

        val secretStore = "PRIVATE_BANNER_ONLY_STORE"
        val profile = MerchantProfile(
            storeName = secretStore,
            shopAddress = "Nathpura 385560",
            mobileNumber = "9825223119",
            gstNumber = "24AABCU9603R1ZM"
        )
        val taxRecord = TransactionTaxRecord(
            txKey = "T1",
            invoiceNumber = "INV-9",
            taxableAmount = 100.0,
            cgstAmount = 2.5,
            sgstAmount = 2.5,
            totalGstAmount = 5.0,
            itemLines = listOf(
                BillItemTaxLine(
                    productId = 1L,
                    name = "Sugar 1kg",
                    quantity = 2.0,
                    unitRate = 52.5,
                    gstPercent = 5.0,
                    taxableAmount = 100.0,
                    cgstAmount = 2.5,
                    sgstAmount = 2.5,
                    gstAmount = 5.0,
                    lineTotalWithTax = 105.0
                )
            )
        )
        val escBytes = BluetoothThermalPrinterHelper.buildEscPosThermalBytes(
            invoiceNo = "INV-9",
            dateText = "19 Nov 2026",
            merchantProfile = profile,
            customerName = "Rameshbhai",
            customerPhone = "9898989898",
            customerGstin = "",
            taxRecord = taxRecord,
            totalAmount = 105.0,
            isUdhar = false,
            footerNote = "Thank you for the business."
        )
        assertTrue(escBytes.size > 40)
        assertEquals(0x1B.toByte(), escBytes[0])
        assertEquals(0x40.toByte(), escBytes[1])
        val text = String(escBytes, Charsets.UTF_8)
        assertTrue(text.contains("TAX INVOICE"))
        assertTrue(text.contains("Invoice No.INV-9"))
        assertTrue(text.contains("NET AMOUNT"))
        assertTrue(text.contains("STATUS: PAID"))
        assertFalse("Store name must never appear in Bluetooth thermal receipt", text.contains(secretStore))
    }

    @Test
    fun `item photo persistence downscales cleanly and viewmodel updates product photo across inventory and catalog`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        clearAllPrefs(app)

        // Verify high-res camera photo inSampleSize calculation prevents OOM
        assertEquals(1, computeInSampleSize(640, 480, 800))
        assertEquals(2, computeInSampleSize(1600, 1200, 800))
        assertEquals(4, computeInSampleSize(3200, 2400, 800))
        assertEquals(8, computeInSampleSize(6400, 4800, 800))

        // Write a test source JPEG to cacheDir and persist via persistItemPhotoToInternalStorage
        val sourceFile = File(app.cacheDir, "test_camera_capture.jpg")
        val srcBitmap = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
        FileOutputStream(sourceFile).use { fos ->
            srcBitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos)
        }
        srcBitmap.recycle()

        val savedPath = persistItemPhotoToInternalStorage(app, Uri.fromFile(sourceFile), maxDimensionPx = 800)
        assertNotNull("Expected photo to be saved in app-private item_photos", savedPath)
        val savedFile = File(savedPath!!)
        assertTrue(savedFile.exists())
        assertTrue(savedFile.length() > 0L)
        assertTrue(savedFile.parentFile?.name == "item_photos")

        val decodedThumb = decodeSampledThumbnail(savedPath, reqSizePx = 180)
        assertNotNull("Expected downsampled thumbnail decode to succeed", decodedThumb)
        decodedThumb?.recycle()

        // Verify PosViewModel.updateProductPhoto updates personal productTaxMap ONLY (strict isolation from Item List)
        val vm = PosViewModel(app)
        vm.registerStore(
            storeName = "શ્રી ક્રિષ્ના સ્ટોર",
            ownerName = "કિશોરભાઈ",
            mobileNumber = "9825223119",
            email = "krishna@test.com",
            upiId = "krishna@okicici",
            category = "Grocery, Kirana (Grocery Store)"
        )
        val added = vm.addCustomItemToCatalogList(
            nameGu = "દેશી ગોળ 1kg",
            nameEn = "Desi Jaggery 1kg",
            category = "કરિયાણું",
            sellPrice = 80.0,
            costPrice = 62.0,
            unit = "કિલો (kg)",
            defaultStock = 15.0,
            minStockAlert = 3.0,
            alsoAddToInventory = true
        )
        assertTrue(added.first)
        awaitCondition { vm.repository.getProductList().any { it.nameGu == "દેશી ગોળ 1kg" } }

        val prod = vm.repository.getProductList().first { it.nameGu == "દેશી ગોળ 1kg" }
        vm.updateProductPhoto(prod, savedPath)
        shadowOf(Looper.getMainLooper()).idle()

        val updatedMeta = TaxCalculator.resolveProductMeta(prod, vm.uiState.value.productTaxMap)
        assertEquals(savedPath, updatedMeta?.photoUri)
        val matchingCat = vm.uiState.value.customCatalogItems.firstOrNull { it.nameGu == "દેશી ગોળ 1kg" }
        assertEquals("", matchingCat?.photoUri)

        // Removing photo clears it cleanly
        vm.updateProductPhoto(prod, "")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("", TaxCalculator.resolveProductMeta(prod, vm.uiState.value.productTaxMap)?.photoUri)
    }
}
