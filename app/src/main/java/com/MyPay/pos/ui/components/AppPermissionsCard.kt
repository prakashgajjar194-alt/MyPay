package com.MyPay.pos.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.MyPay.pos.security.AppNotificationHelper
import com.MyPay.pos.security.AppPermissionFeature
import com.MyPay.pos.security.AppPermissionsManager
import com.MyPay.pos.security.BluetoothThermalPrinterHelper
import com.MyPay.pos.security.PairedBluetoothPrinter
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors

@Composable
fun AppPermissionsCard(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var refreshTick by remember { mutableIntStateOf(0) }
    var savedPrinter by remember { mutableStateOf(BluetoothThermalPrinterHelper.getSavedPrinter(context)) }
    var showBtPickerDialog by remember { mutableStateOf(false) }
    var pairedDevices by remember { mutableStateOf<List<PairedBluetoothPrinter>>(emptyList()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
                savedPrinter = BluetoothThermalPrinterHelper.getSavedPrinter(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        refreshTick++
        val grantedCount = results.values.count { it }
        val msg = when (strings.code) {
            "gu" -> if (grantedCount > 0) "પરમિશન અપડેટ થઈ ગઈ" else "પરમિશન માટે App Settings ખોલી શકો છો"
            "hi" -> if (grantedCount > 0) "परमिशन अपडेट हो गई" else "परमिशन के लिए App Settings खोल सकते हैं"
            else -> if (grantedCount > 0) "Permissions updated" else "You can enable permissions in App Settings"
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    val features = remember(refreshTick) { AppPermissionsManager.featurePermissions() }
    val missingRuntimePermissions = remember(refreshTick) {
        AppPermissionsManager.allRequestableRuntimePermissions().filter { perm ->
            features.any { f -> perm in f.runtimePermissions && !AppPermissionsManager.isFeatureGranted(context, f) }
        }.toTypedArray()
    }
    val btGranted = remember(refreshTick) { AppPermissionsManager.hasBluetoothConnectPermission(context) }
    val notifGranted = remember(refreshTick) { AppPermissionsManager.hasNotificationsPermission(context) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.8.dp, CardBorderHighlightTeal),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_permissions_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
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
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = BrandTealPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (strings.code) {
                            "gu" -> "એપ પરમિશન અને ડિવાઇસ એક્સેસ"
                            "hi" -> "ऐप परमिशन और डिवाइस एक्सेस"
                            else -> "App Permissions & Device Access"
                        },
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = BrandTealDark
                    )
                    Text(
                        text = when (strings.code) {
                            "gu" -> "ઇન્ટરનેટ, બ્લુટૂથ પ્રિન્ટર, કેમેરા, ગેલેરી, કોન્ટેક્ટ અને એલર્ટ"
                            "hi" -> "इंटरनेट, ब्लूटूथ प्रिंटर, कैमरा, गैलरी, कॉन्टैक्ट और अलर्ट"
                            else -> "Internet, Bluetooth Printer, Camera, Gallery, Contacts & Alerts"
                        },
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }
            }

            // Grant All Missing Permissions + App Settings Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (missingRuntimePermissions.isNotEmpty()) {
                            try {
                                permissionsLauncher.launch(missingRuntimePermissions)
                            } catch (_: Throwable) {
                                AppPermissionsManager.openAppSettings(context)
                            }
                        } else {
                            Toast.makeText(
                                context,
                                when (strings.code) {
                                    "gu" -> "તમામ જરૂરી પરમિશન ચાલુ છે"
                                    "hi" -> "सभी आवश्यक परमिशन चालू हैं"
                                    else -> "All required permissions are enabled"
                                },
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    colors = appFilledButtonColors(
                        if (missingRuntimePermissions.isEmpty()) AccentGreenDark else BrandTealPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1.25f)
                        .height(44.dp)
                        .testTag("settings_grant_all_permissions_button")
                ) {
                    Text(
                        text = if (missingRuntimePermissions.isEmpty()) {
                            when (strings.code) {
                                "gu" -> "બધી પરમિશન ચાલુ છે"
                                "hi" -> "सभी परमिशन चालू हैं"
                                else -> "All Permissions Active"
                            }
                        } else {
                            when (strings.code) {
                                "gu" -> "બધી પરમિશન મંજૂર કરો"
                                "hi" -> "सभी परमिशन अनुमति दें"
                                else -> "Allow All Permissions"
                            }
                        },
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = { AppPermissionsManager.openAppSettings(context) },
                    colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                    border = BorderStroke(1.dp, BrandTealPrimary),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(0.95f)
                        .height(44.dp)
                        .testTag("settings_open_system_permissions_button")
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = when (strings.code) {
                            "gu" -> "સેટિંગ્સ"
                            "hi" -> "सेटिंग्स"
                            else -> "App Settings"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            HorizontalDivider(color = Color(0xFFE2E8F0))

            // Individual Feature Permission Rows
            features.forEach { feature ->
                val granted = AppPermissionsManager.isFeatureGranted(context, feature)
                PermissionFeatureRow(
                    feature = feature,
                    icon = iconForPermissionFeature(feature.id),
                    isGranted = granted,
                    langCode = strings.code,
                    onRequestClick = {
                        if (feature.runtimePermissions.isNotEmpty()) {
                            try {
                                permissionsLauncher.launch(feature.runtimePermissions.toTypedArray())
                            } catch (_: Throwable) {
                                AppPermissionsManager.openAppSettings(context)
                            }
                        }
                    }
                )
            }

            HorizontalDivider(color = Color(0xFFE2E8F0))

            // Bluetooth 58mm Thermal Printer Selector
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFEFF6FF),
                border = BorderStroke(1.dp, Color(0xFF93C5FD)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_bluetooth_printer_box")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Print,
                            contentDescription = null,
                            tint = Color(0xFF0A4DA2),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (strings.code) {
                                    "gu" -> "બ્લુટૂથ થર્મલ પ્રિન્ટર (58mm)"
                                    "hi" -> "ब्लूटूथ थर्मल प्रिंटर (58mm)"
                                    else -> "Bluetooth Thermal Printer (58mm)"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0A4DA2)
                            )
                            Text(
                                text = savedPrinter?.let { "${it.name} (${it.address})" }
                                    ?: when (strings.code) {
                                        "gu" -> "કોઈ પ્રિન્ટર પસંદ નથી (System Print ચાલુ)"
                                        "hi" -> "कोई प्रिंटर नहीं चुना (System Print चालू)"
                                        else -> "Not selected (uses Android System Print)"
                                    },
                                fontSize = 10.5.sp,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {
                            if (!btGranted) {
                                val btPerms = AppPermissionsManager.bluetoothRuntimePermissions()
                                if (btPerms.isNotEmpty()) {
                                    try {
                                        permissionsLauncher.launch(btPerms.toTypedArray())
                                    } catch (_: Throwable) {
                                        AppPermissionsManager.openAppSettings(context)
                                    }
                                }
                            } else {
                                pairedDevices = BluetoothThermalPrinterHelper.listPairedDevices(context)
                                showBtPickerDialog = true
                            }
                        },
                        colors = appOutlinedButtonColors(Color(0xFF0A4DA2), Color.White),
                        border = BorderStroke(1.dp, Color(0xFF0A4DA2)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("settings_select_bt_printer_button")
                    ) {
                        Text(
                            text = when (strings.code) {
                                "gu" -> "પસંદ કરો"
                                "hi" -> "चुनें"
                                else -> "Select"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Optional Test Notification button when notifications permission is granted
            if (notifGranted) {
                OutlinedButton(
                    onClick = {
                        val sent = AppNotificationHelper.postBusinessAlert(
                            context = context,
                            title = strings.appName,
                            message = when (strings.code) {
                                "gu" -> "નોટિફિકેશન અને સ્ટોક એલર્ટ સફળતાપૂર્વક ચાલુ છે."
                                "hi" -> "नोटिफिकेशन और स्टॉक अलर्ट सफलतापूर्वक चालू हैं।"
                                else -> "Business notifications & low-stock alerts are active."
                            }
                        )
                        if (sent) {
                            Toast.makeText(
                                context,
                                when (strings.code) {
                                    "gu" -> "ટેસ્ટ એલર્ટ મોકલાઈ ગઈ"
                                    "hi" -> "टेस्ट अलर्ट भेजा गया"
                                    else -> "Test alert notification sent"
                                },
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = ResponsiveButtonContentPadding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("settings_test_notification_button")
                ) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when (strings.code) {
                            "gu" -> "નોટિફિકેશન એલર્ટ ટેસ્ટ કરો"
                            "hi" -> "नोटिफिकेशन अलर्ट टेस्ट करें"
                            else -> "Test Notification Alert"
                        },
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showBtPickerDialog) {
        Dialog(
            onDismissRequest = { showBtPickerDialog = false },
            properties = ResponsiveDialogProperties
        ) {
            ResponsiveDialogContainer(maxWidth = 520.dp) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = when (strings.code) {
                            "gu" -> "પેર્ડ બ્લુટૂથ પ્રિન્ટર પસંદ કરો"
                            "hi" -> "पेयर्ड ब्लूटूथ प्रिंटर चुनें"
                            else -> "Select Paired Bluetooth Printer"
                        },
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = BrandTealDark
                    )
                    if (pairedDevices.isEmpty()) {
                        Text(
                            text = when (strings.code) {
                                "gu" -> "કોઈ પેર્ડ બ્લુટૂથ ડિવાઇસ મળ્યું નથી. પહેલા ફોનના Bluetooth Settings માં પ્રિન્ટર Pair કરો."
                                "hi" -> "कोई पेयर्ड ब्लूटूथ डिवाइस नहीं मिला। पहले फोन की Bluetooth Settings में प्रिंटर Pair करें।"
                                else -> "No paired Bluetooth devices found. Pair your thermal printer in Android Bluetooth Settings first."
                            },
                            fontSize = 12.sp,
                            color = TextSecondary
                        )
                    } else {
                        pairedDevices.forEach { dev ->
                            val isSelected = savedPrinter?.address == dev.address
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) Color(0xFFE7F8ED) else Color(0xFFF8FAFC),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) AccentGreenDark else Color(0xFFE2E8F0)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        BluetoothThermalPrinterHelper.savePrinter(context, dev)
                                        savedPrinter = dev
                                        showBtPickerDialog = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dev.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                                        Text(dev.address, fontSize = 11.sp, color = TextSecondary)
                                    }
                                    if (isSelected) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = AccentGreenDark, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (savedPrinter != null) {
                            OutlinedButton(
                                onClick = {
                                    BluetoothThermalPrinterHelper.savePrinter(context, null)
                                    savedPrinter = null
                                    showBtPickerDialog = false
                                },
                                colors = appOutlinedButtonColors(Color(0xFFB91C1C), Color.White),
                                border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                contentPadding = ResponsiveButtonContentPadding,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            ) {
                                Text("Clear", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Button(
                            onClick = { showBtPickerDialog = false },
                            colors = appFilledButtonColors(BrandTealPrimary),
                            contentPadding = ResponsiveButtonContentPadding,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                        ) {
                            Text(strings.close, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun PermissionFeatureRow(
    feature: AppPermissionFeature,
    icon: ImageVector,
    isGranted: Boolean,
    langCode: String,
    onRequestClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFF8FAFC))
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("permission_row_${feature.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = feature.localizedTitle(langCode),
                tint = if (isGranted) AccentGreenDark else BrandTealPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = feature.localizedTitle(langCode),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = feature.localizedDesc(langCode),
                    fontSize = 10.sp,
                    color = TextSecondary,
                    lineHeight = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (isGranted) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xFFDCFCE7)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = AccentGreenDark,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = when (langCode) {
                            "gu" -> "ચાલુ"
                            "hi" -> "चालू"
                            else -> "Active"
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = AccentGreenDark
                    )
                }
            }
        } else {
            OutlinedButton(
                onClick = onRequestClick,
                colors = appOutlinedButtonColors(BrandTealPrimary, Color.White),
                border = BorderStroke(1.dp, BrandTealPrimary),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .testTag("permission_allow_btn_${feature.id}")
            ) {
                Text(
                    text = when (langCode) {
                        "gu" -> "મંજૂરી આપો"
                        "hi" -> "अनुमति दें"
                        else -> "Allow"
                    },
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun iconForPermissionFeature(id: String): ImageVector = when (id) {
    AppPermissionsManager.ID_INTERNET -> Icons.Default.Wifi
    AppPermissionsManager.ID_BLUETOOTH -> Icons.Default.Bluetooth
    AppPermissionsManager.ID_CAMERA -> Icons.Default.CameraAlt
    AppPermissionsManager.ID_GALLERY -> Icons.Default.PhotoLibrary
    AppPermissionsManager.ID_CONTACTS -> Icons.Default.Contacts
    AppPermissionsManager.ID_NOTIFICATIONS -> Icons.Default.NotificationsActive
    else -> Icons.Default.Fingerprint
}
