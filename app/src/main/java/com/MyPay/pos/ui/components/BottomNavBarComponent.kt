package com.MyPay.pos.ui.components

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealLight
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.viewmodel.AppScreen

@Composable
fun BottomNavBarComponent(
    currentScreen: AppScreen,
    onTabSelected: (AppScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    NavigationBar(
        containerColor = Color.White,
        tonalElevation = 8.dp,
        modifier = modifier
    ) {
        val navItemColors = NavigationBarItemDefaults.colors(
            selectedIconColor = BrandTealDark,
            selectedTextColor = BrandTealDark,
            indicatorColor = BrandTealLight,
            unselectedIconColor = TextSecondary,
            unselectedTextColor = TextSecondary
        )

        // Tab 1: Dashboard (Home)
        NavigationBarItem(
            selected = currentScreen == AppScreen.DASHBOARD,
            onClick = { onTabSelected(AppScreen.DASHBOARD) },
            icon = {
                Icon(
                    imageVector = Icons.Default.Dashboard,
                    contentDescription = strings.navDashboard
                )
            },
            label = {
                Text(
                    text = strings.navDashboard,
                    fontSize = 10.sp,
                    fontWeight = if (currentScreen == AppScreen.DASHBOARD) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            },
            colors = navItemColors,
            modifier = Modifier.testTag("nav_tab_dashboard")
        )

        // Tab 2: Inventory
        NavigationBarItem(
            selected = currentScreen == AppScreen.INVENTORY,
            onClick = { onTabSelected(AppScreen.INVENTORY) },
            icon = {
                Icon(
                    imageVector = Icons.Default.Inventory2,
                    contentDescription = strings.navInventory
                )
            },
            label = {
                Text(
                    text = strings.navInventory,
                    fontSize = 10.sp,
                    fontWeight = if (currentScreen == AppScreen.INVENTORY) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            },
            colors = navItemColors,
            modifier = Modifier.testTag("nav_tab_inventory")
        )

        // Tab 4: Ledger
        NavigationBarItem(
            selected = currentScreen == AppScreen.LEDGER,
            onClick = { onTabSelected(AppScreen.LEDGER) },
            icon = {
                Icon(
                    imageVector = Icons.Default.ReceiptLong,
                    contentDescription = strings.navLedger
                )
            },
            label = {
                Text(
                    text = strings.navLedger,
                    fontSize = 10.sp,
                    fontWeight = if (currentScreen == AppScreen.LEDGER) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            },
            colors = navItemColors,
            modifier = Modifier.testTag("nav_tab_ledger")
        )

        // Tab 5: Plans & Referral
        NavigationBarItem(
            selected = currentScreen == AppScreen.PLANS,
            onClick = { onTabSelected(AppScreen.PLANS) },
            icon = {
                Icon(
                    imageVector = Icons.Default.CardGiftcard,
                    contentDescription = strings.navPlans
                )
            },
            label = {
                Text(
                    text = strings.navPlans,
                    fontSize = 10.sp,
                    fontWeight = if (currentScreen == AppScreen.PLANS) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            },
            colors = navItemColors,
            modifier = Modifier.testTag("nav_tab_plans")
        )

        // Tab 6: Settings / Admin
        NavigationBarItem(
            selected = currentScreen == AppScreen.SETTINGS || currentScreen == AppScreen.SUPER_ADMIN,
            onClick = { onTabSelected(AppScreen.SETTINGS) },
            icon = {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = strings.navSettings
                )
            },
            label = {
                Text(
                    text = strings.navSettings,
                    fontSize = 10.sp,
                    fontWeight = if (currentScreen == AppScreen.SETTINGS) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            },
            colors = navItemColors,
            modifier = Modifier.testTag("nav_tab_settings")
        )
    }
}
