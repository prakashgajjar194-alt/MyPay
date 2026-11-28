package com.MyPay.pos.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import com.MyPay.pos.util.safeStartActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import com.MyPay.pos.R
import com.MyPay.pos.data.model.BillItemsCodec
import com.MyPay.pos.data.model.CartItem
import com.MyPay.pos.data.model.CategoryDiscountCatalog
import com.MyPay.pos.data.model.CategoryDiscountRule
import com.MyPay.pos.data.model.CustomerEntity
import com.MyPay.pos.qr.QrCodeGenerator
import com.MyPay.pos.security.RbacPolicy
import com.MyPay.pos.ui.components.ItemizedBreakdownTable
import com.MyPay.pos.ui.components.TopNotificationPopup
import com.MyPay.pos.ui.components.rememberPhoneBookPickerLauncher
import com.MyPay.pos.ui.localization.EnglishFormatters
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentBlueBuy
import com.MyPay.pos.ui.theme.AccentBlueDark
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.appDropdownMenuItemColors
import com.MyPay.pos.ui.theme.AccentGreenSell
import com.MyPay.pos.ui.theme.AlertRed
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BrandTealContainer
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.CardBorderHighlightAmber
import com.MyPay.pos.ui.theme.CardBorderHighlightBlue
import com.MyPay.pos.ui.theme.CardBorderHighlightGreen
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.BrandTealLight
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.BusinessSkyBlue
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.WarningAmberDark
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosUiState
import com.MyPay.pos.ui.viewmodel.PosViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
    viewModel: PosViewModel,
    uiState: PosUiState,
    onOpenCustomerQr: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val profile = uiState.merchantProfile
    val transactions by viewModel.allTransactions.collectAsStateWithLifecycle()
    val savedCustomers by viewModel.allCustomers.collectAsStateWithLifecycle()
    val existingParties = remember(transactions) {
        transactions.map { it.customerName }
            .filter { it.isNotBlank() && !it.contains("કાઉન્ટર") && !it.contains("Walk-in") && !it.contains("હોલસેલ") }
            .distinct()
    }

    val upiString = remember(profile.upiVpa, profile.storeName, uiState.quickCollectAmount) {
        QrCodeGenerator.buildUpiUri(
            merchantVpa = profile.upiVpa,
            shopName = profile.storeName,
            amount = if (uiState.quickCollectAmount <= 0) 1.0 else uiState.quickCollectAmount
        )
    }

    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(upiString) {
        withContext(Dispatchers.Default) {
            val bmp = QrCodeGenerator.generateQrBitmap(upiString, 500, 500)
            withContext(Dispatchers.Main) {
                qrBitmap = bmp
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. ACTION BUTTONS ROW: Sell (Green) & Buy (Blue)
        val canSellPos = uiState.hasPermission(RbacPolicy.PERM_TRANSACTIONS_CREATE)
        val canStockPurchase = uiState.hasPermission(RbacPolicy.PERM_STOCK_MANAGE) || uiState.hasPermission(RbacPolicy.PERM_TRANSACTIONS_CREATE)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 🟢 વેચાણ (Sell) Button
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = AccentGreenSell),
                border = BorderStroke(2.dp, Color(0xFF86EFAC)),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 72.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = canSellPos) { viewModel.openSellModal() }
                    .testTag("action_sell_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 12.dp, horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.PointOfSale,
                            contentDescription = strings.posSellBillBtn,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = strings.posSellBillBtn,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            lineHeight = 17.sp,
                            textAlign = TextAlign.Start,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = strings.dashTileSellSub,
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            textAlign = TextAlign.Start,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // 🔵 Buy / Purchase Button
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = AccentBlueBuy),
                border = BorderStroke(2.dp, Color(0xFF93C5FD)),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 72.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = canStockPurchase) { viewModel.openBuyModal() }
                    .testTag("action_buy_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 12.dp, horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddBusiness,
                            contentDescription = strings.posStockInBtn,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = strings.posStockInBtn,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            lineHeight = 17.sp,
                            textAlign = TextAlign.Start,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = strings.dashTileBuySub,
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            textAlign = TextAlign.Start,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 🌟 FEATURE STATUS DASHBOARD QUICK BANNER
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.White,
            border = BorderStroke(1.8.dp, CardBorderHighlightTeal),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { viewModel.navigateTo(AppScreen.DASHBOARD) }
                .testTag("home_to_dashboard_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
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
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(BrandTealPrimary.copy(alpha = 0.12f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Dashboard,
                            contentDescription = null,
                            tint = BrandTealPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "📊 ${strings.dashGreeting}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = strings.dashReportsSub,
                            fontSize = 10.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = BrandTealPrimary.copy(alpha = 0.1f)
                ) {
                    Text(
                        text = "${strings.navDashboard} →",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrandTealDark,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 📝 PENDING DRAFTS & SYNC QUICK SHORTCUT BANNER
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFFFFFBEB),
            border = BorderStroke(1.5.dp, CardBorderHighlightAmber),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { viewModel.openPendingScreen() }
                .testTag("home_pending_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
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
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(WarningAmberDark.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.PendingActions,
                            contentDescription = strings.dashTilePending,
                            tint = WarningAmberDark,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.dashTilePending,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${uiState.draftsCount} ${strings.pendingTabDrafts} • ${uiState.pendingSyncCount} ${strings.pendingTabSync}".toEnglishDigits(),
                            fontSize = 10.sp,
                            color = WarningAmberDark,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = WarningAmberDark.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "${uiState.draftsCount + uiState.pendingSyncCount} →".toEnglishDigits(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = WarningAmberDark,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // DRAFT SAVE ERROR BANNER WITH NON-DESTRUCTIVE RETRY
        if (uiState.draftSaveStatus == "FAILED") {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                border = BorderStroke(1.5.dp, Color(0xFFFCA5A5)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .testTag("home_draft_save_error_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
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
                            .heightIn(min = 48.dp)
                            .testTag("home_retry_draft_save_button")
                    ) {
                        Text(text = strings.pendingRetryBtn, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }

        // ACTIVE BILL CARD (Carried over from New Business / Bill Creator)
        if (uiState.hasPendingBill || uiState.cartItems.isNotEmpty() || uiState.pendingBillCustomerName.isNotBlank()) {
            val cartTotal = uiState.cartItems.values.sumOf { it.totalCost }
            val activeAmount = if (cartTotal > 0.0) cartTotal else uiState.quickCollectAmount
            val netActiveAmount = (activeAmount - uiState.draftDiscountAmount).coerceAtLeast(0.0)
            val cartDiscountSummary = remember(uiState.cartItems, uiState.categoryDiscountRules) {
                CategoryDiscountCatalog.calculateCartDiscount(uiState.cartItems.values, uiState.categoryDiscountRules)
            }
            val itemizedLines = remember(uiState.cartItems, strings.code, cartDiscountSummary, uiState.isDiscountManuallyOverridden) {
                BillItemsCodec.fromCartItems(
                    cartItems = uiState.cartItems.values,
                    localizedName = { it.localizedName(strings.code) },
                    localizedUnit = { strings.localizedUnit(it) },
                    discountDetails = if (!uiState.isDiscountManuallyOverridden) cartDiscountSummary.itemDetails else emptyMap()
                )
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF0FDF4)),
                border = BorderStroke(2.dp, CardBorderHighlightGreen),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .testTag("active_bill_summary_card")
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
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                contentDescription = null,
                                tint = AccentGreenDark,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.posPendingBillBanner,
                                fontSize = 13.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Black,
                                color = AccentGreenDark,
                                textAlign = TextAlign.Start,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = AccentGreenDark
                        ) {
                            Text(
                                text = EnglishFormatters.intAmount(netActiveAmount),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "${strings.customerOrPartyName}: ${uiState.pendingBillCustomerName.ifBlank { strings.posWalkInCustomer }}".toEnglishDigits(),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (itemizedLines.isNotEmpty() || uiState.draftDiscountAmount > 0.0) {
                        ItemizedBreakdownTable(
                            items = itemizedLines,
                            subtotalAmount = activeAmount,
                            discountAmount = uiState.draftDiscountAmount,
                            finalTotalAmount = netActiveAmount,
                            notes = uiState.pendingBillNotes,
                            isPurchaseDefault = false,
                            compact = true,
                            containerColor = Color.White,
                            borderColor = Color(0xFFBBF7D0),
                            modifier = Modifier.testTag("active_bill_itemized_table")
                        )
                    } else if (uiState.pendingBillNotes.isNotBlank()) {
                        Text(
                            text = "${strings.itemsLabel}: ${uiState.pendingBillNotes.toEnglishDigits()}",
                            fontSize = 11.sp,
                            color = Color(0xFF334155),
                            textAlign = TextAlign.Start,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, CardBorderHighlightTeal),
                            modifier = Modifier
                                .fillMaxHeight()
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { viewModel.openSellModal() }
                                .testTag("edit_active_bill_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Edit, contentDescription = null, tint = BrandTealDark, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = strings.edit,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandTealDark,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFEE2E2),
                            border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                            modifier = Modifier
                                .fillMaxHeight()
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { viewModel.clearPendingBill() }
                                .testTag("clear_active_bill_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Close, contentDescription = null, tint = AlertRedDark, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = strings.posClearBill,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AlertRedDark,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. QUICK COLLECT AMOUNT CARD
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.8.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quick_collect_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.posQuickCollectTitle,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextSecondary,
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (uiState.cartItems.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${uiState.cartItems.size} ${strings.itemsLabel}".toEnglishDigits(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = AccentGreenDark,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Large Amount Input Display
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "₹",
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = BrandTealPrimary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    OutlinedTextField(
                        value = uiState.quickCollectInputText.toEnglishDigits(),
                        onValueChange = { viewModel.updateQuickCollectText(it) },
                        textStyle = TextStyle(
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Black,
                            color = BrandTealPrimary,
                            textAlign = TextAlign.Start
                        ),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = BrandTealPrimary,
                            unfocusedTextColor = BrandTealPrimary,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            cursorColor = BrandTealPrimary
                        ),
                        modifier = Modifier
                            .widthIn(min = 120.dp, max = 220.dp)
                            .testTag("quick_collect_amount_input")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Fast Preset Chips Row: +10, +50, +100, +500, Clear
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(10.0, 50.0, 100.0, 500.0).forEach { delta ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BrandTealContainer.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, BrandTealPrimary.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewModel.addQuickCollectAmount(delta) }
                                .testTag("chip_add_${delta.toInt()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "+₹${delta.toInt()}".toEnglishDigits(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandTealPrimary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Clear chip
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AlertRed.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.3f)),
                        modifier = Modifier
                            .weight(1.25f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { viewModel.clearQuickCollect() }
                            .testTag("chip_clear")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = strings.posClearBill,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = AlertRedDark,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 3. DYNAMIC UPI QR CODE CARD
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dynamic_qr_card")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Shop header over QR
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.mypay_logo),
                            contentDescription = "MyPay Logo",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.appName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = BrandTealDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = "UPI VPA: ${profile.upiVpa}",
                    fontSize = 11.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(14.dp))

                // High Resolution Live QR Code Box
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(240.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .border(2.dp, Color(0xFF0F172A), RoundedCornerShape(16.dp))
                        .padding(12.dp)
                ) {
                    val bmp = qrBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Dynamic UPI QR Code",
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(imageVector = Icons.Default.QrCode2, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(text = "QR...", fontSize = 11.sp, color = TextSecondary)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "${strings.posTotalBillPayable}: ₹${if (uiState.quickCollectAmount % 1.0 == 0.0) uiState.quickCollectAmount.toInt() else uiState.quickCollectAmount}".toEnglishDigits(),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = BrandTealDark,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Supported UPI Apps badges row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("GPay", "PhonePe", "Paytm", "BHIM").forEach { appName ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFF1F5F9),
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(upiString))
                                    context.safeStartActivity(
                                        intent = intent,
                                        onUnavailable = {
                                            Toast.makeText(context, "$appName / UPI", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(text = appName, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Customer Display Shortcut Button
                Button(
                    onClick = onOpenCustomerQr,
                    colors = appFilledButtonColors(containerColor = BusinessSkyBlue),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("open_customer_qr_button")
                ) {
                    Icon(imageVector = Icons.Default.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.posCustomerQrFullBtn,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 1. UPI Payment Success Button
                Button(
                    onClick = { viewModel.simulatePaymentSuccess("UPI") },
                    enabled = canSellPos,
                    colors = appFilledButtonColors(containerColor = AccentGreenDark),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("simulate_payment_success_button")
                ) {
                    Icon(imageVector = Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${strings.posConfirmUpiBtn} 🔊",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 2. Cash Payment & 3. Udhar (Credit Sale) Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { viewModel.simulatePaymentSuccess("Cash") },
                        enabled = canSellPos,
                        colors = appFilledButtonColors(containerColor = BrandTealPrimary),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = 48.dp)
                            .testTag("pos_cash_payment_button")
                    ) {
                        Icon(imageVector = Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = strings.posConfirmCashBtn,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }

                    Button(
                        onClick = { viewModel.setUdharEntryDialogOpen(true) },
                        enabled = canSellPos,
                        colors = appFilledButtonColors(containerColor = AccentBlueBuy),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = 48.dp)
                            .testTag("pos_udhar_payment_button")
                    ) {
                        Icon(imageVector = Icons.Default.Book, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = strings.posUdharBtn,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = strings.posPayViaUpiTitle,
                    fontSize = 10.sp,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}


