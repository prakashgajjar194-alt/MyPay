package com.MyPay.pos

import android.app.Application
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.model.CustomerEntity
import com.MyPay.pos.data.model.MerchantProfile
import com.MyPay.pos.data.model.StoreTaxConfig
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.data.model.TransactionTaxRecord
import com.MyPay.pos.ui.components.AddGstSlabDialog
import com.MyPay.pos.ui.components.InvoicePreviewDialog
import com.MyPay.pos.ui.components.RichAddItemDialog
import com.MyPay.pos.ui.localization.AppLocalization
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.screens.ShopItemListScreen
import com.MyPay.pos.ui.theme.MyApplicationTheme
import com.MyPay.pos.ui.viewmodel.PosViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h915dp")
class TaxAndInvoiceComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `add gst slab dialog selects 18 percent and confirms`() {
        var confirmedRate: Double? = null
        val enStrings = AppLocalization.forLanguage("en")

        composeRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalAppStrings provides enStrings) {
                    AddGstSlabDialog(
                        selectedRate = 0.0,
                        onConfirm = { confirmedRate = it },
                        onDismiss = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_gst_slab_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("gst_slab_option_18.0").performScrollTo().performClick()
        composeRule.onNodeWithTag("confirm_gst_slab_button").performClick()
        composeRule.waitForIdle()

        assertEquals(18.0, confirmedRate ?: -1.0, 0.001)
    }

    @Test
    fun `invoice preview dialog shows tax invoice totals and never exposes store name outside business banner`() {
        val enStrings = AppLocalization.forLanguage("en")
        val secretStoreName = "રાધે સુપર માર્કેટ"
        val profile = MerchantProfile(
            storeName = secretStoreName,
            ownerName = "Kishor",
            mobileNumber = "9825223119",
            shopAddress = "Nathpura 385560",
            gstNumber = "24AABCU9603R1ZM"
        )
        val tx = TransactionRecord(
            id = 10L,
            customerName = "Kishorbhai Surat",
            upiRef = "INV-REF-1",
            amount = 500.0,
            type = "SELL",
            paymentMode = "UPI",
            timestamp = System.currentTimeMillis()
        )
        val taxRecord = TransactionTaxRecord(
            txKey = "INV-REF-1",
            invoiceNumber = "1",
            taxableAmount = 500.0,
            totalGstAmount = 0.0,
            itemLines = emptyList()
        )

        composeRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalAppStrings provides enStrings) {
                    InvoicePreviewDialog(
                        tx = tx,
                        taxRecord = taxRecord,
                        merchantProfile = profile,
                        storeTaxConfig = StoreTaxConfig(),
                        productTaxMap = emptyMap(),
                        products = emptyList(),
                        savedCustomers = listOf(CustomerEntity(id = 1L, name = "Kishorbhai Surat", phone = "9825223119")),
                        onUpdateTaxConfig = {},
                        onUpdateTaxRecord = { _, _ -> },
                        onCreateNewBill = {},
                        onDismiss = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("invoice_preview_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("TAX INVOICE", substring = true).assertIsDisplayed()
        val wordsNodes = composeRule.onAllNodesWithText("Five Hundred rupees only")
        assertTrue(wordsNodes.fetchSemanticsNodes().isNotEmpty())
        wordsNodes[0].performScrollTo().assertIsDisplayed()

        // Privacy constraint: storeName must NEVER appear in InvoicePreviewDialog
        assertEquals(0, composeRule.onAllNodesWithText(secretStoreName, substring = true).fetchSemanticsNodes().size)

        // Switching to Thermal mode works cleanly and maintains storeName exclusion
        composeRule.onNodeWithTag("invoice_template_THERMAL").performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithText(secretStoreName, substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun `clicking any item in shop item list opens prefilled add dialog and saves a new customized item`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        listOf(
            "mypay_store_prefs",
            "mypay_auth_session_prefs",
            "mypay_pending_reg_prefs",
            "mypay_quick_unlock_prefs"
        ).forEach { name ->
            app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }

        val vm = PosViewModel(app)
        vm.registerStore(
            storeName = "અંબે કિરાણા",
            ownerName = "રમેશભાઈ",
            mobileNumber = "9876543210",
            email = "ambe@test.com",
            upiId = "ambe@okaxis",
            category = "Grocery, Kirana (Grocery Store)"
        )
        val firstCatalogItem = vm.getShopScopedCatalogItems().first()
        val initialCount = vm.getShopScopedCatalogItems().size
        val enStrings = AppLocalization.forLanguage("en")

        composeRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalAppStrings provides enStrings) {
                    val state by vm.uiState.collectAsState()
                    ShopItemListScreen(
                        viewModel = vm,
                        uiState = state,
                        onBack = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()

        // Scroll LazyColumn to first catalog item card and tap it to open prefilled New Item dialog
        val cardTag = "catalog_item_card_${firstCatalogItem.id}"
        composeRule.onNodeWithTag("shop_item_list_lazy_column")
            .performScrollToNode(hasTestTag(cardTag))
        composeRule.onNodeWithTag(cardTag).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("add_catalog_item_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("add_item_template_banner").assertIsDisplayed()

        // Edit just the item name & sale price while keeping the copied category/unit/stock/tax details
        composeRule.onNodeWithTag("add_catalog_item_name_input").performTextClearance()
        composeRule.onNodeWithTag("add_catalog_item_name_input").performTextInput("Sugar Family Pack 5kg")
        composeRule.onNodeWithTag("add_catalog_item_sell_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("add_catalog_item_sell_input").performTextInput("235")

        // Save as a brand-new item
        composeRule.onNodeWithTag("save_catalog_item_button").performClick()
        composeRule.waitForIdle()

        val updatedCatalog = vm.getShopScopedCatalogItems()
        assertEquals(initialCount + 1, updatedCatalog.size)
        // Original template item remains intact
        assertTrue(updatedCatalog.any { it.id == firstCatalogItem.id })
        // Newly created item inherits template's category/unit/costPrice with updated name & sellPrice
        val created = updatedCatalog.firstOrNull { it.nameGu == "Sugar Family Pack 5kg" }
        assertTrue(created != null)
        assertEquals(235.0, created!!.sellPrice, 0.01)
        assertEquals(firstCatalogItem.category, created.category)
        assertEquals(firstCatalogItem.costPrice, created.costPrice, 0.01)
    }

    @Test
    fun `tapping item photo picker in add item dialog shows camera gallery and remove options`() {
        val enStrings = AppLocalization.forLanguage("en")

        composeRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalAppStrings provides enStrings) {
                    RichAddItemDialog(
                        registeredShopCategory = "Grocery, Kirana (Grocery Store)",
                        categories = listOf("Grocery, Kirana (Grocery Store)"),
                        initialPhotoUri = "/tmp/sample_item_photo.jpg",
                        onDismiss = {},
                        onSave = { true to it.nameGu }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_item_photo_picker").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("item_photo_source_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("photo_source_camera_button").assertIsDisplayed()
        composeRule.onNodeWithTag("photo_source_gallery_button").assertIsDisplayed()
        composeRule.onNodeWithTag("photo_source_remove_button").assertIsDisplayed()
    }

    @Test
    fun `clicking existing catalog item shows UPDATE and SAVE AS NEW and UPDATE preserves id and syncs linked inventory`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        listOf(
            "mypay_store_prefs",
            "mypay_auth_session_prefs",
            "mypay_pending_reg_prefs",
            "mypay_quick_unlock_prefs"
        ).forEach { name ->
            app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }

        val vm = PosViewModel(app)
        vm.registerStore(
            storeName = "અંબે કિરાણા",
            ownerName = "રમેશભાઈ",
            mobileNumber = "9876543210",
            email = "ambe@test.com",
            upiId = "ambe@okaxis",
            category = "Grocery, Kirana (Grocery Store)"
        )
        val targetItem = vm.getShopScopedCatalogItems().first()
        val initialCount = vm.getShopScopedCatalogItems().size

        // Wait for registerStore's initial Room seeding coroutine to complete before restocking
        val seedDeadline = System.currentTimeMillis() + 5000L
        while (kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) { vm.repository.getProductList() }.isEmpty() &&
            System.currentTimeMillis() < seedDeadline
        ) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(25)
        }
        // Restock targetItem by +27.0 so its live stock is provably distinct from defaultStock
        val initialSeeded = kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) { vm.repository.getProductList() }
            .firstOrNull { it.catalogItemId == targetItem.id || it.nameGu == targetItem.nameGu }
        val expectedLiveStock = (initialSeeded?.stock ?: 0.0) + 27.0
        vm.addCatalogItemToInventory(
            catalogItem = targetItem,
            stockQty = 27.0,
            sellPrice = targetItem.sellPrice,
            costPrice = targetItem.costPrice
        )
        val deadline = System.currentTimeMillis() + 5000L
        while (kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) { vm.repository.getProductList() }
                .none {
                    (it.catalogItemId == targetItem.id || it.nameGu == targetItem.nameGu) &&
                        kotlin.math.abs(it.stock - expectedLiveStock) < 0.01
                } &&
            System.currentTimeMillis() < deadline
        ) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(25)
        }
        val linkedBefore = kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) { vm.repository.getProductList() }
            .first { it.catalogItemId == targetItem.id || it.nameGu == targetItem.nameGu }
        assertEquals(expectedLiveStock, linkedBefore.stock, 0.01)

        val enStrings = AppLocalization.forLanguage("en")
        composeRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalAppStrings provides enStrings) {
                    val state by vm.uiState.collectAsState()
                    ShopItemListScreen(
                        viewModel = vm,
                        uiState = state,
                        onBack = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Tap existing item card
        val cardTag = "catalog_item_card_${targetItem.id}"
        composeRule.onNodeWithTag("shop_item_list_lazy_column")
            .performScrollToNode(hasTestTag(cardTag))
        composeRule.onNodeWithTag(cardTag).performClick()
        composeRule.waitForIdle()

        // Both UPDATE and SAVE AS NEW must be visible side-by-side in the pinned bottom bar
        composeRule.onNodeWithTag("add_catalog_item_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("update_catalog_item_button").assertIsDisplayed()
        composeRule.onNodeWithTag("save_catalog_item_button").assertIsDisplayed()

        // Edit name and sell price, then click UPDATE
        composeRule.onNodeWithTag("add_catalog_item_name_input").performTextClearance()
        composeRule.onNodeWithTag("add_catalog_item_name_input").performTextInput("Premium Sugar 1kg")
        composeRule.onNodeWithTag("add_catalog_item_sell_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("add_catalog_item_sell_input").performTextInput("58")

        composeRule.onNodeWithTag("update_catalog_item_button").performClick()
        composeRule.waitForIdle()

        // Catalog size stays identical and stable ID is preserved with updated values
        val afterCatalog = vm.getShopScopedCatalogItems()
        assertEquals(initialCount, afterCatalog.size)
        val updatedCatalogItem = afterCatalog.firstOrNull { it.id == targetItem.id }
        assertTrue(updatedCatalogItem != null)
        assertEquals("Premium Sugar 1kg", updatedCatalogItem!!.nameGu)
        assertEquals(58.0, updatedCatalogItem.sellPrice, 0.01)

        // Linked Inventory item receives propagated name & sellPrice while preserving live stock
        val syncDeadline = System.currentTimeMillis() + 5000L
        while (kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) { vm.repository.getProductList() }
                .none { it.id == linkedBefore.id && it.nameGu == "Premium Sugar 1kg" } &&
            System.currentTimeMillis() < syncDeadline
        ) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            composeRule.waitForIdle()
            Thread.sleep(25)
        }
        val linkedAfter = kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) { vm.repository.getProductList() }
            .first { it.id == linkedBefore.id }
        assertEquals("Premium Sugar 1kg", linkedAfter.nameGu)
        assertEquals(58.0, linkedAfter.sellPrice, 0.01)
        assertEquals(expectedLiveStock, linkedAfter.stock, 0.01)
    }

    @Test
    fun `creating brand new item shows only SAVE ITEM button without UPDATE button`() {
        val enStrings = AppLocalization.forLanguage("en")
        composeRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalAppStrings provides enStrings) {
                    RichAddItemDialog(
                        registeredShopCategory = "Grocery, Kirana (Grocery Store)",
                        categories = listOf("Grocery, Kirana (Grocery Store)"),
                        isEditingExistingItem = false,
                        onDismiss = {},
                        onSave = { true to it.nameGu }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_item_save_button").assertIsDisplayed()
        composeRule.onNodeWithTag("add_item_update_button").assertDoesNotExist()
    }
}
