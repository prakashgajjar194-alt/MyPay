package com.MyPay.pos

import android.app.Application
import android.os.Looper
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.bulkimport.BulkImportRowInput
import com.MyPay.pos.bulkimport.BulkImportSourceType
import com.MyPay.pos.bulkimport.BulkImportValidator
import com.MyPay.pos.bulkimport.ExistingItemPolicy
import com.MyPay.pos.bulkimport.RowValidationStatus
import com.MyPay.pos.bulkimport.SpreadsheetCodec
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.CartItem
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.ShopCatalogItem
import com.MyPay.pos.data.model.ShopMasterCatalog
import com.MyPay.pos.data.model.MerchantMembership
import com.MyPay.pos.data.model.TaxCalculator
import com.MyPay.pos.data.repository.PosRepository
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf
import java.util.UUID
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class BulkItemImportAndInventoryIntegrationTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: PosRepository
    private val scopeMerchantA = "uid-merchant-a::MERCH_A"
    private val scopeMerchantB = "uid-merchant-b::MERCH_B"

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = PosRepository(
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
        repo.setActiveScope(scopeMerchantA)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun buildSampleSpreadsheetRows(count: Int, prefix: String = "Item"): List<List<String>> {
        val categories = listOf("કરિયાણું", "તેલ", "મસાલા", "કઠોળ", "ડેરી")
        val units = listOf("kg", "Ltr", "Pkt", "Pcs", "Box")
        val gsts = listOf("0", "5", "12", "18")
        return (1..count).map { i ->
            listOf(
                categories[i % categories.size],
                "$prefix $i",
                "SKU-${prefix.uppercase()}-$i",
                "890900${1000000 + i}",
                "1701",
                gsts[i % gsts.size],
                units[i % units.size],
                "Pkt",
                (20 + (i % 50)).toString(),
                (30 + (i % 60)).toString(),
                (5 + (i % 25)).toString(),
                "5",
                "Bulk description for $prefix $i"
            )
        }
    }

    // ==================== TEST 1: 100 ITEMS BULK IMPORT ====================
    @Test
    fun test01_bulkImport100ItemsViaXlsxIntoItemListOnly() = runBlocking {
        val xlsxBytes = SpreadsheetCodec.generateXlsxBytes(buildSampleSpreadsheetRows(100, "Xlsx100"))
        val parsed = SpreadsheetCodec.parseXlsx(ByteArrayInputStream(xlsxBytes))
        assertEquals(100, parsed.size)

        val preview = BulkImportValidator.validateRows(
            rows = parsed,
            existingCatalogItems = emptyList(),
            knownCategories = listOf("કરિયાણું", "તેલ", "મસાલા", "કઠોળ", "ડેરી"),
            fileName = "import_100.xlsx",
            sourceType = BulkImportSourceType.XLSX
        )
        assertEquals(100, preview.totalRows)
        assertEquals(100, preview.validItems)
        assertEquals(100, preview.newItems)
        assertEquals(0, preview.invalidItems)
        assertEquals(0, preview.duplicateItems)

        val exec = repo.executeBulkCatalogImportTransactional(
            preview = preview,
            scopeKey = scopeMerchantA,
            authUid = "uid-merchant-a",
            merchantId = "MERCH_A"
        )
        assertTrue(exec.success)
        assertEquals(100, exec.insertedCount)
        assertEquals(100, repo.getMerchantCatalogItems(scopeMerchantA).size)
        // Rule 1: Bulk Import must insert ONLY into Item List, NEVER directly into Inventory!
        assertEquals(0, repo.getProductList().size)
        assertEquals(1, repo.getBulkImportHistoryList(scopeMerchantA).size)
    }

    // ==================== TEST 2: 500 ITEMS BULK IMPORT ====================
    @Test
    fun test02_bulkImport500ItemsViaCsvIntoItemListOnly() = runBlocking {
        val csv = SpreadsheetCodec.generateSampleCsvTemplate(buildSampleSpreadsheetRows(500, "Csv500"))
        val parsed = SpreadsheetCodec.parseCsvText(csv)
        assertEquals(500, parsed.size)

        val preview = BulkImportValidator.validateRows(
            rows = parsed,
            existingCatalogItems = emptyList(),
            knownCategories = listOf("કરિયાણું", "તેલ", "મસાલા", "કઠોળ", "ડેરી"),
            fileName = "import_500.csv",
            sourceType = BulkImportSourceType.CSV
        )
        assertEquals(500, preview.newItems)
        assertEquals(0, preview.invalidItems)

        val exec = repo.executeBulkCatalogImportTransactional(
            preview = preview,
            scopeKey = scopeMerchantA,
            authUid = "uid-merchant-a",
            merchantId = "MERCH_A"
        )
        assertTrue(exec.success)
        assertEquals(500, exec.insertedCount)
        assertEquals(500, repo.getMerchantCatalogItems(scopeMerchantA).size)
        assertEquals(0, repo.getProductList().size)
    }

    // ==================== TEST 3: 1000 ITEMS BULK IMPORT ====================
    @Test
    fun test03_bulkImport1000ItemsViaXlsxPerformanceAndIntegrity() = runBlocking {
        val xlsxBytes = SpreadsheetCodec.generateXlsxBytes(buildSampleSpreadsheetRows(1000, "Bulk1K"))
        val parsed = SpreadsheetCodec.parseXlsx(ByteArrayInputStream(xlsxBytes))
        assertEquals(1000, parsed.size)

        val preview = BulkImportValidator.validateRows(
            rows = parsed,
            existingCatalogItems = emptyList(),
            knownCategories = listOf("કરિયાણું", "તેલ", "મસાલા", "કઠોળ", "ડેરી"),
            fileName = "import_1000.xlsx",
            sourceType = BulkImportSourceType.XLSX
        )
        assertEquals(1000, preview.totalRows)
        assertEquals(1000, preview.validItems)
        assertEquals(1000, preview.newItems)

        val exec = repo.executeBulkCatalogImportTransactional(
            preview = preview,
            scopeKey = scopeMerchantA,
            authUid = "uid-merchant-a",
            merchantId = "MERCH_A"
        )
        assertTrue(exec.success)
        assertEquals(1000, exec.insertedCount)
        val stored = repo.getMerchantCatalogItems(scopeMerchantA)
        assertEquals(1000, stored.size)
        // Every item must have a unique stable Product ID
        assertEquals(1000, stored.map { it.id }.toSet().size)
        assertEquals(0, repo.getProductList().size)
    }

    // ==================== TEST 4: DUPLICATE ITEM DETECTION ====================
    @Test
    fun test04_duplicateItemDetectionInFileAndAgainstExisting() = runBlocking {
        val existing = ShopCatalogItem(
            id = "cat_existing_1",
            nameGu = "Tata Salt 1kg",
            nameEn = "Tata Salt 1kg",
            category = "કરિયાણું",
            sellPrice = 28.0,
            costPrice = 22.0,
            unit = "પેકેટ (Pkt)",
            itemCode = "SKU-SALT-1",
            barcode = "8904043901015",
            isCustom = true
        )
        repo.upsertMerchantCatalogItem(existing, scopeMerchantA)

        val rows = listOf(
            BulkImportRowInput(2, "કરિયાણું", "Tata Salt 1kg", "SKU-SALT-1", "8904043901015", "2501", "0", "Pkt", "", "22", "28", "10", "5", ""),
            BulkImportRowInput(3, "કરિયાણું", "New Dal 1kg", "SKU-DAL-1", "8904043909999", "0713", "5", "kg", "", "110", "135", "20", "5", ""),
            // In-file duplicate by item name + category
            BulkImportRowInput(4, "કરિયાણું", "  new dal 1kg ", "SKU-DAL-2", "8904043909998", "0713", "5", "kg", "", "110", "135", "20", "5", ""),
            // In-file duplicate by SKU
            BulkImportRowInput(5, "કરિયાણું", "Another Item", "sku-dal-1", "8904043909997", "0713", "5", "kg", "", "50", "60", "5", "2", ""),
            // In-file duplicate by Barcode
            BulkImportRowInput(6, "કરિયાણું", "Third Item", "SKU-THIRD-1", "8904043909999", "0713", "5", "kg", "", "50", "60", "5", "2", "")
        )

        val preview = BulkImportValidator.validateRows(
            rows = rows,
            existingCatalogItems = repo.getMerchantCatalogItems(scopeMerchantA),
            knownCategories = listOf("કરિયાણું"),
            fileName = "dup_check.csv",
            sourceType = BulkImportSourceType.CSV,
            existingPolicy = ExistingItemPolicy.SKIP
        )

        assertEquals(5, preview.totalRows)
        assertEquals(1, preview.newItems)
        assertEquals(1, preview.existingItems)
        assertEquals(3, preview.duplicateItems)
        assertEquals(RowValidationStatus.ALREADY_EXISTS, preview.rows[0].status)
        assertEquals(RowValidationStatus.NEW_ITEM, preview.rows[1].status)
        assertEquals(RowValidationStatus.DUPLICATE, preview.rows[2].status)
        assertEquals(RowValidationStatus.DUPLICATE, preview.rows[3].status)
        assertEquals(RowValidationStatus.DUPLICATE, preview.rows[4].status)

        val exec = repo.executeBulkCatalogImportTransactional(preview, scopeKey = scopeMerchantA)
        assertTrue(exec.success)
        assertEquals(1, exec.insertedCount)
        assertEquals(4, exec.skippedCount) // 1 existing + 3 in-file duplicates
        assertEquals(2, repo.getMerchantCatalogItems(scopeMerchantA).size)
    }

    // ==================== TEST 5: DUPLICATE CATEGORY DETECTION & APPROVAL GATE ====================
    @Test
    fun test05_duplicateCategoryDetectionCaseAndSpaceNormalized() = runBlocking {
        val rows = listOf(
            BulkImportRowInput(2, "Organic   Snacks", "Roasted Makhana", "SKU-1", "", "2008", "12", "Pkt", "", "80", "110", "10", "2", ""),
            BulkImportRowInput(3, "  organic snacks ", "Baked Chips", "SKU-2", "", "2008", "12", "Pkt", "", "30", "45", "15", "3", ""),
            BulkImportRowInput(4, "ORGANIC SNACKS", "Jowar Puffs", "SKU-3", "", "2008", "12", "Pkt", "", "25", "40", "12", "3", "")
        )

        val preview = BulkImportValidator.validateRows(
            rows = rows,
            existingCatalogItems = emptyList(),
            knownCategories = listOf("કરિયાણું"),
            fileName = "cats.csv",
            sourceType = BulkImportSourceType.CSV
        )

        // All 3 variants must collapse into ONE single New Category (zero duplicate categories!)
        assertEquals(1, preview.newCategoriesCount)
        assertEquals(listOf("Organic Snacks"), preview.newCategories)
        assertTrue(preview.rows.all { it.normalizedCategory == "Organic Snacks" })

        // Without user approval, DB must NOT be modified
        val blocked = repo.executeBulkCatalogImportTransactional(
            preview = preview,
            allowNewCategories = false,
            scopeKey = scopeMerchantA
        )
        assertFalse(blocked.success)
        assertEquals(0, repo.getMerchantCatalogItems(scopeMerchantA).size)

        // With user approval, all 3 items commit cleanly under the canonical category
        val approved = repo.executeBulkCatalogImportTransactional(
            preview = preview,
            allowNewCategories = true,
            scopeKey = scopeMerchantA
        )
        assertTrue(approved.success)
        assertEquals(3, approved.insertedCount)
        assertEquals(listOf("Organic Snacks"), approved.newCategoriesAdded)
    }

    // ==================== TEST 6: EXISTING ITEM UPDATE + INVENTORY MASTER SYNC ====================
    @Test
    fun test06_existingItemUpdatePropagatesToLinkedInventoryPreservingStock() = runBlocking {
        val original = ShopCatalogItem(
            id = "cat_master_101",
            nameGu = "Groundnut Oil 1L",
            nameEn = "Groundnut Oil 1L",
            category = "તેલ",
            sellPrice = 160.0,
            costPrice = 140.0,
            unit = "લિટર (Ltr)",
            defaultStock = 25.0,
            gstPercent = 5.0,
            hsnCode = "1508",
            itemCode = "OIL-01",
            barcode = "8901112223334",
            isCustom = true
        )
        repo.upsertMerchantCatalogItem(original, scopeMerchantA)
        val addRes = repo.addCatalogItemsToInventoryTransactional(listOf(original), scopeMerchantA)
        assertEquals(1, addRes.addedCount)
        val invBefore = repo.getProductByCatalogItemId("cat_master_101", scopeMerchantA)
        assertNotNull(invBefore)
        assertEquals(25.0, invBefore!!.stock, 0.001)

        // Update existing item via Bulk Import (matched by SKU OIL-01) with new name, category, unit, HSN, GST
        val rows = listOf(
            BulkImportRowInput(
                rowNumber = 2,
                categoryName = "Premium Oils",
                itemName = "Cold Pressed Groundnut Oil 1L",
                itemCode = "OIL-01",
                barcode = "8901112223334",
                hsnCode = "150890",
                gstRateRaw = "12",
                primaryUnit = "Bottle",
                secondaryUnit = "Box",
                purchasePriceRaw = "150",
                sellingPriceRaw = "185",
                openingStockRaw = "99",
                minStockRaw = "6",
                description = "Updated master description"
            )
        )
        val preview = BulkImportValidator.validateRows(
            rows = rows,
            existingCatalogItems = repo.getMerchantCatalogItems(scopeMerchantA),
            knownCategories = listOf("તેલ"),
            fileName = "update_existing.xlsx",
            sourceType = BulkImportSourceType.XLSX,
            existingPolicy = ExistingItemPolicy.UPDATE
        )
        assertEquals(RowValidationStatus.UPDATE_EXISTING, preview.rows.first().status)
        assertEquals("cat_master_101", preview.rows.first().resolvedCatalogItemId)

        val exec = repo.executeBulkCatalogImportTransactional(
            preview = preview,
            allowNewCategories = true,
            scopeKey = scopeMerchantA
        )
        assertTrue(exec.success)
        assertEquals(1, exec.updatedCount)
        assertEquals(0, exec.insertedCount)
        assertEquals(1, repo.getMerchantCatalogItems(scopeMerchantA).size)

        // Single Source of Truth verification: linked Inventory item updated master fields while preserving live stock (25.0)!
        val invAfter = repo.getProductByCatalogItemId("cat_master_101", scopeMerchantA)!!
        assertEquals("Cold Pressed Groundnut Oil 1L", invAfter.nameGu)
        assertEquals("Premium Oils", invAfter.category)
        assertEquals("બોટલ (Bottle)", invAfter.unit)
        assertEquals("150890", invAfter.hsnCode)
        assertEquals(12.0, invAfter.gstPercent, 0.001)
        assertEquals(25.0, invAfter.stock, 0.001)
    }

    // ==================== TEST 7: INVALID GST / HSN / PRICE / UNIT VALIDATION ====================
    @Test
    fun test07_invalidGstHsnNegativePriceAndUnitValidation() {
        val rows = listOf(
            BulkImportRowInput(2, "કરિયાણું", "Bad GST Item", "", "", "1701", "15", "kg", "", "40", "50", "5", "2", ""),
            BulkImportRowInput(3, "કરિયાણું", "Bad HSN Item", "", "", "12A", "5", "kg", "", "40", "50", "5", "2", ""),
            BulkImportRowInput(4, "કરિયાણું", "Negative Price Item", "", "", "1701", "5", "kg", "", "-10", "50", "5", "2", ""),
            BulkImportRowInput(5, "કરિયાણું", "Bad Unit Item", "", "", "1701", "5", "lightyears", "", "40", "50", "5", "2", ""),
            BulkImportRowInput(6, "કરિયાણું", "Valid Item", "", "", "170199", "18", "kg", "", "40", "55", "", "", "")
        )
        val preview = BulkImportValidator.validateRows(
            rows = rows,
            existingCatalogItems = emptyList(),
            knownCategories = listOf("કરિયાણું"),
            fileName = "invalid_check.csv",
            sourceType = BulkImportSourceType.CSV
        )
        assertEquals(5, preview.totalRows)
        assertEquals(4, preview.invalidItems)
        assertEquals(1, preview.validItems)
        assertEquals(RowValidationStatus.INVALID_DATA, preview.rows[0].status)
        assertTrue(preview.rows[0].validationErrors.any { it.contains("GST") })
        assertEquals(RowValidationStatus.INVALID_DATA, preview.rows[1].status)
        assertTrue(preview.rows[1].validationErrors.any { it.contains("HSN") })
        assertEquals(RowValidationStatus.INVALID_DATA, preview.rows[2].status)
        assertTrue(preview.rows[2].validationErrors.any { it.contains("negative") })
        assertEquals(RowValidationStatus.INVALID_DATA, preview.rows[3].status)
        assertTrue(preview.rows[3].validationErrors.any { it.contains("Unit") })
        assertEquals(RowValidationStatus.NEW_ITEM, preview.rows[4].status)
        assertEquals(0.0, preview.rows[4].openingStock, 0.001) // Blank opening stock defaults to 0
    }

    // ==================== TEST 8: MISSING ITEM NAME & CATEGORY VALIDATION ====================
    @Test
    fun test08_missingItemNameAndCategoryValidation() = runBlocking {
        val rows = listOf(
            BulkImportRowInput(2, "કરિયાણું", "   ", "SKU-1", "", "1701", "5", "kg", "", "20", "30", "10", "2", ""),
            BulkImportRowInput(3, "   ", "Orphan Item", "SKU-2", "", "1701", "5", "kg", "", "20", "30", "10", "2", "")
        )
        val preview = BulkImportValidator.validateRows(
            rows = rows,
            existingCatalogItems = emptyList(),
            knownCategories = listOf("કરિયાણું"),
            fileName = "missing_fields.csv",
            sourceType = BulkImportSourceType.CSV
        )
        assertEquals(2, preview.invalidItems)
        assertEquals(0, preview.validItems)
        assertTrue(preview.rows[0].validationErrors.any { it.contains("Item Name") })
        assertTrue(preview.rows[1].validationErrors.any { it.contains("Category Name") })

        val exec = repo.executeBulkCatalogImportTransactional(preview, scopeKey = scopeMerchantA)
        assertTrue(exec.success)
        assertEquals(0, exec.insertedCount)
        assertEquals(2, exec.failedCount)
        assertEquals(0, repo.getMerchantCatalogItems(scopeMerchantA).size)
    }

    // ==================== TEST 9: INVENTORY ADD FROM ITEM LIST ====================
    @Test
    fun test09_inventoryAddFromItemListMapsStableIdOpeningStockAndPrices() = runBlocking {
        val csv = """
            Category Name,Item Name,Item Code / SKU,Barcode,HSN Code,GST Rate,Primary Unit,Secondary Unit,Purchase Price,Selling Price,Opening Stock,Minimum Stock,Description
            કરિયાણું,Basmati Rice 5kg,SKU-RICE,8901234567890,1006,5,kg,Bag,420,510,18,5,Aged basmati rice
            મસાલા,Black Pepper 100g,SKU-PEP,8901234567891,0904,5,Pkt,,75,110,,4,Blank opening stock defaults to 0
        """.trimIndent()
        val parsed = SpreadsheetCodec.parseCsvText(csv)
        val preview = BulkImportValidator.validateRows(
            rows = parsed,
            existingCatalogItems = emptyList(),
            knownCategories = listOf("કરિયાણું", "મસાલા"),
            fileName = "add_inv.csv",
            sourceType = BulkImportSourceType.CSV
        )
        val importRes = repo.executeBulkCatalogImportTransactional(preview, scopeKey = scopeMerchantA)
        assertEquals(2, importRes.insertedCount)

        val catalogItems = repo.getMerchantCatalogItems(scopeMerchantA)
        val addReport = repo.addCatalogItemsToInventoryTransactional(
            selectedItems = catalogItems,
            scopeKey = scopeMerchantA,
            allowedCatalogIdsForMerchant = catalogItems.map { it.id }.toSet()
        )
        assertEquals(2, addReport.addedCount)
        assertEquals(0, addReport.skippedCount)

        val riceInv = repo.getProductList().first { it.itemCode == "SKU-RICE" }
        assertEquals(catalogItems.first { it.itemCode == "SKU-RICE" }.id, riceInv.catalogItemId)
        assertEquals(420.0, riceInv.costPrice, 0.001)
        assertEquals(510.0, riceInv.sellPrice, 0.001)
        assertEquals(18.0, riceInv.openingStock, 0.001)
        assertEquals(18.0, riceInv.stock, 0.001)
        assertEquals("1006", riceInv.hsnCode)
        assertEquals(5.0, riceInv.gstPercent, 0.001)
        assertEquals("8901234567890", riceInv.barcode)

        val pepperInv = repo.getProductList().first { it.itemCode == "SKU-PEP" }
        assertEquals(0.0, pepperInv.openingStock, 0.001)
        assertEquals(0.0, pepperInv.stock, 0.001)

        // Opening stock > 0 should create an IN stock movement
        val movements = repo.getStockMovementList()
        assertEquals(1, movements.size)
        assertEquals(18.0, movements.first().quantity, 0.001)
    }

    // ==================== TEST 10: SAME ITEM DOUBLE ADD PREVENTION ====================
    @Test
    fun test10_sameItemDoubleAddToInventoryPrevented() = runBlocking {
        val item = ShopCatalogItem(
            id = "cat_nodup_1",
            nameGu = "Jeera 200g",
            nameEn = "Jeera 200g",
            category = "મસાલા",
            sellPrice = 95.0,
            costPrice = 70.0,
            unit = "પેકેટ (Pkt)",
            defaultStock = 12.0,
            isCustom = true
        )
        repo.upsertMerchantCatalogItem(item, scopeMerchantA)

        val firstAdd = repo.addCatalogItemsToInventoryTransactional(listOf(item, item), scopeMerchantA)
        assertEquals(1, firstAdd.addedCount)
        assertEquals(1, firstAdd.skippedCount)
        assertEquals(1, repo.getProductList().size)

        val secondAdd = repo.addCatalogItemsToInventoryTransactional(listOf(item), scopeMerchantA)
        assertEquals(0, secondAdd.addedCount)
        assertEquals(1, secondAdd.skippedCount)
        assertEquals(1, repo.getProductList().size)
    }

    // ==================== TEST 11: MERCHANT TENANT ISOLATION ====================
    @Test
    fun test11_merchantTenantIsolationAcrossItemListInventoryAndHistory() = runBlocking {
        val rowsA = listOf(
            BulkImportRowInput(2, "કરિયાણું", "Merchant A Secret Sugar", "SKU-A-1", "8900001", "1701", "5", "kg", "", "35", "42", "30", "5", "")
        )
        val previewA = BulkImportValidator.validateRows(
            rows = rowsA,
            existingCatalogItems = emptyList(),
            knownCategories = listOf("કરિયાણું"),
            fileName = "merchant_a.xlsx",
            sourceType = BulkImportSourceType.XLSX
        )
        val execA = repo.executeBulkCatalogImportTransactional(previewA, scopeKey = scopeMerchantA, merchantId = "MERCH_A")
        assertTrue(execA.success)

        val itemsA = repo.getMerchantCatalogItems(scopeMerchantA)
        assertEquals(1, itemsA.size)
        repo.addCatalogItemsToInventoryTransactional(itemsA, scopeMerchantA, itemsA.map { it.id }.toSet())

        // Switch to Merchant B — MUST see ZERO items from Merchant A!
        repo.setActiveScope(scopeMerchantB)
        assertEquals(0, repo.getMerchantCatalogItems(scopeMerchantB).size)
        assertEquals(0, repo.getProductList().size)
        assertEquals(0, repo.getBulkImportHistoryList(scopeMerchantB).size)

        // Attempting to add Merchant A's item ID into Merchant B's Inventory must be rejected as unauthorized!
        val crossTenantAttempt = repo.addCatalogItemsToInventoryTransactional(
            selectedItems = itemsA,
            scopeKey = scopeMerchantB,
            allowedCatalogIdsForMerchant = repo.getMerchantCatalogItems(scopeMerchantB).map { it.id }.toSet()
        )
        assertEquals(0, crossTenantAttempt.addedCount)
        assertEquals(1, crossTenantAttempt.unauthorizedCount)
        assertEquals(0, repo.getProductList().size)
    }

    // ==================== TEST 12: OFFLINE IMPORT AND CLOUD SYNC ====================
    @Test
    fun test12_offlineBulkImportQueuesIdempotentlyAndSyncsToCloudViaRpc() = runBlocking {
        val rows = listOf(
            BulkImportRowInput(2, "કરિયાણું", "Offline Flour 5kg", "SKU-OFF-1", "8907771", "1101", "5", "kg", "", "180", "210", "15", "3", ""),
            BulkImportRowInput(3, "તેલ", "Offline Mustard Oil", "SKU-OFF-2", "8907772", "1514", "5", "Ltr", "", "150", "175", "10", "2", "")
        )
        val preview = BulkImportValidator.validateRows(
            rows = rows,
            existingCatalogItems = emptyList(),
            knownCategories = listOf("કરિયાણું", "તેલ"),
            fileName = "offline_batch.xlsx",
            sourceType = BulkImportSourceType.XLSX
        )

        val idemKey = "bulk_offline_idempotent_001"
        val exec = repo.executeBulkCatalogImportTransactional(
            preview = preview,
            scopeKey = scopeMerchantA,
            authUid = "uid-merchant-a",
            merchantId = "MERCH_A",
            idempotencyKey = idemKey,
            enqueueOfflineSync = true
        )
        assertTrue(exec.success)
        assertEquals("PENDING_SYNC", repo.getBulkImportHistoryList(scopeMerchantA).first().syncStatus)
        val queued = repo.getAllOfflineQueue(scopeMerchantA)
        assertEquals(1, queued.size)
        assertEquals("bulk_import_catalog", queued.first().tableName)

        // Replay with same idempotencyKey locally must NOT duplicate items or queue entries
        val replay = repo.executeBulkCatalogImportTransactional(
            preview = preview,
            scopeKey = scopeMerchantA,
            authUid = "uid-merchant-a",
            merchantId = "MERCH_A",
            idempotencyKey = idemKey,
            enqueueOfflineSync = true
        )
        assertTrue(replay.success)
        assertEquals(2, repo.getMerchantCatalogItems(scopeMerchantA).size)
        assertEquals(1, repo.getAllOfflineQueue(scopeMerchantA).size)

        // Simulate coming back online and flushing offline queue to Supabase RPC
        val rpcCallCount = AtomicInteger(0)
        var capturedPath = ""
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                capturedPath = req.url.encodedPath
                rpcCallCount.incrementAndGet()
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("""{"status":"COMMITTED","inserted_count":2}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val membership = MerchantMembership(
            merchantId = "MERCH_A",
            storeName = "Test Kirana",
            category = "કરિયાણું",
            role = MerchantRole.OWNER,
            isActive = true
        )
        val syncManager = SupabaseSyncManager(
            context = context,
            repository = repo,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            okHttpClient = mockClient,
            supabaseUrlProvider = { "https://example.supabase.co" },
            supabaseAnonKeyProvider = { "anon-key" },
            accessTokenProvider = { "valid-jwt-token" },
            authUidProvider = { "uid-merchant-a" },
            activeMembershipsProvider = { listOf(membership) },
            callbackDispatcher = Dispatchers.Unconfined
        )

        val flushed = syncManager.flushOfflineQueue("uid-merchant-a", listOf(membership), scopeMerchantA)
        assertEquals(1, flushed)
        assertEquals(1, rpcCallCount.get())
        assertTrue(capturedPath.endsWith("/rpc/bulk_import_catalog_items"))
        assertEquals(0, repo.getAllOfflineQueue(scopeMerchantA).size)
        assertEquals("SYNCED", repo.getBulkImportHistoryList(scopeMerchantA).first().syncStatus)
    }

    // ==================== TEST 13: IMPORT FAILURE ROLLBACK & RETRY ====================
    @Test
    fun test13_importFailureRollsBackAtomicallyAndRetrySucceeds() = runBlocking {
        val rows = listOf(
            BulkImportRowInput(2, "કરિયાણું", "Atomic Test Item 1", "SKU-AT-1", "", "1701", "5", "kg", "", "40", "50", "10", "2", ""),
            BulkImportRowInput(3, "કરિયાણું", "Atomic Test Item 2", "SKU-AT-2", "", "1701", "5", "kg", "", "45", "55", "10", "2", "")
        )
        val preview = BulkImportValidator.validateRows(
            rows = rows,
            existingCatalogItems = emptyList(),
            knownCategories = listOf("કરિયાણું"),
            fileName = "atomic_rollback.xlsx",
            sourceType = BulkImportSourceType.XLSX
        )

        // Inject failure mid-transaction -> Room MUST roll back completely (zero partial rows!)
        repo.simulateNextBulkImportError = "Simulated disk I/O failure"
        val failedExec = repo.executeBulkCatalogImportTransactional(
            preview = preview,
            scopeKey = scopeMerchantA,
            authUid = "uid-merchant-a",
            merchantId = "MERCH_A",
            idempotencyKey = "bulk_retry_key_1"
        )
        assertFalse(failedExec.success)
        assertTrue(failedExec.errorMessage.contains("Simulated disk I/O failure"))
        assertEquals(0, repo.getMerchantCatalogItems(scopeMerchantA).size)
        assertEquals(0, repo.getBulkImportHistoryList(scopeMerchantA).size)
        assertEquals(0, repo.getAllOfflineQueue(scopeMerchantA).size)

        // Retry same batch -> succeeds completely!
        val retryExec = repo.executeBulkCatalogImportTransactional(
            preview = preview,
            scopeKey = scopeMerchantA,
            authUid = "uid-merchant-a",
            merchantId = "MERCH_A",
            idempotencyKey = "bulk_retry_key_1"
        )
        assertTrue(retryExec.success)
        assertEquals(2, retryExec.insertedCount)
        assertEquals(2, repo.getMerchantCatalogItems(scopeMerchantA).size)

        // Also test cloud sync failure (HTTP 500) followed by retry (HTTP 200)
        val attempt = AtomicInteger(0)
        val flakyClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val n = attempt.incrementAndGet()
                val code = if (n == 1) 500 else 200
                val body = if (n == 1) """{"message":"Temporary server error"}""" else """{"status":"COMMITTED"}"""
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code == 200) "OK" else "Server Error")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val membership = MerchantMembership(
            merchantId = "MERCH_A",
            storeName = "Test Kirana",
            category = "કરિયાણું",
            role = MerchantRole.OWNER,
            isActive = true
        )
        val syncManager = SupabaseSyncManager(
            context = context,
            repository = repo,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            okHttpClient = flakyClient,
            supabaseUrlProvider = { "https://example.supabase.co" },
            supabaseAnonKeyProvider = { "anon-key" },
            accessTokenProvider = { "valid-jwt-token" },
            authUidProvider = { "uid-merchant-a" },
            activeMembershipsProvider = { listOf(membership) },
            callbackDispatcher = Dispatchers.Unconfined
        )

        val firstFlush = syncManager.flushOfflineQueue("uid-merchant-a", listOf(membership), scopeMerchantA)
        assertEquals(0, firstFlush)
        assertEquals("PENDING_SYNC", repo.getBulkImportHistoryList(scopeMerchantA).first().syncStatus)

        // Reset backoff and retry -> succeeds!
        repo.resetOfflineRetries(scopeMerchantA)
        val secondFlush = syncManager.flushOfflineQueue("uid-merchant-a", listOf(membership), scopeMerchantA)
        assertEquals(1, secondFlush)
        assertEquals("SYNCED", repo.getBulkImportHistoryList(scopeMerchantA).first().syncStatus)
    }

    // ==================== TEST 14: EXISTING POS BILLING REGRESSION ====================
    @Test
    fun test14_existingPosBillingRegressionWorksWithBulkImportedInventoryItem() = runBlocking {
        val rows = listOf(
            BulkImportRowInput(2, "કરિયાણું", "POS Sugar 1kg", "SKU-POS-1", "8905551", "1701", "5", "kg", "", "38", "46", "40", "5", "")
        )
        val preview = BulkImportValidator.validateRows(
            rows = rows,
            existingCatalogItems = emptyList(),
            knownCategories = listOf("કરિયાણું"),
            fileName = "pos_billing.xlsx",
            sourceType = BulkImportSourceType.XLSX
        )
        repo.executeBulkCatalogImportTransactional(preview, scopeKey = scopeMerchantA)
        val catalogItems = repo.getMerchantCatalogItems(scopeMerchantA)
        val added = repo.addCatalogItemsToInventoryTransactional(catalogItems, scopeMerchantA).addedProducts.first()

        val cart = listOf(CartItem(product = added, quantity = 4.0))
        val sale = repo.processSale(
            customerName = "Rameshbhai Patel",
            amount = 180.0,
            paymentMode = "Cash",
            cartItems = cart,
            notes = "POS regression test",
            discountAmount = 4.0
        )
        assertEquals(180.0, sale.amount, 0.001) // (4 * 46) - 4 = 180
        assertEquals("SELL", sale.type)
        val updatedProd = repo.getProductById(added.id)!!
        assertEquals(36.0, updatedProd.stock, 0.001) // 40 - 4 = 36
        assertEquals(added.catalogItemId, updatedProd.catalogItemId)
    }

    // ==================== TEST 15: PURCHASE & SALES STOCK UPDATE REGRESSION ====================
    @Test
    fun test15_purchaseAndSalesStockUpdateRegressionMaintainsMasterIntegrity() = runBlocking {
        val rows = listOf(
            BulkImportRowInput(2, "તેલ", "Sunflower Oil 1L", "SKU-OIL-9", "8908889", "1512", "5", "Ltr", "", "130", "155", "10", "3", "")
        )
        val preview = BulkImportValidator.validateRows(
            rows = rows,
            existingCatalogItems = emptyList(),
            knownCategories = listOf("તેલ"),
            fileName = "stock_reg.xlsx",
            sourceType = BulkImportSourceType.XLSX
        )
        repo.executeBulkCatalogImportTransactional(preview, scopeKey = scopeMerchantA)
        val catItem = repo.getMerchantCatalogItems(scopeMerchantA).first()
        val prod = repo.addCatalogItemsToInventoryTransactional(listOf(catItem), scopeMerchantA).addedProducts.first()
        assertEquals(10.0, prod.stock, 0.001)

        // Purchase +20 units
        val purchaseRes = repo.processPurchaseAtomic(
            productName = prod.nameGu,
            category = prod.category,
            costPrice = 132.0,
            sellPrice = 158.0,
            quantity = 20.0,
            unit = prod.unit,
            existingProductId = prod.id,
            supplierName = "Patel Oil Distributors",
            supplierPhone = "9876543210",
            notes = "Restock purchase",
            isCreditPurchase = false
        )
        assertEquals("BUY", purchaseRes.transaction.type)
        val afterPurchase = repo.getProductById(prod.id)!!
        assertEquals(30.0, afterPurchase.stock, 0.001) // 10 + 20 = 30

        // Sale -7 units
        repo.processSale(
            customerName = "Walk-in Customer",
            amount = 7.0 * afterPurchase.sellPrice,
            paymentMode = "UPI",
            cartItems = listOf(CartItem(afterPurchase, 7.0)),
            notes = "UPI sale",
            discountAmount = 0.0
        )
        val afterSale = repo.getProductById(prod.id)!!
        assertEquals(23.0, afterSale.stock, 0.001) // 30 - 7 = 23
        // Opening stock & stable Product ID link remain intact
        assertEquals(10.0, afterSale.openingStock, 0.001)
        assertEquals(catItem.id, afterSale.catalogItemId)
    }

    // ==================== TEST 16: SUPABASE SQL MIGRATION SECURITY & INTEGRITY AUDIT ====================
    @Test
    fun test16_supabaseMigrationSqlEnforcesNonDestructiveSchemaUniqueConstraintsAndRls() {
        val candidates = listOf(
            File("supabase/migrations/20261123_bulk_item_import_and_inventory_sync.sql"),
            File("../supabase/migrations/20261123_bulk_item_import_and_inventory_sync.sql")
        )
        val sqlFile = candidates.firstOrNull { it.exists() }
        assertNotNull("Expected Supabase migration SQL file to exist", sqlFile)
        val sql = sqlFile!!.readText()

        assertTrue(sql.contains("ADD COLUMN IF NOT EXISTS catalog_item_id"))
        assertTrue(sql.contains("CREATE UNIQUE INDEX IF NOT EXISTS idx_products_merchant_catalog_item_unique"))
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS public.bulk_import_history"))
        assertTrue(sql.contains("ENABLE ROW LEVEL SECURITY"))
        assertTrue(sql.contains("CREATE OR REPLACE FUNCTION public.bulk_import_catalog_items"))
        assertTrue(sql.contains("SECURITY DEFINER"))
        assertTrue(sql.contains("SET search_path = ''"))
        assertTrue(sql.contains("public.has_merchant_permission(v_merchant_id, 'products_create')"))
        // Must NEVER contain destructive table drops or truncations
        assertFalse(sql.uppercase().contains("DROP TABLE"))
        assertFalse(sql.uppercase().contains("TRUNCATE "))
    }

    // ==================== TEST 17: STRICT SHOP-TYPE DATABASE SCOPING ====================
    @Test
    fun test17_shopTypeScopedItemsAppearOnlyForRegisteredShopTypeAndNeverLeakCrossShop() = runBlocking {
        val groceryShopType = "Grocery, Kirana (Grocery Store)"
        val medicalShopType = "દવા, મેડિકલ (Medical Store)"
        val mobileShopType = "મોબાઇલ, Accessories (Mobile Shop)"

        // 1. Bulk import items stamped with Grocery shopType into Room merchant_catalog_items
        val groceryRows = listOf(
            BulkImportRowInput(2, "Organic Grains", "Organic Quinoa 1kg", "GRO-QN-1", "8909911", "1008", "5", "કિલો (kg)", "", "180", "240", "15", "3", "Grocery bulk item")
        )
        val preview = BulkImportValidator.validateRows(
            rows = groceryRows,
            existingCatalogItems = emptyList(),
            knownCategories = listOf("Organic Grains"),
            fileName = "grocery_master.xlsx",
            sourceType = BulkImportSourceType.XLSX
        )
        val exec = repo.executeBulkCatalogImportTransactional(
            preview = preview,
            scopeKey = scopeMerchantA,
            merchantId = "MERCH_GROCERY",
            shopType = groceryShopType
        )
        assertTrue(exec.success)
        val storedCustom = repo.getMerchantCatalogItems(scopeMerchantA)
        assertEquals(1, storedCustom.size)
        assertEquals(groceryShopType, storedCustom.first().shopType)

        // 2. Super Admin uploaded Global Shop-Type items for Grocery & Medical
        val globalCloudItems = listOf(
            ShopCatalogItem(
                id = "global_gro_almond_500g",
                nameGu = "કાશ્મીરી બદામ 500g",
                nameEn = "Kashmiri Almonds 500g",
                category = "Dry Fruits",
                sellPrice = 420.0,
                costPrice = 340.0,
                unit = "પેકેટ (Pkt)",
                defaultStock = 20.0,
                minStockAlert = 5.0,
                isCustom = false,
                shopType = groceryShopType
            ),
            ShopCatalogItem(
                id = "global_med_bp_monitor",
                nameGu = "ડિજિટલ BP મોનિટર",
                nameEn = "Digital BP Monitor",
                category = "Medical Devices",
                sellPrice = 1650.0,
                costPrice = 1200.0,
                unit = "નંગ (Pcs)",
                defaultStock = 5.0,
                minStockAlert = 2.0,
                isCustom = false,
                shopType = medicalShopType
            )
        )

        // 3. Grocery merchant sees Grocery global + Grocery bulk-imported items, NEVER Medical items
        val groceryScoped = ShopMasterCatalog.buildShopScopedItemList(
            registeredShopCategory = groceryShopType,
            customCatalogItems = storedCustom,
            customSubCategories = listOf("Organic Grains"),
            globalCloudCatalogItems = globalCloudItems
        )
        assertTrue(
            "Grocery merchant must see Grocery global item",
            groceryScoped.any { it.id == "global_gro_almond_500g" && !it.isCustom }
        )
        assertTrue(
            "Grocery merchant must see Grocery bulk-imported item",
            groceryScoped.any { it.nameGu == "Organic Quinoa 1kg" && it.isCustom }
        )
        assertFalse(
            "Grocery merchant must NEVER see Medical global item",
            groceryScoped.any { it.id == "global_med_bp_monitor" }
        )

        // 4. Medical merchant sees Medical global item ONLY, NEVER Grocery bulk or global items
        val medicalScoped = ShopMasterCatalog.buildShopScopedItemList(
            registeredShopCategory = medicalShopType,
            customCatalogItems = storedCustom,
            customSubCategories = listOf("Organic Grains"),
            globalCloudCatalogItems = globalCloudItems
        )
        assertTrue(
            "Medical merchant must see Medical global item",
            medicalScoped.any { it.id == "global_med_bp_monitor" && !it.isCustom }
        )
        assertFalse(
            "Medical merchant must NEVER see Grocery global item",
            medicalScoped.any { it.id == "global_gro_almond_500g" }
        )
        assertFalse(
            "Medical merchant must NEVER see Grocery bulk-imported item",
            medicalScoped.any { it.nameGu == "Organic Quinoa 1kg" }
        )

        // 5. Mobile merchant sees NEITHER Grocery NOR Medical uploaded items
        val mobileScoped = ShopMasterCatalog.buildShopScopedItemList(
            registeredShopCategory = mobileShopType,
            customCatalogItems = storedCustom,
            customSubCategories = listOf("Organic Grains"),
            globalCloudCatalogItems = globalCloudItems
        )
        assertFalse(mobileScoped.any { it.id == "global_gro_almond_500g" })
        assertFalse(mobileScoped.any { it.nameGu == "Organic Quinoa 1kg" })
        assertFalse(mobileScoped.any { it.id == "global_med_bp_monitor" })
    }

    // ==================== TEST 18: STRICT ISOLATION BETWEEN GLOBAL/DEFAULT CATALOG & PERSONAL INVENTORY ====================
    @Test
    fun test18_merchantInventoryAddEditPhotoAndDeleteNeverMutatesGlobalOrDefaultItemLists() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PosViewModel(app)
        val groceryShopType = "Grocery, Kirana (Grocery Store)"
        vm.registerStore(
            storeName = "શ્રી રાધે કિરાણા",
            ownerName = "રમેશભાઈ",
            mobileNumber = "9825112233",
            email = "radhe@test.com",
            upiId = "radhe@okicici",
            category = groceryShopType
        )
        shadowOf(Looper.getMainLooper()).idle()

        val globalItem = ShopCatalogItem(
            id = "global_gro_kesar_10g",
            nameGu = "કાશ્મીરી કેસર 1g",
            nameEn = "Kashmiri Saffron 1g",
            category = "મસાલા",
            sellPrice = 350.0,
            costPrice = 260.0,
            unit = "પેકેટ (Pkt)",
            defaultStock = 12.0,
            minStockAlert = 3.0,
            isCustom = false,
            gstPercent = 5.0,
            hsnCode = "0910",
            shopType = groceryShopType
        )
        vm.handlePulledGlobalShopCatalogItems(listOf(globalItem))
        shadowOf(Looper.getMainLooper()).idle()

        val defaultTemplate = ShopMasterCatalog.templatesForShopCategory(groceryShopType).first()
        val beforeDefaultName = defaultTemplate.nameGu
        val beforeDefaultPrice = defaultTemplate.sellPrice

        // 1. Selecting global item adds it to Merchant's PERSONAL Inventory (`products`)
        vm.addCatalogItemToInventory(
            catalogItem = globalItem,
            stockQty = 15.0,
            sellPrice = 375.0,
            costPrice = 270.0
        )
        val waitDeadline1 = System.currentTimeMillis() + 3000L
        while (System.currentTimeMillis() < waitDeadline1) {
            shadowOf(Looper.getMainLooper()).idle()
            if (vm.repository.getProductList().any { it.nameGu == "કાશ્મીરી કેસર 1g" }) break
            Thread.sleep(20)
        }
        val personalProd = vm.repository.getProductList().firstOrNull { it.nameGu == "કાશ્મીરી કેસર 1g" }
        assertNotNull("Selected global item must be added to merchant personal Inventory", personalProd)
        assertEquals(375.0, personalProd!!.sellPrice, 0.001)
        assertEquals(15.0, personalProd.stock, 0.001)

        // Also add a merchant-only personal Inventory product directly
        vm.addNewProduct(
            ProductItem(
                nameGu = "મારી દુકાનનો સ્પેશિયલ મસાલો",
                nameEn = "My Shop Special Masala",
                category = "મસાલા",
                sellPrice = 120.0,
                costPrice = 85.0,
                stock = 20.0,
                unit = "પેકેટ (Pkt)",
                minStockAlert = 4.0
            )
        )
        shadowOf(Looper.getMainLooper()).idle()

        // 2. Edit personal Inventory product (name, sellPrice, stock) & update photo
        val editedPersonal = personalProd.copy(
            nameGu = "કાશ્મીરી કેસર 1g (મારી દુકાન ઓફર)",
            sellPrice = 399.0,
            costPrice = 285.0,
            stock = 25.0
        )
        vm.updateProduct(editedPersonal)
        vm.updateProductPhoto(editedPersonal, "/private/item_photos/saffron_local.jpg")
        val waitDeadline2 = System.currentTimeMillis() + 3000L
        while (System.currentTimeMillis() < waitDeadline2) {
            shadowOf(Looper.getMainLooper()).idle()
            val p = vm.repository.getProductById(personalProd.id)
            if (p != null && p.sellPrice == 399.0) break
            Thread.sleep(20)
        }
        val updatedPersonal = vm.repository.getProductById(personalProd.id)!!
        assertEquals("કાશ્મીરી કેસર 1g (મારી દુકાન ઓફર)", updatedPersonal.nameGu)
        assertEquals(399.0, updatedPersonal.sellPrice, 0.001)
        assertEquals(
            "/private/item_photos/saffron_local.jpg",
            TaxCalculator.resolveProductMeta(updatedPersonal, vm.uiState.value.productTaxMap)?.photoUri
        )

        // Verify Global Item List & Default Templates remain 100% UNCHANGED
        val globalAfterEdit = vm.uiState.value.globalShopCatalogItems.first { it.id == "global_gro_kesar_10g" }
        assertEquals("કાશ્મીરી કેસર 1g", globalAfterEdit.nameGu)
        assertEquals(350.0, globalAfterEdit.sellPrice, 0.001)
        assertEquals("", globalAfterEdit.photoUri)
        assertFalse(globalAfterEdit.isCustom)

        // 3. Direct mutation of a Super Admin uploaded Global item via updateCustomCatalogItem MUST be rejected
        val (cloudGlobalEditAllowed, _) = vm.updateCustomCatalogItem(
            itemId = globalItem.id,
            nameGu = "HACKED GLOBAL",
            sellPrice = 1.0
        )
        assertFalse("Merchants must NOT be allowed to mutate cloud global catalog items", cloudGlobalEditAllowed)
        // Built-in factory template list must always remain immutable
        val freshFactoryDefault = ShopMasterCatalog.templatesForShopCategory(groceryShopType).first { it.id == defaultTemplate.id }
        assertEquals(beforeDefaultName, freshFactoryDefault.nameGu)
        assertEquals(beforeDefaultPrice, freshFactoryDefault.sellPrice, 0.001)

        // 4. Delete personal Inventory product — Global & Default Item Lists remain 100% intact
        vm.deleteProduct(updatedPersonal)
        val waitDeadline3 = System.currentTimeMillis() + 3000L
        while (System.currentTimeMillis() < waitDeadline3) {
            shadowOf(Looper.getMainLooper()).idle()
            if (vm.repository.getProductById(personalProd.id) == null) break
            Thread.sleep(20)
        }
        assertEquals(null, vm.repository.getProductById(personalProd.id))

        val scopedAfterDelete = vm.getShopScopedCatalogItems()
        val globalStillPresent = scopedAfterDelete.firstOrNull { it.id == "global_gro_kesar_10g" }
        assertNotNull("Deleting from personal Inventory must NEVER remove item from Global Item List", globalStillPresent)
        assertEquals("કાશ્મીરી કેસર 1g", globalStillPresent!!.nameGu)
        assertEquals(350.0, globalStillPresent.sellPrice, 0.001)
        val defaultStillPresent = scopedAfterDelete.firstOrNull { it.id == defaultTemplate.id }
        assertNotNull("Default catalog template must remain untouched", defaultStillPresent)
        assertEquals(beforeDefaultName, defaultStillPresent!!.nameGu)
        assertEquals(beforeDefaultPrice, defaultStillPresent.sellPrice, 0.001)
    }

    // ==================== TEST 19: ROOM MIGRATION_8_9 & SUPABASE 20261126 MIGRATION INTEGRITY ====================
    @Test
    fun test19_roomMigration8To9AndSupabaseGlobalCatalogMigrationAreNonDestructiveAndSecure() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dbName = "migration_8_9_${UUID.randomUUID()}.db"
        try {
            // Create a real v8 database containing an existing merchant_catalog_items row
            val config = SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `products` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `nameGu` TEXT NOT NULL, `nameEn` TEXT NOT NULL, `category` TEXT NOT NULL,
                                `sellPrice` REAL NOT NULL, `costPrice` REAL NOT NULL, `stock` REAL NOT NULL,
                                `unit` TEXT NOT NULL, `minStockAlert` REAL NOT NULL, `merchantScopeKey` TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `transactions` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `customerName` TEXT NOT NULL, `upiRef` TEXT NOT NULL, `amount` REAL NOT NULL,
                                `type` TEXT NOT NULL, `paymentMode` TEXT NOT NULL, `timestamp` INTEGER NOT NULL,
                                `itemsSummary` TEXT NOT NULL, `entryTitle` TEXT NOT NULL, `merchantScopeKey` TEXT NOT NULL,
                                `isSynced` INTEGER NOT NULL, `cloudId` TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        AppDatabase.MIGRATION_2_3.migrate(db)
                        AppDatabase.MIGRATION_4_5.migrate(db)
                        AppDatabase.MIGRATION_5_6.migrate(db)
                        AppDatabase.MIGRATION_6_7.migrate(db)
                        AppDatabase.MIGRATION_7_8.migrate(db)
                        db.execSQL(
                            """
                            INSERT INTO `merchant_catalog_items` (
                                `merchantScopeKey`, `catalogItemId`, `nameGu`, `nameEn`, `category`,
                                `itemCode`, `barcode`, `hsnCode`, `gstPercent`, `taxIncluded`,
                                `unit`, `secondaryUnit`, `conversionRate`, `costPrice`, `sellPrice`,
                                `defaultStock`, `minStockAlert`, `description`, `openingStockDateMillis`,
                                `photoUri`, `isCustom`, `updatedAt`
                            ) VALUES (
                                'uid-v8::MER-V8', 'legacy_cat_1', 'Legacy Sugar', 'Legacy Sugar', 'કરિયાણું',
                                '', '', '', 0.0, 1, 'કિલો (kg)', '', 1.0, 38.0, 44.0, 10.0, 5.0, '', 0, '', 1, 1700000000000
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

            // Open with Room v10 via MIGRATION_8_9 + MIGRATION_9_10 (non-destructive)
            val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
                .addMigrations(AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10)
                .allowMainThreadQueries()
                .build()
            try {
                runBlocking {
                    val items = roomDb.merchantCatalogDao().getCatalogListByScope("uid-v8::MER-V8")
                    assertEquals(1, items.size)
                    assertEquals("Legacy Sugar", items.first().nameGu)
                    assertEquals("", items.first().shopType)
                }
            } finally {
                roomDb.close()
            }
        } finally {
            context.deleteDatabase(dbName)
        }

        // Verify Supabase migration 20261126_shop_type_catalog_isolation.sql
        val candidates = listOf(
            File("supabase/migrations/20261126_shop_type_catalog_isolation.sql"),
            File("../supabase/migrations/20261126_shop_type_catalog_isolation.sql")
        )
        val sqlFile = candidates.firstOrNull { it.exists() }
        assertNotNull("Expected 20261126_shop_type_catalog_isolation.sql to exist", sqlFile)
        val sql = sqlFile!!.readText()
        assertTrue(sql.contains("ADD COLUMN IF NOT EXISTS shop_type TEXT NOT NULL DEFAULT ''"))
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS public.global_shop_catalog_items"))
        assertTrue(sql.contains("ENABLE ROW LEVEL SECURITY"))
        assertTrue(sql.contains("FORCE ROW LEVEL SECURITY"))
        assertTrue(sql.contains("public.is_platform_admin()"))
        assertTrue(sql.contains("public.is_aal2()"))
        assertTrue(sql.contains("public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')"))
        assertFalse(sql.uppercase().contains("DROP TABLE"))
        assertFalse(sql.uppercase().contains("TRUNCATE "))
    }
}
