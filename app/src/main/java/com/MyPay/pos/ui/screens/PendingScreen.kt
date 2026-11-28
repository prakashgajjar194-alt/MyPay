package com.MyPay.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Drafts
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.MyPay.pos.data.model.DailyBookTitleRouter
import com.MyPay.pos.data.model.DraftCartCodec
import com.MyPay.pos.data.model.OfflineSyncQueueItem
import com.MyPay.pos.data.model.TransactionDraftEntity
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.ui.components.TransactionDetailDialog
import com.MyPay.pos.ui.localization.EnglishFormatters
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentBlueBuy
import com.MyPay.pos.ui.theme.AccentBlueDark
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AccentGreenSell
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightBlue
import com.MyPay.pos.ui.theme.CardBorderHighlightGreen
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.WarningAmberDark
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.viewmodel.PosUiState
import com.MyPay.pos.ui.viewmodel.PosViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PendingScreen(
    viewModel: PosViewModel,
    uiState: PosUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val activeDrafts by viewModel.activeDrafts.collectAsStateWithLifecycle()
    val unsyncedTransactions by viewModel.unsyncedTransactions.collectAsStateWithLifecycle()
    val syncedTransactions by viewModel.syncedTransactions.collectAsStateWithLifecycle()
    val queueItems = uiState.pendingQueueItems
    val unsyncedIds = unsyncedTransactions.map { it.id }.toSet()
    val extraQueueItems = queueItems.filter {
        !(it.tableName == "transactions" && it.localRecordId > 0L && it.localRecordId in unsyncedIds)
    }
    // Drafts are strictly separated and never added to Pending Sync count
    val pendingSyncTotal = uiState.pendingSyncCount.coerceAtLeast(unsyncedTransactions.size + extraQueueItems.size)
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = DRAFT, 1 = PENDING_SYNC, 2 = SYNCED
    var draftPendingDiscard by remember { mutableStateOf<TransactionDraftEntity?>(null) }
    var selectedBillTx by remember { mutableStateOf<TransactionRecord?>(null) }
    val dateFormatter = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.US) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("pending_screen")
    ) {
        // Header Row with Back Navigation
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .testTag("pending_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = strings.back,
                    tint = BrandTealDark
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.pendingScreenTitle,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${activeDrafts.size} ${strings.pendingTabDrafts} • $pendingSyncTotal ${strings.pendingTabSync} • ${syncedTransactions.size} ${strings.pendingTabSynced}".toEnglishDigits(),
                    fontSize = 11.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (uiState.draftSaveStatus == "FAILED") {
            Spacer(modifier = Modifier.height(10.dp))
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                border = BorderStroke(1.5.dp, Color(0xFFFCA5A5)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pending_draft_save_error_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = AlertRedDark,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = uiState.draftSaveError?.takeIf { it.isNotBlank() } ?: strings.pendingDraftSaveFailed,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AlertRedDark,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { viewModel.retryDraftSave() },
                        colors = appFilledButtonColors(containerColor = AlertRedDark),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("pending_retry_draft_save_button")
                    ) {
                        Text(text = strings.pendingRetryBtn, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 3-State Segmented Tabs: DRAFT / PENDING_SYNC / SYNCED
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFFE2E8F0))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PendingSegmentTab(
                label = "${strings.pendingTabDrafts} (${activeDrafts.size})".toEnglishDigits(),
                selected = selectedTab == 0,
                selectedColor = BrandTealPrimary,
                testTag = "pending_tab_drafts",
                onClick = { selectedTab = 0 },
                modifier = Modifier.weight(1f)
            )
            PendingSegmentTab(
                label = "${strings.pendingTabSync} ($pendingSyncTotal)".toEnglishDigits(),
                selected = selectedTab == 1,
                selectedColor = AccentBlueBuy,
                testTag = "pending_tab_sync",
                onClick = { selectedTab = 1 },
                modifier = Modifier.weight(1f)
            )
            PendingSegmentTab(
                label = "${strings.pendingTabSynced} (${syncedTransactions.size})".toEnglishDigits(),
                selected = selectedTab == 2,
                selectedColor = AccentGreenSell,
                testTag = "pending_tab_synced",
                onClick = { selectedTab = 2 },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Clear status sub-header explaining the selected state
        val stateSubtitle = when (selectedTab) {
            0 -> strings.pendingStateDraftSub
            1 -> strings.pendingStateSyncSub
            else -> strings.pendingStateSyncedSub
        }
        Text(
            text = stateSubtitle,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextSecondary,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .testTag("pending_state_subtitle")
        )

        Spacer(modifier = Modifier.height(10.dp))

        when (selectedTab) {
            0 -> {
                // STATE 1: DRAFT (Bill not generated yet) -> Resume / Discard (Confirmation)
                if (activeDrafts.isEmpty()) {
                    EmptyPendingCard(
                        icon = Icons.Default.Drafts,
                        message = strings.pendingNoDrafts
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("pending_drafts_list"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(activeDrafts, key = { it.id }) { draft ->
                            DraftBillCard(
                                draft = draft,
                                isCurrentlyLoaded = uiState.activeDraftId == draft.id,
                                dateFormatter = dateFormatter,
                                onResume = { viewModel.resumeDraft(draft) },
                                onRequestDiscard = { draftPendingDiscard = draft }
                            )
                        }
                    }
                }
            }
            1 -> {
                // STATE 2: PENDING_SYNC (Bill generated, Cloud Sync pending) -> Retry Sync
                Column(modifier = Modifier.fillMaxSize()) {
                    if (unsyncedTransactions.isNotEmpty() || queueItems.isNotEmpty()) {
                        Button(
                            onClick = { viewModel.syncSupabaseNow() },
                            colors = appFilledButtonColors(containerColor = AccentBlueBuy),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("pending_sync_now_button")
                        ) {
                            Icon(imageVector = Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.pendingSyncNowBtn,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (unsyncedTransactions.isEmpty() && queueItems.isEmpty()) {
                        EmptyPendingCard(
                            icon = Icons.Default.CloudUpload,
                            message = strings.pendingNoPendingSync
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("pending_sync_list"),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            items(unsyncedTransactions, key = { "tx_${it.id}" }) { tx ->
                                UnsyncedTxCard(
                                    tx = tx,
                                    dateFormatter = dateFormatter,
                                    onRetrySync = { viewModel.syncSupabaseNow() },
                                    onViewBill = { selectedBillTx = tx }
                                )
                            }
                            items(extraQueueItems, key = { "q_${it.id}" }) { qItem ->
                                OfflineQueueCard(item = qItem, dateFormatter = dateFormatter)
                            }
                        }
                    }
                }
            }
            else -> {
                // STATE 3: SYNCED (Successfully saved in Cloud) -> View Bill
                if (syncedTransactions.isEmpty()) {
                    EmptyPendingCard(
                        icon = Icons.Default.CloudDone,
                        message = strings.pendingNoSyncedTxs
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("pending_synced_list"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(syncedTransactions, key = { "synced_${it.id}" }) { tx ->
                            SyncedTxCard(
                                tx = tx,
                                dateFormatter = dateFormatter,
                                onViewBill = { selectedBillTx = tx }
                            )
                        }
                    }
                }
            }
        }
    }

    // Discard Confirmation Dialog (never deletes accidentally on single tap)
    val confirmTarget = draftPendingDiscard
    if (confirmTarget != null) {
        AlertDialog(
            onDismissRequest = { draftPendingDiscard = null },
            containerColor = Color.White,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = {
                Text(
                    text = strings.pendingDiscardConfirmTitle,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            },
            text = {
                val partyLabel = confirmTarget.customerName.trim().ifBlank { strings.posWalkInCustomer }
                Text(
                    text = "$partyLabel • ${EnglishFormatters.intAmount(DraftCartCodec.effectiveAmount(confirmTarget))}\n\n${strings.pendingDiscardConfirmMsg}".toEnglishDigits(),
                    fontSize = 13.sp,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.discardDraft(confirmTarget.id)
                        draftPendingDiscard = null
                    },
                    colors = appFilledButtonColors(containerColor = AlertRedDark),
                    modifier = Modifier.testTag("confirm_discard_draft_button")
                ) {
                    Text(text = strings.delete, fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { draftPendingDiscard = null },
                    modifier = Modifier.testTag("cancel_discard_draft_button")
                ) {
                    Text(text = strings.cancel, color = TextSecondary, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    // View Bill Receipt Dialog for SYNCED bills
    TransactionDetailDialog(
        isOpen = selectedBillTx != null,
        tx = selectedBillTx,
        onDismiss = { selectedBillTx = null },
        onReplayAudio = { tx -> viewModel.replayTransaction(tx) },
        onOpenInvoice = { tx ->
            selectedBillTx = null
            viewModel.openInvoicePreview(tx)
        }
    )
}

@Composable
private fun PendingSegmentTab(
    label: String,
    selected: Boolean,
    selectedColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) selectedColor else Color.Transparent,
        modifier = modifier
            .fillMaxHeight()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) Color.White else TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DraftBillCard(
    draft: TransactionDraftEntity,
    isCurrentlyLoaded: Boolean,
    dateFormatter: SimpleDateFormat,
    onResume: () -> Unit,
    onRequestDiscard: () -> Unit
) {
    val strings = LocalAppStrings.current
    val cartItems = remember(draft.cartJson) { DraftCartCodec.decodeCart(draft.cartJson) }
    val amount = remember(draft) { DraftCartCodec.effectiveAmount(draft) }
    val customerTitle = draft.customerName.trim().ifBlank { strings.posWalkInCustomer }.toEnglishDigits()
    val itemsSummary = remember(cartItems, draft.notes, strings.code) {
        val cartText = cartItems.values.joinToString(", ") { item ->
            val dispQty = item.effectiveDisplayQuantity
            val q = if (dispQty % 1.0 == 0.0) dispQty.toInt().toString() else dispQty.toString()
            val u = if (item.displayUnitLabel.isNotBlank()) item.displayUnitLabel else strings.localizedUnit(item.effectiveUnit)
            "${item.product.localizedName(strings.code)} x $q $u"
        }
        listOf(cartText, draft.notes.trim()).filter { it.isNotBlank() }.joinToString(" • ")
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(if (isCurrentlyLoaded) 2.dp else 1.5.dp, CardBorderHighlightTeal),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("draft_card_${draft.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFCCFBF1)
                    ) {
                        Text(
                            text = strings.pendingDraftAutoSavedBadge,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = BrandTealDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFF1F5F9)
                    ) {
                        Text(
                            text = strings.localizedPaymentMode(draft.paymentMode),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = EnglishFormatters.intAmount(amount),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                    color = AccentGreenDark,
                    textAlign = TextAlign.End,
                    softWrap = false,
                    maxLines = 1
                )
            }

            Text(
                text = customerTitle,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                textAlign = TextAlign.Start,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )

            if (itemsSummary.isNotBlank()) {
                Text(
                    text = itemsSummary.toEnglishDigits(),
                    fontSize = 12.sp,
                    color = TextSecondary,
                    textAlign = TextAlign.Start,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (draft.discountAmount > 0.0) {
                Text(
                    text = "${strings.posDiscountLabel}: -${EnglishFormatters.intAmount(draft.discountAmount)}".toEnglishDigits(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentGreenDark,
                    textAlign = TextAlign.Start,
                    maxLines = 1
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateFormatter.format(Date(draft.updatedAt)).toEnglishDigits(),
                    fontSize = 10.sp,
                    color = TextSecondary,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onRequestDiscard,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFFEE2E2))
                            .testTag("discard_draft_${draft.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = strings.pendingDiscardDraftDesc,
                            tint = AlertRedDark,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Button(
                        onClick = onResume,
                        colors = appFilledButtonColors(containerColor = AccentGreenDark),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("resume_draft_${draft.id}")
                    ) {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.pendingResumeDraftBtn,
                            color = Color.White,
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnsyncedTxCard(
    tx: TransactionRecord,
    dateFormatter: SimpleDateFormat,
    onRetrySync: () -> Unit,
    onViewBill: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isSell = tx.type == "SELL"
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.5.dp, CardBorderHighlightBlue),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onViewBill)
            .testTag("pending_sync_tx_${tx.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFFEF3C7)
                    ) {
                        Text(
                            text = strings.pendingUnsyncedBadge,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = WarningAmberDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isSell) Color(0xFFDCFCE7) else Color(0xFFDBEAFE)
                    ) {
                        Text(
                            text = "🏷️ ${strings.localizedTitle(DailyBookTitleRouter.effectiveTitle(tx))}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSell) AccentGreenDark else AccentBlueDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isSell) Color(0xFFDCFCE7) else Color(0xFFFEE2E2)
                    ) {
                        Text(
                            text = strings.localizedRojmelSide(tx.type),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSell) AccentGreenDark else AlertRedDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = EnglishFormatters.intAmount(tx.amount),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    color = if (isSell) AccentGreenDark else AccentBlueDark,
                    textAlign = TextAlign.End,
                    softWrap = false,
                    maxLines = 1
                )
            }

            Text(
                text = tx.customerName.toEnglishDigits(),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                textAlign = TextAlign.Start,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )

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
                        text = "${strings.localizedPaymentMode(tx.paymentMode)} • #${tx.upiRef}".toEnglishDigits(),
                        fontSize = 11.sp,
                        color = TextSecondary,
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = dateFormatter.format(Date(tx.timestamp)).toEnglishDigits(),
                        fontSize = 10.sp,
                        color = TextSecondary,
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onRetrySync,
                    colors = appOutlinedButtonColors(contentColor = AccentBlueDark, containerColor = Color.White),
                    border = BorderStroke(1.2.dp, AccentBlueBuy),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pending_retry_sync_${tx.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Sync,
                        contentDescription = null,
                        tint = AccentBlueDark,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.pendingSyncNowBtn,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentBlueDark,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SyncedTxCard(
    tx: TransactionRecord,
    dateFormatter: SimpleDateFormat,
    onViewBill: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isSell = tx.type == "SELL"
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.5.dp, CardBorderHighlightGreen),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("synced_tx_card_${tx.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFDCFCE7)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = AccentGreenDark,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = strings.pendingSyncedBadge,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = AccentGreenDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isSell) Color(0xFFCCFBF1) else Color(0xFFDBEAFE)
                    ) {
                        Text(
                            text = "🏷️ ${strings.localizedTitle(DailyBookTitleRouter.effectiveTitle(tx))}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSell) BrandTealDark else AccentBlueDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isSell) Color(0xFFDCFCE7) else Color(0xFFFEE2E2)
                    ) {
                        Text(
                            text = strings.localizedRojmelSide(tx.type),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSell) AccentGreenDark else AlertRedDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = EnglishFormatters.intAmount(tx.amount),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    color = if (isSell) AccentGreenDark else AccentBlueDark,
                    textAlign = TextAlign.End,
                    softWrap = false,
                    maxLines = 1
                )
            }

            Text(
                text = tx.customerName.toEnglishDigits(),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                textAlign = TextAlign.Start,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )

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
                        text = "${strings.localizedPaymentMode(tx.paymentMode)} • #${tx.upiRef}".toEnglishDigits(),
                        fontSize = 11.sp,
                        color = TextSecondary,
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = dateFormatter.format(Date(tx.timestamp)).toEnglishDigits(),
                        fontSize = 10.sp,
                        color = TextSecondary,
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onViewBill,
                    colors = appFilledButtonColors(containerColor = BrandTealPrimary),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("view_bill_${tx.id}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.pendingViewBillBtn,
                        color = Color.White,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflineQueueCard(
    item: OfflineSyncQueueItem,
    dateFormatter: SimpleDateFormat
) {
    val strings = LocalAppStrings.current
    val isBlocked = item.retryBlocked
    val hasRetries = item.retryCount > 0
    val borderColor = when {
        isBlocked -> Color(0xFFFCA5A5)
        hasRetries -> Color(0xFFFCD34D)
        else -> Color(0xFFCBD5E1)
    }
    val badgeBg = when {
        isBlocked -> Color(0xFFFEE2E2)
        hasRetries -> Color(0xFFFEF3C7)
        else -> Color(0xFFDBEAFE)
    }
    val badgeColor = when {
        isBlocked -> AlertRedDark
        hasRetries -> WarningAmberDark
        else -> AccentBlueDark
    }
    val badgeText = when {
        isBlocked -> strings.pendingBlockedBadge
        hasRetries -> "${strings.pendingRetryScheduledBadge} (${item.retryCount})"
        else -> strings.pendingOfflineQueuedBadge
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.2.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pending_queue_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "${item.tableName.uppercase(Locale.US)} • ${item.operationType} #${item.localRecordId}".toEnglishDigits(),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = buildString {
                        append(dateFormatter.format(Date(item.createdAt)))
                        if (hasRetries && !isBlocked && item.nextRetryAt > 0L) {
                            append(" • ${strings.retryCountPrefix}: ${item.retryCount} (${dateFormatter.format(Date(item.nextRetryAt))})")
                        }
                    }.toEnglishDigits(),
                    fontSize = 10.sp,
                    color = TextSecondary,
                    textAlign = TextAlign.Start,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                if (item.lastError.isNotBlank()) {
                    Text(
                        text = item.lastError.toEnglishDigits(),
                        fontSize = 10.sp,
                        color = if (isBlocked) AlertRedDark else WarningAmberDark,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = badgeBg
            ) {
                Text(
                    text = badgeText.toEnglishDigits(),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    textAlign = TextAlign.Center,
                    softWrap = false,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyPendingCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.5.dp, CardBorderHighlightTeal),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(BrandTealPrimary.copy(alpha = 0.1f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = BrandTealDark,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = message,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}
