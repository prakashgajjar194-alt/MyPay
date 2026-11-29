package com.MyPay.pos

import android.app.Application
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.model.BillingUnitCatalog
import com.MyPay.pos.data.model.MerchantProfile
import com.MyPay.pos.data.model.PlatformAdminStatus
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.security.PlatformAdminRole
import com.MyPay.pos.ui.components.AppOverlayHostLayer
import com.MyPay.pos.ui.components.AppOverlayHostState
import com.MyPay.pos.ui.components.LocalAppOverlayHost
import com.MyPay.pos.ui.components.RichAddItemDialog
import com.MyPay.pos.ui.components.buildInventoryStockSummaryStatement
import com.MyPay.pos.ui.localization.AppLocalization
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.screens.CustomerQrScreen
import com.MyPay.pos.ui.screens.DashboardScreen
import com.MyPay.pos.ui.screens.InventoryScreen
import com.MyPay.pos.ui.screens.LedgerScreen
import com.MyPay.pos.ui.screens.SettingsScreen
import com.MyPay.pos.ui.screens.ShopItemListScreen
import com.MyPay.pos.ui.screens.SuperAdminScreen
import com.MyPay.pos.ui.theme.MyApplicationTheme
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosUiState
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class UiCleanupVerificationRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `DashboardScreen shows only 2 Quick Actions, removes All Features section, and keeps single Item List button in Stock Status card`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PosViewModel(app)
        val guStrings = AppLocalization.forLanguage("gu")
        var navigatedScreen: AppScreen? = null

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                CompositionLocalProvider(
                    LocalAppStrings provides guStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val state by vm.uiState.collectAsState()
                        DashboardScreen(
                            viewModel = vm,
                            uiState = state,
                            onNavigate = { navigatedScreen = it }
                        )
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Quick Actions row contains ONLY Buy (ખરીદી કરો) and Customers / Suppliers (ગ્રાહક / સપ્લાયર)
        composeRule.onNodeWithTag("dashboard_quick_actions_row")
            .performScrollTo()
            .assertIsDisplayed()
            .assert(hasAnyDescendant(hasText("ખરીદી કરો")))
            .assert(hasAnyDescendant(hasText("ગ્રાહક / સપ્લાયર")))
            .assert(!hasAnyDescendant(hasText("વેચાણ કરો")))
            .assert(!hasAnyDescendant(hasText("સ્ટોક")))
            .assert(!hasAnyDescendant(hasText("ખાતાવહી")))
            .assert(!hasAnyDescendant(hasText("રિપોર્ટ")))

        // Clicking Buy opens Buy modal; clicking Customers / Suppliers opens that modal
        composeRule.onNodeWithText("ખરીદી કરો").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(vm.uiState.value.isBuyModalOpen)
        vm.closeBuyModal()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("ગ્રાહક / સપ્લાયર").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(vm.uiState.value.isCustomersSuppliersOpen)
        vm.setCustomersSuppliersOpen(false)
        composeRule.waitForIdle()

        // 2. Stock Status card has only the primary Item List button (no duplicate Inventory OutlinedButton)
        //    and tapping the card navigates to AppScreen.INVENTORY
        composeRule.onNodeWithTag("dashboard_stock_status_card")
            .performScrollTo()
            .assertIsDisplayed()
            .assert(!hasAnyDescendant(hasText(guStrings.navInventory)))
        composeRule.onNodeWithTag("dashboard_open_item_list_button")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("dashboard_stock_status_card").performClick()
        composeRule.waitForIdle()
        assertEquals(AppScreen.INVENTORY, navigatedScreen)

        // 3. Section 6 ("⚡ All Features") is completely removed
        composeRule.onNodeWithText("⚡ બધી સુવિધાઓ", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("⚡ All Features", substring = true).assertDoesNotExist()
    }

    @Test
    fun `ShopItemListScreen removes top-right Add button and shows compact Add Item card at top without scrolling`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PosViewModel(app)
        val enStrings = AppLocalization.forLanguage("en")

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                CompositionLocalProvider(
                    LocalAppStrings provides enStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val state by vm.uiState.collectAsState()
                        ShopItemListScreen(
                            uiState = state,
                            viewModel = vm,
                            onBack = {}
                        )
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("item_list_top_add_item_button").assertDoesNotExist()
        // Old status banner hint is removed; compact Add Item card is first item in LazyColumn with item count badge
        composeRule.onNodeWithText(enStrings.itemListTapToCreateHint, substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag("item_list_add_card_count_badge", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("item_list_bottom_add_item_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_catalog_item_dialog").assertIsDisplayed()
    }

    @Test
    fun `LedgerScreen removes duplicate top-header Add Entry button and keeps bottom-right FAB`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PosViewModel(app)
        val enStrings = AppLocalization.forLanguage("en")

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                CompositionLocalProvider(
                    LocalAppStrings provides enStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val state by vm.uiState.collectAsState()
                        LedgerScreen(viewModel = vm, uiState = state)
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ledger_header_add_entry_button").assertDoesNotExist()
        composeRule.onNodeWithTag("daily_book_add_entry_button").assertIsDisplayed()
        // Unified circular Sync, Backup, and Share buttons in Ledger top header
        composeRule.onNodeWithTag("ledger_sync_supabase_button").assertIsDisplayed()
        composeRule.onNodeWithTag("ledger_drive_backup_button").assertIsDisplayed()
        composeRule.onNodeWithTag("ledger_share_statement_button").assertIsDisplayed()
    }

    @Test
    fun `SuperAdminScreen displays exact 6-tab order and removes Pending UTR Approvals and SBI Bank`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PosViewModel(app)

        val uiStateField = PosViewModel::class.java.getDeclaredField("_uiState")
        uiStateField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val uiStateFlow = uiStateField.get(vm) as MutableStateFlow<PosUiState>
        uiStateFlow.value = uiStateFlow.value.copy(
            isAdminLoggedIn = true,
            platformAdminStatus = PlatformAdminStatus(
                isPlatformAdmin = true,
                role = PlatformAdminRole.SUPER_ADMIN,
                aal = "aal2",
                isAal2 = true
            )
        )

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

        // Verify exact 6-tab order and titles
        val expectedTabs = listOf(
            "Merchants",
            "Item Catalog",
            "Key Generator",
            "Plans",
            "Referrals",
            "Audit & Reset"
        )
        expectedTabs.forEachIndexed { index, title ->
            composeRule.onNodeWithTag("super_admin_tab_$index")
                .performScrollTo()
                .assertTextContains(title)
        }
        composeRule.onNodeWithTag("super_admin_tab_6").assertDoesNotExist()
        composeRule.onNodeWithTag("super_admin_tab_utr_badge").assertDoesNotExist()
        composeRule.onNodeWithText("SBI Bank").assertDoesNotExist()

        // Tab 0: Merchants
        composeRule.onNodeWithTag("admin_merchant_audit_table").assertIsDisplayed()

        // Tab 1: Item Catalog (moved to second position)
        composeRule.onNodeWithTag("super_admin_tab_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_global_catalog_upload_card").performScrollTo().assertIsDisplayed()

        // Tab 2: Key Generator (no Pending UTR Approvals card)
        composeRule.onNodeWithTag("super_admin_tab_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_license_generator_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("admin_utr_approvals_card").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_utr_pending_badge").assertDoesNotExist()

        // Tab 3: Plans
        composeRule.onNodeWithTag("super_admin_tab_3").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_plans_card").performScrollTo().assertIsDisplayed()

        // Tab 4: Referrals
        composeRule.onNodeWithTag("super_admin_tab_4").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_referrals_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("admin_sbi_card").assertDoesNotExist()

        // Tab 5: Audit & Reset
        composeRule.onNodeWithTag("super_admin_tab_5").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_audit_logs_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("admin_system_reset_card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `InventoryScreen replaces oversized empty-state card with lightweight notice and hides duplicate scanner icon when hardware scanner is connected`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PosViewModel(app)
        runBlocking(Dispatchers.IO) {
            vm.repository.setActiveScope("uid-empty-inv-test::merch-empty-inv-test")
        }
        val enStrings = AppLocalization.forLanguage("en")

        // State 1: Hardware scanner connected -> header badge shown, search bar duplicate scanner icon hidden
        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                CompositionLocalProvider(
                    LocalAppStrings provides enStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val state by vm.uiState.collectAsState()
                        InventoryScreen(
                            viewModel = vm,
                            uiState = state,
                            hardwareScannerConnectedOverride = true
                        )
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Oversized empty-state card & duplicate Open Item List button are removed
        composeRule.onNodeWithTag("inventory_empty_open_item_list_card").assertDoesNotExist()
        composeRule.onNodeWithTag("inventory_empty_open_item_list_btn").assertDoesNotExist()
        // Lightweight empty-state notice is displayed
        composeRule.onNodeWithTag("inventory_empty_state_notice").assertIsDisplayed()
        // Duplicate scanner icon in search bar is hidden when HardwareScannerReadyBadge is shown
        composeRule.onNodeWithTag("inventory_scanner_test_button").assertDoesNotExist()
    }

    @Test
    fun `InventoryScreen keeps search bar scanner icon visible when no hardware scanner is connected`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PosViewModel(app)
        val enStrings = AppLocalization.forLanguage("en")

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                CompositionLocalProvider(
                    LocalAppStrings provides enStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val state by vm.uiState.collectAsState()
                        InventoryScreen(
                            viewModel = vm,
                            uiState = state,
                            hardwareScannerConnectedOverride = false
                        )
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("inventory_scanner_test_button").assertIsDisplayed()
    }

    @Test
    fun `SettingsScreen merges duplicate Privacy Policy buttons into one button opening dialog with browser link`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PosViewModel(app)
        val enStrings = AppLocalization.forLanguage("en")

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                CompositionLocalProvider(
                    LocalAppStrings provides enStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val state by vm.uiState.collectAsState()
                        SettingsScreen(viewModel = vm, uiState = state)
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_privacy_legal_section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_privacy_policy_browser_button").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_privacy_policy_summary_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Privacy Policy")
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("privacy_policy_summary_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_summary_open_browser_button")
            .assertIsDisplayed()
            .assertTextContains("Open Full Privacy Policy in Browser")
        composeRule.onNodeWithTag("privacy_summary_close_button")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `CustomerQrScreen builds custom bill with dynamic QR, validates zero amount, saves bill and shows receipt dialog`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PosViewModel(app)
        runBlocking(Dispatchers.IO) {
            vm.repository.setActiveScope("uid-custom-qr-test::merch-custom-qr-test")
        }
        val enStrings = AppLocalization.forLanguage("en")
        var wentBack = false

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                // Keep WhileSubscribed allTransactions StateFlow active during test
                val ignoredTransactions by vm.allTransactions.collectAsState()
                CompositionLocalProvider(
                    LocalAppStrings provides enStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val state by vm.uiState.collectAsState()
                        CustomerQrScreen(
                            viewModel = vm,
                            uiState = state,
                            onBack = { wentBack = true }
                        )
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Submitting with empty/0 amount must show inline error instead of silently creating a fake ₹150 bill
        composeRule.onNodeWithTag("customer_qr_paid_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_qr_error_text").assertIsDisplayed()

        // 2. Add a custom line item (1 x ₹300 = ₹300) + ₹50 discount => Net ₹250
        composeRule.onNodeWithTag("customer_qr_add_line_item_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_qr_line_item_name_input").performScrollTo().performTextInput("Service Charge")
        composeRule.onNodeWithTag("customer_qr_line_item_rate_input").performScrollTo().performTextInput("300")
        composeRule.onNodeWithTag("customer_qr_add_line_item_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("customer_qr_line_items_list").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("customer_qr_discount_input").performScrollTo().performTextInput("50")
        composeRule.waitForIdle()

        // Selecting Udhar without a customer name must show validation error
        composeRule.onNodeWithTag("customer_qr_mode_UDHAR").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_qr_paid_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_qr_error_text").assertIsDisplayed()

        // Switch back to UPI and fill customer details
        composeRule.onNodeWithTag("customer_qr_mode_UPI").performScrollTo().performClick()
        composeRule.onNodeWithTag("customer_qr_customer_name_input").performScrollTo().performTextInput("Ramesh Patel")
        composeRule.onNodeWithTag("customer_qr_bill_note_input").performScrollTo().performTextInput("Urgent order")
        composeRule.waitForIdle()

        // Live payable amount reflects ₹250.00 (₹300 - ₹50)
        composeRule.onNodeWithTag("customer_qr_live_amount_text")
            .performScrollTo()
            .assertTextContains("250", substring = true)

        // 3. Create Custom Bill -> persists transaction and opens Custom Bill Receipt Dialog
        composeRule.onNodeWithTag("customer_qr_paid_button").performClick()
        composeRule.waitUntil(timeoutMillis = 6_000) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.allTransactions.value.any { it.customerName == "Ramesh Patel" && it.amount == 250.0 }
        }
        shadowOf(Looper.getMainLooper()).idle()
        composeRule.waitForIdle()

        val savedTx = vm.allTransactions.value.first { it.customerName == "Ramesh Patel" && it.amount == 250.0 }
        assertTrue(savedTx.itemsSummary.contains("Service Charge"))
        assertTrue(savedTx.itemsSummary.contains("Urgent order"))
        assertEquals(50.0, savedTx.discountAmount, 0.01)

        composeRule.onNodeWithTag("customer_qr_bill_created_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("customer_qr_receipt_share_button").assertIsDisplayed()
        composeRule.onNodeWithTag("customer_qr_receipt_done_button").performClick()
        composeRule.waitForIdle()
        assertTrue(wentBack)
    }

    @Test
    fun `EditInventoryItemDialog replaces manual unit text field with global unit dropdown and saves selected unit`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PosViewModel(app)
        val scope = "uid-edit-unit-test::merch-edit-unit-test"
        val registeredCategory = vm.uiState.value.merchantProfile.category
        val seededProduct = runBlocking(Dispatchers.IO) {
            vm.repository.setActiveScope(scope)
            val id = vm.repository.insertProduct(
                ProductItem(
                    nameGu = "સીંગતેલ ડબ્બો",
                    nameEn = "Groundnut Oil",
                    category = registeredCategory,
                    costPrice = 150.0,
                    sellPrice = 180.0,
                    stock = 12.0,
                    unit = "Custom Jar",
                    minStockAlert = 3.0,
                    merchantScopeKey = scope
                )
            )
            vm.repository.getProductList().first { it.id == id }
        }
        val enStrings = AppLocalization.forLanguage("en")

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                val ignoredProducts by vm.allProducts.collectAsState()
                CompositionLocalProvider(
                    LocalAppStrings provides enStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val state by vm.uiState.collectAsState()
                        InventoryScreen(
                            viewModel = vm,
                            uiState = state,
                            hardwareScannerConnectedOverride = false
                        )
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("edit_inventory_item_${seededProduct.id}")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        // Open Edit dialog for the seeded item
        composeRule.onNodeWithTag("edit_inventory_item_${seededProduct.id}").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_inventory_item_dialog").assertIsDisplayed()

        // Open global unit dropdown (index 0 = preserved custom unit "Custom Jar", index 2 = "લિટર (Litre)")
        composeRule.onNodeWithTag("edit_inventory_unit_dropdown")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        // Custom unit is preserved at option 0, and global standard unit "લિટર (Litre)" is selectable
        composeRule.onNodeWithTag("edit_inventory_unit_option_0").assertIsDisplayed()
        val litreIdx = 1 + BillingUnitCatalog.standardBillingUnits.indexOf("લિટર (Litre)")
        composeRule.onNodeWithTag("edit_inventory_unit_option_$litreIdx").performClick()
        composeRule.waitForIdle()

        // Save and verify Room product unit updated cleanly
        composeRule.onNodeWithTag("edit_inventory_save_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.allProducts.value.any { it.id == seededProduct.id && it.unit == "લિટર (Litre)" }
        }
        val updated = runBlocking(Dispatchers.IO) {
            vm.repository.getProductList().first { it.id == seededProduct.id }
        }
        assertEquals("લિટર (Litre)", updated.unit)
    }

    @Test
    fun `RichAddItemDialog hides Tax included switch when merchant has no Tax GST data and shows it when configured`() {
        val enStrings = AppLocalization.forLanguage("en")
        val hasTaxDataState = MutableStateFlow(false)
        val initialGstState = MutableStateFlow(0.0)

        composeRule.setContent {
            MyApplicationTheme {
                val hasTaxData by hasTaxDataState.collectAsState()
                val initialGst by initialGstState.collectAsState()
                CompositionLocalProvider(LocalAppStrings provides enStrings) {
                    androidx.compose.runtime.key(hasTaxData, initialGst) {
                        RichAddItemDialog(
                            registeredShopCategory = "Grocery, Kirana (Grocery Store)",
                            categories = listOf("Grains"),
                            hasMerchantTaxData = hasTaxData,
                            initialGstPercent = initialGst,
                            onDismiss = {},
                            onSave = { true to it.nameGu }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Non-GST merchant & 0% item GST -> Tax included switch is hidden
        composeRule.onNodeWithTag("add_item_tax_included_switch").assertDoesNotExist()

        // 2. Merchant configured GSTIN / store tax data -> Tax included switch is visible
        hasTaxDataState.value = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_item_tax_included_switch").performScrollTo().assertIsDisplayed()

        // 3. Merchant has no store GSTIN, but item has GST % > 0 -> Tax included switch is visible
        hasTaxDataState.value = false
        initialGstState.value = 18.0
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_item_tax_included_switch").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `InventoryScreen displays unified Sync Backup Share circular header buttons and formats Stock Summary statement`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PosViewModel(app)
        val enStrings = AppLocalization.forLanguage("en")

        composeRule.setContent {
            MyApplicationTheme {
                val overlayHost = remember { AppOverlayHostState() }
                CompositionLocalProvider(
                    LocalAppStrings provides enStrings,
                    LocalAppOverlayHost provides overlayHost
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val state by vm.uiState.collectAsState()
                        InventoryScreen(
                            viewModel = vm,
                            uiState = state,
                            hardwareScannerConnectedOverride = false
                        )
                        AppOverlayHostLayer(state = overlayHost)
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Exact 3-button right-aligned header group: Sync | Backup | Share
        composeRule.onNodeWithTag("supabase_sync_button").assertIsDisplayed()
        composeRule.onNodeWithTag("inventory_drive_backup_button").assertIsDisplayed()
        composeRule.onNodeWithTag("inventory_share_stock_button").assertIsDisplayed()

        // Verify Stock Summary statement includes Store Name, Total Items, Low Stock count, and Total Stock Value
        val summary = buildInventoryStockSummaryStatement(
            merchantProfile = MerchantProfile(
                storeName = "Shree Kirana Mart",
                shopAddress = "Main Bazar, Rajkot",
                gstNumber = "24AABCS1234A1Z5"
            ),
            shopProducts = listOf(
                ProductItem(nameGu = "ચોખા", nameEn = "Rice", category = "Grains", costPrice = 50.0, sellPrice = 60.0, stock = 10.0, minStockAlert = 2.0),
                ProductItem(nameGu = "તેલ", nameEn = "Oil", category = "Grains", costPrice = 120.0, sellPrice = 140.0, stock = 1.0, minStockAlert = 5.0)
            ),
            strings = enStrings
        )
        assertTrue(summary.contains("Shree Kirana Mart"))
        assertTrue(summary.contains("${enStrings.invTotalItems}: 2"))
        assertTrue(summary.contains("${enStrings.invLowStock}: 1"))
        assertTrue(summary.contains("₹620"))
    }
}
