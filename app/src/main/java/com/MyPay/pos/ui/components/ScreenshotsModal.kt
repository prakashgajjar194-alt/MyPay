package com.MyPay.pos.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.theme.AccentGreenSell
import com.MyPay.pos.ui.theme.BrandTealContainer
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.BusinessSkyBlue
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appFilledButtonColors

data class ScreenMockupInfo(
    val titleGu: String,
    val titleEn: String,
    val tag: String,
    val primaryColor: Color,
    val highlights: List<String>
)

val SCREEN_MOCKUPS = listOf(
    ScreenMockupInfo(
        titleGu = "હોમ / ક્વિક કલેક્ટ",
        titleEn = "Quick Collect & POS",
        tag = "SCREEN 1",
        primaryColor = BrandTealPrimary,
        highlights = listOf("UPI & Cash POS", "Dynamic QR Code", "Audio Soundbox", "+₹10, +₹50, +₹100, +₹500")
    ),
    ScreenMockupInfo(
        titleGu = "કસ્ટમર QR ડિસ્પ્લે",
        titleEn = "Customer Counter QR",
        tag = "SCREEN 4",
        primaryColor = AccentGreenSell,
        highlights = listOf("Full Screen QR", "⏳ 05:00 Timer", "Copy UPI ID", "Payment Confirm")
    ),
    ScreenMockupInfo(
        titleGu = "ઇન્વેન્ટરી અને સ્ટોક",
        titleEn = "Inventory & Stock",
        tag = "SCREEN 5",
        primaryColor = BusinessSkyBlue,
        highlights = listOf("Low Stock Alert", "1-Tap [+]/[-] Stepper", "Add Item", "Cost & Sell Price")
    ),
    ScreenMockupInfo(
        titleGu = "ડિજિટલ લેજર હિસાબ",
        titleEn = "Digital Ledger & History",
        tag = "SCREEN 6",
        primaryColor = BrandTealDark,
        highlights = listOf("Daily Book / Khatavahi", "Rojmel 2-Side T-Book", "🔊 Replay Voice", "Detailed Receipt")
    ),
    ScreenMockupInfo(
        titleGu = "1-Month Referral & Plans",
        titleEn = "Plans & Referral",
        tag = "SCREEN 7",
        primaryColor = Color(0xFF10B981),
        highlights = listOf("🎁 1 Month Free", "WhatsApp Share", "License Activation", "Admin Console")
    )
)

@Composable
fun ScreenshotsModal(
    isOpen: Boolean,
    onDismiss: () -> Unit
) {
    if (!isOpen) return
    val context = LocalContext.current
    val strings = LocalAppStrings.current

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
                .testTag("screenshots_gallery_modal")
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
                                .background(BusinessSkyBlue.copy(alpha = 0.15f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = null,
                                tint = BusinessSkyBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "5 Screen Preview Gallery",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = BrandTealDark
                            )
                            Text(
                                text = "HD Preview & ZIP",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = strings.close, tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Horizontal scroll of 5 screens mockups in 9:16 aspect style cards
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(290.dp)
                ) {
                    items(SCREEN_MOCKUPS) { mockup ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                            border = BorderStroke(2.dp, mockup.primaryColor),
                            modifier = Modifier.width(180.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp)
                            ) {
                                // Top color tag
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = mockup.tag,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = mockup.primaryColor
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(mockup.primaryColor)
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                Text(
                                    text = if (strings.code == "gu") mockup.titleGu else mockup.titleEn,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = Color(0xFF0F172A),
                                    maxLines = 1
                                )
                                Text(
                                    text = mockup.titleEn,
                                    fontSize = 10.sp,
                                    color = TextSecondary,
                                    maxLines = 1
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                // UI Preview Canvas box
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(130.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(mockup.primaryColor.copy(alpha = 0.08f))
                                        .border(1.dp, mockup.primaryColor.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                        .padding(8.dp)
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Image,
                                            contentDescription = null,
                                            tint = mockup.primaryColor,
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "9:16 HD Preview",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = mockup.primaryColor
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    mockup.highlights.take(3).forEach { feature ->
                                        Text(
                                            text = "• $feature",
                                            fontSize = 9.sp,
                                            color = Color(0xFF334155),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // One-click ZIP download button
                Button(
                    onClick = {
                        Toast.makeText(
                            context,
                            "vyapar-pos-all-screens-screenshots.zip",
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    colors = appFilledButtonColors(BrandTealPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("download_all_screenshots_button")
                ) {
                    Icon(imageVector = Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "ZIP Download",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}
