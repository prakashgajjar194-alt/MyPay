package com.MyPay.pos.totp

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.MyPay.pos.qr.QrCodeGenerator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val TotpBrandPrimary = Color(0xFF0F766E)
private val TotpBrandDark = Color(0xFF115E59)
private val TotpBrandSurface = Color(0xFFF0FDFA)
private val TotpSuccessGreen = Color(0xFF15803D)
private val TotpSuccessBg = Color(0xFFDCFCE7)
private val TotpDangerRed = Color(0xFFDC2626)
private val TotpBorderLight = Color(0xFFCBD5E1)
private val TotpTextDark = Color(0xFF0F172A)
private val TotpTextMuted = Color(0xFF475569)

/**
 * Self-contained Settings entry card for the standalone TOTP 2FA Module.
 * Never displays false AAL2 for local/offline TOTP — only displays AAL2 when server-signed JWT is AAL2.
 */
@Composable
fun TotpSecurityEntryCard(
    accessToken: String,
    userKey: String,
    accountLabel: String,
    controller: TotpModuleController? = null,
    modifier: Modifier = Modifier,
    onSessionElevated: ((TotpVerificationResult) -> Unit)? = null
) {
    val context = LocalContext.current
    val resolvedController = controller ?: remember(context) { TotpModuleController(context) }
    val state by resolvedController.uiState.collectAsState()
    var isDialogOpen by remember { mutableStateOf(false) }

    LaunchedEffect(accessToken, userKey) {
        if (userKey.isNotBlank() || accessToken.isNotBlank()) {
            resolvedController.refreshStatus(accessToken = accessToken, userKey = userKey)
        } else {
            resolvedController.resetSessionState()
        }
    }

    val statusSubtitle = when {
        state.isEnabled && state.isCloudBacked && state.aalStatus.isAal2 ->
            "સક્રિય • Cloud MFA Verified (AAL2)"
        state.isEnabled && state.isCloudBacked ->
            "સક્રિય • Cloud MFA (AAL1 — Verify કરીને AAL2 કરો)"
        state.isEnabled ->
            "સક્રિય • Local Authenticator Only (AAL1)"
        else ->
            "Google Authenticator દ્વારા વધારાની સુરક્ષા ઉમેરો"
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, if (state.isEnabled) Color(0xFF86EFAC) else TotpBorderLight),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("totp_security_entry_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (state.isEnabled) TotpSuccessBg else TotpBrandSurface,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (state.isEnabled) Icons.Default.VerifiedUser else Icons.Default.Shield,
                                contentDescription = "TOTP 2FA",
                                tint = if (state.isEnabled) TotpSuccessGreen else TotpBrandPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "2FA Authenticator (TOTP)",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TotpTextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = statusSubtitle,
                            fontSize = 11.sp,
                            color = if (state.isEnabled) TotpSuccessGreen else TotpTextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (state.isEnabled) TotpSuccessBg else Color(0xFFF1F5F9)
                ) {
                    Text(
                        text = when {
                            state.isEnabled && state.isCloudBacked && state.aalStatus.isAal2 -> "AAL2"
                            state.isEnabled -> "AAL1"
                            else -> "OFF"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (state.isEnabled) TotpSuccessGreen else TotpTextMuted,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Button(
                onClick = { isDialogOpen = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.isEnabled) TotpBrandDark else TotpBrandPrimary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_totp_module_button")
            ) {
                Icon(
                    imageVector = if (state.isEnabled) Icons.Default.Lock else Icons.Default.QrCode2,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (state.isEnabled) "TOTP 2FA મેનેજ / Verify કરો" else "TOTP 2FA સેટઅપ કરો",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (isDialogOpen) {
        TotpModuleDialog(
            controller = resolvedController,
            accessToken = accessToken,
            userKey = userKey,
            accountLabel = accountLabel,
            onSessionElevated = onSessionElevated,
            onDismiss = {
                resolvedController.cancelEnrollment()
                resolvedController.clearMessages()
                isDialogOpen = false
            }
        )
    }
}

@Composable
fun TotpModuleDialog(
    controller: TotpModuleController,
    accessToken: String,
    userKey: String,
    accountLabel: String,
    onSessionElevated: ((TotpVerificationResult) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by controller.uiState.collectAsState()

    var enrollCodeInput by remember { mutableStateOf("") }
    var verifyCodeInput by remember { mutableStateOf("") }
    var remainingSec by remember { mutableIntStateOf(TotpCryptoEngine.remainingSeconds()) }

    LaunchedEffect(Unit) {
        while (true) {
            remainingSec = TotpCryptoEngine.remainingSeconds()
            delay(1_000L)
        }
    }

    fun copyToClipboard(label: String, text: String, toastMsg: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 16.dp)
                .testTag("totp_module_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = TotpBrandPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "TOTP 2FA Security",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TotpTextDark
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("totp_dialog_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = TotpTextMuted
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "30s TOTP Window",
                            fontSize = 11.sp,
                            color = TotpTextMuted,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${remainingSec}s",
                            fontSize = 11.sp,
                            color = if (remainingSec <= 5) TotpDangerRed else TotpBrandDark,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (remainingSec / 30f).coerceIn(0f, 1f) },
                        color = if (remainingSec <= 5) TotpDangerRed else TotpBrandPrimary,
                        trackColor = Color(0xFFE2E8F0),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                    )
                }

                state.statusMessage?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TotpSuccessBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = TotpSuccessGreen, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = msg, fontSize = 12.sp, color = TotpSuccessGreen, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                state.errorMessage?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFEE2E2),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            fontSize = 12.sp,
                            color = TotpDangerRed,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (state.generatedRecoveryCodes.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.dp, Color(0xFFFCD34D)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Recovery Backup Codes (સુરક્ષિત સાચવી લો)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF92400E)
                            )
                            Text(
                                text = "આ કોડ્સ માત્ર એક જ વાર દેખાશે. ફોન ખોવાઈ જાય તો ઉપયોગી થશે.",
                                fontSize = 11.sp,
                                color = Color(0xFF78350F)
                            )
                            state.generatedRecoveryCodes.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { code ->
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color.White,
                                            border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = code,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TotpTextDark,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        copyToClipboard(
                                            "TOTP Recovery Codes",
                                            state.generatedRecoveryCodes.joinToString("\n"),
                                            "Recovery Codes કોપી થયા"
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("totp_copy_recovery_button")
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copy All", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { controller.dismissRecoveryCodes() },
                                    colors = ButtonDefaults.buttonColors(containerColor = TotpBrandPrimary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("totp_done_recovery_button")
                                ) {
                                    Text("સાચવી લીધા", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                val pending = state.pendingEnrollment
                if (pending != null) {
                    val qrBitmap = remember(pending.otpAuthUri) {
                        runCatching { QrCodeGenerator.generateQrBitmap(pending.otpAuthUri, 440, 440) }.getOrNull()
                    }
                    Text(
                        text = "1. Google Authenticator / Authy માં આ QR કોડ સ્કેન કરો:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TotpTextDark
                    )
                    if (qrBitmap != null) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFF8FAFC), RoundedCornerShape(14.dp))
                                .padding(12.dp)
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "TOTP Authenticator QR Code",
                                modifier = Modifier
                                    .size(200.dp)
                                    .testTag("totp_enroll_qr_image")
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TotpBrandSurface,
                        border = BorderStroke(1.dp, Color(0xFF99F6E4)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Manual Setup Key", fontSize = 10.sp, color = TotpTextMuted)
                                Text(
                                    text = TotpCryptoEngine.formatSecretForDisplay(pending.secret),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TotpBrandDark
                                )
                            }
                            IconButton(
                                onClick = {
                                    copyToClipboard("TOTP Secret", pending.secret, "Setup Key કોપી થઈ ગઈ")
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("totp_copy_secret_button")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy Key", tint = TotpBrandPrimary)
                            }
                        }
                    }

                    Text(
                        text = "2. Authenticator App માં દેખાતો 6 અંકનો કોડ દાખલ કરો:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TotpTextDark
                    )
                    OutlinedTextField(
                        value = enrollCodeInput,
                        onValueChange = { raw ->
                            enrollCodeInput = TotpCryptoEngine.normalizeDigits(raw).take(6)
                        },
                        label = { Text("6-Digit TOTP Code") },
                        placeholder = { Text("123456") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("totp_enroll_code_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                enrollCodeInput = ""
                                controller.cancelEnrollment()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("totp_cancel_enroll_button")
                        ) {
                            Text("રદ કરો", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    val res = controller.confirmEnrollment(
                                        accessToken = accessToken,
                                        userKey = userKey,
                                        verificationCode = enrollCodeInput,
                                        onSessionElevated = onSessionElevated
                                    )
                                    if (res.isSuccess) enrollCodeInput = ""
                                }
                            },
                            enabled = !state.isLoading && enrollCodeInput.length == 6,
                            colors = ButtonDefaults.buttonColors(containerColor = TotpBrandPrimary),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("totp_confirm_enroll_button")
                        ) {
                            if (state.isLoading) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            } else {
                                Text("Verify અને સક્રિય કરો", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else if (state.isEnabled) {
                    val activeBadgeText = when {
                        state.isCloudBacked && state.aalStatus.isAal2 ->
                            "Cloud TOTP 2FA સક્રિય છે (Server AAL2 Verified)"
                        state.isCloudBacked ->
                            "Cloud TOTP 2FA સક્રિય છે (AAL1 — AAL2 માટે Verify કરો)"
                        else ->
                            "Local TOTP 2FA સક્રિય છે (Local Only • AAL1)"
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TotpSuccessBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = activeBadgeText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = TotpSuccessGreen
                            )
                            Text(
                                text = "Factor: ${state.activeFriendlyName.ifBlank { "MyPay Authenticator" }} • બાકી Recovery Codes: ${state.remainingRecoveryCodesCount}",
                                fontSize = 11.sp,
                                color = TotpTextDark
                            )
                        }
                    }

                    OutlinedTextField(
                        value = verifyCodeInput,
                        onValueChange = { verifyCodeInput = it.take(12) },
                        label = { Text("6-Digit TOTP અથવા Recovery Code") },
                        placeholder = { Text("123456 અથવા ABCD-EFGH") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("totp_verify_code_input")
                    )

                    Button(
                        onClick = {
                            scope.launch {
                                val res = controller.verifyCode(
                                    accessToken = accessToken,
                                    userKey = userKey,
                                    inputCode = verifyCodeInput,
                                    onSessionElevated = onSessionElevated
                                )
                                if (res.isSuccess) verifyCodeInput = ""
                            }
                        },
                        enabled = !state.isLoading && verifyCodeInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = TotpBrandPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("totp_verify_button")
                    ) {
                        if (state.isLoading) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (state.isCloudBacked) "Verify TOTP (Cloud AAL2)" else "Verify Local TOTP (AAL1)",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                controller.disableTotp(accessToken = accessToken, userKey = userKey)
                            }
                        },
                        enabled = !state.isLoading,
                        border = BorderStroke(1.dp, TotpDangerRed),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TotpDangerRed),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("totp_disable_button")
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("TOTP 2FA બંધ કરો (Unenroll)", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text(
                        text = "Google Authenticator, Microsoft Authenticator અથવા Authy App દ્વારા 6-અંકના TOTP કોડથી તમારા એકાઉન્ટને સુરક્ષિત કરો.",
                        fontSize = 13.sp,
                        color = TotpTextMuted
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                controller.startEnrollment(
                                    accessToken = accessToken,
                                    userKey = userKey,
                                    accountLabel = accountLabel
                                )
                            }
                        },
                        enabled = !state.isLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = TotpBrandPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("totp_start_enroll_button")
                    ) {
                        if (state.isLoading) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("TOTP QR કોડ જનરેટ કરો", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
