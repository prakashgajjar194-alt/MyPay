package com.MyPay.pos.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.key
import com.MyPay.pos.data.model.GlobalShopItemCategory
import com.MyPay.pos.data.model.GstTaxCatalog
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.ProductTaxMeta
import com.MyPay.pos.data.model.ShopCatalogItem
import com.MyPay.pos.data.model.ShopCategoryCatalog
import com.MyPay.pos.data.model.ShopCategoryOption
import com.MyPay.pos.data.model.ShopMasterCatalog
import com.MyPay.pos.data.model.TaxCalculator
import com.MyPay.pos.security.RbacPolicy
import com.MyPay.pos.ui.components.ItemThumbnailAvatar
import com.MyPay.pos.ui.components.ResponsiveButtonContentPadding
import com.MyPay.pos.ui.components.ResponsiveDialogContainer
import com.MyPay.pos.ui.components.ResponsiveDialogProperties
import com.MyPay.pos.ui.components.RichAddItemDialog
import com.MyPay.pos.ui.localization.EnglishFormatters
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.scanner.HardwareBarcodeScanBuffer
import com.MyPay.pos.ui.scanner.HardwareScannerReadyBadge
import com.MyPay.pos.ui.scanner.HardwareScannerTestDialog
import com.MyPay.pos.ui.scanner.captureHardwareBarcodeScans
import com.MyPay.pos.ui.scanner.playBarcodeScanBeep
import com.MyPay.pos.ui.scanner.rememberHardwareScannerConnected
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealLight
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appDropdownMenuItemColors
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors
import com.MyPay.pos.ui.viewmodel.PosUiState
import com.MyPay.pos.ui.viewmodel.PosViewModel

@Composable
fun ShopItemListScreen(
    viewModel: PosViewModel,
    uiState: PosUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val products by viewModel.allProducts.collectAsState()
    val registeredShopCategory = uiState.merchantProfile.category
    val customSubCategories = uiState.customInventoryCategories
    val searchQuery = uiState.itemListSearchQuery

    // Strictly build and scope the separate Item List to the merchant's registered shop type
    val shopCatalogItems = remember(
        registeredShopCategory,
        uiState.customCatalogItems,
        uiState.globalShopCatalogItems,
        customSubCategories
    ) {
        ShopMasterCatalog.buildShopScopedItemList(
            registeredShopCategory = registeredShopCategory,
            customCatalogItems = uiState.customCatalogItems,
            customSubCategories = customSubCategories,
            globalCloudCatalogItems = uiState.globalShopCatalogItems
        )
    }

    // Matching inventory items (already scoped to this shop type)
    val shopInventoryProducts = remember(products, registeredShopCategory, customSubCategories, uiState.globalShopItemCategories) {
        products.filter {
            ShopCategoryCatalog.belongsToRegisteredShop(
                productCategory = it.category,
                registeredShopCategory = registeredShopCategory,
                customSubCategories = customSubCategories,
                globalItemCategories = uiState.globalShopItemCategories
            )
        }
    }

    val shopSubCategories = remember(
        shopCatalogItems,
        shopInventoryProducts,
        customSubCategories,
        uiState.globalShopItemCategories,
        uiState.shopCategories,
        registeredShopCategory
    ) {
        ShopCategoryCatalog.buildItemCategoriesForShopType(
            shopType = registeredShopCategory,
            existingItemCategories = shopCatalogItems.map { it.category } + shopInventoryProducts.map { it.category },
            customInventoryCategories = customSubCategories,
            globalItemCategories = uiState.globalShopItemCategories,
            extraShopTypes = uiState.shopCategories
        )
    }

    val effectiveSelectedCat = remember(uiState.itemListSelectedCategory, shopSubCategories, registeredShopCategory) {
        val sel = uiState.itemListSelectedCategory
        if (sel == "ALL" ||
            sel.equals(registeredShopCategory, ignoreCase = true) ||
            shopSubCategories.any { it.equals(sel, ignoreCase = true) }
        ) sel else "ALL"
    }

    val filteredCatalogItems = remember(shopCatalogItems, searchQuery, effectiveSelectedCat, registeredShopCategory) {
        shopCatalogItems.filter { item ->
            val matchesSearch = searchQuery.isBlank() ||
                item.nameGu.contains(searchQuery, ignoreCase = true) ||
                item.nameEn.contains(searchQuery, ignoreCase = true) ||
                item.category.contains(searchQuery, ignoreCase = true) ||
                item.itemCode.contains(searchQuery, ignoreCase = true) ||
                item.barcode.contains(searchQuery, ignoreCase = true) ||
                item.hsnCode.contains(searchQuery, ignoreCase = true)
            val matchesCat = when {
                effectiveSelectedCat == "ALL" -> true
                effectiveSelectedCat.equals(registeredShopCategory, ignoreCase = true) -> true
                else -> item.category.equals(effectiveSelectedCat, ignoreCase = true)
            }
            matchesSearch && matchesCat
        }
    }

    val groupedCatalogByCategory = remember(filteredCatalogItems) {
        filteredCatalogItems.groupBy { it.category.trim().ifBlank { "General" } }
    }

    var selectedCatalogIds by remember { mutableStateOf(setOf<String>()) }
    var collapsedCategories by remember { mutableStateOf(setOf<String>()) }

    var isAddCatalogItemOpen by remember { mutableStateOf(false) }
    var templateItemForNewCreate by remember { mutableStateOf<ShopCatalogItem?>(null) }
    var itemPendingAddToInventory by remember { mutableStateOf<ShopCatalogItem?>(null) }
    var prefillBarcodeForAdd by remember { mutableStateOf("") }
    var scannedNotFoundBarcode by remember { mutableStateOf<String?>(null) }
    var showScannerTestDialog by remember { mutableStateOf(false) }
    val isHardwareScannerConnected = rememberHardwareScannerConnected()

    val context = LocalContext.current
    val canCreateProduct = uiState.hasPermission(RbacPolicy.PERM_PRODUCTS_CREATE)
    val canUpdateProduct = uiState.hasPermission(RbacPolicy.PERM_PRODUCTS_UPDATE)
    val blackFieldColors = appOutlinedTextFieldColors()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .focusable()
            .captureHardwareBarcodeScans(
                enabled = !isAddCatalogItemOpen && itemPendingAddToInventory == null && !showScannerTestDialog,
                onBarcodeScanned = { scannedCode ->
                    val clean = HardwareBarcodeScanBuffer.normalizeBarcodeInput(scannedCode)
                    if (clean.isNotBlank()) {
                        viewModel.updateItemListSearchQuery(clean)
                        val matched = viewModel.findCatalogItemByBarcode(clean)
                            ?: shopCatalogItems.firstOrNull { item ->
                                HardwareBarcodeScanBuffer.normalizeBarcodeInput(item.barcode).equals(clean, ignoreCase = true) ||
                                    HardwareBarcodeScanBuffer.normalizeBarcodeInput(item.itemCode).equals(clean, ignoreCase = true)
                            }
                        if (matched != null) {
                            scannedNotFoundBarcode = null
                            playBarcodeScanBeep(success = true)
                        } else {
                            scannedNotFoundBarcode = clean
                            playBarcodeScanBeep(success = false)
                        }
                    }
                }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("shop_item_list_screen")
    ) {
        // Header Row with Back Navigation, Shop-Type Badge & Direct + Add / Multi-Brand Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .testTag("item_list_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = strings.back,
                    tint = BrandTealDark
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.itemListTitle,
                    fontWeight = FontWeight.Black,
                    fontSize = 17.sp,
                    color = BrandTealDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Storefront,
                        contentDescription = null,
                        tint = BrandTealPrimary,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = strings.localizedShopCategory(registeredShopCategory),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isHardwareScannerConnected) {
                HardwareScannerReadyBadge(
                    onClick = { showScannerTestDialog = true }
                )
            }

        }

        Spacer(modifier = Modifier.height(8.dp))

        // COMPACT TOP "Add Item" CARD (immediately visible above Bulk Import & item list)
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = BrandTealLight.copy(alpha = 0.7f)),
            border = BorderStroke(1.5.dp, BrandTealPrimary),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(enabled = canCreateProduct) {
                    templateItemForNewCreate = null
                    prefillBarcodeForAdd = ""
                    isAddCatalogItemOpen = true
                }
                .testTag("item_list_bottom_add_item_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(BrandTealPrimary)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = strings.itemListBottomAddOptionTitle,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.itemListBottomAddOptionTitle,
                            fontWeight = FontWeight.Black,
                            fontSize = 13.5.sp,
                            color = BrandTealDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${strings.localizedShopCategory(registeredShopCategory)} • ${strings.itemListBottomAddOptionSub}".toEnglishDigits(),
                            fontSize = 10.5.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = BrandTealPrimary
                ) {
                    Text(
                        text = strings.invAddItemBtn,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        val missingCatalogBarcode = scannedNotFoundBarcode
        if (missingCatalogBarcode != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                border = BorderStroke(1.dp, Color(0xFFFCD34D)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("item_list_scan_not_found_banner")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            tint = Color(0xFFB45309),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Barcode not found: $missingCatalogBarcode".toEnglishDigits(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFB45309),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { scannedNotFoundBarcode = null },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                    if (canCreateProduct) {
                        Button(
                            onClick = {
                                prefillBarcodeForAdd = missingCatalogBarcode
                                scannedNotFoundBarcode = null
                                templateItemForNewCreate = null
                                isAddCatalogItemOpen = true
                            },
                            colors = appFilledButtonColors(containerColor = BrandTealPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 42.dp)
                                .testTag("item_list_scan_add_new_item_button")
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

        Spacer(modifier = Modifier.height(10.dp))

        // Bulk Import Items Entry Button + Quick Selection Controls
        if (canCreateProduct) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { viewModel.openBulkItemImportScreen() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("open_bulk_import_items_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.UploadFile,
                        contentDescription = "Bulk Import Items",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Bulk Import Items",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val filteredIds = filteredCatalogItems.map { it.id }.toSet()
                val allFilteredSelected = filteredIds.isNotEmpty() && filteredIds.all { it in selectedCatalogIds }
                OutlinedButton(
                    onClick = {
                        selectedCatalogIds = if (allFilteredSelected) {
                            selectedCatalogIds - filteredIds
                        } else {
                            selectedCatalogIds + filteredIds
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("item_list_select_all_button")
                ) {
                    Text(
                        text = if (allFilteredSelected) "Clear All" else "Select All (${filteredIds.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Sub-Category Chips (strictly scoped to registered shop type)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val allSelected = effectiveSelectedCat == "ALL" ||
                effectiveSelectedCat.equals(registeredShopCategory, ignoreCase = true)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (allSelected) BrandTealDark else Color.White,
                border = BorderStroke(1.dp, if (allSelected) BrandTealDark else Color(0xFFCBD5E1)),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { viewModel.setItemListCategoryFilter("ALL") }
                    .testTag("item_list_category_chip_ALL")
            ) {
                Text(
                    text = "${strings.all} (${shopCatalogItems.size})".toEnglishDigits(),
                    fontSize = 11.sp,
                    fontWeight = if (allSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (allSelected) Color.White else TextPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    maxLines = 1
                )
            }

            shopSubCategories.forEach { cat ->
                val selected = effectiveSelectedCat.equals(cat, ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) BrandTealPrimary else Color.White,
                    border = BorderStroke(1.dp, if (selected) BrandTealPrimary else Color(0xFFCBD5E1)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { viewModel.setItemListCategoryFilter(cat) }
                        .testTag("item_list_category_chip_$cat")
                ) {
                    Text(
                        text = strings.localizedShopCategory(cat),
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color.White else TextPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { viewModel.updateItemListSearchQuery(it) },
            placeholder = { Text(strings.itemListSearchHint, fontSize = 13.sp) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = BrandTealPrimary
                )
            },
            singleLine = true,
            colors = blackFieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("item_list_search_bar")
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Category-wise Expand/Collapse Item List + Checkboxes + Scope Info Banner
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("shop_item_list_lazy_column"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item(key = "shop_scope_info_banner") {
                // Shop-Type Strict Scope Banner + Quick-Create Hint
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    border = BorderStroke(1.2.dp, BrandTealPrimary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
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
                                    imageVector = Icons.AutoMirrored.Filled.ListAlt,
                                    contentDescription = null,
                                    tint = BrandTealPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${shopCatalogItems.size} ${strings.itemsLabel} • ${strings.itemListShopOnlyBadge}".toEnglishDigits(),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFDCFCE7)
                            ) {
                                val inInvCount = shopCatalogItems.count { catItem ->
                                    shopInventoryProducts.any {
                                        (!it.catalogItemId.isNullOrBlank() && it.catalogItemId == catItem.id) ||
                                            it.nameGu.equals(catItem.nameGu, ignoreCase = true) ||
                                            (catItem.nameEn.isNotBlank() && it.nameEn.equals(catItem.nameEn, ignoreCase = true))
                                    }
                                }
                                Text(
                                    text = "$inInvCount ${strings.itemListAddedInStockBadge}".toEnglishDigits(),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = AccentGreenDark,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                tint = Color(0xFF0A4DA2),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = strings.itemListTapToCreateHint,
                                fontSize = 11.sp,
                                color = Color(0xFF0A4DA2),
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (filteredCatalogItems.isEmpty()) {
                item(key = "empty_catalog_notice") {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Inventory2,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = strings.itemListEmptyMsg,
                                fontSize = 13.sp,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                groupedCatalogByCategory.forEach { (categoryName, catItems) ->
                    val isCollapsed = categoryName in collapsedCategories
                    val catItemIds = catItems.map { it.id }.toSet()
                    val allCatSelected = catItemIds.isNotEmpty() && catItemIds.all { it in selectedCatalogIds }
                    val selectedInCatCount = catItemIds.count { it in selectedCatalogIds }

                    item(key = "cat_header_$categoryName") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFEFF6FF),
                            border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    collapsedCategories = if (isCollapsed) {
                                        collapsedCategories - categoryName
                                    } else {
                                        collapsedCategories + categoryName
                                    }
                                }
                                .testTag("item_list_category_header_$categoryName")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (canCreateProduct) {
                                    Checkbox(
                                        checked = allCatSelected,
                                        onCheckedChange = { checked ->
                                            selectedCatalogIds = if (checked) {
                                                selectedCatalogIds + catItemIds
                                            } else {
                                                selectedCatalogIds - catItemIds
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = BrandTealPrimary),
                                        modifier = Modifier.testTag("category_select_checkbox_$categoryName")
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.localizedShopCategory(categoryName),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp,
                                        color = BrandTealDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${catItems.size} items" +
                                            if (selectedInCatCount > 0) " • $selectedInCatCount selected" else "",
                                        fontSize = 11.sp,
                                        color = TextSecondary
                                    )
                                }
                                Icon(
                                    imageVector = if (isCollapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                                    contentDescription = if (isCollapsed) "Expand category" else "Collapse category",
                                    tint = BrandTealDark,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                            }
                        }
                    }

                    if (!isCollapsed) {
                        items(catItems, key = { it.id }) { catalogItem ->
                            val matchingProduct = shopInventoryProducts.firstOrNull { prod ->
                                (!prod.catalogItemId.isNullOrBlank() && prod.catalogItemId == catalogItem.id) ||
                                    prod.nameGu.equals(catalogItem.nameGu, ignoreCase = true) ||
                                    (catalogItem.nameEn.isNotBlank() && prod.nameEn.equals(catalogItem.nameEn, ignoreCase = true))
                            }
                            val resolvedPhotoUri = catalogItem.photoUri.takeIf { it.isNotBlank() }
                                ?: matchingProduct?.let { TaxCalculator.resolveProductMeta(it, uiState.productTaxMap)?.photoUri }
                                    ?.takeIf { it.isNotBlank() }
                                ?: uiState.productTaxMap[ProductTaxMeta.buildNameKey(catalogItem.nameGu, catalogItem.category)]
                                    ?.photoUri.orEmpty()
                            val isSelected = catalogItem.id in selectedCatalogIds

                            ShopCatalogItemCard(
                                item = catalogItem,
                                photoUri = resolvedPhotoUri,
                                existingInventoryProduct = matchingProduct,
                                canAdd = canCreateProduct,
                                canOpenDetails = canCreateProduct || canUpdateProduct,
                                isSelected = isSelected,
                                onToggleSelect = { checked ->
                                    selectedCatalogIds = if (checked) {
                                        selectedCatalogIds + catalogItem.id
                                    } else {
                                        selectedCatalogIds - catalogItem.id
                                    }
                                },
                                onCreateNewFromItemClick = {
                                    templateItemForNewCreate = catalogItem
                                },
                                onAddToInventoryClick = { itemPendingAddToInventory = catalogItem }
                            )
                        }
                    }
                }
            }

        }

        // Sticky Multi-Select Action Bar: ADD SELECTED ITEMS TO INVENTORY
        if (canCreateProduct && selectedCatalogIds.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = BrandTealDark,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${selectedCatalogIds.size} Selected",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Button(
                        onClick = {
                            val idsToAdd = selectedCatalogIds
                            selectedCatalogIds = emptySet()
                            viewModel.addSelectedCatalogItemsToInventory(idsToAdd)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF10B981),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("add_selected_items_to_inventory_button")
                    ) {
                        Text(
                            text = "ADD SELECTED ITEMS TO INVENTORY",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    // Dialog 0: Structured Report after ADD SELECTED ITEMS TO INVENTORY
    val invAddReport = uiState.bulkImportState.lastInventoryAddReport
    if (invAddReport != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissInventoryAddReport() },
            title = {
                Text("Add to Inventory Report", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Requested Items: ${invAddReport.requestedCount}", fontSize = 13.sp)
                    Text(
                        text = "✅ Added to Inventory: ${invAddReport.addedCount}",
                        color = AccentGreenDark,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "⏭ Skipped (Already in Inventory): ${invAddReport.skippedCount}",
                        color = Color(0xFFB45309),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    if (invAddReport.skippedItems.isNotEmpty()) {
                        Text(
                            text = "Skipped: " + invAddReport.skippedItems.take(5).joinToString(", ") { it.nameGu } +
                                if (invAddReport.skippedItems.size > 5) " (+${invAddReport.skippedItems.size - 5} more)" else "",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.dismissInventoryAddReport() },
                    modifier = Modifier.testTag("dismiss_inventory_add_report_button")
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Dialog 1: Confirm & Add Selected Item from Separate Item List to Inventory
    val pendingAdd = itemPendingAddToInventory
    if (pendingAdd != null) {
        ConfirmAddCatalogItemToInventoryDialog(
            catalogItem = pendingAdd,
            onDismiss = { itemPendingAddToInventory = null },
            onConfirmAdd = { qty, sell, cost ->
                viewModel.addCatalogItemToInventory(
                    catalogItem = pendingAdd,
                    stockQty = qty,
                    sellPrice = sell,
                    costPrice = cost
                )
                itemPendingAddToInventory = null
            }
        )
    }

    // Dialog 2:
    // - Clicking a Global/Default item (!isCustom) opens a read-safe "Add to My Inventory" form
    //   that stores customized values ONLY in the merchant's personal Inventory (`products`),
    //   NEVER modifying the Global or Default Item List.
    // - Clicking a Merchant Custom item (isCustom == true) allows UPDATE in-place or SAVE AS NEW.
    // - Clicking bottom "Add Item" creates a new custom catalog item.
    val activeTemplate = templateItemForNewCreate
    val isCloudGlobalTemplate = activeTemplate != null &&
        uiState.globalShopCatalogItems.any { it.id == activeTemplate.id }
    if (activeTemplate != null && isCloudGlobalTemplate) {
        val allowedCategories = ShopCategoryCatalog.buildItemCategoriesForShopType(
            shopType = registeredShopCategory,
            existingItemCategories = listOf(activeTemplate.category) + shopSubCategories,
            customInventoryCategories = customSubCategories,
            globalItemCategories = uiState.globalShopItemCategories,
            extraShopTypes = uiState.shopCategories
        )
        val resolvedTemplateTaxMeta = run {
            val matchingProd = shopInventoryProducts.firstOrNull { prod ->
                (!prod.catalogItemId.isNullOrBlank() && prod.catalogItemId == activeTemplate.id) ||
                    prod.nameGu.equals(activeTemplate.nameGu, ignoreCase = true) ||
                    (activeTemplate.nameEn.isNotBlank() && prod.nameEn.equals(activeTemplate.nameEn, ignoreCase = true))
            }
            matchingProd?.let { TaxCalculator.resolveProductMeta(it, uiState.productTaxMap) }
                ?: uiState.productTaxMap[ProductTaxMeta.buildNameKey(activeTemplate.nameGu, activeTemplate.category)]
        }
        val resolvedGst = activeTemplate.gstPercent.takeIf { it > 0.0 } ?: (resolvedTemplateTaxMeta?.gstPercent ?: 0.0)
        val resolvedTaxIncl = resolvedTemplateTaxMeta?.taxIncluded ?: activeTemplate.taxIncluded
        val resolvedHsn = activeTemplate.hsnCode.takeIf { it.isNotBlank() } ?: resolvedTemplateTaxMeta?.hsnCode.orEmpty()
        val resolvedSecUnit = activeTemplate.secondaryUnit.takeIf { it.isNotBlank() } ?: resolvedTemplateTaxMeta?.secondaryUnit.orEmpty()
        val resolvedConv = when {
            activeTemplate.conversionRate > 0.0 && activeTemplate.conversionRate != 1.0 -> activeTemplate.conversionRate
            resolvedTemplateTaxMeta != null && resolvedTemplateTaxMeta.conversionRate > 0.0 && resolvedTemplateTaxMeta.conversionRate != 1.0 -> resolvedTemplateTaxMeta.conversionRate
            else -> 1.0
        }
        val resolvedPhoto = activeTemplate.photoUri.takeIf { it.isNotBlank() } ?: resolvedTemplateTaxMeta?.photoUri.orEmpty()
        key("global_add_to_inv_${activeTemplate.id}") {
            RichAddItemDialog(
                title = when (strings.code) {
                    "gu" -> "મારી ઇન્વેન્ટરીમાં ઉમેરો"
                    "hi" -> "मेरी इन्वेंटरी में जोड़ें"
                    else -> "Add to My Inventory"
                },
                registeredShopCategory = registeredShopCategory,
                categories = allowedCategories,
                globalItemCategories = uiState.globalShopItemCategories,
                globalShopTypes = uiState.shopCategories,
                initialNameGu = activeTemplate.localizedName(strings.code),
                initialCategory = ShopCategoryCatalog.resolveItemCategoryForShopType(
                    activeTemplate.category,
                    registeredShopCategory,
                    uiState.globalShopItemCategories
                ),
                initialSellPrice = formatNumericField(activeTemplate.sellPrice),
                initialCostPrice = formatNumericField(activeTemplate.costPrice),
                initialStock = formatNumericField(activeTemplate.defaultStock).ifBlank { "10" },
                initialMinAlert = formatNumericField(activeTemplate.minStockAlert).ifBlank { "5" },
                initialUnit = activeTemplate.unit.ifBlank { "નંગ (pcs)" },
                showAlsoAddToInventoryToggle = false,
                initialAlsoAddToInventory = true,
                initialGstPercent = resolvedGst,
                initialTaxIncluded = resolvedTaxIncl,
                initialHsnCode = resolvedHsn,
                initialSecondaryUnit = resolvedSecUnit,
                initialConversionRate = resolvedConv,
                initialPhotoUri = resolvedPhoto,
                templateBannerText = when (strings.code) {
                    "gu" -> "ગ્લોબલ / ડિફોલ્ટ આઇટમ સુરક્ષિત છે — અહીં ફેરફાર ફક્ત તમારી પોતાની ઇન્વેન્ટરીમાં સેવ થશે"
                    "hi" -> "ग्लोबल / डिफ़ॉल्ट आइटम सुरक्षित है — बदलाव केवल आपकी निजी इन्वेंटरी में सेव होंगे"
                    else -> "Global / Default catalog item is read-only — changes save ONLY to your personal Inventory"
                },
                dialogTestTag = "add_global_to_inventory_dialog",
                nameInputTestTag = "add_global_to_inv_name_input",
                sellInputTestTag = "add_global_to_inv_sell_input",
                saveButtonTestTag = "save_global_to_inventory_button",
                isEditingExistingItem = false,
                existingItemNames = shopInventoryProducts.map { it.nameGu },
                onUpdateExisting = null,
                onAddCustomCategory = { catName ->
                    viewModel.addCustomInventoryCategory(catName, selectAsFilter = false)
                },
                onDismiss = {
                    templateItemForNewCreate = null
                },
                onSaveMultiple = { batch ->
                    val result = viewModel.addMerchantBatchProductsAndCatalogItems(
                        items = batch.map { it.copy(alsoAddToInventory = true) },
                        saveToCustomCatalog = false,
                        triggeringScreen = "SHOP_ITEM_LIST_TEMPLATE"
                    )
                    if (result.first) {
                        templateItemForNewCreate = null
                    }
                    result
                },
                onSave = { res ->
                    val customizedCopy = activeTemplate.copy(
                        nameGu = res.nameGu.trim().ifBlank { activeTemplate.nameGu },
                        nameEn = res.nameEn.trim().ifBlank { res.nameGu.trim().ifBlank { activeTemplate.nameEn } },
                        category = res.category.trim().ifBlank { activeTemplate.category },
                        sellPrice = res.sellPrice,
                        costPrice = res.costPrice,
                        unit = res.primaryUnit.ifBlank { activeTemplate.unit },
                        defaultStock = res.openingStock.takeIf { it > 0.0 } ?: activeTemplate.defaultStock,
                        minStockAlert = res.lowStockAlert,
                        gstPercent = res.gstPercent,
                        taxIncluded = res.taxIncluded,
                        hsnCode = res.hsnCode,
                        secondaryUnit = res.secondaryUnit,
                        conversionRate = res.conversionRate,
                        openingStockDateMillis = res.openingStockDateMillis,
                        photoUri = res.photoUri
                    )
                    viewModel.addCatalogItemToInventory(
                        catalogItem = customizedCopy,
                        stockQty = res.openingStock.takeIf { it >= 0.0 } ?: activeTemplate.defaultStock,
                        sellPrice = res.sellPrice,
                        costPrice = res.costPrice,
                        taxMeta = customizedCopy.toProductTaxMeta()
                    )
                    templateItemForNewCreate = null
                    true to customizedCopy.nameGu
                }
            )
        }
    } else if (isAddCatalogItemOpen || activeTemplate != null) {
        val allowedCategories = ShopCategoryCatalog.buildItemCategoriesForShopType(
            shopType = registeredShopCategory,
            existingItemCategories = listOfNotNull(activeTemplate?.category) + shopSubCategories,
            customInventoryCategories = customSubCategories,
            globalItemCategories = uiState.globalShopItemCategories,
            extraShopTypes = uiState.shopCategories
        )
        val resolvedTemplateTaxMeta = activeTemplate?.let { tpl ->
            val matchingProd = shopInventoryProducts.firstOrNull { prod ->
                (!prod.catalogItemId.isNullOrBlank() && prod.catalogItemId == tpl.id) ||
                    prod.nameGu.equals(tpl.nameGu, ignoreCase = true) ||
                    (tpl.nameEn.isNotBlank() && prod.nameEn.equals(tpl.nameEn, ignoreCase = true))
            }
            val fromMapByProd = matchingProd?.let { TaxCalculator.resolveProductMeta(it, uiState.productTaxMap) }
            val fromMapByName = uiState.productTaxMap[ProductTaxMeta.buildNameKey(tpl.nameGu, tpl.category)]
            fromMapByProd ?: fromMapByName
        }
        key(activeTemplate?.id ?: "new_blank_catalog_item_$prefillBarcodeForAdd") {
            AddCatalogItemDialog(
                registeredShopCategory = registeredShopCategory,
                categories = allowedCategories,
                globalItemCategories = uiState.globalShopItemCategories,
                globalShopTypes = uiState.shopCategories,
                templateItem = activeTemplate,
                templateTaxMeta = resolvedTemplateTaxMeta,
                initialBarcode = prefillBarcodeForAdd.ifBlank { activeTemplate?.barcode.orEmpty() },
                existingItemNames = (shopInventoryProducts.map { it.nameGu } + uiState.customCatalogItems.map { it.nameGu }).distinct(),
                onAddCustomCategory = { catName ->
                    viewModel.addCustomInventoryCategory(catName, selectAsFilter = false)
                },
                onDismiss = {
                    isAddCatalogItemOpen = false
                    templateItemForNewCreate = null
                    prefillBarcodeForAdd = ""
                },
                onSaveMultipleItems = { batch ->
                    val result = viewModel.addMerchantBatchProductsAndCatalogItems(
                        items = batch,
                        saveToCustomCatalog = true,
                        triggeringScreen = if (activeTemplate != null) "SHOP_ITEM_LIST_EDIT" else "SHOP_ITEM_LIST"
                    )
                    if (result.first) {
                        isAddCatalogItemOpen = false
                        templateItemForNewCreate = null
                        prefillBarcodeForAdd = ""
                    }
                    result
                },
                onUpdateExistingItem = activeTemplate?.let { existingTpl ->
                    { res ->
                        val (ok, msg) = viewModel.updateCustomCatalogItem(
                            itemId = existingTpl.id,
                            nameGu = res.nameGu,
                            nameEn = res.nameEn,
                            category = res.category,
                            sellPrice = res.sellPrice,
                            costPrice = res.costPrice,
                            unit = res.primaryUnit,
                            defaultStock = res.openingStock.takeIf { it > 0.0 } ?: existingTpl.defaultStock,
                            minStockAlert = res.lowStockAlert,
                            gstPercent = res.gstPercent,
                            taxIncluded = res.taxIncluded,
                            hsnCode = res.hsnCode,
                            secondaryUnit = res.secondaryUnit,
                            conversionRate = res.conversionRate,
                            openingStockDateMillis = res.openingStockDateMillis,
                            photoUri = res.photoUri
                        )
                        if (ok) {
                            isAddCatalogItemOpen = false
                            templateItemForNewCreate = null
                        } else if (msg.isNotBlank()) {
                            runCatching { Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                        }
                    }
                },
                onSaveItem = { nameGu, nameEn, category, sell, cost, unit, stock, minAlert, alsoAddInv, gstPercent, taxIncluded, hsnCode, secondaryUnit, conversionRate, openingDateMillis, photoUri, barcode ->
                    val result = viewModel.addCustomItemToCatalogList(
                        nameGu = nameGu,
                        nameEn = nameEn,
                        category = category,
                        sellPrice = sell,
                        costPrice = cost,
                        unit = unit,
                        defaultStock = stock,
                        minStockAlert = minAlert,
                        alsoAddToInventory = alsoAddInv,
                        gstPercent = gstPercent,
                        taxIncluded = taxIncluded,
                        hsnCode = hsnCode,
                        secondaryUnit = secondaryUnit,
                        conversionRate = conversionRate,
                        openingStockDateMillis = openingDateMillis,
                        photoUri = photoUri,
                        barcode = barcode
                    )
                    if (result.first) {
                        isAddCatalogItemOpen = false
                        templateItemForNewCreate = null
                        prefillBarcodeForAdd = ""
                    }
                    result
                }
            )
        }
    }

    if (showScannerTestDialog) {
        HardwareScannerTestDialog(
            isHardwareScannerConnected = isHardwareScannerConnected,
            onDismiss = { showScannerTestDialog = false }
        )
    }
}

@Composable
private fun ShopCatalogItemCard(
    item: ShopCatalogItem,
    photoUri: String = "",
    existingInventoryProduct: ProductItem?,
    canAdd: Boolean,
    canOpenDetails: Boolean = canAdd,
    isSelected: Boolean = false,
    onToggleSelect: (Boolean) -> Unit = {},
    onCreateNewFromItemClick: () -> Unit,
    onAddToInventoryClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val inStock = existingInventoryProduct != null

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) Color(0xFFF0FDF4) else Color.White
        ),
        border = BorderStroke(
            if (isSelected) 2.dp else 1.5.dp,
            when {
                isSelected -> BrandTealPrimary
                inStock -> Color(0xFF86EFAC)
                else -> CardBorderHighlightTeal
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = canOpenDetails) { onCreateNewFromItemClick() }
            .testTag("catalog_item_card_${item.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                if (canAdd) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = onToggleSelect,
                        colors = CheckboxDefaults.colors(checkedColor = BrandTealPrimary),
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .testTag("catalog_item_checkbox_${item.id}")
                    )
                }
                if (photoUri.isNotBlank()) {
                    ItemThumbnailAvatar(
                        photoUri = photoUri,
                        contentDescription = item.localizedName(strings.code),
                        size = 46.dp,
                        showAddPlaceholderWhenEmpty = false,
                        modifier = Modifier.testTag("catalog_item_photo_${item.id}")
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.localizedName(strings.code).toEnglishDigits(),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFF1F5F9)
                        ) {
                            Text(
                                text = strings.localizedShopCategory(item.category),
                                fontSize = 10.sp,
                                color = Color(0xFF475569),
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (item.isCustom) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = BrandTealLight
                            ) {
                                Text(
                                    text = strings.itemListCustomBadge,
                                    fontSize = 10.sp,
                                    color = BrandTealDark,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (item.gstPercent > 0.0) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFE0F2FE)
                            ) {
                                Text(
                                    text = "GST ${GstTaxCatalog.formatRate(item.gstPercent)}".toEnglishDigits(),
                                    fontSize = 10.sp,
                                    color = Color(0xFF0369A1),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (item.hsnCode.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFFEF3C7)
                            ) {
                                Text(
                                    text = "HSN ${item.hsnCode}".toEnglishDigits(),
                                    fontSize = 10.sp,
                                    color = Color(0xFFB45309),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                if (existingInventoryProduct != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFDCFCE7),
                        border = BorderStroke(1.dp, Color(0xFF86EFAC))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = AccentGreenDark,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${existingInventoryProduct.stock.toInt()} ${strings.localizedUnit(existingInventoryProduct.unit)}".toEnglishDigits(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = AccentGreenDark
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${strings.invSellLabel}: ${EnglishFormatters.intAmount(item.sellPrice)} • ${strings.localizedUnit(item.unit)}".toEnglishDigits(),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrandTealDark
                    )
                    Text(
                        text = "${strings.invCostLabel}: ${EnglishFormatters.intAmount(item.costPrice)}".toEnglishDigits(),
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                    if (canAdd) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                tint = Color(0xFF0A4DA2),
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = strings.itemListQuickNewChip,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF0A4DA2)
                            )
                        }
                    }
                }

                Button(
                    onClick = onAddToInventoryClick,
                    enabled = canAdd,
                    colors = appFilledButtonColors(
                        containerColor = if (inStock) AccentGreenDark else BrandTealPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .testTag("add_catalog_item_to_inventory_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.AddBox,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (inStock) strings.itemListAddMoreStockBtn else strings.itemListAddToInvBtn,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ConfirmAddCatalogItemToInventoryDialog(
    catalogItem: ShopCatalogItem,
    onDismiss: () -> Unit,
    onConfirmAdd: (stockQty: Double, sellPrice: Double, costPrice: Double) -> Unit
) {
    val strings = LocalAppStrings.current
    val fieldColors = appOutlinedTextFieldColors()
    var stockQtyText by remember(catalogItem) {
        mutableStateOf(
            if (catalogItem.defaultStock > 0) catalogItem.defaultStock.toInt().toString() else "10"
        )
    }
    var sellPriceText by remember(catalogItem) {
        mutableStateOf(catalogItem.sellPrice.toInt().toString())
    }
    var costPriceText by remember(catalogItem) {
        mutableStateOf(catalogItem.costPrice.toInt().toString())
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = ResponsiveDialogProperties
    ) {
        ResponsiveDialogContainer(maxWidth = 520.dp) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("confirm_add_catalog_to_inventory_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.itemListConfirmAddTitle,
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            color = BrandTealDark
                        )
                        Text(
                            text = catalogItem.localizedName(strings.code).toEnglishDigits(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = TextPrimary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                    }
                }

                OutlinedTextField(
                    value = stockQtyText,
                    onValueChange = { stockQtyText = it.toEnglishDigits().filter { c -> c in '0'..'9' || c == '.' } },
                    label = { Text("${strings.posQuantity} (${strings.localizedUnit(catalogItem.unit)})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("catalog_add_stock_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = sellPriceText,
                        onValueChange = { sellPriceText = it.toEnglishDigits().filter { c -> c in '0'..'9' || c == '.' } },
                        label = { Text(strings.posSellPrice) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = costPriceText,
                        onValueChange = { costPriceText = it.toEnglishDigits().filter { c -> c in '0'..'9' || c == '.' } },
                        label = { Text(strings.posCostPrice) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }

                Button(
                    onClick = {
                        val qty = stockQtyText.toDoubleOrNull() ?: catalogItem.defaultStock
                        val sell = sellPriceText.toDoubleOrNull() ?: catalogItem.sellPrice
                        val cost = costPriceText.toDoubleOrNull() ?: catalogItem.costPrice
                        onConfirmAdd(qty, sell, cost)
                    },
                    colors = appFilledButtonColors(containerColor = BrandTealPrimary),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = ResponsiveButtonContentPadding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("confirm_add_catalog_to_inventory_button")
                ) {
                    Text(
                        text = strings.itemListAddToInvBtn,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        }
    }
}

private fun formatNumericField(value: Double): String {
    if (value <= 0.0) return ""
    return if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
}

@Composable
private fun AddCatalogItemDialog(
    registeredShopCategory: String,
    categories: List<String>,
    globalItemCategories: List<GlobalShopItemCategory> = emptyList(),
    globalShopTypes: List<ShopCategoryOption> = emptyList(),
    templateItem: ShopCatalogItem? = null,
    templateTaxMeta: ProductTaxMeta? = null,
    initialBarcode: String = "",
    existingItemNames: List<String> = emptyList(),
    onAddCustomCategory: (String) -> Pair<Boolean, String>,
    onDismiss: () -> Unit,
    onSaveMultipleItems: ((List<com.MyPay.pos.ui.components.RichAddItemResult>) -> Pair<Boolean, String>)? = null,
    onUpdateExistingItem: ((com.MyPay.pos.ui.components.RichAddItemResult) -> Unit)? = null,
    onSaveItem: (
        nameGu: String,
        nameEn: String,
        category: String,
        sellPrice: Double,
        costPrice: Double,
        unit: String,
        defaultStock: Double,
        minStockAlert: Double,
        alsoAddToInventory: Boolean,
        gstPercent: Double,
        taxIncluded: Boolean,
        hsnCode: String,
        secondaryUnit: String,
        conversionRate: Double,
        openingStockDateMillis: Long,
        photoUri: String,
        barcode: String
    ) -> Pair<Boolean, String>
) {
    val strings = LocalAppStrings.current
    val resolvedGst = when {
        templateItem != null && templateItem.gstPercent > 0.0 -> templateItem.gstPercent
        templateTaxMeta != null && templateTaxMeta.gstPercent > 0.0 -> templateTaxMeta.gstPercent
        else -> 0.0
    }
    val resolvedTaxIncl = templateItem?.taxIncluded ?: templateTaxMeta?.taxIncluded ?: true
    val resolvedHsn = templateItem?.hsnCode?.takeIf { it.isNotBlank() }
        ?: templateTaxMeta?.hsnCode.orEmpty()
    val resolvedSecondaryUnit = templateItem?.secondaryUnit?.takeIf { it.isNotBlank() }
        ?: templateTaxMeta?.secondaryUnit.orEmpty()
    val resolvedConversion = when {
        templateItem != null && templateItem.conversionRate > 0.0 && templateItem.conversionRate != 1.0 -> templateItem.conversionRate
        templateTaxMeta != null && templateTaxMeta.conversionRate > 0.0 && templateTaxMeta.conversionRate != 1.0 -> templateTaxMeta.conversionRate
        else -> 1.0
    }
    val resolvedPhoto = templateItem?.photoUri?.takeIf { it.isNotBlank() }
        ?: templateTaxMeta?.photoUri.orEmpty()
    val isEditingExisting = templateItem != null && onUpdateExistingItem != null
    val editBannerText = if (templateItem != null) {
        when (strings.code) {
            "gu" -> "આઇટમ બદલવા 'અપડેટ કરો' દબાવો, અથવા નવી આઇટમ બનાવવા 'નવું સેવ કરો' દબાવો"
            "hi" -> "मौजूदा आइटम बदलने के लिए 'अपडेट करें' दबाएं, या नया बनाने के लिए 'नया सेव करें' दबाएं"
            else -> "Tap UPDATE to edit this item in place, or SAVE AS NEW to create a new item"
        }
    } else ""

    RichAddItemDialog(
        title = if (isEditingExisting) {
            when (strings.code) {
                "gu" -> "આઇટમ અપડેટ / નવું બનાવો"
                "hi" -> "आइटम अपडेट / नया बनाएं"
                else -> "Edit / Save Item"
            }
        } else {
            strings.itemListAddCustomTitle
        },
        registeredShopCategory = registeredShopCategory,
        categories = categories,
        globalItemCategories = globalItemCategories,
        globalShopTypes = globalShopTypes,
        initialNameGu = templateItem?.localizedName(strings.code).orEmpty(),
        initialCategory = ShopCategoryCatalog.resolveItemCategoryForShopType(
            templateItem?.category?.takeIf { it.isNotBlank() } ?: categories.firstOrNull().orEmpty(),
            registeredShopCategory,
            globalItemCategories
        ),
        initialSellPrice = templateItem?.let { formatNumericField(it.sellPrice) }.orEmpty(),
        initialCostPrice = templateItem?.let { formatNumericField(it.costPrice) }.orEmpty(),
        initialStock = templateItem?.let { formatNumericField(it.defaultStock).ifBlank { "10" } } ?: "10",
        initialMinAlert = templateItem?.let { formatNumericField(it.minStockAlert).ifBlank { "5" } } ?: "5",
        initialUnit = templateItem?.unit?.takeIf { it.isNotBlank() } ?: "નંગ (pcs)",
        showAlsoAddToInventoryToggle = true,
        initialAlsoAddToInventory = true,
        initialGstPercent = resolvedGst,
        initialTaxIncluded = resolvedTaxIncl,
        initialHsnCode = resolvedHsn,
        initialSecondaryUnit = resolvedSecondaryUnit,
        initialConversionRate = resolvedConversion,
        initialPhotoUri = resolvedPhoto,
        initialBarcode = initialBarcode.ifBlank { templateItem?.barcode.orEmpty() },
        templateBannerText = editBannerText,
        dialogTestTag = "add_catalog_item_dialog",
        nameInputTestTag = "add_catalog_item_name_input",
        sellInputTestTag = "add_catalog_item_sell_input",
        saveButtonTestTag = "save_catalog_item_button",
        updateButtonTestTag = "update_catalog_item_button",
        isEditingExistingItem = isEditingExisting,
        existingItemNames = existingItemNames,
        onUpdateExisting = onUpdateExistingItem,
        onAddCustomCategory = onAddCustomCategory,
        onDismiss = onDismiss,
        onSaveMultiple = onSaveMultipleItems,
        onSave = { res ->
            onSaveItem(
                res.nameGu,
                res.nameEn,
                res.category,
                res.sellPrice,
                res.costPrice,
                res.primaryUnit,
                res.openingStock.takeIf { it > 0.0 } ?: 10.0,
                res.lowStockAlert,
                res.alsoAddToInventory,
                res.gstPercent,
                res.taxIncluded,
                res.hsnCode,
                res.secondaryUnit,
                res.conversionRate,
                res.openingStockDateMillis,
                res.photoUri,
                res.barcode
            )
        }
    )
}
