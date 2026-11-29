package com.MyPay.pos.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.MyPay.pos.ui.components.RichAddItemResult
import com.MyPay.pos.data.backup.CloudBackupManager
import com.MyPay.pos.data.db.AppDatabase
import com.MyPay.pos.data.model.AdminMerchantAudit
import com.MyPay.pos.data.model.AuditLogEntry
import com.MyPay.pos.data.model.BillItemsCodec
import com.MyPay.pos.data.model.BillingUnitCatalog
import com.MyPay.pos.data.model.CartItem
import com.MyPay.pos.data.model.CategoryDiscountCatalog
import com.MyPay.pos.data.model.CategoryDiscountRule
import com.MyPay.pos.data.model.CustomerEntity
import com.MyPay.pos.data.model.DEFAULT_SCOPE_KEY
import com.MyPay.pos.data.model.DailyBookTitleRouter
import com.MyPay.pos.data.model.DraftCartCodec
import com.MyPay.pos.data.model.LicenseOrPaymentRecord
import com.MyPay.pos.data.model.MerchantMembership
import com.MyPay.pos.data.model.MerchantProfile
import com.MyPay.pos.data.model.MerchantStaffMember
import com.MyPay.pos.data.model.OfflineSyncQueueItem
import com.MyPay.pos.data.model.PlatformAdminStatus
import com.MyPay.pos.data.model.PlatformSbiSettings
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.ProductTaxMeta
import com.MyPay.pos.data.model.ProductTaxMetaCodec
import com.MyPay.pos.data.model.ReferralScheme
import com.MyPay.pos.data.model.GlobalShopItemCategory
import com.MyPay.pos.data.model.ShopCatalogItem
import com.MyPay.pos.data.model.ShopCategoryCatalog
import com.MyPay.pos.data.model.ShopCategoryOption
import com.MyPay.pos.data.model.ShopMasterCatalog
import com.MyPay.pos.data.model.StockMovementEntity
import com.MyPay.pos.data.model.StoreTaxConfig
import com.MyPay.pos.data.model.StoreTaxConfigCodec
import com.MyPay.pos.data.model.SubscriptionPlan
import com.MyPay.pos.data.model.SupplierEntity
import com.MyPay.pos.data.model.TaxCalculator
import com.MyPay.pos.data.model.TransactionDraftEntity
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.data.model.TransactionTaxRecord
import com.MyPay.pos.data.model.TransactionTaxRecordCodec
import com.MyPay.pos.data.model.BillItemTaxLine
import com.MyPay.pos.data.model.BillTaxBreakdown
import com.MyPay.pos.data.model.GstTaxCatalog
import com.MyPay.pos.data.model.UtrPaymentReviewItem
import com.MyPay.pos.data.repository.DuplicatePartyException
import com.MyPay.pos.data.repository.PosRepository
import com.MyPay.pos.data.sync.AuthCallbackException
import com.MyPay.pos.data.sync.AuthCallbackRoute
import com.MyPay.pos.data.sync.AuthSession
import com.MyPay.pos.data.sync.EmailNotConfirmedException
import com.MyPay.pos.data.sync.SignUpOutcome
import com.MyPay.pos.data.sync.SupabaseAuthManager
import com.MyPay.pos.data.sync.SupabaseSyncManager
import com.MyPay.pos.data.sync.SyncState
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.security.PendingRegistrationData
import com.MyPay.pos.security.PendingRegistrationStore
import com.MyPay.pos.security.PlatformAdminRole
import com.MyPay.pos.ui.scanner.HardwareBarcodeScanBuffer
import com.MyPay.pos.security.QuickUnlockCredentials
import com.MyPay.pos.security.QuickUnlockManager
import com.MyPay.pos.totp.SensitiveActionAllowlist
import com.MyPay.pos.totp.SuperAdminAuthController
import com.MyPay.pos.totp.TotpModuleController
import com.MyPay.pos.totp.TotpVerificationResult
import com.MyPay.pos.security.QuickUnlockState
import com.MyPay.pos.security.QuickUnlockVerificationResult
import com.MyPay.pos.security.RbacPolicy
import com.MyPay.pos.security.RegistrationFlowStatus
import com.MyPay.pos.security.SecurityUtils
import com.MyPay.pos.soundbox.SoundboxAnnouncement
import com.MyPay.pos.soundbox.SoundboxEngine
import com.MyPay.pos.ui.localization.AppLocalization
import com.MyPay.pos.ui.localization.AppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.MyPay.pos.bulkimport.BulkImportExecutionResult
import com.MyPay.pos.bulkimport.BulkImportPreviewResult
import com.MyPay.pos.bulkimport.BulkImportRowInput
import com.MyPay.pos.bulkimport.BulkImportSourceType
import com.MyPay.pos.bulkimport.BulkImportUiState
import com.MyPay.pos.bulkimport.BulkImportValidator
import com.MyPay.pos.bulkimport.ExistingItemPolicy
import com.MyPay.pos.bulkimport.InventoryAddReport
import com.MyPay.pos.bulkimport.SpreadsheetCodec
import java.io.InputStream
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.UUID

enum class AppScreen {
    SPLASH,
    AUTH_REGISTRATION,
    HOME,
    DASHBOARD,
    INVENTORY,
    LEDGER,
    PLANS,
    SETTINGS,
    CUSTOMER_QR,
    SUPER_ADMIN,
    SUPER_ADMIN_AUTH,
    PENDING,
    REPORTS,
    ITEM_LIST,
    BULK_ITEM_IMPORT
}

data class PosUiState(
    val currentScreen: AppScreen = AppScreen.SPLASH,
    val previousScreen: AppScreen = AppScreen.SPLASH,
    val backStack: List<AppScreen> = emptyList(),
    val quickCollectAmount: Double = 150.0,
    val quickCollectInputText: String = "150",
    val cartItems: Map<Long, CartItem> = emptyMap(),
    val merchantProfile: MerchantProfile = MerchantProfile(),
    val isSellModalOpen: Boolean = false,
    val isBuyModalOpen: Boolean = false,
    val isLanguageModalOpen: Boolean = false,
    val isAndroidExportModalOpen: Boolean = false,
    val isScreenshotsModalOpen: Boolean = false,
    val isAdminPinDialogOpen: Boolean = false,
    val isAddItemSheetOpen: Boolean = false,
    val pendingAddItemBarcode: String = "",
    val pendingAddItemMultiPack: Boolean = false,
    val pendingAddItemTriggerScreen: String = "",
    val inventorySearchQuery: String = "",
    val inventoryFilterTab: String = "ALL", // ALL, LOW_STOCK, OUT_OF_STOCK
    val selectedInventoryCategory: String = "ALL",
    val customInventoryCategories: List<String> = emptyList(),
    val ledgerFilter: String = "ALL", // ALL, SELL, BUY, UPI, CASH
    val ledgerTimeFilter: String = "ALL", // ALL, DATE, TODAY, WEEK, MONTH
    val ledgerSearchQuery: String = "",
    val isAdminLoggedIn: Boolean = false,
    val adminPinInput: String = "",
    val adminPinError: Boolean = false,
    val generatedLicenseKey: String = "",
    val licenseActivationInput: String = "",
    val licenseMessage: String? = null,
    val lastSuccessMessage: String? = null,
    val sbiAccount: String = "3211187661",
    val sbiIfsc: String = "SBIN0001824",
    val sbiBranch: String = "અમદાવાદ મેઇન બ્રાન્ચ",
    val confirmedSubscriptionAmount: Double = 0.0,
    val confirmedSubscriptionCount: Int = 0,
    val utrPaymentQueue: List<UtrPaymentReviewItem> = emptyList(),
    val isDriveBackupModalOpen: Boolean = false,
    val isDriveRestoreModalOpen: Boolean = false,
    val isQuickRestockModalOpen: Boolean = false,
    val selectedProductForRestock: ProductItem? = null,
    val selectedTxDetail: TransactionRecord? = null,
    val cloudSyncStatusText: String = "🟢 Supabase Cloud Sync",
    val hasCustomSecurityPin: Boolean = false,
    val lastUpiUpdatedAt: Long = 0L,
    val pendingBillCustomerName: String = "",
    val pendingBillCustomerPhone: String = "",
    val pendingBillPartyId: Long? = null,
    val pendingBillPartyType: String = "",
    val pendingBillNotes: String = "",
    val hasPendingBill: Boolean = false,
    val isUdharEntryDialogOpen: Boolean = false,
    // Enterprise Auth, Multi-Tenant, RBAC & MFA State
    val authSession: AuthSession? = null,
    val isAuthenticated: Boolean = false,
    val authLoading: Boolean = false,
    val authError: String? = null,
    val authInfoMessage: String? = null,
    val registrationStatus: RegistrationFlowStatus = RegistrationFlowStatus.NONE,
    val pendingVerificationEmail: String = "",
    val memberships: List<MerchantMembership> = emptyList(),
    val activeMembership: MerchantMembership? = null,
    val activeMerchantScopeKey: String = "",
    val showBusinessSelector: Boolean = false,
    val activeRole: MerchantRole = MerchantRole.OWNER,
    val effectivePermissions: Set<String> = RbacPolicy.allPermissions,
    val platformAdminStatus: PlatformAdminStatus = PlatformAdminStatus(),
    val mfaVerifyError: String? = null,
    val isMfaVerifyLoading: Boolean = false,
    val isStaffManagementOpen: Boolean = false,
    val isCustomersSuppliersOpen: Boolean = false,
    val pendingKhatavahiParty: String? = null,
    val staffMembers: List<MerchantStaffMember> = emptyList(),
    val auditLogs: List<AuditLogEntry> = emptyList(),
    // Quick Unlock (MPIN & Biometric Fingerprint)
    val quickUnlockState: QuickUnlockState = QuickUnlockState(),
    val showMpinSetupDialog: Boolean = false,
    val isChangeLoginMpinDialogOpen: Boolean = false,
    val isLogoutDialogOpen: Boolean = false,
    val isLoggingOut: Boolean = false,
    val unsyncedTransactionsCount: Int = 0,
    val pendingQueueCount: Int = 0,
    val pendingSyncCount: Int = 0,
    val pendingSyncCountForLogout: Int = 0,
    // Persistent Transaction Draft State
    val activeDraftId: Long? = null,
    val activeDraftUuid: String = UUID.randomUUID().toString(),
    val selectedPaymentMode: String = "UPI",
    val pendingQueueItems: List<OfflineSyncQueueItem> = emptyList(),
    val draftsCount: Int = 0,
    val draftDiscountAmount: Double = 0.0,
    val draftDiscountInputText: String = "",
    val draftSaveStatus: String = "IDLE", // IDLE, SAVING, SAVED, PENDING_RETRY, FAILED
    val draftSaveError: String? = null,
    val categoryDiscountRules: Map<String, CategoryDiscountRule> = emptyMap(),
    val isCategoryDiscountDialogOpen: Boolean = false,
    val isDiscountManuallyOverridden: Boolean = false,
    val isAutoCategoryDiscountApplied: Boolean = false,
    // Separate Shop-Type Item List & Dedicated Reports State
    val shopCategories: List<ShopCategoryOption> = emptyList(),
    val globalShopItemCategories: List<GlobalShopItemCategory> = emptyList(),
    val customCatalogItems: List<ShopCatalogItem> = emptyList(),
    val globalShopCatalogItems: List<ShopCatalogItem> = emptyList(),
    val itemListSearchQuery: String = "",
    val itemListSelectedCategory: String = "ALL",
    val selectedReportPeriod: String = "MONTH",
    val selectedReportTab: String = "SALE",
    // Tax / GST & Invoice State
    val productTaxMap: Map<String, ProductTaxMeta> = emptyMap(),
    val storeTaxConfig: StoreTaxConfig = StoreTaxConfig(),
    val txTaxRecords: Map<String, TransactionTaxRecord> = emptyMap(),
    val previewInvoiceTx: TransactionRecord? = null,
    // Separate Merchant-Only Password Reset Flow (strictly isolated from Super Admin Reset)
    val isMerchantResetDialogOpen: Boolean = false,
    val isMerchantResetSetPasswordOpen: Boolean = false,
    val merchantResetRecoveryEmail: String = "",
    val merchantResetInfoMessage: String? = null,
    val merchantResetError: String? = null,
    // Professional Bulk Item Import & Item List -> Inventory Integration State
    val bulkImportState: BulkImportUiState = BulkImportUiState(),
    // Google Play Compliance: In-App Permanent Account Deletion State
    val isDeletingAccount: Boolean = false,
    val deleteAccountError: String? = null
) {
    fun hasPermission(perm: String): Boolean = effectivePermissions.contains(perm)
}

class PosViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("mypay_store_prefs", Context.MODE_PRIVATE)
    val quickUnlockManager = QuickUnlockManager(application)
    val pendingRegistrationStore = PendingRegistrationStore(application)
    private val registrationCompletionMutex = Mutex()
    private val logoutCleanupMutex = Mutex()
    private val draftPersistenceMutex = Mutex()
    private val draftConversionMutex = Mutex()
    private val purchaseSubmissionMutex = Mutex()
    private val dailyEntryMutex = Mutex()
    private val draftSequenceCounter = java.util.concurrent.atomic.AtomicLong(0L)
    @Volatile private var activeDraftSaveJob: kotlinx.coroutines.Job? = null
    private var pendingCredentialPassword: String = ""
    private var shouldOfferMpinAfterSelection: Boolean = false
    @Volatile private var isHandlingAuthDeepLink: Boolean = false
    @Volatile private var deepLinkHandled: Boolean = false
    @Volatile private var pendingMerchantRecoverySession: AuthSession? = null

    val soundboxEngine = SoundboxEngine(application, viewModelScope)
    private val database = AppDatabase.getDatabase(application, viewModelScope)
    internal val repository = PosRepository(
        productDao = database.productDao(),
        transactionDao = database.transactionDao(),
        customerDao = database.customerDao(),
        supplierDao = database.supplierDao(),
        stockMovementDao = database.stockMovementDao(),
        offlineSyncQueueDao = database.offlineSyncQueueDao(),
        transactionDraftDao = database.transactionDraftDao(),
        database = database,
        merchantCatalogDao = database.merchantCatalogDao(),
        bulkImportHistoryDao = database.bulkImportHistoryDao(),
        batchProductAuditLogDao = database.batchProductAuditLogDao()
    )
    var authManager = SupabaseAuthManager(application)
        internal set
    internal var networkOnlineChecker: () -> Boolean = { isDeviceOnline(application) }

    init {
        repository.onDraftAuditEvent = { action, status, targetId, scopeKey, detail ->
            recordDraftAuditEvent(
                action = action,
                status = status,
                targetId = targetId,
                scopeKey = scopeKey,
                detail = detail
            )
        }
    }

    val allProducts: StateFlow<List<ProductItem>> = repository.allProducts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTransactions: StateFlow<List<TransactionRecord>> = repository.allTransactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val syncedTransactions: StateFlow<List<TransactionRecord>> = repository.syncedTransactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeDrafts: StateFlow<List<TransactionDraftEntity>> = repository.activeDrafts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unsyncedTransactions: StateFlow<List<TransactionRecord>> = repository.unsyncedTransactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalSales: StateFlow<Double?> = repository.totalSales
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val totalPurchases: StateFlow<Double?> = repository.totalPurchases
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val transactionCount: StateFlow<Int> = repository.transactionCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val lowStockProducts: StateFlow<List<ProductItem>> = repository.lowStockProducts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allCustomers: StateFlow<List<CustomerEntity>> = repository.allCustomers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSuppliers: StateFlow<List<SupplierEntity>> = repository.allSuppliers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val stockMovements: StateFlow<List<StockMovementEntity>> = repository.stockMovements
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(PosUiState())
    val uiState: StateFlow<PosUiState> = _uiState.asStateFlow()

    val batchProductAuditLogs: StateFlow<List<com.MyPay.pos.data.model.BatchProductAuditLogEntity>> =
        kotlinx.coroutines.flow.combine(repository.batchProductAuditLogs, _uiState) { logs, st ->
            val activeScope = st.activeMerchantScopeKey.trim()
            val canView = st.isAuthenticated &&
                st.activeMembership != null &&
                activeScope.isNotBlank() &&
                activeScope != DEFAULT_SCOPE_KEY &&
                st.currentScreen != AppScreen.SUPER_ADMIN
            if (canView) logs else emptyList()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    var supabaseSyncManager = SupabaseSyncManager(
        context = application,
        repository = repository,
        scope = viewModelScope,
        accessTokenProvider = { _uiState.value.authSession?.accessToken.orEmpty() },
        authUidProvider = { _uiState.value.authSession?.authUid.orEmpty() },
        refreshTokenAction = {
            val currentRefresh = _uiState.value.authSession?.refreshToken.orEmpty()
            if (currentRefresh.isBlank()) null
            else {
                val res = authManager.refreshSession(currentRefresh).getOrNull()
                if (res != null) {
                    if (quickUnlockManager.hasEnrollmentFor(res.authUid, res.email)) {
                        quickUnlockManager.updateSessionCredentials(
                            authUid = res.authUid,
                            email = res.email,
                            refreshToken = res.refreshToken,
                            merchantId = cloudMerchantId(),
                            storeName = _uiState.value.merchantProfile.storeName
                        )
                    }
                    _uiState.value = _uiState.value.copy(
                        authSession = res,
                        isAuthenticated = res.isAuthenticated,
                        quickUnlockState = quickUnlockManager.getState(),
                        platformAdminStatus = _uiState.value.platformAdminStatus.copy(
                            aal = res.aal,
                            isAal2 = res.isAal2
                        )
                    )
                    res.accessToken
                } else null
            }
        },
        activeShopCategoryProvider = { _uiState.value.merchantProfile.category },
        activeMerchantIdProvider = { cloudMerchantId() },
        activeMembershipsProvider = { _uiState.value.memberships },
        isPlatformAdminActiveProvider = { _uiState.value.platformAdminStatus.isPlatformAdmin },
        onPlansPulled = { pulled ->
            if (pulled.isNotEmpty()) {
                _subscriptionPlans.value = pulled
                savePlansToPrefs(pulled)
            }
        },
        onReferralsPulled = { pulled ->
            if (pulled.isNotEmpty()) {
                _referralSchemes.value = pulled
                saveReferralsToPrefs(pulled)
            }
        },
        onPlatformSettingsPulled = { sbi ->
            val cleanAccount = sbi.sbiAccount.trim()
            if (cleanAccount.isNotBlank()) {
                val resolvedIfsc = sbi.sbiIfsc.trim().uppercase(Locale.ENGLISH).ifBlank { _uiState.value.sbiIfsc }
                val resolvedBranch = sbi.sbiBranch.trim().ifBlank { _uiState.value.sbiBranch }
                saveSbiToPrefs(cleanAccount, resolvedIfsc, resolvedBranch)
                _uiState.value = _uiState.value.copy(
                    sbiAccount = cleanAccount,
                    sbiIfsc = resolvedIfsc,
                    sbiBranch = resolvedBranch
                )
            }
        },
        onAdminMerchantsPulled = { pulled ->
            _adminMerchants.value = pulled
            saveMerchantsToPrefs(pulled)
        },
        onShopCategoriesPulled = { pulled ->
            handlePulledShopCategories(pulled)
        },
        onGlobalShopItemCategoriesPulled = { pulled ->
            handlePulledGlobalShopItemCategories(pulled)
        },
        onAuditLogsPulled = { logs ->
            _uiState.value = _uiState.value.copy(auditLogs = logs)
        },
        onRevenueSummaryPulled = { amount, count ->
            _uiState.value = _uiState.value.copy(
                confirmedSubscriptionAmount = amount,
                confirmedSubscriptionCount = count
            )
        },
        onUtrPaymentsPulled = { payments ->
            _uiState.value = _uiState.value.copy(utrPaymentQueue = payments)
        },
        onCustomCatalogItemsPulled = { pulled ->
            handlePulledCustomCatalogItems(pulled)
        },
        onGlobalShopCatalogItemsPulled = { pulled ->
            handlePulledGlobalShopCatalogItems(pulled)
        },
        onStoreTaxConfigPulled = { pulled ->
            handlePulledStoreTaxConfig(pulled)
        },
        onProductTaxMetaPulled = { pulled ->
            handlePulledProductTaxMeta(pulled)
        },
        onTransactionTaxRecordsPulled = { pulled ->
            handlePulledTransactionTaxRecords(pulled)
        },
        localCustomCatalogProvider = { _uiState.value.customCatalogItems },
        localStoreTaxConfigProvider = { _uiState.value.storeTaxConfig },
        localProductTaxMetaProvider = { _uiState.value.productTaxMap },
        localTxTaxRecordsProvider = { _uiState.value.txTaxRecords },
        onSessionExpired = { reason ->
            handleSessionExpired(reason)
        },
        onPermissionDenied = { msg ->
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ $msg")
        }
    )

    val cloudBackupManager = CloudBackupManager(application, repository)
    var totpController: TotpModuleController = TotpModuleController(application)
    val superAdminAuthController: SuperAdminAuthController = SuperAdminAuthController(
        authManagerProvider = { authManager },
        totpControllerProvider = { totpController },
        fallbackPlatformAdminResolver = { supabaseSyncManager.resolveMyPlatformAdmin() },
        onSessionUpdated = { session, adminStatus, canUnlock ->
            _uiState.value = _uiState.value.copy(
                authSession = session,
                isAuthenticated = session.isAuthenticated,
                platformAdminStatus = adminStatus,
                isAdminLoggedIn = canUnlock
            )
        },
        onNonSuperAdminRejected = {
            _uiState.value = _uiState.value.copy(
                authSession = null,
                isAuthenticated = false,
                isAdminLoggedIn = false,
                platformAdminStatus = PlatformAdminStatus()
            )
        }
    )
    val syncState: StateFlow<SyncState> = supabaseSyncManager.syncState
    val lastSyncedTime: StateFlow<Long> = supabaseSyncManager.lastSyncedTime
    val soundboxAnnouncement: StateFlow<SoundboxAnnouncement?> = soundboxEngine.currentAnnouncement

    private val defaultMerchants = listOf(
        AdminMerchantAudit(
            id = "MER-101",
            storeName = "શ્રી ગણેશ પ્રોવિઝન સ્ટોર",
            ownerName = "રાજેશભાઈ પટેલ",
            mobileNumber = "9876543210",
            email = "merchant.demo@mypay.local",
            upiId = "shreeganesh@okaxis",
            category = "કરિયાણું / પ્રોવિઝન",
            plan = "7-Day Free Trial",
            isTrial = true,
            expiry = "08-Oct-2026",
            daysRemaining = 7,
            referrals = 3,
            status = "ACTIVE"
        )
    )

    private val _adminMerchants = MutableStateFlow(defaultMerchants)
    val adminMerchants: StateFlow<List<AdminMerchantAudit>> = _adminMerchants.asStateFlow()

    private fun saveMerchantsToPrefs(list: List<AdminMerchantAudit>) {
        try {
            val array = org.json.JSONArray()
            for (m in list) {
                val obj = org.json.JSONObject()
                obj.put("id", m.id)
                obj.put("storeName", m.storeName)
                obj.put("ownerName", m.ownerName)
                obj.put("mobileNumber", m.mobileNumber)
                obj.put("email", m.email)
                obj.put("upiId", m.upiId)
                obj.put("category", m.category)
                obj.put("plan", m.plan)
                obj.put("isTrial", m.isTrial)
                obj.put("expiry", m.expiry)
                obj.put("daysRemaining", m.daysRemaining)
                obj.put("referrals", m.referrals)
                obj.put("status", m.status)
                obj.put("lastGeneratedKey", m.lastGeneratedKey ?: "")
                array.put(obj)
            }
            prefs.edit().putString("stored_admin_merchants", array.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun loadMerchantsFromPrefs(): List<AdminMerchantAudit> {
        val jsonStr = prefs.getString("stored_admin_merchants", null) ?: return emptyList()
        val list = mutableListOf<AdminMerchantAudit>()
        try {
            val array = org.json.JSONArray(jsonStr)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val lastKey = obj.optString("lastGeneratedKey", "")
                list.add(
                    AdminMerchantAudit(
                        id = obj.getString("id"),
                        storeName = obj.getString("storeName"),
                        ownerName = obj.getString("ownerName"),
                        mobileNumber = obj.optString("mobileNumber", "9876543210"),
                        email = obj.optString("email", ""),
                        upiId = obj.getString("upiId"),
                        category = obj.optString("category", "કરિયાણું / પ્રોવિઝન"),
                        plan = obj.optString("plan", "7-Day Free Trial").toEnglishDigits(),
                        isTrial = obj.optBoolean("isTrial", true),
                        expiry = obj.optString("expiry", "08-Oct-2026").toEnglishDigits(),
                        daysRemaining = obj.optInt("daysRemaining", 7),
                        referrals = obj.optInt("referrals", 0),
                        status = obj.optString("status", "ACTIVE"),
                        lastGeneratedKey = if (lastKey.isBlank()) null else lastKey
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    private val _subscriptionPlans = MutableStateFlow(
        listOf(
            SubscriptionPlan(
                id = "PLAN-TRIAL",
                name = "7-Day Free Trial",
                price = 0.0,
                durationDays = 7,
                badge = "FREE",
                description = "Free setup for all new merchants",
                features = listOf("Unlimited UPI QR Payments", "Live Audio Soundbox", "Full POS Billing & Stock", "Daily Ledger Reports")
            ),
            SubscriptionPlan(
                id = "PLAN-1M",
                name = "1 Month Starter Pro",
                price = 199.0,
                durationDays = 30,
                badge = "BUDGET",
                description = "Ideal for small shops & daily counters",
                features = listOf("30 Days Full Pro Access", "Unlimited Audio Soundbox", "Auto Backup & Ledger Data", "Priority WhatsApp Support")
            ),
            SubscriptionPlan(
                id = "PLAN-3M",
                name = "3 Months Smart Business",
                price = 499.0,
                durationDays = 90,
                badge = "POPULAR",
                description = "Most popular value business plan",
                features = listOf("90 Days Unlimited Access", "SBI Instant Settlement Tracking", "Multi-User Admin Support", "Daily WhatsApp Report")
            ),
            SubscriptionPlan(
                id = "PLAN-1Y",
                name = "1 Year Premium Super Pro",
                price = 1499.0,
                durationDays = 365,
                badge = "BEST VALUE",
                description = "Worry-free full year merchant license",
                features = listOf("365 Days License Validity", "Official SBI Merchant Verification", "VIP 24x7 Phone Support", "Free Hardware Warranty Guidance")
            ),
            SubscriptionPlan(
                id = "PLAN-LIFE",
                name = "Lifetime Enterprise VIP",
                price = 3999.0,
                durationDays = 3650,
                badge = "VIP LIFETIME",
                description = "Never renew again",
                features = listOf("10 Years Lifetime License", "All Future Updates Free", "Zero Transaction Fees", "Priority Merchant Service")
            )
        )
    )
    val subscriptionPlans: StateFlow<List<SubscriptionPlan>> = _subscriptionPlans.asStateFlow()

    private val _referralSchemes = MutableStateFlow(
        listOf(
            ReferralScheme(
                id = "REF-1",
                title = "3 Merchant Referrals = 1 Month Free",
                targetReferrals = 3,
                rewardDays = 30,
                rewardDescription = "Refer 3 merchant friends and unlock 1 month Pro free",
                isActive = true
            ),
            ReferralScheme(
                id = "REF-2",
                title = "5 Merchant Referrals = 90 Days Free",
                targetReferrals = 5,
                rewardDays = 90,
                rewardDescription = "Refer 5 shopkeepers to MyPay and get 3 months free",
                isActive = true
            ),
            ReferralScheme(
                id = "REF-3",
                title = "10 Merchant Referrals = 1 Year Free",
                targetReferrals = 10,
                rewardDays = 365,
                rewardDescription = "Refer 10 merchants and enjoy 1 full year completely free",
                isActive = true
            )
        )
    )
    val referralSchemes: StateFlow<List<ReferralScheme>> = _referralSchemes.asStateFlow()

    private fun currentStrings(): AppStrings =
        AppLocalization.forLanguage(_uiState.value.merchantProfile.activeLanguage)

    fun getMerchantId(): String {
        return _uiState.value.activeMembership?.merchantId?.takeIf { it.isNotBlank() }
            ?: prefs.getString("merchant_id", "MER-8492")?.ifEmpty { "MER-8492" }
            ?: "MER-8492"
    }

    private fun cloudMerchantId(): String {
        return _uiState.value.activeMembership?.merchantId?.takeIf { it.isNotBlank() }
            ?: prefs.getString("merchant_id", null)?.takeIf { it.isNotBlank() }
            ?: ""
    }

    private fun computeScopeKey(authUid: String, merchantId: String): String {
        val cleanUid = authUid.trim().ifBlank { "local" }
        val cleanMid = merchantId.trim().ifBlank { "MER-DEFAULT" }
        return "$cleanUid::$cleanMid"
    }

    private fun requirePermission(permission: String): Boolean {
        if (_uiState.value.hasPermission(permission)) return true
        val st = currentStrings()
        _uiState.value = _uiState.value.copy(
            lastSuccessMessage = "⛔ ${st.msgPermissionDenied} ($permission)"
        )
        return false
    }

    private fun isEligibleAdminConsoleRole(role: PlatformAdminRole): Boolean =
        role == PlatformAdminRole.SUPER_ADMIN || role == PlatformAdminRole.ADMIN

    private fun requirePlatformAdmin(
        requireAal2: Boolean = false,
        requireSuperAdminOnly: Boolean = false
    ): Boolean {
        val admin = _uiState.value.platformAdminStatus
        val session = _uiState.value.authSession
        if (!admin.isPlatformAdmin || admin.role == PlatformAdminRole.NONE) {
            _uiState.value = _uiState.value.copy(
                lastSuccessMessage = "⛔ Platform Admin verification required"
            )
            return false
        }
        if (requireSuperAdminOnly && admin.role != PlatformAdminRole.SUPER_ADMIN) {
            _uiState.value = _uiState.value.copy(
                lastSuccessMessage = "⛔ SUPER_ADMIN role strictly required"
            )
            return false
        }
        if (!isEligibleAdminConsoleRole(admin.role)) {
            _uiState.value = _uiState.value.copy(
                lastSuccessMessage = "⛔ SUPER_ADMIN or ADMIN role required"
            )
            return false
        }
        val hasVerifiedEmailOtpAdmin = admin.role == PlatformAdminRole.SUPER_ADMIN &&
            (_uiState.value.isAdminLoggedIn || superAdminAuthController.uiState.value.canAccessDashboard)
        val hasVerifiedAal2 = (admin.isAal2 && session?.isAal2 == true) || hasVerifiedEmailOtpAdmin
        if (requireAal2 && !RbacPolicy.canPlatformAdminMutateSensitive(admin.role, hasVerifiedAal2)) {
            _uiState.value = _uiState.value.copy(
                isAdminPinDialogOpen = true,
                mfaVerifyError = currentStrings().msgAal2Required,
                lastSuccessMessage = "🔐 ${currentStrings().msgAal2Required}"
            )
            return false
        }
        return true
    }

    /**
     * Server-side RPC authorization gate (`authorize_sensitive_api_action`) executed BEFORE
     * committing sensitive Platform Admin or Merchant Owner mutations when Cloud TOTP service is configured.
     */
    private suspend fun enforceServerSensitiveAction(
        action: String,
        merchantId: String = cloudMerchantId(),
        factorId: String = ""
    ): Boolean {
        if (!totpController.cloudService.isConfigured()) return true
        val token = _uiState.value.authSession?.accessToken.orEmpty()
        if (token.isBlank()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ ${currentStrings().authSignInRequired}")
            return false
        }
        val res = totpController.authorizeSensitiveAction(
            accessToken = token,
            action = action,
            merchantId = merchantId,
            factorId = factorId
        )
        if (res.isFailure) {
            val msg = res.exceptionOrNull()?.message ?: "Server denied sensitive action ($action)"
            _uiState.value = _uiState.value.copy(
                mfaVerifyError = msg,
                lastSuccessMessage = "⛔ $msg"
            )
            return false
        }
        return true
    }

    fun syncMerchantToAdminList(profile: MerchantProfile, isNewRegistration: Boolean = false, assignedId: String? = null) {
        val currentList = _adminMerchants.value.toMutableList()
        val currentSavedId = assignedId ?: cloudMerchantId().ifBlank { "MER-CURRENT" }
        val index = currentList.indexOfFirst {
            it.id == currentSavedId || it.upiId == profile.upiVpa || (it.storeName == profile.storeName && it.ownerName == profile.ownerName)
        }
        val entry = AdminMerchantAudit(
            id = if (index >= 0) currentList[index].id else currentSavedId,
            storeName = profile.storeName,
            ownerName = profile.ownerName,
            mobileNumber = profile.mobileNumber,
            email = profile.email,
            upiId = profile.upiVpa,
            category = profile.category,
            plan = profile.activePlan.toEnglishDigits(),
            isTrial = profile.isTrialActive,
            expiry = if (profile.isTrialActive) "7-Day Free Trial" else "Active Paid Pro",
            daysRemaining = profile.daysRemaining,
            referrals = profile.referralCount,
            status = if (index >= 0) currentList[index].status else "ACTIVE",
            lastGeneratedKey = if (index >= 0) currentList[index].lastGeneratedKey else null
        )
        if (index >= 0) {
            currentList[index] = entry
        } else {
            currentList.add(0, entry)
        }
        _adminMerchants.value = currentList
        saveMerchantsToPrefs(currentList)
    }

    private fun pinMerchantKey(): String {
        return cloudMerchantId().ifBlank { "MER-DEFAULT" }
    }

    private fun verifyStoredMerchantPin(inputPin: String): Boolean {
        val cleanInput = inputPin.toEnglishDigits().trim()
        val saltKey = pinMerchantKey()
        val storedHash = prefs.getString("merchant_security_pin_hash", null)
        if (!storedHash.isNullOrBlank()) {
            return SecurityUtils.hashMerchantPin(saltKey, cleanInput) == storedHash
        }
        return cleanInput == "1234"
    }

    private fun savePlansToPrefs(plans: List<SubscriptionPlan>) {
        try {
            val arr = org.json.JSONArray()
            plans.forEach { p ->
                arr.put(
                    org.json.JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name)
                        put("price", p.price)
                        put("durationDays", p.durationDays)
                        put("badge", p.badge)
                        put("description", p.description)
                        put("features", org.json.JSONArray().apply { p.features.forEach { put(it) } })
                    }
                )
            }
            prefs.edit().putString("stored_subscription_plans", arr.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun loadPlansFromPrefs(): List<SubscriptionPlan> {
        val raw = prefs.getString("stored_subscription_plans", null) ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val featArr = obj.optJSONArray("features")
                val features = if (featArr != null) {
                    (0 until featArr.length()).mapNotNull { idx -> featArr.optString(idx).takeIf { it.isNotBlank() } }
                } else emptyList()
                SubscriptionPlan(
                    id = obj.optString("id"),
                    name = obj.optString("name"),
                    price = obj.optDouble("price", 0.0),
                    durationDays = obj.optInt("durationDays", 30),
                    badge = obj.optString("badge", "POPULAR"),
                    description = obj.optString("description", ""),
                    features = features
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveReferralsToPrefs(schemes: List<ReferralScheme>) {
        try {
            val arr = org.json.JSONArray()
            schemes.forEach { s ->
                arr.put(
                    org.json.JSONObject().apply {
                        put("id", s.id)
                        put("title", s.title)
                        put("targetReferrals", s.targetReferrals)
                        put("rewardDays", s.rewardDays)
                        put("rewardDescription", s.rewardDescription)
                        put("isActive", s.isActive)
                    }
                )
            }
            prefs.edit().putString("stored_referral_schemes", arr.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun loadReferralsFromPrefs(): List<ReferralScheme> {
        val raw = prefs.getString("stored_referral_schemes", null) ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                ReferralScheme(
                    id = obj.optString("id"),
                    title = obj.optString("title"),
                    targetReferrals = obj.optInt("targetReferrals", 3),
                    rewardDays = obj.optInt("rewardDays", 30),
                    rewardDescription = obj.optString("rewardDescription", ""),
                    isActive = obj.optBoolean("isActive", true)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveSbiToPrefs(accNumber: String, ifsc: String, branch: String) {
        prefs.edit()
            .putString("sbi_account", accNumber.toEnglishDigits())
            .putString("sbi_ifsc", ifsc)
            .putString("sbi_branch", branch)
            .apply()
    }

    init {
        val savedMerchants = loadMerchantsFromPrefs()
        if (savedMerchants.isNotEmpty()) {
            _adminMerchants.value = savedMerchants
        }
        val savedPlans = loadPlansFromPrefs()
        if (savedPlans.isNotEmpty()) {
            _subscriptionPlans.value = savedPlans
        }
        val savedReferrals = loadReferralsFromPrefs()
        if (savedReferrals.isNotEmpty()) {
            _referralSchemes.value = savedReferrals
        }

        val savedSbiAccount = prefs.getString("sbi_account", null)?.takeIf { it.isNotBlank() } ?: "3211187661"
        val savedSbiIfsc = prefs.getString("sbi_ifsc", null)?.takeIf { it.isNotBlank() } ?: "SBIN0001824"
        val savedSbiBranch = prefs.getString("sbi_branch", null)?.takeIf { it.isNotBlank() } ?: "અમદાવાદ મેઇન બ્રાન્ચ"

        val savedActiveLang = prefs.getString("active_language", "ગુજરાતી") ?: "ગુજરાતી"
        val savedSoundboxLang = prefs.getString("soundbox_language", savedActiveLang) ?: savedActiveLang
        val savedSoundboxEnabled = prefs.getBoolean("soundbox_enabled", true)
        val savedCustomPin = prefs.getBoolean("has_custom_security_pin", false)
        val savedUpiUpdatedAt = prefs.getLong("last_upi_updated_at", 0L)
        val savedCustomCategories = loadCustomCategoriesFromPrefs()

        val savedSession = authManager.loadSavedSession()
        val isRegistered = prefs.getBoolean("is_registered", false)
        val savedMerchantId = prefs.getString("merchant_id", null)?.trim().orEmpty()

        val saltKey = pinMerchantKey()
        var resolvedPinHash = prefs.getString("merchant_security_pin_hash", null)
        if (resolvedPinHash.isNullOrBlank()) {
            val legacyPlainPin = prefs.getString("merchant_security_pin", null)?.toEnglishDigits()?.trim().orEmpty()
            resolvedPinHash = if (legacyPlainPin.length >= 4) {
                SecurityUtils.hashMerchantPin(saltKey, legacyPlainPin).also { migratedHash ->
                    prefs.edit()
                        .putString("merchant_security_pin_hash", migratedHash)
                        .remove("merchant_security_pin")
                        .apply()
                }
            } else {
                prefs.edit().remove("merchant_security_pin").apply()
                SecurityUtils.hashMerchantPin(saltKey, "1234")
            }
        } else if (prefs.contains("merchant_security_pin")) {
            prefs.edit().remove("merchant_security_pin").apply()
        }

        val loadedProfile = if (isRegistered) {
            _uiState.value.merchantProfile.copy(
                storeName = prefs.getString("store_name", "શ્રી ગણેશ પ્રોવિઝન") ?: "શ્રી ગણેશ પ્રોવિઝન",
                ownerName = prefs.getString("owner_name", "રાજેશભાઈ પટેલ") ?: "રાજેશભાઈ પટેલ",
                mobileNumber = prefs.getString("mobile_number", "9876543210") ?: "9876543210",
                email = prefs.getString("merchant_email", savedSession?.email.orEmpty()) ?: savedSession?.email.orEmpty(),
                upiVpa = prefs.getString("upi_vpa", "shreeganesh@okaxis") ?: "shreeganesh@okaxis",
                category = prefs.getString("category", "કરિયાણું / પ્રોવિઝન સ્ટોર") ?: "કરિયાણું / પ્રોવિઝન સ્ટોર",
                activePlan = (prefs.getString("active_plan", "7-Day Free Trial") ?: "7-Day Free Trial").toEnglishDigits(),
                daysRemaining = prefs.getInt("days_remaining", 7),
                isTrialActive = prefs.getBoolean("is_trial_active", true),
                isRegistered = true,
                status = "ACTIVE",
                activeLanguage = savedActiveLang,
                soundboxLanguage = savedSoundboxLang,
                soundboxEnabled = savedSoundboxEnabled,
                shopAddress = prefs.getString("shop_address", "") ?: "",
                gstNumber = prefs.getString("gst_number", "") ?: "",
                securityPinHash = resolvedPinHash,
                hasCustomSecurityPin = savedCustomPin,
                lastUpiUpdatedAt = savedUpiUpdatedAt,
                customInventoryCategories = savedCustomCategories
            )
        } else {
            _uiState.value.merchantProfile.copy(
                activeLanguage = savedActiveLang,
                soundboxLanguage = savedSoundboxLang,
                soundboxEnabled = savedSoundboxEnabled,
                securityPinHash = resolvedPinHash,
                hasCustomSecurityPin = savedCustomPin,
                lastUpiUpdatedAt = savedUpiUpdatedAt,
                customInventoryCategories = savedCustomCategories
            )
        }

        val restoredRole = MerchantRole.fromRaw(prefs.getString("active_role", "OWNER"))
        val initialMembership = if (isRegistered && savedMerchantId.isNotBlank()) {
            MerchantMembership(
                merchantId = savedMerchantId,
                role = restoredRole,
                isActive = true,
                storeName = loadedProfile.storeName,
                ownerName = loadedProfile.ownerName,
                mobileNumber = loadedProfile.mobileNumber,
                email = loadedProfile.email,
                upiVpa = loadedProfile.upiVpa,
                category = loadedProfile.category,
                shopAddress = loadedProfile.shopAddress,
                gstNumber = loadedProfile.gstNumber,
                activePlan = loadedProfile.activePlan,
                daysRemaining = loadedProfile.daysRemaining,
                isTrialActive = loadedProfile.isTrialActive,
                status = loadedProfile.status,
                activeLanguage = loadedProfile.activeLanguage,
                soundboxLanguage = loadedProfile.soundboxLanguage,
                soundboxEnabled = loadedProfile.soundboxEnabled,
                referralCode = loadedProfile.referralCode,
                referralCount = loadedProfile.referralCount
            )
        } else null

        val savedScopeKey = prefs.getString("merchant_scope_key", null)?.trim().orEmpty()
        val initialScopeKey = when {
            savedSession != null && savedSession.isAuthenticated && savedMerchantId.isNotBlank() ->
                computeScopeKey(savedSession.authUid, savedMerchantId).also {
                    repository.setActiveScope(it)
                    prefs.edit().putString("merchant_scope_key", it).apply()
                }
            isRegistered && savedMerchantId.isNotBlank() && !authManager.isConfigured() ->
                (savedScopeKey.takeIf { it.contains("::") && it.substringAfter("::", "") == savedMerchantId }
                    ?: computeScopeKey("local", savedMerchantId)).also {
                    repository.setActiveScope(it)
                    prefs.edit().putString("merchant_scope_key", it).apply()
                }
            else -> ""
        }

        val pendingDraft = pendingRegistrationStore.loadPending()
        val restoredRegStatus = pendingRegistrationStore.getStatus()
        val showPendingHint = restoredRegStatus == RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION && pendingDraft != null

        val initialCategoryDiscountRules = if (initialScopeKey.isNotBlank()) {
            loadCategoryDiscountRulesForScope(initialScopeKey)
        } else emptyMap()
        val initialCustomCatalogItems = if (initialScopeKey.isNotBlank()) {
            loadCustomCatalogItemsForScope(initialScopeKey)
        } else emptyList()
        val initialProductTaxMap = if (initialScopeKey.isNotBlank()) {
            loadProductTaxMapForScope(initialScopeKey)
        } else emptyMap()
        val initialStoreTaxConfig = if (initialScopeKey.isNotBlank()) {
            loadStoreTaxConfigForScope(initialScopeKey)
        } else StoreTaxConfig()
        val initialTxTaxRecords = if (initialScopeKey.isNotBlank()) {
            loadTxTaxRecordsForScope(initialScopeKey)
        } else emptyMap()

        val initialShopCategories = loadGlobalShopCategoriesFromPrefs()
        val initialGlobalShopItemCategories = loadGlobalShopItemCategoriesFromPrefs()

        _uiState.value = _uiState.value.copy(
            merchantProfile = loadedProfile,
            authSession = savedSession,
            isAuthenticated = savedSession?.isAuthenticated == true || (!authManager.isConfigured() && isRegistered),
            activeMembership = initialMembership,
            activeMerchantScopeKey = initialScopeKey,
            memberships = listOfNotNull(initialMembership),
            activeRole = restoredRole,
            effectivePermissions = RbacPolicy.effectivePermissions(restoredRole.name, initialMembership?.permissions ?: emptyMap()),
            hasCustomSecurityPin = savedCustomPin,
            lastUpiUpdatedAt = savedUpiUpdatedAt,
            customInventoryCategories = savedCustomCategories,
            categoryDiscountRules = initialCategoryDiscountRules,
            shopCategories = initialShopCategories,
            globalShopItemCategories = initialGlobalShopItemCategories,
            customCatalogItems = initialCustomCatalogItems,
            productTaxMap = initialProductTaxMap,
            storeTaxConfig = initialStoreTaxConfig,
            txTaxRecords = initialTxTaxRecords,
            sbiAccount = savedSbiAccount,
            sbiIfsc = savedSbiIfsc,
            sbiBranch = savedSbiBranch,
            quickUnlockState = quickUnlockManager.getState(),
            registrationStatus = if (isRegistered) RegistrationFlowStatus.COMPLETED else restoredRegStatus,
            pendingVerificationEmail = if (!isRegistered && showPendingHint) pendingDraft?.email.orEmpty() else "",
            authInfoMessage = if (!isRegistered && showPendingHint) currentStrings().msgEmailVerificationPending else null
        )

        viewModelScope.launch {
            if (initialScopeKey.isNotBlank() && initialCustomCatalogItems.isNotEmpty()) {
                val existingInRoom = repository.getMerchantCatalogItems(initialScopeKey)
                val existingIds = existingInRoom.map { it.id }.toSet()
                val toMigrate = initialCustomCatalogItems.filter { it.id !in existingIds }
                if (toMigrate.isNotEmpty()) {
                    repository.upsertMerchantCatalogItems(toMigrate, initialScopeKey)
                }
            }
            repository.merchantCatalogItems.collect { roomItems ->
                val state = _uiState.value
                val hasActiveSession = !state.isLoggingOut &&
                    state.currentScreen != AppScreen.AUTH_REGISTRATION &&
                    (state.isAuthenticated || state.merchantProfile.isRegistered)
                if (hasActiveSession) {
                    val activeScope = state.activeMerchantScopeKey
                        .takeIf { it.isNotBlank() && it != DEFAULT_SCOPE_KEY }
                        ?: repository.currentScopeKey()
                    if (roomItems.isNotEmpty()) {
                        _uiState.value = _uiState.value.copy(customCatalogItems = roomItems)
                    } else if (activeScope.isNotBlank() && activeScope != DEFAULT_SCOPE_KEY) {
                        val legacy = loadCustomCatalogItemsForScope(activeScope)
                        if (legacy.isNotEmpty()) {
                            repository.upsertMerchantCatalogItems(legacy, activeScope)
                        } else if (_uiState.value.customCatalogItems.isNotEmpty()) {
                            _uiState.value = _uiState.value.copy(customCatalogItems = emptyList())
                        }
                    }
                }
            }
        }

        viewModelScope.launch {
            repository.bulkImportHistory.collect { history ->
                if (!_uiState.value.isLoggingOut) {
                    _uiState.value = _uiState.value.copy(
                        bulkImportState = _uiState.value.bulkImportState.copy(importHistory = history)
                    )
                }
            }
        }

        viewModelScope.launch {
            repository.allTransactions.collect {
                if (!_uiState.value.isLoggingOut) {
                    val activeScope = _uiState.value.activeMerchantScopeKey
                        .takeIf { it.isNotBlank() && it != DEFAULT_SCOPE_KEY }
                        ?: repository.currentScopeKey()
                    if (activeScope.isNotBlank() && activeScope != DEFAULT_SCOPE_KEY && activeScope.contains("::")) {
                        val status = repository.getScopeSyncStatus(activeScope)
                        val queueItems = repository.getAllOfflineQueue(activeScope)
                        _uiState.value = _uiState.value.copy(
                            unsyncedTransactionsCount = status.unsyncedTransactionsCount,
                            pendingQueueCount = status.pendingQueueCount,
                            pendingSyncCount = status.distinctPendingCount,
                            pendingSyncCountForLogout = status.distinctPendingCount,
                            pendingQueueItems = queueItems
                        )
                    }
                }
            }
        }

        viewModelScope.launch {
            repository.activeDrafts.collect { drafts ->
                if (!_uiState.value.isLoggingOut) {
                    _uiState.value = _uiState.value.copy(draftsCount = drafts.size)
                }
            }
        }

        if (initialScopeKey.isNotBlank()) {
            restoreLatestDraftForScope(initialScopeKey, force = false)
        }
    }

    private fun refreshScopeSyncStatusInUi(
        scopeKey: String = _uiState.value.activeMerchantScopeKey.ifBlank { repository.currentScopeKey() }
    ) {
        viewModelScope.launch {
            if (_uiState.value.isLoggingOut) return@launch
            val status = repository.getScopeSyncStatus(scopeKey)
            val queueItems = repository.getAllOfflineQueue(scopeKey)
            val drafts = repository.getActiveDrafts(scopeKey)
            _uiState.value = _uiState.value.copy(
                unsyncedTransactionsCount = status.unsyncedTransactionsCount,
                pendingQueueCount = status.pendingQueueCount,
                pendingSyncCount = status.distinctPendingCount,
                pendingSyncCountForLogout = status.distinctPendingCount,
                pendingQueueItems = queueItems,
                draftsCount = drafts.size
            )
        }
    }

    private fun loadCustomCategoriesFromPrefs(): List<String> {
        val raw = prefs.getString("custom_inventory_categories", null) ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optString(i).trim().takeIf { it.isNotBlank() }
            }.distinct()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveCustomCategoriesToPrefs(list: List<String>) {
        val arr = org.json.JSONArray()
        list.forEach { arr.put(it) }
        prefs.edit().putString("custom_inventory_categories", arr.toString()).apply()
    }

    // ==================== AUTH, SESSION & MULTI-TENANT WORKSPACE SELECTION ====================
    fun onSplashFinished() {
        viewModelScope.launch {
            if (isHandlingAuthDeepLink || deepLinkHandled || _uiState.value.currentScreen != AppScreen.SPLASH) {
                return@launch
            }
            val session = _uiState.value.authSession ?: authManager.loadSavedSession()
            if (authManager.isConfigured()) {
                if (session != null && session.isAuthenticated) {
                    val activeSession = if (session.isExpiredOrExpiring() && session.refreshToken.isNotBlank()) {
                        authManager.refreshSession(session.refreshToken).getOrNull()
                    } else session

                    if (isHandlingAuthDeepLink || deepLinkHandled || _uiState.value.currentScreen != AppScreen.SPLASH) {
                        return@launch
                    }

                    if (activeSession != null && activeSession.isAuthenticated) {
                        val savedMid = prefs.getString("merchant_id", null)?.trim().orEmpty()
                        loadAndSelectWorkspaceForSession(
                            rawSession = activeSession,
                            fallbackEmail = activeSession.email,
                            preferredMerchantId = savedMid,
                            allowPendingCompletion = true,
                            fromSplash = true
                        )
                        return@launch
                    }
                }
                if (!isHandlingAuthDeepLink && !deepLinkHandled && _uiState.value.currentScreen == AppScreen.SPLASH) {
                    navigateTo(AppScreen.AUTH_REGISTRATION)
                }
            } else {
                val isRegistered = _uiState.value.merchantProfile.isRegistered || prefs.getBoolean("is_registered", false)
                if (isRegistered) navigateTo(AppScreen.DASHBOARD) else navigateTo(AppScreen.AUTH_REGISTRATION)
            }
        }
    }

    fun handleAuthCallbackUri(uri: Uri?) {
        if (_uiState.value.isLoggingOut || logoutCleanupMutex.isLocked) return
        val route = SupabaseAuthManager.classifyAuthCallbackUri(uri)
        if (route == AuthCallbackRoute.UNKNOWN) return
        if (!authManager.isConfigured()) return
        val callbackUri = uri ?: return
        val callbackUriStr = callbackUri.toString()
        val parsedParams = runCatching { SupabaseAuthManager.parseAuthCallbackUri(callbackUriStr) }.getOrNull()
        isHandlingAuthDeepLink = true
        viewModelScope.launch {
            try {
                // Legacy `/super-admin-totp-reset` deep links simply route to Super Admin 2-step Login
                if (route == AuthCallbackRoute.SUPER_ADMIN_TOTP_RESET) {
                    deepLinkHandled = true
                    _uiState.value = _uiState.value.copy(
                        authLoading = false,
                        isAdminPinDialogOpen = false,
                        currentScreen = AppScreen.SUPER_ADMIN_AUTH
                    )
                    superAdminAuthController.returnToLoginStage()
                    return@launch
                }

                // =========================================================================
                // 1B. DEDICATED SUPER ADMIN PASSWORD RESET (`com.mypay.pos://auth/super-admin-reset`)
                //     NEVER redirects to Merchant Login (`AppScreen.AUTH_REGISTRATION`)!
                // =========================================================================
                if (route == AuthCallbackRoute.SUPER_ADMIN_PASSWORD_RESET) {
                    deepLinkHandled = true
                    _uiState.value = _uiState.value.copy(
                        authLoading = false,
                        isAdminPinDialogOpen = false,
                        currentScreen = AppScreen.SUPER_ADMIN_AUTH
                    )
                    val callbackRes = authManager.completeAuthCallbackUri(callbackUriStr)
                    if (callbackRes.isFailure) {
                        val msg = callbackRes.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                            ?: "Super Admin Password Reset લિંક અમાન્ય અથવા સમાપ્ત થઈ ગઈ છે. નવી લિંક મોકલો."
                        superAdminAuthController.showPasswordResetError(msg)
                        return@launch
                    }
                    val recoverySession = callbackRes.getOrThrow()
                    superAdminAuthController.handleSuperAdminRecoverySession(recoverySession)
                    return@launch
                }

                // =========================================================================
                // 2. DEDICATED MERCHANT PASSWORD RESET (`com.mypay.pos://auth/merchant-reset`)
                //    Stays strictly inside Merchant Auth (`AppScreen.AUTH_REGISTRATION`) and
                //    refuses SUPER_ADMIN accounts (keeps both Reset Flows completely separate!).
                // =========================================================================
                if (route == AuthCallbackRoute.MERCHANT_PASSWORD_RESET) {
                    deepLinkHandled = true
                    _uiState.value = _uiState.value.copy(
                        authLoading = true,
                        authError = null,
                        merchantResetError = null,
                        merchantResetInfoMessage = null,
                        currentScreen = AppScreen.AUTH_REGISTRATION
                    )
                    val callbackRes = authManager.completeAuthCallbackUri(callbackUriStr)
                    if (callbackRes.isFailure) {
                        val msg = callbackRes.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                            ?: "Merchant Password Reset લિંક અમાન્ય અથવા સમાપ્ત થઈ ગઈ છે."
                        _uiState.value = _uiState.value.copy(
                            authLoading = false,
                            isMerchantResetDialogOpen = true,
                            isMerchantResetSetPasswordOpen = false,
                            merchantResetError = msg,
                            currentScreen = AppScreen.AUTH_REGISTRATION
                        )
                        return@launch
                    }
                    val recoverySession = callbackRes.getOrThrow()
                    // Reject SUPER_ADMIN accounts on Merchant Password Reset flow
                    val adminCheck = totpController.cloudService.getSuperAdminAuthStatus(recoverySession.accessToken).getOrNull()
                    if (adminCheck?.isSuperAdmin == true) {
                        runCatching { authManager.signOut(recoverySession.accessToken) }
                        pendingMerchantRecoverySession = null
                        _uiState.value = _uiState.value.copy(
                            authLoading = false,
                            isMerchantResetDialogOpen = true,
                            isMerchantResetSetPasswordOpen = false,
                            merchantResetError = "SUPER_ADMIN એકાઉન્ટ માટે Merchant Password Reset ની પરવાનગી નથી. Super Admin Security Portal માંથી Dedicated Password Reset નો ઉપયોગ કરો.",
                            currentScreen = AppScreen.AUTH_REGISTRATION
                        )
                        return@launch
                    }
                    pendingMerchantRecoverySession = recoverySession
                    _uiState.value = _uiState.value.copy(
                        authLoading = false,
                        isMerchantResetDialogOpen = true,
                        isMerchantResetSetPasswordOpen = true,
                        merchantResetRecoveryEmail = recoverySession.email,
                        merchantResetError = null,
                        merchantResetInfoMessage = "Merchant Recovery લિંક ચકાસાયેલ (${recoverySession.email}). હવે નવો Password સેટ કરો.",
                        currentScreen = AppScreen.AUTH_REGISTRATION
                    )
                    return@launch
                }

                // =========================================================================
                // 3. MERCHANT SIGNUP EMAIL CONFIRMATION (`com.mypay.pos://auth/callback`)
                //    Safety net: if Supabase fell back to `/callback` with `type=recovery`
                //    or `type=magiclink` for a SUPER_ADMIN, STILL route to Super Admin Portal!
                // =========================================================================
                _uiState.value = _uiState.value.copy(authLoading = true, authError = null)
                val callbackRes = authManager.completeAuthCallbackUri(callbackUriStr)
                if (callbackRes.isFailure) {
                    val err = callbackRes.exceptionOrNull()
                    val isExplicitErr = (err as? AuthCallbackException)?.isExplicitError == true
                    val msg = err?.message?.takeIf { it.isNotBlank() } ?: currentStrings().msgEmailVerificationPending
                    deepLinkHandled = true
                    _uiState.value = _uiState.value.copy(
                        authLoading = false,
                        authError = if (isExplicitErr) msg else null,
                        authInfoMessage = if (isExplicitErr) _uiState.value.authInfoMessage else msg,
                        currentScreen = AppScreen.AUTH_REGISTRATION
                    )
                    return@launch
                }
                val session = callbackRes.getOrThrow()
                deepLinkHandled = true
                if (parsedParams?.verifyType.equals("magiclink", ignoreCase = true)) {
                    val adminCheck = totpController.cloudService.getSuperAdminAuthStatus(session.accessToken).getOrNull()
                    if (adminCheck?.isSuperAdmin == true) {
                        _uiState.value = _uiState.value.copy(
                            authLoading = false,
                            isAdminPinDialogOpen = false,
                            currentScreen = AppScreen.SUPER_ADMIN_AUTH
                        )
                        superAdminAuthController.evaluateCurrentSession(session)
                        return@launch
                    }
                }
                if (parsedParams?.verifyType.equals("recovery", ignoreCase = true)) {
                    val adminCheck = totpController.cloudService.getSuperAdminAuthStatus(session.accessToken).getOrNull()
                    if (adminCheck?.isSuperAdmin == true) {
                        _uiState.value = _uiState.value.copy(
                            authLoading = false,
                            currentScreen = AppScreen.SUPER_ADMIN_AUTH
                        )
                        superAdminAuthController.handleSuperAdminRecoverySession(session)
                        return@launch
                    }
                    pendingMerchantRecoverySession = session
                    _uiState.value = _uiState.value.copy(
                        authLoading = false,
                        isMerchantResetDialogOpen = true,
                        isMerchantResetSetPasswordOpen = true,
                        merchantResetRecoveryEmail = session.email,
                        merchantResetError = null,
                        merchantResetInfoMessage = "Merchant Recovery લિંક ચકાસાયેલ (${session.email}). હવે નવો Password સેટ કરો.",
                        currentScreen = AppScreen.AUTH_REGISTRATION
                    )
                    return@launch
                }
                proceedAfterAuthenticatedSession(session, session.email)
            } finally {
                isHandlingAuthDeepLink = false
            }
        }
    }

    fun openMerchantPasswordResetDialog() {
        _uiState.value = _uiState.value.copy(
            isMerchantResetDialogOpen = true,
            isMerchantResetSetPasswordOpen = pendingMerchantRecoverySession != null,
            merchantResetError = null,
            merchantResetInfoMessage = null
        )
    }

    fun dismissMerchantPasswordResetDialog() {
        pendingMerchantRecoverySession = null
        _uiState.value = _uiState.value.copy(
            isMerchantResetDialogOpen = false,
            isMerchantResetSetPasswordOpen = false,
            merchantResetRecoveryEmail = "",
            merchantResetError = null,
            merchantResetInfoMessage = null
        )
    }

    fun requestMerchantPasswordReset(email: String) {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            _uiState.value = _uiState.value.copy(merchantResetError = currentStrings().authErrEmail, merchantResetInfoMessage = null)
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(authLoading = true, merchantResetError = null, merchantResetInfoMessage = null)
            val res = authManager.sendMerchantPasswordResetEmail(cleanEmail)
            if (res.isSuccess) {
                _uiState.value = _uiState.value.copy(
                    authLoading = false,
                    merchantResetError = null,
                    merchantResetInfoMessage = "Merchant Password Reset લિંક $cleanEmail પર મોકલી દેવામાં આવી છે. લિંક ખોલીને નવો Merchant Password સેટ કરો."
                )
            } else {
                _uiState.value = _uiState.value.copy(
                    authLoading = false,
                    merchantResetError = res.exceptionOrNull()?.message ?: "Merchant Password Reset લિંક મોકલવામાં નિષ્ફળ"
                )
            }
        }
    }

    fun completeMerchantPasswordReset(newPassword: String, confirmPassword: String) {
        val recSession = pendingMerchantRecoverySession
        if (recSession == null || !recSession.isAuthenticated) {
            _uiState.value = _uiState.value.copy(
                merchantResetError = "Merchant recovery session સમાપ્ત થઈ ગયું છે. ફરીથી Reset લિંક મોકલો."
            )
            return
        }
        if (newPassword.length < 8) {
            _uiState.value = _uiState.value.copy(merchantResetError = "ઓછામાં ઓછા 8 અક્ષરોનો નવો Password દાખલ કરો")
            return
        }
        if (newPassword != confirmPassword) {
            _uiState.value = _uiState.value.copy(merchantResetError = "નવો Password અને Confirm Password મેળ ખાતા નથી")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(authLoading = true, merchantResetError = null, merchantResetInfoMessage = null)
            val updateRes = authManager.updatePassword(recSession.accessToken, newPassword)
            if (updateRes.isFailure) {
                _uiState.value = _uiState.value.copy(
                    authLoading = false,
                    merchantResetError = updateRes.exceptionOrNull()?.message ?: "Merchant Password અપડેટ કરવામાં નિષ્ફળ"
                )
                return@launch
            }
            val resetEmail = recSession.email
            runCatching { authManager.signOut(recSession.accessToken) }
            pendingMerchantRecoverySession = null
            _uiState.value = _uiState.value.copy(
                authLoading = false,
                authSession = null,
                isAuthenticated = false,
                isMerchantResetDialogOpen = false,
                isMerchantResetSetPasswordOpen = false,
                merchantResetRecoveryEmail = "",
                merchantResetError = null,
                merchantResetInfoMessage = null,
                authError = null,
                authInfoMessage = "Merchant Password ($resetEmail) સફળતાપૂર્વક બદલાઈ ગયો છે. હવે નવા Password થી Merchant Login કરો.",
                currentScreen = AppScreen.AUTH_REGISTRATION
            )
        }
    }

    fun resendVerificationEmail(emailOverride: String = "") {
        val targetEmail = emailOverride.trim().lowercase()
            .ifBlank { _uiState.value.pendingVerificationEmail }
            .ifBlank { pendingRegistrationStore.getPendingEmail() }
        if (targetEmail.isBlank() || !targetEmail.contains("@")) {
            _uiState.value = _uiState.value.copy(authError = currentStrings().authErrEmail)
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(authLoading = true, authError = null)
            val res = authManager.resendVerificationEmail(targetEmail)
            if (res.isSuccess) {
                _uiState.value = _uiState.value.copy(
                    authLoading = false,
                    authError = null,
                    authInfoMessage = currentStrings().msgVerificationResent,
                    registrationStatus = RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION,
                    pendingVerificationEmail = targetEmail
                )
            } else {
                _uiState.value = _uiState.value.copy(
                    authLoading = false,
                    authError = res.exceptionOrNull()?.message ?: "Could not resend verification link"
                )
            }
        }
    }

    fun cancelPendingRegistration() {
        pendingRegistrationStore.clear()
        _uiState.value = _uiState.value.copy(
            registrationStatus = RegistrationFlowStatus.NONE,
            pendingVerificationEmail = "",
            authInfoMessage = null,
            authError = null
        )
    }

    fun signInWithSupabase(email: String, password: String) {
        if (_uiState.value.isLoggingOut || logoutCleanupMutex.isLocked) return
        val cleanEmail = email.trim().lowercase()
        val cleanPass = password
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            _uiState.value = _uiState.value.copy(authError = currentStrings().authErrEmail, authInfoMessage = null)
            return
        }
        if (cleanPass.length < 6) {
            _uiState.value = _uiState.value.copy(authError = currentStrings().authErrPassword, authInfoMessage = null)
            return
        }

        pendingCredentialPassword = cleanPass
        shouldOfferMpinAfterSelection = true

        if (!authManager.isConfigured()) {
            // Local offline unit-test fallback when Supabase secrets aren't configured
            val localUid = "local-${SecurityUtils.sha256(cleanEmail).take(12)}"
            val localSession = AuthSession(
                accessToken = "local-dev-token",
                authUid = localUid,
                email = cleanEmail,
                aal = "aal1"
            )
            val savedMid = prefs.getString("merchant_id", "MER-LOCAL") ?: "MER-LOCAL"
            val prof = _uiState.value.merchantProfile.copy(isRegistered = true, email = cleanEmail)
            val localMembership = MerchantMembership(
                merchantId = savedMid,
                role = MerchantRole.OWNER,
                storeName = prof.storeName,
                ownerName = prof.ownerName,
                mobileNumber = prof.mobileNumber,
                email = cleanEmail,
                upiVpa = prof.upiVpa,
                category = prof.category,
                shopAddress = prof.shopAddress,
                gstNumber = prof.gstNumber,
                activePlan = prof.activePlan,
                daysRemaining = prof.daysRemaining,
                isTrialActive = prof.isTrialActive
            )
            _uiState.value = _uiState.value.copy(
                authSession = localSession,
                isAuthenticated = true,
                authError = null,
                authInfoMessage = null
            )
            selectMembership(localMembership, navigateToDashboard = true)
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(authLoading = true, authError = null, authInfoMessage = null)
            val authRes = authManager.signInWithPassword(cleanEmail, cleanPass)
            if (authRes.isFailure) {
                shouldOfferMpinAfterSelection = false
                val err = authRes.exceptionOrNull()
                if (err is EmailNotConfirmedException) {
                    _uiState.value = _uiState.value.copy(
                        authLoading = false,
                        authError = null,
                        authInfoMessage = currentStrings().msgEmailVerificationPending,
                        registrationStatus = RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION,
                        pendingVerificationEmail = cleanEmail
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        authLoading = false,
                        authError = err?.message ?: "Sign in failed"
                    )
                }
                return@launch
            }
            val session = authRes.getOrThrow()
            proceedAfterAuthenticatedSession(session, cleanEmail)
        }
    }

    private suspend fun proceedAfterAuthenticatedSession(session: AuthSession, fallbackEmail: String) {
        loadAndSelectWorkspaceForSession(
            rawSession = session,
            fallbackEmail = fallbackEmail,
            preferredMerchantId = prefs.getString("merchant_id", null)?.trim().orEmpty(),
            allowPendingCompletion = true,
            fromSplash = false
        )
    }

    private suspend fun loadAndSelectWorkspaceForSession(
        rawSession: AuthSession,
        fallbackEmail: String,
        preferredMerchantId: String = "",
        allowPendingCompletion: Boolean = true,
        fromSplash: Boolean = false
    ) {
        val verifiedSessionRes = authManager.ensureCurrentUserId(rawSession)
        if (verifiedSessionRes.isFailure) {
            shouldOfferMpinAfterSelection = false
            _uiState.value = _uiState.value.copy(
                authLoading = false,
                isAuthenticated = false,
                authSession = null,
                activeMembership = null,
                activeMerchantScopeKey = "",
                currentScreen = AppScreen.AUTH_REGISTRATION,
                backStack = emptyList(),
                authError = verifiedSessionRes.exceptionOrNull()?.message
                    ?: currentStrings().authErrWorkspaceLoadFailed
            )
            return
        }
        val session = verifiedSessionRes.getOrThrow()
        if (fromSplash && (isHandlingAuthDeepLink || deepLinkHandled || _uiState.value.currentScreen != AppScreen.SPLASH)) {
            return
        }

        _uiState.value = _uiState.value.copy(
            authSession = session,
            isAuthenticated = true,
            authError = null,
            authInfoMessage = null
        )

        val adminStatus = supabaseSyncManager.resolveMyPlatformAdmin().getOrNull() ?: PlatformAdminStatus()
        val membershipsRes = supabaseSyncManager.resolveMyMemberships(session.authUid)

        if (fromSplash && (isHandlingAuthDeepLink || deepLinkHandled)) return

        val isVerifiedSuperAdmin = adminStatus.isPlatformAdmin &&
            isEligibleAdminConsoleRole(adminStatus.role) &&
            adminStatus.isAal2 &&
            session.isAal2
        if (membershipsRes.isFailure) {
            shouldOfferMpinAfterSelection = false
            _uiState.value = _uiState.value.copy(
                authLoading = false,
                platformAdminStatus = adminStatus,
                isAdminLoggedIn = isVerifiedSuperAdmin,
                isAdminPinDialogOpen = adminStatus.isPlatformAdmin && !isVerifiedSuperAdmin,
                mfaVerifyError = if (adminStatus.isPlatformAdmin && !isVerifiedSuperAdmin) currentStrings().msgAal2Required else null,
                currentScreen = AppScreen.AUTH_REGISTRATION,
                authError = membershipsRes.exceptionOrNull()?.message
                    ?: currentStrings().authErrWorkspaceLoadFailed
            )
            return
        }

        val memberships = membershipsRes.getOrThrow()
        _uiState.value = _uiState.value.copy(
            authLoading = false,
            platformAdminStatus = adminStatus,
            isAdminLoggedIn = isVerifiedSuperAdmin,
            memberships = memberships
        )

        val userEmail = session.email.ifBlank { fallbackEmail }
        if (allowPendingCompletion && pendingRegistrationStore.matchesUser(userEmail, session.authUid)) {
            val completed = completePendingRegistrationIfPresent(session, memberships)
            if (completed != null) return
        }

        val targetMid = preferredMerchantId.trim()
            .ifBlank { prefs.getString("merchant_id", null)?.trim().orEmpty() }
        val preferred = memberships.firstOrNull { targetMid.isNotBlank() && it.merchantId == targetMid }
        when {
            preferred != null -> selectMembership(preferred, navigateToDashboard = true)
            memberships.size == 1 -> selectMembership(memberships.first(), navigateToDashboard = true)
            memberships.size > 1 -> _uiState.value = _uiState.value.copy(
                showBusinessSelector = true,
                currentScreen = AppScreen.AUTH_REGISTRATION
            )
            adminStatus.isPlatformAdmin && isEligibleAdminConsoleRole(adminStatus.role) -> {
                shouldOfferMpinAfterSelection = false
                if (isVerifiedSuperAdmin) {
                    openAdminConsoleIfVerified()
                } else {
                    openSuperAdminPortal()
                }
            }
            else -> {
                shouldOfferMpinAfterSelection = false
                _uiState.value = _uiState.value.copy(
                    activeMembership = null,
                    activeMerchantScopeKey = "",
                    currentScreen = AppScreen.AUTH_REGISTRATION,
                    authError = currentStrings().authErrNoWorkspaceFound
                )
            }
        }
    }

    fun selectMembership(membership: MerchantMembership, navigateToDashboard: Boolean = true) {
        val uid = _uiState.value.authSession?.authUid?.takeIf { it.isNotBlank() } ?: "local"
        val scopeKey = computeScopeKey(uid, membership.merchantId)
        repository.setActiveScope(scopeKey)

        val resolvedPerms = RbacPolicy.effectivePermissions(membership.role.name, membership.permissions)
        val mergedProfile = _uiState.value.merchantProfile.copy(
            storeName = membership.storeName.ifBlank { _uiState.value.merchantProfile.storeName },
            ownerName = membership.ownerName.ifBlank { _uiState.value.merchantProfile.ownerName },
            mobileNumber = membership.mobileNumber.ifBlank { _uiState.value.merchantProfile.mobileNumber },
            email = membership.email.ifBlank { _uiState.value.authSession?.email.orEmpty() },
            upiVpa = membership.upiVpa.ifBlank { _uiState.value.merchantProfile.upiVpa },
            category = membership.category.ifBlank { _uiState.value.merchantProfile.category },
            shopAddress = membership.shopAddress,
            gstNumber = membership.gstNumber,
            activePlan = membership.activePlan.ifBlank { "7-Day Free Trial" }.toEnglishDigits(),
            daysRemaining = membership.daysRemaining,
            isTrialActive = membership.isTrialActive,
            isRegistered = true,
            status = membership.status.ifBlank { "ACTIVE" },
            activeLanguage = membership.activeLanguage.ifBlank { _uiState.value.merchantProfile.activeLanguage },
            soundboxLanguage = membership.soundboxLanguage.ifBlank { _uiState.value.merchantProfile.soundboxLanguage },
            soundboxEnabled = membership.soundboxEnabled,
            referralCode = membership.referralCode.ifBlank { _uiState.value.merchantProfile.referralCode },
            referralCount = membership.referralCount
        )

        prefs.edit()
            .putBoolean("is_registered", true)
            .putString("merchant_id", membership.merchantId)
            .putString("merchant_scope_key", scopeKey)
            .putString("active_role", membership.role.name)
            .putString("store_name", mergedProfile.storeName)
            .putString("owner_name", mergedProfile.ownerName)
            .putString("mobile_number", mergedProfile.mobileNumber)
            .putString("merchant_email", mergedProfile.email)
            .putString("upi_vpa", mergedProfile.upiVpa)
            .putString("category", mergedProfile.category)
            .putString("shop_address", mergedProfile.shopAddress)
            .putString("gst_number", mergedProfile.gstNumber)
            .putString("active_plan", mergedProfile.activePlan)
            .putInt("days_remaining", mergedProfile.daysRemaining)
            .putBoolean("is_trial_active", mergedProfile.isTrialActive)
            .apply()

        val offerMpinSetup = shouldOfferMpinAfterSelection &&
            !quickUnlockManager.hasEnrollmentFor(uid, mergedProfile.email) &&
            !quickUnlockManager.getState().isMpinConfigured
        shouldOfferMpinAfterSelection = false

        val session = _uiState.value.authSession
        if (session != null && quickUnlockManager.hasEnrollmentFor(session.authUid, mergedProfile.email)) {
            quickUnlockManager.updateSessionCredentials(
                authUid = session.authUid,
                email = mergedProfile.email.ifBlank { session.email },
                refreshToken = session.refreshToken,
                merchantId = membership.merchantId,
                storeName = mergedProfile.storeName,
                password = pendingCredentialPassword.takeIf { it.isNotBlank() }
            )
        }

        val prevScope = _uiState.value.activeMerchantScopeKey
        val scopeSwitched = prevScope.isNotBlank() && prevScope != scopeKey
        if (scopeSwitched) {
            activeDraftSaveJob?.cancel()
            activeDraftSaveJob = null
        }

        val scopedDiscountRules = loadCategoryDiscountRulesForScope(scopeKey)
        val scopedCatalogItems = loadCustomCatalogItemsForScope(scopeKey)
        val scopedProductTaxMap = loadProductTaxMapForScope(scopeKey)
        val scopedStoreTaxConfig = loadStoreTaxConfigForScope(scopeKey)
        val scopedTxTaxRecords = loadTxTaxRecordsForScope(scopeKey)
        _uiState.value = _uiState.value.copy(
            activeMembership = membership,
            activeMerchantScopeKey = scopeKey,
            activeRole = membership.role,
            effectivePermissions = resolvedPerms,
            merchantProfile = mergedProfile,
            showBusinessSelector = false,
            selectedInventoryCategory = "ALL",
            itemListSelectedCategory = "ALL",
            categoryDiscountRules = scopedDiscountRules,
            customCatalogItems = scopedCatalogItems,
            productTaxMap = scopedProductTaxMap,
            storeTaxConfig = scopedStoreTaxConfig,
            txTaxRecords = scopedTxTaxRecords,
            cartItems = if (scopeSwitched) emptyMap() else _uiState.value.cartItems,
            pendingBillCustomerName = if (scopeSwitched) "" else _uiState.value.pendingBillCustomerName,
            pendingBillNotes = if (scopeSwitched) "" else _uiState.value.pendingBillNotes,
            hasPendingBill = if (scopeSwitched) false else _uiState.value.hasPendingBill,
            activeDraftId = if (scopeSwitched) null else _uiState.value.activeDraftId,
            activeDraftUuid = if (scopeSwitched) UUID.randomUUID().toString() else _uiState.value.activeDraftUuid,
            draftDiscountAmount = if (scopeSwitched) 0.0 else _uiState.value.draftDiscountAmount,
            draftDiscountInputText = if (scopeSwitched) "" else _uiState.value.draftDiscountInputText,
            isDiscountManuallyOverridden = if (scopeSwitched) false else _uiState.value.isDiscountManuallyOverridden,
            isAutoCategoryDiscountApplied = if (scopeSwitched) false else _uiState.value.isAutoCategoryDiscountApplied,
            draftSaveStatus = if (scopeSwitched) "IDLE" else _uiState.value.draftSaveStatus,
            draftSaveError = if (scopeSwitched) null else _uiState.value.draftSaveError,
            currentScreen = if (navigateToDashboard) AppScreen.DASHBOARD else _uiState.value.currentScreen,
            backStack = if (navigateToDashboard) emptyList() else _uiState.value.backStack,
            quickUnlockState = quickUnlockManager.getState(),
            showMpinSetupDialog = offerMpinSetup || _uiState.value.showMpinSetupDialog
        )

        refreshScopeSyncStatusInUi(scopeKey)
        restoreLatestDraftForScope(scopeKey, force = true)
        supabaseSyncManager.startRealtimeSync(membership.merchantId)
    }

    fun dismissBusinessSelector() {
        _uiState.value = _uiState.value.copy(showBusinessSelector = false)
    }

    fun openBusinessSelector() {
        if (_uiState.value.memberships.size > 1) {
            _uiState.value = _uiState.value.copy(showBusinessSelector = true)
        }
    }

    fun registerStore(
        storeName: String,
        ownerName: String,
        mobileNumber: String,
        email: String = "",
        upiId: String,
        category: String,
        securityPin: String = "1234",
        shopAddress: String = "",
        gstNumber: String = "",
        password: String = ""
    ) {
        if (_uiState.value.isLoggingOut || logoutCleanupMutex.isLocked) return
        if (_uiState.value.platformAdminStatus.role == PlatformAdminRole.SUPER_ADMIN && _uiState.value.isAuthenticated) {
            _uiState.value = _uiState.value.copy(
                authError = "Dedicated SUPER_ADMIN એકાઉન્ટથી Merchant Registration કરી શકાતું નથી. અલગ Merchant Email નો ઉપયોગ કરો."
            )
            return
        }
        val cleanCat = category.trim().ifEmpty { ShopCategoryCatalog.defaultCategoryNames.first() }
        val cleanEmail = email.trim().lowercase()
        val cleanAddress = shopAddress.trim().toEnglishDigits()
        val cleanGst = gstNumber.trim().toEnglishDigits().uppercase(Locale.ENGLISH)
        val cleanPin = if (securityPin.length == 4 && securityPin.all { it.isDigit() }) securityPin else "1234"
        val isCustomPin = cleanPin != "1234"
        val activeLang = _uiState.value.merchantProfile.activeLanguage

        if (password.isNotBlank()) {
            pendingCredentialPassword = password
        }

        if (!authManager.isConfigured() || password.isBlank()) {
            // Offline / Robolectric direct store creation when Supabase isn't configured in test runner
            val merchantId = "MER-" + (1000..9999).random()
            val localUid = _uiState.value.authSession?.authUid?.takeIf { it.isNotBlank() }
                ?: "local-${SecurityUtils.sha256(cleanEmail).take(12)}"
            val localSession = _uiState.value.authSession ?: AuthSession(
                accessToken = "local-owner-token",
                authUid = localUid,
                email = cleanEmail,
                aal = "aal1"
            )
            val scopeKey = computeScopeKey(localUid, merchantId)
            repository.setActiveScope(scopeKey)

            val pinHash = SecurityUtils.hashMerchantPin(merchantId, cleanPin)
            val existingCustomCats = _uiState.value.customInventoryCategories
            val isStandardCat = ShopCategoryCatalog.defaultCategoryNames.any { it.equals(cleanCat, ignoreCase = true) }
            val updatedCustomCats = if (!isStandardCat && existingCustomCats.none { it.equals(cleanCat, ignoreCase = true) }) {
                (existingCustomCats + cleanCat).distinct().also { saveCustomCategoriesToPrefs(it) }
            } else existingCustomCats

            val updatedProfile = _uiState.value.merchantProfile.copy(
                storeName = storeName,
                ownerName = ownerName,
                mobileNumber = mobileNumber.toEnglishDigits(),
                email = cleanEmail,
                upiVpa = upiId,
                category = cleanCat,
                activePlan = "7-Day Free Trial",
                daysRemaining = 7,
                isTrialActive = true,
                isRegistered = true,
                status = "ACTIVE",
                shopAddress = cleanAddress,
                gstNumber = cleanGst,
                securityPinHash = pinHash,
                hasCustomSecurityPin = isCustomPin,
                customInventoryCategories = updatedCustomCats
            )
            val membership = MerchantMembership(
                merchantId = merchantId,
                role = MerchantRole.OWNER,
                isActive = true,
                storeName = storeName,
                ownerName = ownerName,
                mobileNumber = mobileNumber.toEnglishDigits(),
                email = cleanEmail,
                upiVpa = upiId,
                category = cleanCat,
                shopAddress = cleanAddress,
                gstNumber = cleanGst,
                activePlan = "7-Day Free Trial",
                daysRemaining = 7,
                isTrialActive = true,
                activeLanguage = activeLang,
                soundboxLanguage = updatedProfile.soundboxLanguage,
                soundboxEnabled = updatedProfile.soundboxEnabled
            )
            prefs.edit()
                .putBoolean("is_registered", true)
                .putString("merchant_id", merchantId)
                .putString("merchant_scope_key", scopeKey)
                .putString("active_role", MerchantRole.OWNER.name)
                .putString("store_name", storeName)
                .putString("owner_name", ownerName)
                .putString("mobile_number", mobileNumber.toEnglishDigits())
                .putString("merchant_email", cleanEmail)
                .putString("upi_vpa", upiId)
                .putString("category", cleanCat)
                .putString("shop_address", cleanAddress)
                .putString("gst_number", cleanGst)
                .putString("merchant_security_pin_hash", pinHash)
                .putBoolean("has_custom_security_pin", isCustomPin)
                .putString("active_plan", "7-Day Free Trial")
                .putInt("days_remaining", 7)
                .putBoolean("is_trial_active", true)
                .apply()

            syncMerchantToAdminList(updatedProfile, isNewRegistration = true, assignedId = merchantId)
            val st = currentStrings()
            val scopedDiscountRules = loadCategoryDiscountRulesForScope(scopeKey)
            val scopedCatalogItems = loadCustomCatalogItemsForScope(scopeKey)
            val scopedProductTaxMap = loadProductTaxMapForScope(scopeKey)
            val scopedStoreTaxConfig = loadStoreTaxConfigForScope(scopeKey)
            val scopedTxTaxRecords = loadTxTaxRecordsForScope(scopeKey)
            _uiState.value = _uiState.value.copy(
                authSession = localSession,
                isAuthenticated = true,
                authError = null,
                memberships = listOf(membership),
                activeMembership = membership,
                activeMerchantScopeKey = scopeKey,
                activeRole = MerchantRole.OWNER,
                effectivePermissions = RbacPolicy.allPermissions,
                merchantProfile = updatedProfile,
                hasCustomSecurityPin = isCustomPin,
                customInventoryCategories = updatedCustomCats,
                categoryDiscountRules = scopedDiscountRules,
                customCatalogItems = scopedCatalogItems,
                productTaxMap = scopedProductTaxMap,
                storeTaxConfig = scopedStoreTaxConfig,
                txTaxRecords = scopedTxTaxRecords,
                selectedInventoryCategory = "ALL",
                itemListSelectedCategory = "ALL",
                currentScreen = AppScreen.DASHBOARD,
                backStack = emptyList(),
                lastSuccessMessage = "${st.msgWelcomeReg} ($storeName • $cleanEmail)"
            )
            viewModelScope.launch {
                repository.seedCategoryProducts(cleanCat)
            }
            return
        }

        // Full Supabase Auth Signup + Email-Verification-Aware Workspace Bootstrap
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(authLoading = true, authError = null, authInfoMessage = null)
            val draft = PendingRegistrationData(
                email = cleanEmail,
                storeName = storeName.trim(),
                ownerName = ownerName.trim(),
                mobileNumber = mobileNumber.toEnglishDigits(),
                upiVpa = upiId.trim(),
                category = cleanCat,
                shopAddress = cleanAddress,
                gstNumber = cleanGst,
                securityPin = cleanPin,
                hasCustomPin = isCustomPin,
                activeLanguage = activeLang,
                idempotencyKey = UUID.randomUUID().toString(),
                status = RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION
            )

            val currentSession = _uiState.value.authSession
            val session: AuthSession = if (
                currentSession != null &&
                currentSession.isAuthenticated &&
                currentSession.email.equals(cleanEmail, ignoreCase = true)
            ) {
                currentSession
            } else {
                val signUpRes = authManager.signUp(cleanEmail, password, ownerName)
                if (signUpRes.isSuccess) {
                    when (val outcome = signUpRes.getOrThrow()) {
                        is SignUpOutcome.Authenticated -> outcome.session
                        is SignUpOutcome.PendingEmailVerification -> {
                            // Never persist password; securely persist shop details for auto-completion after login
                            pendingCredentialPassword = ""
                            pendingRegistrationStore.savePending(
                                draft.copy(
                                    email = outcome.email,
                                    pendingAuthUid = outcome.authUid,
                                    status = RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION
                                )
                            )
                            _uiState.value = _uiState.value.copy(
                                authLoading = false,
                                authError = null,
                                authInfoMessage = currentStrings().msgEmailVerificationPending,
                                registrationStatus = RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION,
                                pendingVerificationEmail = outcome.email
                            )
                            return@launch
                        }
                    }
                } else {
                    val signUpErr = signUpRes.exceptionOrNull()
                    if (signUpErr is EmailNotConfirmedException) {
                        pendingCredentialPassword = ""
                        pendingRegistrationStore.savePending(draft)
                        _uiState.value = _uiState.value.copy(
                            authLoading = false,
                            authError = null,
                            authInfoMessage = currentStrings().msgEmailVerificationPending,
                            registrationStatus = RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION,
                            pendingVerificationEmail = cleanEmail
                        )
                        return@launch
                    }

                    val signInFallback = authManager.signInWithPassword(cleanEmail, password)
                    if (signInFallback.isFailure) {
                        val fallbackErr = signInFallback.exceptionOrNull()
                        if (fallbackErr is EmailNotConfirmedException) {
                            pendingCredentialPassword = ""
                            pendingRegistrationStore.savePending(draft)
                            _uiState.value = _uiState.value.copy(
                                authLoading = false,
                                authError = null,
                                authInfoMessage = currentStrings().msgEmailVerificationPending,
                                registrationStatus = RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION,
                                pendingVerificationEmail = cleanEmail
                            )
                        } else {
                            _uiState.value = _uiState.value.copy(
                                authLoading = false,
                                authError = signUpErr?.message ?: "Registration failed"
                            )
                        }
                        return@launch
                    }
                    signInFallback.getOrThrow()
                }
            }

            val existingLiveMemberships = supabaseSyncManager.resolveMyMemberships(session.authUid).getOrNull().orEmpty()
            if (existingLiveMemberships.isNotEmpty()) {
                pendingRegistrationStore.markCompleted()
                shouldOfferMpinAfterSelection = true
                _uiState.value = _uiState.value.copy(
                    authSession = session,
                    isAuthenticated = true,
                    authLoading = false,
                    authError = null,
                    memberships = existingLiveMemberships,
                    registrationStatus = RegistrationFlowStatus.COMPLETED,
                    pendingVerificationEmail = ""
                )
                val targetExisting = existingLiveMemberships.firstOrNull {
                    it.storeName.equals(draft.storeName, ignoreCase = true) &&
                        it.upiVpa.equals(draft.upiVpa, ignoreCase = true)
                } ?: existingLiveMemberships.firstOrNull { it.role == MerchantRole.OWNER }
                    ?: existingLiveMemberships.first()
                selectMembership(targetExisting, navigateToDashboard = true)
                _uiState.value = _uiState.value.copy(
                    lastSuccessMessage = "${currentStrings().msgExistingWorkspaceLoaded} (${targetExisting.storeName})"
                )
                return@launch
            }

            pendingRegistrationStore.savePending(
                draft.copy(pendingAuthUid = session.authUid)
            )
            completePendingRegistrationIfPresent(session, existingLiveMemberships)
        }
    }

    private suspend fun completePendingRegistrationIfPresent(
        session: AuthSession,
        existingMemberships: List<MerchantMembership>
    ): MerchantMembership? = registrationCompletionMutex.withLock {
        if (!session.isAuthenticated) return@withLock null
        val pending = pendingRegistrationStore.loadPending() ?: return@withLock null
        if (!pendingRegistrationStore.matchesUser(session.email, session.authUid)) return@withLock null

        _uiState.value = _uiState.value.copy(
            authSession = session,
            isAuthenticated = true,
            authLoading = true,
            authError = null
        )

        // Always verify against live Supabase memberships before creating to prevent duplicate workspaces
        val liveMemberships = if (existingMemberships.isNotEmpty()) {
            existingMemberships
        } else {
            supabaseSyncManager.resolveMyMemberships(session.authUid).getOrNull().orEmpty()
        }

        val alreadyCreated = liveMemberships.firstOrNull {
            it.storeName.equals(pending.storeName, ignoreCase = true) &&
                it.upiVpa.equals(pending.upiVpa, ignoreCase = true)
        } ?: liveMemberships.firstOrNull { it.role == MerchantRole.OWNER }
            ?: liveMemberships.firstOrNull()

        val membership: MerchantMembership = if (alreadyCreated != null) {
            alreadyCreated
        } else {
            val provisionalHash = SecurityUtils.hashMerchantPin(session.authUid, pending.securityPin)
            val wsRes = supabaseSyncManager.registerMerchantWorkspace(
                storeName = pending.storeName,
                ownerName = pending.ownerName,
                mobileNumber = pending.mobileNumber,
                upiVpa = pending.upiVpa,
                category = pending.category,
                shopAddress = pending.shopAddress,
                gstNumber = pending.gstNumber,
                pinHash = provisionalHash,
                hasCustomPin = pending.hasCustomPin,
                activeLanguage = pending.activeLanguage,
                idempotencyKey = pending.idempotencyKey
            )
            if (wsRes.isFailure) {
                _uiState.value = _uiState.value.copy(
                    authLoading = false,
                    authError = wsRes.exceptionOrNull()?.message ?: "Workspace registration failed"
                )
                return@withLock null
            }
            wsRes.getOrThrow()
        }

        val finalHash = SecurityUtils.hashMerchantPin(membership.merchantId, pending.securityPin)
        prefs.edit()
            .putString("merchant_security_pin_hash", finalHash)
            .putBoolean("has_custom_security_pin", pending.hasCustomPin)
            .apply()

        pendingRegistrationStore.markCompleted()

        shouldOfferMpinAfterSelection = true
        _uiState.value = _uiState.value.copy(
            authLoading = false,
            authError = null,
            authInfoMessage = null,
            registrationStatus = RegistrationFlowStatus.COMPLETED,
            pendingVerificationEmail = "",
            memberships = (liveMemberships + membership).distinctBy { it.merchantId },
            hasCustomSecurityPin = pending.hasCustomPin
        )
        selectMembership(membership, navigateToDashboard = true)

        if (alreadyCreated == null) {
            val seeded = repository.seedCategoryProducts(pending.category)
            for (p in seeded) {
                supabaseSyncManager.pushProductToCloud(membership.merchantId, p)
            }
        }
        val st = currentStrings()
        _uiState.value = _uiState.value.copy(
            lastSuccessMessage = if (alreadyCreated != null) {
                "${st.msgExistingWorkspaceLoaded} (${membership.storeName})"
            } else {
                "${st.msgWelcomeReg} (${pending.storeName} • ${session.email.ifBlank { pending.email }})"
            }
        )
        membership
    }

    fun openLogoutDialog() {
        if (_uiState.value.isLoggingOut || logoutCleanupMutex.isLocked) return
        val activeScope = _uiState.value.activeMerchantScopeKey
            .takeIf { it.isNotBlank() && it != DEFAULT_SCOPE_KEY }
            ?: repository.currentScopeKey()
        viewModelScope.launch {
            val status = runCatching {
                repository.getScopeSyncStatus(activeScope)
            }.getOrNull()
            _uiState.value = _uiState.value.copy(
                isLogoutDialogOpen = true,
                unsyncedTransactionsCount = status?.unsyncedTransactionsCount ?: 0,
                pendingQueueCount = status?.pendingQueueCount ?: 0,
                pendingSyncCount = status?.distinctPendingCount ?: 0,
                pendingSyncCountForLogout = status?.distinctPendingCount ?: 0
            )
        }
    }

    fun dismissLogoutDialog() {
        _uiState.value = _uiState.value.copy(isLogoutDialogOpen = false)
    }

    fun logout(clearQuickUnlock: Boolean = false) {
        if (_uiState.value.isLoggingOut || logoutCleanupMutex.isLocked) return

        // 1. Capture old Merchant ID, Scope Key & session BEFORE modifying state
        val preLogoutState = _uiState.value
        val inFlightSaveJob = activeDraftSaveJob
        val capturedSession = preLogoutState.authSession
        val capturedToken = capturedSession?.accessToken.orEmpty()
        val capturedProfile = preLogoutState.merchantProfile
        val capturedMerchantId = cloudMerchantId()
        val capturedScopeKey = preLogoutState.activeMerchantScopeKey
            .trim()
            .takeIf { it.isNotBlank() && it != DEFAULT_SCOPE_KEY }
            ?: repository.currentScopeKey().takeIf { it.isNotBlank() && it != DEFAULT_SCOPE_KEY }
            ?: if (capturedSession != null && capturedSession.authUid.isNotBlank() && capturedMerchantId.isNotBlank()) {
                computeScopeKey(capturedSession.authUid, capturedMerchantId)
            } else {
                DEFAULT_SCOPE_KEY
            }

        // 2. Block further draft edits & mark logout cleanup in progress WITHOUT clearing quick-unlock, session, or activating Login Screen yet
        _uiState.value = _uiState.value.copy(
            isLogoutDialogOpen = false,
            isLoggingOut = true,
            authLoading = true
        )

        viewModelScope.launch {
            logoutCleanupMutex.withLock {
                // Wait for any in-flight payment/draft conversion to finish clearing cart & draft UUID before checking unsaved composer state
                draftConversionMutex.withLock { }
                // P0-1 & P0-3: Strictly await any in-flight draft auto-save & flush unsaved composer changes BEFORE clearing scope; abort logout if save fails
                runCatching { inFlightSaveJob?.join() }
                runCatching { activeDraftSaveJob?.join() }

                val postConversionState = _uiState.value
                val hasMeaningfulComposer = postConversionState.cartItems.isNotEmpty() ||
                    postConversionState.pendingBillCustomerName.isNotBlank() ||
                    postConversionState.pendingBillNotes.isNotBlank() ||
                    postConversionState.draftDiscountAmount > 0.0 ||
                    postConversionState.draftSaveStatus == "FAILED" ||
                    postConversionState.activeDraftId != null ||
                    postConversionState.hasPendingBill
                val capturedComposerDraft = if (hasMeaningfulComposer &&
                    capturedScopeKey != DEFAULT_SCOPE_KEY &&
                    capturedScopeKey.contains("::")
                ) {
                    TransactionDraftEntity(
                        id = postConversionState.activeDraftId ?: 0L,
                        draftUuid = postConversionState.activeDraftUuid,
                        merchantScopeKey = capturedScopeKey,
                        cartJson = DraftCartCodec.encodeCart(postConversionState.cartItems),
                        customerName = postConversionState.pendingBillCustomerName.trim(),
                        notes = postConversionState.pendingBillNotes.trim(),
                        quickCollectAmount = postConversionState.quickCollectAmount,
                        quickCollectInputText = postConversionState.quickCollectInputText,
                        discountAmount = postConversionState.draftDiscountAmount.coerceAtLeast(0.0),
                        paymentMode = postConversionState.selectedPaymentMode.ifBlank { "UPI" },
                        transactionType = if (postConversionState.selectedPaymentMode == "ઉધાર") "UDHAR" else "SELL",
                        status = "DRAFT",
                        revision = draftSequenceCounter.incrementAndGet()
                    )
                } else null

                if (capturedComposerDraft != null) {
                    var draftFlushFailureMessage: String? = null
                    draftPersistenceMutex.withLock {
                        val flushRes = try {
                            repository.saveOrUpdateDraftResult(capturedComposerDraft, scopeKey = capturedScopeKey)
                        } catch (t: Throwable) {
                            Result.failure(t)
                        }
                        if (flushRes.isFailure) {
                            val safeErr = SecurityUtils.redactForLog(
                                flushRes.exceptionOrNull()?.message ?: currentStrings().pendingDraftSaveFailed
                            )
                            draftFlushFailureMessage = safeErr
                            recordDraftAuditEvent(
                                action = com.MyPay.pos.data.model.DraftAuditActions.DRAFT_SAVE_FAILED,
                                status = "FAILURE",
                                targetId = capturedComposerDraft.draftUuid,
                                scopeKey = capturedScopeKey,
                                detail = safeErr
                            )
                        } else {
                            val flushedDraft = flushRes.getOrNull()
                            if (flushedDraft != null && _uiState.value.activeDraftUuid == flushedDraft.draftUuid) {
                                _uiState.value = _uiState.value.copy(
                                    activeDraftId = flushedDraft.id,
                                    draftSaveStatus = "SAVED",
                                    draftSaveError = null
                                )
                            }
                        }
                    }
                    if (draftFlushFailureMessage != null) {
                        _uiState.value = _uiState.value.copy(
                            isLoggingOut = false,
                            authLoading = false,
                            draftSaveStatus = "FAILED",
                            draftSaveError = draftFlushFailureMessage,
                            lastSuccessMessage = "⚠️ ${currentStrings().msgLogoutBlockedDraftSaveFailed}"
                        )
                        return@withLock
                    }
                }

                val preserveQuickUnlock = if (clearQuickUnlock) {
                    quickUnlockManager.clearEnrollment()
                    false
                } else if (capturedSession != null) {
                    val hasEnrollment = quickUnlockManager.hasEnrollmentFor(
                        capturedSession.authUid,
                        capturedSession.email.ifBlank { capturedProfile.email }
                    )
                    if (hasEnrollment) {
                        quickUnlockManager.updateSessionCredentials(
                            authUid = capturedSession.authUid,
                            email = capturedSession.email.ifBlank { capturedProfile.email },
                            refreshToken = capturedSession.refreshToken,
                            merchantId = capturedMerchantId,
                            storeName = capturedProfile.storeName,
                            password = pendingCredentialPassword.takeIf { it.isNotBlank() }
                        )
                    }
                    hasEnrollment
                } else {
                    false
                }
                pendingCredentialPassword = ""
                shouldOfferMpinAfterSelection = false
                isHandlingAuthDeepLink = false
                deepLinkHandled = false

                supabaseSyncManager.stopRealtimeSync()
                if (preserveQuickUnlock) {
                    // Keep Supabase refresh token valid in encrypted vault so MPIN/Biometric can re-authenticate
                    authManager.clearSession()
                } else {
                    authManager.signOut(capturedToken)
                }

                prefs.edit()
                    .remove("is_registered")
                    .remove("merchant_id")
                    .remove("merchant_scope_key")
                    .remove("active_role")
                    .remove("store_name")
                    .remove("owner_name")
                    .remove("mobile_number")
                    .remove("merchant_email")
                    .remove("upi_vpa")
                    .remove("category")
                    .remove("shop_address")
                    .remove("gst_number")
                    .remove("merchant_security_pin_hash")
                    .remove("has_custom_security_pin")
                    .remove("active_plan")
                    .remove("days_remaining")
                    .remove("is_trial_active")
                    .apply()

                // 3. Clean synced cache using ONLY capturedScopeKey; preserve unsynced transactions (isSynced=false), offline_sync_queue & drafts
                val syncStatusBeforeLogoutClear = if (capturedScopeKey.isNotBlank() && capturedScopeKey != DEFAULT_SCOPE_KEY) {
                    repository.getScopeSyncStatus(capturedScopeKey)
                } else null
                if (syncStatusBeforeLogoutClear?.allSynced == true) {
                    prefs.edit()
                        .remove(shopCatalogPrefKey(capturedScopeKey))
                        .remove(productTaxPrefKey(capturedScopeKey))
                        .remove(storeTaxConfigPrefKey(capturedScopeKey))
                        .remove(txTaxRecordsPrefKey(capturedScopeKey))
                        .apply()
                }
                repository.clearAllSensitiveDataOnLogout(capturedScopeKey)
                supabaseSyncManager.resetSyncStatusOnLogout()
                totpController.resetSessionState()
                superAdminAuthController.reset()

                // 4. Activate Login Screen ONLY AFTER cleanup completes
                _uiState.value = PosUiState(
                    currentScreen = AppScreen.AUTH_REGISTRATION,
                    backStack = emptyList(),
                    merchantProfile = MerchantProfile(
                        activeLanguage = capturedProfile.activeLanguage,
                        soundboxLanguage = capturedProfile.soundboxLanguage,
                        isRegistered = false
                    ),
                    isAuthenticated = false,
                    isLoggingOut = false,
                    authLoading = false,
                    authSession = null,
                    memberships = emptyList(),
                    activeMembership = null,
                    activeMerchantScopeKey = "",
                    activeRole = MerchantRole.STAFF,
                    effectivePermissions = emptySet(),
                    isAdminLoggedIn = false,
                    platformAdminStatus = PlatformAdminStatus(),
                    quickUnlockState = quickUnlockManager.getState(),
                    isLogoutDialogOpen = false,
                    unsyncedTransactionsCount = 0,
                    pendingQueueCount = 0,
                    pendingSyncCount = 0,
                    pendingSyncCountForLogout = 0,
                    lastSuccessMessage = currentStrings().msgLoggedOut
                )
            }
        }
    }

    // ==================== PERMANENT ACCOUNT DELETION (GOOGLE PLAY COMPLIANCE) ====================
    private fun isDeviceOnline(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val activeNetwork = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
            } else {
                @Suppress("DEPRECATION")
                cm.activeNetworkInfo?.isConnected == true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun clearDeleteAccountError() {
        if (_uiState.value.deleteAccountError != null) {
            _uiState.value = _uiState.value.copy(deleteAccountError = null)
        }
    }

    fun deleteCurrentUserAccount(
        password: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val strings = currentStrings()
        val snapshot = _uiState.value

        if (snapshot.isDeletingAccount || snapshot.isLoggingOut) return

        // Never allow deleting a Super Admin account from the merchant app UI
        if (snapshot.platformAdminStatus.role == PlatformAdminRole.SUPER_ADMIN || snapshot.isAdminLoggedIn) {
            val msg = strings.deleteAccountSuperAdminBlockedErr
            _uiState.value = _uiState.value.copy(deleteAccountError = msg)
            onResult?.invoke(false, msg)
            return
        }

        // Strict active internet connectivity check (never fake deletion offline or erase unsynced data)
        if (!networkOnlineChecker()) {
            val msg = strings.deleteAccountOfflineErr
            _uiState.value = _uiState.value.copy(deleteAccountError = msg)
            onResult?.invoke(false, msg)
            return
        }

        val cleanPassword = password.trim()
        if (cleanPassword.isBlank()) {
            val msg = strings.deleteAccountPasswordRequiredErr
            _uiState.value = _uiState.value.copy(deleteAccountError = msg)
            onResult?.invoke(false, msg)
            return
        }

        val currentEmail = snapshot.authSession?.email.orEmpty()
            .ifBlank { snapshot.merchantProfile.email }
            .trim()
            .lowercase()
        if (currentEmail.isBlank() || !currentEmail.contains("@")) {
            val msg = strings.authErrEmail
            _uiState.value = _uiState.value.copy(deleteAccountError = msg)
            onResult?.invoke(false, msg)
            return
        }

        viewModelScope.launch {
            logoutCleanupMutex.withLock {
                val liveState = _uiState.value
                val capturedScopeKey = liveState.activeMerchantScopeKey
                    .ifBlank { repository.activeScopeKey.value }
                    .trim()
                val capturedProfile = liveState.merchantProfile

                _uiState.value = liveState.copy(
                    isDeletingAccount = true,
                    deleteAccountError = null
                )

                // Re-authenticate with password + invoke delete_user_account Edge Function
                val deleteRes = authManager.deleteCurrentUserAccount(
                    email = currentEmail,
                    password = cleanPassword
                )

                if (deleteRes.isFailure) {
                    val rawErr = deleteRes.exceptionOrNull()?.message.orEmpty()
                    val safeErr = SecurityUtils.redactForLog(
                        rawErr.ifBlank { "Unable to delete account right now. Please try again." }
                    )
                    _uiState.value = _uiState.value.copy(
                        isDeletingAccount = false,
                        deleteAccountError = safeErr
                    )
                    onResult?.invoke(false, safeErr)
                    return@withLock
                }

                // Server confirmed permanent deletion -> atomically wipe ALL local device data & credentials
                pendingCredentialPassword = ""
                shouldOfferMpinAfterSelection = false
                isHandlingAuthDeepLink = false
                deepLinkHandled = false
                pendingMerchantRecoverySession = null

                supabaseSyncManager.stopRealtimeSync()
                repository.clearAllDataOnAccountDeletion(capturedScopeKey)
                authManager.clearSession()
                quickUnlockManager.clearEnrollment()
                pendingRegistrationStore.clear()

                prefs.edit()
                    .remove("is_registered")
                    .remove("merchant_id")
                    .remove("merchant_scope_key")
                    .remove("active_role")
                    .remove("store_name")
                    .remove("owner_name")
                    .remove("mobile_number")
                    .remove("merchant_email")
                    .remove("upi_vpa")
                    .remove("category")
                    .remove("shop_address")
                    .remove("gst_number")
                    .remove("merchant_security_pin_hash")
                    .remove("has_custom_security_pin")
                    .remove("active_plan")
                    .remove("days_remaining")
                    .remove("is_trial_active")
                    .apply {
                        if (capturedScopeKey.isNotBlank() && capturedScopeKey != DEFAULT_SCOPE_KEY) {
                            remove(shopCatalogPrefKey(capturedScopeKey))
                            remove(productTaxPrefKey(capturedScopeKey))
                            remove(storeTaxConfigPrefKey(capturedScopeKey))
                            remove(txTaxRecordsPrefKey(capturedScopeKey))
                        }
                    }
                    .commit()

                supabaseSyncManager.resetSyncStatusOnLogout()
                totpController.resetSessionState()
                superAdminAuthController.reset()

                val successMsg = currentStrings().deleteAccountSuccessMsg
                _uiState.value = PosUiState(
                    currentScreen = AppScreen.AUTH_REGISTRATION,
                    backStack = emptyList(),
                    merchantProfile = MerchantProfile(
                        activeLanguage = capturedProfile.activeLanguage,
                        soundboxLanguage = capturedProfile.soundboxLanguage,
                        isRegistered = false
                    ),
                    isAuthenticated = false,
                    isDeletingAccount = false,
                    deleteAccountError = null,
                    isLoggingOut = false,
                    authLoading = false,
                    authSession = null,
                    authInfoMessage = successMsg,
                    memberships = emptyList(),
                    activeMembership = null,
                    activeMerchantScopeKey = "",
                    activeRole = MerchantRole.STAFF,
                    effectivePermissions = emptySet(),
                    isAdminLoggedIn = false,
                    platformAdminStatus = PlatformAdminStatus(),
                    quickUnlockState = quickUnlockManager.getState(),
                    isLogoutDialogOpen = false,
                    unsyncedTransactionsCount = 0,
                    pendingQueueCount = 0,
                    pendingSyncCount = 0,
                    pendingSyncCountForLogout = 0,
                    lastSuccessMessage = successMsg
                )
                onResult?.invoke(true, successMsg)
            }
        }
    }

    // ==================== QUICK UNLOCK: 4-DIGIT LOGIN MPIN & FINGERPRINT BIOMETRIC ====================
    fun dismissMpinSetupDialog() {
        _uiState.value = _uiState.value.copy(showMpinSetupDialog = false)
    }

    fun setChangeLoginMpinDialogOpen(open: Boolean) {
        _uiState.value = _uiState.value.copy(isChangeLoginMpinDialogOpen = open)
    }

    fun enrollLoginMpin(
        pin: String,
        confirmPin: String,
        enableBiometric: Boolean
    ): Pair<Boolean, String> {
        val st = currentStrings()
        val cleanPin = pin.toEnglishDigits().trim()
        val cleanConfirm = confirmPin.toEnglishDigits().trim()
        if (cleanPin.length != 4 || !cleanPin.all { it in '0'..'9' }) {
            return false to st.msgMpinInvalid
        }
        if (cleanPin != cleanConfirm) {
            return false to st.msgMpinMismatch
        }
        val session = _uiState.value.authSession
        val profile = _uiState.value.merchantProfile
        val mId = cloudMerchantId()
        val ok = quickUnlockManager.enrollMpin(
            authUid = session?.authUid?.takeIf { it.isNotBlank() } ?: "local",
            email = session?.email?.ifBlank { profile.email } ?: profile.email,
            password = pendingCredentialPassword,
            refreshToken = session?.refreshToken.orEmpty(),
            merchantId = mId,
            storeName = profile.storeName,
            pin = cleanPin,
            enableBiometric = enableBiometric
        )
        if (!ok) {
            return false to st.msgMpinInvalid
        }
        _uiState.value = _uiState.value.copy(
            quickUnlockState = quickUnlockManager.getState(),
            showMpinSetupDialog = false,
            isChangeLoginMpinDialogOpen = false,
            lastSuccessMessage = "🔐 ${st.msgMpinSaved}"
        )
        return true to st.msgMpinSaved
    }

    fun setBiometricLoginEnabled(enabled: Boolean): Pair<Boolean, String> {
        val st = currentStrings()
        val session = _uiState.value.authSession
        if (enabled && session == null && !quickUnlockManager.getState().hasAnyQuickUnlock) {
            return false to st.msgBiometricNotEnrolled
        }
        val profile = _uiState.value.merchantProfile
        val updatedState = if (session != null) {
            quickUnlockManager.saveBiometricEnrollment(
                authUid = session.authUid,
                email = session.email.ifBlank { profile.email },
                password = pendingCredentialPassword,
                refreshToken = session.refreshToken,
                merchantId = cloudMerchantId(),
                storeName = profile.storeName,
                enabled = enabled
            )
        } else {
            quickUnlockManager.setBiometricEnabled(enabled)
        }
        val msg = if (enabled) st.msgBiometricEnabled else st.msgBiometricDisabled
        _uiState.value = _uiState.value.copy(
            quickUnlockState = updatedState,
            lastSuccessMessage = "🛡️ $msg"
        )
        return true to msg
    }

    fun loginWithMpin(rawPin: String) {
        if (_uiState.value.isLoggingOut || logoutCleanupMutex.isLocked) return
        val st = currentStrings()
        val cleanPin = rawPin.toEnglishDigits().trim()
        if (cleanPin.length != 4 || !cleanPin.all { it in '0'..'9' }) {
            _uiState.value = _uiState.value.copy(authError = st.msgMpinInvalid)
            return
        }
        when (val result = quickUnlockManager.verifyMpin(cleanPin)) {
            is QuickUnlockVerificationResult.NotConfigured -> {
                _uiState.value = _uiState.value.copy(
                    quickUnlockState = quickUnlockManager.getState(),
                    authError = st.msgBiometricNotEnrolled
                )
            }
            is QuickUnlockVerificationResult.LockedOut -> {
                _uiState.value = _uiState.value.copy(
                    quickUnlockState = quickUnlockManager.getState(),
                    authError = "${st.msgMpinLockedOut} ${result.remainingSeconds}s"
                )
            }
            is QuickUnlockVerificationResult.InvalidPin -> {
                _uiState.value = _uiState.value.copy(
                    quickUnlockState = quickUnlockManager.getState(),
                    authError = "${st.msgMpinWrongAttempts} ${result.attemptsRemaining}"
                )
            }
            is QuickUnlockVerificationResult.Success -> {
                _uiState.value = _uiState.value.copy(
                    quickUnlockState = quickUnlockManager.getState(),
                    authError = null
                )
                restoreSessionFromQuickUnlock(result.credentials)
            }
        }
    }

    fun loginWithBiometricSucceeded() {
        if (_uiState.value.isLoggingOut || logoutCleanupMutex.isLocked) return
        val st = currentStrings()
        val creds = quickUnlockManager.unlockWithBiometric()
        if (creds == null) {
            _uiState.value = _uiState.value.copy(authError = st.msgBiometricNotEnrolled)
            return
        }
        _uiState.value = _uiState.value.copy(
            quickUnlockState = quickUnlockManager.getState(),
            authError = null
        )
        restoreSessionFromQuickUnlock(creds)
    }

    fun onQuickUnlockBiometricError(message: String) {
        val st = currentStrings()
        _uiState.value = _uiState.value.copy(
            authError = message.ifBlank { st.msgBiometricFailed }
        )
    }

    private fun restoreSessionFromQuickUnlock(creds: QuickUnlockCredentials) {
        if (creds.password.isNotBlank()) {
            pendingCredentialPassword = creds.password
        }
        if (!authManager.isConfigured()) {
            val localUid = creds.authUid.ifBlank {
                "local-${SecurityUtils.sha256(creds.email.ifBlank { "local" }).take(12)}"
            }
            val localSession = AuthSession(
                accessToken = "local-quick-token",
                authUid = localUid,
                email = creds.email,
                aal = "aal1"
            )
            val fallbackMid = creds.merchantId.ifBlank { "MER-LOCAL" }
            val fallbackMembership = MerchantMembership(
                merchantId = fallbackMid,
                role = MerchantRole.OWNER,
                isActive = true,
                storeName = creds.storeName.ifBlank { _uiState.value.merchantProfile.storeName },
                email = creds.email,
                ownerAuthUserId = localUid
            )
            _uiState.value = _uiState.value.copy(
                authSession = localSession,
                isAuthenticated = true,
                authError = null,
                memberships = listOf(fallbackMembership)
            )
            selectMembership(fallbackMembership, navigateToDashboard = true)
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(authLoading = true, authError = null, authInfoMessage = null)
            var session = if (creds.refreshToken.isNotBlank()) {
                authManager.refreshSession(creds.refreshToken).getOrNull()
            } else null

            if (session == null && creds.email.isNotBlank() && creds.password.isNotBlank()) {
                session = authManager.signInWithPassword(creds.email, creds.password).getOrNull()
            }

            if (session == null || !session.isAuthenticated) {
                _uiState.value = _uiState.value.copy(
                    authLoading = false,
                    authError = "Session expired or network unavailable. Please sign in with Email & Password."
                )
                return@launch
            }

            quickUnlockManager.updateSessionCredentials(
                authUid = session.authUid,
                email = session.email.ifBlank { creds.email },
                refreshToken = session.refreshToken,
                merchantId = creds.merchantId,
                storeName = creds.storeName
            )
            _uiState.value = _uiState.value.copy(
                quickUnlockState = quickUnlockManager.getState()
            )

            // Use the exact unified workspace resolution & membership verification logic as Email/Password login
            loadAndSelectWorkspaceForSession(
                rawSession = session,
                fallbackEmail = creds.email,
                preferredMerchantId = creds.merchantId,
                allowPendingCompletion = true,
                fromSplash = false
            )
        }
    }

    private fun handleSessionExpired(reason: String) {
        supabaseSyncManager.stopRealtimeSync()
        authManager.clearSession()
        totpController.resetSessionState()
        superAdminAuthController.reset()
        _uiState.value = _uiState.value.copy(
            isAuthenticated = false,
            authSession = null,
            isAdminLoggedIn = false,
            platformAdminStatus = PlatformAdminStatus(),
            isAdminPinDialogOpen = false,
            isMfaVerifyLoading = false,
            mfaVerifyError = null,
            adminPinInput = "",
            currentScreen = AppScreen.AUTH_REGISTRATION,
            backStack = emptyList(),
            authError = reason,
            lastSuccessMessage = "🔒 $reason"
        )
    }

    internal fun triggerSessionExpiredForTest(reason: String) {
        handleSessionExpired(reason)
    }

    fun navigateTo(screen: AppScreen) {
        if (screen != AppScreen.SPLASH &&
            screen != AppScreen.AUTH_REGISTRATION &&
            screen != AppScreen.SUPER_ADMIN_AUTH &&
            !_uiState.value.isAuthenticated
        ) {
            _uiState.value = _uiState.value.copy(
                currentScreen = AppScreen.AUTH_REGISTRATION,
                backStack = emptyList(),
                authError = currentStrings().authSignInRequired
            )
            return
        }
        if (screen == AppScreen.SUPER_ADMIN) {
            val status = _uiState.value.platformAdminStatus
            val session = _uiState.value.authSession
            if (!status.isPlatformAdmin || !isEligibleAdminConsoleRole(status.role)) {
                _uiState.value = _uiState.value.copy(
                    isAdminLoggedIn = false,
                    isAdminPinDialogOpen = true,
                    mfaVerifyError = currentStrings().msgAdminNotAuthorized,
                    lastSuccessMessage = "⛔ SUPER_ADMIN or ADMIN role required"
                )
                return
            }
            val isVerifiedAdmin = superAdminAuthController.uiState.value.canAccessDashboard ||
                _uiState.value.isAdminLoggedIn ||
                (status.isAal2 && session?.isAal2 == true)
            if (!isVerifiedAdmin) {
                _uiState.value = _uiState.value.copy(
                    isAdminLoggedIn = false,
                    currentScreen = AppScreen.SUPER_ADMIN_AUTH,
                    mfaVerifyError = "Super Admin Dashboard ખોલવા માટે 6-અંકનો Email OTP ચકાસો."
                )
                return
            }
        }
        val targetScreen = if (screen == AppScreen.HOME) AppScreen.DASHBOARD else screen
        val current = _uiState.value.currentScreen
        if (current == targetScreen) return
        if (targetScreen == AppScreen.SPLASH || targetScreen == AppScreen.AUTH_REGISTRATION) {
            _uiState.value = _uiState.value.copy(
                previousScreen = current,
                currentScreen = targetScreen,
                backStack = emptyList()
            )
            return
        }
        val updatedStack = if (current != AppScreen.SPLASH &&
            current != AppScreen.AUTH_REGISTRATION &&
            _uiState.value.backStack.lastOrNull() != current
        ) {
            _uiState.value.backStack + current
        } else {
            _uiState.value.backStack
        }
        _uiState.value = _uiState.value.copy(
            previousScreen = current,
            currentScreen = targetScreen,
            backStack = updatedStack
        )
    }

    fun navigateBack() {
        val current = _uiState.value.currentScreen
        val stack = _uiState.value.backStack
        if (stack.isNotEmpty()) {
            val target = stack.last()
            val remaining = stack.dropLast(1)
            _uiState.value = _uiState.value.copy(
                previousScreen = remaining.lastOrNull() ?: AppScreen.DASHBOARD,
                currentScreen = target,
                backStack = remaining
            )
            return
        }
        val fallback = when (current) {
            AppScreen.CUSTOMER_QR -> AppScreen.DASHBOARD
            AppScreen.SUPER_ADMIN -> AppScreen.SETTINGS
            AppScreen.SPLASH, AppScreen.AUTH_REGISTRATION, AppScreen.DASHBOARD -> return
            else -> AppScreen.DASHBOARD
        }
        _uiState.value = _uiState.value.copy(
            previousScreen = current,
            currentScreen = fallback,
            backStack = emptyList()
        )
    }

    // ==================== SOUNDBOX (PAYMENT-ONLY) ====================
    fun toggleSoundbox() {
        val current = _uiState.value.merchantProfile.soundboxEnabled
        val updated = !current
        prefs.edit().putBoolean("soundbox_enabled", updated).apply()
        val updatedProfile = _uiState.value.merchantProfile.copy(soundboxEnabled = updated)
        _uiState.value = _uiState.value.copy(merchantProfile = updatedProfile)
        supabaseSyncManager.pushMerchantProfileSafeToCloud(cloudMerchantId(), updatedProfile)
    }

    fun testSoundbox() {
        // Soundbox is strictly reserved for real payment confirmations (no non-payment test chime).
    }

    // ==================== PERSISTENT TRANSACTION DRAFT ENGINE ====================
    private fun recordDraftAuditEvent(
        action: String,
        status: String,
        targetId: String,
        scopeKey: String,
        detail: String
    ) {
        val uid = scopeKey.substringBefore("::", _uiState.value.authSession?.authUid.orEmpty())
        val mId = scopeKey.substringAfter("::", "")
        val safeTarget = SecurityUtils.redactForLog(targetId)
        val entry = AuditLogEntry(
            id = UUID.randomUUID().toString(),
            actorAuthUid = uid,
            actorRole = _uiState.value.activeRole.name,
            action = action,
            targetTable = "transaction_drafts",
            targetId = safeTarget,
            merchantId = mId,
            status = status,
            createdAt = System.currentTimeMillis()
        )
        _uiState.value = _uiState.value.copy(
            auditLogs = (listOf(entry) + _uiState.value.auditLogs).take(100)
        )
        runCatching {
            val safeDetail = SecurityUtils.redactForLog(detail)
            android.util.Log.i("MyPayDraftAudit", "[$action][$status] merchant=$mId target=$safeTarget detail=$safeDetail")
        }
    }

    private fun effectiveDraftScopeKey(): String {
        return _uiState.value.activeMerchantScopeKey
            .trim()
            .takeIf { it.isNotBlank() && it != DEFAULT_SCOPE_KEY && it.contains("::") }
            ?: repository.currentScopeKey().takeIf { it.isNotBlank() && it != DEFAULT_SCOPE_KEY && it.contains("::") }
            ?: ""
    }

    private fun persistCurrentDraftAsync(transactionType: String = "SELL") {
        val state = _uiState.value
        if (!state.isAuthenticated || state.isLoggingOut) return
        val scope = effectiveDraftScopeKey()
        if (scope.isBlank()) return

        val sequence = draftSequenceCounter.incrementAndGet()
        val snapshotCart = state.cartItems
        val snapshotCustomer = state.pendingBillCustomerName
        val snapshotPhone = state.pendingBillCustomerPhone.trim()
        val snapshotPartyId = state.pendingBillPartyId
        val snapshotPartyType = state.pendingBillPartyType.trim().ifBlank { if (snapshotPartyId != null) "CUSTOMER" else "" }
        val snapshotNotes = state.pendingBillNotes
        val snapshotQuickAmt = state.quickCollectAmount
        val snapshotQuickText = state.quickCollectInputText
        val snapshotDiscountAmt = state.draftDiscountAmount.coerceAtLeast(0.0)
        val snapshotMode = state.selectedPaymentMode
        val snapshotDraftId = state.activeDraftId
        val snapshotDraftUuid = state.activeDraftUuid

        val hasMeaningful = snapshotCart.isNotEmpty() ||
            snapshotCustomer.isNotBlank() ||
            snapshotPhone.isNotBlank() ||
            snapshotNotes.isNotBlank() ||
            snapshotDiscountAmt > 0.0 ||
            snapshotQuickAmt > 0.0 ||
            snapshotDraftId != null
        if (!hasMeaningful) return

        _uiState.value = _uiState.value.copy(
            draftSaveStatus = "SAVING",
            draftSaveError = null
        )

        activeDraftSaveJob = viewModelScope.launch {
            draftPersistenceMutex.withLock {
                if (_uiState.value.isLoggingOut || effectiveDraftScopeKey() != scope) {
                    return@withLock
                }
                val result = repository.saveOrUpdateDraftResult(
                    draft = TransactionDraftEntity(
                        id = snapshotDraftId ?: 0L,
                        draftUuid = snapshotDraftUuid,
                        merchantScopeKey = scope,
                        cartJson = DraftCartCodec.encodeCart(snapshotCart),
                        customerName = snapshotCustomer.trim(),
                        customerPhone = snapshotPhone,
                        partyId = snapshotPartyId,
                        partyType = snapshotPartyType,
                        notes = snapshotNotes.trim(),
                        quickCollectAmount = snapshotQuickAmt,
                        quickCollectInputText = snapshotQuickText,
                        discountAmount = snapshotDiscountAmt,
                        paymentMode = snapshotMode.ifBlank { "UPI" },
                        transactionType = transactionType,
                        status = "DRAFT",
                        revision = sequence
                    ),
                    scopeKey = scope
                )
                if (_uiState.value.isLoggingOut || effectiveDraftScopeKey() != scope) {
                    return@withLock
                }
                if (result.isSuccess) {
                    val saved = result.getOrNull()
                    if (saved != null && saved.status == "DRAFT" &&
                        _uiState.value.activeDraftUuid == saved.draftUuid
                    ) {
                        val isLatestSeq = sequence >= draftSequenceCounter.get()
                        _uiState.value = _uiState.value.copy(
                            activeDraftId = saved.id,
                            draftSaveStatus = if (isLatestSeq) "SAVED" else _uiState.value.draftSaveStatus,
                            draftSaveError = null
                        )
                    }
                } else {
                    val err = SecurityUtils.redactForLog(result.exceptionOrNull()?.message ?: currentStrings().pendingDraftSaveFailed)
                    if (_uiState.value.activeDraftUuid == snapshotDraftUuid) {
                        _uiState.value = _uiState.value.copy(
                            draftSaveStatus = "FAILED",
                            draftSaveError = err
                        )
                    }
                }
            }
        }
    }

    fun retryDraftSave() {
        val type = if (_uiState.value.selectedPaymentMode == "ઉધાર") "UDHAR" else "SELL"
        persistCurrentDraftAsync(transactionType = type)
    }

    private fun categoryRulesPrefKey(scopeKey: String): String {
        val clean = scopeKey.trim().ifBlank { DEFAULT_SCOPE_KEY }
        return "category_discount_rules::$clean"
    }

    private fun loadCategoryDiscountRulesForScope(scopeKey: String): Map<String, CategoryDiscountRule> {
        val raw = prefs.getString(categoryRulesPrefKey(scopeKey), null).orEmpty()
        return CategoryDiscountCatalog.decodeRulesJson(raw)
    }

    private fun saveCategoryDiscountRulesForScope(
        scopeKey: String,
        rules: Map<String, CategoryDiscountRule>
    ) {
        prefs.edit()
            .putString(categoryRulesPrefKey(scopeKey), CategoryDiscountCatalog.encodeRulesJson(rules))
            .apply()
    }

    private fun formatDiscountString(amount: Double): String {
        if (amount <= 0.0) return ""
        val rounded = kotlin.math.round(amount * 100.0) / 100.0
        return if (rounded % 1.0 == 0.0) {
            rounded.toInt().toString()
        } else {
            String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
        }
    }

    fun setCategoryDiscountDialogOpen(open: Boolean) {
        _uiState.value = _uiState.value.copy(isCategoryDiscountDialogOpen = open)
    }

    fun updateCategoryDiscountRule(
        category: String,
        enabled: Boolean,
        discountPercent: Double
    ) {
        val cleanCat = category.trim()
        if (cleanCat.isBlank()) return
        val scope = effectiveDraftScopeKey().ifBlank { repository.currentScopeKey() }
        val normalized = CategoryDiscountCatalog.normalizeKey(cleanCat)
        val clampedPct = discountPercent.coerceIn(0.0, 95.0)
        val updatedRules = _uiState.value.categoryDiscountRules.toMutableMap().apply {
            put(
                normalized,
                CategoryDiscountRule(
                    category = cleanCat,
                    isDiscountEnabled = enabled,
                    discountPercent = clampedPct
                )
            )
        }
        saveCategoryDiscountRulesForScope(scope, updatedRules)

        val current = _uiState.value
        if (!current.isDiscountManuallyOverridden && current.cartItems.isNotEmpty()) {
            val summary = CategoryDiscountCatalog.calculateCartDiscount(current.cartItems.values, updatedRules)
            val formatted = formatDiscountString(summary.totalAutoDiscount)
            _uiState.value = current.copy(
                categoryDiscountRules = updatedRules,
                draftDiscountAmount = summary.totalAutoDiscount,
                draftDiscountInputText = formatted,
                isAutoCategoryDiscountApplied = summary.totalAutoDiscount > 0.0
            )
            persistCurrentDraftAsync()
        } else {
            _uiState.value = current.copy(categoryDiscountRules = updatedRules)
        }
    }

    fun applyAutoCategoryDiscountToBill() {
        val current = _uiState.value
        val summary = CategoryDiscountCatalog.calculateCartDiscount(
            current.cartItems.values,
            current.categoryDiscountRules
        )
        val formatted = formatDiscountString(summary.totalAutoDiscount)
        _uiState.value = current.copy(
            draftDiscountAmount = summary.totalAutoDiscount,
            draftDiscountInputText = formatted,
            isDiscountManuallyOverridden = false,
            isAutoCategoryDiscountApplied = summary.totalAutoDiscount > 0.0,
            hasPendingBill = current.hasPendingBill || current.cartItems.isNotEmpty() || summary.totalAutoDiscount > 0.0
        )
        persistCurrentDraftAsync()
    }

    fun updateDraftDiscountText(text: String) {
        if (_uiState.value.isLoggingOut) return
        val sanitized = text.toEnglishDigits().filter { it in '0'..'9' || it == '.' }
        val parsed = (sanitized.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
        _uiState.value = _uiState.value.copy(
            draftDiscountInputText = sanitized,
            draftDiscountAmount = parsed,
            isDiscountManuallyOverridden = true,
            isAutoCategoryDiscountApplied = false,
            hasPendingBill = _uiState.value.hasPendingBill ||
                _uiState.value.cartItems.isNotEmpty() ||
                parsed > 0.0
        )
        persistCurrentDraftAsync()
    }

    private suspend fun flushDraftBeforeConversion(
        expectedScope: String,
        overrideCustomer: String? = null,
        overridePhone: String? = null,
        overridePartyId: Long? = null,
        overridePartyType: String? = null,
        overridePaymentMode: String? = null,
        overrideNotes: String? = null,
        overrideAmount: Double? = null,
        overrideDiscount: Double? = null,
        transactionType: String = "SELL"
    ): TransactionDraftEntity? {
        runCatching { activeDraftSaveJob?.join() }
        return draftPersistenceMutex.withLock {
            if (_uiState.value.isLoggingOut || effectiveDraftScopeKey() != expectedScope) {
                return@withLock null
            }
            val current = _uiState.value
            val resolvedCustomer = (overrideCustomer ?: current.pendingBillCustomerName).trim()
            val resolvedPhone = (overridePhone ?: current.pendingBillCustomerPhone).trim()
            val resolvedPartyId = overridePartyId ?: current.pendingBillPartyId
            val resolvedPartyType = (overridePartyType ?: current.pendingBillPartyType).trim()
                .ifBlank { if (resolvedPartyId != null) "CUSTOMER" else "" }
            val resolvedNotes = (overrideNotes ?: current.pendingBillNotes).trim()
            val resolvedMode = (overridePaymentMode ?: current.selectedPaymentMode).trim().ifBlank { "UPI" }
            val resolvedDiscount = (overrideDiscount ?: current.draftDiscountAmount).coerceAtLeast(0.0)
            val cartTotal = current.cartItems.values.sumOf { it.totalCost }
            val resolvedGross = when {
                cartTotal > 0.0 -> cartTotal
                overrideAmount != null && overrideAmount > 0.0 -> overrideAmount
                else -> current.quickCollectAmount
            }
            val resolvedText = if (resolvedGross > 0.0) {
                if (resolvedGross % 1.0 == 0.0) resolvedGross.toInt().toString()
                else String.format(Locale.US, "%.2f", resolvedGross)
            } else current.quickCollectInputText

            val seq = draftSequenceCounter.incrementAndGet()
            val draftToFlush = TransactionDraftEntity(
                id = current.activeDraftId ?: 0L,
                draftUuid = current.activeDraftUuid,
                merchantScopeKey = expectedScope,
                cartJson = DraftCartCodec.encodeCart(current.cartItems),
                customerName = resolvedCustomer,
                customerPhone = resolvedPhone,
                partyId = resolvedPartyId,
                partyType = resolvedPartyType,
                notes = resolvedNotes,
                quickCollectAmount = resolvedGross,
                quickCollectInputText = resolvedText.toEnglishDigits(),
                discountAmount = resolvedDiscount,
                paymentMode = resolvedMode,
                transactionType = transactionType,
                status = "DRAFT",
                revision = seq
            )
            val res = repository.saveOrUpdateDraftResult(draftToFlush, scopeKey = expectedScope)
            if (res.isSuccess) {
                val flushed = res.getOrNull()
                if (flushed != null && _uiState.value.activeDraftUuid == flushed.draftUuid) {
                    _uiState.value = _uiState.value.copy(
                        activeDraftId = flushed.id,
                        draftSaveStatus = "SAVED",
                        draftSaveError = null
                    )
                }
                flushed
            } else {
                val err = SecurityUtils.redactForLog(res.exceptionOrNull()?.message ?: currentStrings().pendingDraftSaveFailed)
                _uiState.value = _uiState.value.copy(
                    draftSaveStatus = "FAILED",
                    draftSaveError = err
                )
                null
            }
        }
    }

    private fun restoreLatestDraftForScope(scopeKey: String, force: Boolean = false) {
        if (scopeKey.isBlank() || scopeKey == DEFAULT_SCOPE_KEY || !scopeKey.contains("::")) return
        viewModelScope.launch {
            val latest = repository.getLatestActiveDraft(scopeKey) ?: return@launch
            val current = _uiState.value
            if (current.isLoggingOut || effectiveDraftScopeKey() != scopeKey) return@launch
            if (!force && (current.activeDraftId != null || current.cartItems.isNotEmpty() ||
                    current.pendingBillCustomerName.isNotBlank() || current.pendingBillNotes.isNotBlank() ||
                    current.hasPendingBill)
            ) {
                return@launch
            }
            applyDraftToComposer(latest, navigateToHome = false, openSellModal = false)
        }
    }

    private fun applyDraftToComposer(
        draft: TransactionDraftEntity,
        navigateToHome: Boolean,
        openSellModal: Boolean
    ) {
        val decodedCart = DraftCartCodec.decodeCart(draft.cartJson)
        val cartSum = decodedCart.values.sumOf { it.totalCost }
        val resolvedAmount = when {
            cartSum > 0.0 -> cartSum
            draft.quickCollectAmount > 0.0 -> draft.quickCollectAmount
            else -> _uiState.value.quickCollectAmount
        }
        val resolvedText = when {
            draft.quickCollectInputText.isNotBlank() -> draft.quickCollectInputText
            resolvedAmount % 1.0 == 0.0 -> resolvedAmount.toInt().toString()
            else -> String.format(Locale.US, "%.2f", resolvedAmount)
        }
        val discountAmt = draft.discountAmount.coerceAtLeast(0.0)
        val discountText = if (discountAmt <= 0.0) ""
        else if (discountAmt % 1.0 == 0.0) discountAmt.toInt().toString()
        else String.format(Locale.US, "%.2f", discountAmt)

        val hasBill = decodedCart.isNotEmpty() ||
            draft.customerName.isNotBlank() ||
            draft.notes.isNotBlank() ||
            discountAmt > 0.0 ||
            draft.quickCollectAmount > 0.0

        val currentScreen = _uiState.value.currentScreen
        val targetScreen = if (navigateToHome) AppScreen.DASHBOARD else currentScreen
        val updatedStack = if (navigateToHome &&
            currentScreen != AppScreen.DASHBOARD &&
            currentScreen != AppScreen.SPLASH &&
            currentScreen != AppScreen.AUTH_REGISTRATION &&
            _uiState.value.backStack.lastOrNull() != currentScreen
        ) {
            _uiState.value.backStack + currentScreen
        } else {
            _uiState.value.backStack
        }

        val autoExpected = CategoryDiscountCatalog.calculateCartDiscount(
            decodedCart.values,
            _uiState.value.categoryDiscountRules
        ).totalAutoDiscount
        val isAutoApplied = discountAmt > 0.0 && kotlin.math.abs(discountAmt - autoExpected) < 0.01
        val isManualOverride = discountAmt > 0.0 && !isAutoApplied

        val matchedCustomer = if (draft.partyId != null && (draft.partyType.isBlank() || draft.partyType == "CUSTOMER")) {
            allCustomers.value.firstOrNull { it.id == draft.partyId }
        } else if (draft.customerName.isNotBlank()) {
            allCustomers.value.firstOrNull { it.name.equals(draft.customerName, ignoreCase = true) }
        } else null
        val autoPhone = draft.customerPhone.ifBlank { matchedCustomer?.phone.orEmpty() }
        val autoPartyId = draft.partyId ?: matchedCustomer?.id
        val autoPartyType = draft.partyType.ifBlank { if (autoPartyId != null) "CUSTOMER" else "" }

        _uiState.value = _uiState.value.copy(
            cartItems = decodedCart,
            pendingBillCustomerName = draft.customerName,
            pendingBillCustomerPhone = autoPhone,
            pendingBillPartyId = autoPartyId,
            pendingBillPartyType = autoPartyType,
            pendingBillNotes = draft.notes,
            quickCollectAmount = resolvedAmount,
            quickCollectInputText = resolvedText.toEnglishDigits(),
            draftDiscountAmount = discountAmt,
            draftDiscountInputText = discountText.toEnglishDigits(),
            isAutoCategoryDiscountApplied = isAutoApplied,
            isDiscountManuallyOverridden = isManualOverride,
            selectedPaymentMode = draft.paymentMode.ifBlank { "UPI" },
            hasPendingBill = hasBill,
            activeDraftId = draft.id,
            activeDraftUuid = draft.draftUuid,
            draftSaveStatus = "SAVED",
            draftSaveError = null,
            previousScreen = if (navigateToHome && currentScreen != AppScreen.DASHBOARD) currentScreen else _uiState.value.previousScreen,
            currentScreen = targetScreen,
            backStack = updatedStack,
            isSellModalOpen = openSellModal
        )
    }

    fun openPendingScreen() {
        refreshScopeSyncStatusInUi()
        navigateTo(AppScreen.PENDING)
    }

    fun resumeDraft(draft: TransactionDraftEntity, openSellModal: Boolean = true) {
        if (!requirePermission(RbacPolicy.PERM_TRANSACTIONS_CREATE)) return
        val scope = effectiveDraftScopeKey()
        if (scope.isBlank() || draft.merchantScopeKey != scope) return
        if (draft.status != "DRAFT") return
        applyDraftToComposer(draft, navigateToHome = true, openSellModal = openSellModal)
        recordDraftAuditEvent(
            action = com.MyPay.pos.data.model.DraftAuditActions.DRAFT_RESUMED,
            status = "SUCCESS",
            targetId = draft.draftUuid,
            scopeKey = scope,
            detail = "id=${draft.id}"
        )
    }

    fun discardDraft(draftId: Long) {
        val scope = effectiveDraftScopeKey()
        if (scope.isBlank() || draftId <= 0L || _uiState.value.isLoggingOut) return
        val isCurrentActive = _uiState.value.activeDraftId == draftId
        if (isCurrentActive) {
            _uiState.value = _uiState.value.copy(
                activeDraftId = null,
                activeDraftUuid = UUID.randomUUID().toString(),
                cartItems = emptyMap(),
                pendingBillCustomerName = "",
                pendingBillCustomerPhone = "",
                pendingBillPartyId = null,
                pendingBillPartyType = "",
                pendingBillNotes = "",
                draftDiscountAmount = 0.0,
                draftDiscountInputText = "",
                isDiscountManuallyOverridden = false,
                isAutoCategoryDiscountApplied = false,
                draftSaveStatus = "IDLE",
                draftSaveError = null,
                hasPendingBill = false
            )
        }
        viewModelScope.launch {
            repository.deleteDraft(draftId, scope)
            refreshScopeSyncStatusInUi(scope)
        }
    }

    fun updateDraftCustomerAndNotes(
        customerName: String,
        notes: String,
        customerPhone: String = _uiState.value.pendingBillCustomerPhone,
        partyId: Long? = _uiState.value.pendingBillPartyId,
        partyType: String = _uiState.value.pendingBillPartyType
    ) {
        if (_uiState.value.isLoggingOut) return
        val resolvedType = if (partyId != null) partyType.trim().ifBlank { "CUSTOMER" } else ""
        _uiState.value = _uiState.value.copy(
            pendingBillCustomerName = customerName,
            pendingBillCustomerPhone = customerPhone.trim(),
            pendingBillPartyId = partyId,
            pendingBillPartyType = resolvedType,
            pendingBillNotes = notes
        )
        persistCurrentDraftAsync()
    }

    fun setSelectedPaymentMode(mode: String) {
        if (_uiState.value.isLoggingOut) return
        val clean = mode.trim().ifBlank { "UPI" }
        if (_uiState.value.selectedPaymentMode == clean) return
        _uiState.value = _uiState.value.copy(selectedPaymentMode = clean)
        persistCurrentDraftAsync()
    }

    // ==================== POS BILLING & SALES (RBAC ENFORCED) ====================
    fun updateQuickCollectText(text: String) {
        if (_uiState.value.isLoggingOut) return
        val sanitized = text.toEnglishDigits().filter { it in '0'..'9' || it == '.' }
        val parsed = sanitized.toDoubleOrNull() ?: 0.0
        _uiState.value = _uiState.value.copy(
            quickCollectInputText = sanitized,
            quickCollectAmount = parsed
        )
        persistCurrentDraftAsync()
    }

    fun addQuickCollectAmount(delta: Double) {
        if (_uiState.value.isLoggingOut) return
        val current = _uiState.value.quickCollectAmount
        val newAmount = (current + delta).coerceAtLeast(0.0)
        _uiState.value = _uiState.value.copy(
            quickCollectAmount = newAmount,
            quickCollectInputText = if (newAmount % 1.0 == 0.0) newAmount.toInt().toString() else String.format(Locale.US, "%.2f", newAmount)
        )
        persistCurrentDraftAsync()
    }

    fun clearQuickCollect() {
        val oldDraftId = _uiState.value.activeDraftId
        val scope = effectiveDraftScopeKey()
        _uiState.value = _uiState.value.copy(
            quickCollectAmount = 0.0,
            quickCollectInputText = "0",
            cartItems = emptyMap(),
            pendingBillCustomerName = "",
            pendingBillCustomerPhone = "",
            pendingBillPartyId = null,
            pendingBillPartyType = "",
            pendingBillNotes = "",
            draftDiscountAmount = 0.0,
            draftDiscountInputText = "",
            isDiscountManuallyOverridden = false,
            isAutoCategoryDiscountApplied = false,
            draftSaveStatus = "IDLE",
            draftSaveError = null,
            hasPendingBill = false,
            activeDraftId = null,
            activeDraftUuid = UUID.randomUUID().toString()
        )
        if (oldDraftId != null && scope.isNotBlank()) {
            viewModelScope.launch {
                repository.deleteDraft(oldDraftId, scope)
            }
        }
    }

    fun clearPendingBill() {
        val oldDraftId = _uiState.value.activeDraftId
        val scope = effectiveDraftScopeKey()
        _uiState.value = _uiState.value.copy(
            cartItems = emptyMap(),
            pendingBillCustomerName = "",
            pendingBillCustomerPhone = "",
            pendingBillPartyId = null,
            pendingBillPartyType = "",
            pendingBillNotes = "",
            draftDiscountAmount = 0.0,
            draftDiscountInputText = "",
            isDiscountManuallyOverridden = false,
            isAutoCategoryDiscountApplied = false,
            draftSaveStatus = "IDLE",
            draftSaveError = null,
            hasPendingBill = false,
            activeDraftId = null,
            activeDraftUuid = UUID.randomUUID().toString()
        )
        if (oldDraftId != null && scope.isNotBlank()) {
            viewModelScope.launch {
                repository.deleteDraft(oldDraftId, scope)
            }
        }
    }

    fun startNewBusinessBill() {
        if (!requirePermission(RbacPolicy.PERM_TRANSACTIONS_CREATE)) return
        val current = _uiState.value.currentScreen
        val targetScreen = if (current == AppScreen.SPLASH || current == AppScreen.AUTH_REGISTRATION || current == AppScreen.HOME) {
            AppScreen.DASHBOARD
        } else {
            current
        }
        // Preserve any previously saved draft in Room and open a fresh composer draft session directly
        _uiState.value = _uiState.value.copy(
            currentScreen = targetScreen,
            cartItems = emptyMap(),
            pendingBillCustomerName = "",
            pendingBillCustomerPhone = "",
            pendingBillPartyId = null,
            pendingBillPartyType = "",
            pendingBillNotes = "",
            quickCollectAmount = 0.0,
            quickCollectInputText = "",
            draftDiscountAmount = 0.0,
            draftDiscountInputText = "",
            isDiscountManuallyOverridden = false,
            isAutoCategoryDiscountApplied = false,
            draftSaveStatus = "IDLE",
            draftSaveError = null,
            hasPendingBill = false,
            activeDraftId = null,
            activeDraftUuid = UUID.randomUUID().toString(),
            isSellModalOpen = true
        )
    }

    fun completeSaleDirectly(
        customerName: String,
        paymentMode: String = "Cash",
        notes: String = "",
        customerPhone: String = _uiState.value.pendingBillCustomerPhone,
        partyId: Long? = _uiState.value.pendingBillPartyId,
        partyType: String = _uiState.value.pendingBillPartyType,
        manualAmount: Double? = null
    ) {
        if (!requirePermission(RbacPolicy.PERM_TRANSACTIONS_CREATE)) return
        if (_uiState.value.isLoggingOut) return
        val scope = effectiveDraftScopeKey()
        val capturedDraftId = _uiState.value.activeDraftId
        val capturedDraftUuid = _uiState.value.activeDraftUuid
        val cartList = _uiState.value.cartItems.values.toList()
        val total = when {
            cartList.isNotEmpty() -> cartList.sumOf { it.totalCost }
            manualAmount != null && manualAmount > 0.0 -> manualAmount
            else -> _uiState.value.quickCollectAmount
        }
        val discountAmt = _uiState.value.draftDiscountAmount.coerceAtLeast(0.0)
        val grossAmount = if (total <= 0.0) 100.0 else total
        val resolvedNotes = notes.ifBlank { _uiState.value.pendingBillNotes }
        val resolvedPhone = customerPhone.trim()
        val resolvedPartyType = partyType.trim().ifBlank { if (partyId != null) "CUSTOMER" else "" }
        val profile = _uiState.value.merchantProfile
        val stCurrent = currentStrings()
        val taxCfg = _uiState.value.storeTaxConfig
        val billTaxBreakdown = TaxCalculator.calculateCartTax(
            cartItems = cartList,
            manualAmount = grossAmount,
            discountAmount = discountAmt,
            productTaxMap = _uiState.value.productTaxMap,
            storeTaxConfig = taxCfg,
            localizedName = { it.localizedName(stCurrent.code) }
        )

        viewModelScope.launch {
            draftConversionMutex.withLock {
                val flushedDraft = if (scope.isNotBlank()) {
                    flushDraftBeforeConversion(
                        expectedScope = scope,
                        overrideCustomer = customerName,
                        overridePhone = resolvedPhone,
                        overridePartyId = partyId,
                        overridePartyType = resolvedPartyType,
                        overridePaymentMode = paymentMode,
                        overrideNotes = resolvedNotes,
                        overrideAmount = grossAmount,
                        overrideDiscount = discountAmt,
                        transactionType = "SELL"
                    )
                } else null

                val (completion, converted) = repository.convertDraftToSaleTransactionDetailed(
                    draftId = flushedDraft?.id ?: capturedDraftId,
                    draftUuid = flushedDraft?.draftUuid ?: capturedDraftUuid,
                    customerName = customerName,
                    amount = grossAmount,
                    paymentMode = paymentMode,
                    cartItems = cartList,
                    notes = resolvedNotes,
                    discountAmount = discountAmt,
                    scopeKeyOverride = scope.takeIf { it.isNotBlank() },
                    customerPhone = resolvedPhone,
                    partyId = partyId,
                    extraTaxAmount = billTaxBreakdown.extraTaxToAddToBill
                )
                val tx = completion?.transaction
                if (!converted || tx == null) {
                    _uiState.value = _uiState.value.copy(
                        lastSuccessMessage = "⚠️ ${conversionFailureMessage(currentStrings())}"
                    )
                    return@withLock
                }

                recordSaleTaxForTransaction(tx = tx, breakdown = billTaxBreakdown)

                val mId = cloudMerchantId()
                supabaseSyncManager.pushTransactionToCloud(mId, tx)
                completion.updatedCustomer?.let { supabaseSyncManager.pushCustomerToCloud(mId, it) }
                completion.stockMovements.forEach { supabaseSyncManager.pushStockMovementToCloud(mId, it) }
                for (cartItem in cartList) {
                    val updatedProd = repository.getProductById(cartItem.product.id)
                    if (updatedProd != null) {
                        supabaseSyncManager.pushProductToCloud(mId, updatedProd)
                    }
                }

                soundboxEngine.announcePayment(
                    shopName = profile.storeName,
                    amount = tx.amount,
                    language = profile.soundboxLanguage,
                    soundboxEnabled = profile.soundboxEnabled
                )

                val st = currentStrings()
                _uiState.value = _uiState.value.copy(
                    cartItems = emptyMap(),
                    pendingBillCustomerName = "",
                    pendingBillCustomerPhone = "",
                    pendingBillPartyId = null,
                    pendingBillPartyType = "",
                    pendingBillNotes = "",
                    draftDiscountAmount = 0.0,
                    draftDiscountInputText = "",
                    isDiscountManuallyOverridden = false,
                    isAutoCategoryDiscountApplied = false,
                    draftSaveStatus = "IDLE",
                    draftSaveError = null,
                    hasPendingBill = false,
                    activeDraftId = null,
                    activeDraftUuid = UUID.randomUUID().toString(),
                    isSellModalOpen = false,
                    lastSuccessMessage = "₹${tx.amount.toInt()} • ${st.msgBillSaved}".toEnglishDigits()
                )
            }
        }
    }

    fun completeSplitSale(
        customerName: String,
        paidNowAmount: Double,
        paidMode: String = "Cash",
        notes: String = "",
        customerPhone: String = _uiState.value.pendingBillCustomerPhone,
        partyId: Long? = _uiState.value.pendingBillPartyId,
        manualAmount: Double? = null
    ) {
        if (!requirePermission(RbacPolicy.PERM_TRANSACTIONS_CREATE)) return
        if (_uiState.value.isLoggingOut) return
        val stCurrent = currentStrings()
        val cleanCustomer = customerName.trim()
        if (cleanCustomer.isBlank() || PosRepository.isGenericWalkInCustomerName(cleanCustomer)) {
            _uiState.value = _uiState.value.copy(
                lastSuccessMessage = "⚠️ ${stCurrent.splitErrCustomerRequired}"
            )
            return
        }
        val normalizedPaidMode = when {
            paidMode.trim().equals("Cash", ignoreCase = true) || paidMode.trim() == "રોકડ" -> "Cash"
            paidMode.trim().equals("UPI", ignoreCase = true) -> "UPI"
            else -> {
                _uiState.value = _uiState.value.copy(
                    lastSuccessMessage = "⚠️ ${stCurrent.splitErrModeInvalid}"
                )
                return
            }
        }

        val scope = effectiveDraftScopeKey()
        val capturedDraftId = _uiState.value.activeDraftId
        val capturedDraftUuid = _uiState.value.activeDraftUuid
        val cartList = _uiState.value.cartItems.values.toList()
        val total = when {
            cartList.isNotEmpty() -> cartList.sumOf { it.totalCost }
            manualAmount != null && manualAmount > 0.0 -> manualAmount
            else -> _uiState.value.quickCollectAmount
        }
        val discountAmt = _uiState.value.draftDiscountAmount.coerceAtLeast(0.0)
        val grossAmount = total.coerceAtLeast(0.0)
        val taxCfg = _uiState.value.storeTaxConfig
        val billTaxBreakdown = TaxCalculator.calculateCartTax(
            cartItems = cartList,
            manualAmount = grossAmount,
            discountAmount = discountAmt,
            productTaxMap = _uiState.value.productTaxMap,
            storeTaxConfig = taxCfg,
            localizedName = { it.localizedName(stCurrent.code) }
        )
        val netPayableTotal = if (grossAmount > 0.0) {
            billTaxBreakdown.finalPayableTotal
        } else {
            0.0
        }
        if (netPayableTotal <= 0.0 || paidNowAmount <= 0.0 || paidNowAmount >= netPayableTotal) {
            _uiState.value = _uiState.value.copy(
                lastSuccessMessage = "⚠️ ${stCurrent.splitErrAmountInvalid}"
            )
            return
        }

        val resolvedNotes = notes.trim().ifBlank { _uiState.value.pendingBillNotes }
        val resolvedPhone = customerPhone.trim()
        val resolvedPartyType = if (partyId != null) "CUSTOMER" else ""
        val profile = _uiState.value.merchantProfile

        viewModelScope.launch {
            draftConversionMutex.withLock {
                val flushedDraft = if (scope.isNotBlank()) {
                    flushDraftBeforeConversion(
                        expectedScope = scope,
                        overrideCustomer = cleanCustomer,
                        overridePhone = resolvedPhone,
                        overridePartyId = partyId,
                        overridePartyType = resolvedPartyType,
                        overridePaymentMode = "$normalizedPaidMode+ઉધાર",
                        overrideNotes = resolvedNotes,
                        overrideAmount = grossAmount,
                        overrideDiscount = discountAmt,
                        transactionType = "SELL"
                    )
                } else null

                val (completion, converted) = repository.convertDraftToSplitSaleTransactionDetailed(
                    draftId = flushedDraft?.id ?: capturedDraftId,
                    draftUuid = flushedDraft?.draftUuid ?: capturedDraftUuid,
                    customerName = cleanCustomer,
                    totalAmount = grossAmount,
                    paidNowAmount = paidNowAmount,
                    paidMode = normalizedPaidMode,
                    notes = resolvedNotes,
                    cartItems = cartList,
                    discountAmount = discountAmt,
                    scopeKeyOverride = scope.takeIf { it.isNotBlank() },
                    customerPhone = resolvedPhone,
                    partyId = partyId,
                    extraTaxAmount = billTaxBreakdown.extraTaxToAddToBill
                )
                if (!converted || completion == null) {
                    _uiState.value = _uiState.value.copy(
                        lastSuccessMessage = "⚠️ ${conversionFailureMessage(currentStrings())}"
                    )
                    return@withLock
                }

                // Record GST tax ONCE on the paid bill leg (never double-count GST across both legs)
                recordSaleTaxForTransaction(tx = completion.paidTransaction, breakdown = billTaxBreakdown)

                val mId = cloudMerchantId()
                supabaseSyncManager.pushTransactionToCloud(mId, completion.paidTransaction)
                supabaseSyncManager.pushTransactionToCloud(mId, completion.udharTransaction)
                completion.updatedCustomer?.let { supabaseSyncManager.pushCustomerToCloud(mId, it) }
                completion.stockMovements.forEach { supabaseSyncManager.pushStockMovementToCloud(mId, it) }
                for (cartItem in cartList) {
                    val updatedProd = repository.getProductById(cartItem.product.id)
                    if (updatedProd != null) {
                        supabaseSyncManager.pushProductToCloud(mId, updatedProd)
                    }
                }

                soundboxEngine.announcePayment(
                    shopName = profile.storeName,
                    amount = completion.paidTransaction.amount,
                    language = profile.soundboxLanguage,
                    soundboxEnabled = profile.soundboxEnabled
                )

                val st = currentStrings()
                _uiState.value = _uiState.value.copy(
                    cartItems = emptyMap(),
                    pendingBillCustomerName = "",
                    pendingBillCustomerPhone = "",
                    pendingBillPartyId = null,
                    pendingBillPartyType = "",
                    pendingBillNotes = "",
                    draftDiscountAmount = 0.0,
                    draftDiscountInputText = "",
                    isDiscountManuallyOverridden = false,
                    isAutoCategoryDiscountApplied = false,
                    draftSaveStatus = "IDLE",
                    draftSaveError = null,
                    hasPendingBill = false,
                    activeDraftId = null,
                    activeDraftUuid = UUID.randomUUID().toString(),
                    isSellModalOpen = false,
                    lastSuccessMessage = "₹${completion.paidTransaction.amount.toInt()} (${st.localizedPaymentMode(normalizedPaidMode)}) + ₹${completion.udharTransaction.amount.toInt()} (${st.modeUdhar}) • ${st.msgBillSaved}".toEnglishDigits()
                )
            }
        }
    }

    fun simulatePaymentSuccess(paymentMode: String = "UPI", customerNameOverride: String? = null) {
        if (!requirePermission(RbacPolicy.PERM_TRANSACTIONS_CREATE)) return
        if (_uiState.value.isLoggingOut) return
        val st = currentStrings()
        val scope = effectiveDraftScopeKey()
        val capturedDraftId = _uiState.value.activeDraftId
        val capturedDraftUuid = _uiState.value.activeDraftUuid
        val cartList = _uiState.value.cartItems.values.toList()
        val cartTotal = cartList.sumOf { it.totalCost }
        val amount = if (cartTotal > 0) cartTotal else _uiState.value.quickCollectAmount
        val discountAmt = _uiState.value.draftDiscountAmount.coerceAtLeast(0.0)
        val grossAmount = if (amount <= 0) 150.0 else amount
        val profile = _uiState.value.merchantProfile
        val customer = (customerNameOverride ?: _uiState.value.pendingBillCustomerName)
            .trim()
            .ifBlank { st.posWalkInCustomer }
        val resolvedNotes = _uiState.value.pendingBillNotes
        val resolvedPhone = _uiState.value.pendingBillCustomerPhone.trim()
        val resolvedPartyId = _uiState.value.pendingBillPartyId
        val resolvedPartyType = _uiState.value.pendingBillPartyType.trim()
            .ifBlank { if (resolvedPartyId != null) "CUSTOMER" else "" }
        val taxCfg = _uiState.value.storeTaxConfig
        val billTaxBreakdown = TaxCalculator.calculateCartTax(
            cartItems = cartList,
            manualAmount = grossAmount,
            discountAmount = discountAmt,
            productTaxMap = _uiState.value.productTaxMap,
            storeTaxConfig = taxCfg,
            localizedName = { it.localizedName(st.code) }
        )

        viewModelScope.launch {
            draftConversionMutex.withLock {
                val flushedDraft = if (scope.isNotBlank()) {
                    flushDraftBeforeConversion(
                        expectedScope = scope,
                        overrideCustomer = customer,
                        overridePhone = resolvedPhone,
                        overridePartyId = resolvedPartyId,
                        overridePartyType = resolvedPartyType,
                        overridePaymentMode = paymentMode,
                        overrideNotes = resolvedNotes,
                        overrideAmount = grossAmount,
                        overrideDiscount = discountAmt,
                        transactionType = "SELL"
                    )
                } else null

                val (completion, converted) = repository.convertDraftToSaleTransactionDetailed(
                    draftId = flushedDraft?.id ?: capturedDraftId,
                    draftUuid = flushedDraft?.draftUuid ?: capturedDraftUuid,
                    customerName = customer,
                    amount = grossAmount,
                    paymentMode = paymentMode,
                    cartItems = cartList,
                    notes = resolvedNotes,
                    discountAmount = discountAmt,
                    scopeKeyOverride = scope.takeIf { it.isNotBlank() },
                    customerPhone = resolvedPhone,
                    partyId = resolvedPartyId,
                    extraTaxAmount = billTaxBreakdown.extraTaxToAddToBill
                )
                val tx = completion?.transaction
                if (!converted || tx == null) {
                    _uiState.value = _uiState.value.copy(
                        lastSuccessMessage = "⚠️ ${conversionFailureMessage(currentStrings())}"
                    )
                    return@withLock
                }

                recordSaleTaxForTransaction(tx = tx, breakdown = billTaxBreakdown)

                val mId = cloudMerchantId()
                supabaseSyncManager.pushTransactionToCloud(mId, tx)
                completion.updatedCustomer?.let { supabaseSyncManager.pushCustomerToCloud(mId, it) }
                completion.stockMovements.forEach { supabaseSyncManager.pushStockMovementToCloud(mId, it) }
                for (cartItem in cartList) {
                    val updatedProd = repository.getProductById(cartItem.product.id)
                    if (updatedProd != null) {
                        supabaseSyncManager.pushProductToCloud(mId, updatedProd)
                    }
                }

                soundboxEngine.announcePayment(
                    shopName = profile.storeName,
                    amount = tx.amount,
                    language = profile.soundboxLanguage,
                    soundboxEnabled = profile.soundboxEnabled
                )

                val modeLabel = st.localizedPaymentMode(paymentMode)
                _uiState.value = _uiState.value.copy(
                    cartItems = emptyMap(),
                    pendingBillCustomerName = "",
                    pendingBillCustomerPhone = "",
                    pendingBillPartyId = null,
                    pendingBillPartyType = "",
                    pendingBillNotes = "",
                    draftDiscountAmount = 0.0,
                    draftDiscountInputText = "",
                    isDiscountManuallyOverridden = false,
                    isAutoCategoryDiscountApplied = false,
                    draftSaveStatus = "IDLE",
                    draftSaveError = null,
                    hasPendingBill = false,
                    activeDraftId = null,
                    activeDraftUuid = UUID.randomUUID().toString(),
                    isSellModalOpen = false,
                    lastSuccessMessage = "✅ ₹${tx.amount.toInt()} $modeLabel ($customer) • ${st.msgPaymentReceived}".toEnglishDigits()
                )
            }
        }
    }

    /**
     * Creates a real persisted Custom Bill directly from the Dashboard Customer QR screen.
     * Supports UPI, Cash, and Udhar payment modes with custom amount/line-items, optional discount,
     * customer name/phone, cloud sync, Soundbox voice confirmation, and receipt callback.
     */
    fun createCustomQrBill(
        amount: Double,
        customerName: String = "",
        customerPhone: String = "",
        billDescription: String = "",
        discountAmount: Double = 0.0,
        paymentMode: String = "UPI",
        onBillCreated: ((TransactionRecord) -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ): Pair<Boolean, String> {
        if (!requirePermission(RbacPolicy.PERM_TRANSACTIONS_CREATE)) {
            return false to currentStrings().msgPermissionDenied
        }
        if (_uiState.value.isLoggingOut) {
            return false to currentStrings().pendingConversionFailed
        }
        val st = currentStrings()
        if (amount <= 0.0) {
            return false to st.msgUdharAmountInvalid
        }
        val cleanDiscount = discountAmount.coerceAtLeast(0.0)
        if (cleanDiscount >= amount) {
            val err = when (st.code) {
                "gu" -> "ડિસ્કાઉન્ટ બિલની રકમ કરતાં ઓછું હોવું જોઈએ."
                "hi" -> "डिस्काउंट बिल की राशि से कम होना चाहिए।"
                else -> "Discount must be less than the bill amount."
            }
            return false to err
        }

        val normalizedMode = when {
            paymentMode.equals("Cash", ignoreCase = true) -> "Cash"
            paymentMode.equals("Udhar", ignoreCase = true) || paymentMode == "ઉધાર" -> "ઉધાર"
            else -> "UPI"
        }
        val cleanCustomer = customerName.trim()
        if (normalizedMode == "ઉધાર" && cleanCustomer.isBlank()) {
            return false to st.msgUdharNameRequired
        }

        val resolvedCustomer = cleanCustomer.ifBlank { st.posWalkInCustomer }
        val resolvedPhone = customerPhone.trim().toEnglishDigits()
        val customBillPrefix = when (st.code) {
            "gu" -> "કસ્ટમ બિલ"
            "hi" -> "कस्टम बिल"
            else -> "Custom Bill"
        }
        val cleanDesc = billDescription.trim()
        val resolvedNotes = if (cleanDesc.isNotBlank()) {
            "$customBillPrefix: $cleanDesc"
        } else {
            customBillPrefix
        }
        val scope = effectiveDraftScopeKey()
        val freshDraftUuid = UUID.randomUUID().toString()
        val profile = _uiState.value.merchantProfile
        val taxCfg = _uiState.value.storeTaxConfig
        val billTaxBreakdown = TaxCalculator.calculateCartTax(
            cartItems = emptyList(),
            manualAmount = amount,
            discountAmount = cleanDiscount,
            productTaxMap = _uiState.value.productTaxMap,
            storeTaxConfig = taxCfg,
            localizedName = { it.localizedName(st.code) }
        )

        viewModelScope.launch {
            draftConversionMutex.withLock {
                val (completion, converted) = if (normalizedMode == "ઉધાર") {
                    repository.convertDraftToUdharTransactionDetailed(
                        draftId = null,
                        draftUuid = freshDraftUuid,
                        customerName = resolvedCustomer,
                        amount = amount,
                        notes = resolvedNotes,
                        cartItems = emptyList(),
                        discountAmount = cleanDiscount,
                        scopeKeyOverride = scope.takeIf { it.isNotBlank() },
                        customerPhone = resolvedPhone,
                        partyId = null,
                        extraTaxAmount = billTaxBreakdown.extraTaxToAddToBill
                    )
                } else {
                    repository.convertDraftToSaleTransactionDetailed(
                        draftId = null,
                        draftUuid = freshDraftUuid,
                        customerName = resolvedCustomer,
                        amount = amount,
                        paymentMode = normalizedMode,
                        cartItems = emptyList(),
                        notes = resolvedNotes,
                        discountAmount = cleanDiscount,
                        scopeKeyOverride = scope.takeIf { it.isNotBlank() },
                        customerPhone = resolvedPhone,
                        partyId = null,
                        extraTaxAmount = billTaxBreakdown.extraTaxToAddToBill
                    )
                }

                val tx = completion?.transaction
                if (!converted || tx == null) {
                    val failMsg = conversionFailureMessage(currentStrings())
                    _uiState.value = _uiState.value.copy(
                        lastSuccessMessage = "⚠️ $failMsg"
                    )
                    onError?.invoke(failMsg)
                    return@withLock
                }

                recordSaleTaxForTransaction(tx = tx, breakdown = billTaxBreakdown)

                val mId = cloudMerchantId()
                supabaseSyncManager.pushTransactionToCloud(mId, tx)
                completion.updatedCustomer?.let { supabaseSyncManager.pushCustomerToCloud(mId, it) }

                if (normalizedMode != "ઉધાર") {
                    soundboxEngine.announcePayment(
                        shopName = profile.storeName,
                        amount = tx.amount,
                        language = profile.soundboxLanguage,
                        soundboxEnabled = profile.soundboxEnabled
                    )
                }

                val modeLabel = st.localizedPaymentMode(normalizedMode)
                _uiState.value = _uiState.value.copy(
                    quickCollectAmount = 0.0,
                    quickCollectInputText = "",
                    lastSuccessMessage = if (normalizedMode == "ઉધાર") {
                        "📒 $resolvedCustomer • ₹${tx.amount.toInt()} • ${st.msgUdharSaved}".toEnglishDigits()
                    } else {
                        "🧾 $customBillPrefix • ₹${tx.amount.toInt()} $modeLabel ($resolvedCustomer)".toEnglishDigits()
                    }
                )
                onBillCreated?.invoke(tx)
            }
        }
        return true to customBillPrefix
    }

    fun setUdharEntryDialogOpen(open: Boolean) {
        _uiState.value = _uiState.value.copy(isUdharEntryDialogOpen = open)
    }

    fun completeUdharSale(
        customerName: String,
        notes: String = "",
        amountOverride: Double? = null,
        customerPhone: String = _uiState.value.pendingBillCustomerPhone,
        partyId: Long? = _uiState.value.pendingBillPartyId,
        partyType: String = "CUSTOMER"
    ): Pair<Boolean, String> {
        if (!requirePermission(RbacPolicy.PERM_TRANSACTIONS_CREATE)) {
            return false to currentStrings().msgPermissionDenied
        }
        if (_uiState.value.isLoggingOut) return false to currentStrings().pendingConversionFailed
        val st = currentStrings()
        val cleanCustomer = customerName.trim()
        if (cleanCustomer.isBlank()) {
            return false to st.msgUdharNameRequired
        }
        val scope = effectiveDraftScopeKey()
        val capturedDraftId = _uiState.value.activeDraftId
        val capturedDraftUuid = _uiState.value.activeDraftUuid
        val cartList = _uiState.value.cartItems.values.toList()
        val cartTotal = cartList.sumOf { it.totalCost }
        val grossAmount = when {
            cartTotal > 0.0 -> cartTotal
            amountOverride != null && amountOverride > 0.0 -> amountOverride
            else -> _uiState.value.quickCollectAmount
        }
        val discountAmt = _uiState.value.draftDiscountAmount.coerceAtLeast(0.0)
        if (grossAmount <= 0.0) {
            return false to st.msgUdharAmountInvalid
        }

        val combinedNotes = notes.trim().ifBlank { _uiState.value.pendingBillNotes }
        val resolvedPhone = customerPhone.trim()
        val resolvedPartyType = partyType.trim().ifBlank { "CUSTOMER" }
        val taxCfg = _uiState.value.storeTaxConfig
        val billTaxBreakdown = TaxCalculator.calculateCartTax(
            cartItems = cartList,
            manualAmount = grossAmount,
            discountAmount = discountAmt,
            productTaxMap = _uiState.value.productTaxMap,
            storeTaxConfig = taxCfg,
            localizedName = { it.localizedName(st.code) }
        )
        viewModelScope.launch {
            draftConversionMutex.withLock {
                val flushedDraft = if (scope.isNotBlank()) {
                    flushDraftBeforeConversion(
                        expectedScope = scope,
                        overrideCustomer = cleanCustomer,
                        overridePhone = resolvedPhone,
                        overridePartyId = partyId,
                        overridePartyType = resolvedPartyType,
                        overridePaymentMode = "ઉધાર",
                        overrideNotes = combinedNotes,
                        overrideAmount = grossAmount,
                        overrideDiscount = discountAmt,
                        transactionType = "UDHAR"
                    )
                } else null

                val (completion, converted) = repository.convertDraftToUdharTransactionDetailed(
                    draftId = flushedDraft?.id ?: capturedDraftId,
                    draftUuid = flushedDraft?.draftUuid ?: capturedDraftUuid,
                    customerName = cleanCustomer,
                    amount = grossAmount,
                    notes = combinedNotes,
                    cartItems = cartList,
                    discountAmount = discountAmt,
                    scopeKeyOverride = scope.takeIf { it.isNotBlank() },
                    customerPhone = resolvedPhone,
                    partyId = partyId,
                    extraTaxAmount = billTaxBreakdown.extraTaxToAddToBill
                )
                val tx = completion?.transaction
                if (!converted || tx == null) {
                    _uiState.value = _uiState.value.copy(
                        lastSuccessMessage = "⚠️ ${conversionFailureMessage(currentStrings())}"
                    )
                    return@withLock
                }

                recordSaleTaxForTransaction(tx = tx, breakdown = billTaxBreakdown)

                val mId = cloudMerchantId()
                supabaseSyncManager.pushTransactionToCloud(mId, tx)
                completion.updatedCustomer?.let { supabaseSyncManager.pushCustomerToCloud(mId, it) }
                completion.stockMovements.forEach { supabaseSyncManager.pushStockMovementToCloud(mId, it) }
                for (cartItem in cartList) {
                    val updatedProd = repository.getProductById(cartItem.product.id)
                    if (updatedProd != null) {
                        supabaseSyncManager.pushProductToCloud(mId, updatedProd)
                    }
                }

                _uiState.value = _uiState.value.copy(
                    cartItems = emptyMap(),
                    pendingBillCustomerName = "",
                    pendingBillCustomerPhone = "",
                    pendingBillPartyId = null,
                    pendingBillPartyType = "",
                    pendingBillNotes = "",
                    draftDiscountAmount = 0.0,
                    draftDiscountInputText = "",
                    isDiscountManuallyOverridden = false,
                    isAutoCategoryDiscountApplied = false,
                    draftSaveStatus = "IDLE",
                    draftSaveError = null,
                    hasPendingBill = false,
                    activeDraftId = null,
                    activeDraftUuid = UUID.randomUUID().toString(),
                    isUdharEntryDialogOpen = false,
                    isSellModalOpen = false,
                    lastSuccessMessage = "📒 $cleanCustomer • ₹${tx.amount.toInt()} • ${st.msgUdharSaved}".toEnglishDigits()
                )
            }
        }
        return true to st.msgUdharSaved
    }

    fun triggerLowStockAlertSound(productName: String) {
        val st = currentStrings()
        _uiState.value = _uiState.value.copy(
            lastSuccessMessage = "${st.msgLowStockItem} ${productName.toEnglishDigits()}"
        )
    }

    fun triggerAllLowStockAlert() {
        viewModelScope.launch {
            val st = currentStrings()
            val shopCat = _uiState.value.merchantProfile.category
            val customCats = _uiState.value.customInventoryCategories
            val globalCats = _uiState.value.globalShopItemCategories
            val lowStock = repository.getProductList().filter {
                ShopCategoryCatalog.belongsToRegisteredShop(it.category, shopCat, customCats, globalCats) &&
                    it.stock <= it.minStockAlert
            }
            if (lowStock.isEmpty()) {
                _uiState.value = _uiState.value.copy(lastSuccessMessage = st.msgAllStockOk)
            } else {
                _uiState.value = _uiState.value.copy(lastSuccessMessage = "${st.msgLowStockSummary} (${lowStock.size})")
            }
        }
    }

    fun openSellModal() {
        if (!requirePermission(RbacPolicy.PERM_TRANSACTIONS_CREATE)) return
        _uiState.value = _uiState.value.copy(
            isSellModalOpen = true,
            lastSuccessMessage = null
        )
    }

    fun closeSellModal() {
        _uiState.value = _uiState.value.copy(isSellModalOpen = false)
    }

    private fun conversionFailureMessage(st: AppStrings): String {
        return when (repository.lastConversionErrorCode) {
            "INSUFFICIENT_STOCK" -> st.msgInsufficientStock
            "PRODUCT_NOT_FOUND" -> st.msgProductNotFound
            "INVALID_SPLIT_INPUT" -> st.splitErrAmountInvalid
            else -> st.pendingConversionFailed
        }
    }

    fun addToCart(product: ProductItem, qty: Double = 1.0) {
        val currentMap = _uiState.value.cartItems.toMutableMap()
        val currentItem = currentMap[product.id]
        val latestStock = allProducts.value.firstOrNull { it.id == product.id }?.stock ?: product.stock
        val st = currentStrings()
        if (currentItem != null) {
            val newQty = currentItem.quantity + qty
            if (qty > 0.0 && newQty > latestStock + 1e-6) {
                _uiState.value = _uiState.value.copy(
                    lastSuccessMessage = "⚠️ ${st.msgInsufficientStock}: ${product.localizedName(st.code)} (${st.invStockLabel}: ${BillItemsCodec.formatQuantity(latestStock)})".toEnglishDigits()
                )
                return
            }
            if (newQty > 1e-6) {
                val activeUnit = currentItem.effectiveUnit
                val hasCustomDisplay = currentItem.displayUnitLabel.isNotBlank() || currentItem.selectedUnit.isNotBlank()
                if (hasCustomDisplay) {
                    val (dispQty, dispUnit) = BillingUnitCatalog.buildDisplayForBaseQuantity(newQty, activeUnit)
                    currentMap[product.id] = currentItem.copy(
                        quantity = newQty,
                        displayQuantity = dispQty,
                        displayUnitLabel = dispUnit
                    )
                } else {
                    currentMap[product.id] = currentItem.copy(
                        quantity = newQty,
                        displayQuantity = newQty
                    )
                }
            } else {
                currentMap.remove(product.id)
            }
        } else if (qty > 0) {
            if (latestStock <= 0.0 || qty > latestStock + 1e-6) {
                _uiState.value = _uiState.value.copy(
                    lastSuccessMessage = "⚠️ ${st.msgInsufficientStock}: ${product.localizedName(st.code)} (${st.invStockLabel}: ${BillItemsCodec.formatQuantity(latestStock)})".toEnglishDigits()
                )
                return
            }
            val (dispQty, dispUnit) = BillingUnitCatalog.buildDisplayForBaseQuantity(qty, product.unit)
            currentMap[product.id] = CartItem(
                product = product,
                quantity = qty,
                selectedUnit = product.unit,
                displayQuantity = dispQty,
                displayUnitLabel = dispUnit
            )
        }
        applyUpdatedCartState(currentMap)
    }

    /**
     * Directly sets an exact base-unit quantity (e.g. 0.5 kg for 500 g, 0.25 Litre for 250 ml,
     * or 25.0 kg / 125.0 kg) for a product in the cart with 1e-6 stock tolerance, automatic
     * base-unit rate math, category discount recalculation, and draft persistence.
     */
    fun setCartItemQuantity(product: ProductItem, exactQty: Double) {
        val currentMap = _uiState.value.cartItems.toMutableMap()
        if (exactQty <= 1e-6) {
            currentMap.remove(product.id)
            applyUpdatedCartState(currentMap)
            return
        }
        val latestStock = allProducts.value.firstOrNull { it.id == product.id }?.stock ?: product.stock
        val st = currentStrings()
        if (latestStock <= 0.0 || exactQty > latestStock + 1e-6) {
            _uiState.value = _uiState.value.copy(
                lastSuccessMessage = "⚠️ ${st.msgInsufficientStock}: ${product.localizedName(st.code)} (${st.invStockLabel}: ${BillItemsCodec.formatQuantity(latestStock)} ${st.localizedUnit(product.unit)})".toEnglishDigits()
            )
            return
        }
        val activeUnit = currentMap[product.id]?.effectiveUnit?.ifBlank { product.unit } ?: product.unit
        val (dispQty, dispUnit) = BillingUnitCatalog.buildDisplayForBaseQuantity(exactQty, activeUnit)
        currentMap[product.id] = CartItem(
            product = product,
            quantity = exactQty,
            selectedUnit = activeUnit,
            displayQuantity = dispQty,
            displayUnitLabel = dispUnit
        )
        applyUpdatedCartState(currentMap)
    }

    fun updateCartItemUnitAndQuantity(
        product: ProductItem,
        selectedUnit: String,
        baseQuantity: Double,
        displayQuantity: Double,
        displayUnitLabel: String
    ) {
        val currentMap = _uiState.value.cartItems.toMutableMap()
        val latestStock = allProducts.value.firstOrNull { it.id == product.id }?.stock ?: product.stock
        val st = currentStrings()
        if (baseQuantity <= 1e-6) {
            currentMap.remove(product.id)
            applyUpdatedCartState(currentMap)
            return
        }
        if (latestStock <= 0.0 || baseQuantity > latestStock + 1e-6) {
            _uiState.value = _uiState.value.copy(
                lastSuccessMessage = "⚠️ ${st.msgInsufficientStock}: ${product.localizedName(st.code)} (${st.invStockLabel}: ${BillItemsCodec.formatQuantity(latestStock)} ${st.localizedUnit(product.unit)})".toEnglishDigits()
            )
            return
        }
        val cleanSelectedUnit = selectedUnit.trim().ifBlank { product.unit.trim() }
        val cleanDisplayUnit = displayUnitLabel.trim().ifBlank { BillingUnitCatalog.shortUnitLabel(cleanSelectedUnit) }
        currentMap[product.id] = CartItem(
            product = product,
            quantity = baseQuantity,
            selectedUnit = cleanSelectedUnit,
            displayQuantity = if (displayQuantity > 0.0) displayQuantity else baseQuantity,
            displayUnitLabel = cleanDisplayUnit
        )
        applyUpdatedCartState(currentMap)
    }

    private fun applyUpdatedCartState(currentMap: Map<Long, CartItem>) {
        val newCartSum = currentMap.values.sumOf { it.totalCost }
        val updatedQuickAmt = if (newCartSum > 0.0) newCartSum else _uiState.value.quickCollectAmount
        val updatedQuickText = if (newCartSum > 0.0) {
            if (newCartSum % 1.0 == 0.0) newCartSum.toInt().toString() else String.format(Locale.US, "%.2f", newCartSum)
        } else _uiState.value.quickCollectInputText
        val cur = _uiState.value
        val (nextDiscount, nextDiscountText, nextOverride, nextAutoApplied) = when {
            currentMap.isEmpty() -> listOf(0.0, "", false, false)
            cur.isDiscountManuallyOverridden -> listOf(cur.draftDiscountAmount, cur.draftDiscountInputText, true, false)
            else -> {
                val autoSummary = CategoryDiscountCatalog.calculateCartDiscount(currentMap.values, cur.categoryDiscountRules)
                listOf(
                    autoSummary.totalAutoDiscount,
                    formatDiscountString(autoSummary.totalAutoDiscount),
                    false,
                    autoSummary.totalAutoDiscount > 0.0
                )
            }
        }
        _uiState.value = cur.copy(
            cartItems = currentMap,
            quickCollectAmount = updatedQuickAmt,
            quickCollectInputText = updatedQuickText.toEnglishDigits(),
            draftDiscountAmount = nextDiscount as Double,
            draftDiscountInputText = (nextDiscountText as String).toEnglishDigits(),
            isDiscountManuallyOverridden = nextOverride as Boolean,
            isAutoCategoryDiscountApplied = nextAutoApplied as Boolean,
            hasPendingBill = currentMap.isNotEmpty() || cur.pendingBillCustomerName.isNotBlank() || cur.pendingBillNotes.isNotBlank()
        )
        persistCurrentDraftAsync()
    }

    fun removeFromCart(productId: Long) {
        val currentMap = _uiState.value.cartItems.toMutableMap()
        currentMap.remove(productId)
        val newCartSum = currentMap.values.sumOf { it.totalCost }
        val cur = _uiState.value
        val (nextDiscount, nextDiscountText, nextOverride, nextAutoApplied) = when {
            currentMap.isEmpty() -> listOf(0.0, "", false, false)
            cur.isDiscountManuallyOverridden -> listOf(cur.draftDiscountAmount, cur.draftDiscountInputText, true, false)
            else -> {
                val autoSummary = CategoryDiscountCatalog.calculateCartDiscount(currentMap.values, cur.categoryDiscountRules)
                listOf(
                    autoSummary.totalAutoDiscount,
                    formatDiscountString(autoSummary.totalAutoDiscount),
                    false,
                    autoSummary.totalAutoDiscount > 0.0
                )
            }
        }
        _uiState.value = cur.copy(
            cartItems = currentMap,
            quickCollectAmount = if (newCartSum > 0.0) newCartSum else cur.quickCollectAmount,
            quickCollectInputText = if (newCartSum > 0.0) {
                (if (newCartSum % 1.0 == 0.0) newCartSum.toInt().toString() else String.format(Locale.US, "%.2f", newCartSum)).toEnglishDigits()
            } else cur.quickCollectInputText,
            draftDiscountAmount = nextDiscount as Double,
            draftDiscountInputText = (nextDiscountText as String).toEnglishDigits(),
            isDiscountManuallyOverridden = nextOverride as Boolean,
            isAutoCategoryDiscountApplied = nextAutoApplied as Boolean,
            hasPendingBill = currentMap.isNotEmpty() || cur.pendingBillCustomerName.isNotBlank() || cur.pendingBillNotes.isNotBlank()
        )
        persistCurrentDraftAsync()
    }

    fun confirmBillToPos(
        customerName: String = "",
        manualAmount: Double? = null,
        notes: String = "",
        openUdharDialogAfterRedirect: Boolean = false,
        customerPhone: String = _uiState.value.pendingBillCustomerPhone,
        partyId: Long? = _uiState.value.pendingBillPartyId,
        partyType: String = _uiState.value.pendingBillPartyType
    ) {
        val st = currentStrings()
        val productsById = allProducts.value.associateBy { it.id }
        val deficientItem = _uiState.value.cartItems.values.firstOrNull { item ->
            val available = productsById[item.product.id]?.stock ?: item.product.stock
            available <= 0.0 || item.quantity > available + 1e-6
        }
        if (deficientItem != null) {
            val available = productsById[deficientItem.product.id]?.stock ?: deficientItem.product.stock
            _uiState.value = _uiState.value.copy(
                lastSuccessMessage = "⚠️ ${st.msgInsufficientStock}: ${deficientItem.product.localizedName(st.code)} (${st.invStockLabel}: ${BillItemsCodec.formatQuantity(available)})".toEnglishDigits()
            )
            return
        }

        val cartTotal = _uiState.value.cartItems.values.sumOf { it.totalCost }
        val finalTotal = when {
            cartTotal > 0.0 -> cartTotal
            manualAmount != null && manualAmount > 0.0 -> manualAmount
            else -> _uiState.value.quickCollectAmount
        }
        val cleanCustomer = customerName.trim()
        val cleanPhone = customerPhone.trim()
        val cleanNotes = notes.trim()
        val resolvedPartyType = if (partyId != null) partyType.trim().ifBlank { "CUSTOMER" } else ""
        val formattedText = if (finalTotal > 0.0) {
            if (finalTotal % 1.0 == 0.0) finalTotal.toInt().toString() else String.format(Locale.US, "%.2f", finalTotal)
        } else _uiState.value.quickCollectInputText

        val current = _uiState.value.currentScreen
        val targetScreen = if (current == AppScreen.SPLASH || current == AppScreen.AUTH_REGISTRATION || current == AppScreen.HOME) {
            AppScreen.DASHBOARD
        } else {
            current
        }
        _uiState.value = _uiState.value.copy(
            quickCollectAmount = if (finalTotal > 0.0) finalTotal else _uiState.value.quickCollectAmount,
            quickCollectInputText = formattedText.toEnglishDigits(),
            pendingBillCustomerName = cleanCustomer,
            pendingBillCustomerPhone = cleanPhone,
            pendingBillPartyId = partyId,
            pendingBillPartyType = resolvedPartyType,
            pendingBillNotes = cleanNotes,
            selectedPaymentMode = if (openUdharDialogAfterRedirect) "ઉધાર" else _uiState.value.selectedPaymentMode,
            hasPendingBill = finalTotal > 0.0 || _uiState.value.cartItems.isNotEmpty(),
            isSellModalOpen = false,
            isUdharEntryDialogOpen = openUdharDialogAfterRedirect,
            currentScreen = targetScreen,
            lastSuccessMessage = if (!openUdharDialogAfterRedirect && finalTotal > 0.0) {
                "🧾 ₹${finalTotal.toInt()} • ${st.msgBillReadyPos}".toEnglishDigits()
            } else _uiState.value.lastSuccessMessage
        )
        persistCurrentDraftAsync(transactionType = if (openUdharDialogAfterRedirect) "UDHAR" else "SELL")
    }

    fun confirmBillAndGenerateQr() {
        confirmBillToPos(
            customerName = _uiState.value.pendingBillCustomerName,
            notes = _uiState.value.pendingBillNotes,
            customerPhone = _uiState.value.pendingBillCustomerPhone,
            partyId = _uiState.value.pendingBillPartyId,
            partyType = _uiState.value.pendingBillPartyType
        )
    }

    fun openBuyModal() {
        if (!requirePermission(RbacPolicy.PERM_STOCK_MANAGE)) return
        _uiState.value = _uiState.value.copy(isBuyModalOpen = true)
    }

    fun closeBuyModal() {
        _uiState.value = _uiState.value.copy(isBuyModalOpen = false)
    }

    fun processStockIn(
        productName: String,
        category: String,
        costPrice: Double,
        sellPrice: Double,
        quantity: Double,
        unit: String,
        existingProductId: Long? = null,
        supplierName: String = "",
        supplierPhone: String = "",
        notes: String = "",
        supplierId: Long? = null,
        isCreditPurchase: Boolean = false,
        gstPercent: Double = 0.0,
        taxIncluded: Boolean = true,
        hsnCode: String = ""
    ) {
        if (!requirePermission(RbacPolicy.PERM_STOCK_MANAGE)) return
        if (productName.isBlank() || quantity <= 0.0) return
        viewModelScope.launch {
            purchaseSubmissionMutex.withLock {
                val result = repository.processPurchaseAtomic(
                    productName = productName,
                    category = category,
                    costPrice = costPrice,
                    sellPrice = sellPrice,
                    quantity = quantity,
                    unit = unit,
                    existingProductId = existingProductId,
                    supplierName = supplierName,
                    supplierPhone = supplierPhone,
                    notes = notes,
                    supplierId = supplierId,
                    isCreditPurchase = isCreditPurchase
                )
                val savedProduct = result.product
                if (savedProduct != null && (gstPercent > 0.0 || hsnCode.isNotBlank())) {
                    saveProductTaxMeta(
                        ProductTaxMeta(
                            itemKey = ProductTaxMeta.buildNameKey(savedProduct.nameGu, savedProduct.category),
                            productId = savedProduct.id,
                            gstPercent = gstPercent.coerceIn(0.0, 100.0),
                            taxIncluded = taxIncluded,
                            hsnCode = hsnCode.trim().uppercase(Locale.ENGLISH),
                            primaryUnit = unit
                        ),
                        productId = savedProduct.id
                    )
                }
                val resolvedMeta = savedProduct?.let { TaxCalculator.resolveProductMeta(it, _uiState.value.productTaxMap) }
                val effectivePurchaseGst = when {
                    gstPercent > 0.0 -> gstPercent
                    resolvedMeta != null && resolvedMeta.gstPercent > 0.0 -> resolvedMeta.gstPercent
                    else -> 0.0
                }
                if (effectivePurchaseGst > 0.0) {
                    val taxCfg = _uiState.value.storeTaxConfig
                    val line = TaxCalculator.calculateLineTax(
                        productId = savedProduct?.id ?: 0L,
                        name = productName,
                        hsnCode = hsnCode.ifBlank { resolvedMeta?.hsnCode.orEmpty() },
                        unit = unit,
                        quantity = quantity,
                        unitRate = costPrice,
                        lineNetAmountBeforeExtraTax = result.transaction.amount,
                        gstPercent = effectivePurchaseGst,
                        taxIncluded = taxIncluded,
                        isInterState = taxCfg.isInterState
                    )
                    val rec = TransactionTaxRecord(
                        txKey = result.transaction.upiRef,
                        invoiceNumber = "",
                        taxableAmount = line.taxableAmount,
                        cgstAmount = line.cgstAmount,
                        sgstAmount = line.sgstAmount,
                        igstAmount = line.igstAmount,
                        totalGstAmount = line.gstAmount,
                        gstRateSummary = GstTaxCatalog.formatRate(effectivePurchaseGst),
                        isInterState = taxCfg.isInterState,
                        itemLines = listOf(line)
                    )
                    saveTransactionTaxRecord(result.transaction, rec)
                }
                val mId = cloudMerchantId()
                supabaseSyncManager.pushTransactionToCloud(mId, result.transaction)
                result.product?.let { supabaseSyncManager.pushProductToCloud(mId, it) }
                result.movement?.let { supabaseSyncManager.pushStockMovementToCloud(mId, it) }
                result.supplier?.let { supabaseSyncManager.pushSupplierToCloud(mId, it) }
                val st = currentStrings()
                _uiState.value = _uiState.value.copy(
                    isBuyModalOpen = false,
                    lastSuccessMessage = "$productName ($quantity $unit) • ${st.msgStockInSaved}".toEnglishDigits()
                )
            }
        }
    }

    // ==================== INVENTORY (RBAC ENFORCED) ====================
    fun adjustStock(productId: Long, delta: Double) {
        if (!requirePermission(RbacPolicy.PERM_STOCK_MANAGE)) return
        viewModelScope.launch {
            val res = repository.adjustStockAtomic(productId, delta)
            if (res != null) {
                val mId = cloudMerchantId()
                res.product?.let { supabaseSyncManager.pushProductToCloud(mId, it) }
                res.movement?.let { supabaseSyncManager.pushStockMovementToCloud(mId, it) }
            }
        }
    }

    fun addNewProduct(
        product: ProductItem,
        taxMeta: ProductTaxMeta? = null
    ) {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_CREATE)) return
        val registeredShop = _uiState.value.merchantProfile.category
        val resolvedItemCategory = ShopCategoryCatalog.resolveItemCategoryForShopType(
            rawCategory = product.category,
            shopType = registeredShop
        )
        val safeProduct = product.copy(category = resolvedItemCategory)
        viewModelScope.launch {
            val insertedId = repository.insertProduct(safeProduct)
            if (taxMeta != null) {
                saveProductTaxMeta(
                    meta = taxMeta.copy(
                        itemKey = ProductTaxMeta.buildNameKey(safeProduct.nameGu, safeProduct.category),
                        productId = insertedId,
                        primaryUnit = safeProduct.unit
                    ),
                    productId = insertedId
                )
            }
            supabaseSyncManager.pushProductToCloud(cloudMerchantId(), safeProduct.copy(id = insertedId))
            _uiState.value = _uiState.value.copy(
                isAddItemSheetOpen = false,
                pendingAddItemBarcode = "",
                pendingAddItemMultiPack = false,
                pendingAddItemTriggerScreen = ""
            )
        }
    }

    /**
     * Batch-creates Multi-Brand / Multi-Pack items STRICTLY inside the logged-in merchant's
     * personal scope (`activeMerchantScopeKey` / `cloudMerchantId()`).
     *
     * Isolation guarantees:
     * - Enforces `RbacPolicy.PERM_PRODUCTS_CREATE` and `ShopCategoryCatalog` shop-type boundaries.
     * - Inserts only into merchant-scoped Room `products`, `ProductTaxMeta`, and (when created from
     *   Item List) `merchant_custom_catalog_items` + merchant cloud endpoints.
     * - NEVER mutates `globalShopCatalogItems` and NEVER invokes `upsertGlobalShopCatalogItems`.
     */
    fun addMerchantBatchProductsAndCatalogItems(
        items: List<RichAddItemResult>,
        saveToCustomCatalog: Boolean = false,
        triggeringScreen: String = ""
    ): Pair<Boolean, String> {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_CREATE)) {
            return false to currentStrings().msgPermissionDenied
        }
        val st = currentStrings()
        if (items.isEmpty()) {
            return false to st.posProductName
        }

        val registeredCat = _uiState.value.merchantProfile.category
        val regMatchedDefaults = ShopCategoryCatalog.defaultCategoryNames.filter {
            ShopCategoryCatalog.matchesCategory(registeredCat, it) || it.equals(registeredCat, ignoreCase = true)
        }
        val otherDefaults = ShopCategoryCatalog.defaultCategoryNames.filterNot { it in regMatchedDefaults }

        val scope = _uiState.value.activeMerchantScopeKey.ifBlank { repository.currentScopeKey() }
        val merchantId = cloudMerchantId()

        val existingProductNames = allProducts.value
            .map { it.nameGu.trim().lowercase(Locale.ENGLISH) }
            .toMutableSet()
        val existingCustomList = _uiState.value.customCatalogItems.toMutableList()
        val existingCustomKeys = existingCustomList
            .map { "${it.nameGu.trim().lowercase(Locale.ENGLISH)}|${it.category.trim().lowercase(Locale.ENGLISH)}" }
            .toMutableSet()

        var updatedCustomCats = _uiState.value.customInventoryCategories
        val productsToInsert = mutableListOf<Pair<ProductItem, ProductTaxMeta>>()
        val customItemsToPersist = mutableListOf<ShopCatalogItem>()
        val nowBase = System.currentTimeMillis()
        var savedCount = 0

        items.forEachIndexed { idx, res ->
            val cleanNameGu = res.nameGu.trim()
            if (cleanNameGu.isBlank() || res.sellPrice <= 0.0) return@forEachIndexed
            val cleanNameEn = res.nameEn.trim().ifBlank { cleanNameGu }
            val requestedCat = ShopCategoryCatalog.resolveItemCategoryForShopType(
                rawCategory = res.category,
                shopType = registeredCat,
                globalItemCategories = _uiState.value.globalShopItemCategories
            )

            // Strictly enforce registered shop-type boundary (zero cross-shop leakage)
            if (otherDefaults.any { ShopCategoryCatalog.matchesCategory(requestedCat, it) }) {
                return false to "${st.itemListShopOnlyBadge}: ${st.localizedShopCategory(registeredCat)}"
            }

            if (!ShopCategoryCatalog.belongsToRegisteredShop(
                    productCategory = requestedCat,
                    registeredShopCategory = registeredCat,
                    customSubCategories = updatedCustomCats,
                    globalItemCategories = _uiState.value.globalShopItemCategories
                )
            ) {
                updatedCustomCats = (updatedCustomCats + requestedCat).distinct()
                saveCustomCategoriesToPrefs(updatedCustomCats)
            }

            val cleanUnit = res.primaryUnit.trim().ifBlank { "નંગ (pcs)" }
            val cleanBarcode = HardwareBarcodeScanBuffer.normalizeBarcodeInput(res.barcode)
            val cleanHsn = res.hsnCode.trim().uppercase(Locale.ENGLISH)
            val lowerName = cleanNameGu.lowercase(Locale.ENGLISH)
            val customKey = "$lowerName|${requestedCat.lowercase(Locale.ENGLISH)}"

            var catalogItemId: String? = null
            var savedThisEntry = false

            if (saveToCustomCatalog) {
                if (existingCustomKeys.add(customKey)) {
                    val customItem = ShopCatalogItem(
                        id = "custom_${nowBase + idx}_${cleanNameGu.hashCode().toString().replace("-", "n")}",
                        nameGu = cleanNameGu,
                        nameEn = cleanNameEn,
                        category = requestedCat,
                        sellPrice = res.sellPrice.coerceAtLeast(0.0),
                        costPrice = res.costPrice.coerceAtLeast(0.0),
                        unit = cleanUnit,
                        defaultStock = res.openingStock.takeIf { it > 0.0 } ?: 10.0,
                        minStockAlert = res.lowStockAlert.coerceAtLeast(0.0),
                        isCustom = true,
                        gstPercent = res.gstPercent.coerceIn(0.0, 100.0),
                        taxIncluded = res.taxIncluded,
                        hsnCode = cleanHsn,
                        secondaryUnit = res.secondaryUnit.trim(),
                        conversionRate = res.conversionRate.coerceAtLeast(0.0001),
                        openingStockDateMillis = res.openingStockDateMillis,
                        photoUri = res.photoUri.trim(),
                        shopType = registeredCat.trim(),
                        barcode = cleanBarcode
                    )
                    catalogItemId = customItem.id
                    existingCustomList.add(customItem)
                    customItemsToPersist.add(customItem)
                    savedThisEntry = true
                }
            }

            val shouldAddToInventory = !saveToCustomCatalog || res.alsoAddToInventory
            if (shouldAddToInventory && existingProductNames.add(lowerName)) {
                val product = ProductItem(
                    nameGu = cleanNameGu,
                    nameEn = cleanNameEn,
                    category = requestedCat,
                    sellPrice = res.sellPrice.coerceAtLeast(0.0),
                    costPrice = res.costPrice.coerceAtLeast(0.0),
                    stock = res.openingStock.coerceAtLeast(0.0),
                    unit = cleanUnit,
                    minStockAlert = res.lowStockAlert.coerceAtLeast(0.0),
                    catalogItemId = catalogItemId,
                    gstPercent = res.gstPercent.coerceIn(0.0, 100.0),
                    hsnCode = cleanHsn,
                    secondaryUnit = res.secondaryUnit.trim(),
                    barcode = cleanBarcode,
                    merchantScopeKey = scope
                )
                val taxMeta = ProductTaxMeta(
                    itemKey = ProductTaxMeta.buildNameKey(cleanNameGu, requestedCat),
                    productId = 0L,
                    gstPercent = res.gstPercent.coerceIn(0.0, 100.0),
                    taxIncluded = res.taxIncluded,
                    hsnCode = cleanHsn,
                    primaryUnit = cleanUnit,
                    secondaryUnit = res.secondaryUnit.trim(),
                    conversionRate = res.conversionRate.coerceAtLeast(0.0001),
                    openingStockDateMillis = res.openingStockDateMillis,
                    photoUri = res.photoUri.trim()
                )
                productsToInsert.add(product to taxMeta)
                savedThisEntry = true
            }

            if (savedThisEntry) {
                savedCount++
            }
        }

        if (savedCount == 0) {
            return false to "આ નામની બધી આઇટમ્સ પહેલેથી મોજૂદ છે"
        }

        if (customItemsToPersist.isNotEmpty()) {
            saveCustomCatalogItemsForScope(scope, existingCustomList)
            customItemsToPersist.forEach { cItem ->
                saveProductTaxMeta(cItem.toProductTaxMeta(), productId = 0L)
                supabaseSyncManager.pushCustomCatalogItemToCloud(merchantId, cItem, isUpdate = false)
            }
        }

        val resolvedTriggerScreen = triggeringScreen.trim()
            .ifBlank { _uiState.value.pendingAddItemTriggerScreen.trim() }
            .ifBlank { _uiState.value.currentScreen.name }
        val variantSummary = (
            productsToInsert.map { it.first.nameGu } +
                customItemsToPersist.map { it.nameGu }
            )
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(3)
            .joinToString(", ")

        viewModelScope.launch {
            customItemsToPersist.forEach { cItem ->
                repository.upsertMerchantCatalogItem(cItem, scope)
            }
            productsToInsert.forEach { (prod, meta) ->
                val insertedId = repository.insertProduct(prod)
                saveProductTaxMeta(
                    meta = meta.copy(
                        itemKey = ProductTaxMeta.buildNameKey(prod.nameGu, prod.category),
                        productId = insertedId,
                        primaryUnit = prod.unit
                    ),
                    productId = insertedId
                )
                supabaseSyncManager.pushProductToCloud(merchantId, prod.copy(id = insertedId))
            }
            // Record merchant-private local SQLite audit log for every batch product creation event
            repository.recordBatchProductAuditLog(
                merchantId = merchantId,
                variantsCreated = savedCount,
                triggeringScreen = resolvedTriggerScreen,
                itemSummary = variantSummary,
                savedToCustomCatalog = saveToCustomCatalog,
                createdAt = nowBase
            )
        }

        val updatedProfile = _uiState.value.merchantProfile.copy(customInventoryCategories = updatedCustomCats)
        val successMsg = "✅ $savedCount આઇટમ્સ તમારા એકાઉન્ટમાં સેવ થઈ ગઈ"
        _uiState.value = _uiState.value.copy(
            customCatalogItems = if (customItemsToPersist.isNotEmpty()) existingCustomList else _uiState.value.customCatalogItems,
            customInventoryCategories = updatedCustomCats,
            merchantProfile = updatedProfile,
            isAddItemSheetOpen = false,
            pendingAddItemBarcode = "",
            pendingAddItemMultiPack = false,
            pendingAddItemTriggerScreen = "",
            lastSuccessMessage = successMsg
        )
        return true to successMsg
    }

    /**
     * Merchant-only read accessor for local SQLite batch product creation audit logs.
     * Enforces active authenticated merchant scope and denies access when unauthenticated
     * or while operating purely in Super Admin console context without a merchant membership.
     */
    suspend fun getMerchantBatchProductAuditLogs(): List<com.MyPay.pos.data.model.BatchProductAuditLogEntity> {
        val st = _uiState.value
        val activeScope = st.activeMerchantScopeKey.trim()
        val hasMerchantIdentity = st.isAuthenticated &&
            st.activeMembership != null &&
            activeScope.isNotBlank() &&
            activeScope != DEFAULT_SCOPE_KEY &&
            st.currentScreen != AppScreen.SUPER_ADMIN
        if (!hasMerchantIdentity) return emptyList()
        return repository.getBatchProductAuditLogs()
    }

    /**
     * Resolves a scanned barcode/SKU against the active merchant's inventory (exact normalized
     * barcode match first, then itemCode/SKU fallback).
     */
    fun findProductByBarcode(rawCode: String): ProductItem? {
        val clean = HardwareBarcodeScanBuffer.normalizeBarcodeInput(rawCode)
        if (clean.isBlank()) return null
        val state = _uiState.value
        val all = allProducts.value
        val shopScoped = all.filter {
            ShopCategoryCatalog.belongsToRegisteredShop(
                productCategory = it.category,
                registeredShopCategory = state.merchantProfile.category,
                customSubCategories = state.customInventoryCategories,
                globalItemCategories = state.globalShopItemCategories
            )
        }
        return HardwareBarcodeScanBuffer.findMatchingProduct(shopScoped, clean)
            ?: HardwareBarcodeScanBuffer.findMatchingProduct(all, clean)
    }

    /**
     * Resolves a scanned barcode/SKU against the shop-scoped catalog list.
     */
    fun findCatalogItemByBarcode(rawCode: String): ShopCatalogItem? {
        val clean = HardwareBarcodeScanBuffer.normalizeBarcodeInput(rawCode)
        if (clean.isBlank()) return null
        val catalog = getShopScopedCatalogItems()
        return catalog.firstOrNull { item ->
            val b = HardwareBarcodeScanBuffer.normalizeBarcodeInput(item.barcode)
            b.isNotBlank() && b.equals(clean, ignoreCase = true)
        } ?: catalog.firstOrNull { item ->
            val sku = HardwareBarcodeScanBuffer.normalizeBarcodeInput(item.itemCode)
            sku.isNotBlank() && sku.equals(clean, ignoreCase = true)
        }
    }

    /**
     * Opens the Add Inventory Item flow pre-filled with a scanned barcode (e.g. when a merchant
     * scans an unknown packet barcode during billing and taps "+ આ બારકોડથી નવી આઇટમ ઉમેરો").
     */
    fun openAddInventoryItemWithBarcode(rawCode: String) {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_CREATE)) return
        val clean = HardwareBarcodeScanBuffer.normalizeBarcodeInput(rawCode)
        _uiState.value = _uiState.value.copy(
            isSellModalOpen = false,
            currentScreen = AppScreen.INVENTORY,
            pendingAddItemBarcode = clean,
            pendingAddItemMultiPack = false,
            pendingAddItemTriggerScreen = "POS_SELL_SCAN",
            isAddItemSheetOpen = true
        )
    }

    /**
     * Opens the Add Inventory Item dialog directly with Multi-Brand & Multi-Pack mode pre-enabled
     * (strictly merchant-scoped; used from Inventory top action bar and PosBuyModal shortcut).
     */
    fun openAddInventoryItemWithMultiPack(triggeringScreen: String = "POS_BUY_MODAL") {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_CREATE)) return
        _uiState.value = _uiState.value.copy(
            isBuyModalOpen = false,
            isSellModalOpen = false,
            currentScreen = AppScreen.INVENTORY,
            pendingAddItemBarcode = "",
            pendingAddItemMultiPack = true,
            pendingAddItemTriggerScreen = triggeringScreen.trim().ifBlank { "POS_BUY_MODAL" },
            isAddItemSheetOpen = true
        )
    }

    fun updateSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(inventorySearchQuery = query)
    }

    fun setInventoryFilterTab(tab: String) {
        _uiState.value = _uiState.value.copy(inventoryFilterTab = tab)
    }

    fun setInventoryCategoryFilter(category: String) {
        _uiState.value = _uiState.value.copy(selectedInventoryCategory = category)
    }

    fun getAllShopCategories(): List<String> {
        return (ShopCategoryCatalog.defaultCategoryNames + _uiState.value.customInventoryCategories).distinct()
    }

    fun addCustomInventoryCategory(
        rawName: String,
        selectAsFilter: Boolean = true
    ): Pair<Boolean, String> {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_CREATE)) {
            return false to currentStrings().msgPermissionDenied
        }
        val st = currentStrings()
        val clean = rawName.trim()
        if (clean.isBlank()) return false to st.msgCategoryNameRequired
        val existingAll = getAllShopCategories()
        val matchedExisting = existingAll.firstOrNull { it.equals(clean, ignoreCase = true) }
        if (matchedExisting != null) {
            if (selectAsFilter) {
                _uiState.value = _uiState.value.copy(
                    selectedInventoryCategory = matchedExisting,
                    lastSuccessMessage = "'$matchedExisting' • ${st.msgCategoryExists}"
                )
            }
            return true to matchedExisting
        }

        val updatedCustom = (_uiState.value.customInventoryCategories + clean).distinct()
        saveCustomCategoriesToPrefs(updatedCustom)
        val updatedProfile = _uiState.value.merchantProfile.copy(customInventoryCategories = updatedCustom)
        _uiState.value = _uiState.value.copy(
            merchantProfile = updatedProfile,
            customInventoryCategories = updatedCustom,
            selectedInventoryCategory = if (selectAsFilter) clean else _uiState.value.selectedInventoryCategory,
            lastSuccessMessage = "✅ '$clean' • ${st.msgCategoryAdded}"
        )
        supabaseSyncManager.pushMerchantProfileSafeToCloud(cloudMerchantId(), updatedProfile)
        return true to clean
    }

    fun setAddItemSheetOpen(
        open: Boolean,
        startInMultiPack: Boolean = false,
        triggeringScreen: String = ""
    ) {
        if (open && !requirePermission(RbacPolicy.PERM_PRODUCTS_CREATE)) return
        _uiState.value = _uiState.value.copy(
            isAddItemSheetOpen = open,
            pendingAddItemBarcode = if (open) _uiState.value.pendingAddItemBarcode else "",
            pendingAddItemMultiPack = if (open) startInMultiPack else false,
            pendingAddItemTriggerScreen = if (open) triggeringScreen.trim().ifBlank { _uiState.value.currentScreen.name } else ""
        )
    }

    private fun shopCatalogPrefKey(scopeKey: String): String {
        val clean = scopeKey.trim().ifBlank { DEFAULT_SCOPE_KEY }
        return "shop_catalog_custom_items::$clean"
    }

    private fun loadCustomCatalogItemsForScope(scopeKey: String): List<ShopCatalogItem> {
        val raw = prefs.getString(shopCatalogPrefKey(scopeKey), null).orEmpty()
        return ShopMasterCatalog.decodeCustomItemsJson(raw)
    }

    private fun saveCustomCatalogItemsForScope(
        scopeKey: String,
        items: List<ShopCatalogItem>
    ) {
        prefs.edit()
            .putString(shopCatalogPrefKey(scopeKey), ShopMasterCatalog.encodeCustomItemsJson(items))
            .apply()
    }

    fun openItemListScreen() {
        _uiState.value = _uiState.value.copy(
            itemListSearchQuery = "",
            itemListSelectedCategory = "ALL"
        )
        navigateTo(AppScreen.ITEM_LIST)
    }

    fun updateItemListSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(itemListSearchQuery = query)
    }

    fun setItemListCategoryFilter(category: String) {
        _uiState.value = _uiState.value.copy(itemListSelectedCategory = category)
    }

    fun getShopScopedCatalogItems(): List<ShopCatalogItem> {
        val state = _uiState.value
        return ShopMasterCatalog.buildShopScopedItemList(
            registeredShopCategory = state.merchantProfile.category,
            customCatalogItems = state.customCatalogItems,
            customSubCategories = state.customInventoryCategories,
            globalCloudCatalogItems = state.globalShopCatalogItems
        )
    }

    fun addCustomItemToCatalogList(
        nameGu: String,
        nameEn: String = "",
        category: String,
        sellPrice: Double,
        costPrice: Double = 0.0,
        unit: String = "નંગ (Pcs)",
        defaultStock: Double = 10.0,
        minStockAlert: Double = 5.0,
        alsoAddToInventory: Boolean = false,
        gstPercent: Double = 0.0,
        taxIncluded: Boolean = true,
        hsnCode: String = "",
        secondaryUnit: String = "",
        conversionRate: Double = 1.0,
        openingStockDateMillis: Long = 0L,
        photoUri: String = "",
        barcode: String = ""
    ): Pair<Boolean, String> {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_CREATE)) {
            return false to currentStrings().msgPermissionDenied
        }
        val st = currentStrings()
        val cleanNameGu = nameGu.trim()
        if (cleanNameGu.isBlank()) {
            return false to st.posProductName
        }
        val cleanNameEn = nameEn.trim().ifBlank { cleanNameGu }
        val registeredCat = _uiState.value.merchantProfile.category
        val requestedCat = ShopCategoryCatalog.resolveItemCategoryForShopType(
            rawCategory = category,
            shopType = registeredCat
        )

        // Strictly reject categories belonging to another shop type (zero cross-shop leakage)
        val regMatchedDefaults = ShopCategoryCatalog.defaultCategoryNames.filter {
            ShopCategoryCatalog.matchesCategory(registeredCat, it) || it.equals(registeredCat, ignoreCase = true)
        }
        val otherDefaults = ShopCategoryCatalog.defaultCategoryNames.filterNot { it in regMatchedDefaults }
        if (otherDefaults.any { ShopCategoryCatalog.matchesCategory(requestedCat, it) }) {
            return false to "${st.itemListShopOnlyBadge}: ${st.localizedShopCategory(registeredCat)}"
        }

        val updatedCustomCats = if (!ShopCategoryCatalog.belongsToRegisteredShop(
                productCategory = requestedCat,
                registeredShopCategory = registeredCat,
                customSubCategories = _uiState.value.customInventoryCategories,
                globalItemCategories = _uiState.value.globalShopItemCategories
            )
        ) {
            (_uiState.value.customInventoryCategories + requestedCat).distinct().also {
                saveCustomCategoriesToPrefs(it)
            }
        } else {
            _uiState.value.customInventoryCategories
        }

        val cleanUnit = unit.trim().ifBlank { "નંગ (Pcs)" }
        val newItem = ShopCatalogItem(
            id = "custom_${System.currentTimeMillis()}_${cleanNameGu.hashCode()}",
            nameGu = cleanNameGu,
            nameEn = cleanNameEn,
            category = requestedCat,
            sellPrice = sellPrice.coerceAtLeast(0.0),
            costPrice = costPrice.coerceAtLeast(0.0),
            unit = cleanUnit,
            defaultStock = defaultStock.coerceAtLeast(0.0),
            minStockAlert = minStockAlert.coerceAtLeast(0.0),
            isCustom = true,
            gstPercent = gstPercent.coerceIn(0.0, 100.0),
            taxIncluded = taxIncluded,
            hsnCode = hsnCode.trim().uppercase(Locale.ENGLISH),
            secondaryUnit = secondaryUnit.trim(),
            conversionRate = conversionRate.coerceAtLeast(0.0001),
            openingStockDateMillis = openingStockDateMillis,
            photoUri = photoUri.trim(),
            shopType = registeredCat.trim(),
            barcode = HardwareBarcodeScanBuffer.normalizeBarcodeInput(barcode)
        )

        val scope = _uiState.value.activeMerchantScopeKey.ifBlank { repository.currentScopeKey() }
        val existingCustom = _uiState.value.customCatalogItems
            .filterNot { it.nameGu.equals(cleanNameGu, ignoreCase = true) && it.category.equals(requestedCat, ignoreCase = true) }
        val updatedCatalog = existingCustom + newItem
        saveCustomCatalogItemsForScope(scope, updatedCatalog)
        viewModelScope.launch {
            repository.upsertMerchantCatalogItem(newItem, scope)
        }
        saveProductTaxMeta(newItem.toProductTaxMeta(), productId = 0L)
        supabaseSyncManager.pushCustomCatalogItemToCloud(cloudMerchantId(), newItem, isUpdate = false)

        val updatedProfile = _uiState.value.merchantProfile.copy(customInventoryCategories = updatedCustomCats)
        _uiState.value = _uiState.value.copy(
            customCatalogItems = updatedCatalog,
            customInventoryCategories = updatedCustomCats,
            merchantProfile = updatedProfile,
            lastSuccessMessage = if (!alsoAddToInventory) "✅ $cleanNameGu • ${st.msgAddedToItemList}" else _uiState.value.lastSuccessMessage
        )

        if (alsoAddToInventory) {
            addCatalogItemToInventory(
                catalogItem = newItem,
                stockQty = defaultStock,
                sellPrice = sellPrice,
                costPrice = costPrice,
                taxMeta = newItem.toProductTaxMeta()
            )
        }
        return true to cleanNameGu
    }

    fun updateCustomCatalogItem(
        itemId: String,
        nameGu: String,
        nameEn: String = "",
        category: String = "",
        sellPrice: Double,
        costPrice: Double = 0.0,
        unit: String = "નંગ (Pcs)",
        defaultStock: Double = 10.0,
        minStockAlert: Double = 5.0,
        gstPercent: Double = 0.0,
        taxIncluded: Boolean = true,
        hsnCode: String = "",
        secondaryUnit: String = "",
        conversionRate: Double = 1.0,
        openingStockDateMillis: Long = 0L,
        photoUri: String = ""
    ): Pair<Boolean, String> {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_UPDATE)) {
            return false to currentStrings().msgPermissionDenied
        }
        val st = currentStrings()
        val cleanId = itemId.trim()
        // Strictly block merchants from mutating Super Admin uploaded Global Shop-Type items
        if (_uiState.value.globalShopCatalogItems.any { it.id == cleanId }) {
            return false to "Global catalog items are read-only and cannot be modified"
        }
        val existingInCustom = _uiState.value.customCatalogItems.firstOrNull { it.id == cleanId }
        val existing = existingInCustom
            ?: getShopScopedCatalogItems().firstOrNull { it.id == cleanId }
            ?: return false to st.posProductName
        val cleanNameGu = nameGu.trim()
        if (cleanNameGu.isBlank()) {
            return false to st.posProductName
        }
        val cleanNameEn = nameEn.trim().ifBlank { cleanNameGu }
        val registeredCat = _uiState.value.merchantProfile.category
        val requestedCat = ShopCategoryCatalog.resolveItemCategoryForShopType(
            rawCategory = category.trim().ifBlank { existing.category },
            shopType = registeredCat,
            globalItemCategories = _uiState.value.globalShopItemCategories
        )

        val regMatchedDefaults = ShopCategoryCatalog.defaultCategoryNames.filter {
            ShopCategoryCatalog.matchesCategory(registeredCat, it) || it.equals(registeredCat, ignoreCase = true)
        }
        val otherDefaults = ShopCategoryCatalog.defaultCategoryNames.filterNot { it in regMatchedDefaults }
        if (otherDefaults.any { ShopCategoryCatalog.matchesCategory(requestedCat, it) }) {
            return false to "${st.itemListShopOnlyBadge}: ${st.localizedShopCategory(registeredCat)}"
        }

        val updatedCustomCats = if (!ShopCategoryCatalog.belongsToRegisteredShop(
                productCategory = requestedCat,
                registeredShopCategory = registeredCat,
                customSubCategories = _uiState.value.customInventoryCategories,
                globalItemCategories = _uiState.value.globalShopItemCategories
            )
        ) {
            (_uiState.value.customInventoryCategories + requestedCat).distinct().also {
                saveCustomCategoriesToPrefs(it)
            }
        } else {
            _uiState.value.customInventoryCategories
        }

        val updatedItem = existing.copy(
            nameGu = cleanNameGu,
            nameEn = cleanNameEn,
            category = requestedCat,
            sellPrice = sellPrice.coerceAtLeast(0.0),
            costPrice = costPrice.coerceAtLeast(0.0),
            unit = unit.trim().ifBlank { existing.unit.ifBlank { "નંગ (Pcs)" } },
            defaultStock = defaultStock.coerceAtLeast(0.0),
            minStockAlert = minStockAlert.coerceAtLeast(0.0),
            isCustom = true,
            gstPercent = gstPercent.coerceIn(0.0, 100.0),
            taxIncluded = taxIncluded,
            hsnCode = hsnCode.trim().uppercase(Locale.ENGLISH),
            secondaryUnit = secondaryUnit.trim(),
            conversionRate = conversionRate.coerceAtLeast(0.0001),
            openingStockDateMillis = openingStockDateMillis,
            photoUri = photoUri.trim(),
            updatedAt = System.currentTimeMillis(),
            shopType = existing.shopType.ifBlank { registeredCat.trim() }
        )
        val scope = _uiState.value.activeMerchantScopeKey.ifBlank { repository.currentScopeKey() }
        val updatedCatalog = if (existingInCustom != null) {
            _uiState.value.customCatalogItems.map { if (it.id == cleanId) updatedItem else it }
        } else {
            _uiState.value.customCatalogItems + updatedItem
        }
        saveCustomCatalogItemsForScope(scope, updatedCatalog)
        saveProductTaxMeta(updatedItem.toProductTaxMeta(), productId = 0L)
        viewModelScope.launch {
            // Single Source of Truth: updates merchant-private Room catalog AND propagates master fields to linked Inventory while preserving live stock
            repository.upsertMerchantCatalogItem(updatedItem, scope)
            val linkedById = repository.getProductByCatalogItemId(updatedItem.id, scope)
            val linkedProduct = linkedById ?: repository.getProductList().firstOrNull { prod ->
                (prod.nameGu.equals(existing.nameGu, ignoreCase = true) ||
                    (existing.nameEn.isNotBlank() && prod.nameEn.equals(existing.nameEn, ignoreCase = true))) &&
                    ShopCategoryCatalog.belongsToRegisteredShop(
                        productCategory = prod.category,
                        registeredShopCategory = registeredCat,
                        customSubCategories = updatedCustomCats,
                        globalItemCategories = _uiState.value.globalShopItemCategories
                    )
            }
            if (linkedProduct != null) {
                val syncedProduct = linkedProduct.copy(
                    nameGu = updatedItem.nameGu,
                    nameEn = updatedItem.nameEn,
                    category = updatedItem.category,
                    sellPrice = updatedItem.sellPrice,
                    costPrice = updatedItem.costPrice,
                    unit = updatedItem.unit,
                    minStockAlert = updatedItem.minStockAlert,
                    catalogItemId = updatedItem.id,
                    secondaryUnit = updatedItem.secondaryUnit,
                    gstPercent = updatedItem.gstPercent,
                    hsnCode = updatedItem.hsnCode,
                    itemCode = updatedItem.itemCode,
                    barcode = updatedItem.barcode,
                    description = updatedItem.description
                )
                if (syncedProduct != linkedProduct) {
                    repository.updateProduct(syncedProduct)
                }
                saveProductTaxMeta(
                    meta = updatedItem.toProductTaxMeta().copy(
                        itemKey = ProductTaxMeta.buildNameKey(syncedProduct.nameGu, syncedProduct.category),
                        productId = syncedProduct.id
                    ),
                    productId = syncedProduct.id
                )
                supabaseSyncManager.pushProductToCloud(cloudMerchantId(), syncedProduct)
            }
        }
        supabaseSyncManager.pushCustomCatalogItemToCloud(
            cloudMerchantId(),
            updatedItem,
            isUpdate = existingInCustom != null
        )
        val updatedProfile = _uiState.value.merchantProfile.copy(customInventoryCategories = updatedCustomCats)
        _uiState.value = _uiState.value.copy(
            customCatalogItems = updatedCatalog,
            customInventoryCategories = updatedCustomCats,
            merchantProfile = updatedProfile,
            lastSuccessMessage = "✅ $cleanNameGu • ${st.msgProductUpdated}"
        )
        return true to cleanNameGu
    }

    fun deleteCustomCatalogItem(itemId: String): Pair<Boolean, String> {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_DELETE)) {
            return false to currentStrings().msgPermissionDenied
        }
        val st = currentStrings()
        val cleanId = itemId.trim()
        val existing = _uiState.value.customCatalogItems.firstOrNull { it.id == cleanId }
            ?: return false to st.posProductName
        val scope = _uiState.value.activeMerchantScopeKey.ifBlank { repository.currentScopeKey() }
        val updatedCatalog = _uiState.value.customCatalogItems.filterNot { it.id == cleanId }
        saveCustomCatalogItemsForScope(scope, updatedCatalog)
        viewModelScope.launch {
            repository.deleteMerchantCatalogItem(cleanId, scope)
        }
        supabaseSyncManager.deleteCustomCatalogItemFromCloud(cloudMerchantId(), cleanId)
        _uiState.value = _uiState.value.copy(
            customCatalogItems = updatedCatalog,
            lastSuccessMessage = "${existing.localizedName(st.code)} • ${st.msgProductDeleted}"
        )
        return true to existing.nameGu
    }

    fun addCatalogItemToInventory(
        catalogItem: ShopCatalogItem,
        stockQty: Double = catalogItem.defaultStock,
        sellPrice: Double = catalogItem.sellPrice,
        costPrice: Double = catalogItem.costPrice,
        taxMeta: ProductTaxMeta? = catalogItem.toProductTaxMeta()
    ) {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_CREATE)) return
        val registeredCat = _uiState.value.merchantProfile.category
        val matchesByShopType = catalogItem.shopType.isNotBlank() &&
            ShopMasterCatalog.matchesRegisteredShopType(catalogItem.shopType, registeredCat)
        val matchesByCategory = ShopCategoryCatalog.belongsToRegisteredShop(
            productCategory = catalogItem.category,
            registeredShopCategory = registeredCat,
            customSubCategories = _uiState.value.customInventoryCategories,
            globalItemCategories = _uiState.value.globalShopItemCategories
        )
        if (!matchesByShopType && !matchesByCategory) {
            return
        }
        // If a global/scoped item introduces a new sub-category under the same shopType, register it for Inventory visibility
        val itemSubCat = catalogItem.category.trim()
        if (matchesByShopType && !matchesByCategory && itemSubCat.isNotBlank()) {
            val regMatchedDefaults = ShopCategoryCatalog.defaultCategoryNames.filter {
                ShopCategoryCatalog.matchesCategory(registeredCat, it) || it.equals(registeredCat, ignoreCase = true)
            }
            val otherDefaults = ShopCategoryCatalog.defaultCategoryNames.filterNot { it in regMatchedDefaults }
            if (otherDefaults.none { ShopCategoryCatalog.matchesCategory(itemSubCat, it) }) {
                val updatedCats = (_uiState.value.customInventoryCategories + itemSubCat).distinct()
                saveCustomCategoriesToPrefs(updatedCats)
                _uiState.value = _uiState.value.copy(
                    customInventoryCategories = updatedCats,
                    merchantProfile = _uiState.value.merchantProfile.copy(customInventoryCategories = updatedCats)
                )
            }
        }
        viewModelScope.launch {
            val st = currentStrings()
            val safeStock = stockQty.coerceAtLeast(0.0)
            val safeSell = sellPrice.coerceAtLeast(0.0)
            val safeCost = costPrice.coerceAtLeast(0.0)
            val existingList = repository.getProductList()
            val existing = existingList.firstOrNull { prod ->
                (prod.nameGu.equals(catalogItem.nameGu, ignoreCase = true) ||
                    (catalogItem.nameEn.isNotBlank() && prod.nameEn.equals(catalogItem.nameEn, ignoreCase = true))) &&
                    ShopCategoryCatalog.belongsToRegisteredShop(
                        productCategory = prod.category,
                        registeredShopCategory = registeredCat,
                        customSubCategories = _uiState.value.customInventoryCategories,
                        globalItemCategories = _uiState.value.globalShopItemCategories
                    )
            }
            val mId = cloudMerchantId()
            if (existing == null) {
                val toInsert = catalogItem.toProductItem(
                    stockOverride = safeStock,
                    sellPriceOverride = safeSell,
                    costPriceOverride = safeCost
                )
                val insertedId = repository.insertProduct(toInsert)
                taxMeta?.let {
                    saveProductTaxMeta(
                        meta = it.copy(
                            itemKey = ProductTaxMeta.buildNameKey(toInsert.nameGu, toInsert.category),
                            productId = insertedId
                        ),
                        productId = insertedId
                    )
                }
                supabaseSyncManager.pushProductToCloud(mId, toInsert.copy(id = insertedId))
                _uiState.value = _uiState.value.copy(
                    lastSuccessMessage = "✅ ${catalogItem.localizedName(st.code)} • ${st.msgAddedToInventoryFromList}"
                )
            } else {
                val updatedProduct = existing.copy(
                    sellPrice = if (safeSell > 0.0) safeSell else existing.sellPrice,
                    costPrice = if (safeCost >= 0.0) safeCost else existing.costPrice
                )
                if (updatedProduct != existing) {
                    repository.updateProduct(updatedProduct)
                }
                taxMeta?.let {
                    saveProductTaxMeta(
                        meta = it.copy(
                            itemKey = ProductTaxMeta.buildNameKey(existing.nameGu, existing.category),
                            productId = existing.id
                        ),
                        productId = existing.id
                    )
                }
                if (safeStock > 0.0) {
                    val res = repository.adjustStockAtomic(existing.id, safeStock)
                    if (res != null) {
                        res.product?.let { supabaseSyncManager.pushProductToCloud(mId, it) }
                        res.movement?.let { supabaseSyncManager.pushStockMovementToCloud(mId, it) }
                    }
                } else {
                    supabaseSyncManager.pushProductToCloud(mId, updatedProduct)
                }
                _uiState.value = _uiState.value.copy(
                    lastSuccessMessage = "✅ ${existing.localizedName(st.code)} • ${st.msgRestockDone}"
                )
            }
        }
    }

    // ==================== BULK ITEM IMPORT & MULTI-SELECT INVENTORY ADD ====================

    fun openBulkItemImportScreen() {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_CREATE)) return
        _uiState.value = _uiState.value.copy(
            bulkImportState = _uiState.value.bulkImportState.copy(
                errorMessage = null,
                lastExecutionResult = null
            )
        )
        navigateTo(AppScreen.BULK_ITEM_IMPORT)
    }

    fun generateSampleXlsxTemplateBytes(
        shopType: String = _uiState.value.merchantProfile.category
    ): ByteArray {
        return SpreadsheetCodec.generateSampleXlsxTemplateForShopType(
            shopType = shopType,
            globalItemCategories = _uiState.value.globalShopItemCategories
        )
    }

    fun generateSampleCsvTemplateText(
        shopType: String = _uiState.value.merchantProfile.category
    ): String {
        return SpreadsheetCodec.generateSampleCsvTemplateForShopType(
            shopType = shopType,
            globalItemCategories = _uiState.value.globalShopItemCategories
        )
    }

    fun loadBulkImportFromXlsx(fileName: String, inputStream: InputStream) {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_CREATE)) return
        _uiState.value = _uiState.value.copy(
            bulkImportState = _uiState.value.bulkImportState.copy(
                isLoading = true,
                errorMessage = null,
                lastExecutionResult = null
            )
        )
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val rows = SpreadsheetCodec.parseXlsx(inputStream)
                buildAndPublishBulkPreview(
                    fileName = fileName.ifBlank { "items_import.xlsx" },
                    sourceType = BulkImportSourceType.XLSX,
                    rows = rows
                )
            } catch (e: Throwable) {
                _uiState.value = _uiState.value.copy(
                    bulkImportState = _uiState.value.bulkImportState.copy(
                        isLoading = false,
                        errorMessage = e.message ?: "Unable to read Excel (.xlsx) file"
                    )
                )
            }
        }
    }

    fun loadBulkImportFromCsv(fileName: String, inputStream: InputStream) {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_CREATE)) return
        _uiState.value = _uiState.value.copy(
            bulkImportState = _uiState.value.bulkImportState.copy(
                isLoading = true,
                errorMessage = null,
                lastExecutionResult = null
            )
        )
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val rows = SpreadsheetCodec.parseCsv(inputStream)
                buildAndPublishBulkPreview(
                    fileName = fileName.ifBlank { "items_import.csv" },
                    sourceType = BulkImportSourceType.CSV,
                    rows = rows
                )
            } catch (e: Throwable) {
                _uiState.value = _uiState.value.copy(
                    bulkImportState = _uiState.value.bulkImportState.copy(
                        isLoading = false,
                        errorMessage = e.message ?: "Unable to read CSV file"
                    )
                )
            }
        }
    }

    fun loadBulkImportFromManualText(rawText: String, fileName: String = "manual_bulk_entry") {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_CREATE)) return
        val rows = SpreadsheetCodec.parseManualBulkText(rawText)
        loadBulkImportRows(fileName, BulkImportSourceType.MANUAL, rows)
    }

    fun loadBulkImportRows(
        fileName: String,
        sourceType: BulkImportSourceType,
        rows: List<BulkImportRowInput>
    ) {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_CREATE)) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            buildAndPublishBulkPreview(fileName, sourceType, rows)
        }
    }

    private fun buildAndPublishBulkPreview(
        fileName: String,
        sourceType: BulkImportSourceType,
        rows: List<BulkImportRowInput>,
        policyOverride: ExistingItemPolicy? = null
    ) {
        val state = _uiState.value
        if (rows.isEmpty()) {
            _uiState.value = state.copy(
                bulkImportState = state.bulkImportState.copy(
                    isLoading = false,
                    preview = null,
                    rawRows = emptyList(),
                    errorMessage = "No data rows found in '$fileName'"
                )
            )
            return
        }
        val existingCatalog = getShopScopedCatalogItems()
        val merchantShopType = state.merchantProfile.category
        val knownCategories = (
            ShopCategoryCatalog.defaultItemCategoriesForShopType(
                shopType = merchantShopType,
                globalItemCategories = state.globalShopItemCategories
            ) +
                ShopMasterCatalog.templatesForShopCategory(merchantShopType).map { it.category } +
                state.customInventoryCategories +
                existingCatalog.map { it.category }
            ).filter { cat ->
                cat.isNotBlank() &&
                    !cat.equals(merchantShopType.trim(), ignoreCase = true) &&
                    !ShopCategoryCatalog.matchesShopTypeIdentifier(cat, merchantShopType) &&
                    !ShopCategoryCatalog.isShopTypeLabel(cat, state.shopCategories)
            }.distinct()
        val policy = policyOverride ?: state.bulkImportState.existingPolicy
        val preview = BulkImportValidator.validateRows(
            rows = rows,
            existingCatalogItems = existingCatalog,
            knownCategories = knownCategories,
            fileName = fileName,
            sourceType = sourceType,
            existingPolicy = policy,
            shopType = merchantShopType,
            globalItemCategories = state.globalShopItemCategories,
            extraShopTypes = state.shopCategories
        )
        _uiState.value = _uiState.value.copy(
            bulkImportState = _uiState.value.bulkImportState.copy(
                isLoading = false,
                errorMessage = null,
                sourceType = sourceType,
                fileName = fileName,
                rawRows = rows,
                existingPolicy = policy,
                selectedCategoriesFilter = emptySet(),
                approveNewCategories = preview.newCategories.isEmpty(),
                preview = preview,
                lastExecutionResult = null
            )
        )
    }

    fun setBulkImportExistingPolicy(policy: ExistingItemPolicy) {
        val bulk = _uiState.value.bulkImportState
        if (bulk.rawRows.isEmpty()) {
            _uiState.value = _uiState.value.copy(
                bulkImportState = bulk.copy(existingPolicy = policy)
            )
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            buildAndPublishBulkPreview(
                fileName = bulk.fileName,
                sourceType = bulk.sourceType,
                rows = bulk.rawRows,
                policyOverride = policy
            )
        }
    }

    fun toggleBulkImportCategoryFilter(categoryName: String) {
        val bulk = _uiState.value.bulkImportState
        val current = bulk.selectedCategoriesFilter
        val updated = if (categoryName in current) current - categoryName else current + categoryName
        _uiState.value = _uiState.value.copy(
            bulkImportState = bulk.copy(selectedCategoriesFilter = updated)
        )
    }

    fun clearBulkImportCategoryFilter() {
        _uiState.value = _uiState.value.copy(
            bulkImportState = _uiState.value.bulkImportState.copy(selectedCategoriesFilter = emptySet())
        )
    }

    fun setBulkImportApproveNewCategories(approved: Boolean) {
        _uiState.value = _uiState.value.copy(
            bulkImportState = _uiState.value.bulkImportState.copy(
                approveNewCategories = approved,
                errorMessage = null
            )
        )
    }

    fun clearBulkImportPreview() {
        _uiState.value = _uiState.value.copy(
            bulkImportState = _uiState.value.bulkImportState.copy(
                preview = null,
                rawRows = emptyList(),
                fileName = "",
                selectedCategoriesFilter = emptySet(),
                approveNewCategories = false,
                errorMessage = null,
                importProgress = 0f,
                isImporting = false
            )
        )
    }

    fun dismissBulkImportExecutionReport() {
        _uiState.value = _uiState.value.copy(
            bulkImportState = _uiState.value.bulkImportState.copy(lastExecutionResult = null)
        )
    }

    fun executeConfirmedBulkImport() {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_CREATE)) return
        val currentState = _uiState.value
        val bulk = currentState.bulkImportState
        val preview = bulk.preview ?: return
        if (bulk.isImporting) return

        val scope = currentState.activeMerchantScopeKey.ifBlank { repository.currentScopeKey() }
        val mId = cloudMerchantId()
        val authUid = currentState.authSession?.authUid.orEmpty()

        _uiState.value = currentState.copy(
            bulkImportState = bulk.copy(
                isImporting = true,
                importProgress = 0.05f,
                errorMessage = null
            )
        )

        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val result = repository.executeBulkCatalogImportTransactional(
                preview = preview,
                selectedCategoryKeys = bulk.selectedCategoriesFilter,
                allowNewCategories = bulk.approveNewCategories || preview.newCategories.isEmpty(),
                scopeKey = scope,
                authUid = authUid,
                merchantId = mId,
                enqueueOfflineSync = mId.isNotBlank(),
                shopType = currentState.merchantProfile.category,
                onProgress = { p ->
                    _uiState.value = _uiState.value.copy(
                        bulkImportState = _uiState.value.bulkImportState.copy(importProgress = p)
                    )
                }
            )

            if (result.success) {
                // Register approved new categories in merchant customInventoryCategories so Item List & Inventory display them
                val existingCats = _uiState.value.customInventoryCategories
                val updatedCats = (existingCats + result.newCategoriesAdded)
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinctBy { BulkImportValidator.normalizeCategoryKey(it) }
                if (updatedCats != existingCats) {
                    saveCustomCategoriesToPrefs(updatedCats)
                }

                // Persist product tax metadata for imported items
                for (item in result.importedCatalogItems) {
                    saveProductTaxMeta(item.toProductTaxMeta(), productId = 0L)
                }

                // Refresh Room catalog into UI state immediately (Rule 9)
                val latestCatalog = repository.getMerchantCatalogItems(scope)
                saveCustomCatalogItemsForScope(scope, latestCatalog)
                val latestHistory = repository.getBulkImportHistoryList(scope)

                val updatedProfile = _uiState.value.merchantProfile.copy(customInventoryCategories = updatedCats)
                _uiState.value = _uiState.value.copy(
                    customCatalogItems = latestCatalog,
                    customInventoryCategories = updatedCats,
                    merchantProfile = updatedProfile,
                    bulkImportState = _uiState.value.bulkImportState.copy(
                        isImporting = false,
                        importProgress = 1f,
                        preview = null,
                        rawRows = emptyList(),
                        lastExecutionResult = result,
                        importHistory = latestHistory,
                        errorMessage = null
                    ),
                    lastSuccessMessage = "✅ Bulk Import Complete: +${result.insertedCount} Added, ${result.updatedCount} Updated, ${result.skippedCount} Skipped"
                )

                // Push profile new categories & flush offline queue to Supabase if online
                if (mId.isNotBlank()) {
                    if (updatedCats != existingCats) {
                        supabaseSyncManager.pushMerchantProfileSafeToCloud(mId, updatedProfile)
                    }
                    supabaseSyncManager.flushOfflineQueue(
                        currentAuthUid = authUid,
                        activeMemberships = _uiState.value.memberships,
                        targetScopeKey = scope
                    )
                    val refreshedHistory = repository.getBulkImportHistoryList(scope)
                    _uiState.value = _uiState.value.copy(
                        bulkImportState = _uiState.value.bulkImportState.copy(importHistory = refreshedHistory)
                    )
                }
            } else {
                _uiState.value = _uiState.value.copy(
                    bulkImportState = _uiState.value.bulkImportState.copy(
                        isImporting = false,
                        importProgress = 0f,
                        errorMessage = result.errorMessage.ifBlank { "Bulk import failed" },
                        lastExecutionResult = result
                    )
                )
            }
        }
    }

    fun retryBulkImportCloudSync() {
        val mId = cloudMerchantId()
        val scope = _uiState.value.activeMerchantScopeKey.ifBlank { repository.currentScopeKey() }
        if (mId.isBlank()) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val flushed = supabaseSyncManager.retryAllBlockedAndPending(mId)
            val refreshedHistory = repository.getBulkImportHistoryList(scope)
            _uiState.value = _uiState.value.copy(
                bulkImportState = _uiState.value.bulkImportState.copy(importHistory = refreshedHistory),
                lastSuccessMessage = if (flushed > 0) "✅ Synced $flushed pending import batch(es) to cloud" else "Sync retry finished"
            )
        }
    }

    /**
     * Multi-select Item List -> Inventory action (Rules 3-10).
     * Resolves selected stable Product IDs from active merchant's Item List, skips duplicates,
     * initializes Opening Stock (or 0), syncs to cloud, and publishes structured report.
     */
    fun addSelectedCatalogItemsToInventory(selectedCatalogIds: Set<String>) {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_CREATE)) return
        if (selectedCatalogIds.isEmpty()) return
        val state = _uiState.value
        val scope = state.activeMerchantScopeKey.ifBlank { repository.currentScopeKey() }
        val mId = cloudMerchantId()
        val merchantCatalog = getShopScopedCatalogItems()
        val allowedIds = merchantCatalog.map { it.id }.toSet()
        val selectedItems = merchantCatalog.filter { it.id in selectedCatalogIds }

        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val report = repository.addCatalogItemsToInventoryTransactional(
                selectedItems = selectedItems,
                scopeKey = scope,
                allowedCatalogIdsForMerchant = allowedIds
            )
            // Persist tax metadata & push newly added Inventory records to cloud
            val byCatalogId = selectedItems.associateBy { it.id }
            for (added in report.addedProducts) {
                val src = added.catalogItemId?.let { byCatalogId[it] }
                if (src != null) {
                    saveProductTaxMeta(
                        meta = src.toProductTaxMeta().copy(
                            itemKey = ProductTaxMeta.buildNameKey(added.nameGu, added.category),
                            productId = added.id
                        ),
                        productId = added.id
                    )
                }
                if (mId.isNotBlank()) {
                    supabaseSyncManager.pushProductToCloud(mId, added)
                }
            }
            _uiState.value = _uiState.value.copy(
                bulkImportState = _uiState.value.bulkImportState.copy(lastInventoryAddReport = report),
                lastSuccessMessage = "✅ Inventory: ${report.addedCount} Added, ${report.skippedCount} Skipped (Already Exists)"
            )
        }
    }

    fun dismissInventoryAddReport() {
        _uiState.value = _uiState.value.copy(
            bulkImportState = _uiState.value.bulkImportState.copy(lastInventoryAddReport = null)
        )
    }

    fun openReportsScreen(period: String? = null, reportTab: String? = null) {
        _uiState.value = _uiState.value.copy(
            selectedReportPeriod = period ?: _uiState.value.selectedReportPeriod,
            selectedReportTab = reportTab ?: _uiState.value.selectedReportTab
        )
        navigateTo(AppScreen.REPORTS)
    }

    fun setReportPeriod(period: String) {
        _uiState.value = _uiState.value.copy(selectedReportPeriod = period)
    }

    fun setReportTab(tab: String) {
        _uiState.value = _uiState.value.copy(selectedReportTab = tab)
    }

    // ==================== STORE TAX CONFIG, PRODUCT TAX META & INVOICE RECORDS ====================
    private fun currentTaxScopeKey(): String {
        return _uiState.value.activeMerchantScopeKey
            .takeIf { it.isNotBlank() && it != DEFAULT_SCOPE_KEY }
            ?: repository.currentScopeKey().ifBlank { DEFAULT_SCOPE_KEY }
    }

    private fun productTaxPrefKey(scopeKey: String): String {
        val clean = scopeKey.trim().ifBlank { DEFAULT_SCOPE_KEY }
        return "product_tax_meta::$clean"
    }

    private fun storeTaxConfigPrefKey(scopeKey: String): String {
        val clean = scopeKey.trim().ifBlank { DEFAULT_SCOPE_KEY }
        return "store_tax_config::$clean"
    }

    private fun txTaxRecordsPrefKey(scopeKey: String): String {
        val clean = scopeKey.trim().ifBlank { DEFAULT_SCOPE_KEY }
        return "tx_tax_records::$clean"
    }

    private fun loadProductTaxMapForScope(scopeKey: String): Map<String, ProductTaxMeta> {
        val raw = prefs.getString(productTaxPrefKey(scopeKey), null).orEmpty()
        return ProductTaxMetaCodec.decodeMap(raw)
    }

    private fun saveProductTaxMapForScope(scopeKey: String, map: Map<String, ProductTaxMeta>) {
        prefs.edit().putString(productTaxPrefKey(scopeKey), ProductTaxMetaCodec.encodeMap(map)).apply()
    }

    private fun loadStoreTaxConfigForScope(scopeKey: String): StoreTaxConfig {
        val raw = prefs.getString(storeTaxConfigPrefKey(scopeKey), null).orEmpty()
        return StoreTaxConfigCodec.decode(raw)
    }

    private fun saveStoreTaxConfigForScope(scopeKey: String, config: StoreTaxConfig) {
        prefs.edit().putString(storeTaxConfigPrefKey(scopeKey), StoreTaxConfigCodec.encode(config)).apply()
    }

    private fun loadTxTaxRecordsForScope(scopeKey: String): Map<String, TransactionTaxRecord> {
        val raw = prefs.getString(txTaxRecordsPrefKey(scopeKey), null).orEmpty()
        return TransactionTaxRecordCodec.decodeMap(raw)
    }

    private fun saveTxTaxRecordsForScope(scopeKey: String, map: Map<String, TransactionTaxRecord>) {
        prefs.edit().putString(txTaxRecordsPrefKey(scopeKey), TransactionTaxRecordCodec.encodeMap(map)).apply()
    }

    internal fun handlePulledCustomCatalogItems(pulled: List<ShopCatalogItem>) {
        // Ignore stale in-flight cloud pull callbacks after logout has started or completed
        if (_uiState.value.isLoggingOut || (!_uiState.value.isAuthenticated && !_uiState.value.merchantProfile.isRegistered)) {
            return
        }
        val scope = currentTaxScopeKey()
        val registeredCat = _uiState.value.merchantProfile.category
        val pendingCatalogItemIds = _uiState.value.pendingQueueItems
            .filter {
                it.tableName == "merchant_custom_catalog_items" &&
                    !it.operationType.equals("DELETE", ignoreCase = true)
            }
            .mapNotNull { q ->
                runCatching { org.json.JSONObject(q.payloadJson).optString("item_id", "").trim() }.getOrNull()
            }
            .filter { it.isNotBlank() }
            .toSet()

        val merged = mutableListOf<ShopCatalogItem>()
        var customCats = _uiState.value.customInventoryCategories
        for (remote in pulled) {
            merged.removeAll {
                it.id == remote.id ||
                    (it.nameGu.equals(remote.nameGu, ignoreCase = true) &&
                        it.category.equals(remote.category, ignoreCase = true))
            }
            merged.add(remote)
            if (remote.category.isNotBlank() &&
                !ShopCategoryCatalog.belongsToRegisteredShop(
                    productCategory = remote.category,
                    registeredShopCategory = registeredCat,
                    customSubCategories = customCats,
                    globalItemCategories = _uiState.value.globalShopItemCategories
                )
            ) {
                val regMatchedDefaults = ShopCategoryCatalog.defaultCategoryNames.filter {
                    ShopCategoryCatalog.matchesCategory(registeredCat, it) || it.equals(registeredCat, ignoreCase = true)
                }
                val otherDefaults = ShopCategoryCatalog.defaultCategoryNames.filterNot { it in regMatchedDefaults }
                if (otherDefaults.none { ShopCategoryCatalog.matchesCategory(remote.category, it) }) {
                    customCats = (customCats + remote.category).distinct()
                }
            }
        }
        // Preserve any locally queued unsynced custom catalog additions not yet on server
        if (pendingCatalogItemIds.isNotEmpty()) {
            for (local in _uiState.value.customCatalogItems) {
                if (local.id in pendingCatalogItemIds && merged.none { it.id == local.id }) {
                    merged.add(local)
                }
            }
        }
        val latestState = _uiState.value
        if (latestState.isLoggingOut ||
            latestState.currentScreen == AppScreen.AUTH_REGISTRATION ||
            (!latestState.isAuthenticated && !latestState.merchantProfile.isRegistered) ||
            currentTaxScopeKey() != scope
        ) {
            return
        }
        if (customCats != latestState.customInventoryCategories) {
            saveCustomCategoriesToPrefs(customCats)
        }
        saveCustomCatalogItemsForScope(scope, merged)
        viewModelScope.launch {
            val cur = _uiState.value
            if (!cur.isLoggingOut &&
                cur.currentScreen != AppScreen.AUTH_REGISTRATION &&
                (cur.isAuthenticated || cur.merchantProfile.isRegistered) &&
                currentTaxScopeKey() == scope
            ) {
                repository.upsertMerchantCatalogItems(merged, scope)
            }
        }
        _uiState.value = _uiState.value.copy(
            customCatalogItems = merged,
            customInventoryCategories = customCats,
            merchantProfile = _uiState.value.merchantProfile.copy(customInventoryCategories = customCats)
        )
    }

    internal fun handlePulledGlobalShopCatalogItems(pulled: List<ShopCatalogItem>) {
        if (_uiState.value.isLoggingOut ||
            (!_uiState.value.isAuthenticated && !_uiState.value.merchantProfile.isRegistered && !_uiState.value.isAdminLoggedIn)
        ) {
            return
        }
        val normalized = pulled
            .filter { it.nameGu.isNotBlank() && it.shopType.isNotBlank() }
            .map { it.copy(isCustom = false) }
        _uiState.value = _uiState.value.copy(globalShopCatalogItems = normalized)
    }

    private fun hasSuperAdminCatalogAccess(): Boolean {
        val st = _uiState.value
        val admin = st.platformAdminStatus
        return st.isAdminLoggedIn || (
            admin.isPlatformAdmin &&
                admin.isAal2 &&
                admin.role.name.uppercase(Locale.ENGLISH) in setOf("SUPER_ADMIN", "ADMIN")
            )
    }

    private fun saveGlobalShopCategoriesToPrefs(list: List<ShopCategoryOption>) {
        try {
            val arr = org.json.JSONArray()
            for (opt in list) {
                arr.put(
                    org.json.JSONObject().apply {
                        put("id", opt.id)
                        put("labelGu", opt.labelGu)
                        put("labelEn", opt.labelEn)
                        put("isCustom", opt.isCustom)
                        put("sortOrder", opt.sortOrder)
                        put("updatedAt", opt.updatedAt)
                    }
                )
            }
            prefs.edit().putString("global_shop_categories_cache_json", arr.toString()).apply()
        } catch (_: Exception) {
        }
    }

    private fun loadGlobalShopCategoriesFromPrefs(): List<ShopCategoryOption> {
        val raw = prefs.getString("global_shop_categories_cache_json", null) ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(raw)
            val list = mutableListOf<ShopCategoryOption>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val gu = obj.optString("labelGu", "").trim()
                val en = obj.optString("labelEn", "").trim()
                if (gu.isBlank() && en.isBlank()) continue
                list.add(
                    ShopCategoryOption(
                        labelGu = gu.ifBlank { en },
                        labelEn = en.ifBlank { gu },
                        id = obj.optString("id", "").trim(),
                        isCustom = obj.optBoolean("isCustom", true),
                        sortOrder = obj.optInt("sortOrder", i),
                        updatedAt = obj.optLong("updatedAt", 0L)
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveGlobalShopItemCategoriesToPrefs(list: List<GlobalShopItemCategory>) {
        try {
            val arr = org.json.JSONArray()
            for (cat in list) {
                arr.put(
                    org.json.JSONObject().apply {
                        put("id", cat.id)
                        put("shopType", cat.shopType)
                        put("categoryName", cat.categoryName)
                        put("isActive", cat.isActive)
                        put("sortOrder", cat.sortOrder)
                        put("updatedAt", cat.updatedAt)
                    }
                )
            }
            prefs.edit().putString("global_shop_item_categories_cache_json", arr.toString()).apply()
        } catch (_: Exception) {
        }
    }

    private fun loadGlobalShopItemCategoriesFromPrefs(): List<GlobalShopItemCategory> {
        val raw = prefs.getString("global_shop_item_categories_cache_json", null) ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(raw)
            val list = mutableListOf<GlobalShopItemCategory>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val shopType = obj.optString("shopType", "").trim()
                val categoryName = obj.optString("categoryName", "").trim()
                if (shopType.isBlank() || categoryName.isBlank()) continue
                list.add(
                    GlobalShopItemCategory(
                        id = obj.optString("id", "").trim(),
                        shopType = shopType,
                        categoryName = categoryName,
                        isActive = obj.optBoolean("isActive", true),
                        sortOrder = obj.optInt("sortOrder", i),
                        updatedAt = obj.optLong("updatedAt", 0L)
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal fun handlePulledShopCategories(pulled: List<ShopCategoryOption>) {
        val customOnly = pulled
            .filter { it.displayName.isNotBlank() && !ShopCategoryCatalog.isBuiltInShopType(it.displayName) }
            .map { opt ->
                val resolvedId = opt.id.ifBlank { supabaseSyncManager.buildGlobalShopTypeId(opt.labelGu, opt.labelEn) }
                opt.copy(id = resolvedId, isCustom = true)
            }
        saveGlobalShopCategoriesToPrefs(customOnly)
        _uiState.value = _uiState.value.copy(shopCategories = customOnly)
    }

    internal fun handlePulledGlobalShopItemCategories(pulled: List<GlobalShopItemCategory>) {
        val shopTypes = _uiState.value.shopCategories
        val normalized = pulled
            .filter { entry ->
                entry.isActive &&
                    entry.shopType.isNotBlank() &&
                    entry.categoryName.isNotBlank() &&
                    !ShopCategoryCatalog.isShopTypeLabel(entry.categoryName, shopTypes) &&
                    !ShopCategoryCatalog.matchesShopTypeIdentifier(entry.categoryName, entry.shopType)
            }
            .map { entry ->
                val id = entry.id.ifBlank {
                    supabaseSyncManager.buildGlobalItemCategoryRowId(entry.shopType, entry.categoryName)
                }
                entry.copy(id = id, isActive = true)
            }
        saveGlobalShopItemCategoriesToPrefs(normalized)
        _uiState.value = _uiState.value.copy(globalShopItemCategories = normalized)
    }

    fun refreshGlobalShopCatalogItems() {
        viewModelScope.launch {
            supabaseSyncManager.pullShopCategories()
            supabaseSyncManager.pullGlobalShopItemCategories()
            supabaseSyncManager.pullGlobalShopCatalogItems("")
        }
    }

    /**
     * Superadmin-only: creates or updates a Global Shop Type (`shop_categories`) with immediate
     * local/offline fallback and cloud sync. Non-admin merchant sessions are strictly blocked.
     */
    fun upsertGlobalShopType(labelGu: String, labelEn: String): Boolean {
        if (!hasSuperAdminCatalogAccess()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ Super Admin access required")
            return false
        }
        val cleanGu = labelGu.trim()
        val cleanEn = labelEn.trim()
        if (cleanGu.isBlank() && cleanEn.isBlank()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "Shop Type name is required")
            return false
        }
        val resolvedGu = cleanGu.ifBlank { cleanEn }
        val resolvedEn = cleanEn.ifBlank { cleanGu }
        val now = System.currentTimeMillis()
        val existingList = _uiState.value.shopCategories
        val option = ShopCategoryOption(
            labelGu = resolvedGu,
            labelEn = resolvedEn,
            id = supabaseSyncManager.buildGlobalShopTypeId(resolvedGu, resolvedEn),
            isCustom = !ShopCategoryCatalog.isBuiltInShopType(
                if (resolvedGu.equals(resolvedEn, ignoreCase = true)) resolvedGu else "$resolvedGu ($resolvedEn)"
            ),
            sortOrder = ShopCategoryCatalog.defaultOptions.size + existingList.size + 1,
            updatedAt = now
        )
        if (ShopCategoryCatalog.isBuiltInShopType(option.displayName)) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "Shop Type '${option.displayName}' already exists")
            return false
        }
        val previous = existingList
        val updated = previous.filterNot {
            it.id.equals(option.id, ignoreCase = true) ||
                it.displayName.equals(option.displayName, ignoreCase = true)
        } + option
        saveGlobalShopCategoriesToPrefs(updated)
        _uiState.value = _uiState.value.copy(
            shopCategories = updated,
            lastSuccessMessage = "✅ Global Shop Type saved: ${option.displayName}"
        )
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val res = supabaseSyncManager.upsertGlobalShopType(option)
            if (res.httpCode == 401 || res.httpCode == 403) {
                saveGlobalShopCategoriesToPrefs(previous)
                _uiState.value = _uiState.value.copy(
                    shopCategories = previous,
                    lastSuccessMessage = "⛔ Cloud permission denied (${res.httpCode}): ${res.errorMessage}"
                )
            } else if (res.success) {
                _uiState.value = _uiState.value.copy(
                    lastSuccessMessage = "✅ Global Shop Type synced to cloud: ${option.displayName}"
                )
            }
        }
        return true
    }

    /**
     * Superadmin-only: removes a custom Global Shop Type (`shop_categories`). Built-in Shop Types cannot be deleted.
     */
    fun deleteGlobalShopType(option: ShopCategoryOption): Boolean {
        if (!hasSuperAdminCatalogAccess()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ Super Admin access required")
            return false
        }
        if (ShopCategoryCatalog.isBuiltInShopType(option.displayName)) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "Built-in Shop Types cannot be deleted")
            return false
        }
        val rowId = option.id.trim().ifBlank {
            supabaseSyncManager.buildGlobalShopTypeId(option.labelGu, option.labelEn)
        }
        val previous = _uiState.value.shopCategories
        val updated = previous.filterNot {
            it.id.equals(rowId, ignoreCase = true) ||
                it.displayName.equals(option.displayName, ignoreCase = true)
        }
        saveGlobalShopCategoriesToPrefs(updated)
        _uiState.value = _uiState.value.copy(
            shopCategories = updated,
            lastSuccessMessage = "🗑 Removed Global Shop Type: ${option.displayName}"
        )
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val res = supabaseSyncManager.deleteGlobalShopType(rowId)
            if (res.httpCode == 401 || res.httpCode == 403) {
                saveGlobalShopCategoriesToPrefs(previous)
                _uiState.value = _uiState.value.copy(
                    shopCategories = previous,
                    lastSuccessMessage = "⛔ Cloud permission denied (${res.httpCode}): ${res.errorMessage}"
                )
            }
        }
        return true
    }

    /**
     * Superadmin-only: creates a product-level Global Item Category strictly scoped to [shopType]
     * (`global_shop_item_categories`), rejecting Shop Type names and non-admin callers.
     */
    fun upsertGlobalShopItemCategory(shopType: String, categoryName: String): Boolean {
        if (!hasSuperAdminCatalogAccess()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ Super Admin access required")
            return false
        }
        val cleanShop = shopType.trim()
        val cleanCat = categoryName.trim()
        if (cleanShop.isBlank() || cleanCat.isBlank()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "Shop Type and Item Category are required")
            return false
        }
        val currentShopTypes = _uiState.value.shopCategories
        if (ShopCategoryCatalog.isShopTypeLabel(cleanCat, currentShopTypes) ||
            ShopCategoryCatalog.matchesShopTypeIdentifier(cleanCat, cleanShop)
        ) {
            _uiState.value = _uiState.value.copy(
                lastSuccessMessage = "⛔ Item Category cannot be a Shop Type name"
            )
            return false
        }
        val previous = _uiState.value.globalShopItemCategories
        val alreadyExists = previous.any {
            ShopCategoryCatalog.matchesShopTypeIdentifier(it.shopType, cleanShop) &&
                it.categoryName.trim().equals(cleanCat, ignoreCase = true)
        }
        if (alreadyExists) {
            _uiState.value = _uiState.value.copy(
                lastSuccessMessage = "Item Category '$cleanCat' already exists for $cleanShop"
            )
            return false
        }
        val now = System.currentTimeMillis()
        val sortOrder = previous.count { ShopCategoryCatalog.matchesShopTypeIdentifier(it.shopType, cleanShop) } + 1
        val newEntry = GlobalShopItemCategory(
            id = supabaseSyncManager.buildGlobalItemCategoryRowId(cleanShop, cleanCat),
            shopType = cleanShop,
            categoryName = cleanCat,
            isActive = true,
            sortOrder = sortOrder,
            updatedAt = now
        )
        val updated = previous + newEntry
        saveGlobalShopItemCategoriesToPrefs(updated)
        _uiState.value = _uiState.value.copy(
            globalShopItemCategories = updated,
            lastSuccessMessage = "✅ Item Category '$cleanCat' added for $cleanShop"
        )
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val res = supabaseSyncManager.upsertGlobalShopItemCategory(cleanShop, cleanCat, sortOrder)
            if (res.httpCode == 401 || res.httpCode == 403) {
                saveGlobalShopItemCategoriesToPrefs(previous)
                _uiState.value = _uiState.value.copy(
                    globalShopItemCategories = previous,
                    lastSuccessMessage = "⛔ Cloud permission denied (${res.httpCode}): ${res.errorMessage}"
                )
            } else if (res.success) {
                _uiState.value = _uiState.value.copy(
                    lastSuccessMessage = "✅ Item Category '$cleanCat' synced to cloud for $cleanShop"
                )
            }
        }
        return true
    }

    /**
     * Superadmin-only: removes a custom Global Item Category (`global_shop_item_categories`).
     */
    fun deleteGlobalShopItemCategory(category: GlobalShopItemCategory): Boolean {
        if (!hasSuperAdminCatalogAccess()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ Super Admin access required")
            return false
        }
        val rowId = category.id.trim().ifBlank {
            supabaseSyncManager.buildGlobalItemCategoryRowId(category.shopType, category.categoryName)
        }
        val previous = _uiState.value.globalShopItemCategories
        val updated = previous.filterNot {
            it.id.equals(rowId, ignoreCase = true) ||
                (ShopCategoryCatalog.matchesShopTypeIdentifier(it.shopType, category.shopType) &&
                    it.categoryName.equals(category.categoryName, ignoreCase = true))
        }
        saveGlobalShopItemCategoriesToPrefs(updated)
        _uiState.value = _uiState.value.copy(
            globalShopItemCategories = updated,
            lastSuccessMessage = "🗑 Removed Item Category: ${category.categoryName}"
        )
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val res = supabaseSyncManager.deleteGlobalShopItemCategory(rowId)
            if (res.httpCode == 401 || res.httpCode == 403) {
                saveGlobalShopItemCategoriesToPrefs(previous)
                _uiState.value = _uiState.value.copy(
                    globalShopItemCategories = previous,
                    lastSuccessMessage = "⛔ Cloud permission denied (${res.httpCode}): ${res.errorMessage}"
                )
            }
        }
        return true
    }

    fun addGlobalShopCatalogItem(
        shopType: String,
        nameGu: String,
        nameEn: String = "",
        category: String = "",
        sellPrice: Double,
        costPrice: Double = 0.0,
        unit: String = "નંગ (Pcs)",
        defaultStock: Double = 10.0,
        minStockAlert: Double = 5.0,
        gstPercent: Double = 0.0,
        hsnCode: String = "",
        description: String = ""
    ) {
        if (!hasSuperAdminCatalogAccess()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ Super Admin access required")
            return
        }
        val cleanShopType = shopType.trim()
        val cleanName = nameGu.trim()
        if (cleanShopType.isBlank() || cleanName.isBlank()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "Shop Type and Item Name are required")
            return
        }
        val now = System.currentTimeMillis()
        val resolvedItemCat = ShopCategoryCatalog.resolveItemCategoryForShopType(
            rawCategory = category,
            shopType = cleanShopType,
            globalItemCategories = _uiState.value.globalShopItemCategories,
            extraShopTypes = _uiState.value.shopCategories
        )
        val newItem = ShopCatalogItem(
            id = "global_${now}_${cleanName.hashCode().toString().replace("-", "n")}",
            nameGu = cleanName,
            nameEn = nameEn.trim().ifBlank { cleanName },
            category = resolvedItemCat,
            sellPrice = sellPrice.coerceAtLeast(0.0),
            costPrice = costPrice.coerceAtLeast(0.0),
            unit = unit.trim().ifBlank { "નંગ (Pcs)" },
            defaultStock = defaultStock.coerceAtLeast(0.0),
            minStockAlert = minStockAlert.coerceAtLeast(0.0),
            isCustom = false,
            gstPercent = gstPercent.coerceIn(0.0, 100.0),
            taxIncluded = true,
            hsnCode = hsnCode.trim().uppercase(Locale.ENGLISH),
            description = description.trim(),
            updatedAt = now,
            shopType = cleanShopType
        )
        uploadGlobalShopCatalogItemsList(cleanShopType, listOf(newItem))
    }

    /**
     * Superadmin-only batch upload of Multi-Brand / Multi-Pack variants into `global_shop_catalog_items`
     * tagged strictly with [shopType] so all merchants registered under that Shop Type receive them on sync.
     */
    fun addGlobalShopCatalogItemsBatch(
        shopType: String,
        items: List<ShopCatalogItem>
    ) {
        if (!hasSuperAdminCatalogAccess()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ Super Admin access required")
            return
        }
        val cleanShopType = shopType.trim()
        if (cleanShopType.isBlank()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "Please select a Shop Type first")
            return
        }
        val now = System.currentTimeMillis()
        val prepared = items.mapIndexedNotNull { idx, raw ->
            val cleanName = raw.nameGu.trim()
            if (cleanName.isBlank()) return@mapIndexedNotNull null
            val cleanId = raw.id.trim().ifBlank {
                "global_${now}_${idx}_${cleanName.hashCode().toString().replace("-", "n")}"
            }
            raw.copy(
                id = cleanId,
                nameGu = cleanName,
                nameEn = raw.nameEn.trim().ifBlank { cleanName },
                category = ShopCategoryCatalog.resolveItemCategoryForShopType(
                    rawCategory = raw.category,
                    shopType = cleanShopType,
                    globalItemCategories = _uiState.value.globalShopItemCategories,
                    extraShopTypes = _uiState.value.shopCategories
                ),
                sellPrice = raw.sellPrice.coerceAtLeast(0.0),
                costPrice = raw.costPrice.coerceAtLeast(0.0),
                unit = raw.unit.trim().ifBlank { "નંગ (Pcs)" },
                defaultStock = raw.defaultStock.coerceAtLeast(0.0),
                minStockAlert = raw.minStockAlert.coerceAtLeast(0.0),
                isCustom = false,
                gstPercent = raw.gstPercent.coerceIn(0.0, 100.0),
                taxIncluded = true,
                hsnCode = raw.hsnCode.trim().uppercase(Locale.ENGLISH),
                barcode = HardwareBarcodeScanBuffer.normalizeBarcodeInput(raw.barcode),
                description = raw.description.trim(),
                updatedAt = now,
                shopType = cleanShopType
            )
        }
        if (prepared.isEmpty()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "Item Name is required")
            return
        }
        uploadGlobalShopCatalogItemsList(cleanShopType, prepared)
    }

    fun uploadGlobalShopCatalogFromCsv(shopType: String, fileName: String, inputStream: InputStream) {
        if (!hasSuperAdminCatalogAccess()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ Super Admin access required")
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val rows = SpreadsheetCodec.parseCsv(inputStream)
                uploadGlobalShopCatalogRowsInternal(shopType, fileName, rows)
            } catch (e: Throwable) {
                _uiState.value = _uiState.value.copy(
                    lastSuccessMessage = "CSV upload error: ${e.message ?: "Unable to read CSV"}"
                )
            }
        }
    }

    fun uploadGlobalShopCatalogFromXlsx(shopType: String, fileName: String, inputStream: InputStream) {
        if (!hasSuperAdminCatalogAccess()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ Super Admin access required")
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val rows = SpreadsheetCodec.parseXlsx(inputStream)
                uploadGlobalShopCatalogRowsInternal(shopType, fileName, rows)
            } catch (e: Throwable) {
                _uiState.value = _uiState.value.copy(
                    lastSuccessMessage = "Excel upload error: ${e.message ?: "Unable to read XLSX"}"
                )
            }
        }
    }

    fun uploadGlobalShopCatalogRows(shopType: String, rows: List<BulkImportRowInput>, fileName: String = "global_catalog") {
        if (!hasSuperAdminCatalogAccess()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ Super Admin access required")
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            uploadGlobalShopCatalogRowsInternal(shopType, fileName, rows)
        }
    }

    private suspend fun uploadGlobalShopCatalogRowsInternal(
        shopType: String,
        fileName: String,
        rows: List<BulkImportRowInput>
    ) {
        val cleanShopType = shopType.trim()
        if (cleanShopType.isBlank()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "Please select a Shop Type first")
            return
        }
        val now = System.currentTimeMillis()
        val parsedItems = rows.mapIndexedNotNull { idx, row ->
            val name = row.itemName.trim()
            if (name.isBlank()) return@mapIndexedNotNull null
            val subCat = ShopCategoryCatalog.resolveItemCategoryForShopType(
                rawCategory = row.categoryName,
                shopType = cleanShopType,
                globalItemCategories = _uiState.value.globalShopItemCategories,
                extraShopTypes = _uiState.value.shopCategories
            )
            val stableId = row.itemCode.trim().ifBlank {
                "global_${BulkImportValidator.normalizeCategoryKey(name).hashCode().toString().replace("-", "n")}_$idx"
            }
            val sell = row.sellingPriceRaw.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val cost = row.purchasePriceRaw.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val gst = row.gstRateRaw.trim().replace("%", "").toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
            val stock = row.openingStockRaw.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 10.0
            val minAlert = row.minStockRaw.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 5.0
            ShopCatalogItem(
                id = stableId,
                nameGu = name,
                nameEn = name,
                category = subCat,
                sellPrice = sell,
                costPrice = cost,
                unit = row.primaryUnit.trim().ifBlank { "નંગ (Pcs)" },
                defaultStock = stock,
                minStockAlert = minAlert,
                isCustom = false,
                gstPercent = gst,
                taxIncluded = true,
                hsnCode = row.hsnCode.trim().uppercase(Locale.ENGLISH),
                secondaryUnit = row.secondaryUnit.trim(),
                conversionRate = 1.0,
                itemCode = row.itemCode.trim(),
                barcode = row.barcode.trim(),
                description = row.description.trim(),
                updatedAt = now,
                shopType = cleanShopType
            )
        }
        if (parsedItems.isEmpty()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "No valid rows found in '$fileName'")
            return
        }
        uploadGlobalShopCatalogItemsListSync(cleanShopType, parsedItems)
    }

    private fun uploadGlobalShopCatalogItemsList(shopType: String, items: List<ShopCatalogItem>) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            uploadGlobalShopCatalogItemsListSync(shopType, items)
        }
    }

    private suspend fun uploadGlobalShopCatalogItemsListSync(shopType: String, items: List<ShopCatalogItem>) {
        val cleanShopType = shopType.trim()
        val normalized = items.map { it.copy(shopType = cleanShopType, isCustom = false) }
        val res = supabaseSyncManager.upsertGlobalShopCatalogItems(cleanShopType, normalized)
        if (res.httpCode == 401 || res.httpCode == 403) {
            _uiState.value = _uiState.value.copy(
                lastSuccessMessage = "⛔ Cloud permission denied (${res.httpCode}): ${res.errorMessage}"
            )
            return
        }
        val existing = _uiState.value.globalShopCatalogItems.toMutableList()
        for (item in normalized) {
            existing.removeAll { it.shopType.equals(cleanShopType, ignoreCase = true) && it.id == item.id }
            existing.add(item)
        }
        val statusSuffix = if (res.success) "synced to cloud DB" else "saved locally (cloud pending)"
        _uiState.value = _uiState.value.copy(
            globalShopCatalogItems = existing,
            lastSuccessMessage = "✅ ${normalized.size} Global Item(s) uploaded for $cleanShopType ($statusSuffix)"
        )
    }

    fun deleteGlobalShopCatalogItem(item: ShopCatalogItem) {
        if (!hasSuperAdminCatalogAccess()) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ Super Admin access required")
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val res = supabaseSyncManager.deleteGlobalShopCatalogItem(item.shopType, item.id)
            if (res.httpCode == 401 || res.httpCode == 403) {
                _uiState.value = _uiState.value.copy(
                    lastSuccessMessage = "⛔ Cloud permission denied (${res.httpCode})"
                )
                return@launch
            }
            val updated = _uiState.value.globalShopCatalogItems.filterNot {
                it.id == item.id && it.shopType.equals(item.shopType, ignoreCase = true)
            }
            _uiState.value = _uiState.value.copy(
                globalShopCatalogItems = updated,
                lastSuccessMessage = "🗑 Removed global item: ${item.nameGu}"
            )
        }
    }

    internal fun handlePulledStoreTaxConfig(pulled: StoreTaxConfig) {
        val scope = currentTaxScopeKey()
        val current = _uiState.value.storeTaxConfig
        val merged = pulled.copy(
            defaultGstPercent = pulled.defaultGstPercent.coerceIn(0.0, 100.0),
            invoicePrefix = pulled.invoicePrefix.trim().ifBlank { "INV" },
            nextInvoiceNumber = maxOf(current.nextInvoiceNumber, pulled.nextInvoiceNumber).coerceAtLeast(1)
        )
        saveStoreTaxConfigForScope(scope, merged)
        _uiState.value = _uiState.value.copy(storeTaxConfig = merged)
    }

    internal fun handlePulledProductTaxMeta(pulled: Map<String, ProductTaxMeta>) {
        if (pulled.isEmpty()) return
        val scope = currentTaxScopeKey()
        val merged = _uiState.value.productTaxMap.toMutableMap()
        merged.putAll(pulled)
        saveProductTaxMapForScope(scope, merged)
        _uiState.value = _uiState.value.copy(productTaxMap = merged)
    }

    internal fun handlePulledTransactionTaxRecords(pulled: Map<String, TransactionTaxRecord>) {
        if (pulled.isEmpty()) return
        val scope = currentTaxScopeKey()
        val merged = _uiState.value.txTaxRecords.toMutableMap()
        merged.putAll(pulled)
        saveTxTaxRecordsForScope(scope, merged)
        _uiState.value = _uiState.value.copy(txTaxRecords = merged)
    }

    fun updateStoreTaxConfig(config: StoreTaxConfig, showToast: Boolean = true) {
        if (_uiState.value.activeMembership != null && !requirePermission(RbacPolicy.PERM_SETTINGS_MANAGE)) {
            return
        }
        val scope = currentTaxScopeKey()
        val sanitized = config.copy(
            defaultGstPercent = config.defaultGstPercent.coerceIn(0.0, 100.0),
            invoicePrefix = config.invoicePrefix.trim().ifBlank { "INV" },
            nextInvoiceNumber = config.nextInvoiceNumber.coerceAtLeast(1)
        )
        saveStoreTaxConfigForScope(scope, sanitized)
        _uiState.value = _uiState.value.copy(
            storeTaxConfig = sanitized,
            lastSuccessMessage = if (showToast) currentStrings().taxConfigSavedMsg else _uiState.value.lastSuccessMessage
        )
        supabaseSyncManager.pushStoreTaxConfigToCloud(cloudMerchantId(), sanitized)
    }

    fun saveProductTaxMeta(meta: ProductTaxMeta, productId: Long = meta.productId) {
        if (_uiState.value.activeMembership != null &&
            !_uiState.value.hasPermission(RbacPolicy.PERM_PRODUCTS_UPDATE) &&
            !_uiState.value.hasPermission(RbacPolicy.PERM_PRODUCTS_CREATE)
        ) {
            requirePermission(RbacPolicy.PERM_PRODUCTS_UPDATE)
            return
        }
        val scope = currentTaxScopeKey()
        val updated = _uiState.value.productTaxMap.toMutableMap()
        val cleanMeta = meta.copy(
            productId = productId.coerceAtLeast(0L),
            gstPercent = meta.gstPercent.coerceIn(0.0, 100.0),
            hsnCode = meta.hsnCode.trim().uppercase(Locale.ENGLISH)
        )
        if (cleanMeta.itemKey.isNotBlank()) {
            updated[cleanMeta.itemKey] = cleanMeta
        }
        if (productId > 0L) {
            updated["id::$productId"] = cleanMeta
        }
        saveProductTaxMapForScope(scope, updated)
        _uiState.value = _uiState.value.copy(productTaxMap = updated)
        supabaseSyncManager.pushProductTaxMetaToCloud(cloudMerchantId(), cleanMeta)
    }

    private suspend fun recordSaleTaxForTransaction(
        tx: TransactionRecord,
        breakdown: BillTaxBreakdown
    ) {
        val cfg = _uiState.value.storeTaxConfig
        val mId = cloudMerchantId()
        val reserved = if (mId.isNotBlank()) {
            supabaseSyncManager.reserveNextInvoiceNumber(mId, cfg.invoicePrefix).getOrNull()
        } else {
            null
        }
        val invNo = reserved?.invoiceNumber
            ?: "${cfg.invoicePrefix.ifBlank { "INV" }}-${cfg.nextInvoiceNumber}"
        val rateLabels = breakdown.itemLines
            .map { it.gstPercent }
            .filter { it > 0.0 }
            .distinct()
            .sorted()
            .joinToString(", ") { GstTaxCatalog.formatRate(it) }
        val rec = TransactionTaxRecord(
            txKey = tx.upiRef,
            invoiceNumber = invNo,
            taxableAmount = breakdown.taxableAmount,
            cgstAmount = breakdown.cgstAmount,
            sgstAmount = breakdown.sgstAmount,
            igstAmount = breakdown.igstAmount,
            totalGstAmount = breakdown.totalGstAmount,
            gstRateSummary = rateLabels,
            isInterState = breakdown.isInterState,
            itemLines = breakdown.itemLines
        )
        saveTransactionTaxRecord(tx, rec)
        val nextCfg = if (reserved != null) {
            cfg.copy(
                invoicePrefix = reserved.invoicePrefix.ifBlank { cfg.invoicePrefix },
                nextInvoiceNumber = maxOf(cfg.nextInvoiceNumber + 1, reserved.nextInvoiceNumber)
            )
        } else {
            cfg.copy(nextInvoiceNumber = cfg.nextInvoiceNumber + 1)
        }
        saveStoreTaxConfigForScope(currentTaxScopeKey(), nextCfg)
        _uiState.value = _uiState.value.copy(storeTaxConfig = nextCfg)
    }

    private fun saveTransactionTaxRecord(tx: TransactionRecord, rec: TransactionTaxRecord) {
        val scope = currentTaxScopeKey()
        val updated = _uiState.value.txTaxRecords.toMutableMap()
        if (tx.upiRef.isNotBlank()) {
            updated[tx.upiRef] = rec
        }
        if (tx.id > 0L) {
            updated["id::${tx.id}"] = rec
        }
        saveTxTaxRecordsForScope(scope, updated)
        _uiState.value = _uiState.value.copy(txTaxRecords = updated)
        val txKey = tx.upiRef.ifBlank { if (tx.id > 0L) "id::${tx.id}" else rec.txKey }
        supabaseSyncManager.pushTransactionTaxRecordToCloud(cloudMerchantId(), txKey, tx.id, rec)
    }

    fun updateTransactionTaxRecord(tx: TransactionRecord, updatedRecord: TransactionTaxRecord) {
        if (_uiState.value.activeMembership != null && !requirePermission(RbacPolicy.PERM_TRANSACTIONS_CREATE)) {
            return
        }
        saveTransactionTaxRecord(tx, updatedRecord)
    }

    fun openInvoicePreview(tx: TransactionRecord?) {
        _uiState.value = _uiState.value.copy(previewInvoiceTx = tx)
    }

    fun setQuickRestockModalOpen(open: Boolean, product: ProductItem? = null) {
        if (open && !requirePermission(RbacPolicy.PERM_STOCK_MANAGE)) return
        _uiState.value = _uiState.value.copy(
            isQuickRestockModalOpen = open,
            selectedProductForRestock = product
        )
    }

    fun quickRestock(productId: Long, addQty: Double) {
        if (!requirePermission(RbacPolicy.PERM_STOCK_MANAGE)) return
        viewModelScope.launch {
            val st = currentStrings()
            val res = repository.adjustStockAtomic(productId, addQty)
            if (res != null) {
                val mId = cloudMerchantId()
                res.product?.let { supabaseSyncManager.pushProductToCloud(mId, it) }
                res.movement?.let { supabaseSyncManager.pushStockMovementToCloud(mId, it) }
            }
            _uiState.value = _uiState.value.copy(
                isQuickRestockModalOpen = false,
                selectedProductForRestock = null,
                lastSuccessMessage = st.msgRestockDone
            )
        }
    }

    fun deleteInventoryItem(product: ProductItem) {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_DELETE)) return
        val st = currentStrings()
        val scope = _uiState.value.activeMerchantScopeKey.ifBlank { repository.currentScopeKey() }
        val taxScope = currentTaxScopeKey()
        val mId = cloudMerchantId()

        // 1. Remove from active cart & recalculate totals/discounts/draft immediately
        val currentCart = _uiState.value.cartItems
        if (currentCart.containsKey(product.id)) {
            val nextCart = currentCart.toMutableMap().apply { remove(product.id) }
            applyUpdatedCartState(nextCart)
        }

        // 2. Clean up ProductTaxMeta entries tied to this product
        val nameKey = ProductTaxMeta.buildNameKey(product.nameGu, product.category)
        val idKey = "id::${product.id}"
        val removedTaxItemKeys = linkedSetOf<String>()
        val updatedTaxMap = _uiState.value.productTaxMap.toMutableMap()
        val keysToRemove = updatedTaxMap.entries.filter { (k, meta) ->
            k == idKey ||
                (nameKey.isNotBlank() && k == nameKey) ||
                (product.id > 0L && meta.productId == product.id)
        }.map { (k, meta) ->
            val canonical = meta.itemKey.trim().ifBlank { k.takeUnless { it.startsWith("id::") }.orEmpty() }
            if (canonical.isNotBlank()) removedTaxItemKeys.add(canonical)
            k
        }
        if (keysToRemove.isNotEmpty()) {
            keysToRemove.forEach { updatedTaxMap.remove(it) }
            saveProductTaxMapForScope(taxScope, updatedTaxMap)
        }

        // 3. If linked via catalogItemId to a merchant CUSTOM catalog item, remove custom entry so sync does not resurrect it
        // (Global/Default Master Catalog items remain strictly isolated and untouched)
        val linkedCatalogId = product.catalogItemId?.trim().orEmpty()
        val hasLinkedCustomCatalog = linkedCatalogId.isNotBlank() &&
            _uiState.value.customCatalogItems.any { it.id == linkedCatalogId }
        val updatedCustomCatalog = if (hasLinkedCustomCatalog) {
            val filtered = _uiState.value.customCatalogItems.filterNot { it.id == linkedCatalogId }
            saveCustomCatalogItemsForScope(scope, filtered)
            filtered
        } else {
            _uiState.value.customCatalogItems
        }

        val closeRestockForDeleted = _uiState.value.selectedProductForRestock?.id == product.id
        _uiState.value = _uiState.value.copy(
            productTaxMap = updatedTaxMap,
            customCatalogItems = updatedCustomCatalog,
            isQuickRestockModalOpen = if (closeRestockForDeleted) false else _uiState.value.isQuickRestockModalOpen,
            selectedProductForRestock = if (closeRestockForDeleted) null else _uiState.value.selectedProductForRestock
        )

        viewModelScope.launch {
            repository.deleteInventoryItem(product, scope)
            if (hasLinkedCustomCatalog) {
                repository.deleteMerchantCatalogItem(linkedCatalogId, scope)
            }
            if (mId.isNotBlank()) {
                supabaseSyncManager.deleteProductFromCloud(
                    merchantId = mId,
                    product = product,
                    cleanupCustomCatalogRow = hasLinkedCustomCatalog
                )
                removedTaxItemKeys.forEach { key ->
                    supabaseSyncManager.deleteProductTaxMetaFromCloud(mId, key, product.id)
                }
            }
            _uiState.value = _uiState.value.copy(
                lastSuccessMessage = "${product.localizedName(st.code)} • ${st.msgProductDeleted}"
            )
        }
    }

    fun deleteProduct(product: ProductItem) {
        deleteInventoryItem(product)
    }

    fun updateProduct(product: ProductItem) {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_UPDATE)) return
        viewModelScope.launch {
            val st = currentStrings()
            repository.updateProduct(product)
            supabaseSyncManager.pushProductToCloud(cloudMerchantId(), product)
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "${product.localizedName(st.code)} • ${st.msgProductUpdated}")
        }
    }

    fun updateProductPhoto(product: ProductItem, photoUri: String) {
        if (!requirePermission(RbacPolicy.PERM_PRODUCTS_UPDATE) && !requirePermission(RbacPolicy.PERM_PRODUCTS_CREATE)) return
        val cleanPhoto = photoUri.trim()
        val existingMeta = TaxCalculator.resolveProductMeta(product, _uiState.value.productTaxMap)
            ?: ProductTaxMeta(
                itemKey = ProductTaxMeta.buildNameKey(product.nameGu, product.category),
                productId = product.id,
                primaryUnit = product.unit
            )
        // Strict isolation: personal Inventory photo edits update ONLY personal productTaxMap
        // and NEVER mutate customCatalogItems, globalShopCatalogItems, or ShopMasterCatalog.
        saveProductTaxMeta(
            meta = existingMeta.copy(
                itemKey = existingMeta.itemKey.ifBlank { ProductTaxMeta.buildNameKey(product.nameGu, product.category) },
                productId = product.id,
                photoUri = cleanPhoto
            ),
            productId = product.id
        )
        val st = currentStrings()
        _uiState.value = _uiState.value.copy(
            lastSuccessMessage = "${product.localizedName(st.code)} • ${st.msgProductUpdated}"
        )
    }

    // ==================== CUSTOMERS & SUPPLIERS (TABLES 7 & 8) ====================
    fun setCustomersSuppliersOpen(open: Boolean) {
        _uiState.value = _uiState.value.copy(isCustomersSuppliersOpen = open)
    }

    fun openKhatavahiForParty(partyName: String) {
        val cleanName = partyName.trim()
        _uiState.value = _uiState.value.copy(
            isCustomersSuppliersOpen = false,
            pendingKhatavahiParty = cleanName.takeIf { it.isNotBlank() }
        )
        navigateTo(AppScreen.LEDGER)
    }

    fun consumePendingKhatavahiParty() {
        if (_uiState.value.pendingKhatavahiParty != null) {
            _uiState.value = _uiState.value.copy(pendingKhatavahiParty = null)
        }
    }

    fun saveDirectoryContact(
        name: String,
        phone: String,
        email: String = "",
        address: String = "",
        gstNumber: String = "",
        notes: String = "",
        balance: Double = 0.0,
        isActive: Boolean = true,
        saveAsCustomer: Boolean,
        saveAsSupplier: Boolean,
        existingCustomerId: Long = 0L,
        existingSupplierId: Long = 0L
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        if (!saveAsCustomer && !saveAsSupplier) return
        if (saveAsCustomer && !requirePermission(RbacPolicy.PERM_CUSTOMERS_MANAGE)) return
        if (saveAsSupplier && !requirePermission(RbacPolicy.PERM_SUPPLIERS_MANAGE)) return

        val cleanPhone = phone.trim().toEnglishDigits()
        val cleanEmail = email.trim()
        val cleanAddress = address.trim()
        val cleanGst = gstNumber.trim().uppercase()
        val cleanNotes = notes.trim()
        val now = System.currentTimeMillis()
        val mId = cloudMerchantId()
        val scope = repository.currentScopeKey()
        val st = currentStrings()

        viewModelScope.launch {
            try {
                val existingCust = if (existingCustomerId > 0L) {
                    allCustomers.value.firstOrNull { it.id == existingCustomerId }
                        ?: repository.getCustomerById(existingCustomerId)
                } else null
                val existingSup = if (existingSupplierId > 0L) {
                    allSuppliers.value.firstOrNull { it.id == existingSupplierId }
                        ?: repository.getSupplierById(existingSupplierId)
                } else null

                val customerEntity = if (saveAsCustomer) {
                    CustomerEntity(
                        id = existingCust?.id ?: existingCustomerId.coerceAtLeast(0L),
                        merchantScopeKey = scope,
                        name = cleanName,
                        phone = cleanPhone,
                        email = cleanEmail,
                        address = cleanAddress,
                        gstNumber = cleanGst,
                        udharBalance = if (existingCust != null && balance == 0.0 && existingCustomerId == 0L) existingCust.udharBalance else balance,
                        notes = cleanNotes,
                        isActive = isActive,
                        updatedAt = now
                    )
                } else null

                val supplierEntity = if (saveAsSupplier) {
                    SupplierEntity(
                        id = existingSup?.id ?: existingSupplierId.coerceAtLeast(0L),
                        merchantScopeKey = scope,
                        name = cleanName,
                        phone = cleanPhone,
                        email = cleanEmail,
                        address = cleanAddress,
                        gstNumber = cleanGst,
                        balanceDue = if (existingSup != null && balance == 0.0 && existingSupplierId == 0L) existingSup.balanceDue else balance,
                        notes = cleanNotes,
                        isActive = isActive,
                        updatedAt = now
                    )
                } else null

                val saveResult = repository.saveDirectoryContactsAtomic(
                    customer = customerEntity,
                    supplier = supplierEntity,
                    rejectDuplicates = true
                )
                saveResult.customer?.let { supabaseSyncManager.pushCustomerToCloud(mId, it) }
                saveResult.supplier?.let { supabaseSyncManager.pushSupplierToCloud(mId, it) }

                val msg = when {
                    saveAsCustomer && saveAsSupplier -> "✅ $cleanName • ${st.contactSavedBothMsg}"
                    saveAsCustomer -> "✅ ${st.customersTabLabel}: $cleanName"
                    else -> "✅ ${st.suppliersTabLabel}: $cleanName"
                }
                _uiState.value = _uiState.value.copy(lastSuccessMessage = msg.toEnglishDigits())
            } catch (_: DuplicatePartyException) {
                _uiState.value = _uiState.value.copy(
                    lastSuccessMessage = "⚠️ ${st.msgDuplicateContactError}"
                )
            }
        }
    }

    fun toggleCustomerActive(customer: CustomerEntity) {
        if (!requirePermission(RbacPolicy.PERM_CUSTOMERS_MANAGE)) return
        val updated = customer.copy(isActive = !customer.isActive, updatedAt = System.currentTimeMillis())
        upsertCustomer(updated)
    }

    fun toggleSupplierActive(supplier: SupplierEntity) {
        if (!requirePermission(RbacPolicy.PERM_SUPPLIERS_MANAGE)) return
        val updated = supplier.copy(isActive = !supplier.isActive, updatedAt = System.currentTimeMillis())
        upsertSupplier(updated)
    }

    fun upsertCustomer(customer: CustomerEntity) {
        if (!requirePermission(RbacPolicy.PERM_CUSTOMERS_MANAGE)) return
        val st = currentStrings()
        viewModelScope.launch {
            try {
                val id = repository.upsertCustomer(customer, rejectDuplicates = true)
                supabaseSyncManager.pushCustomerToCloud(cloudMerchantId(), customer.copy(id = if (customer.id > 0) customer.id else id))
                _uiState.value = _uiState.value.copy(lastSuccessMessage = "✅ ${st.customersTabLabel}: ${customer.name}")
            } catch (_: DuplicatePartyException) {
                _uiState.value = _uiState.value.copy(lastSuccessMessage = "⚠️ ${st.msgDuplicateContactError}")
            }
        }
    }

    fun deleteCustomer(customerId: Long) {
        if (!requirePermission(RbacPolicy.PERM_CUSTOMERS_MANAGE)) return
        viewModelScope.launch {
            repository.deleteCustomer(customerId)
            supabaseSyncManager.deleteCustomerFromCloud(cloudMerchantId(), customerId)
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "✅ ${currentStrings().customersTabLabel}: ${currentStrings().delete}")
        }
    }

    fun upsertSupplier(supplier: SupplierEntity) {
        if (!requirePermission(RbacPolicy.PERM_SUPPLIERS_MANAGE)) return
        val st = currentStrings()
        viewModelScope.launch {
            try {
                val id = repository.upsertSupplier(supplier, rejectDuplicates = true)
                supabaseSyncManager.pushSupplierToCloud(cloudMerchantId(), supplier.copy(id = if (supplier.id > 0) supplier.id else id))
                _uiState.value = _uiState.value.copy(lastSuccessMessage = "✅ ${st.suppliersTabLabel}: ${supplier.name}")
            } catch (_: DuplicatePartyException) {
                _uiState.value = _uiState.value.copy(lastSuccessMessage = "⚠️ ${st.msgDuplicateContactError}")
            }
        }
    }

    fun deleteSupplier(supplierId: Long) {
        if (!requirePermission(RbacPolicy.PERM_SUPPLIERS_MANAGE)) return
        viewModelScope.launch {
            repository.deleteSupplier(supplierId)
            supabaseSyncManager.deleteSupplierFromCloud(cloudMerchantId(), supplierId)
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "✅ ${currentStrings().suppliersTabLabel}: ${currentStrings().delete}")
        }
    }

    // ==================== STAFF & RBAC MANAGEMENT (TABLE 2) ====================
    fun setStaffManagementOpen(open: Boolean) {
        if (open && !requirePermission(RbacPolicy.PERM_STAFF_MANAGE)) return
        _uiState.value = _uiState.value.copy(isStaffManagementOpen = open)
        if (open) {
            refreshStaffList()
        }
    }

    fun refreshStaffList() {
        val mId = cloudMerchantId()
        if (mId.isBlank()) return
        viewModelScope.launch {
            val list = supabaseSyncManager.fetchMerchantStaffList(mId).getOrNull().orEmpty()
            _uiState.value = _uiState.value.copy(staffMembers = list)
        }
    }

    fun inviteOrUpdateStaff(
        email: String,
        displayName: String,
        role: MerchantRole,
        permissions: Map<String, Boolean>
    ) {
        if (!requirePermission(RbacPolicy.PERM_STAFF_MANAGE)) return
        val mId = cloudMerchantId()
        if (mId.isBlank()) return
        val alreadyExists = _uiState.value.staffMembers.any { it.email.equals(email.trim(), ignoreCase = true) }
        val sensitiveAction = if (alreadyExists) SensitiveActionAllowlist.STAFF_ROLE_CHANGE else SensitiveActionAllowlist.STAFF_INVITE
        viewModelScope.launch {
            if (!enforceServerSensitiveAction(sensitiveAction, mId)) return@launch
            val res = supabaseSyncManager.manageMerchantUser(
                merchantId = mId,
                action = "INVITE_OR_UPSERT",
                targetEmail = email,
                role = role,
                permissions = permissions,
                displayName = displayName
            )
            if (res.success) {
                refreshStaffList()
                _uiState.value = _uiState.value.copy(lastSuccessMessage = "✅ Staff updated (${role.name})")
            } else {
                _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ ${res.errorMessage}")
            }
        }
    }

    fun deactivateStaff(targetUserId: String) {
        if (!requirePermission(RbacPolicy.PERM_STAFF_MANAGE)) return
        val mId = cloudMerchantId()
        if (mId.isBlank()) return
        viewModelScope.launch {
            if (!enforceServerSensitiveAction(SensitiveActionAllowlist.STAFF_REVOKE, mId)) return@launch
            val res = supabaseSyncManager.manageMerchantUser(
                merchantId = mId,
                action = "DEACTIVATE",
                targetUserId = targetUserId
            )
            if (res.success) {
                refreshStaffList()
                _uiState.value = _uiState.value.copy(lastSuccessMessage = "Staff access revoked")
            } else {
                _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ ${res.errorMessage}")
            }
        }
    }

    // ==================== LEDGER ====================
    fun setLedgerFilter(filter: String) {
        _uiState.value = _uiState.value.copy(ledgerFilter = filter)
    }

    fun setLedgerTimeFilter(filter: String) {
        _uiState.value = _uiState.value.copy(ledgerTimeFilter = filter)
    }

    fun setLedgerSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(ledgerSearchQuery = query)
    }

    fun setSelectedTxDetail(tx: TransactionRecord?) {
        _uiState.value = _uiState.value.copy(selectedTxDetail = tx)
    }

    fun addDailyBookEntry(
        entryTitle: String,
        partyName: String,
        amount: Double,
        paymentMode: String,
        notes: String,
        explicitTypeOverride: String? = null,
        entryTimestamp: Long = System.currentTimeMillis(),
        partyId: Long? = null,
        partyType: String = "",
        partyPhone: String = ""
    ) {
        if (!requirePermission(RbacPolicy.PERM_TRANSACTIONS_CREATE)) return
        if (amount <= 0.0) return
        viewModelScope.launch {
            dailyEntryMutex.withLock {
                val st = currentStrings()
                val routing = DailyBookTitleRouter.resolveRoutingForTitle(entryTitle, explicitTypeOverride)
                val cleanParty = partyName.trim().ifBlank { routing.normalizedTitle }
                val res = repository.addDailyBookEntryAtomic(
                    entryTitle = routing.normalizedTitle,
                    partyName = cleanParty,
                    amount = amount,
                    routedType = routing.routedType,
                    paymentMode = paymentMode,
                    notes = notes,
                    timestamp = entryTimestamp,
                    partyId = partyId,
                    partyType = partyType,
                    partyPhone = partyPhone.trim()
                )
                val mId = cloudMerchantId()
                supabaseSyncManager.pushTransactionToCloud(mId, res.transaction)
                res.updatedCustomer?.let { supabaseSyncManager.pushCustomerToCloud(mId, it) }
                res.updatedSupplier?.let { supabaseSyncManager.pushSupplierToCloud(mId, it) }
                _uiState.value = _uiState.value.copy(
                    lastSuccessMessage = "✅ '${st.localizedTitle(routing.normalizedTitle)}' (₹${amount.toInt()}) • ${st.msgDailyEntrySaved}".toEnglishDigits()
                )
            }
        }
    }

    fun deleteTransaction(tx: TransactionRecord) {
        if (!requirePermission(RbacPolicy.PERM_STAFF_MANAGE)) return
        if (tx.id <= 0L) return
        viewModelScope.launch {
            dailyEntryMutex.withLock {
                val res = repository.deleteTransactionAtomic(tx.id)
                val deleted = res.transaction ?: return@withLock
                val mId = cloudMerchantId()
                supabaseSyncManager.deleteTransactionFromCloud(mId, deleted.id, deleted.cloudId)
                res.affectedCustomers.forEach { supabaseSyncManager.pushCustomerToCloud(mId, it) }
                res.affectedSuppliers.forEach { supabaseSyncManager.pushSupplierToCloud(mId, it) }
                _uiState.value = _uiState.value.copy(
                    selectedTxDetail = if (_uiState.value.selectedTxDetail?.id == deleted.id) null else _uiState.value.selectedTxDetail,
                    lastSuccessMessage = "✅ Entry deleted & party balance reconciled (₹${deleted.amount.toInt()})".toEnglishDigits()
                )
            }
        }
    }

    fun updateTransaction(updated: TransactionRecord) {
        if (!requirePermission(RbacPolicy.PERM_TRANSACTIONS_CREATE)) return
        if (updated.id <= 0L || updated.amount <= 0.0) return
        if (updated.type != "SELL" && updated.type != "BUY") return
        viewModelScope.launch {
            dailyEntryMutex.withLock {
                val res = repository.updateTransactionAtomic(updated)
                val saved = res.transaction ?: return@withLock
                val mId = cloudMerchantId()
                supabaseSyncManager.pushTransactionToCloud(mId, saved)
                res.affectedCustomers.forEach { supabaseSyncManager.pushCustomerToCloud(mId, it) }
                res.affectedSuppliers.forEach { supabaseSyncManager.pushSupplierToCloud(mId, it) }
                _uiState.value = _uiState.value.copy(
                    selectedTxDetail = if (_uiState.value.selectedTxDetail?.id == saved.id) saved else _uiState.value.selectedTxDetail,
                    lastSuccessMessage = "✅ Entry updated & party balance reconciled (₹${saved.amount.toInt()})".toEnglishDigits()
                )
            }
        }
    }

    // ==================== GOOGLE DRIVE BACKUP & RESTORE ====================
    fun setDriveBackupModalOpen(open: Boolean) {
        _uiState.value = _uiState.value.copy(isDriveBackupModalOpen = open)
    }

    fun setDriveRestoreModalOpen(open: Boolean) {
        _uiState.value = _uiState.value.copy(isDriveRestoreModalOpen = open)
    }

    fun updateRegisteredEmail(email: String) {
        val st = currentStrings()
        if (_uiState.value.merchantProfile.isRegistered) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "🔒 ${st.msgEmailLocked}")
            return
        }
        val cleanEmail = email.trim()
        if (cleanEmail.isNotBlank()) {
            prefs.edit().putString("merchant_email", cleanEmail).apply()
            val updated = _uiState.value.merchantProfile.copy(email = cleanEmail)
            _uiState.value = _uiState.value.copy(
                merchantProfile = updated,
                lastSuccessMessage = "${st.msgDriveEmailSet} ($cleanEmail)"
            )
            syncMerchantToAdminList(updated)
        }
    }

    fun performGoogleDriveBackup(uri: Uri?, onComplete: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val st = currentStrings()
            try {
                val profile = _uiState.value.merchantProfile
                val jsonContent = cloudBackupManager.createBackupJson(profile)
                if (uri != null) {
                    val success = cloudBackupManager.writeBackupToUri(uri, jsonContent)
                    if (success) {
                        _uiState.value = _uiState.value.copy(
                            isDriveBackupModalOpen = false,
                            lastSuccessMessage = "${st.msgDriveBackupSuccess} (${profile.email})"
                        )
                        onComplete(true, st.msgDriveBackupSuccess)
                    } else {
                        onComplete(false, st.msgDriveBackupFail)
                    }
                } else {
                    cloudBackupManager.shareBackup(jsonContent, profile.storeName, profile.email)
                    _uiState.value = _uiState.value.copy(isDriveBackupModalOpen = false)
                    onComplete(true, "${profile.email} • Google Drive")
                }
            } catch (e: Exception) {
                onComplete(false, e.localizedMessage ?: st.msgDriveBackupFail)
            }
        }
    }

    fun shareGoogleDriveBackup() {
        viewModelScope.launch {
            try {
                val profile = _uiState.value.merchantProfile
                val json = cloudBackupManager.createBackupJson(profile)
                cloudBackupManager.shareBackup(json, profile.storeName, profile.email)
            } catch (_: Exception) { }
        }
    }

    fun performGoogleDriveRestore(uri: Uri, onComplete: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val st = currentStrings()
            try {
                val jsonContent = cloudBackupManager.readBackupFromUri(uri)
                if (jsonContent.isNullOrBlank()) {
                    onComplete(false, st.msgDriveEmptyFile)
                    return@launch
                }

                val restoreResult = cloudBackupManager.restoreBackupFromJson(jsonContent) { restoredProfile ->
                    prefs.edit()
                        .putString("shop_address", restoredProfile.shopAddress)
                        .putString("gst_number", restoredProfile.gstNumber)
                        .apply()
                    _uiState.value = _uiState.value.copy(merchantProfile = restoredProfile)
                }
                if (!restoreResult.success) {
                    onComplete(false, restoreResult.message)
                    return@launch
                }

                val profile = _uiState.value.merchantProfile
                _uiState.value = _uiState.value.copy(
                    isDriveRestoreModalOpen = false,
                    lastSuccessMessage = "${st.msgDriveRestoreSuccess} (${restoreResult.productsCount} / ${restoreResult.transactionsCount})".toEnglishDigits()
                )
                supabaseSyncManager.syncAllLocalToCloud(cloudMerchantId(), profile) { _, _ -> }
                onComplete(true, st.msgDriveRestoreSuccess)
            } catch (e: Throwable) {
                onComplete(false, e.localizedMessage ?: st.msgDriveEmptyFile)
            }
        }
    }

    fun syncSupabaseNow(onComplete: (Boolean, String) -> Unit = { _, _ -> }) {
        val st = currentStrings()
        val mId = cloudMerchantId()
        val profile = _uiState.value.merchantProfile
        supabaseSyncManager.syncAllLocalToCloud(
            merchantId = mId,
            profile = profile
        ) { success, msg ->
            refreshScopeSyncStatusInUi()
            if (success) {
                _uiState.value = _uiState.value.copy(
                    cloudSyncStatusText = "🟢 Supabase Cloud Sync",
                    lastSuccessMessage = st.msgSupabaseSynced
                )
            } else {
                _uiState.value = _uiState.value.copy(lastSuccessMessage = msg)
            }
            onComplete(success, msg)
        }
    }

    fun replayTransaction(tx: TransactionRecord) {
        val profile = _uiState.value.merchantProfile
        val isPaidPayment = tx.type == "SELL" &&
            !tx.paymentMode.contains("ઉધાર", ignoreCase = true) &&
            !tx.paymentMode.equals("Udhar", ignoreCase = true) &&
            !tx.entryTitle.contains("ઉધાર")
        if (!profile.soundboxEnabled || !isPaidPayment) return
        soundboxEngine.announcePayment(
            shopName = profile.storeName,
            amount = tx.amount,
            language = profile.soundboxLanguage,
            soundboxEnabled = true
        )
    }

    fun setLanguageModalOpen(open: Boolean) {
        _uiState.value = _uiState.value.copy(isLanguageModalOpen = open)
    }

    fun selectLanguage(lang: String) {
        val resolvedLang = lang.trim().ifBlank { "ગુજરાતી" }
        prefs.edit()
            .putString("active_language", resolvedLang)
            .putString("soundbox_language", resolvedLang)
            .apply()

        val updatedProfile = _uiState.value.merchantProfile.copy(
            activeLanguage = resolvedLang,
            soundboxLanguage = resolvedLang
        )
        _uiState.value = _uiState.value.copy(
            merchantProfile = updatedProfile,
            isLanguageModalOpen = false
        )
        supabaseSyncManager.pushMerchantProfileSafeToCloud(cloudMerchantId(), updatedProfile)
    }

    fun setAndroidExportModalOpen(open: Boolean) {
        _uiState.value = _uiState.value.copy(isAndroidExportModalOpen = open)
    }

    fun setScreenshotsModalOpen(open: Boolean) {
        _uiState.value = _uiState.value.copy(isScreenshotsModalOpen = open)
    }

    // ==================== PLATFORM ADMIN & AAL2 MFA VERIFICATION (ITEMS 09-10) ====================
    fun setAdminPinDialogOpen(open: Boolean) {
        _uiState.value = _uiState.value.copy(
            isAdminPinDialogOpen = open,
            adminPinInput = "",
            adminPinError = false,
            mfaVerifyError = null
        )
        if (open) {
            refreshPlatformAdminStatus()
        }
    }

    /**
     * Elevates the main SupabaseAuthManager + PosViewModel AuthSession ONLY when a genuine
     * server-verified Supabase AAL2 JWT is returned by the TOTP Module.
     * Local/offline TOTP results are strictly rejected so they can never elevate AAL2.
     */
    fun applyElevatedAal2Session(result: TotpVerificationResult): Boolean {
        if (!result.isAal2 || result.accessToken.isBlank()) {
            return false
        }
        val fallbackEmail = _uiState.value.authSession?.email.orEmpty()
        val persisted = authManager.persistElevatedAal2Session(
            accessToken = result.accessToken,
            refreshToken = result.refreshToken,
            fallbackEmail = fallbackEmail
        ).getOrNull() ?: return false

        val updatedAdmin = _uiState.value.platformAdminStatus.copy(
            aal = persisted.aal,
            isAal2 = persisted.isAal2
        )
        _uiState.value = _uiState.value.copy(
            authSession = persisted,
            isAuthenticated = persisted.isAuthenticated,
            platformAdminStatus = updatedAdmin,
            isAdminLoggedIn = updatedAdmin.isPlatformAdmin && updatedAdmin.isAal2 && persisted.isAal2
        )
        refreshPlatformAdminStatus()
        return true
    }

    suspend fun authorizeSensitiveApiAction(
        action: String,
        merchantId: String = cloudMerchantId(),
        factorId: String = ""
    ): Result<Boolean> {
        val token = _uiState.value.authSession?.accessToken.orEmpty()
        if (token.isBlank()) {
            return Result.failure(SecurityException(currentStrings().authSignInRequired))
        }
        return totpController.authorizeSensitiveAction(
            accessToken = token,
            action = action,
            merchantId = merchantId,
            factorId = factorId
        )
    }

    fun refreshPlatformAdminStatus() {
        val session = _uiState.value.authSession ?: return
        if (!authManager.isConfigured() || !session.isAuthenticated) return
        viewModelScope.launch {
            val statusRes = supabaseSyncManager.resolveMyPlatformAdmin()
            statusRes.getOrNull()?.let { st ->
                val currentSession = _uiState.value.authSession
                val verifiedAal2 = st.isAal2 && currentSession?.isAal2 == true
                val emailOtpUnlocked = superAdminAuthController.uiState.value.canAccessDashboard &&
                    st.role == PlatformAdminRole.SUPER_ADMIN
                _uiState.value = _uiState.value.copy(
                    platformAdminStatus = st.copy(
                        aal = if (verifiedAal2) "aal2" else st.aal,
                        isAal2 = verifiedAal2
                    ),
                    isAdminLoggedIn = st.isPlatformAdmin && isEligibleAdminConsoleRole(st.role) &&
                        (emailOtpUnlocked || verifiedAal2)
                )
            }
        }
    }

    fun openAdminConsoleIfVerified(): Boolean {
        val status = _uiState.value.platformAdminStatus
        val session = _uiState.value.authSession
        if (!status.isPlatformAdmin || !isEligibleAdminConsoleRole(status.role)) {
            _uiState.value = _uiState.value.copy(
                isAdminLoggedIn = false,
                mfaVerifyError = currentStrings().msgAdminNotAuthorized
            )
            return false
        }
        val isVerifiedAdmin = superAdminAuthController.uiState.value.canAccessDashboard ||
            (status.isAal2 && session?.isAal2 == true)
        if (!isVerifiedAdmin) {
            _uiState.value = _uiState.value.copy(
                isAdminLoggedIn = false,
                isAdminPinDialogOpen = true,
                mfaVerifyError = "Super Admin Dashboard ખોલવા માટે 6-અંકનો Email OTP ચકાસો.",
                lastSuccessMessage = "🔐 Super Admin Dashboard ખોલવા માટે 6-અંકનો Email OTP ચકાસો."
            )
            return false
        }
        val current = _uiState.value.currentScreen
        val updatedStack = if (current != AppScreen.SUPER_ADMIN && current != AppScreen.SPLASH && current != AppScreen.AUTH_REGISTRATION && _uiState.value.backStack.lastOrNull() != current) {
            _uiState.value.backStack + current
        } else {
            _uiState.value.backStack
        }
        _uiState.value = _uiState.value.copy(
            isAdminLoggedIn = true,
            isAdminPinDialogOpen = false,
            mfaVerifyError = null,
            previousScreen = current,
            currentScreen = AppScreen.SUPER_ADMIN,
            backStack = updatedStack
        )
        viewModelScope.launch {
            supabaseSyncManager.pullSuperAdminGlobalData()
        }
        return true
    }

    fun refreshSuperAdminGlobalData() {
        viewModelScope.launch {
            val ok = supabaseSyncManager.pullSuperAdminGlobalData()
            if (ok) {
                _uiState.value = _uiState.value.copy(
                    lastSuccessMessage = "🔄 Super Admin live data refreshed"
                )
            }
        }
    }

    /**
     * Opens the dedicated Super Admin Security Portal.
     * - If the user already holds a verified SUPER_ADMIN session (via 2-step Email OTP), opens SUPER_ADMIN directly.
     * - Otherwise routes to AppScreen.SUPER_ADMIN_AUTH (Email + Password -> 6-Digit Email OTP).
     */
    fun openSuperAdminPortal() {
        val status = _uiState.value.platformAdminStatus
        val session = _uiState.value.authSession
        val isAlreadyVerified = status.isPlatformAdmin &&
            status.role == PlatformAdminRole.SUPER_ADMIN &&
            (superAdminAuthController.uiState.value.canAccessDashboard ||
                (_uiState.value.isAdminLoggedIn && session?.isAuthenticated == true))
        if (isAlreadyVerified) {
            openAdminConsoleIfVerified()
            return
        }
        val current = _uiState.value.currentScreen
        val updatedStack = if (current != AppScreen.SUPER_ADMIN_AUTH &&
            current != AppScreen.SUPER_ADMIN &&
            current != AppScreen.SPLASH &&
            _uiState.value.backStack.lastOrNull() != current
        ) {
            _uiState.value.backStack + current
        } else {
            _uiState.value.backStack
        }
        _uiState.value = _uiState.value.copy(
            isAdminPinDialogOpen = false,
            previousScreen = current,
            currentScreen = AppScreen.SUPER_ADMIN_AUTH,
            backStack = updatedStack
        )
        viewModelScope.launch {
            superAdminAuthController.evaluateCurrentSession(_uiState.value.authSession)
        }
    }

    /**
     * Cleanly signs out current session inside Super Admin Security Portal so operator can log in
     * with a different bootstrapped SUPER_ADMIN account.
     */
    fun signOutSuperAdminForSwitchAccount() {
        val token = _uiState.value.authSession?.accessToken.orEmpty()
        viewModelScope.launch {
            runCatching { authManager.signOut(token) }
            totpController.resetSessionState()
            superAdminAuthController.reset()
            _uiState.value = _uiState.value.copy(
                authSession = null,
                isAuthenticated = false,
                isAdminLoggedIn = false,
                platformAdminStatus = PlatformAdminStatus(),
                isAdminPinDialogOpen = false,
                mfaVerifyError = null,
                currentScreen = AppScreen.SUPER_ADMIN_AUTH
            )
        }
    }

    fun updateAdminPinInput(input: String) {
        val normalized = input.toEnglishDigits()
        if (normalized.length <= 6 && normalized.all { it in '0'..'9' }) {
            _uiState.value = _uiState.value.copy(
                adminPinInput = normalized,
                adminPinError = false,
                mfaVerifyError = null
            )
        }
    }

    fun verifyAdminMfaTotp(totpCodeInput: String = _uiState.value.adminPinInput) {
        val cleanCode = totpCodeInput.toEnglishDigits().trim()
        val session = _uiState.value.authSession
        if (session == null || !session.isAuthenticated) {
            _uiState.value = _uiState.value.copy(
                adminPinError = true,
                mfaVerifyError = currentStrings().authSignInRequired
            )
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isMfaVerifyLoading = true, mfaVerifyError = null)
            val mfaRes = authManager.verifyTotpForAal2(session.accessToken, cleanCode)
            if (mfaRes.isFailure) {
                _uiState.value = _uiState.value.copy(
                    isMfaVerifyLoading = false,
                    adminPinError = true,
                    mfaVerifyError = mfaRes.exceptionOrNull()?.message ?: "MFA verification failed"
                )
                return@launch
            }
            val aal2Session = mfaRes.getOrThrow()
            if (!aal2Session.isAal2) {
                _uiState.value = _uiState.value.copy(
                    isMfaVerifyLoading = false,
                    adminPinError = true,
                    isAdminLoggedIn = false,
                    mfaVerifyError = currentStrings().msgAal2Required
                )
                return@launch
            }
            authManager.saveSession(aal2Session)
            _uiState.value = _uiState.value.copy(
                authSession = aal2Session,
                isAuthenticated = true
            )
            val status = supabaseSyncManager.resolveMyPlatformAdmin().getOrNull() ?: PlatformAdminStatus()
            if (!status.isPlatformAdmin || !isEligibleAdminConsoleRole(status.role)) {
                _uiState.value = _uiState.value.copy(
                    isMfaVerifyLoading = false,
                    adminPinError = true,
                    isAdminLoggedIn = false,
                    platformAdminStatus = status,
                    mfaVerifyError = currentStrings().msgAdminNotAuthorized
                )
                return@launch
            }
            if (!status.isAal2) {
                _uiState.value = _uiState.value.copy(
                    isMfaVerifyLoading = false,
                    adminPinError = true,
                    isAdminLoggedIn = false,
                    platformAdminStatus = status,
                    mfaVerifyError = currentStrings().msgAal2Required
                )
                return@launch
            }
            val current = _uiState.value.currentScreen
            val updatedStack = if (current != AppScreen.SUPER_ADMIN && current != AppScreen.SPLASH && current != AppScreen.AUTH_REGISTRATION && _uiState.value.backStack.lastOrNull() != current) {
                _uiState.value.backStack + current
            } else {
                _uiState.value.backStack
            }
            _uiState.value = _uiState.value.copy(
                isMfaVerifyLoading = false,
                adminPinError = false,
                mfaVerifyError = null,
                platformAdminStatus = status,
                isAdminLoggedIn = true,
                isAdminPinDialogOpen = false,
                previousScreen = current,
                currentScreen = AppScreen.SUPER_ADMIN,
                backStack = updatedStack
            )
            totpController.refreshStatus(aal2Session.accessToken, aal2Session.authUid)
            supabaseSyncManager.pullSuperAdminGlobalData()
        }
    }

    // ==================== PLATFORM ADMIN ACTIONS (ALL RBAC + AAL2 + SERVER RPC GATED) ====================
    fun adminGenerateKeyForMerchant(merchantId: String): String {
        if (!requirePlatformAdmin(requireAal2 = true)) return ""
        val randomSuffix = (1000..9999).random()
        val generatedKey = "1MONTH-MYPAY-$randomSuffix"
        if (authManager.isConfigured()) {
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLATFORM_ADMIN_GENERATE_KEY, merchantId)) return@launch
                val res = supabaseSyncManager.generateLicenseKeyViaEndpoint(
                    planId = "PLAN-1M",
                    planName = "1 Month Starter Pro",
                    durationDays = 30,
                    targetMerchantId = merchantId,
                    licenseKey = generatedKey
                )
                res.onSuccess { serverKey ->
                    val updated = _adminMerchants.value.map { m ->
                        if (m.id == merchantId) m.copy(lastGeneratedKey = serverKey) else m
                    }
                    _adminMerchants.value = updated
                    saveMerchantsToPrefs(updated)
                    _uiState.value = _uiState.value.copy(generatedLicenseKey = serverKey)
                }.onFailure { err ->
                    _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ ${err.message}")
                }
            }
            return generatedKey
        }
        val updated = _adminMerchants.value.map { m ->
            if (m.id == merchantId) m.copy(lastGeneratedKey = generatedKey) else m
        }
        _adminMerchants.value = updated
        saveMerchantsToPrefs(updated)
        _uiState.value = _uiState.value.copy(generatedLicenseKey = generatedKey)
        return generatedKey
    }

    fun adminActivateTrialToPro(merchantId: String, days: Int = 30) {
        if (!requirePlatformAdmin(requireAal2 = true)) return
        val planLabel = "Vyapar Pro ($days Days)"
        if (authManager.isConfigured()) {
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLATFORM_ADMIN_ACTIVATE_PRO, merchantId)) return@launch
                val res = supabaseSyncManager.manageMerchantSubscription(
                    merchantId = merchantId,
                    action = "ACTIVATE_PRO",
                    planName = planLabel,
                    addDays = days
                )
                if (res.success) {
                    supabaseSyncManager.pullAdminMerchantsInternal()
                } else {
                    _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ ${res.errorMessage}")
                }
            }
            return
        }
        val updated = _adminMerchants.value.map { m ->
            if (m.id == merchantId) m.copy(isTrial = false, plan = planLabel, daysRemaining = days, status = "ACTIVE") else m
        }
        _adminMerchants.value = updated
        saveMerchantsToPrefs(updated)
    }

    fun adminExtendMerchant(id: String, days: Int) {
        if (!requirePlatformAdmin(requireAal2 = true)) return
        if (authManager.isConfigured()) {
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLATFORM_ADMIN_EXTEND_MERCHANT, id)) return@launch
                val res = supabaseSyncManager.manageMerchantSubscription(
                    merchantId = id,
                    action = "EXTEND_DAYS",
                    addDays = days
                )
                if (res.success) {
                    supabaseSyncManager.pullAdminMerchantsInternal()
                } else {
                    _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ ${res.errorMessage}")
                }
            }
            return
        }
        val updated = _adminMerchants.value.map { m ->
            if (m.id == id) m.copy(plan = "Extended (+${days}d)", daysRemaining = m.daysRemaining + days, isTrial = false, status = "ACTIVE") else m
        }
        _adminMerchants.value = updated
        saveMerchantsToPrefs(updated)
    }

    fun adminDeleteMerchant(id: String) {
        if (!requirePlatformAdmin(requireAal2 = true, requireSuperAdminOnly = true)) return
        if (authManager.isConfigured()) {
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLATFORM_ADMIN_DELETE_MERCHANT, id)) return@launch
                val res = supabaseSyncManager.manageMerchantSubscription(
                    merchantId = id,
                    action = "DELETE_MERCHANT"
                )
                if (res.success) {
                    supabaseSyncManager.pullAdminMerchantsInternal()
                } else {
                    _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ ${res.errorMessage}")
                }
            }
            return
        }
        val updated = _adminMerchants.value.filter { it.id != id }
        _adminMerchants.value = updated
        saveMerchantsToPrefs(updated)
    }

    fun adminToggleMerchantStatus(id: String) {
        if (!requirePlatformAdmin(requireAal2 = true)) return
        val target = _adminMerchants.value.firstOrNull { it.id == id } ?: return
        val newStatus = if (target.status == "ACTIVE") "SUSPENDED" else "ACTIVE"
        if (authManager.isConfigured()) {
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLATFORM_ADMIN_TOGGLE_STATUS, id)) return@launch
                val res = supabaseSyncManager.manageMerchantSubscription(
                    merchantId = id,
                    action = "SET_STATUS",
                    status = newStatus
                )
                if (res.success) {
                    supabaseSyncManager.pullAdminMerchantsInternal()
                } else {
                    _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ ${res.errorMessage}")
                }
            }
            return
        }
        val updated = _adminMerchants.value.map { m ->
            if (m.id == id) m.copy(status = newStatus) else m
        }
        _adminMerchants.value = updated
        saveMerchantsToPrefs(updated)
    }

    fun adminAddMerchant(
        storeName: String,
        ownerName: String,
        upiId: String,
        plan: String = "વેપારી પ્રો પ્લાન",
        mobileNumber: String = "9876543210",
        category: String = "કરિયાણું & જનરલ સ્ટોર",
        isTrial: Boolean = false
    ) {
        if (!requirePlatformAdmin(requireAal2 = true)) return
        val newId = "MER-" + (105..999).random()
        val newM = AdminMerchantAudit(
            id = newId,
            storeName = storeName,
            ownerName = ownerName,
            mobileNumber = mobileNumber,
            upiId = upiId,
            category = category,
            plan = plan,
            isTrial = isTrial,
            expiry = "30-Nov-2026",
            daysRemaining = if (isTrial) 7 else 365,
            referrals = 0,
            status = "ACTIVE"
        )
        val updated = listOf(newM) + _adminMerchants.value
        _adminMerchants.value = updated
        saveMerchantsToPrefs(updated)
    }

    fun adminCreatePlan(name: String, price: Double, durationDays: Int, badge: String, desc: String, features: List<String>) {
        if (!requirePlatformAdmin(requireAal2 = true)) return
        val newPlan = SubscriptionPlan(
            id = "PLAN-" + (100..999).random(),
            name = name,
            price = price,
            durationDays = durationDays,
            badge = badge.ifBlank { "CUSTOM" },
            description = desc,
            features = features
        )
        if (authManager.isConfigured()) {
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLATFORM_ADMIN_MANAGE_PLAN, "")) return@launch
                val updated = _subscriptionPlans.value + newPlan
                _subscriptionPlans.value = updated
                savePlansToPrefs(updated)
                supabaseSyncManager.pushSubscriptionPlan(newPlan)
            }
            return
        }
        val updated = _subscriptionPlans.value + newPlan
        _subscriptionPlans.value = updated
        savePlansToPrefs(updated)
        supabaseSyncManager.pushSubscriptionPlan(newPlan)
    }

    fun adminEditPlan(id: String, name: String, price: Double, durationDays: Int, badge: String, desc: String, features: List<String>) {
        if (!requirePlatformAdmin(requireAal2 = true)) return
        if (authManager.isConfigured()) {
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLATFORM_ADMIN_MANAGE_PLAN, "")) return@launch
                var editedPlan: SubscriptionPlan? = null
                val updated = _subscriptionPlans.value.map { p ->
                    if (p.id == id) p.copy(name = name, price = price, durationDays = durationDays, badge = badge, description = desc, features = features).also { editedPlan = it } else p
                }
                _subscriptionPlans.value = updated
                savePlansToPrefs(updated)
                editedPlan?.let { supabaseSyncManager.pushSubscriptionPlan(it) }
            }
            return
        }
        var editedPlan: SubscriptionPlan? = null
        val updated = _subscriptionPlans.value.map { p ->
            if (p.id == id) p.copy(name = name, price = price, durationDays = durationDays, badge = badge, description = desc, features = features).also { editedPlan = it } else p
        }
        _subscriptionPlans.value = updated
        savePlansToPrefs(updated)
        editedPlan?.let { supabaseSyncManager.pushSubscriptionPlan(it) }
    }

    fun adminDeletePlan(id: String) {
        if (!requirePlatformAdmin(requireAal2 = true)) return
        if (authManager.isConfigured()) {
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLATFORM_ADMIN_MANAGE_PLAN, "")) return@launch
                val updated = _subscriptionPlans.value.filter { it.id != id }
                _subscriptionPlans.value = updated
                savePlansToPrefs(updated)
                supabaseSyncManager.deleteSubscriptionPlan(id)
            }
            return
        }
        val updated = _subscriptionPlans.value.filter { it.id != id }
        _subscriptionPlans.value = updated
        savePlansToPrefs(updated)
        supabaseSyncManager.deleteSubscriptionPlan(id)
    }

    fun adminAddReferralScheme(title: String, targetReferrals: Int, rewardDays: Int, rewardDesc: String) {
        if (!requirePlatformAdmin(requireAal2 = true)) return
        val newScheme = ReferralScheme(
            id = "REF-" + (10..99).random(),
            title = title,
            targetReferrals = targetReferrals,
            rewardDays = rewardDays,
            rewardDescription = rewardDesc,
            isActive = true
        )
        if (authManager.isConfigured()) {
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLATFORM_ADMIN_MANAGE_REFERRAL, "")) return@launch
                val updated = _referralSchemes.value + newScheme
                _referralSchemes.value = updated
                saveReferralsToPrefs(updated)
                supabaseSyncManager.pushReferralScheme(newScheme)
            }
            return
        }
        val updated = _referralSchemes.value + newScheme
        _referralSchemes.value = updated
        saveReferralsToPrefs(updated)
        supabaseSyncManager.pushReferralScheme(newScheme)
    }

    fun adminEditReferralScheme(id: String, title: String, targetReferrals: Int, rewardDays: Int, rewardDesc: String, isActive: Boolean) {
        if (!requirePlatformAdmin(requireAal2 = true)) return
        if (authManager.isConfigured()) {
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLATFORM_ADMIN_MANAGE_REFERRAL, "")) return@launch
                var editedScheme: ReferralScheme? = null
                val updated = _referralSchemes.value.map { s ->
                    if (s.id == id) s.copy(title = title, targetReferrals = targetReferrals, rewardDays = rewardDays, rewardDescription = rewardDesc, isActive = isActive).also { editedScheme = it } else s
                }
                _referralSchemes.value = updated
                saveReferralsToPrefs(updated)
                editedScheme?.let { supabaseSyncManager.pushReferralScheme(it) }
            }
            return
        }
        var editedScheme: ReferralScheme? = null
        val updated = _referralSchemes.value.map { s ->
            if (s.id == id) s.copy(title = title, targetReferrals = targetReferrals, rewardDays = rewardDays, rewardDescription = rewardDesc, isActive = isActive).also { editedScheme = it } else s
        }
        _referralSchemes.value = updated
        saveReferralsToPrefs(updated)
        editedScheme?.let { supabaseSyncManager.pushReferralScheme(it) }
    }

    fun adminDeleteReferralScheme(id: String) {
        if (!requirePlatformAdmin(requireAal2 = true)) return
        if (authManager.isConfigured()) {
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLATFORM_ADMIN_MANAGE_REFERRAL, "")) return@launch
                val updated = _referralSchemes.value.filter { it.id != id }
                _referralSchemes.value = updated
                saveReferralsToPrefs(updated)
                supabaseSyncManager.deleteReferralScheme(id)
            }
            return
        }
        val updated = _referralSchemes.value.filter { it.id != id }
        _referralSchemes.value = updated
        saveReferralsToPrefs(updated)
        supabaseSyncManager.deleteReferralScheme(id)
    }

    fun confirmPlanPayment(plan: SubscriptionPlan, utrNumber: String) {
        if (!requirePermission(RbacPolicy.PERM_BILLING_MANAGE)) return
        val mId = cloudMerchantId()
        val record = LicenseOrPaymentRecord(
            id = "UTR-${System.currentTimeMillis()}",
            recordType = "UTR_PAYMENT",
            merchantId = mId,
            planId = plan.id,
            planName = plan.name.toEnglishDigits(),
            amount = plan.price,
            durationDays = plan.durationDays,
            utrNumber = utrNumber.trim().toEnglishDigits(),
            status = "SUBMITTED"
        )
        if (authManager.isConfigured()) {
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLAN_CHANGE, mId)) return@launch
                val res = supabaseSyncManager.submitUtrViaEndpoint(record)
                _uiState.value = _uiState.value.copy(
                    lastSuccessMessage = if (res.success) {
                        "🧾 UTR submitted for admin verification (${record.utrNumber})"
                    } else {
                        "⛔ ${res.errorMessage}"
                    }
                )
            }
        } else {
            val st = currentStrings()
            val addedDays = plan.durationDays
            val newDays = _uiState.value.merchantProfile.daysRemaining + addedDays
            val updatedProfile = _uiState.value.merchantProfile.copy(
                activePlan = plan.name.toEnglishDigits(),
                daysRemaining = newDays,
                isTrialActive = false
            )
            prefs.edit()
                .putString("active_plan", plan.name.toEnglishDigits())
                .putInt("days_remaining", newDays)
                .putBoolean("is_trial_active", false)
                .apply()
            _uiState.value = _uiState.value.copy(
                merchantProfile = updatedProfile,
                lastSuccessMessage = "🎉 ${st.localizedPlanName(plan.id, plan.name)} • ${st.msgPlanActivated} (+$addedDays)".toEnglishDigits()
            )
        }
    }

    fun adminUpdateSbi(accNumber: String, ifsc: String, branch: String) {
        if (!requirePlatformAdmin(requireAal2 = true, requireSuperAdminOnly = true)) return
        val cleanAcc = accNumber.toEnglishDigits().trim()
        val cleanIfsc = ifsc.trim().uppercase(Locale.ENGLISH)
        val cleanBranch = branch.trim()
        if (cleanAcc.isBlank()) {
            _uiState.value = _uiState.value.copy(
                lastSuccessMessage = "⛔ SBI Update Failed: SBI Account Number is required"
            )
            return
        }
        val updated = PlatformSbiSettings(
            settingKey = "sbi_settlement",
            sbiAccount = cleanAcc,
            sbiIfsc = cleanIfsc,
            sbiBranch = cleanBranch,
            updatedAt = System.currentTimeMillis()
        )
        if (authManager.isConfigured()) {
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLATFORM_ADMIN_UPDATE_SBI, "")) {
                    val authErr = _uiState.value.mfaVerifyError?.takeIf { it.isNotBlank() }
                        ?: _uiState.value.lastSuccessMessage?.removePrefix("⛔")?.trim().orEmpty().ifBlank { "Authorization required" }
                    _uiState.value = _uiState.value.copy(
                        lastSuccessMessage = "⛔ SBI Update Failed: $authErr"
                    )
                    return@launch
                }
                val prevAcc = _uiState.value.sbiAccount
                val prevIfsc = _uiState.value.sbiIfsc
                val prevBranch = _uiState.value.sbiBranch
                // Optimistic UI update so the admin sees the submitted details immediately
                _uiState.value = _uiState.value.copy(
                    sbiAccount = cleanAcc,
                    sbiIfsc = cleanIfsc,
                    sbiBranch = cleanBranch
                )
                val result = supabaseSyncManager.updatePlatformSettingsViaEndpoint(updated)
                if (result.ok) {
                    // updatePlatformSettingsViaEndpoint already invoked onPlatformSettingsPulled with the server-confirmed row;
                    // do NOT trigger a redundant pullPlatformSettingsViaEndpoint() here.
                    val confirmedAcc = _uiState.value.sbiAccount.ifBlank { cleanAcc }
                    val confirmedIfsc = _uiState.value.sbiIfsc.ifBlank { cleanIfsc }
                    val confirmedBranch = _uiState.value.sbiBranch.ifBlank { cleanBranch }
                    saveSbiToPrefs(confirmedAcc, confirmedIfsc, confirmedBranch)
                    _uiState.value = _uiState.value.copy(
                        sbiAccount = confirmedAcc,
                        sbiIfsc = confirmedIfsc,
                        sbiBranch = confirmedBranch,
                        lastSuccessMessage = "✅ ${result.message.ifBlank { "SBI settings saved" }}"
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        sbiAccount = prevAcc,
                        sbiIfsc = prevIfsc,
                        sbiBranch = prevBranch,
                        lastSuccessMessage = "⛔ SBI Update Failed: ${result.message.ifBlank { "Server rejected update" }}"
                    )
                }
            }
        } else {
            saveSbiToPrefs(cleanAcc, cleanIfsc, cleanBranch)
            _uiState.value = _uiState.value.copy(
                sbiAccount = cleanAcc,
                sbiIfsc = cleanIfsc,
                sbiBranch = cleanBranch,
                lastSuccessMessage = "✅ SBI settings saved"
            )
        }
    }

    fun adminClearAllTransactions() {
        if (!requirePlatformAdmin(requireAal2 = true, requireSuperAdminOnly = true)) return
        viewModelScope.launch {
            if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLATFORM_ADMIN_RESET_STORE, cloudMerchantId())) return@launch
            val st = currentStrings()
            repository.deleteAllTransactions()
            _uiState.value = _uiState.value.copy(lastSuccessMessage = st.msgLedgerCleared)
        }
    }

    fun adminResetStoreToDefaults() {
        if (!requirePlatformAdmin(requireAal2 = true, requireSuperAdminOnly = true)) return
        viewModelScope.launch {
            if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLATFORM_ADMIN_RESET_STORE, cloudMerchantId())) return@launch
            val st = currentStrings()
            repository.deleteAllTransactions()
            repository.seedCategoryProducts(_uiState.value.merchantProfile.category)
            _uiState.value = _uiState.value.copy(lastSuccessMessage = st.msgStoreReset)
        }
    }

    fun clearGeneratedLicenseKey() {
        _uiState.value = _uiState.value.copy(generatedLicenseKey = "")
    }

    fun adminApproveUtrPayment(recordId: String, merchantId: String) {
        if (!requirePlatformAdmin(requireAal2 = true)) return
        val cleanId = recordId.trim()
        val cleanMerchantId = merchantId.trim()
        if (cleanId.isBlank()) return
        if (authManager.isConfigured()) {
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLATFORM_ADMIN_GENERATE_KEY, cleanMerchantId)) return@launch
                val res = supabaseSyncManager.reviewUtrPaymentViaEndpoint(
                    recordId = cleanId,
                    merchantId = cleanMerchantId,
                    approve = true
                )
                if (res.success) {
                    val updatedQueue = _uiState.value.utrPaymentQueue.map {
                        if (it.id == cleanId) it.copy(status = "APPROVED") else it
                    }
                    _uiState.value = _uiState.value.copy(
                        utrPaymentQueue = updatedQueue,
                        lastSuccessMessage = "✅ UTR Approved & Plan Activated"
                    )
                    supabaseSyncManager.pullSuperAdminGlobalData()
                } else {
                    _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ ${res.errorMessage}")
                }
            }
        } else {
            val updatedQueue = _uiState.value.utrPaymentQueue.map {
                if (it.id == cleanId) it.copy(status = "APPROVED") else it
            }
            _uiState.value = _uiState.value.copy(
                utrPaymentQueue = updatedQueue,
                lastSuccessMessage = "✅ UTR Approved & Plan Activated"
            )
        }
    }

    fun adminRejectUtrPayment(recordId: String, merchantId: String, reason: String = "Invalid UTR") {
        if (!requirePlatformAdmin(requireAal2 = true)) return
        val cleanId = recordId.trim()
        val cleanMerchantId = merchantId.trim()
        if (cleanId.isBlank()) return
        if (authManager.isConfigured()) {
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLATFORM_ADMIN_GENERATE_KEY, cleanMerchantId)) return@launch
                val res = supabaseSyncManager.reviewUtrPaymentViaEndpoint(
                    recordId = cleanId,
                    merchantId = cleanMerchantId,
                    approve = false,
                    reason = reason
                )
                if (res.success) {
                    val updatedQueue = _uiState.value.utrPaymentQueue.map {
                        if (it.id == cleanId) it.copy(status = "REJECTED") else it
                    }
                    _uiState.value = _uiState.value.copy(
                        utrPaymentQueue = updatedQueue,
                        lastSuccessMessage = "❌ UTR Payment Rejected"
                    )
                    supabaseSyncManager.pullSuperAdminGlobalData()
                } else {
                    _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ ${res.errorMessage}")
                }
            }
        } else {
            val updatedQueue = _uiState.value.utrPaymentQueue.map {
                if (it.id == cleanId) it.copy(status = "REJECTED") else it
            }
            _uiState.value = _uiState.value.copy(
                utrPaymentQueue = updatedQueue,
                lastSuccessMessage = "❌ UTR Payment Rejected"
            )
        }
    }

    fun generateLicenseKey(duration: String): String {
        if (!requirePlatformAdmin(requireAal2 = true)) return ""
        val randomSuffix = (1000..9999).random()
        val key = when (duration) {
            "3_MONTH" -> "3MONTH-MYPAY-$randomSuffix"
            "1_YEAR" -> "YEARLY-MYPAY-$randomSuffix"
            "LIFETIME" -> "LIFETIME-MYPAY-$randomSuffix"
            else -> "1MONTH-MYPAY-$randomSuffix"
        }
        val durationDays = when (duration) {
            "3_MONTH" -> 90
            "1_YEAR" -> 365
            "LIFETIME" -> 3650
            else -> 30
        }
        val fallbackPlanName = when (duration) {
            "3_MONTH" -> "3 Months Pro"
            "1_YEAR" -> "1 Year (Pro)"
            "LIFETIME" -> "Lifetime VIP"
            else -> "1 Month Starter Pro"
        }
        val matchedPlan = _subscriptionPlans.value.firstOrNull { it.durationDays == durationDays }
            ?: _subscriptionPlans.value.firstOrNull { it.id.equals(duration, ignoreCase = true) }
        val resolvedPlanId = matchedPlan?.id?.ifBlank { duration } ?: duration
        val resolvedPlanName = matchedPlan?.name?.ifBlank { fallbackPlanName } ?: fallbackPlanName
        val resolvedAmount = matchedPlan?.price ?: 0.0

        if (authManager.isConfigured()) {
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLATFORM_ADMIN_GENERATE_KEY, "")) return@launch
                val res = supabaseSyncManager.generateLicenseKeyViaEndpoint(
                    planId = resolvedPlanId,
                    planName = resolvedPlanName,
                    durationDays = durationDays,
                    amount = resolvedAmount,
                    licenseKey = key
                )
                res.onSuccess { serverKey ->
                    _uiState.value = _uiState.value.copy(generatedLicenseKey = serverKey)
                }.onFailure { err ->
                    _uiState.value = _uiState.value.copy(lastSuccessMessage = "⛔ ${err.message}")
                }
            }
            return key
        }
        _uiState.value = _uiState.value.copy(generatedLicenseKey = key)
        return key
    }

    fun updateLicenseInput(key: String) {
        _uiState.value = _uiState.value.copy(licenseActivationInput = key.toEnglishDigits().uppercase())
    }

    fun activateLicenseKey() {
        if (!requirePermission(RbacPolicy.PERM_BILLING_MANAGE)) return
        val st = currentStrings()
        val key = _uiState.value.licenseActivationInput.trim()
        if (key.isBlank()) {
            _uiState.value = _uiState.value.copy(licenseMessage = "❌ ${st.msgLicenseInvalid}")
            return
        }

        if (authManager.isConfigured()) {
            val mId = cloudMerchantId()
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.PLAN_CHANGE, mId)) {
                    _uiState.value = _uiState.value.copy(licenseMessage = "🔐 ${st.msgAal2Required}")
                    return@launch
                }
                val res = supabaseSyncManager.redeemLicenseKeyViaEndpoint(mId, key)
                if (res.success) {
                    supabaseSyncManager.resolveMyMemberships().getOrNull()?.firstOrNull { it.merchantId == mId }?.let {
                        selectMembership(it, navigateToDashboard = false)
                    }
                    _uiState.value = _uiState.value.copy(
                        licenseMessage = "🎉 ${st.msgLicenseSuccess}",
                        licenseActivationInput = ""
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        licenseMessage = "❌ ${res.errorMessage.ifBlank { st.msgLicenseInvalid }}"
                    )
                }
            }
            return
        }

        if (key.startsWith("1MONTH") || key.startsWith("3MONTH") || key.startsWith("YEARLY") || key.startsWith("LIFETIME") || key.startsWith("MYPAY-")) {
            val daysAdded = when {
                key.startsWith("LIFETIME") -> 3650
                key.startsWith("YEARLY") -> 365
                key.startsWith("3MONTH") -> 90
                else -> 30
            }
            val planName = when {
                key.startsWith("LIFETIME") -> "Lifetime Enterprise VIP"
                key.startsWith("YEARLY") -> "1 Year Premium Super Pro"
                key.startsWith("3MONTH") -> "3 Months Smart Business"
                else -> "1 Month Starter Pro"
            }
            val newDays = _uiState.value.merchantProfile.daysRemaining + daysAdded
            prefs.edit()
                .putString("active_plan", planName)
                .putInt("days_remaining", newDays)
                .putBoolean("is_trial_active", false)
                .apply()
            val updatedProfile = _uiState.value.merchantProfile.copy(
                activePlan = planName,
                daysRemaining = newDays,
                isTrialActive = false
            )
            _uiState.value = _uiState.value.copy(
                merchantProfile = updatedProfile,
                licenseMessage = "🎉 ${st.msgLicenseSuccess} (+$daysAdded)",
                licenseActivationInput = ""
            )
        } else {
            _uiState.value = _uiState.value.copy(licenseMessage = "❌ ${st.msgLicenseInvalid}")
        }
    }

    fun saveMerchantProfile(
        storeName: String,
        ownerName: String,
        mobileNumber: String,
        email: String = "",
        upiVpa: String,
        category: String,
        soundboxEnabled: Boolean,
        soundboxLanguage: String,
        shopAddress: String = _uiState.value.merchantProfile.shopAddress,
        gstNumber: String = _uiState.value.merchantProfile.gstNumber
    ) {
        if (!requirePermission(RbacPolicy.PERM_SETTINGS_MANAGE)) return
        val existingProfile = _uiState.value.merchantProfile
        val isIdentityLocked = existingProfile.isRegistered

        val finalStoreName = if (isIdentityLocked) existingProfile.storeName else storeName
        val finalOwnerName = if (isIdentityLocked) existingProfile.ownerName else ownerName
        val finalMobileNumber = if (isIdentityLocked) existingProfile.mobileNumber else mobileNumber.toEnglishDigits()
        val finalEmail = if (isIdentityLocked) existingProfile.email else email.trim().ifEmpty { existingProfile.email }
        val finalUpiVpa = if (isIdentityLocked) existingProfile.upiVpa else upiVpa
        val finalShopAddress = shopAddress.trim().toEnglishDigits()
        val finalGstNumber = gstNumber.trim().toEnglishDigits().uppercase(Locale.ENGLISH)

        val previousCategory = existingProfile.category
        val cleanCat = category.trim().ifEmpty { previousCategory.ifBlank { ShopCategoryCatalog.defaultCategoryNames.first() } }
        val categoryChanged = !previousCategory.trim().equals(cleanCat, ignoreCase = true)

        val existingCustomCats = _uiState.value.customInventoryCategories
        val updatedCustomCats = existingCustomCats

        val effectiveLang = soundboxLanguage.trim().ifBlank { existingProfile.activeLanguage }

        prefs.edit()
            .putString("store_name", finalStoreName)
            .putString("owner_name", finalOwnerName)
            .putString("mobile_number", finalMobileNumber)
            .putString("merchant_email", finalEmail)
            .putString("upi_vpa", finalUpiVpa)
            .putString("category", cleanCat)
            .putString("shop_address", finalShopAddress)
            .putString("gst_number", finalGstNumber)
            .putBoolean("soundbox_enabled", soundboxEnabled)
            .putString("soundbox_language", effectiveLang)
            .putString("active_language", effectiveLang)
            .apply()

        val updatedProfile = existingProfile.copy(
            storeName = finalStoreName,
            ownerName = finalOwnerName,
            mobileNumber = finalMobileNumber,
            email = finalEmail,
            upiVpa = finalUpiVpa,
            category = cleanCat,
            soundboxEnabled = soundboxEnabled,
            soundboxLanguage = effectiveLang,
            activeLanguage = effectiveLang,
            shopAddress = finalShopAddress,
            gstNumber = finalGstNumber
        )

        val updatedStrings = AppLocalization.forLanguage(effectiveLang)
        _uiState.value = _uiState.value.copy(
            merchantProfile = updatedProfile,
            customInventoryCategories = updatedCustomCats,
            selectedInventoryCategory = if (categoryChanged) "ALL" else _uiState.value.selectedInventoryCategory,
            lastSuccessMessage = if (categoryChanged) {
                "${updatedStrings.msgProfileSavedCat} ($cleanCat)"
            } else {
                updatedStrings.msgProfileSaved
            }
        )

        val mId = cloudMerchantId()
        supabaseSyncManager.pushMerchantProfileSafeToCloud(mId, updatedProfile)
        if (categoryChanged) {
            viewModelScope.launch {
                val seeded = repository.seedCategoryProducts(cleanCat)
                for (p in seeded) {
                    supabaseSyncManager.pushProductToCloud(mId, p)
                }
            }
        }
    }

    fun updateUpiWithSecurity(
        newUpiVpa: String,
        confirmUpiVpa: String,
        securityPinInput: String,
        mobileLast4Input: String
    ): Pair<Boolean, String> {
        if (!requirePermission(RbacPolicy.PERM_SETTINGS_MANAGE)) {
            return false to currentStrings().msgPermissionDenied
        }
        val st = currentStrings()
        if (totpController.uiState.value.isEnabled &&
            totpController.uiState.value.isCloudBacked &&
            _uiState.value.authSession?.isAal2 != true
        ) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "🔐 ${st.msgAal2Required}")
            return false to st.msgAal2Required
        }
        val currentProfile = _uiState.value.merchantProfile
        val expectedLast4 = currentProfile.mobileNumber.toEnglishDigits().filter { it in '0'..'9' }.takeLast(4)
        val cleanUpi = newUpiVpa.trim()
        val cleanConfirmUpi = confirmUpiVpa.trim()
        val upiPattern = Regex("^[a-zA-Z0-9._-]{2,}@[a-zA-Z0-9]{2,}$")

        if (cleanUpi.isBlank() || !upiPattern.matches(cleanUpi)) return false to st.msgUpiInvalidFormat
        if (cleanUpi != cleanConfirmUpi) return false to st.msgUpiMismatch
        if (expectedLast4.length == 4 && mobileLast4Input.toEnglishDigits().trim() != expectedLast4) return false to st.msgMobileLast4Wrong
        if (!verifyStoredMerchantPin(securityPinInput)) return false to st.msgSecurityPinWrong

        val now = System.currentTimeMillis()
        val updatedProfile = currentProfile.copy(upiVpa = cleanUpi, lastUpiUpdatedAt = now)
        val mId = cloudMerchantId()
        if (totpController.cloudService.isConfigured()) {
            // Fail-closed in Cloud Mode: persist local prefs/UI and push to cloud ONLY AFTER server RPC authorizes!
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.UPI_CHANGE, mId)) return@launch
                prefs.edit().putString("upi_vpa", cleanUpi).putLong("last_upi_updated_at", now).apply()
                _uiState.value = _uiState.value.copy(
                    merchantProfile = updatedProfile,
                    lastUpiUpdatedAt = now,
                    lastSuccessMessage = "🛡️ ${st.msgUpiUpdatedSecure} ($cleanUpi)"
                )
                supabaseSyncManager.pushMerchantProfileSafeToCloud(mId, updatedProfile)
            }
            return true to st.msgUpiUpdatedSecure
        }

        prefs.edit().putString("upi_vpa", cleanUpi).putLong("last_upi_updated_at", now).apply()
        _uiState.value = _uiState.value.copy(
            merchantProfile = updatedProfile,
            lastUpiUpdatedAt = now,
            lastSuccessMessage = "🛡️ ${st.msgUpiUpdatedSecure} ($cleanUpi)"
        )
        supabaseSyncManager.pushMerchantProfileSafeToCloud(mId, updatedProfile)
        return true to st.msgUpiUpdatedSecure
    }

    fun updateMerchantSecurityPin(
        currentPinInput: String,
        newPinInput: String,
        confirmNewPinInput: String
    ): Pair<Boolean, String> {
        if (!requirePermission(RbacPolicy.PERM_SETTINGS_MANAGE)) {
            return false to currentStrings().msgPermissionDenied
        }
        val st = currentStrings()
        if (totpController.uiState.value.isEnabled &&
            totpController.uiState.value.isCloudBacked &&
            _uiState.value.authSession?.isAal2 != true
        ) {
            _uiState.value = _uiState.value.copy(lastSuccessMessage = "🔐 ${st.msgAal2Required}")
            return false to st.msgAal2Required
        }
        if (!verifyStoredMerchantPin(currentPinInput)) return false to st.msgCurrentPinWrong
        val cleanNew = newPinInput.toEnglishDigits().trim()
        if (cleanNew.length != 4 || !cleanNew.all { it in '0'..'9' }) return false to st.msgNewPinInvalid
        if (cleanNew != confirmNewPinInput.toEnglishDigits().trim()) return false to st.msgNewPinMismatch

        val newHash = SecurityUtils.hashMerchantPin(pinMerchantKey(), cleanNew)
        val updatedProfile = _uiState.value.merchantProfile.copy(
            securityPinHash = newHash,
            hasCustomSecurityPin = true
        )
        val mId = cloudMerchantId()
        if (totpController.cloudService.isConfigured()) {
            // Fail-closed in Cloud Mode: persist PIN hash ONLY AFTER server RPC authorizes!
            viewModelScope.launch {
                if (!enforceServerSensitiveAction(SensitiveActionAllowlist.SECURITY_PIN_CHANGE, mId)) return@launch
                prefs.edit()
                    .putString("merchant_security_pin_hash", newHash)
                    .putBoolean("has_custom_security_pin", true)
                    .apply()
                _uiState.value = _uiState.value.copy(
                    merchantProfile = updatedProfile,
                    hasCustomSecurityPin = true,
                    lastSuccessMessage = "🔑 ${st.msgPinUpdated}"
                )
                supabaseSyncManager.pushMerchantProfileSafeToCloud(mId, updatedProfile)
            }
            return true to st.msgPinUpdated
        }

        prefs.edit()
            .putString("merchant_security_pin_hash", newHash)
            .putBoolean("has_custom_security_pin", true)
            .apply()
        _uiState.value = _uiState.value.copy(
            merchantProfile = updatedProfile,
            hasCustomSecurityPin = true,
            lastSuccessMessage = "🔑 ${st.msgPinUpdated}"
        )
        supabaseSyncManager.pushMerchantProfileSafeToCloud(mId, updatedProfile)
        return true to st.msgPinUpdated
    }

    fun dismissSuccessMessage() {
        _uiState.value = _uiState.value.copy(lastSuccessMessage = null)
    }

    override fun onCleared() {
        super.onCleared()
        supabaseSyncManager.stopRealtimeSync()
        soundboxEngine.shutdown()
    }
}
