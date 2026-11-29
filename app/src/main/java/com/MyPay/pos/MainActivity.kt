package com.MyPay.pos

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.core.view.WindowCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.MyPay.pos.data.model.ShopCategoryCatalog
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.security.BiometricAuthHelper
import com.MyPay.pos.security.findFragmentActivity
import android.widget.Toast
import com.MyPay.pos.security.RbacPolicy
import com.MyPay.pos.ui.components.AdminPinDialog
import com.MyPay.pos.ui.components.AppOverlayHostLayer
import com.MyPay.pos.ui.components.AppOverlayHostState
import com.MyPay.pos.ui.components.BottomNavBarComponent
import com.MyPay.pos.ui.components.CategoryDiscountSettingsDialog
import com.MyPay.pos.ui.components.CustomersSuppliersDialog
import com.MyPay.pos.ui.components.InvoicePreviewDialog
import com.MyPay.pos.ui.components.LanguageModal
import com.MyPay.pos.ui.components.LocalAppOverlayHost
import com.MyPay.pos.ui.components.LoginMpinDialog
import com.MyPay.pos.ui.components.LogoutConfirmDialog
import com.MyPay.pos.ui.components.PosBuyModal
import com.MyPay.pos.ui.components.PosSellModal
import com.MyPay.pos.ui.components.SoundboxBanner
import com.MyPay.pos.ui.components.TopAppBarComponent
import com.MyPay.pos.ui.components.TopNotificationPopup
import com.MyPay.pos.ui.components.UdharSaleDialog
import com.MyPay.pos.ui.localization.AppLocalization
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.screens.AuthRegistrationScreen
import com.MyPay.pos.ui.screens.BulkItemImportScreen
import com.MyPay.pos.ui.screens.BusinessSelectorDialog
import com.MyPay.pos.ui.screens.CustomerQrScreen
import com.MyPay.pos.ui.screens.DashboardScreen
import com.MyPay.pos.ui.screens.InventoryScreen
import com.MyPay.pos.ui.screens.LedgerScreen
import com.MyPay.pos.ui.screens.PendingScreen
import com.MyPay.pos.ui.screens.PlansScreen
import com.MyPay.pos.ui.screens.ReportsScreen
import com.MyPay.pos.ui.screens.SettingsScreen
import com.MyPay.pos.ui.screens.ShopItemListScreen
import com.MyPay.pos.ui.screens.SplashScreen
import com.MyPay.pos.ui.screens.SuperAdminAuthScreen
import com.MyPay.pos.ui.screens.SuperAdminScreen
import android.view.KeyEvent as AndroidKeyEvent
import com.MyPay.pos.ui.scanner.HardwareBarcodeDispatchBus
import com.MyPay.pos.ui.theme.MyApplicationTheme
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : FragmentActivity() {
    private val deepLinkUriFlow = MutableStateFlow<Uri?>(null)

    internal val pendingDeepLinkUri: Uri?
        get() = deepLinkUriFlow.value

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        captureDeepLinkIntent(intent)
        setContent {
            MyApplicationTheme {
                VyaparPosApp(
                    deepLinkUriState = deepLinkUriFlow.asStateFlow(),
                    onDeepLinkConsumed = { deepLinkUriFlow.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureDeepLinkIntent(intent)
    }

    internal fun captureDeepLinkIntent(incomingIntent: Intent?) {
        val data = incomingIntent?.data ?: return
        if (SupabaseAuthManager.isAuthCallbackUri(data)) {
            deepLinkUriFlow.value = data
        }
    }

    override fun dispatchKeyEvent(event: AndroidKeyEvent): Boolean {
        if (HardwareBarcodeDispatchBus.dispatch(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}

@Composable
fun VyaparPosApp(
    viewModel: PosViewModel = viewModel(),
    deepLinkUriState: StateFlow<Uri?>? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val products by viewModel.allProducts.collectAsStateWithLifecycle()
    val transactions by viewModel.allTransactions.collectAsStateWithLifecycle()
    val customers by viewModel.allCustomers.collectAsStateWithLifecycle()
    val suppliers by viewModel.allSuppliers.collectAsStateWithLifecycle()
    val soundboxAnnouncement by viewModel.soundboxAnnouncement.collectAsStateWithLifecycle()
    val pendingDeepLink by (deepLinkUriState ?: remember { MutableStateFlow<Uri?>(null) })
        .collectAsStateWithLifecycle()

    LaunchedEffect(pendingDeepLink) {
        val uri = pendingDeepLink
        if (uri != null) {
            onDeepLinkConsumed()
            viewModel.handleAuthCallbackUri(uri)
        }
    }

    val context = LocalContext.current
    val appStrings = AppLocalization.forLanguage(uiState.merchantProfile.activeLanguage)
    val biometricAvailable = remember(context) { BiometricAuthHelper.canUseBiometric(context) }

    val isFullScreenMode = uiState.currentScreen in listOf(
        AppScreen.SPLASH,
        AppScreen.AUTH_REGISTRATION,
        AppScreen.CUSTOMER_QR,
        AppScreen.SUPER_ADMIN,
        AppScreen.SUPER_ADMIN_AUTH
    )

    val hasOpenModal = uiState.isLogoutDialogOpen ||
        uiState.showMpinSetupDialog ||
        uiState.isChangeLoginMpinDialogOpen ||
        uiState.showBusinessSelector ||
        uiState.isAdminPinDialogOpen ||
        uiState.isLanguageModalOpen ||
        uiState.isSellModalOpen ||
        uiState.isBuyModalOpen ||
        uiState.isUdharEntryDialogOpen ||
        uiState.selectedTxDetail != null ||
        uiState.previewInvoiceTx != null ||
        uiState.isQuickRestockModalOpen ||
        uiState.isAddItemSheetOpen ||
        uiState.isDriveBackupModalOpen ||
        uiState.isDriveRestoreModalOpen ||
        uiState.isCustomersSuppliersOpen ||
        uiState.isStaffManagementOpen

    val shouldInterceptBack = hasOpenModal ||
        uiState.backStack.isNotEmpty() ||
        (uiState.currentScreen != AppScreen.DASHBOARD &&
            uiState.currentScreen != AppScreen.SPLASH &&
            uiState.currentScreen != AppScreen.AUTH_REGISTRATION)

    BackHandler(enabled = shouldInterceptBack) {
        when {
            uiState.isLogoutDialogOpen -> viewModel.dismissLogoutDialog()
            uiState.showMpinSetupDialog -> viewModel.dismissMpinSetupDialog()
            uiState.isChangeLoginMpinDialogOpen -> viewModel.setChangeLoginMpinDialogOpen(false)
            uiState.showBusinessSelector -> viewModel.dismissBusinessSelector()
            uiState.isAdminPinDialogOpen -> viewModel.setAdminPinDialogOpen(false)
            uiState.isLanguageModalOpen -> viewModel.setLanguageModalOpen(false)
            uiState.isSellModalOpen -> viewModel.closeSellModal()
            uiState.isBuyModalOpen -> viewModel.closeBuyModal()
            uiState.isUdharEntryDialogOpen -> viewModel.setUdharEntryDialogOpen(false)
            uiState.previewInvoiceTx != null -> viewModel.openInvoicePreview(null)
            uiState.selectedTxDetail != null -> viewModel.setSelectedTxDetail(null)
            uiState.isQuickRestockModalOpen -> viewModel.setQuickRestockModalOpen(false)
            uiState.isAddItemSheetOpen -> viewModel.setAddItemSheetOpen(false)
            uiState.isDriveBackupModalOpen -> viewModel.setDriveBackupModalOpen(false)
            uiState.isDriveRestoreModalOpen -> viewModel.setDriveRestoreModalOpen(false)
            uiState.isCustomersSuppliersOpen -> viewModel.setCustomersSuppliersOpen(false)
            uiState.isStaffManagementOpen -> viewModel.setStaffManagementOpen(false)
            else -> viewModel.navigateBack()
        }
    }

    val overlayHostState = remember { AppOverlayHostState() }

    CompositionLocalProvider(
        LocalAppStrings provides appStrings,
        LocalAppOverlayHost provides overlayHostState
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                if (!isFullScreenMode) {
                    TopAppBarComponent(
                        profile = uiState.merchantProfile,
                        isAdminLoggedIn = uiState.isAdminLoggedIn,
                        onAdminClick = {
                            viewModel.openSuperAdminPortal()
                        },
                        onLanguageClick = { viewModel.setLanguageModalOpen(true) },
                        onAndroidExportClick = { /* Export removed as requested */ },
                        onScreenshotsClick = { /* Screenshots removed as requested */ },
                        onSoundboxToggle = { viewModel.toggleSoundbox() },
                        onLogoutClick = { viewModel.openLogoutDialog() }
                    )
                }
            },
            bottomBar = {
                if (!isFullScreenMode) {
                    BottomNavBarComponent(
                        currentScreen = uiState.currentScreen,
                        onTabSelected = { screen -> viewModel.navigateTo(screen) }
                    )
                }
            },
            containerColor = Color(0xFFF8FAFC)
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (isFullScreenMode) androidx.compose.foundation.layout.PaddingValues(0.dp) else innerPadding)
            ) {
                when (uiState.currentScreen) {
                    AppScreen.SPLASH -> {
                        SplashScreen(
                            onSplashFinished = { viewModel.onSplashFinished() }
                        )
                    }
                    AppScreen.AUTH_REGISTRATION -> {
                        AuthRegistrationScreen(
                            currentProfile = uiState.merchantProfile,
                            authLoading = uiState.authLoading,
                            authError = uiState.authError,
                            authInfoMessage = uiState.authInfoMessage,
                            registrationStatus = uiState.registrationStatus,
                            pendingVerificationEmail = uiState.pendingVerificationEmail,
                            memberships = uiState.memberships,
                            showBusinessSelector = uiState.showBusinessSelector,
                            quickUnlockState = uiState.quickUnlockState,
                            globalShopCategories = uiState.shopCategories,
                            biometricAvailable = biometricAvailable,
                            onOpenLanguageModal = { viewModel.setLanguageModalOpen(true) },
                            onRegisterSuccess = { store, owner, mob, email, upi, cat, pin, address, gst, password ->
                                viewModel.registerStore(store, owner, mob, email, upi, cat, pin, address, gst, password)
                            },
                            onLoginSuccess = { email, password ->
                                viewModel.signInWithSupabase(email, password)
                            },
                            onResendVerification = { viewModel.resendVerificationEmail() },
                            onCancelPendingRegistration = { viewModel.cancelPendingRegistration() },
                            onMpinLogin = { pin -> viewModel.loginWithMpin(pin) },
                            onFingerprintLogin = {
                                val activity = context.findFragmentActivity()
                                if (activity == null || !biometricAvailable) {
                                    viewModel.onQuickUnlockBiometricError(appStrings.settingsFingerprintUnavailable)
                                } else {
                                    BiometricAuthHelper.authenticate(
                                        activity = activity,
                                        title = appStrings.fingerprintLoginBtn,
                                        subtitle = uiState.quickUnlockState.enrolledStoreName.ifBlank { appStrings.appName },
                                        negativeButtonText = appStrings.cancel,
                                        onSuccess = { viewModel.loginWithBiometricSucceeded() },
                                        onError = { err -> viewModel.onQuickUnlockBiometricError(err) }
                                    )
                                }
                            },
                            onSelectMembership = { viewModel.selectMembership(it) },
                            onDismissBusinessSelector = { viewModel.dismissBusinessSelector() },
                            onOpenSuperAdminPortal = { viewModel.openSuperAdminPortal() },
                            isMerchantResetDialogOpen = uiState.isMerchantResetDialogOpen,
                            isMerchantResetSetPasswordOpen = uiState.isMerchantResetSetPasswordOpen,
                            merchantResetRecoveryEmail = uiState.merchantResetRecoveryEmail,
                            merchantResetInfoMessage = uiState.merchantResetInfoMessage,
                            merchantResetError = uiState.merchantResetError,
                            onOpenMerchantResetDialog = { viewModel.openMerchantPasswordResetDialog() },
                            onDismissMerchantResetDialog = { viewModel.dismissMerchantPasswordResetDialog() },
                            onRequestMerchantPasswordReset = { viewModel.requestMerchantPasswordReset(it) },
                            onCompleteMerchantPasswordReset = { newPass, confirmPass ->
                                viewModel.completeMerchantPasswordReset(newPass, confirmPass)
                            }
                        )
                    }
                    AppScreen.HOME, AppScreen.DASHBOARD -> {
                        DashboardScreen(
                            viewModel = viewModel,
                            uiState = uiState,
                            onNavigate = { screen -> viewModel.navigateTo(screen) }
                        )
                    }
                    AppScreen.INVENTORY -> {
                        InventoryScreen(
                            viewModel = viewModel,
                            uiState = uiState
                        )
                    }
                    AppScreen.LEDGER -> {
                        LedgerScreen(
                            viewModel = viewModel,
                            uiState = uiState
                        )
                    }
                    AppScreen.PLANS -> {
                        PlansScreen(
                            viewModel = viewModel,
                            uiState = uiState,
                            onOpenAdminConsole = {
                                viewModel.openSuperAdminPortal()
                            }
                        )
                    }
                    AppScreen.SETTINGS -> {
                        SettingsScreen(
                            viewModel = viewModel,
                            uiState = uiState
                        )
                    }
                    AppScreen.CUSTOMER_QR -> {
                        CustomerQrScreen(
                            viewModel = viewModel,
                            uiState = uiState,
                            onBack = { viewModel.navigateBack() }
                        )
                    }
                    AppScreen.SUPER_ADMIN -> {
                        val canRenderSuperAdmin = uiState.isAdminLoggedIn &&
                            uiState.platformAdminStatus.isPlatformAdmin
                        if (canRenderSuperAdmin) {
                            SuperAdminScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                onBack = { viewModel.navigateBack() },
                                onLogout = { viewModel.signOutSuperAdminForSwitchAccount() }
                            )
                        } else {
                            SuperAdminAuthScreen(
                                controller = viewModel.superAdminAuthController,
                                currentSession = uiState.authSession,
                                onBack = { viewModel.navigateBack() },
                                onSignOutForSwitchAccount = { viewModel.signOutSuperAdminForSwitchAccount() },
                                onUnlockedDashboard = { viewModel.openAdminConsoleIfVerified() }
                            )
                        }
                    }
                    AppScreen.SUPER_ADMIN_AUTH -> {
                        SuperAdminAuthScreen(
                            controller = viewModel.superAdminAuthController,
                            currentSession = uiState.authSession,
                            onBack = { viewModel.navigateBack() },
                            onSignOutForSwitchAccount = { viewModel.signOutSuperAdminForSwitchAccount() },
                            onUnlockedDashboard = { viewModel.openAdminConsoleIfVerified() }
                        )
                    }
                    AppScreen.PENDING -> {
                        PendingScreen(
                            viewModel = viewModel,
                            uiState = uiState,
                            onBack = { viewModel.navigateBack() }
                        )
                    }
                    AppScreen.REPORTS -> {
                        ReportsScreen(
                            viewModel = viewModel,
                            uiState = uiState,
                            onBack = { viewModel.navigateBack() }
                        )
                    }
                    AppScreen.ITEM_LIST -> {
                        ShopItemListScreen(
                            viewModel = viewModel,
                            uiState = uiState,
                            onBack = { viewModel.navigateBack() }
                        )
                    }
                    AppScreen.BULK_ITEM_IMPORT -> {
                        BulkItemImportScreen(
                            viewModel = viewModel,
                            uiState = uiState,
                            onBack = { viewModel.navigateBack() }
                        )
                    }
                }
            }
        }

        // Overlay 1: Floating Soundbox Notification Banner (Top-most layer)
        if (uiState.currentScreen != AppScreen.SPLASH) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .zIndex(650f)
                    .fillMaxWidth()
            ) {
                SoundboxBanner(
                    announcement = soundboxAnnouncement,
                    onDismiss = { viewModel.soundboxEngine.dismissBanner() }
                )
            }
        }

        // Overlay 2: Floating Top Notification Popup (for screens when modal dialogs with own overlay are closed)
        if (uiState.currentScreen != AppScreen.SPLASH &&
            !uiState.isSellModalOpen &&
            !uiState.isUdharEntryDialogOpen
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .zIndex(600f)
                    .padding(top = 8.dp, start = 16.dp, end = 16.dp)
                    .fillMaxWidth()
            ) {
                TopNotificationPopup(
                    message = uiState.lastSuccessMessage,
                    onDismiss = { viewModel.dismissSuccessMessage() }
                )
            }
        }

        // Dialogs & Modals
        AdminPinDialog(
            isOpen = uiState.isAdminPinDialogOpen,
            platformAdminStatus = uiState.platformAdminStatus,
            totpInput = uiState.adminPinInput,
            errorMessage = uiState.mfaVerifyError,
            isLoading = uiState.isMfaVerifyLoading,
            onTotpChange = { viewModel.updateAdminPinInput(it) },
            onVerifyTotp = { viewModel.verifyAdminMfaTotp() },
            onOpenIfAlreadyAdmin = { viewModel.openAdminConsoleIfVerified() },
            onOpenMfaPortal = {
                viewModel.setAdminPinDialogOpen(false)
                viewModel.openSuperAdminPortal()
            },
            onDismiss = { viewModel.setAdminPinDialogOpen(false) }
        )

        if (uiState.showBusinessSelector &&
            uiState.currentScreen != AppScreen.AUTH_REGISTRATION &&
            uiState.memberships.isNotEmpty()
        ) {
            BusinessSelectorDialog(
                memberships = uiState.memberships,
                onSelect = { viewModel.selectMembership(it) },
                onDismiss = { viewModel.dismissBusinessSelector() }
            )
        }

        if (uiState.showMpinSetupDialog && uiState.isAuthenticated) {
            LoginMpinDialog(
                isFirstTimeSetup = true,
                biometricAvailable = biometricAvailable,
                initialBiometricEnabled = uiState.quickUnlockState.isBiometricEnabled,
                onDismiss = { viewModel.dismissMpinSetupDialog() },
                onSave = { pin, confirmPin, enableBiometric ->
                    viewModel.enrollLoginMpin(pin, confirmPin, enableBiometric)
                }
            )
        }

        LogoutConfirmDialog(
            isOpen = uiState.isLogoutDialogOpen && uiState.isAuthenticated,
            storeName = uiState.merchantProfile.storeName,
            accountEmail = uiState.authSession?.email?.ifBlank { uiState.merchantProfile.email } ?: uiState.merchantProfile.email,
            pendingOfflineCount = uiState.pendingSyncCountForLogout,
            quickUnlockState = uiState.quickUnlockState,
            onDismiss = { viewModel.dismissLogoutDialog() },
            onConfirmLogout = { clearQuickUnlock -> viewModel.logout(clearQuickUnlock) }
        )

        LanguageModal(
            isOpen = uiState.isLanguageModalOpen,
            currentLanguage = uiState.merchantProfile.activeLanguage,
            onLanguageSelect = { lang -> viewModel.selectLanguage(lang) },
            onDismiss = { viewModel.setLanguageModalOpen(false) }
        )

        val shopProducts = androidx.compose.runtime.remember(
            products,
            uiState.merchantProfile.category,
            uiState.customInventoryCategories,
            uiState.globalShopItemCategories
        ) {
            products.filter {
                ShopCategoryCatalog.belongsToRegisteredShop(
                    productCategory = it.category,
                    registeredShopCategory = uiState.merchantProfile.category,
                    customSubCategories = uiState.customInventoryCategories,
                    globalItemCategories = uiState.globalShopItemCategories
                )
            }
        }

        val shopCategories = androidx.compose.runtime.remember(
            shopProducts,
            uiState.merchantProfile.category,
            uiState.customInventoryCategories,
            uiState.globalShopItemCategories,
            uiState.shopCategories
        ) {
            ShopCategoryCatalog.buildItemCategoriesForShopType(
                shopType = uiState.merchantProfile.category,
                existingItemCategories = shopProducts.map { it.category },
                customInventoryCategories = uiState.customInventoryCategories,
                globalItemCategories = uiState.globalShopItemCategories,
                extraShopTypes = uiState.shopCategories
            )
        }

        PosSellModal(
            isOpen = uiState.isSellModalOpen,
            products = shopProducts,
            cartItems = uiState.cartItems,
            savedCustomers = customers,
            existingParties = transactions.map { it.customerName }
                .filter { it.isNotBlank() && !it.contains("કાઉન્ટર") && !it.contains("Walk-in") && !it.contains("હોલસેલ") }
                .distinct(),
            merchantUpiVpa = uiState.merchantProfile.upiVpa,
            merchantStoreName = uiState.merchantProfile.storeName,
            initialCustomerName = uiState.pendingBillCustomerName,
            initialCustomerPhone = uiState.pendingBillCustomerPhone,
            initialCustomerId = uiState.pendingBillPartyId,
            initialNotes = uiState.pendingBillNotes,
            initialManualAmountText = if (uiState.cartItems.isEmpty() && uiState.quickCollectAmount > 0.0) uiState.quickCollectInputText else "",
            initialDiscountText = uiState.draftDiscountInputText,
            discountAmount = uiState.draftDiscountAmount,
            draftSaveStatus = uiState.draftSaveStatus,
            draftSaveError = uiState.draftSaveError,
            categoryDiscountRules = uiState.categoryDiscountRules,
            isAutoCategoryDiscountApplied = uiState.isAutoCategoryDiscountApplied,
            isDiscountManuallyOverridden = uiState.isDiscountManuallyOverridden,
            onAddToCart = { item, qty -> viewModel.addToCart(item, qty) },
            onSetCartItemQuantity = { item, exactQty -> viewModel.setCartItemQuantity(item, exactQty) },
            onUpdateCartItemUnitAndQuantity = { item, selectedUnit, baseQty, dispQty, dispUnit ->
                viewModel.updateCartItemUnitAndQuantity(
                    product = item,
                    selectedUnit = selectedUnit,
                    baseQuantity = baseQty,
                    displayQuantity = dispQty,
                    displayUnitLabel = dispUnit
                )
            },
            onRemoveFromCart = { id -> viewModel.removeFromCart(id) },
            onConfirmBillToPos = { customer, manualAmt, notes, phone, partyId ->
                viewModel.confirmBillToPos(
                    customerName = customer,
                    manualAmount = manualAmt,
                    notes = notes,
                    customerPhone = phone,
                    partyId = partyId,
                    partyType = if (partyId != null) "CUSTOMER" else ""
                )
            },
            onProceedUdhar = { customer, manualAmt, notes, phone, partyId ->
                viewModel.confirmBillToPos(
                    customerName = customer,
                    manualAmount = manualAmt,
                    notes = notes,
                    openUdharDialogAfterRedirect = true,
                    customerPhone = phone,
                    partyId = partyId,
                    partyType = if (partyId != null) "CUSTOMER" else ""
                )
            },
            onCompleteSaleDirectly = { customer, mode, notes, phone, partyId, manualAmt ->
                viewModel.completeSaleDirectly(
                    customerName = customer,
                    paymentMode = mode,
                    notes = notes,
                    customerPhone = phone,
                    partyId = partyId,
                    partyType = if (partyId != null) "CUSTOMER" else "",
                    manualAmount = manualAmt
                )
            },
            onCompleteSplitSale = { customer, paidNow, paidMode, notes, phone, partyId, manualAmt ->
                viewModel.completeSplitSale(
                    customerName = customer,
                    paidNowAmount = paidNow,
                    paidMode = paidMode,
                    notes = notes,
                    customerPhone = phone,
                    partyId = partyId,
                    manualAmount = manualAmt
                )
            },
            onDraftFieldsChanged = { customer, notes, phone, partyId ->
                viewModel.updateDraftCustomerAndNotes(
                    customerName = customer,
                    notes = notes,
                    customerPhone = phone,
                    partyId = partyId,
                    partyType = if (partyId != null) "CUSTOMER" else ""
                )
            },
            onDiscountChanged = { discountText ->
                viewModel.updateDraftDiscountText(discountText)
            },
            onApplyAutoCategoryDiscount = {
                viewModel.applyAutoCategoryDiscountToBill()
            },
            onOpenCategoryDiscountSettings = {
                viewModel.setCategoryDiscountDialogOpen(true)
            },
            onRetryDraftSave = {
                viewModel.retryDraftSave()
            },
            notificationMessage = uiState.lastSuccessMessage,
            onDismissNotification = { viewModel.dismissSuccessMessage() },
            onPhoneBookUnavailable = {
                Toast.makeText(context, appStrings.phoneBookUnavailableMsg, Toast.LENGTH_SHORT).show()
            },
            productTaxMap = uiState.productTaxMap,
            storeTaxConfig = uiState.storeTaxConfig,
            onFindProductByBarcode = { code -> viewModel.findProductByBarcode(code) },
            onAddNewItemWithBarcode = { code -> viewModel.openAddInventoryItemWithBarcode(code) },
            onDismiss = { viewModel.closeSellModal() }
        )

        if (uiState.isUdharEntryDialogOpen) {
            val cartTotal = uiState.cartItems.values.sumOf { it.totalCost }
            val grossUdharAmt = if (cartTotal > 0.0) cartTotal else uiState.quickCollectAmount
            val netUdharAmt = (grossUdharAmt - uiState.draftDiscountAmount).coerceAtLeast(0.0)
            val existingParties = remember(transactions) {
                transactions.map { it.customerName }
                    .filter { it.isNotBlank() && !it.contains("કાઉન્ટર") && !it.contains("Walk-in") && !it.contains("હોલસેલ") }
                    .distinct()
            }
            UdharSaleDialog(
                initialCustomerName = uiState.pendingBillCustomerName,
                initialCustomerPhone = uiState.pendingBillCustomerPhone,
                initialPartyId = uiState.pendingBillPartyId,
                initialAmount = netUdharAmt,
                grossAmount = grossUdharAmt,
                discountAmount = uiState.draftDiscountAmount,
                initialNotes = uiState.pendingBillNotes,
                cartItems = uiState.cartItems,
                categoryDiscountRules = uiState.categoryDiscountRules,
                isDiscountManuallyOverridden = uiState.isDiscountManuallyOverridden,
                savedCustomers = customers,
                existingParties = existingParties,
                notificationMessage = uiState.lastSuccessMessage,
                onDismissNotification = { viewModel.dismissSuccessMessage() },
                onDismiss = { viewModel.setUdharEntryDialogOpen(false) },
                onConfirmUdhar = { customer, customerPhone, partyId, amount, notes ->
                    viewModel.completeUdharSale(
                        customerName = customer,
                        notes = notes,
                        amountOverride = amount,
                        customerPhone = customerPhone,
                        partyId = partyId,
                        partyType = "CUSTOMER"
                    )
                }
            )
        }

        PosBuyModal(
            isOpen = uiState.isBuyModalOpen,
            existingProducts = shopProducts,
            savedSuppliers = suppliers,
            availableCategories = shopCategories,
            onAddCustomCategory = { name ->
                viewModel.addCustomInventoryCategory(name, selectAsFilter = false)
            },
            onPhoneBookUnavailable = {
                Toast.makeText(context, appStrings.phoneBookUnavailableMsg, Toast.LENGTH_SHORT).show()
            },
            onOpenMultiPackCreator = if (uiState.hasPermission(RbacPolicy.PERM_PRODUCTS_CREATE)) {
                { viewModel.openAddInventoryItemWithMultiPack() }
            } else null,
            onStockIn = { name, cat, cost, sell, qty, unit, existingId, supName, supPhone, supNotes, supplierId, isCreditPurchase ->
                viewModel.processStockIn(
                    productName = name,
                    category = cat,
                    costPrice = cost,
                    sellPrice = sell,
                    quantity = qty,
                    unit = unit,
                    existingProductId = existingId,
                    supplierName = supName,
                    supplierPhone = supPhone,
                    notes = supNotes,
                    supplierId = supplierId,
                    isCreditPurchase = isCreditPurchase
                )
            },
            onDismiss = { viewModel.closeBuyModal() }
        )

        if (uiState.isCustomersSuppliersOpen) {
            CustomersSuppliersDialog(
                customers = customers,
                suppliers = suppliers,
                canManageCustomers = uiState.hasPermission(RbacPolicy.PERM_CUSTOMERS_MANAGE),
                canManageSuppliers = uiState.hasPermission(RbacPolicy.PERM_SUPPLIERS_MANAGE),
                onSaveDirectoryContact = { name, phone, email, address, gst, notes, bal, active, asCust, asSup, custId, supId ->
                    viewModel.saveDirectoryContact(
                        name = name,
                        phone = phone,
                        email = email,
                        address = address,
                        gstNumber = gst,
                        notes = notes,
                        balance = bal,
                        isActive = active,
                        saveAsCustomer = asCust,
                        saveAsSupplier = asSup,
                        existingCustomerId = custId,
                        existingSupplierId = supId
                    )
                },
                onToggleCustomerActive = { viewModel.toggleCustomerActive(it) },
                onDeleteCustomer = { viewModel.deleteCustomer(it) },
                onToggleSupplierActive = { viewModel.toggleSupplierActive(it) },
                onDeleteSupplier = { viewModel.deleteSupplier(it) },
                onOpenPartyLedger = { partyName ->
                    viewModel.setCustomersSuppliersOpen(false)
                    viewModel.openKhatavahiForParty(partyName)
                },
                onNotifyMessage = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() },
                onDismiss = { viewModel.setCustomersSuppliersOpen(false) }
            )
        }

        CategoryDiscountSettingsDialog(
            isOpen = uiState.isCategoryDiscountDialogOpen,
            categories = shopCategories,
            savedRules = uiState.categoryDiscountRules,
            onUpdateRule = { category, enabled, pct ->
                viewModel.updateCategoryDiscountRule(category, enabled, pct)
            },
            onDismiss = { viewModel.setCategoryDiscountDialogOpen(false) }
        )

        val previewTx = uiState.previewInvoiceTx
        if (previewTx != null) {
            val txTaxRec = uiState.txTaxRecords[previewTx.upiRef]
                ?: uiState.txTaxRecords["id::${previewTx.id}"]
            InvoicePreviewDialog(
                tx = previewTx,
                taxRecord = txTaxRec,
                merchantProfile = uiState.merchantProfile,
                storeTaxConfig = uiState.storeTaxConfig,
                productTaxMap = uiState.productTaxMap,
                products = shopProducts,
                savedCustomers = customers,
                onUpdateTaxConfig = { updatedCfg ->
                    viewModel.updateStoreTaxConfig(updatedCfg, showToast = false)
                },
                onUpdateTaxRecord = { tx, updatedRec ->
                    viewModel.updateTransactionTaxRecord(tx, updatedRec)
                },
                onCreateNewBill = {
                    viewModel.startNewBusinessBill()
                },
                onDismiss = {
                    viewModel.openInvoicePreview(null)
                }
            )
        }
        // Root In-Activity Modal Overlay Layer (WindowInsets.safeDrawing inside MainActivity's window)
        AppOverlayHostLayer(
            state = overlayHostState,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(500f)
        )
    }
    }
}
