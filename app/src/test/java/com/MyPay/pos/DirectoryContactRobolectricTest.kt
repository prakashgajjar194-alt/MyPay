package com.MyPay.pos

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.ui.components.normalizePickedPhoneNumber
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DirectoryContactRobolectricTest {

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
