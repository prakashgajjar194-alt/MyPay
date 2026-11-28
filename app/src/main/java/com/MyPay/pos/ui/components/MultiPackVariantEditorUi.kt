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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import java.util.Locale

/**
 * Reusable Multi-Brand & Multi-Pack matrix builder used by both:
 * 1. Merchant RichAddItemDialog (light mode, individual Sell/Cost/Stock/Barcode per variant)
 * 2. Superadmin Tab 6 Global Item Catalog (dark console mode, individual Sell/Cost/GST/HSN/Barcode per variant)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiBrandMultiPackBuilderSection(
    availableBrands: List<String>,
    selectedBrands: List<String>,
    onToggleBrand: (String) -> Unit,
    onAddCustomBrand: (String) -> Unit,
    selectedUnitFamily: PackUnitFamily,
    onSelectUnitFamily: (PackUnitFamily) -> Unit,
    selectedPackSizes: List<String>,
    onTogglePackSize: (String) -> Unit,
    onAddCustomPackSize: (String) -> Unit,
    variants: List<EditablePackVariant>,
    onUpdateVariant: (EditablePackVariant) -> Unit,
    onRemoveVariant: (EditablePackVariant) -> Unit,
    fieldColors: TextFieldColors,
    isDarkConsole: Boolean = false,
    showStockField: Boolean = true,
    showGstAndHsnFields: Boolean = false,
    tagPrefix: String = "multipack"
) {
    var customBrandInput by remember { mutableStateOf("") }
    var customSizeInput by remember { mutableStateOf("") }
    var activeScanVariantId by remember { mutableStateOf<String?>(null) }

    val cardBg = if (isDarkConsole) Color(0xFF0A0F1D) else Color(0xFFF8FAFC)
    val rowBg = if (isDarkConsole) Color(0xFF162032) else Color.White
    val borderColor = if (isDarkConsole) Color(0xFF334155) else Color(0xFFCBD5E1)
    val titleColor = if (isDarkConsole) Color(0xFF86EFAC) else Color(0xFF0A4DA2)
    val labelColor = if (isDarkConsole) Color(0xFFE2E8F0) else TextPrimary
    val mutedColor = if (isDarkConsole) Color(0xFF94A3B8) else TextSecondary
    val accentBg = if (isDarkConsole) AccentGreenDark else Color(0xFF0A4DA2)
    val chipUnselectedBg = if (isDarkConsole) Color(0xFF1E293B) else Color.White

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${tagPrefix}_builder_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Companies / Brands Multi-Select Chips + Custom Brand
            Text(
                text = "1. કંપની / બ્રાન્ડ પસંદ કરો (Companies / Brands — optional)",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = titleColor
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val allBrandChips = (availableBrands + selectedBrands).distinct()
                allBrandChips.forEach { brand ->
                    val isSelected = selectedBrands.any { it.equals(brand, ignoreCase = true) }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isSelected) accentBg else chipUnselectedBg,
                        border = BorderStroke(1.dp, if (isSelected) accentBg else borderColor),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onToggleBrand(brand) }
                            .testTag("${tagPrefix}_brand_chip_$brand")
                    ) {
                        Text(
                            text = if (isSelected) "✓ $brand" else brand,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Color.White else labelColor,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customBrandInput,
                    onValueChange = { customBrandInput = it },
                    placeholder = { Text("Custom Brand (e.g. Balaji, Gokul)", fontSize = 12.sp) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${tagPrefix}_custom_brand_input")
                )
                Button(
                    onClick = {
                        val trimmed = customBrandInput.trim()
                        if (trimmed.isNotBlank()) {
                            onAddCustomBrand(trimmed)
                            customBrandInput = ""
                        }
                    },
                    colors = appFilledButtonColors(containerColor = accentBg),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${tagPrefix}_add_brand_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Add", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            HorizontalDivider(color = borderColor.copy(alpha = 0.6f))

            // 2. Pack Sizes / Units Multi-Select Chips + Custom Size
            Text(
                text = "2. પેક સાઇઝ / યુનિટ પસંદ કરો (Pack Sizes / Units)",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = titleColor
            )
            // Unit family tabs
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PackUnitFamily.entries.forEach { family ->
                    val isSelected = family == selectedUnitFamily
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) BrandTealPrimary else chipUnselectedBg,
                        border = BorderStroke(1.dp, if (isSelected) BrandTealDark else borderColor),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectUnitFamily(family) }
                            .testTag("${tagPrefix}_unit_family_${family.shortLabel}")
                    ) {
                        Text(
                            text = family.shortLabel,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isSelected) Color.White else labelColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            // Quick size chips for selected family + any custom selected sizes
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val visibleSizes = (selectedUnitFamily.presetSizes + selectedPackSizes).distinct()
                visibleSizes.forEach { size ->
                    val isSelected = selectedPackSizes.any { it.equals(size, ignoreCase = true) }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isSelected) AccentGreenDark else chipUnselectedBg,
                        border = BorderStroke(1.dp, if (isSelected) AccentGreenDark else borderColor),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onTogglePackSize(size) }
                            .testTag("${tagPrefix}_size_chip_$size")
                    ) {
                        Text(
                            text = if (isSelected) "✓ $size" else size,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Color.White else labelColor,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customSizeInput,
                    onValueChange = { customSizeInput = it },
                    placeholder = { Text("Custom Size (e.g. 750ml, 3kg, 15kg Tin)", fontSize = 12.sp) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${tagPrefix}_custom_size_input")
                )
                Button(
                    onClick = {
                        val trimmed = customSizeInput.trim()
                        if (trimmed.isNotBlank()) {
                            onAddCustomPackSize(trimmed)
                            customSizeInput = ""
                        }
                    },
                    colors = appFilledButtonColors(containerColor = BrandTealPrimary),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${tagPrefix}_add_size_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Add", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            // 3. Live Editable Variant Rows (Company-Wise Individual Pricing)
            if (variants.isNotEmpty()) {
                HorizontalDivider(color = borderColor.copy(alpha = 0.6f))
                Text(
                    text = "3. વેરિઅન્ટ્સ પ્રિવ્યુ — કંપની મુજબ ભાવ/સ્ટોક બદલી શકાય (${variants.size} Items)".toEnglishDigits(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = titleColor
                )

                variants.forEachIndexed { idx, variant ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = rowBg,
                        border = BorderStroke(1.dp, borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${tagPrefix}_variant_row_$idx")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = variant.displayName,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = labelColor,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            if (variant.brandName.isNotBlank()) append("Brand: ${variant.brandName} • ")
                                            append("Unit: ${variant.primaryUnit}")
                                        },
                                        fontSize = 10.5.sp,
                                        color = mutedColor
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveVariant(variant) },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("${tagPrefix}_variant_remove_$idx")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove variant",
                                        tint = AlertRedDark,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            // Sell ₹, Cost ₹, Opening Stock (or GST%)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = variant.sellPriceText,
                                    onValueChange = { raw ->
                                        val clean = raw.toEnglishDigits().filter { c -> c in '0'..'9' || c == '.' }
                                        onUpdateVariant(variant.copy(sellPriceText = clean))
                                    },
                                    label = { Text("Sell ₹", fontSize = 11.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("${tagPrefix}_variant_sell_$idx")
                                )
                                OutlinedTextField(
                                    value = variant.costPriceText,
                                    onValueChange = { raw ->
                                        val clean = raw.toEnglishDigits().filter { c -> c in '0'..'9' || c == '.' }
                                        onUpdateVariant(variant.copy(costPriceText = clean))
                                    },
                                    label = { Text("Cost ₹", fontSize = 11.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("${tagPrefix}_variant_cost_$idx")
                                )
                                if (showStockField) {
                                    OutlinedTextField(
                                        value = variant.openingStockText,
                                        onValueChange = { raw ->
                                            val clean = raw.toEnglishDigits().filter { c -> c in '0'..'9' || c == '.' }
                                            onUpdateVariant(variant.copy(openingStockText = clean))
                                        },
                                        label = { Text("Stock", fontSize = 11.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        colors = fieldColors,
                                        modifier = Modifier
                                            .weight(0.9f)
                                            .testTag("${tagPrefix}_variant_stock_$idx")
                                    )
                                }
                            }

                            if (showGstAndHsnFields) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedTextField(
                                        value = variant.gstPercentText,
                                        onValueChange = { raw ->
                                            val clean = raw.toEnglishDigits().filter { c -> c in '0'..'9' || c == '.' }
                                            onUpdateVariant(variant.copy(gstPercentText = clean))
                                        },
                                        label = { Text("GST %", fontSize = 11.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        colors = fieldColors,
                                        modifier = Modifier
                                            .weight(0.8f)
                                            .testTag("${tagPrefix}_variant_gst_$idx")
                                    )
                                    OutlinedTextField(
                                        value = variant.hsnCodeText,
                                        onValueChange = { raw ->
                                            val clean = raw.uppercase(Locale.ENGLISH).filter { it.isLetterOrDigit() }.take(12)
                                            onUpdateVariant(variant.copy(hsnCodeText = clean))
                                        },
                                        label = { Text("HSN", fontSize = 11.sp) },
                                        singleLine = true,
                                        colors = fieldColors,
                                        modifier = Modifier
                                            .weight(1.2f)
                                            .testTag("${tagPrefix}_variant_hsn_$idx")
                                    )
                                }
                            }

                            // Variant Barcode input + Scan button
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = variant.barcodeText,
                                    onValueChange = { raw ->
                                        val clean = HardwareBarcodeScanBuffer.normalizeBarcodeInput(raw)
                                        onUpdateVariant(variant.copy(barcodeText = clean))
                                    },
                                    label = { Text("Barcode (Optional)", fontSize = 11.sp) },
                                    singleLine = true,
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("${tagPrefix}_variant_barcode_$idx")
                                )
                                OutlinedButton(
                                    onClick = { activeScanVariantId = variant.id },
                                    colors = appOutlinedButtonColors(
                                        contentColor = if (isDarkConsole) Color(0xFF38BDF8) else BrandTealDark,
                                        containerColor = rowBg
                                    ),
                                    border = BorderStroke(1.dp, borderColor),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("${tagPrefix}_variant_scan_$idx")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.QrCodeScanner,
                                        contentDescription = "Scan barcode for ${variant.displayName}",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "ઉપરથી કંપની (Brand) અથવા પેક સાઇઝ પસંદ કરો — દરેક વેરિઅન્ટનો અલગ ભાવ અને બારકોડ સેટ કરી શકાશે.",
                    fontSize = 11.5.sp,
                    color = mutedColor
                )
            }
        }
    }

    // Targeted Hardware / Quick Barcode Scan dialog for a specific variant row
    val scanningVariant = variants.firstOrNull { it.id == activeScanVariantId }
    if (scanningVariant != null) {
        var scannedCodeDraft by remember(scanningVariant.id) { mutableStateOf(scanningVariant.barcodeText) }
        SafeModalCardDialog(
            onDismissRequest = { activeScanVariantId = null },
            maxWidth = 420.dp
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .captureHardwareBarcodeScans(
                        enabled = true,
                        onBarcodeScanned = { scanned ->
                            scannedCodeDraft = scanned
                            playBarcodeScanBeep(success = true)
                            onUpdateVariant(scanningVariant.copy(barcodeText = scanned))
                            activeScanVariantId = null
                        }
                    )
                    .testTag("${tagPrefix}_variant_barcode_scan_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Scan Variant Barcode",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = BrandTealDark
                            )
                            Text(
                                text = scanningVariant.displayName,
                                fontSize = 12.sp,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { activeScanVariantId = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
                        }
                    }
                    Text(
                        text = "Scan packet using USB / Bluetooth barcode scanner or enter code below:",
                        fontSize = 12.sp,
                        color = TextPrimary
                    )
                    OutlinedTextField(
                        value = scannedCodeDraft,
                        onValueChange = { scannedCodeDraft = HardwareBarcodeScanBuffer.normalizeBarcodeInput(it) },
                        label = { Text("Barcode / EAN") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { activeScanVariantId = null },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                onUpdateVariant(scanningVariant.copy(barcodeText = scannedCodeDraft))
                                activeScanVariantId = null
                            },
                            colors = appFilledButtonColors(BrandTealPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Apply", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
