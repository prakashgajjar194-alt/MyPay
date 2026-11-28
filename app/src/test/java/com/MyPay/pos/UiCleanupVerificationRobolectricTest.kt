package com.MyPay.pos

import android.app.Application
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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.model.PlatformAdminStatus
import com.MyPay.pos.security.PlatformAdminRole
import com.MyPay.pos.ui.components.AppOverlayHostLayer
import com.MyPay.pos.ui.components.AppOverlayHostState
import com.MyPay.pos.ui.components.LocalAppOverlayHost
import com.MyPay.pos.ui.localization.AppLocalization
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.screens.DashboardScreen
import com.MyPay.pos.ui.screens.LedgerScreen
import com.MyPay.pos.ui.screens.ShopItemListScreen
import com.MyPay.pos.ui.screens.SuperAdminScreen
import com.MyPay.pos.ui.theme.MyApplicationTheme
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosUiState
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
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
}
