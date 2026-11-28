package com.MyPay.pos.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.MyPay.pos.R
import com.MyPay.pos.data.model.PlatformAdminStatus
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors

@Composable
fun AdminPinDialog(
    isOpen: Boolean,
    platformAdminStatus: PlatformAdminStatus,
    totpInput: String,
    errorMessage: String?,
    isLoading: Boolean,
    onTotpChange: (String) -> Unit,
    onVerifyTotp: () -> Unit,
    onOpenIfAlreadyAdmin: () -> Unit,
    onOpenMfaPortal: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    if (!isOpen) return
    val strings = LocalAppStrings.current

    SafeModalCardDialog(
        onDismissRequest = onDismiss,
        maxWidth = 520.dp
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_pin_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Pinned Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (platformAdminStatus.isPlatformAdmin) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
                        modifier = Modifier.padding(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = if (platformAdminStatus.isPlatformAdmin) Icons.Default.VerifiedUser else Icons.Default.Security,
                                contentDescription = null,
                                tint = if (platformAdminStatus.isPlatformAdmin) AccentGreenDark else Color(0xFF92400E),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (platformAdminStatus.isPlatformAdmin) {
                                    "${platformAdminStatus.role.name} • ${platformAdminStatus.aal.uppercase()}"
                                } else {
                                    strings.adminShort
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (platformAdminStatus.isPlatformAdmin) AccentGreenDark else Color(0xFF92400E)
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                    }
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Scrollable Middle Content
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(2.dp, Color(0xFF0284C7).copy(alpha = 0.3f), CircleShape)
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

                Text(
                    text = strings.adminPinTitle,
                    fontWeight = FontWeight.Black,
                    fontSize = 17.sp,
                    color = BrandTealDark,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = strings.adminPinSub,
                    fontSize = 11.sp,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (platformAdminStatus.isPlatformAdmin) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (platformAdminStatus.isAal2) Color(0xFFECFDF5) else Color(0xFFFFFBEB),
                        border = BorderStroke(
                            1.dp,
                            if (platformAdminStatus.isAal2) Color(0xFF86EFAC) else Color(0xFFFCD34D)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (platformAdminStatus.isAal2) {
                                "✓ ${platformAdminStatus.role.name} • MFA (AAL2) Verified"
                            } else {
                                "🔐 ${platformAdminStatus.role.name} verified (AAL1). Verify 6-digit TOTP for sensitive mutations."
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (platformAdminStatus.isAal2) AccentGreenDark else Color(0xFF92400E),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                OutlinedTextField(
                    value = totpInput,
                    onValueChange = { onTotpChange(it.toEnglishDigits()) },
                    singleLine = true,
                    label = { Text(strings.adminMfaCodeLabel) },
                    placeholder = { Text("000000") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Default.Lock, contentDescription = null, tint = BrandTealPrimary)
                    },
                    colors = appOutlinedTextFieldColors(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { onVerifyTotp() }),
                    isError = !errorMessage.isNullOrBlank(),
                    supportingText = {
                        if (!errorMessage.isNullOrBlank()) {
                            Text(text = "❌ $errorMessage", color = AlertRedDark, fontSize = 11.sp)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_pin_input")
                )

                if (platformAdminStatus.isPlatformAdmin) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = onOpenIfAlreadyAdmin,
                        colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                        border = BorderStroke(1.dp, BrandTealPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .testTag("admin_open_console_button")
                    ) {
                        Text(
                            text = strings.adminPinQuickLogin,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                if (onOpenMfaPortal != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = onOpenMfaPortal,
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .testTag("admin_open_mfa_portal_button")
                    ) {
                        Text(
                            text = "પ્રથમ Login QR / MFA Setup અથવા Password Reset",
                            color = BrandTealPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                } // End Scrollable Middle Content

                // Pinned Bottom Action Row
                HorizontalDivider(color = Color(0xFFE2E8F0))
                Surface(
                    shadowElevation = 6.dp,
                    color = Color.White,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            colors = appOutlinedButtonColors(TextSecondary, Color.White),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = strings.cancel,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = onVerifyTotp,
                            enabled = !isLoading,
                            colors = appFilledButtonColors(BrandTealPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_pin_verify_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = strings.adminMfaVerifyBtn,
                                fontWeight = FontWeight.Bold,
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

