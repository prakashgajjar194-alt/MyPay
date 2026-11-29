package com.MyPay.pos.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.MyPay.pos.data.model.MerchantProfile
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.ui.localization.AppStrings
import com.MyPay.pos.ui.localization.EnglishFormatters
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentBlueDark
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val HeaderShareButtonBg = Color(0xFFE0F2FE)

@Composable
fun TopHeaderCircularActionButton(
    icon: ImageVector,
    contentDescription: String,
    containerColor: Color,
    iconTint: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(containerColor)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun SyncBackupShareHeaderActions(
    syncTestTag: String,
    backupTestTag: String,
    shareTestTag: String,
    onSyncClick: () -> Unit,
    onBackupClick: () -> Unit,
    onShareClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingContent: (@Composable RowScope.() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leadingContent?.invoke(this)

        TopHeaderCircularActionButton(
            icon = Icons.Default.CloudSync,
            contentDescription = strings.dashSyncNow,
            containerColor = BrandTealPrimary.copy(alpha = 0.12f),
            iconTint = BrandTealDark,
            testTag = syncTestTag,
            onClick = onSyncClick
        )

        TopHeaderCircularActionButton(
            icon = Icons.Default.CloudUpload,
            contentDescription = strings.dashDriveBackup,
            containerColor = BrandTealPrimary.copy(alpha = 0.12f),
            iconTint = BrandTealDark,
            testTag = backupTestTag,
            onClick = onBackupClick
        )

        TopHeaderCircularActionButton(
            icon = Icons.Default.Share,
            contentDescription = strings.txDetailShareWa,
            containerColor = HeaderShareButtonBg,
            iconTint = AccentBlueDark,
            testTag = shareTestTag,
            onClick = onShareClick
        )
    }
}

internal fun buildInventoryStockSummaryStatement(
    merchantProfile: MerchantProfile,
    shopProducts: List<ProductItem>,
    strings: AppStrings,
    nowMillis: Long = System.currentTimeMillis()
): String {
    val store = merchantProfile.storeName.ifBlank { strings.appName }
    val dateStr = SimpleDateFormat("dd-MMM-yyyy", Locale.ENGLISH).format(Date(nowMillis)).toEnglishDigits()
    val lowStockCount = shopProducts.count { it.stock <= it.minStockAlert }
    val totalStockValue = shopProducts.sumOf { item ->
        val unitRate = if (item.costPrice > 0.0) item.costPrice else item.sellPrice
        item.stock.coerceAtLeast(0.0) * unitRate
    }
    return buildString {
        appendLine("📦 $store - ${strings.invTitle}")
        if (merchantProfile.shopAddress.isNotBlank()) {
            appendLine("📍 ${merchantProfile.shopAddress.toEnglishDigits()}")
        }
        if (merchantProfile.gstNumber.isNotBlank()) {
            appendLine("GSTIN: ${merchantProfile.gstNumber.toEnglishDigits()}")
        }
        appendLine("${strings.txDetailDate}: $dateStr")
        appendLine("${strings.invTotalItems}: ${shopProducts.size}".toEnglishDigits())
        appendLine("${strings.invLowStock}: $lowStockCount".toEnglishDigits())
        appendLine("${strings.invStockValue}: ${EnglishFormatters.intAmount(totalStockValue)}".toEnglishDigits())
        appendLine("--------------------------------")
        appendLine(strings.appName)
    }
}
