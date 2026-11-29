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
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.MyPay.pos.data.model.CustomerEntity
import com.MyPay.pos.data.model.MerchantStaffMember
import com.MyPay.pos.data.model.SupplierEntity
import com.MyPay.pos.security.MerchantRole
import com.MyPay.pos.security.RbacPolicy
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentBlueBuy
import com.MyPay.pos.ui.theme.AccentBlueDark
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightBlue
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors

private data class PendingDirectoryDelete(
    val id: Long,
    val name: String,
    val isCustomer: Boolean
)

internal fun sanitizeDirectoryDecimalInput(raw: String): String {
    val english = raw.toEnglishDigits()
    val builder = StringBuilder(english.length + 1)
    var hasDecimalPoint = false
    for (ch in english) {
        when {
            ch.isDigit() -> builder.append(ch)
            ch == '.' && !hasDecimalPoint -> {
                if (builder.isEmpty()) {
                    builder.append('0')
                }
                builder.append('.')
                hasDecimalPoint = true
            }
        }
    }
    return builder.toString()
}

internal fun formatDirectoryBalanceForInput(balance: Double): String {
    if (balance <= 0.0) return ""
    return if (balance % 1.0 == 0.0) {
        balance.toLong().toString()
    } else {
        balance.toBigDecimal().stripTrailingZeros().toPlainString()
    }
}

internal fun findMatchingCustomerId(
    customers: List<CustomerEntity>,
    name: String,
    phone: String
): Long {
    val cleanName = name.trim()
    val cleanPhone = phone.trim()
    if (cleanName.isBlank() && cleanPhone.isBlank()) return 0L
    return customers.firstOrNull { c ->
        (cleanName.isNotBlank() && c.name.trim().equals(cleanName, ignoreCase = true)) ||
            (cleanPhone.isNotBlank() && c.phone.trim() == cleanPhone)
    }?.id ?: 0L
}

internal fun findMatchingSupplierId(
    suppliers: List<SupplierEntity>,
    name: String,
    phone: String
): Long {
    val cleanName = name.trim()
    val cleanPhone = phone.trim()
    if (cleanName.isBlank() && cleanPhone.isBlank()) return 0L
    return suppliers.firstOrNull { s ->
        (cleanName.isNotBlank() && s.name.trim().equals(cleanName, ignoreCase = true)) ||
            (cleanPhone.isNotBlank() && s.phone.trim() == cleanPhone)
    }?.id ?: 0L
}

@Composable
fun CustomersSuppliersDialog(
    customers: List<CustomerEntity>,
    suppliers: List<SupplierEntity>,
    canManageCustomers: Boolean,
    canManageSuppliers: Boolean,
    onSaveDirectoryContact: (
        name: String,
        phone: String,
        email: String,
        address: String,
        gstNumber: String,
        notes: String,
        balance: Double,
        isActive: Boolean,
        saveAsCustomer: Boolean,
        saveAsSupplier: Boolean,
        existingCustomerId: Long,
        existingSupplierId: Long
    ) -> Unit,
    onToggleCustomerActive: (CustomerEntity) -> Unit,
    onDeleteCustomer: (Long) -> Unit,
    onToggleSupplierActive: (SupplierEntity) -> Unit,
    onDeleteSupplier: (Long) -> Unit,
    onOpenPartyLedger: ((String) -> Unit)? = null,
    onNotifyMessage: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current

    SafeModalCardDialog(
        onDismissRequest = onDismiss
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("customers_suppliers_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Pinned Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Storefront, contentDescription = null, tint = BrandTealPrimary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.settingsCustomersSuppliersBtn,
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp,
                            color = BrandTealDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                    }
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Bounded Unified Scrollable Directory Body
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    CustomerSupplierDirectoryContent(
                        customers = customers,
                        suppliers = suppliers,
                        canManageCustomers = canManageCustomers,
                        canManageSuppliers = canManageSuppliers,
                        embeddedInLedger = false,
                        onSaveDirectoryContact = onSaveDirectoryContact,
                        onToggleCustomerActive = onToggleCustomerActive,
                        onDeleteCustomer = onDeleteCustomer,
                        onToggleSupplierActive = onToggleSupplierActive,
                        onDeleteSupplier = onDeleteSupplier,
                        onOpenPartyLedger = onOpenPartyLedger,
                        onNotifyMessage = onNotifyMessage,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
fun CustomerSupplierDirectoryContent(
    customers: List<CustomerEntity>,
    suppliers: List<SupplierEntity>,
    canManageCustomers: Boolean,
    canManageSuppliers: Boolean,
    embeddedInLedger: Boolean,
    onSaveDirectoryContact: (
        name: String,
        phone: String,
        email: String,
        address: String,
        gstNumber: String,
        notes: String,
        balance: Double,
        isActive: Boolean,
        saveAsCustomer: Boolean,
        saveAsSupplier: Boolean,
        existingCustomerId: Long,
        existingSupplierId: Long
    ) -> Unit,
    onToggleCustomerActive: (CustomerEntity) -> Unit,
    onDeleteCustomer: (Long) -> Unit,
    onToggleSupplierActive: (SupplierEntity) -> Unit,
    onDeleteSupplier: (Long) -> Unit,
    onOpenPartyLedger: ((String) -> Unit)? = null,
    onNotifyMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val fieldColors = appOutlinedTextFieldColors()

    var activeTab by remember { mutableStateOf("CUSTOMERS") } // CUSTOMERS | SUPPLIERS
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") } // ALL | ACTIVE | INACTIVE

    // Form State (Add / Edit / Picked from Phone Book)
    var isFormVisible by remember { mutableStateOf(false) }
    var editingCustomerId by remember { mutableStateOf(0L) }
    var editingSupplierId by remember { mutableStateOf(0L) }
    var editingRoleHint by remember { mutableStateOf<String?>(null) } // null = new/picked, "CUSTOMER", "SUPPLIER"
    var nameInput by remember { mutableStateOf("") }
    var phoneInput by remember { mutableStateOf("") }
    var emailInput by remember { mutableStateOf("") }
    var addressInput by remember { mutableStateOf("") }
    var gstInput by remember { mutableStateOf("") }
    var notesInput by remember { mutableStateOf("") }
    var balanceInput by remember { mutableStateOf("") }
    var isActiveInput by remember { mutableStateOf(true) }
    var pendingDeleteParty by remember { mutableStateOf<PendingDirectoryDelete?>(null) }

    fun resetForm() {
        editingCustomerId = 0L
        editingSupplierId = 0L
        editingRoleHint = null
        nameInput = ""
        phoneInput = ""
        emailInput = ""
        addressInput = ""
        gstInput = ""
        notesInput = ""
        balanceInput = ""
        isActiveInput = true
        isFormVisible = false
    }

    val launchPhonePicker = rememberPhoneBookPickerLauncher(
        onContactPicked = { picked ->
            editingCustomerId = 0L
            editingSupplierId = 0L
            editingRoleHint = null
            if (picked.name.isNotBlank()) nameInput = picked.name
            if (picked.phone.isNotBlank()) phoneInput = picked.phone
            isActiveInput = true
            isFormVisible = true
        },
        onUnavailable = {
            onNotifyMessage(strings.phoneBookUnavailableMsg)
        }
    )

    val filteredCustomers = remember(customers, searchQuery, statusFilter) {
        val q = searchQuery.trim()
        customers.filter { c ->
            val matchesStatus = when (statusFilter) {
                "ACTIVE" -> c.isActive
                "INACTIVE" -> !c.isActive
                else -> true
            }
            val matchesSearch = q.isBlank() ||
                c.name.contains(q, ignoreCase = true) ||
                c.phone.contains(q, ignoreCase = true) ||
                c.gstNumber.contains(q, ignoreCase = true)
            matchesStatus && matchesSearch
        }
    }

    val filteredSuppliers = remember(suppliers, searchQuery, statusFilter) {
        val q = searchQuery.trim()
        suppliers.filter { s ->
            val matchesStatus = when (statusFilter) {
                "ACTIVE" -> s.isActive
                "INACTIVE" -> !s.isActive
                else -> true
            }
            val matchesSearch = q.isBlank() ||
                s.name.contains(q, ignoreCase = true) ||
                s.phone.contains(q, ignoreCase = true) ||
                s.gstNumber.contains(q, ignoreCase = true)
            matchesStatus && matchesSearch
        }
    }

    val customerNamesLower = remember(customers) { customers.map { it.name.trim().lowercase() }.toSet() }
    val supplierNamesLower = remember(suppliers) { suppliers.map { it.name.trim().lowercase() }.toSet() }

    val targetToDelete = pendingDeleteParty
    if (targetToDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteParty = null },
            containerColor = Color.White,
            title = {
                Text(
                    text = "${strings.delete} ${targetToDelete.name}?",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            },
            text = {
                val roleLabel = if (targetToDelete.isCustomer) strings.customersTabLabel else strings.suppliersTabLabel
                Text(
                    text = "${targetToDelete.name} ($roleLabel)",
                    fontSize = 13.sp,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (targetToDelete.isCustomer) {
                            onDeleteCustomer(targetToDelete.id)
                            if (editingCustomerId == targetToDelete.id) resetForm()
                        } else {
                            onDeleteSupplier(targetToDelete.id)
                            if (editingSupplierId == targetToDelete.id) resetForm()
                        }
                        pendingDeleteParty = null
                    },
                    colors = appFilledButtonColors(AlertRedDark),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag("directory_delete_confirm_button")
                ) {
                    Text(strings.delete, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteParty = null },
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag("directory_delete_cancel_button")
                ) {
                    Text(strings.cancel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
                }
            },
            modifier = Modifier.testTag("directory_delete_confirm_dialog")
        )
    }

    // Single unified scrollable LazyColumn prevents small-screen clipping when the Add/Edit form expands
    LazyColumn(
        modifier = modifier.testTag("directory_unified_lazy_column"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = if (embeddedInLedger) 16.dp else 12.dp)
    ) {
        // Tab Switcher: Customers vs Suppliers
        item(key = "directory_tabs") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    Triple("CUSTOMERS", "${strings.customersTabLabel} (${customers.size})".toEnglishDigits(), BrandTealPrimary),
                    Triple("SUPPLIERS", "${strings.suppliersTabLabel} (${suppliers.size})".toEnglishDigits(), AccentBlueBuy)
                ).forEach { (key, label, activeColor) ->
                    val selected = activeTab == key
                    Button(
                        onClick = { activeTab = key },
                        colors = appFilledButtonColors(
                            containerColor = if (selected) activeColor else Color(0xFFF1F5F9),
                            contentColor = if (selected) Color.White else TextPrimary
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("directory_tab_$key")
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Action Buttons Row: Pick from Phone Book + Add New Contact
        if (canManageCustomers || canManageSuppliers) {
            item(key = "directory_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = launchPhonePicker,
                        colors = appFilledButtonColors(containerColor = BrandTealDark),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1.15f)
                            .heightIn(min = 46.dp)
                            .testTag("pick_phonebook_contact_btn")
                    ) {
                        Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.pickFromPhoneBook,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            if (isFormVisible && editingRoleHint == null && nameInput.isBlank() && phoneInput.isBlank()) {
                                resetForm()
                            } else {
                                editingCustomerId = 0L
                                editingSupplierId = 0L
                                editingRoleHint = null
                                nameInput = ""
                                phoneInput = ""
                                emailInput = ""
                                addressInput = ""
                                gstInput = ""
                                notesInput = ""
                                balanceInput = ""
                                isActiveInput = true
                                isFormVisible = true
                            }
                        },
                        colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                        border = BorderStroke(1.2.dp, BrandTealPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(0.85f)
                            .heightIn(min = 46.dp)
                            .testTag("directory_toggle_add_form_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.addNewPartyBtn,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // Expandable Add / Edit Contact Form (Also holds picked Phone Book data safely for local editing)
        if (isFormVisible) {
            item(key = "directory_contact_form") {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                    border = BorderStroke(1.5.dp, CardBorderHighlightBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("directory_contact_form_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (editingRoleHint != null) strings.editPartyTitle else strings.addNewPartyBtn,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = BrandTealDark
                            )
                            IconButton(onClick = { resetForm() }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }

                        Text(
                            text = "ℹ️ ${strings.contactPhoneBookNote}",
                            fontSize = 11.5.sp,
                            color = AccentBlueDark,
                            lineHeight = 15.sp
                        )

                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = { Text(strings.contactNameLabel, fontSize = 12.sp) },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("directory_name_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = {
                                    val cleaned = it.toEnglishDigits().filter { c -> c.isDigit() }
                                    if (cleaned.length <= 15) phoneInput = cleaned
                                },
                                label = { Text(strings.mobileNumberLabel, fontSize = 12.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier
                                    .weight(1.2f)
                                    .testTag("directory_phone_input")
                            )
                            OutlinedTextField(
                                value = balanceInput,
                                onValueChange = { balanceInput = sanitizeDirectoryDecimalInput(it) },
                                label = { Text(strings.amountRupee, fontSize = 12.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier
                                    .weight(0.8f)
                                    .testTag("directory_balance_input")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = emailInput,
                                onValueChange = { emailInput = it },
                                label = { Text(strings.authEmailLabel.replace("*", "").trim(), fontSize = 12.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("directory_email_input")
                            )
                            OutlinedTextField(
                                value = gstInput,
                                onValueChange = { gstInput = it.uppercase() },
                                label = { Text(strings.contactGstLabel, fontSize = 12.sp) },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("directory_gst_input")
                            )
                        }

                        OutlinedTextField(
                            value = addressInput,
                            onValueChange = { addressInput = it },
                            label = { Text(strings.contactAddressLabel, fontSize = 12.sp) },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("directory_address_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = notesInput,
                                onValueChange = { notesInput = it },
                                label = { Text(strings.notesOptional, fontSize = 12.sp) },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("directory_notes_input")
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Text(
                                    text = if (isActiveInput) strings.activeLabel else strings.inactiveLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isActiveInput) AccentGreenDark else AlertRedDark
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Switch(
                                    checked = isActiveInput,
                                    onCheckedChange = { isActiveInput = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = AccentGreenDark,
                                        uncheckedThumbColor = Color.White,
                                        uncheckedTrackColor = Color(0xFF94A3B8)
                                    ),
                                    modifier = Modifier.testTag("directory_form_active_switch")
                                )
                            }
                        }

                        // 1-Click Save Action Row (Save Customer / Save Supplier / Save Both)
                        val isNameValid = nameInput.trim().isNotBlank()
                        val parsedBalance = balanceInput.toDoubleOrNull() ?: 0.0

                        if (editingRoleHint == null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (canManageCustomers) {
                                    Button(
                                        onClick = {
                                            onSaveDirectoryContact(
                                                nameInput, phoneInput, emailInput, addressInput, gstInput, notesInput,
                                                parsedBalance, isActiveInput, true, false, 0L, 0L
                                            )
                                            activeTab = "CUSTOMERS"
                                            resetForm()
                                        },
                                        enabled = isNameValid,
                                        colors = appFilledButtonColors(BrandTealPrimary),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 46.dp)
                                            .testTag("directory_save_customer_btn")
                                    ) {
                                        Text(
                                            text = strings.saveAsCustomerBtn,
                                            fontSize = 11.5.sp,
                                            lineHeight = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (canManageSuppliers) {
                                    Button(
                                        onClick = {
                                            onSaveDirectoryContact(
                                                nameInput, phoneInput, emailInput, addressInput, gstInput, notesInput,
                                                parsedBalance, isActiveInput, false, true, 0L, 0L
                                            )
                                            activeTab = "SUPPLIERS"
                                            resetForm()
                                        },
                                        enabled = isNameValid,
                                        colors = appFilledButtonColors(AccentBlueBuy),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 46.dp)
                                            .testTag("directory_save_supplier_btn")
                                    ) {
                                        Text(
                                            text = strings.saveAsSupplierBtn,
                                            fontSize = 11.5.sp,
                                            lineHeight = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (canManageCustomers && canManageSuppliers) {
                                    Button(
                                        onClick = {
                                            val matchedCustId = findMatchingCustomerId(customers, nameInput, phoneInput)
                                            val matchedSupId = findMatchingSupplierId(suppliers, nameInput, phoneInput)
                                            onSaveDirectoryContact(
                                                nameInput, phoneInput, emailInput, addressInput, gstInput, notesInput,
                                                parsedBalance, isActiveInput, true, true, matchedCustId, matchedSupId
                                            )
                                            resetForm()
                                        },
                                        enabled = isNameValid,
                                        colors = appFilledButtonColors(AccentGreenDark),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 46.dp)
                                            .testTag("directory_save_both_btn")
                                    ) {
                                        Text(
                                            text = strings.saveAsBothBtn,
                                            fontSize = 11.5.sp,
                                            lineHeight = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        val saveCust = editingRoleHint == "CUSTOMER"
                                        val saveSup = editingRoleHint == "SUPPLIER"
                                        onSaveDirectoryContact(
                                            nameInput, phoneInput, emailInput, addressInput, gstInput, notesInput,
                                            parsedBalance, isActiveInput, saveCust, saveSup, editingCustomerId, editingSupplierId
                                        )
                                        resetForm()
                                    },
                                    enabled = isNameValid,
                                    colors = appFilledButtonColors(BrandTealDark),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 46.dp)
                                        .testTag("directory_update_contact_btn")
                                ) {
                                    Text(strings.save, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                }

                                if (canManageCustomers && canManageSuppliers) {
                                    Button(
                                        onClick = {
                                            val resolvedCustomerId = if (editingCustomerId > 0L) {
                                                editingCustomerId
                                            } else {
                                                findMatchingCustomerId(customers, nameInput, phoneInput)
                                            }
                                            val resolvedSupplierId = if (editingSupplierId > 0L) {
                                                editingSupplierId
                                            } else {
                                                findMatchingSupplierId(suppliers, nameInput, phoneInput)
                                            }
                                            onSaveDirectoryContact(
                                                nameInput, phoneInput, emailInput, addressInput, gstInput, notesInput,
                                                parsedBalance, isActiveInput, true, true, resolvedCustomerId, resolvedSupplierId
                                            )
                                            resetForm()
                                        },
                                        enabled = isNameValid,
                                        colors = appFilledButtonColors(AccentGreenDark),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 46.dp)
                                            .testTag("directory_update_both_btn")
                                    ) {
                                        Text(
                                            text = strings.saveAsBothBtn,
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
                }
            }
        }

        // Search by Name or Mobile
        item(key = "directory_search") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.searchNameOrMobileHint, fontSize = 12.5.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = BrandTealPrimary) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("directory_search_input")
            )
        }

        // Filter Chips: All / Active / Inactive
        item(key = "directory_filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "ALL" to strings.all,
                    "ACTIVE" to strings.activeLabel,
                    "INACTIVE" to strings.inactiveLabel
                ).forEach { (key, label) ->
                    val selected = statusFilter == key
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) BrandTealDark else Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, if (selected) BrandTealDark else Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { statusFilter = key }
                            .testTag("directory_filter_$key")
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) Color.White else Color(0xFF334155),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Directory List Items
        if (activeTab == "CUSTOMERS") {
            if (filteredCustomers.isEmpty()) {
                item(key = "directory_empty_customers") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(strings.noContactsFound, fontSize = 12.5.sp, color = TextSecondary, textAlign = TextAlign.Center)
                    }
                }
            } else {
                items(filteredCustomers, key = { "cust_${it.id}" }) { cust ->
                    val alsoSupplier = supplierNamesLower.contains(cust.name.trim().lowercase())
                    PartyDirectoryItemCard(
                        name = cust.name,
                        phone = cust.phone,
                        email = cust.email,
                        address = cust.address,
                        gstNumber = cust.gstNumber,
                        notes = cust.notes,
                        balanceLabel = "${strings.khatavahiUdharBal}: ₹${cust.udharBalance.toInt()}",
                        isActive = cust.isActive,
                        otherRoleBadge = if (alsoSupplier) strings.suppliersTabLabel else null,
                        quickAddOtherLabel = if (!alsoSupplier && canManageSuppliers) strings.alsoAddAsSupplier else null,
                        canManage = canManageCustomers,
                        editTestTag = "directory_edit_customer_${cust.id}",
                        deleteTestTag = "directory_delete_customer_${cust.id}",
                        openLedgerTestTag = "directory_khatavahi_customer_${cust.id}",
                        onToggleActive = { onToggleCustomerActive(cust) },
                        onEdit = {
                            editingCustomerId = cust.id
                            editingSupplierId = 0L
                            editingRoleHint = "CUSTOMER"
                            nameInput = cust.name
                            phoneInput = cust.phone
                            emailInput = cust.email
                            addressInput = cust.address
                            gstInput = cust.gstNumber
                            notesInput = cust.notes
                            balanceInput = formatDirectoryBalanceForInput(cust.udharBalance)
                            isActiveInput = cust.isActive
                            isFormVisible = true
                        },
                        onQuickAddOtherRole = {
                            val existingSupId = findMatchingSupplierId(suppliers, cust.name, cust.phone)
                            onSaveDirectoryContact(
                                cust.name, cust.phone, cust.email, cust.address, cust.gstNumber, cust.notes,
                                0.0, cust.isActive, false, true, 0L, existingSupId
                            )
                        },
                        onDelete = {
                            pendingDeleteParty = PendingDirectoryDelete(
                                id = cust.id,
                                name = cust.name,
                                isCustomer = true
                            )
                        },
                        onOpenLedger = onOpenPartyLedger?.let { cb -> { cb(cust.name) } }
                    )
                }
            }
        } else {
            if (filteredSuppliers.isEmpty()) {
                item(key = "directory_empty_suppliers") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(strings.noContactsFound, fontSize = 12.5.sp, color = TextSecondary, textAlign = TextAlign.Center)
                    }
                }
            } else {
                items(filteredSuppliers, key = { "sup_${it.id}" }) { sup ->
                    val alsoCustomer = customerNamesLower.contains(sup.name.trim().lowercase())
                    PartyDirectoryItemCard(
                        name = sup.name,
                        phone = sup.phone,
                        email = sup.email,
                        address = sup.address,
                        gstNumber = sup.gstNumber,
                        notes = sup.notes,
                        balanceLabel = "Due: ₹${sup.balanceDue.toInt()}",
                        isActive = sup.isActive,
                        otherRoleBadge = if (alsoCustomer) strings.customersTabLabel else null,
                        quickAddOtherLabel = if (!alsoCustomer && canManageCustomers) strings.alsoAddAsCustomer else null,
                        canManage = canManageSuppliers,
                        editTestTag = "directory_edit_supplier_${sup.id}",
                        deleteTestTag = "directory_delete_supplier_${sup.id}",
                        openLedgerTestTag = "directory_khatavahi_supplier_${sup.id}",
                        onToggleActive = { onToggleSupplierActive(sup) },
                        onEdit = {
                            editingCustomerId = 0L
                            editingSupplierId = sup.id
                            editingRoleHint = "SUPPLIER"
                            nameInput = sup.name
                            phoneInput = sup.phone
                            emailInput = sup.email
                            addressInput = sup.address
                            gstInput = sup.gstNumber
                            notesInput = sup.notes
                            balanceInput = formatDirectoryBalanceForInput(sup.balanceDue)
                            isActiveInput = sup.isActive
                            isFormVisible = true
                        },
                        onQuickAddOtherRole = {
                            val existingCustId = findMatchingCustomerId(customers, sup.name, sup.phone)
                            onSaveDirectoryContact(
                                sup.name, sup.phone, sup.email, sup.address, sup.gstNumber, sup.notes,
                                0.0, sup.isActive, true, false, existingCustId, 0L
                            )
                        },
                        onDelete = {
                            pendingDeleteParty = PendingDirectoryDelete(
                                id = sup.id,
                                name = sup.name,
                                isCustomer = false
                            )
                        },
                        onOpenLedger = onOpenPartyLedger?.let { cb -> { cb(sup.name) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun PartyDirectoryItemCard(
    name: String,
    phone: String,
    email: String,
    address: String,
    gstNumber: String,
    notes: String,
    balanceLabel: String,
    isActive: Boolean,
    otherRoleBadge: String?,
    quickAddOtherLabel: String?,
    canManage: Boolean,
    editTestTag: String,
    deleteTestTag: String,
    openLedgerTestTag: String,
    onToggleActive: () -> Unit,
    onEdit: () -> Unit,
    onQuickAddOtherRole: () -> Unit,
    onDelete: () -> Unit,
    onOpenLedger: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = if (isActive) Color.White else Color(0xFFF8FAFC)),
        border = BorderStroke(1.2.dp, if (isActive) CardBorderHighlightTeal else Color(0xFFCBD5E1)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = name.toEnglishDigits(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = if (isActive) TextPrimary else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isActive) Color(0xFFDCFCE7) else Color(0xFFE2E8F0)
                        ) {
                            Text(
                                text = if (isActive) strings.activeLabel else strings.inactiveLabel,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isActive) AccentGreenDark else Color(0xFF475569),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (!otherRoleBadge.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFE0F2FE)
                            ) {
                                Text(
                                    text = otherRoleBadge,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AccentBlueDark,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (phone.isNotBlank()) {
                            Icon(Icons.Default.Phone, contentDescription = null, tint = BrandTealPrimary, modifier = Modifier.size(13.dp))
                        }
                        Text(
                            text = "${phone.ifBlank { "-" }} • $balanceLabel".toEnglishDigits(),
                            fontSize = 12.sp,
                            color = Color(0xFF334155),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (canManage) {
                    Switch(
                        checked = isActive,
                        onCheckedChange = { onToggleActive() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AccentGreenDark,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Color(0xFF94A3B8)
                        )
                    )
                }
            }

            if (email.isNotBlank() || gstNumber.isNotBlank()) {
                Text(
                    text = listOfNotNull(
                        email.takeIf { it.isNotBlank() },
                        gstNumber.takeIf { it.isNotBlank() }?.let { "GST: $it" }
                    ).joinToString(" • ").toEnglishDigits(),
                    fontSize = 11.5.sp,
                    color = TextSecondary
                )
            }
            if (address.isNotBlank()) {
                Text(
                    text = "📍 ${address.toEnglishDigits()}",
                    fontSize = 11.5.sp,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (notes.isNotBlank()) {
                Text(
                    text = "📝 ${notes.toEnglishDigits()}",
                    fontSize = 11.5.sp,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!quickAddOtherLabel.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFEFF6FF),
                        border = BorderStroke(1.dp, Color(0xFF93C5FD)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onQuickAddOtherRole() }
                    ) {
                        Text(
                            text = quickAddOtherLabel,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = AccentBlueDark,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }

                if (onOpenLedger != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFF0FDF4),
                        border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenLedger() }
                            .testTag(openLedgerTestTag)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = AccentGreenDark, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = strings.ledgerTabKhatavahi,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = AccentGreenDark
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                if (canManage) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag(editTestTag)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = strings.edit, tint = BrandTealDark, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag(deleteTestTag)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = AlertRedDark, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}


@Composable
fun StaffManagementDialog(
    staffMembers: List<MerchantStaffMember>,
    canManageStaff: Boolean,
    onInviteStaff: (email: String, displayName: String, role: MerchantRole, permissions: Map<String, Boolean>) -> Unit,
    onDeactivateStaff: (targetUserId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    var emailInput by remember { mutableStateOf("") }
    var displayNameInput by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(MerchantRole.CASHIER) }

    val fieldColors = appOutlinedTextFieldColors()
    val scrollState = rememberScrollState()

    SafeModalCardDialog(
        onDismissRequest = onDismiss
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("staff_management_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Pinned Dark Blue Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0A4DA2))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Group, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.settingsStaffBtn,
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Close, contentDescription = strings.close, tint = Color.White)
                    }
                }

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(scrollState)
                ) {

                // Visual 3-Step Flow & HOW IT WORKS Hero Overview
                Surface(color = Color(0xFFF1F5F9), modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StaffStepCircle(Icons.Default.Key, Color(0xFFF59E0B), strings.staffStepPermission, Modifier.weight(1f))
                            StaffStepCircle(Icons.Default.CurrencyRupee, Color(0xFF10B981), strings.staffStepSalary, Modifier.weight(1f))
                            StaffStepCircle(Icons.Default.CalendarMonth, Color(0xFF0A4DA2), strings.staffStepAttendance, Modifier.weight(1f))
                        }

                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = strings.staffHowItWorksTitle,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.sp,
                                    color = TextPrimary
                                )
                                Text(
                                    text = strings.staffHowItWorksSub,
                                    fontSize = 11.sp,
                                    color = TextSecondary
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Edit, contentDescription = null, tint = Color(0xFF0A4DA2), modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.staffStepPermission, fontSize = 11.sp, color = TextPrimary)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Notifications, contentDescription = null, tint = Color(0xFF0A4DA2), modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("${strings.staffStepSalary} • ${strings.staffStepAttendance}", fontSize = 11.sp, color = TextPrimary)
                                }
                                if (canManageStaff) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = Color(0xFF9D174D),
                                            modifier = Modifier.testTag("staff_overview_add_cta")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                Icon(Icons.Default.PersonAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(strings.staffAddBtn, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (canManageStaff) {
                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it.trim() },
                            label = { Text(strings.authEmailLabel) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth().testTag("staff_invite_email_input")
                        )

                        OutlinedTextField(
                            value = displayNameInput,
                            onValueChange = { displayNameInput = it },
                            label = { Text(strings.authOwnerNameLabel.replace("*", "").trim()) },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth().testTag("staff_invite_name_input")
                        )

                        // Role selector chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(MerchantRole.MANAGER, MerchantRole.CASHIER, MerchantRole.STAFF).forEach { role ->
                                val selected = selectedRole == role
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) BrandTealPrimary else Color(0xFFF1F5F9),
                                    border = BorderStroke(1.dp, if (selected) BrandTealPrimary else Color(0xFFCBD5E1)),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { selectedRole = role }
                                        .testTag("staff_role_chip_${role.name}")
                                ) {
                                    Text(
                                        text = role.name,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) Color.White else Color(0xFF334155),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                if (emailInput.isNotBlank() && emailInput.contains("@")) {
                                    val defaultPerms = RbacPolicy.defaultPermissionsForRole(selectedRole)
                                        .associateWith { true }
                                    onInviteStaff(
                                        emailInput.trim(),
                                        displayNameInput.trim().ifBlank { emailInput.substringBefore("@") },
                                        selectedRole,
                                        defaultPerms
                                    )
                                    emailInput = ""
                                    displayNameInput = ""
                                }
                            },
                            colors = appFilledButtonColors(BrandTealDark),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(44.dp).testTag("staff_invite_submit_button")
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = strings.add, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    staffMembers.forEach { member ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFF8FAFC))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = member.displayName.ifBlank { member.email.ifBlank { member.authUid } },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = Color(0xFF0F172A),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(shape = RoundedCornerShape(6.dp), color = BrandTealPrimary.copy(alpha = 0.14f)) {
                                        Text(
                                            text = member.role.name,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = BrandTealDark,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${member.email.ifBlank { member.authUid }} • ${if (member.isActive) strings.activeBadge else "REVOKED"}",
                                    fontSize = 10.sp,
                                    color = if (member.isActive) AccentGreenDark else AlertRedDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (canManageStaff && member.isActive && member.role != MerchantRole.OWNER) {
                                OutlinedButton(
                                    onClick = { onDeactivateStaff(member.authUid) },
                                    colors = appOutlinedButtonColors(AlertRedDark, Color.White),
                                    border = BorderStroke(1.dp, AlertRedDark.copy(alpha = 0.5f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 44.dp)
                                ) {
                                    Text(
                                        text = strings.delete,
                                        fontSize = 11.sp,
                                        color = AlertRedDark,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
                } // End Scrollable Body
            }
        }
    }
}

@Composable
private fun StaffStepCircle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.White)
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            lineHeight = 12.sp
        )
    }
}
