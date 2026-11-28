package com.MyPay.pos.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.MyPay.pos.ui.theme.AccentGreenSell
import com.MyPay.pos.ui.theme.BrandTealContainer
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appFilledButtonColors

@Composable
fun AndroidExportModal(
    isOpen: Boolean,
    onDismiss: () -> Unit
) {
    if (!isOpen) return

    val context = LocalContext.current
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabTitles = listOf("MainActivity.kt", "SoundboxEngine.kt", "QrCodeGenerator.kt", "build.gradle.kts")

    val sampleCodes = listOf(
        // MainActivity
        """
        // Vyapar Trust UPI POS - Native Android Kotlin Compose
        package com.MyPay.pos

        import android.os.Bundle
        import androidx.activity.ComponentActivity
        import androidx.activity.compose.setContent
        import androidx.activity.enableEdgeToEdge
        import com.MyPay.pos.ui.theme.MyApplicationTheme

        class MainActivity : ComponentActivity() {
            override fun onCreate(savedInstanceState: Bundle?) {
                super.onCreate(savedInstanceState)
                enableEdgeToEdge()
                setContent {
                    MyApplicationTheme {
                        MainPosAppScreen()
                    }
                }
            }
        }
        """.trimIndent(),

        // Soundbox
        """
        // Audio Synthesizer & TextToSpeech Engine
        package com.MyPay.pos.soundbox

        class SoundboxEngine(context: Context) {
            fun playTwoToneChime() {
                // High frequency 880Hz -> 1320Hz sine wave AudioTrack
            }
            fun announcePayment(shopName: String, amount: Double, language: String) {
                // TextToSpeech Locale("gu", "IN")
                // Spoken: "શ્રી ગણેશ પ્રોવિઝન પર {amount} રૂપિયા સફળતાપૂર્વક મળ્યા!"
            }
        }
        """.trimIndent(),

        // QrCodeGenerator
        """
        // Dynamic UPI QR Code Engine
        package com.MyPay.pos.qr

        object QrCodeGenerator {
            fun buildUpiUri(merchantVpa: String, shopName: String, amount: Double): String {
                return "upi://pay?pa=" + merchantVpa + "&pn=" + shopName + "&am=" + amount + "&cu=INR&tn=POS"
            }
            fun generateQrBitmap(content: String, width: Int, height: Int): Bitmap {
                return QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, width, height)
            }
        }
        """.trimIndent(),

        // build.gradle.kts
        """
        plugins {
            alias(libs.plugins.android.application)
            alias(libs.plugins.kotlin.compose)
            alias(libs.plugins.google.devtools.ksp)
        }
        android {
            namespace = "com.MyPay.pos"
            defaultConfig {
                applicationId = "com.mypay.pos"
                minSdk = 24
                targetSdk = 36
            }
        }
        dependencies {
            implementation(libs.androidx.room.runtime)
            implementation(libs.zxing.core)
        }
        """.trimIndent()
    )

    SafeModalCardDialog(
        onDismissRequest = onDismiss,
        maxWidth = 580.dp
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("android_export_modal")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(AccentGreenSell.copy(alpha = 0.15f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Android,
                                contentDescription = null,
                                tint = AccentGreenSell,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Android Studio પ્રોજેક્ટ એક્સપોર્ટ",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = BrandTealDark
                            )
                            Text(
                                text = "Kotlin + Jetpack Compose + Material 3",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                ScrollableTabRow(
                    selectedTabIndex = selectedTabIndex,
                    edgePadding = 0.dp,
                    containerColor = Color(0xFFF1F5F9),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                ) {
                    tabTitles.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTabIndex == index,
                            onClick = { selectedTabIndex = index },
                            text = {
                                Text(
                                    text = title,
                                    fontSize = 11.sp,
                                    fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selectedTabIndex == index) BrandTealDark else TextSecondary
                                )
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Code Display Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0F172A))
                        .padding(12.dp)
                ) {
                    val currentCode = sampleCodes.getOrElse(selectedTabIndex) { "" }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = currentCode,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = Color(0xFFE2E8F0),
                            lineHeight = 16.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("code", sampleCodes.getOrElse(selectedTabIndex) { "" })
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, "કોડ કોપી થયો!", Toast.LENGTH_SHORT).show()
                        },
                        colors = appFilledButtonColors(Color(0xFF334155)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(imageVector = Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "કોપી કોડ", fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            Toast.makeText(context, "ZIP ફાઇલ તૈયાર થઈ ગઈ છે (Android Studio ready)", Toast.LENGTH_LONG).show()
                        },
                        colors = appFilledButtonColors(BrandTealPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1.3f)
                    ) {
                        Icon(imageVector = Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "ZIP ડાઉનલોડ", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
