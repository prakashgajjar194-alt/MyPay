package com.MyPay.pos.ui.components

import android.app.DatePickerDialog
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.MyPay.pos.data.model.GlobalShopItemCategory
import com.MyPay.pos.data.model.GstTaxCatalog
import com.MyPay.pos.data.model.ShopCategoryCatalog
import com.MyPay.pos.data.model.ShopCategoryOption
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.scanner.HardwareBarcodeScanBuffer
import com.MyPay.pos.ui.scanner.captureHardwareBarcodeScans
import com.MyPay.pos.ui.scanner.playBarcodeScanBeep
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appDropdownMenuItemColors
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val DialogRoyalBlue = Color(0xFF0A4DA2)
private val DialogCanvasBg = Color(0xFFF3F6FA)

data class RichAddItemResult(
    val nameGu: String,
    val nameEn: String,
    val category: String,
    val sellPrice: Double,
    val costPrice: Double,
    val primaryUnit: String,
    val secondaryUnit: String,
    val conversionRate: Double,
    val taxIncluded: Boolean,
    val openingStock: Double,
    val lowStockAlert: Double,
    val openingStockDateMillis: Long,
    val hsnCode: String,
    val gstPercent: Double,
    val photoUri: String,
    val alsoAddToInventory: Boolean,
    val barcode: String = "",
    val brandName: String = ""
)

@Composable
fun AddGstSlabDialog(
    selectedRate: Double,
    onConfirm: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    var currentRate by remember(selectedRate) { mutableDoubleStateOf(selectedRate) }
    var hasUserPicked by remember { mutableStateOf(selectedRate > 0.0) }

    SafeAppModalOverlay(
        onDismiss = onDismiss,
        isFullScreen = true,
        scrimColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .testTag("add_gst_slab_dialog")
        ) {
            // Pinned Dark Blue Top Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DialogRoyalBlue)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.back,
                            tint = Color.White
                        )
                    }
                    Text(
                        text = strings.addItemTitle,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = strings.close,
                        tint = DialogRoyalBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Title Section
            Text(
                text = strings.addGstTitle,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
            )
            HorizontalDivider(color = Color(0xFFE5E7EB))

            // Scrollable Slab Radio Rows
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp)
            ) {
                GstTaxCatalog.slabs.forEach { slab ->
                    val isSelected = kotlin.math.abs(currentRate - slab.ratePercent) < 0.001
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                currentRate = slab.ratePercent
                                hasUserPicked = true
                            }
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                            .testTag("gst_slab_option_${slab.ratePercent}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = slab.title.toEnglishDigits(),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = slab.breakdownText.toEnglishDigits(),
                                fontSize = 13.sp,
                                color = TextSecondary
                            )
                        }
                        RadioButton(
                            selected = isSelected,
                            onClick = {
                                currentRate = slab.ratePercent
                                hasUserPicked = true
                            },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = DialogRoyalBlue,
                                unselectedColor = Color(0xFFCBD5E1)
                            )
                        )
                    }
                    HorizontalDivider(color = Color(0xFFF1F5F9))
                }
            }

            // Pinned Bottom CONFIRM Bar (100% above gesture bar, 3-button nav bar, and keyboard)
            Surface(
                shadowElevation = 8.dp,
                color = Color.White,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Button(
                        onClick = { onConfirm(currentRate) },
                        colors = appFilledButtonColors(
                            containerColor = if (hasUserPicked || currentRate >= 0.0) DialogRoyalBlue else Color(0xFFD1D5DB),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("confirm_gst_slab_button")
                    ) {
                        Text(
                            text = strings.addGstConfirmBtn,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            letterSpacing = 0.6.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RichAddItemDialog(
    title: String? = null,
    registeredShopCategory: String = "",
    categories: List<String> = ShopCategoryCatalog.defaultItemCategoriesForShopType(registeredShopCategory),
    globalItemCategories: List<GlobalShopItemCategory> = emptyList(),
    globalShopTypes: List<ShopCategoryOption> = emptyList(),
    initialNameGu: String = "",
    initialCategory: String = ShopCategoryCatalog.resolveItemCategoryForShopType(
        categories.firstOrNull().orEmpty(),
        registeredShopCategory,
        globalItemCategories
    ),
    initialSellPrice: String = "",
    initialCostPrice: String = "",
    initialStock: String = "",
    initialMinAlert: String = "5",
    initialUnit: String = "નંગ (pcs)",
    showAlsoAddToInventoryToggle: Boolean = false,
    initialAlsoAddToInventory: Boolean = true,
    initialGstPercent: Double = 0.0,
    initialTaxIncluded: Boolean = true,
    hasMerchantTaxData: Boolean = false,
    initialHsnCode: String = "",
    initialSecondaryUnit: String = "",
    initialConversionRate: Double = 1.0,
    initialPhotoUri: String = "",
    initialBarcode: String = "",
    templateBannerText: String = "",
    dialogTestTag: String = "rich_add_item_dialog",
    nameInputTestTag: String = "add_item_name_input",
    sellInputTestTag: String = "add_item_sell_input",
    saveButtonTestTag: String = "add_item_save_button",
    updateButtonTestTag: String = "add_item_update_button",
    isEditingExistingItem: Boolean = false,
    initialMultiPackEnabled: Boolean = false,
    existingItemNames: List<String> = emptyList(),
    onUpdateExisting: ((RichAddItemResult) -> Unit)? = null,
    onAddCustomCategory: (String) -> Pair<Boolean, String> = { true to it.trim() },
    onDismiss: () -> Unit,
    onSaveMultiple: ((List<RichAddItemResult>) -> Pair<Boolean, String>)? = null,
    onSave: (RichAddItemResult) -> Pair<Boolean, String>
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val dialogColors = appOutlinedTextFieldColors(accentColor = DialogRoyalBlue, labelAccentColor = DialogRoyalBlue)

    val unitChoices = remember {
        listOf(
            "નંગ (pcs)",
            "કિલો (kg)",
            "લિટર (ltr)",
            "પેકેટ (pkt)",
            "બોટલ (bottle)",
            "ડઝન (dozen)",
            "બોક્સ (box)",
            "થેલી (bag)",
            "પાઉચ (pouch)",
            "જોડી (pair)",
            "પ્લેટ (plate)",
            "કપ (cup)",
            "પેજ (page)",
            "પત્તું (strip)",
            "રીમ (rim)"
        )
    }

    val itemCategoryOptions = remember(categories, registeredShopCategory, globalItemCategories, globalShopTypes) {
        val combined = categories + ShopCategoryCatalog.defaultItemCategoriesForShopType(
            shopType = registeredShopCategory,
            globalItemCategories = globalItemCategories
        )
        val filtered = combined.map { it.trim() }.filter { cat ->
            cat.isNotBlank() &&
                !ShopCategoryCatalog.isCategorySameAsShopType(cat, registeredShopCategory, globalShopTypes)
        }.distinctBy { it.lowercase(Locale.ROOT) }
        if (filtered.isNotEmpty()) {
            filtered
        } else {
            ShopCategoryCatalog.defaultItemCategoriesForShopType(registeredShopCategory, globalItemCategories)
        }
    }
    val resolvedInitialCategory = remember(initialCategory, itemCategoryOptions, registeredShopCategory, globalItemCategories) {
        val candidate = ShopCategoryCatalog.resolveItemCategoryForShopType(
            rawCategory = initialCategory,
            shopType = registeredShopCategory,
            globalItemCategories = globalItemCategories
        )
        itemCategoryOptions.firstOrNull { it.equals(candidate, ignoreCase = true) }
            ?: itemCategoryOptions.firstOrNull()
            ?: candidate
    }

    var nameGu by remember { mutableStateOf(initialNameGu) }
    var category by remember { mutableStateOf(resolvedInitialCategory) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var showInlineCustomCategory by remember { mutableStateOf(false) }
    var inlineCustomCategoryName by remember { mutableStateOf("") }

    var photoUri by remember(initialPhotoUri) { mutableStateOf(initialPhotoUri) }
    var barcodeText by remember(initialBarcode) { mutableStateOf(initialBarcode) }
    var primaryUnit by remember {
        mutableStateOf(
            unitChoices.firstOrNull { it.equals(initialUnit, ignoreCase = true) } ?: initialUnit
        )
    }
    var primaryUnitExpanded by remember { mutableStateOf(false) }

    var hasSecondaryUnit by remember { mutableStateOf(initialSecondaryUnit.isNotBlank()) }
    var secondaryUnit by remember {
        mutableStateOf(
            initialSecondaryUnit.ifBlank { unitChoices.firstOrNull { !it.equals(primaryUnit, ignoreCase = true) } ?: "પેકેટ (pkt)" }
        )
    }
    var secondaryUnitExpanded by remember { mutableStateOf(false) }
    var conversionText by remember {
        mutableStateOf(
            if (initialConversionRate > 0.0 && initialConversionRate != 1.0) {
                if (initialConversionRate % 1.0 == 0.0) initialConversionRate.toInt().toString() else initialConversionRate.toString()
            } else ""
        )
    }

    var sellPriceText by remember { mutableStateOf(initialSellPrice) }
    var costPriceText by remember { mutableStateOf(initialCostPrice) }
    var taxIncluded by remember { mutableStateOf(initialTaxIncluded) }
    var showPurchaseInfo by remember { mutableStateOf(false) }

    var openingStockText by remember { mutableStateOf(initialStock) }
    var lowStockAlertText by remember { mutableStateOf(initialMinAlert) }
    var showLowStockInfo by remember { mutableStateOf(false) }
    var asOfDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    var showHsnGstSection by remember { mutableStateOf(initialGstPercent > 0.0 || initialHsnCode.isNotBlank()) }
    var hsnCode by remember { mutableStateOf(initialHsnCode) }
    var gstPercent by remember { mutableDoubleStateOf(initialGstPercent) }
    var showGstSlabModal by remember { mutableStateOf(false) }

    var alsoAddToInventory by remember { mutableStateOf(initialAlsoAddToInventory) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Company / Brand & Multi-Pack Matrix State (available in both new-item and edit modes)
    val brandSuggestions = remember(existingItemNames) {
        MultiPackVariantCatalog.buildBrandSuggestions(existingItemNames)
    }
    var brandNameInput by remember { mutableStateOf("") }
    var isMultiPackEnabled by remember(initialMultiPackEnabled) { mutableStateOf(initialMultiPackEnabled) }
    var selectedBrands by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedUnitFamily by remember { mutableStateOf(PackUnitFamily.detectForUnit(initialUnit)) }
    var selectedPackSizes by remember { mutableStateOf<List<String>>(emptyList()) }
    var excludedVariantIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var packVariants by remember { mutableStateOf<List<EditablePackVariant>>(emptyList()) }

    LaunchedEffect(
        isMultiPackEnabled,
        nameGu,
        selectedBrands,
        selectedPackSizes,
        excludedVariantIds,
        primaryUnit,
        sellPriceText,
        costPriceText,
        openingStockText
    ) {
        if (isMultiPackEnabled) {
            val baseSell = sellPriceText.toDoubleOrNull() ?: 0.0
            val baseCost = costPriceText.toDoubleOrNull() ?: 0.0
            val synced = MultiPackVariantCatalog.syncVariantMatrix(
                baseItemName = nameGu.trim(),
                selectedBrands = selectedBrands,
                selectedPackSizes = selectedPackSizes,
                excludedVariantIds = excludedVariantIds,
                existingRows = packVariants,
                basePrimaryUnit = primaryUnit,
                baseSellPrice = baseSell,
                baseCostPrice = baseCost,
                defaultOpeningStockText = openingStockText
            ).map { row ->
                val mult = MultiPackVariantCatalog.parsePackMultiplier(row.packLabel, primaryUnit)
                val filledSell = if (row.sellPriceText.isBlank() && baseSell > 0.0) {
                    MultiPackVariantCatalog.formatCleanNumber(baseSell * mult)
                } else row.sellPriceText
                val filledCost = if (row.costPriceText.isBlank() && baseCost > 0.0) {
                    MultiPackVariantCatalog.formatCleanNumber(baseCost * mult)
                } else row.costPriceText
                val filledStock = if (row.openingStockText.isBlank() && openingStockText.isNotBlank()) {
                    openingStockText
                } else row.openingStockText
                row.copy(
                    sellPriceText = filledSell,
                    costPriceText = filledCost,
                    openingStockText = filledStock
                )
            }
            packVariants = synced
        }
    }

    var showPhotoSourceDialog by remember { mutableStateOf(false) }

    val photoPickerController = rememberItemPhotoPickerController { savedPath ->
        photoUri = savedPath
    }

    val photoBitmap by produceState<Bitmap?>(initialValue = null, key1 = photoUri) {
        value = if (photoUri.isBlank()) null else withContext(Dispatchers.IO) {
            decodeSampledThumbnail(photoUri, reqSizePx = 240)
        }
    }

    val asOfDateLabel = remember(asOfDateMillis) {
        val nowCal = Calendar.getInstance()
        val pickedCal = Calendar.getInstance().apply { timeInMillis = asOfDateMillis }
        val isToday = nowCal.get(Calendar.YEAR) == pickedCal.get(Calendar.YEAR) &&
            nowCal.get(Calendar.DAY_OF_YEAR) == pickedCal.get(Calendar.DAY_OF_YEAR)
        if (isToday) "Today"
        else SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date(asOfDateMillis)).toEnglishDigits()
    }

    val isMultiPackActive = isMultiPackEnabled
    val isFormReady = if (isMultiPackActive) {
        nameGu.isNotBlank() &&
            packVariants.isNotEmpty() &&
            packVariants.all { (it.sellPriceText.toDoubleOrNull() ?: 0.0) > 0.0 }
    } else {
        nameGu.isNotBlank() && (sellPriceText.toDoubleOrNull() ?: 0.0) > 0.0
    }

    fun buildValidatedResult(): RichAddItemResult? {
        val cleanBaseName = nameGu.trim()
        val cleanBrand = brandNameInput.trim()
        val cleanName = MultiPackVariantCatalog.formatBrandedItemName(cleanBrand, cleanBaseName)
        val sPrice = sellPriceText.toDoubleOrNull() ?: 0.0
        val cPrice = costPriceText.toDoubleOrNull() ?: 0.0
        val st = openingStockText.toDoubleOrNull() ?: 0.0
        val minAl = lowStockAlertText.toDoubleOrNull() ?: 5.0
        val conv = if (hasSecondaryUnit) (conversionText.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.01) else 1.0
        if (cleanBaseName.isBlank()) {
            errorMsg = strings.posProductName
            return null
        }
        if (sPrice <= 0.0) {
            errorMsg = strings.posSellPrice
            return null
        }
        errorMsg = null
        val resolvedItemCat = ShopCategoryCatalog.resolveItemCategoryForShopType(category, registeredShopCategory)
        return RichAddItemResult(
            nameGu = cleanName,
            nameEn = cleanName,
            category = resolvedItemCat,
            sellPrice = sPrice,
            costPrice = cPrice,
            primaryUnit = primaryUnit,
            secondaryUnit = if (hasSecondaryUnit) secondaryUnit else "",
            conversionRate = conv,
            taxIncluded = taxIncluded,
            openingStock = st,
            lowStockAlert = minAl,
            openingStockDateMillis = asOfDateMillis,
            hsnCode = hsnCode.trim().uppercase(Locale.ENGLISH),
            gstPercent = gstPercent,
            photoUri = photoUri,
            alsoAddToInventory = alsoAddToInventory,
            barcode = HardwareBarcodeScanBuffer.normalizeBarcodeInput(barcodeText),
            brandName = cleanBrand
        )
    }

    fun buildValidatedBatchResults(): List<RichAddItemResult>? {
        val cleanBaseName = nameGu.trim()
        if (cleanBaseName.isBlank()) {
            errorMsg = strings.posProductName
            return null
        }
        if (packVariants.isEmpty()) {
            errorMsg = "કૃપા કરીને ઓછામાં ઓછી 1 કંપની અથવા પેક સાઇઝ પસંદ કરો"
            return null
        }
        val minAl = lowStockAlertText.toDoubleOrNull() ?: 5.0
        val conv = if (hasSecondaryUnit) (conversionText.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.01) else 1.0
        val resolvedItemCat = ShopCategoryCatalog.resolveItemCategoryForShopType(category, registeredShopCategory)
        val out = mutableListOf<RichAddItemResult>()
        for (variant in packVariants) {
            val sPrice = variant.sellPriceText.toDoubleOrNull() ?: 0.0
            if (sPrice <= 0.0) {
                errorMsg = "${variant.displayName}: ${strings.posSellPrice}"
                return null
            }
            val cPrice = variant.costPriceText.toDoubleOrNull() ?: 0.0
            val st = variant.openingStockText.toDoubleOrNull()
                ?: (openingStockText.toDoubleOrNull() ?: 0.0)
            out.add(
                RichAddItemResult(
                    nameGu = variant.displayName.trim(),
                    nameEn = variant.displayName.trim(),
                    category = resolvedItemCat,
                    sellPrice = sPrice,
                    costPrice = cPrice,
                    primaryUnit = variant.primaryUnit.ifBlank { primaryUnit },
                    secondaryUnit = if (hasSecondaryUnit) secondaryUnit else "",
                    conversionRate = conv,
                    taxIncluded = taxIncluded,
                    openingStock = st,
                    lowStockAlert = minAl,
                    openingStockDateMillis = asOfDateMillis,
                    hsnCode = hsnCode.trim().uppercase(Locale.ENGLISH),
                    gstPercent = gstPercent,
                    photoUri = photoUri,
                    alsoAddToInventory = alsoAddToInventory,
                    barcode = HardwareBarcodeScanBuffer.normalizeBarcodeInput(variant.barcodeText),
                    brandName = variant.brandName.trim()
                )
            )
        }
        errorMsg = null
        return out
    }

    val showDualEditActions = isEditingExistingItem && onUpdateExisting != null && !isMultiPackEnabled

    SafeAppModalOverlay(
        onDismiss = onDismiss,
        isFullScreen = true,
        scrimColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DialogCanvasBg)
                .testTag(dialogTestTag)
        ) {
            // Pinned Dark Blue Top Header Bar (status bar / cutout inset handled by SafeAppModalOverlay)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DialogRoyalBlue)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("add_item_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.back,
                            tint = Color.White
                        )
                    }
                    Text(
                        text = title ?: strings.addItemTitle,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (registeredShopCategory.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text(
                            text = strings.localizedShopCategory(registeredShopCategory),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Scrollable Middle Form Body matching reference sections
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                    if (templateBannerText.isNotBlank()) {
                        Surface(
                            color = Color(0xFFEFF6FF),
                            border = BorderStroke(1.dp, Color(0xFF93C5FD)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 12.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .testTag("add_item_template_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = null,
                                    tint = DialogRoyalBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = templateBannerText.toEnglishDigits(),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DialogRoyalBlue,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }

                    // Section 1: Item Name + Photo Box + Scoped Category Selector
                    Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = nameGu,
                                    onValueChange = {
                                        nameGu = it
                                        errorMsg = null
                                    },
                                    placeholder = {
                                        Text(
                                            buildAnnotatedString {
                                                append(strings.addItemNameHint.removeSuffix("*"))
                                                withStyle(SpanStyle(color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)) {
                                                    append("*")
                                                }
                                            },
                                            fontSize = 14.sp,
                                            color = TextSecondary
                                        )
                                    },
                                    singleLine = true,
                                    colors = dialogColors,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag(nameInputTestTag)
                                )

                                // Photo Picker Box with top-right + badge
                                Box(
                                    modifier = Modifier
                                        .size(width = 72.dp, height = 60.dp)
                                        .testTag("add_item_photo_picker")
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFF8FAFC),
                                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(top = 4.dp, end = 4.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                showPhotoSourceDialog = true
                                            }
                                    ) {
                                        val bmp = photoBitmap
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = strings.addItemPhotoLabel,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center,
                                                modifier = Modifier.fillMaxSize()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.CameraAlt,
                                                    contentDescription = strings.addItemPhotoLabel,
                                                    tint = Color(0xFF94A3B8),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Text(
                                                    text = strings.addItemPhotoLabel,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = DialogRoyalBlue
                                                )
                                            }
                                        }
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(DialogRoyalBlue)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }

                            // Company / Brand Input + Quick Brand Chips + Multi-Brand & Multi-Pack Matrix (New & Edit modes)
                            OutlinedTextField(
                                value = brandNameInput,
                                onValueChange = {
                                    brandNameInput = it
                                    errorMsg = null
                                },
                                label = { Text("કંપની / બ્રાન્ડ (Company / Brand — Optional)", fontSize = 12.sp) },
                                placeholder = { Text("e.g. Tirupati, Gulab, Fortune, Amul", fontSize = 12.sp) },
                                singleLine = true,
                                colors = dialogColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_item_brand_input")
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                brandSuggestions.forEach { brand ->
                                    val isPicked = brandNameInput.trim().equals(brand, ignoreCase = true)
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (isPicked) DialogRoyalBlue else Color(0xFFF1F5F9),
                                        border = BorderStroke(1.dp, if (isPicked) DialogRoyalBlue else Color(0xFFCBD5E1)),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable {
                                                brandNameInput = if (isPicked) "" else brand
                                            }
                                            .testTag("add_item_brand_chip_$brand")
                                    ) {
                                        Text(
                                            text = if (isPicked) "✓ $brand" else brand,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isPicked) Color.White else TextPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            if (brandNameInput.isNotBlank() && nameGu.isNotBlank() && !isMultiPackEnabled) {
                                Text(
                                    text = "Preview: ${MultiPackVariantCatalog.formatBrandedItemName(brandNameInput, nameGu)}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DialogRoyalBlue
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isMultiPackEnabled) Color(0xFFEFF6FF) else Color(0xFFF3F4F6),
                                border = BorderStroke(
                                    1.dp,
                                    if (isMultiPackEnabled) Color(0xFF93C5FD) else Color(0xFFE2E8F0)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (isEditingExistingItem) {
                                            "આ આઇટમની અલગ કંપની / સાઇઝ બનાવો (Create Brand & Pack Variants)"
                                        } else {
                                            "અલગ-અલગ કંપની / સાઇઝ એકસાથે બનાવો (Multi-Brand & Multi-Pack)"
                                        },
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = DialogRoyalBlue,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    )
                                    Switch(
                                        checked = isMultiPackEnabled,
                                        onCheckedChange = { enabled ->
                                            isMultiPackEnabled = enabled
                                            if (enabled) {
                                                selectedUnitFamily = PackUnitFamily.detectForUnit(primaryUnit)
                                                val initialBrand = brandNameInput.trim()
                                                if (initialBrand.isNotBlank() && selectedBrands.none { it.equals(initialBrand, ignoreCase = true) }) {
                                                    selectedBrands = selectedBrands + initialBrand
                                                }
                                            }
                                            errorMsg = null
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = DialogRoyalBlue
                                        ),
                                        modifier = Modifier.testTag("add_item_multipack_switch")
                                    )
                                }
                            }

                            AnimatedVisibility(visible = isMultiPackEnabled) {
                                MultiBrandMultiPackBuilderSection(
                                    availableBrands = brandSuggestions,
                                    selectedBrands = selectedBrands,
                                    onToggleBrand = { brand ->
                                        val exists = selectedBrands.any { it.equals(brand, ignoreCase = true) }
                                        selectedBrands = if (exists) {
                                            selectedBrands.filterNot { it.equals(brand, ignoreCase = true) }
                                        } else {
                                            selectedBrands + brand
                                        }
                                        excludedVariantIds = excludedVariantIds.filterNot {
                                            it.startsWith("${brand.lowercase(Locale.ENGLISH)}|")
                                        }.toSet()
                                        errorMsg = null
                                    },
                                    onAddCustomBrand = { custom ->
                                        if (selectedBrands.none { it.equals(custom, ignoreCase = true) }) {
                                            selectedBrands = selectedBrands + custom
                                        }
                                        errorMsg = null
                                    },
                                    selectedUnitFamily = selectedUnitFamily,
                                    onSelectUnitFamily = { family ->
                                        selectedUnitFamily = family
                                        primaryUnit = family.canonicalUnit
                                    },
                                    selectedPackSizes = selectedPackSizes,
                                    onTogglePackSize = { size ->
                                        val exists = selectedPackSizes.any { it.equals(size, ignoreCase = true) }
                                        selectedPackSizes = if (exists) {
                                            selectedPackSizes.filterNot { it.equals(size, ignoreCase = true) }
                                        } else {
                                            selectedPackSizes + size
                                        }
                                        excludedVariantIds = excludedVariantIds.filterNot {
                                            it.endsWith("|${size.lowercase(Locale.ENGLISH)}")
                                        }.toSet()
                                        errorMsg = null
                                    },
                                    onAddCustomPackSize = { customSize ->
                                        if (selectedPackSizes.none { it.equals(customSize, ignoreCase = true) }) {
                                            selectedPackSizes = selectedPackSizes + customSize
                                        }
                                        errorMsg = null
                                    },
                                    variants = packVariants,
                                    onUpdateVariant = { updated ->
                                        packVariants = packVariants.map { if (it.id == updated.id) updated else it }
                                        errorMsg = null
                                    },
                                    onRemoveVariant = { removed ->
                                        excludedVariantIds = excludedVariantIds + removed.id
                                        packVariants = packVariants.filterNot { it.id == removed.id }
                                    },
                                    fieldColors = dialogColors,
                                    isDarkConsole = false,
                                    showStockField = true,
                                    showGstAndHsnFields = false,
                                    tagPrefix = "multipack"
                                )
                            }

                            // Shop-scoped Category selector
                            OutlinedTextField(
                                value = barcodeText,
                                onValueChange = { barcodeText = HardwareBarcodeScanBuffer.normalizeBarcodeInput(it) },
                                label = { Text("Barcode / SKU (Scan or Type)", fontSize = 12.sp) },
                                placeholder = { Text("e.g. 8901058000016", fontSize = 12.sp) },
                                singleLine = true,
                                colors = dialogColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .captureHardwareBarcodeScans(
                                        enabled = true,
                                        onBarcodeScanned = { scanned ->
                                            barcodeText = scanned
                                            playBarcodeScanBeep(success = true)
                                        }
                                    )
                                    .testTag("add_item_barcode_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ExposedDropdownMenuBox(
                                    expanded = categoryExpanded,
                                    onExpandedChange = { categoryExpanded = !categoryExpanded },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    OutlinedTextField(
                                        value = strings.localizedShopCategory(category),
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("Item Category / વસ્તુની કેટેગરી") },
                                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                                        colors = dialogColors,
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                            .testTag("add_item_category_dropdown")
                                    )
                                    ExposedDropdownMenu(
                                        expanded = categoryExpanded,
                                        onDismissRequest = { categoryExpanded = false },
                                        containerColor = Color.White
                                    ) {
                                        itemCategoryOptions.forEach { cat ->
                                            DropdownMenuItem(
                                                text = { Text(strings.localizedShopCategory(cat), color = TextPrimary) },
                                                colors = appDropdownMenuItemColors(textColor = TextPrimary),
                                                modifier = Modifier.testTag("add_item_category_option_$cat"),
                                                onClick = {
                                                    category = cat
                                                    categoryExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                                OutlinedButton(
                                    onClick = { showInlineCustomCategory = !showInlineCustomCategory },
                                    colors = appOutlinedButtonColors(contentColor = DialogRoyalBlue, containerColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier.height(52.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = strings.invAddCategoryTitle, modifier = Modifier.size(16.dp))
                                }
                            }

                            AnimatedVisibility(visible = showInlineCustomCategory) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = inlineCustomCategoryName,
                                        onValueChange = { inlineCustomCategoryName = it },
                                        label = { Text(strings.invAddCategoryTitle) },
                                        placeholder = { Text(strings.invAddCategoryHint) },
                                        singleLine = true,
                                        colors = dialogColors,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = {
                                            val (ok, savedCat) = onAddCustomCategory(inlineCustomCategoryName)
                                            if (ok) {
                                                category = savedCat
                                                inlineCustomCategoryName = ""
                                                showInlineCustomCategory = false
                                            } else {
                                                errorMsg = savedCat
                                            }
                                        },
                                        colors = appFilledButtonColors(DialogRoyalBlue),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.height(50.dp)
                                    ) {
                                        Text(strings.add, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }
                        }
                    }

                    // Section 2: Primary Unit + New Badge + Add Secondary unit?
                    Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = strings.addItemPrimaryUnit,
                                        fontSize = 14.sp,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color(0xFFDC2626)
                                    ) {
                                        Text(
                                            text = strings.addItemNewBadge,
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = strings.addItemAddSecondaryToggle,
                                        fontSize = 13.sp,
                                        color = TextPrimary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Switch(
                                        checked = hasSecondaryUnit,
                                        onCheckedChange = { hasSecondaryUnit = it },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = Color(0xFF10B981)
                                        ),
                                        modifier = Modifier.testTag("add_item_secondary_unit_switch")
                                    )
                                }
                            }

                            ExposedDropdownMenuBox(
                                expanded = primaryUnitExpanded,
                                onExpandedChange = { primaryUnitExpanded = !primaryUnitExpanded },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = strings.localizedUnit(primaryUnit),
                                    onValueChange = {},
                                    readOnly = true,
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = primaryUnitExpanded) },
                                    colors = dialogColors,
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                )
                                ExposedDropdownMenu(
                                    expanded = primaryUnitExpanded,
                                    onDismissRequest = { primaryUnitExpanded = false },
                                    containerColor = Color.White
                                ) {
                                    unitChoices.forEach { u ->
                                        DropdownMenuItem(
                                            text = { Text(strings.localizedUnit(u), color = TextPrimary) },
                                            colors = appDropdownMenuItemColors(textColor = TextPrimary),
                                            onClick = {
                                                primaryUnit = u
                                                primaryUnitExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(visible = hasSecondaryUnit) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.addItemSecondaryUnit,
                                            fontSize = 13.sp,
                                            color = TextPrimary
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        ExposedDropdownMenuBox(
                                            expanded = secondaryUnitExpanded,
                                            onExpandedChange = { secondaryUnitExpanded = !secondaryUnitExpanded },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            OutlinedTextField(
                                                value = strings.localizedUnit(secondaryUnit),
                                                onValueChange = {},
                                                readOnly = true,
                                                trailingIcon = {
                                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = secondaryUnitExpanded)
                                                },
                                                colors = dialogColors,
                                                singleLine = true,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                            )
                                            ExposedDropdownMenu(
                                                expanded = secondaryUnitExpanded,
                                                onDismissRequest = { secondaryUnitExpanded = false },
                                                containerColor = Color.White
                                            ) {
                                                unitChoices.forEach { u ->
                                                    DropdownMenuItem(
                                                        text = { Text(strings.localizedUnit(u), color = TextPrimary) },
                                                        colors = appDropdownMenuItemColors(textColor = TextPrimary),
                                                        onClick = {
                                                            secondaryUnit = u
                                                            secondaryUnitExpanded = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.addItemConversionLabel,
                                            fontSize = 13.sp,
                                            color = TextPrimary
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        OutlinedTextField(
                                            value = conversionText,
                                            onValueChange = {
                                                conversionText = it.toEnglishDigits().filter { c -> c in '0'..'9' || c == '.' }
                                            },
                                            placeholder = { Text("10") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            colors = dialogColors,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("add_item_conversion_input")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Section 3: Sale Price, Purchase Price & Tax Included Toggle
                    Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.addItemSalePrice,
                                        fontSize = 14.sp,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedTextField(
                                        value = sellPriceText,
                                        onValueChange = {
                                            sellPriceText = it.toEnglishDigits().filter { c -> c in '0'..'9' || c == '.' }
                                            errorMsg = null
                                        },
                                        leadingIcon = {
                                            Text(
                                                text = "₹",
                                                color = AccentGreenDark,
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        },
                                        placeholder = { Text(strings.addItemEnterPriceHint, fontSize = 14.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        colors = dialogColors,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag(sellInputTestTag)
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.clickable { showPurchaseInfo = !showPurchaseInfo }
                                    ) {
                                        Text(
                                            text = strings.addItemPurchasePrice,
                                            fontSize = 14.sp,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Default.Info,
                                            contentDescription = strings.addItemPurchaseInfoTip,
                                            tint = TextSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedTextField(
                                        value = costPriceText,
                                        onValueChange = {
                                            costPriceText = it.toEnglishDigits().filter { c -> c in '0'..'9' || c == '.' }
                                        },
                                        leadingIcon = {
                                            Text(
                                                text = "₹",
                                                color = Color(0xFFDC2626),
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        },
                                        placeholder = { Text(strings.addItemEnterPriceHint, fontSize = 14.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        colors = dialogColors,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("add_item_purchase_input")
                                    )
                                }
                            }

                            AnimatedVisibility(visible = showPurchaseInfo) {
                                Text(
                                    text = strings.addItemPurchaseInfoTip,
                                    fontSize = 11.5.sp,
                                    color = DialogRoyalBlue
                                )
                            }

                            val shouldShowTaxIncludedToggle = hasMerchantTaxData || gstPercent > 0.0
                            if (shouldShowTaxIncludedToggle) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFF3F4F6),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = strings.addItemTaxIncluded,
                                            fontSize = 14.sp,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Switch(
                                            checked = taxIncluded,
                                            onCheckedChange = { taxIncluded = it },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color.White,
                                                checkedTrackColor = Color(0xFF10B981)
                                            ),
                                            modifier = Modifier.testTag("add_item_tax_included_switch")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Section 4: Opening Stock, Low Stock Alert & As of date
                    Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.addItemOpeningStock,
                                        fontSize = 14.sp,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedTextField(
                                        value = openingStockText,
                                        onValueChange = {
                                            openingStockText = it.toEnglishDigits().filter { c -> c in '0'..'9' || c == '.' }
                                        },
                                        placeholder = { Text(strings.addItemEnterCountHint, fontSize = 14.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        colors = dialogColors,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("add_item_opening_stock_input")
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.clickable { showLowStockInfo = !showLowStockInfo }
                                    ) {
                                        Text(
                                            text = strings.addItemLowStockAlert,
                                            fontSize = 14.sp,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Default.Info,
                                            contentDescription = strings.addItemLowStockInfoTip,
                                            tint = TextSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedTextField(
                                        value = lowStockAlertText,
                                        onValueChange = {
                                            lowStockAlertText = it.toEnglishDigits().filter { c -> c in '0'..'9' || c == '.' }
                                        },
                                        placeholder = { Text(strings.addItemEnterCountHint, fontSize = 14.sp) },
                                        trailingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.NotificationsNone,
                                                contentDescription = null,
                                                tint = DialogRoyalBlue
                                            )
                                        },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        colors = dialogColors,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("add_item_low_stock_input")
                                    )
                                }
                            }

                            AnimatedVisibility(visible = showLowStockInfo) {
                                Text(
                                    text = strings.addItemLowStockInfoTip,
                                    fontSize = 11.5.sp,
                                    color = DialogRoyalBlue
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clickable {
                                        val cal = Calendar.getInstance().apply { timeInMillis = asOfDateMillis }
                                        DatePickerDialog(
                                            context,
                                            { _, year, month, day ->
                                                val chosen = Calendar.getInstance().apply {
                                                    set(year, month, day, 12, 0, 0)
                                                }
                                                asOfDateMillis = chosen.timeInMillis
                                            },
                                            cal.get(Calendar.YEAR),
                                            cal.get(Calendar.MONTH),
                                            cal.get(Calendar.DAY_OF_MONTH)
                                        ).show()
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                Text(
                                    text = strings.addItemAsOfDate,
                                    fontSize = 14.sp,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = asOfDateLabel,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DialogRoyalBlue
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = strings.edit,
                                    tint = DialogRoyalBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    // Section 5: Add HSN and GST details (Expandable)
                    Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showHsnGstSection = !showHsnGstSection }
                                    .padding(vertical = 6.dp)
                                    .testTag("toggle_hsn_gst_details")
                            ) {
                                Text(
                                    text = if (gstPercent > 0.0) {
                                        "${strings.addItemAddHsnGstToggle} (${GstTaxCatalog.formatRate(gstPercent)})"
                                    } else {
                                        strings.addItemAddHsnGstToggle
                                    }.toEnglishDigits(),
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DialogRoyalBlue
                                )
                            }

                            AnimatedVisibility(visible = showHsnGstSection) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.addItemHsnLabel,
                                            fontSize = 14.sp,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        OutlinedTextField(
                                            value = hsnCode,
                                            onValueChange = {
                                                hsnCode = it.uppercase(Locale.ENGLISH).filter { c -> c.isLetterOrDigit() }.take(12)
                                            },
                                            placeholder = { Text(strings.addItemHsnHint, fontSize = 14.sp) },
                                            singleLine = true,
                                            colors = dialogColors,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("add_item_hsn_input")
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.addItemGstLabel,
                                            fontSize = 14.sp,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(56.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(4.dp))
                                                .clickable { showGstSlabModal = true }
                                                .padding(horizontal = 12.dp)
                                                .testTag("add_item_gst_selector"),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (gstPercent > 0.0) {
                                                        GstTaxCatalog.formatRate(gstPercent)
                                                    } else {
                                                        strings.addItemGstHint
                                                    }.toEnglishDigits(),
                                                    fontSize = 14.sp,
                                                    fontWeight = if (gstPercent > 0.0) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (gstPercent > 0.0) TextPrimary else TextSecondary
                                                )
                                                Icon(
                                                    imageVector = Icons.Default.KeyboardArrowDown,
                                                    contentDescription = strings.addItemGstLabel,
                                                    tint = TextSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (showAlsoAddToInventoryToggle) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { alsoAddToInventory = !alsoAddToInventory }
                                        .padding(vertical = 2.dp)
                                        .testTag("also_add_to_inventory_checkbox")
                                ) {
                                    Checkbox(
                                        checked = alsoAddToInventory,
                                        onCheckedChange = { alsoAddToInventory = it },
                                        colors = CheckboxDefaults.colors(checkedColor = BrandTealPrimary)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = strings.itemListAlsoAddToInvToggle,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    if (errorMsg != null) {
                        Text(
                            text = "❌ $errorMsg",
                            color = AlertRedDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                Spacer(modifier = Modifier.height(12.dp))
            } // End Scrollable Middle Form Body

            // Pinned Bottom Action Bar (100% above gesture bar, 3-button nav bar, and IME keyboard)
            Surface(
                shadowElevation = 8.dp,
                color = Color.White,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (showDualEditActions) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                val res = buildValidatedResult() ?: return@Button
                                onUpdateExisting?.invoke(res)
                            },
                            colors = appFilledButtonColors(
                                containerColor = if (isFormReady) DialogRoyalBlue else Color(0xFFD1D5DB),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag(updateButtonTestTag)
                        ) {
                            Text(
                                text = when (strings.code) {
                                    "gu" -> "અપડેટ કરો"
                                    "hi" -> "अपडेट करें"
                                    else -> "UPDATE"
                                },
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                letterSpacing = 0.4.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val res = buildValidatedResult() ?: return@OutlinedButton
                                val (ok, msg) = onSave(res)
                                if (!ok) {
                                    errorMsg = msg
                                }
                            },
                            colors = appOutlinedButtonColors(
                                contentColor = if (isFormReady) DialogRoyalBlue else TextSecondary,
                                containerColor = Color.White
                            ),
                            border = BorderStroke(
                                1.5.dp,
                                if (isFormReady) DialogRoyalBlue else Color(0xFFCBD5E1)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag(saveButtonTestTag)
                        ) {
                            Text(
                                text = when (strings.code) {
                                    "gu" -> "નવું સેવ કરો"
                                    "hi" -> "नया सेव करें"
                                    else -> "SAVE AS NEW"
                                },
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                letterSpacing = 0.4.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Button(
                            onClick = {
                                if (isMultiPackActive) {
                                    val batch = buildValidatedBatchResults() ?: return@Button
                                    val (ok, msg) = if (onSaveMultiple != null) {
                                        onSaveMultiple(batch)
                                    } else {
                                        var savedCount = 0
                                        var lastErr = ""
                                        for (entry in batch) {
                                            val (itemOk, itemMsg) = onSave(entry)
                                            if (itemOk) savedCount++ else lastErr = itemMsg
                                        }
                                        if (savedCount > 0) true to "$savedCount" else false to lastErr.ifBlank { strings.posProductName }
                                    }
                                    if (!ok) {
                                        errorMsg = msg
                                    }
                                } else {
                                    val res = buildValidatedResult() ?: return@Button
                                    val (ok, msg) = onSave(res)
                                    if (!ok) {
                                        errorMsg = msg
                                    }
                                }
                            },
                            colors = appFilledButtonColors(
                                containerColor = if (isFormReady) DialogRoyalBlue else Color(0xFFD1D5DB),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag(saveButtonTestTag)
                        ) {
                            val saveBtnLabel = if (isMultiPackActive && packVariants.isNotEmpty()) {
                                "${packVariants.size} આઇટમ્સ એકસાથે સેવ કરો (Save ${packVariants.size} Items)".toEnglishDigits()
                            } else {
                                strings.addItemSaveBtn
                            }
                            Text(
                                text = saveBtnLabel,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = if (isMultiPackActive && packVariants.isNotEmpty()) 13.5.sp else 15.sp,
                                letterSpacing = 0.4.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPhotoSourceDialog) {
        ItemPhotoSourceDialog(
            hasExistingPhoto = photoUri.isNotBlank(),
            itemTitle = nameGu.trim(),
            onTakePhoto = { photoPickerController.launchCamera() },
            onPickGallery = { photoPickerController.launchGallery() },
            onRemovePhoto = if (photoUri.isNotBlank()) {
                { photoUri = "" }
            } else null,
            onDismiss = { showPhotoSourceDialog = false }
        )
    }

    if (showGstSlabModal) {
        AddGstSlabDialog(
            selectedRate = gstPercent,
            onConfirm = { picked ->
                gstPercent = picked
                showGstSlabModal = false
            },
            onDismiss = { showGstSlabModal = false }
        )
    }
}
