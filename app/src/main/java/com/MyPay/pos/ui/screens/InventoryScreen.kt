package com.MyPay.pos.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.MyPay.pos.data.model.BatchProductAuditLogEntity
import com.MyPay.pos.data.model.BillItemsCodec
import com.MyPay.pos.data.model.BillingUnitCatalog
import com.MyPay.pos.data.model.CategoryDiscountCatalog
import com.MyPay.pos.data.model.GlobalShopItemCategory
import com.MyPay.pos.data.model.GstTaxCatalog
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.ProductTaxMeta
import com.MyPay.pos.data.model.ShopCategoryCatalog
import com.MyPay.pos.data.model.ShopCategoryOption
import com.MyPay.pos.data.model.TaxCalculator
import com.MyPay.pos.security.RbacPolicy
import com.MyPay.pos.ui.components.GoogleDriveBackupDialog
import com.MyPay.pos.ui.components.GoogleDriveRestoreDialog
import com.MyPay.pos.ui.components.ItemPhotoSourceDialog
import com.MyPay.pos.ui.components.ItemThumbnailAvatar
import com.MyPay.pos.ui.components.QuickRestockDialog
import com.MyPay.pos.ui.components.ResponsiveButtonContentPadding
import com.MyPay.pos.ui.components.ResponsiveDialogContainer
import com.MyPay.pos.ui.components.ResponsiveDialogProperties
import com.MyPay.pos.ui.components.RichAddItemDialog
import com.MyPay.pos.ui.components.RichAddItemResult
import com.MyPay.pos.ui.components.SafeModalCardDialog
import com.MyPay.pos.ui.components.SyncBackupShareHeaderActions
import com.MyPay.pos.ui.components.TopHeaderCircularActionButton
import com.MyPay.pos.ui.components.buildInventoryStockSummaryStatement
import com.MyPay.pos.ui.components.rememberItemPhotoPickerController
import com.MyPay.pos.util.safeStartActivity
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
import com.MyPay.pos.ui.theme.AlertRed
import com.MyPay.pos.ui.theme.AlertRedBg
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.CardBorderHighlightRed
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.BrandTealContainer
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealLight
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appDropdownMenuItemColors
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors
import com.MyPay.pos.ui.viewmodel.PosUiState
import com.MyPay.pos.ui.viewmodel.PosViewModel

@Composable
fun InventoryScreen(
    viewModel: PosViewModel,
    uiState: PosUiState,
    modifier: Modifier = Modifier,
    hardwareScannerConnectedOverride: Boolean? = null
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val products by viewModel.allProducts.collectAsState()
    val batchAuditLogs by viewModel.batchProductAuditLogs.collectAsState()
    val searchQuery = uiState.inventorySearchQuery
    var isAddCategoryDialogOpen by remember { mutableStateOf(false) }
    var photoTargetProduct by remember { mutableStateOf<ProductItem?>(null) }
    var pendingPhotoProduct by remember { mutableStateOf<ProductItem?>(null) }
    var editTargetProduct by remember { mutableStateOf<ProductItem?>(null) }
    var deleteTargetProduct by remember { mutableStateOf<ProductItem?>(null) }
    var showScannerTestDialog by remember { mutableStateOf(false) }
    var showBatchAuditLogDialog by remember { mutableStateOf(false) }
    var scannedNotFoundBarcode by remember { mutableStateOf<String?>(null) }
    val isHardwareScannerConnected = rememberHardwareScannerConnected(overrideValue = hardwareScannerConnectedOverride)
    val canEditProduct = uiState.hasPermission(RbacPolicy.PERM_PRODUCTS_UPDATE)
    val canDeleteProduct = uiState.hasPermission(RbacPolicy.PERM_PRODUCTS_DELETE)
    val canCreateProduct = uiState.hasPermission(RbacPolicy.PERM_PRODUCTS_CREATE)

    val inventoryPhotoPickerController = rememberItemPhotoPickerController { savedPath ->
        val target = pendingPhotoProduct
        if (target != null) {
            viewModel.updateProductPhoto(target, savedPath)
            pendingPhotoProduct = null
        }
    }

    val registeredShopCategory = uiState.merchantProfile.category
    val shopProducts = remember(products, registeredShopCategory, uiState.customInventoryCategories, uiState.globalShopItemCategories) {
        products.filter {
            ShopCategoryCatalog.belongsToRegisteredShop(
                productCategory = it.category,
                registeredShopCategory = registeredShopCategory,
                customSubCategories = uiState.customInventoryCategories,
                globalItemCategories = uiState.globalShopItemCategories
            )
        }
    }

    val shopSubCategories = remember(
        shopProducts,
        uiState.customInventoryCategories,
        uiState.globalShopItemCategories,
        uiState.shopCategories,
        registeredShopCategory
    ) {
        ShopCategoryCatalog.buildItemCategoriesForShopType(
            shopType = registeredShopCategory,
            existingItemCategories = shopProducts.map { it.category },
            customInventoryCategories = uiState.customInventoryCategories,
            globalItemCategories = uiState.globalShopItemCategories,
            extraShopTypes = uiState.shopCategories
        )
    }

    val effectiveSelectedCategory = remember(uiState.selectedInventoryCategory, shopSubCategories, registeredShopCategory) {
        val sel = uiState.selectedInventoryCategory
        if (sel == "ALL" ||
            sel.equals(registeredShopCategory, ignoreCase = true) ||
            shopSubCategories.any { it.equals(sel, ignoreCase = true) }
        ) {
            sel
        } else {
            "ALL"
        }
    }

    val lowStockCount = shopProducts.count { it.stock <= it.minStockAlert }

    val filteredProducts = shopProducts.filter {
        val matchesQuery = searchQuery.isBlank() ||
            it.nameGu.contains(searchQuery, ignoreCase = true) ||
            it.nameEn.contains(searchQuery, ignoreCase = true) ||
            it.category.contains(searchQuery, ignoreCase = true) ||
            it.barcode.contains(searchQuery, ignoreCase = true) ||
            it.itemCode.contains(searchQuery, ignoreCase = true) ||
            it.hsnCode.contains(searchQuery, ignoreCase = true)
        val matchesTab = when (uiState.inventoryFilterTab) {
            "LOW_STOCK" -> it.stock <= it.minStockAlert
            else -> true
        }
        val matchesCategory = when {
            effectiveSelectedCategory == "ALL" -> true
            effectiveSelectedCategory.equals(registeredShopCategory, ignoreCase = true) -> true
            else -> ShopCategoryCatalog.matchesCategory(
                productCategory = it.category,
                selectedCategory = effectiveSelectedCategory
            )
        }
        matchesQuery && matchesTab && matchesCategory
    }

    val blackTextFieldColors = appOutlinedTextFieldColors()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .focusable()
            .captureHardwareBarcodeScans(
                enabled = !uiState.isAddItemSheetOpen &&
                    editTargetProduct == null &&
                    deleteTargetProduct == null &&
                    !showScannerTestDialog,
                onBarcodeScanned = { scannedCode ->
                    val clean = HardwareBarcodeScanBuffer.normalizeBarcodeInput(scannedCode)
                    if (clean.isNotBlank()) {
                        viewModel.updateSearchQuery(clean)
                        val matched = viewModel.findProductByBarcode(clean)
                            ?: HardwareBarcodeScanBuffer.findMatchingProduct(shopProducts, clean)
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
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("inventory_screen_root")
    ) {
        // Header & Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.invTitle,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    color = BrandTealDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Start
                )
                Text(
                    text = "${shopProducts.size} ${strings.invTotalItems} • $lowStockCount ${strings.invLowStock}".toEnglishDigits(),
                    fontSize = 12.sp,
                    color = if (lowStockCount > 0) AlertRedDark else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Start
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            SyncBackupShareHeaderActions(
                syncTestTag = "supabase_sync_button",
                backupTestTag = "inventory_drive_backup_button",
                shareTestTag = "inventory_share_stock_button",
                onSyncClick = { viewModel.syncSupabaseNow() },
                onBackupClick = { viewModel.setDriveBackupModalOpen(true) },
                onShareClick = {
                    val summaryStatement = buildInventoryStockSummaryStatement(
                        merchantProfile = uiState.merchantProfile,
                        shopProducts = shopProducts,
                        strings = strings
                    )
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        putExtra(Intent.EXTRA_TEXT, summaryStatement)
                        type = "text/plain"
                    }
                    context.safeStartActivity(intent, fallbackChooserTitle = strings.txDetailShareWa)
                },
                leadingContent = {
                    if (isHardwareScannerConnected) {
                        HardwareScannerReadyBadge(
                            onClick = { showScannerTestDialog = true }
                        )
                    }
                    if (uiState.isAuthenticated && uiState.activeMembership != null) {
                        TopHeaderCircularActionButton(
                            icon = Icons.Default.History,
                            contentDescription = "Batch Creation Audit Log",
                            containerColor = Color(0xFF1D4ED8).copy(alpha = 0.12f),
                            iconTint = Color(0xFF1D4ED8),
                            testTag = "inventory_batch_audit_log_button",
                            onClick = { showBatchAuditLogDialog = true }
                        )
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Top Primary Creation Action Row: Open Shop Item List + Direct Multi-Brand / Pack Creator
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { viewModel.openItemListScreen() },
                colors = appFilledButtonColors(containerColor = BrandTealPrimary),
                shape = RoundedCornerShape(10.dp),
                contentPadding = ResponsiveButtonContentPadding,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .testTag("add_new_product_button")
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = strings.invAddItemBtn,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (canCreateProduct) {
                Button(
                    onClick = {
                        viewModel.setAddItemSheetOpen(
                            open = true,
                            startInMultiPack = true,
                            triggeringScreen = "INVENTORY"
                        )
                    },
                    colors = appFilledButtonColors(containerColor = Color(0xFF1D4ED8)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = ResponsiveButtonContentPadding,
                    modifier = Modifier
                        .weight(1.15f)
                        .heightIn(min = 44.dp)
                        .testTag("inventory_direct_multipack_button")
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "+ Multi-Brand / Pack",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // LOW STOCK REMINDER BANNER (Prominent alert with voice reminder button)
        if (lowStockCount > 0) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = AlertRedBg),
                border = BorderStroke(1.8.dp, CardBorderHighlightRed),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("low_stock_reminder_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(AlertRed.copy(alpha = 0.15f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = AlertRed,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "⚠️ ${strings.invLowStock} ($lowStockCount)".toEnglishDigits(),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                color = AlertRedDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = strings.msgLowStockSummary,
                                fontSize = 12.sp,
                                color = AlertRedDark.copy(alpha = 0.88f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Filter to view low stock items
                    Button(
                        onClick = { viewModel.setInventoryFilterTab("LOW_STOCK") },
                        colors = appFilledButtonColors(containerColor = AlertRedDark),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("filter_low_stock_button")
                    ) {
                        Text(
                            text = "${strings.invLowStock} ($lowStockCount)".toEnglishDigits(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }

        // Tabs Row: All & Low Stock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val tabs = listOf(
                "ALL" to "${strings.all} (${shopProducts.size})".toEnglishDigits(),
                "LOW_STOCK" to "⚠️ ${strings.invLowStock} ($lowStockCount)".toEnglishDigits()
            )
            tabs.forEach { (key, label) ->
                val isSelected = uiState.inventoryFilterTab == key
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) BrandTealPrimary else Color.White,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (isSelected) BrandTealPrimary else Color(0xFFCBD5E1)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { viewModel.setInventoryFilterTab(key) }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) Color.White else TextPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Registered Shop Type & Sub-Category Filter Bar (Zero other shop categories shown)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Registered Shop Type chip (Shows all items of the chosen shop)
            val allSelected = effectiveSelectedCategory == "ALL" ||
                effectiveSelectedCategory.equals(registeredShopCategory, ignoreCase = true)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (allSelected) BrandTealDark else Color.White,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (allSelected) BrandTealDark else Color(0xFFCBD5E1)
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { viewModel.setInventoryCategoryFilter("ALL") }
                    .testTag("inventory_category_chip_ALL")
            ) {
                Text(
                    text = "${strings.all} (${shopProducts.size})".toEnglishDigits(),
                    fontSize = 12.sp,
                    fontWeight = if (allSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (allSelected) Color.White else TextPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    maxLines = 1
                )
            }

            // 2. Add Custom Sub-Category chip for this Shop
            val canAddCat = uiState.hasPermission(RbacPolicy.PERM_PRODUCTS_CREATE) || uiState.hasPermission(RbacPolicy.PERM_SETTINGS_MANAGE)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = BrandTealLight,
                border = androidx.compose.foundation.BorderStroke(1.dp, BrandTealPrimary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = canAddCat) { isAddCategoryDialogOpen = true }
                    .testTag("add_custom_category_chip")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = strings.invAddCategoryTitle,
                        tint = BrandTealDark,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = strings.invAddCategoryBtn,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = BrandTealDark,
                        maxLines = 1
                    )
                }
            }

            // 2b. Category-wise Discount Settings chip
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFF0FDF4),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF86EFAC)),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { viewModel.setCategoryDiscountDialogOpen(true) }
                    .testTag("inventory_category_discount_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalOffer,
                        contentDescription = strings.manageCategoryDiscounts,
                        tint = AccentGreenDark,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.manageCategoryDiscounts,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = AccentGreenDark,
                        maxLines = 1
                    )
                }
            }

            // 3. Only sub-categories belonging strictly to this Registered Shop Type
            shopSubCategories.forEach { cat ->
                val selected = effectiveSelectedCategory.equals(cat, ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) BrandTealPrimary else Color.White,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (selected) BrandTealPrimary else Color(0xFFCBD5E1)
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { viewModel.setInventoryCategoryFilter(cat) }
                        .testTag("inventory_category_chip_$cat")
                ) {
                    Text(
                        text = strings.localizedShopCategory(cat),
                        fontSize = 12.sp,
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
            onValueChange = {
                viewModel.updateSearchQuery(it)
                if (it.isBlank()) scannedNotFoundBarcode = null
            },
            placeholder = { Text(strings.invSearchHint, fontSize = 13.sp) },
            leadingIcon = { Icon(imageVector = Icons.Default.Search, contentDescription = null, tint = BrandTealPrimary) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = {
                            viewModel.updateSearchQuery("")
                            scannedNotFoundBarcode = null
                        }) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                    if (!isHardwareScannerConnected) {
                        IconButton(
                            onClick = { showScannerTestDialog = true },
                            modifier = Modifier.testTag("inventory_scanner_test_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.QrCodeScanner,
                                contentDescription = "Test Hardware Scanner",
                                tint = BrandTealPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            },
            singleLine = true,
            colors = blackTextFieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("inventory_search_bar")
        )

        val missingInvBarcode = scannedNotFoundBarcode
        if (missingInvBarcode != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                border = BorderStroke(1.dp, Color(0xFFFCD34D)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inventory_scan_not_found_banner")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Barcode not found: $missingInvBarcode".toEnglishDigits(),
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
                                val codeToAdd = missingInvBarcode
                                scannedNotFoundBarcode = null
                                viewModel.openAddInventoryItemWithBarcode(codeToAdd)
                            },
                            colors = appFilledButtonColors(containerColor = BrandTealPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 42.dp)
                                .testTag("inventory_scan_add_new_item_button")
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

        // List of Inventory Items
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filteredProducts.isEmpty()) {
                item(key = "inventory_empty_item_list_prompt") {
                    InventoryEmptyStateNotice(
                        langCode = strings.code,
                        addItemLabel = strings.invAddItemBtn,
                        canCreateMultiPack = canCreateProduct
                    )
                }
            }
            items(filteredProducts, key = { it.id }) { item ->
                val isLowStock = item.stock <= item.minStockAlert
                val itemTaxMeta = TaxCalculator.resolveProductMeta(item, uiState.productTaxMap)
                val itemPhotoUri = itemTaxMeta?.photoUri.orEmpty()
                val canEditProductPhoto = uiState.hasPermission(RbacPolicy.PERM_PRODUCTS_UPDATE) ||
                    uiState.hasPermission(RbacPolicy.PERM_PRODUCTS_CREATE)

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(
                        1.8.dp,
                        if (isLowStock) CardBorderHighlightRed else CardBorderHighlightTeal
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inventory_item_${item.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        // Top Row: Item Thumbnail + Name & Category on Left, Stock Pill on Right
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ItemThumbnailAvatar(
                                photoUri = itemPhotoUri,
                                contentDescription = item.localizedName(strings.code),
                                size = 48.dp,
                                showAddPlaceholderWhenEmpty = canEditProductPhoto,
                                onClick = if (canEditProductPhoto) {
                                    { photoTargetProduct = item }
                                } else null,
                                modifier = Modifier.testTag("inventory_item_photo_${item.id}")
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.localizedName(strings.code).toEnglishDigits(),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                val catDiscountRule = CategoryDiscountCatalog.resolveRule(
                                    category = item.category,
                                    savedRules = uiState.categoryDiscountRules
                                )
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
                                            fontSize = 11.5.sp,
                                            color = Color(0xFF475569),
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (catDiscountRule.isDiscountEnabled && catDiscountRule.discountPercent > 0.0) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color(0xFFDCFCE7)
                                        ) {
                                            Text(
                                                text = "🏷️ ${BillItemsCodec.formatNumber(catDiscountRule.discountPercent)}% Off".toEnglishDigits(),
                                                fontSize = 11.5.sp,
                                                color = AccentGreenDark,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    val taxMeta = TaxCalculator.resolveProductMeta(item, uiState.productTaxMap)
                                    val resolvedGst = taxMeta?.gstPercent?.takeIf { it > 0.0 } ?: item.gstPercent
                                    val resolvedHsn = taxMeta?.hsnCode?.takeIf { it.isNotBlank() } ?: item.hsnCode
                                    if (resolvedGst > 0.0) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color(0xFFE0F2FE)
                                        ) {
                                            Text(
                                                text = "GST ${GstTaxCatalog.formatRate(resolvedGst)}".toEnglishDigits(),
                                                fontSize = 11.5.sp,
                                                color = Color(0xFF0369A1),
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (resolvedHsn.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color(0xFFFEF3C7)
                                        ) {
                                            Text(
                                                text = "HSN $resolvedHsn".toEnglishDigits(),
                                                fontSize = 11.5.sp,
                                                color = Color(0xFFB45309),
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (item.itemCode.isNotBlank() || item.barcode.isNotBlank() || item.openingStock > 0.0) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = buildList {
                                            if (item.itemCode.isNotBlank()) add("SKU: ${item.itemCode}")
                                            if (item.barcode.isNotBlank()) add("Barcode: ${item.barcode}")
                                            if (item.openingStock > 0.0) add("Open: ${item.openingStock.toInt()}")
                                            add("Min: ${item.minStockAlert.toInt()}")
                                        }.joinToString(" • ").toEnglishDigits(),
                                        fontSize = 11.5.sp,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            // Stock Availability Pill
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isLowStock) AlertRedBg else Color(0xFFF0FDF4),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (isLowStock) AlertRed.copy(alpha = 0.5f) else Color(0xFF86EFAC)
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(if (isLowStock) AlertRed else AccentGreenDark)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${BillItemsCodec.formatQuantity(item.stock)} ${strings.localizedUnit(item.unit)}".toEnglishDigits(),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp,
                                        color = if (isLowStock) AlertRedDark else AccentGreenDark
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF1F5F9)))
                        Spacer(modifier = Modifier.height(10.dp))

                        // Bottom Row: Price info on Left, Stepper & Quick Restock on Right
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "${strings.invSellLabel}: ",
                                    fontSize = 12.sp,
                                    color = TextSecondary,
                                    maxLines = 1
                                )
                                Text(
                                    text = EnglishFormatters.intAmount(item.sellPrice),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandTealDark,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${strings.invCostLabel}: ${EnglishFormatters.intAmount(item.costPrice)}",
                                    fontSize = 12.sp,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Stepper [-] / [+] and Quick Restock
                            val canAdjustStock = uiState.hasPermission(RbacPolicy.PERM_STOCK_MANAGE)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(
                                    onClick = { viewModel.adjustStock(item.id, -1.0) },
                                    enabled = canAdjustStock,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFF1F5F9))
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Remove,
                                        contentDescription = strings.invStockLabel,
                                        tint = Color(0xFF334155),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { viewModel.adjustStock(item.id, 1.0) },
                                    enabled = canAdjustStock,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(BrandTealPrimary)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = strings.invQuickRestock,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                // Restock Dialog Button
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = BrandTealPrimary.copy(alpha = 0.1f),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, BrandTealPrimary.copy(alpha = 0.3f)),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = canAdjustStock) { viewModel.setQuickRestockModalOpen(true, item) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = null,
                                            tint = BrandTealDark,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Text(
                                            text = strings.invQuickRestock,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = BrandTealDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                // Edit Item Button (RBAC gated)
                                if (canEditProduct) {
                                    IconButton(
                                        onClick = { editTargetProduct = item },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("edit_inventory_item_${item.id}")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFF1F5F9))
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = "${strings.edit} ${item.localizedName(strings.code)}",
                                                tint = BrandTealDark,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                // Delete / Remove Item Button (RBAC gated)
                                if (canDeleteProduct) {
                                    IconButton(
                                        onClick = { deleteTargetProduct = item },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("delete_inventory_item_${item.id}")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(AlertRedBg)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "${strings.delete} ${item.localizedName(strings.code)}",
                                                tint = AlertRedDark,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Low-Stock Alert Badge
                        if (isLowStock) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(AlertRedBg)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = AlertRed,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "⚠️ ${strings.invLowBadge}: ${item.stock.toInt()} ${strings.localizedUnit(item.unit)} (${strings.invAlertTrigger}: ${item.minStockAlert.toInt()})".toEnglishDigits(),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AlertRedDark
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Quick Restock Dialog
    if (uiState.isQuickRestockModalOpen) {
        QuickRestockDialog(
            isOpen = uiState.isQuickRestockModalOpen,
            product = uiState.selectedProductForRestock,
            onDismiss = { viewModel.setQuickRestockModalOpen(false) },
            onConfirmRestock = { id, addQty -> viewModel.quickRestock(id, addQty) }
        )
    }

    // Google Drive Backup Dialog
    if (uiState.isDriveBackupModalOpen) {
        GoogleDriveBackupDialog(
            isOpen = uiState.isDriveBackupModalOpen,
            viewModel = viewModel,
            onDismiss = { viewModel.setDriveBackupModalOpen(false) }
        )
    }

    // Google Drive Restore Dialog
    if (uiState.isDriveRestoreModalOpen) {
        GoogleDriveRestoreDialog(
            isOpen = uiState.isDriveRestoreModalOpen,
            viewModel = viewModel,
            onDismiss = { viewModel.setDriveRestoreModalOpen(false) }
        )
    }

    // Add Item Dialog Sheet (Item Categories strictly separated from Shop Type)
    if (uiState.isAddItemSheetOpen) {
        val addCategories = shopSubCategories.ifEmpty {
            ShopCategoryCatalog.defaultItemCategoriesForShopType(
                shopType = registeredShopCategory,
                globalItemCategories = uiState.globalShopItemCategories
            )
        }
        androidx.compose.runtime.key(uiState.pendingAddItemMultiPack, uiState.pendingAddItemBarcode) {
            AddProductDialog(
                categories = addCategories,
                registeredShopCategory = registeredShopCategory,
                globalItemCategories = uiState.globalShopItemCategories,
                globalShopTypes = uiState.shopCategories,
                initialBarcode = uiState.pendingAddItemBarcode,
                initialMultiPackEnabled = uiState.pendingAddItemMultiPack,
                hasMerchantTaxData = uiState.merchantProfile.gstNumber.isNotBlank() ||
                    (uiState.storeTaxConfig.isGstEnabled && uiState.storeTaxConfig.defaultGstPercent > 0.0),
                existingItemNames = products.map { it.nameGu },
                onAddCustomCategory = { newCatName ->
                    viewModel.addCustomInventoryCategory(newCatName, selectAsFilter = false)
                },
                onDismiss = { viewModel.setAddItemSheetOpen(false) },
                onAddProduct = { newProduct -> viewModel.addNewProduct(newProduct) },
                onAddProductWithTaxMeta = { newProduct, taxMeta -> viewModel.addNewProduct(newProduct, taxMeta) },
                onSaveMultiple = { batch ->
                    viewModel.addMerchantBatchProductsAndCatalogItems(
                        items = batch,
                        saveToCustomCatalog = false,
                        triggeringScreen = uiState.pendingAddItemTriggerScreen.ifBlank { "INVENTORY" }
                    )
                }
            )
        }
    }

    if (showBatchAuditLogDialog && uiState.isAuthenticated && uiState.activeMembership != null) {
        BatchProductAuditLogDialog(
            logs = batchAuditLogs,
            onDismiss = { showBatchAuditLogDialog = false }
        )
    }

    // Add Custom Shop / Inventory Category Dialog
    if (isAddCategoryDialogOpen) {
        AddCustomCategoryDialog(
            textFieldColors = blackTextFieldColors,
            onDismiss = { isAddCategoryDialogOpen = false },
            onSaveCategory = { newName ->
                val result = viewModel.addCustomInventoryCategory(newName, selectAsFilter = true)
                if (result.first) {
                    isAddCategoryDialogOpen = false
                }
                result
            }
        )
    }

    // Update Existing Inventory Item Photo (Camera Capture / Gallery Picker / Remove)
    val activePhotoProduct = photoTargetProduct
    if (activePhotoProduct != null) {
        val currentPhotoUri = TaxCalculator.resolveProductMeta(activePhotoProduct, uiState.productTaxMap)?.photoUri.orEmpty()
        ItemPhotoSourceDialog(
            hasExistingPhoto = currentPhotoUri.isNotBlank(),
            itemTitle = activePhotoProduct.localizedName(strings.code),
            onTakePhoto = {
                pendingPhotoProduct = activePhotoProduct
                inventoryPhotoPickerController.launchCamera()
            },
            onPickGallery = {
                pendingPhotoProduct = activePhotoProduct
                inventoryPhotoPickerController.launchGallery()
            },
            onRemovePhoto = if (currentPhotoUri.isNotBlank()) {
                { viewModel.updateProductPhoto(activePhotoProduct, "") }
            } else null,
            onDismiss = { photoTargetProduct = null }
        )
    }

    // Edit Inventory Item Dialog (includes Remove / Delete Item action when permitted)
    val activeEditProduct = editTargetProduct
    if (activeEditProduct != null) {
        EditInventoryItemDialog(
            product = activeEditProduct,
            canDelete = canDeleteProduct,
            textFieldColors = blackTextFieldColors,
            onSave = { updated ->
                viewModel.updateProduct(updated)
                editTargetProduct = null
            },
            onRequestDelete = { target ->
                editTargetProduct = null
                deleteTargetProduct = target
            },
            onDismiss = { editTargetProduct = null }
        )
    }

    // Remove Item Confirmation Dialog (Safe delete preserving bills, invoices & ledger history)
    val activeDeleteProduct = deleteTargetProduct
    if (activeDeleteProduct != null) {
        ConfirmDeleteInventoryItemDialog(
            product = activeDeleteProduct,
            onConfirmDelete = {
                viewModel.deleteInventoryItem(activeDeleteProduct)
                deleteTargetProduct = null
            },
            onDismiss = { deleteTargetProduct = null }
        )
    }

    if (showScannerTestDialog) {
        HardwareScannerTestDialog(
            isHardwareScannerConnected = isHardwareScannerConnected,
            onDismiss = { showScannerTestDialog = false }
        )
    }
}

@Composable
private fun ConfirmDeleteInventoryItemDialog(
    product: ProductItem,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val stockDisplay = "${BillItemsCodec.formatQuantity(product.stock)} ${strings.localizedUnit(product.unit)}".toEnglishDigits()

    SafeModalCardDialog(
        onDismissRequest = onDismiss,
        maxWidth = 480.dp
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.8.dp, CardBorderHighlightRed),
            elevation = CardDefaults.cardElevation(defaultElevation = 14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("confirm_delete_inventory_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(AlertRedBg)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = AlertRedDark,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Remove Item from Inventory?",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = AlertRedDark
                        )
                        Text(
                            text = product.localizedName(strings.code).toEnglishDigits(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.close,
                            tint = TextSecondary
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.invStockLabel}:",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextSecondary
                        )
                        Text(
                            text = stockDisplay,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = BrandTealDark
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF0FDF4),
                    border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Past bills, invoices, and ledger records will remain completely unaffected.",
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AccentGreenDark,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        colors = appOutlinedButtonColors(contentColor = TextPrimary),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("cancel_delete_inventory_button")
                    ) {
                        Text(
                            text = strings.cancel,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }

                    Button(
                        onClick = onConfirmDelete,
                        colors = appFilledButtonColors(containerColor = AlertRedDark),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 48.dp)
                            .testTag("confirm_delete_inventory_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Remove Item",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditInventoryItemDialog(
    product: ProductItem,
    canDelete: Boolean,
    textFieldColors: androidx.compose.material3.TextFieldColors,
    onSave: (ProductItem) -> Unit,
    onRequestDelete: (ProductItem) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    var nameGu by remember(product.id) { mutableStateOf(product.nameGu) }
    var nameEn by remember(product.id) { mutableStateOf(product.nameEn) }
    var sellPriceText by remember(product.id) { mutableStateOf(BillItemsCodec.formatNumber(product.sellPrice)) }
    var costPriceText by remember(product.id) { mutableStateOf(BillItemsCodec.formatNumber(product.costPrice)) }
    var stockText by remember(product.id) { mutableStateOf(BillItemsCodec.formatQuantity(product.stock)) }
    var minAlertText by remember(product.id) { mutableStateOf(BillItemsCodec.formatQuantity(product.minStockAlert)) }
    val globalUnitOptions = remember(product.unit) {
        val trimmedCurrent = product.unit.trim()
        val standard = BillingUnitCatalog.standardBillingUnits
        if (trimmedCurrent.isNotBlank() && standard.none { it.equals(trimmedCurrent, ignoreCase = true) }) {
            listOf(trimmedCurrent) + standard
        } else {
            standard
        }
    }
    var unitText by remember(product.id) {
        val trimmed = product.unit.trim()
        val matched = globalUnitOptions.firstOrNull { it.equals(trimmed, ignoreCase = true) }
            ?: trimmed.ifBlank { globalUnitOptions.first() }
        mutableStateOf(matched)
    }
    var unitDropdownExpanded by remember(product.id) { mutableStateOf(false) }

    SafeModalCardDialog(
        onDismissRequest = onDismiss,
        maxWidth = 520.dp
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.8.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("edit_inventory_item_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${strings.edit} • ${product.localizedName(strings.code)}".toEnglishDigits(),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = BrandTealDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                    }
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = nameGu,
                        onValueChange = { nameGu = it },
                        label = { Text(strings.posProductName, fontSize = 12.sp) },
                        singleLine = true,
                        colors = textFieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = nameEn,
                        onValueChange = { nameEn = it },
                        label = { Text("English Name", fontSize = 12.sp) },
                        singleLine = true,
                        colors = textFieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = sellPriceText,
                            onValueChange = { sellPriceText = it.toEnglishDigits().filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(strings.invSellLabel, fontSize = 12.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = textFieldColors,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = costPriceText,
                            onValueChange = { costPriceText = it.toEnglishDigits().filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(strings.invCostLabel, fontSize = 12.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = textFieldColors,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = stockText,
                            onValueChange = { stockText = it.toEnglishDigits().filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(strings.invStockLabel, fontSize = 12.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = textFieldColors,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = minAlertText,
                            onValueChange = { minAlertText = it.toEnglishDigits().filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(strings.invAlertTrigger, fontSize = 12.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = textFieldColors,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    ExposedDropdownMenuBox(
                        expanded = unitDropdownExpanded,
                        onExpandedChange = { unitDropdownExpanded = !unitDropdownExpanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = strings.localizedUnit(unitText),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(strings.posUnit, fontSize = 12.sp) },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitDropdownExpanded)
                            },
                            singleLine = true,
                            colors = textFieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .testTag("edit_inventory_unit_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = unitDropdownExpanded,
                            onDismissRequest = { unitDropdownExpanded = false }
                        ) {
                            globalUnitOptions.forEachIndexed { idx, unitOption ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = strings.localizedUnit(unitOption),
                                            fontSize = 13.sp,
                                            fontWeight = if (unitOption.equals(unitText, ignoreCase = true)) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Normal
                                            },
                                            color = if (unitOption.equals(unitText, ignoreCase = true)) {
                                                BrandTealDark
                                            } else {
                                                TextPrimary
                                            }
                                        )
                                    },
                                    onClick = {
                                        unitText = unitOption
                                        unitDropdownExpanded = false
                                    },
                                    modifier = Modifier.testTag("edit_inventory_unit_option_$idx")
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            colors = appOutlinedButtonColors(contentColor = TextPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(text = strings.cancel, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Button(
                            onClick = {
                                val cleanGu = nameGu.trim().ifBlank { product.nameGu }
                                val cleanEn = nameEn.trim().ifBlank { cleanGu }
                                onSave(
                                    product.copy(
                                        nameGu = cleanGu,
                                        nameEn = cleanEn,
                                        sellPrice = sellPriceText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: product.sellPrice,
                                        costPrice = costPriceText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: product.costPrice,
                                        stock = stockText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: product.stock,
                                        minStockAlert = minAlertText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: product.minStockAlert,
                                        unit = unitText.trim().ifBlank { product.unit }
                                    )
                                )
                            },
                            colors = appFilledButtonColors(containerColor = BrandTealPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("edit_inventory_save_button")
                        ) {
                            Text(text = strings.save, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color.White)
                        }
                    }

                    if (canDelete) {
                        OutlinedButton(
                            onClick = { onRequestDelete(product) },
                            colors = appOutlinedButtonColors(contentColor = AlertRedDark),
                            border = BorderStroke(1.2.dp, CardBorderHighlightRed),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("edit_dialog_delete_inventory_item_${product.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = null,
                                tint = AlertRedDark,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Remove Item",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = AlertRedDark
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddCustomCategoryDialog(
    textFieldColors: androidx.compose.material3.TextFieldColors,
    onDismiss: () -> Unit,
    onSaveCategory: (String) -> Pair<Boolean, String>
) {
    val strings = LocalAppStrings.current
    var categoryName by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = ResponsiveDialogProperties
    ) {
        ResponsiveDialogContainer(maxWidth = 500.dp) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("add_custom_category_dialog")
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
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.Category,
                            contentDescription = null,
                            tint = BrandTealPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = strings.invAddCategoryTitle,
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp,
                                color = BrandTealDark
                            )
                            Text(
                                text = strings.invAddCategoryHint,
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                    }
                }

                OutlinedTextField(
                    value = categoryName,
                    onValueChange = {
                        categoryName = it
                        errorMsg = null
                    },
                    label = { Text(strings.authCategoryLabel) },
                    placeholder = { Text(strings.invAddCategoryHint) },
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_category_name_input")
                )

                if (errorMsg != null) {
                    Text(
                        text = "❌ $errorMsg",
                        color = AlertRedDark,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = {
                        val (ok, msg) = onSaveCategory(categoryName)
                        if (!ok) {
                            errorMsg = msg
                        }
                    },
                    colors = appFilledButtonColors(containerColor = BrandTealPrimary),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = ResponsiveButtonContentPadding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("save_custom_category_button")
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${strings.add} & ${strings.save}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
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

@Composable
fun AddProductDialog(
    categories: List<String> = ShopCategoryCatalog.defaultItemCategoriesForShopType(""),
    onAddCustomCategory: (String) -> Pair<Boolean, String> = { true to it.trim() },
    onDismiss: () -> Unit,
    onAddProduct: (ProductItem) -> Unit,
    registeredShopCategory: String = "",
    globalItemCategories: List<GlobalShopItemCategory> = emptyList(),
    globalShopTypes: List<ShopCategoryOption> = emptyList(),
    initialBarcode: String = "",
    initialMultiPackEnabled: Boolean = false,
    hasMerchantTaxData: Boolean = false,
    existingItemNames: List<String> = emptyList(),
    onAddProductWithTaxMeta: ((ProductItem, ProductTaxMeta) -> Unit)? = null,
    onSaveMultiple: ((List<RichAddItemResult>) -> Pair<Boolean, String>)? = null
) {
    val strings = LocalAppStrings.current
    val resolvedCategories = remember(categories, registeredShopCategory, globalItemCategories, globalShopTypes) {
        val combined = categories + ShopCategoryCatalog.defaultItemCategoriesForShopType(
            shopType = registeredShopCategory,
            globalItemCategories = globalItemCategories
        )
        val safe = combined.map { it.trim() }.filter {
            it.isNotBlank() &&
                !it.equals(registeredShopCategory.trim(), ignoreCase = true) &&
                !ShopCategoryCatalog.matchesShopTypeIdentifier(it, registeredShopCategory) &&
                !ShopCategoryCatalog.isShopTypeLabel(it, globalShopTypes)
        }.distinct()
        safe.ifEmpty { ShopCategoryCatalog.defaultItemCategoriesForShopType(registeredShopCategory, globalItemCategories) }
    }
    RichAddItemDialog(
        title = strings.addItemTitle,
        registeredShopCategory = registeredShopCategory,
        categories = resolvedCategories,
        globalItemCategories = globalItemCategories,
        globalShopTypes = globalShopTypes,
        initialCategory = ShopCategoryCatalog.resolveItemCategoryForShopType(
            resolvedCategories.firstOrNull().orEmpty(),
            registeredShopCategory,
            globalItemCategories
        ),
        initialUnit = "કિલો (kg)",
        initialBarcode = initialBarcode,
        initialMultiPackEnabled = initialMultiPackEnabled,
        hasMerchantTaxData = hasMerchantTaxData,
        existingItemNames = existingItemNames,
        showAlsoAddToInventoryToggle = false,
        dialogTestTag = "add_product_dialog",
        nameInputTestTag = "add_product_name_input",
        sellInputTestTag = "add_product_sell_input",
        saveButtonTestTag = "save_product_button",
        onAddCustomCategory = onAddCustomCategory,
        onDismiss = onDismiss,
        onSaveMultiple = onSaveMultiple,
        onSave = { res ->
            val product = ProductItem(
                nameGu = res.nameGu,
                nameEn = res.nameEn,
                category = res.category,
                sellPrice = res.sellPrice,
                costPrice = res.costPrice,
                stock = res.openingStock,
                unit = res.primaryUnit,
                minStockAlert = res.lowStockAlert,
                barcode = res.barcode
            )
            val taxMeta = ProductTaxMeta(
                itemKey = ProductTaxMeta.buildNameKey(res.nameGu, res.category),
                productId = 0L,
                gstPercent = res.gstPercent,
                taxIncluded = res.taxIncluded,
                hsnCode = res.hsnCode,
                primaryUnit = res.primaryUnit,
                secondaryUnit = res.secondaryUnit,
                conversionRate = res.conversionRate,
                openingStockDateMillis = res.openingStockDateMillis,
                photoUri = res.photoUri
            )
            if (onAddProductWithTaxMeta != null) {
                onAddProductWithTaxMeta(product, taxMeta)
            } else {
                onAddProduct(product)
            }
            true to res.nameGu
        }
    )
}

@Composable
private fun BatchProductAuditLogDialog(
    logs: List<BatchProductAuditLogEntity>,
    onDismiss: () -> Unit
) {
    val dateFormatter = remember {
        java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.ENGLISH)
    }
    SafeModalCardDialog(
        onDismissRequest = onDismiss,
        maxWidth = 520.dp
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.2.dp, Color(0xFFDBEAFE)),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .testTag("batch_audit_log_dialog"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Batch Creation Audit Log",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = BrandTealDark
                    )
                    Text(
                        text = "Local SQLite • Merchant Private",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF1D4ED8)
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_batch_audit_log_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close audit log",
                        tint = TextSecondary
                    )
                }
            }

            HorizontalDivider(color = Color(0xFFE2E8F0))

            if (logs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No batch product creations logged yet.",
                        fontSize = 13.sp,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .testTag("batch_audit_log_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(logs, key = { it.id }) { log ->
                        val screenLabel = when (log.triggeringScreen.uppercase(java.util.Locale.ENGLISH)) {
                            "INVENTORY" -> "Inventory"
                            "SHOP_ITEM_LIST" -> "Shop Item List"
                            "SHOP_ITEM_LIST_EDIT" -> "Shop Item List (Edit)"
                            "SHOP_ITEM_LIST_TEMPLATE" -> "Shop Item List (Template)"
                            "POS_BUY_MODAL" -> "Purchase / Stock-In"
                            else -> log.triggeringScreen.ifBlank { "Inventory" }
                        }
                        val formattedTs = dateFormatter.format(java.util.Date(log.createdAt)).toEnglishDigits()
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("batch_audit_log_row_${log.id}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFFDBEAFE)
                                    ) {
                                        Text(
                                            text = "+${log.variantsCreated} variants",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF1D4ED8),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = BrandTealLight
                                    ) {
                                        Text(
                                            text = screenLabel,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = BrandTealDark,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                if (log.itemSummary.isNotBlank()) {
                                    Text(
                                        text = log.itemSummary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = formattedTs,
                                    fontSize = 11.5.sp,
                                    color = TextSecondary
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

@Composable
private fun InventoryEmptyStateNotice(
    langCode: String,
    addItemLabel: String,
    canCreateMultiPack: Boolean
) {
    val guidanceText = when (langCode) {
        "gu" -> if (canCreateMultiPack) {
            "હજુ કોઈ સ્ટોક આઇટમ નથી. ઉપર '$addItemLabel' અથવા '+ Multi-Brand / Pack' પર ટેપ કરીને આઇટમ ઉમેરો."
        } else {
            "હજુ કોઈ સ્ટોક આઇટમ નથી. ઉપર '$addItemLabel' પર ટેપ કરીને આઇટમ ઉમેરો."
        }
        "hi" -> if (canCreateMultiPack) {
            "अभी कोई स्टॉक आइटम नहीं है। ऊपर '$addItemLabel' या '+ Multi-Brand / Pack' पर टैप करके आइटम जोड़ें।"
        } else {
            "अभी कोई स्टॉक आइटम नहीं है। ऊपर '$addItemLabel' पर टैप करके आइटम जोड़ें।"
        }
        else -> if (canCreateMultiPack) {
            "No items in inventory yet. Tap $addItemLabel or + Multi-Brand above to add your first item."
        } else {
            "No items in inventory yet. Tap $addItemLabel above to add your first item."
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp)
            .testTag("inventory_empty_state_notice"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.ListAlt,
            contentDescription = null,
            tint = TextSecondary.copy(alpha = 0.55f),
            modifier = Modifier.size(32.dp)
        )
        Text(
            text = guidanceText,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
    }
}
