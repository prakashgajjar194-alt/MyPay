package com.MyPay.pos

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.model.CustomerEntity
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.SupplierEntity
import com.MyPay.pos.ui.components.CustomersSuppliersDialog
import com.MyPay.pos.ui.components.formatDirectoryBalanceForInput
import com.MyPay.pos.ui.components.normalizePickedPhoneNumber
import com.MyPay.pos.ui.components.sanitizeDirectoryDecimalInput
import com.MyPay.pos.ui.theme.MyApplicationTheme
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class DirectoryContactRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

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
    fun `normalizePickedPhoneNumber cleans Indian country code, leading zero, and formatting`() {
        assertEquals("9876543210", normalizePickedPhoneNumber("+91 98765-43210"))
        assertEquals("9876543210", normalizePickedPhoneNumber("09876543210"))
        assertEquals("9876543210", normalizePickedPhoneNumber("98765 43210"))
        assertEquals("9876543", normalizePickedPhoneNumber("9876543"))
    }

    @Test
    fun `sanitizeDirectoryDecimalInput allows single decimal and normalizes leading dot`() {
        assertEquals("0.5", sanitizeDirectoryDecimalInput(".5"))
        assertEquals("0.", sanitizeDirectoryDecimalInput("."))
        assertEquals("12.34", sanitizeDirectoryDecimalInput("12.3.4"))
        assertEquals("12.5", sanitizeDirectoryDecimalInput("12..5"))
        assertEquals("150.75", sanitizeDirectoryDecimalInput("₹150.75abc"))
        assertEquals("12.5", formatDirectoryBalanceForInput(12.5))
        assertEquals("250", formatDirectoryBalanceForInput(250.0))
        assertEquals("", formatDirectoryBalanceForInput(0.0))
    }

    @Test
    fun `customers suppliers dialog scrolls smoothly to all save buttons when add form is open and sanitizes decimal balance`() {
        var capturedBalance = -1.0
        var capturedAsCustomer = false
        var capturedAsSupplier = false

        composeRule.setContent {
            MyApplicationTheme {
                CustomersSuppliersDialog(
                    customers = listOf(
                        CustomerEntity(id = 1L, name = "Ramesh Traders", phone = "9825011111", udharBalance = 150.0)
                    ),
                    suppliers = emptyList(),
                    canManageCustomers = true,
                    canManageSuppliers = true,
                    onSaveDirectoryContact = { _, _, _, _, _, _, bal, _, asCust, asSup, _, _ ->
                        capturedBalance = bal
                        capturedAsCustomer = asCust
                        capturedAsSupplier = asSup
                    },
                    onToggleCustomerActive = {},
                    onDeleteCustomer = {},
                    onToggleSupplierActive = {},
                    onDeleteSupplier = {},
                    onOpenPartyLedger = {},
                    onDismiss = {}
                )
            }
        }

        // Open Add New Party form
        composeRule.onNodeWithTag("directory_toggle_add_form_btn").performClick()
        composeRule.onNodeWithTag("directory_contact_form_card").assertIsDisplayed()

        // Fill name + malformed multi-dot decimal balance ".7.5" -> "0.75"
        composeRule.onNodeWithTag("directory_name_input").performTextInput("Kiran Stores")
        composeRule.onNodeWithTag("directory_balance_input").performTextInput(".7.5")

        // Unified LazyColumn scrolls cleanly to all three Save buttons
        composeRule.onNodeWithTag("directory_unified_lazy_column")
            .performScrollToNode(hasTestTag("directory_save_customer_btn"))
        composeRule.onNodeWithTag("directory_save_customer_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("directory_save_supplier_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("directory_save_both_btn").assertIsDisplayed()

        // Save Both verifies decimal balance was preserved (not reset to 0.0)
        composeRule.onNodeWithTag("directory_save_both_btn").performClick()
        assertEquals(0.75, capturedBalance, 0.001)
        assertTrue(capturedAsCustomer)
        assertTrue(capturedAsSupplier)
    }

    @Test
    fun `delete button opens confirmation dialog before deleting party`() {
        val deletedCustomerIds = mutableListOf<Long>()
        val sampleCustomer = CustomerEntity(
            id = 42L,
            name = "Patel Kirana",
            phone = "9898012345",
            udharBalance = 320.0,
            isActive = true
        )

        composeRule.setContent {
            MyApplicationTheme {
                CustomersSuppliersDialog(
                    customers = listOf(sampleCustomer),
                    suppliers = emptyList(),
                    canManageCustomers = true,
                    canManageSuppliers = true,
                    onSaveDirectoryContact = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onToggleCustomerActive = {},
                    onDeleteCustomer = { deletedCustomerIds.add(it) },
                    onToggleSupplierActive = {},
                    onDeleteSupplier = {},
                    onOpenPartyLedger = {},
                    onDismiss = {}
                )
            }
        }

        // Tap delete icon -> opens confirmation dialog and does NOT delete yet
        composeRule.onNodeWithTag("directory_unified_lazy_column")
            .performScrollToNode(hasTestTag("directory_delete_customer_42"))
        composeRule.onNodeWithTag("directory_delete_customer_42").performClick()
        composeRule.onNodeWithTag("directory_delete_confirm_dialog").assertIsDisplayed()
        assertTrue(deletedCustomerIds.isEmpty())

        // Cancel dismisses dialog without deleting
        composeRule.onNodeWithTag("directory_delete_cancel_button").performClick()
        composeRule.onNodeWithTag("directory_delete_confirm_dialog").assertDoesNotExist()
        assertTrue(deletedCustomerIds.isEmpty())

        // Tap delete again and confirm -> triggers onDeleteCustomer(42L)
        composeRule.onNodeWithTag("directory_delete_customer_42").performClick()
        composeRule.onNodeWithTag("directory_delete_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("directory_delete_confirm_button").performClick()
        assertEquals(listOf(42L), deletedCustomerIds)
    }

    @Test
    fun `editing customer and tapping save both reuses existing matching supplier id without creating duplicate`() {
        var savedCustId = -1L
        var savedSupId = -1L
        var savedAsCust = false
        var savedAsSup = false

        val existingCust = CustomerEntity(
            id = 11L,
            name = "Shree Ganesh Traders",
            phone = "9825099887",
            udharBalance = 450.5
        )
        val existingSup = SupplierEntity(
            id = 77L,
            name = "shree ganesh traders",
            phone = "9825099887",
            balanceDue = 200.0
        )

        composeRule.setContent {
            MyApplicationTheme {
                CustomersSuppliersDialog(
                    customers = listOf(existingCust),
                    suppliers = listOf(existingSup),
                    canManageCustomers = true,
                    canManageSuppliers = true,
                    onSaveDirectoryContact = { _, _, _, _, _, _, _, _, asCust, asSup, custId, supId ->
                        savedAsCust = asCust
                        savedAsSup = asSup
                        savedCustId = custId
                        savedSupId = supId
                    },
                    onToggleCustomerActive = {},
                    onDeleteCustomer = {},
                    onToggleSupplierActive = {},
                    onDeleteSupplier = {},
                    onOpenPartyLedger = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("directory_unified_lazy_column")
            .performScrollToNode(hasTestTag("directory_edit_customer_11"))
        composeRule.onNodeWithTag("directory_edit_customer_11").performClick()

        composeRule.onNodeWithTag("directory_unified_lazy_column")
            .performScrollToNode(hasTestTag("directory_update_both_btn"))
        composeRule.onNodeWithTag("directory_update_both_btn").performClick()

        assertTrue(savedAsCust)
        assertTrue(savedAsSup)
        assertEquals(11L, savedCustId)
        assertEquals(77L, savedSupId)
    }

    @Test
    fun `khatavahi pill in dashboard dialog invokes party ledger callback and viewModel navigates to ledger`() {
        val openedParties = mutableListOf<String>()
        val sampleCustomer = CustomerEntity(
            id = 5L,
            name = "Jayeshbhai Shah",
            phone = "9876500112",
            udharBalance = 900.0
        )

        composeRule.setContent {
            MyApplicationTheme {
                CustomersSuppliersDialog(
                    customers = listOf(sampleCustomer),
                    suppliers = emptyList(),
                    canManageCustomers = true,
                    canManageSuppliers = true,
                    onSaveDirectoryContact = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onToggleCustomerActive = {},
                    onDeleteCustomer = {},
                    onToggleSupplierActive = {},
                    onDeleteSupplier = {},
                    onOpenPartyLedger = { openedParties.add(it) },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("directory_unified_lazy_column")
            .performScrollToNode(hasTestTag("directory_khatavahi_customer_5"))
        composeRule.onNodeWithTag("directory_khatavahi_customer_5").performClick()
        assertEquals(listOf("Jayeshbhai Shah"), openedParties)

        // Verify ViewModel deep-link wiring closes dialog, routes to LEDGER, and sets/consumes pending party
        val app = ApplicationProvider.getApplicationContext<Application>()
        clearAllPrefs(app)
        val vm = PosViewModel(app)
        vm.signInWithSupabase("khatavahi_${UUID.randomUUID().toString().take(6)}@test.com", "password123")
        awaitCondition { vm.uiState.value.isAuthenticated }
        vm.setCustomersSuppliersOpen(true)
        assertTrue(vm.uiState.value.isCustomersSuppliersOpen)

        vm.openKhatavahiForParty("Jayeshbhai Shah")
        assertFalse(vm.uiState.value.isCustomersSuppliersOpen)
        assertEquals(AppScreen.LEDGER, vm.uiState.value.currentScreen)
        assertEquals("Jayeshbhai Shah", vm.uiState.value.pendingKhatavahiParty)

        vm.consumePendingKhatavahiParty()
        assertNull(vm.uiState.value.pendingKhatavahiParty)
    }

    @Test
    fun `saveDirectoryContact supports dual Customer and Supplier, editing, and Active Inactive toggle`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        clearAllPrefs(app)

        val vm = PosViewModel(app)
        vm.signInWithSupabase("dir_${UUID.randomUUID().toString().take(6)}@test.com", "password123")
        awaitCondition { vm.uiState.value.isAuthenticated }

        val custCollector = launch(Dispatchers.Unconfined) { vm.allCustomers.collect {} }
        val supCollector = launch(Dispatchers.Unconfined) { vm.allSuppliers.collect {} }
        try {
            // Save same contact simultaneously as Customer and Supplier
            vm.saveDirectoryContact(
                name = "મહેશ ટ્રેડર્સ",
                phone = "9825012345",
                email = "mahesh@shop.in",
                address = "મેઇન બજાર, અમદાવાદ",
                gstNumber = "24aabcm1234a1z5",
                notes = "હોલસેલ અને રિટેલ પાર્ટી",
                balance = 500.0,
                isActive = true,
                saveAsCustomer = true,
                saveAsSupplier = true
            )

            awaitCondition { vm.allCustomers.value.isNotEmpty() && vm.allSuppliers.value.isNotEmpty() }
            val savedCust = vm.allCustomers.value.first { it.name == "મહેશ ટ્રેડર્સ" }
            val savedSup = vm.allSuppliers.value.first { it.name == "મહેશ ટ્રેડર્સ" }

            assertEquals("9825012345", savedCust.phone)
            assertEquals("24AABCM1234A1Z5", savedCust.gstNumber)
            assertEquals("9825012345", savedSup.phone)
            assertEquals("મેઇન બજાર, અમદાવાદ", savedSup.address)
            assertTrue(savedCust.isActive)
            assertTrue(savedSup.isActive)

            // Edit Customer locally without affecting Supplier or creating duplicate
            vm.saveDirectoryContact(
                name = "મહેશ પટેલ",
                phone = "9909911223",
                email = "mahesh.new@shop.in",
                address = "SG હાઈવે, અમદાવાદ",
                gstNumber = "24AABCM1234A1Z5",
                notes = "Updated local note",
                balance = 750.0,
                isActive = true,
                saveAsCustomer = true,
                saveAsSupplier = false,
                existingCustomerId = savedCust.id
            )
            awaitCondition { vm.allCustomers.value.any { it.id == savedCust.id && it.name == "મહેશ પટેલ" } }
            assertEquals(1, vm.allCustomers.value.size)
            val editedCust = vm.allCustomers.value.first { it.id == savedCust.id }
            assertEquals("9909911223", editedCust.phone)
            assertEquals(750.0, editedCust.udharBalance, 0.01)

            // Toggle Inactive and confirm both DAO and ViewModel still retain Inactive entry in master list
            vm.toggleCustomerActive(editedCust)
            vm.toggleSupplierActive(savedSup)
            awaitCondition {
                vm.allCustomers.value.firstOrNull { it.id == savedCust.id }?.isActive == false &&
                    vm.allSuppliers.value.firstOrNull { it.id == savedSup.id }?.isActive == false
            }
            assertFalse(vm.repository.getCustomerList().first().isActive)
            assertFalse(vm.repository.getSupplierList().first().isActive)
        } finally {
            custCollector.cancel()
            supCollector.cancel()
        }
    }

    @Test
    fun `sale udhar and purchase record selected customer and supplier name with phone for ledger`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        clearAllPrefs(app)

        val vm = PosViewModel(app)
        vm.signInWithSupabase("ledgerparty_${UUID.randomUUID().toString().take(6)}@test.com", "password123")
        awaitCondition { vm.uiState.value.isAuthenticated }
        val scope = vm.uiState.value.activeMerchantScopeKey

        val prodId = vm.repository.insertProduct(
            ProductItem(
                merchantScopeKey = scope,
                nameGu = "શુદ્ધ ઘી",
                nameEn = "Pure Ghee",
                category = "કરિયાણું",
                sellPrice = 600.0,
                costPrice = 500.0,
                stock = 10.0,
                unit = "kg"
            )
        )
        val prod = vm.repository.getProductById(prodId)!!

        val txCollector = launch(Dispatchers.Unconfined) { vm.allTransactions.collect {} }
        try {
            // 1. Direct Sale with Customer Name + Mobile Number
            vm.addToCart(prod, 1.0)
            vm.completeSaleDirectly(
                customerName = "રમેશભાઈ શાહ",
                paymentMode = "Cash",
                notes = "રોકડ બિલ",
                customerPhone = "9898011223"
            )
            awaitCondition {
                vm.allTransactions.value.any { it.customerName == "રમેશભાઈ શાહ" } &&
                    vm.uiState.value.cartItems.isEmpty()
            }
            val cashTx = vm.repository.getTransactionList().first { it.customerName == "રમેશભાઈ શાહ" }
            assertEquals("9898011223", cashTx.partyPhone)
            assertFalse(cashTx.itemsSummary.contains("📞"))

            // 2. Udhar Sale updates/creates Customer with Phone + Udhar Balance
            vm.addToCart(prod, 1.0)
            val (udharOk, _) = vm.completeUdharSale(
                customerName = "કિશોરભાઈ પટેલ",
                notes = "૧૦ દિવસ બાકી",
                customerPhone = "9725099887"
            )
            assertTrue(udharOk)
            awaitCondition { vm.allTransactions.value.any { it.customerName == "કિશોરભાઈ પટેલ" } }
            val udharCust = vm.repository.findCustomerByName("કિશોરભાઈ પટેલ")
            assertNotNull(udharCust)
            assertEquals("9725099887", udharCust!!.phone)
            assertEquals(600.0, udharCust.udharBalance, 0.01)

            // 3. Purchase / Stock-In with Supplier Name + Mobile Number
            vm.processStockIn(
                productName = "શુદ્ધ ઘી",
                category = "કરિયાણું",
                costPrice = 490.0,
                sellPrice = 600.0,
                quantity = 5.0,
                unit = "kg",
                existingProductId = prodId,
                supplierName = "અમૂલ ડિસ્ટ્રીબ્યુટર",
                supplierPhone = "9824055667",
                notes = "બીલ નં ૧૦૨"
            )
            awaitCondition { vm.allTransactions.value.any { it.customerName == "અમૂલ ડિસ્ટ્રીબ્યુટર" } }
            val buyTx = vm.repository.getTransactionList().first { it.customerName == "અમૂલ ડિસ્ટ્રીબ્યુટર" }
            assertEquals("BUY", buyTx.type)
            assertEquals("9824055667", buyTx.partyPhone)
            assertEquals("SUPPLIER", buyTx.partyType)
            assertNotNull(buyTx.partyId)
            assertTrue(buyTx.itemsSummary.contains("બીલ નં ૧૦૨"))
            assertFalse(buyTx.itemsSummary.contains("📞"))
        } finally {
            txCollector.cancel()
        }
    }
}
