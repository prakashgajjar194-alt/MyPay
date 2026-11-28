package com.MyPay.pos

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.model.ShopCatalogItem
import com.MyPay.pos.data.model.ShopCategoryCatalog
import com.MyPay.pos.data.model.ShopMasterCatalog
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.ui.screens.ReportsAnalyticsHelper
import com.MyPay.pos.ui.viewmodel.AppScreen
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
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ItemListAndReportsRobolectricTest {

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

    private inline fun awaitCondition(timeoutMs: Long = 6_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(25)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `shop scoped item list strictly filters by registered shop type and blocks cross-shop categories`() {
        val foreignMedicalItem = ShopCatalogItem(
            id = "foreign_med",
            nameGu = "પેરાસીટામોલ",
            nameEn = "Paracetamol",
            category = "દવાઓ",
            sellPrice = 20.0,
            costPrice = 12.0,
            unit = "પત્તું (Strip)",
            isCustom = true
        )
        val foreignGarmentItem = ShopCatalogItem(
            id = "foreign_gar",
            nameGu = "કોટન શર્ટ",
            nameEn = "Cotton Shirt",
            category = "મેન્સવેર",
            sellPrice = 499.0,
            costPrice = 300.0,
            unit = "નંગ (Pcs)",
            isCustom = true
        )
        val validGroceryCustomItem = ShopCatalogItem(
            id = "custom_gro_1",
            nameGu = "દેશી ગોળ 1kg",
            nameEn = "Desi Jaggery 1kg",
            category = "કરિયાણું",
            sellPrice = 70.0,
            costPrice = 52.0,
            unit = "કિલો (kg)",
            isCustom = true
        )
        val validCustomSubCatItem = ShopCatalogItem(
            id = "custom_sub_1",
            nameGu = "મેંગો જ્યુસ 1L",
            nameEn = "Mango Juice 1L",
            category = "બેવરેજીસ",
            sellPrice = 110.0,
            costPrice = 85.0,
            unit = "બોટલ (Bottle)",
            isCustom = true
        )

        val groceryList = ShopMasterCatalog.buildShopScopedItemList(
            registeredShopCategory = "Grocery, Kirana",
            customCatalogItems = listOf(
                foreignMedicalItem,
                foreignGarmentItem,
                validGroceryCustomItem,
                validCustomSubCatItem
            ),
            customSubCategories = listOf("બેવરેજીસ")
        )

        assertTrue(groceryList.isNotEmpty())
        assertTrue(groceryList.any { it.id == "custom_gro_1" })
        assertTrue(groceryList.any { it.id == "custom_sub_1" })
        assertFalse(groceryList.any { it.id == "foreign_med" })
        assertFalse(groceryList.any { it.id == "foreign_gar" })
        assertTrue(
            groceryList.all {
                ShopCategoryCatalog.belongsToRegisteredShop(
                    productCategory = it.category,
                    registeredShopCategory = "Grocery, Kirana",
                    customSubCategories = listOf("બેવરેજીસ")
                )
            }
        )

        val medicalList = ShopMasterCatalog.buildShopScopedItemList(
            registeredShopCategory = "દવા, મેડિકલ",
            customCatalogItems = listOf(validGroceryCustomItem, foreignMedicalItem)
        )
        assertTrue(medicalList.any { it.id == "foreign_med" })
        assertFalse(medicalList.any { it.id == "custom_gro_1" })
    }

    @Test
    fun `viewmodel custom item list enforces shop scope and adds selected list item into inventory atomically`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        clearAllPrefs(app)

        val vm = PosViewModel(app)
        vm.registerStore(
            storeName = "અંબે કિરાણા સ્ટોર",
            ownerName = "રમેશભાઈ",
            mobileNumber = "9876543210",
            email = "ambe.kirana@test.com",
            upiId = "ambe@okaxis",
            category = "Grocery, Kirana"
        )
        awaitCondition { vm.repository.getProductList().isNotEmpty() }

        // Attempting to add a Medical-category item into a Grocery shop's Item List must be rejected
        val crossShopResult = vm.addCustomItemToCatalogList(
            nameGu = "કફ સીરપ",
            nameEn = "Cough Syrup",
            category = "દવાઓ",
            sellPrice = 95.0,
            costPrice = 70.0
        )
        assertFalse(crossShopResult.first)
        assertFalse(vm.uiState.value.customCatalogItems.any { it.nameGu == "કફ સીરપ" })

        // Adding a custom Grocery item to the separate Item List (without adding to inventory yet)
        val validAddResult = vm.addCustomItemToCatalogList(
            nameGu = "કાશ્મીરી બદામ 250g",
            nameEn = "Kashmiri Almonds 250g",
            category = "ડ્રાયફ્રુટ્સ",
            sellPrice = 240.0,
            costPrice = 195.0,
            unit = "પેકેટ (Pkt)",
            defaultStock = 12.0,
            minStockAlert = 3.0,
            alsoAddToInventory = false
        )
        assertTrue(validAddResult.first)

        val scopedItems = vm.getShopScopedCatalogItems()
        val addedCatalogItem = scopedItems.firstOrNull { it.nameGu == "કાશ્મીરી બદામ 250g" }
        assertNotNull(addedCatalogItem)
        assertFalse(vm.repository.getProductList().any { it.nameGu == "કાશ્મીરી બદામ 250g" })

        // Now add that item from the separate Item List directly into Inventory
        vm.addCatalogItemToInventory(
            catalogItem = addedCatalogItem!!,
            stockQty = 15.0,
            sellPrice = 245.0,
            costPrice = 195.0
        )
        awaitCondition { vm.repository.getProductList().any { it.nameGu == "કાશ્મીરી બદામ 250g" } }

        val insertedProduct = vm.repository.getProductList().firstOrNull { it.nameGu == "કાશ્મીરી બદામ 250g" }
        assertNotNull(insertedProduct)
        assertEquals(15.0, insertedProduct!!.stock, 0.01)
        assertEquals(245.0, insertedProduct.sellPrice, 0.01)

        // Adding the same catalog item again increases existing inventory stock instead of creating a duplicate
        vm.addCatalogItemToInventory(
            catalogItem = addedCatalogItem,
            stockQty = 5.0,
            sellPrice = 245.0,
            costPrice = 195.0
        )
        awaitCondition {
            (vm.repository.getProductList().firstOrNull { it.nameGu == "કાશ્મીરી બદામ 250g" }?.stock ?: 0.0) >= 20.0
        }
        val matchingProducts = vm.repository.getProductList().filter { it.nameGu == "કાશ્મીરી બદામ 250g" }
        assertEquals(1, matchingProducts.size)
        assertEquals(20.0, matchingProducts.first().stock, 0.01)
    }

    @Test
    fun `reports analytics computes real sales trend buckets and viewmodel navigates cleanly for reports and item list`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        clearAllPrefs(app)

        val vm = PosViewModel(app)
        vm.registerStore(
            storeName = "પટેલ સુપરમાર્ટ",
            ownerName = "કિરણ પટેલ",
            mobileNumber = "9898989898",
            email = "patel.mart@test.com",
            upiId = "patel@okicici",
            category = "Grocery, Kirana"
        )

        val baseCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val morningMillis = baseCal.timeInMillis
        val eveningCal = (baseCal.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 19) }
        val eveningMillis = eveningCal.timeInMillis

        val txs = listOf(
            TransactionRecord(
                id = 1L,
                customerName = "મહેશભાઈ",
                upiRef = "REF-1001",
                amount = 1200.0,
                type = "SELL",
                paymentMode = "UPI",
                timestamp = morningMillis
            ),
            TransactionRecord(
                id = 2L,
                customerName = "રમેશભાઈ",
                upiRef = "CASH-1002",
                amount = 800.0,
                type = "SELL",
                paymentMode = "રોકડ",
                timestamp = eveningMillis
            ),
            TransactionRecord(
                id = 3L,
                customerName = "આર.કે. ટ્રેડર્સ",
                upiRef = "BUY-1003",
                amount = 3000.0,
                type = "BUY",
                paymentMode = "રોકડ",
                timestamp = morningMillis
            )
        )

        val todayBuckets = ReportsAnalyticsHelper.buildSalesTrendBuckets(
            periodTransactions = txs,
            period = "TODAY",
            nowMillis = eveningMillis
        )
        assertEquals(4, todayBuckets.size)
        // Only SELL transactions (1200 in 6-12h bucket and 800 in 18-24h bucket) should appear
        assertEquals(1200.0, todayBuckets[1].salesAmount, 0.01)
        assertEquals(800.0, todayBuckets[3].salesAmount, 0.01)
        assertEquals(2000.0, todayBuckets.sumOf { it.salesAmount }, 0.01)

        // Navigation flow: DASHBOARD -> REPORTS -> Back -> DASHBOARD
        assertEquals(AppScreen.DASHBOARD, vm.uiState.value.currentScreen)
        vm.openReportsScreen(period = "MONTH", reportTab = "PURCHASE")
        assertEquals(AppScreen.REPORTS, vm.uiState.value.currentScreen)
        assertEquals("MONTH", vm.uiState.value.selectedReportPeriod)
        assertEquals("PURCHASE", vm.uiState.value.selectedReportTab)

        vm.setReportPeriod("WEEK")
        vm.setReportTab("UDHAR")
        assertEquals("WEEK", vm.uiState.value.selectedReportPeriod)
        assertEquals("UDHAR", vm.uiState.value.selectedReportTab)

        vm.navigateBack()
        assertEquals(AppScreen.DASHBOARD, vm.uiState.value.currentScreen)

        // Navigation flow: INVENTORY -> ITEM_LIST -> Back -> INVENTORY
        vm.navigateTo(AppScreen.INVENTORY)
        assertEquals(AppScreen.INVENTORY, vm.uiState.value.currentScreen)

        vm.openItemListScreen()
        assertEquals(AppScreen.ITEM_LIST, vm.uiState.value.currentScreen)

        vm.navigateBack()
        assertEquals(AppScreen.INVENTORY, vm.uiState.value.currentScreen)
    }
}
