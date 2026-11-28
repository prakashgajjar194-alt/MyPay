package com.MyPay.pos.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.MyPay.pos.data.model.BillItemsCodec
import com.MyPay.pos.data.model.BillLineItem
import com.MyPay.pos.data.model.BillingUnitCatalog
import com.MyPay.pos.data.model.CategoryDiscountCatalog
import com.MyPay.pos.data.model.CategoryDiscountRule
import com.MyPay.pos.ui.localization.EnglishFormatters
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentBlueDark
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AccentGreenSell
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors

@Composable
fun ItemizedBreakdownTable(
    items: List<BillLineItem>,
    subtotalAmount: Double,
    discountAmount: Double = 0.0,
    finalTotalAmount: Double,
    notes: String = "",
    isPurchaseDefault: Boolean = false,
    compact: Boolean = false,
    accentColor: Color = if (isPurchaseDefault) AccentBlueDark else AccentGreenDark,
    containerColor: Color = Color(0xFFF8FAFC),
    borderColor: Color = Color(0xFFE2E8F0),
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    if (items.isEmpty() && discountAmount <= 0.0 && finalTotalAmount <= 0.0 && notes.isBlank()) return

    val rowPaddingH = if (compact) 8.dp else 10.dp
    val rowPaddingV = if (compact) 6.dp else 8.dp
    val titleSize = if (compact) 11.sp else 12.sp
    val subSize = if (compact) 10.sp else 10.5.sp
    val totalSize = if (compact) 12.sp else 13.5.sp

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = rowPaddingH, vertical = rowPaddingV),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)
        ) {
            if (items.isNotEmpty()) {
                // Proper Bill View Column Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.billColItem,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextSecondary,
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${strings.billColRateQty} = ${strings.billColTotal}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextSecondary,
                        textAlign = TextAlign.End,
                        softWrap = false,
                        maxLines = 1
                    )
                }
                HorizontalDivider(color = Color(0xFFCBD5E1), thickness = 1.dp)

                // One-by-one Itemized Receipt Rows:
                // item N (name)
                // unit × rate = total
                items.forEachIndexed { index, line ->
                    val isSubUnitOrFractionalWeightVol =
                        BillingUnitCatalog.isSubUnitGram(line.unit) ||
                            BillingUnitCatalog.isSubUnitMl(line.unit) ||
                            (line.quantity > 0.0 && line.quantity < 1.0 &&
                                BillingUnitCatalog.classifyUnitFamily(line.unit) != com.MyPay.pos.data.model.BillingUnitFamily.COUNT)
                    val qtyUnitDisplay = if (isSubUnitOrFractionalWeightVol) {
                        BillItemsCodec.formatQuantityWithSubUnit(line.quantity, line.unit)
                    } else {
                        val qtyText = BillItemsCodec.formatQuantity(line.quantity)
                        val unitText = if (line.unit.isNotBlank()) " ${strings.localizedUnit(line.unit)}" else ""
                        "$qtyText$unitText"
                    }
                    val hasRate = line.unitRate > 0.0
                    val hasLineTotal = line.lineTotal > 0.0

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}. ${line.name}".toEnglishDigits(),
                                fontSize = titleSize,
                                lineHeight = (titleSize.value + 3).sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                textAlign = TextAlign.Start,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (line.discountPercent > 0.0 && line.discountAmount > 0.0) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color(0xFFDCFCE7)
                                ) {
                                    Text(
                                        text = "🏷️ -${BillItemsCodec.formatNumber(line.discountPercent)}% (-₹${BillItemsCodec.formatNumber(line.discountAmount)})".toEnglishDigits(),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AccentGreenDark,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }

                        // Explicit "(qty unit × rate = total)" formula line
                        val rateBaseUnit = BillingUnitCatalog.baseUnitForSubUnit(line.unit)
                        val rateSuffix = if (rateBaseUnit != null) "/$rateBaseUnit" else ""
                        val formulaLine = buildAnnotatedString {
                            when {
                                hasRate -> {
                                    withStyle(SpanStyle(color = TextSecondary, fontWeight = FontWeight.Medium)) {
                                        append("$qtyUnitDisplay × ₹${BillItemsCodec.formatNumber(line.unitRate)}$rateSuffix = ".toEnglishDigits())
                                    }
                                    withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.ExtraBold)) {
                                        append("₹${BillItemsCodec.formatNumber(line.lineTotal)}".toEnglishDigits())
                                    }
                                }
                                hasLineTotal -> {
                                    withStyle(SpanStyle(color = TextSecondary, fontWeight = FontWeight.Medium)) {
                                        append(qtyUnitDisplay.trim().ifBlank { "1" }.toEnglishDigits() + " = ")
                                    }
                                    withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.ExtraBold)) {
                                        append("₹${BillItemsCodec.formatNumber(line.lineTotal)}".toEnglishDigits())
                                    }
                                }
                                line.unit.isNotBlank() || line.quantity != 1.0 -> {
                                    withStyle(SpanStyle(color = TextSecondary, fontWeight = FontWeight.Medium)) {
                                        append(qtyUnitDisplay.trim().toEnglishDigits())
                                    }
                                }
                            }
                        }
                        if (formulaLine.isNotEmpty()) {
                            Text(
                                text = formulaLine,
                                fontSize = if (compact) 11.sp else 12.sp,
                                textAlign = TextAlign.Start,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp)
                            )
                        }
                    }

                    if (index < items.lastIndex) {
                        HorizontalDivider(color = Color(0xFFE2E8F0), thickness = 0.6.dp)
                    }
                }
            }

            if (notes.isNotBlank()) {
                Text(
                    text = "📝 $notes".toEnglishDigits(),
                    fontSize = subSize,
                    color = Color(0xFF64748B),
                    textAlign = TextAlign.Start,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Bottom Subtotal / Discount / All Total Footer (Proper Bill View Footer)
            if (finalTotalAmount > 0.0 || subtotalAmount > 0.0 || discountAmount > 0.0) {
                HorizontalDivider(color = Color(0xFF94A3B8), thickness = 1.2.dp)

                if (discountAmount > 0.0 && subtotalAmount > 0.0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.billSubtotalLabel}:",
                            fontSize = subSize,
                            color = TextSecondary,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = EnglishFormatters.intAmount(subtotalAmount),
                            fontSize = subSize,
                            fontWeight = FontWeight.SemiBold,
                            color = TextSecondary,
                            textAlign = TextAlign.End,
                            softWrap = false,
                            maxLines = 1
                        )
                    }
                }

                if (discountAmount > 0.0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.posDiscountLabel}:",
                            fontSize = subSize,
                            fontWeight = FontWeight.SemiBold,
                            color = AccentGreenDark,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "-₹${BillItemsCodec.formatNumber(discountAmount)}".toEnglishDigits(),
                            fontSize = subSize,
                            fontWeight = FontWeight.Bold,
                            color = AccentGreenDark,
                            textAlign = TextAlign.End,
                            softWrap = false,
                            maxLines = 1
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentColor.copy(alpha = 0.09f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.billAllTotalLabel,
                            fontSize = totalSize,
                            fontWeight = FontWeight.ExtraBold,
                            color = accentColor,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "₹${BillItemsCodec.formatNumber(finalTotalAmount)}".toEnglishDigits(),
                            fontSize = totalSize,
                            fontWeight = FontWeight.Black,
                            color = accentColor,
                            textAlign = TextAlign.End,
                            softWrap = false,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryDiscountSettingsDialog(
    isOpen: Boolean,
    categories: List<String>,
    savedRules: Map<String, CategoryDiscountRule>,
    onUpdateRule: (category: String, enabled: Boolean, discountPercent: Double) -> Unit,
    onDismiss: () -> Unit
) {
    if (!isOpen) return
    val strings = LocalAppStrings.current
    val distinctCategories = remember(categories) {
        categories.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = ResponsiveDialogProperties
    ) {
        ResponsiveDialogContainer(maxWidth = 560.dp, horizontalPadding = 12.dp) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("category_discount_settings_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(AccentGreenSell.copy(alpha = 0.16f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocalOffer,
                                contentDescription = null,
                                tint = AccentGreenDark,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.categoryDiscountTitle,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                color = BrandTealDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = strings.categoryDiscountSub,
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                color = TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(distinctCategories, key = { it }) { cat ->
                        val resolved = CategoryDiscountCatalog.resolveRule(cat, savedRules)
                        var percentText by remember(cat, resolved.discountPercent, resolved.isDiscountEnabled) {
                            mutableStateOf(
                                if (resolved.discountPercent > 0.0) {
                                    BillItemsCodec.formatNumber(resolved.discountPercent)
                                } else {
                                    ""
                                }
                            )
                        }

                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (resolved.isDiscountEnabled) Color(0xFFF0FDF4) else Color(0xFFF8FAFC)
                            ),
                            border = BorderStroke(
                                1.2.dp,
                                if (resolved.isDiscountEnabled) Color(0xFF86EFAC) else Color(0xFFE2E8F0)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.localizedShopCategory(cat),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (resolved.isDiscountEnabled) {
                                                "${strings.discountEligibleBadge} (${BillItemsCodec.formatNumber(resolved.discountPercent)}%)"
                                            } else {
                                                strings.discountNoneBadge
                                            }.toEnglishDigits(),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (resolved.isDiscountEnabled) AccentGreenDark else Color(0xFF64748B)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Switch(
                                        checked = resolved.isDiscountEnabled,
                                        onCheckedChange = { enabled ->
                                            val nextPct = if (enabled && resolved.discountPercent <= 0.0) 5.0 else resolved.discountPercent
                                            onUpdateRule(cat, enabled, nextPct)
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = AccentGreenSell
                                        ),
                                        modifier = Modifier.testTag("category_discount_switch_$cat")
                                    )
                                }

                                if (resolved.isDiscountEnabled) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            listOf(5.0, 10.0, 15.0, 20.0).forEach { presetPct ->
                                                val selected = kotlin.math.abs(resolved.discountPercent - presetPct) < 0.01
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = if (selected) AccentGreenDark else Color.White,
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (selected) AccentGreenDark else Color(0xFFCBD5E1)
                                                    ),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable {
                                                            percentText = presetPct.toInt().toString()
                                                            onUpdateRule(cat, true, presetPct)
                                                        }
                                                ) {
                                                    Text(
                                                        text = "${presetPct.toInt()}%".toEnglishDigits(),
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (selected) Color.White else TextPrimary,
                                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                                    )
                                                }
                                            }
                                        }

                                        OutlinedTextField(
                                            value = percentText,
                                            onValueChange = { raw ->
                                                val clean = raw.toEnglishDigits().filter { it.isDigit() || it == '.' }
                                                percentText = clean
                                                val parsed = (clean.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 95.0)
                                                onUpdateRule(cat, true, parsed)
                                            },
                                            label = { Text("%", fontSize = 10.sp) },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            colors = appOutlinedTextFieldColors(),
                                            modifier = Modifier
                                                .width(74.dp)
                                                .testTag("category_discount_percent_$cat")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    colors = appFilledButtonColors(containerColor = BrandTealPrimary),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("category_discount_done_button")
                ) {
                    Text(
                        text = strings.ok,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        }
    }
}
