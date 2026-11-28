package com.MyPay.pos.ui.components

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.MyPay.pos.util.safeStartActivity
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.MyPay.pos.data.model.BillItemTaxLine
import com.MyPay.pos.data.model.BillItemsCodec
import com.MyPay.pos.data.model.BillingUnitCatalog
import com.MyPay.pos.data.model.CustomerEntity
import com.MyPay.pos.data.model.GstTaxCatalog
import com.MyPay.pos.data.model.MerchantProfile
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.ProductTaxMeta
import com.MyPay.pos.data.model.StoreTaxConfig
import com.MyPay.pos.data.model.TaxCalculator
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.data.model.TransactionTaxRecord
import com.MyPay.pos.ui.localization.EnglishFormatters
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.WhatsAppGreen
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors
import com.MyPay.pos.security.AppPermissionsManager
import com.MyPay.pos.security.BluetoothThermalPrinterHelper
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private val InvoiceHeaderBlue = Color(0xFF0A4DA2)
private val InvoicePaletteOptions = listOf(
    0xFFDC2626L, // Red accent matching Premium reference
    0xFF1D4ED8L, // Royal Blue
    0xFF5B16A8L, // Brand Violet
    0xFF0F766EL, // Deep Teal
    0xFF15803DL, // Forest Green
    0xFF334155L  // Charcoal Slate
)

@Composable
fun InvoicePreviewDialog(
    tx: TransactionRecord,
    taxRecord: TransactionTaxRecord?,
    merchantProfile: MerchantProfile,
    storeTaxConfig: StoreTaxConfig,
    productTaxMap: Map<String, ProductTaxMeta>,
    products: List<ProductItem>,
    savedCustomers: List<CustomerEntity>,
    onUpdateTaxConfig: (StoreTaxConfig) -> Unit,
    onUpdateTaxRecord: (TransactionRecord, TransactionTaxRecord) -> Unit,
    onCreateNewBill: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()

    var selectedTemplate by remember(tx.id, storeTaxConfig.defaultInvoiceTemplate) {
        mutableStateOf(
            storeTaxConfig.defaultInvoiceTemplate.uppercase(Locale.ENGLISH)
                .takeIf { it in listOf("PREMIUM", "THERMAL", "BASIC") } ?: "PREMIUM"
        )
    }
    var showThemePicker by remember { mutableStateOf(false) }
    var showEditModal by remember { mutableStateOf(false) }

    val resolvedCustomer = remember(tx.customerName, tx.partyId, savedCustomers) {
        savedCustomers.firstOrNull {
            (tx.partyId != null && it.id == tx.partyId) ||
                it.name.equals(tx.customerName, ignoreCase = true)
        }
    }

    val effectiveTaxRecord = remember(tx, taxRecord, storeTaxConfig, productTaxMap, products, resolvedCustomer) {
        if (taxRecord != null && taxRecord.itemLines.isNotEmpty()) {
            taxRecord
        } else {
            val isPurchaseTx = tx.type == "BUY"
            val parsed = BillItemsCodec.parse(tx.itemsSummary, fallbackIsPurchase = isPurchaseTx)
            val computedLines = if (parsed.items.isNotEmpty()) {
                val subtotal = parsed.items.sumOf { it.lineTotal }.coerceAtLeast(tx.amount)
                val netFactor = if (subtotal > 0.0) ((subtotal - tx.discountAmount) / subtotal).coerceIn(0.0, 1.0) else 1.0
                parsed.items.map { item ->
                    val matchedProd = products.firstOrNull {
                        it.nameGu.equals(item.name, ignoreCase = true) ||
                            it.nameEn.equals(item.name, ignoreCase = true)
                    }
                    val meta = matchedProd?.let { TaxCalculator.resolveProductMeta(it, productTaxMap) }
                    val rate = when {
                        !storeTaxConfig.isGstEnabled -> 0.0
                        meta != null && meta.gstPercent > 0.0 -> meta.gstPercent
                        storeTaxConfig.applyDefaultGstToAllItems -> storeTaxConfig.defaultGstPercent
                        else -> 0.0
                    }
                    val incl = meta?.taxIncluded ?: storeTaxConfig.defaultTaxIncluded
                    TaxCalculator.calculateLineTax(
                        productId = matchedProd?.id ?: 0L,
                        name = item.name,
                        hsnCode = meta?.hsnCode.orEmpty(),
                        unit = item.unit,
                        quantity = item.quantity,
                        unitRate = item.unitRate,
                        lineNetAmountBeforeExtraTax = item.lineTotal * netFactor,
                        gstPercent = rate,
                        taxIncluded = incl,
                        isInterState = storeTaxConfig.isInterState
                    )
                }
            } else {
                val rate = if (storeTaxConfig.isGstEnabled) storeTaxConfig.defaultGstPercent else 0.0
                listOf(
                    TaxCalculator.calculateLineTax(
                        name = tx.entryTitle.ifBlank { "Bill Item" },
                        quantity = 1.0,
                        unitRate = tx.amount,
                        lineNetAmountBeforeExtraTax = tx.amount,
                        gstPercent = rate,
                        taxIncluded = storeTaxConfig.defaultTaxIncluded,
                        isInterState = storeTaxConfig.isInterState
                    )
                )
            }
            val invNo = taxRecord?.invoiceNumber?.ifBlank { null }
                ?: "${storeTaxConfig.invoicePrefix.ifBlank { "INV" }}-${tx.id.coerceAtLeast(1L)}"
            TransactionTaxRecord(
                txKey = tx.upiRef,
                invoiceNumber = invNo,
                customerGstin = taxRecord?.customerGstin?.ifBlank { resolvedCustomer?.gstNumber.orEmpty() }
                    ?: resolvedCustomer?.gstNumber.orEmpty(),
                taxableAmount = TaxCalculator.round2(computedLines.sumOf { it.taxableAmount }),
                cgstAmount = TaxCalculator.round2(computedLines.sumOf { it.cgstAmount }),
                sgstAmount = TaxCalculator.round2(computedLines.sumOf { it.sgstAmount }),
                igstAmount = TaxCalculator.round2(computedLines.sumOf { it.igstAmount }),
                totalGstAmount = TaxCalculator.round2(computedLines.sumOf { it.gstAmount }),
                gstRateSummary = computedLines.map { it.gstPercent }.filter { it > 0.0 }.distinct()
                    .joinToString(", ") { GstTaxCatalog.formatRate(it) },
                isInterState = storeTaxConfig.isInterState,
                itemLines = computedLines
            )
        }
    }

    val themeColor = Color(storeTaxConfig.invoiceThemeColorHex)
    val invoiceNoLabel = effectiveTaxRecord.invoiceNumber.ifBlank { "${storeTaxConfig.invoicePrefix}-1" }
    val dateText = remember(tx.timestamp) {
        SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date(tx.timestamp)).toEnglishDigits()
    }
    val customerDisplayName = tx.customerName.ifBlank { strings.posWalkInCustomer }.toEnglishDigits()
    val customerPhoneDisplay = tx.partyPhone.ifBlank { resolvedCustomer?.phone.orEmpty() }.toEnglishDigits()
    val customerGstinDisplay = effectiveTaxRecord.customerGstin.ifBlank { resolvedCustomer?.gstNumber.orEmpty() }.toEnglishDigits()
    val isUdhar = tx.paymentMode == "ઉધાર" || tx.paymentMode.equals("Udhar", ignoreCase = true) || tx.entryTitle.contains("ઉધાર")
    val parsedSummary = remember(tx.itemsSummary) {
        BillItemsCodec.parse(tx.itemsSummary, fallbackIsPurchase = tx.type == "BUY")
    }
    val footerNote = parsedSummary.notes.ifBlank { "Thank you for the business." }

    SafeResponsiveDialog(
        onDismissRequest = onDismiss,
        dismissOnClickOutside = false,
        scrimColor = Color.Black.copy(alpha = 0.45f)
    ) {
        Surface(
            color = Color(0xFFE5E7EB),
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .testTag("invoice_preview_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Blue Top Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(InvoiceHeaderBlue)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("invoice_preview_close_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = strings.close, tint = Color.White)
                        }
                        Text(
                            text = "${strings.invoiceTitlePrefix} #$invoiceNoLabel".toEnglishDigits(),
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showEditModal = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("invoice_edit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = strings.edit,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = strings.edit, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Invoice Paper Preview Area (Scrollable)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    when (selectedTemplate) {
                        "THERMAL" -> ThermalInvoicePaper(
                            merchantProfile = merchantProfile,
                            invoiceNo = invoiceNoLabel,
                            dateText = dateText,
                            customerName = customerDisplayName,
                            customerPhone = customerPhoneDisplay,
                            customerGstin = customerGstinDisplay,
                            taxRecord = effectiveTaxRecord,
                            totalAmount = tx.amount,
                            isUdhar = isUdhar
                        )
                        "BASIC" -> BasicInvoicePaper(
                            merchantProfile = merchantProfile,
                            invoiceNo = invoiceNoLabel,
                            dateText = dateText,
                            customerName = customerDisplayName,
                            customerPhone = customerPhoneDisplay,
                            customerGstin = customerGstinDisplay,
                            taxRecord = effectiveTaxRecord,
                            totalAmount = tx.amount,
                            isUdhar = isUdhar,
                            footerNote = footerNote
                        )
                        else -> PremiumInvoicePaper(
                            accentColor = themeColor,
                            merchantProfile = merchantProfile,
                            invoiceNo = invoiceNoLabel,
                            dateText = dateText,
                            customerName = customerDisplayName,
                            customerPhone = customerPhoneDisplay,
                            customerGstin = customerGstinDisplay,
                            taxRecord = effectiveTaxRecord,
                            totalAmount = tx.amount,
                            isUdhar = isUdhar,
                            footerNote = footerNote
                        )
                    }
                }

                // Template Switcher + Actions + Bottom Buttons
                Surface(
                    color = Color.White,
                    shadowElevation = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Template Switcher Chips: Premium (New), Thermal, Basic
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TemplateChipButton(
                                label = strings.invoiceTemplatePremium,
                                badgeText = strings.addItemNewBadge,
                                isSelected = selectedTemplate == "PREMIUM",
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("invoice_template_PREMIUM"),
                                onClick = {
                                    selectedTemplate = "PREMIUM"
                                    onUpdateTaxConfig(storeTaxConfig.copy(defaultInvoiceTemplate = "PREMIUM"))
                                }
                            )
                            TemplateChipButton(
                                label = strings.invoiceTemplateThermal,
                                badgeText = null,
                                isSelected = selectedTemplate == "THERMAL",
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("invoice_template_THERMAL"),
                                onClick = {
                                    selectedTemplate = "THERMAL"
                                    onUpdateTaxConfig(storeTaxConfig.copy(defaultInvoiceTemplate = "THERMAL"))
                                }
                            )
                            TemplateChipButton(
                                label = strings.invoiceTemplateBasic,
                                badgeText = null,
                                isSelected = selectedTemplate == "BASIC",
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("invoice_template_BASIC"),
                                onClick = {
                                    selectedTemplate = "BASIC"
                                    onUpdateTaxConfig(storeTaxConfig.copy(defaultInvoiceTemplate = "BASIC"))
                                }
                            )
                        }

                        AnimatedVisibility(visible = showThemePicker) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${strings.invoiceThemeBtn}:",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                InvoicePaletteOptions.forEach { hex ->
                                    val c = Color(hex)
                                    val selected = storeTaxConfig.invoiceThemeColorHex == hex
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(c)
                                            .border(
                                                width = if (selected) 3.dp else 1.dp,
                                                color = if (selected) Color.Black else Color.White,
                                                shape = CircleShape
                                            )
                                            .clickable {
                                                onUpdateTaxConfig(storeTaxConfig.copy(invoiceThemeColorHex = hex))
                                                showThemePicker = false
                                            }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = Color(0xFFE5E7EB))

                        // Circular Action Icons: Print, Theme, Download Invoice, Share on WhatsApp
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.Top
                        ) {
                            InvoiceActionCircle(
                                icon = Icons.Default.Print,
                                label = strings.invoicePrintBtn,
                                tint = InvoiceHeaderBlue,
                                bgColor = Color(0xFFEFF6FF),
                                testTag = "invoice_print_button",
                                onClick = {
                                    val savedBtPrinter = if (selectedTemplate.equals("THERMAL", ignoreCase = true) &&
                                        AppPermissionsManager.hasBluetoothConnectPermission(context)
                                    ) {
                                        BluetoothThermalPrinterHelper.getSavedPrinter(context)
                                    } else null

                                    if (savedBtPrinter != null) {
                                        scope.launch {
                                            val bytes = BluetoothThermalPrinterHelper.buildEscPosThermalBytes(
                                                invoiceNo = invoiceNoLabel,
                                                dateText = dateText,
                                                merchantProfile = merchantProfile,
                                                customerName = customerDisplayName,
                                                customerPhone = customerPhoneDisplay,
                                                customerGstin = customerGstinDisplay,
                                                taxRecord = effectiveTaxRecord,
                                                totalAmount = tx.amount,
                                                isUdhar = isUdhar,
                                                footerNote = footerNote
                                            )
                                            val res = BluetoothThermalPrinterHelper.sendBytesToSavedPrinter(context, bytes)
                                            if (res.isSuccess) {
                                                Toast.makeText(
                                                    context,
                                                    "Printed on ${res.getOrNull()}",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            } else {
                                                Toast.makeText(
                                                    context,
                                                    "Bluetooth printer unavailable; opening system print...",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                                printInvoiceHtml(
                                                    context = context,
                                                    template = selectedTemplate,
                                                    accentColorHex = storeTaxConfig.invoiceThemeColorHex,
                                                    invoiceNo = invoiceNoLabel,
                                                    dateText = dateText,
                                                    merchantProfile = merchantProfile,
                                                    customerName = customerDisplayName,
                                                    customerPhone = customerPhoneDisplay,
                                                    customerGstin = customerGstinDisplay,
                                                    taxRecord = effectiveTaxRecord,
                                                    totalAmount = tx.amount,
                                                    isUdhar = isUdhar,
                                                    footerNote = footerNote
                                                )
                                            }
                                        }
                                    } else {
                                        printInvoiceHtml(
                                            context = context,
                                            template = selectedTemplate,
                                            accentColorHex = storeTaxConfig.invoiceThemeColorHex,
                                            invoiceNo = invoiceNoLabel,
                                            dateText = dateText,
                                            merchantProfile = merchantProfile,
                                            customerName = customerDisplayName,
                                            customerPhone = customerPhoneDisplay,
                                            customerGstin = customerGstinDisplay,
                                            taxRecord = effectiveTaxRecord,
                                            totalAmount = tx.amount,
                                            isUdhar = isUdhar,
                                            footerNote = footerNote
                                        )
                                    }
                                }
                            )
                            InvoiceActionCircle(
                                icon = Icons.Default.Palette,
                                label = strings.invoiceThemeBtn,
                                tint = InvoiceHeaderBlue,
                                bgColor = Color(0xFFEFF6FF),
                                testTag = "invoice_theme_button",
                                onClick = { showThemePicker = !showThemePicker }
                            )
                            InvoiceActionCircle(
                                icon = Icons.Default.Download,
                                label = strings.invoiceDownloadBtn,
                                tint = InvoiceHeaderBlue,
                                bgColor = Color(0xFFEFF6FF),
                                testTag = "invoice_download_button",
                                onClick = {
                                    val uri = generateInvoicePdfUri(
                                        context = context,
                                        template = selectedTemplate,
                                        accentColorHex = storeTaxConfig.invoiceThemeColorHex,
                                        invoiceNo = invoiceNoLabel,
                                        dateText = dateText,
                                        merchantProfile = merchantProfile,
                                        customerName = customerDisplayName,
                                        customerPhone = customerPhoneDisplay,
                                        customerGstin = customerGstinDisplay,
                                        taxRecord = effectiveTaxRecord,
                                        totalAmount = tx.amount,
                                        isUdhar = isUdhar,
                                        footerNote = footerNote
                                    )
                                    if (uri != null) {
                                        Toast.makeText(context, "PDF Saved: Invoice_$invoiceNoLabel.pdf", Toast.LENGTH_SHORT).show()
                                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(uri, "application/pdf")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.safeStartActivity(
                                            intent = viewIntent,
                                            fallbackChooserTitle = strings.invoiceDownloadBtn,
                                            onUnavailable = {
                                                val shareFallback = Intent(Intent.ACTION_SEND).apply {
                                                    type = "application/pdf"
                                                    putExtra(Intent.EXTRA_STREAM, uri)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.safeStartActivity(
                                                    intent = shareFallback,
                                                    fallbackChooserTitle = strings.invoiceDownloadBtn
                                                )
                                            }
                                        )
                                    }
                                }
                            )
                            InvoiceActionCircle(
                                icon = Icons.Default.Share,
                                label = strings.invoiceShareWaBtn,
                                tint = Color.White,
                                bgColor = WhatsAppGreen,
                                testTag = "invoice_whatsapp_button",
                                onClick = {
                                    val uri = generateInvoicePdfUri(
                                        context = context,
                                        template = selectedTemplate,
                                        accentColorHex = storeTaxConfig.invoiceThemeColorHex,
                                        invoiceNo = invoiceNoLabel,
                                        dateText = dateText,
                                        merchantProfile = merchantProfile,
                                        customerName = customerDisplayName,
                                        customerPhone = customerPhoneDisplay,
                                        customerGstin = customerGstinDisplay,
                                        taxRecord = effectiveTaxRecord,
                                        totalAmount = tx.amount,
                                        isUdhar = isUdhar,
                                        footerNote = footerNote
                                    )
                                    val shareSummary = buildString {
                                        appendLine("TAX INVOICE #$invoiceNoLabel")
                                        appendLine("Date: $dateText")
                                        appendLine("Customer: $customerDisplayName")
                                        if (effectiveTaxRecord.totalGstAmount > 0.0) {
                                            appendLine("Taxable: ${EnglishFormatters.decimalAmount(effectiveTaxRecord.taxableAmount)}")
                                            appendLine("GST: ${EnglishFormatters.decimalAmount(effectiveTaxRecord.totalGstAmount)}")
                                        }
                                        appendLine("Total: ${EnglishFormatters.intAmount(tx.amount)}")
                                    }
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        if (uri != null) {
                                            type = "application/pdf"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        } else {
                                            type = "text/plain"
                                        }
                                        putExtra(Intent.EXTRA_TEXT, shareSummary)
                                    }
                                    val waIntent = Intent(sendIntent).apply { setPackage("com.whatsapp") }
                                    context.safeStartActivity(
                                        intent = waIntent,
                                        onUnavailable = {
                                            context.safeStartActivity(
                                                intent = sendIntent,
                                                fallbackChooserTitle = strings.invoiceShareWaBtn
                                            )
                                        }
                                    )
                                }
                            )
                        }

                        // Bottom CREATE NEW + DONE Row (extra 8dp bottom safety clearance)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onCreateNewBill()
                                },
                                colors = appOutlinedButtonColors(contentColor = InvoiceHeaderBlue, containerColor = Color.White),
                                border = BorderStroke(1.5.dp, InvoiceHeaderBlue),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("invoice_create_new_button")
                            ) {
                                Text(
                                    text = strings.invoiceCreateNewBtn,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    maxLines = 1
                                )
                            }
                            Button(
                                onClick = onDismiss,
                                colors = appFilledButtonColors(containerColor = InvoiceHeaderBlue),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("invoice_done_button")
                            ) {
                                Text(
                                    text = strings.invoiceDoneBtn,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditModal) {
        EditInvoiceDetailsDialog(
            initialInvoiceNo = invoiceNoLabel,
            initialCustomerGstin = customerGstinDisplay,
            onDismiss = { showEditModal = false },
            onSave = { newInvNo, newGstin ->
                onUpdateTaxRecord(
                    tx,
                    effectiveTaxRecord.copy(
                        invoiceNumber = newInvNo.trim().ifBlank { invoiceNoLabel },
                        customerGstin = newGstin.trim().uppercase(Locale.ENGLISH)
                    )
                )
                showEditModal = false
            }
        )
    }
}

@Composable
private fun PremiumInvoicePaper(
    accentColor: Color,
    merchantProfile: MerchantProfile,
    invoiceNo: String,
    dateText: String,
    customerName: String,
    customerPhone: String,
    customerGstin: String,
    taxRecord: TransactionTaxRecord,
    totalAmount: Double,
    isUdhar: Boolean,
    footerNote: String
) {
    val strings = LocalAppStrings.current
    val addressText = merchantProfile.shopAddress.trim().ifBlank { strings.appName }
    val phoneText = merchantProfile.mobileNumber.trim()
    val gstinText = merchantProfile.gstNumber.trim()

    Card(
        shape = RoundedCornerShape(6.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Colored Stripe
            Box(modifier = Modifier.fillMaxWidth().height(5.dp).background(accentColor))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header: Never render storeName per user privacy/business banner rule
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1.2f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(accentColor)
                            ) {
                                Text("T", color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp)
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "TAX INVOICE",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = TextPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = addressText.toEnglishDigits(),
                            fontSize = 11.sp,
                            color = TextSecondary,
                            lineHeight = 14.sp
                        )
                        if (phoneText.isNotBlank()) {
                            Text(
                                text = "Phone: $phoneText".toEnglishDigits(),
                                fontSize = 11.sp,
                                fontStyle = FontStyle.Italic,
                                color = TextSecondary
                            )
                        }
                        if (gstinText.isNotBlank()) {
                            Text(
                                text = "GSTIN: ${gstinText.uppercase(Locale.ENGLISH)}".toEnglishDigits(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary
                            )
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.weight(0.9f)
                    ) {
                        Text(
                            text = "Invoice No.$invoiceNo".toEnglishDigits(),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            color = TextPrimary,
                            textAlign = TextAlign.End
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Invoice Date: $dateText".toEnglishDigits(),
                            fontSize = 11.sp,
                            color = TextSecondary,
                            textAlign = TextAlign.End
                        )
                    }
                }

                // Bill and Ship To + PAID/UDHAR Stamp + Total Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, accentColor.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.03f))
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1.2f)) {
                            Text(
                                text = strings.invoiceBillShipTo,
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = customerName,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.5.sp,
                                color = TextPrimary
                            )
                            if (customerPhone.isNotBlank()) {
                                Text(
                                    text = "Phone: $customerPhone".toEnglishDigits(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary
                                )
                            }
                            Text(
                                text = "GSTIN: $customerGstin".toEnglishDigits(),
                                fontSize = 10.5.sp,
                                fontStyle = FontStyle.Italic,
                                color = TextSecondary
                            )
                        }

                        // PAID / UDHAR Stamp
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .rotate(-12f)
                                .size(56.dp)
                                .clip(CircleShape)
                                .border(
                                    2.dp,
                                    if (isUdhar) Color(0xFFD97706) else Color(0xFF16A34A),
                                    CircleShape
                                )
                                .background(
                                    if (isUdhar) Color(0xFFFEF3C7).copy(alpha = 0.55f)
                                    else Color(0xFFDCFCE7).copy(alpha = 0.55f)
                                )
                        ) {
                            Text(
                                text = if (isUdhar) strings.invoiceUdharStamp else strings.invoicePaidStamp,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = if (isUdhar) Color(0xFFB45309) else AccentGreenDark
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = strings.invoiceTotalAmount,
                                fontSize = 10.5.sp,
                                color = TextSecondary
                            )
                            Text(
                                text = EnglishFormatters.format("%.0f", totalAmount),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                color = TextPrimary
                            )
                            Text(
                                text = TaxCalculator.amountToEnglishWords(totalAmount),
                                fontSize = 9.5.sp,
                                fontStyle = FontStyle.Italic,
                                color = TextSecondary,
                                textAlign = TextAlign.End,
                                lineHeight = 12.sp
                            )
                        }
                    }
                }

                // Itemized Table
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("#", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.width(18.dp))
                        Text("Item Details", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1.6f))
                        Text("HSN/GST", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(0.8f), textAlign = TextAlign.Center)
                        Text("Qty", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(0.5f), textAlign = TextAlign.End)
                        Text("Rate", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(0.7f), textAlign = TextAlign.End)
                        Text("Total", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(0.8f), textAlign = TextAlign.End)
                    }
                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    taxRecord.itemLines.forEachIndexed { idx, line ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${idx + 1}", fontSize = 10.sp, color = TextSecondary, modifier = Modifier.width(18.dp))
                            Text(
                                text = line.name.toEnglishDigits(),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary,
                                modifier = Modifier.weight(1.6f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    if (line.hsnCode.isNotBlank()) append(line.hsnCode)
                                    if (line.gstPercent > 0.0) {
                                        if (isNotEmpty()) append("\n")
                                        append(GstTaxCatalog.formatRate(line.gstPercent))
                                    }
                                    if (isEmpty()) append("-")
                                }.toEnglishDigits(),
                                fontSize = 9.5.sp,
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(0.8f)
                            )
                            Text(
                                text = BillItemsCodec.formatQuantityWithSubUnit(line.quantity, line.unit).toEnglishDigits(),
                                fontSize = 9.sp,
                                color = TextPrimary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.75f)
                            )
                            Text(
                                text = BillItemsCodec.formatNumber(line.unitRate).toEnglishDigits(),
                                fontSize = 10.sp,
                                color = TextPrimary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.7f)
                            )
                            Text(
                                text = EnglishFormatters.format("%.0f", line.lineTotalWithTax),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.8f)
                            )
                        }
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                    }

                    // Subtotal / Tax Breakdown Bar
                    Surface(color = Color(0xFFF1F5F9), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Taxable Value",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = "₹${BillItemsCodec.formatNumber(taxRecord.taxableAmount)}".toEnglishDigits(),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        }
                    }

                    if (taxRecord.totalGstAmount > 0.0) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (taxRecord.isInterState) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("IGST", fontSize = 10.5.sp, color = TextSecondary)
                                    Text("₹${BillItemsCodec.formatNumber(taxRecord.igstAmount)}".toEnglishDigits(), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("CGST", fontSize = 10.5.sp, color = TextSecondary)
                                    Text("₹${BillItemsCodec.formatNumber(taxRecord.cgstAmount)}".toEnglishDigits(), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("SGST / UT GST", fontSize = 10.5.sp, color = TextSecondary)
                                    Text("₹${BillItemsCodec.formatNumber(taxRecord.sgstAmount)}".toEnglishDigits(), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                }
                            }
                        }
                    }
                }

                // Total Box & Words
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accentColor.copy(alpha = 0.04f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Text(text = strings.invoiceTotalAmount, fontSize = 12.sp, color = TextSecondary)
                        Text(
                            text = EnglishFormatters.format("%.0f", totalAmount),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            color = TextPrimary
                        )
                        Text(
                            text = TaxCalculator.amountToEnglishWords(totalAmount),
                            fontSize = 10.5.sp,
                            fontStyle = FontStyle.Italic,
                            color = TextSecondary
                        )
                    }
                }

                Text(
                    text = strings.invoiceDigitallyCreatedNote,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = strings.invoiceAuthorisedSign,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = footerNote.toEnglishDigits(),
                    fontSize = 10.5.sp,
                    color = TextPrimary
                )
            }

            // Bottom Colored Stripe
            Box(modifier = Modifier.fillMaxWidth().height(5.dp).background(accentColor))
        }
    }
}

@Composable
private fun ThermalInvoicePaper(
    merchantProfile: MerchantProfile,
    invoiceNo: String,
    dateText: String,
    customerName: String,
    customerPhone: String,
    customerGstin: String,
    taxRecord: TransactionTaxRecord,
    totalAmount: Double,
    isUdhar: Boolean
) {
    Column(horizontalAlignment = Alignment.End) {
        Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xFF6B7280),
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            Text(
                text = "Basic (2 Inch)",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
        Card(
            shape = RoundedCornerShape(2.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 280.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "TAX INVOICE",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                if (merchantProfile.shopAddress.isNotBlank()) {
                    Text(
                        text = merchantProfile.shopAddress.uppercase(Locale.ENGLISH).toEnglishDigits(),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (merchantProfile.mobileNumber.isNotBlank()) {
                    Text(
                        text = "PHONE: ${merchantProfile.mobileNumber}".toEnglishDigits(),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (merchantProfile.gstNumber.isNotBlank()) {
                    Text(
                        text = "GSTIN: ${merchantProfile.gstNumber.uppercase(Locale.ENGLISH)}".toEnglishDigits(),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalDivider(color = Color(0xFF94A3B8))

                Text("BILL AND SHIP TO", fontFamily = FontFamily.Monospace, fontSize = 9.5.sp, color = TextPrimary)
                Text(customerName, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                if (customerPhone.isNotBlank()) {
                    Text("Phone: $customerPhone".toEnglishDigits(), fontFamily = FontFamily.Monospace, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                }
                Text("GSTIN: $customerGstin".toEnglishDigits(), fontFamily = FontFamily.Monospace, fontSize = 9.sp, fontStyle = FontStyle.Italic, color = TextSecondary)

                HorizontalDivider(color = Color(0xFF94A3B8))

                Text(
                    text = "Sale Bill\nInvoice No.$invoiceNo\nInvoice Date: $dateText".toEnglishDigits(),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    textAlign = TextAlign.Center,
                    color = TextPrimary,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(color = Color(0xFF94A3B8))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Item", fontFamily = FontFamily.Monospace, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.5f))
                    Text("Qty", fontFamily = FontFamily.Monospace, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.6f), textAlign = TextAlign.Center)
                    Text("Amount", fontFamily = FontFamily.Monospace, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
                }

                taxRecord.itemLines.forEach { line ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = if (line.gstPercent > 0.0) "${line.name} (${GstTaxCatalog.formatRate(line.gstPercent)})" else line.name,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            modifier = Modifier.weight(1.5f),
                            maxLines = 2
                        )
                        Text(
                            BillingUnitCatalog.formatCompactPrintQtyWithUnit(line.quantity, line.unit).toEnglishDigits(),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.5.sp,
                            modifier = Modifier.weight(0.75f),
                            textAlign = TextAlign.Center
                        )
                        Text(EnglishFormatters.format("%.0f", line.lineTotalWithTax), fontFamily = FontFamily.Monospace, fontSize = 9.sp, modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
                    }
                }

                if (taxRecord.totalGstAmount > 0.0) {
                    Text(
                        text = if (taxRecord.isInterState) {
                            "IGST: ₹${BillItemsCodec.formatNumber(taxRecord.igstAmount)}"
                        } else {
                            "CGST: ₹${BillItemsCodec.formatNumber(taxRecord.cgstAmount)} | SGST: ₹${BillItemsCodec.formatNumber(taxRecord.sgstAmount)}"
                        }.toEnglishDigits(),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.5.sp,
                        color = TextSecondary,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Net Amount ${EnglishFormatters.format("%.0f", totalAmount)}",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(color = Color(0xFF94A3B8))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (isUdhar) "UDHAR  ₹${EnglishFormatters.format("%.0f", totalAmount)}"
                            else "RECEIVED  ₹${EnglishFormatters.format("%.0f", totalAmount)}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp,
                            color = TextPrimary
                        )
                        Text(
                            text = "Balance  ${if (isUdhar) EnglishFormatters.format("%.2f", totalAmount) else "0.00"}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                }
                HorizontalDivider(color = Color(0xFF94A3B8))
            }
        }
    }
}

@Composable
private fun BasicInvoicePaper(
    merchantProfile: MerchantProfile,
    invoiceNo: String,
    dateText: String,
    customerName: String,
    customerPhone: String,
    customerGstin: String,
    taxRecord: TransactionTaxRecord,
    totalAmount: Double,
    isUdhar: Boolean,
    footerNote: String
) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = Color.White,
        border = BorderStroke(1.5.dp, Color(0xFF1E293B)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("TAX INVOICE", fontWeight = FontWeight.Black, fontSize = 15.sp, color = TextPrimary)
                    if (merchantProfile.shopAddress.isNotBlank()) {
                        Text(merchantProfile.shopAddress.toEnglishDigits(), fontSize = 11.sp, color = TextSecondary)
                    }
                    if (merchantProfile.mobileNumber.isNotBlank()) {
                        Text("Phone: ${merchantProfile.mobileNumber}".toEnglishDigits(), fontSize = 11.sp, color = TextSecondary)
                    }
                    if (merchantProfile.gstNumber.isNotBlank()) {
                        Text("GSTIN: ${merchantProfile.gstNumber}".toEnglishDigits(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Invoice #$invoiceNo".toEnglishDigits(), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                    Text("Date: $dateText".toEnglishDigits(), fontSize = 11.sp, color = TextSecondary)
                    Text(if (isUdhar) "UDHAR" else "PAID", fontSize = 11.sp, fontWeight = FontWeight.Black, color = if (isUdhar) Color(0xFFB45309) else AccentGreenDark)
                }
            }

            HorizontalDivider(color = TextPrimary)

            Text("Bill To: $customerName ${if (customerPhone.isNotBlank()) "• $customerPhone" else ""}".toEnglishDigits(), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            if (customerGstin.isNotBlank()) {
                Text("Customer GSTIN: $customerGstin".toEnglishDigits(), fontSize = 11.sp, color = TextSecondary)
            }

            HorizontalDivider(color = Color(0xFFCBD5E1))

            taxRecord.itemLines.forEachIndexed { idx, line ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "${idx + 1}. ${line.name} x ${BillItemsCodec.formatQuantityWithSubUnit(line.quantity, line.unit)}".toEnglishDigits(),
                        fontSize = 11.sp,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (line.gstPercent > 0.0) {
                        Text(
                            text = "${GstTaxCatalog.formatRate(line.gstPercent)} ",
                            fontSize = 10.sp,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = EnglishFormatters.intAmount(line.lineTotalWithTax),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }
            }

            HorizontalDivider(color = TextPrimary)

            if (taxRecord.totalGstAmount > 0.0) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Taxable: ${EnglishFormatters.decimalAmount(taxRecord.taxableAmount)}", fontSize = 10.5.sp, color = TextSecondary)
                    Text("Total GST: ${EnglishFormatters.decimalAmount(taxRecord.totalGstAmount)}", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Total Amount", fontWeight = FontWeight.Black, fontSize = 14.sp, color = TextPrimary)
                Text(EnglishFormatters.intAmount(totalAmount), fontWeight = FontWeight.Black, fontSize = 15.sp, color = TextPrimary)
            }
            Text(
                text = TaxCalculator.amountToEnglishWords(totalAmount),
                fontSize = 10.sp,
                fontStyle = FontStyle.Italic,
                color = TextSecondary
            )
            Text(text = footerNote.toEnglishDigits(), fontSize = 10.sp, color = TextSecondary)
        }
    }
}

@Composable
private fun TemplateChipButton(
    label: String,
    badgeText: String?,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color.White,
            border = BorderStroke(
                width = if (isSelected) 1.8.dp else 1.dp,
                color = if (isSelected) InvoiceHeaderBlue else Color(0xFFD1D5DB)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .height(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = label,
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) InvoiceHeaderBlue else TextPrimary
                )
            }
        }
        if (badgeText != null) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xFFDC2626),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-4).dp, y = 0.dp)
            ) {
                Text(
                    text = badgeText,
                    color = Color.White,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun InvoiceActionCircle(
    icon: ImageVector,
    label: String,
    tint: Color,
    bgColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(bgColor)
                .border(1.dp, tint.copy(alpha = 0.25f), CircleShape)
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = InvoiceHeaderBlue,
            textAlign = TextAlign.Center,
            lineHeight = 13.sp,
            maxLines = 2
        )
    }
}

@Composable
private fun EditInvoiceDetailsDialog(
    initialInvoiceNo: String,
    initialCustomerGstin: String,
    onDismiss: () -> Unit,
    onSave: (invoiceNo: String, customerGstin: String) -> Unit
) {
    val strings = LocalAppStrings.current
    var invNo by remember { mutableStateOf(initialInvoiceNo) }
    var custGstin by remember { mutableStateOf(initialCustomerGstin) }
    val fieldColors = appOutlinedTextFieldColors()

    SafeModalCardDialog(
        onDismissRequest = onDismiss,
        maxWidth = 520.dp
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            modifier = Modifier.fillMaxWidth()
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
                    Text(
                        text = "${strings.edit} ${strings.invoiceTitlePrefix}",
                        fontWeight = FontWeight.Black,
                        fontSize = 16.sp,
                        color = BrandTealDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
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
                    OutlinedTextField(
                        value = invNo,
                        onValueChange = { invNo = it },
                        label = { Text("${strings.invoiceTitlePrefix} No.") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = custGstin,
                        onValueChange = { custGstin = it.uppercase(Locale.ENGLISH) },
                        label = { Text(strings.contactGstLabel) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Pinned Footer
                HorizontalDivider(color = Color(0xFFE2E8F0))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp)
                ) {
                    Button(
                        onClick = { onSave(invNo, custGstin) },
                        colors = appFilledButtonColors(InvoiceHeaderBlue),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = strings.save,
                            color = Color.White,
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

private val activePrintWebViews = mutableSetOf<WebView>()

private fun colorHexCss(colorHex: Long): String =
    String.format(Locale.ENGLISH, "#%06X", (colorHex and 0xFFFFFFL))

private fun colorRgbaCss(colorHex: Long, alpha: Double): String {
    val r = ((colorHex shr 16) and 0xFFL).toInt()
    val g = ((colorHex shr 8) and 0xFFL).toInt()
    val b = (colorHex and 0xFFL).toInt()
    return String.format(Locale.ENGLISH, "rgba(%d,%d,%d,%.2f)", r, g, b, alpha)
}

private fun argbWithAlpha(colorHex: Long, alpha: Int): Int {
    val rgb = (colorHex and 0xFFFFFFL).toInt()
    return ((alpha.coerceIn(0, 255)) shl 24) or rgb
}

private fun wrapCanvasText(text: String, paint: Paint, maxWidth: Float): List<String> {
    if (text.isBlank()) return emptyList()
    val words = text.trim().split(Regex("\\s+"))
    val lines = mutableListOf<String>()
    var current = StringBuilder()
    for (word in words) {
        val candidate = if (current.isEmpty()) word else "$current $word"
        if (paint.measureText(candidate) <= maxWidth) {
            current = StringBuilder(candidate)
        } else {
            if (current.isNotEmpty()) lines.add(current.toString())
            current = StringBuilder(word)
        }
    }
    if (current.isNotEmpty()) lines.add(current.toString())
    return lines
}

internal fun generateInvoicePdfFile(
    context: Context,
    template: String = "PREMIUM",
    accentColorHex: Long = 0xFFDC2626L,
    invoiceNo: String,
    dateText: String,
    merchantProfile: MerchantProfile,
    customerName: String,
    customerPhone: String,
    customerGstin: String,
    taxRecord: TransactionTaxRecord,
    totalAmount: Double,
    isUdhar: Boolean,
    footerNote: String
): File {
    val doc = PdfDocument()
    try {
        when (template.uppercase(Locale.ENGLISH)) {
            "THERMAL" -> drawThermalInvoicePdf(
                doc = doc,
                invoiceNo = invoiceNo,
                dateText = dateText,
                merchantProfile = merchantProfile,
                customerName = customerName,
                customerPhone = customerPhone,
                customerGstin = customerGstin,
                taxRecord = taxRecord,
                totalAmount = totalAmount,
                isUdhar = isUdhar
            )
            "BASIC" -> drawBasicInvoicePdf(
                doc = doc,
                invoiceNo = invoiceNo,
                dateText = dateText,
                merchantProfile = merchantProfile,
                customerName = customerName,
                customerPhone = customerPhone,
                customerGstin = customerGstin,
                taxRecord = taxRecord,
                totalAmount = totalAmount,
                isUdhar = isUdhar,
                footerNote = footerNote
            )
            else -> drawPremiumInvoicePdf(
                doc = doc,
                accentColorHex = accentColorHex,
                invoiceNo = invoiceNo,
                dateText = dateText,
                merchantProfile = merchantProfile,
                customerName = customerName,
                customerPhone = customerPhone,
                customerGstin = customerGstin,
                taxRecord = taxRecord,
                totalAmount = totalAmount,
                isUdhar = isUdhar,
                footerNote = footerNote
            )
        }

        val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
        val safeName = invoiceNo.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val suffix = template.uppercase(Locale.ENGLISH)
        val file = File(dir, "Invoice_${suffix}_$safeName.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        return file
    } finally {
        doc.close()
    }
}

internal fun generateInvoicePdfUri(
    context: Context,
    template: String = "PREMIUM",
    accentColorHex: Long = 0xFFDC2626L,
    invoiceNo: String,
    dateText: String,
    merchantProfile: MerchantProfile,
    customerName: String,
    customerPhone: String,
    customerGstin: String,
    taxRecord: TransactionTaxRecord,
    totalAmount: Double,
    isUdhar: Boolean,
    footerNote: String
): Uri? {
    return runCatching {
        val file = generateInvoicePdfFile(
            context = context,
            template = template,
            accentColorHex = accentColorHex,
            invoiceNo = invoiceNo,
            dateText = dateText,
            merchantProfile = merchantProfile,
            customerName = customerName,
            customerPhone = customerPhone,
            customerGstin = customerGstin,
            taxRecord = taxRecord,
            totalAmount = totalAmount,
            isUdhar = isUdhar,
            footerNote = footerNote
        )
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()
}

private fun drawPremiumInvoicePdf(
    doc: PdfDocument,
    accentColorHex: Long,
    invoiceNo: String,
    dateText: String,
    merchantProfile: MerchantProfile,
    customerName: String,
    customerPhone: String,
    customerGstin: String,
    taxRecord: TransactionTaxRecord,
    totalAmount: Double,
    isUdhar: Boolean,
    footerNote: String
) {
    val pageW = 595
    val pageH = 842
    val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, 1).create())
    drawPremiumInvoiceCanvas(
        c = page.canvas,
        pageW = pageW,
        pageH = pageH,
        accentColorHex = accentColorHex,
        invoiceNo = invoiceNo,
        dateText = dateText,
        merchantProfile = merchantProfile,
        customerName = customerName,
        customerPhone = customerPhone,
        customerGstin = customerGstin,
        taxRecord = taxRecord,
        totalAmount = totalAmount,
        isUdhar = isUdhar,
        footerNote = footerNote
    )
    doc.finishPage(page)
}

internal fun drawPremiumInvoiceCanvas(
    c: Canvas,
    pageW: Int = 595,
    pageH: Int = 842,
    accentColorHex: Long,
    invoiceNo: String,
    dateText: String,
    merchantProfile: MerchantProfile,
    customerName: String,
    customerPhone: String,
    customerGstin: String,
    taxRecord: TransactionTaxRecord,
    totalAmount: Double,
    isUdhar: Boolean,
    footerNote: String
) {

    val accentSolid = argbWithAlpha(accentColorHex, 255)
    val accentTintFill = argbWithAlpha(accentColorHex, 14)
    val accentBorderStroke = argbWithAlpha(accentColorHex, 75)

    val cardLeft = 24f
    val cardRight = pageW - 24f
    val cardTop = 24f
    val cardBottom = pageH - 24f

    // Outer white card border
    val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
        color = android.graphics.Color.parseColor("#E2E8F0")
    }
    c.drawRoundRect(RectF(cardLeft, cardTop, cardRight, cardBottom), 8f, 8f, cardBorderPaint)

    // Top Colored Accent Bar
    val accentFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = accentSolid
    }
    c.drawRect(cardLeft, cardTop, cardRight, cardTop + 8f, accentFillPaint)

    val padL = 42f
    val padR = pageW - 42f

    val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 15f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#0F172A")
        textSize = 17f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#0F172A")
        textSize = 11f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val boldRightPaint = Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#475569")
        textSize = 10.5f
    }
    val textRightPaint = Paint(textPaint).apply { textAlign = Paint.Align.RIGHT }
    val italicPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#475569")
        textSize = 10f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
    }
    val italicRightPaint = Paint(italicPaint).apply { textAlign = Paint.Align.RIGHT }
    val bigTotalRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#0F172A")
        textSize = 23f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
    }

    // Header Row: "T" badge + TAX INVOICE (Never display storeName)
    var y = cardTop + 26f
    c.drawRoundRect(RectF(padL, y, padL + 24f, y + 24f), 4f, 4f, accentFillPaint)
    c.drawText("T", padL + 12f, y + 17.5f, badgeTextPaint)
    c.drawText("TAX INVOICE", padL + 32f, y + 18f, headingPaint)

    c.drawText("Invoice No.$invoiceNo".toEnglishDigits(), padR, y + 16f, Paint(headingPaint).apply {
        textSize = 15f
        textAlign = Paint.Align.RIGHT
    })
    c.drawText("Invoice Date: $dateText".toEnglishDigits(), padR, y + 32f, textRightPaint)

    var leftY = y + 38f
    val addressText = merchantProfile.shopAddress.trim().ifBlank { "MyPay" }.toEnglishDigits()
    wrapCanvasText(addressText, textPaint, 290f).take(2).forEach { line ->
        c.drawText(line, padL, leftY, textPaint)
        leftY += 14f
    }
    if (merchantProfile.mobileNumber.isNotBlank()) {
        c.drawText("Phone: ${merchantProfile.mobileNumber}".toEnglishDigits(), padL, leftY, italicPaint)
        leftY += 14f
    }
    if (merchantProfile.gstNumber.isNotBlank()) {
        c.drawText("GSTIN: ${merchantProfile.gstNumber.uppercase(Locale.ENGLISH)}".toEnglishDigits(), padL, leftY, boldPaint)
        leftY += 14f
    }

    // Bill and Ship To + Rotated PAID/UDHAR Stamp + Total Box
    y = maxOf(leftY + 10f, cardTop + 106f)
    val billBoxH = 100f
    val billBoxRect = RectF(padL, y, padR, y + billBoxH)
    c.drawRoundRect(billBoxRect, 9f, 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = accentTintFill
    })
    c.drawRoundRect(billBoxRect, 9f, 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f
        color = accentBorderStroke
    })

    var custY = y + 20f
    c.drawText("Bill and Ship To", padL + 14f, custY, textPaint)
    custY += 17f
    c.drawText(customerName.take(30).toEnglishDigits(), padL + 14f, custY, Paint(boldPaint).apply { textSize = 13f })
    custY += 16f
    if (customerPhone.isNotBlank()) {
        c.drawText("Phone: $customerPhone".toEnglishDigits(), padL + 14f, custY, boldPaint)
        custY += 15f
    }
    c.drawText("GSTIN: $customerGstin".toEnglishDigits(), padL + 14f, custY, italicPaint)

    // Rotated PAID / UDHAR circular stamp
    val stampCx = (padL + padR) / 2f + 16f
    val stampCy = y + billBoxH / 2f
    val stampBorderColor = if (isUdhar) android.graphics.Color.parseColor("#D97706") else android.graphics.Color.parseColor("#16A34A")
    val stampBgColor = if (isUdhar) android.graphics.Color.parseColor("#88FEF3C7") else android.graphics.Color.parseColor("#88DCFCE7")
    val stampTextColor = if (isUdhar) android.graphics.Color.parseColor("#B45309") else android.graphics.Color.parseColor("#15803D")
    c.save()
    c.rotate(-12f, stampCx, stampCy)
    c.drawCircle(stampCx, stampCy, 32f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = stampBgColor
    })
    c.drawCircle(stampCx, stampCy, 32f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
        color = stampBorderColor
    })
    c.drawCircle(stampCx, stampCy, 26f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
        pathEffect = DashPathEffect(floatArrayOf(3f, 3f), 0f)
        color = stampBorderColor
    })
    c.drawText(
        if (isUdhar) "UDHAR" else "PAID",
        stampCx,
        stampCy + 5f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampTextColor
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    )
    c.restore()

    // Right side of Bill Box: Total amount + words
    val amountWords = TaxCalculator.amountToEnglishWords(totalAmount)
    c.drawText("Total amount", padR - 14f, y + 22f, textRightPaint)
    c.drawText(EnglishFormatters.format("%.0f", totalAmount), padR - 14f, y + 48f, bigTotalRightPaint)
    var wordY = y + 65f
    wrapCanvasText(amountWords, italicPaint, 165f).take(2).forEach { line ->
        c.drawText(line, padR - 14f, wordY, italicRightPaint)
        wordY += 13f
    }

    // Itemized Table
    y += billBoxH + 22f
    val colIdx = padL + 4f
    val colItem = padL + 26f
    val colHsn = padL + 240f
    val colQty = padL + 335f
    val colRate = padL + 415f
    val colTotal = padR - 4f

    c.drawText("#", colIdx, y, boldPaint)
    c.drawText("Item Details", colItem, y, boldPaint)
    c.drawText("HSN/GST", colHsn, y, boldPaint)
    c.drawText("Qty", colQty, y, boldRightPaint)
    c.drawText("Rate", colRate, y, boldRightPaint)
    c.drawText("Total", colTotal, y, boldRightPaint)
    y += 8f
    val dividerPaint = Paint().apply {
        color = android.graphics.Color.parseColor("#CBD5E1")
        strokeWidth = 1f
    }
    val lightDividerPaint = Paint().apply {
        color = android.graphics.Color.parseColor("#F1F5F9")
        strokeWidth = 1f
    }
    c.drawLine(padL, y, padR, y, dividerPaint)
    y += 16f

    taxRecord.itemLines.take(18).forEachIndexed { idx, line ->
        c.drawText("${idx + 1}", colIdx, y, textPaint)
        c.drawText(line.name.take(32).toEnglishDigits(), colItem, y, boldPaint)
        val hsnGst = listOfNotNull(
            line.hsnCode.takeIf { it.isNotBlank() },
            if (line.gstPercent > 0.0) GstTaxCatalog.formatRate(line.gstPercent) else null
        ).joinToString(" / ").ifBlank { "-" }
        c.drawText(hsnGst.toEnglishDigits(), colHsn, y, textPaint)
        c.drawText(BillItemsCodec.formatQuantityWithSubUnit(line.quantity, line.unit).toEnglishDigits(), colQty, y, textRightPaint)
        c.drawText(BillItemsCodec.formatNumber(line.unitRate).toEnglishDigits(), colRate, y, textRightPaint)
        c.drawText(EnglishFormatters.format("%.0f", line.lineTotalWithTax), colTotal, y, boldRightPaint)
        y += 8f
        c.drawLine(padL, y, padR, y, lightDividerPaint)
        y += 15f
    }

    // Taxable Value shaded bar
    val barTop = y - 6f
    c.drawRect(padL, barTop, padR, barTop + 24f, Paint().apply {
        style = Paint.Style.FILL
        color = android.graphics.Color.parseColor("#F1F5F9")
    })
    c.drawText("Taxable Value", padL + 10f, barTop + 16f, boldPaint)
    c.drawText("₹${BillItemsCodec.formatNumber(taxRecord.taxableAmount)}".toEnglishDigits(), padR - 10f, barTop + 16f, boldRightPaint)
    y = barTop + 36f

    // GST Breakdown
    if (taxRecord.totalGstAmount > 0.0) {
        if (taxRecord.isInterState) {
            c.drawText("IGST", padL + 10f, y, textPaint)
            c.drawText("₹${BillItemsCodec.formatNumber(taxRecord.igstAmount)}".toEnglishDigits(), padR - 10f, y, boldRightPaint)
            y += 16f
        } else {
            c.drawText("CGST", padL + 10f, y, textPaint)
            c.drawText("₹${BillItemsCodec.formatNumber(taxRecord.cgstAmount)}".toEnglishDigits(), padR - 10f, y, boldRightPaint)
            y += 16f
            c.drawText("SGST / UT GST", padL + 10f, y, textPaint)
            c.drawText("₹${BillItemsCodec.formatNumber(taxRecord.sgstAmount)}".toEnglishDigits(), padR - 10f, y, boldRightPaint)
            y += 16f
        }
    }

    // Tinted Bottom Total Box
    y += 6f
    val totalBoxH = 74f
    val totalBoxRect = RectF(padL, y, padR, y + totalBoxH)
    c.drawRoundRect(totalBoxRect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = accentTintFill
    })
    c.drawText("Total amount", padR - 14f, y + 20f, textRightPaint)
    c.drawText(EnglishFormatters.format("%.0f", totalAmount), padR - 14f, y + 46f, bigTotalRightPaint)
    c.drawText(amountWords, padR - 14f, y + 63f, italicRightPaint)

    // Digitally Created Note, Authorised Signature, Footer
    y = minOf(y + totalBoxH + 26f, cardBottom - 90f)
    c.drawText(
        "~ THIS IS A DIGITALLY CREATED INVOICE ~",
        pageW / 2f,
        y,
        Paint(boldPaint).apply {
            textSize = 10f
            color = android.graphics.Color.parseColor("#64748B")
            textAlign = Paint.Align.CENTER
        }
    )
    y += 32f
    c.drawText("AUTHORISED SIGNATURE", padR, y, boldRightPaint)
    y += 22f
    c.drawText(footerNote.toEnglishDigits(), padL, y, textPaint)

    // Bottom Colored Accent Bar
    c.drawRect(cardLeft, cardBottom - 8f, cardRight, cardBottom, accentFillPaint)
}

private fun drawThermalInvoicePdf(
    doc: PdfDocument,
    invoiceNo: String,
    dateText: String,
    merchantProfile: MerchantProfile,
    customerName: String,
    customerPhone: String,
    customerGstin: String,
    taxRecord: TransactionTaxRecord,
    totalAmount: Double,
    isUdhar: Boolean
) {
    val pageW = 216 // 3 inch / ~58-72mm compact thermal paper
    val estHeight = (330 + taxRecord.itemLines.size * 22).coerceIn(360, 1200)
    val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, estHeight, 1).create())
    drawThermalInvoiceCanvas(
        c = page.canvas,
        pageW = pageW,
        invoiceNo = invoiceNo,
        dateText = dateText,
        merchantProfile = merchantProfile,
        customerName = customerName,
        customerPhone = customerPhone,
        customerGstin = customerGstin,
        taxRecord = taxRecord,
        totalAmount = totalAmount,
        isUdhar = isUdhar
    )
    doc.finishPage(page)
}

internal fun drawThermalInvoiceCanvas(
    c: Canvas,
    pageW: Int = 216,
    invoiceNo: String,
    dateText: String,
    merchantProfile: MerchantProfile,
    customerName: String,
    customerPhone: String,
    customerGstin: String,
    taxRecord: TransactionTaxRecord,
    totalAmount: Double,
    isUdhar: Boolean
) {

    val monoBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textSize = 9.5f
        color = android.graphics.Color.parseColor("#0F172A")
    }
    val monoBoldCenter = Paint(monoBold).apply { textAlign = Paint.Align.CENTER }
    val monoBoldRight = Paint(monoBold).apply { textAlign = Paint.Align.RIGHT }
    val monoReg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        textSize = 8.5f
        color = android.graphics.Color.parseColor("#0F172A")
    }
    val monoCenter = Paint(monoReg).apply { textAlign = Paint.Align.CENTER }
    val monoRight = Paint(monoReg).apply { textAlign = Paint.Align.RIGHT }
    val dashPaint = Paint().apply {
        color = android.graphics.Color.parseColor("#64748B")
        strokeWidth = 0.9f
        pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
    }

    val pad = 12f
    val rightX = pageW - pad
    val cx = pageW / 2f
    var y = 24f

    c.drawText("TAX INVOICE", cx, y, Paint(monoBoldCenter).apply { textSize = 11.5f })
    y += 14f
    if (merchantProfile.shopAddress.isNotBlank()) {
        wrapCanvasText(merchantProfile.shopAddress.uppercase(Locale.ENGLISH).toEnglishDigits(), monoReg, pageW - pad * 2)
            .take(2)
            .forEach { line ->
                c.drawText(line, cx, y, monoCenter)
                y += 11f
            }
    }
    if (merchantProfile.mobileNumber.isNotBlank()) {
        c.drawText("PHONE: ${merchantProfile.mobileNumber}".toEnglishDigits(), cx, y, monoCenter)
        y += 11f
    }
    if (merchantProfile.gstNumber.isNotBlank()) {
        c.drawText("GSTIN: ${merchantProfile.gstNumber.uppercase(Locale.ENGLISH)}".toEnglishDigits(), cx, y, monoCenter)
        y += 11f
    }

    y += 4f
    c.drawLine(pad, y, rightX, y, dashPaint)
    y += 13f

    c.drawText("BILL AND SHIP TO", pad, y, monoReg)
    y += 12f
    c.drawText(customerName.take(26).toEnglishDigits(), pad, y, monoBold)
    y += 12f
    if (customerPhone.isNotBlank()) {
        c.drawText("Phone: $customerPhone".toEnglishDigits(), pad, y, monoBold)
        y += 12f
    }
    c.drawText("GSTIN: $customerGstin".toEnglishDigits(), pad, y, monoReg)
    y += 8f
    c.drawLine(pad, y, rightX, y, dashPaint)
    y += 13f

    c.drawText("Sale Bill", cx, y, monoCenter)
    y += 11f
    c.drawText("Invoice No.$invoiceNo".toEnglishDigits(), cx, y, monoBoldCenter)
    y += 11f
    c.drawText("Invoice Date: $dateText".toEnglishDigits(), cx, y, monoCenter)
    y += 8f
    c.drawLine(pad, y, rightX, y, dashPaint)
    y += 13f

    c.drawText("Item", pad, y, monoBold)
    c.drawText("Qty", pageW - 64f, y, monoBoldRight)
    c.drawText("Amount", rightX, y, monoBoldRight)
    y += 12f

    taxRecord.itemLines.forEach { line ->
        val label = if (line.gstPercent > 0.0) {
            "${line.name} (${GstTaxCatalog.formatRate(line.gstPercent)})"
        } else line.name
        c.drawText(label.take(18).toEnglishDigits(), pad, y, monoReg)
        c.drawText(BillingUnitCatalog.formatCompactPrintQtyWithUnit(line.quantity, line.unit).toEnglishDigits(), pageW - 60f, y, monoRight)
        c.drawText(EnglishFormatters.format("%.0f", line.lineTotalWithTax), rightX, y, monoRight)
        y += 13f
    }

    if (taxRecord.totalGstAmount > 0.0) {
        y += 2f
        val gstLine = if (taxRecord.isInterState) {
            "IGST: ₹${BillItemsCodec.formatNumber(taxRecord.igstAmount)}"
        } else {
            "CGST:₹${BillItemsCodec.formatNumber(taxRecord.cgstAmount)} SGST:₹${BillItemsCodec.formatNumber(taxRecord.sgstAmount)}"
        }.toEnglishDigits()
        c.drawText(gstLine, rightX, y, Paint(monoRight).apply { textSize = 7.5f })
        y += 12f
    }

    y += 4f
    c.drawText("Net Amount ${EnglishFormatters.format("%.0f", totalAmount)}", rightX, y, Paint(monoBoldRight).apply { textSize = 10.5f })
    y += 8f
    c.drawLine(pad, y, rightX, y, dashPaint)
    y += 13f

    val statusText = if (isUdhar) "UDHAR ₹${EnglishFormatters.format("%.0f", totalAmount)}"
    else "RECEIVED ₹${EnglishFormatters.format("%.0f", totalAmount)}"
    c.drawText(statusText, rightX, y, monoRight)
    y += 12f
    c.drawText("Balance ${if (isUdhar) EnglishFormatters.format("%.2f", totalAmount) else "0.00"}", rightX, y, monoBoldRight)
    y += 8f
    c.drawLine(pad, y, rightX, y, dashPaint)
}

private fun drawBasicInvoicePdf(
    doc: PdfDocument,
    invoiceNo: String,
    dateText: String,
    merchantProfile: MerchantProfile,
    customerName: String,
    customerPhone: String,
    customerGstin: String,
    taxRecord: TransactionTaxRecord,
    totalAmount: Double,
    isUdhar: Boolean,
    footerNote: String
) {
    val pageW = 595
    val pageH = 842
    val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, 1).create())
    drawBasicInvoiceCanvas(
        c = page.canvas,
        pageW = pageW,
        pageH = pageH,
        invoiceNo = invoiceNo,
        dateText = dateText,
        merchantProfile = merchantProfile,
        customerName = customerName,
        customerPhone = customerPhone,
        customerGstin = customerGstin,
        taxRecord = taxRecord,
        totalAmount = totalAmount,
        isUdhar = isUdhar,
        footerNote = footerNote
    )
    doc.finishPage(page)
}

internal fun drawBasicInvoiceCanvas(
    c: Canvas,
    pageW: Int = 595,
    pageH: Int = 842,
    invoiceNo: String,
    dateText: String,
    merchantProfile: MerchantProfile,
    customerName: String,
    customerPhone: String,
    customerGstin: String,
    taxRecord: TransactionTaxRecord,
    totalAmount: Double,
    isUdhar: Boolean,
    footerNote: String
) {

    val darkBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
        color = android.graphics.Color.parseColor("#1E293B")
    }
    c.drawRoundRect(RectF(28f, 28f, pageW - 28f, pageH - 28f), 4f, 4f, darkBorder)

    val padL = 46f
    val padR = pageW - 46f
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 16f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = android.graphics.Color.parseColor("#0F172A")
    }
    val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = android.graphics.Color.parseColor("#0F172A")
    }
    val boldRight = Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 10.5f
        color = android.graphics.Color.parseColor("#334155")
    }
    val textRight = Paint(textPaint).apply { textAlign = Paint.Align.RIGHT }
    val italicPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 10f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
        color = android.graphics.Color.parseColor("#475569")
    }
    val darkLine = Paint().apply {
        color = android.graphics.Color.parseColor("#0F172A")
        strokeWidth = 1f
    }
    val lightLine = Paint().apply {
        color = android.graphics.Color.parseColor("#CBD5E1")
        strokeWidth = 0.8f
    }

    var y = 60f
    c.drawText("TAX INVOICE", padL, y, titlePaint)
    c.drawText("Invoice #$invoiceNo".toEnglishDigits(), padR, y, Paint(boldRight).apply { textSize = 13f })
    y += 16f
    if (merchantProfile.shopAddress.isNotBlank()) {
        c.drawText(merchantProfile.shopAddress.take(54).toEnglishDigits(), padL, y, textPaint)
    }
    c.drawText("Date: $dateText".toEnglishDigits(), padR, y, textRight)
    y += 15f
    if (merchantProfile.mobileNumber.isNotBlank()) {
        c.drawText("Phone: ${merchantProfile.mobileNumber}".toEnglishDigits(), padL, y, textPaint)
    }
    c.drawText(if (isUdhar) "UDHAR" else "PAID", padR, y, boldRight)
    y += 15f
    if (merchantProfile.gstNumber.isNotBlank()) {
        c.drawText("GSTIN: ${merchantProfile.gstNumber.uppercase(Locale.ENGLISH)}".toEnglishDigits(), padL, y, boldPaint)
        y += 15f
    }

    y += 6f
    c.drawLine(padL, y, padR, y, darkLine)
    y += 18f

    val billToText = "Bill To: $customerName${if (customerPhone.isNotBlank()) " • $customerPhone" else ""}".toEnglishDigits()
    c.drawText(billToText, padL, y, boldPaint)
    y += 15f
    if (customerGstin.isNotBlank()) {
        c.drawText("Customer GSTIN: $customerGstin".toEnglishDigits(), padL, y, textPaint)
        y += 15f
    }

    y += 6f
    c.drawLine(padL, y, padR, y, lightLine)
    y += 18f

    taxRecord.itemLines.take(24).forEachIndexed { idx, line ->
        val label = "${idx + 1}. ${line.name} x ${BillItemsCodec.formatQuantityWithSubUnit(line.quantity, line.unit)}".toEnglishDigits()
        c.drawText(label.take(56), padL, y, textPaint)
        if (line.gstPercent > 0.0) {
            c.drawText(GstTaxCatalog.formatRate(line.gstPercent).toEnglishDigits(), padR - 86f, y, textRight)
        }
        c.drawText(EnglishFormatters.intAmount(line.lineTotalWithTax), padR, y, boldRight)
        y += 18f
    }

    y += 6f
    c.drawLine(padL, y, padR, y, darkLine)
    y += 18f

    if (taxRecord.totalGstAmount > 0.0) {
        c.drawText("Taxable: ${EnglishFormatters.decimalAmount(taxRecord.taxableAmount)}", padL, y, textPaint)
        c.drawText("Total GST: ${EnglishFormatters.decimalAmount(taxRecord.totalGstAmount)}", padR, y, boldRight)
        y += 18f
    }

    c.drawText("Total Amount", padL, y, Paint(titlePaint).apply { textSize = 14f })
    c.drawText(EnglishFormatters.intAmount(totalAmount), padR, y, Paint(titlePaint).apply {
        textSize = 15f
        textAlign = Paint.Align.RIGHT
    })
    y += 18f
    c.drawText(TaxCalculator.amountToEnglishWords(totalAmount), padL, y, italicPaint)
    y += 22f
    c.drawText(footerNote.toEnglishDigits(), padL, y, textPaint)
}

internal fun buildInvoicePrintHtml(
    template: String,
    accentColorHex: Long,
    invoiceNo: String,
    dateText: String,
    merchantProfile: MerchantProfile,
    customerName: String,
    customerPhone: String,
    customerGstin: String,
    taxRecord: TransactionTaxRecord,
    totalAmount: Double,
    isUdhar: Boolean,
    footerNote: String
): String {
    val addressText = merchantProfile.shopAddress.trim().ifBlank { "MyPay" }.toEnglishDigits()
    val phoneText = merchantProfile.mobileNumber.trim().toEnglishDigits()
    val gstinText = merchantProfile.gstNumber.trim().uppercase(Locale.ENGLISH).toEnglishDigits()
    val safeCustomerName = escapeHtml(customerName.toEnglishDigits())
    val safeCustomerPhone = escapeHtml(customerPhone.toEnglishDigits())
    val safeCustomerGstin = escapeHtml(customerGstin.toEnglishDigits())
    val safeFooter = escapeHtml(footerNote.toEnglishDigits())
    val amountWords = escapeHtml(TaxCalculator.amountToEnglishWords(totalAmount))
    val totalFormatted = EnglishFormatters.format("%.0f", totalAmount)

    return when (template.uppercase(Locale.ENGLISH)) {
        "THERMAL" -> {
            val itemRows = taxRecord.itemLines.joinToString("") { line ->
                val itemName = if (line.gstPercent > 0.0) {
                    "${line.name} (${GstTaxCatalog.formatRate(line.gstPercent)})"
                } else line.name
                """
                <tr>
                    <td style="text-align:left;padding:3px 0;word-break:break-word;">${escapeHtml(itemName.toEnglishDigits())}</td>
                    <td style="text-align:center;padding:3px 4px;white-space:nowrap;">${escapeHtml(BillingUnitCatalog.formatCompactPrintQtyWithUnit(line.quantity, line.unit).toEnglishDigits())}</td>
                    <td style="text-align:right;padding:3px 0;white-space:nowrap;">${EnglishFormatters.format("%.0f", line.lineTotalWithTax)}</td>
                </tr>
                """.trimIndent()
            }
            val gstSummary = if (taxRecord.totalGstAmount > 0.0) {
                val txt = if (taxRecord.isInterState) {
                    "IGST: ₹${BillItemsCodec.formatNumber(taxRecord.igstAmount)}"
                } else {
                    "CGST: ₹${BillItemsCodec.formatNumber(taxRecord.cgstAmount)} | SGST: ₹${BillItemsCodec.formatNumber(taxRecord.sgstAmount)}"
                }.toEnglishDigits()
                """<div style="text-align:right;font-size:9px;color:#334155;margin-top:4px;">${escapeHtml(txt)}</div>"""
            } else ""

            val statusRow = if (isUdhar) "UDHAR ₹$totalFormatted" else "RECEIVED ₹$totalFormatted"
            val balanceRow = if (isUdhar) EnglishFormatters.format("%.2f", totalAmount) else "0.00"

            """
            <!DOCTYPE html>
            <html>
            <head>
            <meta charset="UTF-8"/>
            <style>
                @page { size: 58mm auto; margin: 2mm; }
                * { box-sizing: border-box; -webkit-print-color-adjust: exact !important; print-color-adjust: exact !important; }
                body { font-family: 'Courier New', Courier, monospace; font-size: 10px; color: #0F172A; width: 54mm; margin: 0 auto; padding: 4px; }
                .center { text-align: center; }
                .divider { border-top: 1px dashed #64748B; margin: 6px 0; }
                table { width: 100%; border-collapse: collapse; font-size: 9.5px; }
                th { border-bottom: 1px dashed #64748B; padding: 3px 0; }
            </style>
            </head>
            <body>
                <div class="center" style="font-size:13px;font-weight:900;">TAX INVOICE</div>
                ${if (merchantProfile.shopAddress.isNotBlank()) "<div class='center' style='margin-top:2px;'>${escapeHtml(addressText.uppercase(Locale.ENGLISH))}</div>" else ""}
                ${if (phoneText.isNotBlank()) "<div class='center'>PHONE: ${escapeHtml(phoneText)}</div>" else ""}
                ${if (gstinText.isNotBlank()) "<div class='center'>GSTIN: ${escapeHtml(gstinText)}</div>" else ""}
                <div class="divider"></div>
                <div>BILL AND SHIP TO</div>
                <div style="font-weight:700;">$safeCustomerName</div>
                ${if (safeCustomerPhone.isNotBlank()) "<div style='font-weight:700;'>Phone: $safeCustomerPhone</div>" else ""}
                <div style="font-style:italic;color:#475569;">GSTIN: $safeCustomerGstin</div>
                <div class="divider"></div>
                <div class="center">Sale Bill</div>
                <div class="center" style="font-weight:700;">Invoice No.${escapeHtml(invoiceNo.toEnglishDigits())}</div>
                <div class="center">Invoice Date: ${escapeHtml(dateText.toEnglishDigits())}</div>
                <div class="divider"></div>
                <table>
                    <thead>
                        <tr>
                            <th style="text-align:left;">Item</th>
                            <th style="text-align:center;">Qty</th>
                            <th style="text-align:right;">Amount</th>
                        </tr>
                    </thead>
                    <tbody>$itemRows</tbody>
                </table>
                $gstSummary
                <div style="text-align:right;font-weight:900;font-size:11.5px;margin-top:6px;">Net Amount $totalFormatted</div>
                <div class="divider"></div>
                <div style="text-align:right;">$statusRow</div>
                <div style="text-align:right;font-weight:700;">Balance $balanceRow</div>
                <div class="divider"></div>
                <div class="center" style="font-size:9px;margin-top:4px;">$safeFooter</div>
            </body>
            </html>
            """.trimIndent()
        }

        "BASIC" -> {
            val itemRows = taxRecord.itemLines.mapIndexed { idx, line ->
                val gstLabel = if (line.gstPercent > 0.0) GstTaxCatalog.formatRate(line.gstPercent).toEnglishDigits() else ""
                """
                <tr>
                    <td style="padding:6px 0;border-bottom:1px solid #E2E8F0;">${idx + 1}. ${escapeHtml(line.name.toEnglishDigits())} x ${escapeHtml(BillItemsCodec.formatQuantityWithSubUnit(line.quantity, line.unit).toEnglishDigits())}</td>
                    <td style="padding:6px 8px;border-bottom:1px solid #E2E8F0;text-align:right;color:#475569;">${escapeHtml(gstLabel)}</td>
                    <td style="padding:6px 0;border-bottom:1px solid #E2E8F0;text-align:right;font-weight:700;">${escapeHtml(EnglishFormatters.intAmount(line.lineTotalWithTax))}</td>
                </tr>
                """.trimIndent()
            }.joinToString("")

            val taxRow = if (taxRecord.totalGstAmount > 0.0) {
                """
                <div style="display:flex;justify-content:space-between;font-size:12px;color:#334155;margin-top:8px;">
                    <span>Taxable: ${escapeHtml(EnglishFormatters.decimalAmount(taxRecord.taxableAmount))}</span>
                    <span style="font-weight:700;color:#0F172A;">Total GST: ${escapeHtml(EnglishFormatters.decimalAmount(taxRecord.totalGstAmount))}</span>
                </div>
                """.trimIndent()
            } else ""

            """
            <!DOCTYPE html>
            <html>
            <head>
            <meta charset="UTF-8"/>
            <style>
                @page { size: A4 portrait; margin: 12mm; }
                * { box-sizing: border-box; -webkit-print-color-adjust: exact !important; print-color-adjust: exact !important; }
                body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; color: #0F172A; margin: 0; padding: 12px; }
                .sheet { border: 2px solid #1E293B; border-radius: 4px; padding: 18px; }
                .row { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; }
                hr.dark { border: 0; border-top: 1.5px solid #0F172A; margin: 12px 0; }
                hr.light { border: 0; border-top: 1px solid #CBD5E1; margin: 10px 0; }
                table { width: 100%; border-collapse: collapse; font-size: 13px; }
            </style>
            </head>
            <body>
                <div class="sheet">
                    <div class="row">
                        <div>
                            <div style="font-size:19px;font-weight:900;">TAX INVOICE</div>
                            ${if (merchantProfile.shopAddress.isNotBlank()) "<div style='font-size:12px;color:#475569;margin-top:3px;'>${escapeHtml(addressText)}</div>" else ""}
                            ${if (phoneText.isNotBlank()) "<div style='font-size:12px;color:#475569;'>Phone: ${escapeHtml(phoneText)}</div>" else ""}
                            ${if (gstinText.isNotBlank()) "<div style='font-size:12px;font-weight:700;'>GSTIN: ${escapeHtml(gstinText)}</div>" else ""}
                        </div>
                        <div style="text-align:right;">
                            <div style="font-size:15px;font-weight:800;">Invoice #${escapeHtml(invoiceNo.toEnglishDigits())}</div>
                            <div style="font-size:12px;color:#475569;">Date: ${escapeHtml(dateText.toEnglishDigits())}</div>
                            <div style="font-size:12px;font-weight:900;color:${if (isUdhar) "#B45309" else "#15803D"};margin-top:2px;">${if (isUdhar) "UDHAR" else "PAID"}</div>
                        </div>
                    </div>
                    <hr class="dark"/>
                    <div style="font-size:13px;font-weight:700;">Bill To: $safeCustomerName${if (safeCustomerPhone.isNotBlank()) " &bull; $safeCustomerPhone" else ""}</div>
                    ${if (safeCustomerGstin.isNotBlank()) "<div style='font-size:12px;color:#475569;margin-top:2px;'>Customer GSTIN: $safeCustomerGstin</div>" else ""}
                    <hr class="light"/>
                    <table><tbody>$itemRows</tbody></table>
                    <hr class="dark"/>
                    $taxRow
                    <div class="row" style="margin-top:10px;align-items:center;">
                        <span style="font-size:16px;font-weight:900;">Total Amount</span>
                        <span style="font-size:18px;font-weight:900;">${escapeHtml(EnglishFormatters.intAmount(totalAmount))}</span>
                    </div>
                    <div style="font-size:11.5px;font-style:italic;color:#475569;margin-top:6px;">$amountWords</div>
                    <div style="font-size:11.5px;color:#475569;margin-top:14px;">$safeFooter</div>
                </div>
            </body>
            </html>
            """.trimIndent()
        }

        else -> {
            // PREMIUM WYSIWYG template matching PremiumInvoicePaper 1-to-1
            val accentCss = colorHexCss(accentColorHex)
            val accentTintBg = colorRgbaCss(accentColorHex, 0.04)
            val accentTintBorder = colorRgbaCss(accentColorHex, 0.28)
            val stampBorder = if (isUdhar) "#D97706" else "#16A34A"
            val stampBg = if (isUdhar) "rgba(254,243,199,0.65)" else "rgba(220,252,231,0.65)"
            val stampText = if (isUdhar) "#B45309" else "#15803D"
            val stampLabel = if (isUdhar) "UDHAR" else "PAID"

            val itemRows = taxRecord.itemLines.mapIndexed { idx, line ->
                val hsnGst = buildString {
                    if (line.hsnCode.isNotBlank()) append(escapeHtml(line.hsnCode.toEnglishDigits()))
                    if (line.gstPercent > 0.0) {
                        if (isNotEmpty()) append("<br/>")
                        append(escapeHtml(GstTaxCatalog.formatRate(line.gstPercent).toEnglishDigits()))
                    }
                    if (isEmpty()) append("-")
                }
                """
                <tr>
                    <td style="padding:8px 6px;color:#64748B;">${idx + 1}</td>
                    <td style="padding:8px 6px;font-weight:600;color:#0F172A;">${escapeHtml(line.name.toEnglishDigits())}</td>
                    <td style="padding:8px 6px;text-align:center;color:#475569;font-size:11px;">$hsnGst</td>
                    <td style="padding:8px 6px;text-align:right;white-space:nowrap;">${escapeHtml(BillItemsCodec.formatQuantityWithSubUnit(line.quantity, line.unit).toEnglishDigits())}</td>
                    <td style="padding:8px 6px;text-align:right;">${escapeHtml(BillItemsCodec.formatNumber(line.unitRate).toEnglishDigits())}</td>
                    <td style="padding:8px 6px;text-align:right;font-weight:700;">${EnglishFormatters.format("%.0f", line.lineTotalWithTax)}</td>
                </tr>
                """.trimIndent()
            }.joinToString("")

            val gstBreakdownRows = if (taxRecord.totalGstAmount > 0.0) {
                if (taxRecord.isInterState) {
                    """
                    <div class="tax-line"><span>IGST</span><strong>₹${escapeHtml(BillItemsCodec.formatNumber(taxRecord.igstAmount).toEnglishDigits())}</strong></div>
                    """.trimIndent()
                } else {
                    """
                    <div class="tax-line"><span>CGST</span><strong>₹${escapeHtml(BillItemsCodec.formatNumber(taxRecord.cgstAmount).toEnglishDigits())}</strong></div>
                    <div class="tax-line"><span>SGST / UT GST</span><strong>₹${escapeHtml(BillItemsCodec.formatNumber(taxRecord.sgstAmount).toEnglishDigits())}</strong></div>
                    """.trimIndent()
                }
            } else ""

            """
            <!DOCTYPE html>
            <html>
            <head>
            <meta charset="UTF-8"/>
            <style>
                @page { size: A4 portrait; margin: 10mm; }
                * { box-sizing: border-box; -webkit-print-color-adjust: exact !important; print-color-adjust: exact !important; }
                body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; color: #0F172A; margin: 0; padding: 8px; background: #FFFFFF; }
                .card { border: 1px solid #E2E8F0; border-radius: 8px; overflow: hidden; background: #FFFFFF; }
                .stripe { height: 7px; width: 100%; background: $accentCss; }
                .content { padding: 18px 20px; }
                .header { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; }
                .title-row { display: flex; align-items: center; gap: 8px; }
                .badge { width: 26px; height: 26px; border-radius: 5px; background: $accentCss; color: #FFFFFF; font-weight: 900; font-size: 15px; display: inline-flex; align-items: center; justify-content: center; }
                .bill-box { margin-top: 14px; border: 1.5px solid $accentTintBorder; background: $accentTintBg; border-radius: 10px; padding: 14px 16px; display: flex; justify-content: space-between; align-items: center; gap: 12px; }
                .stamp { width: 72px; height: 72px; border-radius: 50%; border: 2.5px solid $stampBorder; background: $stampBg; color: $stampText; display: flex; align-items: center; justify-content: center; font-weight: 900; font-size: 13px; letter-spacing: 0.5px; transform: rotate(-12deg); flex-shrink: 0; box-shadow: inset 0 0 0 3px #FFFFFF, inset 0 0 0 4.5px $stampBorder; }
                table { width: 100%; border-collapse: collapse; margin-top: 16px; font-size: 12.5px; }
                thead th { text-align: left; padding: 8px 6px; border-bottom: 1.5px solid #CBD5E1; font-size: 11.5px; font-weight: 700; color: #0F172A; }
                tbody td { border-bottom: 1px solid #F1F5F9; }
                .taxable-bar { background: #F1F5F9; padding: 9px 12px; display: flex; justify-content: space-between; font-size: 12.5px; font-weight: 700; margin-top: 2px; }
                .tax-box { padding: 8px 12px; }
                .tax-line { display: flex; justify-content: space-between; font-size: 12px; color: #475569; margin-bottom: 4px; }
                .tax-line strong { color: #0F172A; }
                .total-card { margin-top: 10px; border-radius: 8px; background: $accentTintBg; padding: 14px 16px; text-align: right; }
                .digital-note { text-align: center; font-size: 11px; font-weight: 700; color: #64748B; margin-top: 18px; letter-spacing: 0.4px; }
                .signature { text-align: right; font-size: 11.5px; font-weight: 800; color: #0F172A; margin-top: 30px; }
                .footer { font-size: 12px; color: #0F172A; margin-top: 14px; }
            </style>
            </head>
            <body>
                <div class="card">
                    <div class="stripe"></div>
                    <div class="content">
                        <div class="header">
                            <div>
                                <div class="title-row">
                                    <span class="badge">T</span>
                                    <span style="font-size:18px;font-weight:900;">TAX INVOICE</span>
                                </div>
                                <div style="font-size:12px;color:#475569;margin-top:5px;">${escapeHtml(addressText)}</div>
                                ${if (phoneText.isNotBlank()) "<div style='font-size:12px;font-style:italic;color:#475569;'>Phone: ${escapeHtml(phoneText)}</div>" else ""}
                                ${if (gstinText.isNotBlank()) "<div style='font-size:12px;font-weight:700;margin-top:2px;'>GSTIN: ${escapeHtml(gstinText)}</div>" else ""}
                            </div>
                            <div style="text-align:right;">
                                <div style="font-size:16px;font-weight:900;">Invoice No.${escapeHtml(invoiceNo.toEnglishDigits())}</div>
                                <div style="font-size:12px;color:#475569;margin-top:3px;">Invoice Date: ${escapeHtml(dateText.toEnglishDigits())}</div>
                            </div>
                        </div>

                        <div class="bill-box">
                            <div style="flex:1.2;">
                                <div style="font-size:11.5px;color:#64748B;">Bill and Ship To</div>
                                <div style="font-size:15px;font-weight:900;margin-top:2px;">$safeCustomerName</div>
                                ${if (safeCustomerPhone.isNotBlank()) "<div style='font-size:12px;font-weight:700;margin-top:2px;'>Phone: $safeCustomerPhone</div>" else ""}
                                <div style="font-size:11.5px;font-style:italic;color:#64748B;margin-top:2px;">GSTIN: $safeCustomerGstin</div>
                            </div>
                            <div class="stamp">$stampLabel</div>
                            <div style="flex:1;text-align:right;">
                                <div style="font-size:11.5px;color:#64748B;">Total amount</div>
                                <div style="font-size:26px;font-weight:900;line-height:1.1;">$totalFormatted</div>
                                <div style="font-size:10.5px;font-style:italic;color:#64748B;margin-top:3px;">$amountWords</div>
                            </div>
                        </div>

                        <table>
                            <thead>
                                <tr>
                                    <th style="width:28px;">#</th>
                                    <th>Item Details</th>
                                    <th style="text-align:center;">HSN/GST</th>
                                    <th style="text-align:right;">Qty</th>
                                    <th style="text-align:right;">Rate</th>
                                    <th style="text-align:right;">Total</th>
                                </tr>
                            </thead>
                            <tbody>$itemRows</tbody>
                        </table>

                        <div class="taxable-bar">
                            <span>Taxable Value</span>
                            <span>₹${escapeHtml(BillItemsCodec.formatNumber(taxRecord.taxableAmount).toEnglishDigits())}</span>
                        </div>
                        ${if (gstBreakdownRows.isNotEmpty()) "<div class='tax-box'>$gstBreakdownRows</div>" else ""}

                        <div class="total-card">
                            <div style="font-size:12.5px;color:#64748B;">Total amount</div>
                            <div style="font-size:26px;font-weight:900;line-height:1.15;">$totalFormatted</div>
                            <div style="font-size:11.5px;font-style:italic;color:#64748B;margin-top:2px;">$amountWords</div>
                        </div>

                        <div class="digital-note">~ THIS IS A DIGITALLY CREATED INVOICE ~</div>
                        <div class="signature">AUTHORISED SIGNATURE</div>
                        <div class="footer">$safeFooter</div>
                    </div>
                    <div class="stripe"></div>
                </div>
            </body>
            </html>
            """.trimIndent()
        }
    }
}

private fun printInvoiceHtml(
    context: Context,
    template: String,
    accentColorHex: Long,
    invoiceNo: String,
    dateText: String,
    merchantProfile: MerchantProfile,
    customerName: String,
    customerPhone: String,
    customerGstin: String,
    taxRecord: TransactionTaxRecord,
    totalAmount: Double,
    isUdhar: Boolean,
    footerNote: String
) {
    val html = buildInvoicePrintHtml(
        template = template,
        accentColorHex = accentColorHex,
        invoiceNo = invoiceNo,
        dateText = dateText,
        merchantProfile = merchantProfile,
        customerName = customerName,
        customerPhone = customerPhone,
        customerGstin = customerGstin,
        taxRecord = taxRecord,
        totalAmount = totalAmount,
        isUdhar = isUdhar,
        footerNote = footerNote
    )

    val normalizedTemplate = template.uppercase(Locale.ENGLISH)
    val jobName = "Invoice_${normalizedTemplate}_$invoiceNo"
    val printAttributes = when (normalizedTemplate) {
        "THERMAL" -> PrintAttributes.Builder()
            .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
            .setMediaSize(PrintAttributes.MediaSize("THERMAL_58MM", "Thermal 2 Inch (58mm)", 2283, 8000))
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        "BASIC" -> PrintAttributes.Builder()
            .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .build()
        else -> PrintAttributes.Builder()
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .build()
    }

    runCatching {
        val webView = WebView(context)
        activePrintWebViews.add(webView)
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
            override fun onPageFinished(view: WebView?, url: String?) {
                val isActivityAlive = (context as? Activity)?.let { !it.isFinishing && !it.isDestroyed } ?: true
                if (isActivityAlive) {
                    runCatching {
                        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                        val adapter = view?.createPrintDocumentAdapter(jobName)
                        if (printManager != null && adapter != null) {
                            printManager.print(jobName, adapter, printAttributes)
                        }
                    }
                }
                activePrintWebViews.remove(webView)
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }
}

private fun escapeHtml(raw: String): String {
    return raw.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
