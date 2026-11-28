package com.MyPay.pos.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.MyPay.pos.data.model.BillLineItem
import com.MyPay.pos.data.model.BillingUnitCatalog
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.ShopCategoryCatalog
import com.MyPay.pos.data.model.SupplierEntity
import com.MyPay.pos.ui.localization.EnglishFormatters
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentBlueBuy
import com.MyPay.pos.ui.theme.AccentBlueDark
import com.MyPay.pos.ui.theme.CardBorderHighlightBlue
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appDropdownMenuItemColors
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosBuyModal(
    isOpen: Boolean,
    existingProducts: List<ProductItem>,
    savedSuppliers: List<SupplierEntity> = emptyList(),
    availableCategories: List<String> = ShopCategoryCatalog.defaultCategoryNames,
    onAddCustomCategory: (String) -> Pair<Boolean, String> = { true to it.trim() },
    onPhoneBookUnavailable: () -> Unit = {},
    onOpenMultiPackCreator: (() -> Unit)? = null,
    onStockIn: (
        productName: String,
        category: String,
        costPrice: Double,
        sellPrice: Double,
        quantity: Double,
        unit: String,
        existingProductId: Long?,
        supplierName: String,
        supplierPhone: String,
        notes: String,
        supplierId: Long?,
        isCreditPurchase: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    if (!isOpen) return
    val strings = LocalAppStrings.current

    var isSelectingExisting by remember { mutableStateOf(existingProducts.isNotEmpty()) }
    var selectedProduct by remember { mutableStateOf(existingProducts.firstOrNull()) }
    var expandedDropdown by remember { mutableStateOf(false) }

    var supplierNameInput by remember(isOpen) { mutableStateOf("") }
    var supplierPhoneInput by remember(isOpen) { mutableStateOf("") }
    var selectedSupplierId by remember(isOpen) { mutableStateOf<Long?>(null) }
    var isCreditPurchase by remember(isOpen) { mutableStateOf(false) }
    var supplierNotesInput by remember(isOpen) { mutableStateOf("") }
    var supplierDropdownExpanded by remember { mutableStateOf(false) }

    val activeSuppliers = remember(savedSuppliers) { savedSuppliers.filter { it.isActive } }
    val launchPhonePicker = rememberPhoneBookPickerLauncher(
        onContactPicked = { picked ->
            if (picked.name.isNotBlank()) supplierNameInput = picked.name
            if (picked.phone.isNotBlank()) supplierPhoneInput = picked.phone
            selectedSupplierId = null
        },
        onUnavailable = onPhoneBookUnavailable
    )

    var customName by remember { mutableStateOf("") }
    var customCategory by remember { mutableStateOf(availableCategories.firstOrNull() ?: ShopCategoryCatalog.defaultCategoryNames.first()) }
    var categoryDropdownExpanded by remember { mutableStateOf(false) }
    var showInlineCategoryAdd by remember { mutableStateOf(false) }
    var inlineCategoryInput by remember { mutableStateOf("") }
    var purchasePriceInput by remember { mutableStateOf(selectedProduct?.costPrice?.toInt()?.toString() ?: "38") }
    var sellPriceInput by remember { mutableStateOf(selectedProduct?.sellPrice?.toInt()?.toString() ?: "44") }
    var quantityInput by remember { mutableStateOf("25") }
    var unitInput by remember { mutableStateOf(selectedProduct?.unit ?: "kg") }

    val resolvedPurchaseQty = remember(quantityInput, unitInput) {
        BillingUnitCatalog.parseManualQuantity(quantityInput, unitInput)
    }
    val effectivePurchaseBaseQty = resolvedPurchaseQty?.baseQuantity ?: (quantityInput.toDoubleOrNull() ?: 0.0)
    val calculatedTotal = BillingUnitCatalog.calculateLineTotal(
        baseUnitPrice = purchasePriceInput.toDoubleOrNull() ?: 0.0,
        baseQuantity = effectivePurchaseBaseQty
    )

    val blackTextFieldColors = appOutlinedTextFieldColors(
        accentColor = AccentBlueBuy,
        labelAccentColor = AccentBlueDark
    )

    SafeModalCardDialog(
        onDismissRequest = onDismiss
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightBlue),
            elevation = CardDefaults.cardElevation(defaultElevation = 14.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("pos_buy_modal")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Pinned Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 10.dp),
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
                                .background(AccentBlueBuy.copy(alpha = 0.15f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddBusiness,
                                contentDescription = null,
                                tint = AccentBlueBuy,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = strings.posBuyModalTitle,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                lineHeight = 18.sp,
                                color = AccentBlueDark,
                                textAlign = TextAlign.Start,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = strings.posSaveStockInBtn,
                                fontSize = 11.sp,
                                color = TextSecondary,
                                textAlign = TextAlign.Start,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                    }
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Scrollable Middle Form Fields
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {

                // Supplier Selection (Saved Suppliers Dropdown + Quick Chips + Phone Book + Editable Fields)
                if (activeSuppliers.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = supplierDropdownExpanded,
                        onExpandedChange = { supplierDropdownExpanded = !supplierDropdownExpanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val selectedLabel = activeSuppliers.firstOrNull {
                            it.name.equals(supplierNameInput.trim(), ignoreCase = true)
                        }?.let { s ->
                            if (s.phone.isNotBlank()) "${s.name} (${s.phone})" else s.name
                        } ?: strings.selectSavedSupplierHint
                        OutlinedTextField(
                            value = selectedLabel.toEnglishDigits(),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(strings.selectSavedSupplierHint, fontSize = 11.sp) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = supplierDropdownExpanded) },
                            colors = blackTextFieldColors,
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .testTag("buy_saved_supplier_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = supplierDropdownExpanded,
                            onDismissRequest = { supplierDropdownExpanded = false },
                            containerColor = Color.White
                        ) {
                            activeSuppliers.forEach { supplier ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (supplier.phone.isNotBlank()) "${supplier.name} • ${supplier.phone}".toEnglishDigits() else supplier.name.toEnglishDigits(),
                                            color = TextPrimary,
                                            fontSize = 12.sp
                                        )
                                    },
                                    colors = appDropdownMenuItemColors(textColor = TextPrimary),
                                    onClick = {
                                        supplierNameInput = supplier.name
                                        supplierPhoneInput = supplier.phone
                                        selectedSupplierId = supplier.id
                                        supplierDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = supplierNameInput,
                        onValueChange = {
                            supplierNameInput = it
                            selectedSupplierId = activeSuppliers.firstOrNull { s -> s.name.equals(it.trim(), ignoreCase = true) }?.id
                        },
                        label = { Text(strings.supplierNameLabel, fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = AccentBlueBuy) },
                        singleLine = true,
                        colors = blackTextFieldColors,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("buy_supplier_name_input")
                    )
                    IconButton(
                        onClick = launchPhonePicker,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AccentBlueBuy.copy(alpha = 0.12f))
                            .testTag("buy_pick_phonebook_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Contacts,
                            contentDescription = strings.pickFromPhoneBook,
                            tint = AccentBlueDark,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = supplierPhoneInput,
                    onValueChange = {
                        val cleaned = it.toEnglishDigits().filter { c -> c.isDigit() }
                        if (cleaned.length <= 15) supplierPhoneInput = cleaned
                    },
                    label = { Text(strings.mobileNumberLabel, fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = AccentBlueBuy) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    colors = blackTextFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("buy_supplier_phone_input")
                )

                if (activeSuppliers.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeSuppliers.take(6).forEach { supplier ->
                            val selected = supplierNameInput.equals(supplier.name, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) AccentBlueBuy else Color(0xFFF1F5F9),
                                border = BorderStroke(1.dp, if (selected) AccentBlueBuy else Color(0xFFCBD5E1)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        supplierNameInput = supplier.name
                                        supplierPhoneInput = supplier.phone
                                        selectedSupplierId = supplier.id
                                    }
                            ) {
                                Text(
                                    text = if (supplier.phone.isNotBlank()) "${supplier.name} • ${supplier.phone}".toEnglishDigits() else supplier.name.toEnglishDigits(),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) Color.White else Color(0xFF334155),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Toggle Existing vs New
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFF1F5F9))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isSelectingExisting) Color.White else Color.Transparent)
                            .clickable { isSelectingExisting = true }
                            .padding(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = strings.posExistingProduct,
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = if (isSelectingExisting) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelectingExisting) AccentBlueDark else TextSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (!isSelectingExisting) Color.White else Color.Transparent)
                            .clickable { isSelectingExisting = false }
                            .padding(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "+ ${strings.posNewProduct}",
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = if (!isSelectingExisting) FontWeight.Bold else FontWeight.Medium,
                            color = if (!isSelectingExisting) AccentBlueDark else TextSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (isSelectingExisting) {
                    // Dropdown for existing items
                    ExposedDropdownMenuBox(
                        expanded = expandedDropdown,
                        onExpandedChange = { expandedDropdown = !expandedDropdown },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = selectedProduct?.localizedName(strings.code)?.toEnglishDigits() ?: strings.posExistingProduct,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(strings.posExistingProduct) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedDropdown) },
                            colors = blackTextFieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = expandedDropdown,
                            onDismissRequest = { expandedDropdown = false },
                            containerColor = Color.White
                        ) {
                            existingProducts.forEach { item ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "${item.localizedName(strings.code).toEnglishDigits()} (${strings.invStockLabel}: ${EnglishFormatters.format("%d", item.stock.toInt())} ${strings.localizedUnit(item.unit)})",
                                            color = TextPrimary
                                        )
                                    },
                                    colors = appDropdownMenuItemColors(textColor = TextPrimary),
                                    onClick = {
                                        selectedProduct = item
                                        purchasePriceInput = item.costPrice.toInt().toString()
                                        sellPriceInput = item.sellPrice.toInt().toString()
                                        unitInput = item.unit
                                        expandedDropdown = false
                                    }
                                )
                            }
                        }
                    }
                } else {
                    if (onOpenMultiPackCreator != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFEFF6FF),
                            border = BorderStroke(1.dp, Color(0xFF93C5FD)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "અલગ કંપની / સાઇઝ એકસાથે ઉમેરવી છે?",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AccentBlueDark,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                )
                                Button(
                                    onClick = onOpenMultiPackCreator,
                                    colors = appFilledButtonColors(containerColor = Color(0xFF1D4ED8)),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .testTag("buy_modal_open_multipack_button")
                                ) {
                                    Text(
                                        text = "+ Multi-Brand / Size",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        label = { Text(strings.posProductName) },
                        colors = blackTextFieldColors,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    ExposedDropdownMenuBox(
                        expanded = categoryDropdownExpanded,
                        onExpandedChange = { categoryDropdownExpanded = !categoryDropdownExpanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = strings.localizedShopCategory(customCategory),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(strings.authCategoryLabel.replace("*", "").trim()) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryDropdownExpanded) },
                            colors = blackTextFieldColors,
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = categoryDropdownExpanded,
                            onDismissRequest = { categoryDropdownExpanded = false },
                            containerColor = Color.White
                        ) {
                            availableCategories.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(strings.localizedShopCategory(cat), fontSize = 12.sp, color = TextPrimary) },
                                    colors = appDropdownMenuItemColors(textColor = TextPrimary),
                                    onClick = {
                                        customCategory = cat
                                        showInlineCategoryAdd = false
                                        categoryDropdownExpanded = false
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = strings.invAddCategoryBtn,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AccentBlueDark
                                    )
                                },
                                colors = appDropdownMenuItemColors(textColor = AccentBlueDark),
                                onClick = {
                                    showInlineCategoryAdd = true
                                    categoryDropdownExpanded = false
                                }
                            )
                        }
                    }

                    if (showInlineCategoryAdd) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = inlineCategoryInput,
                                onValueChange = { inlineCategoryInput = it },
                                label = { Text(strings.invAddCategoryHint) },
                                singleLine = true,
                                colors = blackTextFieldColors,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val (ok, resolved) = onAddCustomCategory(inlineCategoryInput)
                                    if (ok) {
                                        customCategory = resolved
                                        inlineCategoryInput = ""
                                        showInlineCategoryAdd = false
                                    }
                                },
                                colors = appFilledButtonColors(containerColor = AccentBlueBuy),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(strings.add, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Quantity & Unit (Dynamic Presets + Manual Typing + Editable Unit Override)
                PurchaseUnitQuantityRow(
                    quantityInput = quantityInput,
                    unitInput = unitInput,
                    masterUnit = selectedProduct?.unit ?: unitInput,
                    unitCostPrice = purchasePriceInput.toDoubleOrNull() ?: 0.0,
                    colors = blackTextFieldColors,
                    onQuantityInputChange = { quantityInput = it },
                    onUnitInputChange = { unitInput = it }
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Wholesale Purchase Cost & Selling Price
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = purchasePriceInput,
                        onValueChange = { purchasePriceInput = it.toEnglishDigits().filter { c -> c.isDigit() || c == '.' } },
                        label = { Text(strings.posCostPrice, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        colors = blackTextFieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sellPriceInput,
                        onValueChange = { sellPriceInput = it.toEnglishDigits().filter { c -> c.isDigit() || c == '.' } },
                        label = { Text(strings.posSellPrice, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        colors = blackTextFieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Itemized Purchase Unit Rate & All Total Breakdown
                val previewItemName = if (isSelectingExisting) {
                    selectedProduct?.localizedName(strings.code) ?: strings.posExistingProduct
                } else {
                    customName.trim().ifBlank { strings.posNewProduct }
                }
                val previewDisplayQty = resolvedPurchaseQty?.displayQuantity ?: (quantityInput.toDoubleOrNull() ?: 0.0)
                val previewDisplayUnit = resolvedPurchaseQty?.displayUnit?.ifBlank { unitInput } ?: unitInput
                val previewRate = purchasePriceInput.toDoubleOrNull() ?: 0.0
                val previewLines = if (effectivePurchaseBaseQty > 0.0) {
                    listOf(
                        BillLineItem(
                            name = previewItemName,
                            quantity = previewDisplayQty,
                            unit = previewDisplayUnit,
                            unitRate = previewRate,
                            lineTotal = calculatedTotal,
                            isPurchase = true
                        )
                    )
                } else emptyList()

                ItemizedBreakdownTable(
                    items = previewLines,
                    subtotalAmount = calculatedTotal,
                    discountAmount = 0.0,
                    finalTotalAmount = calculatedTotal,
                    isPurchaseDefault = true,
                    compact = false,
                    accentColor = AccentBlueDark,
                    containerColor = Color(0xFFEFF6FF),
                    borderColor = CardBorderHighlightBlue,
                    modifier = Modifier.testTag("buy_modal_itemized_table")
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = supplierNotesInput,
                    onValueChange = { supplierNotesInput = it },
                    label = { Text(strings.notesOptional, fontSize = 11.sp) },
                    singleLine = true,
                    colors = blackTextFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("buy_notes_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Paid Purchase vs Credit (Udhar) Purchase Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (!isCreditPurchase) AccentBlueBuy else Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, if (!isCreditPurchase) AccentBlueBuy else Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { isCreditPurchase = false }
                            .testTag("buy_paid_toggle")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                            Text(
                                text = strings.paidPurchaseLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (!isCreditPurchase) Color.White else TextPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isCreditPurchase) Color(0xFFD97706) else Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, if (isCreditPurchase) Color(0xFFB45309) else Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { isCreditPurchase = true }
                            .testTag("buy_credit_toggle")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                            Text(
                                text = strings.creditPurchaseLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isCreditPurchase) Color.White else TextPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                } // End Scrollable Middle Form Fields

                // Pinned Bottom Action Bar
                HorizontalDivider(color = Color(0xFFE2E8F0))
                Surface(
                    shadowElevation = 6.dp,
                    color = Color.White,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp)
                    ) {
                        Button(
                            onClick = {
                                val name = if (isSelectingExisting) (selectedProduct?.localizedName(strings.code) ?: strings.posNewProduct) else customName
                                val pPrice = purchasePriceInput.toDoubleOrNull() ?: 0.0
                                val sPrice = sellPriceInput.toDoubleOrNull() ?: (pPrice * 1.15)
                                val qty = effectivePurchaseBaseQty.takeIf { it > 0.0 } ?: (quantityInput.toDoubleOrNull() ?: 1.0)
                                val effectiveUnit = resolvedPurchaseQty?.selectedMainUnit?.ifBlank { unitInput } ?: unitInput

                                if (name.isNotBlank() && qty > 0) {
                                    onStockIn(
                                        name,
                                        if (isSelectingExisting) (selectedProduct?.category ?: availableCategories.first()) else customCategory,
                                        pPrice,
                                        sPrice,
                                        qty,
                                        effectiveUnit,
                                        if (isSelectingExisting) selectedProduct?.id else null,
                                        supplierNameInput.trim(),
                                        supplierPhoneInput.trim(),
                                        supplierNotesInput.trim(),
                                        selectedSupplierId,
                                        isCreditPurchase
                                    )
                                }
                            },
                            colors = appFilledButtonColors(containerColor = AccentBlueBuy),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("confirm_pos_buy_button")
                        ) {
                            Text(
                                text = strings.posSaveStockInBtn,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}
