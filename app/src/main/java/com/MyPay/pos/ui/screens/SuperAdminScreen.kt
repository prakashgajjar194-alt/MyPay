package com.MyPay.pos.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.provider.OpenableColumns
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerifiedUser
import com.MyPay.pos.bulkimport.SpreadsheetCodec
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.MyPay.pos.R
import com.MyPay.pos.data.model.AdminMerchantAudit
import com.MyPay.pos.data.model.GlobalShopItemCategory
import com.MyPay.pos.data.model.ReferralScheme
import com.MyPay.pos.data.model.ShopCatalogItem
import com.MyPay.pos.data.model.ShopCategoryCatalog
import com.MyPay.pos.data.model.ShopCategoryOption
import com.MyPay.pos.data.model.ShopMasterCatalog
import com.MyPay.pos.data.model.SubscriptionPlan
import com.MyPay.pos.data.model.UtrPaymentReviewItem
import com.MyPay.pos.ui.components.EditablePackVariant
import com.MyPay.pos.ui.components.MultiBrandMultiPackBuilderSection
import com.MyPay.pos.ui.components.MultiPackVariantCatalog
import com.MyPay.pos.ui.components.PackUnitFamily
import com.MyPay.pos.ui.components.ResponsiveButtonContentPadding
import com.MyPay.pos.ui.components.ResponsiveDialogContainer
import com.MyPay.pos.ui.components.ResponsiveDialogProperties
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AccentGreenSell
import com.MyPay.pos.ui.theme.AlertRed
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BorderMedium
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightAmber
import com.MyPay.pos.ui.theme.CardBorderHighlightCyan
import com.MyPay.pos.ui.theme.CardBorderHighlightRed
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appDarkConsoleTextFieldColors
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors
import com.MyPay.pos.ui.viewmodel.PosUiState
import com.MyPay.pos.ui.viewmodel.PosViewModel

@Composable
fun SuperAdminScreen(
    viewModel: PosViewModel,
    uiState: PosUiState,
    onBack: () -> Unit,
    onLogout: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val merchants by viewModel.adminMerchants.collectAsState()
    val plans by viewModel.subscriptionPlans.collectAsState()
    val referralSchemes by viewModel.referralSchemes.collectAsState()
    val transactions by viewModel.allTransactions.collectAsState()
    val totalSystemSales by viewModel.totalSales.collectAsState()

    var selectedAdminTab by remember { mutableIntStateOf(0) }
    var selectedDuration by remember { mutableStateOf("1_MONTH") }
    var generatedKey by remember { mutableStateOf(uiState.generatedLicenseKey) }
    LaunchedEffect(uiState.generatedLicenseKey) {
        generatedKey = uiState.generatedLicenseKey
    }
    var merchantSearchQuery by remember { mutableStateOf("") }
    var merchantFilterType by remember { mutableStateOf("ALL") } // ALL, TRIAL, PAID, EXPIRING, ACTIVE, SUSPENDED

    // Dialog state for adding new merchant
    var isAddMerchantOpen by remember { mutableStateOf(false) }
    var newStoreName by remember { mutableStateOf("") }
    var newOwnerName by remember { mutableStateOf("") }
    var newUpiId by remember { mutableStateOf("") }
    var newPlan by remember { mutableStateOf("1 Year Pro") }

    // Dialog state for Plan Create / Edit
    var isPlanDialogOpen by remember { mutableStateOf(false) }
    var editingPlanId by remember { mutableStateOf<String?>(null) }
    var planNameInput by remember { mutableStateOf("") }
    var planPriceInput by remember { mutableStateOf("") }
    var planDurationInput by remember { mutableStateOf("") }
    var planBadgeInput by remember { mutableStateOf("POPULAR") }
    var planDescInput by remember { mutableStateOf("") }
    var planFeaturesInput by remember { mutableStateOf("") }

    // Dialog state for Referral Scheme Create / Edit
    var isSchemeDialogOpen by remember { mutableStateOf(false) }
    var editingSchemeId by remember { mutableStateOf<String?>(null) }
    var schemeTitleInput by remember { mutableStateOf("") }
    var schemeTargetInput by remember { mutableStateOf("") }
    var schemeRewardDaysInput by remember { mutableStateOf("") }
    var schemeDescInput by remember { mutableStateOf("") }

    // Reset & Logout Confirm Dialogs
    var showClearTxDialog by remember { mutableStateOf(false) }
    var showResetStoreDialog by remember { mutableStateOf(false) }
    var showAdminLogoutDialog by remember { mutableStateOf(false) }

    // Global Shop-Type Item List Upload (Tab 1) State
    val availableShopTypeOptions = remember(uiState.shopCategories) {
        ShopCategoryCatalog.mergedShopTypeOptions(uiState.shopCategories)
    }
    val availableShopTypes = remember(availableShopTypeOptions) {
        availableShopTypeOptions.map { it.displayName }
    }
    var selectedGlobalShopType by remember {
        mutableStateOf(availableShopTypes.firstOrNull().orEmpty())
    }
    LaunchedEffect(availableShopTypes) {
        if (selectedGlobalShopType.isBlank() ||
            availableShopTypes.none { it.equals(selectedGlobalShopType, ignoreCase = true) }
        ) {
            selectedGlobalShopType = availableShopTypes.firstOrNull().orEmpty()
        }
    }
    var showNewShopTypeCard by remember { mutableStateOf(false) }
    var newShopTypeGuInput by remember { mutableStateOf("") }
    var newShopTypeEnInput by remember { mutableStateOf("") }
    var newGlobalItemCategoryInput by remember { mutableStateOf("") }

    val globalItemCategorySuggestions = remember(selectedGlobalShopType, uiState.globalShopItemCategories) {
        ShopCategoryCatalog.defaultItemCategoriesForShopType(
            shopType = selectedGlobalShopType,
            globalItemCategories = uiState.globalShopItemCategories
        )
    }
    val customGlobalItemCategoriesForSelectedShop = remember(selectedGlobalShopType, uiState.globalShopItemCategories) {
        uiState.globalShopItemCategories.filter {
            it.isActive && ShopCategoryCatalog.matchesShopTypeIdentifier(it.shopType, selectedGlobalShopType)
        }
    }
    var globalItemNameInput by remember { mutableStateOf("") }
    var globalItemSubCatInput by remember {
        mutableStateOf(
            ShopCategoryCatalog.defaultItemCategoriesForShopType(
                availableShopTypes.firstOrNull().orEmpty(),
                uiState.globalShopItemCategories
            ).firstOrNull().orEmpty()
        )
    }
    LaunchedEffect(selectedGlobalShopType, globalItemCategorySuggestions, uiState.shopCategories) {
        if (globalItemSubCatInput.isBlank() ||
            ShopCategoryCatalog.isShopTypeLabel(globalItemSubCatInput, uiState.shopCategories) ||
            ShopCategoryCatalog.matchesShopTypeIdentifier(globalItemSubCatInput, selectedGlobalShopType) ||
            globalItemCategorySuggestions.none { it.equals(globalItemSubCatInput, ignoreCase = true) }
        ) {
            globalItemSubCatInput = globalItemCategorySuggestions.firstOrNull().orEmpty()
        }
    }
    var globalItemSellInput by remember { mutableStateOf("") }
    var globalItemCostInput by remember { mutableStateOf("") }
    var globalItemUnitInput by remember { mutableStateOf("નંગ (Pcs)") }
    var globalItemGstInput by remember { mutableStateOf("0") }
    var globalItemHsnInput by remember { mutableStateOf("") }
    var globalSelectedBrands by remember { mutableStateOf<List<String>>(emptyList()) }
    var globalSelectedUnitFamily by remember { mutableStateOf(PackUnitFamily.KG) }
    var globalSelectedPackSizes by remember { mutableStateOf<List<String>>(emptyList()) }
    var globalExcludedVariantIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var globalPackVariants by remember { mutableStateOf<List<EditablePackVariant>>(emptyList()) }

    LaunchedEffect(
        globalItemNameInput,
        globalSelectedBrands,
        globalSelectedPackSizes,
        globalExcludedVariantIds,
        globalItemUnitInput,
        globalItemSellInput,
        globalItemCostInput,
        globalItemGstInput,
        globalItemHsnInput
    ) {
        val baseSell = globalItemSellInput.trim().toDoubleOrNull() ?: 0.0
        val baseCost = globalItemCostInput.trim().toDoubleOrNull() ?: 0.0
        val synced = MultiPackVariantCatalog.syncVariantMatrix(
            baseItemName = globalItemNameInput.trim(),
            selectedBrands = globalSelectedBrands,
            selectedPackSizes = globalSelectedPackSizes,
            excludedVariantIds = globalExcludedVariantIds,
            existingRows = globalPackVariants,
            basePrimaryUnit = globalItemUnitInput.ifBlank { "નંગ (Pcs)" },
            baseSellPrice = baseSell,
            baseCostPrice = baseCost,
            defaultOpeningStockText = "10",
            defaultGstText = globalItemGstInput.ifBlank { "0" },
            defaultHsnText = globalItemHsnInput.trim().uppercase(Locale.ENGLISH)
        ).map { row ->
            val mult = MultiPackVariantCatalog.parsePackMultiplier(row.packLabel, globalItemUnitInput)
            row.copy(
                sellPriceText = if (row.sellPriceText.isBlank() && baseSell > 0.0) {
                    MultiPackVariantCatalog.formatCleanNumber(baseSell * mult)
                } else row.sellPriceText,
                costPriceText = if (row.costPriceText.isBlank() && baseCost > 0.0) {
                    MultiPackVariantCatalog.formatCleanNumber(baseCost * mult)
                } else row.costPriceText,
                gstPercentText = row.gstPercentText.ifBlank { globalItemGstInput.ifBlank { "0" } },
                hsnCodeText = row.hsnCodeText.ifBlank { globalItemHsnInput.trim().uppercase(Locale.ENGLISH) }
            )
        }
        globalPackVariants = synced
    }

    val globalCatalogFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            var pickedName = "global_catalog.xlsx"
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) pickedName = c.getString(idx) ?: pickedName
                    }
                }
            }
            val lower = pickedName.lowercase(Locale.ENGLISH)
            val stream = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
            if (stream != null) {
                if (lower.endsWith(".csv") || lower.endsWith(".txt")) {
                    viewModel.uploadGlobalShopCatalogFromCsv(selectedGlobalShopType, pickedName, stream)
                } else {
                    viewModel.uploadGlobalShopCatalogFromXlsx(selectedGlobalShopType, pickedName, stream)
                }
            } else {
                Toast.makeText(context, "Unable to open selected file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val globalCatalogTemplateSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val bytes = SpreadsheetCodec.generateSampleXlsxTemplateForShopType(
                    shopType = selectedGlobalShopType,
                    globalItemCategories = uiState.globalShopItemCategories
                )
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: throw IllegalStateException("Unable to write sample Excel template")
                Toast.makeText(
                    context,
                    "Sample template downloaded for $selectedGlobalShopType",
                    Toast.LENGTH_LONG
                ).show()
            } catch (err: Throwable) {
                Toast.makeText(context, err.message ?: "Failed to save template", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val blackTextFieldColors = appOutlinedTextFieldColors()
    val darkConsoleFieldColors = appDarkConsoleTextFieldColors()

    val auditDateFormatter = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH) }

    val filteredMerchants = merchants.filter {
        val matchesQuery = it.storeName.contains(merchantSearchQuery, ignoreCase = true) ||
                it.ownerName.contains(merchantSearchQuery, ignoreCase = true) ||
                it.upiId.contains(merchantSearchQuery, ignoreCase = true) ||
                it.mobileNumber.contains(merchantSearchQuery, ignoreCase = true)
        val matchesFilter = when (merchantFilterType) {
            "TRIAL" -> it.isTrial
            "PAID" -> !it.isTrial
            "EXPIRING" -> it.daysRemaining in 1..7
            "ACTIVE" -> it.status == "ACTIVE"
            "SUSPENDED" -> it.status != "ACTIVE"
            else -> true
        }
        matchesQuery && matchesFilter
    }

    val tabContentScrollState = rememberScrollState()
    LaunchedEffect(selectedAdminTab) {
        tabContentScrollState.scrollTo(0)
    }
    LaunchedEffect(uiState.lastSuccessMessage) {
        if (!uiState.lastSuccessMessage.isNullOrBlank()) {
            tabContentScrollState.scrollTo(0)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0F1D)) // High-tech midnight admin console
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // TOP APP BAR / BRANDING (single horizontal baseline, zero wrapping/clipping)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("super_admin_top_bar"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = strings.back,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(2.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = strings.appName,
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            color = Color(0xFF38BDF8),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = Color(0xFF1E293B)
                        ) {
                            Text(
                                text = "SUPER ADMIN",
                                fontSize = 7.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFFDE047),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = strings.adminConsoleTitle,
                        fontSize = 9.sp,
                        color = Color(0xFF94A3B8),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                IconButton(
                    onClick = { viewModel.refreshSuperAdminGlobalData() },
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("super_admin_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh Super Admin Data",
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(18.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (uiState.isAdminLoggedIn || uiState.platformAdminStatus.isAal2) Color(0xFF166534) else Color(0xFF92400E),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .testTag("super_admin_verified_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = Color(0xFF86EFAC),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "${uiState.platformAdminStatus.role.name} • VERIFIED",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    onClick = { showAdminLogoutDialog = true },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFF7F1D1D).copy(alpha = 0.72f),
                        contentColor = Color(0xFFFECACA)
                    ),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.85f)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag("super_admin_logout_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = "Super Admin Logout",
                        tint = Color(0xFFFCA5A5),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Logout",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFFEE2E2),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // SUPER ADMIN VERIFIED SESSION BANNER
        val isVerifiedAdminSession = uiState.isAdminLoggedIn || uiState.platformAdminStatus.isAal2
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = if (isVerifiedAdminSession) Color(0xFF064E3B) else Color(0xFF451A03)),
            border = BorderStroke(1.2.dp, if (isVerifiedAdminSession) Color(0xFF34D399) else Color(0xFFF59E0B)),
            modifier = Modifier.fillMaxWidth().testTag("admin_aal2_banner")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isVerifiedAdminSession) "🛡️ Super Admin Session Verified" else "⚠️ AAL1 Session — Admin Mutations Locked",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = if (isVerifiedAdminSession) "All privileged actions audited in Supabase audit_logs." else strings.msgAal2Required,
                        fontSize = 10.sp,
                        color = Color(0xFFE2E8F0)
                    )
                }
                if (!isVerifiedAdminSession) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { viewModel.setAdminPinDialogOpen(true) },
                        colors = appFilledButtonColors(Color(0xFFD97706)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("admin_verify_aal2_button")
                    ) {
                        Text(text = strings.adminMfaVerifyBtn, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }

        // METRICS ROW: Subscriber Confirmed Amount + Registered Merchants (side-by-side, identical height)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                border = BorderStroke(1.8.dp, CardBorderHighlightCyan),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("admin_metric_confirmed_revenue_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = when (strings.code) {
                            "gu" -> "સબ્સ્ક્રાઇબર કન્ફર્મ રકમ"
                            "hi" -> "सब्सक्राइबर कन्फर्म राशि"
                            else -> "Subscriber Confirmed Amount"
                        },
                        fontSize = 10.sp,
                        color = Color(0xFF94A3B8),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "₹${uiState.confirmedSubscriptionAmount.toInt()}".toEnglishDigits(),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF38BDF8),
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "${uiState.confirmedSubscriptionCount} Confirmed Plans".toEnglishDigits(),
                        fontSize = 10.sp,
                        color = Color(0xFF86EFAC),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                border = BorderStroke(1.8.dp, CardBorderHighlightCyan),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("admin_metric_merchants_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.adminTabMerchants,
                        fontSize = 10.sp,
                        color = Color(0xFF94A3B8),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${merchants.count { it.status == "ACTIVE" }} / ${merchants.size}".toEnglishDigits(),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF34D399),
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "Trial: ${merchants.count { it.isTrial }} • Paid: ${merchants.count { !it.isTrial }}".toEnglishDigits(),
                        fontSize = 9.sp,
                        color = Color(0xFF94A3B8),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // SECTION-WISE SCROLLABLE TAB BAR (6 DISTINCT SUPER ADMIN TABS)
        val adminTabs = listOf(
            when (strings.code) {
                "gu" -> "વેપારીઓ"
                "hi" -> "व्यापारी"
                else -> "Merchants"
            },
            when (strings.code) {
                "gu" -> "આઇટમ કેટલોગ"
                "hi" -> "आइटम कैटलॉग"
                else -> "Item Catalog"
            },
            when (strings.code) {
                "gu" -> "કી જનરેટર"
                "hi" -> "की जनरेटर"
                else -> "Key Generator"
            },
            when (strings.code) {
                "gu" -> "પ્લાન્સ"
                "hi" -> "प्लान्स"
                else -> "Plans"
            },
            when (strings.code) {
                "gu" -> "રેફરલ"
                "hi" -> "रेफरल"
                else -> "Referrals"
            },
            when (strings.code) {
                "gu" -> "ઓડિટ & રીસેટ"
                "hi" -> "ऑडिट & रीसेट"
                else -> "Audit & Reset"
            }
        )

        ScrollableTabRow(
            selectedTabIndex = selectedAdminTab,
            containerColor = Color(0xFF162032),
            contentColor = Color(0xFF38BDF8),
            edgePadding = 4.dp,
            indicator = { tabPositions ->
                if (selectedAdminTab in tabPositions.indices) {
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedAdminTab]),
                        height = 2.5.dp,
                        color = Color(0xFF38BDF8)
                    )
                }
            },
            divider = { HorizontalDivider(color = Color(0xFF334155)) },
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
                .testTag("super_admin_tab_row")
        ) {
            adminTabs.forEachIndexed { index, title ->
                val isSelected = selectedAdminTab == index
                val tabIcon = when (index) {
                    0 -> Icons.Default.People
                    1 -> Icons.Default.UploadFile
                    2 -> Icons.Default.Key
                    3 -> Icons.Default.Payment
                    4 -> Icons.Default.CardGiftcard
                    else -> Icons.Default.Security
                }
                Tab(
                    selected = isSelected,
                    onClick = { selectedAdminTab = index },
                    selectedContentColor = Color(0xFF38BDF8),
                    unselectedContentColor = Color(0xFF94A3B8),
                    modifier = Modifier.testTag("super_admin_tab_$index"),
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = tabIcon,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = title,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                )
            }
        }

        // ACTIVE TAB CONTENT (independently scrollable below fixed header + metrics + tab bar)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(tabContentScrollState)
                .testTag("super_admin_tab_content_scroll"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        val statusMsg = uiState.lastSuccessMessage?.trim().orEmpty()
        if (statusMsg.isNotBlank()) {
            val isErrorBanner = statusMsg.startsWith("⛔") || statusMsg.startsWith("🔐") || statusMsg.startsWith("❌")
            val isSuccessBanner = statusMsg.startsWith("✅") || statusMsg.startsWith("🔄")
            val bannerBg = when {
                isErrorBanner -> Color(0xFF450A0A)
                isSuccessBanner -> Color(0xFF064E3B)
                else -> Color(0xFF1E293B)
            }
            val bannerBorder = when {
                isErrorBanner -> Color(0xFFEF4444)
                isSuccessBanner -> Color(0xFF34D399)
                else -> Color(0xFF38BDF8)
            }
            val bannerIcon = when {
                isErrorBanner -> Icons.Default.ErrorOutline
                isSuccessBanner -> Icons.Default.CheckCircle
                else -> Icons.Default.Info
            }
            val bannerIconTint = when {
                isErrorBanner -> Color(0xFFFCA5A5)
                isSuccessBanner -> Color(0xFF6EE7B7)
                else -> Color(0xFF38BDF8)
            }
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = bannerBg),
                border = BorderStroke(1.4.dp, bannerBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("super_admin_status_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = bannerIcon,
                        contentDescription = null,
                        tint = bannerIconTint,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = statusMsg,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { viewModel.dismissSuccessMessage() },
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("super_admin_status_banner_dismiss")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss status banner",
                            tint = Color(0xFFCBD5E1),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
        when (selectedAdminTab) {
            // TAB 0: MERCHANTS (Search, Filter Chips including Expiring <=7d, Merchant Actions & WhatsApp Remind)
            0 -> {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF162032)),
                    border = BorderStroke(1.8.dp, CardBorderHighlightCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_merchant_audit_table")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.Default.People, contentDescription = null, tint = Color(0xFF2DD4BF), modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${strings.adminTabMerchants} (${merchants.size})".toEnglishDigits(),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = Color.White
                                )
                            }

                            Button(
                                onClick = { isAddMerchantOpen = true },
                                colors = appFilledButtonColors(Color(0xFF0284C7)),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(text = strings.add, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Search box
                        OutlinedTextField(
                            value = merchantSearchQuery,
                            onValueChange = { merchantSearchQuery = it },
                            placeholder = { Text("${strings.search}...", color = Color(0xFF94A3B8)) },
                            singleLine = true,
                            colors = darkConsoleFieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Filter Chips: ALL, TRIAL, PAID, EXPIRING, ACTIVE, SUSPENDED
                        val expiringCount = merchants.count { it.daysRemaining in 1..7 }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "ALL" to "${strings.all} (${merchants.size})".toEnglishDigits(),
                                "TRIAL" to "Trial (${merchants.count { it.isTrial }})".toEnglishDigits(),
                                "PAID" to "Paid (${merchants.count { !it.isTrial }})".toEnglishDigits(),
                                "EXPIRING" to "Expiring ≤7d ($expiringCount)".toEnglishDigits(),
                                "ACTIVE" to strings.activeBadge,
                                "SUSPENDED" to "Suspended"
                            ).forEach { (key, label) ->
                                val isSelected = merchantFilterType == key
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = when {
                                        isSelected && key == "EXPIRING" -> Color(0xFFD97706)
                                        isSelected -> Color(0xFF0284C7)
                                        else -> Color(0xFF1E293B)
                                    },
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { merchantFilterType = key }
                                        .testTag("merchant_filter_$key")
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 10.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) Color.White else Color(0xFFCBD5E1),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        if (filteredMerchants.isEmpty()) {
                            Text(
                                text = when (strings.code) {
                                    "gu" -> "કોઈ વેપારી મળ્યો નથી."
                                    "hi" -> "कोई व्यापारी नहीं मिला।"
                                    else -> "No merchants found."
                                },
                                fontSize = 12.sp,
                                color = Color(0xFF64748B),
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }

                        filteredMerchants.forEach { m ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF0A0F1D)),
                                border = BorderStroke(1.5.dp, if (m.status == "ACTIVE") CardBorderHighlightCyan.copy(alpha = 0.7f) else CardBorderHighlightRed),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    // Header Row
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(text = m.storeName, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = if (m.isTrial) Color(0xFF78350F) else Color(0xFF14532D)
                                                ) {
                                                    Text(
                                                        text = (if (m.isTrial) "TRIAL (${m.daysRemaining}d)" else "PRO").toEnglishDigits(),
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (m.isTrial) Color(0xFFFDE68A) else Color(0xFF86EFAC),
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "${m.ownerName} • ${m.mobileNumber} • ${m.upiId}".toEnglishDigits(),
                                                fontSize = 10.sp,
                                                color = Color(0xFF94A3B8)
                                            )
                                            Text(
                                                text = "${strings.localizedShopCategory(m.category)} • ${m.plan}".toEnglishDigits(),
                                                fontSize = 10.sp,
                                                color = Color(0xFF38BDF8)
                                            )
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (m.status == "ACTIVE") Color(0xFF166534) else Color(0xFF991B1B)
                                        ) {
                                            Text(
                                                text = if (m.status == "ACTIVE") "ACTIVE" else "SUSPENDED",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    // Trial vs Pro primary bar
                                    if (m.isTrial) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    viewModel.adminActivateTrialToPro(m.id, 30)
                                                    Toast.makeText(context, "${m.storeName}: ${strings.msgPlanActivated}", Toast.LENGTH_SHORT).show()
                                                },
                                                enabled = isVerifiedAdminSession,
                                                colors = appFilledButtonColors(
                                                    containerColor = Color(0xFF047857),
                                                    disabledContainerColor = Color(0xFF1E293B),
                                                    disabledContentColor = Color(0xFF94A3B8)
                                                ),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(13.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(text = "Activate Pro", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }

                                            Button(
                                                onClick = {
                                                    val key = viewModel.adminGenerateKeyForMerchant(m.id)
                                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    clipboard.setPrimaryClip(ClipData.newPlainText("user_key", key))
                                                    Toast.makeText(context, "${m.storeName}: $key", Toast.LENGTH_LONG).show()
                                                },
                                                enabled = isVerifiedAdminSession,
                                                colors = appFilledButtonColors(
                                                    containerColor = Color(0xFF0284C7),
                                                    disabledContainerColor = Color(0xFF1E293B),
                                                    disabledContentColor = Color(0xFF94A3B8)
                                                ),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(imageVector = Icons.Default.Key, contentDescription = null, modifier = Modifier.size(13.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(text = "Gen Key", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }

                                        m.lastGeneratedKey?.let { key ->
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0xFF0F172A))
                                                    .border(1.dp, Color(0xFF10B981), RoundedCornerShape(6.dp))
                                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(text = "Key: $key".toEnglishDigits(), color = Color(0xFF34D399), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                Row {
                                                    TextButton(
                                                        onClick = {
                                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                            clipboard.setPrimaryClip(ClipData.newPlainText("user_key", key))
                                                            Toast.makeText(context, "${strings.copied} $key", Toast.LENGTH_SHORT).show()
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                                    ) {
                                                        Text(text = strings.copy, color = Color(0xFF38BDF8), fontSize = 9.sp)
                                                    }
                                                    TextButton(
                                                        onClick = {
                                                            viewModel.adminActivateTrialToPro(m.id, 30)
                                                            Toast.makeText(context, "${m.storeName}: ${strings.msgPlanActivated}", Toast.LENGTH_SHORT).show()
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                                    ) {
                                                        Text(text = strings.plansActivateBtn, color = Color(0xFF86EFAC), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(6.dp))
                                    } else {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(0xFF14532D).copy(alpha = 0.4f))
                                                .border(1.dp, Color(0xFF166534), RoundedCornerShape(6.dp))
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF86EFAC), modifier = Modifier.size(13.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "PRO (${m.daysRemaining} ${strings.plansDaysLeftSuffix})".toEnglishDigits(),
                                                    fontSize = 10.sp,
                                                    color = Color(0xFF86EFAC),
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            TextButton(
                                                onClick = {
                                                    val key = viewModel.adminGenerateKeyForMerchant(m.id)
                                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    clipboard.setPrimaryClip(ClipData.newPlainText("user_key", key))
                                                    Toast.makeText(context, "$key", Toast.LENGTH_SHORT).show()
                                                },
                                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                            ) {
                                                Text(text = "Renew Key", color = Color(0xFF38BDF8), fontSize = 9.sp)
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                    }

                                    // WhatsApp Expiry Reminder Button whenever daysRemaining <= 7
                                    if (m.daysRemaining <= 7) {
                                        Button(
                                            onClick = {
                                                val digits = m.mobileNumber.toEnglishDigits().filter { it.isDigit() }
                                                val cleanPhone = if (digits.length > 10) digits.takeLast(10) else digits
                                                if (cleanPhone.length < 10) {
                                                    Toast.makeText(context, "Valid mobile number not found for ${m.storeName}", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    val reminderMsg = "Namaste ${m.ownerName.ifBlank { m.storeName }}! Your MyPay Pro plan for ${m.storeName} has ${m.daysRemaining} day(s) remaining. Renew now to continue uninterrupted billing & Soundbox alerts."
                                                    val encoded = runCatching { URLEncoder.encode(reminderMsg, "UTF-8") }.getOrDefault(reminderMsg)
                                                    val waUri = Uri.parse("https://wa.me/91$cleanPhone?text=$encoded")
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, waUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                                    }.onFailure {
                                                        Toast.makeText(context, "WhatsApp not installed", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            },
                                            colors = appFilledButtonColors(Color(0xFF15803D)),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = ResponsiveButtonContentPadding,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 44.dp)
                                                .testTag("merchant_whatsapp_remind_${m.id}")
                                        ) {
                                            Icon(imageVector = Icons.Default.Chat, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "WhatsApp Remind (${m.daysRemaining}d left)".toEnglishDigits(),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                    }

                                    // Action buttons: Validity Extensions, User Status Toggle, Delete (uniform 44.dp min height)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                viewModel.adminExtendMerchant(m.id, 30)
                                                Toast.makeText(context, "${m.storeName} +30D", Toast.LENGTH_SHORT).show()
                                            },
                                            enabled = isVerifiedAdminSession,
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = Color(0xFF0F172A),
                                                contentColor = Color(0xFF38BDF8),
                                                disabledContainerColor = Color(0xFF0F172A),
                                                disabledContentColor = Color(0xFF64748B)
                                            ),
                                            border = BorderStroke(1.dp, Color(0xFF334155)),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 44.dp)
                                        ) {
                                            Text(text = "+30D", fontSize = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                viewModel.adminExtendMerchant(m.id, 90)
                                                Toast.makeText(context, "${m.storeName} +90D", Toast.LENGTH_SHORT).show()
                                            },
                                            enabled = isVerifiedAdminSession,
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = Color(0xFF0F172A),
                                                contentColor = Color(0xFF38BDF8),
                                                disabledContainerColor = Color(0xFF0F172A),
                                                disabledContentColor = Color(0xFF64748B)
                                            ),
                                            border = BorderStroke(1.dp, Color(0xFF334155)),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 44.dp)
                                        ) {
                                            Text(text = "+90D", fontSize = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                viewModel.adminExtendMerchant(m.id, 365)
                                                Toast.makeText(context, "${m.storeName} +1Yr", Toast.LENGTH_SHORT).show()
                                            },
                                            enabled = isVerifiedAdminSession,
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = Color(0xFF0F172A),
                                                contentColor = Color(0xFF34D399),
                                                disabledContainerColor = Color(0xFF0F172A),
                                                disabledContentColor = Color(0xFF64748B)
                                            ),
                                            border = BorderStroke(1.dp, Color(0xFF334155)),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 44.dp)
                                        ) {
                                            Text(text = "+1Yr", fontSize = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                viewModel.adminToggleMerchantStatus(m.id)
                                                Toast.makeText(context, "${m.storeName}: Status Updated", Toast.LENGTH_SHORT).show()
                                            },
                                            enabled = isVerifiedAdminSession,
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = Color(0xFF0F172A),
                                                contentColor = if (m.status == "ACTIVE") Color(0xFFFCA5A5) else Color(0xFF86EFAC),
                                                disabledContainerColor = Color(0xFF0F172A),
                                                disabledContentColor = Color(0xFF64748B)
                                            ),
                                            border = BorderStroke(1.dp, Color(0xFF334155)),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .weight(1.35f)
                                                .heightIn(min = 44.dp)
                                        ) {
                                            Text(
                                                text = if (m.status == "ACTIVE") "Suspend" else "Activate",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                viewModel.adminDeleteMerchant(m.id)
                                                Toast.makeText(context, "${strings.delete}: ${m.storeName}", Toast.LENGTH_SHORT).show()
                                            },
                                            enabled = isVerifiedAdminSession,
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = Color(0xFF0F172A),
                                                contentColor = Color(0xFFEF4444),
                                                disabledContainerColor = Color(0xFF0F172A),
                                                disabledContentColor = Color(0xFF64748B)
                                            ),
                                            border = BorderStroke(1.dp, Color(0xFF334155)),
                                            contentPadding = PaddingValues(0.dp),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = strings.delete,
                                                tint = if (isVerifiedAdminSession) Color(0xFFEF4444) else Color(0xFF64748B),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // TAB 2: KEY GENERATOR (Master License Key Generator)
            2 -> {
                // Master License Key Generator Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF162032)),
                    border = BorderStroke(1.8.dp, CardBorderHighlightCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_license_generator_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF10B981).copy(alpha = 0.25f))
                            ) {
                                Icon(imageVector = Icons.Default.Key, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(text = strings.plansLicenseTitle, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                                Text(text = "MyPay Pro License Key Generator", fontSize = 11.sp, color = Color(0xFF94A3B8))
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "1_MONTH" to "1 Month",
                                "3_MONTH" to "3 Months",
                                "1_YEAR" to "1 Year (Pro)",
                                "LIFETIME" to "Lifetime VIP"
                            ).forEach { (id, label) ->
                                val isSelected = selectedDuration == id
                                Button(
                                    onClick = {
                                        selectedDuration = id
                                        generatedKey = ""
                                        viewModel.clearGeneratedLicenseKey()
                                    },
                                    colors = appFilledButtonColors(
                                        containerColor = if (isSelected) Color(0xFF0F766E) else Color(0xFF1E293B),
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("license_duration_$id")
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 10.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Button(
                            onClick = {
                                val key = viewModel.generateLicenseKey(selectedDuration)
                                generatedKey = key
                            },
                            enabled = isVerifiedAdminSession,
                            colors = appFilledButtonColors(
                                containerColor = Color(0xFF047857),
                                disabledContainerColor = Color(0xFF1E293B),
                                disabledContentColor = Color(0xFF94A3B8)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("generate_license_button")
                        ) {
                            Icon(imageVector = Icons.Default.ElectricBolt, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = strings.plansActivateBtn, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        if (generatedKey.isNotBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF0B132B))
                                    .border(1.dp, Color(0xFF10B981), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("generated_license_key_box"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = generatedKey.toEnglishDigits(), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF34D399))
                                IconButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("license_key", generatedKey))
                                        Toast.makeText(context, "${strings.copied} $generatedKey", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(imageVector = Icons.Default.ContentCopy, contentDescription = strings.copy, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            // TAB 3: SUBSCRIPTION PLANS CRUD SYSTEM
            3 -> {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF162032)),
                    border = BorderStroke(1.8.dp, CardBorderHighlightCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_plans_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.Default.Payment, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${strings.adminTabPlans} (${plans.size})".toEnglishDigits(),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = Color.White
                                )
                            }

                            Button(
                                onClick = {
                                    editingPlanId = null
                                    planNameInput = ""
                                    planPriceInput = "499"
                                    planDurationInput = "90"
                                    planBadgeInput = "CUSTOM"
                                    planDescInput = "Pro Plan for Merchants"
                                    planFeaturesInput = "Unlimited Soundbox, Daily Reports, Cloud Backup"
                                    isPlanDialogOpen = true
                                },
                                enabled = isVerifiedAdminSession,
                                colors = appFilledButtonColors(Color(0xFF0284C7)),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(text = strings.add, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        plans.forEach { p ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF0A0F1D))
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(text = strings.localizedPlanName(p.id, p.name), fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF1E293B)) {
                                            Text(text = p.badge, fontSize = 8.sp, color = Color(0xFF38BDF8), modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                        }
                                    }
                                    Text(
                                        text = "₹${p.price.toInt()} • ${p.durationDays} ${strings.plansDaysLeftSuffix}".toEnglishDigits(),
                                        fontSize = 10.sp,
                                        color = Color(0xFF34D399)
                                    )
                                    Text(text = strings.localizedPlanDesc(p.id, p.description), fontSize = 9.sp, color = Color(0xFF94A3B8))
                                    if (p.features.isNotEmpty()) {
                                        Text(
                                            text = p.features.joinToString(" • "),
                                            fontSize = 9.sp,
                                            color = Color(0xFFCBD5E1),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            editingPlanId = p.id
                                            planNameInput = p.name
                                            planPriceInput = p.price.toInt().toString()
                                            planDurationInput = p.durationDays.toString()
                                            planBadgeInput = p.badge
                                            planDescInput = p.description
                                            planFeaturesInput = p.features.joinToString(", ")
                                            isPlanDialogOpen = true
                                        },
                                        enabled = isVerifiedAdminSession,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(imageVector = Icons.Default.Edit, contentDescription = strings.edit, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            viewModel.adminDeletePlan(p.id)
                                            Toast.makeText(context, "${strings.delete}: ${strings.localizedPlanName(p.id, p.name)}", Toast.LENGTH_SHORT).show()
                                        },
                                        enabled = isVerifiedAdminSession,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(imageVector = Icons.Default.Delete, contentDescription = strings.delete, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // TAB 4: REFERRAL SCHEME MAKER CRUD SYSTEM
            4 -> {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF162032)),
                    border = BorderStroke(1.8.dp, CardBorderHighlightCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_referrals_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.Default.CardGiftcard, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${strings.adminTabReferrals} (${referralSchemes.size})".toEnglishDigits(),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = Color.White
                                )
                            }

                            Button(
                                onClick = {
                                    editingSchemeId = null
                                    schemeTitleInput = ""
                                    schemeTargetInput = "3"
                                    schemeRewardDaysInput = "30"
                                    schemeDescInput = "Refer merchants and earn free Pro days"
                                    isSchemeDialogOpen = true
                                },
                                enabled = isVerifiedAdminSession,
                                colors = appFilledButtonColors(Color(0xFF047857)),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(text = strings.add, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        referralSchemes.forEach { s ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF0A0F1D))
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(text = strings.localizedReferralTitle(s.id, s.title), fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(shape = RoundedCornerShape(4.dp), color = if (s.isActive) Color(0xFF166534) else Color(0xFF7F1D1D)) {
                                            Text(
                                                text = if (s.isActive) "ACTIVE" else "INACTIVE",
                                                fontSize = 8.sp,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Target: ${s.targetReferrals} -> +${s.rewardDays} ${strings.plansDaysLeftSuffix}".toEnglishDigits(),
                                        fontSize = 10.sp,
                                        color = Color(0xFFFDE047)
                                    )
                                    Text(text = strings.localizedReferralDesc(s.id, s.rewardDescription), fontSize = 9.sp, color = Color(0xFF94A3B8))
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            editingSchemeId = s.id
                                            schemeTitleInput = s.title
                                            schemeTargetInput = s.targetReferrals.toString()
                                            schemeRewardDaysInput = s.rewardDays.toString()
                                            schemeDescInput = s.rewardDescription
                                            isSchemeDialogOpen = true
                                        },
                                        enabled = isVerifiedAdminSession,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(imageVector = Icons.Default.Edit, contentDescription = strings.edit, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            viewModel.adminDeleteReferralScheme(s.id)
                                            Toast.makeText(context, "${strings.delete}: ${strings.localizedReferralTitle(s.id, s.title)}", Toast.LENGTH_SHORT).show()
                                        },
                                        enabled = isVerifiedAdminSession,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(imageVector = Icons.Default.Delete, contentDescription = strings.delete, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // TAB 5: AUDIT LOGS & DATABASE / SYSTEM RESET CONTROL
            5 -> {
                // Audit Logs Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF162032)),
                    border = BorderStroke(1.8.dp, CardBorderHighlightCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_audit_logs_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Security, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Recent Security Audit Logs (${uiState.auditLogs.size})".toEnglishDigits(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color.White
                            )
                        }
                        if (uiState.auditLogs.isEmpty()) {
                            Text(
                                text = "No audit events recorded yet.",
                                fontSize = 11.sp,
                                color = Color(0xFF94A3B8)
                            )
                        } else {
                            uiState.auditLogs.take(15).forEach { log ->
                                val formattedTs = remember(log.createdAt) {
                                    if (log.createdAt > 0L) auditDateFormatter.format(Date(log.createdAt)) else ""
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF0A0F1D))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${log.action} • ${log.targetTable}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF38BDF8)
                                        )
                                        val metaParts = listOf(
                                            log.actorRole.ifBlank { "ADMIN" },
                                            log.targetId.ifBlank { log.merchantId },
                                            if (log.merchantId.isNotBlank() && log.merchantId != log.targetId) "Merchant: ${log.merchantId}" else ""
                                        ).filter { it.isNotBlank() }.joinToString(" • ")
                                        Text(
                                            text = metaParts.toEnglishDigits(),
                                            fontSize = 9.sp,
                                            color = Color(0xFF94A3B8)
                                        )
                                        if (formattedTs.isNotBlank()) {
                                            Text(
                                                text = formattedTs.toEnglishDigits(),
                                                fontSize = 9.sp,
                                                color = Color(0xFF64748B)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (log.status.equals("SUCCESS", ignoreCase = true)) Color(0xFF14532D) else Color(0xFF7F1D1D)
                                    ) {
                                        Text(
                                            text = log.status,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (log.status.equals("SUCCESS", ignoreCase = true)) Color(0xFF86EFAC) else Color(0xFFFCA5A5),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Database & System Reset Control Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF162032)),
                    border = BorderStroke(1.8.dp, CardBorderHighlightCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_system_reset_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Security, contentDescription = null, tint = AlertRed, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = strings.adminTabSystem, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showClearTxDialog = true },
                                enabled = isVerifiedAdminSession,
                                colors = appFilledButtonColors(
                                    containerColor = Color(0xFFDC2626),
                                    disabledContainerColor = Color(0xFF1E293B),
                                    disabledContentColor = Color(0xFF94A3B8)
                                ),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = ResponsiveButtonContentPadding,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            ) {
                                Icon(imageVector = Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = when (strings.code) {
                                        "gu" -> "લેજર સાફ કરો"
                                        "hi" -> "लेजर साफ़ करें"
                                        else -> "Clear Ledger"
                                    },
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = { showResetStoreDialog = true },
                                enabled = isVerifiedAdminSession,
                                colors = appFilledButtonColors(
                                    containerColor = Color(0xFFD97706),
                                    disabledContainerColor = Color(0xFF1E293B),
                                    disabledContentColor = Color(0xFF94A3B8)
                                ),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = ResponsiveButtonContentPadding,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = when (strings.code) {
                                        "gu" -> "ફેક્ટરી રીસેટ"
                                        "hi" -> "फ़ैक्टरी रीसेट"
                                        else -> "Factory Reset"
                                    },
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // TAB 1: GLOBAL SHOP-TYPE MASTER ITEM LIST UPLOAD (STRICT SHOP-TYPE SCOPING)
            1 -> {
                val filteredGlobalItems = uiState.globalShopCatalogItems.filter { item ->
                    selectedGlobalShopType.isBlank() ||
                        ShopMasterCatalog.matchesRegisteredShopType(item.shopType, selectedGlobalShopType)
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF162032)),
                    border = BorderStroke(1.8.dp, CardBorderHighlightCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_global_catalog_upload_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Global Shop-Type Item List Upload",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    color = Color.White
                                )
                                Text(
                                    text = "Items uploaded here are strictly tagged with Shop Type and visible ONLY to matching merchants.",
                                    fontSize = 11.sp,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.refreshGlobalShopCatalogItems() },
                                modifier = Modifier.testTag("admin_refresh_global_catalog_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh Global Catalog",
                                    tint = Color(0xFF38BDF8)
                                )
                            }
                        }

                        // Global Shop Type Header + "+ New Global Shop Type" Toggle Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Select Shop Type (${availableShopTypeOptions.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF38BDF8)
                            )
                            OutlinedButton(
                                onClick = { showNewShopTypeCard = !showNewShopTypeCard },
                                enabled = isVerifiedAdminSession,
                                colors = appOutlinedButtonColors(
                                    contentColor = Color(0xFF38BDF8),
                                    containerColor = Color(0xFF0A0F1D)
                                ),
                                border = BorderStroke(1.dp, Color(0xFF0284C7)),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .testTag("admin_add_shop_type_button")
                            ) {
                                Icon(
                                    imageVector = if (showNewShopTypeCard) Icons.Default.Close else Icons.Default.Add,
                                    contentDescription = "New Global Shop Type",
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "+ New Global Shop Type",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }

                        // Compact Inline Card for Creating a New Global Shop Type
                        if (showNewShopTypeCard) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF0A0F1D),
                                border = BorderStroke(1.dp, Color(0xFF0284C7)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_new_shop_type_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Create Global Shop Type (Business-Level)",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF38BDF8)
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = newShopTypeGuInput,
                                            onValueChange = { newShopTypeGuInput = it },
                                            label = { Text("Gujarati Name", fontSize = 11.sp) },
                                            placeholder = { Text("દા.ત. કૃષિ કેન્દ્ર", fontSize = 11.sp) },
                                            colors = darkConsoleFieldColors,
                                            singleLine = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("admin_shop_type_gu_input")
                                        )
                                        OutlinedTextField(
                                            value = newShopTypeEnInput,
                                            onValueChange = { newShopTypeEnInput = it },
                                            label = { Text("English Name", fontSize = 11.sp) },
                                            placeholder = { Text("e.g. Agro Center", fontSize = 11.sp) },
                                            colors = darkConsoleFieldColors,
                                            singleLine = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("admin_shop_type_en_input")
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            val gu = newShopTypeGuInput.trim()
                                            val en = newShopTypeEnInput.trim()
                                            val created = viewModel.upsertGlobalShopType(gu, en)
                                            if (created) {
                                                val createdDisplay = ShopCategoryOption(
                                                    labelGu = gu.ifBlank { en },
                                                    labelEn = en.ifBlank { gu }
                                                ).displayName
                                                selectedGlobalShopType = createdDisplay
                                                newShopTypeGuInput = ""
                                                newShopTypeEnInput = ""
                                                showNewShopTypeCard = false
                                            }
                                        },
                                        enabled = isVerifiedAdminSession &&
                                            (newShopTypeGuInput.isNotBlank() || newShopTypeEnInput.isNotBlank()),
                                        colors = appFilledButtonColors(
                                            containerColor = Color(0xFF0284C7),
                                            disabledContainerColor = Color(0xFF1E293B),
                                            disabledContentColor = Color(0xFF94A3B8)
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 42.dp)
                                            .testTag("admin_save_shop_type_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Save,
                                            contentDescription = "Save Global Shop Type",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Save Global Shop Type",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        // Shop Type Selector Chips (Built-in + Cloud Global Shop Types)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableShopTypeOptions.forEach { shopTypeOpt ->
                                val shopTypeLabel = shopTypeOpt.displayName
                                val isSelected = shopTypeLabel.equals(selectedGlobalShopType, ignoreCase = true)
                                val isCustomShopType = shopTypeOpt.isCustom &&
                                    !ShopCategoryCatalog.isBuiltInShopType(shopTypeLabel)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) Color(0xFF0284C7) else Color(0xFF0A0F1D),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) Color(0xFF38BDF8) else Color(0xFF334155)
                                    ),
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clickable { selectedGlobalShopType = shopTypeLabel }
                                                .padding(
                                                    start = 10.dp,
                                                    end = if (isCustomShopType && isVerifiedAdminSession) 6.dp else 10.dp,
                                                    top = 6.dp,
                                                    bottom = 6.dp
                                                )
                                                .testTag("admin_global_shop_type_chip_$shopTypeLabel")
                                        ) {
                                            Text(
                                                text = shopTypeLabel,
                                                fontSize = 11.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) Color.White else Color(0xFFCBD5E1),
                                                maxLines = 1
                                            )
                                        }
                                        if (isCustomShopType && isVerifiedAdminSession) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF7F1D1D).copy(alpha = 0.75f))
                                                    .clickable {
                                                        viewModel.deleteGlobalShopType(shopTypeOpt)
                                                        if (isSelected) {
                                                            selectedGlobalShopType = availableShopTypes.firstOrNull {
                                                                !it.equals(shopTypeLabel, ignoreCase = true)
                                                            }.orEmpty()
                                                        }
                                                    }
                                                    .testTag("admin_delete_shop_type_$shopTypeLabel")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "Delete Shop Type $shopTypeLabel",
                                                    tint = Color(0xFFFCA5A5),
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                    }
                                }
                            }
                        }

                        // Global Item Categories Section (Strictly Product-Level & Scoped to Selected Shop Type)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF0A0F1D),
                            border = BorderStroke(1.dp, Color(0xFF1E293B)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_global_item_categories_section")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Item Categories for $selectedGlobalShopType (${globalItemCategorySuggestions.size})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF86EFAC),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_global_item_categories_row")
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    globalItemCategorySuggestions.forEach { catOption ->
                                        val isCatSelected = globalItemSubCatInput.trim().equals(catOption, ignoreCase = true)
                                        val customEntry: GlobalShopItemCategory? = customGlobalItemCategoriesForSelectedShop
                                            .firstOrNull { it.categoryName.trim().equals(catOption, ignoreCase = true) }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isCatSelected) Color(0xFF15803D) else Color(0xFF162032),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isCatSelected) Color(0xFF4ADE80) else Color(0xFF334155)
                                            ),
                                            modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .clickable { globalItemSubCatInput = catOption }
                                                        .padding(
                                                            start = 10.dp,
                                                            end = if (customEntry != null && isVerifiedAdminSession) 6.dp else 10.dp,
                                                            top = 6.dp,
                                                            bottom = 6.dp
                                                        )
                                                        .testTag("admin_global_item_category_chip_$catOption")
                                                ) {
                                                    Text(
                                                        text = catOption,
                                                        fontSize = 11.sp,
                                                        fontWeight = if (isCatSelected) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (isCatSelected) Color.White else Color(0xFFCBD5E1),
                                                        maxLines = 1
                                                    )
                                                }
                                                if (customEntry != null && isVerifiedAdminSession) {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .size(24.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(0xFF7F1D1D).copy(alpha = 0.75f))
                                                            .clickable { viewModel.deleteGlobalShopItemCategory(customEntry) }
                                                            .testTag("admin_delete_item_category_$catOption")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Close,
                                                            contentDescription = "Delete Item Category $catOption",
                                                            tint = Color(0xFFFCA5A5),
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = newGlobalItemCategoryInput,
                                        onValueChange = { newGlobalItemCategoryInput = it },
                                        label = {
                                            Text(
                                                text = "Add Item Category for $selectedGlobalShopType",
                                                fontSize = 10.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = darkConsoleFieldColors,
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_add_item_category_input")
                                    )
                                    Button(
                                        onClick = {
                                            val candidate = newGlobalItemCategoryInput.trim()
                                            val added = viewModel.upsertGlobalShopItemCategory(
                                                shopType = selectedGlobalShopType,
                                                categoryName = candidate
                                            )
                                            if (added) {
                                                globalItemSubCatInput = candidate
                                                newGlobalItemCategoryInput = ""
                                            }
                                        },
                                        enabled = isVerifiedAdminSession &&
                                            selectedGlobalShopType.isNotBlank() &&
                                            newGlobalItemCategoryInput.isNotBlank(),
                                        colors = appFilledButtonColors(
                                            containerColor = Color(0xFF15803D),
                                            disabledContainerColor = Color(0xFF1E293B),
                                            disabledContentColor = Color(0xFF94A3B8)
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_save_item_category_button")
                                    ) {
                                        Text(
                                            text = "Add",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        // CSV / Excel Bulk Upload + Download Sample Template (.xlsx) Row
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    globalCatalogFileLauncher.launch(
                                        arrayOf(
                                            "text/csv",
                                            "text/comma-separated-values",
                                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                            "application/vnd.ms-excel",
                                            "*/*"
                                        )
                                    )
                                },
                                enabled = isVerifiedAdminSession && selectedGlobalShopType.isNotBlank(),
                                colors = appFilledButtonColors(
                                    containerColor = Color(0xFF0284C7),
                                    disabledContainerColor = Color(0xFF1E293B),
                                    disabledContentColor = Color(0xFF94A3B8)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = ResponsiveButtonContentPadding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_upload_global_catalog_file_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.UploadFile,
                                    contentDescription = "Upload CSV or Excel",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Upload CSV / Excel for Selected Shop Type",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    val safeSlug = selectedGlobalShopType
                                        .replace(Regex("[^A-Za-z0-9]+"), "_")
                                        .trim('_')
                                        .ifBlank { "Shop" }
                                    val fileName = "MyPay_Global_${safeSlug}_Template.xlsx"
                                    runCatching {
                                        globalCatalogTemplateSaveLauncher.launch(fileName)
                                    }.onFailure {
                                        Toast.makeText(
                                            context,
                                            "Template ready for $selectedGlobalShopType (${SpreadsheetCodec.sampleRowsForShopType(selectedGlobalShopType, uiState.globalShopItemCategories).size} sample rows)",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                enabled = selectedGlobalShopType.isNotBlank(),
                                colors = appOutlinedButtonColors(
                                    contentColor = Color(0xFF38BDF8),
                                    containerColor = Color(0xFF0A0F1D)
                                ),
                                border = BorderStroke(1.dp, Color(0xFF0284C7)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = ResponsiveButtonContentPadding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_download_global_template_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "Download Sample Template (.xlsx)",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Download Sample Template (.xlsx)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        HorizontalDivider(color = Color(0xFF334155))

                        // Quick Add Single / Multi-Pack Global Item Form
                        Text(
                            text = "Add Single / Multi-Pack Global Item",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF86EFAC)
                        )
                        OutlinedTextField(
                            value = globalItemNameInput,
                            onValueChange = { globalItemNameInput = it },
                            label = { Text("Item Name") },
                            colors = darkConsoleFieldColors,
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_global_item_name_input")
                        )

                        // Selected Item Category (tap any chip above to auto-fill)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = globalItemSubCatInput,
                                onValueChange = { globalItemSubCatInput = it },
                                label = { Text("Item Category") },
                                colors = darkConsoleFieldColors,
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_global_item_category_input")
                            )
                            OutlinedTextField(
                                value = globalItemUnitInput,
                                onValueChange = { globalItemUnitInput = it },
                                label = { Text("Unit") },
                                colors = darkConsoleFieldColors,
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = globalItemSellInput,
                                onValueChange = { globalItemSellInput = it },
                                label = { Text("Sell ₹") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = darkConsoleFieldColors,
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_global_item_sell_input")
                            )
                            OutlinedTextField(
                                value = globalItemCostInput,
                                onValueChange = { globalItemCostInput = it },
                                label = { Text("Cost ₹") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = darkConsoleFieldColors,
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = globalItemGstInput,
                                onValueChange = { globalItemGstInput = it },
                                label = { Text("GST %") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = darkConsoleFieldColors,
                                singleLine = true,
                                modifier = Modifier.weight(0.8f)
                            )
                        }
                        OutlinedTextField(
                            value = globalItemHsnInput,
                            onValueChange = { globalItemHsnInput = it },
                            label = { Text("HSN Code (Optional)") },
                            colors = darkConsoleFieldColors,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Company / Brand & Multi-Pack Variant Matrix Builder (Global Catalog)
                        val globalBrandSuggestions = remember(filteredGlobalItems) {
                            MultiPackVariantCatalog.buildBrandSuggestions(filteredGlobalItems.map { it.nameGu })
                        }
                        MultiBrandMultiPackBuilderSection(
                            availableBrands = globalBrandSuggestions,
                            selectedBrands = globalSelectedBrands,
                            onToggleBrand = { brand ->
                                val exists = globalSelectedBrands.any { it.equals(brand, ignoreCase = true) }
                                globalSelectedBrands = if (exists) {
                                    globalSelectedBrands.filterNot { it.equals(brand, ignoreCase = true) }
                                } else {
                                    globalSelectedBrands + brand
                                }
                                globalExcludedVariantIds = globalExcludedVariantIds.filterNot {
                                    it.startsWith("${brand.lowercase(Locale.ENGLISH)}|")
                                }.toSet()
                            },
                            onAddCustomBrand = { custom ->
                                if (globalSelectedBrands.none { it.equals(custom, ignoreCase = true) }) {
                                    globalSelectedBrands = globalSelectedBrands + custom
                                }
                            },
                            selectedUnitFamily = globalSelectedUnitFamily,
                            onSelectUnitFamily = { family ->
                                globalSelectedUnitFamily = family
                                globalItemUnitInput = family.canonicalUnit
                            },
                            selectedPackSizes = globalSelectedPackSizes,
                            onTogglePackSize = { size ->
                                val exists = globalSelectedPackSizes.any { it.equals(size, ignoreCase = true) }
                                globalSelectedPackSizes = if (exists) {
                                    globalSelectedPackSizes.filterNot { it.equals(size, ignoreCase = true) }
                                } else {
                                    globalSelectedPackSizes + size
                                }
                                globalExcludedVariantIds = globalExcludedVariantIds.filterNot {
                                    it.endsWith("|${size.lowercase(Locale.ENGLISH)}")
                                }.toSet()
                            },
                            onAddCustomPackSize = { customSize ->
                                if (globalSelectedPackSizes.none { it.equals(customSize, ignoreCase = true) }) {
                                    globalSelectedPackSizes = globalSelectedPackSizes + customSize
                                }
                            },
                            variants = globalPackVariants,
                            onUpdateVariant = { updated ->
                                globalPackVariants = globalPackVariants.map { if (it.id == updated.id) updated else it }
                            },
                            onRemoveVariant = { removed ->
                                globalExcludedVariantIds = globalExcludedVariantIds + removed.id
                                globalPackVariants = globalPackVariants.filterNot { it.id == removed.id }
                            },
                            fieldColors = darkConsoleFieldColors,
                            isDarkConsole = true,
                            showStockField = false,
                            showGstAndHsnFields = true,
                            tagPrefix = "admin_global"
                        )

                        Button(
                            onClick = {
                                val resolvedItemCat = ShopCategoryCatalog.resolveItemCategoryForShopType(
                                    rawCategory = globalItemSubCatInput,
                                    shopType = selectedGlobalShopType,
                                    globalItemCategories = uiState.globalShopItemCategories,
                                    extraShopTypes = uiState.shopCategories
                                )
                                if (globalPackVariants.isNotEmpty()) {
                                    val now = System.currentTimeMillis()
                                    val variants = globalPackVariants.mapIndexed { idx, v ->
                                        val vSell = v.sellPriceText.trim().toDoubleOrNull()
                                            ?: (globalItemSellInput.trim().toDoubleOrNull() ?: 0.0)
                                        val vCost = v.costPriceText.trim().toDoubleOrNull()
                                            ?: (globalItemCostInput.trim().toDoubleOrNull() ?: 0.0)
                                        val vGst = v.gstPercentText.trim().toDoubleOrNull()
                                            ?: (globalItemGstInput.trim().toDoubleOrNull() ?: 0.0)
                                        ShopCatalogItem(
                                            id = "global_${now}_${idx}_${v.displayName.hashCode().toString().replace("-", "n")}",
                                            nameGu = v.displayName.trim(),
                                            nameEn = v.displayName.trim(),
                                            category = resolvedItemCat,
                                            sellPrice = vSell.coerceAtLeast(0.0),
                                            costPrice = vCost.coerceAtLeast(0.0),
                                            unit = v.primaryUnit.ifBlank { globalItemUnitInput.ifBlank { "નંગ (Pcs)" } },
                                            defaultStock = 10.0,
                                            minStockAlert = 5.0,
                                            isCustom = false,
                                            gstPercent = vGst.coerceIn(0.0, 100.0),
                                            taxIncluded = true,
                                            hsnCode = v.hsnCodeText.trim().uppercase(Locale.ENGLISH),
                                            barcode = v.barcodeText.trim(),
                                            updatedAt = now,
                                            shopType = selectedGlobalShopType
                                        )
                                    }
                                    viewModel.addGlobalShopCatalogItemsBatch(selectedGlobalShopType, variants)
                                } else {
                                    val sell = globalItemSellInput.trim().toDoubleOrNull() ?: 0.0
                                    val cost = globalItemCostInput.trim().toDoubleOrNull() ?: 0.0
                                    val gst = globalItemGstInput.trim().toDoubleOrNull() ?: 0.0
                                    viewModel.addGlobalShopCatalogItem(
                                        shopType = selectedGlobalShopType,
                                        nameGu = globalItemNameInput,
                                        nameEn = globalItemNameInput,
                                        category = resolvedItemCat,
                                        sellPrice = sell,
                                        costPrice = cost,
                                        unit = globalItemUnitInput.ifBlank { "નંગ (Pcs)" },
                                        gstPercent = gst,
                                        hsnCode = globalItemHsnInput
                                    )
                                }
                                globalItemNameInput = ""
                                globalItemSubCatInput = ShopCategoryCatalog.defaultItemCategoriesForShopType(
                                    shopType = selectedGlobalShopType,
                                    globalItemCategories = uiState.globalShopItemCategories
                                ).firstOrNull().orEmpty()
                                globalItemSellInput = ""
                                globalItemCostInput = ""
                                globalItemHsnInput = ""
                                globalSelectedBrands = emptyList()
                                globalSelectedPackSizes = emptyList()
                                globalExcludedVariantIds = emptySet()
                                globalPackVariants = emptyList()
                            },
                            enabled = isVerifiedAdminSession &&
                                selectedGlobalShopType.isNotBlank() &&
                                globalItemNameInput.isNotBlank(),
                            colors = appFilledButtonColors(
                                containerColor = AccentGreenDark,
                                disabledContainerColor = Color(0xFF1E293B),
                                disabledContentColor = Color(0xFF94A3B8)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("admin_add_single_global_item_button")
                        ) {
                            Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (globalPackVariants.isNotEmpty()) {
                                    "Save ${globalPackVariants.size} Variants to Global Item List Database".toEnglishDigits()
                                } else {
                                    "Save to Global Item List Database"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Uploaded Global Items Preview for Selected Shop Type
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF162032)),
                    border = BorderStroke(1.8.dp, CardBorderHighlightCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_global_catalog_list_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Uploaded Global Items • $selectedGlobalShopType (${filteredGlobalItems.size})".toEnglishDigits(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color.White
                        )
                        if (filteredGlobalItems.isEmpty()) {
                            Text(
                                text = "No cloud-uploaded global items for this Shop Type yet. Built-in default templates remain active.",
                                fontSize = 11.sp,
                                color = Color(0xFF94A3B8)
                            )
                        } else {
                            filteredGlobalItems.take(50).forEach { globalItem ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF0A0F1D))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = globalItem.nameGu,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${globalItem.category} • ₹${globalItem.sellPrice.toInt()} / ${globalItem.unit} • GST ${globalItem.gstPercent.toInt()}%".toEnglishDigits(),
                                            fontSize = 10.sp,
                                            color = Color(0xFF94A3B8),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.deleteGlobalShopCatalogItem(globalItem) },
                                        enabled = isVerifiedAdminSession,
                                        modifier = Modifier.testTag("admin_delete_global_item_${globalItem.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Delete global item",
                                            tint = Color(0xFFF87171),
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

        // 8. DEDICATED SUPER ADMIN SESSION LOGOUT BUTTON
        Button(
            onClick = { showAdminLogoutDialog = true },
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF991B1B),
                contentColor = Color.White
            ),
            border = BorderStroke(1.2.dp, Color(0xFFEF4444)),
            shape = RoundedCornerShape(14.dp),
            contentPadding = ResponsiveButtonContentPadding,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("super_admin_bottom_logout_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Logout,
                contentDescription = "Logout Super Admin Session",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Logout Super Admin Session",
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // ==================== MODALS & DIALOGS ====================

    // Add Merchant Modal Dialog
    if (isAddMerchantOpen) {
        Dialog(
            onDismissRequest = { isAddMerchantOpen = false },
            properties = ResponsiveDialogProperties
        ) {
            ResponsiveDialogContainer(maxWidth = 540.dp) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, CardBorderHighlightTeal),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.add} ${strings.adminTabMerchants}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = BrandTealDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { isAddMerchantOpen = false }) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = newStoreName,
                        onValueChange = { newStoreName = it },
                        label = { Text(strings.authStoreNameLabel) },
                        colors = blackTextFieldColors,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = newOwnerName,
                        onValueChange = { newOwnerName = it },
                        label = { Text(strings.authOwnerNameLabel) },
                        colors = blackTextFieldColors,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = newUpiId,
                        onValueChange = { newUpiId = it },
                        label = { Text(strings.authUpiLabel) },
                        colors = blackTextFieldColors,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            if (newStoreName.isNotBlank() && newUpiId.isNotBlank()) {
                                viewModel.adminAddMerchant(newStoreName, newOwnerName, newUpiId, newPlan)
                                isAddMerchantOpen = false
                                newStoreName = ""
                                newOwnerName = ""
                                newUpiId = ""
                                Toast.makeText(context, strings.msgProfileSaved, Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = appFilledButtonColors(BrandTealPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(text = strings.save, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            }
        }
    }

    // Plan Create / Edit Dialog
    if (isPlanDialogOpen) {
        Dialog(
            onDismissRequest = { isPlanDialogOpen = false },
            properties = ResponsiveDialogProperties
        ) {
            ResponsiveDialogContainer(maxWidth = 540.dp) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, CardBorderHighlightTeal),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (editingPlanId == null) "${strings.add} ${strings.adminTabPlans}" else "${strings.edit} ${strings.adminTabPlans}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = BrandTealDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { isPlanDialogOpen = false }) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = planNameInput,
                        onValueChange = { planNameInput = it },
                        label = { Text("Plan Name") },
                        colors = blackTextFieldColors,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = planPriceInput,
                            onValueChange = { planPriceInput = it.toEnglishDigits().filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(strings.amountRupee) },
                            colors = blackTextFieldColors,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )

                        OutlinedTextField(
                            value = planDurationInput,
                            onValueChange = { planDurationInput = it.toEnglishDigits().filter { c -> c.isDigit() } },
                            label = { Text(strings.plansDaysLeftSuffix) },
                            colors = blackTextFieldColors,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    OutlinedTextField(
                        value = planBadgeInput,
                        onValueChange = { planBadgeInput = it },
                        label = { Text("Badge (POPULAR, BEST)") },
                        colors = blackTextFieldColors,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    OutlinedTextField(
                        value = planDescInput,
                        onValueChange = { planDescInput = it },
                        label = { Text(strings.notesOptional) },
                        colors = blackTextFieldColors,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    OutlinedTextField(
                        value = planFeaturesInput,
                        onValueChange = { planFeaturesInput = it },
                        label = { Text("Features (comma separated)") },
                        colors = blackTextFieldColors,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            val price = planPriceInput.toDoubleOrNull() ?: 199.0
                            val days = planDurationInput.toIntOrNull() ?: 30
                            val feats = planFeaturesInput.split(",").map { it.trim() }.filter { it.isNotBlank() }

                            if (editingPlanId == null) {
                                viewModel.adminCreatePlan(planNameInput, price, days, planBadgeInput, planDescInput, feats)
                                Toast.makeText(context, strings.msgPlanActivated, Toast.LENGTH_SHORT).show()
                            } else {
                                viewModel.adminEditPlan(editingPlanId ?: "", planNameInput, price, days, planBadgeInput, planDescInput, feats)
                                Toast.makeText(context, strings.msgPlanActivated, Toast.LENGTH_SHORT).show()
                            }
                            isPlanDialogOpen = false
                        },
                        colors = appFilledButtonColors(BrandTealPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(text = strings.save, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            }
        }
    }

    // Referral Scheme Create / Edit Dialog
    if (isSchemeDialogOpen) {
        Dialog(
            onDismissRequest = { isSchemeDialogOpen = false },
            properties = ResponsiveDialogProperties
        ) {
            ResponsiveDialogContainer(maxWidth = 540.dp) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, CardBorderHighlightTeal),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (editingSchemeId == null) "${strings.add} ${strings.adminTabReferrals}" else "${strings.edit} ${strings.adminTabReferrals}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = BrandTealDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { isSchemeDialogOpen = false }) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = schemeTitleInput,
                        onValueChange = { schemeTitleInput = it },
                        label = { Text("Title") },
                        colors = blackTextFieldColors,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = schemeTargetInput,
                            onValueChange = { schemeTargetInput = it.toEnglishDigits().filter { c -> c.isDigit() } },
                            label = { Text("Target Count") },
                            colors = blackTextFieldColors,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )

                        OutlinedTextField(
                            value = schemeRewardDaysInput,
                            onValueChange = { schemeRewardDaysInput = it.toEnglishDigits().filter { c -> c.isDigit() } },
                            label = { Text(strings.plansDaysLeftSuffix) },
                            colors = blackTextFieldColors,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    OutlinedTextField(
                        value = schemeDescInput,
                        onValueChange = { schemeDescInput = it },
                        label = { Text(strings.notesOptional) },
                        colors = blackTextFieldColors,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            val target = schemeTargetInput.toIntOrNull() ?: 3
                            val days = schemeRewardDaysInput.toIntOrNull() ?: 30

                            if (editingSchemeId == null) {
                                viewModel.adminAddReferralScheme(schemeTitleInput, target, days, schemeDescInput)
                                Toast.makeText(context, strings.msgPlanActivated, Toast.LENGTH_SHORT).show()
                            } else {
                                viewModel.adminEditReferralScheme(editingSchemeId ?: "", schemeTitleInput, target, days, schemeDescInput, true)
                                Toast.makeText(context, strings.msgPlanActivated, Toast.LENGTH_SHORT).show()
                            }
                            isSchemeDialogOpen = false
                        },
                        colors = appFilledButtonColors(Color(0xFF047857)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(text = strings.save, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            }
        }
    }

    // Confirm Clear Transactions Dialog
    if (showClearTxDialog) {
        Dialog(
            onDismissRequest = { showClearTxDialog = false },
            properties = ResponsiveDialogProperties
        ) {
            ResponsiveDialogContainer(maxWidth = 480.dp) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, CardBorderHighlightRed),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Text(
                        text = when (strings.code) {
                            "gu" -> "લેજર ટ્રાન્ઝેક્શન્સ સાફ કરવા છે?"
                            "hi" -> "लेजर ट्रांज़ैक्शन साफ़ करने हैं?"
                            else -> "Clear All Ledger Transactions?"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = AlertRedDark
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = strings.msgLedgerCleared,
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showClearTxDialog = false },
                            colors = appOutlinedButtonColors(TextPrimary, Color.White),
                            border = BorderStroke(1.dp, BorderMedium),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                        ) {
                            Text(text = strings.cancel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = {
                                viewModel.adminClearAllTransactions()
                                showClearTxDialog = false
                                Toast.makeText(context, strings.msgLedgerCleared, Toast.LENGTH_SHORT).show()
                            },
                            colors = appFilledButtonColors(Color(0xFFDC2626)),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                        ) {
                            Text(text = strings.confirm, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            }
        }
    }

    // Confirm Store Factory Reset Dialog
    if (showResetStoreDialog) {
        Dialog(
            onDismissRequest = { showResetStoreDialog = false },
            properties = ResponsiveDialogProperties
        ) {
            ResponsiveDialogContainer(maxWidth = 480.dp) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, CardBorderHighlightAmber),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Text(
                        text = when (strings.code) {
                            "gu" -> "સ્ટોર ફેક્ટરી ડિફોલ્ટ રીસેટ કરવો છે?"
                            "hi" -> "स्टोर फ़ैक्टरी रीसेट करना है?"
                            else -> "Factory Reset Store to Defaults?"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color(0xFFB45309)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = strings.msgStoreReset,
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showResetStoreDialog = false },
                            colors = appOutlinedButtonColors(TextPrimary, Color.White),
                            border = BorderStroke(1.dp, BorderMedium),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                        ) {
                            Text(text = strings.cancel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = {
                                viewModel.adminResetStoreToDefaults()
                                showResetStoreDialog = false
                                Toast.makeText(context, strings.msgStoreReset, Toast.LENGTH_SHORT).show()
                            },
                            colors = appFilledButtonColors(Color(0xFFB45309)),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                        ) {
                            Text(text = strings.confirm, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            }
        }
    }

    // Confirm Super Admin Logout Dialog
    if (showAdminLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showAdminLogoutDialog = false },
            containerColor = Color(0xFF0F172A),
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = null,
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = "Super Admin Logout",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp
                )
            },
            text = {
                Text(
                    text = "શું તમે Super Admin Portal માંથી Logout કરવા માંગો છો? ફરીથી પ્રવેશવા માટે Password અને Email OTP જરૂરી રહેશે.",
                    color = Color(0xFFCBD5E1),
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAdminLogoutDialog = false
                        onLogout()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFDC2626),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("super_admin_logout_confirm_button")
                ) {
                    Text(text = "Logout", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAdminLogoutDialog = false },
                    modifier = Modifier.testTag("super_admin_logout_cancel_button")
                ) {
                    Text(text = strings.cancel, color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
