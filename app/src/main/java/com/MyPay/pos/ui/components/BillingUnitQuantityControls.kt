package com.MyPay.pos.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.MyPay.pos.data.model.BillItemsCodec
import com.MyPay.pos.data.model.BillingQuantityPreset
import com.MyPay.pos.data.model.BillingUnitCatalog
import com.MyPay.pos.data.model.BillingUnitFamily
import com.MyPay.pos.data.model.CartItem
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appDropdownMenuItemColors
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors
import kotlin.math.abs
import kotlin.math.round

/**
 * Compact inline Unit (auto-set from item master + manual override) and
 * Quantity/Weight (dynamic preset dropdown + direct manual typing) row
 * embedded inside a selected item card in PosSellModal.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CartItemUnitQuantityRow(
    product: ProductItem,
    cartItem: CartItem,
    colors: TextFieldColors,
    onUpdate: (selectedUnit: String, baseQuantity: Double, displayQuantity: Double, displayUnitLabel: String) -> Unit
) {
    val strings = LocalAppStrings.current
    val activeUnit = cartItem.effectiveUnit
    val unitChoices = remember(product.unit, activeUnit) {
        BillingUnitCatalog.unitChoicesFor(product.unit, activeUnit)
    }
    val qtyPresets = remember(activeUnit) {
        BillingUnitCatalog.presetsForUnit(activeUnit)
    }

    var unitExpanded by remember(product.id) { mutableStateOf(false) }
    var unitFieldText by remember(product.id) {
        mutableStateOf(strings.localizedUnit(activeUnit))
    }

    LaunchedEffect(activeUnit, strings.code) {
        val localized = strings.localizedUnit(activeUnit)
        if (!unitFieldText.equals(activeUnit, ignoreCase = true) &&
            !unitFieldText.equals(localized, ignoreCase = true)
        ) {
            unitFieldText = localized
        }
    }

    val formattedFromCart = remember(cartItem.effectiveDisplayQuantity, cartItem.effectiveDisplayUnit) {
        BillingUnitCatalog.formatCompactPrintQtyWithUnit(
            cartItem.effectiveDisplayQuantity,
            cartItem.effectiveDisplayUnit
        ).toEnglishDigits()
    }

    var qtyExpanded by remember(product.id) { mutableStateOf(false) }
    var qtyFieldText by remember(product.id) { mutableStateOf(formattedFromCart) }
    var lastManualParsedBase by remember(product.id) { mutableStateOf<Double?>(null) }

    LaunchedEffect(cartItem.quantity, cartItem.effectiveDisplayQuantity, cartItem.effectiveDisplayUnit) {
        val parsedLocal = BillingUnitCatalog.parseManualQuantity(qtyFieldText, activeUnit)
        val matchesLocalManual = lastManualParsedBase != null &&
            parsedLocal != null &&
            abs(parsedLocal.baseQuantity - cartItem.quantity) < 0.0002
        if (!matchesLocalManual) {
            qtyFieldText = formattedFromCart
            lastManualParsedBase = null
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cart_unit_qty_row_${product.id}"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Unit selector (Auto-set from Item Master, Editable + Selectable)
        ExposedDropdownMenuBox(
            expanded = unitExpanded,
            onExpandedChange = { unitExpanded = it },
            modifier = Modifier.weight(0.95f)
        ) {
            OutlinedTextField(
                value = unitFieldText,
                onValueChange = { typed ->
                    unitFieldText = typed
                    unitExpanded = false
                    val trimmed = typed.trim()
                    if (trimmed.isNotEmpty()) {
                        val resolved = BillingUnitCatalog.resolveAfterUnitChange(
                            currentBaseQty = cartItem.quantity,
                            newUnit = trimmed,
                            maxStock = product.stock
                        )
                        lastManualParsedBase = null
                        onUpdate(
                            resolved.selectedMainUnit,
                            resolved.baseQuantity,
                            resolved.displayQuantity,
                            resolved.displayUnit
                        )
                    }
                },
                label = {
                    Text(
                        text = strings.posUnit,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                trailingIcon = {
                    IconButton(
                        onClick = { unitExpanded = !unitExpanded },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("cart_unit_dropdown_btn_${product.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = strings.posUnit,
                            tint = TextSecondary
                        )
                    }
                },
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                ),
                colors = colors,
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryEditable)
                    .testTag("cart_unit_input_${product.id}")
            )

            ExposedDropdownMenu(
                expanded = unitExpanded,
                onDismissRequest = { unitExpanded = false },
                containerColor = Color.White,
                modifier = Modifier.heightIn(max = 260.dp)
            ) {
                unitChoices.forEach { option ->
                    val optionShort = BillingUnitCatalog.shortUnitLabel(option)
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = strings.localizedUnit(option).toEnglishDigits(),
                                fontSize = 12.sp,
                                fontWeight = if (optionShort.equals(BillingUnitCatalog.shortUnitLabel(activeUnit), ignoreCase = true)) {
                                    FontWeight.Bold
                                } else {
                                    FontWeight.Normal
                                },
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = appDropdownMenuItemColors(textColor = TextPrimary),
                        modifier = Modifier.testTag("cart_unit_option_${product.id}_$optionShort"),
                        onClick = {
                            unitExpanded = false
                            unitFieldText = strings.localizedUnit(option)
                            val resolved = BillingUnitCatalog.resolveAfterUnitChange(
                                currentBaseQty = cartItem.quantity,
                                newUnit = option,
                                maxStock = product.stock
                            )
                            lastManualParsedBase = null
                            qtyFieldText = BillingUnitCatalog.formatCompactPrintQtyWithUnit(
                                resolved.displayQuantity,
                                resolved.displayUnit
                            ).toEnglishDigits()
                            onUpdate(
                                resolved.selectedMainUnit,
                                resolved.baseQuantity,
                                resolved.displayQuantity,
                                resolved.displayUnit
                            )
                        }
                    )
                }
            }
        }

        // 2. Dynamic Quantity/Weight input (Preset Dropdown + Direct Manual Typing)
        ExposedDropdownMenuBox(
            expanded = qtyExpanded,
            onExpandedChange = { qtyExpanded = it },
            modifier = Modifier.weight(1.35f)
        ) {
            OutlinedTextField(
                value = qtyFieldText,
                onValueChange = { raw ->
                    val clean = raw.toEnglishDigits()
                    qtyFieldText = clean
                    qtyExpanded = false
                    val parsed = BillingUnitCatalog.parseManualQuantity(clean, activeUnit)
                    if (parsed != null) {
                        lastManualParsedBase = parsed.baseQuantity
                        onUpdate(
                            parsed.selectedMainUnit,
                            parsed.baseQuantity,
                            parsed.displayQuantity,
                            parsed.displayUnit
                        )
                    }
                },
                label = {
                    Text(
                        text = strings.posQuantity,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                trailingIcon = {
                    IconButton(
                        onClick = { qtyExpanded = !qtyExpanded },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("cart_qty_dropdown_btn_${product.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = strings.posQuantity,
                            tint = BrandTealDark
                        )
                    }
                },
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                colors = colors,
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryEditable)
                    .testTag("cart_qty_input_${product.id}")
            )

            ExposedDropdownMenu(
                expanded = qtyExpanded,
                onDismissRequest = { qtyExpanded = false },
                containerColor = Color.White,
                modifier = Modifier.heightIn(max = 260.dp)
            ) {
                qtyPresets.forEach { preset ->
                    val presetAmount = BillingUnitCatalog.calculateLineTotal(
                        baseUnitPrice = product.sellPrice,
                        baseQuantity = preset.baseQuantity
                    )
                    DropdownMenuItem(
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = preset.label.toEnglishDigits(),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "₹${BillItemsCodec.formatNumber(presetAmount)}".toEnglishDigits(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandTealDark,
                                    softWrap = false
                                )
                            }
                        },
                        colors = appDropdownMenuItemColors(textColor = TextPrimary),
                        modifier = Modifier.testTag("cart_qty_preset_${product.id}_${preset.label}"),
                        onClick = {
                            qtyExpanded = false
                            qtyFieldText = preset.label.toEnglishDigits()
                            lastManualParsedBase = preset.baseQuantity
                            onUpdate(
                                activeUnit,
                                preset.baseQuantity,
                                preset.displayValue,
                                preset.displayUnit
                            )
                        }
                    )
                }
            }
        }
    }
}

/**
 * Minimal in-place upgrade for PosBuyModal's existing 2-column Quantity & Unit Row:
 * preserves layout while enabling dynamic Quantity presets + manual input and editable Unit dropdown.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PurchaseUnitQuantityRow(
    quantityInput: String,
    unitInput: String,
    masterUnit: String,
    unitCostPrice: Double,
    colors: TextFieldColors,
    onQuantityInputChange: (String) -> Unit,
    onUnitInputChange: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val unitChoices = remember(masterUnit, unitInput) {
        BillingUnitCatalog.unitChoicesFor(masterUnit, unitInput)
    }
    val qtyPresets = remember(unitInput) {
        BillingUnitCatalog.presetsForUnit(unitInput)
    }

    var qtyExpanded by remember { mutableStateOf(false) }
    var unitExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ExposedDropdownMenuBox(
            expanded = qtyExpanded,
            onExpandedChange = { qtyExpanded = it },
            modifier = Modifier.weight(1f)
        ) {
            OutlinedTextField(
                value = quantityInput,
                onValueChange = { raw ->
                    qtyExpanded = false
                    onQuantityInputChange(raw.toEnglishDigits())
                },
                label = { Text(strings.posQuantity, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingIcon = {
                    IconButton(
                        onClick = { qtyExpanded = !qtyExpanded },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("buy_qty_dropdown_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = strings.posQuantity,
                            tint = TextSecondary
                        )
                    }
                },
                singleLine = true,
                colors = colors,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryEditable)
                    .testTag("buy_qty_input")
            )

            ExposedDropdownMenu(
                expanded = qtyExpanded,
                onDismissRequest = { qtyExpanded = false },
                containerColor = Color.White,
                modifier = Modifier.heightIn(max = 260.dp)
            ) {
                qtyPresets.forEach { preset ->
                    val presetCost = BillingUnitCatalog.calculateLineTotal(unitCostPrice, preset.baseQuantity)
                    DropdownMenuItem(
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = preset.label.toEnglishDigits(),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary,
                                    maxLines = 1
                                )
                                if (unitCostPrice > 0.0) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "₹${BillItemsCodec.formatNumber(presetCost)}".toEnglishDigits(),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = BrandTealDark,
                                        softWrap = false
                                    )
                                }
                            }
                        },
                        colors = appDropdownMenuItemColors(textColor = TextPrimary),
                        onClick = {
                            qtyExpanded = false
                            onQuantityInputChange(preset.label.toEnglishDigits())
                        }
                    )
                }
            }
        }

        ExposedDropdownMenuBox(
            expanded = unitExpanded,
            onExpandedChange = { unitExpanded = it },
            modifier = Modifier.weight(1f)
        ) {
            OutlinedTextField(
                value = unitInput,
                onValueChange = { typed ->
                    unitExpanded = false
                    onUnitInputChange(typed)
                },
                label = { Text(strings.posUnit, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingIcon = {
                    IconButton(
                        onClick = { unitExpanded = !unitExpanded },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("buy_unit_dropdown_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = strings.posUnit,
                            tint = TextSecondary
                        )
                    }
                },
                singleLine = true,
                colors = colors,
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryEditable)
                    .testTag("buy_unit_input")
            )

            ExposedDropdownMenu(
                expanded = unitExpanded,
                onDismissRequest = { unitExpanded = false },
                containerColor = Color.White,
                modifier = Modifier.heightIn(max = 260.dp)
            ) {
                unitChoices.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = strings.localizedUnit(option).toEnglishDigits(),
                                fontSize = 12.sp,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = appDropdownMenuItemColors(textColor = TextPrimary),
                        onClick = {
                            unitExpanded = false
                            onUnitInputChange(option)
                        }
                    )
                }
            }
        }
    }
}

/**
 * Unit-Smart Quantity Picker Dialog for PosSellModal:
 * - Detects product unit family (Weight kg/g, Liquid Litre/ml, or Discrete Tin/Pcs/Box/etc.)
 * - Shows unit-appropriate quick-select preset chips + manual input with Gram/Kg or ml/Litre toggle
 * - Displays live base-unit price calculation preview: "Rate: ₹50 / kg × 500 g (0.5 kg) = ₹25"
 * - Validates against available decimal stock with 1e-6 floating-point tolerance.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UnitSmartQuantityPickerDialog(
    product: ProductItem,
    activeUnit: String,
    currentBaseQuantity: Double,
    onApplyQuantity: (exactBaseQty: Double) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val resolvedUnit = activeUnit.trim().ifBlank { product.unit.trim() }
    val family = remember(resolvedUnit) { BillingUnitCatalog.classifyUnitFamily(resolvedUnit) }
    val baseRateUnitLabel = remember(resolvedUnit, family) {
        when (family) {
            BillingUnitFamily.WEIGHT_KG -> "kg"
            BillingUnitFamily.VOLUME_LITRE -> "Litre"
            BillingUnitFamily.COUNT -> BillingUnitCatalog.shortUnitLabel(resolvedUnit).ifBlank { resolvedUnit.ifBlank { "Pcs" } }
        }
    }

    val initialUseSubUnit = remember(currentBaseQuantity, family) {
        family != BillingUnitFamily.COUNT && currentBaseQuantity > 0.0 && currentBaseQuantity < 1.0
    }
    var useSubUnit by remember(product.id, resolvedUnit) { mutableStateOf(initialUseSubUnit) }
    var manualInputText by remember(product.id, resolvedUnit) {
        val initialText = when {
            currentBaseQuantity <= 0.0 -> ""
            initialUseSubUnit -> BillItemsCodec.formatQuantity(round(currentBaseQuantity * 1000.0 * 100.0) / 100.0)
            else -> BillItemsCodec.formatQuantity(currentBaseQuantity)
        }
        mutableStateOf(initialText)
    }

    val parsedNumeric = manualInputText.toEnglishDigits().trim().toDoubleOrNull()
    val resolvedBaseQty = remember(parsedNumeric, useSubUnit, family) {
        if (parsedNumeric == null || parsedNumeric <= 0.0) {
            0.0
        } else if (family != BillingUnitFamily.COUNT && useSubUnit) {
            round((parsedNumeric / 1000.0) * 10000.0) / 10000.0
        } else {
            round(parsedNumeric * 10000.0) / 10000.0
        }
    }
    val exceedsStock = resolvedBaseQty > product.stock + 1e-6
    val previewTotal = remember(product.sellPrice, resolvedBaseQty) {
        BillingUnitCatalog.calculateLineTotal(product.sellPrice, resolvedBaseQty)
    }
    val previewQtyLabel = remember(resolvedBaseQty, resolvedUnit) {
        if (resolvedBaseQty > 0.0) {
            BillItemsCodec.formatQuantityWithSubUnit(resolvedBaseQty, resolvedUnit)
        } else {
            "0 $baseRateUnitLabel"
        }
    }

    val subUnitToggleLabel = when (family) {
        BillingUnitFamily.WEIGHT_KG -> "Gram (g)"
        BillingUnitFamily.VOLUME_LITRE -> "ml"
        BillingUnitFamily.COUNT -> ""
    }
    val mainUnitToggleLabel = when (family) {
        BillingUnitFamily.WEIGHT_KG -> "Kg"
        BillingUnitFamily.VOLUME_LITRE -> "Litre"
        BillingUnitFamily.COUNT -> baseRateUnitLabel
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = ResponsiveDialogProperties
    ) {
        ResponsiveDialogContainer(maxWidth = 540.dp, horizontalPadding = 12.dp) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, CardBorderHighlightTeal),
                elevation = CardDefaults.cardElevation(defaultElevation = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("qty_picker_dialog")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(BrandTealPrimary)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Scale,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = product.localizedName(strings.code).toEnglishDigits(),
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "₹${BillItemsCodec.formatNumber(product.sellPrice)} / $baseRateUnitLabel • ${strings.invStockLabel}: ${BillItemsCodec.formatQuantity(product.stock)} $baseRateUnitLabel".toEnglishDigits(),
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("qty_picker_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = strings.close,
                                tint = Color.White
                            )
                        }
                    }

                    // Body
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Manual Input + Gram/Kg or ml/Litre Toggle
                        Text(
                            text = "${strings.posQuantity} / વજન (Manual Input)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = BrandTealDark
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = manualInputText,
                                onValueChange = { raw ->
                                    val filtered = raw.toEnglishDigits().filter { it.isDigit() || it == '.' }
                                    if (filtered.count { it == '.' } <= 1) {
                                        manualInputText = filtered
                                    }
                                },
                                label = {
                                    Text(
                                        text = if (family != BillingUnitFamily.COUNT && useSubUnit) {
                                            "Enter $subUnitToggleLabel"
                                        } else {
                                            "Enter $mainUnitToggleLabel"
                                        },
                                        fontSize = 11.sp
                                    )
                                },
                                placeholder = {
                                    Text(
                                        text = when {
                                            family == BillingUnitFamily.WEIGHT_KG && useSubUnit -> "500"
                                            family == BillingUnitFamily.WEIGHT_KG -> "e.g. 2.5 or 125"
                                            family == BillingUnitFamily.VOLUME_LITRE && useSubUnit -> "250"
                                            family == BillingUnitFamily.VOLUME_LITRE -> "e.g. 5 or 60"
                                            else -> "e.g. 1, 2, 150"
                                        },
                                        fontSize = 11.sp
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = appOutlinedTextFieldColors(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("qty_picker_manual_input")
                            )

                            if (family != BillingUnitFamily.COUNT) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (useSubUnit) BrandTealPrimary else Color(0xFFF1F5F9),
                                        border = BorderStroke(
                                            1.dp,
                                            if (useSubUnit) BrandTealDark else Color(0xFFCBD5E1)
                                        ),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { useSubUnit = true }
                                            .heightIn(min = 48.dp)
                                            .testTag("qty_picker_unit_toggle_sub")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = if (family == BillingUnitFamily.WEIGHT_KG) "Gram" else "ml",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (useSubUnit) Color.White else TextPrimary
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (!useSubUnit) BrandTealPrimary else Color(0xFFF1F5F9),
                                        border = BorderStroke(
                                            1.dp,
                                            if (!useSubUnit) BrandTealDark else Color(0xFFCBD5E1)
                                        ),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { useSubUnit = false }
                                            .heightIn(min = 48.dp)
                                            .testTag("qty_picker_unit_toggle_main")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = mainUnitToggleLabel,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (!useSubUnit) Color.White else TextPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Live Calculated Price Preview Banner
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (exceedsStock) Color(0xFFFEF2F2) else Color(0xFFF0FDF4),
                            border = BorderStroke(
                                1.2.dp,
                                if (exceedsStock) Color(0xFFFCA5A5) else Color(0xFF86EFAC)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("qty_picker_live_preview")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Rate: ₹${BillItemsCodec.formatNumber(product.sellPrice)} / $baseRateUnitLabel × $previewQtyLabel = ₹${BillItemsCodec.formatNumber(previewTotal)}".toEnglishDigits(),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (exceedsStock) AlertRedDark else AccentGreenDark
                                )
                                if (exceedsStock) {
                                    Text(
                                        text = "⚠️ ${strings.msgInsufficientStock} (${strings.invStockLabel}: ${BillItemsCodec.formatQuantity(product.stock)} $baseRateUnitLabel)".toEnglishDigits(),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AlertRedDark,
                                        modifier = Modifier.testTag("qty_picker_stock_error")
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = Color(0xFFE2E8F0))

                        // Preset Chips by Unit Family
                        @Composable
                        fun PresetChipGrid(title: String, presets: List<BillingQuantityPreset>) {
                            Text(
                                text = title,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextSecondary
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                presets.forEach { preset ->
                                    val isSelected = abs(resolvedBaseQty - preset.baseQuantity) < 1e-5
                                    val disabledForStock = preset.baseQuantity > product.stock + 1e-6
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = when {
                                            isSelected -> BrandTealPrimary
                                            disabledForStock -> Color(0xFFF1F5F9)
                                            else -> Color(0xFFF8FAFC)
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            when {
                                                isSelected -> BrandTealDark
                                                disabledForStock -> Color(0xFFE2E8F0)
                                                else -> Color(0xFFCBD5E1)
                                            }
                                        ),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(enabled = !disabledForStock) {
                                                val isSub = BillingUnitCatalog.isSubUnitGram(preset.displayUnit) ||
                                                    BillingUnitCatalog.isSubUnitMl(preset.displayUnit)
                                                useSubUnit = isSub
                                                manualInputText = BillItemsCodec.formatQuantity(preset.displayValue)
                                            }
                                            .testTag("qty_picker_preset_${preset.label}")
                                    ) {
                                        Text(
                                            text = preset.label.toEnglishDigits(),
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            color = when {
                                                isSelected -> Color.White
                                                disabledForStock -> Color(0xFF94A3B8)
                                                else -> TextPrimary
                                            },
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }

                        when (family) {
                            BillingUnitFamily.WEIGHT_KG -> {
                                PresetChipGrid("Grams (g)", BillingUnitCatalog.pickerGramPresets)
                                Spacer(modifier = Modifier.height(2.dp))
                                PresetChipGrid("Kilograms (kg)", BillingUnitCatalog.pickerKgPresets)
                            }
                            BillingUnitFamily.VOLUME_LITRE -> {
                                PresetChipGrid("Milliliters (ml)", BillingUnitCatalog.pickerMlPresets)
                                Spacer(modifier = Modifier.height(2.dp))
                                PresetChipGrid("Liters (L)", BillingUnitCatalog.pickerLitrePresets)
                            }
                            BillingUnitFamily.COUNT -> {
                                val discretePresets = remember(resolvedUnit) {
                                    BillingUnitCatalog.pickerDiscretePresetsForUnit(resolvedUnit)
                                }
                                PresetChipGrid("Quick Count ($baseRateUnitLabel)", discretePresets)
                            }
                        }
                    }

                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    // Action Buttons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            colors = appOutlinedButtonColors(contentColor = TextPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("qty_picker_cancel_button")
                        ) {
                            Text(
                                text = strings.cancel,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }

                        Button(
                            onClick = {
                                if (resolvedBaseQty > 1e-6 && !exceedsStock) {
                                    onApplyQuantity(resolvedBaseQty)
                                    onDismiss()
                                }
                            },
                            enabled = resolvedBaseQty > 1e-6 && !exceedsStock,
                            colors = appFilledButtonColors(containerColor = BrandTealPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1.4f)
                                .heightIn(min = 48.dp)
                                .testTag("qty_picker_apply_button")
                        ) {
                            Text(
                                text = if (resolvedBaseQty > 0.0) {
                                    "${strings.ok} (₹${BillItemsCodec.formatNumber(previewTotal)})".toEnglishDigits()
                                } else {
                                    strings.ok
                                },
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

