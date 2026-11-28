package com.MyPay.pos.ui.components

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.MyPay.pos.data.sync.SyncState
import com.MyPay.pos.ui.localization.EnglishFormatters
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentBlueDark
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AccentGreenSell
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BorderMedium
import com.MyPay.pos.ui.theme.BrandTealContainer
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealLight
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors
import com.MyPay.pos.ui.viewmodel.PosViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GoogleDriveBackupDialog(
    isOpen: Boolean,
    viewModel: PosViewModel,
    onDismiss: () -> Unit
) {
    if (!isOpen) return
    val context = LocalContext.current
    val strings = LocalAppStrings.current

    val products by viewModel.allProducts.collectAsState()
    val transactions by viewModel.allTransactions.collectAsState()
    val totalSales by viewModel.totalSales.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val profile = uiState.merchantProfile
    val syncState by viewModel.syncState.collectAsState()

    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isSuccess by remember { mutableStateOf(false) }

    // State to toggle editing of the registered email for Google Drive backup
    var isEditingEmail by remember { mutableStateOf(false) }
    var editableEmail by remember(profile.email) { mutableStateOf(profile.email) }

    val createDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.performGoogleDriveBackup(uri) { success, msg ->
                isSuccess = success
                statusMessage = msg
            }
        }
    }

    val safeEmailPrefix = profile.email.substringBefore("@").ifBlank { "store" }
    val cleanEmailUser = safeEmailPrefix.replace(Regex("[^a-zA-Z0-9]"), "_").ifBlank { "store" }
    val defaultFileName = "mypay_pos_${cleanEmailUser}_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.ENGLISH).format(Date()).toEnglishDigits()}.json"

    SafeModalCardDialog(
        onDismissRequest = onDismiss,
        maxWidth = 560.dp
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("google_drive_backup_dialog")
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
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(BrandTealPrimary.copy(alpha = 0.15f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudUpload,
                                contentDescription = null,
                                tint = BrandTealPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.driveBackupTitle,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp,
                                color = BrandTealDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = strings.settingsCloudSection,
                                fontSize = 11.sp,
                                color = TextSecondary,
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

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {

                // Registered Google Drive Account Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF0FDF4),
                    border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                    modifier = Modifier.fillMaxWidth().testTag("registered_drive_email_card")
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Email,
                                    contentDescription = null,
                                    tint = AccentGreenDark,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.authEmailLabel.replace("*", "").trim(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AccentGreenDark
                                )
                            }

                            if (!profile.isRegistered) {
                                IconButton(
                                    onClick = { isEditingEmail = !isEditingEmail },
                                    modifier = Modifier.size(28.dp).testTag("edit_drive_email_button")
                                ) {
                                    Icon(
                                        imageVector = if (isEditingEmail) Icons.Default.Close else Icons.Default.Edit,
                                        contentDescription = strings.edit,
                                        tint = BrandTealPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = "🔒",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }

                        if (isEditingEmail && !profile.isRegistered) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = editableEmail,
                                    onValueChange = { editableEmail = it.trim() },
                                    label = { Text(strings.authEmailLabel.replace("*", "").trim(), fontSize = 11.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    singleLine = true,
                                    colors = appOutlinedTextFieldColors(),
                                    modifier = Modifier.weight(1f).testTag("input_drive_email")
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Button(
                                    onClick = {
                                        viewModel.updateRegisteredEmail(editableEmail)
                                        isEditingEmail = false
                                    },
                                    colors = appFilledButtonColors(BrandTealPrimary),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("save_drive_email_button")
                                ) {
                                    Icon(imageVector = Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text(strings.save, fontSize = 11.sp)
                                }
                            }
                        } else {
                            Text(
                                text = profile.email,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F172A),
                                modifier = Modifier.padding(top = 2.dp).testTag("display_drive_email")
                            )
                            Text(
                                text = "✓ ${strings.authEmailHelper}",
                                fontSize = 10.sp,
                                color = Color(0xFF15803D),
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }

                // Summary Stats
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = strings.invTotalItems, fontSize = 11.sp, color = TextSecondary)
                            Text(text = EnglishFormatters.format("%d", products.size), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = strings.ledgerEntriesCountSuffix, fontSize = 11.sp, color = TextSecondary)
                            Text(text = EnglishFormatters.format("%d", transactions.size), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = strings.dashSelectedSales, fontSize = 11.sp, color = TextSecondary)
                            Text(text = EnglishFormatters.intAmount(totalSales ?: 0.0), fontSize = 11.sp, fontWeight = FontWeight.Black, color = AccentGreenDark)
                        }
                    }
                }

                // Cloud Sync Status Info
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(BrandTealLight)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudSync,
                        contentDescription = null,
                        tint = BrandTealDark,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${strings.dashSyncNow} • ${strings.activeBadge}",
                        fontSize = 11.sp,
                        color = BrandTealDark,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (statusMessage != null) {
                    Text(
                        text = (statusMessage ?: "").toEnglishDigits(),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSuccess) AccentGreenDark else AlertRedDark
                    )
                }

                } // End Scrollable Body

                // Pinned Bottom Action Buttons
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
                        Button(
                            onClick = {
                                try {
                                    createDocLauncher.launch(defaultFileName)
                                } catch (_: Throwable) {
                                    Toast.makeText(
                                        context,
                                        "Unable to open document saver on this device",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            colors = appFilledButtonColors(BrandTealPrimary),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("save_to_google_drive_button")
                        ) {
                            Icon(imageVector = Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${strings.driveBackupBtn} ($safeEmailPrefix)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { viewModel.shareGoogleDriveBackup() },
                            colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                            border = BorderStroke(1.dp, BrandTealPrimary),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .testTag("share_backup_drive_button")
                        ) {
                            Icon(imageVector = Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${strings.driveShareBtn} (${profile.email})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = onDismiss,
                            colors = appOutlinedButtonColors(TextPrimary, Color.White),
                            border = BorderStroke(1.dp, BorderMedium),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                        ) {
                            Text(text = strings.close, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GoogleDriveRestoreDialog(
    isOpen: Boolean,
    viewModel: PosViewModel,
    onDismiss: () -> Unit
) {
    if (!isOpen) return
    val context = LocalContext.current
    val strings = LocalAppStrings.current

    val uiState by viewModel.uiState.collectAsState()
    val profile = uiState.merchantProfile

    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isSuccess by remember { mutableStateOf(false) }

    val handleBackupUri: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            viewModel.performGoogleDriveRestore(uri) { success, msg ->
                isSuccess = success
                statusMessage = msg
            }
        }
    }

    // Layer 1: SAF OpenDocument
    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = handleBackupUri
    )

    // Layer 2: GetContent fallback
    val getContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = handleBackupUri
    )

    // Layer 3: Explicit Intent.createChooser fallback
    val chooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            handleBackupUri(result.data?.data)
        }
    }

    SafeModalCardDialog(
        onDismissRequest = onDismiss,
        maxWidth = 560.dp
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("google_drive_restore_dialog")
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
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(AccentBlueDark.copy(alpha = 0.15f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDownload,
                                contentDescription = null,
                                tint = AccentBlueDark,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.driveRestoreTitle,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = ".json",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                    }
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {

                // Account info
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF0FDF4),
                    border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Email,
                            contentDescription = null,
                            tint = AccentGreenDark,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = profile.email,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = AccentGreenDark
                            )
                            Text(
                                text = strings.driveRestoreBtn,
                                fontSize = 10.sp,
                                color = TextSecondary
                            )
                        }
                    }
                }

                if (statusMessage != null) {
                    Text(
                        text = (statusMessage ?: "").toEnglishDigits(),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSuccess) AccentGreenDark else AlertRedDark
                    )
                }

                } // End Scrollable Body

                // Pinned Bottom Restore Actions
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
                        Button(
                            onClick = {
                                com.MyPay.pos.ui.screens.launchUniversalFilePicker(
                                    context = context,
                                    launchOpenDocument = { openDocLauncher.launch(arrayOf("application/json", "*/*")) },
                                    launchGetContent = { getContentLauncher.launch("*/*") },
                                    launchChooser = { intent -> chooserLauncher.launch(intent) }
                                )
                            },
                            colors = appFilledButtonColors(AccentBlueDark),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("select_drive_backup_file_button")
                        ) {
                            Icon(imageVector = Icons.Default.Storage, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.driveRestoreBtn,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = onDismiss,
                            colors = appOutlinedButtonColors(TextPrimary, Color.White),
                            border = BorderStroke(1.dp, BorderMedium),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                        ) {
                            Text(text = strings.cancel, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
