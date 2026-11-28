package com.MyPay.pos.security

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.MyPay.pos.R

data class AppPermissionFeature(
    val id: String,
    val titleEn: String,
    val titleGu: String,
    val titleHi: String,
    val descEn: String,
    val descGu: String,
    val descHi: String,
    val runtimePermissions: List<String>,
    val isSystemZeroPermission: Boolean = false
) {
    fun localizedTitle(langCode: String): String = when (langCode) {
        "gu" -> titleGu
        "hi" -> titleHi
        else -> titleEn
    }

    fun localizedDesc(langCode: String): String = when (langCode) {
        "gu" -> descGu
        "hi" -> descHi
        else -> descEn
    }
}

object AppPermissionsManager {

    const val ID_INTERNET = "internet"
    const val ID_BLUETOOTH = "bluetooth"
    const val ID_CAMERA = "camera"
    const val ID_GALLERY = "gallery"
    const val ID_CONTACTS = "contacts"
    const val ID_NOTIFICATIONS = "notifications"
    const val ID_BIOMETRIC = "biometric"

    fun bluetoothRuntimePermissions(sdkInt: Int = Build.VERSION.SDK_INT): List<String> {
        return if (sdkInt >= Build.VERSION_CODES.S) {
            listOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            emptyList()
        }
    }

    fun notificationRuntimePermissions(sdkInt: Int = Build.VERSION.SDK_INT): List<String> {
        return if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            listOf(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            emptyList()
        }
    }

    fun featurePermissions(sdkInt: Int = Build.VERSION.SDK_INT): List<AppPermissionFeature> = listOf(
        AppPermissionFeature(
            id = ID_INTERNET,
            titleEn = "Internet & Cloud Sync",
            titleGu = "ઇન્ટરનેટ અને ક્લાઉડ સિંક",
            titleHi = "इंटरनेट और क्लाउड सिंक",
            descEn = "UPI QR links, cloud backup & sync (Install-time active)",
            descGu = "UPI QR, ક્લાઉડ બેકઅપ અને સિંક માટે (ઓટો ચાલુ)",
            descHi = "UPI QR, क्लाउड बैकअप और सिंक के लिए (ऑटो चालू)",
            runtimePermissions = emptyList(),
            isSystemZeroPermission = true
        ),
        AppPermissionFeature(
            id = ID_BLUETOOTH,
            titleEn = "Bluetooth Thermal Printer",
            titleGu = "બ્લુટૂથ થર્મલ પ્રિન્ટર",
            titleHi = "ब्लूटूथ थर्मल प्रिंटर",
            descEn = "Connect & print 2-inch (58mm) thermal bills directly",
            descGu = "2 ઇંચ (58mm) થર્મલ પ્રિન્ટર કનેક્ટ અને બિલ પ્રિન્ટ કરવા",
            descHi = "2 इंच (58mm) थर्मल प्रिंटर कनेक्ट और बिल प्रिंट करने के लिए",
            runtimePermissions = bluetoothRuntimePermissions(sdkInt)
        ),
        AppPermissionFeature(
            id = ID_CAMERA,
            titleEn = "Camera (Item Photos)",
            titleGu = "કેમેરા (આઇટમ ફોટો)",
            titleHi = "कैमरा (आइटम फोटो)",
            descEn = "Capture item photos directly when adding or updating inventory items",
            descGu = "આઇટમ ઉમેરતી કે અપડેટ કરતી વખતે સીધો ફોટો પાડવા માટે",
            descHi = "आइटम जोड़ते या अपडेट करते समय सीधे फोटो खींचने के लिए",
            runtimePermissions = listOf(Manifest.permission.CAMERA)
        ),
        AppPermissionFeature(
            id = ID_GALLERY,
            titleEn = "Gallery (Android Photo Picker)",
            titleGu = "ગેલેરી (ફોટો પિકર)",
            titleHi = "गैलरी (फोटो पिकर)",
            descEn = "Pick item photos safely via Android Photo Picker (No storage permission needed)",
            descGu = "સુરક્ષિત Android Photo Picker થી ફોટો પસંદ કરો (સ્ટોરેજ પરમિશન જરૂરી નથી)",
            descHi = "सुरक्षित Android Photo Picker से फोटो चुनें (स्टोरेज परमिशन की जरूरत नहीं)",
            runtimePermissions = emptyList(),
            isSystemZeroPermission = true
        ),
        AppPermissionFeature(
            id = ID_CONTACTS,
            titleEn = "Contacts (Phonebook)",
            titleGu = "કોન્ટેક્ટ્સ (ફોનબુક)",
            titleHi = "कॉन्टैक्ट्स (फोनबुक)",
            descEn = "Quickly select customer, supplier & staff numbers from contacts",
            descGu = "ગ્રાહક, સપ્લાયર અને સ્ટાફનો નંબર ફોનબુકમાંથી પસંદ કરવા",
            descHi = "ग्राहक, सप्लायर और स्टाफ का नंबर फोनबुक से चुनने के लिए",
            runtimePermissions = listOf(Manifest.permission.READ_CONTACTS)
        ),
        AppPermissionFeature(
            id = ID_NOTIFICATIONS,
            titleEn = "Notifications & Stock Alerts",
            titleGu = "નોટિફિકેશન અને સ્ટોક એલર્ટ",
            titleHi = "नोटिफिकेशन और स्टॉक अलर्ट",
            descEn = "Receive payment confirmations, udhar & low-stock alerts",
            descGu = "પેમેન્ટ, ઉધાર અને લો-સ્ટોક એલર્ટ મેળવવા માટે",
            descHi = "पेमेंट, उधार और लो-स्टॉक अलर्ट पाने के लिए",
            runtimePermissions = notificationRuntimePermissions(sdkInt)
        ),
        AppPermissionFeature(
            id = ID_BIOMETRIC,
            titleEn = "Biometric & Soundbox Audio",
            titleGu = "બાયોમેટ્રિક અને સાઉન્ડબોક્સ",
            titleHi = "बायोमेट्रिक और साउंडबॉक्स",
            descEn = "Fingerprint quick unlock, voice announcements & vibration",
            descGu = "ફિંગરપ્રિન્ટ અનલોક, વૉઇસ એનાઉન્સમેન્ટ અને વાઇબ્રેશન (ઓટો ચાલુ)",
            descHi = "फिंगरप्रिंट अनलॉक, वॉइस अनाउंसमेंट और वाइब्रेशन (ऑटो चालू)",
            runtimePermissions = emptyList(),
            isSystemZeroPermission = true
        )
    )

    fun allRequestableRuntimePermissions(sdkInt: Int = Build.VERSION.SDK_INT): Array<String> {
        return featurePermissions(sdkInt)
            .flatMap { it.runtimePermissions }
            .distinct()
            .toTypedArray()
    }

    fun isFeatureGranted(context: Context, feature: AppPermissionFeature): Boolean {
        if (feature.runtimePermissions.isEmpty()) return true
        return feature.runtimePermissions.all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasBluetoothConnectPermission(context: Context, sdkInt: Int = Build.VERSION.SDK_INT): Boolean {
        if (sdkInt < Build.VERSION_CODES.S) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasCameraPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasContactsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasNotificationsPermission(context: Context, sdkInt: Int = Build.VERSION.SDK_INT): Boolean {
        if (sdkInt < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}

object AppNotificationHelper {
    const val CHANNEL_ID = "mypay_business_alerts"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Business & Stock Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Payment confirmations, low-stock alerts, and backup reminders"
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun postBusinessAlert(
        context: Context,
        title: String,
        message: String,
        notificationId: Int = 1001
    ): Boolean {
        if (!AppPermissionsManager.hasNotificationsPermission(context)) return false
        return runCatching {
            ensureChannel(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()
            nm.notify(notificationId, notification)
            true
        }.getOrDefault(false)
    }
}
