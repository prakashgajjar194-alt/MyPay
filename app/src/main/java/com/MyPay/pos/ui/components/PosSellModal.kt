package com.MyPay.pos.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import com.MyPay.pos.util.safeStartActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.foundation.focusable
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.MyPay.pos.data.model.BillItemsCodec
import com.MyPay.pos.data.model.BillingUnitCatalog
import com.MyPay.pos.data.model.CartItem
import com.MyPay.pos.data.model.CategoryDiscountCatalog
import com.MyPay.pos.data.model.CategoryDiscountRule
import com.MyPay.pos.data.model.CustomerEntity
import com.MyPay.pos.data.model.GstTaxCatalog
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.ProductTaxMeta
import com.MyPay.pos.data.model.StoreTaxConfig
import com.MyPay.pos.data.model.TaxCalculator
import com.MyPay.pos.data.repository.PosRepository
import com.MyPay.pos.qr.QrCodeGenerator
import com.MyPay.pos.ui.billing.BillingQuantityPickerSheet
import com.MyPay.pos.ui.localization.EnglishFormatters
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.scanner.HardwareBarcodeScanBuffer
import com.MyPay.pos.ui.scanner.HardwareScannerReadyBadge
import com.MyPay.pos.ui.scanner.HardwareScannerTestDialog
import com.MyPay.pos.ui.scanner.captureHardwareBarcodeScans
import com.MyPay.pos.ui.scanner.playBarcodeScanBeep
import com.MyPay.pos.ui.scanner.rememberHardwareScannerConnected
import com.MyPay.pos.ui.theme.AccentBlueBuy
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AccentGreenSell
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.WarningAmber
import com.MyPay.pos.ui.theme.WarningAmberDark
import com.MyPay.pos.ui.theme.appDropdownMenuItemColors
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosSellModal(
    isOpen: Boolean,
    products: List<ProductItem>,
    cartItems: Map<Long, CartItem>,
    savedCustomers: List<CustomerEntity> = emptyList(),
    existingParties: List<String> = emptyList(),
    merchantUpiVpa: String = "merchant@upi",
    merchantStoreName: String = "MyPay Store",
    initialCustomerName: String = "",
    initialCustomerPhone: String = "",
    initialCustomerId: Long? = null,
    initialNotes: String = "",
    initialManualAmountText: String = "",
    initialDiscountText: String = "",
    discountAmount: Double = 0.0,
    draftSaveStatus: String = "IDLE",
    draftSaveError: String? = null,
    categoryDiscountRules: Map<String, CategoryDiscountRule> = emptyMap(),
    isAutoCategoryDiscountApplied: Boolean = false,
    isDiscountManuallyOverridden: Boolean = false,
    onAddToCart: (ProductItem, Double) -> Unit,
    onSetCartItemQuantity: ((ProductItem, Double) -> Unit)? = null,
    onUpdateCartItemUnitAndQuantity: (
        product: ProductItem,
        selectedUnit: String,
        baseQuantity: Double,
        displayQuantity: Double,
        displayUnitLabel: String
    ) -> Unit = { _, _, _, _, _ -> },
    onRemoveFromCart: (Long) -> Unit,
    onConfirmBillToPos: (customerName: String, manualAmount: Double?, notes: String, customerPhone: String, partyId: Long?) -> Unit = { _, _, _, _, _ -> },
    onProceedUdhar: (customerName: String, manualAmount: Double?, notes: String, customerPhone: String, partyId: Long?) -> Unit,
    onCompleteSaleDirectly: (customerName: String, paymentMode: String, notes: String, customerPhone: String, partyId: Long?, manualAmount: Double?) -> Unit,
    onCompleteSplitSale: (customerName: String, paidNowAmount: Double, paidMode: String, notes: String, customerPhone: String, partyId: Long?, manualAmount: Double?) -> Unit = { _, _, _, _, _, _, _ -> },
    onDraftFieldsChanged: (customerName: String, notes: String, customerPhone: String, partyId: Long?) -> Unit = { _, _, _, _ -> },
    onDiscountChanged: (String) -> Unit = {},
    onApplyAutoCategoryDiscount: () -> Unit = {},
    onOpenCategoryDiscountSettings: () -> Unit = {},
    onRetryDraftSave: () -> Unit = {},
    notificationMessage: String? = null,
    onDismissNotification: () -> Unit = {},
    onPhoneBookUnavailable: () -> Unit = {},
    productTaxMap: Map<String, ProductTaxMeta> = emptyMap(),
    storeTaxConfig: StoreTaxConfig = StoreTaxConfig(),
    onFindProductByBarcode: ((String) -> ProductItem?)? = null,
    onAddNewItemWithBarcode: ((String) -> Unit)? = null,
    hardwareScannerConnectedOverride: Boolean? = null,
    onDismiss: () -> Unit
) {
    if (!isOpen) return
    val strings = LocalAppStrings.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryFilter by remember(isOpen) { mutableStateOf<String?>(null) }
    var customerNameInput by remember(isOpen) { mutableStateOf(initialCustomerName) }
    var customerPhoneInput by remember(isOpen) { mutableStateOf(initialCustomerPhone) }
    var selectedCustomerId by remember(isOpen) { mutableStateOf(initialCustomerId) }
    var notesInput by remember(isOpen) { mutableStateOf(initialNotes) }
    var discountInput by remember(isOpen, initialDiscountText) { mutableStateOf(initialDiscountText) }
    var manualAmountText by remember(isOpen, initialManualAmountText) { mutableStateOf(initialManualAmountText) }
    var customerDropdownExpanded by remember { mutableStateOf(false) }
    var showQrPaymentView by remember(isOpen) { mutableStateOf(false) }
    var inlineValidationError by remember(isOpen, cartItems) { mutableStateOf<String?>(null) }
    var isConfirmingQrPayment by remember(isOpen) { mutableStateOf(false) }
    var isSplitPaymentExpanded by remember(isOpen) { mutableStateOf(false) }
    var splitPaidNowText by remember(isOpen) { mutableStateOf("") }
    var splitPaidMode by remember(isOpen) { mutableStateOf("Cash") }
    var splitInlineError by remember(isOpen, cartItems, customerNameInput, splitPaidNowText) { mutableStateOf<String?>(null) }
    var qtyPickerProduct by remember(isOpen) { mutableStateOf<ProductItem?>(null) }
    var showScannerMenu by remember(isOpen) { mutableStateOf(false) }
    var showScannerTestDialog by remember(isOpen) { mutableStateOf(false) }
    var scanFeedbackMessage by remember(isOpen) { mutableStateOf<String?>(null) }
    var scanFeedbackIsError by remember(isOpen) { mutableStateOf(false) }
    var notFoundScannedBarcode by remember(isOpen) { mutableStateOf<String?>(null) }

    val isHardwareScannerConnected = rememberHardwareScannerConnected(overrideValue = hardwareScannerConnectedOverride)
    val hapticFeedback = LocalHapticFeedback.current
    val softwareKeyboardController = LocalSoftwareKeyboardController.current
    val rootScannerFocusRequester = remember { FocusRequester() }

    LaunchedEffect(isOpen, isHardwareScannerConnected) {
        if (isOpen && isHardwareScannerConnected) {
            runCatching { rootScannerFocusRequester.requestFocus() }
            softwareKeyboardController?.hide()
        }
    }

    LaunchedEffect(scanFeedbackMessage) {
        if (scanFeedbackMessage != null) {
            delay(3_500L)
            scanFeedbackMessage = null
        }
    }

    // Collapsible sections for clutter-free single-scroll billing
    var isCustomerCardExpanded by remember(isOpen) {
        mutableStateOf(
            initialCustomerName.isNotBlank() ||
                initialCustomerPhone.isNotBlank() ||
                products.isEmpty()
        )
    }
    var isManualAmountMode by remember(isOpen) {
        mutableStateOf(products.isEmpty() || initialManualAmountText.isNotBlank())
    }
    var isDiscountSectionExpanded by remember(isOpen) {
        mutableStateOf(
            initialDiscountText.isNotBlank() ||
                discountAmount > 0.0 ||
                isAutoCategoryDiscountApplied
        )
    }
    var isNotesSectionExpanded by remember(isOpen) {
        mutableStateOf(initialNotes.isNotBlank())
    }

    fun handleHardwareBarcodeScan(rawCode: String) {
        val cleanCode = HardwareBarcodeScanBuffer.normalizeBarcodeInput(rawCode)
        if (cleanCode.isBlank()) return
        val matched = onFindProductByBarcode?.invoke(cleanCode)
            ?: HardwareBarcodeScanBuffer.findMatchingProduct(products, cleanCode)
        if (matched != null) {
            val currentQty = cartItems[matched.id]?.quantity ?: 0.0
            if (matched.stock <= 0.0 || currentQty + 1.0 > matched.stock + 1e-6) {
                searchQuery = ""
                notFoundScannedBarcode = null
                scanFeedbackIsError = true
                scanFeedbackMessage = "${matched.localizedName(strings.code)} • સ્ટોક પૂરો થઈ ગયો છે"
                playBarcodeScanBeep(success = false)
                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
            } else {
                onAddToCart(matched, 1.0)
                searchQuery = ""
                isManualAmountMode = false
                notFoundScannedBarcode = null
                scanFeedbackIsError = false
                scanFeedbackMessage = "${matched.localizedName(strings.code)} • +1 ઉમેરાયું"
                playBarcodeScanBeep(success = true)
                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        } else {
            scanFeedbackMessage = null
            scanFeedbackIsError = true
            notFoundScannedBarcode = cleanCode
            playBarcodeScanBeep(success = false)
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val activeCustomers = remember(savedCustomers) { savedCustomers.filter { it.isActive } }
    val launchPhonePicker = rememberPhoneBookPickerLauncher(
        onContactPicked = { picked ->
            if (picked.name.isNotBlank()) customerNameInput = picked.name
            if (picked.phone.isNotBlank()) customerPhoneInput = picked.phone
            selectedCustomerId = null
            isCustomerCardExpanded = true
            onDraftFieldsChanged(customerNameInput, notesInput, customerPhoneInput, null)
        },
        onUnavailable = onPhoneBookUnavailable
    )

    val availableCategories = remember(products) {
        products.mapNotNull { it.category.trim().takeIf { cat -> cat.isNotBlank() } }.distinct()
    }

    val filteredProducts = remember(products, searchQuery, selectedCategoryFilter) {
        products.filter { product ->
            val matchesCategory = selectedCategoryFilter == null ||
                product.category.equals(selectedCategoryFilter, ignoreCase = true)
            val matchesSearch = searchQuery.isBlank() ||
                product.nameGu.contains(searchQuery, ignoreCase = true) ||
                product.nameEn.contains(searchQuery, ignoreCase = true) ||
                product.category.contains(searchQuery, ignoreCase = true) ||
                product.barcode.contains(searchQuery, ignoreCase = true) ||
                product.itemCode.contains(searchQuery, ignoreCase = true)
            matchesCategory && matchesSearch
        }
    }

    val cartTotal = cartItems.values.sumOf { it.totalCost }
    val manualAmount = manualAmountText.toDoubleOrNull() ?: 0.0
    val effectiveBillTotal = if (cartTotal > 0.0) cartTotal else manualAmount
    val effectiveDiscount = (discountInput.toDoubleOrNull() ?: discountAmount).coerceAtLeast(0.0)
    val billTaxBreakdown = remember(cartItems, manualAmount, effectiveDiscount, productTaxMap, storeTaxConfig, strings.code) {
        TaxCalculator.calculateCartTax(
            cartItems = cartItems.values,
            manualAmount = manualAmount,
            discountAmount = effectiveDiscount,
            productTaxMap = productTaxMap,
            storeTaxConfig = storeTaxConfig,
            localizedName = { it.localizedName(strings.code) }
        )
    }
    val netPayableTotal = if (effectiveBillTotal > 0.0) {
        billTaxBreakdown.finalPayableTotal
    } else {
        (effectiveBillTotal - effectiveDiscount).coerceAtLeast(0.0)
    }
    val hasValidBillAmount = effectiveBillTotal > 0.0 && netPayableTotal >= 0.0
    val cartDiscountSummary = remember(cartItems, categoryDiscountRules) {
        CategoryDiscountCatalog.calculateCartDiscount(cartItems.values, categoryDiscountRules)
    }
    val itemizedLines = remember(cartItems, strings.code, cartDiscountSummary) {
        BillItemsCodec.fromCartItems(
            cartItems = cartItems.values,
            localizedName = { it.localizedName(strings.code) },
            localizedUnit = { strings.localizedUnit(it) },
            discountDetails = if (!isDiscountManuallyOverridden) cartDiscountSummary.itemDetails else emptyMap()
        )
    }

    val blackTextFieldColors = appOutlinedTextFieldColors()

    if (showQrPaymentView) {
        BackHandler { showQrPaymentView = false }
    }

    SafeAppModalOverlay(
        onDismiss = {
            if (showQrPaymentView) {
                showQrPaymentView = false
            } else {
                onDismiss()
            }
        },
        isFullScreen = true,
        horizontalPadding = 0.dp,
        verticalPadding = 0.dp,
        scrimColor = Color(0xFFF8FAFC)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF8FAFC))
                .focusRequester(rootScannerFocusRequester)
                .focusable()
                .captureHardwareBarcodeScans(
                    enabled = !showQrPaymentView && !showScannerTestDialog && qtyPickerProduct == null,
                    onBarcodeScanned = { scannedCode -> handleHardwareBarcodeScan(scannedCode) }
                )
                .testTag(if (showQrPaymentView) "bill_qr_payment_modal" else "pos_sell_billing_modal")
        ) {
            if (showQrPaymentView) {
                val finalCustomer = customerNameInput.trim().ifBlank { strings.posWalkInCustomer }
                Surface(
                    color = Color.White,
                    modifier = Modifier.fillMaxSize()
                ) {
                    BillQrPaymentContent(
                        merchantUpiVpa = merchantUpiVpa,
                        merchantStoreName = merchantStoreName,
                        customerName = finalCustomer,
                        customerPhone = customerPhoneInput.trim(),
                        billAmount = netPayableTotal,
                        itemsCount = cartItems.size,
                        isConfirming = isConfirmingQrPayment,
                        onBackToEdit = { showQrPaymentView = false },
                        onDismissAll = onDismiss,
                        onConfirmPaidAndSave = {
                            if (!isConfirmingQrPayment) {
                                isConfirmingQrPayment = true
                                onCompleteSaleDirectly(
                                    finalCustomer,
                                    "UPI",
                                    notesInput.trim(),
                                    customerPhoneInput.trim(),
                                    selectedCustomerId,
                                    manualAmountText.toDoubleOrNull()
                                )
                            }
                        }
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    // 1. Pinned Full-Screen Top Bar
                    Surface(
                        color = Color.White,
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("sell_modal_close_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = strings.close,
                                        tint = BrandTealDark
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.posSellModalTitle,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 16.sp,
                                        color = BrandTealDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (cartItems.isNotEmpty()) {
                                            "${EnglishFormatters.format("%d", cartItems.size)} ${strings.itemsLabel} • ${EnglishFormatters.intAmount(netPayableTotal)}"
                                        } else {
                                            strings.posSellModalSub
                                        }.toEnglishDigits(),
                                        fontSize = 11.sp,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (isHardwareScannerConnected) {
                                    HardwareScannerReadyBadge(
                                        onClick = { showScannerTestDialog = true }
                                    )
                                }

                                // Hardware Scanner Menu ("Test Scanner")
                                Box {
                                    IconButton(
                                        onClick = { showScannerMenu = true },
                                        modifier = Modifier
                                            .size(44.dp)
                                            .testTag("sell_modal_scanner_menu_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.QrCodeScanner,
                                            contentDescription = "Hardware Barcode Scanner",
                                            tint = if (isHardwareScannerConnected) AccentGreenDark else BrandTealDark,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showScannerMenu,
                                        onDismissRequest = { showScannerMenu = false },
                                        containerColor = Color.White
                                    ) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "Test Scanner",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = TextPrimary
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.QrCodeScanner,
                                                    contentDescription = null,
                                                    tint = BrandTealPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            colors = appDropdownMenuItemColors(textColor = TextPrimary),
                                            modifier = Modifier.testTag("open_test_scanner_button"),
                                            onClick = {
                                                showScannerMenu = false
                                                showScannerTestDialog = true
                                            }
                                        )
                                    }
                                }

                                // Live Auto-Saved / Draft Status Pill
                                val (statusText, statusBg, statusBorder, statusTextColor) = when (draftSaveStatus) {
                                    "SAVING" -> Quadruple("Saving...", Color(0xFFFEF3C7), Color(0xFFFCD34D), WarningAmberDark)
                                    "SAVED" -> Quadruple("✓ Auto-Saved", Color(0xFFDCFCE7), Color(0xFF86EFAC), AccentGreenDark)
                                    "FAILED" -> Quadruple("Save Failed", Color(0xFFFEF2F2), Color(0xFFFCA5A5), AlertRedDark)
                                    else -> Quadruple(
                                        strings.pendingDraftAutoSavedBadge,
                                        Color(0xFFF0FDFA),
                                        CardBorderHighlightTeal,
                                        BrandTealDark
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = statusBg,
                                    border = BorderStroke(1.dp, statusBorder),
                                    modifier = Modifier.testTag("sell_modal_draft_status_pill")
                                ) {
                                    Text(
                                        text = statusText,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = statusTextColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }

                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = strings.close,
                                        tint = TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            // Hardware Scan Feedback Banner (+1 Added / Out of Stock)
                            val activeScanBanner = scanFeedbackMessage
                            if (activeScanBanner != null) {
                                Card(
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (scanFeedbackIsError) Color(0xFFFEF2F2) else Color(0xFFDCFCE7)
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (scanFeedbackIsError) Color(0xFFFCA5A5) else Color(0xFF86EFAC)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                                        .testTag("hardware_scan_feedback_banner")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (scanFeedbackIsError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = if (scanFeedbackIsError) AlertRedDark else AccentGreenDark,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = activeScanBanner.toEnglishDigits(),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (scanFeedbackIsError) AlertRedDark else AccentGreenDark,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { scanFeedbackMessage = null },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = strings.close,
                                                tint = TextSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Hardware Scan Not-Found Banner with quick "+ Add New Item with this Barcode" CTA
                            val missingCode = notFoundScannedBarcode
                            if (missingCode != null) {
                                Card(
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                                    border = BorderStroke(1.dp, Color(0xFFFCD34D)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                                        .testTag("hardware_scan_not_found_banner")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.QrCodeScanner,
                                                contentDescription = null,
                                                tint = WarningAmberDark,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Barcode not found: $missingCode".toEnglishDigits(),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = WarningAmberDark,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = { notFoundScannedBarcode = null },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = strings.close,
                                                    tint = TextSecondary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        if (onAddNewItemWithBarcode != null) {
                                            Button(
                                                onClick = {
                                                    val codeToAdd = missingCode
                                                    notFoundScannedBarcode = null
                                                    onAddNewItemWithBarcode(codeToAdd)
                                                },
                                                colors = appFilledButtonColors(containerColor = BrandTealPrimary),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 40.dp)
                                                    .testTag("hardware_scan_add_new_item_button")
                                            ) {
                                                Text(
                                                    text = "+ આ બારકોડથી નવી આઇટમ ઉમેરો",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color.White
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Pinned Draft Save Error Banner when FAILED
                            if (draftSaveStatus == "FAILED") {
                                Card(
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                                        .testTag("modal_draft_save_error_banner")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ErrorOutline,
                                            contentDescription = null,
                                            tint = AlertRedDark,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = draftSaveError?.takeIf { it.isNotBlank() } ?: strings.pendingDraftSaveFailed,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = AlertRedDark,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = onRetryDraftSave,
                                            colors = appFilledButtonColors(containerColor = AlertRedDark),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .heightIn(min = 36.dp)
                                                .testTag("modal_retry_draft_save_button")
                                        ) {
                                            Text(
                                                text = strings.pendingRetryBtn,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = Color(0xFFE2E8F0))
                        }
                    }

                    // 2. Single Unified Scrollable Body Sections (Zero Nested Scrolling)
                    val customerSection: @Composable () -> Unit = {
                            val activeCustomerDisplay = customerNameInput.trim().ifBlank { strings.posWalkInCustomer }
                            val activePhoneDisplay = customerPhoneInput.trim()

                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(
                                    1.dp,
                                    if (isCustomerCardExpanded) BrandTealPrimary else Color(0xFFE2E8F0)
                                ),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    // Compact 1-Line Customer Strip
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 50.dp)
                                            .clickable { isCustomerCardExpanded = !isCustomerCardExpanded }
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                            .testTag("sell_customer_strip_bar"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(BrandTealPrimary.copy(alpha = 0.14f))
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = null,
                                                tint = BrandTealDark,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = activeCustomerDisplay.toEnglishDigits(),
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (activePhoneDisplay.isNotBlank()) {
                                                Text(
                                                    text = activePhoneDisplay.toEnglishDigits(),
                                                    fontSize = 11.sp,
                                                    color = TextSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = Color(0xFFF0FDFA),
                                            border = BorderStroke(1.dp, CardBorderHighlightTeal),
                                            modifier = Modifier.testTag("sell_customer_toggle_pill")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            ) {
                                                Text(
                                                    text = if (isCustomerCardExpanded) "Hide" else "Change / + Customer",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = BrandTealDark
                                                )
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Icon(
                                                    imageVector = if (isCustomerCardExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                    contentDescription = null,
                                                    tint = BrandTealDark,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }

                                    // Expanded Customer Card
                                    if (isCustomerCardExpanded) {
                                        HorizontalDivider(color = Color(0xFFF1F5F9))
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (activeCustomers.isNotEmpty()) {
                                                ExposedDropdownMenuBox(
                                                    expanded = customerDropdownExpanded,
                                                    onExpandedChange = { customerDropdownExpanded = !customerDropdownExpanded },
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    val selectedLabel = activeCustomers.firstOrNull {
                                                        it.name.equals(customerNameInput.trim(), ignoreCase = true)
                                                    }?.let { c ->
                                                        if (c.phone.isNotBlank()) "${c.name} (${c.phone})" else c.name
                                                    } ?: strings.selectSavedCustomerHint
                                                    OutlinedTextField(
                                                        value = selectedLabel.toEnglishDigits(),
                                                        onValueChange = {},
                                                        readOnly = true,
                                                        label = { Text(strings.selectSavedCustomerHint, fontSize = 11.sp) },
                                                        trailingIcon = {
                                                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = customerDropdownExpanded)
                                                        },
                                                        colors = blackTextFieldColors,
                                                        singleLine = true,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                                            .testTag("sell_saved_customer_dropdown")
                                                    )
                                                    ExposedDropdownMenu(
                                                        expanded = customerDropdownExpanded,
                                                        onDismissRequest = { customerDropdownExpanded = false },
                                                        containerColor = Color.White
                                                    ) {
                                                        activeCustomers.forEach { customer ->
                                                            DropdownMenuItem(
                                                                text = {
                                                                    Text(
                                                                        text = if (customer.phone.isNotBlank()) {
                                                                            "${customer.name} • ${customer.phone}".toEnglishDigits()
                                                                        } else {
                                                                            customer.name.toEnglishDigits()
                                                                        },
                                                                        color = TextPrimary,
                                                                        fontSize = 12.sp
                                                                    )
                                                                },
                                                                colors = appDropdownMenuItemColors(textColor = TextPrimary),
                                                                onClick = {
                                                                    customerNameInput = customer.name
                                                                    customerPhoneInput = customer.phone
                                                                    selectedCustomerId = customer.id
                                                                    customerDropdownExpanded = false
                                                                    onDraftFieldsChanged(customer.name, notesInput, customer.phone, customer.id)
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                OutlinedTextField(
                                                    value = customerNameInput,
                                                    onValueChange = {
                                                        customerNameInput = it
                                                        selectedCustomerId = activeCustomers.firstOrNull { c ->
                                                            c.name.equals(it.trim(), ignoreCase = true)
                                                        }?.id
                                                        onDraftFieldsChanged(it, notesInput, customerPhoneInput, selectedCustomerId)
                                                    },
                                                    placeholder = { Text(strings.customerOrPartyName, fontSize = 12.sp) },
                                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = BrandTealPrimary) },
                                                    singleLine = true,
                                                    colors = blackTextFieldColors,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("bill_customer_name_input")
                                                )
                                                IconButton(
                                                    onClick = launchPhonePicker,
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(BrandTealPrimary.copy(alpha = 0.12f))
                                                        .testTag("sell_pick_phonebook_btn")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Contacts,
                                                        contentDescription = strings.pickFromPhoneBook,
                                                        tint = BrandTealDark,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            }

                                            OutlinedTextField(
                                                value = customerPhoneInput,
                                                onValueChange = {
                                                    val cleaned = it.toEnglishDigits().filter { c -> c.isDigit() }
                                                    if (cleaned.length <= 15) {
                                                        customerPhoneInput = cleaned
                                                        onDraftFieldsChanged(customerNameInput, notesInput, cleaned, selectedCustomerId)
                                                    }
                                                },
                                                placeholder = { Text(strings.mobileNumberLabel, fontSize = 12.sp) },
                                                leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = BrandTealPrimary) },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                                singleLine = true,
                                                colors = blackTextFieldColors,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("bill_customer_phone_input")
                                            )

                                            val quickPickParties = remember(activeCustomers, existingParties) {
                                                val savedNames = activeCustomers.map { it.name }
                                                (savedNames + existingParties.filter { p ->
                                                    savedNames.none { it.equals(p, ignoreCase = true) }
                                                }).take(8)
                                            }
                                            if (quickPickParties.isNotEmpty()) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    quickPickParties.forEach { party ->
                                                        val selected = customerNameInput.equals(party, ignoreCase = true)
                                                        val matchedCust = activeCustomers.firstOrNull { it.name.equals(party, ignoreCase = true) }
                                                        val matchedPhone = matchedCust?.phone.orEmpty()
                                                        Surface(
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = if (selected) BrandTealPrimary else Color(0xFFF1F5F9),
                                                            border = BorderStroke(1.dp, if (selected) BrandTealPrimary else Color(0xFFCBD5E1)),
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .clickable {
                                                                    customerNameInput = party
                                                                    selectedCustomerId = matchedCust?.id
                                                                    if (matchedPhone.isNotBlank()) customerPhoneInput = matchedPhone
                                                                    onDraftFieldsChanged(
                                                                        party,
                                                                        notesInput,
                                                                        if (matchedPhone.isNotBlank()) matchedPhone else customerPhoneInput,
                                                                        matchedCust?.id
                                                                    )
                                                                }
                                                        ) {
                                                            Text(
                                                                text = if (matchedPhone.isNotBlank()) {
                                                                    "$party • $matchedPhone".toEnglishDigits()
                                                                } else {
                                                                    party.toEnglishDigits()
                                                                },
                                                                fontSize = 10.5.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = if (selected) Color.White else Color(0xFF334155),
                                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                    }

                    val searchAndFiltersSection: @Composable () -> Unit = {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text(strings.posSearchItemsHint, fontSize = 13.sp) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Search,
                                            contentDescription = null,
                                            tint = BrandTealPrimary
                                        )
                                    },
                                    trailingIcon = if (searchQuery.isNotBlank()) {
                                        {
                                            IconButton(onClick = { searchQuery = "" }) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = strings.close,
                                                    tint = TextSecondary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    singleLine = true,
                                    colors = blackTextFieldColors,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("sell_modal_search_input")
                                )

                                // Horizontal Category Filter Chips + Direct/Custom Amount Mode Toggle
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Direct / Custom Amount Toggle Chip
                                    val directChipSelected = isManualAmountMode && cartItems.isEmpty()
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (directChipSelected) AccentGreenDark else Color.White,
                                        border = BorderStroke(
                                            1.dp,
                                            if (directChipSelected) AccentGreenDark else Color(0xFFCBD5E1)
                                        ),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { isManualAmountMode = !isManualAmountMode }
                                            .testTag("sell_direct_amount_toggle_chip")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CurrencyRupee,
                                                contentDescription = null,
                                                tint = if (directChipSelected) Color.White else AccentGreenDark,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = "Direct / Custom Amount",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (directChipSelected) Color.White else TextPrimary
                                            )
                                        }
                                    }

                                    if (products.isNotEmpty()) {
                                        // "All" Category Filter Chip
                                        val isAllSelected = selectedCategoryFilter == null
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (isAllSelected) BrandTealPrimary else Color.White,
                                            border = BorderStroke(
                                                1.dp,
                                                if (isAllSelected) BrandTealPrimary else Color(0xFFCBD5E1)
                                            ),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable { selectedCategoryFilter = null }
                                                .testTag("sell_category_chip_all")
                                        ) {
                                            Text(
                                                text = "All (${EnglishFormatters.format("%d", products.size)})",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isAllSelected) Color.White else TextPrimary,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                            )
                                        }

                                        availableCategories.forEach { cat ->
                                            val isSelected = selectedCategoryFilter.equals(cat, ignoreCase = true)
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = if (isSelected) BrandTealPrimary else Color.White,
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (isSelected) BrandTealPrimary else Color(0xFFCBD5E1)
                                                ),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .clickable {
                                                        selectedCategoryFilter = if (isSelected) null else cat
                                                    }
                                            ) {
                                                Text(
                                                    text = strings.localizedShopCategory(cat).toEnglishDigits(),
                                                    fontSize = 11.5.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                    color = if (isSelected) Color.White else TextPrimary,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                    }

                    val manualAmountSection: @Composable () -> Unit = {
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, CardBorderHighlightTeal),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = manualAmountText,
                                            onValueChange = { input ->
                                                manualAmountText = input.toEnglishDigits().filter { it.isDigit() || it == '.' }
                                            },
                                            label = { Text(strings.posManualAmountLabel) },
                                            placeholder = { Text("450") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            colors = blackTextFieldColors,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("bill_manual_amount_input")
                                        )
                                    }
                                }
                    }

                    val productHeaderSection: @Composable () -> Unit = {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${strings.invTitle} (${EnglishFormatters.format("%d", filteredProducts.size)})",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = BrandTealDark
                                    )
                                    if (cartItems.isNotEmpty()) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = Color(0xFFDCFCE7),
                                            border = BorderStroke(1.dp, Color(0xFF86EFAC))
                                        ) {
                                            Text(
                                                text = "${EnglishFormatters.format("%d", cartItems.size)} in Bill • ${EnglishFormatters.intAmount(cartTotal)}".toEnglishDigits(),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = AccentGreenDark,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                    }

                    val productCardSection: @Composable (ProductItem) -> Unit = { product ->
                            val inCart = cartItems[product.id]
                            val qty = inCart?.quantity ?: 0.0
                            val isActiveInCart = inCart != null && qty > 0.0
                            val activeUnit = inCart?.effectiveUnit ?: product.unit
                            val unitDisplay = strings.localizedUnit(activeUnit)
                            val catRule = CategoryDiscountCatalog.resolveRule(product.category, categoryDiscountRules)
                            val canAddMore = product.stock > 0.0 && qty + 1e-6 < product.stock

                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isActiveInCart) Color(0xFFF0FDFA) else Color.White
                                ),
                                border = BorderStroke(
                                    width = if (isActiveInCart) 1.5.dp else 1.dp,
                                    color = if (isActiveInCart) BrandTealPrimary else Color(0xFFE2E8F0)
                                ),
                                elevation = CardDefaults.cardElevation(defaultElevation = if (isActiveInCart) 2.dp else 0.5.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 11.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Left Column: Bold Name (2 lines), Rate & Decimal Stock, Category Discount Badge
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = product.localizedName(strings.code).toEnglishDigits(),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            lineHeight = 18.sp,
                                            color = BrandTealDark,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "${EnglishFormatters.intAmount(product.sellPrice)} / $unitDisplay".toEnglishDigits(),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "• ${strings.invStockLabel}: ${BillItemsCodec.formatQuantity(product.stock)} ${strings.localizedUnit(product.unit)}".toEnglishDigits(),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (product.stock <= product.minStockAlert) AlertRedDark else TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (catRule.isDiscountEnabled && catRule.discountPercent > 0.0) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color(0xFFDCFCE7)
                                                ) {
                                                    Text(
                                                        text = "🏷️ ${strings.localizedShopCategory(product.category)} • ${BillItemsCodec.formatNumber(catRule.discountPercent)}% Off".toEnglishDigits(),
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = AccentGreenDark,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            if (isActiveInCart && inCart != null) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color(0xFFCCFBF1)
                                                ) {
                                                    Text(
                                                        text = "= ₹${BillItemsCodec.formatNumber(inCart.totalCost)}".toEnglishDigits(),
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = BrandTealDark,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    // Right Side: `-`, clickable `Qty / વજન` badge, `+`
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (isActiveInCart) {
                                            IconButton(
                                                onClick = { onAddToCart(product, -1.0) },
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFFE2E8F0))
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Remove,
                                                    contentDescription = strings.delete,
                                                    tint = TextPrimary,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }

                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = Color(0xFFDCFCE7),
                                                border = BorderStroke(1.2.dp, AccentGreenDark.copy(alpha = 0.45f)),
                                                modifier = Modifier
                                                    .heightIn(min = 36.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { qtyPickerProduct = product }
                                                    .testTag("cart_qty_badge_${product.id}")
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                                ) {
                                                    Text(
                                                        text = BillItemsCodec.formatQuantityWithSubUnit(qty, activeUnit).toEnglishDigits(),
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 12.sp,
                                                        color = AccentGreenDark,
                                                        textAlign = TextAlign.Center,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        } else {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = Color(0xFFF0FDFA),
                                                border = BorderStroke(1.dp, CardBorderHighlightTeal),
                                                modifier = Modifier
                                                    .heightIn(min = 36.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable(enabled = product.stock > 0.0) { qtyPickerProduct = product }
                                                    .testTag("cart_qty_picker_chip_${product.id}")
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                                ) {
                                                    Text(
                                                        text = "Qty / વજન",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp,
                                                        color = if (product.stock > 0.0) BrandTealDark else Color(0xFF94A3B8),
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        }

                                        IconButton(
                                            onClick = { onAddToCart(product, 1.0) },
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(if (canAddMore) AccentGreenSell else Color(0xFF94A3B8))
                                                .testTag("cart_add_btn_${product.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = strings.add,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                    }

                    val itemizedReceiptSection: @Composable () -> Unit = {
                                ItemizedBreakdownTable(
                                    items = itemizedLines,
                                    subtotalAmount = cartTotal,
                                    discountAmount = effectiveDiscount,
                                    finalTotalAmount = netPayableTotal,
                                    isPurchaseDefault = false,
                                    compact = true,
                                    modifier = Modifier.testTag("sell_modal_itemized_table")
                                )
                    }

                    val billingOptionChipsSection: @Composable () -> Unit = {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val hasDiscount = effectiveDiscount > 0.0 || cartDiscountSummary.totalAutoDiscount > 0.0
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isDiscountSectionExpanded || hasDiscount) Color(0xFFDCFCE7) else Color.White,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isDiscountSectionExpanded || hasDiscount) AccentGreenDark else Color(0xFFCBD5E1)
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { isDiscountSectionExpanded = !isDiscountSectionExpanded }
                                        .testTag("sell_toggle_discount_chip")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LocalOffer,
                                            contentDescription = null,
                                            tint = AccentGreenDark,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = if (effectiveDiscount > 0.0) {
                                                "Discount (-₹${BillItemsCodec.formatNumber(effectiveDiscount)})"
                                            } else {
                                                "Discount"
                                            }.toEnglishDigits(),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AccentGreenDark
                                        )
                                    }
                                }

                                val hasNotes = notesInput.isNotBlank()
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isNotesSectionExpanded || hasNotes) Color(0xFFE0F2FE) else Color.White,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isNotesSectionExpanded || hasNotes) AccentBlueBuy else Color(0xFFCBD5E1)
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { isNotesSectionExpanded = !isNotesSectionExpanded }
                                        .testTag("sell_toggle_note_chip")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Notes,
                                            contentDescription = null,
                                            tint = AccentBlueBuy,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = if (hasNotes) "Note Added ✓" else "Add Note",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AccentBlueBuy
                                        )
                                    }
                                }

                                if (netPayableTotal > 0.0) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (isSplitPaymentExpanded) Color(0xFFFEF3C7) else Color.White,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSplitPaymentExpanded) WarningAmberDark else Color(0xFFCBD5E1)
                                        ),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable {
                                                val next = !isSplitPaymentExpanded
                                                isSplitPaymentExpanded = next
                                                splitInlineError = null
                                                if (next && customerNameInput.isBlank()) {
                                                    isCustomerCardExpanded = true
                                                }
                                            }
                                            .testTag("sell_toggle_split_chip")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Book,
                                                contentDescription = null,
                                                tint = WarningAmberDark,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = "Split Payment",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = WarningAmberDark
                                            )
                                        }
                                    }
                                }
                            }
                    }

                    val discountSection: @Composable () -> Unit = {
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = strings.manageCategoryDiscounts,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = BrandTealDark,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color(0xFFF0FDF4),
                                                border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onOpenCategoryDiscountSettings() }
                                                    .testTag("open_category_discount_settings_btn")
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Tune,
                                                        contentDescription = strings.manageCategoryDiscounts,
                                                        tint = AccentGreenDark,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = strings.categoryDiscountTitle,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = AccentGreenDark,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }

                                        if (cartDiscountSummary.totalAutoDiscount > 0.0) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (!isDiscountManuallyOverridden || isAutoCategoryDiscountApplied) {
                                                    Color(0xFFDCFCE7)
                                                } else {
                                                    Color(0xFFFEF3C7)
                                                },
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (!isDiscountManuallyOverridden || isAutoCategoryDiscountApplied) {
                                                        Color(0xFF86EFAC)
                                                    } else {
                                                        Color(0xFFFCD34D)
                                                    }
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onApplyAutoCategoryDiscount() }
                                                    .testTag("auto_category_discount_banner")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.LocalOffer,
                                                            contentDescription = null,
                                                            tint = AccentGreenDark,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text(
                                                            text = if (!isDiscountManuallyOverridden || isAutoCategoryDiscountApplied) {
                                                                "${strings.autoCategoryDiscountApplied}: ${cartDiscountSummary.appliedCategoryLabels.joinToString(", ")}"
                                                            } else {
                                                                strings.applyAutoDiscountBtn
                                                            }.toEnglishDigits(),
                                                            fontSize = 10.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = AccentGreenDark,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "-₹${BillItemsCodec.formatNumber(cartDiscountSummary.totalAutoDiscount)}".toEnglishDigits(),
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = AccentGreenDark,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        }

                                        if (isDiscountSectionExpanded) {
                                            OutlinedTextField(
                                                value = discountInput.toEnglishDigits(),
                                                onValueChange = { input ->
                                                    val cleaned = input.toEnglishDigits().filter { it.isDigit() || it == '.' }
                                                    discountInput = cleaned
                                                    onDiscountChanged(cleaned)
                                                },
                                                label = { Text(strings.posDiscountLabel, fontSize = 12.sp) },
                                                placeholder = { Text("0") },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                colors = blackTextFieldColors,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("bill_discount_input")
                                            )
                                        }
                                    }
                                }
                    }

                    val notesSection: @Composable () -> Unit = {
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedTextField(
                                        value = notesInput,
                                        onValueChange = {
                                            notesInput = it
                                            onDraftFieldsChanged(customerNameInput, it, customerPhoneInput, selectedCustomerId)
                                        },
                                        placeholder = { Text(strings.notesOptional, fontSize = 12.sp) },
                                        singleLine = true,
                                        colors = blackTextFieldColors,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp)
                                            .testTag("bill_notes_input")
                                    )
                                }
                    }

                    val splitPaymentSection: @Composable () -> Unit = {
                                val parsedPaidNow = splitPaidNowText.toDoubleOrNull() ?: 0.0
                                val remainingUdharPreview = (netPayableTotal - parsedPaidNow).coerceAtLeast(0.0)
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSplitPaymentExpanded) Color(0xFFFFFBEB) else Color.White
                                    ),
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (isSplitPaymentExpanded) WarningAmber else Color(0xFFE2E8F0)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("split_payment_section_card")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .clickable {
                                                    val next = !isSplitPaymentExpanded
                                                    isSplitPaymentExpanded = next
                                                    splitInlineError = null
                                                    if (next && customerNameInput.isBlank()) {
                                                        isCustomerCardExpanded = true
                                                    }
                                                }
                                                .testTag("split_payment_toggle_row"),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = strings.splitPaymentToggleTitle,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isSplitPaymentExpanded) WarningAmberDark else TextPrimary
                                                )
                                                Text(
                                                    text = strings.splitPaymentToggleSub,
                                                    fontSize = 11.sp,
                                                    lineHeight = 14.sp,
                                                    color = TextSecondary
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Switch(
                                                checked = isSplitPaymentExpanded,
                                                onCheckedChange = { checked ->
                                                    isSplitPaymentExpanded = checked
                                                    splitInlineError = null
                                                    if (checked && customerNameInput.isBlank()) {
                                                        isCustomerCardExpanded = true
                                                    }
                                                },
                                                colors = SwitchDefaults.colors(
                                                    checkedThumbColor = Color.White,
                                                    checkedTrackColor = WarningAmberDark
                                                ),
                                                modifier = Modifier.testTag("split_payment_toggle_switch")
                                            )
                                        }

                                        if (isSplitPaymentExpanded) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            OutlinedTextField(
                                                value = splitPaidNowText,
                                                onValueChange = { raw ->
                                                    val cleaned = raw.filter { it.isDigit() || it == '.' }
                                                    if (cleaned.count { it == '.' } <= 1) {
                                                        splitPaidNowText = cleaned
                                                        splitInlineError = null
                                                    }
                                                },
                                                label = { Text(strings.splitPaidNowLabel, fontSize = 12.sp) },
                                                placeholder = { Text("0", fontSize = 12.sp) },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(
                                                    keyboardType = KeyboardType.Decimal,
                                                    imeAction = ImeAction.Done
                                                ),
                                                colors = blackTextFieldColors,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("split_paid_now_input")
                                            )

                                            Spacer(modifier = Modifier.height(8.dp))

                                            Text(
                                                text = strings.splitPaidModeLabel,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = TextSecondary
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                listOf("Cash" to "${strings.modeCash} 💵", "UPI" to "${strings.modeUpi} 📱").forEach { (modeKey, modeLabel) ->
                                                    val selected = splitPaidMode == modeKey
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = if (selected) AccentGreenDark else Color.White,
                                                        border = BorderStroke(
                                                            1.dp,
                                                            if (selected) AccentGreenDark else Color(0xFFCBD5E1)
                                                        ),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 48.dp)
                                                            .clickable {
                                                                splitPaidMode = modeKey
                                                                splitInlineError = null
                                                            }
                                                            .testTag("split_mode_$modeKey")
                                                    ) {
                                                        Box(
                                                            contentAlignment = Alignment.Center,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(horizontal = 8.dp, vertical = 10.dp)
                                                        ) {
                                                            Text(
                                                                text = modeLabel,
                                                                fontSize = 12.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = if (selected) Color.White else TextPrimary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(8.dp))

                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = Color(0xFFFEF2F2),
                                                border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .semantics(mergeDescendants = true) {}
                                                    .testTag("split_remaining_udhar_badge")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "${strings.splitRemainingUdharLabel}:",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = AlertRedDark
                                                    )
                                                    Text(
                                                        text = EnglishFormatters.intAmount(remainingUdharPreview).toEnglishDigits(),
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = AlertRedDark
                                                    )
                                                }
                                            }

                                            if (!splitInlineError.isNullOrBlank()) {
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = splitInlineError!!,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = AlertRedDark,
                                                    modifier = Modifier.testTag("split_inline_error_text")
                                                )
                                            }

                                            Spacer(modifier = Modifier.height(10.dp))

                                            Button(
                                                onClick = {
                                                    val productsById = products.associateBy { it.id }
                                                    val deficient = cartItems.values.firstOrNull { item ->
                                                        val available = productsById[item.product.id]?.stock ?: item.product.stock
                                                        available <= 0.0 || item.quantity > available + 1e-6
                                                    }
                                                    val cleanCust = customerNameInput.trim()
                                                    val paidNowVal = splitPaidNowText.toDoubleOrNull()
                                                    when {
                                                        deficient != null -> {
                                                            val available = productsById[deficient.product.id]?.stock ?: deficient.product.stock
                                                            splitInlineError = "⚠️ ${strings.msgInsufficientStock}: ${deficient.product.localizedName(strings.code)} (${strings.invStockLabel}: ${BillItemsCodec.formatQuantity(available)})".toEnglishDigits()
                                                        }
                                                        cleanCust.isBlank() || PosRepository.isGenericWalkInCustomerName(cleanCust) -> {
                                                            isCustomerCardExpanded = true
                                                            splitInlineError = "⚠️ ${strings.splitErrCustomerRequired}"
                                                        }
                                                        paidNowVal == null || paidNowVal <= 0.0 || paidNowVal >= netPayableTotal -> {
                                                            splitInlineError = "⚠️ ${strings.splitErrAmountInvalid}"
                                                        }
                                                        else -> {
                                                            splitInlineError = null
                                                            onCompleteSplitSale(
                                                                cleanCust,
                                                                paidNowVal,
                                                                splitPaidMode,
                                                                notesInput.trim(),
                                                                customerPhoneInput.trim(),
                                                                selectedCustomerId,
                                                                manualAmountText.toDoubleOrNull()
                                                            )
                                                        }
                                                    }
                                                },
                                                colors = appFilledButtonColors(containerColor = WarningAmberDark),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .testTag("save_split_bill_button")
                                            ) {
                                                Text(
                                                    text = "${strings.splitSaveBtnPrefix} (${EnglishFormatters.intAmount(parsedPaidNow.coerceIn(0.0, netPayableTotal))} + ${EnglishFormatters.intAmount(remainingUdharPreview)})".toEnglishDigits(),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 12.5.sp,
                                                    lineHeight = 16.sp,
                                                    color = Color.White,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                    }

                    val gstSummarySection: @Composable () -> Unit = {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFE0F2FE),
                                    border = BorderStroke(1.dp, Color(0xFF93C5FD)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("sell_modal_gst_summary")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val gstTypeText = if (billTaxBreakdown.isInterState) {
                                            "IGST: ₹${BillItemsCodec.formatNumber(billTaxBreakdown.igstAmount)}"
                                        } else {
                                            "CGST ₹${BillItemsCodec.formatNumber(billTaxBreakdown.cgstAmount)} + SGST ₹${BillItemsCodec.formatNumber(billTaxBreakdown.sgstAmount)}"
                                        }
                                        Text(
                                            text = "Taxable ₹${BillItemsCodec.formatNumber(billTaxBreakdown.taxableAmount)} • $gstTypeText".toEnglishDigits(),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0369A1),
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (billTaxBreakdown.extraTaxToAddToBill > 0.0) {
                                            Text(
                                                text = "+₹${BillItemsCodec.formatNumber(billTaxBreakdown.extraTaxToAddToBill)} GST".toEnglishDigits(),
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = BrandTealDark
                                            )
                                        } else {
                                            Text(
                                                text = strings.addItemTaxIncluded,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = AccentGreenDark
                                            )
                                        }
                                    }
                                }
                    }

                    if (products.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("pos_sell_unified_list"),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            customerSection()
                            if (cartItems.isEmpty()) {
                                manualAmountSection()
                            }
                            billingOptionChipsSection()
                            if (isDiscountSectionExpanded || cartDiscountSummary.totalAutoDiscount > 0.0) {
                                discountSection()
                            }
                            if (isNotesSectionExpanded) {
                                notesSection()
                            }
                            if (netPayableTotal > 0.0) {
                                splitPaymentSection()
                            }
                            if (billTaxBreakdown.totalGstAmount > 0.0) {
                                gstSummarySection()
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("pos_sell_unified_list"),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item(key = "customer_section") { customerSection() }
                            item(key = "search_and_filters") { searchAndFiltersSection() }
                            if (cartItems.isEmpty() && isManualAmountMode) {
                                item(key = "manual_amount_card") { manualAmountSection() }
                            }
                            item(key = "products_section_header") { productHeaderSection() }
                            items(filteredProducts, key = { it.id }) { product ->
                                productCardSection(product)
                            }
                            if (itemizedLines.isNotEmpty()) {
                                item(key = "itemized_receipt_table") { itemizedReceiptSection() }
                            }
                            item(key = "billing_option_chips") { billingOptionChipsSection() }
                            if (isDiscountSectionExpanded || cartDiscountSummary.totalAutoDiscount > 0.0) {
                                item(key = "discount_section_card") { discountSection() }
                            }
                            if (isNotesSectionExpanded) {
                                item(key = "notes_section_card") { notesSection() }
                            }
                            if (netPayableTotal > 0.0) {
                                item(key = "split_payment_section") { splitPaymentSection() }
                            }
                            if (billTaxBreakdown.totalGstAmount > 0.0) {
                                item(key = "gst_summary_card") { gstSummarySection() }
                            }
                            item(key = "bottom_spacer") {
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                        }
                    }

                    // 3. Pinned Bottom Checkout Bar
                    HorizontalDivider(color = Color(0xFFE2E8F0))
                    Surface(
                        shadowElevation = 10.dp,
                        color = Color.White,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ShoppingCart,
                                        contentDescription = null,
                                        tint = AccentGreenDark,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (cartItems.isNotEmpty()) {
                                            "${strings.posTotalBillPayable} (${EnglishFormatters.format("%d", cartItems.size)}):"
                                        } else {
                                            "${strings.posTotalBillPayable}:"
                                        },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = EnglishFormatters.intAmount(netPayableTotal).toEnglishDigits(),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Black,
                                    color = AccentGreenDark,
                                    textAlign = TextAlign.End,
                                    softWrap = false,
                                    maxLines = 1
                                )
                            }

                            inlineValidationError?.let { msg ->
                                Text(
                                    text = msg,
                                    color = AlertRedDark,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            // Primary CTA: Dynamic UPI QR
                            Button(
                                onClick = {
                                    val productsById = products.associateBy { it.id }
                                    val deficient = cartItems.values.firstOrNull { item ->
                                        val available = productsById[item.product.id]?.stock ?: item.product.stock
                                        available <= 0.0 || item.quantity > available + 1e-6
                                    }
                                    if (deficient != null) {
                                        val available = productsById[deficient.product.id]?.stock ?: deficient.product.stock
                                        inlineValidationError = "⚠️ ${strings.msgInsufficientStock}: ${deficient.product.localizedName(strings.code)} (${strings.invStockLabel}: ${BillItemsCodec.formatQuantity(available)})".toEnglishDigits()
                                    } else if (netPayableTotal <= 0.0) {
                                        inlineValidationError = "⚠️ ${strings.msgUdharAmountInvalid}"
                                    } else {
                                        inlineValidationError = null
                                        showQrPaymentView = true
                                    }
                                },
                                enabled = effectiveBillTotal > 0.0 && netPayableTotal > 0.0,
                                colors = appFilledButtonColors(containerColor = BrandTealPrimary),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("bill_qr_payment_button")
                            ) {
                                Icon(imageVector = Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${strings.posBillQrPayBtn} (${EnglishFormatters.intAmount(netPayableTotal)})".toEnglishDigits(),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.5.sp,
                                    lineHeight = 16.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // 2-Column Cash Paid & Udhar Shortcuts
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val finalCustomer = customerNameInput.trim().ifBlank { strings.posWalkInCustomer }
                                        onCompleteSaleDirectly(
                                            finalCustomer,
                                            "Cash",
                                            notesInput.trim(),
                                            customerPhoneInput.trim(),
                                            selectedCustomerId,
                                            manualAmountText.toDoubleOrNull()
                                        )
                                    },
                                    enabled = hasValidBillAmount,
                                    colors = appFilledButtonColors(containerColor = AccentGreenDark),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .heightIn(min = 48.dp)
                                        .testTag("cash_bill_button")
                                ) {
                                    Text(
                                        text = "${strings.posDirectCashBtn} 💵",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Button(
                                    onClick = {
                                        val trimmedCust = customerNameInput.trim()
                                        if (trimmedCust.isBlank()) {
                                            isCustomerCardExpanded = true
                                        }
                                        onProceedUdhar(
                                            trimmedCust,
                                            manualAmountText.toDoubleOrNull(),
                                            notesInput.trim(),
                                            customerPhoneInput.trim(),
                                            selectedCustomerId
                                        )
                                    },
                                    enabled = hasValidBillAmount,
                                    colors = appFilledButtonColors(containerColor = AccentBlueBuy),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .heightIn(min = 48.dp)
                                        .testTag("bill_udhar_shortcut_button")
                                ) {
                                    Icon(imageVector = Icons.Default.Book, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "${strings.posMarkUdharBtn} 📒",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            TopNotificationPopup(
                message = notificationMessage,
                onDismiss = onDismissNotification,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(100f)
                    .padding(top = 6.dp, start = 8.dp, end = 8.dp)
                    .testTag("sell_modal_notification_popup")
            )
        }
    }

    qtyPickerProduct?.let { targetProduct ->
        val existingCart = cartItems[targetProduct.id]
        val activeUnit = existingCart?.effectiveUnit ?: targetProduct.unit
        BillingQuantityPickerSheet(
            product = targetProduct,
            activeUnit = activeUnit,
            currentBaseQuantity = existingCart?.quantity ?: 0.0,
            onConfirm = { exactBaseQty, chosenUnit ->
                if (chosenUnit.equals(activeUnit, ignoreCase = true) && onSetCartItemQuantity != null) {
                    onSetCartItemQuantity(targetProduct, exactBaseQty)
                } else {
                    val (dispQty, dispUnit) = BillingUnitCatalog.buildDisplayForBaseQuantity(exactBaseQty, chosenUnit)
                    onUpdateCartItemUnitAndQuantity(
                        targetProduct,
                        chosenUnit,
                        exactBaseQty,
                        dispQty,
                        dispUnit
                    )
                }
            },
            onDismiss = { qtyPickerProduct = null }
        )
    }

    if (showScannerTestDialog) {
        HardwareScannerTestDialog(
            isHardwareScannerConnected = isHardwareScannerConnected,
            onDismiss = { showScannerTestDialog = false }
        )
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

@Composable
private fun BillQrPaymentContent(
    merchantUpiVpa: String,
    merchantStoreName: String,
    customerName: String,
    customerPhone: String,
    billAmount: Double,
    itemsCount: Int,
    isConfirming: Boolean,
    onBackToEdit: () -> Unit,
    onDismissAll: () -> Unit,
    onConfirmPaidAndSave: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    var timeLeftSeconds by remember { mutableIntStateOf(300) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            timeLeftSeconds = if (timeLeftSeconds > 0) timeLeftSeconds - 1 else 300
        }
    }

    val minutes = timeLeftSeconds / 60
    val seconds = timeLeftSeconds % 60
    val timerString = EnglishFormatters.format("%02d:%02d", minutes, seconds)
    val safeVpa = merchantUpiVpa.ifBlank { "merchant@upi" }
    val safeStore = merchantStoreName.ifBlank { strings.appName }
    val upiUri = remember(safeVpa, safeStore, billAmount) {
        QrCodeGenerator.buildUpiUri(
            merchantVpa = safeVpa,
            shopName = safeStore,
            amount = billAmount
        )
    }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(upiUri) {
        withContext(Dispatchers.Default) {
            val bmp = QrCodeGenerator.generateQrBitmap(upiUri, 600, 600)
            withContext(Dispatchers.Main) {
                qrBitmap = bmp
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned Header with Back to Bill & Timer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onBackToEdit,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF1F5F9))
                    .testTag("bill_qr_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = strings.back,
                    tint = BrandTealDark
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = strings.appName,
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        color = BrandTealDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = strings.qrVerifiedMerchant,
                        tint = AccentGreenSell,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = strings.qrVerifiedMerchant,
                    fontSize = 10.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = WarningAmber.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.HourglassBottom,
                        contentDescription = null,
                        tint = WarningAmberDark,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = timerString,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = WarningAmberDark
                    )
                }
            }
            IconButton(onClick = onDismissAll, modifier = Modifier.size(36.dp)) {
                Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
            }
        }
        HorizontalDivider(color = Color(0xFFE2E8F0))

        // Scrollable QR Middle Section
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

        // Payable Amount & Customer Strip
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFFF0FDF4),
            border = BorderStroke(1.5.dp, Color(0xFF86EFAC)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (itemsCount > 0) "${strings.posTotalBillPayable} ($itemsCount ${strings.itemsLabel})" else strings.posTotalBillPayable,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF334155)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = EnglishFormatters.decimalAmount(billAmount),
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Black,
                    color = AccentGreenDark,
                    modifier = Modifier.testTag("bill_qr_amount_text")
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (customerPhone.isNotBlank()) "$customerName • $customerPhone".toEnglishDigits() else customerName.toEnglishDigits(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = BrandTealDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Scannable Dynamic UPI QR Bitmap
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(224.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White)
                .border(1.5.dp, Color(0xFF0F172A), RoundedCornerShape(16.dp))
                .padding(12.dp)
                .testTag("bill_qr_code_box")
        ) {
            val bmp = qrBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = strings.qrVerifiedMerchant,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                CircularProgressIndicator(color = BrandTealPrimary, modifier = Modifier.size(32.dp))
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = strings.qrScanPrompt,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF334155),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Merchant UPI VPA & Copy Button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFFF1F5F9))
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = strings.qrVerifiedMerchant, fontSize = 9.5.sp, color = TextSecondary)
                Text(
                    text = safeVpa.toEnglishDigits(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = BrandTealDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("vpa", safeVpa))
                    Toast.makeText(context, strings.copied, Toast.LENGTH_SHORT).show()
                },
                colors = appFilledButtonColors(BrandTealPrimary),
                shape = RoundedCornerShape(8.dp),
                contentPadding = ResponsiveButtonContentPadding,
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .testTag("bill_qr_copy_vpa_button")
            ) {
                Icon(imageVector = Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = strings.qrCopyUpi,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Quick Launch UPI App Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("GPay", "PhonePe", "Paytm", "BHIM").forEach { appLabel ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val upiIntent = Intent(Intent.ACTION_VIEW, Uri.parse(upiUri))
                            context.safeStartActivity(
                                intent = upiIntent,
                                fallbackChooserTitle = appLabel,
                                onUnavailable = {
                                    Toast.makeText(context, upiUri, Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                ) {
                    Text(
                        text = appLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrandTealDark,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 7.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        } // End Scrollable QR Middle Section

        // Pinned QR Confirmation Footer
        HorizontalDivider(color = Color(0xFFE2E8F0))
        Surface(
            shadowElevation = 6.dp,
            color = Color.White,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Confirm Payment & Create + Save Bill Button
                Button(
                    onClick = onConfirmPaidAndSave,
                    enabled = !isConfirming,
                    colors = appFilledButtonColors(AccentGreenDark),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("bill_qr_confirm_payment_button")
                ) {
                    Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.posQrConfirmSaveBillBtn,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onBackToEdit,
                    colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = ResponsiveButtonContentPadding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                ) {
                    Text(
                        text = "← ${strings.posEditBillBackBtn}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

