package com.example.minorproject.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.minorproject.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class SafetyTip(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val accentColor: Color,
    val category: String
)

val safetyTips = listOf(
    SafetyTip(Icons.Filled.Sms, "Never Share OTP", "No bank, company, or government official will ever ask for your OTP, PIN, or CVV. Sharing them means losing your money.", DangerRed, "OTP Safety"),
    SafetyTip(Icons.Filled.Link, "Verify Links Before Clicking", "Look for HTTPS, check the domain name carefully. Scammers use domains like sbi-update.xyz to mimic real banks.", WarningOrange, "Phishing"),
    SafetyTip(Icons.Filled.QrCodeScanner, "QR Codes Can Steal Money", "Scanning a QR code can send a payment REQUEST to you. Never scan QR codes to 'receive' money — that's always a scam.", TealAccent, "QR Fraud"),
    SafetyTip(Icons.Filled.Work, "Job Scams Are Rising", "If a job requires upfront fees, deposits, or asks you to transfer money to 'activate' your account — it's a scam.", InfoBlue, "Job Fraud"),
    SafetyTip(Icons.Filled.AccountBalance, "Fake RBI/Bank Alerts", "Banks never send SMS with links to update KYC. Always visit your bank's official website or app directly.", DangerRed, "Bank Safety"),
    SafetyTip(Icons.Filled.Phone, "Avoid Unknown App Installs", "Scammers ask you to install remote access apps (AnyDesk, TeamViewer). Never install apps from links sent by strangers.", WarningOrange, "App Safety"),
    SafetyTip(Icons.Filled.CurrencyRupee, "UPI Fraud Prevention", "In UPI, you NEVER need to enter PIN to receive money. If asked to enter PIN to 'get' money, you're being scammed.", SafeGreen, "UPI Safety"),
    SafetyTip(Icons.Filled.People, "Social Engineering", "Scammers create urgency: 'Your account will be blocked!', 'Last chance!'. Real organizations give you time to verify.", TealAccent, "Awareness")
)

@Composable
fun SafetyTipsCarousel(modifier: Modifier = Modifier) {
    val pagerState = rememberPagerState(pageCount = { safetyTips.size })
    val scope = rememberCoroutineScope()

    // Auto-scroll every 5 seconds
    LaunchedEffect(Unit) {
        while (true) {
            delay(5000)
            try {
                val nextPage = (pagerState.currentPage + 1) % safetyTips.size
                pagerState.animateScrollToPage(nextPage)
            } catch (_: Exception) {
                // Handles CancellationException during disposal
            }
        }
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Safety Tips", fontWeight = FontWeight.Bold, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            Text("${pagerState.currentPage + 1}/${safetyTips.size}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
        Spacer(modifier = Modifier.height(10.dp))

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val tip = safetyTips[page]
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkCard),
                border = androidx.compose.foundation.BorderStroke(1.dp, tip.accentColor.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(tip.accentColor.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(tip.icon, contentDescription = null, tint = tip.accentColor, modifier = Modifier.size(22.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(tip.title, fontWeight = FontWeight.SemiBold, color = TextPrimary, style = MaterialTheme.typography.bodyLarge)
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = tip.accentColor.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    tip.category,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tip.accentColor,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(tip.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary, lineHeight = 18.sp)
                    }
                }
            }
        }

        // Indicators
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(safetyTips.size) { index ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .size(if (index == pagerState.currentPage) 8.dp else 5.dp)
                        .clip(CircleShape)
                        .background(
                            if (index == pagerState.currentPage) safetyTips[pagerState.currentPage].accentColor
                            else TextMuted.copy(alpha = 0.2f)
                        )
                )
            }
        }
    }
}
