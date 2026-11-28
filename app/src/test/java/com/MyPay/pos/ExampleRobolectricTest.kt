package com.MyPay.pos

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.CartItem
import com.MyPay.pos.data.model.DailyBookDateHelper
import com.MyPay.pos.data.model.DailyBookTitleRouter
import com.MyPay.pos.data.model.MerchantMembership
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.ShopCategoryCatalog
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.data.repository.PosRepository
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import android.os.Looper
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("MyPay", appName)
  }

  @Test
  fun `daily book preset titles route correctly to jama and udhar`() {
    val jamaResult = DailyBookTitleRouter.resolveRoutingForTitle("ઉઘરાણી જમા")
    assertEquals("SELL", jamaResult.routedType)
    assertTrue(jamaResult.isAutoDetected)

    val udharSaleResult = DailyBookTitleRouter.resolveRoutingForTitle("ઉધાર વેચાણ")
    assertEquals("SELL", udharSaleResult.routedType)
    assertTrue(udharSaleResult.isAutoDetected)

    val expenseResult = DailyBookTitleRouter.resolveRoutingForTitle("દુકાન ખર્ચ")
    assertEquals("BUY", expenseResult.routedType)
    assertTrue(expenseResult.isAutoDetected)

    val purchaseResult = DailyBookTitleRouter.resolveRoutingForTitle("માલ ખરીદી")
    assertEquals("BUY", purchaseResult.routedType)
  }

  @Test
  fun `custom title keywords auto detect rojmel side and manual override works`() {
    val customExpense = DailyBookTitleRouter.resolveRoutingForTitle("લાઈટ બિલ ખર્ચ")
    assertEquals("BUY", customExpense.routedType)

    val customUdharSale = DailyBookTitleRouter.resolveRoutingForTitle("બાકી વેચાણ બિલ")
    assertEquals("SELL", customUdharSale.routedType)

    val customIncome = DailyBookTitleRouter.resolveRoutingForTitle("કમિશન આવક")
    assertEquals("SELL", customIncome.routedType)

    val overridden = DailyBookTitleRouter.resolveRoutingForTitle("અન્ય વ્યવહાર", manualTypeOverride = "BUY")
    assertEquals("BUY", overridden.routedType)
  }

  @Test
  fun `effective title falls back cleanly for legacy transactions`() {
    val legacySell = TransactionRecord(customerName = "Test", upiRef = "U1", amount = 100.0, type = "SELL", entryTitle = "")
    val legacyBuy = TransactionRecord(customerName = "Test", upiRef = "B1", amount = 100.0, type = "BUY", entryTitle = "")

    assertEquals("વેચાણ આવક", DailyBookTitleRouter.effectiveTitle(legacySell))
    assertEquals("માલ ખરીદી", DailyBookTitleRouter.effectiveTitle(legacyBuy))
  }

  @Test
  fun `registered merchant identity fields stay non-editable and upi updates only via security check`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val prefs = app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE)
    prefs.edit()
      .clear()
      .putBoolean("is_registered", true)
      .putString("store_name", "જય અંબે સ્ટોર")
      .putString("owner_name", "મહેશભાઈ પટેલ")
      .putString("mobile_number", "9876543210")
      .putString("merchant_email", "mahesh@example.com")
      .putString("upi_vpa", "jaiambe@sbi")
      .putString("merchant_security_pin", "5678")
      .putBoolean("has_custom_security_pin", true)
      .commit()

    val vm = PosViewModel(app)

    // Attempt to mutate locked fields through general profile save & email helper
    vm.saveMerchantProfile(
      storeName = "હેક્ડ સ્ટોર",
      ownerName = "અન્ય વ્યક્તિ",
      mobileNumber = "1111111111",
      email = "hacker@example.com",
      upiVpa = "hacker@upi",
      category = "Grocery, Kirana (Grocery Store)",
      soundboxEnabled = true,
      soundboxLanguage = "ગુજરાતી"
    )
    vm.updateRegisteredEmail("another@example.com")

    val profileAfterSave = vm.uiState.value.merchantProfile
    assertEquals("જય અંબે સ્ટોર", profileAfterSave.storeName)
    assertEquals("મહેશભાઈ પટેલ", profileAfterSave.ownerName)
    assertEquals("9876543210", profileAfterSave.mobileNumber)
    assertEquals("mahesh@example.com", profileAfterSave.email)
    assertEquals("jaiambe@sbi", profileAfterSave.upiVpa)

    // Wrong PIN must fail
    val wrongPin = vm.updateUpiWithSecurity("newshop@okaxis", "newshop@okaxis", "1234", "3210")
    assertFalse(wrongPin.first)
    assertEquals("jaiambe@sbi", vm.uiState.value.merchantProfile.upiVpa)

    // Wrong mobile last 4 digits must fail
    val wrongMobile = vm.updateUpiWithSecurity("newshop@okaxis", "newshop@okaxis", "5678", "9999")
    assertFalse(wrongMobile.first)
    assertEquals("jaiambe@sbi", vm.uiState.value.merchantProfile.upiVpa)

    // Valid PIN + last 4 digits + matching valid UPI succeeds
    val validUpdate = vm.updateUpiWithSecurity("newshop@okaxis", "newshop@okaxis", "5678", "3210")
    assertTrue(validUpdate.first)
    assertEquals("newshop@okaxis", vm.uiState.value.merchantProfile.upiVpa)
    assertTrue(vm.uiState.value.lastUpiUpdatedAt > 0L)
  }

  @Test
  fun `shop category catalog provides all 12 requested categories and matches legacy aliases`() {
    assertEquals(12, ShopCategoryCatalog.defaultOptions.size)
    assertTrue(ShopCategoryCatalog.defaultCategoryNames.contains("Grocery, Kirana (Grocery Store)"))
    assertTrue(ShopCategoryCatalog.defaultCategoryNames.contains("કપડાં, સાડી (Garment Store)"))
    assertTrue(ShopCategoryCatalog.defaultCategoryNames.contains("મોબાઇલ, Accessories (Mobile Shop)"))
    assertTrue(ShopCategoryCatalog.defaultCategoryNames.contains("દવા, મેડિકલ (Medical Store)"))
    assertTrue(ShopCategoryCatalog.defaultCategoryNames.contains("ઇલેક્ટ્રોનિક્સ (Electronics Shop)"))
    assertTrue(ShopCategoryCatalog.defaultCategoryNames.contains("શાકભાજી, ફળ (Vegetable & Fruit Shop)"))
    assertTrue(ShopCategoryCatalog.defaultCategoryNames.contains("સ્ટેશનરી, પુસ્તકો (Stationery Shop)"))
    assertTrue(ShopCategoryCatalog.defaultCategoryNames.contains("હાર્ડવેર, કલર (Hardware Store)"))
    assertTrue(ShopCategoryCatalog.defaultCategoryNames.contains("જૂતાં, ચપ્પલ (Footwear Shop)"))
    assertTrue(ShopCategoryCatalog.defaultCategoryNames.contains("કોસ્મેટિક્સ (Cosmetics Store)"))
    assertTrue(ShopCategoryCatalog.defaultCategoryNames.contains("મીઠાઈ, નાસ્તો (Sweet & Snacks Shop)"))
    assertTrue(ShopCategoryCatalog.defaultCategoryNames.contains("જનરલ વસ્તુઓ (General Store)"))

    assertTrue(ShopCategoryCatalog.matchesCategory("કરિયાણું", "Grocery, Kirana (Grocery Store)"))
    assertTrue(ShopCategoryCatalog.matchesCategory("જૂતાં, ચપ્પલ (Footwear Shop)", "જૂતાં, ચપ્પલ (Footwear Shop)"))
    assertFalse(ShopCategoryCatalog.matchesCategory("મેન્સવેર", "Grocery, Kirana (Grocery Store)"))
  }

  @Test
  fun `custom inventory category can be added persisted and deduplicated`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()

    val vm = PosViewModel(app)
    val blankAttempt = vm.addCustomInventoryCategory("   ")
    assertFalse(blankAttempt.first)

    val added = vm.addCustomInventoryCategory("બુક સ્ટોર & ગિફ્ટ", selectAsFilter = true)
    assertTrue(added.first)
    assertEquals("બુક સ્ટોર & ગિફ્ટ", added.second)
    assertEquals("બુક સ્ટોર & ગિફ્ટ", vm.uiState.value.selectedInventoryCategory)
    assertTrue(vm.getAllShopCategories().contains("બુક સ્ટોર & ગિફ્ટ"))

    // Adding standard category case-insensitively does not duplicate it in custom list
    val existingAttempt = vm.addCustomInventoryCategory("grocery, kirana (grocery store)", selectAsFilter = true)
    assertTrue(existingAttempt.first)
    assertEquals(1, vm.uiState.value.customInventoryCategories.size)

    // Reloading ViewModel restores persisted custom category from SharedPreferences
    val reloadedVm = PosViewModel(app)
    assertTrue(reloadedVm.getAllShopCategories().contains("બુક સ્ટોર & ગિફ્ટ"))
  }

  @Test
  fun `daily book date helper accurately filters any selected calendar date`() {
    val calJan10 = Calendar.getInstance().apply {
      set(2026, Calendar.JANUARY, 10, 11, 30, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val calJan12 = Calendar.getInstance().apply {
      set(2026, Calendar.JANUARY, 12, 16, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val calFeb02 = Calendar.getInstance().apply {
      set(2026, Calendar.FEBRUARY, 2, 9, 15, 0)
      set(Calendar.MILLISECOND, 0)
    }

    val txJan10Morning = TransactionRecord(id = 1, customerName = "રમેશભાઈ", upiRef = "R1", amount = 250.0, type = "SELL", timestamp = calJan10.timeInMillis)
    val txJan12Evening = TransactionRecord(id = 2, customerName = "મહેશભાઈ", upiRef = "R2", amount = 500.0, type = "BUY", timestamp = calJan12.timeInMillis)
    val txFeb02 = TransactionRecord(id = 3, customerName = "સુરેશભાઈ", upiRef = "R3", amount = 800.0, type = "SELL", timestamp = calFeb02.timeInMillis)
    val list = listOf(txJan10Morning, txJan12Evening, txFeb02)

    val onlyJan10 = DailyBookDateHelper.filterByPeriod(list, "DATE", calJan10.timeInMillis, calFeb02.timeInMillis)
    assertEquals(1, onlyJan10.size)
    assertEquals(1L, onlyJan10.first().id)

    val onlyJan12 = DailyBookDateHelper.filterByPeriod(list, "DATE", calJan12.timeInMillis, calFeb02.timeInMillis)
    assertEquals(1, onlyJan12.size)
    assertEquals(2L, onlyJan12.first().id)

    val allRecords = DailyBookDateHelper.filterByPeriod(list, "ALL", calJan10.timeInMillis, calFeb02.timeInMillis)
    assertEquals(3, allRecords.size)
  }

  @Test
  fun `new business bill flow stays on dashboard carries customer info supports qr bill save and validates udhar sale`() = runBlocking {
    val app = ApplicationProvider.getApplicationContext<Application>()
    app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    val vm = PosViewModel(app)
    vm.selectMembership(
      MerchantMembership(
        merchantId = "MER-TEST-QR",
        role = MerchantRole.OWNER,
        isActive = true,
        storeName = "Test Store",
        category = "Grocery, Kirana (Grocery Store)"
      ),
      navigateToDashboard = false
    )
    shadowOf(Looper.getMainLooper()).idle()
    vm.navigateTo(AppScreen.DASHBOARD)

    vm.startNewBusinessBill()
    assertEquals(AppScreen.DASHBOARD, vm.uiState.value.currentScreen)
    assertTrue(vm.uiState.value.isSellModalOpen)
    assertFalse(vm.uiState.value.hasPendingBill)

    // Manual-amount QR UPI payment directly from New Bill creates and saves the bill cleanly
    vm.completeSaleDirectly(
      customerName = "રમેશભાઈ પટેલ",
      paymentMode = "UPI",
      notes = "QR બિલ",
      manualAmount = 475.0
    )
    val deadline = System.currentTimeMillis() + 5_000L
    while (
      System.currentTimeMillis() < deadline &&
        (vm.uiState.value.isSellModalOpen ||
          vm.repository.getTransactionList().none { it.customerName == "રમેશભાઈ પટેલ" })
    ) {
      shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(25)
    }
    shadowOf(Looper.getMainLooper()).idle()
    val savedTx = vm.repository.getTransactionList().firstOrNull { it.customerName == "રમેશભાઈ પટેલ" }
    assertNotNull(savedTx)
    assertEquals(475.0, savedTx!!.amount, 0.01)
    assertEquals("UPI", savedTx.paymentMode)
    assertEquals("SELL", savedTx.type)
    assertFalse(vm.uiState.value.isSellModalOpen)
    assertNotNull(vm.soundboxAnnouncement.value)

    // Udhar preparation & validation without redirecting to removed POS tab
    vm.startNewBusinessBill()
    vm.confirmBillToPos(customerName = "રમેશભાઈ પટેલ", manualAmount = 475.0, notes = "૧૫ દિવસ બાકી", openUdharDialogAfterRedirect = true)
    val state = vm.uiState.value
    assertEquals(AppScreen.DASHBOARD, state.currentScreen)
    assertFalse(state.isSellModalOpen)
    assertTrue(state.isUdharEntryDialogOpen)
    assertEquals(475.0, state.quickCollectAmount, 0.01)
    assertEquals("475", state.quickCollectInputText)
    assertEquals("રમેશભાઈ પટેલ", state.pendingBillCustomerName)
    assertEquals("૧૫ દિવસ બાકી", state.pendingBillNotes)
    assertTrue(state.hasPendingBill)

    val blankCustomerResult = vm.completeUdharSale(customerName = "   ", notes = "test")
    assertFalse(blankCustomerResult.first)

    val validUdharResult = vm.completeUdharSale(customerName = "રમેશભાઈ પટેલ", notes = "૧૫ દિવસ બાકી")
    assertTrue(validUdharResult.first)
  }

  @Test
  fun `soundbox activates strictly on payment transactions and never on toggles or non-payment entries`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    val vm = PosViewModel(app)

    // Toggling soundbox off & back on must NOT announce any payment
    assertNull(vm.soundboxAnnouncement.value)
    vm.toggleSoundbox()
    assertFalse(vm.uiState.value.merchantProfile.soundboxEnabled)
    assertNull(vm.soundboxAnnouncement.value)
    vm.toggleSoundbox()
    assertTrue(vm.uiState.value.merchantProfile.soundboxEnabled)
    assertNull(vm.soundboxAnnouncement.value)

    // Non-payment transactions (BUY purchase, Udhar credit) must NOT trigger Soundbox replay
    vm.replayTransaction(
      TransactionRecord(
        customerName = "Supplier",
        upiRef = "BUY-500",
        amount = 500.0,
        type = "BUY",
        paymentMode = "Cash"
      )
    )
    assertNull(vm.soundboxAnnouncement.value)

    vm.replayTransaction(
      TransactionRecord(
        customerName = "Ramesh",
        upiRef = "UDH-300",
        amount = 300.0,
        type = "SELL",
        paymentMode = "ઉધાર"
      )
    )
    assertNull(vm.soundboxAnnouncement.value)

    // Paid SELL transaction triggers Soundbox only when enabled
    vm.replayTransaction(
      TransactionRecord(
        customerName = "Mahesh",
        upiRef = "UPI-250",
        amount = 250.0,
        type = "SELL",
        paymentMode = "UPI"
      )
    )
    assertNotNull(vm.soundboxAnnouncement.value)
    assertTrue(vm.soundboxAnnouncement.value!!.spokenText.contains("250"))
  }

  @Test
  fun `processUdharSale deducts inventory stock and records credit entry for ledger`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      val repo = PosRepository(db.productDao(), db.transactionDao())
      val prodId = repo.insertProduct(
        ProductItem(
          nameGu = "ખાંડ (Sugar 1kg)",
          nameEn = "Sugar",
          category = "કરિયાણું",
          sellPrice = 44.0,
          costPrice = 38.0,
          stock = 20.0,
          unit = "kg"
        )
      )
      val savedProduct = repo.getProductById(prodId)!!
      val tx = repo.processUdharSale(
        customerName = "રમેશભાઈ પટેલ",
        amount = 220.0,
        notes = "૧૫ દિવસ મુદત",
        cartItems = listOf(CartItem(savedProduct, 5.0))
      )

      assertEquals("SELL", tx.type)
      assertEquals("ઉધાર", tx.paymentMode)
      assertEquals("ઉધાર વેચાણ", tx.entryTitle)
      assertEquals("રમેશભાઈ પટેલ", tx.customerName)
      assertTrue(tx.upiRef.startsWith("UDH"))
      assertTrue(tx.itemsSummary.contains("ખાંડ (Sugar 1kg) x 5 kg"))
      assertTrue(tx.itemsSummary.contains("૧૫ દિવસ મુદત"))

      val updatedProduct = repo.getProductById(prodId)!!
      assertEquals(15.0, updatedProduct.stock, 0.01)

      val allTx = repo.getTransactionList()
      assertEquals(1, allTx.size)
      assertEquals("ઉધાર વેચાણ", allTx.first().entryTitle)
    } finally {
      db.close()
    }
  }

  @Test
  fun `toEnglishDigits and EnglishFormatters convert all indic digits to ASCII 0 to 9`() {
    assertEquals("0123456789", "૦૧૨૩૪૫૬૭૮૯".toEnglishDigits())
    assertEquals("0123456789", "०१२३४५६७८९".toEnglishDigits())
    assertEquals("0123456789", "০১২৩৪৫৬৭৮৯".toEnglishDigits())
    assertEquals("0123456789", "௦௧௨௩௪௫௬௭௮௯".toEnglishDigits())
    assertEquals("₹1250", com.MyPay.pos.ui.localization.EnglishFormatters.intAmount(1250.0))
    assertEquals("05:09", com.MyPay.pos.ui.localization.EnglishFormatters.format("%02d:%02d", 5, 9))
  }

  @Test
  fun `app localization supports all 22 Indian languages with English digits only`() {
    assertEquals(22, com.MyPay.pos.ui.components.INDIAN_22_LANGUAGES.size)
    com.MyPay.pos.ui.components.INDIAN_22_LANGUAGES.forEach { lang ->
      val byCode = com.MyPay.pos.ui.localization.AppLocalization.forLanguage(lang.code)
      val byNative = com.MyPay.pos.ui.localization.AppLocalization.forLanguage(lang.nativeName)
      val byEnglish = com.MyPay.pos.ui.localization.AppLocalization.forLanguage(lang.englishName)
      assertEquals(lang.code, byCode.code)
      assertEquals(lang.code, byNative.code)
      assertEquals(lang.code, byEnglish.code)
      assertTrue(byCode.navDashboard.isNotBlank())
      assertTrue(byCode.ledgerTabDailyBook.isNotBlank())
      assertTrue(byCode.selectLanguageTitle.isNotBlank())

      val sampleFields = listOf(
        byCode.authMobileLabel,
        byCode.authPinLabel,
        byCode.planTrialName,
        byCode.plan1MName,
        byCode.plan3MName,
        byCode.plan1YName,
        byCode.ref1Title,
        byCode.ref2Title,
        byCode.ref3Title
      )
      sampleFields.forEach { value ->
        val hasIndicDigit = value.any { ch -> ch.isDigit() && ch !in '0'..'9' }
        assertFalse("Indic digit found in '${lang.code}': $value", hasIndicDigit)
      }
    }

    val en = com.MyPay.pos.ui.localization.AppLocalization.forLanguage("en")
    val gu = com.MyPay.pos.ui.localization.AppLocalization.forLanguage("gu")
    val hi = com.MyPay.pos.ui.localization.AppLocalization.forLanguage("hi")
    assertEquals("Home", en.navDashboard)
    assertEquals("હોમ", gu.navDashboard)
    assertEquals("होम", hi.navDashboard)
  }

  @Test
  fun `selecting language updates activeLanguage persists across restart and translates product and messages`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()

    val vm = PosViewModel(app)
    vm.selectLanguage("English")
    assertEquals("English", vm.uiState.value.merchantProfile.activeLanguage)
    assertEquals("en", com.MyPay.pos.ui.localization.AppLocalization.resolveCode(vm.uiState.value.merchantProfile.activeLanguage))
    assertEquals("English", vm.uiState.value.merchantProfile.soundboxLanguage)

    val udharErrEn = vm.completeUdharSale(customerName = "", notes = "")
    assertFalse(udharErrEn.first)
    assertEquals(com.MyPay.pos.ui.localization.AppLocalization.forLanguage("en").msgUdharNameRequired, udharErrEn.second)

    val reloaded = PosViewModel(app)
    assertEquals("English", reloaded.uiState.value.merchantProfile.activeLanguage)
    assertEquals("en", com.MyPay.pos.ui.localization.AppLocalization.resolveCode(reloaded.uiState.value.merchantProfile.activeLanguage))

    reloaded.selectLanguage("mr")
    assertEquals("mr", reloaded.uiState.value.merchantProfile.activeLanguage)
    val reloadedAgain = PosViewModel(app)
    assertEquals("mr", reloadedAgain.uiState.value.merchantProfile.activeLanguage)

    val sampleProduct = ProductItem(nameGu = "ખાંડ (Sugar 1kg)", nameEn = "Sugar 1kg", category = "Grocery", sellPrice = 44.0, costPrice = 38.0, stock = 20.0, unit = "કિલો (kg)")
    assertEquals("Sugar 1kg", sampleProduct.localizedName("en"))
    assertEquals("ખાંડ (Sugar 1kg)", sampleProduct.localizedName("gu"))
  }

  @Test
  fun `optional address and gst number work when omitted during registration and can be edited later in settings`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()

    // 1. Register leaving optional address & GST blank
    val vm = PosViewModel(app)
    vm.registerStore(
      storeName = "સહયોગ કિરાણા",
      ownerName = "કિશોરભાઈ શાહ",
      mobileNumber = "9898989898",
      email = "sahayog@example.com",
      upiId = "sahayog@okicici",
      category = "Grocery, Kirana (Grocery Store)",
      securityPin = "4321"
    )
    shadowOf(Looper.getMainLooper()).idle()

    val initialProfile = vm.uiState.value.merchantProfile
    assertTrue(initialProfile.isRegistered)
    assertEquals("", initialProfile.shopAddress)
    assertEquals("", initialProfile.gstNumber)

    // 2. Edit Address and GST later in Settings while identity fields stay locked
    vm.saveMerchantProfile(
      storeName = "બદલેલું નામ",
      ownerName = "અન્ય માલિક",
      mobileNumber = "1111111111",
      email = "hacker@example.com",
      upiVpa = "hacker@upi",
      category = "Grocery, Kirana (Grocery Store)",
      soundboxEnabled = true,
      soundboxLanguage = "ગુજરાતી",
      shopAddress = "૧૨, સરદાર માર્કેટ, રાજકોટ - ૩૬૦૦૦૧",
      gstNumber = "24abcde1234f1z5"
    )
    shadowOf(Looper.getMainLooper()).idle()

    val updated = vm.uiState.value.merchantProfile
    // Identity remains locked
    assertEquals("સહયોગ કિરાણા", updated.storeName)
    assertEquals("કિશોરભાઈ શાહ", updated.ownerName)
    assertEquals("9898989898", updated.mobileNumber)
    assertEquals("sahayog@example.com", updated.email)
    assertEquals("sahayog@okicici", updated.upiVpa)
    // Optional Address & GST are normalized (ASCII digits, uppercase GST) and updated
    assertEquals("12, સરદાર માર્કેટ, રાજકોટ - 360001", updated.shopAddress)
    assertEquals("24ABCDE1234F1Z5", updated.gstNumber)

    // 3. Reload ViewModel and verify persistence
    val reloaded = PosViewModel(app)
    assertEquals("12, સરદાર માર્કેટ, રાજકોટ - 360001", reloaded.uiState.value.merchantProfile.shopAddress)
    assertEquals("24ABCDE1234F1Z5", reloaded.uiState.value.merchantProfile.gstNumber)
  }

  @Test
  fun `registration also stores non-empty optional address and gst number immediately`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()

    val vm = PosViewModel(app)
    vm.registerStore(
      storeName = "અંબિકા મેડિકલ",
      ownerName = "નીતિનભાઈ પટેલ",
      mobileNumber = "9123456780",
      email = "ambika@example.com",
      upiId = "ambika@sbi",
      category = "દવા, મેડિકલ (Medical Store)",
      securityPin = "2580",
      shopAddress = "Shop 5, MG Road, Surat",
      gstNumber = "24aabcu9603r1zm"
    )
    shadowOf(Looper.getMainLooper()).idle()

    val profile = vm.uiState.value.merchantProfile
    assertEquals("Shop 5, MG Road, Surat", profile.shopAddress)
    assertEquals("24AABCU9603R1ZM", profile.gstNumber)
  }

  @Test
  fun `strict registration shop scoping isolates each shop category and excludes all other shop items`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      val repo = PosRepository(db.productDao(), db.transactionDao())
      // Seed items for every default shop type and verify zero cross-shop leakage
      for (shopType in ShopCategoryCatalog.defaultCategoryNames) {
        val seeded = repo.seedCategoryProducts(shopType)
        assertTrue("Expected non-empty catalog for $shopType", seeded.isNotEmpty())
        seeded.forEach { prod ->
          assertTrue(
            "Item '${prod.nameEn}' (${prod.category}) must belong to '$shopType'",
            ShopCategoryCatalog.belongsToRegisteredShop(prod.category, shopType)
          )
        }
        // Foreign sample sub-categories from other shops must be rejected
        val otherShops = ShopCategoryCatalog.defaultCategoryNames.filterNot { it == shopType }
        for (otherShop in otherShops) {
          assertFalse(
            "Shop '$shopType' must NOT show foreign category '$otherShop'",
            ShopCategoryCatalog.belongsToRegisteredShop(otherShop, shopType)
          )
        }
      }

      // Specific cross-shop checks that previously risked overlapping (Electronics vs Hardware vs Mobile, Garment accessories vs Mobile accessories)
      assertFalse(ShopCategoryCatalog.belongsToRegisteredShop("મોબાઇલ એસેસરીઝ", "ઇલેક્ટ્રોનિક્સ (Electronics Shop)"))
      assertFalse(ShopCategoryCatalog.belongsToRegisteredShop("ગાર્મેન્ટ એસેસરીઝ", "મોબાઇલ, Accessories (Mobile Shop)"))
      assertFalse(ShopCategoryCatalog.belongsToRegisteredShop("ઈલેક્ટ્રિકલ", "ઇલેક્ટ્રોનિક્સ (Electronics Shop)"))
      assertFalse(ShopCategoryCatalog.belongsToRegisteredShop("દવાઓ", "Grocery, Kirana (Grocery Store)"))

      // Custom shop type chosen at registration seeds custom-tagged items and rejects default foreign categories
      val customShop = "પ્લાસ્ટિક & ક્રોકરી"
      val customSeeded = repo.seedCategoryProducts(customShop)
      assertEquals(3, customSeeded.size)
      assertTrue(customSeeded.all { ShopCategoryCatalog.belongsToRegisteredShop(it.category, customShop) })
      assertFalse(ShopCategoryCatalog.belongsToRegisteredShop("દવાઓ", customShop))
    } finally {
      db.close()
    }
  }

  @Test
  fun `supabase sync manager enters offline gracefully on placeholders and performs full JWT REST sync when configured`() = runBlocking {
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
        offlineSyncQueueDao = db.offlineSyncQueueDao()
      )
      repo.setActiveScope("uid-1::MER-777")
      repo.seedCategoryProducts("દવા, મેડિકલ (Medical Store)")
      repo.processSale("કસ્ટમર", 120.0, "UPI")

      // 1. Placeholder config stays offline safely without network requests
      val offlineManager = com.MyPay.pos.data.sync.SupabaseSyncManager(
        context = context,
        repository = repo,
        scope = this,
        supabaseUrlProvider = { "https://your-project-id.supabase.co" },
        supabaseAnonKeyProvider = { "your-supabase-anon-key" }
      )
      assertFalse(offlineManager.isConfigured())
      offlineManager.startRealtimeSync("MER-101")
      assertTrue(offlineManager.syncState.value is com.MyPay.pos.data.sync.SyncState.OFFLINE)

      // 2. Configured client with mock OkHttp interceptor verifies JWT Bearer auth & REST sync
      val fakeJwt = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ1aWQtMSIsImFhbCI6ImFhbDEifQ.sig"
      val recordedRequests = mutableListOf<Triple<String, String, String>>()
      val fakeClient = okhttp3.OkHttpClient.Builder()
        .addInterceptor { chain ->
          val req = chain.request()
          val bodyBuffer = okio.Buffer()
          req.body?.writeTo(bodyBuffer)
          val bodyStr = bodyBuffer.readUtf8()
          recordedRequests.add(Triple(req.method, req.url.toString(), bodyStr))

          assertEquals("test-anon-key", req.header("apikey"))
          assertEquals("Bearer $fakeJwt", req.header("Authorization"))
          org.junit.Assert.assertNull(req.header("x-merchant-id"))
          org.junit.Assert.assertNull(req.header("x-admin-token"))

          val respBody = when {
            req.method == "GET" && req.url.encodedPath.endsWith("/products") ->
              """[{"local_id":901,"name_gu":"પેરાસીટામોલ 650","name_en":"Paracetamol 650","category":"દવાઓ","sell_price":30.0,"cost_price":20.0,"stock":40.0,"unit":"પત્તું (Strip)","min_stock_alert":5.0},{"local_id":902,"name_gu":"બટાકા","name_en":"Potatoes","category":"શાકભાજી","sell_price":30.0,"cost_price":20.0,"stock":10.0,"unit":"kg","min_stock_alert":5.0}]"""
            req.method == "GET" && req.url.encodedPath.endsWith("/transactions") ->
              """[{"local_id":801,"customer_name":"નરેશભાઈ","upi_ref":"UPI801","amount":250.0,"type":"SELL","payment_mode":"UPI","timestamp":1730000000000,"items_summary":"દવા બિલ","entry_title":"વેચાણ આવક"}]"""
            else -> "[]"
          }
          okhttp3.Response.Builder()
            .request(req)
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(respBody.toResponseBody(null))
            .build()
        }
        .build()

      val onlineManager = com.MyPay.pos.data.sync.SupabaseSyncManager(
        context = context,
        repository = repo,
        scope = this,
        okHttpClient = fakeClient,
        supabaseUrlProvider = { "https://demo-pos.supabase.co" },
        supabaseAnonKeyProvider = { "test-anon-key" },
        accessTokenProvider = { fakeJwt },
        authUidProvider = { "uid-1" },
        activeShopCategoryProvider = { "દવા, મેડિકલ (Medical Store)" },
        activeMerchantIdProvider = { "MER-777" },
        callbackDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
      )
      assertTrue(onlineManager.isConfigured())

      // Test pullFromSupabase (must import matching Medical item 901 & reject foreign Vegetable item 902!)
      val pulled = onlineManager.pullFromSupabase("MER-777")
      assertTrue(pulled)
      assertTrue(onlineManager.syncState.value is com.MyPay.pos.data.sync.SyncState.SYNCED)
      val productsAfterPull = repo.getProductList()
      assertTrue(productsAfterPull.any { it.id == 901L })
      assertFalse(productsAfterPull.any { it.id == 902L })
      val txsAfterPull = repo.getTransactionList()
      assertTrue(txsAfterPull.any { it.id == 801L })

      // Verify full cloud batch sync pushes safe PATCH on merchants, products, and transactions
      var syncResult = false
      onlineManager.syncAllLocalToCloud(
        merchantId = "MER-777",
        profile = com.MyPay.pos.data.model.MerchantProfile(
          storeName = "અંબિકા મેડિકલ",
          ownerName = "નીતિનભાઈ",
          mobileNumber = "9876543210",
          email = "ambika@example.com",
          upiVpa = "ambika@sbi",
          category = "દવા, મેડિકલ (Medical Store)",
          isRegistered = true
        )
      ) { ok, _ -> syncResult = ok }

      val deadline = System.currentTimeMillis() + 3000L
      while (!syncResult && System.currentTimeMillis() < deadline) {
        shadowOf(Looper.getMainLooper()).idle()
        kotlinx.coroutines.delay(25)
      }
      assertTrue(syncResult)
      assertTrue(recordedRequests.any { it.first == "PATCH" && it.second.contains("/rest/v1/merchants") && !it.third.contains("is_trial_active") })
      assertTrue(recordedRequests.any { it.first == "POST" && it.second.contains("/rest/v1/products") && it.third.contains("MER-777_901") })
      assertTrue(recordedRequests.any { it.first == "POST" && it.second.contains("/rest/v1/transactions") && it.third.contains("MER-777_801") })
    } finally {
      db.close()
    }
  }

  @Test
  fun `security utils hashes pins with salt and viewmodel never stores plaintext pin`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val prefs = app.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE)
    prefs.edit().clear().commit()

    val hash1 = com.MyPay.pos.security.SecurityUtils.hashMerchantPin("MER-101", "5678")
    val hash2 = com.MyPay.pos.security.SecurityUtils.hashMerchantPin("MER-102", "5678")
    assertEquals(64, hash1.length)
    assertNotEquals("5678", hash1)
    assertNotEquals(hash1, hash2)

    val adminHash = com.MyPay.pos.security.SecurityUtils.hashAdminPin("1234")
    assertEquals(64, adminHash.length)
    assertNotEquals("1234", adminHash)

    val vm = PosViewModel(app)
    vm.registerStore(
      storeName = "શ્રી ક્રિષ્ના સ્ટોર",
      ownerName = "વિવેકભાઈ",
      mobileNumber = "9876501234",
      email = "krishna@example.com",
      upiId = "krishna@oksbi",
      category = "Grocery, Kirana (Grocery Store)",
      securityPin = "4826"
    )
    shadowOf(Looper.getMainLooper()).idle()

    // Plaintext key must never be stored; hashed key must match
    assertFalse(prefs.contains("merchant_security_pin"))
    val storedHash = prefs.getString("merchant_security_pin_hash", "") ?: ""
    assertEquals(64, storedHash.length)
    assertEquals(storedHash, vm.uiState.value.merchantProfile.securityPinHash)

    // Updating PIN rotates hash and continues guarding UPI updates
    val pinChange = vm.updateMerchantSecurityPin("4826", "7391", "7391")
    assertTrue(pinChange.first)
    assertFalse(prefs.contains("merchant_security_pin"))
    val newHash = prefs.getString("merchant_security_pin_hash", "") ?: ""
    assertNotEquals(storedHash, newHash)

    val upiWithOldPin = vm.updateUpiWithSecurity("krishna2@oksbi", "krishna2@oksbi", "4826", "1234")
    assertFalse(upiWithOldPin.first)
    val upiWithNewPin = vm.updateUpiWithSecurity("krishna2@oksbi", "krishna2@oksbi", "7391", "1234")
    assertTrue(upiWithNewPin.first)
    assertEquals("krishna2@oksbi", vm.uiState.value.merchantProfile.upiVpa)
  }

  @Test
  fun `supabase enterprise tables sync uses JWT bearer drops legacy headers and routes license billing through edge endpoints`() = runBlocking {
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
        offlineSyncQueueDao = db.offlineSyncQueueDao()
      )
      repo.setActiveScope("uid-555::MER-555")
      repo.seedCategoryProducts("Grocery, Kirana (Grocery Store)")
      repo.processSale("કસ્ટમર", 300.0, "UPI")

      data class CapturedReq(
        val method: String,
        val url: String,
        val authHdr: String?,
        val merchantHdr: String?,
        val adminHdr: String?,
        val body: String
      )
      val captured = mutableListOf<CapturedReq>()

      val fakeJwt = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ1aWQtNTU1IiwiZW1haWwiOiJwQHRlc3QuY29tIiwiYWFsIjoiYWFsMiJ9.sig"
      val pulledPlans = mutableListOf<com.MyPay.pos.data.model.SubscriptionPlan>()
      val pulledReferrals = mutableListOf<com.MyPay.pos.data.model.ReferralScheme>()
      var pulledSbi: com.MyPay.pos.data.model.PlatformSbiSettings? = null
      val pulledMerchants = mutableListOf<com.MyPay.pos.data.model.AdminMerchantAudit>()

      val fakeClient = okhttp3.OkHttpClient.Builder()
        .addInterceptor { chain ->
          val req = chain.request()
          val buf = okio.Buffer()
          req.body?.writeTo(buf)
          captured.add(
            CapturedReq(
              method = req.method,
              url = req.url.toString(),
              authHdr = req.header("Authorization"),
              merchantHdr = req.header("x-merchant-id"),
              adminHdr = req.header("x-admin-token"),
              body = buf.readUtf8()
            )
          )
          val resp = when {
            req.method == "GET" && req.url.encodedPath.endsWith("/subscription_plans") ->
              """[{"id":"PLAN-PRO","name":"Pro Plan","price":299.0,"duration_days":30,"badge":"BEST","description":"Desc","features":["F1","F2"]}]"""
            req.method == "GET" && req.url.encodedPath.endsWith("/referral_schemes") ->
              """[{"id":"REF-GOLD","title":"Gold Ref","target_referrals":5,"reward_days":60,"reward_description":"60 days","is_active":true}]"""
            req.method == "POST" && req.url.encodedPath.endsWith("/manage_platform_settings") ->
              """{"setting_key":"sbi_settlement","sbi_account":"9988776655","sbi_ifsc":"SBIN0009999","sbi_branch":"Rajkot Main"}"""
            req.method == "GET" && req.url.encodedPath.endsWith("/merchants") ->
              """[{"merchant_id":"MER-555","store_name":"પટેલ સ્ટોર","owner_name":"રમેશ પટેલ","mobile_number":"9898989898","email":"p@test.com","upi_vpa":"patel@sbi","category":"Grocery","active_plan":"Pro Plan","is_trial_active":false,"expiry":"30-Dec-2026","days_remaining":45,"referral_count":4,"status":"ACTIVE"}]"""
            else -> "[]"
          }
          okhttp3.Response.Builder()
            .request(req)
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(resp.toResponseBody(null))
            .build()
        }
        .build()

      val manager = com.MyPay.pos.data.sync.SupabaseSyncManager(
        context = context,
        repository = repo,
        scope = this,
        okHttpClient = fakeClient,
        supabaseUrlProvider = { "https://demo-pos.supabase.co" },
        supabaseAnonKeyProvider = { "test-anon-key" },
        accessTokenProvider = { fakeJwt },
        authUidProvider = { "uid-555" },
        activeShopCategoryProvider = { "Grocery, Kirana (Grocery Store)" },
        activeMerchantIdProvider = { "MER-555" },
        isPlatformAdminActiveProvider = { true },
        onPlansPulled = { pulledPlans.addAll(it) },
        onReferralsPulled = { pulledReferrals.addAll(it) },
        onPlatformSettingsPulled = { pulledSbi = it },
        onAdminMerchantsPulled = { pulledMerchants.addAll(it) },
        callbackDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
      )

      val okPull = manager.pullFromSupabase("MER-555")
      assertTrue(okPull)
      shadowOf(Looper.getMainLooper()).idle()
      assertEquals(1, pulledPlans.size)
      assertEquals("PLAN-PRO", pulledPlans.first().id)
      assertEquals(1, pulledReferrals.size)
      assertEquals("REF-GOLD", pulledReferrals.first().id)
      assertEquals("9988776655", pulledSbi?.sbiAccount)
      assertEquals(1, pulledMerchants.size)
      assertEquals("MER-555", pulledMerchants.first().id)

      val pinHash = com.MyPay.pos.security.SecurityUtils.hashMerchantPin("MER-555", "5678")
      var batchDone = false
      manager.syncAllLocalToCloud(
        merchantId = "MER-555",
        profile = com.MyPay.pos.data.model.MerchantProfile(
          storeName = "પટેલ સ્ટોર",
          ownerName = "રમેશ પટેલ",
          mobileNumber = "9898989898",
          email = "p@test.com",
          upiVpa = "patel@sbi",
          category = "Grocery, Kirana (Grocery Store)",
          isRegistered = true,
          status = "ACTIVE",
          securityPinHash = pinHash,
          hasCustomSecurityPin = true,
          lastUpiUpdatedAt = 1731000000000L,
          customInventoryCategories = listOf("ઓર્ગેનિક")
        )
      ) { ok, _ -> batchDone = ok }

      manager.submitUtrViaEndpoint(
        com.MyPay.pos.data.model.LicenseOrPaymentRecord(
          id = "UTR-1001",
          recordType = "UTR_PAYMENT",
          merchantId = "MER-555",
          planId = "PLAN-PRO",
          planName = "Pro Plan",
          amount = 299.0,
          durationDays = 30,
          utrNumber = "UTR123456789",
          status = "SUBMITTED"
        )
      )
      manager.redeemLicenseKeyViaEndpoint("MER-555", "1MONTH-MYPAY-9001")

      val deadline = System.currentTimeMillis() + 3000L
      while ((!batchDone || captured.none { it.url.contains("manage_license_payment") }) && System.currentTimeMillis() < deadline) {
        shadowOf(Looper.getMainLooper()).idle()
        kotlinx.coroutines.delay(25)
      }
      assertTrue(batchDone)

      // Zero legacy headers allowed; real Bearer JWT must be attached everywhere
      assertTrue(captured.all { it.merchantHdr == null && it.adminHdr == null })
      assertTrue(captured.all { it.authHdr == "Bearer $fakeJwt" })

      // Profile PATCH must exclude system-controlled fields and raw PIN
      val merchantPatch = captured.first { it.method == "PATCH" && it.url.contains("/rest/v1/merchants") }
      assertTrue(merchantPatch.body.contains(pinHash))
      assertTrue(merchantPatch.body.contains("ઓર્ગેનિક"))
      assertFalse(merchantPatch.body.contains("\"5678\""))
      assertFalse(merchantPatch.body.contains("days_remaining"))

      // Verify products, transactions & edge endpoints were called
      assertTrue(captured.any { it.method == "POST" && it.url.contains("/rest/v1/products") })
      assertTrue(captured.any { it.method == "POST" && it.url.contains("/rest/v1/transactions") })
      assertTrue(captured.any { it.method == "POST" && it.url.contains("/functions/v1/manage_license_payment") && it.body.contains("SUBMIT_UTR") })
      assertTrue(captured.any { it.method == "POST" && it.url.contains("/functions/v1/manage_license_payment") && it.body.contains("REDEEM_KEY") })
    } finally {
      db.close()
    }
  }
}
