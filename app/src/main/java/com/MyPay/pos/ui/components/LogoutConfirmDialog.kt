package com.MyPay.pos.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.MyPay.pos.security.QuickUnlockState
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AlertRed
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors

@Composable
fun LogoutConfirmDialog(
    isOpen: Boolean,
    storeName: String,
    accountEmail: String,
    pendingOfflineCount: Int,
    quickUnlockState: QuickUnlockState,
    onDismiss: () -> Unit,
    onConfirmLogout: (clearQuickUnlock: Boolean) -> Unit
) {
    if (!isOpen) return
    val strings = LocalAppStrings.current
    var alsoClearQuickUnlock by remember(isOpen) { mutableStateOf(false) }

    SafeModalCardDialog(
        onDismissRequest = onDismiss,
        maxWidth = 520.dp
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.5.dp, Color(0xFFFECACA)),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("logout_confirm_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = AlertRed.copy(alpha = 0.12f),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = strings.logoutTitle,
                                tint = AlertRed,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.logoutTitle,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A)
                        )
                        val identityLine = accountEmail.trim()
                        if (identityLine.isNotBlank()) {
                            Text(
                                text = identityLine,
                                fontSize = 11.sp,
                                color = Color(0xFF475569),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Text(
                    text = strings.logoutConfirmMessage,
                    fontSize = 12.sp,
                    color = Color(0xFF334155),
                    lineHeight = 18.sp
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (pendingOfflineCount > 0) Color(0xFFFFFBEB) else Color(0xFFECFDF5),
                    border = BorderStroke(
                        1.dp,
                        if (pendingOfflineCount > 0) Color(0xFFFDE68A) else Color(0xFFA7F3D0)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (pendingOfflineCount > 0) Icons.Default.CloudUpload else Icons.Default.CloudDone,
                            contentDescription = null,
                            tint = if (pendingOfflineCount > 0) Color(0xFFB45309) else AccentGreenDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (pendingOfflineCount > 0) {
                                "${strings.logoutPendingSyncWarning} $pendingOfflineCount"
                            } else {
                                strings.msgSupabaseSynced
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (pendingOfflineCount > 0) Color(0xFF92400E) else AccentGreenDark
                        )
                    }
                }

                if (quickUnlockState.hasAnyQuickUnlock) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF0FDFA),
                        border = BorderStroke(1.dp, Color(0xFF99F6E4)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = BrandTealDark,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.logoutQuickUnlockKeptNote,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = BrandTealDark
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { alsoClearQuickUnlock = !alsoClearQuickUnlock }
                                    .padding(vertical = 2.dp)
                            ) {
                                Checkbox(
                                    checked = alsoClearQuickUnlock,
                                    onCheckedChange = { alsoClearQuickUnlock = it },
                                    colors = CheckboxDefaults.colors(checkedColor = AlertRed),
                                    modifier = Modifier.testTag("logout_clear_quick_unlock_checkbox")
                                )
                                Text(
                                    text = strings.logoutAlsoClearQuickLockLabel,
                                    fontSize = 11.sp,
                                    color = Color(0xFF334155),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        colors = appOutlinedButtonColors(TextPrimary, Color.White),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("logout_cancel_button")
                    ) {
                        Text(
                            text = strings.cancel,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = TextPrimary
                        )
                    }

                    Button(
                        onClick = { onConfirmLogout(alsoClearQuickUnlock) },
                        colors = appFilledButtonColors(Color(0xFFDC2626)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("logout_confirm_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.logoutConfirmBtn,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
