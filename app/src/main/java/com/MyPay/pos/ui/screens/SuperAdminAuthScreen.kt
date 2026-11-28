package com.MyPay.pos.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.MyPay.pos.data.sync.AuthSession
import com.MyPay.pos.totp.SuperAdminAuthController
import com.MyPay.pos.totp.SuperAdminAuthStage
import com.MyPay.pos.totp.SuperAdminAuthUiState
import com.MyPay.pos.totp.TotpCryptoEngine
import com.MyPay.pos.ui.components.ResponsiveButtonContentPadding
import com.MyPay.pos.ui.theme.appDarkConsoleTextFieldColors
import kotlinx.coroutines.launch

private val AdminCanvasTop = Color(0xFF070C18)
private val AdminCanvasBottom = Color(0xFF0F172A)
private val AdminCardBg = Color(0xFF111C30)
private val AdminCardBorder = Color(0xFF1E3A5F)
private val AdminAccentCyan = Color(0xFF38BDF8)
private val AdminAccentTeal = Color(0xFF14B8A6)
private val AdminAccentAmber = Color(0xFFF59E0B)
private val AdminAccentGreen = Color(0xFF22C55E)
private val AdminDangerRed = Color(0xFFEF4444)
private val AdminTextPrimary = Color(0xFFF8FAFC)
private val AdminTextMuted = Color(0xFF94A3B8)

/**
 * Dedicated Super Admin Security Portal implementing a clean 2-step login flow:
 *  - Step 1: Super Admin Email + Password (`signInWithPassword`) + strict `SUPER_ADMIN` check
 *  - Step 2: 6-Digit Email OTP (`POST /auth/v1/otp` -> `POST /auth/v1/verify`, valid 10 minutes, auto-verify)
 *  - Dedicated Super Admin Password Reset (completely isolated from Merchant Login)
 */
@Composable
fun SuperAdminAuthScreen(
    controller: SuperAdminAuthController,
    currentSession: AuthSession?,
    onBack: () -> Unit,
    onSignOutForSwitchAccount: () -> Unit,
    onUnlockedDashboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val scope = rememberCoroutineScope()
    val state by controller.uiState.collectAsStateWithLifecycle()
    val fieldColors = appDarkConsoleTextFieldColors()

    var emailInput by remember(state.adminEmail) { mutableStateOf(state.adminEmail) }
    var passwordInput by remember { mutableStateOf("") }
    var newResetPasswordInput by remember { mutableStateOf("") }
    var confirmResetPasswordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var emailOtpInput by remember { mutableStateOf("") }

    LaunchedEffect(state.stage, state.canAccessDashboard) {
        if (state.canAccessDashboard) {
            onUnlockedDashboard()
        }
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(AdminCanvasTop, AdminCanvasBottom)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("super_admin_auth_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Security Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("super_admin_auth_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = AdminTextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Super Admin Security Portal",
                            color = AdminTextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "2-Step Login • Email + Password + 6-Digit Email OTP",
                            color = AdminAccentCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (state.isEmailOtpVerified) Color(0xFF064E3B) else Color(0xFF0C2D3E),
                    border = BorderStroke(
                        1.dp,
                        if (state.isEmailOtpVerified) AdminAccentGreen else AdminAccentCyan
                    )
                ) {
                    Text(
                        text = if (state.isEmailOtpVerified) "VERIFIED" else "EMAIL OTP",
                        color = if (state.isEmailOtpVerified) AdminAccentGreen else AdminAccentCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }

            // Step Progress Indicator
            SuperAdminStepBar(stage = state.stage)

            // Status / Error Banners
            state.statusMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF064E3B).copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, AdminAccentTeal),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = AdminAccentGreen, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = msg, color = Color(0xFFD1FAE5), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            state.errorMessage?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF450A0A).copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, AdminDangerRed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = AdminDangerRed, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = err, color = Color(0xFFFECACA), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            when (state.stage) {
                SuperAdminAuthStage.LOGIN -> {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = AdminCardBg),
                        border = BorderStroke(1.5.dp, AdminCardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("super_admin_login_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    color = AdminAccentCyan.copy(alpha = 0.16f),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = AdminAccentCyan, modifier = Modifier.size(24.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text("Step 1 — Super Admin Login", color = AdminTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("અધિકૃત SUPER_ADMIN Email અને Password દાખલ કરો", color = AdminTextMuted, fontSize = 12.sp)
                                }
                            }

                            OutlinedTextField(
                                value = emailInput,
                                onValueChange = { emailInput = it },
                                label = { Text("Super Admin Email ID") },
                                placeholder = { Text("admin@yourdomain.com") },
                                leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = AdminAccentCyan) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("super_admin_email_input")
                            )

                            OutlinedTextField(
                                value = passwordInput,
                                onValueChange = { passwordInput = it },
                                label = { Text("Password") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = AdminAccentCyan) },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showPassword = !showPassword },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "Toggle password",
                                            tint = AdminTextMuted
                                        )
                                    }
                                },
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("super_admin_password_input")
                            )

                            Button(
                                onClick = {
                                    scope.launch {
                                        emailOtpInput = ""
                                        controller.loginSuperAdmin(emailInput, passwordInput)
                                    }
                                },
                                enabled = !state.isLoading,
                                colors = ButtonDefaults.buttonColors(containerColor = AdminAccentTeal, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = ResponsiveButtonContentPadding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("super_admin_login_submit_button")
                            ) {
                                if (state.isLoading) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                } else {
                                    Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Login & Send Email OTP", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            TextButton(
                                onClick = { controller.openPasswordResetStage(emailInput) },
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .heightIn(min = 48.dp)
                                    .testTag("super_admin_forgot_password_button")
                            ) {
                                Icon(Icons.Default.LockReset, contentDescription = null, tint = AdminAccentAmber, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Password ભૂલી ગયા? Secure Reset", color = AdminAccentAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                SuperAdminAuthStage.EMAIL_OTP_VERIFY -> {
                    EmailOtpVerifyCard(
                        state = state,
                        otpInput = emailOtpInput,
                        fieldColors = fieldColors,
                        onOtpChange = { emailOtpInput = TotpCryptoEngine.normalizeDigits(it).take(6) },
                        onVerifyOtp = { code ->
                            val clean = TotpCryptoEngine.normalizeDigits(code).take(6)
                            if (clean.length == 6 && !state.isLoading) {
                                scope.launch {
                                    val res = controller.verifyEmailOtp(clean)
                                    if (res.isSuccess) emailOtpInput = ""
                                }
                            }
                        },
                        onResendOtp = {
                            scope.launch {
                                emailOtpInput = ""
                                controller.resendEmailOtp()
                            }
                        },
                        onForgotPassword = { controller.openPasswordResetStage(state.adminEmail) },
                        onSwitchAccount = onSignOutForSwitchAccount
                    )
                }

                SuperAdminAuthStage.PASSWORD_RESET -> {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = AdminCardBg),
                        border = BorderStroke(1.5.dp, AdminAccentAmber.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("super_admin_password_reset_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.LockReset, contentDescription = null, tint = AdminAccentAmber, modifier = Modifier.size(26.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("Super Admin Password Reset", color = AdminTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("Supabase Auth દ્વારા સુરક્ષિત Reset લિંક મોકલો", color = AdminTextMuted, fontSize = 12.sp)
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF451A03).copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, AdminAccentAmber.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "સુરક્ષા નિયમ: Password Reset કર્યા પછી પણ Super Admin Dashboard ખોલવા માટે 6-અંકનો Email OTP ફરજિયાત રહેશે.",
                                    color = Color(0xFFFDE68A),
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }

                            OutlinedTextField(
                                value = emailInput,
                                onValueChange = { emailInput = it },
                                label = { Text("Super Admin Email ID") },
                                leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = AdminAccentAmber) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("super_admin_reset_email_input")
                            )

                            Button(
                                onClick = {
                                    scope.launch { controller.requestPasswordReset(emailInput) }
                                },
                                enabled = !state.isLoading,
                                colors = ButtonDefaults.buttonColors(containerColor = AdminAccentAmber, contentColor = Color(0xFF0F172A)),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = ResponsiveButtonContentPadding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("super_admin_send_reset_button")
                            ) {
                                if (state.isLoading) {
                                    CircularProgressIndicator(color = Color(0xFF0F172A), strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                } else {
                                    Text("Send Password Reset Link", fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            OutlinedButton(
                                onClick = { controller.returnToLoginStage() },
                                border = BorderStroke(1.dp, AdminCardBorder),
                                contentPadding = ResponsiveButtonContentPadding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("super_admin_back_to_login_button")
                            ) {
                                Text("Super Admin Login પર પાછા જાઓ", color = AdminTextPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                SuperAdminAuthStage.PASSWORD_RESET_SET_NEW_PASSWORD -> {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = AdminCardBg),
                        border = BorderStroke(1.5.dp, AdminAccentAmber),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("super_admin_set_new_password_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.LockReset,
                                    contentDescription = null,
                                    tint = AdminAccentAmber,
                                    modifier = Modifier.size(26.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Set New Super Admin Password",
                                        color = AdminTextPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text("Dedicated Super Admin Reset • ${state.adminEmail}", color = AdminTextMuted, fontSize = 12.sp)
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF451A03).copy(alpha = 0.75f),
                                border = BorderStroke(1.dp, AdminAccentAmber.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "🔒 નવો Password સેટ કર્યા પછી તમારા Email પર 6-અંકનો OTP મોકલવામાં આવશે જેનાથી Dashboard ખુલશે.",
                                    color = Color(0xFFFDE68A),
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }

                            OutlinedTextField(
                                value = newResetPasswordInput,
                                onValueChange = { newResetPasswordInput = it },
                                label = { Text("New Password (min 8 chars)") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = AdminAccentAmber) },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("super_admin_new_password_input")
                            )

                            OutlinedTextField(
                                value = confirmResetPasswordInput,
                                onValueChange = { confirmResetPasswordInput = it },
                                label = { Text("Confirm New Password") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = AdminAccentAmber) },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("super_admin_confirm_new_password_input")
                            )

                            Button(
                                onClick = {
                                    scope.launch {
                                        val res = controller.completeSuperAdminPasswordReset(
                                            newPassword = newResetPasswordInput,
                                            confirmPassword = confirmResetPasswordInput
                                        )
                                        if (res.isSuccess) {
                                            newResetPasswordInput = ""
                                            confirmResetPasswordInput = ""
                                        }
                                    }
                                },
                                enabled = !state.isLoading && newResetPasswordInput.length >= 8,
                                colors = ButtonDefaults.buttonColors(containerColor = AdminAccentTeal, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = ResponsiveButtonContentPadding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("super_admin_update_password_button")
                            ) {
                                if (state.isLoading) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                } else {
                                    Text("Update Password & Send Email OTP", fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                SuperAdminAuthStage.ACCESS_DENIED -> {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = AdminCardBg),
                        border = BorderStroke(1.5.dp, AdminDangerRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("super_admin_access_denied_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = AdminDangerRed, modifier = Modifier.size(44.dp))
                            Text("Super Admin Access Blocked", color = AdminTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Black)
                            Text(
                                text = "હાલનું એકાઉન્ટ (${state.adminEmail.ifBlank { "Unknown" }}) • Role: ${state.adminRole}\nમાત્ર અધિકૃત SUPER_ADMIN એકાઉન્ટને જ Super Admin Security Portal ની પરવાનગી છે.",
                                color = AdminTextMuted,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = onSignOutForSwitchAccount,
                                colors = ButtonDefaults.buttonColors(containerColor = AdminDangerRed, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = ResponsiveButtonContentPadding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("super_admin_switch_account_button")
                            ) {
                                Text("બીજા Super Admin એકાઉન્ટથી Login કરો", fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                SuperAdminAuthStage.VERIFIED_UNLOCKED -> {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = AdminCardBg),
                        border = BorderStroke(1.5.dp, AdminAccentGreen),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = AdminAccentGreen, modifier = Modifier.size(44.dp))
                            Text("Super Admin Verified!", color = AdminTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Black)
                            Button(
                                onClick = onUnlockedDashboard,
                                colors = ButtonDefaults.buttonColors(containerColor = AdminAccentGreen, contentColor = Color(0xFF052E16)),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = ResponsiveButtonContentPadding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("super_admin_enter_dashboard_button")
                            ) {
                                Text("Super Admin Dashboard ખોલો", fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuperAdminStepBar(stage: SuperAdminAuthStage) {
    val activeStep = when (stage) {
        SuperAdminAuthStage.LOGIN,
        SuperAdminAuthStage.PASSWORD_RESET,
        SuperAdminAuthStage.PASSWORD_RESET_SET_NEW_PASSWORD,
        SuperAdminAuthStage.ACCESS_DENIED -> 1
        SuperAdminAuthStage.EMAIL_OTP_VERIFY -> 2
        SuperAdminAuthStage.VERIFIED_UNLOCKED -> 3
    }
    val labels = listOf("1. Login", "2. Email OTP", "3. Dashboard")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        labels.forEachIndexed { idx, label ->
            val stepNum = idx + 1
            val isDone = stepNum < activeStep
            val isCurrent = stepNum == activeStep
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when {
                    isDone -> Color(0xFF064E3B)
                    isCurrent -> AdminAccentCyan.copy(alpha = 0.2f)
                    else -> Color(0xFF1E293B)
                },
                border = BorderStroke(
                    1.dp,
                    when {
                        isDone -> AdminAccentGreen
                        isCurrent -> AdminAccentCyan
                        else -> Color(0xFF334155)
                    }
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = label,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        isDone -> AdminAccentGreen
                        isCurrent -> AdminAccentCyan
                        else -> AdminTextMuted
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun EmailOtpVerifyCard(
    state: SuperAdminAuthUiState,
    otpInput: String,
    fieldColors: androidx.compose.material3.TextFieldColors,
    onOtpChange: (String) -> Unit,
    onVerifyOtp: (String) -> Unit,
    onResendOtp: () -> Unit,
    onForgotPassword: () -> Unit,
    onSwitchAccount: () -> Unit
) {
    val targetEmail = state.otpSentTo.ifBlank { state.adminEmail }
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = AdminCardBg),
        border = BorderStroke(1.5.dp, AdminAccentTeal),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("super_admin_email_otp_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = AdminAccentTeal.copy(alpha = 0.18f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.MarkEmailRead, contentDescription = null, tint = AdminAccentTeal, modifier = Modifier.size(24.dp))
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Step 2 — 6-Digit Email OTP",
                        color = AdminTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Account: $targetEmail • Role: ${state.adminRole}",
                        color = AdminTextMuted,
                        fontSize = 11.sp
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF0C2D3E).copy(alpha = 0.78f),
                border = BorderStroke(1.dp, AdminAccentCyan.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("super_admin_email_otp_validity_banner")
            ) {
                Text(
                    text = "📧 $targetEmail પર 6-અંકનો OTP મોકલવામાં આવ્યો છે • 10 મિનિટ સુધી માન્ય • 6 અંક નાખતા જ Auto-Verify થશે",
                    color = Color(0xFFE0F2FE),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(12.dp)
                )
            }

            OutlinedTextField(
                value = otpInput,
                onValueChange = { raw ->
                    val clean = TotpCryptoEngine.normalizeDigits(raw).take(6)
                    val changed = clean != otpInput
                    onOtpChange(clean)
                    if (changed && clean.length == 6 && !state.isLoading) {
                        onVerifyOtp(clean)
                    }
                },
                label = { Text("6-Digit Email OTP") },
                placeholder = { Text("123456") },
                leadingIcon = { Icon(Icons.Default.Pin, contentDescription = null, tint = AdminAccentTeal) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("super_admin_verify_otp_input")
            )

            Button(
                onClick = { onVerifyOtp(otpInput) },
                enabled = !state.isLoading && otpInput.length == 6,
                colors = ButtonDefaults.buttonColors(containerColor = AdminAccentTeal, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                contentPadding = ResponsiveButtonContentPadding,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("super_admin_verify_otp_submit_button")
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                } else {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Verify Email OTP & Open Dashboard", fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            OutlinedButton(
                onClick = onResendOtp,
                enabled = !state.isLoading,
                border = BorderStroke(1.dp, AdminAccentCyan.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(12.dp),
                contentPadding = ResponsiveButtonContentPadding,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("super_admin_resend_email_otp_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = AdminAccentCyan, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "OTP નથી મળ્યો? Email OTP ફરી મોકલો",
                    color = AdminAccentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onForgotPassword,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Password Reset", color = AdminAccentAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            HorizontalDivider(color = AdminCardBorder)
            TextButton(
                onClick = onSwitchAccount,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .heightIn(min = 48.dp)
            ) {
                Text("Sign Out / Switch Super Admin Account", color = AdminTextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
