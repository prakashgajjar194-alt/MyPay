package com.MyPay.pos.ui.localization

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.MyPay.pos.data.model.ShopCategoryCatalog

@Immutable
class AppStrings(
    base: AppStrings? = null,
    init: AppStrings.() -> Unit = {}
) {
    var code: String = "en"; internal set

    // Common Actions & Labels
    var appName: String = "MyPay"; internal set
    var ok: String = "OK"; internal set
    var cancel: String = "Cancel"; internal set
    var close: String = "Close"; internal set
    var save: String = "Save"; internal set
    var delete: String = "Delete"; internal set
    var edit: String = "Edit"; internal set
    var add: String = "Add"; internal set
    var search: String = "Search"; internal set
    var all: String = "All"; internal set
    var today: String = "Today"; internal set
    var week: String = "Week"; internal set
    var month: String = "Month"; internal set
    var change: String = "Change"; internal set
    var back: String = "Back"; internal set
    var confirm: String = "Confirm"; internal set
    var copy: String = "Copy"; internal set
    var copied: String = "Copied!"; internal set
    var amountRupee: String = "Amount (₹)"; internal set
    var customerOrPartyName: String = "Customer / Party Name"; internal set
    var notesOptional: String = "Notes / Details (Optional)"; internal set
    var paymentModeLabel: String = "Payment Mode"; internal set
    var itemsLabel: String = "Items"; internal set
    var activeBadge: String = "ACTIVE"; internal set

    // Navigation & TopAppBar
    var navHome: String = "POS"; internal set
    var navDashboard: String = "Home"; internal set
    var navInventory: String = "Stock"; internal set
    var navLedger: String = "Ledger"; internal set
    var navPlans: String = "Plans"; internal set
    var navSettings: String = "Settings"; internal set
    var adminShort: String = "Admin"; internal set
    var soundboxOn: String = "Sound ON"; internal set
    var soundboxOff: String = "Sound OFF"; internal set
    var langChipLabel: String = "Language"; internal set

    // Language Modal
    var selectLanguageTitle: String = "Select App & Soundbox Language"; internal set
    var selectLanguageSub: String = "22 Scheduled Indian Languages • Numbers stay in English (0-9)"; internal set
    var soundboxVoicePreviewNote: String = "App UI and UPI Soundbox will immediately switch to the selected language."; internal set

    // Soundbox & Admin MFA Verification
    var soundboxLiveBadge: String = "LIVE AUDIO SOUNDBOX"; internal set
    var soundboxPaymentReceived: String = "Payment Received"; internal set
    var adminPinTitle: String = "Platform Admin Verification"; internal set
    var adminPinSub: String = "Sign in with a verified Platform Admin account & 2FA TOTP"; internal set
    var adminPinLabel: String = "6-Digit Authenticator Code (TOTP)"; internal set
    var adminPinError: String = "Verification failed or unauthorized."; internal set
    var adminPinVerify: String = "Verify & Open"; internal set
    var adminPinQuickLogin: String = "Open Verified Console"; internal set
    var adminMfaCodeLabel: String = "6-Digit TOTP Code"; internal set
    var adminMfaVerifyBtn: String = "Verify MFA (AAL2) & Open"; internal set

    // Splash & Auth
    var splashTagline: String = "Smart Digital POS, QR Soundbox & Khata"; internal set
    var splashSub: String = "Built for Indian Merchants • Instant UPI & Stock"; internal set
    var splashLoading: String = "Loading your shop..."; internal set
    var authRegisterTab: String = "New Shop Registration"; internal set
    var authLoginTab: String = "Merchant Login"; internal set
    var authHeroTitle: String = "Start Your Digital Shop"; internal set
    var authHeroSub: String = "POS Billing, Live Audio Soundbox & Daily Ledger"; internal set
    var authStoreNameLabel: String = "Shop / Business Name *"; internal set
    var authOwnerNameLabel: String = "Owner Name *"; internal set
    var authMobileLabel: String = "Mobile Number (10 Digits) *"; internal set
    var authEmailLabel: String = "Account & Backup Email *"; internal set
    var authEmailHelper: String = "Locked after registration for secure backups"; internal set
    var authPasswordLabel: String = "Account Password (min 6 chars) *"; internal set
    var authUpiLabel: String = "Merchant UPI ID (e.g. shop@okicici) *"; internal set
    var authCategoryLabel: String = "Shop Category *"; internal set
    var authPinLabel: String = "Security PIN (4 Digits for UPI Protection) *"; internal set
    var authAddressOptionalLabel: String = "Shop Address (Optional)"; internal set
    var authAddressHint: String = "Shop No., Market, City, Pincode"; internal set
    var authGstOptionalLabel: String = "GST Number (Optional)"; internal set
    var authGstHint: String = "15-char GSTIN (e.g. 24AAAAA0000A1Z5)"; internal set
    var authErrGst: String = "If entered, GST Number must be 15 alphanumeric characters."; internal set
    var authRegisterBtn: String = "Complete Registration & Start ➔"; internal set
    var authLoginBtn: String = "Login to Shop ➔"; internal set
    var authErrStoreOwner: String = "Please enter shop name and owner name."; internal set
    var authErrMobile: String = "Enter a valid 10-digit mobile number."; internal set
    var authErrEmail: String = "Enter a valid email address."; internal set
    var authErrPassword: String = "Password must be at least 6 characters."; internal set
    var authSignInRequired: String = "Please sign in first."; internal set
    var authErrUpi: String = "Enter a valid UPI ID (e.g. name@bank)."; internal set
    var authErrPin: String = "Security PIN must be 4 digits."; internal set
    var authSelectBusinessTitle: String = "Select Business Workspace"; internal set
    var authSelectBusinessSub: String = "Choose a store to open with your account"; internal set
    var authPendingVerifyTitle: String = "Email Verification Pending"; internal set
    var msgEmailVerificationPending: String = "A verification link has been sent to your email. Please confirm your email and log in."; internal set
    var authResendVerifyBtn: String = "Resend Verification Email"; internal set
    var authGoToLoginBtn: String = "Proceed to Login After Confirming ➔"; internal set
    var authEditPendingBtn: String = "Edit Details / Use Another Email"; internal set
    var msgVerificationResent: String = "Verification link resent to your email."; internal set
    var authErrNoWorkspaceFound: String = "No active shop workspace found for this account. Please complete New Shop Registration."; internal set
    var authErrWorkspaceLoadFailed: String = "Could not verify shop workspace from server. Check internet and try again."; internal set
    var msgExistingWorkspaceLoaded: String = "Existing shop workspace loaded automatically."; internal set

    // Dashboard
    var dashGreeting: String = "Business Dashboard"; internal set
    var dashNewBillTitle: String = "New Sale & Bill"; internal set
    var dashNewBillSub: String = "Create customer bill, open POS & accept UPI / Cash / Udhar"; internal set
    var dashNewBillBtn: String = "Create New Bill & Go to POS ➔"; internal set
    var dashTodaySales: String = "Today's Sales"; internal set
    var dashBillsCount: String = "Total Bills"; internal set
    var dashLowStock: String = "Low Stock"; internal set
    var dashUdharDue: String = "Udhar Pending"; internal set
    var dashNetCashFlow: String = "Net Balance"; internal set
    var dashQuickActionsTitle: String = "Quick Business Actions"; internal set
    var dashQuickSell: String = "POS Counter"; internal set
    var dashQuickBuy: String = "Stock In"; internal set
    var dashQuickQr: String = "Customer QR"; internal set
    var dashQuickEntry: String = "Daily Book Entry"; internal set
    var dashSoundboxCloudTitle: String = "Soundbox & Cloud Sync"; internal set
    var dashDriveBackup: String = "Drive Backup"; internal set
    var dashDriveRestore: String = "Drive Restore"; internal set
    var dashSyncNow: String = "Sync Cloud"; internal set
    var dashReportsTitle: String = "Business Reports"; internal set
    var dashReportsSub: String = "Period-wise sales analytics & bill history"; internal set
    var dashPeriodToday: String = "Today"; internal set
    var dashPeriodWeek: String = "This Week"; internal set
    var dashPeriodMonth: String = "This Month"; internal set
    var dashPeriodAll: String = "All Time"; internal set
    var dashSelectedSales: String = "Period Sales"; internal set
    var dashPeriodBills: String = "Customer Bills"; internal set
    var dashAvgBill: String = "Avg Bill"; internal set
    var dashViewFullLedgerBtn: String = "View Full Ledger Report & Bills ➔"; internal set
    var dashAllFeaturesTitle: String = "All Modules"; internal set
    var dashTileSell: String = "Sale Counter"; internal set
    var dashTileSellSub: String = "Billing & QR"; internal set
    var dashTileBuy: String = "Stock Purchase"; internal set
    var dashTileBuySub: String = "Add Inventory"; internal set
    var dashTileStock: String = "Stock Godown"; internal set
    var dashTileLedger: String = "Khata Ledger"; internal set

    // Home / POS & Modals
    var posPendingBillBanner: String = "Active Bill Ready for Payment"; internal set
    var posClearBill: String = "Clear"; internal set
    var posQuickCollectTitle: String = "Quick Collect & POS Counter"; internal set
    var posTotalBillPayable: String = "Payable Bill Amount"; internal set
    var posWalkInCustomer: String = "Walk-in Customer"; internal set
    var posSellBillBtn: String = "Item Bill"; internal set
    var posStockInBtn: String = "Stock In"; internal set
    var posUdharBtn: String = "Udhar Sale"; internal set
    var posPayViaUpiTitle: String = "Accept Payment via UPI / Cash / QR"; internal set
    var posCustomerQrFullBtn: String = "Full Counter QR Display"; internal set
    var posConfirmUpiBtn: String = "Confirm UPI Payment Received"; internal set
    var posConfirmCashBtn: String = "Confirm Cash Received"; internal set
    var posSellModalTitle: String = "Create Customer Bill"; internal set
    var posSellModalSub: String = "Select items or enter amount, then pay via QR, Cash or Udhar"; internal set
    var posSearchItemsHint: String = "Search products in stock..."; internal set
    var posManualAmountLabel: String = "Or Manual Bill Amount (₹)"; internal set
    var posSendToPosBtn: String = "Pay via QR Code"; internal set
    var posBillQrPayBtn: String = "Pay via QR"; internal set
    var posQrConfirmSaveBillBtn: String = "Payment Confirmed • Save Bill ✓"; internal set
    var posEditBillBackBtn: String = "Edit Bill"; internal set
    var posDirectCashBtn: String = "Cash Paid"; internal set
    var posMarkUdharBtn: String = "Mark Udhar"; internal set
    var presetPartPaymentSale: String = "Sale Income (Part Payment)"; internal set
    var splitPaymentToggleTitle: String = "Part Cash/UPI + Part Udhar"; internal set
    var splitPaymentToggleSub: String = "Collect part now & keep remaining as customer Udhar"; internal set
    var splitPaidNowLabel: String = "Paid Now Amount (₹)"; internal set
    var splitPaidModeLabel: String = "Paid Mode"; internal set
    var splitRemainingUdharLabel: String = "Remaining Udhar"; internal set
    var splitSaveBtnPrefix: String = "Save Split Bill"; internal set
    var splitErrCustomerRequired: String = "Enter a named customer (not Walk-in) for Udhar balance"; internal set
    var splitErrAmountInvalid: String = "Paid amount must be greater than ₹0 and less than total bill"; internal set
    var splitErrModeInvalid: String = "Select Cash or UPI for the paid amount"; internal set
    var posBuyModalTitle: String = "Stock Purchase (Stock In)"; internal set
    var posExistingProduct: String = "Existing Item"; internal set
    var posNewProduct: String = "New Item"; internal set
    var posProductName: String = "Product Name *"; internal set
    var posCostPrice: String = "Cost Price (₹) *"; internal set
    var posSellPrice: String = "Sell Price (₹) *"; internal set
    var posQuantity: String = "Quantity *"; internal set
    var posUnit: String = "Unit"; internal set
    var posSaveStockInBtn: String = "Save Stock In & Update Ledger"; internal set
    var udharTitle: String = "Udhar Sale Entry (Credit)"; internal set
    var udharSub: String = "Auto-updates Daily Book, Khatavahi & Rojmel"; internal set
    var udharBillSummary: String = "Total Udhar Bill"; internal set
    var udharAutoDeductStock: String = "Auto-deducts from inventory stock"; internal set
    var udharCustomerRequired: String = "Customer / Party Name *"; internal set
    var udharDueNotesLabel: String = "Details / Due Date (Optional)"; internal set
    var udharLedgerPreviewTitle: String = "Ledger Auto-Routing Preview:"; internal set
    var udharSaveBtn: String = "Save Udhar Sale & Update Ledger ➔"; internal set

    // Customer QR Screen
    var qrVerifiedMerchant: String = "Verified Merchant UPI QR"; internal set
    var qrCopyUpi: String = "Copy UPI"; internal set
    var qrTimerLabel: String = "Expires in"; internal set
    var qrScanPrompt: String = "Scan with GPay, PhonePe, Paytm or BHIM"; internal set
    var qrPaidBtn: String = "Payment Received ✓"; internal set
    var qrCashBtn: String = "Cash Received"; internal set

    // Inventory
    var invTitle: String = "Inventory & Stock"; internal set
    var invTotalItems: String = "Products"; internal set
    var invLowStock: String = "Low Stock"; internal set
    var invOutOfStock: String = "Out of Stock"; internal set
    var invStockValue: String = "Stock Value"; internal set
    var invSearchHint: String = "Search item name or category..."; internal set
    var invAddItemBtn: String = "Add Item"; internal set
    var invAddCategoryBtn: String = "+ Category"; internal set
    var invAddCategoryTitle: String = "Add New Shop Category"; internal set
    var invAddCategoryHint: String = "Enter category name (e.g. Bakery)"; internal set
    var invQuickRestock: String = "Restock"; internal set
    var invLowBadge: String = "LOW STOCK"; internal set
    var invOutBadge: String = "OUT"; internal set
    var invCostLabel: String = "Cost"; internal set
    var invSellLabel: String = "Sell"; internal set
    var invStockLabel: String = "Stock"; internal set
    var invAlertTrigger: String = "Alert"; internal set
    var invAddProductTitle: String = "Add New Product"; internal set
    var invEditProductTitle: String = "Edit Product"; internal set
    var invMinAlertLabel: String = "Min Stock Alert"; internal set
    var invRestockTitle: String = "Quick Stock Update"; internal set
    var invRestockAddQty: String = "Quantity to Add"; internal set
    var invRestockConfirm: String = "Update Stock"; internal set

    // Ledger (Daily Book, Khatavahi, Rojmel)
    var ledgerTabDailyBook: String = "Daily Book"; internal set
    var ledgerTabKhatavahi: String = "Khatavahi"; internal set
    var ledgerTabRojmel: String = "Rojmel"; internal set
    var ledgerDailyBookTitle: String = "Daily Book Register"; internal set
    var ledgerEntriesCountSuffix: String = "Entries"; internal set
    var ledgerUpiJama: String = "UPI Credit"; internal set
    var ledgerCashJama: String = "Cash Credit"; internal set
    var ledgerUdharSales: String = "Udhar Sale"; internal set
    var ledgerBuyExpense: String = "Buy / Exp"; internal set
    var ledgerNewEntryBtn: String = "New Daily Book Entry (Set Title)"; internal set
    var ledgerSearchHint: String = "Search title, party, ref or item..."; internal set
    var ledgerFilterSelectedDay: String = "Selected Day"; internal set
    var ledgerFilterSell: String = "Sales"; internal set
    var ledgerFilterUpi: String = "UPI"; internal set
    var ledgerFilterCash: String = "Cash"; internal set
    var ledgerFilterUdhar: String = "Udhar"; internal set
    var ledgerFilterBuy: String = "Purchase"; internal set
    var ledgerNoEntriesForDay: String = "No transactions recorded on this date."; internal set
    var ledgerNoEntries: String = "No transactions found."; internal set
    var ledgerSearchAndFiltersBtn: String = "Search & Filters"; internal set
    var ledgerHideFiltersBtn: String = "Hide"; internal set

    // Khatavahi & Rojmel T-Accounts
    var khatavahiTitle: String = "Khatavahi (Party Accounts)"; internal set
    var khatavahiSearchHint: String = "Search customer or supplier..."; internal set
    var khatavahiUdharOnly: String = "Udhar Due"; internal set
    var khatavahiJamaOnly: String = "Jama Credit"; internal set
    var khatavahiAllParties: String = "All Parties"; internal set
    var khatavahiViewAccount: String = "View Account ➔"; internal set
    var khatavahiJamaSide: String = "Jama (Credit)"; internal set
    var khatavahiUdharSide: String = "Udhar (Debit)"; internal set
    var khatavahiNoJama: String = "No credit entries"; internal set
    var khatavahiNoUdhar: String = "No debit entries"; internal set
    var khatavahiJamaBal: String = "Jama Bal"; internal set
    var khatavahiUdharBal: String = "Udhar Bal"; internal set
    var rojmelTitle: String = "Rojmel (Two-Side Cash Book)"; internal set
    var rojmelJamaHeader: String = "JAMA (Credit / In)"; internal set
    var rojmelUdharHeader: String = "UDHAR (Debit / Out)"; internal set
    var rojmelNetBalance: String = "Closing Balance"; internal set

    // Add Daily Book Entry Dialog & Detail
    var addEntryTitle: String = "New Daily Book Entry"; internal set
    var addEntrySub: String = "Title auto-updates Rojmel & Khatavahi"; internal set
    var addEntryStep1: String = "1. Select Entry Title (Auto-Routing):"; internal set
    var addEntryCustomTitleLabel: String = "Entry Title / Head (Custom allowed)"; internal set
    var addEntryAutoPreview: String = "System Auto-Routing Preview"; internal set
    var addEntryStep2: String = "2. Customer / Vendor / Account Name"; internal set
    var addEntryStep3: String = "3. Amount (₹)"; internal set
    var addEntryStep4: String = "4. Payment Mode:"; internal set
    var addEntryStep5: String = "5. Notes / Details (Optional)"; internal set
    var addEntrySaveBtn: String = "Save — Auto-Update Rojmel & Khatavahi"; internal set
    var txDetailTitle: String = "Transaction Receipt"; internal set
    var txDetailRef: String = "Reference No"; internal set
    var txDetailDate: String = "Date & Time"; internal set
    var txDetailEntryTitle: String = "Ledger Title"; internal set
    var txDetailReplaySound: String = "Replay Voice"; internal set
    var txDetailShareWa: String = "Share WhatsApp"; internal set

    // Canonical Preset Titles (displayed localized)
    var presetSaleIncome: String = "Sale Income"; internal set
    var presetUgharaniJama: String = "Collection Received"; internal set
    var presetOtherIncome: String = "Other Income"; internal set
    var presetStockPurchase: String = "Stock Purchase"; internal set
    var presetUdharSale: String = "Udhar Sale"; internal set
    var presetUdharGiven: String = "Udhar Advance Given"; internal set
    var presetShopExpense: String = "Shop Expense"; internal set
    var presetSalaryWithdraw: String = "Salary / Drawings"; internal set

    // Payment Mode localized labels
    var modeCash: String = "Cash"; internal set
    var modeUpi: String = "UPI"; internal set
    var modeBank: String = "Bank"; internal set
    var modeUdhar: String = "Udhar"; internal set
    var modePurchase: String = "Purchase"; internal set

    // Plans & Referrals
    var plansTitle: String = "Subscription Plans & Referrals"; internal set
    var plansCurrentStatus: String = "Current Plan Status"; internal set
    var plansDaysLeftSuffix: String = "Days Left"; internal set
    var plansLicenseTitle: String = "Activate License Key"; internal set
    var plansLicenseHint: String = "Enter license key (e.g. 1MONTH-MYPAY-1234)"; internal set
    var plansActivateBtn: String = "Activate Key"; internal set
    var plansChoosePlanTitle: String = "Business Plans & Features"; internal set
    var plansSubscribeBtn: String = "Included in Pro / Business Plan"; internal set
    var plansFreeActiveBtn: String = "Active Plan"; internal set
    var plansIncludedInTierLabel: String = "Included in Pro / Business Plan"; internal set
    var plansStartFreeTrialBtn: String = "Activate Free Trial"; internal set
    var plansReferralTitle: String = "Refer Merchants & Earn Free Pro"; internal set
    var plansShareWaBtn: String = "Invite via WhatsApp"; internal set
    var plansPayDialogTitle: String = "Plan Details"; internal set
    var plansPayUtrLabel: String = "Reference Number"; internal set
    var plansPayConfirmBtn: String = "Activate Plan"; internal set

    // Default Plans Translations
    var planTrialName: String = "7-Day Free Trial"; internal set
    var planTrialDesc: String = "Free full setup for all new merchants"; internal set
    var plan1MName: String = "1 Month Starter Pro"; internal set
    var plan1MDesc: String = "Ideal for small shops & daily counters"; internal set
    var plan3MName: String = "3 Months Smart Business"; internal set
    var plan3MDesc: String = "Most popular value business plan"; internal set
    var plan1YName: String = "1 Year Premium Super Pro"; internal set
    var plan1YDesc: String = "Worry-free full year merchant license"; internal set
    var planLifeName: String = "Lifetime Enterprise VIP"; internal set
    var planLifeDesc: String = "One-time setup, never renew again"; internal set
    var ref1Title: String = "3 Merchant Referrals = 1 Month Free"; internal set
    var ref1Desc: String = "Refer 3 merchant friends and unlock 1 month Pro free"; internal set
    var ref2Title: String = "5 Merchant Referrals = 90 Days Free"; internal set
    var ref2Desc: String = "Refer 5 shopkeepers to MyPay and get 3 months free"; internal set
    var ref3Title: String = "10 Merchant Referrals = 1 Year Free"; internal set
    var ref3Desc: String = "Refer 10 merchants and enjoy 1 full year completely free"; internal set

    // Settings & Drive Backup
    var settingsTitle: String = "Shop Profile & Security"; internal set
    var settingsIdentityLockedBanner: String = "Registered Identity Locked: Shop Name, Owner, Mobile & Email cannot be edited."; internal set
    var settingsOptionalEditableHint: String = "Shop Address, GST Number & Category can be updated anytime."; internal set
    var settingsStoreSection: String = "Merchant Identity"; internal set
    var settingsUpiSecuritySection: String = "Security-Verified UPI ID"; internal set
    var settingsUpdateUpiBtn: String = "Update UPI ID (Security Check)"; internal set
    var settingsChangePinBtn: String = "Change Security PIN"; internal set
    var settingsSoundboxLangSection: String = "App & Soundbox Language"; internal set
    var settingsSoundboxSwitch: String = "Payment Soundbox Voice Alert (Payments Only)"; internal set
    var settingsSelectedLangLabel: String = "Selected Language"; internal set
    var settingsChangeLangBtn: String = "Change Language"; internal set
    var settingsTestSoundBtn: String = "Test Voice"; internal set
    var settingsCloudSection: String = "Cloud Sync & Google Drive Backup"; internal set
    var settingsSessionSection: String = "Session, Roles & Directory"; internal set
    var settingsSwitchBusinessBtn: String = "Switch Business"; internal set
    var settingsLogoutBtn: String = "Sign Out & Clear Cache"; internal set
    var settingsStaffBtn: String = "Staff & Roles"; internal set
    var settingsCustomersSuppliersBtn: String = "Customers & Suppliers"; internal set
    var settingsSaveProfileBtn: String = "Save Shop Settings"; internal set
    var settingsOpenAdminBtn: String = "Open Super Admin Console"; internal set
    var driveBackupTitle: String = "Google Drive Cloud Backup"; internal set
    var driveRestoreTitle: String = "Restore from Google Drive"; internal set
    var driveBackupBtn: String = "Save Backup File"; internal set
    var driveShareBtn: String = "Share to Drive / Email"; internal set
    var driveRestoreBtn: String = "Choose Backup File & Restore"; internal set

    // Super Admin
    var adminConsoleTitle: String = "MyPay Super Admin Console"; internal set
    var adminTabMerchants: String = "Merchants"; internal set
    var adminTabPlans: String = "Plans"; internal set
    var adminTabReferrals: String = "Referrals"; internal set
    var adminTabLicense: String = "SBI & Keys"; internal set
    var adminTabSystem: String = "System"; internal set

    // ViewModel Dynamic Messages
    var msgWelcomeReg: String = "Welcome! Registered successfully with Google Drive."; internal set
    var msgBillSaved: String = "Sale bill saved to ledger!"; internal set
    var msgPaymentReceived: String = "Payment received & updated in Daily Book, Khatavahi & Rojmel."; internal set
    var msgUdharNameRequired: String = "Customer name is required for Udhar entry."; internal set
    var msgUdharAmountInvalid: String = "Please enter a valid bill amount (₹)."; internal set
    var msgUdharSaved: String = "Udhar sale saved & updated across Ledger!"; internal set
    var msgLowStockItem: String = "Alert! Low stock for item:"; internal set
    var msgAllStockOk: String = "All products have sufficient stock."; internal set
    var msgLowStockSummary: String = "Alert! Some items are below minimum stock level."; internal set
    var msgBillReadyPos: String = "Bill ready! Complete payment via UPI, Cash or Udhar in POS."; internal set
    var msgStockInSaved: String = "Stock added & expense recorded in Rojmel/Khatavahi."; internal set
    var msgCategoryNameRequired: String = "Please enter a category name."; internal set
    var msgCategoryExists: String = "Category already exists and is selected."; internal set
    var msgCategoryAdded: String = "New category added!"; internal set
    var msgRestockDone: String = "Stock updated successfully!"; internal set
    var msgProductDeleted: String = "Product removed."; internal set
    var msgProductUpdated: String = "Product details updated."; internal set
    var msgDailyEntrySaved: String = "Saved! Rojmel & Khatavahi auto-updated."; internal set
    var msgEmailLocked: String = "Email ID cannot be changed after registration."; internal set
    var msgDriveEmailSet: String = "Google Drive email updated."; internal set
    var msgDriveBackupSuccess: String = "Database backed up to Google Drive!"; internal set
    var msgDriveBackupFail: String = "Failed to save backup file."; internal set
    var msgDriveEmptyFile: String = "Backup file is empty or unreadable."; internal set
    var msgDriveRestoreSuccess: String = "Data restored successfully!"; internal set
    var msgSupabaseSynced: String = "Synced with Supabase Cloud!"; internal set
    var msgPlanActivated: String = "Plan activated successfully!"; internal set
    var msgLicenseSuccess: String = "License key activated successfully!"; internal set
    var msgLicenseInvalid: String = "Invalid license key. Please enter a valid key."; internal set
    var msgProfileSavedCat: String = "Shop category changed! Products & units auto-updated."; internal set
    var msgProfileSaved: String = "Shop profile settings saved successfully!"; internal set
    var msgUpiInvalidFormat: String = "Invalid UPI ID format (e.g. shopname@okicici)."; internal set
    var msgUpiMismatch: String = "Both UPI IDs do not match."; internal set
    var msgMobileLast4Wrong: String = "Incorrect last 4 digits of registered mobile number."; internal set
    var msgSecurityPinWrong: String = "Incorrect Security PIN! Enter owner's 4-digit PIN."; internal set
    var msgUpiUpdatedSecure: String = "Security verified! UPI ID updated safely."; internal set
    var msgCurrentPinWrong: String = "Current Security PIN is incorrect."; internal set
    var msgNewPinInvalid: String = "New Security PIN must be 4 digits (numbers only)."; internal set
    var msgNewPinMismatch: String = "New PIN and Confirm PIN do not match."; internal set
    var msgPinUpdated: String = "Merchant Security PIN updated!"; internal set
    var msgLedgerCleared: String = "All ledger transactions cleared."; internal set
    var msgStoreReset: String = "Store reset to factory defaults."; internal set
    var msgPermissionDenied: String = "Permission denied for this action."; internal set
    var msgAal2Required: String = "2FA / MFA (AAL2) verification required for admin action."; internal set
    var msgAdminNotAuthorized: String = "Your account does not have Platform Admin access."; internal set
    var msgLoggedOut: String = "Signed out securely & local cache cleared."; internal set
    var mpinSetupTitle: String = "Setup 4-Digit Login MPIN"; internal set
    var mpinSetupSub: String = "Set a 4-digit MPIN for fast sign-in next time without retyping your password."; internal set
    var mpinLabel: String = "4-Digit Login MPIN"; internal set
    var mpinConfirmLabel: String = "Confirm 4-Digit MPIN"; internal set
    var mpinEnableFingerprintLabel: String = "Also enable Fingerprint Login"; internal set
    var mpinSaveBtn: String = "Save Login MPIN"; internal set
    var mpinSkipBtn: String = "Skip for now"; internal set
    var mpinQuickUnlockTitle: String = "Quick Unlock (MPIN / Fingerprint)"; internal set
    var mpinUnlockBtn: String = "Unlock with MPIN"; internal set
    var fingerprintLoginBtn: String = "Login with Fingerprint"; internal set
    var settingsQuickLockSection: String = "Quick Login & Biometric Lock"; internal set
    var settingsSetMpinBtn: String = "Set / Change Login MPIN"; internal set
    var settingsFingerprintSwitch: String = "Fingerprint / Biometric Login"; internal set
    var settingsFingerprintUnavailable: String = "Fingerprint hardware is not enrolled or available on this device."; internal set
    var msgMpinSaved: String = "4-digit Login MPIN saved for quick login!"; internal set
    var msgMpinInvalid: String = "Enter a valid 4-digit MPIN (digits only)."; internal set
    var msgMpinMismatch: String = "Both MPIN entries do not match."; internal set
    var msgMpinWrongAttempts: String = "Incorrect MPIN. Attempts remaining:"; internal set
    var msgMpinLockedOut: String = "Too many wrong MPIN attempts. Try again in"; internal set
    var msgBiometricFailed: String = "Biometric authentication failed."; internal set
    var msgBiometricEnabled: String = "Fingerprint login enabled!"; internal set
    var msgBiometricDisabled: String = "Fingerprint login disabled."; internal set
    var msgBiometricNotEnrolled: String = "Set up Login MPIN or Fingerprint after signing in first."; internal set
    var logoutTitle: String = "Sign Out of Shop"; internal set
    var logoutConfirmMessage: String = "Are you sure you want to sign out? Any unsynced offline bills stay safely saved on this device and will sync on your next sign-in."; internal set
    var logoutQuickUnlockKeptNote: String = "Quick Unlock (MPIN / Fingerprint) stays enabled for fast re-login."; internal set
    var logoutAlsoClearQuickLockLabel: String = "Also remove saved MPIN & Fingerprint from this device"; internal set
    var logoutPendingSyncWarning: String = "Unsynced offline bills/items kept safe:"; internal set
    var logoutConfirmBtn: String = "Sign Out"; internal set

    // Pending Drafts & Cloud Sync Screen
    var pendingScreenTitle: String = "Pending Drafts & Sync"; internal set
    var pendingTabDrafts: String = "Saved Drafts"; internal set
    var pendingTabSync: String = "Pending Sync"; internal set
    var pendingTabSynced: String = "Synced"; internal set
    var pendingStateDraftSub: String = "Bill not generated yet"; internal set
    var pendingStateSyncSub: String = "Bill generated, Cloud Sync pending"; internal set
    var pendingStateSyncedSub: String = "Successfully saved in Cloud"; internal set
    var pendingResumeDraftBtn: String = "Resume Bill ➔"; internal set
    var pendingDiscardDraftDesc: String = "Discard Draft"; internal set
    var pendingDiscardConfirmTitle: String = "Discard Saved Draft?"; internal set
    var pendingDiscardConfirmMsg: String = "This draft will be discarded and will not restore automatically."; internal set
    var pendingNoDrafts: String = "No saved transaction drafts right now."; internal set
    var pendingNoPendingSync: String = "All transactions are synced with Cloud!"; internal set
    var pendingNoSyncedTxs: String = "No cloud-synced bills yet."; internal set
    var pendingSyncNowBtn: String = "Retry Sync"; internal set
    var pendingViewBillBtn: String = "View Bill"; internal set
    var pendingDraftAutoSavedBadge: String = "Auto-Saved Draft"; internal set
    var pendingOfflineQueuedBadge: String = "Offline Queued"; internal set
    var pendingUnsyncedBadge: String = "Pending Cloud Sync"; internal set
    var pendingSyncedBadge: String = "Synced to Cloud"; internal set
    var pendingDraftSaveFailed: String = "Draft save failed. Tap Retry to preserve changes."; internal set
    var pendingRetryBtn: String = "Retry"; internal set
    var pendingConversionFailed: String = "Unable to generate bill (already converted or save failed)."; internal set
    var msgLogoutBlockedDraftSaveFailed: String = "Logout blocked: Failed to save draft. Your bill is safe—please retry saving before signing out."; internal set
    var msgInsufficientStock: String = "Cannot create bill: Insufficient product stock."; internal set
    var msgProductNotFound: String = "Cannot create bill: Product not found or was removed from inventory."; internal set
    var posDiscountLabel: String = "Discount (₹)"; internal set
    var dashTilePending: String = "Drafts & Sync"; internal set
    var billColItem: String = "Item"; internal set
    var billColRateQty: String = "Qty × Rate"; internal set
    var billColTotal: String = "Total"; internal set
    var billSubtotalLabel: String = "Subtotal"; internal set
    var billAllTotalLabel: String = "All Total"; internal set
    var billSellRateShort: String = "Sell"; internal set
    var billPurchaseRateShort: String = "Buy"; internal set
    var categoryDiscountTitle: String = "Category Discount Settings"; internal set
    var categoryDiscountSub: String = "Enable discount % only for categories where you offer discounts"; internal set
    var manageCategoryDiscounts: String = "Category Discount"; internal set
    var discountEligibleBadge: String = "Discount ON"; internal set
    var discountNoneBadge: String = "No Discount"; internal set
    var autoCategoryDiscountApplied: String = "Auto Category Discount"; internal set
    var applyAutoDiscountBtn: String = "Apply Category Discount"; internal set
    var discountPercentLabel: String = "Discount %"; internal set
    var categoryDiscountSavedMsg: String = "Category discount rules saved!"; internal set
    var pickFromPhoneBook: String = "Pick from Phone Book"; internal set
    var contactPhoneBookNote: String = "Edits stay in app only; your Phone Book contact is never changed."; internal set
    var customersTabLabel: String = "Customers"; internal set
    var suppliersTabLabel: String = "Suppliers"; internal set
    var ledgerTabParties: String = "Parties"; internal set
    var searchNameOrMobileHint: String = "Search name or mobile..."; internal set
    var saveAsCustomerBtn: String = "Save Customer"; internal set
    var saveAsSupplierBtn: String = "Save Supplier"; internal set
    var saveAsBothBtn: String = "Save Both"; internal set
    var alsoAddAsSupplier: String = "+ Supplier"; internal set
    var alsoAddAsCustomer: String = "+ Customer"; internal set
    var activeLabel: String = "Active"; internal set
    var inactiveLabel: String = "Inactive"; internal set
    var contactNameLabel: String = "Contact Name *"; internal set
    var mobileNumberLabel: String = "Mobile Number"; internal set
    var selectSavedCustomerHint: String = "Pick Saved Customer"; internal set
    var selectSavedSupplierHint: String = "Pick Saved Supplier"; internal set
    var supplierNameLabel: String = "Supplier Name"; internal set
    var addNewPartyBtn: String = "+ Add Contact"; internal set
    var editPartyTitle: String = "Edit Contact"; internal set
    var contactSavedBothMsg: String = "Saved to both Customers & Suppliers"; internal set
    var noContactsFound: String = "No matching contacts found."; internal set
    var phoneBookUnavailableMsg: String = "Unable to read contact from Phone Book."; internal set
    var contactAddressLabel: String = "Address"; internal set
    var contactGstLabel: String = "GST Number"; internal set
    var msgDuplicateContactError: String = "Contact with this name or mobile number already exists."; internal set
    var txDetailPartyIdLabel: String = "Party ID"; internal set
    var creditPurchaseLabel: String = "Credit Purchase (Udhar)"; internal set
    var paidPurchaseLabel: String = "Paid Purchase"; internal set
    var pendingRetryScheduledBadge: String = "Retry Scheduled"; internal set
    var pendingBlockedBadge: String = "Sync Blocked"; internal set
    var retryCountPrefix: String = "Retries"; internal set
    var partyIdPrefix: String = "Party"; internal set

    // Separate Shop-Type Item List
    var itemListTitle: String = "Item List"; internal set
    var itemListSub: String = "Shop-type catalog items ready to add to Inventory"; internal set
    var itemListShopOnlyBadge: String = "Shop Type Only"; internal set
    var itemListSearchHint: String = "Search items in catalog list..."; internal set
    var itemListAddToInvBtn: String = "Add to Inventory"; internal set
    var itemListAddedInStockBadge: String = "In Inventory"; internal set
    var itemListAddMoreStockBtn: String = "+ Add Stock"; internal set
    var itemListBottomAddOptionTitle: String = "+ Add Item"; internal set
    var itemListBottomAddOptionSub: String = "Create a new item for this shop type"; internal set
    var itemListAddCustomTitle: String = "Add Item to List"; internal set
    var itemListAlsoAddToInvToggle: String = "Also add directly to Inventory"; internal set
    var itemListSaveToListBtn: String = "Save to Item List"; internal set
    var itemListConfirmAddTitle: String = "Add to Inventory"; internal set
    var itemListEmptyMsg: String = "No matching items in this shop catalog."; internal set
    var msgAddedToItemList: String = "Added to Shop Item List"; internal set
    var msgAddedToInventoryFromList: String = "Added to Inventory"; internal set
    var itemListCustomBadge: String = "Custom"; internal set
    var invOpenItemListBtn: String = "Item List"; internal set
    var itemListTapToCreateHint: String = "Tap any item to copy details & quickly create a new item"; internal set
    var itemListCreateFromTemplateTitle: String = "New Item from Template"; internal set
    var itemListTemplateBanner: String = "Details prefilled from template — edit any field & save as new item"; internal set
    var itemListQuickNewChip: String = "Tap to create new"; internal set

    // Reports Screen
    var reportsTitle: String = "Reports"; internal set
    var reportsTotalSale: String = "Total Sale"; internal set
    var reportsTotalPurchase: String = "Total Purchase"; internal set
    var reportsTotalProfit: String = "Total Profit"; internal set
    var reportsPendingUdhar: String = "Pending Udhar"; internal set
    var reportsSalesTrend: String = "Sales Trend"; internal set
    var reportsSaleReportBtn: String = "Sale Report"; internal set
    var reportsPurchaseReportBtn: String = "Purchase Report"; internal set
    var reportsStockReportBtn: String = "Stock Report"; internal set
    var reportsUdharReportBtn: String = "Udhar Report"; internal set
    var reportsNoTrendData: String = "No sales trend data in selected period yet."; internal set
    var reportsShareBtn: String = "Share Report"; internal set
    var reportsOpenLedgerBtn: String = "Open Ledger"; internal set
    var reportsOpenInventoryBtn: String = "Open Stock"; internal set
    var reportsReceivableLabel: String = "Customer Receivable"; internal set
    var reportsPayableLabel: String = "Supplier Payable"; internal set
    var reportsStockValueLabel: String = "Stock Value"; internal set
    var reportsPeakLabel: String = "Peak"; internal set
    var reportsOpenFullReportsBtn: String = "Open Reports"; internal set

    // Rich Add Item & GST Slab Modal
    var addItemTitle: String = "Add Item"; internal set
    var addItemNameHint: String = "Enter item name here*"; internal set
    var addItemPhotoLabel: String = "Photo"; internal set
    var addItemPrimaryUnit: String = "Primary Unit"; internal set
    var addItemSecondaryUnit: String = "Secondary Unit*"; internal set
    var addItemAddSecondaryToggle: String = "Add Secondary unit?"; internal set
    var addItemConversionLabel: String = "Conversion*"; internal set
    var addItemSalePrice: String = "Sale Price"; internal set
    var addItemPurchasePrice: String = "Purchase Price"; internal set
    var addItemEnterPriceHint: String = "Enter price"; internal set
    var addItemTaxIncluded: String = "Tax included"; internal set
    var addItemOpeningStock: String = "Opening Stock"; internal set
    var addItemLowStockAlert: String = "Low Stock Alert"; internal set
    var addItemEnterCountHint: String = "Enter count"; internal set
    var addItemAsOfDate: String = "As of date"; internal set
    var addItemAddHsnGstToggle: String = "Add HSN and GST details"; internal set
    var addItemHsnLabel: String = "HSN"; internal set
    var addItemHsnHint: String = "Enter HSN"; internal set
    var addItemGstLabel: String = "GST%"; internal set
    var addItemGstHint: String = "Enter GST%"; internal set
    var addItemSaveBtn: String = "SAVE ITEM"; internal set
    var addGstTitle: String = "Add GST%"; internal set
    var addGstConfirmBtn: String = "CONFIRM"; internal set
    var addItemPurchaseInfoTip: String = "Cost price per unit used for profit & stock valuation."; internal set
    var addItemLowStockInfoTip: String = "Alert triggers when stock drops to or below this count."; internal set
    var addItemNewBadge: String = "New"; internal set

    // Tax Report & Store Tax Setup
    var reportsTaxReportBtn: String = "Tax Report"; internal set
    var taxSetupTitle: String = "GST & Tax Setup"; internal set
    var taxEnableGstLabel: String = "Enable Store GST Billing"; internal set
    var taxDefaultSlabLabel: String = "Default GST% Slab"; internal set
    var taxSupplyTypeLabel: String = "Supply Type"; internal set
    var taxIntraStateLabel: String = "Intra-State (CGST + SGST)"; internal set
    var taxInterStateLabel: String = "Inter-State (IGST)"; internal set
    var taxApplyAllItemsLabel: String = "Apply default GST% to unconfigured items"; internal set
    var taxOutputGstLabel: String = "Output GST"; internal set
    var taxInputItcLabel: String = "Input ITC"; internal set
    var taxNetPayableLabel: String = "Net Tax Payable"; internal set
    var taxInvoicePrefixLabel: String = "Invoice Prefix"; internal set
    var taxNextInvoiceNoLabel: String = "Next Invoice No."; internal set
    var taxSaveConfigBtn: String = "Save Tax Settings"; internal set
    var taxSlabBreakdownTitle: String = "GST Slab Breakdown"; internal set
    var taxConfigSavedMsg: String = "Tax settings saved!"; internal set

    // Invoice Preview & Staff Overview
    var invoicePreviewBtn: String = "Invoice"; internal set
    var invoiceTitlePrefix: String = "Invoice"; internal set
    var invoiceTemplatePremium: String = "Premium"; internal set
    var invoiceTemplateThermal: String = "Thermal"; internal set
    var invoiceTemplateBasic: String = "Basic"; internal set
    var invoiceThemeBtn: String = "Theme"; internal set
    var invoiceDownloadBtn: String = "Download Invoice"; internal set
    var invoicePrintBtn: String = "Print"; internal set
    var invoiceShareWaBtn: String = "Share on WhatsApp"; internal set
    var invoiceCreateNewBtn: String = "CREATE NEW"; internal set
    var invoiceDoneBtn: String = "DONE"; internal set
    var invoiceBillShipTo: String = "Bill and Ship To"; internal set
    var invoiceTotalAmount: String = "Total amount"; internal set
    var invoiceDigitallyCreatedNote: String = "~ THIS IS A DIGITALLY CREATED INVOICE ~"; internal set
    var invoiceAuthorisedSign: String = "AUTHORISED SIGNATURE"; internal set
    var invoicePaidStamp: String = "PAID"; internal set
    var invoiceUdharStamp: String = "UDHAR"; internal set
    var staffHowItWorksTitle: String = "HOW IT WORKS"; internal set
    var staffHowItWorksSub: String = "Add Staff, Business Partners or Family members"; internal set
    var staffStepPermission: String = "Give Permission"; internal set
    var staffStepSalary: String = "Manage Salary"; internal set
    var staffStepAttendance: String = "Mark Attendance"; internal set
    var staffAddBtn: String = "ADD STAFF"; internal set

    // Google Play Compliance: Privacy Policy, In-App Disclosures & Permanent Account Deletion
    var settingsPrivacyLegalSection: String = "Privacy, Legal & Account"; internal set
    var settingsPrivacyLegalSub: String = "Privacy Policy, data disclosures & permanent account deletion"; internal set
    var privacyPolicyTitle: String = "Privacy Policy"; internal set
    var privacyPolicyOpenBrowserBtn: String = "Open Full Privacy Policy in Browser"; internal set
    var privacyPolicyViewInAppBtn: String = "View Privacy Summary In-App"; internal set
    var privacySummarySubtitle: String = "How MyPay handles permissions, business data, security & deletion"; internal set
    var privacyAuthConsentPrefix: String = "By continuing, you agree to our "; internal set
    var privacyCameraTitle: String = "Camera (Optional)"; internal set
    var privacyCameraDesc: String = "Used only when you choose to capture item/product photos for your catalog. Gallery selection uses Android Photo Picker without broad storage access."; internal set
    var privacyContactsTitle: String = "Contacts (Optional)"; internal set
    var privacyContactsDesc: String = "Used only when you tap the phonebook picker to select a customer, supplier, or staff contact. MyPay never uploads your full address book."; internal set
    var privacyAccountInfoTitle: String = "Account & Store Information"; internal set
    var privacyAccountInfoDesc: String = "Your email, phone number, business name, UPI ID, and optional GSTIN are used to authenticate your workspace, issue invoices, and manage staff access."; internal set
    var privacyBusinessDataTitle: String = "Business & Ledger Data Security"; internal set
    var privacyBusinessDataDesc: String = "Transactions, bills, inventory, and party ledgers sync securely to Supabase over HTTPS (encrypted in transit). Auth session tokens are stored locally using Android Keystore AES-256-GCM encryption."; internal set
    var privacyDeletionRightsTitle: String = "Account & Data Deletion Rights"; internal set
    var privacyDeletionRightsDesc: String = "You can permanently delete your account anytime inside Settings → Privacy, Legal & Account → Delete Account, or submit a deletion request on our web portal."; internal set
    var privacyWebDeleteLinkBtn: String = "Web Account Deletion Portal"; internal set
    var deleteAccountCardTitle: String = "Delete Account"; internal set
    var deleteAccountCardSub: String = "Permanently remove your account and associated data"; internal set
    var deleteAccountDialogTitle: String = "Permanently Delete Account"; internal set
    var deleteAccountOwnerWarning: String = "Owner Account Warning: This will permanently delete your merchant profile, cloud & device ledger/transactions, inventory, customers, suppliers, custom catalog, GST records, staff memberships, and login credentials. This action cannot be undone."; internal set
    var deleteAccountStaffWarning: String = "Staff Account Notice: This will permanently delete ONLY your personal staff login and workspace membership. Your Owner's business ledger, inventory, and store data will remain intact. This action cannot be undone."; internal set
    var deleteAccountPasswordLabel: String = "Enter Account Password *"; internal set
    var deleteAccountTypeWordLabel: String = "Type DELETE to confirm *"; internal set
    var deleteAccountTypeWordHint: String = "DELETE"; internal set
    var deleteAccountConfirmCheck: String = "I understand that deleting my account is permanent and cannot be undone."; internal set
    var deleteAccountConfirmBtn: String = "Permanently Delete Account"; internal set
    var deleteAccountDeletingBtn: String = "Deleting Account..."; internal set
    var deleteAccountOfflineErr: String = "Active internet connection is required to permanently delete your account. No local data was erased."; internal set
    var deleteAccountPasswordRequiredErr: String = "Please enter your current account password to verify your identity."; internal set
    var deleteAccountSuperAdminBlockedErr: String = "Super Admin accounts cannot be deleted from the merchant app."; internal set
    var deleteAccountSuccessMsg: String = "Your account has been permanently deleted and all local data on this device has been wiped."; internal set

    init {
        if (base != null) {
            copyFrom(base)
        }
        init()
    }

    fun derive(init: AppStrings.() -> Unit): AppStrings = AppStrings(base = this, init = init)

    private fun copyFrom(other: AppStrings) {
        this.code = other.code
        this.appName = other.appName
        this.ok = other.ok
        this.cancel = other.cancel
        this.close = other.close
        this.save = other.save
        this.delete = other.delete
        this.edit = other.edit
        this.add = other.add
        this.search = other.search
        this.all = other.all
        this.today = other.today
        this.week = other.week
        this.month = other.month
        this.change = other.change
        this.back = other.back
        this.confirm = other.confirm
        this.copy = other.copy
        this.copied = other.copied
        this.amountRupee = other.amountRupee
        this.customerOrPartyName = other.customerOrPartyName
        this.notesOptional = other.notesOptional
        this.paymentModeLabel = other.paymentModeLabel
        this.itemsLabel = other.itemsLabel
        this.activeBadge = other.activeBadge
        this.navHome = other.navHome
        this.navDashboard = other.navDashboard
        this.navInventory = other.navInventory
        this.navLedger = other.navLedger
        this.navPlans = other.navPlans
        this.navSettings = other.navSettings
        this.adminShort = other.adminShort
        this.soundboxOn = other.soundboxOn
        this.soundboxOff = other.soundboxOff
        this.langChipLabel = other.langChipLabel
        this.selectLanguageTitle = other.selectLanguageTitle
        this.selectLanguageSub = other.selectLanguageSub
        this.soundboxVoicePreviewNote = other.soundboxVoicePreviewNote
        this.soundboxLiveBadge = other.soundboxLiveBadge
        this.soundboxPaymentReceived = other.soundboxPaymentReceived
        this.adminPinTitle = other.adminPinTitle
        this.adminPinSub = other.adminPinSub
        this.adminPinLabel = other.adminPinLabel
        this.adminPinError = other.adminPinError
        this.adminPinVerify = other.adminPinVerify
        this.adminPinQuickLogin = other.adminPinQuickLogin
        this.adminMfaCodeLabel = other.adminMfaCodeLabel
        this.adminMfaVerifyBtn = other.adminMfaVerifyBtn
        this.splashTagline = other.splashTagline
        this.splashSub = other.splashSub
        this.splashLoading = other.splashLoading
        this.authRegisterTab = other.authRegisterTab
        this.authLoginTab = other.authLoginTab
        this.authHeroTitle = other.authHeroTitle
        this.authHeroSub = other.authHeroSub
        this.authStoreNameLabel = other.authStoreNameLabel
        this.authOwnerNameLabel = other.authOwnerNameLabel
        this.authMobileLabel = other.authMobileLabel
        this.authEmailLabel = other.authEmailLabel
        this.authEmailHelper = other.authEmailHelper
        this.authPasswordLabel = other.authPasswordLabel
        this.authUpiLabel = other.authUpiLabel
        this.authCategoryLabel = other.authCategoryLabel
        this.authPinLabel = other.authPinLabel
        this.authAddressOptionalLabel = other.authAddressOptionalLabel
        this.authAddressHint = other.authAddressHint
        this.authGstOptionalLabel = other.authGstOptionalLabel
        this.authGstHint = other.authGstHint
        this.authErrGst = other.authErrGst
        this.authRegisterBtn = other.authRegisterBtn
        this.authLoginBtn = other.authLoginBtn
        this.authErrStoreOwner = other.authErrStoreOwner
        this.authErrMobile = other.authErrMobile
        this.authErrEmail = other.authErrEmail
        this.authErrPassword = other.authErrPassword
        this.authSignInRequired = other.authSignInRequired
        this.authErrUpi = other.authErrUpi
        this.authErrPin = other.authErrPin
        this.authSelectBusinessTitle = other.authSelectBusinessTitle
        this.authSelectBusinessSub = other.authSelectBusinessSub
        this.dashGreeting = other.dashGreeting
        this.dashNewBillTitle = other.dashNewBillTitle
        this.dashNewBillSub = other.dashNewBillSub
        this.dashNewBillBtn = other.dashNewBillBtn
        this.dashTodaySales = other.dashTodaySales
        this.dashBillsCount = other.dashBillsCount
        this.dashLowStock = other.dashLowStock
        this.dashUdharDue = other.dashUdharDue
        this.dashNetCashFlow = other.dashNetCashFlow
        this.dashQuickActionsTitle = other.dashQuickActionsTitle
        this.dashQuickSell = other.dashQuickSell
        this.dashQuickBuy = other.dashQuickBuy
        this.dashQuickQr = other.dashQuickQr
        this.dashQuickEntry = other.dashQuickEntry
        this.dashSoundboxCloudTitle = other.dashSoundboxCloudTitle
        this.dashDriveBackup = other.dashDriveBackup
        this.dashDriveRestore = other.dashDriveRestore
        this.dashSyncNow = other.dashSyncNow
        this.dashReportsTitle = other.dashReportsTitle
        this.dashReportsSub = other.dashReportsSub
        this.dashPeriodToday = other.dashPeriodToday
        this.dashPeriodWeek = other.dashPeriodWeek
        this.dashPeriodMonth = other.dashPeriodMonth
        this.dashPeriodAll = other.dashPeriodAll
        this.dashSelectedSales = other.dashSelectedSales
        this.dashPeriodBills = other.dashPeriodBills
        this.dashAvgBill = other.dashAvgBill
        this.dashViewFullLedgerBtn = other.dashViewFullLedgerBtn
        this.dashAllFeaturesTitle = other.dashAllFeaturesTitle
        this.dashTileSell = other.dashTileSell
        this.dashTileSellSub = other.dashTileSellSub
        this.dashTileBuy = other.dashTileBuy
        this.dashTileBuySub = other.dashTileBuySub
        this.dashTileStock = other.dashTileStock
        this.dashTileLedger = other.dashTileLedger
        this.posPendingBillBanner = other.posPendingBillBanner
        this.posClearBill = other.posClearBill
        this.posQuickCollectTitle = other.posQuickCollectTitle
        this.posTotalBillPayable = other.posTotalBillPayable
        this.posWalkInCustomer = other.posWalkInCustomer
        this.posSellBillBtn = other.posSellBillBtn
        this.posStockInBtn = other.posStockInBtn
        this.posUdharBtn = other.posUdharBtn
        this.posPayViaUpiTitle = other.posPayViaUpiTitle
        this.posCustomerQrFullBtn = other.posCustomerQrFullBtn
        this.posConfirmUpiBtn = other.posConfirmUpiBtn
        this.posConfirmCashBtn = other.posConfirmCashBtn
        this.posSellModalTitle = other.posSellModalTitle
        this.posSellModalSub = other.posSellModalSub
        this.posSearchItemsHint = other.posSearchItemsHint
        this.posManualAmountLabel = other.posManualAmountLabel
        this.posSendToPosBtn = other.posSendToPosBtn
        this.posBillQrPayBtn = other.posBillQrPayBtn
        this.posQrConfirmSaveBillBtn = other.posQrConfirmSaveBillBtn
        this.posEditBillBackBtn = other.posEditBillBackBtn
        this.posDirectCashBtn = other.posDirectCashBtn
        this.posMarkUdharBtn = other.posMarkUdharBtn
        this.presetPartPaymentSale = other.presetPartPaymentSale
        this.splitPaymentToggleTitle = other.splitPaymentToggleTitle
        this.splitPaymentToggleSub = other.splitPaymentToggleSub
        this.splitPaidNowLabel = other.splitPaidNowLabel
        this.splitPaidModeLabel = other.splitPaidModeLabel
        this.splitRemainingUdharLabel = other.splitRemainingUdharLabel
        this.splitSaveBtnPrefix = other.splitSaveBtnPrefix
        this.splitErrCustomerRequired = other.splitErrCustomerRequired
        this.splitErrAmountInvalid = other.splitErrAmountInvalid
        this.splitErrModeInvalid = other.splitErrModeInvalid
        this.posBuyModalTitle = other.posBuyModalTitle
        this.posExistingProduct = other.posExistingProduct
        this.posNewProduct = other.posNewProduct
        this.posProductName = other.posProductName
        this.posCostPrice = other.posCostPrice
        this.posSellPrice = other.posSellPrice
        this.posQuantity = other.posQuantity
        this.posUnit = other.posUnit
        this.posSaveStockInBtn = other.posSaveStockInBtn
        this.udharTitle = other.udharTitle
        this.udharSub = other.udharSub
        this.udharBillSummary = other.udharBillSummary
        this.udharAutoDeductStock = other.udharAutoDeductStock
        this.udharCustomerRequired = other.udharCustomerRequired
        this.udharDueNotesLabel = other.udharDueNotesLabel
        this.udharLedgerPreviewTitle = other.udharLedgerPreviewTitle
        this.udharSaveBtn = other.udharSaveBtn
        this.qrVerifiedMerchant = other.qrVerifiedMerchant
        this.qrCopyUpi = other.qrCopyUpi
        this.qrTimerLabel = other.qrTimerLabel
        this.qrScanPrompt = other.qrScanPrompt
        this.qrPaidBtn = other.qrPaidBtn
        this.qrCashBtn = other.qrCashBtn
        this.invTitle = other.invTitle
        this.invTotalItems = other.invTotalItems
        this.invLowStock = other.invLowStock
        this.invOutOfStock = other.invOutOfStock
        this.invStockValue = other.invStockValue
        this.invSearchHint = other.invSearchHint
        this.invAddItemBtn = other.invAddItemBtn
        this.invAddCategoryBtn = other.invAddCategoryBtn
        this.invAddCategoryTitle = other.invAddCategoryTitle
        this.invAddCategoryHint = other.invAddCategoryHint
        this.invQuickRestock = other.invQuickRestock
        this.invLowBadge = other.invLowBadge
        this.invOutBadge = other.invOutBadge
        this.invCostLabel = other.invCostLabel
        this.invSellLabel = other.invSellLabel
        this.invStockLabel = other.invStockLabel
        this.invAlertTrigger = other.invAlertTrigger
        this.invAddProductTitle = other.invAddProductTitle
        this.invEditProductTitle = other.invEditProductTitle
        this.invMinAlertLabel = other.invMinAlertLabel
        this.invRestockTitle = other.invRestockTitle
        this.invRestockAddQty = other.invRestockAddQty
        this.invRestockConfirm = other.invRestockConfirm
        this.ledgerTabDailyBook = other.ledgerTabDailyBook
        this.ledgerTabKhatavahi = other.ledgerTabKhatavahi
        this.ledgerTabRojmel = other.ledgerTabRojmel
        this.ledgerDailyBookTitle = other.ledgerDailyBookTitle
        this.ledgerEntriesCountSuffix = other.ledgerEntriesCountSuffix
        this.ledgerUpiJama = other.ledgerUpiJama
        this.ledgerCashJama = other.ledgerCashJama
        this.ledgerUdharSales = other.ledgerUdharSales
        this.ledgerBuyExpense = other.ledgerBuyExpense
        this.ledgerNewEntryBtn = other.ledgerNewEntryBtn
        this.ledgerSearchHint = other.ledgerSearchHint
        this.ledgerFilterSelectedDay = other.ledgerFilterSelectedDay
        this.ledgerFilterSell = other.ledgerFilterSell
        this.ledgerFilterUpi = other.ledgerFilterUpi
        this.ledgerFilterCash = other.ledgerFilterCash
        this.ledgerFilterUdhar = other.ledgerFilterUdhar
        this.ledgerFilterBuy = other.ledgerFilterBuy
        this.ledgerNoEntriesForDay = other.ledgerNoEntriesForDay
        this.ledgerNoEntries = other.ledgerNoEntries
        this.ledgerSearchAndFiltersBtn = other.ledgerSearchAndFiltersBtn
        this.ledgerHideFiltersBtn = other.ledgerHideFiltersBtn
        this.khatavahiTitle = other.khatavahiTitle
        this.khatavahiSearchHint = other.khatavahiSearchHint
        this.khatavahiUdharOnly = other.khatavahiUdharOnly
        this.khatavahiJamaOnly = other.khatavahiJamaOnly
        this.khatavahiAllParties = other.khatavahiAllParties
        this.khatavahiViewAccount = other.khatavahiViewAccount
        this.khatavahiJamaSide = other.khatavahiJamaSide
        this.khatavahiUdharSide = other.khatavahiUdharSide
        this.khatavahiNoJama = other.khatavahiNoJama
        this.khatavahiNoUdhar = other.khatavahiNoUdhar
        this.khatavahiJamaBal = other.khatavahiJamaBal
        this.khatavahiUdharBal = other.khatavahiUdharBal
        this.rojmelTitle = other.rojmelTitle
        this.rojmelJamaHeader = other.rojmelJamaHeader
        this.rojmelUdharHeader = other.rojmelUdharHeader
        this.rojmelNetBalance = other.rojmelNetBalance
        this.addEntryTitle = other.addEntryTitle
        this.addEntrySub = other.addEntrySub
        this.addEntryStep1 = other.addEntryStep1
        this.addEntryCustomTitleLabel = other.addEntryCustomTitleLabel
        this.addEntryAutoPreview = other.addEntryAutoPreview
        this.addEntryStep2 = other.addEntryStep2
        this.addEntryStep3 = other.addEntryStep3
        this.addEntryStep4 = other.addEntryStep4
        this.addEntryStep5 = other.addEntryStep5
        this.addEntrySaveBtn = other.addEntrySaveBtn
        this.txDetailTitle = other.txDetailTitle
        this.txDetailRef = other.txDetailRef
        this.txDetailDate = other.txDetailDate
        this.txDetailEntryTitle = other.txDetailEntryTitle
        this.txDetailReplaySound = other.txDetailReplaySound
        this.txDetailShareWa = other.txDetailShareWa
        this.presetSaleIncome = other.presetSaleIncome
        this.presetUgharaniJama = other.presetUgharaniJama
        this.presetOtherIncome = other.presetOtherIncome
        this.presetStockPurchase = other.presetStockPurchase
        this.presetUdharSale = other.presetUdharSale
        this.presetUdharGiven = other.presetUdharGiven
        this.presetShopExpense = other.presetShopExpense
        this.presetSalaryWithdraw = other.presetSalaryWithdraw
        this.modeCash = other.modeCash
        this.modeUpi = other.modeUpi
        this.modeBank = other.modeBank
        this.modeUdhar = other.modeUdhar
        this.modePurchase = other.modePurchase
        this.plansTitle = other.plansTitle
        this.plansCurrentStatus = other.plansCurrentStatus
        this.plansDaysLeftSuffix = other.plansDaysLeftSuffix
        this.plansLicenseTitle = other.plansLicenseTitle
        this.plansLicenseHint = other.plansLicenseHint
        this.plansActivateBtn = other.plansActivateBtn
        this.plansChoosePlanTitle = other.plansChoosePlanTitle
        this.plansSubscribeBtn = other.plansSubscribeBtn
        this.plansFreeActiveBtn = other.plansFreeActiveBtn
        this.plansIncludedInTierLabel = other.plansIncludedInTierLabel
        this.plansStartFreeTrialBtn = other.plansStartFreeTrialBtn
        this.plansReferralTitle = other.plansReferralTitle
        this.plansShareWaBtn = other.plansShareWaBtn
        this.plansPayDialogTitle = other.plansPayDialogTitle
        this.plansPayUtrLabel = other.plansPayUtrLabel
        this.plansPayConfirmBtn = other.plansPayConfirmBtn
        this.planTrialName = other.planTrialName
        this.planTrialDesc = other.planTrialDesc
        this.plan1MName = other.plan1MName
        this.plan1MDesc = other.plan1MDesc
        this.plan3MName = other.plan3MName
        this.plan3MDesc = other.plan3MDesc
        this.plan1YName = other.plan1YName
        this.plan1YDesc = other.plan1YDesc
        this.planLifeName = other.planLifeName
        this.planLifeDesc = other.planLifeDesc
        this.ref1Title = other.ref1Title
        this.ref1Desc = other.ref1Desc
        this.ref2Title = other.ref2Title
        this.ref2Desc = other.ref2Desc
        this.ref3Title = other.ref3Title
        this.ref3Desc = other.ref3Desc
        this.settingsTitle = other.settingsTitle
        this.settingsIdentityLockedBanner = other.settingsIdentityLockedBanner
        this.settingsOptionalEditableHint = other.settingsOptionalEditableHint
        this.settingsStoreSection = other.settingsStoreSection
        this.settingsUpiSecuritySection = other.settingsUpiSecuritySection
        this.settingsUpdateUpiBtn = other.settingsUpdateUpiBtn
        this.settingsChangePinBtn = other.settingsChangePinBtn
        this.settingsSoundboxLangSection = other.settingsSoundboxLangSection
        this.settingsSoundboxSwitch = other.settingsSoundboxSwitch
        this.settingsSelectedLangLabel = other.settingsSelectedLangLabel
        this.settingsChangeLangBtn = other.settingsChangeLangBtn
        this.settingsTestSoundBtn = other.settingsTestSoundBtn
        this.settingsCloudSection = other.settingsCloudSection
        this.settingsSessionSection = other.settingsSessionSection
        this.settingsSwitchBusinessBtn = other.settingsSwitchBusinessBtn
        this.settingsLogoutBtn = other.settingsLogoutBtn
        this.settingsStaffBtn = other.settingsStaffBtn
        this.settingsCustomersSuppliersBtn = other.settingsCustomersSuppliersBtn
        this.settingsSaveProfileBtn = other.settingsSaveProfileBtn
        this.settingsOpenAdminBtn = other.settingsOpenAdminBtn
        this.driveBackupTitle = other.driveBackupTitle
        this.driveRestoreTitle = other.driveRestoreTitle
        this.driveBackupBtn = other.driveBackupBtn
        this.driveShareBtn = other.driveShareBtn
        this.driveRestoreBtn = other.driveRestoreBtn
        this.adminConsoleTitle = other.adminConsoleTitle
        this.adminTabMerchants = other.adminTabMerchants
        this.adminTabPlans = other.adminTabPlans
        this.adminTabReferrals = other.adminTabReferrals
        this.adminTabLicense = other.adminTabLicense
        this.adminTabSystem = other.adminTabSystem
        this.msgWelcomeReg = other.msgWelcomeReg
        this.msgBillSaved = other.msgBillSaved
        this.msgPaymentReceived = other.msgPaymentReceived
        this.msgUdharNameRequired = other.msgUdharNameRequired
        this.msgUdharAmountInvalid = other.msgUdharAmountInvalid
        this.msgUdharSaved = other.msgUdharSaved
        this.msgLowStockItem = other.msgLowStockItem
        this.msgAllStockOk = other.msgAllStockOk
        this.msgLowStockSummary = other.msgLowStockSummary
        this.msgBillReadyPos = other.msgBillReadyPos
        this.msgStockInSaved = other.msgStockInSaved
        this.msgCategoryNameRequired = other.msgCategoryNameRequired
        this.msgCategoryExists = other.msgCategoryExists
        this.msgCategoryAdded = other.msgCategoryAdded
        this.msgRestockDone = other.msgRestockDone
        this.msgProductDeleted = other.msgProductDeleted
        this.msgProductUpdated = other.msgProductUpdated
        this.msgDailyEntrySaved = other.msgDailyEntrySaved
        this.msgEmailLocked = other.msgEmailLocked
        this.msgDriveEmailSet = other.msgDriveEmailSet
        this.msgDriveBackupSuccess = other.msgDriveBackupSuccess
        this.msgDriveBackupFail = other.msgDriveBackupFail
        this.msgDriveEmptyFile = other.msgDriveEmptyFile
        this.msgDriveRestoreSuccess = other.msgDriveRestoreSuccess
        this.msgSupabaseSynced = other.msgSupabaseSynced
        this.msgPlanActivated = other.msgPlanActivated
        this.msgLicenseSuccess = other.msgLicenseSuccess
        this.msgLicenseInvalid = other.msgLicenseInvalid
        this.msgProfileSavedCat = other.msgProfileSavedCat
        this.msgProfileSaved = other.msgProfileSaved
        this.msgUpiInvalidFormat = other.msgUpiInvalidFormat
        this.msgUpiMismatch = other.msgUpiMismatch
        this.msgMobileLast4Wrong = other.msgMobileLast4Wrong
        this.msgSecurityPinWrong = other.msgSecurityPinWrong
        this.msgUpiUpdatedSecure = other.msgUpiUpdatedSecure
        this.msgCurrentPinWrong = other.msgCurrentPinWrong
        this.msgNewPinInvalid = other.msgNewPinInvalid
        this.msgNewPinMismatch = other.msgNewPinMismatch
        this.msgPinUpdated = other.msgPinUpdated
        this.msgLedgerCleared = other.msgLedgerCleared
        this.msgStoreReset = other.msgStoreReset
        this.msgPermissionDenied = other.msgPermissionDenied
        this.msgAal2Required = other.msgAal2Required
        this.msgAdminNotAuthorized = other.msgAdminNotAuthorized
        this.msgLoggedOut = other.msgLoggedOut
        this.mpinSetupTitle = other.mpinSetupTitle
        this.mpinSetupSub = other.mpinSetupSub
        this.mpinLabel = other.mpinLabel
        this.mpinConfirmLabel = other.mpinConfirmLabel
        this.mpinEnableFingerprintLabel = other.mpinEnableFingerprintLabel
        this.mpinSaveBtn = other.mpinSaveBtn
        this.mpinSkipBtn = other.mpinSkipBtn
        this.mpinQuickUnlockTitle = other.mpinQuickUnlockTitle
        this.mpinUnlockBtn = other.mpinUnlockBtn
        this.fingerprintLoginBtn = other.fingerprintLoginBtn
        this.settingsQuickLockSection = other.settingsQuickLockSection
        this.settingsSetMpinBtn = other.settingsSetMpinBtn
        this.settingsFingerprintSwitch = other.settingsFingerprintSwitch
        this.settingsFingerprintUnavailable = other.settingsFingerprintUnavailable
        this.msgMpinSaved = other.msgMpinSaved
        this.msgMpinInvalid = other.msgMpinInvalid
        this.msgMpinMismatch = other.msgMpinMismatch
        this.msgMpinWrongAttempts = other.msgMpinWrongAttempts
        this.msgMpinLockedOut = other.msgMpinLockedOut
        this.msgBiometricFailed = other.msgBiometricFailed
        this.msgBiometricEnabled = other.msgBiometricEnabled
        this.msgBiometricDisabled = other.msgBiometricDisabled
        this.msgBiometricNotEnrolled = other.msgBiometricNotEnrolled
        this.authPendingVerifyTitle = other.authPendingVerifyTitle
        this.msgEmailVerificationPending = other.msgEmailVerificationPending
        this.authResendVerifyBtn = other.authResendVerifyBtn
        this.authGoToLoginBtn = other.authGoToLoginBtn
        this.authEditPendingBtn = other.authEditPendingBtn
        this.msgVerificationResent = other.msgVerificationResent
        this.authErrNoWorkspaceFound = other.authErrNoWorkspaceFound
        this.authErrWorkspaceLoadFailed = other.authErrWorkspaceLoadFailed
        this.msgExistingWorkspaceLoaded = other.msgExistingWorkspaceLoaded
        this.logoutTitle = other.logoutTitle
        this.logoutConfirmMessage = other.logoutConfirmMessage
        this.logoutQuickUnlockKeptNote = other.logoutQuickUnlockKeptNote
        this.logoutAlsoClearQuickLockLabel = other.logoutAlsoClearQuickLockLabel
        this.logoutPendingSyncWarning = other.logoutPendingSyncWarning
        this.logoutConfirmBtn = other.logoutConfirmBtn
        this.pendingScreenTitle = other.pendingScreenTitle
        this.pendingTabDrafts = other.pendingTabDrafts
        this.pendingTabSync = other.pendingTabSync
        this.pendingTabSynced = other.pendingTabSynced
        this.pendingStateDraftSub = other.pendingStateDraftSub
        this.pendingStateSyncSub = other.pendingStateSyncSub
        this.pendingStateSyncedSub = other.pendingStateSyncedSub
        this.pendingResumeDraftBtn = other.pendingResumeDraftBtn
        this.pendingDiscardDraftDesc = other.pendingDiscardDraftDesc
        this.pendingDiscardConfirmTitle = other.pendingDiscardConfirmTitle
        this.pendingDiscardConfirmMsg = other.pendingDiscardConfirmMsg
        this.pendingNoDrafts = other.pendingNoDrafts
        this.pendingNoPendingSync = other.pendingNoPendingSync
        this.pendingNoSyncedTxs = other.pendingNoSyncedTxs
        this.pendingSyncNowBtn = other.pendingSyncNowBtn
        this.pendingViewBillBtn = other.pendingViewBillBtn
        this.pendingDraftAutoSavedBadge = other.pendingDraftAutoSavedBadge
        this.pendingOfflineQueuedBadge = other.pendingOfflineQueuedBadge
        this.pendingUnsyncedBadge = other.pendingUnsyncedBadge
        this.pendingSyncedBadge = other.pendingSyncedBadge
        this.pendingDraftSaveFailed = other.pendingDraftSaveFailed
        this.pendingRetryBtn = other.pendingRetryBtn
        this.pendingConversionFailed = other.pendingConversionFailed
        this.msgLogoutBlockedDraftSaveFailed = other.msgLogoutBlockedDraftSaveFailed
        this.msgInsufficientStock = other.msgInsufficientStock
        this.msgProductNotFound = other.msgProductNotFound
        this.posDiscountLabel = other.posDiscountLabel
        this.dashTilePending = other.dashTilePending
        this.billColItem = other.billColItem
        this.billColRateQty = other.billColRateQty
        this.billColTotal = other.billColTotal
        this.billSubtotalLabel = other.billSubtotalLabel
        this.billAllTotalLabel = other.billAllTotalLabel
        this.billSellRateShort = other.billSellRateShort
        this.billPurchaseRateShort = other.billPurchaseRateShort
        this.categoryDiscountTitle = other.categoryDiscountTitle
        this.categoryDiscountSub = other.categoryDiscountSub
        this.manageCategoryDiscounts = other.manageCategoryDiscounts
        this.discountEligibleBadge = other.discountEligibleBadge
        this.discountNoneBadge = other.discountNoneBadge
        this.autoCategoryDiscountApplied = other.autoCategoryDiscountApplied
        this.applyAutoDiscountBtn = other.applyAutoDiscountBtn
        this.discountPercentLabel = other.discountPercentLabel
        this.categoryDiscountSavedMsg = other.categoryDiscountSavedMsg
        this.pickFromPhoneBook = other.pickFromPhoneBook
        this.contactPhoneBookNote = other.contactPhoneBookNote
        this.customersTabLabel = other.customersTabLabel
        this.suppliersTabLabel = other.suppliersTabLabel
        this.ledgerTabParties = other.ledgerTabParties
        this.searchNameOrMobileHint = other.searchNameOrMobileHint
        this.saveAsCustomerBtn = other.saveAsCustomerBtn
        this.saveAsSupplierBtn = other.saveAsSupplierBtn
        this.saveAsBothBtn = other.saveAsBothBtn
        this.alsoAddAsSupplier = other.alsoAddAsSupplier
        this.alsoAddAsCustomer = other.alsoAddAsCustomer
        this.activeLabel = other.activeLabel
        this.inactiveLabel = other.inactiveLabel
        this.contactNameLabel = other.contactNameLabel
        this.mobileNumberLabel = other.mobileNumberLabel
        this.selectSavedCustomerHint = other.selectSavedCustomerHint
        this.selectSavedSupplierHint = other.selectSavedSupplierHint
        this.supplierNameLabel = other.supplierNameLabel
        this.addNewPartyBtn = other.addNewPartyBtn
        this.editPartyTitle = other.editPartyTitle
        this.contactSavedBothMsg = other.contactSavedBothMsg
        this.noContactsFound = other.noContactsFound
        this.phoneBookUnavailableMsg = other.phoneBookUnavailableMsg
        this.contactAddressLabel = other.contactAddressLabel
        this.contactGstLabel = other.contactGstLabel
        this.msgDuplicateContactError = other.msgDuplicateContactError
        this.txDetailPartyIdLabel = other.txDetailPartyIdLabel
        this.creditPurchaseLabel = other.creditPurchaseLabel
        this.paidPurchaseLabel = other.paidPurchaseLabel
        this.pendingRetryScheduledBadge = other.pendingRetryScheduledBadge
        this.pendingBlockedBadge = other.pendingBlockedBadge
        this.retryCountPrefix = other.retryCountPrefix
        this.partyIdPrefix = other.partyIdPrefix
        this.itemListTitle = other.itemListTitle
        this.itemListSub = other.itemListSub
        this.itemListShopOnlyBadge = other.itemListShopOnlyBadge
        this.itemListSearchHint = other.itemListSearchHint
        this.itemListAddToInvBtn = other.itemListAddToInvBtn
        this.itemListAddedInStockBadge = other.itemListAddedInStockBadge
        this.itemListAddMoreStockBtn = other.itemListAddMoreStockBtn
        this.itemListBottomAddOptionTitle = other.itemListBottomAddOptionTitle
        this.itemListBottomAddOptionSub = other.itemListBottomAddOptionSub
        this.itemListAddCustomTitle = other.itemListAddCustomTitle
        this.itemListAlsoAddToInvToggle = other.itemListAlsoAddToInvToggle
        this.itemListSaveToListBtn = other.itemListSaveToListBtn
        this.itemListConfirmAddTitle = other.itemListConfirmAddTitle
        this.itemListEmptyMsg = other.itemListEmptyMsg
        this.msgAddedToItemList = other.msgAddedToItemList
        this.msgAddedToInventoryFromList = other.msgAddedToInventoryFromList
        this.itemListCustomBadge = other.itemListCustomBadge
        this.invOpenItemListBtn = other.invOpenItemListBtn
        this.itemListTapToCreateHint = other.itemListTapToCreateHint
        this.itemListCreateFromTemplateTitle = other.itemListCreateFromTemplateTitle
        this.itemListTemplateBanner = other.itemListTemplateBanner
        this.itemListQuickNewChip = other.itemListQuickNewChip
        this.reportsTitle = other.reportsTitle
        this.reportsTotalSale = other.reportsTotalSale
        this.reportsTotalPurchase = other.reportsTotalPurchase
        this.reportsTotalProfit = other.reportsTotalProfit
        this.reportsPendingUdhar = other.reportsPendingUdhar
        this.reportsSalesTrend = other.reportsSalesTrend
        this.reportsSaleReportBtn = other.reportsSaleReportBtn
        this.reportsPurchaseReportBtn = other.reportsPurchaseReportBtn
        this.reportsStockReportBtn = other.reportsStockReportBtn
        this.reportsUdharReportBtn = other.reportsUdharReportBtn
        this.reportsNoTrendData = other.reportsNoTrendData
        this.reportsShareBtn = other.reportsShareBtn
        this.reportsOpenLedgerBtn = other.reportsOpenLedgerBtn
        this.reportsOpenInventoryBtn = other.reportsOpenInventoryBtn
        this.reportsReceivableLabel = other.reportsReceivableLabel
        this.reportsPayableLabel = other.reportsPayableLabel
        this.reportsStockValueLabel = other.reportsStockValueLabel
        this.reportsPeakLabel = other.reportsPeakLabel
        this.reportsOpenFullReportsBtn = other.reportsOpenFullReportsBtn
        this.addItemTitle = other.addItemTitle
        this.addItemNameHint = other.addItemNameHint
        this.addItemPhotoLabel = other.addItemPhotoLabel
        this.addItemPrimaryUnit = other.addItemPrimaryUnit
        this.addItemSecondaryUnit = other.addItemSecondaryUnit
        this.addItemAddSecondaryToggle = other.addItemAddSecondaryToggle
        this.addItemConversionLabel = other.addItemConversionLabel
        this.addItemSalePrice = other.addItemSalePrice
        this.addItemPurchasePrice = other.addItemPurchasePrice
        this.addItemEnterPriceHint = other.addItemEnterPriceHint
        this.addItemTaxIncluded = other.addItemTaxIncluded
        this.addItemOpeningStock = other.addItemOpeningStock
        this.addItemLowStockAlert = other.addItemLowStockAlert
        this.addItemEnterCountHint = other.addItemEnterCountHint
        this.addItemAsOfDate = other.addItemAsOfDate
        this.addItemAddHsnGstToggle = other.addItemAddHsnGstToggle
        this.addItemHsnLabel = other.addItemHsnLabel
        this.addItemHsnHint = other.addItemHsnHint
        this.addItemGstLabel = other.addItemGstLabel
        this.addItemGstHint = other.addItemGstHint
        this.addItemSaveBtn = other.addItemSaveBtn
        this.addGstTitle = other.addGstTitle
        this.addGstConfirmBtn = other.addGstConfirmBtn
        this.addItemPurchaseInfoTip = other.addItemPurchaseInfoTip
        this.addItemLowStockInfoTip = other.addItemLowStockInfoTip
        this.addItemNewBadge = other.addItemNewBadge
        this.reportsTaxReportBtn = other.reportsTaxReportBtn
        this.taxSetupTitle = other.taxSetupTitle
        this.taxEnableGstLabel = other.taxEnableGstLabel
        this.taxDefaultSlabLabel = other.taxDefaultSlabLabel
        this.taxSupplyTypeLabel = other.taxSupplyTypeLabel
        this.taxIntraStateLabel = other.taxIntraStateLabel
        this.taxInterStateLabel = other.taxInterStateLabel
        this.taxApplyAllItemsLabel = other.taxApplyAllItemsLabel
        this.taxOutputGstLabel = other.taxOutputGstLabel
        this.taxInputItcLabel = other.taxInputItcLabel
        this.taxNetPayableLabel = other.taxNetPayableLabel
        this.taxInvoicePrefixLabel = other.taxInvoicePrefixLabel
        this.taxNextInvoiceNoLabel = other.taxNextInvoiceNoLabel
        this.taxSaveConfigBtn = other.taxSaveConfigBtn
        this.taxSlabBreakdownTitle = other.taxSlabBreakdownTitle
        this.taxConfigSavedMsg = other.taxConfigSavedMsg
        this.invoicePreviewBtn = other.invoicePreviewBtn
        this.invoiceTitlePrefix = other.invoiceTitlePrefix
        this.invoiceTemplatePremium = other.invoiceTemplatePremium
        this.invoiceTemplateThermal = other.invoiceTemplateThermal
        this.invoiceTemplateBasic = other.invoiceTemplateBasic
        this.invoiceThemeBtn = other.invoiceThemeBtn
        this.invoiceDownloadBtn = other.invoiceDownloadBtn
        this.invoicePrintBtn = other.invoicePrintBtn
        this.invoiceShareWaBtn = other.invoiceShareWaBtn
        this.invoiceCreateNewBtn = other.invoiceCreateNewBtn
        this.invoiceDoneBtn = other.invoiceDoneBtn
        this.invoiceBillShipTo = other.invoiceBillShipTo
        this.invoiceTotalAmount = other.invoiceTotalAmount
        this.invoiceDigitallyCreatedNote = other.invoiceDigitallyCreatedNote
        this.invoiceAuthorisedSign = other.invoiceAuthorisedSign
        this.invoicePaidStamp = other.invoicePaidStamp
        this.invoiceUdharStamp = other.invoiceUdharStamp
        this.staffHowItWorksTitle = other.staffHowItWorksTitle
        this.staffHowItWorksSub = other.staffHowItWorksSub
        this.staffStepPermission = other.staffStepPermission
        this.staffStepSalary = other.staffStepSalary
        this.staffStepAttendance = other.staffStepAttendance
        this.staffAddBtn = other.staffAddBtn
        this.settingsPrivacyLegalSection = other.settingsPrivacyLegalSection
        this.settingsPrivacyLegalSub = other.settingsPrivacyLegalSub
        this.privacyPolicyTitle = other.privacyPolicyTitle
        this.privacyPolicyOpenBrowserBtn = other.privacyPolicyOpenBrowserBtn
        this.privacyPolicyViewInAppBtn = other.privacyPolicyViewInAppBtn
        this.privacySummarySubtitle = other.privacySummarySubtitle
        this.privacyAuthConsentPrefix = other.privacyAuthConsentPrefix
        this.privacyCameraTitle = other.privacyCameraTitle
        this.privacyCameraDesc = other.privacyCameraDesc
        this.privacyContactsTitle = other.privacyContactsTitle
        this.privacyContactsDesc = other.privacyContactsDesc
        this.privacyAccountInfoTitle = other.privacyAccountInfoTitle
        this.privacyAccountInfoDesc = other.privacyAccountInfoDesc
        this.privacyBusinessDataTitle = other.privacyBusinessDataTitle
        this.privacyBusinessDataDesc = other.privacyBusinessDataDesc
        this.privacyDeletionRightsTitle = other.privacyDeletionRightsTitle
        this.privacyDeletionRightsDesc = other.privacyDeletionRightsDesc
        this.privacyWebDeleteLinkBtn = other.privacyWebDeleteLinkBtn
        this.deleteAccountCardTitle = other.deleteAccountCardTitle
        this.deleteAccountCardSub = other.deleteAccountCardSub
        this.deleteAccountDialogTitle = other.deleteAccountDialogTitle
        this.deleteAccountOwnerWarning = other.deleteAccountOwnerWarning
        this.deleteAccountStaffWarning = other.deleteAccountStaffWarning
        this.deleteAccountPasswordLabel = other.deleteAccountPasswordLabel
        this.deleteAccountTypeWordLabel = other.deleteAccountTypeWordLabel
        this.deleteAccountTypeWordHint = other.deleteAccountTypeWordHint
        this.deleteAccountConfirmCheck = other.deleteAccountConfirmCheck
        this.deleteAccountConfirmBtn = other.deleteAccountConfirmBtn
        this.deleteAccountDeletingBtn = other.deleteAccountDeletingBtn
        this.deleteAccountOfflineErr = other.deleteAccountOfflineErr
        this.deleteAccountPasswordRequiredErr = other.deleteAccountPasswordRequiredErr
        this.deleteAccountSuperAdminBlockedErr = other.deleteAccountSuperAdminBlockedErr
        this.deleteAccountSuccessMsg = other.deleteAccountSuccessMsg
    }

    fun localizedPaymentMode(mode: String): String {
        val m = mode.trim()
        return when {
            m.equals("Cash", ignoreCase = true) || m == "રોકડ" -> modeCash
            m.equals("UPI", ignoreCase = true) -> modeUpi
            m.equals("Bank", ignoreCase = true) -> modeBank
            m == "ઉધાર" || m.equals("Udhar", ignoreCase = true) -> modeUdhar
            m == "ખરીદી" || m.equals("Purchase", ignoreCase = true) -> modePurchase
            else -> m.toEnglishDigits()
        }
    }

    fun localizedTitle(canonicalOrRaw: String): String {
        return when (canonicalOrRaw.trim()) {
            "વેચાણ આવક" -> presetSaleIncome
            "વેચાણ આવક (આંશિક ચુકવણી)" -> presetPartPaymentSale
            "ઉઘરાણી જમા" -> presetUgharaniJama
            "અન્ય આવક" -> presetOtherIncome
            "માલ ખરીદી" -> presetStockPurchase
            "ઉધાર વેચાણ" -> presetUdharSale
            "ઉધાર બાકી આપેલ" -> presetUdharGiven
            "દુકાન ખર્ચ" -> presetShopExpense
            "ઉપાડ / પગાર" -> presetSalaryWithdraw
            else -> canonicalOrRaw.toEnglishDigits()
        }
    }

    fun localizedRojmelSide(routedType: String): String {
        return if (routedType == "SELL") khatavahiJamaSide else khatavahiUdharSide
    }

    fun localizedShopCategory(cat: String): String {
        val matched = ShopCategoryCatalog.defaultOptions.firstOrNull {
            it.displayName.equals(cat, ignoreCase = true) ||
                it.labelGu.equals(cat, ignoreCase = true) ||
                it.labelEn.equals(cat, ignoreCase = true)
        } ?: return cat.toEnglishDigits()

        return if (code == "gu") matched.displayName else matched.labelEn
    }

    fun localizedUnit(unit: String): String {
        return if (code == "gu") {
            unit.toEnglishDigits()
        } else {
            // Extract English token inside parentheses like "કિલો (kg)" -> "kg"
            val match = Regex("\\(([^)]+)\\)").find(unit)
            (match?.groupValues?.getOrNull(1) ?: unit).toEnglishDigits()
        }
    }

    fun localizedPlanName(planId: String, fallback: String): String {
        return when (planId) {
            "PLAN-TRIAL" -> planTrialName
            "PLAN-1M" -> plan1MName
            "PLAN-3M" -> plan3MName
            "PLAN-1Y" -> plan1YName
            "PLAN-LIFE" -> planLifeName
            else -> fallback.toEnglishDigits()
        }
    }

    fun localizedPlanDesc(planId: String, fallback: String): String {
        return when (planId) {
            "PLAN-TRIAL" -> planTrialDesc
            "PLAN-1M" -> plan1MDesc
            "PLAN-3M" -> plan3MDesc
            "PLAN-1Y" -> plan1YDesc
            "PLAN-LIFE" -> planLifeDesc
            else -> fallback.toEnglishDigits()
        }
    }

    fun localizedReferralTitle(refId: String, fallback: String): String {
        return when (refId) {
            "REF-1" -> ref1Title
            "REF-2" -> ref2Title
            "REF-3" -> ref3Title
            else -> fallback.toEnglishDigits()
        }
    }

    fun localizedReferralDesc(refId: String, fallback: String): String {
        return when (refId) {
            "REF-1" -> ref1Desc
            "REF-2" -> ref2Desc
            "REF-3" -> ref3Desc
            else -> fallback.toEnglishDigits()
        }
    }
}

val LocalAppStrings = staticCompositionLocalOf { AppStrings() }
