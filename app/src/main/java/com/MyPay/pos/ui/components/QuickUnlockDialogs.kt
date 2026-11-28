package com.MyPay.pos.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BorderMedium
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors

@Composable
fun LoginMpinDialog(
    isFirstTimeSetup: Boolean,
    biometricAvailable: Boolean,
    initialBiometricEnabled: Boolean,
    onDismiss: () -> Unit,
    onSave: (pin: String, confirmPin: String, enableBiometric: Boolean) -> Pair<Boolean, String>
) {
    val strings = LocalAppStrings.current
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var enableBiometric by remember(initialBiometricEnabled, biometricAvailable) {
        mutableStateOf(if (isFirstTimeSetup && biometricAvailable) true else initialBiometricEnabled)
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val textFieldColors = appOutlinedTextFieldColors()

    SafeModalCardDialog(
        onDismissRequest = onDismiss,
        maxWidth = 520.dp
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("login_mpin_setup_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Pinned Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.Pin,
                            contentDescription = null,
                            tint = BrandTealDark,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.mpinSetupTitle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = BrandTealDark,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_login_mpin_dialog_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                    }
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Scrollable Middle Fields
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {

                Text(
                    text = strings.mpinSetupSub,
                    fontSize = 11.sp,
                    color = Color(0xFF475569)
                )

                OutlinedTextField(
                    value = pin,
                    onValueChange = { input ->
                        val cleaned = input.toEnglishDigits()
                        if (cleaned.length <= 4 && cleaned.all { it.isDigit() }) {
                            pin = cleaned
                        }
                        errorMsg = null
                    },
                    label = { Text(strings.mpinLabel) },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = BrandTealPrimary) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_login_mpin_input")
                )

                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { input ->
                        val cleaned = input.toEnglishDigits()
                        if (cleaned.length <= 4 && cleaned.all { it.isDigit() }) {
                            confirmPin = cleaned
                        }
                        errorMsg = null
                    },
                    label = { Text(strings.mpinConfirmLabel) },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = BrandTealPrimary) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_login_mpin_input")
                )

                if (biometricAvailable) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = enableBiometric,
                            onCheckedChange = { enableBiometric = it },
                            colors = CheckboxDefaults.colors(checkedColor = BrandTealPrimary),
                            modifier = Modifier.testTag("mpin_enable_fingerprint_checkbox")
                        )
                        Icon(
                            imageVector = Icons.Default.Fingerprint,
                            contentDescription = null,
                            tint = BrandTealDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.mpinEnableFingerprintLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0F172A)
                        )
                    }
                }

                if (errorMsg != null) {
                    Text(
                        text = (errorMsg ?: "").toEnglishDigits(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = AlertRedDark,
                        modifier = Modifier.testTag("login_mpin_error_text")
                    )
                }

                } // End Scrollable Middle Fields

                // Pinned Bottom Save / Skip Footer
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
                                val (ok, msg) = onSave(pin, confirmPin, enableBiometric)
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
                                .testTag("save_login_mpin_button")
                        ) {
                            Text(
                                text = strings.mpinSaveBtn,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (isFirstTimeSetup) {
                            OutlinedButton(
                                onClick = onDismiss,
                                colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                                border = BorderStroke(1.dp, BorderMedium),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = ResponsiveButtonContentPadding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp)
                                    .testTag("skip_login_mpin_button")
                            ) {
                                Text(
                                    text = strings.mpinSkipBtn,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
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
}
