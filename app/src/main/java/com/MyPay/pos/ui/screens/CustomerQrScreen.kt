package com.MyPay.pos.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.MyPay.pos.R
import com.MyPay.pos.data.model.BillItemsCodec
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.qr.QrCodeGenerator
import com.MyPay.pos.ui.components.CustomQrBillReceiptDialog
import com.MyPay.pos.ui.localization.EnglishFormatters
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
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
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors
import com.MyPay.pos.ui.viewmodel.PosUiState
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

private data class CustomBillLineItem(
    val id: Long,
    val name: String,
    val qty: Double,
    val rate: Double
) {
    val lineTotal: Double get() = qty * rate
}

@Composable
fun CustomerQrScreen(
    viewModel: PosViewModel,
    uiState: PosUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val profile = uiState.merchantProfile
    val textFieldColors = appOutlinedTextFieldColors()

    // 5-minute reverse countdown timer (starts at 300 seconds, auto refreshes)
    var timeLeftSeconds by remember { mutableIntStateOf(300) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            timeLeftSeconds = if (timeLeftSeconds > 0) timeLeftSeconds - 1 else 300
        }
    }
    val timerString = EnglishFormatters.format("%02d:%02d", timeLeftSeconds / 60, timeLeftSeconds % 60)

    // Custom Bill State (starts clean so merchant enters their exact custom bill amount)
    var amountInput by remember { mutableStateOf("") }
    var customerName by remember { mutableStateOf(uiState.pendingBillCustomerName) }
    var customerPhone by remember { mutableStateOf(uiState.pendingBillCustomerPhone) }
    var billNote by remember { mutableStateOf(uiState.pendingBillNotes) }
    var discountInput by remember { mutableStateOf("") }
    var selectedMode by remember { mutableStateOf("UPI") } // UPI, Cash, ઉધાર
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Optional Custom Line Items Builder
    var showLineItemAdder by remember { mutableStateOf(false) }
    var lineItemName by remember { mutableStateOf("") }
    var lineItemQty by remember { mutableStateOf("1") }
    var lineItemRate by remember { mutableStateOf("") }
    var nextLineItemId by remember { mutableIntStateOf(1) }
    val customLineItems = remember { mutableStateListOf<CustomBillLineItem>() }

    // Created bill receipt dialog
    var createdBillReceipt by remember { mutableStateOf<TransactionRecord?>(null) }

    val lineItemsTotal = customLineItems.sumOf { it.lineTotal }
    val manualAmount = amountInput.toEnglishDigits().toDoubleOrNull() ?: 0.0
    val grossAmount = if (customLineItems.isNotEmpty()) lineItemsTotal else manualAmount
    val discountAmount = (discountInput.toEnglishDigits().toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
    val netPayableAmount = (grossAmount - discountAmount).coerceAtLeast(0.0)

    val combinedDescription = remember(customLineItems.toList(), billNote) {
        val itemsPart = customLineItems.joinToString(", ") { item ->
            val qtyStr = BillItemsCodec.formatQuantity(item.qty)
            "${item.name} x$qtyStr = ${EnglishFormatters.intAmount(item.lineTotal)}"
        }
        val cleanNote = billNote.trim()
        when {
            itemsPart.isNotBlank() && cleanNote.isNotBlank() -> "$itemsPart | $cleanNote"
            itemsPart.isNotBlank() -> itemsPart
            else -> cleanNote
        }
    }

    val upiNote = remember(combinedDescription, customerName) {
        combinedDescription.ifBlank { customerName.trim().ifBlank { "Custom Bill" } }
    }
    val upiString = remember(profile.upiVpa, profile.storeName, netPayableAmount, upiNote) {
        QrCodeGenerator.buildUpiUri(
            merchantVpa = profile.upiVpa,
            shopName = profile.storeName,
            amount = netPayableAmount,
            transactionNote = upiNote
        )
    }

    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(upiString) {
        withContext(Dispatchers.Default) {
            val bmp = QrCodeGenerator.generateQrBitmap(upiString, 560, 560)
            withContext(Dispatchers.Main) {
                qrBitmap = bmp
            }
        }
    }

    val resetForm = {
        amountInput = ""
        customerName = ""
        customerPhone = ""
        billNote = ""
        discountInput = ""
        selectedMode = "UPI"
        errorMessage = null
        customLineItems.clear()
        lineItemName = ""
        lineItemQty = "1"
        lineItemRate = ""
        showLineItemAdder = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("customer_qr_screen_root")
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CustomerQrTopHeader(
                storeName = profile.storeName.ifBlank { strings.appName },
                subtitle = when (strings.code) {
                    "gu" -> "કસ્ટમ બિલ & કસ્ટમર QR"
                    "hi" -> "कस्टम बिल & ग्राहक QR"
                    else -> "Custom Bill & Customer QR"
                },
                timerLabel = "${strings.qrTimerLabel} $timerString",
                onBack = onBack
            )

            // 1. Custom Bill Builder Card
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.8.dp, CardBorderHighlightTeal),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_qr_custom_bill_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                contentDescription = null,
                                tint = BrandTealPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when (strings.code) {
                                    "gu" -> "કસ્ટમ બિલ બનાવો"
                                    "hi" -> "कस्टम बिल बनाएं"
                                    else -> "Create Custom Bill"
                                },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = BrandTealDark
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = BrandTealPrimary.copy(alpha = 0.12f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showLineItemAdder = !showLineItemAdder }
                                .testTag("customer_qr_add_line_item_toggle")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = BrandTealDark,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = when (strings.code) {
                                        "gu" -> "આઇટમ ઉમેરો"
                                        "hi" -> "आइटम जोड़ें"
                                        else -> "Add Item"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandTealDark
                                )
                            }
                        }
                    }

                    // Direct Custom Bill Amount Input (auto-computed if custom line items are added)
                    OutlinedTextField(
                        value = if (customLineItems.isNotEmpty()) {
                            if (lineItemsTotal % 1.0 == 0.0) lineItemsTotal.toInt().toString()
                            else String.format(Locale.US, "%.2f", lineItemsTotal)
                        } else amountInput,
                        onValueChange = { raw ->
                            if (customLineItems.isEmpty()) {
                                val sanitized = raw.toEnglishDigits().filter { it in '0'..'9' || it == '.' }
                                if (sanitized.count { it == '.' } <= 1) {
                                    amountInput = sanitized
                                    errorMessage = null
                                }
                            }
                        },
                        readOnly = customLineItems.isNotEmpty(),
                        label = {
                            Text(
                                text = when (strings.code) {
                                    "gu" -> "કસ્ટમ બિલ રકમ (₹) *"
                                    "hi" -> "कस्टम बिल राशि (₹) *"
                                    else -> "Custom Bill Amount (₹) *"
                                },
                                fontSize = 12.5.sp
                            )
                        },
                        placeholder = { Text("0", fontSize = 14.sp) },
                        prefix = { Text("₹ ", fontWeight = FontWeight.Black, color = BrandTealDark, fontSize = 16.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = textFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("customer_qr_amount_input")
                    )

                    // Quick-Add Amount Chips (when entering direct custom amount)
                    if (customLineItems.isEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(50, 100, 200, 500).forEach { addVal ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFF0FDFA),
                                    border = BorderStroke(1.dp, BrandTealPrimary.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            val updated = manualAmount + addVal
                                            amountInput = if (updated % 1.0 == 0.0) {
                                                updated.toInt().toString()
                                            } else {
                                                String.format(Locale.US, "%.2f", updated)
                                            }
                                            errorMessage = null
                                        }
                                        .testTag("customer_qr_quick_chip_$addVal")
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                        Text(
                                            text = "+₹$addVal",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = BrandTealDark,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            if (amountInput.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFFEE2E2),
                                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            amountInput = ""
                                            errorMessage = null
                                        }
                                        .testTag("customer_qr_clear_amount_chip")
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                        Text(
                                            text = "C",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Black,
                                            color = AlertRedDark
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Optional Inline Custom Line Item Adder
                    if (showLineItemAdder) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = lineItemName,
                                    onValueChange = { lineItemName = it },
                                    label = {
                                        Text(
                                            when (strings.code) {
                                                "gu" -> "આઇટમનું નામ"
                                                "hi" -> "आइटम का नाम"
                                                else -> "Item Name"
                                            },
                                            fontSize = 12.sp
                                        )
                                    },
                                    singleLine = true,
                                    colors = textFieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("customer_qr_line_item_name_input")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = lineItemQty,
                                        onValueChange = { raw ->
                                            val clean = raw.toEnglishDigits().filter { it in '0'..'9' || it == '.' }
                                            if (clean.count { it == '.' } <= 1) lineItemQty = clean
                                        },
                                        label = { Text("Qty", fontSize = 12.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        colors = textFieldColors,
                                        modifier = Modifier
                                            .weight(0.7f)
                                            .testTag("customer_qr_line_item_qty_input")
                                    )
                                    OutlinedTextField(
                                        value = lineItemRate,
                                        onValueChange = { raw ->
                                            val clean = raw.toEnglishDigits().filter { it in '0'..'9' || it == '.' }
                                            if (clean.count { it == '.' } <= 1) lineItemRate = clean
                                        },
                                        label = {
                                            Text(
                                                when (strings.code) {
                                                    "gu" -> "ભાવ (₹)"
                                                    "hi" -> "दर (₹)"
                                                    else -> "Rate (₹)"
                                                },
                                                fontSize = 12.sp
                                            )
                                        },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        colors = textFieldColors,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("customer_qr_line_item_rate_input")
                                    )
                                    Button(
                                        onClick = {
                                            val cleanName = lineItemName.trim()
                                            val qty = (lineItemQty.toEnglishDigits().toDoubleOrNull() ?: 1.0).coerceAtLeast(0.01)
                                            val rate = lineItemRate.toEnglishDigits().toDoubleOrNull() ?: 0.0
                                            if (cleanName.isNotBlank() && rate > 0.0) {
                                                customLineItems.add(
                                                    CustomBillLineItem(
                                                        id = nextLineItemId++.toLong(),
                                                        name = cleanName,
                                                        qty = qty,
                                                        rate = rate
                                                    )
                                                )
                                                lineItemName = ""
                                                lineItemQty = "1"
                                                lineItemRate = ""
                                                errorMessage = null
                                            }
                                        },
                                        colors = appFilledButtonColors(BrandTealPrimary),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("customer_qr_add_line_item_button")
                                    ) {
                                        Text(text = strings.add, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // Added Custom Line Items Summary
                    if (customLineItems.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF0FDF4),
                            border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("customer_qr_line_items_list")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                customLineItems.forEach { item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${item.name} • ${BillItemsCodec.formatQuantity(item.qty)} × ${EnglishFormatters.intAmount(item.rate)}".toEnglishDigits(),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = EnglishFormatters.intAmount(item.lineTotal),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AccentGreenDark
                                        )
                                        IconButton(
                                            onClick = { customLineItems.remove(item) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = strings.delete,
                                                tint = AlertRedDark,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Customer Name & Phone Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customerName,
                            onValueChange = {
                                customerName = it
                                errorMessage = null
                            },
                            label = {
                                Text(
                                    text = if (selectedMode == "ઉધાર") {
                                        "${strings.customerOrPartyName} *"
                                    } else {
                                        strings.customerOrPartyName
                                    },
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = BrandTealPrimary, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            colors = textFieldColors,
                            modifier = Modifier
                                .weight(1.15f)
                                .testTag("customer_qr_customer_name_input")
                        )
                        OutlinedTextField(
                            value = customerPhone,
                            onValueChange = { raw ->
                                val clean = raw.toEnglishDigits().filter { it.isDigit() }
                                if (clean.length <= 10) customerPhone = clean
                            },
                            label = { Text("Mobile", fontSize = 12.sp, maxLines = 1) },
                            leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = BrandTealPrimary, modifier = Modifier.size(18.dp)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            colors = textFieldColors,
                            modifier = Modifier
                                .weight(0.85f)
                                .testTag("customer_qr_customer_phone_input")
                        )
                    }

                    // Bill Note & Optional Discount Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = billNote,
                            onValueChange = { billNote = it },
                            label = {
                                Text(
                                    text = when (strings.code) {
                                        "gu" -> "વિગત / નોંધ (વૈકલ્પિક)"
                                        "hi" -> "विवरण / नोट (वैकल्पिक)"
                                        else -> "Bill Note (Optional)"
                                    },
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            colors = textFieldColors,
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("customer_qr_bill_note_input")
                        )
                        OutlinedTextField(
                            value = discountInput,
                            onValueChange = { raw ->
                                val clean = raw.toEnglishDigits().filter { it in '0'..'9' || it == '.' }
                                if (clean.count { it == '.' } <= 1) {
                                    discountInput = clean
                                    errorMessage = null
                                }
                            },
                            label = { Text(strings.posDiscountLabel, fontSize = 12.sp, maxLines = 1) },
                            prefix = { Text("₹", fontSize = 12.sp, color = TextSecondary) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = textFieldColors,
                            modifier = Modifier
                                .weight(0.7f)
                                .testTag("customer_qr_discount_input")
                        )
                    }

                    // Payment Mode Selector: UPI / Cash / Udhar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Triple("UPI", strings.modeUpi, "customer_qr_mode_UPI"),
                            Triple("Cash", strings.modeCash, "customer_qr_mode_CASH"),
                            Triple("ઉધાર", strings.modeUdhar, "customer_qr_mode_UDHAR")
                        ).forEach { (modeKey, modeLabel, tag) ->
                            val isSelected = selectedMode == modeKey
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) BrandTealDark else Color(0xFFF1F5F9),
                                border = BorderStroke(1.dp, if (isSelected) BrandTealDark else Color(0xFFCBD5E1)),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedMode = modeKey
                                        errorMessage = null
                                    }
                                    .testTag(tag)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)) {
                                    Text(
                                        text = modeLabel,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color.White else TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Live Dynamic Customer Display QR Card
            LiveCustomerQrCard(
                netPayableAmount = netPayableAmount,
                upiVpa = profile.upiVpa,
                qrBitmap = qrBitmap,
                onCopyVpa = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("vpa", profile.upiVpa))
                    Toast.makeText(context, strings.copied, Toast.LENGTH_SHORT).show()
                }
            )
        }

        // Sticky Bottom Custom Bill Creation CTA
        Surface(
            color = Color.White,
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (errorMessage != null) {
                    Text(
                        text = "⚠️ $errorMessage",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = AlertRedDark,
                        modifier = Modifier.testTag("customer_qr_error_text")
                    )
                }

                val createBtnLabel = when (strings.code) {
                    "gu" -> if (netPayableAmount > 0.0) {
                        "કસ્ટમ બિલ બનાવો • ${EnglishFormatters.decimalAmount(netPayableAmount)}"
                    } else "કસ્ટમ બિલ બનાવો"
                    "hi" -> if (netPayableAmount > 0.0) {
                        "कस्टम बिल बनाएं • ${EnglishFormatters.decimalAmount(netPayableAmount)}"
                    } else "कस्टम बिल बनाएं"
                    else -> if (netPayableAmount > 0.0) {
                        "Create Custom Bill • ${EnglishFormatters.decimalAmount(netPayableAmount)}"
                    } else "Create Custom Bill"
                }

                Button(
                    onClick = {
                        val (ok, msg) = viewModel.createCustomQrBill(
                            amount = grossAmount,
                            customerName = customerName,
                            customerPhone = customerPhone,
                            billDescription = combinedDescription,
                            discountAmount = discountAmount,
                            paymentMode = selectedMode,
                            onBillCreated = { createdTx ->
                                createdBillReceipt = createdTx
                            },
                            onError = { asyncErr ->
                                errorMessage = asyncErr
                            }
                        )
                        if (!ok) {
                            errorMessage = msg
                        } else {
                            errorMessage = null
                        }
                    },
                    colors = appFilledButtonColors(AccentGreenDark),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("customer_qr_paid_button")
                ) {
                    Icon(imageVector = Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = createBtnLabel,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    val receiptTx = createdBillReceipt
    if (receiptTx != null) {
        CustomQrBillReceiptDialog(
            storeName = profile.storeName,
            transaction = receiptTx,
            onCreateAnother = {
                createdBillReceipt = null
                resetForm()
            },
            onDone = {
                createdBillReceipt = null
                onBack()
            }
        )
    }
}

@Composable
private fun CustomerQrTopHeader(
    storeName: String,
    subtitle: String,
    timerLabel: String,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.dp, Color(0xFFE2E8F0), CircleShape)
                .testTag("customer_qr_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = strings.back,
                tint = BrandTealDark
            )
        }

        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(1.dp, Color(0xFF0284C7).copy(alpha = 0.3f), CircleShape)
                    .padding(2.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.mypay_logo),
                    contentDescription = strings.appName,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = storeName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        color = BrandTealDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = null,
                        tint = AccentGreenSell,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = WarningAmber.copy(alpha = 0.15f),
            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.HourglassBottom,
                    contentDescription = null,
                    tint = WarningAmberDark,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = timerLabel,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = WarningAmberDark
                )
            }
        }
    }
}

@Composable
private fun LiveCustomerQrCard(
    netPayableAmount: Double,
    upiVpa: String,
    qrBitmap: Bitmap?,
    onCopyVpa: () -> Unit
) {
    val strings = LocalAppStrings.current
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.8.dp, CardBorderHighlightTeal),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("customer_display_qr_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = strings.posTotalBillPayable,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextSecondary
            )
            Text(
                text = EnglishFormatters.decimalAmount(netPayableAmount),
                fontSize = 32.sp,
                fontWeight = FontWeight.Black,
                color = BrandTealPrimary,
                modifier = Modifier.testTag("customer_qr_live_amount_text")
            )

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(220.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .border(1.5.dp, Color(0xFF0F172A), RoundedCornerShape(16.dp))
                    .padding(12.dp)
            ) {
                qrBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = strings.qrVerifiedMerchant,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = strings.qrScanPrompt,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF334155),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = Color(0xFFE2E8F0))
            Spacer(modifier = Modifier.height(10.dp))

            // Merchant VPA Bar with 1-click copy button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFF1F5F9))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.qrVerifiedMerchant,
                        fontSize = 11.5.sp,
                        color = TextSecondary
                    )
                    Text(
                        text = upiVpa.toEnglishDigits(),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = BrandTealDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = onCopyVpa,
                    colors = appFilledButtonColors(BrandTealPrimary),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag("copy_merchant_vpa_button")
                ) {
                    Icon(imageVector = Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.qrCopyUpi,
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
