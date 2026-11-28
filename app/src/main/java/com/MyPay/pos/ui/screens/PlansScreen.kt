package com.MyPay.pos.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.MyPay.pos.util.safeStartActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.MyPay.pos.security.RbacPolicy
import com.MyPay.pos.ui.components.ResponsiveButtonContentPadding
import com.MyPay.pos.ui.localization.LocalAppStrings
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.ui.theme.AccentGreenDark
import com.MyPay.pos.ui.theme.AccentGreenSell
import com.MyPay.pos.ui.theme.AlertRedDark
import com.MyPay.pos.ui.theme.BrandTealContainer
import com.MyPay.pos.ui.theme.BrandTealDark
import com.MyPay.pos.ui.theme.BrandTealPrimary
import com.MyPay.pos.ui.theme.CardBorderHighlightGreen
import com.MyPay.pos.ui.theme.CardBorderHighlightTeal
import com.MyPay.pos.ui.theme.TextSecondary
import com.MyPay.pos.ui.theme.WarningAmberDark
import com.MyPay.pos.ui.theme.appFilledButtonColors
import com.MyPay.pos.ui.theme.appOutlinedTextFieldColors
import com.MyPay.pos.ui.viewmodel.PosUiState
import com.MyPay.pos.ui.viewmodel.PosViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlansScreen(
    viewModel: PosViewModel,
    uiState: PosUiState,
    onOpenAdminConsole: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val profile = uiState.merchantProfile
    val plans by viewModel.subscriptionPlans.collectAsState()
    val referralSchemes by viewModel.referralSchemes.collectAsState()

    val blackTextFieldColors = appOutlinedTextFieldColors()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.plansTitle,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 20.sp,
                    color = BrandTealDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = strings.plansChoosePlanTitle,
                    fontSize = 12.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onOpenAdminConsole,
                colors = appFilledButtonColors(BrandTealContainer),
                shape = RoundedCornerShape(10.dp),
                contentPadding = ResponsiveButtonContentPadding,
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .testTag("admin_console_top_button")
            ) {
                Icon(imageVector = Icons.Default.AdminPanelSettings, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = strings.adminShort, fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // 1. ACTIVE PLAN CARD (Perfect Balanced Alignment)
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("active_plan_card")
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(BrandTealPrimary.copy(alpha = 0.12f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = null,
                                tint = BrandTealPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = profile.activePlan.toEnglishDigits(),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = BrandTealDark
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (profile.isTrialActive) strings.planTrialName else strings.plansCurrentStatus,
                                fontSize = 11.sp,
                                color = if (profile.isTrialActive) WarningAmberDark else AccentGreenDark,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (profile.daysRemaining > 5) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (profile.daysRemaining > 5) Color(0xFF86EFAC) else Color(0xFFFCD34D)
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = null,
                                tint = if (profile.daysRemaining > 5) AccentGreenDark else WarningAmberDark,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${profile.daysRemaining} ${strings.plansDaysLeftSuffix}".toEnglishDigits(),
                                color = if (profile.daysRemaining > 5) AccentGreenDark else WarningAmberDark,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }
        }

        // 2. SELECTION OF PLAN SECTION
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${strings.plansChoosePlanTitle} (${plans.size})".toEnglishDigits(),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                color = BrandTealDark
            )
        }

        plans.forEach { plan ->
            val isCurrentPlan = profile.activePlan.contains(plan.name, ignoreCase = true)
            val localizedPlanTitle = strings.localizedPlanName(plan.id, plan.name)
            val localizedPlanSubtitle = strings.localizedPlanDesc(plan.id, plan.description)
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(
                    width = if (isCurrentPlan) 2.5.dp else 1.8.dp,
                    color = if (isCurrentPlan) BrandTealDark else CardBorderHighlightTeal
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = if (isCurrentPlan) 4.dp else 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    // Plan Header: Title + Badge on left, Price + Duration on right
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = localizedPlanTitle,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 16.sp,
                                    color = BrandTealDark,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.align(Alignment.CenterVertically),
                                    color = when (plan.badge) {
                                        "FREE" -> Color(0xFFE0F2FE)
                                        "POPULAR" -> Color(0xFFDCFCE7)
                                        "BEST VALUE" -> Color(0xFFFEF3C7)
                                        else -> Color(0xFFF1F5F9)
                                    },
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        when (plan.badge) {
                                            "FREE" -> Color(0xFFBAE6FD)
                                            "POPULAR" -> Color(0xFFBBF7D0)
                                            "BEST VALUE" -> Color(0xFFFDE68A)
                                            else -> Color(0xFFE2E8F0)
                                        }
                                    )
                                ) {
                                    Text(
                                        text = plan.badge.toEnglishDigits(),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black,
                                        color = when (plan.badge) {
                                            "FREE" -> Color(0xFF0369A1)
                                            "POPULAR" -> Color(0xFF15803D)
                                            "BEST VALUE" -> Color(0xFFB45309)
                                            else -> Color(0xFF475569)
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = localizedPlanSubtitle,
                                fontSize = 11.sp,
                                color = Color(0xFF64748B),
                                lineHeight = 16.sp
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (plan.price <= 0.0) "₹0" else "₹${plan.price.toInt()}".toEnglishDigits(),
                                fontWeight = FontWeight.Black,
                                fontSize = 22.sp,
                                color = if (plan.price <= 0.0) AccentGreenDark else BrandTealDark
                            )
                            Text(
                                text = "${plan.durationDays} Days".toEnglishDigits(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF8FAFC),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            plan.features.forEach { feat ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = AccentGreenDark,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = feat.toEnglishDigits(),
                                        fontSize = 11.sp,
                                        color = Color(0xFF334155),
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    val canManageBilling = uiState.hasPermission(RbacPolicy.PERM_BILLING_MANAGE)
                    if (plan.price <= 0.0) {
                        if (isCurrentPlan) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFDCFCE7),
                                border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("plan_status_badge_${plan.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Verified,
                                        contentDescription = null,
                                        tint = AccentGreenDark,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = strings.plansFreeActiveBtn,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp,
                                        color = AccentGreenDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    val trialRef = "FREE-TRIAL-" + (1000..9999).random()
                                    viewModel.confirmPlanPayment(plan, trialRef)
                                    Toast.makeText(context, "🎉 ${strings.msgPlanActivated}", Toast.LENGTH_LONG).show()
                                },
                                enabled = canManageBilling,
                                colors = appFilledButtonColors(containerColor = AccentGreenDark),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = ResponsiveButtonContentPadding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("activate_free_trial_button_${plan.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.plansStartFreeTrialBtn,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        // Google Play Payments Policy compliant informational tier badge (no in-app UPI/UTR checkout)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCurrentPlan) Color(0xFFDCFCE7) else Color(0xFFF1F5F9),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isCurrentPlan) Color(0xFF86EFAC) else Color(0xFFCBD5E1)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("plan_status_badge_${plan.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                            ) {
                                Icon(
                                    imageVector = if (isCurrentPlan) Icons.Default.Verified else Icons.Default.Stars,
                                    contentDescription = null,
                                    tint = if (isCurrentPlan) AccentGreenDark else BrandTealDark,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isCurrentPlan) strings.plansFreeActiveBtn else strings.plansIncludedInTierLabel,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = if (isCurrentPlan) AccentGreenDark else BrandTealDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. 🎁 REFERRAL SCHEMES SECTION (Polished Balanced Alignment)
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFF0FDF4)),
            border = BorderStroke(2.dp, CardBorderHighlightGreen),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("referral_program_card")
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                // Header with badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(AccentGreenSell.copy(alpha = 0.2f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.CardGiftcard,
                                contentDescription = null,
                                tint = AccentGreenDark,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "🎁 ${strings.plansReferralTitle}",
                                fontWeight = FontWeight.Black,
                                fontSize = 16.sp,
                                color = AccentGreenDark
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFDCFCE7),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF86EFAC))
                    ) {
                        Text(
                            text = "${profile.referralCount} Referrals".toEnglishDigits(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = AccentGreenDark,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    referralSchemes.filter { it.isActive }.forEach { scheme ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White)
                                .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFEF3C7))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = Color(0xFFD97706),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.localizedReferralTitle(scheme.id, scheme.title),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = BrandTealDark
                                )
                                Spacer(modifier = Modifier.height(1.dp))
                                Text(
                                    text = strings.localizedReferralDesc(scheme.id, scheme.rewardDescription),
                                    fontSize = 11.sp,
                                    color = Color(0xFF475569)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFDCFCE7),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF86EFAC))
                            ) {
                                Text(
                                    text = "+${scheme.rewardDays}d".toEnglishDigits(),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    color = AccentGreenDark,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .border(1.5.dp, Color(0xFF86EFAC), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.plansReferralTitle,
                            fontSize = 10.sp,
                            color = Color(0xFF64748B),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = profile.referralCode.toEnglishDigits(),
                            fontWeight = FontWeight.Black,
                            fontSize = 17.sp,
                            color = BrandTealDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("ref_code", profile.referralCode))
                            Toast.makeText(context, strings.copied, Toast.LENGTH_SHORT).show()
                        },
                        colors = appFilledButtonColors(BrandTealPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = ResponsiveButtonContentPadding,
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("copy_referral_code_button")
                    ) {
                        Icon(imageVector = Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = strings.copy, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = {
                        val shareMessage = "${strings.appName} - ${strings.plansShareWaBtn}: ${profile.referralCode.toEnglishDigits()} (${strings.plan1MName})"
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareMessage)
                            setPackage("com.whatsapp")
                        }
                        context.safeStartActivity(
                            intent = intent,
                            onUnavailable = {
                                val fallbackIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareMessage)
                                }
                                context.safeStartActivity(fallbackIntent, fallbackChooserTitle = strings.plansShareWaBtn)
                            }
                        )
                    },
                    colors = appFilledButtonColors(Color(0xFF15803D)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("whatsapp_share_referral_button")
                ) {
                    Icon(imageVector = Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.plansShareWaBtn,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color.White
                    )
                }
            }
        }

        // 4. LICENSE KEY ACTIVATION CARD (Card 6: Perfect Text Alignment & Layout)
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.8.dp, CardBorderHighlightTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("license_activation_card")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.Start
            ) {
                // Header with Key Icon & Titles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(BrandTealPrimary.copy(alpha = 0.12f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = null,
                            tint = BrandTealPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = strings.plansLicenseTitle,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = BrandTealDark,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "1MONTH-MYPAY-XXXX / YEARLY-MYPAY-XXXX",
                            fontSize = 11.sp,
                            color = Color(0xFF64748B),
                            textAlign = TextAlign.Start,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = uiState.licenseActivationInput,
                    onValueChange = { viewModel.updateLicenseInput(it.uppercase()) },
                    label = {
                        Text(
                            text = strings.plansLicenseTitle,
                            textAlign = TextAlign.Start
                        )
                    },
                    placeholder = {
                        Text(
                            text = strings.plansLicenseHint,
                            textAlign = TextAlign.Start,
                            color = TextSecondary
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = null,
                            tint = BrandTealPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        if (uiState.licenseActivationInput.isNotBlank()) {
                            IconButton(onClick = { viewModel.updateLicenseInput("") }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = strings.close,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    },
                    textStyle = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                        textAlign = TextAlign.Start
                    ),
                    singleLine = true,
                    colors = blackTextFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("license_key_input")
                )

                if (uiState.generatedLicenseKey.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFECFDF5),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFA7F3D0)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.updateLicenseInput(uiState.generatedLicenseKey)
                                viewModel.activateLicenseKey()
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.Start
                            ) {
                                Text(
                                    text = uiState.generatedLicenseKey.toEnglishDigits(),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    color = AccentGreenDark,
                                    textAlign = TextAlign.Start
                                )
                            }
                            Text(
                                text = "${strings.plansActivateBtn} ➔",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = BrandTealPrimary,
                                textAlign = TextAlign.End
                            )
                        }
                    }
                }

                if (uiState.licenseMessage != null) {
                    val isSuccess = !uiState.licenseMessage.equals(strings.msgLicenseInvalid, ignoreCase = true) &&
                        !uiState.licenseMessage.startsWith("❌")
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSuccess) Color(0xFFDCFCE7) else Color(0xFFFEE2E2),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isSuccess) Color(0xFF86EFAC) else Color(0xFFFCA5A5)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (isSuccess) Icons.Default.CheckCircle else Icons.Default.Key,
                                contentDescription = null,
                                tint = if (isSuccess) AccentGreenDark else AlertRedDark,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = uiState.licenseMessage.toEnglishDigits(),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSuccess) AccentGreenDark else AlertRedDark,
                                textAlign = TextAlign.Start,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                val canActivateLicense = uiState.hasPermission(RbacPolicy.PERM_BILLING_MANAGE)
                Button(
                    onClick = {
                        if (uiState.licenseActivationInput.isBlank() && uiState.generatedLicenseKey.isNotBlank()) {
                            viewModel.updateLicenseInput(uiState.generatedLicenseKey)
                        }
                        viewModel.activateLicenseKey()
                    },
                    enabled = canActivateLicense,
                    colors = appFilledButtonColors(
                        containerColor = if (!profile.isTrialActive) AccentGreenDark else BrandTealPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("activate_license_button")
                ) {
                    Icon(
                        imageVector = if (!profile.isTrialActive) Icons.Default.CheckCircle else Icons.Default.Key,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${strings.plansActivateBtn} ➔",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
