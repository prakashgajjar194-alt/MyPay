package com.MyPay.pos.ui.billing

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.MyPay.pos.data.model.BillItemsCodec
import com.MyPay.pos.data.model.BillingQuantityPreset
import com.MyPay.pos.data.model.BillingUnitCatalog
import com.MyPay.pos.data.model.BillingUnitFamily
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.ui.components.SafeAppModalOverlay
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.WarningAmberDark
import com.MyPay.pos.ui.theme.appDropdownMenuItemColors
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors
import kotlin.math.abs
import kotlin.math.round

/**
 * Unit-Smart Quantity Picker Bottom Sheet for PosSellModal:
 * - Detects product unit family (Weight kg/g, Volume Litre/ml, or Discrete Tin/Pcs/Box/etc.)
 * - Supports `gm | Kg` and `ml | Ltr` toggles, quick-select preset chips, custom manual input
 *   (including values above 100 kg / 50 Ltr / 100 pcs), optional unit override, live calculated
 *   rate preview, and a real-time stock progress bar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BillingQuantityPickerSheet(
    product: ProductItem,
    activeUnit: String = product.unit,
    currentBaseQuantity: Double = 0.0,
    onConfirm: (exactBaseQty: Double, selectedUnit: String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    var selectedUnit by remember(product.id, activeUnit) {
        mutableStateOf(activeUnit.trim().ifBlank { product.unit.trim() })
    }
    var unitMenuExpanded by remember(product.id) { mutableStateOf(false) }

    val family = remember(selectedUnit) { BillingUnitCatalog.classifyUnitFamily(selectedUnit) }
    val unitChoices = remember(product.unit, selectedUnit) {
        BillingUnitCatalog.unitChoicesFor(product.unit, selectedUnit)
    }
    val baseRateUnitLabel = remember(selectedUnit, family) {
        when (family) {
            BillingUnitFamily.WEIGHT_KG -> "kg"
            BillingUnitFamily.VOLUME_LITRE -> "Ltr"
            BillingUnitFamily.COUNT -> BillingUnitCatalog.shortUnitLabel(selectedUnit).ifBlank {
                selectedUnit.ifBlank { "Pcs" }
            }
        }
    }

    val initialUseSubUnit = remember(product.id, selectedUnit, currentBaseQuantity, family) {
        family != BillingUnitFamily.COUNT && currentBaseQuantity > 0.0 && currentBaseQuantity < 1.0
    }
    var useSubUnit by remember(product.id, selectedUnit) { mutableStateOf(initialUseSubUnit) }
    var manualInputText by remember(product.id, selectedUnit) {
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

    val availableStock = product.stock.coerceAtLeast(0.0)
    val exceedsStock = resolvedBaseQty > availableStock + 1e-6
    val stockUsageFraction = remember(resolvedBaseQty, availableStock) {
        if (availableStock <= 0.0) {
            if (resolvedBaseQty > 0.0) 1f else 0f
        } else {
            (resolvedBaseQty / availableStock).toFloat().coerceIn(0f, 1f)
        }
    }
    val remainingStock = (availableStock - resolvedBaseQty).coerceAtLeast(0.0)
    val progressColor = when {
        exceedsStock -> AlertRedDark
        stockUsageFraction >= 0.8f -> WarningAmberDark
        else -> BrandTealPrimary
    }

    val previewTotal = remember(product.sellPrice, resolvedBaseQty) {
        BillingUnitCatalog.calculateLineTotal(product.sellPrice, resolvedBaseQty)
    }
    val previewQtyLabel = remember(resolvedBaseQty, selectedUnit) {
        if (resolvedBaseQty > 0.0) {
            BillItemsCodec.formatQuantityWithSubUnit(resolvedBaseQty, selectedUnit)
        } else {
            "0 $baseRateUnitLabel"
        }
    }

    val subUnitLabel = when (family) {
        BillingUnitFamily.WEIGHT_KG -> "gm"
        BillingUnitFamily.VOLUME_LITRE -> "ml"
        BillingUnitFamily.COUNT -> ""
    }
    val mainUnitLabel = when (family) {
        BillingUnitFamily.WEIGHT_KG -> "Kg"
        BillingUnitFamily.VOLUME_LITRE -> "Ltr"
        BillingUnitFamily.COUNT -> baseRateUnitLabel
    }

    SafeAppModalOverlay(
        onDismiss = onDismiss,
        isFullScreen = false,
        dismissOnClickOutside = true,
        maxWidth = 600.dp,
        horizontalPadding = 0.dp,
        verticalPadding = 0.dp,
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = Color.White,
            shadowElevation = 18.dp,
            border = BorderStroke(1.5.dp, CardBorderHighlightTeal),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .testTag("billing_qty_picker_sheet")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Drag Handle
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFCBD5E1))
                    )
                }

                // Header: Product Name, Rate, Unit Override Pill & Close
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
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
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(BrandTealPrimary.copy(alpha = 0.14f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Scale,
                                contentDescription = null,
                                tint = BrandTealDark,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = product.localizedName(strings.code).toEnglishDigits(),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = BrandTealDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "₹${BillItemsCodec.formatNumber(product.sellPrice)} / $baseRateUnitLabel • ${strings.invStockLabel}: ${BillItemsCodec.formatQuantity(availableStock)} $baseRateUnitLabel".toEnglishDigits(),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Compact Unit Override Dropdown Chip
                    Box {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { unitMenuExpanded = true }
                                .testTag("qty_picker_unit_override_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = baseRateUnitLabel.toEnglishDigits(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandTealDark
                                )
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = strings.posUnit,
                                    tint = BrandTealDark,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = unitMenuExpanded,
                            onDismissRequest = { unitMenuExpanded = false },
                            containerColor = Color.White
                        ) {
                            unitChoices.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = strings.localizedUnit(option).toEnglishDigits(),
                                            fontSize = 12.sp,
                                            fontWeight = if (option.equals(selectedUnit, ignoreCase = true)) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Normal
                                            },
                                            color = TextPrimary
                                        )
                                    },
                                    colors = appDropdownMenuItemColors(textColor = TextPrimary),
                                    onClick = {
                                        selectedUnit = option
                                        unitMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("qty_picker_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.close,
                            tint = TextSecondary
                        )
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Stock Progress Bar Card
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (exceedsStock) Color(0xFFFEF2F2) else Color(0xFFF8FAFC),
                        border = BorderStroke(
                            1.dp,
                            if (exceedsStock) Color(0xFFFCA5A5) else Color(0xFFE2E8F0)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("qty_picker_stock_progress")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${strings.invStockLabel}: ${BillItemsCodec.formatQuantity(availableStock)} $baseRateUnitLabel".toEnglishDigits(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (exceedsStock) AlertRedDark else TextPrimary
                                )
                                Text(
                                    text = if (exceedsStock) {
                                        "⚠️ ${strings.msgInsufficientStock}"
                                    } else {
                                        "Remaining: ${BillItemsCodec.formatQuantity(remainingStock)} $baseRateUnitLabel"
                                    }.toEnglishDigits(),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (exceedsStock) AlertRedDark else AccentGreenDark
                                )
                            }
                            LinearProgressIndicator(
                                progress = { stockUsageFraction },
                                color = progressColor,
                                trackColor = Color(0xFFE2E8F0),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }

                    // Custom Numeric Input + `gm | Kg` or `ml | Ltr` Segmented Toggle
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
                                        "${strings.posQuantity} ($subUnitLabel)"
                                    } else {
                                        "${strings.posQuantity} ($mainUnitLabel)"
                                    },
                                    fontSize = 11.5.sp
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
                                    fontSize = 11.5.sp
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
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFF1F5F9),
                                border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                            ) {
                                Row(
                                    modifier = Modifier.padding(3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(9.dp),
                                        color = if (useSubUnit) BrandTealPrimary else Color.Transparent,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(9.dp))
                                            .clickable { useSubUnit = true }
                                            .heightIn(min = 44.dp)
                                            .testTag("qty_picker_unit_toggle_sub")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = subUnitLabel,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (useSubUnit) Color.White else TextPrimary
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(9.dp),
                                        color = if (!useSubUnit) BrandTealPrimary else Color.Transparent,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(9.dp))
                                            .clickable { useSubUnit = false }
                                            .heightIn(min = 44.dp)
                                            .testTag("qty_picker_unit_toggle_main")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = mainUnitLabel,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (!useSubUnit) Color.White else TextPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Live Calculated Rate Preview Banner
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
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Rate: ₹${BillItemsCodec.formatNumber(product.sellPrice)} / $baseRateUnitLabel × $previewQtyLabel = ₹${BillItemsCodec.formatNumber(previewTotal)}".toEnglishDigits(),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (exceedsStock) AlertRedDark else AccentGreenDark
                            )
                            if (exceedsStock) {
                                Text(
                                    text = "⚠️ ${strings.msgInsufficientStock} (${strings.invStockLabel}: ${BillItemsCodec.formatQuantity(availableStock)} $baseRateUnitLabel)".toEnglishDigits(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AlertRedDark,
                                    modifier = Modifier.testTag("qty_picker_stock_error")
                                )
                            }
                        }
                    }

                    // Preset Quick-Select Chips
                    @Composable
                    fun PresetSection(title: String, presets: List<BillingQuantityPreset>) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = title,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextSecondary
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                presets.forEach { preset ->
                                    val isSelected = abs(resolvedBaseQty - preset.baseQuantity) < 1e-5
                                    val disabledForStock = preset.baseQuantity > availableStock + 1e-6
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
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    when (family) {
                        BillingUnitFamily.WEIGHT_KG -> {
                            PresetSection("Grams (gm)", BillingUnitCatalog.pickerGramPresets)
                            PresetSection("Kilograms (Kg)", BillingUnitCatalog.pickerKgPresets)
                        }
                        BillingUnitFamily.VOLUME_LITRE -> {
                            PresetSection("Milliliters (ml)", BillingUnitCatalog.pickerMlPresets)
                            PresetSection("Liters (Ltr)", BillingUnitCatalog.pickerLitrePresets)
                        }
                        BillingUnitFamily.COUNT -> {
                            val discretePresets = remember(selectedUnit) {
                                BillingUnitCatalog.pickerDiscretePresetsForUnit(selectedUnit)
                            }
                            PresetSection("Quick Quantity ($baseRateUnitLabel)", discretePresets)
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Bottom Confirm / Cancel Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        colors = appOutlinedButtonColors(contentColor = TextPrimary),
                        shape = RoundedCornerShape(12.dp),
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
                                onConfirm(resolvedBaseQty, selectedUnit)
                                onDismiss()
                            }
                        },
                        enabled = resolvedBaseQty > 1e-6 && !exceedsStock,
                        colors = appFilledButtonColors(containerColor = BrandTealPrimary),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1.5f)
                            .heightIn(min = 48.dp)
                            .testTag("qty_picker_apply_button")
                    ) {
                        Text(
                            text = if (resolvedBaseQty > 0.0) {
                                "${strings.ok} • ₹${BillItemsCodec.formatNumber(previewTotal)}".toEnglishDigits()
                            } else {
                                strings.ok
                            },
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.5.sp,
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
