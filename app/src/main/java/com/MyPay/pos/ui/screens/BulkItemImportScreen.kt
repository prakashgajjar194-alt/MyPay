package com.MyPay.pos.ui.screens

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.MyPay.pos.bulkimport.BulkImportExecutionResult
import com.MyPay.pos.bulkimport.BulkImportPreviewResult
import com.MyPay.pos.bulkimport.BulkImportUiState
import com.MyPay.pos.bulkimport.ExistingItemPolicy
import com.MyPay.pos.bulkimport.RowValidationStatus
import com.MyPay.pos.bulkimport.SpreadsheetCodec
import com.MyPay.pos.bulkimport.ValidatedImportRow
import com.MyPay.pos.data.model.BulkImportHistoryEntity
import com.MyPay.pos.ui.components.ResponsiveButtonContentPadding
import com.MyPay.pos.ui.theme.AccentGreenBg
import com.MyPay.pos.ui.theme.AccentGreenSell
import com.MyPay.pos.ui.theme.AlertRed
import com.MyPay.pos.ui.theme.AlertRedBg
import com.MyPay.pos.ui.theme.BorderLight
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.SlateCanvas
import com.MyPay.pos.ui.theme.TextMuted
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.viewmodel.PosUiState
import com.MyPay.pos.ui.viewmodel.PosViewModel
import com.MyPay.pos.util.safeStartActivity
import java.io.ByteArrayInputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val IndigoDark = BrandTealDark
private val IndigoPrimary = BrandTealPrimary
private val EmeraldGreen = AccentGreenSell
private val EmeraldLight = AccentGreenBg
private val RedAlert = AlertRed
private val RedLight = AlertRedBg
private val Slate50 = SlateCanvas
private val Slate100 = Color(0xFFF1F5F9)
private val Slate200 = BorderLight
private val Slate400 = TextMuted
private val Slate600 = TextSecondary
private val Slate800 = TextPrimary
private val Slate900 = TextPrimary

@Composable
fun BulkItemImportScreen(
    viewModel: PosViewModel,
    uiState: PosUiState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val bulkState: BulkImportUiState = uiState.bulkImportState

    val merchantShopType = uiState.merchantProfile.category
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Import & Preview, 1 = Manual Bulk Entry, 2 = Import History
    var statusFilter by remember { mutableStateOf("ALL") }
    var manualEntryText by remember(merchantShopType, uiState.globalShopItemCategories) {
        mutableStateOf(
            SpreadsheetCodec.generateSampleCsvTemplateForShopType(
                shopType = merchantShopType,
                globalItemCategories = uiState.globalShopItemCategories
            ).trim()
        )
    }

    val handlePickedXlsxUri: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            val displayName = resolveDisplayFileName(context, uri) ?: "bulk_items.xlsx"
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.readBytes()
                }
                if (bytes != null) {
                    viewModel.loadBulkImportFromXlsx(displayName, ByteArrayInputStream(bytes))
                    activeTab = 0
                } else {
                    Toast.makeText(context, "Unable to open selected file", Toast.LENGTH_SHORT).show()
                }
            } catch (err: Throwable) {
                Toast.makeText(context, err.message ?: "Excel upload error", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val handlePickedCsvUri: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            val displayName = resolveDisplayFileName(context, uri) ?: "bulk_items.csv"
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.readBytes()
                }
                if (bytes != null) {
                    viewModel.loadBulkImportFromCsv(displayName, ByteArrayInputStream(bytes))
                    activeTab = 0
                } else {
                    Toast.makeText(context, "Unable to open selected CSV", Toast.LENGTH_SHORT).show()
                }
            } catch (err: Throwable) {
                Toast.makeText(context, err.message ?: "CSV upload error", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Layer 1: SAF OpenDocument
    val xlsxPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = handlePickedXlsxUri
    )

    // Layer 2: GetContent fallback
    val xlsxGetContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = handlePickedXlsxUri
    )

    // Layer 3: Explicit Intent.createChooser fallback
    val xlsxChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            handlePickedXlsxUri(result.data?.data)
        }
    }

    // Layer 1: SAF OpenDocument
    val csvPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = handlePickedCsvUri
    )

    // Layer 2: GetContent fallback
    val csvGetContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = handlePickedCsvUri
    )

    // Layer 3: Explicit Intent.createChooser fallback
    val csvChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            handlePickedCsvUri(result.data?.data)
        }
    }

    val templateSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val bytes = viewModel.generateSampleXlsxTemplateBytes(merchantShopType)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: throw IllegalStateException("Unable to write to selected destination")
                Toast.makeText(context, "Sample Excel template downloaded!", Toast.LENGTH_LONG).show()
            } catch (err: Throwable) {
                Toast.makeText(context, err.message ?: "Failed to save template", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate50)
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Header Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(IndigoDark, IndigoPrimary)))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("bulk_import_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Item List",
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bulk Import Items",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Item List (Single Source of Truth) • Excel / CSV / Manual",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (bulkState.importHistory.any { it.syncStatus == "PENDING_SYNC" || it.syncStatus == "FAILED" }) {
                    IconButton(
                        onClick = { viewModel.retryBulkImportCloudSync() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("bulk_import_retry_sync_top_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudSync,
                            contentDescription = "Retry Cloud Sync",
                            tint = Color(0xFFFDE047)
                        )
                    }
                }
            }
        }

        // Mode Tabs
        TabRow(
            selectedTabIndex = activeTab,
            containerColor = Color.White,
            contentColor = IndigoPrimary
        ) {
            Tab(
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                modifier = Modifier.testTag("bulk_import_tab_upload"),
                text = { Text("Upload & Preview", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                icon = { Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
            Tab(
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                modifier = Modifier.testTag("bulk_import_tab_manual"),
                text = { Text("Manual Entry", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                icon = { Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
            Tab(
                selected = activeTab == 2,
                onClick = { activeTab = 2 },
                modifier = Modifier.testTag("bulk_import_tab_history"),
                text = { Text("History (${bulkState.importHistory.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                icon = { Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
        }

        // Loading / Progress Indicator
        if (bulkState.isLoading || bulkState.isImporting) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFEEF2FF))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = IndigoPrimary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (bulkState.isImporting) {
                            "Importing items transactionally (${(bulkState.importProgress * 100).toInt()}%)..."
                        } else {
                            "Parsing & validating spreadsheet..."
                        },
                        color = IndigoDark,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (bulkState.isImporting) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { bulkState.importProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = IndigoPrimary
                    )
                }
            }
        }

        // Error Banner
        bulkState.errorMessage?.let { errMsg ->
            Surface(
                color = RedLight,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Error, contentDescription = null, tint = RedAlert, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(text = errMsg, color = RedAlert, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // Execution Result Report Banner
        bulkState.lastExecutionResult?.let { report ->
            ExecutionReportCard(
                report = report,
                onOpenItemList = onBack,
                onDismiss = { viewModel.dismissBulkImportExecutionReport() }
            )
        }

        when (activeTab) {
            0 -> {
                val preview = bulkState.preview
                if (preview == null) {
                    UploadActionsHub(
                        onUploadXlsx = {
                            launchUniversalFilePicker(
                                context = context,
                                launchOpenDocument = { xlsxPickerLauncher.launch(arrayOf("*/*")) },
                                launchGetContent = { xlsxGetContentLauncher.launch("*/*") },
                                launchChooser = { intent -> xlsxChooserLauncher.launch(intent) }
                            )
                        },
                        onUploadCsv = {
                            launchUniversalFilePicker(
                                context = context,
                                launchOpenDocument = { csvPickerLauncher.launch(arrayOf("*/*")) },
                                launchGetContent = { csvGetContentLauncher.launch("*/*") },
                                launchChooser = { intent -> csvChooserLauncher.launch(intent) }
                            )
                        },
                        onDownloadTemplate = {
                            val fileName = "MyPay_Bulk_Item_Import_Template.xlsx"
                            try {
                                templateSaveLauncher.launch(fileName)
                            } catch (_: Throwable) {
                                val bytes = runCatching { viewModel.generateSampleXlsxTemplateBytes(merchantShopType) }.getOrNull()
                                if (bytes == null) {
                                    Toast.makeText(
                                        context,
                                        "Unable to generate sample Excel template",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else if (saveTemplateToMediaStoreDownloads(context, fileName, bytes)) {
                                    Toast.makeText(
                                        context,
                                        "Sample Excel template saved to Downloads ($fileName)",
                                        Toast.LENGTH_LONG
                                    ).show()
                                } else {
                                    shareTemplateViaFileProviderFallback(
                                        context = context,
                                        bytes = bytes
                                    )
                                }
                            }
                        },
                        onOpenManualEntry = { activeTab = 1 }
                    )
                } else {
                    PreviewAndConfirmSection(
                        preview = preview,
                        bulkState = bulkState,
                        statusFilter = statusFilter,
                        onStatusFilterChange = { statusFilter = it },
                        onExistingPolicyChange = { viewModel.setBulkImportExistingPolicy(it) },
                        onToggleCategory = { viewModel.toggleBulkImportCategoryFilter(it) },
                        onClearCategoryFilter = { viewModel.clearBulkImportCategoryFilter() },
                        onApproveNewCategoriesChange = { viewModel.setBulkImportApproveNewCategories(it) },
                        onCancelPreview = { viewModel.clearBulkImportPreview() },
                        onConfirmImport = { viewModel.executeConfirmedBulkImport() }
                    )
                }
            }
            1 -> {
                ManualBulkEntryTab(
                    rawText = manualEntryText,
                    onTextChange = { manualEntryText = it },
                    onLoadSample = {
                        manualEntryText = SpreadsheetCodec.generateSampleCsvTemplateForShopType(
                            shopType = merchantShopType,
                            globalItemCategories = uiState.globalShopItemCategories
                        ).trim()
                    },
                    onClear = { manualEntryText = "" },
                    onValidateAndPreview = {
                        viewModel.loadBulkImportFromManualText(manualEntryText)
                        activeTab = 0
                    }
                )
            }
            2 -> {
                ImportHistoryTab(
                    history = bulkState.importHistory,
                    onRetrySync = { viewModel.retryBulkImportCloudSync() }
                )
            }
        }
    }
}

@Composable
private fun UploadActionsHub(
    onUploadXlsx: () -> Unit,
    onUploadCsv: () -> Unit,
    onDownloadTemplate: () -> Unit,
    onOpenManualEntry: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Slate200)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "1. Download Sample Excel Template",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Slate900
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "13 Columns (A–M): Category Name, Item Name, SKU, Barcode, HSN, GST Rate, Primary Unit, Secondary Unit, Purchase Price, Selling Price, Opening Stock, Minimum Stock, Description.",
                        fontSize = 12.sp,
                        color = Slate600
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onDownloadTemplate,
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("download_sample_xlsx_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Download Sample Excel Template (.xlsx)", fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Slate200)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "2. Upload File for Validation Preview",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Slate900
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "All rows are validated first. Nothing is inserted into the database until you review and confirm on the Preview screen.",
                        fontSize = 12.sp,
                        color = Slate600
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onUploadXlsx,
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("upload_xlsx_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Excel (.xlsx)", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = onUploadCsv,
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("upload_csv_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("CSV (.csv)", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onOpenManualEntry,
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("open_manual_bulk_entry_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Manual Bulk Entry (Paste / Edit Rows)", fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF0FDF4)),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, EmeraldGreen.copy(alpha = 0.3f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Single Source of Truth Rules",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color(0xFF166534)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "• Bulk Import inserts items ONLY into your Item List (with stable Product IDs).\n" +
                            "• Existing items are never duplicated (choose Skip or Update).\n" +
                            "• After import, select items in Item List and tap ADD SELECTED ITEMS TO INVENTORY.",
                        fontSize = 12.sp,
                        color = Color(0xFF14532D),
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewAndConfirmSection(
    preview: BulkImportPreviewResult,
    bulkState: BulkImportUiState,
    statusFilter: String,
    onStatusFilterChange: (String) -> Unit,
    onExistingPolicyChange: (ExistingItemPolicy) -> Unit,
    onToggleCategory: (String) -> Unit,
    onClearCategoryFilter: () -> Unit,
    onApproveNewCategoriesChange: (Boolean) -> Unit,
    onCancelPreview: () -> Unit,
    onConfirmImport: () -> Unit
) {
    val filteredRows = remember(preview.rows, statusFilter, bulkState.selectedCategoriesFilter) {
        preview.rows.filter { row ->
            val catOk = bulkState.selectedCategoriesFilter.isEmpty() ||
                row.normalizedCategory in bulkState.selectedCategoriesFilter
            val statusOk = when (statusFilter) {
                "NEW" -> row.status == RowValidationStatus.NEW_ITEM
                "EXISTING" -> row.status == RowValidationStatus.ALREADY_EXISTS || row.status == RowValidationStatus.UPDATE_EXISTING
                "DUPLICATE" -> row.status == RowValidationStatus.DUPLICATE
                "INVALID" -> row.status == RowValidationStatus.INVALID_DATA
                else -> true
            }
            catOk && statusOk
        }
    }

    val actionableCount = remember(preview.rows, bulkState.selectedCategoriesFilter) {
        preview.rows.count { row ->
            val catOk = bulkState.selectedCategoriesFilter.isEmpty() ||
                row.normalizedCategory in bulkState.selectedCategoriesFilter
            catOk && (row.status == RowValidationStatus.NEW_ITEM || row.status == RowValidationStatus.UPDATE_EXISTING)
        }
    }

    val needsCategoryApproval = preview.newCategories.isNotEmpty() && !bulkState.approveNewCategories

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // File & 7 Counters Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Slate200)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Preview: ${preview.fileName}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = Slate900
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CounterBadge("Total Rows", preview.totalRows, Slate800, Slate100)
                            CounterBadge("Valid Items", preview.validItems, Color(0xFF065F46), EmeraldLight)
                            CounterBadge("New Items", preview.newItems, IndigoPrimary, Color(0xFFE0E7FF))
                            CounterBadge("Existing Items", preview.existingItems, Color(0xFF92400E), Color(0xFFFEF3C7))
                            CounterBadge("Duplicate Items", preview.duplicateItems, Color(0xFF9A3412), Color(0xFFFFEDD5))
                            CounterBadge("Invalid Items", preview.invalidItems, RedAlert, RedLight)
                            CounterBadge("New Categories", preview.newCategoriesCount, Color(0xFF6B21A8), Color(0xFFF3E8FF))
                        }
                    }
                }
            }

            // New Categories Explicit Approval Card
            if (preview.newCategories.isNotEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFAF5FF)),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFFD8B4FE))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFF7E22CE), modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "New Categories Detected (${preview.newCategories.size})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = Color(0xFF581C87)
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = preview.newCategories.joinToString(" • "),
                                fontSize = 12.sp,
                                color = Color(0xFF6B21A8)
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onApproveNewCategoriesChange(!bulkState.approveNewCategories) }
                                    .testTag("approve_new_categories_checkbox")
                            ) {
                                Checkbox(
                                    checked = bulkState.approveNewCategories,
                                    onCheckedChange = onApproveNewCategoriesChange
                                )
                                Text(
                                    text = "Approve creating these new categories in my Item List",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Slate900
                                )
                            }
                        }
                    }
                }
            }

            // Existing Item Policy + Category-Wise Filter
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Slate200)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Existing Items Mode", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Slate900)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = bulkState.existingPolicy == ExistingItemPolicy.SKIP,
                                onClick = { onExistingPolicyChange(ExistingItemPolicy.SKIP) },
                                modifier = Modifier.testTag("policy_skip_existing_chip"),
                                label = { Text("Skip Existing (${preview.existingItems})", fontSize = 12.sp, maxLines = 1) }
                            )
                            FilterChip(
                                selected = bulkState.existingPolicy == ExistingItemPolicy.UPDATE,
                                onClick = { onExistingPolicyChange(ExistingItemPolicy.UPDATE) },
                                modifier = Modifier.testTag("policy_update_existing_chip"),
                                label = { Text("Update Existing (${preview.existingItems})", fontSize = 12.sp, maxLines = 1) }
                            )
                        }

                        if (preview.allCategoriesInFile.size > 1) {
                            Spacer(Modifier.height(10.dp))
                            Text("Category-wise Import Filter", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Slate900)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = bulkState.selectedCategoriesFilter.isEmpty(),
                                    onClick = onClearCategoryFilter,
                                    label = { Text("All Categories", fontSize = 12.sp) }
                                )
                                preview.allCategoriesInFile.forEach { cat ->
                                    FilterChip(
                                        selected = cat in bulkState.selectedCategoriesFilter,
                                        onClick = { onToggleCategory(cat) },
                                        label = { Text(cat, fontSize = 12.sp) }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Text("Filter Preview Rows", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Slate900)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "ALL" to "All (${preview.totalRows})",
                                "NEW" to "New (${preview.newItems})",
                                "EXISTING" to "Existing (${preview.existingItems})",
                                "DUPLICATE" to "Duplicate (${preview.duplicateItems})",
                                "INVALID" to "Invalid (${preview.invalidItems})"
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = statusFilter == key,
                                    onClick = { onStatusFilterChange(key) },
                                    label = { Text(label, fontSize = 12.sp) }
                                )
                            }
                        }
                    }
                }
            }

            // Row-by-Row Validation List
            items(filteredRows.take(250), key = { "${it.rowNumber}_${it.normalizedItemName}_${it.status}" }) { row ->
                PreviewRowCard(row = row)
            }

            if (filteredRows.size > 250) {
                item {
                    Text(
                        text = "Showing first 250 of ${filteredRows.size} filtered rows (all valid rows will be imported).",
                        fontSize = 12.sp,
                        color = Slate600,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        }

        // Sticky Bottom Confirm / Cancel Action Bar
        Surface(
            color = Color.White,
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCancelPreview,
                    enabled = !bulkState.isImporting,
                    contentPadding = ResponsiveButtonContentPadding,
                    modifier = Modifier
                        .weight(0.35f)
                        .heightIn(min = 48.dp)
                        .testTag("cancel_bulk_import_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Cancel", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = onConfirmImport,
                    enabled = !bulkState.isImporting && actionableCount > 0 && !needsCategoryApproval,
                    contentPadding = ResponsiveButtonContentPadding,
                    modifier = Modifier
                        .weight(0.65f)
                        .heightIn(min = 48.dp)
                        .testTag("confirm_bulk_import_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (needsCategoryApproval) {
                            "Approve New Categories First"
                        } else {
                            "Import $actionableCount Item(s) to Item List"
                        },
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

@Composable
private fun CounterBadge(label: String, value: Int, fg: Color, bg: Color) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value.toString(), color = fg, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Text(text = label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun PreviewRowCard(row: ValidatedImportRow) {
    val (statusLabel, badgeBg, badgeFg) = when (row.status) {
        RowValidationStatus.NEW_ITEM -> Triple("New Item", Color(0xFFE0E7FF), IndigoPrimary)
        RowValidationStatus.ALREADY_EXISTS -> Triple("Already Exists (Skip)", Color(0xFFFEF3C7), Color(0xFF92400E))
        RowValidationStatus.UPDATE_EXISTING -> Triple("Update Existing", EmeraldLight, Color(0xFF065F46))
        RowValidationStatus.DUPLICATE -> Triple("Duplicate", Color(0xFFFFEDD5), Color(0xFF9A3412))
        RowValidationStatus.INVALID_DATA -> Triple("Invalid Data", RedLight, RedAlert)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (row.status == RowValidationStatus.INVALID_DATA) RedAlert.copy(alpha = 0.4f) else Slate200)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "#${row.rowNumber}  ${row.normalizedItemName.ifBlank { "(Empty Item Name)" }}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Slate900,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                Surface(color = badgeBg, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = statusLabel,
                        color = badgeFg,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Cat: ${row.normalizedCategory.ifBlank { "-" }}",
                    fontSize = 12.sp,
                    color = Slate600
                )
                if (row.isNewCategory) {
                    Surface(color = Color(0xFFF3E8FF), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "New Category",
                            color = Color(0xFF6B21A8),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(text = "• Unit: ${row.primaryUnit}", fontSize = 12.sp, color = Slate600)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Buy: ₹${trimNum(row.purchasePrice)}  |  Sell: ₹${trimNum(row.sellingPrice)}  |  Stock: ${trimNum(row.openingStock)}  |  GST: ${trimNum(row.gstPercent)}%" +
                    if (row.hsnCode.isNotBlank()) "  |  HSN: ${row.hsnCode}" else "",
                fontSize = 11.sp,
                color = Slate800
            )
            if (row.itemCode.isNotBlank() || row.barcode.isNotBlank()) {
                Text(
                    text = buildString {
                        if (row.itemCode.isNotBlank()) append("SKU: ${row.itemCode}")
                        if (row.itemCode.isNotBlank() && row.barcode.isNotBlank()) append("  •  ")
                        if (row.barcode.isNotBlank()) append("Barcode: ${row.barcode}")
                    },
                    fontSize = 11.sp,
                    color = Slate600
                )
            }
            if (row.validationErrors.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                row.validationErrors.forEach { err ->
                    Text(text = "• $err", color = RedAlert, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            } else if (row.infoNote.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(text = row.infoNote, color = Slate600, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun ManualBulkEntryTab(
    rawText: String,
    onTextChange: (String) -> Unit,
    onLoadSample: () -> Unit,
    onClear: () -> Unit,
    onValidateAndPreview: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Manual Bulk Entry (CSV or Tab-Separated Paste)",
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = Slate900
        )
        Text(
            text = "Columns: Category Name, Item Name, SKU, Barcode, HSN Code, GST Rate, Primary Unit, Secondary Unit, Purchase Price, Selling Price, Opening Stock, Minimum Stock, Description",
            fontSize = 11.sp,
            color = Slate600
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onLoadSample,
                contentPadding = ResponsiveButtonContentPadding,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .testTag("manual_load_sample_button")
            ) {
                Text("Load Sample Rows", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = onClear,
                contentPadding = ResponsiveButtonContentPadding,
                modifier = Modifier
                    .weight(0.75f)
                    .heightIn(min = 44.dp)
                    .testTag("manual_clear_button")
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Clear", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        OutlinedTextField(
            value = rawText,
            onValueChange = onTextChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 200.dp, max = 360.dp)
                .testTag("manual_bulk_entry_input"),
            label = { Text("Paste or enter item rows (one item per line)") },
            placeholder = { Text("Category Name,Item Name,SKU,Barcode,HSN,GST,Unit,SecUnit,Buy,Sell,OpenStock,MinStock,Desc") }
        )
        Button(
            onClick = onValidateAndPreview,
            enabled = rawText.isNotBlank(),
            contentPadding = ResponsiveButtonContentPadding,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("manual_validate_preview_button"),
            colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Validate & Open Import Preview", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ImportHistoryTab(
    history: List<BulkImportHistoryEntity>,
    onRetrySync: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH) }
    if (history.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.History, contentDescription = null, tint = Slate400, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(8.dp))
                Text("No bulk import history yet", color = Slate600, fontWeight = FontWeight.SemiBold)
            }
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(history, key = { it.idempotencyKey }) { entry ->
            val (syncIcon, syncColor, syncBg) = when (entry.syncStatus) {
                "SYNCED" -> Triple(Icons.Default.CloudDone, EmeraldGreen, EmeraldLight)
                "FAILED" -> Triple(Icons.Default.CloudOff, RedAlert, RedLight)
                else -> Triple(Icons.Default.CloudSync, Color(0xFFB45309), Color(0xFFFEF3C7))
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Slate200)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.fileName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Slate900,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${entry.sourceType} • ${dateFmt.format(Date(entry.importedAt))}",
                                fontSize = 11.sp,
                                color = Slate600
                            )
                        }
                        Surface(color = syncBg, shape = RoundedCornerShape(8.dp)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(syncIcon, contentDescription = null, tint = syncColor, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(entry.syncStatus, color = syncColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Total: ${entry.totalRows}  |  Added: ${entry.insertedCount}  |  Updated: ${entry.updatedCount}  |  Skipped: ${entry.skippedCount}  |  Failed: ${entry.failedCount}",
                        fontSize = 12.sp,
                        color = Slate800,
                        fontWeight = FontWeight.Medium
                    )
                    if (entry.errorSummary.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(text = entry.errorSummary, color = RedAlert, fontSize = 11.sp)
                    }
                    if (entry.syncStatus == "FAILED" || entry.syncStatus == "PENDING_SYNC") {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onRetrySync,
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .testTag("history_retry_sync_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry Cloud Sync", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExecutionReportCard(
    report: BulkImportExecutionResult,
    onOpenItemList: () -> Unit,
    onDismiss: () -> Unit
) {
    val bg = if (report.success) Color(0xFFECFDF5) else RedLight
    val fg = if (report.success) Color(0xFF065F46) else RedAlert
    Card(
        colors = CardDefaults.cardColors(containerColor = bg),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (report.success) Icons.Default.CheckCircle else Icons.Default.Error,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (report.success) "Import Completed (${report.fileName})" else "Import Failed",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    color = fg,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onDismiss) {
                    Text("Close", color = fg, fontSize = 12.sp)
                }
            }
            if (report.success) {
                Text(
                    text = "Added to Item List: ${report.insertedCount}  •  Updated: ${report.updatedCount}  •  Skipped: ${report.skippedCount}  •  Invalid: ${report.failedCount}",
                    fontSize = 12.sp,
                    color = fg,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onOpenItemList,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                    contentPadding = ResponsiveButtonContentPadding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("report_go_to_item_list_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Go to Item List -> Add to Inventory", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else {
                Text(
                    text = report.errorMessage.ifBlank { "Transaction rolled back safely." },
                    fontSize = 12.sp,
                    color = fg
                )
            }
        }
    }
}

internal fun launchUniversalFilePicker(
    context: Context,
    launchOpenDocument: () -> Unit,
    launchGetContent: () -> Unit,
    launchChooser: (Intent) -> Unit
): Boolean {
    try {
        launchOpenDocument()
        return true
    } catch (_: Throwable) {
        // Fallback to Layer 2: GetContent
    }
    try {
        launchGetContent()
        return true
    } catch (_: Throwable) {
        // Fallback to Layer 3: Explicit Intent.createChooser
    }
    try {
        val getContentIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "*/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        launchChooser(Intent.createChooser(getContentIntent, "Select File"))
        return true
    } catch (err: Throwable) {
        runCatching {
            Toast.makeText(
                context,
                "Unable to open file picker (${err.javaClass.simpleName})",
                Toast.LENGTH_SHORT
            ).show()
        }
        return false
    }
}

internal fun saveTemplateToMediaStoreDownloads(
    context: Context,
    fileName: String,
    bytes: ByteArray
): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    return try {
        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(
                MediaStore.Downloads.MIME_TYPE,
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            )
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
            ?: return false
        try {
            val stream = resolver.openOutputStream(uri)
            if (stream == null) {
                runCatching { resolver.delete(uri, null, null) }
                return false
            }
            stream.use { out ->
                out.write(bytes)
                out.flush()
            }
            val publishValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(uri, publishValues, null, null)
            true
        } catch (_: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            false
        }
    } catch (_: Throwable) {
        false
    }
}

private fun shareTemplateViaFileProviderFallback(context: Context, bytes: ByteArray) {
    try {
        val dir = File(context.cacheDir, "templates").apply { mkdirs() }
        val outFile = File(dir, "MyPay_Bulk_Item_Import_Template.xlsx")
        outFile.writeBytes(bytes)
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, "MyPay Bulk Item Import Template")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.safeStartActivity(
            intent = shareIntent,
            fallbackChooserTitle = "Save or Share Sample Excel Template",
            onUnavailable = {
                Toast.makeText(
                    context,
                    "Template saved to app cache: ${outFile.name}",
                    Toast.LENGTH_LONG
                ).show()
            }
        )
    } catch (err: Throwable) {
        Toast.makeText(
            context,
            "Unable to save or share Excel template (${err.javaClass.simpleName})",
            Toast.LENGTH_SHORT
        ).show()
    }
}

private fun resolveDisplayFileName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
}

private fun trimNum(value: Double): String {
    return if (value == value.toLong().toDouble()) value.toLong().toString()
    else String.format(Locale.ENGLISH, "%.2f", value)
}
