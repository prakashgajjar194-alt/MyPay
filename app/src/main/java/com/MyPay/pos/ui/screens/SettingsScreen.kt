package com.MyPay.pos.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.MyPay.pos.totp.TotpSecurityEntryCard
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.MyPay.pos.data.model.ShopCategoryCatalog
import com.MyPay.pos.data.sync.SyncState
import com.MyPay.pos.security.BiometricAuthHelper
import com.MyPay.pos.security.PlatformAdminRole
import com.MyPay.pos.security.RbacPolicy
import com.MyPay.pos.security.findFragmentActivity
import com.MyPay.pos.ui.components.AppPermissionsCard
import com.MyPay.pos.ui.components.DeleteAccountConfirmationDialog
import com.MyPay.pos.ui.components.GoogleDriveBackupDialog
import com.MyPay.pos.ui.components.GoogleDriveRestoreDialog
import com.MyPay.pos.ui.components.INDIAN_22_LANGUAGES
import com.MyPay.pos.ui.components.LoginMpinDialog
import com.MyPay.pos.ui.components.PrivacyPolicySummaryDialog
import com.MyPay.pos.ui.components.ResponsiveButtonContentPadding
import com.MyPay.pos.ui.components.ResponsiveDialogContainer
import com.MyPay.pos.ui.components.ResponsiveDialogProperties
import com.MyPay.pos.ui.components.StaffManagementDialog
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentBlueBuy
import com.MyPay.pos.ui.theme.AccentBlueDark
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AccentGreenSell
import com.MyPay.pos.ui.theme.AlertRed
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.util.LegalLinksConfig
import com.MyPay.pos.ui.theme.BorderMedium
import com.MyPay.pos.ui.theme.BrandTealContainer
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealLight
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appDropdownMenuItemColors
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appLockedTextFieldColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors
import com.MyPay.pos.ui.viewmodel.PosUiState
import com.MyPay.pos.ui.viewmodel.PosViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: PosViewModel,
    uiState: PosUiState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val currentProfile = uiState.merchantProfile
    val isIdentityLocked = currentProfile.isRegistered
    val canManageSettings = uiState.hasPermission(RbacPolicy.PERM_SETTINGS_MANAGE)
    val customers by viewModel.allCustomers.collectAsState()
    val suppliers by viewModel.allSuppliers.collectAsState()

    var storeName by remember(currentProfile.storeName) { mutableStateOf(currentProfile.storeName) }
    var ownerName by remember(currentProfile.ownerName) { mutableStateOf(currentProfile.ownerName) }
    var mobileNumber by remember(currentProfile.mobileNumber) { mutableStateOf(currentProfile.mobileNumber) }
    var email by remember(currentProfile.email) { mutableStateOf(currentProfile.email) }
    var shopAddress by remember(currentProfile.shopAddress) { mutableStateOf(currentProfile.shopAddress) }
    var gstNumber by remember(currentProfile.gstNumber) { mutableStateOf(currentProfile.gstNumber) }
    var upiVpa by remember(currentProfile.upiVpa) { mutableStateOf(currentProfile.upiVpa) }
    var category by remember(currentProfile.category) { mutableStateOf(currentProfile.category) }
    var soundboxEnabled by remember(currentProfile.soundboxEnabled) { mutableStateOf(currentProfile.soundboxEnabled) }
    var soundboxLanguage by remember(currentProfile.soundboxLanguage) { mutableStateOf(currentProfile.soundboxLanguage) }

    var isUpiSecurityDialogOpen by remember { mutableStateOf(false) }
    var isChangePinDialogOpen by remember { mutableStateOf(false) }
    var isPrivacySummaryDialogOpen by remember { mutableStateOf(false) }
    var isDeleteAccountDialogOpen by remember { mutableStateOf(false) }

    var categoryDropdownExpanded by remember { mutableStateOf(false) }
    var showInlineCustomCategoryInput by remember { mutableStateOf(false) }
    var inlineCustomCategoryInput by remember { mutableStateOf("") }
    val shopTypeOptions = remember(currentProfile.category, category, uiState.shopCategories) {
        val globalNames = ShopCategoryCatalog.mergedShopTypeNames(uiState.shopCategories)
        val extras = listOf(currentProfile.category.trim(), category.trim())
            .filter { candidate ->
                candidate.isNotBlank() &&
                    globalNames.none { it.equals(candidate, ignoreCase = true) }
            }
        (globalNames + extras).distinct()
    }

    val blackTextFieldColors = appOutlinedTextFieldColors()
    val lockedTextFieldColors = appLockedTextFieldColors()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(BrandTealPrimary.copy(alpha = 0.12f))
            ) {
                Icon(imageVector = Icons.Default.Storefront, contentDescription = null, tint = BrandTealPrimary, modifier = Modifier.size(24.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(text = strings.settingsTitle, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = BrandTealDark)
                Text(text = strings.settingsSoundboxLangSection, fontSize = 11.sp, color = TextSecondary)
            }
        }

        // SESSION, ROLE & WORKSPACE DIRECTORY CARD
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.8.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_session_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.settingsSessionSection,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = BrandTealDark
                        )
                        Text(
                            text = uiState.authSession?.email?.ifBlank { currentProfile.email } ?: currentProfile.email,
                            fontSize = 11.sp,
                            color = Color(0xFF475569),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = BrandTealPrimary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = uiState.activeRole.name,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = BrandTealDark,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.setCustomersSuppliersOpen(true) },
                        colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                        border = BorderStroke(1.dp, BrandTealPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("settings_customers_suppliers_button")
                    ) {
                        Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.settingsCustomersSuppliersBtn,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = { viewModel.setStaffManagementOpen(true) },
                        enabled = uiState.hasPermission(RbacPolicy.PERM_STAFF_MANAGE),
                        colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                        border = BorderStroke(1.dp, BorderMedium),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("settings_staff_button")
                    ) {
                        Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.settingsStaffBtn,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.memberships.size > 1) {
                        OutlinedButton(
                            onClick = { viewModel.openBusinessSelector() },
                            colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                            border = BorderStroke(1.dp, BrandTealPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .testTag("settings_switch_business_button")
                        ) {
                            Icon(Icons.Default.Business, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = strings.settingsSwitchBusinessBtn,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Button(
                        onClick = { viewModel.openLogoutDialog() },
                        colors = appFilledButtonColors(Color(0xFFDC2626)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("settings_logout_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.settingsLogoutBtn,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // QUICK LOGIN MPIN & FINGERPRINT LOCK CONTROLS
                val biometricAvailable = remember(context) { BiometricAuthHelper.canUseBiometric(context) }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF0FDFA),
                    border = BorderStroke(1.dp, Color(0xFF99F6E4)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_quick_lock_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Fingerprint, contentDescription = null, tint = BrandTealDark, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.settingsQuickLockSection,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandTealDark
                                )
                            }
                            if (uiState.quickUnlockState.isMpinConfigured) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFDCFCE7)
                                ) {
                                    Text(
                                        text = "MPIN",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black,
                                        color = AccentGreenDark,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { viewModel.setChangeLoginMpinDialogOpen(true) },
                            colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                            border = BorderStroke(1.dp, BrandTealPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("open_login_mpin_dialog_button")
                        ) {
                            Icon(Icons.Default.Pin, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.settingsSetMpinBtn,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.settingsFingerprintSwitch,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF0F172A)
                                )
                                if (!biometricAvailable) {
                                    Text(
                                        text = strings.settingsFingerprintUnavailable,
                                        fontSize = 10.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                            }
                            Switch(
                                checked = uiState.quickUnlockState.isBiometricEnabled,
                                onCheckedChange = { wantEnabled ->
                                    if (!wantEnabled) {
                                        viewModel.setBiometricLoginEnabled(false)
                                    } else {
                                        val activity = context.findFragmentActivity()
                                        if (!biometricAvailable || activity == null) {
                                            Toast.makeText(context, strings.settingsFingerprintUnavailable, Toast.LENGTH_SHORT).show()
                                        } else {
                                            BiometricAuthHelper.authenticate(
                                                activity = activity,
                                                title = strings.settingsFingerprintSwitch,
                                                subtitle = strings.appName,
                                                negativeButtonText = strings.cancel,
                                                onSuccess = {
                                                    val (_, msg) = viewModel.setBiometricLoginEnabled(true)
                                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                },
                                                onError = { err ->
                                                    Toast.makeText(context, err.ifBlank { strings.msgBiometricFailed }, Toast.LENGTH_SHORT).show()
                                                }
                                            )
                                        }
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = BrandTealPrimary
                                ),
                                modifier = Modifier.testTag("biometric_login_switch")
                            )
                        }
                    }
                }

                if (uiState.platformAdminStatus.isPlatformAdmin) {
                    Button(
                        onClick = {
                            if (!viewModel.openAdminConsoleIfVerified()) {
                                viewModel.setAdminPinDialogOpen(true)
                            }
                        },
                        colors = appFilledButtonColors(BrandTealContainer),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .testTag("settings_open_admin_button")
                    ) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.settingsOpenAdminBtn,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // STORE DETAILS CARD
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.8.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = strings.settingsStoreSection, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = BrandTealDark)
                    if (isIdentityLocked) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFFEF3C7)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFF92400E), modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(text = strings.activeBadge, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E))
                            }
                        }
                    }
                }

                if (isIdentityLocked) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF8FAFC),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth().testTag("identity_locked_banner")
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "🔒 ${strings.settingsIdentityLockedBanner}",
                                fontSize = 11.sp,
                                color = Color(0xFF475569)
                            )
                            Text(
                                text = "✏️ ${strings.settingsOptionalEditableHint}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = BrandTealDark
                            )
                        }
                    }
                }

                if (!isIdentityLocked) {
                    OutlinedTextField(
                        value = storeName,
                        onValueChange = { storeName = it },
                        label = { Text(strings.authStoreNameLabel) },
                        colors = blackTextFieldColors,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_store_name_input")
                    )
                }

                OutlinedTextField(
                    value = ownerName,
                    onValueChange = { if (!isIdentityLocked) ownerName = it },
                    readOnly = isIdentityLocked,
                    label = { Text(strings.authOwnerNameLabel) },
                    trailingIcon = if (isIdentityLocked) {
                        { Icon(Icons.Default.Lock, contentDescription = "Locked", tint = Color(0xFF64748B), modifier = Modifier.size(16.dp)) }
                    } else null,
                    colors = if (isIdentityLocked) lockedTextFieldColors else blackTextFieldColors,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_owner_name_input")
                )

                OutlinedTextField(
                    value = mobileNumber,
                    onValueChange = { if (!isIdentityLocked) mobileNumber = it.toEnglishDigits() },
                    readOnly = isIdentityLocked,
                    label = { Text(strings.authMobileLabel) },
                    trailingIcon = if (isIdentityLocked) {
                        { Icon(Icons.Default.Lock, contentDescription = "Locked", tint = Color(0xFF64748B), modifier = Modifier.size(16.dp)) }
                    } else null,
                    colors = if (isIdentityLocked) lockedTextFieldColors else blackTextFieldColors,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_mobile_number_input")
                )

                OutlinedTextField(
                    value = email,
                    onValueChange = { if (!isIdentityLocked) email = it.trim() },
                    readOnly = isIdentityLocked,
                    label = { Text(strings.authEmailLabel) },
                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = BrandTealPrimary) },
                    trailingIcon = if (isIdentityLocked) {
                        { Icon(Icons.Default.Lock, contentDescription = "Locked", tint = Color(0xFF64748B), modifier = Modifier.size(16.dp)) }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    colors = if (isIdentityLocked) lockedTextFieldColors else blackTextFieldColors,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_email_input")
                )

                // Shop Address (Always Editable Optional Field)
                OutlinedTextField(
                    value = shopAddress,
                    onValueChange = { shopAddress = it.toEnglishDigits() },
                    label = { Text(strings.authAddressOptionalLabel) },
                    placeholder = { Text(strings.authAddressHint, fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = BrandTealPrimary) },
                    colors = blackTextFieldColors,
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_address_input")
                )

                // GST Number (Always Editable Optional Field)
                OutlinedTextField(
                    value = gstNumber,
                    onValueChange = { input ->
                        val clean = input.toEnglishDigits().uppercase(Locale.ENGLISH).filter { it.isLetterOrDigit() }
                        if (clean.length <= 15) gstNumber = clean
                    },
                    label = { Text(strings.authGstOptionalLabel) },
                    placeholder = { Text(strings.authGstHint, fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = BrandTealPrimary) },
                    colors = blackTextFieldColors,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_gst_input")
                )

                // UPI ID (Security Protected when Registered)
                OutlinedTextField(
                    value = upiVpa,
                    onValueChange = { if (!isIdentityLocked) upiVpa = it },
                    readOnly = isIdentityLocked,
                    label = { Text(strings.authUpiLabel) },
                    leadingIcon = { Icon(Icons.Default.QrCode, contentDescription = null, tint = BrandTealPrimary) },
                    trailingIcon = if (isIdentityLocked) {
                        { Icon(Icons.Default.VerifiedUser, contentDescription = "Security Protected", tint = AccentGreenDark, modifier = Modifier.size(18.dp)) }
                    } else null,
                    colors = if (isIdentityLocked) lockedTextFieldColors else blackTextFieldColors,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_upi_vpa_input")
                )

                // Security-Based UPI Update Card
                if (isIdentityLocked) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF0FDF4),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF86EFAC)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upi_security_control_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Security, contentDescription = null, tint = AccentGreenDark, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = strings.settingsUpiSecuritySection,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = AccentGreenDark
                                    )
                                }
                                if (uiState.lastUpiUpdatedAt > 0L) {
                                    val timeStr = SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH)
                                        .format(Date(uiState.lastUpiUpdatedAt))
                                        .toEnglishDigits()
                                    Text(text = timeStr, fontSize = 9.sp, color = Color(0xFF15803D))
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { isUpiSecurityDialogOpen = true },
                                    enabled = canManageSettings,
                                    colors = appFilledButtonColors(BrandTealDark),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = ResponsiveButtonContentPadding,
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .heightIn(min = 44.dp)
                                        .testTag("open_upi_security_dialog_button")
                                ) {
                                    Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = strings.settingsUpdateUpiBtn,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                OutlinedButton(
                                    onClick = { isChangePinDialogOpen = true },
                                    enabled = canManageSettings,
                                    colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                                    border = BorderStroke(1.dp, BorderMedium),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = ResponsiveButtonContentPadding,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .testTag("open_change_pin_dialog_button")
                                ) {
                                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = strings.settingsChangePinBtn,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Store Shop Type Dropdown (Strictly Shop Types — never Item Categories)
                ExposedDropdownMenuBox(
                    expanded = categoryDropdownExpanded,
                    onExpandedChange = { categoryDropdownExpanded = !categoryDropdownExpanded },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = strings.localizedShopCategory(category),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(strings.authCategoryLabel) },
                        colors = blackTextFieldColors,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryDropdownExpanded) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .testTag("settings_shop_type_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = categoryDropdownExpanded,
                        onDismissRequest = { categoryDropdownExpanded = false },
                        containerColor = Color.White
                    ) {
                        shopTypeOptions.forEach { shopTypeOption ->
                            DropdownMenuItem(
                                text = { Text(strings.localizedShopCategory(shopTypeOption), fontSize = 13.sp, color = TextPrimary) },
                                colors = appDropdownMenuItemColors(),
                                modifier = Modifier.testTag("settings_shop_type_option_$shopTypeOption"),
                                onClick = {
                                    category = shopTypeOption
                                    showInlineCustomCategoryInput = false
                                    categoryDropdownExpanded = false
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = strings.invAddCategoryBtn,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandTealDark
                                )
                            },
                            colors = appDropdownMenuItemColors(textColor = BrandTealDark),
                            onClick = {
                                showInlineCustomCategoryInput = true
                                categoryDropdownExpanded = false
                            }
                        )
                    }
                }

                if (showInlineCustomCategoryInput) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = inlineCustomCategoryInput,
                            onValueChange = { inlineCustomCategoryInput = it },
                            label = { Text(strings.invAddCategoryTitle) },
                            placeholder = { Text(strings.invAddCategoryHint) },
                            singleLine = true,
                            colors = blackTextFieldColors,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val cleanShopType = inlineCustomCategoryInput.trim()
                                if (cleanShopType.isNotBlank()) {
                                    category = cleanShopType
                                    inlineCustomCategoryInput = ""
                                    showInlineCustomCategoryInput = false
                                }
                            },
                            colors = appFilledButtonColors(BrandTealPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(strings.add, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
                // Category-wise Discount Settings Trigger
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF0FDF4),
                    border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.categoryDiscountTitle,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = AccentGreenDark
                            )
                            Text(
                                text = strings.categoryDiscountSub,
                                fontSize = 10.sp,
                                color = Color(0xFF475569),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { viewModel.setCategoryDiscountDialogOpen(true) },
                            colors = appFilledButtonColors(AccentGreenDark),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .testTag("settings_category_discount_button")
                        ) {
                            Icon(imageVector = Icons.Default.LocalOffer, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = strings.manageCategoryDiscounts,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // SOUNDBOX HARDWARE & 22-LANGUAGE SETTINGS CARD
        val currentLangInfo = remember(currentProfile.activeLanguage) {
            INDIAN_22_LANGUAGES.firstOrNull {
                it.code.equals(currentProfile.activeLanguage, ignoreCase = true) ||
                    it.nativeName.equals(currentProfile.activeLanguage, ignoreCase = true) ||
                    it.englishName.equals(currentProfile.activeLanguage, ignoreCase = true)
            }
        }
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.8.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(text = strings.settingsSoundboxLangSection, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = BrandTealDark)

                // Hardware Switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.settingsSoundboxSwitch,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = strings.soundboxVoicePreviewNote,
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = soundboxEnabled,
                        onCheckedChange = { soundboxEnabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AccentGreenSell
                        ),
                        modifier = Modifier.testTag("soundbox_hardware_switch")
                    )
                }

                // 22 Indian Languages Selector Button Row
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF0FDF4),
                    border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.settingsSelectedLangLabel,
                                fontSize = 10.sp,
                                color = Color(0xFF64748B)
                            )
                            Text(
                                text = "${currentLangInfo?.nativeName ?: currentProfile.activeLanguage} (${currentLangInfo?.englishName ?: strings.code.uppercase()})",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = BrandTealDark
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { viewModel.setLanguageModalOpen(true) },
                            colors = appFilledButtonColors(BrandTealPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .testTag("settings_change_language_button")
                        ) {
                            Text(
                                text = strings.settingsChangeLangBtn,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Quick Voice Language Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("ગુજરાતી", "हिन्दी", "English").forEach { lang ->
                        val isSelected = soundboxLanguage.equals(lang, ignoreCase = true) ||
                            currentProfile.activeLanguage.equals(lang, ignoreCase = true)
                        Button(
                            onClick = {
                                soundboxLanguage = lang
                                viewModel.selectLanguage(lang)
                            },
                            colors = appFilledButtonColors(
                                containerColor = if (isSelected) BrandTealPrimary else Color(0xFFF1F5F9),
                                contentColor = if (isSelected) Color.White else TextPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                        ) {
                            Text(
                                text = lang,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        // GOOGLE DRIVE & SUPABASE CLOUD CARD
        val syncState by viewModel.syncState.collectAsState()
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.8.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(BrandTealPrimary.copy(alpha = 0.12f))
                    ) {
                        Icon(imageVector = Icons.Default.CloudSync, contentDescription = null, tint = BrandTealPrimary)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(text = strings.settingsCloudSection, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                        Text(
                            text = when (strings.code) {
                                "gu" -> "ઓટો સિંક અને ક્લાઉડ ડેટા બેકઅપ / રીસ્ટોર"
                                "hi" -> "ऑटो सिंक और क्लाउड डेटा बैकअप / रिस्टोर"
                                else -> "Auto Sync & Cloud Data Backup / Restore"
                            },
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                }

                // Cloud Status
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF8FAFC))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDone,
                            contentDescription = null,
                            tint = AccentGreenDark,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when (syncState) {
                                is SyncState.SYNCING -> when (strings.code) {
                                    "gu" -> "સિંક થઈ રહ્યું છે..."
                                    "hi" -> "सिंक हो रहा है..."
                                    else -> "Syncing..."
                                }
                                is SyncState.SYNCED -> when (strings.code) {
                                    "gu" -> "Supabase ક્લાઉડ લાઈવ"
                                    "hi" -> "Supabase क्लाउड लाइव"
                                    else -> "Supabase Cloud Live"
                                }
                                else -> when (strings.code) {
                                    "gu" -> "ઓફલાઇન મોડ (સુરક્ષિત લોકલ)"
                                    "hi" -> "ऑफलाइन मोड (सुरक्षित लोकल)"
                                    else -> "Offline Mode (Local Safe)"
                                }
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = BrandTealDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    OutlinedButton(
                        onClick = { viewModel.syncSupabaseNow() },
                        colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                        border = BorderStroke(1.dp, BrandTealPrimary),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Text(text = strings.dashSyncNow, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                // Registered Drive Email display
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF0FDF4),
                    border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                    modifier = Modifier.fillMaxWidth().testTag("settings_registered_drive_card")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(imageVector = Icons.Default.Email, contentDescription = null, tint = AccentGreenDark, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = strings.authEmailLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AccentGreenDark)
                            Text(text = email, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(text = strings.authEmailHelper, fontSize = 10.sp, color = TextSecondary)
                        }
                    }
                }

                // Backup and Restore Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.setDriveBackupModalOpen(true) },
                        colors = appFilledButtonColors(BrandTealPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                            .testTag("settings_drive_backup_button")
                    ) {
                        Icon(imageVector = Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = strings.dashDriveBackup, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    OutlinedButton(
                        onClick = { viewModel.setDriveRestoreModalOpen(true) },
                        colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                        border = BorderStroke(1.dp, BrandTealPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                            .testTag("settings_drive_restore_button")
                    ) {
                        Icon(imageVector = Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = strings.dashDriveRestore, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // STANDALONE TOTP 2FA SECURITY MODULE CARD
        TotpSecurityEntryCard(
            accessToken = uiState.authSession?.accessToken.orEmpty(),
            userKey = uiState.authSession?.authUid.orEmpty().ifBlank { uiState.activeMerchantScopeKey },
            accountLabel = uiState.authSession?.email.orEmpty()
                .ifBlank { currentProfile.email }
                .ifBlank { "MyPay Account" },
            controller = viewModel.totpController,
            onSessionElevated = { result ->
                viewModel.applyElevatedAal2Session(result)
            }
        )

        // APP PERMISSIONS & BLUETOOTH THERMAL PRINTER CARD
        AppPermissionsCard()

        // SAVE BUTTON
        Button(
            onClick = {
                val cleanGst = gstNumber.trim().toEnglishDigits().uppercase(Locale.ENGLISH)
                if (cleanGst.isNotEmpty() && (cleanGst.length != 15 || !cleanGst.all { it.isLetterOrDigit() })) {
                    Toast.makeText(context, strings.authErrGst, Toast.LENGTH_SHORT).show()
                    return@Button
                }
                viewModel.saveMerchantProfile(
                    storeName = storeName,
                    ownerName = ownerName,
                    mobileNumber = mobileNumber,
                    email = email,
                    upiVpa = upiVpa,
                    category = category,
                    soundboxEnabled = soundboxEnabled,
                    soundboxLanguage = soundboxLanguage,
                    shopAddress = shopAddress.trim(),
                    gstNumber = cleanGst
                )
            },
            enabled = canManageSettings,
            colors = appFilledButtonColors(BrandTealPrimary),
            shape = RoundedCornerShape(12.dp),
            contentPadding = ResponsiveButtonContentPadding,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("save_merchant_settings_button")
        ) {
            Icon(imageVector = Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = strings.settingsSaveProfileBtn,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // PRIVACY, LEGAL & ACCOUNT SECTION (Google Play Store Compliance)
        val isSuperAdminAccount = uiState.platformAdminStatus.role == PlatformAdminRole.SUPER_ADMIN ||
            uiState.isAdminLoggedIn
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.5.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_privacy_legal_section")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(BrandTealPrimary.copy(alpha = 0.12f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Policy,
                            contentDescription = null,
                            tint = BrandTealPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.settingsPrivacyLegalSection,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = strings.settingsPrivacyLegalSub,
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                }

                // Privacy Policy Actions: External Browser + Offline In-App Summary Viewer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            LegalLinksConfig.openExternalHttpsUrl(
                                context = context,
                                url = LegalLinksConfig.PRIVACY_POLICY_URL
                            )
                        },
                        colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                        border = BorderStroke(1.2.dp, BrandTealPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_privacy_policy_browser_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = strings.privacyPolicyTitle,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = { isPrivacySummaryDialogOpen = true },
                        colors = appFilledButtonColors(BrandTealDark),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_privacy_policy_summary_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Policy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = strings.privacyPolicyViewInAppBtn,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Permanent Account Deletion Card (Google Play Account Deletion Policy)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, Color(0xFFFECACA)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.DeleteForever,
                                contentDescription = null,
                                tint = AlertRedDark,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.deleteAccountCardTitle,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    color = AlertRedDark
                                )
                                Text(
                                    text = if (isSuperAdminAccount) {
                                        strings.deleteAccountSuperAdminBlockedErr
                                    } else {
                                        strings.deleteAccountCardSub
                                    },
                                    fontSize = 11.sp,
                                    color = Color(0xFF7F1D1D)
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                viewModel.clearDeleteAccountError()
                                isDeleteAccountDialogOpen = true
                            },
                            enabled = !isSuperAdminAccount && !uiState.isDeletingAccount,
                            colors = appOutlinedButtonColors(
                                contentColor = AlertRedDark,
                                containerColor = Color.White
                            ),
                            border = BorderStroke(1.2.dp, AlertRed.copy(alpha = 0.8f)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_delete_account_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteForever,
                                contentDescription = null,
                                tint = AlertRedDark,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.deleteAccountCardTitle,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = AlertRedDark,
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

    if (isUpiSecurityDialogOpen) {
        UpiSecurityUpdateDialog(
            currentProfile = currentProfile,
            hasCustomPin = uiState.hasCustomSecurityPin,
            textFieldColors = blackTextFieldColors,
            onDismiss = { isUpiSecurityDialogOpen = false },
            onSubmit = { newUpi, confirmUpi, pin, last4 ->
                val result = viewModel.updateUpiWithSecurity(
                    newUpiVpa = newUpi,
                    confirmUpiVpa = confirmUpi,
                    securityPinInput = pin,
                    mobileLast4Input = last4
                )
                if (result.first) {
                    upiVpa = newUpi.trim()
                    isUpiSecurityDialogOpen = false
                }
                result
            }
        )
    }

    if (isChangePinDialogOpen) {
        ChangeSecurityPinDialog(
            hasCustomPin = uiState.hasCustomSecurityPin,
            textFieldColors = blackTextFieldColors,
            onDismiss = { isChangePinDialogOpen = false },
            onSubmit = { oldPin, newPin, confirmPin ->
                val result = viewModel.updateMerchantSecurityPin(oldPin, newPin, confirmPin)
                if (result.first) {
                    isChangePinDialogOpen = false
                }
                result
            }
        )
    }

    if (uiState.isStaffManagementOpen) {
        StaffManagementDialog(
            staffMembers = uiState.staffMembers,
            canManageStaff = uiState.hasPermission(RbacPolicy.PERM_STAFF_MANAGE),
            onInviteStaff = { targetEmail, displayName, role, perms ->
                viewModel.inviteOrUpdateStaff(targetEmail, displayName, role, perms)
            },
            onDeactivateStaff = { viewModel.deactivateStaff(it) },
            onDismiss = { viewModel.setStaffManagementOpen(false) }
        )
    }

    if (uiState.isChangeLoginMpinDialogOpen) {
        val biometricAvailable = remember(context) { BiometricAuthHelper.canUseBiometric(context) }
        LoginMpinDialog(
            isFirstTimeSetup = false,
            biometricAvailable = biometricAvailable,
            initialBiometricEnabled = uiState.quickUnlockState.isBiometricEnabled,
            onDismiss = { viewModel.setChangeLoginMpinDialogOpen(false) },
            onSave = { pin, confirmPin, enableBiometric ->
                viewModel.enrollLoginMpin(pin, confirmPin, enableBiometric)
            }
        )
    }

    if (isPrivacySummaryDialogOpen) {
        PrivacyPolicySummaryDialog(
            onDismiss = { isPrivacySummaryDialogOpen = false }
        )
    }

    if (isDeleteAccountDialogOpen) {
        val resolvedEmail = uiState.authSession?.email.orEmpty().ifBlank { currentProfile.email }
        DeleteAccountConfirmationDialog(
            accountEmail = resolvedEmail,
            activeRole = uiState.activeRole,
            isDeleting = uiState.isDeletingAccount,
            errorMessage = uiState.deleteAccountError,
            onClearError = { viewModel.clearDeleteAccountError() },
            onConfirmDelete = { enteredPassword ->
                viewModel.deleteCurrentUserAccount(enteredPassword) { ok, _ ->
                    if (ok) {
                        isDeleteAccountDialogOpen = false
                    }
                }
            },
            onDismiss = {
                viewModel.clearDeleteAccountError()
                isDeleteAccountDialogOpen = false
            }
        )
    }
}

@Composable
private fun UpiSecurityUpdateDialog(
    currentProfile: com.MyPay.pos.data.model.MerchantProfile,
    hasCustomPin: Boolean,
    textFieldColors: androidx.compose.material3.TextFieldColors,
    onDismiss: () -> Unit,
    onSubmit: (newUpi: String, confirmUpi: String, pin: String, last4: String) -> Pair<Boolean, String>
) {
    val strings = LocalAppStrings.current
    var newUpi by remember { mutableStateOf("") }
    var confirmUpi by remember { mutableStateOf("") }
    var mobileLast4 by remember { mutableStateOf("") }
    var securityPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val maskedMobile = remember(currentProfile.mobileNumber) {
        val digits = currentProfile.mobileNumber.toEnglishDigits().filter { it.isDigit() }
        if (digits.length >= 4) "******${digits.takeLast(4)}" else currentProfile.mobileNumber.toEnglishDigits()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = ResponsiveDialogProperties
    ) {
        ResponsiveDialogContainer(maxWidth = 540.dp) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("upi_security_update_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = BrandTealDark, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = strings.settingsUpdateUpiBtn,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                color = BrandTealDark
                            )
                            Text(
                                text = strings.settingsUpiSecuritySection,
                                fontSize = 10.sp,
                                color = TextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                    }
                }

                // Current locked info summary
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(text = "${strings.authOwnerNameLabel.replace("*", "").trim()}: ${currentProfile.ownerName} • $maskedMobile", fontSize = 11.sp, color = Color(0xFF475569))
                        Text(text = "UPI ID: ${currentProfile.upiVpa}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = BrandTealDark)
                    }
                }

                OutlinedTextField(
                    value = newUpi,
                    onValueChange = { newUpi = it.trim(); errorMsg = null },
                    label = {
                        Text(
                            when (strings.code) {
                                "gu" -> "1. નવું UPI ID / VPA"
                                "hi" -> "1. नया UPI ID / VPA"
                                else -> "1. New UPI ID / VPA"
                            }
                        )
                    },
                    placeholder = { Text("shop@okicici") },
                    leadingIcon = { Icon(Icons.Default.QrCode, contentDescription = null, tint = BrandTealPrimary) },
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("security_new_upi_input")
                )

                OutlinedTextField(
                    value = confirmUpi,
                    onValueChange = { confirmUpi = it.trim(); errorMsg = null },
                    label = {
                        Text(
                            when (strings.code) {
                                "gu" -> "2. નવું UPI ID ફરીથી લખો (Confirm)"
                                "hi" -> "2. नया UPI ID दोबारा लिखें (Confirm)"
                                else -> "2. Confirm New UPI ID"
                            }
                        )
                    },
                    placeholder = { Text("shop@okicici") },
                    leadingIcon = { Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = BrandTealPrimary) },
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("security_confirm_upi_input")
                )

                OutlinedTextField(
                    value = mobileLast4,
                    onValueChange = {
                        val cleaned = it.toEnglishDigits()
                        if (cleaned.length <= 4 && cleaned.all { c -> c.isDigit() }) mobileLast4 = cleaned
                        errorMsg = null
                    },
                    label = {
                        Text(
                            when (strings.code) {
                                "gu" -> "3. રજીસ્ટર્ડ મોબાઇલ ના છેલ્લા 4 અંક"
                                "hi" -> "3. रजिस्टर्ड मोबाइल के आखिरी 4 अंक"
                                else -> "3. Last 4 Digits of Registered Mobile"
                            }
                        )
                    },
                    placeholder = { Text("4 digits") },
                    leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = BrandTealPrimary) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("security_mobile_last4_input")
                )

                OutlinedTextField(
                    value = securityPin,
                    onValueChange = {
                        val cleaned = it.toEnglishDigits()
                        if (cleaned.length <= 4 && cleaned.all { c -> c.isDigit() }) securityPin = cleaned
                        errorMsg = null
                    },
                    label = {
                        Text(
                            when (strings.code) {
                                "gu" -> "4. 4-અંકનો વેપારી સુરક્ષા PIN"
                                "hi" -> "4. 4-अंकों का व्यापारी सुरक्षा PIN"
                                else -> "4. 4-Digit Merchant Security PIN"
                            }
                        )
                    },
                    placeholder = {
                        Text(
                            if (hasCustomPin) "4-digit PIN" else "Default PIN: 1234"
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = BrandTealPrimary) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("security_pin_verify_input")
                )

                if (!hasCustomPin) {
                    Text(
                        text = when (strings.code) {
                            "gu" -> "જો તમે કસ્ટમ PIN સેટ ન કર્યો હોય, તો ડિફોલ્ટ PIN '1234' નો ઉપયોગ કરો."
                            "hi" -> "यदि आपने कस्टम PIN सेट नहीं किया है, तो डिफ़ॉल्ट PIN '1234' का उपयोग करें।"
                            else -> "Default PIN is '1234' if you haven't set a custom PIN yet."
                        },
                        fontSize = 10.sp,
                        color = Color(0xFF64748B)
                    )
                }

                if (errorMsg != null) {
                    Text(
                        text = (errorMsg ?: "").toEnglishDigits(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = AlertRedDark,
                        modifier = Modifier.testTag("upi_security_error_text")
                    )
                }

                Button(
                    onClick = {
                        val (ok, msg) = onSubmit(newUpi, confirmUpi, securityPin, mobileLast4)
                        if (!ok) {
                            errorMsg = msg
                        }
                    },
                    colors = appFilledButtonColors(BrandTealDark),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = ResponsiveButtonContentPadding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("confirm_upi_security_update_button")
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = strings.confirm, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        }
    }
}

@Composable
private fun ChangeSecurityPinDialog(
    hasCustomPin: Boolean,
    textFieldColors: androidx.compose.material3.TextFieldColors,
    onDismiss: () -> Unit,
    onSubmit: (oldPin: String, newPin: String, confirmPin: String) -> Pair<Boolean, String>
) {
    val strings = LocalAppStrings.current
    var oldPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = ResponsiveDialogProperties
    ) {
        ResponsiveDialogContainer(maxWidth = 520.dp) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("change_security_pin_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.settingsChangePinBtn,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        color = BrandTealDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                    }
                }

                OutlinedTextField(
                    value = oldPin,
                    onValueChange = {
                        val cleaned = it.toEnglishDigits()
                        if (cleaned.length <= 4 && cleaned.all { c -> c.isDigit() }) oldPin = cleaned
                        errorMsg = null
                    },
                    label = {
                        Text(
                            if (hasCustomPin) {
                                when (strings.code) {
                                    "gu" -> "હાલનો 4-અંકનો PIN"
                                    "hi" -> "वर्तमान 4-अंकों का PIN"
                                    else -> "Current 4-Digit PIN"
                                }
                            } else {
                                when (strings.code) {
                                    "gu" -> "હાલનો PIN (ડિફોલ્ટ: 1234)"
                                    "hi" -> "वर्तमान PIN (डिफ़ॉल्ट: 1234)"
                                    else -> "Current PIN (Default: 1234)"
                                }
                            }
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("old_security_pin_input")
                )

                OutlinedTextField(
                    value = newPin,
                    onValueChange = {
                        val cleaned = it.toEnglishDigits()
                        if (cleaned.length <= 4 && cleaned.all { c -> c.isDigit() }) newPin = cleaned
                        errorMsg = null
                    },
                    label = {
                        Text(
                            when (strings.code) {
                                "gu" -> "નવો 4-અંકનો PIN"
                                "hi" -> "नया 4-अंकों का PIN"
                                else -> "New 4-Digit PIN"
                            }
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("new_security_pin_input")
                )

                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = {
                        val cleaned = it.toEnglishDigits()
                        if (cleaned.length <= 4 && cleaned.all { c -> c.isDigit() }) confirmPin = cleaned
                        errorMsg = null
                    },
                    label = {
                        Text(
                            when (strings.code) {
                                "gu" -> "નવો PIN ફરીથી લખો"
                                "hi" -> "नया PIN दोबारा लिखें"
                                else -> "Confirm New PIN"
                            }
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("confirm_new_security_pin_input")
                )

                if (errorMsg != null) {
                    Text(text = (errorMsg ?: "").toEnglishDigits(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AlertRedDark)
                }

                Button(
                    onClick = {
                        val (ok, msg) = onSubmit(oldPin, newPin, confirmPin)
                        if (!ok) errorMsg = msg
                    },
                    colors = appFilledButtonColors(BrandTealDark),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = ResponsiveButtonContentPadding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("save_security_pin_button")
                ) {
                    Text(text = strings.save, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        }
    }
}
