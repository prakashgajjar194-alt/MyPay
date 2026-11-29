package com.MyPay.pos.ui.components

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.ui.localization.EnglishFormatters
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CustomQrBillReceiptDialog(
    storeName: String,
    transaction: TransactionRecord,
    onCreateAnother: () -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val formattedDate = remember(transaction.timestamp) {
        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
            .format(Date(transaction.timestamp))
            .toEnglishDigits()
    }
    val localizedMode = strings.localizedPaymentMode(transaction.paymentMode)
    val titleText = when (strings.code) {
        "gu" -> "કસ્ટમ બિલ બની ગયું!"
        "hi" -> "कस्टम बिल बन गया!"
        else -> "Custom Bill Created!"
    }
    val shareBtnLabel = when (strings.code) {
        "gu" -> "બિલ શેર કરો"
        "hi" -> "बिल शेयर करें"
        else -> "Share Bill"
    }
    val newBillLabel = when (strings.code) {
        "gu" -> "નવું કસ્ટમ બિલ"
        "hi" -> "नया कस्टम बिल"
        else -> "New Custom Bill"
    }
    val doneLabel = when (strings.code) {
        "gu" -> "પૂર્ણ"
        "hi" -> "पूर्ण"
        else -> "Done"
    }

    SafeModalCardDialog(
        onDismissRequest = onDone,
        maxWidth = 500.dp
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.8.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("customer_qr_bill_created_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AccentGreenDark)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.2f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = titleText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = storeName.ifBlank { strings.appName },
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDone,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("customer_qr_receipt_close_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.close,
                            tint = Color.White
                        )
                    }
                }

                // Receipt body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF0FDF4),
                        border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = strings.billAllTotalLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentGreenDark
                            )
                            Text(
                                text = EnglishFormatters.decimalAmount(transaction.amount),
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Black,
                                color = AccentGreenDark,
                                modifier = Modifier.testTag("customer_qr_receipt_amount")
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, Color(0xFFBBF7D0))
                            ) {
                                Text(
                                    text = "$localizedMode • ${transaction.upiRef.toEnglishDigits()}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandTealDark,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    ReceiptInfoLine(label = strings.customerOrPartyName, value = transaction.customerName.toEnglishDigits())
                    if (transaction.partyPhone.isNotBlank()) {
                        ReceiptInfoLine(label = strings.authMobileLabel.replace("*", "").trim(), value = transaction.partyPhone.toEnglishDigits())
                    }
                    ReceiptInfoLine(label = strings.itemsLabel, value = transaction.itemsSummary.toEnglishDigits())
                    if (transaction.discountAmount > 0.0) {
                        ReceiptInfoLine(
                            label = strings.posDiscountLabel,
                            value = "- ${EnglishFormatters.decimalAmount(transaction.discountAmount)}"
                        )
                    }
                    ReceiptInfoLine(label = strings.txDetailDate, value = formattedDate)

                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    // Share Bill Button
                    OutlinedButton(
                        onClick = {
                            val phoneLine = if (transaction.partyPhone.isNotBlank()) {
                                "\nMobile: ${transaction.partyPhone.toEnglishDigits()}"
                            } else ""
                            val discountLine = if (transaction.discountAmount > 0.0) {
                                "\n${strings.posDiscountLabel}: ${EnglishFormatters.decimalAmount(transaction.discountAmount)}"
                            } else ""
                            val shareText = "🧾 ${storeName.ifBlank { strings.appName }}\n" +
                                "${strings.customerOrPartyName}: ${transaction.customerName.toEnglishDigits()}$phoneLine\n" +
                                "${strings.itemsLabel}: ${transaction.itemsSummary.toEnglishDigits()}$discountLine\n" +
                                "${strings.billAllTotalLabel}: ${EnglishFormatters.decimalAmount(transaction.amount)}\n" +
                                "${strings.paymentModeLabel}: $localizedMode\n" +
                                "${strings.txDetailRef}: ${transaction.upiRef.toEnglishDigits()}\n" +
                                "${strings.txDetailDate}: $formattedDate"
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(intent, shareBtnLabel))
                            }
                        },
                        colors = appOutlinedButtonColors(BrandTealDark, Color.White),
                        border = BorderStroke(1.2.dp, BrandTealPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("customer_qr_receipt_share_button")
                    ) {
                        Icon(imageVector = Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = shareBtnLabel, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCreateAnother,
                            colors = appOutlinedButtonColors(TextPrimary, Color.White),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("customer_qr_receipt_new_bill_button")
                        ) {
                            Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = newBillLabel,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = onDone,
                            colors = appFilledButtonColors(BrandTealPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("customer_qr_receipt_done_button")
                        ) {
                            Text(
                                text = doneLabel,
                                fontSize = 13.sp,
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

@Composable
private fun ReceiptInfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            color = TextSecondary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.42f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            fontSize = 12.5.sp,
            color = TextPrimary,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.58f)
        )
    }
}
