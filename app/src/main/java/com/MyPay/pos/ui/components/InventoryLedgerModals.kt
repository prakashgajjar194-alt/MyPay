package com.MyPay.pos.ui.components

import android.content.Context
import android.content.Intent
import com.MyPay.pos.util.safeStartActivity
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
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.MyPay.pos.data.model.BillItemsCodec
import com.MyPay.pos.data.model.DailyBookTitleRouter
import com.MyPay.pos.data.model.LedgerAccountingEngine
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.ui.localization.EnglishFormatters
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentBlueBuy
import com.MyPay.pos.ui.theme.AccentBlueDark
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AccentGreenSell
import com.MyPay.pos.ui.theme.AlertRed
import com.MyPay.pos.ui.theme.AlertRedBg
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BrandTealContainer
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun QuickRestockDialog(
    isOpen: Boolean,
    product: ProductItem?,
    onDismiss: () -> Unit,
    onConfirmRestock: (productId: Long, addQty: Double) -> Unit
) {
    if (!isOpen || product == null) return
    val strings = LocalAppStrings.current

    var addedQtyText by remember { mutableStateOf("10") }
    val unitDisplay = strings.localizedUnit(product.unit)

    val blackTextFieldColors = appOutlinedTextFieldColors()

    SafeModalCardDialog(
        onDismissRequest = onDismiss,
        maxWidth = 560.dp
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quick_restock_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Pinned Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(BrandTealPrimary.copy(alpha = 0.12f))
                        ) {
                            Icon(imageVector = Icons.Default.Inventory2, contentDescription = null, tint = BrandTealPrimary)
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.invRestockTitle,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp,
                                color = BrandTealDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = product.localizedName(strings.code).toEnglishDigits(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                    }
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Scrollable Middle Fields
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {

                // Current stock status banner
                val isLow = product.stock <= product.minStockAlert
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isLow) AlertRedBg else Color(0xFFF1F5F9),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = "${strings.invStockLabel}:",
                                fontSize = 11.sp,
                                color = if (isLow) AlertRedDark else TextSecondary,
                                textAlign = TextAlign.Start
                            )
                            Text(
                                text = "${EnglishFormatters.format("%d", product.stock.toInt())} $unitDisplay",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                color = if (isLow) AlertRedDark else BrandTealDark,
                                textAlign = TextAlign.Start
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.White
                        ) {
                            Text(
                                text = "${strings.invAlertTrigger}: ${EnglishFormatters.format("%d", product.minStockAlert.toInt())} $unitDisplay",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextSecondary,
                                softWrap = false,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // Quick Increment Chips
                Column {
                    Text(text = strings.invRestockAddQty, fontSize = 11.sp, color = TextSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(5, 10, 20, 50).forEach { qty ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (addedQtyText == qty.toString()) BrandTealPrimary else Color(0xFFF8FAFC),
                                border = BorderStroke(
                                    1.dp,
                                    if (addedQtyText == qty.toString()) BrandTealPrimary else Color(0xFFCBD5E1)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { addedQtyText = qty.toString() }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp)
                                ) {
                                    Text(
                                        text = "+$qty",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (addedQtyText == qty.toString()) Color.White else TextPrimary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }

                // Custom Quantity Input
                OutlinedTextField(
                    value = addedQtyText,
                    onValueChange = { addedQtyText = it.toEnglishDigits().filter { char -> char.isDigit() || char == '.' } },
                    label = { Text("${strings.invRestockAddQty} ($unitDisplay)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = blackTextFieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("quick_restock_input")
                )

                // Projected New Stock
                val added = addedQtyText.toDoubleOrNull() ?: 0.0
                val projected = product.stock + added
                Text(
                    text = "${strings.invStockLabel}: ${EnglishFormatters.format("%d", projected.toInt())} $unitDisplay",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentGreenDark
                )

                } // End Scrollable Middle Fields

                // Pinned Bottom Confirm Button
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
                                val qty = addedQtyText.toDoubleOrNull() ?: 0.0
                                if (qty > 0) {
                                    onConfirmRestock(product.id, qty)
                                }
                            },
                            colors = appFilledButtonColors(BrandTealPrimary),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("confirm_quick_restock_button")
                        ) {
                            Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.invRestockConfirm,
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
}

@Composable
fun TransactionDetailDialog(
    isOpen: Boolean,
    tx: TransactionRecord?,
    onDismiss: () -> Unit,
    onReplayAudio: (TransactionRecord) -> Unit,
    onOpenInvoice: ((TransactionRecord) -> Unit)? = null,
    onEditTransaction: ((TransactionRecord) -> Unit)? = null,
    onDeleteTransaction: ((TransactionRecord) -> Unit)? = null
) {
    if (!isOpen || tx == null) return
    val strings = LocalAppStrings.current
    var isEditing by remember(tx.id) { mutableStateOf(false) }
    var editAmountText by remember(tx.id, tx.amount) { mutableStateOf(tx.amount.toInt().toString()) }
    var editPaymentMode by remember(tx.id, tx.paymentMode) { mutableStateOf(tx.paymentMode) }
    var confirmDelete by remember(tx.id) { mutableStateOf(false) }

    val context = LocalContext.current
    val isUdharSale = LedgerAccountingEngine.isCustomerUdharSale(tx)
    val isSell = tx.type == "SELL" && !isUdharSale
    val dateFormatter = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
    val effectiveRawTitle = DailyBookTitleRouter.effectiveTitle(tx)
    val localizedTitle = strings.localizedTitle(effectiveRawTitle)
    val localizedMode = strings.localizedPaymentMode(tx.paymentMode)
    val localizedSide = if (isUdharSale) strings.ledgerUdharSales else strings.localizedRojmelSide(tx.type)
    val formattedDate = dateFormatter.format(Date(tx.timestamp)).toEnglishDigits()

    SafeModalCardDialog(
        onDismissRequest = onDismiss
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("transaction_detail_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Pinned Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSell) AccentGreenSell.copy(alpha = 0.15f)
                                    else AccentBlueBuy.copy(alpha = 0.15f)
                                )
                        ) {
                            Icon(
                                imageVector = if (isSell) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                                contentDescription = null,
                                tint = if (isSell) AccentGreenDark else AccentBlueDark
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = localizedTitle,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp,
                                lineHeight = 19.sp,
                                color = BrandTealDark,
                                textAlign = TextAlign.Start,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "$localizedSide • $formattedDate",
                                fontSize = 11.sp,
                                color = TextSecondary,
                                textAlign = TextAlign.Start,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                    }
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Scrollable Middle Transaction Summary
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {

                // Amount Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSell) AccentGreenSell.copy(alpha = 0.1f) else Color(0xFFF1F5F9),
                    border = BorderStroke(
                        1.dp,
                        if (isSell) AccentGreenSell.copy(alpha = 0.3f) else Color(0xFFCBD5E1)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = when {
                                isSell -> strings.khatavahiJamaSide
                                isUdharSale -> strings.ledgerUdharSales
                                else -> strings.khatavahiUdharSide
                            },
                            fontSize = 12.sp,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = EnglishFormatters.intAmount(tx.amount),
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Black,
                            color = if (isSell) AccentGreenDark else AlertRedDark,
                            textAlign = TextAlign.Center,
                            softWrap = false,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = BrandTealPrimary.copy(alpha = 0.15f),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Text(
                                text = "${strings.paymentModeLabel}: $localizedMode",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = BrandTealDark,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // Customer & UPI Reference
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF8FAFC),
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "${strings.txDetailEntryTitle}:",
                                fontSize = 12.sp,
                                color = TextSecondary,
                                textAlign = TextAlign.Start,
                                modifier = Modifier.weight(0.42f)
                            )
                            Text(
                                text = localizedTitle,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = BrandTealDark,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.58f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "${strings.addEntryAutoPreview}:",
                                fontSize = 12.sp,
                                color = TextSecondary,
                                textAlign = TextAlign.Start,
                                modifier = Modifier.weight(0.42f)
                            )
                            Text(
                                text = "${strings.ledgerTabRojmel} ($localizedSide) • ${strings.ledgerTabKhatavahi}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSell) AccentGreenDark else AccentBlueDark,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.58f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "${strings.customerOrPartyName}:",
                                fontSize = 12.sp,
                                color = TextSecondary,
                                textAlign = TextAlign.Start,
                                modifier = Modifier.weight(0.42f)
                            )
                            Text(
                                text = tx.customerName.toEnglishDigits(),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.58f)
                            )
                        }
                        if (tx.partyPhone.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "${strings.mobileNumberLabel}:",
                                    fontSize = 12.sp,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier.weight(0.42f)
                                )
                                Text(
                                    text = "📞 ${tx.partyPhone}".toEnglishDigits(),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandTealDark,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(0.58f)
                                )
                            }
                        }
                        if (tx.partyId != null && tx.partyId > 0L) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "${strings.txDetailPartyIdLabel}:",
                                    fontSize = 12.sp,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier.weight(0.42f)
                                )
                                Text(
                                    text = "${tx.partyType.ifBlank { strings.partyIdPrefix }} #${tx.partyId}".toEnglishDigits(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(0.58f)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "${strings.txDetailRef}:",
                                fontSize = 12.sp,
                                color = TextSecondary,
                                textAlign = TextAlign.Start,
                                modifier = Modifier.weight(0.42f)
                            )
                            Text(
                                text = tx.upiRef.toEnglishDigits(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.58f)
                            )
                        }
                        val isPurchaseTx = !isSell && !isUdharSale
                        val parsedSummary = remember(tx.itemsSummary, isPurchaseTx) {
                            BillItemsCodec.parse(tx.itemsSummary, fallbackIsPurchase = isPurchaseTx)
                        }
                        val displayItems = parsedSummary.items.ifEmpty {
                            listOf(
                                com.MyPay.pos.data.model.BillLineItem(
                                    name = localizedTitle,
                                    quantity = 1.0,
                                    unit = "",
                                    unitRate = tx.amount + tx.discountAmount,
                                    lineTotal = tx.amount + tx.discountAmount,
                                    isPurchase = isPurchaseTx
                                )
                            )
                        }
                        val grossSubtotal = parsedSummary.itemsSubtotal.takeIf { it > 0.0 }
                            ?: (tx.amount + tx.discountAmount)
                        Spacer(modifier = Modifier.height(4.dp))
                        ItemizedBreakdownTable(
                            items = displayItems,
                            subtotalAmount = grossSubtotal,
                            discountAmount = tx.discountAmount,
                            finalTotalAmount = tx.amount,
                            notes = parsedSummary.notes,
                            isPurchaseDefault = isPurchaseTx,
                            compact = false,
                            containerColor = Color.White,
                            borderColor = Color(0xFFE2E8F0)
                        )
                    }
                }

                } // End Scrollable Middle Transaction Summary

                // Pinned Bottom Action Controls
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
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                val isPaidPaymentTx = tx.type == "SELL" &&
                    LedgerAccountingEngine.isCashOrUpiFlow(tx) &&
                    !LedgerAccountingEngine.isCustomerUdharSale(tx)

                // Interactive Buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isPaidPaymentTx) {
                        Button(
                            onClick = { onReplayAudio(tx) },
                            colors = appFilledButtonColors(BrandTealPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(imageVector = Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = strings.txDetailReplaySound,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val discountShareLine = if (tx.discountAmount > 0.0) {
                                "\n${strings.posDiscountLabel}: -${EnglishFormatters.intAmount(tx.discountAmount)}"
                            } else ""
                            val phoneShareLine = if (tx.partyPhone.isNotBlank()) {
                                "\n${strings.mobileNumberLabel}: ${tx.partyPhone.toEnglishDigits()}"
                            } else ""
                            val shareText = "🧾 ${strings.txDetailTitle}\n${strings.customerOrPartyName}: ${tx.customerName.toEnglishDigits()}$phoneShareLine\n${strings.itemsLabel}:\n${tx.itemsSummary.toEnglishDigits()}$discountShareLine\n${strings.billAllTotalLabel}: ${EnglishFormatters.intAmount(tx.amount)}\n${strings.paymentModeLabel}: $localizedMode\n${strings.txDetailRef}: ${tx.upiRef.toEnglishDigits()}\n${strings.txDetailDate}: $formattedDate\n${strings.appName} POS"
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                putExtra(Intent.EXTRA_TEXT, shareText)
                                type = "text/plain"
                            }
                            context.safeStartActivity(intent, fallbackChooserTitle = strings.txDetailShareWa)
                        },
                        colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                        border = BorderStroke(1.dp, BrandTealPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.txDetailShareWa,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (onOpenInvoice != null) {
                        OutlinedButton(
                            onClick = { onOpenInvoice(tx) },
                            colors = appOutlinedButtonColors(Color(0xFF0A4DA2), Color.White),
                            border = BorderStroke(1.dp, Color(0xFF0A4DA2)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .heightIn(min = 48.dp)
                                .testTag("tx_detail_open_invoice_btn")
                        ) {
                            Icon(imageVector = Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = strings.invoicePreviewBtn, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = strings.invoicePreviewBtn,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Optional Edit / Delete Controls with Atomic Party Balance Reversal
                if (onEditTransaction != null || onDeleteTransaction != null) {
                    if (isEditing && onEditTransaction != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = editAmountText,
                                    onValueChange = { input ->
                                        editAmountText = input.toEnglishDigits().filter { it.isDigit() || it == '.' }
                                    },
                                    label = { Text(strings.addEntryStep3) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("tx_detail_edit_amount_input")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf("Cash", "UPI", "Bank", "ઉધાર").forEach { mode ->
                                        val selected = editPaymentMode.equals(mode, ignoreCase = true)
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (selected) BrandTealPrimary else Color.White,
                                            border = BorderStroke(1.dp, if (selected) BrandTealPrimary else Color(0xFFCBD5E1)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { editPaymentMode = mode }
                                        ) {
                                            Text(
                                                text = strings.localizedPaymentMode(mode),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (selected) Color.White else TextPrimary,
                                                textAlign = TextAlign.Center,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { isEditing = false },
                                        colors = appOutlinedButtonColors(TextSecondary, Color.White),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = ResponsiveButtonContentPadding,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 44.dp)
                                    ) {
                                        Text(text = strings.cancel, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Button(
                                        onClick = {
                                            val newAmt = editAmountText.toDoubleOrNull() ?: return@Button
                                            if (newAmt > 0.0) {
                                                onEditTransaction(tx.copy(amount = newAmt, paymentMode = editPaymentMode))
                                                isEditing = false
                                            }
                                        },
                                        colors = appFilledButtonColors(BrandTealPrimary),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = ResponsiveButtonContentPadding,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 44.dp)
                                            .testTag("tx_detail_save_edit_btn")
                                    ) {
                                        Text(text = strings.save, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    } else if (confirmDelete && onDeleteTransaction != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AlertRedBg,
                            border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Delete this entry and reverse party balance?",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AlertRedDark
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { confirmDelete = false },
                                        colors = appOutlinedButtonColors(TextPrimary, Color.White),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = ResponsiveButtonContentPadding,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 44.dp)
                                    ) {
                                        Text(text = strings.cancel, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Button(
                                        onClick = {
                                            confirmDelete = false
                                            onDeleteTransaction(tx)
                                        },
                                        colors = appFilledButtonColors(AlertRedDark),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = ResponsiveButtonContentPadding,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 44.dp)
                                            .testTag("tx_detail_confirm_delete_btn")
                                    ) {
                                        Text(text = strings.delete, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (onEditTransaction != null) {
                                OutlinedButton(
                                    onClick = { isEditing = true },
                                    colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                                    border = BorderStroke(1.dp, BrandTealPrimary),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = ResponsiveButtonContentPadding,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .testTag("tx_detail_edit_btn")
                                ) {
                                    Icon(imageVector = Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(text = strings.edit, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (onDeleteTransaction != null) {
                                OutlinedButton(
                                    onClick = { confirmDelete = true },
                                    colors = appOutlinedButtonColors(AlertRedDark, Color.White),
                                    border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = ResponsiveButtonContentPadding,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .testTag("tx_detail_delete_btn")
                                ) {
                                    Icon(imageVector = Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(text = strings.delete, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                }
                }
            }
        }
    }
}
