package com.MyPay.pos.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.MyPay.pos.R
import com.MyPay.pos.data.model.MerchantMembership
import com.MyPay.pos.data.model.MerchantProfile
import com.MyPay.pos.data.model.ShopCategoryCatalog
import com.MyPay.pos.data.model.ShopCategoryOption
import com.MyPay.pos.security.QuickUnlockState
import com.MyPay.pos.security.RegistrationFlowStatus
import com.MyPay.pos.ui.components.INDIAN_22_LANGUAGES
import com.MyPay.pos.ui.components.PrivacyPolicySummaryDialog
import com.MyPay.pos.ui.components.ResponsiveButtonContentPadding
import com.MyPay.pos.ui.components.ResponsiveDialogContainer
import com.MyPay.pos.ui.components.ResponsiveDialogProperties
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AccentGreenSell
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BorderMedium
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors
import com.MyPay.pos.util.LegalLinksConfig
import java.util.Locale

private const val CUSTOM_CATEGORY_SENTINEL = "__CUSTOM_CATEGORY__"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthRegistrationScreen(
    currentProfile: MerchantProfile,
    authLoading: Boolean = false,
    authError: String? = null,
    authInfoMessage: String? = null,
    registrationStatus: RegistrationFlowStatus = RegistrationFlowStatus.NONE,
    pendingVerificationEmail: String = "",
    memberships: List<MerchantMembership> = emptyList(),
    showBusinessSelector: Boolean = false,
    quickUnlockState: QuickUnlockState = QuickUnlockState(),
    globalShopCategories: List<ShopCategoryOption> = emptyList(),
    biometricAvailable: Boolean = false,
    onOpenLanguageModal: () -> Unit = {},
    onRegisterSuccess: (
        storeName: String,
        ownerName: String,
        mobileNumber: String,
        email: String,
        upiId: String,
        category: String,
        securityPin: String,
        shopAddress: String,
        gstNumber: String,
        password: String
    ) -> Unit,
    onLoginSuccess: (email: String, password: String) -> Unit,
    onResendVerification: () -> Unit = {},
    onCancelPendingRegistration: () -> Unit = {},
    onMpinLogin: (pin: String) -> Unit = {},
    onFingerprintLogin: () -> Unit = {},
    onSelectMembership: (MerchantMembership) -> Unit = {},
    onDismissBusinessSelector: () -> Unit = {},
    onOpenSuperAdminPortal: () -> Unit = {},
    isMerchantResetDialogOpen: Boolean = false,
    isMerchantResetSetPasswordOpen: Boolean = false,
    merchantResetRecoveryEmail: String = "",
    merchantResetInfoMessage: String? = null,
    merchantResetError: String? = null,
    onOpenMerchantResetDialog: () -> Unit = {},
    onDismissMerchantResetDialog: () -> Unit = {},
    onRequestMerchantPasswordReset: (email: String) -> Unit = {},
    onCompleteMerchantPasswordReset: (newPassword: String, confirmPassword: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current

    val activeLangLabel = INDIAN_22_LANGUAGES.firstOrNull {
        it.nativeName.equals(currentProfile.activeLanguage, ignoreCase = true) ||
            it.englishName.equals(currentProfile.activeLanguage, ignoreCase = true) ||
            it.code.equals(currentProfile.activeLanguage, ignoreCase = true)
    }?.nativeName ?: currentProfile.activeLanguage

    // Toggle: 0 -> Register New Store, 1 -> Merchant Login
    var activeTab by remember(quickUnlockState.hasAnyQuickUnlock) {
        mutableStateOf(if (quickUnlockState.hasAnyQuickUnlock) 1 else 0)
    }

    // Register Form States
    var storeName by remember { mutableStateOf(currentProfile.storeName) }
    var ownerName by remember { mutableStateOf(currentProfile.ownerName) }
    var mobileNumber by remember { mutableStateOf(currentProfile.mobileNumber) }
    var email by remember { mutableStateOf(currentProfile.email) }
    var regPassword by remember { mutableStateOf("") }
    var shopAddress by remember { mutableStateOf(currentProfile.shopAddress) }
    var gstNumber by remember { mutableStateOf(currentProfile.gstNumber) }
    var upiId by remember { mutableStateOf(currentProfile.upiVpa) }
    var securityPin by remember { mutableStateOf("") }

    // Category options (12 Standard Shop Types + Superadmin Global Shop Types + Custom Option)
    val standardCategories = remember(globalShopCategories) {
        ShopCategoryCatalog.mergedShopTypeNames(globalShopCategories) + CUSTOM_CATEGORY_SENTINEL
    }

    var selectedCategory by remember { mutableStateOf(standardCategories[0]) }
    var customCategoryText by remember { mutableStateOf("") }
    var registerError by remember { mutableStateOf<String?>(null) }

    // Login Form States (Supabase Auth Email + Password + Quick MPIN)
    var loginEmail by remember(pendingVerificationEmail, currentProfile.email, quickUnlockState.enrolledEmail) {
        mutableStateOf(
            currentProfile.email
                .ifBlank { pendingVerificationEmail }
                .ifBlank { quickUnlockState.enrolledEmail }
        )
    }
    var loginPassword by remember { mutableStateOf("") }
    var mpinInput by remember { mutableStateOf("") }
    var loginError by remember { mutableStateOf<String?>(null) }
    var isPrivacySummaryDialogOpen by remember { mutableStateOf(false) }

    val blackTextFieldColors = appOutlinedTextFieldColors()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        // TOP RIGHT LANGUAGE SELECTOR
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = BrandTealPrimary.copy(alpha = 0.12f),
                border = BorderStroke(1.2.dp, BrandTealPrimary),
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onOpenLanguageModal() }
                    .testTag("auth_language_selector")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = strings.langChipLabel,
                        tint = BrandTealDark,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "$activeLangLabel ▾",
                        color = BrandTealDark,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // TOP BRANDING HEADER
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(2.dp, Color(0xFF00D2FF).copy(alpha = 0.5f), CircleShape)
                .padding(4.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.mypay_logo),
                contentDescription = strings.appName,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = "My", fontWeight = FontWeight.Black, fontSize = 24.sp, color = BrandTealDark)
            Text(text = "Pay", fontWeight = FontWeight.Black, fontSize = 24.sp, color = Color(0xFF0284C7))
            Spacer(modifier = Modifier.width(4.dp))
            Icon(imageVector = Icons.Default.Verified, contentDescription = null, tint = AccentGreenSell, modifier = Modifier.size(18.dp))
        }

        Text(
            text = strings.authHeroTitle,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = BrandTealDark,
            textAlign = TextAlign.Center
        )
        Text(
            text = strings.authHeroSub,
            fontSize = 11.sp,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(14.dp))

        // TAB SWITCHER
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFE2E8F0)),
            border = BorderStroke(1.8.dp, CardBorderHighlightTeal),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (activeTab == 0) BrandTealPrimary else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { activeTab = 0 },
                    contentColor = if (activeTab == 0) Color.White else Color(0xFF475569)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = strings.authRegisterTab,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (activeTab == 1) BrandTealPrimary else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { activeTab = 1 },
                    contentColor = if (activeTab == 1) Color.White else Color(0xFF475569)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = strings.authLoginTab,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        val isPendingVerification = registrationStatus == RegistrationFlowStatus.PENDING_EMAIL_VERIFICATION ||
            !authInfoMessage.isNullOrBlank()
        if (isPendingVerification) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF0FDFA)),
                border = BorderStroke(1.6.dp, BrandTealPrimary),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pending_email_verification_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = BrandTealPrimary.copy(alpha = 0.14f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Email,
                                    contentDescription = strings.authPendingVerifyTitle,
                                    tint = BrandTealDark,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.authPendingVerifyTitle,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = BrandTealDark
                            )
                            if (pendingVerificationEmail.isNotBlank()) {
                                Text(
                                    text = pendingVerificationEmail,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF0F766E)
                                )
                            }
                        }
                    }

                    Text(
                        text = authInfoMessage?.takeIf { it.isNotBlank() } ?: strings.msgEmailVerificationPending,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF0F172A),
                        lineHeight = 19.sp
                    )

                    Button(
                        enabled = !authLoading,
                        onClick = {
                            val targetEmail = pendingVerificationEmail.ifBlank { email }.trim()
                            if (targetEmail.isNotBlank()) {
                                loginEmail = targetEmail
                            }
                            registerError = null
                            loginError = null
                            activeTab = 1
                        },
                        colors = appFilledButtonColors(BrandTealPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("pending_go_to_login_button")
                    ) {
                        Text(
                            text = strings.authGoToLoginBtn,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = !authLoading,
                            onClick = onResendVerification,
                            colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                            border = BorderStroke(1.dp, BrandTealPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("resend_verification_button")
                        ) {
                            Text(
                                text = strings.authResendVerifyBtn,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = BrandTealDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            enabled = !authLoading,
                            onClick = {
                                onCancelPendingRegistration()
                                registerError = null
                                activeTab = 0
                            },
                            colors = appOutlinedButtonColors(TextSecondary, Color.White),
                            border = BorderStroke(1.dp, BorderMedium),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("cancel_pending_registration_button")
                        ) {
                            Text(
                                text = strings.authEditPendingBtn,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF475569),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        if (activeTab == 0) {
            // ==================== TAB 0: REGISTER NEW STORE ====================
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, CardBorderHighlightTeal),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("registration_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    // Trial Active Banner
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFECFDF5),
                        border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Icon(imageVector = Icons.Default.LocalOffer, contentDescription = null, tint = AccentGreenDark, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "🎉 ${strings.planTrialName}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = AccentGreenDark
                                )
                                Text(
                                    text = strings.planTrialDesc,
                                    fontSize = 10.sp,
                                    color = Color(0xFF065F46)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "1. ${strings.settingsStoreSection}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = BrandTealDark
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Shop Name
                    OutlinedTextField(
                        value = storeName,
                        onValueChange = { storeName = it },
                        label = { Text(strings.authStoreNameLabel) },
                        leadingIcon = { Icon(Icons.Default.Storefront, contentDescription = null, tint = BrandTealPrimary) },
                        singleLine = true,
                        colors = blackTextFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reg_shop_name_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Owner Name
                    OutlinedTextField(
                        value = ownerName,
                        onValueChange = { ownerName = it },
                        label = { Text(strings.authOwnerNameLabel) },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = BrandTealPrimary) },
                        singleLine = true,
                        colors = blackTextFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reg_owner_name_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Mobile Number
                    OutlinedTextField(
                        value = mobileNumber,
                        onValueChange = { input ->
                            val clean = input.toEnglishDigits().filter { c -> c.isDigit() }
                            if (clean.length <= 10) mobileNumber = clean
                        },
                        label = { Text(strings.authMobileLabel) },
                        leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = BrandTealPrimary) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        colors = blackTextFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reg_mobile_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Account Email ID
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it.trim() },
                        label = { Text(strings.authEmailLabel) },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = BrandTealPrimary) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        colors = blackTextFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reg_email_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Account Password
                    OutlinedTextField(
                        value = regPassword,
                        onValueChange = { regPassword = it },
                        label = { Text(strings.authPasswordLabel) },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = BrandTealPrimary) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        colors = blackTextFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reg_password_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Shop Address (Optional - Editable Later)
                    OutlinedTextField(
                        value = shopAddress,
                        onValueChange = { shopAddress = it.toEnglishDigits() },
                        label = { Text(strings.authAddressOptionalLabel) },
                        placeholder = { Text(strings.authAddressHint, fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = BrandTealPrimary) },
                        maxLines = 2,
                        colors = blackTextFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reg_address_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // GST Number (Optional - Editable Later)
                    OutlinedTextField(
                        value = gstNumber,
                        onValueChange = { input ->
                            val clean = input.toEnglishDigits().uppercase(Locale.ENGLISH).filter { it.isLetterOrDigit() }
                            if (clean.length <= 15) {
                                gstNumber = clean
                                registerError = null
                            }
                        },
                        label = { Text(strings.authGstOptionalLabel) },
                        placeholder = { Text(strings.authGstHint, fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = BrandTealPrimary) },
                        singleLine = true,
                        colors = blackTextFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reg_gst_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // UPI ID
                    OutlinedTextField(
                        value = upiId,
                        onValueChange = { upiId = it.trim() },
                        label = { Text(strings.authUpiLabel) },
                        leadingIcon = { Icon(Icons.Default.QrCode, contentDescription = null, tint = BrandTealPrimary) },
                        singleLine = true,
                        colors = blackTextFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reg_upi_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // 4-Digit Security PIN
                    OutlinedTextField(
                        value = securityPin,
                        onValueChange = { input ->
                            val clean = input.toEnglishDigits().filter { c -> c.isDigit() }
                            if (clean.length <= 4) securityPin = clean
                        },
                        label = { Text(strings.authPinLabel) },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = BrandTealPrimary) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        colors = blackTextFieldColors,
                        supportingText = {
                            Text(
                                text = "🔒 ${strings.authEmailHelper}",
                                fontSize = 10.sp,
                                color = TextSecondary
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reg_security_pin_input")
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Shop Category Selection (Dropdown)
                    Text(
                        text = "2. ${strings.authCategoryLabel}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = BrandTealDark
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    var categoryDropdownExpanded by remember { mutableStateOf(false) }
                    val selectedCategoryLabel = if (selectedCategory == CUSTOM_CATEGORY_SENTINEL) {
                        strings.invAddCategoryBtn
                    } else {
                        strings.localizedShopCategory(selectedCategory)
                    }

                    ExposedDropdownMenuBox(
                        expanded = categoryDropdownExpanded,
                        onExpandedChange = { categoryDropdownExpanded = !categoryDropdownExpanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = selectedCategoryLabel,
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            label = { Text(strings.authCategoryLabel) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Category,
                                    contentDescription = null,
                                    tint = BrandTealPrimary
                                )
                            },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryDropdownExpanded)
                            },
                            colors = blackTextFieldColors,
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .testTag("reg_shop_category_dropdown")
                        )

                        ExposedDropdownMenu(
                            expanded = categoryDropdownExpanded,
                            onDismissRequest = { categoryDropdownExpanded = false }
                        ) {
                            standardCategories.forEach { cat ->
                                val isSelected = selectedCategory == cat
                                val displayLabel = if (cat == CUSTOM_CATEGORY_SENTINEL) {
                                    strings.invAddCategoryBtn
                                } else {
                                    strings.localizedShopCategory(cat)
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = displayLabel,
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) BrandTealDark else TextPrimary
                                        )
                                    },
                                    trailingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = BrandTealPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        selectedCategory = cat
                                        categoryDropdownExpanded = false
                                    },
                                    modifier = Modifier.testTag("reg_shop_category_option_$cat")
                                )
                            }
                        }
                    }

                    // If custom category selected, show textfield
                    val isCustomCategorySelected = selectedCategory == CUSTOM_CATEGORY_SENTINEL
                    if (isCustomCategorySelected) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = customCategoryText,
                            onValueChange = { customCategoryText = it },
                            label = { Text(strings.invAddCategoryTitle) },
                            placeholder = { Text(strings.invAddCategoryHint) },
                            singleLine = true,
                            colors = blackTextFieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reg_custom_category_input")
                        )
                    }

                    val displayRegError = registerError ?: authError
                    if (!displayRegError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = "❌ $displayRegError", color = AlertRedDark, fontSize = 11.sp)
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Submit Registration Button
                    Button(
                        enabled = !authLoading,
                        onClick = {
                            val cleanGst = gstNumber.trim().toEnglishDigits().uppercase(Locale.ENGLISH)
                            if (storeName.isBlank() || ownerName.isBlank()) {
                                registerError = strings.authErrStoreOwner
                            } else if (mobileNumber.length != 10) {
                                registerError = strings.authErrMobile
                            } else if (email.isBlank() || !email.contains("@")) {
                                registerError = strings.authErrEmail
                            } else if (regPassword.length < 6) {
                                registerError = strings.authErrPassword
                            } else if (upiId.isBlank() || !upiId.contains("@")) {
                                registerError = strings.authErrUpi
                            } else if (securityPin.length != 4) {
                                registerError = strings.authErrPin
                            } else if (cleanGst.isNotEmpty() && (cleanGst.length != 15 || !cleanGst.all { it.isLetterOrDigit() })) {
                                registerError = strings.authErrGst
                            } else if (isCustomCategorySelected && customCategoryText.isBlank()) {
                                registerError = strings.msgCategoryNameRequired
                            } else {
                                registerError = null
                                val finalCategory = if (isCustomCategorySelected) {
                                    customCategoryText.trim()
                                } else {
                                    selectedCategory.trim()
                                }
                                onRegisterSuccess(
                                    storeName.trim(),
                                    ownerName.trim(),
                                    mobileNumber.trim(),
                                    email.trim(),
                                    upiId.trim(),
                                    finalCategory,
                                    securityPin,
                                    shopAddress.trim(),
                                    cleanGst,
                                    regPassword
                                )
                            }
                        },
                        colors = appFilledButtonColors(BrandTealPrimary),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("submit_registration_button")
                    ) {
                        if (authLoading) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = strings.authRegisterBtn,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            // ==================== TAB 1: MERCHANT LOGIN (EMAIL + PASSWORD) ====================
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, CardBorderHighlightTeal),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("login_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = strings.authLoginTab,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = BrandTealDark
                    )
                    Text(
                        text = strings.authHeroSub,
                        fontSize = 11.sp,
                        color = TextSecondary
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    val showFingerprintBtn = quickUnlockState.isBiometricEnabled && biometricAvailable
                    if (quickUnlockState.isMpinConfigured || showFingerprintBtn) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFF0FDFA),
                            border = BorderStroke(1.2.dp, BrandTealPrimary.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_unlock_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = strings.mpinQuickUnlockTitle,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = BrandTealDark
                                )
                                if (quickUnlockState.enrolledStoreName.isNotBlank() || quickUnlockState.enrolledEmail.isNotBlank()) {
                                    Text(
                                        text = "${quickUnlockState.enrolledStoreName.ifBlank { strings.appName }} • ${quickUnlockState.enrolledEmail}".trim(' ', '•'),
                                        fontSize = 11.sp,
                                        color = Color(0xFF475569)
                                    )
                                }

                                if (quickUnlockState.isMpinConfigured) {
                                    OutlinedTextField(
                                        value = mpinInput,
                                        onValueChange = { input ->
                                            val clean = input.toEnglishDigits().filter { c -> c.isDigit() }
                                            if (clean.length <= 4) {
                                                mpinInput = clean
                                            }
                                            loginError = null
                                        },
                                        label = { Text(strings.mpinLabel) },
                                        leadingIcon = { Icon(Icons.Default.Pin, contentDescription = null, tint = BrandTealPrimary) },
                                        visualTransformation = PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                        singleLine = true,
                                        colors = blackTextFieldColors,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("mpin_login_input")
                                    )

                                    Button(
                                        enabled = !authLoading,
                                        onClick = {
                                            if (mpinInput.length != 4) {
                                                loginError = strings.msgMpinInvalid
                                            } else {
                                                loginError = null
                                                onMpinLogin(mpinInput)
                                            }
                                        },
                                        colors = appFilledButtonColors(BrandTealDark),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = ResponsiveButtonContentPadding,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("submit_mpin_login_button")
                                    ) {
                                        Icon(Icons.Default.Pin, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = strings.mpinUnlockBtn,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (showFingerprintBtn) {
                                    OutlinedButton(
                                        enabled = !authLoading,
                                        onClick = {
                                            loginError = null
                                            onFingerprintLogin()
                                        },
                                        colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                                        border = BorderStroke(1.5.dp, BrandTealDark),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = ResponsiveButtonContentPadding,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("fingerprint_login_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Fingerprint,
                                            contentDescription = strings.fingerprintLoginBtn,
                                            tint = BrandTealDark,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = strings.fingerprintLoginBtn,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = BrandTealDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = Color(0xFFE2E8F0))
                        Spacer(modifier = Modifier.height(14.dp))
                    }

                    OutlinedTextField(
                        value = loginEmail,
                        onValueChange = { loginEmail = it.trim(); loginError = null },
                        label = { Text(strings.authEmailLabel) },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = BrandTealPrimary) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        colors = blackTextFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_email_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = loginPassword,
                        onValueChange = { loginPassword = it; loginError = null },
                        label = { Text(strings.authPasswordLabel) },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = BrandTealPrimary) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        colors = blackTextFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_password_input")
                    )

                    val displayLoginError = loginError ?: authError
                    if (!displayLoginError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = "❌ $displayLoginError", color = AlertRedDark, fontSize = 11.sp)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        enabled = !authLoading,
                        onClick = {
                            if (loginEmail.isBlank() || !loginEmail.contains("@")) {
                                loginError = strings.authErrEmail
                            } else if (loginPassword.length < 6) {
                                loginError = strings.authErrPassword
                            } else {
                                loginError = null
                                onLoginSuccess(loginEmail, loginPassword)
                            }
                        },
                        colors = appFilledButtonColors(BrandTealPrimary),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("submit_login_button")
                    ) {
                        if (authLoading) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = strings.authLoginBtn,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    androidx.compose.material3.TextButton(
                        onClick = onOpenMerchantResetDialog,
                        modifier = Modifier
                            .align(Alignment.End)
                            .heightIn(min = 48.dp)
                            .testTag("merchant_forgot_password_button")
                    ) {
                        Text(
                            text = "Password ભૂલી ગયા? Merchant Reset",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = BrandTealDark,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Google Play Compliance: Privacy Policy Notice & In-App Disclosures (Visible on Sign-In & Registration)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auth_privacy_policy_section")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.privacyAuthConsentPrefix,
                        fontSize = 11.5.sp,
                        color = TextSecondary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                LegalLinksConfig.openExternalHttpsUrl(
                                    context = context,
                                    url = LegalLinksConfig.PRIVACY_POLICY_URL
                                )
                            }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("auth_privacy_policy_link")
                    ) {
                        Text(
                            text = strings.privacyPolicyTitle,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = BrandTealDark,
                            textDecoration = TextDecoration.Underline
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = strings.privacyPolicyTitle,
                            tint = BrandTealDark,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = { isPrivacySummaryDialogOpen = true },
                    colors = appOutlinedButtonColors(BrandTealDark, Color(0xFFF8FAFC)),
                    border = BorderStroke(1.dp, BrandTealPrimary.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = ResponsiveButtonContentPadding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("auth_privacy_summary_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Policy,
                        contentDescription = null,
                        tint = BrandTealDark,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.privacyPolicyViewInAppBtn,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrandTealDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = onOpenSuperAdminPortal,
            colors = appOutlinedButtonColors(BrandTealDark, Color.White),
            border = BorderStroke(1.dp, BrandTealPrimary.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(12.dp),
            contentPadding = ResponsiveButtonContentPadding,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("open_super_admin_portal_button")
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = BrandTealDark,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Super Admin Security Portal (MFA)",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = BrandTealDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showBusinessSelector && memberships.isNotEmpty()) {
        BusinessSelectorDialog(
            memberships = memberships,
            onSelect = onSelectMembership,
            onDismiss = onDismissBusinessSelector
        )
    }

    if (isMerchantResetDialogOpen) {
        MerchantPasswordResetDialog(
            initialEmail = merchantResetRecoveryEmail.ifBlank { loginEmail },
            isSetNewPasswordStep = isMerchantResetSetPasswordOpen,
            isLoading = authLoading,
            infoMessage = merchantResetInfoMessage,
            errorMessage = merchantResetError,
            onSendResetLink = onRequestMerchantPasswordReset,
            onUpdatePassword = onCompleteMerchantPasswordReset,
            onDismiss = onDismissMerchantResetDialog
        )
    }

    if (isPrivacySummaryDialogOpen) {
        PrivacyPolicySummaryDialog(
            onDismiss = { isPrivacySummaryDialogOpen = false }
        )
    }
}

@Composable
private fun MerchantPasswordResetDialog(
    initialEmail: String,
    isSetNewPasswordStep: Boolean,
    isLoading: Boolean,
    infoMessage: String?,
    errorMessage: String?,
    onSendResetLink: (String) -> Unit,
    onUpdatePassword: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var resetEmail by remember(initialEmail) { mutableStateOf(initialEmail) }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    val fieldColors = appOutlinedTextFieldColors()

    Dialog(
        onDismissRequest = onDismiss,
        properties = ResponsiveDialogProperties
    ) {
        ResponsiveDialogContainer(maxWidth = 520.dp) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("merchant_password_reset_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isSetNewPasswordStep) "નવો Merchant Password સેટ કરો" else "Merchant Password Reset",
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                    color = BrandTealDark
                )
                Text(
                    text = if (isSetNewPasswordStep) {
                        "વેપારી એકાઉન્ટ ($initialEmail) માટે નવો Password દાખલ કરો."
                    } else {
                        "માત્ર Merchant એકાઉન્ટ માટે Password Reset લિંક મોકલો (Super Admin Reset થી અલગ)."
                    },
                    fontSize = 11.sp,
                    color = TextSecondary
                )

                if (!infoMessage.isNullOrBlank()) {
                    Text(text = "✅ $infoMessage", color = AccentGreenDark, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                if (!errorMessage.isNullOrBlank()) {
                    Text(text = "❌ $errorMessage", color = AlertRedDark, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }

                if (!isSetNewPasswordStep) {
                    OutlinedTextField(
                        value = resetEmail,
                        onValueChange = { resetEmail = it.trim() },
                        label = { Text("Merchant Email ID") },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = BrandTealPrimary) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("merchant_reset_email_input")
                    )
                    Button(
                        enabled = !isLoading,
                        onClick = { onSendResetLink(resetEmail) },
                        colors = appFilledButtonColors(BrandTealPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("merchant_send_reset_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Text("Send Merchant Reset Link", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = { Text("New Password (min 8 chars)") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = BrandTealPrimary) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("merchant_new_password_input")
                    )
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text("Confirm New Password") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = BrandTealPrimary) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("merchant_confirm_password_input")
                    )
                    Button(
                        enabled = !isLoading,
                        onClick = { onUpdatePassword(newPassword, confirmPassword) },
                        colors = appFilledButtonColors(BrandTealPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("merchant_update_password_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Text("Update Merchant Password", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                OutlinedButton(
                    onClick = onDismiss,
                    colors = appOutlinedButtonColors(TextPrimary, Color.White),
                    border = BorderStroke(1.dp, BorderMedium),
                    contentPadding = ResponsiveButtonContentPadding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("બંધ કરો", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        }
    }
}

@Composable
fun BusinessSelectorDialog(
    memberships: List<MerchantMembership>,
    onSelect: (MerchantMembership) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = ResponsiveDialogProperties
    ) {
        ResponsiveDialogContainer(maxWidth = 520.dp) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("business_selector_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.authSelectBusinessTitle,
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                    color = BrandTealDark
                )
                Text(
                    text = strings.authSelectBusinessSub,
                    fontSize = 11.sp,
                    color = TextSecondary
                )
                memberships.forEach { m ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.5.dp, BrandTealPrimary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(m) }
                            .testTag("select_business_${m.merchantId}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = m.storeName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = BrandTealDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${strings.localizedShopCategory(m.category)} • ${m.activePlan}".toEnglishDigits(),
                                    fontSize = 11.sp,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFDCFCE7)
                            ) {
                                Text(
                                    text = m.role.name,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    color = AccentGreenDark,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = onDismiss,
                    colors = appOutlinedButtonColors(TextPrimary, Color.White),
                    border = BorderStroke(1.dp, BorderMedium),
                    contentPadding = ResponsiveButtonContentPadding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                ) {
                    Text(text = strings.cancel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        }
    }
}

