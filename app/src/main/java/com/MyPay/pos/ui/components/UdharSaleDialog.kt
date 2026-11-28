package com.MyPay.pos.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Button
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
import androidx.compose.ui.zIndex
import com.MyPay.pos.data.model.BillItemsCodec
import com.MyPay.pos.data.model.CartItem
import com.MyPay.pos.data.model.CategoryDiscountCatalog
import com.MyPay.pos.data.model.CategoryDiscountRule
import com.MyPay.pos.data.model.CustomerEntity
import com.MyPay.pos.ui.localization.EnglishFormatters
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentBlueBuy
import com.MyPay.pos.ui.theme.AccentBlueDark
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.CardBorderHighlightAmber
import com.MyPay.pos.ui.theme.CardBorderHighlightBlue
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.WarningAmberDark
import com.MyPay.pos.ui.theme.appDropdownMenuItemColors
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UdharSaleDialog(
    initialCustomerName: String,
    initialCustomerPhone: String,
    initialPartyId: Long?,
    initialAmount: Double,
    grossAmount: Double,
    discountAmount: Double,
    initialNotes: String,
    cartItems: Map<Long, CartItem>,
    categoryDiscountRules: Map<String, CategoryDiscountRule>,
    isDiscountManuallyOverridden: Boolean,
    savedCustomers: List<CustomerEntity>,
    existingParties: List<String>,
    notificationMessage: String? = null,
    onDismissNotification: () -> Unit = {},
    onDismiss: () -> Unit,
    onConfirmUdhar: (customerName: String, customerPhone: String, partyId: Long?, amount: Double?, notes: String) -> Pair<Boolean, String>
) {
    val strings = LocalAppStrings.current
    val cartItemsCount = cartItems.size
    var customerName by remember(initialCustomerName) { mutableStateOf(initialCustomerName) }
    var customerPhone by remember(initialCustomerPhone) { mutableStateOf(initialCustomerPhone) }
    var selectedCustomerId by remember(initialCustomerName, initialPartyId) { mutableStateOf(initialPartyId) }
    var amountText by remember(initialAmount) {
        mutableStateOf(if (initialAmount > 0) initialAmount.toInt().toString().toEnglishDigits() else "")
    }
    var notes by remember(initialNotes) { mutableStateOf(initialNotes) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var customerDropdownExpanded by remember { mutableStateOf(false) }

    val activeCustomers = remember(savedCustomers) { savedCustomers.filter { it.isActive } }
    val launchPhonePicker = rememberPhoneBookPickerLauncher(
        onContactPicked = { picked ->
            if (picked.name.isNotBlank()) customerName = picked.name
            if (picked.phone.isNotBlank()) customerPhone = picked.phone
            selectedCustomerId = null
            errorMsg = null
        },
        onUnavailable = {
            errorMsg = strings.phoneBookUnavailableMsg
        }
    )

    val fieldColors = appOutlinedTextFieldColors(
        accentColor = AccentBlueBuy,
        labelAccentColor = AccentBlueDark
    )

    SafeModalCardDialog(
        onDismissRequest = onDismiss
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, CardBorderHighlightBlue),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("udhar_sale_dialog")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Pinned Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(AccentBlueBuy.copy(alpha = 0.14f))
                            ) {
                                Icon(imageVector = Icons.Default.Book, contentDescription = null, tint = AccentBlueDark, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "📒 ${strings.udharTitle}",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Black,
                                    color = AccentBlueDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = strings.udharSub,
                                    fontSize = 10.sp,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                        }
                    }
                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    // Scrollable Middle Form Fields
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {

                    // Bill Amount Summary / Input
                    if (cartItemsCount > 0) {
                        val discountSummary = remember(cartItems, categoryDiscountRules) {
                            CategoryDiscountCatalog.calculateCartDiscount(cartItems.values, categoryDiscountRules)
                        }
                        val udharLines = remember(cartItems, strings.code, discountSummary, isDiscountManuallyOverridden) {
                            BillItemsCodec.fromCartItems(
                                cartItems = cartItems.values,
                                localizedName = { it.localizedName(strings.code) },
                                localizedUnit = { strings.localizedUnit(it) },
                                discountDetails = if (!isDiscountManuallyOverridden) discountSummary.itemDetails else emptyMap()
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFEFF6FF),
                            border = BorderStroke(1.5.dp, Color(0xFF93C5FD)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${strings.udharBillSummary} ($cartItemsCount ${strings.itemsLabel})".toEnglishDigits(),
                                    fontSize = 11.sp,
                                    color = AccentBlueDark,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = EnglishFormatters.intAmount(initialAmount),
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Black,
                                    color = AccentBlueDark,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                ItemizedBreakdownTable(
                                    items = udharLines,
                                    subtotalAmount = grossAmount,
                                    discountAmount = discountAmount,
                                    finalTotalAmount = initialAmount,
                                    isPurchaseDefault = false,
                                    compact = true,
                                    accentColor = AccentBlueDark,
                                    containerColor = Color.White,
                                    borderColor = Color(0xFFBFDBFE)
                                )
                                Text(
                                    text = "✓ ${strings.udharAutoDeductStock}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AccentGreenDark,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { input ->
                                amountText = input.toEnglishDigits().filter { it in '0'..'9' || it == '.' }
                                errorMsg = null
                            },
                            label = { Text(strings.amountRupee) },
                            placeholder = { Text("500") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("udhar_amount_input")
                        )
                    }

                    // Saved Active Customer Dropdown
                    if (activeCustomers.isNotEmpty()) {
                        ExposedDropdownMenuBox(
                            expanded = customerDropdownExpanded,
                            onExpandedChange = { customerDropdownExpanded = !customerDropdownExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val selectedLabel = activeCustomers.firstOrNull {
                                it.name.equals(customerName.trim(), ignoreCase = true)
                            }?.let { c ->
                                if (c.phone.isNotBlank()) "${c.name} (${c.phone})" else c.name
                            } ?: strings.selectSavedCustomerHint
                            OutlinedTextField(
                                value = selectedLabel.toEnglishDigits(),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(strings.selectSavedCustomerHint, fontSize = 11.sp) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = customerDropdownExpanded) },
                                colors = fieldColors,
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .testTag("udhar_saved_customer_dropdown")
                            )
                            ExposedDropdownMenu(
                                expanded = customerDropdownExpanded,
                                onDismissRequest = { customerDropdownExpanded = false },
                                containerColor = Color.White
                            ) {
                                activeCustomers.forEach { customer ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (customer.phone.isNotBlank()) "${customer.name} • ${customer.phone}".toEnglishDigits() else customer.name.toEnglishDigits(),
                                                color = TextPrimary,
                                                fontSize = 12.sp
                                            )
                                        },
                                        colors = appDropdownMenuItemColors(textColor = TextPrimary),
                                        onClick = {
                                            customerName = customer.name
                                            customerPhone = customer.phone
                                            selectedCustomerId = customer.id
                                            errorMsg = null
                                            customerDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Customer Name Input (Required) + Phone Book Picker
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customerName,
                            onValueChange = {
                                customerName = it
                                selectedCustomerId = activeCustomers.firstOrNull { c -> c.name.equals(it.trim(), ignoreCase = true) }?.id
                                errorMsg = null
                            },
                            label = { Text(strings.udharCustomerRequired) },
                            placeholder = { Text(strings.customerOrPartyName) },
                            leadingIcon = { Icon(imageVector = Icons.Default.Person, contentDescription = null, tint = AccentBlueBuy) },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("udhar_customer_name_input")
                        )
                        IconButton(
                            onClick = launchPhonePicker,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(AccentBlueBuy.copy(alpha = 0.12f))
                                .testTag("udhar_pick_phonebook_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Contacts,
                                contentDescription = strings.pickFromPhoneBook,
                                tint = AccentBlueDark,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Customer Mobile Number (Auto-filled & Editable)
                    OutlinedTextField(
                        value = customerPhone,
                        onValueChange = {
                            val cleaned = it.toEnglishDigits().filter { c -> c.isDigit() }
                            if (cleaned.length <= 15) customerPhone = cleaned
                        },
                        label = { Text(strings.mobileNumberLabel) },
                        leadingIcon = { Icon(imageVector = Icons.Default.Phone, contentDescription = null, tint = AccentBlueBuy) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("udhar_customer_phone_input")
                    )

                    // Quick pick existing Khatavahi & Saved Customers
                    val quickPickParties = remember(activeCustomers, existingParties) {
                        val savedNames = activeCustomers.map { it.name }
                        (savedNames + existingParties.filter { p -> savedNames.none { it.equals(p, ignoreCase = true) } }).take(8)
                    }
                    if (quickPickParties.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            quickPickParties.forEach { party ->
                                val selected = customerName.equals(party, ignoreCase = true)
                                val matchedCust = activeCustomers.firstOrNull { it.name.equals(party, ignoreCase = true) }
                                val matchedPhone = matchedCust?.phone.orEmpty()
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) AccentBlueBuy else Color(0xFFF1F5F9),
                                    border = BorderStroke(1.dp, if (selected) AccentBlueBuy else Color(0xFFCBD5E1)),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            customerName = party
                                            selectedCustomerId = matchedCust?.id
                                            if (matchedPhone.isNotBlank()) customerPhone = matchedPhone
                                            errorMsg = null
                                        }
                                ) {
                                    Text(
                                        text = if (matchedPhone.isNotBlank()) "$party • $matchedPhone".toEnglishDigits() else party.toEnglishDigits(),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) Color.White else Color(0xFF334155),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Notes / Due Info
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(strings.udharDueNotesLabel) },
                        placeholder = { Text("15 Days") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("udhar_notes_input")
                    )

                    // Live Ledger Destination Preview
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFEF3C7),
                        border = BorderStroke(1.2.dp, CardBorderHighlightAmber),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val displayParty = customerName.trim().ifBlank { strings.customerOrPartyName }
                        val displayAmt = if (cartItemsCount > 0) initialAmount.toInt() else (amountText.toDoubleOrNull()?.toInt() ?: 0)
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = strings.udharLedgerPreviewTitle,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = WarningAmberDark
                            )
                            Text(
                                text = "• ${strings.ledgerTabDailyBook}: 🏷️ ${strings.presetUdharSale} (₹$displayAmt)\n• ${strings.ledgerTabKhatavahi}: $displayParty ➔ 🔵 ${strings.khatavahiUdharBal}\n• ${strings.ledgerTabRojmel}: ➔ 🔵 ${strings.khatavahiUdharSide}".toEnglishDigits(),
                                fontSize = 10.sp,
                                color = Color(0xFF1E293B),
                                lineHeight = 15.sp
                            )
                        }
                    }

                    errorMsg?.let { msg ->
                        Text(
                            text = msg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = AlertRedDark
                        )
                    }

                    } // End Scrollable Middle Form Fields

                    // Pinned Bottom Save Udhar Footer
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
                                    val amtOverride = if (cartItemsCount > 0) null else amountText.toDoubleOrNull()
                                    val (ok, msg) = onConfirmUdhar(customerName, customerPhone.trim(), selectedCustomerId, amtOverride, notes)
                                    if (!ok) {
                                        errorMsg = msg
                                    }
                                },
                                colors = appFilledButtonColors(containerColor = AccentBlueBuy),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = ResponsiveButtonContentPadding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("confirm_udhar_sale_button")
                            ) {
                                Text(
                                    text = strings.udharSaveBtn,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    lineHeight = 15.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            TopNotificationPopup(
                message = notificationMessage,
                onDismiss = onDismissNotification,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(100f)
                    .padding(top = 4.dp, start = 4.dp, end = 4.dp)
                    .testTag("udhar_dialog_notification_popup")
            )
        }
    }
}
