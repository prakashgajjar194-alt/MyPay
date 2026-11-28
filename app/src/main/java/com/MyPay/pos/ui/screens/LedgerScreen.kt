package com.MyPay.pos.ui.screens

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import com.MyPay.pos.util.safeStartActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import android.widget.Toast
import com.MyPay.pos.data.model.ContactNormalizer
import com.MyPay.pos.data.model.CustomerEntity
import com.MyPay.pos.data.model.DailyBookDateHelper
import com.MyPay.pos.data.model.DailyBookTitleRouter
import com.MyPay.pos.data.model.LedgerAccountingEngine
import com.MyPay.pos.data.model.SupplierEntity
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.data.sync.SyncState
import com.MyPay.pos.security.RbacPolicy
import com.MyPay.pos.ui.components.CustomerSupplierDirectoryContent
import com.MyPay.pos.ui.components.GoogleDriveBackupDialog
import com.MyPay.pos.ui.components.GoogleDriveRestoreDialog
import com.MyPay.pos.ui.components.ResponsiveDialogContainer
import com.MyPay.pos.ui.components.ResponsiveDialogProperties
import com.MyPay.pos.ui.components.SafeModalCardDialog
import com.MyPay.pos.ui.components.TransactionDetailDialog
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentBlueBuy
import com.MyPay.pos.ui.theme.AccentBlueDark
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AccentGreenSell
import com.MyPay.pos.ui.theme.AlertRed
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BrandTealContainer
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealLight
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.BusinessSkyBlue
import com.MyPay.pos.ui.theme.CardBorderHighlightAmber
import com.MyPay.pos.ui.theme.CardBorderHighlightBlue
import com.MyPay.pos.ui.theme.CardBorderHighlightGreen
import com.MyPay.pos.ui.theme.CardBorderHighlightOnBrand
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.WarningAmber
import com.MyPay.pos.ui.theme.WarningAmberBg
import com.MyPay.pos.ui.theme.WarningAmberDark
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors
import com.MyPay.pos.ui.viewmodel.PosUiState
import com.MyPay.pos.ui.viewmodel.PosViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun LedgerScreen(
    viewModel: PosViewModel,
    uiState: PosUiState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val transactions by viewModel.allTransactions.collectAsState()
    val customers by viewModel.allCustomers.collectAsState()
    val suppliers by viewModel.allSuppliers.collectAsState()
    val syncState by viewModel.syncState.collectAsState()

    // Primary View Mode: DAILY_BOOK, KHATAVAHI, ROJMEL, PARTIES
    var selectedViewMode by remember { mutableStateOf("DAILY_BOOK") }

    // Daily Book Add Entry Dialog State
    var isAddDailyBookDialogOpen by remember { mutableStateOf(false) }

    // Daily Book Per-Day Date Navigation State
    var dailyBookCalendar by remember { mutableStateOf(Calendar.getInstance()) }

    // Rojmel Date Navigation State
    var rojmelCalendar by remember { mutableStateOf(Calendar.getInstance()) }

    // Khatavahi Selected Party State (null = all parties)
    var selectedKhatavahiParty by remember { mutableStateOf<String?>(null) }
    var khatavahiSearchQuery by remember { mutableStateOf("") }

    val searchQuery = uiState.ledgerSearchQuery
    val now = System.currentTimeMillis()

    val timeFormatter = SimpleDateFormat("hh:mm a", Locale.ENGLISH)
    val dateFormatter = SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH)
    val dayDateFormatter = SimpleDateFormat("dd MMM, yyyy (EEE)", Locale.ENGLISH)

    val blackTextFieldColors = appOutlinedTextFieldColors()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .padding(start = 12.dp, end = 12.dp, top = 8.dp)
    ) {
        // ==============================================================
        // 🌟 1. TOP HEADER & PRIMARY NAVIGATION TABS (ડેઇલી બુક | ખાતાવહી | રોજમેળ)
        // ==============================================================
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${strings.ledgerTabKhatavahi} & ${strings.ledgerTabRojmel}",
                    fontWeight = FontWeight.Black,
                    fontSize = 17.sp,
                    color = BrandTealDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = strings.addEntrySub,
                    fontSize = 10.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))

            // Cloud Sync + Drive Backup + Share statement icon buttons
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { viewModel.syncSupabaseNow() },
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(BrandTealPrimary.copy(alpha = 0.1f))
                        .testTag("ledger_sync_supabase_button")
                ) {
                    Icon(imageVector = Icons.Default.CloudSync, contentDescription = strings.dashSyncNow, tint = BrandTealDark, modifier = Modifier.size(16.dp))
                }

                IconButton(
                    onClick = { viewModel.setDriveBackupModalOpen(true) },
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(BrandTealPrimary.copy(alpha = 0.1f))
                        .testTag("ledger_drive_backup_button")
                ) {
                    Icon(imageVector = Icons.Default.CloudUpload, contentDescription = strings.dashDriveBackup, tint = BrandTealDark, modifier = Modifier.size(16.dp))
                }

                IconButton(
                    onClick = {
                        val prof = uiState.merchantProfile
                        val store = prof.storeName
                        val dateStr = SimpleDateFormat("dd-MMM-yyyy", Locale.ENGLISH).format(Date()).toEnglishDigits()
                        val totalSales = transactions.filter { it.type == "SELL" }.sumOf { it.amount }
                        val buyCost = transactions.filter { it.type == "BUY" }.sumOf { it.amount }
                        val statement = buildString {
                            appendLine("📊 $store - ${strings.ledgerTabKhatavahi} & ${strings.ledgerTabRojmel}")
                            if (prof.shopAddress.isNotBlank()) appendLine("📍 ${prof.shopAddress.toEnglishDigits()}")
                            if (prof.gstNumber.isNotBlank()) appendLine("GSTIN: ${prof.gstNumber.toEnglishDigits()}")
                            appendLine("${strings.txDetailDate}: $dateStr")
                            appendLine("${strings.khatavahiJamaSide}: ₹${totalSales.toInt()}".toEnglishDigits())
                            appendLine("${strings.khatavahiUdharSide}: ₹${buyCost.toInt()}".toEnglishDigits())
                            appendLine("${strings.rojmelNetBalance}: ₹${(totalSales - buyCost).toInt()}".toEnglishDigits())
                            appendLine("--------------------------------")
                            appendLine(strings.appName)
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            putExtra(Intent.EXTRA_TEXT, statement)
                            type = "text/plain"
                        }
                        context.safeStartActivity(intent, fallbackChooserTitle = strings.txDetailShareWa)
                    },
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF1F5F9))
                        .testTag("ledger_share_statement_button")
                ) {
                    Icon(imageVector = Icons.Default.Share, contentDescription = strings.txDetailShareWa, tint = Color(0xFF334155), modifier = Modifier.size(16.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 4 TABS SWITCHER (Daily Book | Khatavahi | Rojmel | Parties Directory)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFE2E8F0))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            listOf(
                "DAILY_BOOK" to "📅 ${strings.ledgerTabDailyBook}",
                "KHATAVAHI" to "📑 ${strings.ledgerTabKhatavahi}",
                "ROJMEL" to "📖 ${strings.ledgerTabRojmel}",
                "PARTIES" to "👥 ${strings.ledgerTabParties}"
            ).forEach { (modeKey, title) ->
                val isSelected = selectedViewMode == modeKey
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) Color.White else Color.Transparent,
                    shadowElevation = if (isSelected) 3.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { selectedViewMode = modeKey }
                        .testTag("tab_$modeKey")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 3.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = title,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Black else FontWeight.SemiBold,
                            color = if (isSelected) BrandTealDark else Color(0xFF475569),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // ==============================================================
        // 1. VIEW 1: 📅 ડેઇલી બુક (DAILY BOOK) - PER-DAY & TIMELINE REGISTER
        // ==============================================================
        if (selectedViewMode == "DAILY_BOOK") {
            DailyBookView(
                viewModel = viewModel,
                uiState = uiState,
                transactions = transactions,
                searchQuery = searchQuery,
                now = now,
                selectedCalendar = dailyBookCalendar,
                onCalendarChange = { pickedCal ->
                    dailyBookCalendar = pickedCal
                    rojmelCalendar = (pickedCal.clone() as Calendar)
                },
                dateFormatter = dateFormatter,
                dayDateFormatter = dayDateFormatter,
                blackTextFieldColors = blackTextFieldColors,
                onOpenAddEntry = { isAddDailyBookDialogOpen = true }
            )
        }

        // ==============================================================
        // 2. VIEW 2: 📑 ખાતાવહી (KHATAVAHI) - PARTY-WISE SIDE-BY-SIDE
        // ==============================================================
        else if (selectedViewMode == "KHATAVAHI") {
            KhatavahiView(
                transactions = transactions,
                customers = customers,
                suppliers = suppliers,
                searchQuery = khatavahiSearchQuery,
                onSearchChange = { khatavahiSearchQuery = it },
                selectedParty = selectedKhatavahiParty,
                onSelectParty = { selectedKhatavahiParty = it },
                onSelectTransaction = { viewModel.setSelectedTxDetail(it) },
                dateFormatter = dateFormatter,
                blackTextFieldColors = blackTextFieldColors
            )
        }

        // ==============================================================
        // 3. VIEW 3: 📖 રોજમેળ (ROJMEL) - TWO HORIZONTAL PARTS (જમા vs ઉધાર)
        // ==============================================================
        else if (selectedViewMode == "ROJMEL") {
            RojmelView(
                transactions = transactions,
                calendar = rojmelCalendar,
                onCalendarChange = { pickedCal ->
                    rojmelCalendar = pickedCal
                    dailyBookCalendar = (pickedCal.clone() as Calendar)
                },
                onSelectTransaction = { viewModel.setSelectedTxDetail(it) },
                timeFormatter = timeFormatter,
                dayDateFormatter = dayDateFormatter
            )
        }

        // ==============================================================
        // 4. VIEW 4: 👥 પાર્ટી લિસ્ટ (CUSTOMERS & SUPPLIERS MASTER LIST IN LEDGER)
        // ==============================================================
        else {
            CustomerSupplierDirectoryContent(
                customers = customers,
                suppliers = suppliers,
                canManageCustomers = uiState.hasPermission(RbacPolicy.PERM_CUSTOMERS_MANAGE),
                canManageSuppliers = uiState.hasPermission(RbacPolicy.PERM_SUPPLIERS_MANAGE),
                embeddedInLedger = true,
                onSaveDirectoryContact = { name, phone, email, address, gst, notes, bal, active, asCust, asSup, custId, supId ->
                    viewModel.saveDirectoryContact(
                        name = name,
                        phone = phone,
                        email = email,
                        address = address,
                        gstNumber = gst,
                        notes = notes,
                        balance = bal,
                        isActive = active,
                        saveAsCustomer = asCust,
                        saveAsSupplier = asSup,
                        existingCustomerId = custId,
                        existingSupplierId = supId
                    )
                },
                onToggleCustomerActive = { viewModel.toggleCustomerActive(it) },
                onDeleteCustomer = { viewModel.deleteCustomer(it) },
                onToggleSupplierActive = { viewModel.toggleSupplierActive(it) },
                onDeleteSupplier = { viewModel.deleteSupplier(it) },
                onOpenPartyLedger = { partyName ->
                    selectedKhatavahiParty = partyName
                    selectedViewMode = "KHATAVAHI"
                },
                onNotifyMessage = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("ledger_parties_directory_view")
            )
        }
    }

    // Add Titled Daily Book Entry Dialog (Auto-updates Daily Book, Rojmel, Khatavahi)
    if (isAddDailyBookDialogOpen) {
        val selectedEntryMillis = if (uiState.ledgerTimeFilter == "DATE" || selectedViewMode == "ROJMEL") {
            dailyBookCalendar.timeInMillis
        } else {
            System.currentTimeMillis()
        }
        AddDailyBookEntryDialog(
            customers = customers.filter { it.isActive },
            suppliers = suppliers.filter { it.isActive },
            existingParties = remember(transactions, customers, suppliers) {
                (customers.filter { it.isActive }.map { it.name } +
                    suppliers.filter { it.isActive }.map { it.name } +
                    transactions.map { it.customerName })
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
            },
            entryDateLabel = dayDateFormatter.format(Date(selectedEntryMillis)).toEnglishDigits(),
            blackTextFieldColors = blackTextFieldColors,
            onDismiss = { isAddDailyBookDialogOpen = false },
            onSave = { title, party, partyId, partyType, partyPhone, amount, mode, notes, overrideType ->
                viewModel.addDailyBookEntry(
                    entryTitle = title,
                    partyName = party,
                    amount = amount,
                    paymentMode = mode,
                    notes = notes,
                    explicitTypeOverride = overrideType,
                    entryTimestamp = selectedEntryMillis,
                    partyId = partyId,
                    partyType = partyType,
                    partyPhone = partyPhone
                )
                val savedCal = Calendar.getInstance().apply { timeInMillis = selectedEntryMillis }
                dailyBookCalendar = savedCal
                rojmelCalendar = (savedCal.clone() as Calendar)
                viewModel.setLedgerTimeFilter("DATE")
                isAddDailyBookDialogOpen = false
            }
        )
    }

    // Transaction Details Dialog
    if (uiState.selectedTxDetail != null) {
        val canEditTx = uiState.hasPermission(RbacPolicy.PERM_TRANSACTIONS_CREATE)
        val canDeleteTx = uiState.hasPermission(RbacPolicy.PERM_STAFF_MANAGE)
        TransactionDetailDialog(
            isOpen = uiState.selectedTxDetail != null,
            tx = uiState.selectedTxDetail,
            onDismiss = { viewModel.setSelectedTxDetail(null) },
            onReplayAudio = { viewModel.replayTransaction(it) },
            onOpenInvoice = { tx ->
                viewModel.setSelectedTxDetail(null)
                viewModel.openInvoicePreview(tx)
            },
            onEditTransaction = if (canEditTx) { updatedTx ->
                viewModel.updateTransaction(updatedTx)
            } else null,
            onDeleteTransaction = if (canDeleteTx) { txToDelete ->
                viewModel.deleteTransaction(txToDelete)
            } else null
        )
    }

    // Google Drive Backup & Restore Dialogs
    if (uiState.isDriveBackupModalOpen) {
        GoogleDriveBackupDialog(
            isOpen = uiState.isDriveBackupModalOpen,
            viewModel = viewModel,
            onDismiss = { viewModel.setDriveBackupModalOpen(false) }
        )
    }

    if (uiState.isDriveRestoreModalOpen) {
        GoogleDriveRestoreDialog(
            isOpen = uiState.isDriveRestoreModalOpen,
            viewModel = viewModel,
            onDismiss = { viewModel.setDriveRestoreModalOpen(false) }
        )
    }
}

// =====================================================================
// 📖 1. ROJMEL VIEW COMPONENT - TWO HORIZONTAL PARTS (આડા બે પાર્ટ: જમા / ઉધાર)
// =====================================================================
@Composable
private fun RojmelView(
    transactions: List<TransactionRecord>,
    calendar: Calendar,
    onCalendarChange: (Calendar) -> Unit,
    onSelectTransaction: (TransactionRecord) -> Unit,
    timeFormatter: SimpleDateFormat,
    dayDateFormatter: SimpleDateFormat
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val selectedYear = calendar.get(Calendar.YEAR)
    val selectedDayOfYear = calendar.get(Calendar.DAY_OF_YEAR)

    // Cash Book (Rojmel) with carry-forward opening balance & strict Cash/UPI inflow/outflow
    val rojmel = remember(transactions, selectedYear, selectedDayOfYear) {
        val (dayStart, dayEndExclusive) = LedgerAccountingEngine.dayBoundsMillis(calendar)
        LedgerAccountingEngine.computeRojmelForDay(
            allTransactions = transactions,
            dayStartMillis = dayStart,
            dayEndExclusiveMillis = dayEndExclusive
        )
    }

    val jamaTransactions = rojmel.jamaCashTransactions
    val udharTransactions = rojmel.udharCashTransactions
    val creditTransactions = rojmel.todayCreditTransactions
    val openingBalance = rojmel.openingBalance
    val totalJama = rojmel.cashInflow
    val totalUdhar = rojmel.cashOutflow
    val purantBalance = rojmel.closingBalance // opening + cashInflow - cashOutflow
    val todayCreditUdharTotal = rojmel.todayCreditUdharTotal

    Column(modifier = Modifier.fillMaxSize()) {
        // Date Stepper Bar: [◀] [ 📅 12 Nov, 2026 ] [▶] [આજ]
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.White,
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        val newCal = (calendar.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
                        onCalendarChange(newCal)
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(imageVector = Icons.Default.ChevronLeft, contentDescription = "Previous Day", tint = BrandTealDark)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            DatePickerDialog(
                                context,
                                { _, year, month, dayOfMonth ->
                                    val picked = Calendar.getInstance().apply {
                                        set(Calendar.YEAR, year)
                                        set(Calendar.MONTH, month)
                                        set(Calendar.DAY_OF_MONTH, dayOfMonth)
                                    }
                                    onCalendarChange(picked)
                                },
                                calendar.get(Calendar.YEAR),
                                calendar.get(Calendar.MONTH),
                                calendar.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("rojmel_date_label")
                ) {
                    Icon(imageVector = Icons.Default.CalendarToday, contentDescription = null, tint = BrandTealPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = dayDateFormatter.format(calendar.time).toEnglishDigits(),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            val newCal = (calendar.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
                            onCalendarChange(newCal)
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(imageVector = Icons.Default.ChevronRight, contentDescription = "Next Day", tint = BrandTealDark)
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = BrandTealPrimary.copy(alpha = 0.1f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onCalendarChange(Calendar.getInstance()) }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text(text = strings.today, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BrandTealDark)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // DAY SUMMARY BANNER (Opening Carry-Forward + Cash/UPI Inflow & Outflow + Closing Purant)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = BrandTealPrimary,
            shadowElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Opening Balance (Carry-Forward) + Informational Credit/Udhar Badge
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
                            text = "આગળની સિલક (Opening): ",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${if (openingBalance < 0) "-" else ""}₹${kotlin.math.abs(openingBalance).toInt()}".toEnglishDigits(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = if (openingBalance >= 0) Color(0xFF86EFAC) else Color(0xFFFCA5A5),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.testTag("rojmel_opening_balance")
                        )
                    }
                    if (todayCreditUdharTotal > 0.0) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFEF3C7),
                            modifier = Modifier.testTag("rojmel_credit_info_badge")
                        ) {
                            Text(
                                text = "ઉધાર: ₹${todayCreditUdharTotal.toInt()}".toEnglishDigits(),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF92400E),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.22f))
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.khatavahiJamaSide,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            color = Color.White.copy(alpha = 0.88f),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "₹${totalJama.toInt()}".toEnglishDigits(),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rojmel_today_inflow")
                        )
                    }
                    Box(modifier = Modifier.width(1.dp).height(26.dp).background(Color.White.copy(alpha = 0.3f)))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.khatavahiUdharSide,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            color = Color.White.copy(alpha = 0.88f),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "₹${totalUdhar.toInt()}".toEnglishDigits(),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFFCA5A5),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rojmel_today_outflow")
                        )
                    }
                    Box(modifier = Modifier.width(1.dp).height(26.dp).background(Color.White.copy(alpha = 0.3f)))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.rojmelNetBalance,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            color = Color.White.copy(alpha = 0.88f),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${if (purantBalance < 0) "-" else ""}₹${kotlin.math.abs(purantBalance).toInt()}".toEnglishDigits(),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = if (purantBalance >= 0) Color(0xFF86EFAC) else Color(0xFFFCA5A5),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rojmel_closing_balance")
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // ==============================================================
        // 🌟 TWO HORIZONTAL SIDES (આડા બે પાર્ટ: એક બાજુ જમા - બીજી બાજુ ઉધાર)
        // ==============================================================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 🟢 PART 1: ડાબી બાજુ - જમા (JAMA / RECEIPTS)
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.8.dp, CardBorderHighlightGreen),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("rojmel_jama_column")
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header Strip: જમા (આવક)
                    Surface(
                        color = Color(0xFFDCFCE7),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "🟢 ${strings.rojmelJamaHeader}",
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Black,
                                color = AccentGreenDark,
                                textAlign = TextAlign.Start,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "₹${totalJama.toInt()}".toEnglishDigits(),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                color = AccentGreenDark,
                                maxLines = 1,
                                softWrap = false,
                                textAlign = TextAlign.End
                            )
                        }
                    }

                    // Jama entries list
                    if (jamaTransactions.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = strings.khatavahiNoJama,
                                fontSize = 11.sp,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(jamaTransactions, key = { it.id }) { tx ->
                                RojmelEntryCard(
                                    tx = tx,
                                    isJama = true,
                                    timeFormatter = timeFormatter,
                                    onClick = { onSelectTransaction(tx) }
                                )
                            }
                        }
                    }
                }
            }

            // 🔵 PART 2: UDHAR (PAYMENTS / DEBIT)
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.8.dp, CardBorderHighlightBlue),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("rojmel_udhar_column")
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header Strip
                    Surface(
                        color = Color(0xFFEFF6FF),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "🔵 ${strings.rojmelUdharHeader}",
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Black,
                                color = AccentBlueDark,
                                textAlign = TextAlign.Start,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "₹${totalUdhar.toInt()}".toEnglishDigits(),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                color = AccentBlueDark,
                                maxLines = 1,
                                softWrap = false,
                                textAlign = TextAlign.End
                            )
                        }
                    }

                    // Udhar entries list (both Cash/UPI/Bank outflows AND that day's non-cash Udhar credit entries)
                    if (udharTransactions.isEmpty() && creditTransactions.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = strings.khatavahiNoUdhar,
                                fontSize = 11.sp,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(udharTransactions, key = { "cash_${it.id}" }) { tx ->
                                RojmelEntryCard(
                                    tx = tx,
                                    isJama = false,
                                    timeFormatter = timeFormatter,
                                    onClick = { onSelectTransaction(tx) }
                                )
                            }
                            items(creditTransactions, key = { "credit_${it.id}" }) { tx ->
                                RojmelEntryCard(
                                    tx = tx,
                                    isJama = false,
                                    timeFormatter = timeFormatter,
                                    onClick = { onSelectTransaction(tx) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// Rojmel Individual Compact Transaction Tile
@Composable
private fun RojmelEntryCard(
    tx: TransactionRecord,
    isJama: Boolean,
    timeFormatter: SimpleDateFormat,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isUdharCredit = !isJama && LedgerAccountingEngine.isUdharMode(tx.paymentMode)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = when {
            isJama -> Color(0xFFF0FDF4)
            isUdharCredit -> Color(0xFFFFFBEB)
            else -> Color(0xFFF8FAFC)
        },
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            when {
                isJama -> Color(0xFFBBF7D0)
                isUdharCredit -> Color(0xFFFCD34D)
                else -> Color(0xFFE2E8F0)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("rojmel_entry_${tx.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalAlignment = Alignment.Start
        ) {
            // Entry Title Pill (auto-routed from Daily Book)
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = when {
                    isJama -> Color(0xFFDCFCE7)
                    isUdharCredit -> WarningAmberBg
                    else -> Color(0xFFDBEAFE)
                },
                modifier = Modifier.padding(bottom = 3.dp)
            ) {
                Text(
                    text = "🏷️ ${strings.localizedTitle(DailyBookTitleRouter.effectiveTitle(tx))}",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        isJama -> AccentGreenDark
                        isUdharCredit -> WarningAmberDark
                        else -> AccentBlueDark
                    },
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }

            // Customer & Amount
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tx.customerName.toEnglishDigits(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A),
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${if (isJama) "+" else "-"}₹${tx.amount.toInt()}".toEnglishDigits(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    color = when {
                        isJama -> AccentGreenDark
                        isUdharCredit -> WarningAmberDark
                        else -> AlertRedDark
                    },
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.End
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Invoice No, Time & Payment Method
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "#${tx.upiRef} • ${timeFormatter.format(Date(tx.timestamp))}".toEnglishDigits(),
                    fontSize = 9.sp,
                    color = TextSecondary,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = if (isUdharCredit) WarningAmberBg else Color.White
                ) {
                    Text(
                        text = if (isUdharCredit) {
                            "${strings.localizedPaymentMode(tx.paymentMode)} (બિન-રોકડ)"
                        } else {
                            strings.localizedPaymentMode(tx.paymentMode)
                        },
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isUdharCredit) WarningAmberDark else Color(0xFF475569),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

// =====================================================================
// 📑 2. KHATAVAHI VIEW COMPONENT - PARTY-WISE SIDE-BY-SIDE LEDGER
// =====================================================================
@Composable
private fun KhatavahiView(
    transactions: List<TransactionRecord>,
    customers: List<CustomerEntity>,
    suppliers: List<SupplierEntity>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedParty: String?,
    onSelectParty: (String?) -> Unit,
    onSelectTransaction: (TransactionRecord) -> Unit,
    dateFormatter: SimpleDateFormat,
    blackTextFieldColors: androidx.compose.material3.TextFieldColors
) {
    val strings = LocalAppStrings.current
    val customerByLower = remember(customers) { customers.associateBy { it.name.trim().lowercase() } }
    val supplierByLower = remember(suppliers) { suppliers.associateBy { it.name.trim().lowercase() } }

    // Distinct Parties / Customers / Suppliers list
    val parties = remember(transactions, customers, suppliers) {
        (transactions.map { it.customerName } +
            customers.map { it.name } +
            suppliers.map { it.name })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sorted()
    }

    val filteredParties = remember(parties, customerByLower, supplierByLower, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) parties
        else parties.filter { party ->
            val key = party.lowercase()
            val cPhone = customerByLower[key]?.phone.orEmpty()
            val sPhone = supplierByLower[key]?.phone.orEmpty()
            party.contains(q, ignoreCase = true) ||
                cPhone.contains(q, ignoreCase = true) ||
                sPhone.contains(q, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search & Filter Party Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text(strings.searchNameOrMobileHint, fontSize = 12.sp) },
                leadingIcon = { Icon(imageVector = Icons.Default.Search, contentDescription = null, tint = BrandTealPrimary) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                colors = blackTextFieldColors,
                modifier = Modifier
                    .weight(1f)
                    .testTag("khatavahi_party_search_input")
            )

            if (selectedParty != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Button(
                    onClick = { onSelectParty(null) },
                    colors = appFilledButtonColors(BrandTealPrimary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(text = strings.khatavahiAllParties, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Auto-sync banner explaining Daily Book -> Khatavahi automatic linking
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = BrandTealPrimary.copy(alpha = 0.08f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "✨ ${strings.addEntrySub}",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = BrandTealDark,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // IF SPECIFIC PARTY IS SELECTED: SHOW DETAILED SIDE-BY-SIDE T-ACCOUNT FOR THAT PARTY
        if (selectedParty != null) {
            val matchedCustomer = customerByLower[selectedParty.trim().lowercase()]
            val matchedSupplier = supplierByLower[selectedParty.trim().lowercase()]
            val directoryPhone = matchedCustomer?.phone?.takeIf { it.isNotBlank() }
                ?: matchedSupplier?.phone?.takeIf { it.isNotBlank() }
                ?: ""
            val partyTxList = transactions.filter { tx ->
                val matchById = tx.partyId != null && (
                    (matchedCustomer != null && tx.partyId == matchedCustomer.id && (tx.partyType.isBlank() || tx.partyType == "CUSTOMER")) ||
                        (matchedSupplier != null && tx.partyId == matchedSupplier.id && tx.partyType == "SUPPLIER")
                    )
                val matchByName = tx.customerName.trim().equals(selectedParty.trim(), ignoreCase = true)
                val matchByPhone = directoryPhone.isNotBlank() && ContactNormalizer.phonesMatch(tx.partyPhone, directoryPhone)
                matchById || matchByName || matchByPhone
            }
            val partyLedger = remember(partyTxList, matchedCustomer, matchedSupplier) {
                LedgerAccountingEngine.computePartyLedger(
                    partyTransactions = partyTxList,
                    customer = matchedCustomer,
                    supplier = matchedSupplier
                )
            }
            val partyJamaList = if (partyLedger.isSupplierAccount) partyLedger.debitEntries else partyLedger.creditEntries
            val partyUdharList = if (partyLedger.isSupplierAccount) partyLedger.creditEntries else partyLedger.debitEntries
            val settledCounterList = partyLedger.settledHistoryEntries
            val totalPartyJama = partyLedger.totalJamaOrPaid
            val totalPartyUdhar = partyLedger.totalUdharOrPayable
            val netBalanceDue = partyLedger.netBalanceDue
            val partyPhone = directoryPhone.ifBlank {
                partyTxList.firstOrNull { it.partyPhone.isNotBlank() }?.partyPhone.orEmpty()
            }

            // Party Account Header Card
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.8.dp, CardBorderHighlightTeal),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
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
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(BrandTealPrimary.copy(alpha = 0.12f))
                        ) {
                            Icon(imageVector = Icons.Default.Person, contentDescription = null, tint = BrandTealPrimary, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedParty.toEnglishDigits(),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    if (partyPhone.isNotBlank()) append("📞 $partyPhone • ")
                                    if (partyLedger.openingBalance > 0.0) {
                                        append("Opening ₹${partyLedger.openingBalance.toInt()} • ")
                                    }
                                    append("${partyTxList.size} ${strings.ledgerEntriesCountSuffix}")
                                }.toEnglishDigits(),
                                fontSize = 11.sp,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Net Outstanding Pill (100% reconciled with Parties Tab)
                    val isDue = netBalanceDue > 0.0
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (!isDue) Color(0xFFDCFCE7) else Color(0xFFFEE2E2),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (!isDue) Color(0xFF86EFAC) else Color(0xFFFCA5A5)
                        ),
                        modifier = Modifier.testTag("khatavahi_selected_party_balance")
                    ) {
                        Text(
                            text = if (isDue) {
                                "${strings.khatavahiUdharBal}: ₹${netBalanceDue.toInt()}".toEnglishDigits()
                            } else {
                                "${strings.khatavahiJamaBal}: ₹${(-netBalanceDue).coerceAtLeast(0.0).toInt()}".toEnglishDigits()
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = if (!isDue) AccentGreenDark else AlertRedDark,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Two Horizontal Sides for this party
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 🟢 LEFT: Customer Collections / Supplier Paid (+ settled Cash/UPI history at ₹0 balance impact)
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.8.dp, CardBorderHighlightGreen),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Surface(
                            color = Color(0xFFDCFCE7),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "🟢 ${strings.khatavahiJamaSide}",
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AccentGreenDark,
                                    textAlign = TextAlign.Start,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "₹${totalPartyJama.toInt()}".toEnglishDigits(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = AccentGreenDark,
                                    maxLines = 1,
                                    softWrap = false,
                                    textAlign = TextAlign.End
                                )
                            }
                        }

                        if (partyJamaList.isEmpty() && settledCounterList.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.Center) {
                                Text(text = strings.khatavahiNoJama, fontSize = 11.sp, color = TextSecondary, textAlign = TextAlign.Center)
                            }
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(partyJamaList, key = { it.id }) { tx ->
                                    KhatavahiPartyTxTile(tx = tx, isJama = true, dateFormatter = dateFormatter, onClick = { onSelectTransaction(tx) })
                                }
                                items(settledCounterList, key = { "settled_${it.id}" }) { tx ->
                                    KhatavahiPartyTxTile(tx = tx, isJama = true, isSettledCash = true, dateFormatter = dateFormatter, onClick = { onSelectTransaction(tx) })
                                }
                            }
                        }
                    }
                }

                // 🔵 RIGHT: Customer Udhar / Supplier Credit Payable
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.8.dp, CardBorderHighlightBlue),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Surface(
                            color = Color(0xFFEFF6FF),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "🔵 ${strings.khatavahiUdharSide}",
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AccentBlueDark,
                                    textAlign = TextAlign.Start,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "₹${totalPartyUdhar.toInt()}".toEnglishDigits(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = AccentBlueDark,
                                    maxLines = 1,
                                    softWrap = false,
                                    textAlign = TextAlign.End
                                )
                            }
                        }

                        if (partyUdharList.isEmpty() && partyLedger.openingBalance <= 0.0) {
                            Box(modifier = Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.Center) {
                                Text(text = strings.khatavahiNoUdhar, fontSize = 11.sp, color = TextSecondary, textAlign = TextAlign.Center)
                            }
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (partyLedger.openingBalance > 0.0) {
                                    item(key = "opening_balance_row") {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFFFFFBEB),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFCD34D)),
                                            modifier = Modifier.fillMaxWidth().padding(2.dp)
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth().padding(6.dp)) {
                                                Text(
                                                    text = "📌 Opening Balance",
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = WarningAmberDark,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "₹${partyLedger.openingBalance.toInt()}".toEnglishDigits(),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = AlertRedDark,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }
                                items(partyUdharList, key = { it.id }) { tx ->
                                    KhatavahiPartyTxTile(tx = tx, isJama = false, dateFormatter = dateFormatter, onClick = { onSelectTransaction(tx) })
                                }
                            }
                        }
                    }
                }
            }
        }

        // IF ALL PARTIES: LIST OF KHATAVAHI ACCOUNTS WITH SIDE-BY-SIDE SUMMARY
        else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredParties) { party ->
                    val matchedCustomer = customerByLower[party.trim().lowercase()]
                    val matchedSupplier = supplierByLower[party.trim().lowercase()]
                    val dirPhone = matchedCustomer?.phone?.takeIf { it.isNotBlank() }
                        ?: matchedSupplier?.phone?.takeIf { it.isNotBlank() }
                        ?: ""
                    val partyTx = transactions.filter { tx ->
                        val matchById = tx.partyId != null && (
                            (matchedCustomer != null && tx.partyId == matchedCustomer.id && (tx.partyType.isBlank() || tx.partyType == "CUSTOMER")) ||
                                (matchedSupplier != null && tx.partyId == matchedSupplier.id && tx.partyType == "SUPPLIER")
                            )
                        val matchByName = tx.customerName.trim().equals(party.trim(), ignoreCase = true)
                        val matchByPhone = dirPhone.isNotBlank() && ContactNormalizer.phonesMatch(tx.partyPhone, dirPhone)
                        matchById || matchByName || matchByPhone
                    }
                    val partyLedger = LedgerAccountingEngine.computePartyLedger(
                        partyTransactions = partyTx,
                        customer = matchedCustomer,
                        supplier = matchedSupplier
                    )
                    val pJama = partyLedger.totalJamaOrPaid
                    val pUdhar = partyLedger.totalUdharOrPayable
                    val pDue = partyLedger.netBalanceDue
                    val isDue = pDue > 0.0
                    val partyPhone = dirPhone.ifBlank {
                        partyTx.firstOrNull { it.partyPhone.isNotBlank() }?.partyPhone.orEmpty()
                    }
                    val roleTags = listOfNotNull(
                        if (matchedCustomer != null) strings.customersTabLabel else null,
                        if (matchedSupplier != null) strings.suppliersTabLabel else null
                    ).joinToString(" • ")

                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.8.dp, CardBorderHighlightTeal),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectParty(party) }
                            .testTag("khatavahi_account_$party")
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            // Top Row: Party Name & Net Balance Status
                            Row(
                                modifier = Modifier.fillMaxWidth(),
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
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(BrandTealPrimary.copy(alpha = 0.12f))
                                    ) {
                                        Icon(imageVector = Icons.Default.Person, contentDescription = null, tint = BrandTealPrimary, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = party.toEnglishDigits(),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0F172A),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                if (partyPhone.isNotBlank()) append("📞 $partyPhone • ")
                                                if (roleTags.isNotBlank()) append("$roleTags • ")
                                                append("${partyTx.size} ${strings.ledgerEntriesCountSuffix}")
                                            }.toEnglishDigits(),
                                            fontSize = 10.sp,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (!isDue) Color(0xFFDCFCE7) else Color(0xFFFEE2E2)
                                ) {
                                    Text(
                                        text = if (isDue) {
                                            "${strings.khatavahiUdharBal}: ₹${pDue.toInt()}".toEnglishDigits()
                                        } else {
                                            "${strings.khatavahiJamaBal}: ₹${(-pDue).coerceAtLeast(0.0).toInt()}".toEnglishDigits()
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (!isDue) AccentGreenDark else AlertRedDark,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Side-by-side Two horizontal parts for this account preview
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFFF8FAFC))
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "🟢 ${strings.khatavahiJamaOnly}",
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        color = TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        text = "₹${pJama.toInt()}".toEnglishDigits(),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AccentGreenDark,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Box(modifier = Modifier.width(1.dp).height(26.dp).background(Color(0xFFCBD5E1)))
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "🔵 ${strings.khatavahiUdharOnly}",
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        color = TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        text = "₹${pUdhar.toInt()}".toEnglishDigits(),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AccentBlueDark,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    Text(
                                        text = strings.khatavahiViewAccount,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = BrandTealDark,
                                        maxLines = 1,
                                        softWrap = false,
                                        textAlign = TextAlign.End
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
private fun KhatavahiPartyTxTile(
    tx: TransactionRecord,
    isJama: Boolean,
    isSettledCash: Boolean = false,
    dateFormatter: SimpleDateFormat,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isSettledCash) Color(0xFFF1F5F9) else Color(0xFFF8FAFC),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = "🏷️ ${strings.localizedTitle(DailyBookTitleRouter.effectiveTitle(tx))}",
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = when {
                    isSettledCash -> TextSecondary
                    isJama -> AccentGreenDark
                    else -> AccentBlueDark
                },
                textAlign = TextAlign.Start,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isSettledCash) {
                        "₹${tx.amount.toInt()} (Settled)".toEnglishDigits()
                    } else {
                        "${if (isJama) "+" else "-"}₹${tx.amount.toInt()}".toEnglishDigits()
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = when {
                        isSettledCash -> TextSecondary
                        isJama -> AccentGreenDark
                        else -> AlertRedDark
                    },
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isSettledCash) "₹0 bal" else strings.localizedPaymentMode(tx.paymentMode),
                    fontSize = 9.sp,
                    color = TextSecondary,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Text(
                text = "#${tx.upiRef} • ${dateFormatter.format(Date(tx.timestamp))}".toEnglishDigits(),
                fontSize = 9.sp,
                color = TextSecondary,
                textAlign = TextAlign.Start,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// =====================================================================
// 📅 3. DAILY BOOK VIEW COMPONENT - CHRONOLOGICAL TIMELINE REGISTER
// =====================================================================
@Composable
private fun DailyBookView(
    viewModel: PosViewModel,
    uiState: PosUiState,
    transactions: List<TransactionRecord>,
    searchQuery: String,
    now: Long,
    selectedCalendar: Calendar,
    onCalendarChange: (Calendar) -> Unit,
    dateFormatter: SimpleDateFormat,
    dayDateFormatter: SimpleDateFormat,
    blackTextFieldColors: androidx.compose.material3.TextFieldColors,
    onOpenAddEntry: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val effectiveTimeFilter = if (uiState.ledgerTimeFilter == "TODAY") "DATE" else uiState.ledgerTimeFilter
    val selectedDateMillis = selectedCalendar.timeInMillis

    // Filter by Time (including Per-Day Any Date) & Search & Type
    val timeFilteredTransactions = remember(transactions, effectiveTimeFilter, selectedDateMillis, now) {
        DailyBookDateHelper.filterByPeriod(
            transactions = transactions,
            timeFilter = effectiveTimeFilter,
            selectedDateMillis = selectedDateMillis,
            nowMillis = now
        )
    }

    val filteredTransactions = timeFilteredTransactions.filter { tx ->
        val isUdharTx = LedgerAccountingEngine.isCustomerUdharSale(tx) ||
            LedgerAccountingEngine.isSupplierUdharPurchase(tx)
        val matchesType = when (uiState.ledgerFilter) {
            "UPI" -> LedgerAccountingEngine.isCashOrUpiFlow(tx) && tx.type == "SELL" && !tx.paymentMode.equals("Cash", ignoreCase = true)
            "CASH" -> LedgerAccountingEngine.isCashOrUpiFlow(tx) && tx.paymentMode.equals("Cash", ignoreCase = true)
            "UDHAR" -> isUdharTx
            "BUY" -> tx.type == "BUY" && !LedgerAccountingEngine.isCustomerUdharSale(tx)
            "SELL" -> tx.type == "SELL" || LedgerAccountingEngine.isCustomerUdharSale(tx)
            else -> true
        }

        val matchesSearch = if (searchQuery.isBlank()) true else {
            tx.customerName.contains(searchQuery, ignoreCase = true) ||
                    tx.partyPhone.contains(searchQuery, ignoreCase = true) ||
                    tx.entryTitle.contains(searchQuery, ignoreCase = true) ||
                    tx.upiRef.contains(searchQuery, ignoreCase = true) ||
                    tx.itemsSummary.contains(searchQuery, ignoreCase = true) ||
                    tx.amount.toInt().toString().contains(searchQuery)
        }

        matchesType && matchesSearch
    }

    val totalSales = filteredTransactions.filter {
        it.type == "SELL" || LedgerAccountingEngine.isCustomerUdharSale(it)
    }.sumOf { it.amount }
    val upiSales = filteredTransactions.filter {
        LedgerAccountingEngine.isCashOrUpiFlow(it) && it.type == "SELL" && !it.paymentMode.equals("Cash", ignoreCase = true)
    }.sumOf { it.amount }
    val cashSales = filteredTransactions.filter {
        LedgerAccountingEngine.isCashOrUpiFlow(it) && it.type == "SELL" && it.paymentMode.equals("Cash", ignoreCase = true)
    }.sumOf { it.amount }
    val udharSales = filteredTransactions.filter {
        LedgerAccountingEngine.isCustomerUdharSale(it)
    }.sumOf { it.amount }
    val buyCost = filteredTransactions.filter {
        it.type == "BUY" && !LedgerAccountingEngine.isCustomerUdharSale(it)
    }.sumOf { it.amount }

    val openDatePicker = {
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val picked = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, dayOfMonth)
                }
                onCalendarChange(picked)
                viewModel.setLedgerTimeFilter("DATE")
            },
            selectedCalendar.get(Calendar.YEAR),
            selectedCalendar.get(Calendar.MONTH),
            selectedCalendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    var isFiltersExpanded by remember { mutableStateOf(false) }

    val activePeriodLabel = when (effectiveTimeFilter) {
        "ALL" -> strings.all
        "WEEK" -> strings.week
        "MONTH" -> strings.month
        else -> strings.ledgerFilterSelectedDay
    }
    val activeTypeLabel = when (uiState.ledgerFilter) {
        "SELL" -> strings.ledgerFilterSell
        "UPI" -> strings.ledgerFilterUpi
        "CASH" -> strings.ledgerFilterCash
        "UDHAR" -> strings.ledgerFilterUdhar
        "BUY" -> strings.ledgerFilterBuy
        else -> strings.all
    }
    val hasCustomFilters = searchQuery.isNotBlank() || uiState.ledgerFilter != "ALL" || effectiveTimeFilter != "DATE"

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. SLIM STICKY DATE BAR: [◀] [📅 13 Nov, 2026 • Change] [▶] [Today]
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White,
                border = BorderStroke(
                    1.2.dp,
                    if (effectiveTimeFilter == "DATE") BrandTealPrimary else Color(0xFFCBD5E1)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("daily_book_date_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            val prevCal = (selectedCalendar.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
                            onCalendarChange(prevCal)
                            viewModel.setLedgerTimeFilter("DATE")
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("daily_book_prev_day_button")
                    ) {
                        Icon(imageVector = Icons.Default.ChevronLeft, contentDescription = "Previous Day", tint = BrandTealDark)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { openDatePicker() }
                            .padding(horizontal = 4.dp, vertical = 5.dp)
                            .testTag("daily_book_date_picker_button")
                    ) {
                        Icon(imageVector = Icons.Default.DateRange, contentDescription = "Select Date", tint = BrandTealPrimary, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "${dayDateFormatter.format(selectedCalendar.time).toEnglishDigits()} • ${strings.change}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            color = BrandTealDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = {
                                val nextCal = (selectedCalendar.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
                                onCalendarChange(nextCal)
                                viewModel.setLedgerTimeFilter("DATE")
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("daily_book_next_day_button")
                        ) {
                            Icon(imageVector = Icons.Default.ChevronRight, contentDescription = "Next Day", tint = BrandTealDark)
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (effectiveTimeFilter == "DATE" && DailyBookDateHelper.isSameDay(selectedDateMillis, now)) {
                                BrandTealPrimary
                            } else {
                                BrandTealPrimary.copy(alpha = 0.1f)
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    onCalendarChange(Calendar.getInstance())
                                    viewModel.setLedgerTimeFilter("DATE")
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                .testTag("daily_book_today_button")
                        ) {
                            Text(
                                text = strings.today,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (effectiveTimeFilter == "DATE" && DailyBookDateHelper.isSameDay(selectedDateMillis, now)) Color.White else BrandTealDark
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 2. SLIM COLLAPSIBLE SEARCH & FILTER BAR (Keeps transactions spacious by default!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isFiltersExpanded || hasCustomFilters) BrandTealPrimary.copy(alpha = 0.12f) else Color.White,
                    border = BorderStroke(
                        1.dp,
                        if (isFiltersExpanded || hasCustomFilters) BrandTealPrimary else Color(0xFFCBD5E1)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { isFiltersExpanded = !isFiltersExpanded }
                        .testTag("daily_book_filter_toggle_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isFiltersExpanded) Icons.Default.FilterList else Icons.Default.Search,
                                contentDescription = strings.ledgerSearchAndFiltersBtn,
                                tint = BrandTealDark,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isFiltersExpanded) {
                                    "${strings.ledgerSearchAndFiltersBtn} (${strings.ledgerHideFiltersBtn})"
                                } else {
                                    "${strings.ledgerSearchAndFiltersBtn} • $activePeriodLabel • $activeTypeLabel".toEnglishDigits()
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = BrandTealDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = if (isFiltersExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = BrandTealDark,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (hasCustomFilters) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFEF2F2),
                        border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                viewModel.setLedgerSearchQuery("")
                                viewModel.setLedgerFilter("ALL")
                                viewModel.setLedgerTimeFilter("DATE")
                            }
                            .testTag("daily_book_reset_filters_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = strings.posClearBill,
                                tint = AlertRedDark,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = strings.posClearBill,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = AlertRedDark
                            )
                        }
                    }
                }
            }

            // Collapsible Search + Time & Type Filter Controls
            AnimatedVisibility(visible = isFiltersExpanded) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.5.dp, CardBorderHighlightTeal),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { viewModel.setLedgerSearchQuery(it) },
                            placeholder = { Text(strings.ledgerSearchHint, fontSize = 12.sp) },
                            leadingIcon = { Icon(imageVector = Icons.Default.Search, contentDescription = null, tint = BrandTealPrimary) },
                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                {
                                    IconButton(onClick = { viewModel.setLedgerSearchQuery("") }) {
                                        Icon(imageVector = Icons.Default.Clear, contentDescription = strings.posClearBill, tint = TextSecondary)
                                    }
                                }
                            } else null,
                            singleLine = true,
                            colors = blackTextFieldColors,
                            modifier = Modifier.fillMaxWidth().testTag("ledger_search_input")
                        )

                        // TIME FILTER ROW
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "ALL" to strings.all,
                                "DATE" to strings.ledgerFilterSelectedDay,
                                "WEEK" to strings.week,
                                "MONTH" to strings.month
                            ).forEach { (key, label) ->
                                val isSelected = effectiveTimeFilter == key
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSelected) BrandTealDark else Color.White,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) BrandTealDark else Color(0xFFCBD5E1)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { viewModel.setLedgerTimeFilter(key) }
                                        .testTag("time_filter_$key")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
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

                        // TYPE FILTER CHIPS ROW
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                "ALL" to strings.all,
                                "SELL" to strings.ledgerFilterSell,
                                "UPI" to strings.ledgerFilterUpi,
                                "CASH" to strings.ledgerFilterCash,
                                "UDHAR" to strings.ledgerFilterUdhar,
                                "BUY" to strings.ledgerFilterBuy
                            ).forEach { (key, label) ->
                                val isSelected = uiState.ledgerFilter == key
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSelected) BrandTealPrimary else Color.White,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) BrandTealPrimary else Color(0xFFCBD5E1)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { viewModel.setLedgerFilter(key) }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 10.sp,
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
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 3. UNIFIED SCROLLABLE FEED (Summary Card + Transactions Scroll Together!)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Compact Summary Banner inside scrollable LazyColumn so it glides out cleanly as you browse transactions
                item(key = "daily_book_summary_header") {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = BrandTealPrimary),
                        border = BorderStroke(1.8.dp, CardBorderHighlightOnBrand),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("daily_book_summary_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.Start
                                ) {
                                    Text(
                                        text = if (effectiveTimeFilter == "DATE") {
                                            "${strings.ledgerTabDailyBook}: ${dayDateFormatter.format(selectedCalendar.time)}".toEnglishDigits()
                                        } else {
                                            "${strings.ledgerDailyBookTitle} ($activePeriodLabel)".toEnglishDigits()
                                        },
                                        color = Color.White.copy(alpha = 0.9f),
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Start,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "₹${String.format(Locale.US, "%.2f", totalSales)}".toEnglishDigits(),
                                        color = Color.White,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Black,
                                        textAlign = TextAlign.Start,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = "${filteredTransactions.size} ${strings.ledgerEntriesCountSuffix}".toEnglishDigits(),
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Compact 4-Metric Strip
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.15f))
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = strings.ledgerUpiJama,
                                        color = Color.White.copy(alpha = 0.88f),
                                        fontSize = 9.sp,
                                        lineHeight = 12.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "₹${upiSales.toInt()}".toEnglishDigits(),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Box(modifier = Modifier.width(1.dp).height(22.dp).background(Color.White.copy(alpha = 0.3f)))
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = strings.ledgerCashJama,
                                        color = Color.White.copy(alpha = 0.88f),
                                        fontSize = 9.sp,
                                        lineHeight = 12.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "₹${cashSales.toInt()}".toEnglishDigits(),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Box(modifier = Modifier.width(1.dp).height(22.dp).background(Color.White.copy(alpha = 0.3f)))
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = strings.ledgerUdharSales,
                                        color = Color.White.copy(alpha = 0.88f),
                                        fontSize = 9.sp,
                                        lineHeight = 12.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "₹${udharSales.toInt()}".toEnglishDigits(),
                                        color = Color(0xFFFDE68A),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Box(modifier = Modifier.width(1.dp).height(22.dp).background(Color.White.copy(alpha = 0.3f)))
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = strings.ledgerBuyExpense,
                                        color = Color.White.copy(alpha = 0.88f),
                                        fontSize = 9.sp,
                                        lineHeight = 12.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "₹${buyCost.toInt()}".toEnglishDigits(),
                                        color = Color(0xFFFCA5A5),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }

                if (filteredTransactions.isEmpty()) {
                    item(key = "daily_book_empty_state") {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.5.dp, CardBorderHighlightTeal),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (effectiveTimeFilter == "DATE") {
                                        "📅 ${dayDateFormatter.format(selectedCalendar.time).toEnglishDigits()} — ${strings.ledgerNoEntriesForDay}"
                                    } else {
                                        strings.ledgerNoEntries
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(filteredTransactions, key = { it.id }) { tx ->
                        val isUdharCredit = LedgerAccountingEngine.isCustomerUdharSale(tx) ||
                            LedgerAccountingEngine.isSupplierUdharPurchase(tx)
                        val isSell = tx.type == "SELL" && !isUdharCredit

                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(
                                1.8.dp,
                                when {
                                    isSell -> CardBorderHighlightGreen
                                    isUdharCredit -> CardBorderHighlightAmber
                                    else -> CardBorderHighlightBlue
                                }
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { viewModel.setSelectedTxDetail(tx) }
                                .testTag("ledger_tx_${tx.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Left Type Icon
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isSell -> AccentGreenSell.copy(alpha = 0.15f)
                                                isUdharCredit -> WarningAmber.copy(alpha = 0.18f)
                                                else -> AccentBlueBuy.copy(alpha = 0.15f)
                                            }
                                        )
                                ) {
                                    Icon(
                                        imageVector = if (isSell) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                                        contentDescription = null,
                                        tint = when {
                                            isSell -> AccentGreenDark
                                            isUdharCredit -> WarningAmberDark
                                            else -> AccentBlueDark
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(10.dp))

                                // Structured Bill/Sale/Purchase Card Content
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.Start,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    // Top Row: Entry Title & Side Pill on Left, Amount Right-Aligned
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = when {
                                                    isSell -> Color(0xFFDCFCE7)
                                                    isUdharCredit -> WarningAmberBg
                                                    else -> Color(0xFFDBEAFE)
                                                },
                                                modifier = Modifier.weight(1f, fill = false)
                                            ) {
                                                Text(
                                                    text = "🏷️ ${strings.localizedTitle(DailyBookTitleRouter.effectiveTitle(tx))}",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = when {
                                                        isSell -> AccentGreenDark
                                                        isUdharCredit -> WarningAmberDark
                                                        else -> AccentBlueDark
                                                    },
                                                    textAlign = TextAlign.Start,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = "➔ ${strings.localizedRojmelSide(tx.type)}",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = when {
                                                    isSell -> AccentGreenDark
                                                    isUdharCredit -> WarningAmberDark
                                                    else -> AccentBlueDark
                                                },
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        Text(
                                            text = "${if (isSell) "+" else "-"} ₹${tx.amount.toInt()}".toEnglishDigits(),
                                            fontWeight = FontWeight.Black,
                                            fontSize = 15.sp,
                                            color = if (isSell) AccentGreenDark else AlertRedDark,
                                            maxLines = 1,
                                            softWrap = false,
                                            textAlign = TextAlign.End
                                        )
                                    }

                                    // Customer / Party Name + Dedicated Mobile & Party ID
                                    Text(
                                        text = tx.customerName.toEnglishDigits(),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = TextPrimary,
                                        textAlign = TextAlign.Start,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (tx.partyPhone.isNotBlank() || (tx.partyId != null && tx.partyId > 0L)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            if (tx.partyPhone.isNotBlank()) {
                                                Text(
                                                    text = "📞 ${tx.partyPhone}".toEnglishDigits(),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = BrandTealDark,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (tx.partyId != null && tx.partyId > 0L) {
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = Color(0xFFF1F5F9)
                                                ) {
                                                    Text(
                                                        text = "${tx.partyType.ifBlank { strings.partyIdPrefix }} #${tx.partyId}".toEnglishDigits(),
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = TextSecondary,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Bottom Row: Payment Method & Invoice No / Date on Left, Speaker Replay on Right
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = when {
                                                    tx.paymentMode == "Cash" || tx.paymentMode == "ઉધાર" -> Color(0xFFFEF3C7)
                                                    else -> Color(0xFFF1F5F9)
                                                },
                                                border = BorderStroke(
                                                    1.dp,
                                                    when {
                                                        tx.paymentMode == "Cash" || tx.paymentMode == "ઉધાર" -> Color(0xFFFCD34D)
                                                        else -> Color(0xFFCBD5E1)
                                                    }
                                                ),
                                                modifier = Modifier.padding(end = 6.dp)
                                            ) {
                                                Text(
                                                    text = strings.localizedPaymentMode(tx.paymentMode),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = when {
                                                        tx.paymentMode == "Cash" || tx.paymentMode == "ઉધાર" -> Color(0xFF92400E)
                                                        else -> Color(0xFF334155)
                                                    },
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = "#${tx.upiRef} • ${dateFormatter.format(Date(tx.timestamp))}".toEnglishDigits(),
                                                fontSize = 10.sp,
                                                color = TextSecondary,
                                                textAlign = TextAlign.Start,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }

                                        val isPaidPaymentTx = tx.type == "SELL" &&
                                            !tx.paymentMode.contains("ઉધાર", ignoreCase = true) &&
                                            !tx.paymentMode.equals("Udhar", ignoreCase = true) &&
                                            !tx.entryTitle.contains("ઉધાર")
                                        if (isPaidPaymentTx) {
                                            Spacer(modifier = Modifier.width(8.dp))

                                            IconButton(
                                                onClick = { viewModel.replayTransaction(tx) },
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(BrandTealLight)
                                                    .testTag("speaker_replay_tx_${tx.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.VolumeUp,
                                                    contentDescription = "Speak Transaction",
                                                    tint = BrandTealDark,
                                                    modifier = Modifier.size(18.dp)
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
        }

        // FLOATING NEW ENTRY CTA (Frees up full vertical list space!)
        ExtendedFloatingActionButton(
            onClick = onOpenAddEntry,
            containerColor = BrandTealDark,
            contentColor = Color.White,
            icon = { Icon(imageVector = Icons.Default.Add, contentDescription = null) },
            text = {
                Text(
                    text = strings.addEntryTitle,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 4.dp, bottom = 12.dp)
                .testTag("daily_book_add_entry_button")
        )
    }
}

// =====================================================================
// 🏷️ ADD DAILY BOOK ENTRY DIALOG (WITH TITLE AUTO-ROUTING ENGINE)
// =====================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddDailyBookEntryDialog(
    customers: List<CustomerEntity> = emptyList(),
    suppliers: List<SupplierEntity> = emptyList(),
    existingParties: List<String>,
    entryDateLabel: String,
    blackTextFieldColors: androidx.compose.material3.TextFieldColors,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        partyName: String,
        partyId: Long?,
        partyType: String,
        partyPhone: String,
        amount: Double,
        paymentMode: String,
        notes: String,
        overrideType: String?
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    var selectedTitle by remember { mutableStateOf(DailyBookTitleRouter.presets.first().title) }
    var manualTypeOverride by remember { mutableStateOf<String?>(null) }
    var partyName by remember { mutableStateOf("") }
    var partyPhone by remember { mutableStateOf("") }
    var selectedPartyId by remember { mutableStateOf<Long?>(null) }
    var selectedPartyType by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var paymentMode by remember { mutableStateOf("Cash") }
    var notes by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val routing = remember(selectedTitle, manualTypeOverride) {
        DailyBookTitleRouter.resolveRoutingForTitle(selectedTitle, manualTypeOverride)
    }
    val isJama = routing.routedType == "SELL"

    SafeModalCardDialog(
        onDismissRequest = onDismiss
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("add_daily_book_entry_dialog")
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.addEntryTitle,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black,
                            color = BrandTealDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "📅 ${entryDateLabel.toEnglishDigits()}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = BrandTealPrimary
                        )
                        Text(
                            text = strings.addEntrySub,
                            fontSize = 11.sp,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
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
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {

                // Step 1: Title Presets (Chips)
                Text(
                    text = strings.addEntryStep1,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A)
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DailyBookTitleRouter.presets.forEach { preset ->
                        val isSelected = selectedTitle.equals(preset.title, ignoreCase = true)
                        val isPresetJama = preset.routedType == "SELL"
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                isSelected && isPresetJama -> AccentGreenDark
                                isSelected && !isPresetJama -> AccentBlueDark
                                isPresetJama -> Color(0xFFF0FDF4)
                                else -> Color(0xFFEFF6FF)
                            },
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                when {
                                    isSelected -> Color.Transparent
                                    isPresetJama -> Color(0xFF86EFAC)
                                    else -> Color(0xFF93C5FD)
                                }
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedTitle = preset.title
                                    manualTypeOverride = null
                                    paymentMode = preset.defaultPaymentMode
                                    validationError = null
                                }
                                .testTag("title_preset_${preset.title}")
                        ) {
                            Text(
                                text = "${if (isPresetJama) "🟢" else "🔵"} ${strings.localizedTitle(preset.title)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else if (isPresetJama) AccentGreenDark else AccentBlueDark,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Editable Custom Title Field
                OutlinedTextField(
                    value = strings.localizedTitle(selectedTitle),
                    onValueChange = {
                        selectedTitle = it
                        manualTypeOverride = null
                        validationError = null
                    },
                    label = { Text(strings.addEntryCustomTitleLabel) },
                    leadingIcon = { Icon(imageVector = Icons.Default.Label, contentDescription = null, tint = BrandTealPrimary) },
                    singleLine = true,
                    colors = blackTextFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("daily_book_title_input")
                )

                // Live System Auto-Routing Preview Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isJama) Color(0xFFF0FDF4) else Color(0xFFEFF6FF),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (isJama) Color(0xFF86EFAC) else Color(0xFF93C5FD)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auto_routing_preview_card")
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = if (isJama) AccentGreenDark else AccentBlueDark,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.addEntryAutoPreview,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isJama) AccentGreenDark else AccentBlueDark
                            )
                        }
                        Text(
                            text = "• ${strings.ledgerTabRojmel}: ${if (isJama) "🟢 ${strings.khatavahiJamaSide}" else "🔵 ${strings.khatavahiUdharSide}"}\n• ${strings.ledgerTabKhatavahi}: ${partyName.trim().ifBlank { strings.localizedTitle(routing.normalizedTitle) }}",
                            fontSize = 11.sp,
                            color = Color(0xFF1E293B),
                            lineHeight = 16.sp
                        )

                        // Manual Jama / Udhar side confirmation toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("SELL" to "🟢 ${strings.khatavahiJamaSide}", "BUY" to "🔵 ${strings.khatavahiUdharSide}").forEach { (typeKey, label) ->
                                val active = routing.routedType == typeKey
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) (if (typeKey == "SELL") AccentGreenDark else AccentBlueDark) else Color.White,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { manualTypeOverride = typeKey }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(vertical = 7.dp, horizontal = 4.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (active) Color.White else Color(0xFF475569),
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Step 2: Party / Account Name + Mobile Number + Quick Existing Party Picker
                OutlinedTextField(
                    value = partyName,
                    onValueChange = { input ->
                        partyName = input
                        val matchedC = customers.firstOrNull { it.name.equals(input.trim(), ignoreCase = true) }
                        val matchedS = suppliers.firstOrNull { it.name.equals(input.trim(), ignoreCase = true) }
                        when {
                            matchedC != null -> {
                                selectedPartyId = matchedC.id
                                selectedPartyType = "CUSTOMER"
                            }
                            matchedS != null -> {
                                selectedPartyId = matchedS.id
                                selectedPartyType = "SUPPLIER"
                            }
                            else -> {
                                selectedPartyId = null
                                selectedPartyType = ""
                            }
                        }
                        validationError = null
                    },
                    label = { Text(strings.addEntryStep2) },
                    placeholder = { Text(strings.customerOrPartyName) },
                    leadingIcon = { Icon(imageVector = Icons.Default.Person, contentDescription = null, tint = BrandTealPrimary) },
                    singleLine = true,
                    colors = blackTextFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("daily_book_party_input")
                )

                OutlinedTextField(
                    value = partyPhone,
                    onValueChange = { input ->
                        val cleaned = input.toEnglishDigits().filter { it.isDigit() }
                        if (cleaned.length <= 15) partyPhone = cleaned
                    },
                    label = { Text(strings.mobileNumberLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    colors = blackTextFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("daily_book_party_phone_input")
                )

                if (existingParties.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        existingParties.take(8).forEach { party ->
                            val matchedC = customers.firstOrNull { it.name.equals(party, ignoreCase = true) }
                            val matchedS = suppliers.firstOrNull { it.name.equals(party, ignoreCase = true) }
                            val chipPhone = matchedC?.phone?.takeIf { it.isNotBlank() }
                                ?: matchedS?.phone?.takeIf { it.isNotBlank() }
                                ?: ""
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (partyName.equals(party, ignoreCase = true)) BrandTealPrimary else Color(0xFFF1F5F9),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        partyName = party
                                        if (chipPhone.isNotBlank()) partyPhone = chipPhone
                                        when {
                                            matchedC != null -> {
                                                selectedPartyId = matchedC.id
                                                selectedPartyType = "CUSTOMER"
                                            }
                                            matchedS != null -> {
                                                selectedPartyId = matchedS.id
                                                selectedPartyType = "SUPPLIER"
                                            }
                                            else -> {
                                                selectedPartyId = null
                                                selectedPartyType = ""
                                            }
                                        }
                                    }
                            ) {
                                Text(
                                    text = if (chipPhone.isNotBlank()) "$party • $chipPhone".toEnglishDigits() else party.toEnglishDigits(),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (partyName.equals(party, ignoreCase = true)) Color.White else Color(0xFF334155),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Step 3: Amount
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input ->
                        amountText = input.toEnglishDigits().filter { it.isDigit() || it == '.' }
                        validationError = null
                    },
                    label = { Text(strings.addEntryStep3) },
                    placeholder = { Text("500") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = blackTextFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("daily_book_amount_input")
                )

                // Step 4: Payment Mode Chips
                Text(text = strings.addEntryStep4, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Cash", "UPI", "Bank", "ઉધાર").forEach { mode ->
                        val selected = paymentMode == mode
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) BrandTealPrimary else Color(0xFFF1F5F9),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { paymentMode = mode }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 8.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = strings.localizedPaymentMode(mode),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else Color(0xFF334155),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Step 5: Notes
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(strings.addEntryStep5) },
                    placeholder = { Text(strings.notesOptional) },
                    singleLine = true,
                    colors = blackTextFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("daily_book_notes_input")
                )

                validationError?.let { msg ->
                    Text(
                        text = msg,
                        color = AlertRedDark,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                } // End Scrollable Middle Form Fields

                // Pinned Bottom Save CTA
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
                                val amt = amountText.toDoubleOrNull()
                                when {
                                    selectedTitle.isBlank() -> validationError = strings.addEntryStep1
                                    amt == null || amt <= 0.0 -> validationError = strings.msgUdharAmountInvalid
                                    else -> onSave(
                                        selectedTitle.trim(),
                                        partyName.trim(),
                                        selectedPartyId,
                                        selectedPartyType,
                                        partyPhone.trim(),
                                        amt,
                                        paymentMode,
                                        notes.trim(),
                                        manualTypeOverride
                                    )
                                }
                            },
                            colors = appFilledButtonColors(
                                containerColor = if (isJama) AccentGreenDark else BrandTealDark
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("save_daily_book_entry_button")
                        ) {
                            Text(
                                text = strings.addEntrySaveBtn,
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
            }
        }
    }
}
