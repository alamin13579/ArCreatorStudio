package com.alaminitbd.onecreatorsoft.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.services.BillingService
import com.alaminitbd.onecreatorsoft.ui.components.AppLogo
import com.alaminitbd.onecreatorsoft.ui.theme.*

@Composable
fun PaywallScreen(
    currentLang: AppLanguage,
    context: Context,
    licenseStatus: String = "trial",
    licensePlan: String = "trial",
    trialDaysRemaining: Int = 0,
    onRefreshEntitlement: () -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    var selectedPlan by remember { mutableStateOf("yearly") }
    var statusMessage by remember { mutableStateOf("") }
    val scrollState = rememberScrollState()
    val dir = if (currentLang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    val statusBannerText = when {
        licenseStatus == "active" || licensePlan == "premium" -> Strings.get(currentLang, "premium")
        licenseStatus == "expired" -> Strings.get(currentLang, "expired")
        trialDaysRemaining > 0 -> Strings.get(currentLang, "trial_days_left")
            .replace("{days}", Strings.formatNumber(currentLang, trialDaysRemaining))
        else -> Strings.get(currentLang, "trial_active")
    }

    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BackgroundDark)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header with optional back button
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .testTag("paywall_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = Strings.get(currentLang, "back"),
                                tint = Color.White
                            )
                        }
                    }
                    Text(
                        text = Strings.get(currentLang, "paywall_title"),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                AppLogo(
                    size = 64.dp,
                    contentDescription = Strings.get(currentLang, "app_name")
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Trial / License status card (backed strictly by server license state)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF131D31))
                        .border(
                            width = 1.dp,
                            brush = Brush.horizontalGradient(
                                listOf(Color(0xFF00E5FF).copy(alpha = 0.5f), Color(0xFFD500F9).copy(alpha = 0.5f))
                            ),
                            shape = RoundedCornerShape(18.dp)
                        )
                        .padding(vertical = 14.dp, horizontal = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = statusBannerText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFE2E8F0),
                        modifier = Modifier.testTag("paywall_status_banner")
                    )
                }

            Spacer(modifier = Modifier.height(24.dp))

            // Plan 1: 1 Month
            val is1MonthSelected = selectedPlan == "monthly"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(76.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF0077B6), Color(0xFF4361EE))
                        )
                    )
                    .then(
                        if (is1MonthSelected) {
                            Modifier.border(2.dp, Color.White, RoundedCornerShape(22.dp))
                        } else Modifier
                    )
                    .clickable { selectedPlan = "monthly" }
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0x33000000),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = Strings.get(currentLang, "subscribe_monthly"),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Text(
                        text = "$14.99",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Plan 2: 3 Months
            val is3MonthSelected = selectedPlan == "quarterly"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(76.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF7209B7), Color(0xFFF72585))
                        )
                    )
                    .then(
                        if (is3MonthSelected) {
                            Modifier.border(2.dp, Color.White, RoundedCornerShape(22.dp))
                        } else Modifier
                    )
                    .clickable { selectedPlan = "quarterly" }
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0x33000000),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.DateRange,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = Strings.get(currentLang, "subscribe_quarterly"),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Text(
                        text = "$39.99",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Plan 3: 1 Year (Best value with glowing rainbow border)
            val isYearlySelected = selectedPlan == "yearly"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF2A2010))
                        .border(
                            width = 2.5.dp,
                            brush = Brush.linearGradient(BestValueBorderGradient),
                            shape = RoundedCornerShape(22.dp)
                        )
                        .clickable { selectedPlan = "yearly" }
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0x44F59E0B),
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarMonth,
                                        contentDescription = null,
                                        tint = Color(0xFFFFD166),
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(
                                text = Strings.get(currentLang, "subscribe_yearly"),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Text(
                            text = "$119.99",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                // "Best value" badge on top right
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF7C3AED),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-16).dp, y = (-8).dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = Color(0xFFFFD166),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = Strings.get(currentLang, "best_value"),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Checklist of benefits
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = Strings.get(currentLang, "benefit_unlimited_tools"),
                        fontSize = 14.sp,
                        color = Color(0xFFE2E8F0)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = Strings.get(currentLang, "benefit_4k_recording"),
                        fontSize = 14.sp,
                        color = Color(0xFFE2E8F0)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Strings.get(currentLang, "benefit_no_limits"),
                    fontSize = 14.sp,
                    color = Color(0xFFE2E8F0)
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Gradient Subscribe Button (never self-grants local premium without verified billing)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .shadow(
                        elevation = 14.dp,
                        shape = RoundedCornerShape(28.dp),
                        ambientColor = Color(0xFF00C6FF),
                        spotColor = Color(0xFFFFB703)
                    )
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.horizontalGradient(SubscribeGradient))
                    .clickable {
                        BillingService.subscribe(context, selectedPlan) { _ ->
                            statusMessage = Strings.get(currentLang, "paywall_billing_unavailable")
                        }
                        onRefreshEntitlement()
                    }
                    .testTag("paywall_subscribe_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = Strings.get(currentLang, "subscribe"),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            if (statusMessage.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = statusMessage,
                    fontSize = 13.sp,
                    color = Color(0xFF38BDF8),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("paywall_status_message")
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Restore purchases and Terms links
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Strings.get(currentLang, "restore_purchases"),
                    fontSize = 13.sp,
                    color = Color(0xFF94A3B8),
                    modifier = Modifier
                        .clickable {
                            statusMessage = Strings.get(currentLang, "paywall_restore_unavailable")
                            onRefreshEntitlement()
                        }
                        .testTag("paywall_restore_button")
                )
                Text(
                    text = Strings.get(currentLang, "terms_of_service"),
                    fontSize = 13.sp,
                    color = Color(0xFF94A3B8),
                    modifier = Modifier.clickable {
                        com.alaminitbd.onecreatorsoft.services.ExternalIntentService.openUrl(
                            context = context,
                            url = "https://onecreatorsoft.web.app/terms",
                            fallbackMessage = Strings.get(currentLang, "no_app_for_link")
                        )
                    }
                )
                Text(
                    text = Strings.get(currentLang, "privacy_policy"),
                    fontSize = 13.sp,
                    color = Color(0xFF94A3B8),
                    modifier = Modifier.clickable {
                        com.alaminitbd.onecreatorsoft.services.ExternalIntentService.openUrl(
                            context = context,
                            url = "https://onecreatorsoft.web.app/privacy",
                            fallbackMessage = Strings.get(currentLang, "no_app_for_link")
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = Strings.get(currentLang, "auto_renew_disclaimer"),
                fontSize = 11.sp,
                color = Color(0xFF64748B),
                textAlign = TextAlign.Center,
                lineHeight = 15.sp
            )
            }
        }
    }
}
