package com.MyPay.pos.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.MyPay.pos.util.safeStartActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.MyPay.pos.data.model.CustomerEntity
import com.MyPay.pos.data.model.DailyBookDateHelper
import com.MyPay.pos.data.model.DailyBookTitleRouter
import com.MyPay.pos.data.model.LedgerAccountingEngine
import com.MyPay.pos.data.model.GstTaxCatalog
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.ShopCategoryCatalog
import com.MyPay.pos.data.model.StoreTaxConfig
import com.MyPay.pos.data.model.SupplierEntity
import com.MyPay.pos.data.model.TaxCalculator
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.data.model.TransactionTaxRecord
import com.MyPay.pos.ui.components.AddGstSlabDialog
import com.MyPay.pos.ui.components.TransactionDetailDialog
import com.MyPay.pos.ui.localization.EnglishFormatters
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentBlueBuy
import com.MyPay.pos.ui.theme.AccentBlueDark
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AccentGreenSell
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealLight
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.WarningAmberDark
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors
import com.MyPay.pos.ui.viewmodel.AppScreen
import com.MyPay.pos.ui.viewmodel.PosUiState
import com.MyPay.pos.ui.viewmodel.PosViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ReportTrendBucket(
    val label: String,
    val salesAmount: Double
)

object ReportsAnalyticsHelper {
    fun buildSalesTrendBuckets(
        periodTransactions: List<TransactionRecord>,
        period: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ReportTrendBucket> {
        val saleTxs = periodTransactions.filter { it.type == "SELL" }
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }

        return when (period) {
            "TODAY" -> {
                val labels = listOf("0-6h", "6-12h", "12-18h", "18-24h")
                val sums = DoubleArray(4)
                val txCal = Calendar.getInstance()
                for (tx in saleTxs) {
                    txCal.timeInMillis = tx.timestamp
                    val h = txCal.get(Calendar.HOUR_OF_DAY)
                    val idx = (h / 6).coerceIn(0, 3)
                    sums[idx] += tx.amount
                }
                labels.mapIndexed { idx, lbl -> ReportTrendBucket(lbl, sums[idx]) }
            }
            "WEEK" -> {
                val fmt = SimpleDateFormat("EEE", Locale.ENGLISH)
                val buckets = mutableListOf<Pair<Int, String>>()
                val c = Calendar.getInstance().apply { timeInMillis = nowMillis }
                c.add(Calendar.DAY_OF_YEAR, -6)
                repeat(7) {
                    buckets.add(c.get(Calendar.DAY_OF_YEAR) to fmt.format(Date(c.timeInMillis)).toEnglishDigits())
                    c.add(Calendar.DAY_OF_YEAR, 1)
                }
                val sums = DoubleArray(7)
                val txCal = Calendar.getInstance()
                for (tx in saleTxs) {
                    txCal.timeInMillis = tx.timestamp
                    val doy = txCal.get(Calendar.DAY_OF_YEAR)
                    val idx = buckets.indexOfFirst { it.first == doy }
                    if (idx >= 0) sums[idx] += tx.amount
                }
                buckets.mapIndexed { idx, (_, lbl) -> ReportTrendBucket(lbl, sums[idx]) }
            }
            "MONTH" -> {
                val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                val ranges = listOf(1..7, 8..14, 15..21, 22..maxDay)
                val sums = DoubleArray(4)
                val txCal = Calendar.getInstance()
                for (tx in saleTxs) {
                    txCal.timeInMillis = tx.timestamp
                    val day = txCal.get(Calendar.DAY_OF_MONTH)
                    val idx = when {
                        day <= 7 -> 0
                        day <= 14 -> 1
                        day <= 21 -> 2
                        else -> 3
                    }
                    sums[idx] += tx.amount
                }
                ranges.mapIndexed { idx, r ->
                    ReportTrendBucket("${r.first}-${r.last}", sums[idx])
                }
            }
            else -> {
                val fmt = SimpleDateFormat("MMM", Locale.ENGLISH)
                val monthKeys = mutableListOf<Pair<Int, String>>()
                val c = Calendar.getInstance().apply { timeInMillis = nowMillis }
                c.add(Calendar.MONTH, -4)
                repeat(5) {
                    val key = c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH)
                    monthKeys.add(key to fmt.format(Date(c.timeInMillis)).toEnglishDigits())
                    c.add(Calendar.MONTH, 1)
                }
                val sums = DoubleArray(5)
                val txCal = Calendar.getInstance()
                for (tx in saleTxs) {
                    txCal.timeInMillis = tx.timestamp
                    val key = txCal.get(Calendar.YEAR) * 12 + txCal.get(Calendar.MONTH)
                    val idx = monthKeys.indexOfFirst { it.first == key }
                    if (idx >= 0) sums[idx] += tx.amount
                }
                monthKeys.mapIndexed { idx, (_, lbl) -> ReportTrendBucket(lbl, sums[idx]) }
            }
        }
    }
}

@Composable
fun ReportsScreen(
    viewModel: PosViewModel,
    uiState: PosUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val transactions by viewModel.allTransactions.collectAsState()
    val products by viewModel.allProducts.collectAsState()
    val customers by viewModel.allCustomers.collectAsState()
    val suppliers by viewModel.allSuppliers.collectAsState()

    val selectedPeriod = uiState.selectedReportPeriod
    val selectedTab = uiState.selectedReportTab
    val now = remember { System.currentTimeMillis() }

    val periodTransactions = remember(transactions, selectedPeriod, now) {
        DailyBookDateHelper.filterByPeriod(
            transactions = transactions,
            timeFilter = selectedPeriod,
            selectedDateMillis = now,
            nowMillis = now
        )
    }

    val saleTxs = remember(periodTransactions) {
        periodTransactions.filter { it.type == "SELL" || LedgerAccountingEngine.isCustomerUdharSale(it) }
    }
    val purchaseTxs = remember(periodTransactions) {
        periodTransactions.filter { it.type == "BUY" && !LedgerAccountingEngine.isCustomerUdharSale(it) }
    }
    val periodSales = remember(saleTxs) { saleTxs.sumOf { it.amount } }
    val periodPurchases = remember(purchaseTxs) { purchaseTxs.sumOf { it.amount } }
    val periodProfit = remember(periodSales, periodPurchases) { periodSales - periodPurchases }
    val pendingUdharTotal = remember(customers, periodTransactions) {
        val partyDue = customers.filter { it.isActive && it.udharBalance > 0.0 }.sumOf { it.udharBalance }
        if (partyDue > 0.0) partyDue
        else periodTransactions.filter { LedgerAccountingEngine.isCustomerUdharSale(it) }.sumOf { it.amount }
    }

    val trendBuckets = remember(periodTransactions, selectedPeriod, now) {
        ReportsAnalyticsHelper.buildSalesTrendBuckets(periodTransactions, selectedPeriod, now)
    }

    val shopProducts = remember(products, uiState.merchantProfile.category, uiState.customInventoryCategories, uiState.globalShopItemCategories) {
        products.filter {
            ShopCategoryCatalog.belongsToRegisteredShop(
                productCategory = it.category,
                registeredShopCategory = uiState.merchantProfile.category,
                customSubCategories = uiState.customInventoryCategories,
                globalItemCategories = uiState.globalShopItemCategories
            )
        }
    }

    val dateFormatter = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("reports_screen"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Header Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .testTag("reports_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = strings.back,
                        tint = BrandTealDark
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.reportsTitle,
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = BrandTealDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = strings.localizedShopCategory(uiState.merchantProfile.category),
                        fontSize = 11.sp,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        val html = buildBusinessReportPrintHtml(
                            reportTitle = strings.reportsTitle,
                            shopCategoryLabel = strings.localizedShopCategory(uiState.merchantProfile.category),
                            periodKey = selectedPeriod,
                            activeTab = selectedTab,
                            periodSales = periodSales,
                            periodPurchases = periodPurchases,
                            periodProfit = periodProfit,
                            pendingUdharTotal = pendingUdharTotal,
                            periodTransactions = periodTransactions,
                            txTaxRecords = uiState.txTaxRecords,
                            storeTaxConfig = uiState.storeTaxConfig,
                            shopProducts = shopProducts,
                            customers = customers,
                            suppliers = suppliers,
                            generatedAtText = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
                                .format(Date(System.currentTimeMillis())).toEnglishDigits(),
                            languageCode = strings.code
                        )
                        printBusinessReportHtml(
                            context = context,
                            jobName = "Report_${selectedTab}_$selectedPeriod",
                            html = html
                        )
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEFF6FF))
                        .testTag("reports_print_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Print,
                        contentDescription = strings.invoicePrintBtn,
                        tint = Color(0xFF0A4DA2),
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = {
                        val shareSummary = buildString {
                            appendLine("📊 ${strings.reportsTitle} ($selectedPeriod)")
                            appendLine("${strings.reportsTotalSale}: ${EnglishFormatters.intAmount(periodSales)}")
                            appendLine("${strings.reportsTotalPurchase}: ${EnglishFormatters.intAmount(periodPurchases)}")
                            appendLine("${strings.reportsTotalProfit}: ${EnglishFormatters.intAmount(periodProfit)}")
                            appendLine("${strings.reportsPendingUdhar}: ${EnglishFormatters.intAmount(pendingUdharTotal)}")
                            appendLine("--------------------------------")
                            appendLine(strings.appName)
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            putExtra(Intent.EXTRA_TEXT, shareSummary)
                            type = "text/plain"
                        }
                        context.safeStartActivity(intent, fallbackChooserTitle = strings.reportsShareBtn)
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(BrandTealLight)
                        .testTag("reports_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = strings.reportsShareBtn,
                        tint = BrandTealDark,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // 2. Period Selector Pills (TODAY | WEEK | MONTH | ALL)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "TODAY" to strings.dashPeriodToday,
                "WEEK" to strings.dashPeriodWeek,
                "MONTH" to strings.dashPeriodMonth,
                "ALL" to strings.dashPeriodAll
            ).forEach { (key, label) ->
                val isSelected = selectedPeriod == key
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) BrandTealPrimary else Color.White,
                    border = BorderStroke(1.2.dp, if (isSelected) BrandTealPrimary else Color(0xFFCBD5E1)),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { viewModel.setReportPeriod(key) }
                        .testTag("reports_period_chip_$key")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) Color.White else TextPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 3. 2x2 Summary KPI Cards (Total Sale, Total Purchase, Total Profit, Pending Udhar)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReportKpiTile(
                    title = strings.reportsTotalSale,
                    value = EnglishFormatters.intAmount(periodSales),
                    icon = Icons.Default.TrendingUp,
                    containerColor = Color(0xFFE7F8ED),
                    borderColor = Color(0xFF86EFAC),
                    accentColor = AccentGreenDark,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("reports_kpi_sale")
                )
                ReportKpiTile(
                    title = strings.reportsTotalPurchase,
                    value = EnglishFormatters.intAmount(periodPurchases),
                    icon = Icons.Default.ShoppingBag,
                    containerColor = Color(0xFFE8F1FF),
                    borderColor = Color(0xFF93C5FD),
                    accentColor = AccentBlueDark,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("reports_kpi_purchase")
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReportKpiTile(
                    title = strings.reportsTotalProfit,
                    value = EnglishFormatters.intAmount(periodProfit),
                    icon = Icons.Default.Assessment,
                    containerColor = Color(0xFFFFF4E5),
                    borderColor = Color(0xFFFCD34D),
                    accentColor = if (periodProfit >= 0) WarningAmberDark else AlertRedDark,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("reports_kpi_profit")
                )
                ReportKpiTile(
                    title = strings.reportsPendingUdhar,
                    value = EnglishFormatters.intAmount(pendingUdharTotal),
                    icon = Icons.Default.AccountBalanceWallet,
                    containerColor = Color(0xFFF3E8FF),
                    borderColor = Color(0xFFD8B4FE),
                    accentColor = BrandTealDark,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("reports_kpi_udhar")
                )
            }
        }

        // 4. Sales Trend Chart Card (Canvas Line + Area Chart)
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.5.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reports_sales_trend_card")
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                val maxBucketVal = remember(trendBuckets) {
                    (trendBuckets.maxOfOrNull { it.salesAmount } ?: 0.0)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.reportsSalesTrend,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = BrandTealDark
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = BrandTealLight
                    ) {
                        Text(
                            text = "${strings.reportsPeakLabel}: ${EnglishFormatters.intAmount(maxBucketVal)}".toEnglishDigits(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = BrandTealDark,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (trendBuckets.all { it.salesAmount <= 0.0 }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFF8FAFC)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = strings.reportsNoTrendData,
                            fontSize = 12.sp,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                } else {
                    val lineColor = BrandTealPrimary
                    val dotFill = BrandTealDark
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                    ) {
                        val safeMax = maxBucketVal.coerceAtLeast(1.0)
                        val padH = 18.dp.toPx()
                        val padTop = 14.dp.toPx()
                        val padBottom = 14.dp.toPx()
                        val plotW = (size.width - padH * 2).coerceAtLeast(1f)
                        val plotH = (size.height - padTop - padBottom).coerceAtLeast(1f)

                        // Subtle horizontal grid lines
                        listOf(0f, 0.5f, 1f).forEach { frac ->
                            val y = padTop + plotH * frac
                            drawLine(
                                color = Color(0xFFE2E8F0),
                                start = Offset(padH, y),
                                end = Offset(size.width - padH, y),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        val count = trendBuckets.size
                        val points = trendBuckets.mapIndexed { idx, bucket ->
                            val x = if (count <= 1) padH + plotW / 2f else padH + (plotW * idx / (count - 1).toFloat())
                            val ratio = (bucket.salesAmount / safeMax).toFloat().coerceIn(0f, 1f)
                            val y = padTop + plotH * (1f - ratio)
                            Offset(x, y)
                        }

                        if (points.size >= 2) {
                            val areaPath = Path().apply {
                                moveTo(points.first().x, padTop + plotH)
                                points.forEach { pt -> lineTo(pt.x, pt.y) }
                                lineTo(points.last().x, padTop + plotH)
                                close()
                            }
                            drawPath(
                                path = areaPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        lineColor.copy(alpha = 0.28f),
                                        lineColor.copy(alpha = 0.02f)
                                    ),
                                    startY = padTop,
                                    endY = padTop + plotH
                                )
                            )

                            val linePath = Path().apply {
                                moveTo(points.first().x, points.first().y)
                                for (i in 1 until points.size) {
                                    lineTo(points[i].x, points[i].y)
                                }
                            }
                            drawPath(
                                path = linePath,
                                color = lineColor,
                                style = Stroke(
                                    width = 3.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }

                        points.forEach { pt ->
                            drawCircle(
                                color = Color.White,
                                radius = 5.5.dp.toPx(),
                                center = pt
                            )
                            drawCircle(
                                color = dotFill,
                                radius = 3.8.dp.toPx(),
                                center = pt
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        trendBuckets.forEach { bucket ->
                            Text(
                                text = bucket.label,
                                fontSize = 10.sp,
                                color = TextSecondary,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 5. 4 Report Type Switcher Cards (Sale, Purchase, Stock, Udhar)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReportCategoryButton(
                    title = strings.reportsSaleReportBtn,
                    icon = Icons.Default.ReceiptLong,
                    accent = AccentGreenDark,
                    isSelected = selectedTab == "SALE",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("reports_tab_SALE"),
                    onClick = { viewModel.setReportTab("SALE") }
                )
                ReportCategoryButton(
                    title = strings.reportsPurchaseReportBtn,
                    icon = Icons.Default.ShoppingBag,
                    accent = AccentBlueDark,
                    isSelected = selectedTab == "PURCHASE",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("reports_tab_PURCHASE"),
                    onClick = { viewModel.setReportTab("PURCHASE") }
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReportCategoryButton(
                    title = strings.reportsStockReportBtn,
                    icon = Icons.Default.Inventory2,
                    accent = WarningAmberDark,
                    isSelected = selectedTab == "STOCK",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("reports_tab_STOCK"),
                    onClick = { viewModel.setReportTab("STOCK") }
                )
                ReportCategoryButton(
                    title = strings.reportsUdharReportBtn,
                    icon = Icons.Default.AccountBalanceWallet,
                    accent = BrandTealDark,
                    isSelected = selectedTab == "UDHAR",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("reports_tab_UDHAR"),
                    onClick = { viewModel.setReportTab("UDHAR") }
                )
            }
            ReportCategoryButton(
                title = strings.reportsTaxReportBtn,
                icon = Icons.Default.Percent,
                accent = Color(0xFF0A4DA2),
                isSelected = selectedTab == "TAX",
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reports_tab_TAX"),
                onClick = { viewModel.setReportTab("TAX") }
            )
        }

        // 6. Selected Report Detailed Breakdown Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.5.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reports_detail_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedTab) {
                    "SALE" -> {
                        val upiAmt = saleTxs.filter { it.paymentMode.equals("UPI", ignoreCase = true) }.sumOf { it.amount }
                        val cashAmt = saleTxs.filter { it.paymentMode.equals("Cash", ignoreCase = true) || it.paymentMode == "રોકડ" }.sumOf { it.amount }
                        val avgBill = if (saleTxs.isEmpty()) 0.0 else periodSales / saleTxs.size

                        Text(
                            text = "${strings.reportsSaleReportBtn} (${saleTxs.size})".toEnglishDigits(),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = AccentGreenDark
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ReportMiniStatChip(strings.modeUpi, EnglishFormatters.intAmount(upiAmt), Modifier.weight(1f))
                            ReportMiniStatChip(strings.modeCash, EnglishFormatters.intAmount(cashAmt), Modifier.weight(1f))
                            ReportMiniStatChip(strings.dashAvgBill, EnglishFormatters.intAmount(avgBill), Modifier.weight(1f))
                        }

                        if (saleTxs.isEmpty()) {
                            Text(
                                text = strings.ledgerNoEntries,
                                fontSize = 12.sp,
                                color = TextSecondary,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            saleTxs.take(15).forEach { tx ->
                                ReportTransactionRow(
                                    tx = tx,
                                    dateText = dateFormatter.format(Date(tx.timestamp)).toEnglishDigits(),
                                    amountColor = AccentGreenDark,
                                    onClick = { viewModel.setSelectedTxDetail(tx) },
                                    onInvoiceClick = { viewModel.openInvoicePreview(tx) }
                                )
                            }
                        }
                    }

                    "PURCHASE" -> {
                        val paidAmt = purchaseTxs.filter { it.paymentMode != "ઉધાર" && !it.entryTitle.contains("ઉધાર") }.sumOf { it.amount }
                        val creditAmt = purchaseTxs.filter { it.paymentMode == "ઉધાર" || it.entryTitle.contains("ઉધાર") }.sumOf { it.amount }

                        Text(
                            text = "${strings.reportsPurchaseReportBtn} (${purchaseTxs.size})".toEnglishDigits(),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = AccentBlueDark
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ReportMiniStatChip(strings.paidPurchaseLabel, EnglishFormatters.intAmount(paidAmt), Modifier.weight(1f))
                            ReportMiniStatChip(strings.creditPurchaseLabel, EnglishFormatters.intAmount(creditAmt), Modifier.weight(1f))
                        }

                        if (purchaseTxs.isEmpty()) {
                            Text(
                                text = strings.ledgerNoEntries,
                                fontSize = 12.sp,
                                color = TextSecondary,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            purchaseTxs.take(15).forEach { tx ->
                                ReportTransactionRow(
                                    tx = tx,
                                    dateText = dateFormatter.format(Date(tx.timestamp)).toEnglishDigits(),
                                    amountColor = AccentBlueDark,
                                    onClick = { viewModel.setSelectedTxDetail(tx) }
                                )
                            }
                        }
                    }

                    "STOCK" -> {
                        val totalCostValue = shopProducts.sumOf { it.stock * it.costPrice }
                        val lowCount = shopProducts.count { it.stock <= it.minStockAlert && it.stock > 0 }
                        val outCount = shopProducts.count { it.stock <= 0 }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.reportsStockReportBtn} (${shopProducts.size})".toEnglishDigits(),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = WarningAmberDark
                            )
                            OutlinedButton(
                                onClick = { viewModel.navigateTo(AppScreen.INVENTORY) },
                                colors = appOutlinedButtonColors(contentColor = BrandTealDark, containerColor = Color.White),
                                border = BorderStroke(1.dp, BrandTealPrimary),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(text = strings.reportsOpenInventoryBtn, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ReportMiniStatChip(strings.reportsStockValueLabel, EnglishFormatters.intAmount(totalCostValue), Modifier.weight(1.2f))
                            ReportMiniStatChip(strings.invLowStock, "$lowCount".toEnglishDigits(), Modifier.weight(0.9f))
                            ReportMiniStatChip(strings.invOutOfStock, "$outCount".toEnglishDigits(), Modifier.weight(0.9f))
                        }

                        shopProducts.sortedBy { it.stock }.take(20).forEach { item ->
                            val isLow = item.stock <= item.minStockAlert
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.localizedName(strings.code).toEnglishDigits(),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${strings.localizedShopCategory(item.category)} • ${EnglishFormatters.intAmount(item.sellPrice)}".toEnglishDigits(),
                                            fontSize = 10.5.sp,
                                            color = TextSecondary
                                        )
                                    }
                                    Text(
                                        text = "${item.stock.toInt()} ${strings.localizedUnit(item.unit)}".toEnglishDigits(),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp,
                                        color = if (isLow) AlertRedDark else AccentGreenDark
                                    )
                                }
                            }
                        }
                    }

                    "TAX" -> {
                        TaxReportSection(
                            periodTransactions = periodTransactions,
                            uiState = uiState,
                            dateFormatter = dateFormatter,
                            onSaveTaxConfig = { cfg -> viewModel.updateStoreTaxConfig(cfg) },
                            onOpenInvoice = { tx -> viewModel.openInvoicePreview(tx) }
                        )
                    }

                    else -> { // UDHAR
                        val dueCustomers = customers.filter { it.isActive && it.udharBalance > 0.0 }
                            .sortedByDescending { it.udharBalance }
                        val payableSuppliers = suppliers.filter { it.isActive && it.balanceDue > 0.0 }
                            .sortedByDescending { it.balanceDue }
                        val totalCustDue = dueCustomers.sumOf { it.udharBalance }
                        val totalSupDue = payableSuppliers.sumOf { it.balanceDue }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.reportsUdharReportBtn,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = BrandTealDark
                            )
                            OutlinedButton(
                                onClick = { viewModel.navigateTo(AppScreen.LEDGER) },
                                colors = appOutlinedButtonColors(contentColor = BrandTealDark, containerColor = Color.White),
                                border = BorderStroke(1.dp, BrandTealPrimary),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(text = strings.reportsOpenLedgerBtn, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ReportMiniStatChip(strings.reportsReceivableLabel, EnglishFormatters.intAmount(totalCustDue), Modifier.weight(1f))
                            ReportMiniStatChip(strings.reportsPayableLabel, EnglishFormatters.intAmount(totalSupDue), Modifier.weight(1f))
                        }

                        if (dueCustomers.isEmpty() && payableSuppliers.isEmpty()) {
                            Text(
                                text = strings.noContactsFound,
                                fontSize = 12.sp,
                                color = TextSecondary,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            dueCustomers.take(15).forEach { cust ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFF8FAFC),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = cust.name.toEnglishDigits(),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = TextPrimary
                                            )
                                            if (cust.phone.isNotBlank()) {
                                                Text(
                                                    text = cust.phone.toEnglishDigits(),
                                                    fontSize = 11.sp,
                                                    color = TextSecondary
                                                )
                                            }
                                        }
                                        Text(
                                            text = EnglishFormatters.intAmount(cust.udharBalance),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp,
                                            color = WarningAmberDark
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    TransactionDetailDialog(
        isOpen = uiState.selectedTxDetail != null,
        tx = uiState.selectedTxDetail,
        onDismiss = { viewModel.setSelectedTxDetail(null) },
        onReplayAudio = { viewModel.replayTransaction(it) },
        onOpenInvoice = { tx ->
            viewModel.setSelectedTxDetail(null)
            viewModel.openInvoicePreview(tx)
        }
    )
}

@Composable
private fun ReportKpiTile(
    title: String,
    value: String,
    icon: ImageVector,
    containerColor: Color,
    borderColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.5.dp, borderColor),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.85f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = value,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ReportCategoryButton(
    title: String,
    icon: ImageVector,
    accent: Color,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) accent.copy(alpha = 0.12f) else Color.White,
        border = BorderStroke(
            if (isSelected) 2.dp else 1.2.dp,
            if (isSelected) accent else Color(0xFFE2E8F0)
        ),
        shadowElevation = if (isSelected) 3.dp else 1.dp,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold,
                color = if (isSelected) accent else TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ReportMiniStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ReportTransactionRow(
    tx: TransactionRecord,
    dateText: String,
    amountColor: Color,
    onClick: () -> Unit,
    onInvoiceClick: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${tx.customerName.ifBlank { strings.posWalkInCustomer }} • ${strings.localizedTitle(DailyBookTitleRouter.effectiveTitle(tx))}".toEnglishDigits(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$dateText • ${strings.localizedPaymentMode(tx.paymentMode)}".toEnglishDigits(),
                    fontSize = 10.5.sp,
                    color = TextSecondary,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = EnglishFormatters.intAmount(tx.amount),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    color = amountColor
                )
                if (onInvoiceClick != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFEFF6FF),
                        border = BorderStroke(1.dp, Color(0xFF93C5FD)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onInvoiceClick)
                            .testTag("report_tx_invoice_btn_${tx.id}")
                    ) {
                        Text(
                            text = strings.invoicePreviewBtn,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0A4DA2),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@Composable
private fun TaxReportSection(
    periodTransactions: List<TransactionRecord>,
    uiState: PosUiState,
    dateFormatter: SimpleDateFormat,
    onSaveTaxConfig: (StoreTaxConfig) -> Unit,
    onOpenInvoice: (TransactionRecord) -> Unit
) {
    val strings = LocalAppStrings.current
    val cfg = uiState.storeTaxConfig
    val fieldColors = appOutlinedTextFieldColors()

    var gstEnabled by remember(cfg) { mutableStateOf(cfg.isGstEnabled) }
    var defaultRate by remember(cfg) { mutableDoubleStateOf(cfg.defaultGstPercent) }
    var taxIncluded by remember(cfg) { mutableStateOf(cfg.defaultTaxIncluded) }
    var supplyType by remember(cfg) { mutableStateOf(cfg.supplyType) }
    var applyAllItems by remember(cfg) { mutableStateOf(cfg.applyDefaultGstToAllItems) }
    var invoicePrefix by remember(cfg) { mutableStateOf(cfg.invoicePrefix) }
    var nextInvoiceNoText by remember(cfg) { mutableStateOf(cfg.nextInvoiceNumber.toString()) }
    var showGstSlabPicker by remember { mutableStateOf(false) }

    val saleTxs = remember(periodTransactions) { periodTransactions.filter { it.type == "SELL" } }
    val buyTxs = remember(periodTransactions) { periodTransactions.filter { it.type == "BUY" } }

    val outputGst = remember(saleTxs, uiState.txTaxRecords) {
        saleTxs.sumOf { tx ->
            (uiState.txTaxRecords[tx.upiRef] ?: uiState.txTaxRecords["id::${tx.id}"])?.totalGstAmount ?: 0.0
        }
    }
    val inputItc = remember(buyTxs, uiState.txTaxRecords) {
        buyTxs.sumOf { tx ->
            (uiState.txTaxRecords[tx.upiRef] ?: uiState.txTaxRecords["id::${tx.id}"])?.totalGstAmount ?: 0.0
        }
    }
    val netTaxPayable = remember(outputGst, inputItc) { outputGst - inputItc }
    val slabRows = remember(periodTransactions, uiState.txTaxRecords) {
        TaxCalculator.buildSlabReportRows(periodTransactions, uiState.txTaxRecords)
    }

    Text(
        text = strings.reportsTaxReportBtn,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 15.sp,
        color = Color(0xFF0A4DA2)
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ReportMiniStatChip(strings.taxOutputGstLabel, EnglishFormatters.decimalAmount(outputGst), Modifier.weight(1f))
        ReportMiniStatChip(strings.taxInputItcLabel, EnglishFormatters.decimalAmount(inputItc), Modifier.weight(1f))
        ReportMiniStatChip(strings.taxNetPayableLabel, EnglishFormatters.decimalAmount(netTaxPayable), Modifier.weight(1f))
    }

    // Store Tax Setup Card
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(1.2.dp, Color(0xFFCBD5E1)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reports_tax_setup_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = strings.taxSetupTitle,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                color = BrandTealDark
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.taxEnableGstLabel, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Switch(
                    checked = gstEnabled,
                    onCheckedChange = { gstEnabled = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF10B981))
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.taxDefaultSlabLabel, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                OutlinedButton(
                    onClick = { showGstSlabPicker = true },
                    colors = appOutlinedButtonColors(Color(0xFF0A4DA2), Color.White),
                    border = BorderStroke(1.dp, Color(0xFF0A4DA2)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("reports_default_gst_selector")
                ) {
                    Text(
                        text = GstTaxCatalog.formatRate(defaultRate),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.addItemTaxIncluded, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Switch(
                    checked = taxIncluded,
                    onCheckedChange = { taxIncluded = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF10B981))
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.taxApplyAllItemsLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = applyAllItems,
                    onCheckedChange = { applyAllItems = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF0A4DA2))
                )
            }

            // Supply Type Toggle Chips
            Text(strings.taxSupplyTypeLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "INTRA_STATE" to strings.taxIntraStateLabel,
                    "INTER_STATE" to strings.taxInterStateLabel
                ).forEach { (key, lbl) ->
                    val selected = supplyType.equals(key, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) Color(0xFF0A4DA2) else Color.White,
                        border = BorderStroke(1.dp, if (selected) Color(0xFF0A4DA2) else Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { supplyType = key }
                    ) {
                        Text(
                            text = lbl,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) Color.White else TextPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = invoicePrefix,
                    onValueChange = { invoicePrefix = it.uppercase(Locale.ENGLISH).take(8) },
                    label = { Text(strings.taxInvoicePrefixLabel, fontSize = 11.sp) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = nextInvoiceNoText,
                    onValueChange = { nextInvoiceNoText = it.toEnglishDigits().filter { c -> c.isDigit() } },
                    label = { Text(strings.taxNextInvoiceNoLabel, fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
            }

            Button(
                onClick = {
                    onSaveTaxConfig(
                        cfg.copy(
                            isGstEnabled = gstEnabled,
                            defaultGstPercent = defaultRate,
                            defaultTaxIncluded = taxIncluded,
                            supplyType = supplyType,
                            applyDefaultGstToAllItems = applyAllItems,
                            invoicePrefix = invoicePrefix.trim().ifBlank { "INV" },
                            nextInvoiceNumber = (nextInvoiceNoText.toIntOrNull() ?: cfg.nextInvoiceNumber).coerceAtLeast(1)
                        )
                    )
                },
                colors = appFilledButtonColors(Color(0xFF0A4DA2)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("reports_save_tax_config_btn")
            ) {
                Text(strings.taxSaveConfigBtn, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }

    // GST Slab Breakdown Table
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reports_gst_slab_table")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = strings.taxSlabBreakdownTitle,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                color = BrandTealDark
            )
            if (slabRows.isEmpty()) {
                Text(
                    text = strings.ledgerNoEntries,
                    fontSize = 12.sp,
                    color = TextSecondary
                )
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Slab", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextSecondary, modifier = Modifier.weight(1.1f))
                    Text("Taxable", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextSecondary, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                    Text("GST", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextSecondary, modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
                    Text("Bills", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextSecondary, modifier = Modifier.weight(0.5f), textAlign = TextAlign.End)
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))
                slabRows.forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(row.slabLabel.toEnglishDigits(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1.1f))
                        Text(EnglishFormatters.decimalAmount(row.taxableAmount), fontSize = 11.sp, color = TextPrimary, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                        Text(EnglishFormatters.decimalAmount(row.totalTaxAmount), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0369A1), modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
                        Text("${row.invoiceCount}".toEnglishDigits(), fontSize = 11.sp, color = TextSecondary, modifier = Modifier.weight(0.5f), textAlign = TextAlign.End)
                    }
                    HorizontalDivider(color = Color(0xFFF1F5F9))
                }
            }
        }
    }

    // Recent Bills with 1-Tap Invoice Preview
    if (saleTxs.isNotEmpty()) {
        Text(
            text = "${strings.invoiceTitlePrefix} (${saleTxs.size})".toEnglishDigits(),
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = TextPrimary
        )
        saleTxs.take(10).forEach { tx ->
            ReportTransactionRow(
                tx = tx,
                dateText = dateFormatter.format(Date(tx.timestamp)).toEnglishDigits(),
                amountColor = AccentGreenDark,
                onClick = { onOpenInvoice(tx) },
                onInvoiceClick = { onOpenInvoice(tx) }
            )
        }
    }

    if (showGstSlabPicker) {
        AddGstSlabDialog(
            selectedRate = defaultRate,
            onConfirm = { picked ->
                defaultRate = picked
                showGstSlabPicker = false
            },
            onDismiss = { showGstSlabPicker = false }
        )
    }
}

private val activeReportPrintWebViews = mutableSetOf<WebView>()

internal fun buildBusinessReportPrintHtml(
    reportTitle: String,
    shopCategoryLabel: String,
    periodKey: String,
    activeTab: String,
    periodSales: Double,
    periodPurchases: Double,
    periodProfit: Double,
    pendingUdharTotal: Double,
    periodTransactions: List<TransactionRecord>,
    txTaxRecords: Map<String, TransactionTaxRecord>,
    storeTaxConfig: StoreTaxConfig,
    shopProducts: List<ProductItem>,
    customers: List<CustomerEntity>,
    suppliers: List<SupplierEntity>,
    generatedAtText: String,
    languageCode: String = "en"
): String {
    val dateFmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH)
    val tabUpper = activeTab.uppercase(Locale.ENGLISH)
    val headerAccent = when (tabUpper) {
        "TAX" -> "#0A4DA2"
        "PURCHASE" -> "#1D4ED8"
        "STOCK" -> "#B45309"
        "UDHAR" -> "#6D28D9"
        else -> "#0F766E"
    }

    val saleTxs = periodTransactions.filter { it.type == "SELL" }
    val buyTxs = periodTransactions.filter { it.type == "BUY" }

    val detailSectionHtml = when (tabUpper) {
        "TAX" -> {
            val outputGst = saleTxs.sumOf { tx ->
                (txTaxRecords[tx.upiRef] ?: txTaxRecords["id::${tx.id}"])?.totalGstAmount ?: 0.0
            }
            val inputItc = buyTxs.sumOf { tx ->
                (txTaxRecords[tx.upiRef] ?: txTaxRecords["id::${tx.id}"])?.totalGstAmount ?: 0.0
            }
            val netPayable = outputGst - inputItc
            val slabRows = TaxCalculator.buildSlabReportRows(periodTransactions, txTaxRecords)
            val slabTableRows = if (slabRows.isEmpty()) {
                "<tr><td colspan='7' style='text-align:center;color:#64748B;padding:10px;'>No GST transactions in selected period</td></tr>"
            } else {
                slabRows.joinToString("") { row ->
                    """
                    <tr>
                        <td style="font-weight:700;">${escapeReportHtml(row.slabLabel.toEnglishDigits())}</td>
                        <td style="text-align:right;">${escapeReportHtml(EnglishFormatters.decimalAmount(row.taxableAmount))}</td>
                        <td style="text-align:right;">${escapeReportHtml(EnglishFormatters.decimalAmount(row.cgstAmount))}</td>
                        <td style="text-align:right;">${escapeReportHtml(EnglishFormatters.decimalAmount(row.sgstAmount))}</td>
                        <td style="text-align:right;">${escapeReportHtml(EnglishFormatters.decimalAmount(row.igstAmount))}</td>
                        <td style="text-align:right;font-weight:700;color:#0369A1;">${escapeReportHtml(EnglishFormatters.decimalAmount(row.totalTaxAmount))}</td>
                        <td style="text-align:right;">${row.invoiceCount}</td>
                    </tr>
                    """.trimIndent()
                }
            }
            """
            <div class="section-title" style="color:#0A4DA2;">GST / Tax Report</div>
            <div class="mini-grid">
                <div class="mini-card"><span>Output GST</span><strong>${escapeReportHtml(EnglishFormatters.decimalAmount(outputGst))}</strong></div>
                <div class="mini-card"><span>Input ITC</span><strong>${escapeReportHtml(EnglishFormatters.decimalAmount(inputItc))}</strong></div>
                <div class="mini-card"><span>Net Tax Payable</span><strong style="color:#0A4DA2;">${escapeReportHtml(EnglishFormatters.decimalAmount(netPayable))}</strong></div>
            </div>
            <div class="config-strip">
                GST Billing: <strong>${if (storeTaxConfig.isGstEnabled) "Enabled" else "Disabled"}</strong> &bull;
                Default Slab: <strong>${escapeReportHtml(GstTaxCatalog.formatRate(storeTaxConfig.defaultGstPercent))}</strong> &bull;
                Supply: <strong>${if (storeTaxConfig.supplyType.equals("INTER_STATE", true)) "Inter-State (IGST)" else "Intra-State (CGST + SGST)"}</strong> &bull;
                Invoice Prefix: <strong>${escapeReportHtml(storeTaxConfig.invoicePrefix)}</strong>
            </div>
            <table>
                <thead>
                    <tr>
                        <th>GST Slab</th>
                        <th style="text-align:right;">Taxable</th>
                        <th style="text-align:right;">CGST</th>
                        <th style="text-align:right;">SGST</th>
                        <th style="text-align:right;">IGST</th>
                        <th style="text-align:right;">Total GST</th>
                        <th style="text-align:right;">Bills</th>
                    </tr>
                </thead>
                <tbody>$slabTableRows</tbody>
            </table>
            """.trimIndent()
        }

        "PURCHASE" -> {
            val paidAmt = buyTxs.filter { it.paymentMode != "ઉધાર" && !it.entryTitle.contains("ઉધાર") }.sumOf { it.amount }
            val creditAmt = buyTxs.filter { it.paymentMode == "ઉધાર" || it.entryTitle.contains("ઉધાર") }.sumOf { it.amount }
            val rows = if (buyTxs.isEmpty()) {
                "<tr><td colspan='4' style='text-align:center;color:#64748B;padding:10px;'>No purchase entries in selected period</td></tr>"
            } else {
                buyTxs.take(40).joinToString("") { tx ->
                    """
                    <tr>
                        <td style="font-weight:600;">${escapeReportHtml(tx.customerName.ifBlank { "Supplier" }.toEnglishDigits())}</td>
                        <td>${escapeReportHtml(dateFmt.format(Date(tx.timestamp)).toEnglishDigits())}</td>
                        <td>${escapeReportHtml(tx.paymentMode.toEnglishDigits())}</td>
                        <td style="text-align:right;font-weight:700;color:#1D4ED8;">${escapeReportHtml(EnglishFormatters.intAmount(tx.amount))}</td>
                    </tr>
                    """.trimIndent()
                }
            }
            """
            <div class="section-title" style="color:#1D4ED8;">Purchase Report (${buyTxs.size})</div>
            <div class="mini-grid">
                <div class="mini-card"><span>Paid Purchase</span><strong>${escapeReportHtml(EnglishFormatters.intAmount(paidAmt))}</strong></div>
                <div class="mini-card"><span>Credit Purchase</span><strong>${escapeReportHtml(EnglishFormatters.intAmount(creditAmt))}</strong></div>
            </div>
            <table>
                <thead><tr><th>Supplier</th><th>Date</th><th>Mode</th><th style="text-align:right;">Amount</th></tr></thead>
                <tbody>$rows</tbody>
            </table>
            """.trimIndent()
        }

        "STOCK" -> {
            val totalCostValue = shopProducts.sumOf { it.stock * it.costPrice }
            val lowCount = shopProducts.count { it.stock <= it.minStockAlert && it.stock > 0 }
            val outCount = shopProducts.count { it.stock <= 0 }
            val rows = shopProducts.sortedBy { it.stock }.take(50).joinToString("") { item ->
                val isLow = item.stock <= item.minStockAlert
                """
                <tr>
                    <td style="font-weight:600;">${escapeReportHtml(item.localizedName(languageCode).toEnglishDigits())}</td>
                    <td>${escapeReportHtml(item.category.toEnglishDigits())}</td>
                    <td style="text-align:right;">${escapeReportHtml(EnglishFormatters.intAmount(item.sellPrice))}</td>
                    <td style="text-align:right;font-weight:700;color:${if (isLow) "#B91C1C" else "#15803D"};">${item.stock.toInt()} ${escapeReportHtml(item.unit.toEnglishDigits())}</td>
                </tr>
                """.trimIndent()
            }
            """
            <div class="section-title" style="color:#B45309;">Stock Report (${shopProducts.size})</div>
            <div class="mini-grid">
                <div class="mini-card"><span>Stock Value</span><strong>${escapeReportHtml(EnglishFormatters.intAmount(totalCostValue))}</strong></div>
                <div class="mini-card"><span>Low Stock</span><strong>$lowCount</strong></div>
                <div class="mini-card"><span>Out of Stock</span><strong>$outCount</strong></div>
            </div>
            <table>
                <thead><tr><th>Item</th><th>Category</th><th style="text-align:right;">Sell Price</th><th style="text-align:right;">Stock</th></tr></thead>
                <tbody>$rows</tbody>
            </table>
            """.trimIndent()
        }

        "UDHAR" -> {
            val dueCustomers = customers.filter { it.isActive && it.udharBalance > 0.0 }.sortedByDescending { it.udharBalance }
            val payableSuppliers = suppliers.filter { it.isActive && it.balanceDue > 0.0 }.sortedByDescending { it.balanceDue }
            val totalCustDue = dueCustomers.sumOf { it.udharBalance }
            val totalSupDue = payableSuppliers.sumOf { it.balanceDue }
            val rows = if (dueCustomers.isEmpty() && payableSuppliers.isEmpty()) {
                "<tr><td colspan='3' style='text-align:center;color:#64748B;padding:10px;'>No pending udhar entries</td></tr>"
            } else {
                dueCustomers.take(40).joinToString("") { c ->
                    """
                    <tr>
                        <td style="font-weight:600;">${escapeReportHtml(c.name.toEnglishDigits())}</td>
                        <td>${escapeReportHtml(c.phone.ifBlank { "-" }.toEnglishDigits())}</td>
                        <td style="text-align:right;font-weight:700;color:#B45309;">${escapeReportHtml(EnglishFormatters.intAmount(c.udharBalance))}</td>
                    </tr>
                    """.trimIndent()
                }
            }
            """
            <div class="section-title" style="color:#6D28D9;">Udhar Report</div>
            <div class="mini-grid">
                <div class="mini-card"><span>Receivable (Customers)</span><strong>${escapeReportHtml(EnglishFormatters.intAmount(totalCustDue))}</strong></div>
                <div class="mini-card"><span>Payable (Suppliers)</span><strong>${escapeReportHtml(EnglishFormatters.intAmount(totalSupDue))}</strong></div>
            </div>
            <table>
                <thead><tr><th>Customer</th><th>Phone</th><th style="text-align:right;">Pending Udhar</th></tr></thead>
                <tbody>$rows</tbody>
            </table>
            """.trimIndent()
        }

        else -> {
            val upiAmt = saleTxs.filter { it.paymentMode.equals("UPI", ignoreCase = true) }.sumOf { it.amount }
            val cashAmt = saleTxs.filter { it.paymentMode.equals("Cash", ignoreCase = true) || it.paymentMode == "રોકડ" }.sumOf { it.amount }
            val avgBill = if (saleTxs.isEmpty()) 0.0 else periodSales / saleTxs.size
            val rows = if (saleTxs.isEmpty()) {
                "<tr><td colspan='4' style='text-align:center;color:#64748B;padding:10px;'>No sale entries in selected period</td></tr>"
            } else {
                saleTxs.take(40).joinToString("") { tx ->
                    """
                    <tr>
                        <td style="font-weight:600;">${escapeReportHtml(tx.customerName.ifBlank { "Walk-in" }.toEnglishDigits())}</td>
                        <td>${escapeReportHtml(dateFmt.format(Date(tx.timestamp)).toEnglishDigits())}</td>
                        <td>${escapeReportHtml(tx.paymentMode.toEnglishDigits())}</td>
                        <td style="text-align:right;font-weight:700;color:#15803D;">${escapeReportHtml(EnglishFormatters.intAmount(tx.amount))}</td>
                    </tr>
                    """.trimIndent()
                }
            }
            """
            <div class="section-title" style="color:#15803D;">Sales Report (${saleTxs.size})</div>
            <div class="mini-grid">
                <div class="mini-card"><span>UPI</span><strong>${escapeReportHtml(EnglishFormatters.intAmount(upiAmt))}</strong></div>
                <div class="mini-card"><span>Cash</span><strong>${escapeReportHtml(EnglishFormatters.intAmount(cashAmt))}</strong></div>
                <div class="mini-card"><span>Avg Bill</span><strong>${escapeReportHtml(EnglishFormatters.intAmount(avgBill))}</strong></div>
            </div>
            <table>
                <thead><tr><th>Customer</th><th>Date</th><th>Mode</th><th style="text-align:right;">Amount</th></tr></thead>
                <tbody>$rows</tbody>
            </table>
            """.trimIndent()
        }
    }

    val profitColor = if (periodProfit >= 0) "#B45309" else "#B91C1C"

    return """
    <!DOCTYPE html>
    <html>
    <head>
    <meta charset="UTF-8"/>
    <style>
        @page { size: A4 portrait; margin: 10mm; }
        * { box-sizing: border-box; -webkit-print-color-adjust: exact !important; print-color-adjust: exact !important; }
        body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; color: #0F172A; margin: 0; padding: 8px; background: #FFFFFF; }
        .card { border: 1px solid #CBD5E1; border-radius: 10px; overflow: hidden; }
        .top-bar { height: 7px; background: $headerAccent; }
        .body { padding: 18px 20px; }
        .header { display: flex; justify-content: space-between; align-items: flex-start; border-bottom: 1.5px solid #E2E8F0; padding-bottom: 12px; }
        .badge { display: inline-block; padding: 3px 10px; border-radius: 99px; background: $headerAccent; color: #FFFFFF; font-size: 11px; font-weight: 800; }
        .kpi-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; margin-top: 14px; }
        .kpi { border-radius: 10px; padding: 12px 14px; }
        .kpi span { display: block; font-size: 11px; font-weight: 700; }
        .kpi strong { display: block; font-size: 18px; font-weight: 900; color: #0F172A; margin-top: 3px; }
        .section-title { font-size: 15px; font-weight: 900; margin-top: 18px; margin-bottom: 10px; }
        .mini-grid { display: flex; gap: 8px; margin-bottom: 12px; }
        .mini-card { flex: 1; background: #F8FAFC; border: 1px solid #E2E8F0; border-radius: 8px; padding: 8px 10px; text-align: center; }
        .mini-card span { display: block; font-size: 10.5px; color: #64748B; }
        .mini-card strong { display: block; font-size: 13.5px; font-weight: 800; margin-top: 2px; }
        .config-strip { background: #EFF6FF; border: 1px solid #BFDBFE; border-radius: 8px; padding: 8px 12px; font-size: 11.5px; color: #1E3A8A; margin-bottom: 12px; }
        table { width: 100%; border-collapse: collapse; font-size: 12px; }
        thead th { background: #F1F5F9; padding: 8px 6px; text-align: left; border-bottom: 1.5px solid #CBD5E1; font-weight: 700; color: #334155; }
        tbody td { padding: 7px 6px; border-bottom: 1px solid #F1F5F9; }
        .footer { text-align: center; font-size: 10.5px; color: #64748B; margin-top: 18px; }
    </style>
    </head>
    <body>
        <div class="card">
            <div class="top-bar"></div>
            <div class="body">
                <div class="header">
                    <div>
                        <div style="font-size:20px;font-weight:900;color:$headerAccent;">${escapeReportHtml(reportTitle.toEnglishDigits())}</div>
                        <div style="font-size:12px;color:#475569;margin-top:3px;">${escapeReportHtml(shopCategoryLabel.toEnglishDigits())}</div>
                    </div>
                    <div style="text-align:right;">
                        <span class="badge">${escapeReportHtml(periodKey)} &bull; ${escapeReportHtml(tabUpper)}</span>
                        <div style="font-size:11px;color:#64748B;margin-top:4px;">Generated: ${escapeReportHtml(generatedAtText)}</div>
                    </div>
                </div>

                <div class="kpi-grid">
                    <div class="kpi" style="background:#E7F8ED;border:1.5px solid #86EFAC;">
                        <span style="color:#15803D;">Total Sale</span>
                        <strong>${escapeReportHtml(EnglishFormatters.intAmount(periodSales))}</strong>
                    </div>
                    <div class="kpi" style="background:#E8F1FF;border:1.5px solid #93C5FD;">
                        <span style="color:#1D4ED8;">Total Purchase</span>
                        <strong>${escapeReportHtml(EnglishFormatters.intAmount(periodPurchases))}</strong>
                    </div>
                    <div class="kpi" style="background:#FFF4E5;border:1.5px solid #FCD34D;">
                        <span style="color:$profitColor;">Net Profit</span>
                        <strong>${escapeReportHtml(EnglishFormatters.intAmount(periodProfit))}</strong>
                    </div>
                    <div class="kpi" style="background:#F3E8FF;border:1.5px solid #D8B4FE;">
                        <span style="color:#0F766E;">Pending Udhar</span>
                        <strong>${escapeReportHtml(EnglishFormatters.intAmount(pendingUdharTotal))}</strong>
                    </div>
                </div>

                $detailSectionHtml

                <div class="footer">~ Digitally Generated Business Report ~</div>
            </div>
            <div class="top-bar"></div>
        </div>
    </body>
    </html>
    """.trimIndent()
}

private fun printBusinessReportHtml(
    context: Context,
    jobName: String,
    html: String
) {
    val printAttributes = PrintAttributes.Builder()
        .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
        .build()

    runCatching {
        val webView = WebView(context)
        activeReportPrintWebViews.add(webView)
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
                activeReportPrintWebViews.remove(webView)
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }
}

private fun escapeReportHtml(raw: String): String {
    return raw.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
