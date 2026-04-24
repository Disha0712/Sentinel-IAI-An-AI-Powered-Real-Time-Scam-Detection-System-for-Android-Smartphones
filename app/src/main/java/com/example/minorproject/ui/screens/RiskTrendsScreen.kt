package com.example.minorproject.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingFlat
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.minorproject.analytics.FraudInsightAnalyticsConsole
import com.example.minorproject.ui.components.AnimatedGraph
import com.example.minorproject.ui.components.RiskMeter
import com.example.minorproject.ui.components.ThreatCard

/**
 * Risk Trends Screen — Shows threat analytics dashboard with:
 * - Risk meter gauge
 * - Risk trend graph
 * - Stat cards (24h, 7d, total)
 * - Recent threats list
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RiskTrendsScreen(
    analyticsConsole: FraudInsightAnalyticsConsole,
    onBack: () -> Unit
) {
    val analytics by analyticsConsole.analytics.collectAsState()
    val threatHistory by analyticsConsole.threatHistory.collectAsState()

    val trendDataPoints = threatHistory
        .takeLast(20)
        .map { it.score }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F0F1A))
    ) {
        TopAppBar(
            title = { Text("Risk Trends", color = Color.White, fontWeight = FontWeight.Bold) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Risk Meter + Trend
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RiskMeter(
                        score = analytics.averageRiskScore,
                        size = 110.dp,
                        label = "Avg Risk"
                    )

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val trendIcon = when (analytics.riskTrend) {
                            FraudInsightAnalyticsConsole.RiskTrend.INCREASING -> Icons.Default.TrendingUp
                            FraudInsightAnalyticsConsole.RiskTrend.DECREASING -> Icons.Default.TrendingDown
                            FraudInsightAnalyticsConsole.RiskTrend.STABLE -> Icons.Default.TrendingFlat
                        }
                        val trendColor = when (analytics.riskTrend) {
                            FraudInsightAnalyticsConsole.RiskTrend.INCREASING -> Color(0xFFEF4444)
                            FraudInsightAnalyticsConsole.RiskTrend.DECREASING -> Color(0xFF10B981)
                            FraudInsightAnalyticsConsole.RiskTrend.STABLE -> Color(0xFF6366F1)
                        }
                        Icon(
                            imageVector = trendIcon,
                            contentDescription = "Trend",
                            tint = trendColor,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = analytics.riskTrend.name,
                            color = trendColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Stats Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatMiniCard(
                        label = "24h",
                        value = analytics.threatsLast24h.toString(),
                        color = Color(0xFF6366F1),
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniCard(
                        label = "7 Days",
                        value = analytics.threatsLast7d.toString(),
                        color = Color(0xFFF59E0B),
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniCard(
                        label = "Total",
                        value = analytics.totalThreats.toString(),
                        color = Color(0xFF10B981),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Graph
            item {
                AnimatedGraph(
                    dataPoints = trendDataPoints,
                    title = "Risk Score Timeline",
                    lineColor = Color(0xFF6366F1)
                )
            }

            // Category breakdown
            if (analytics.categoryBreakdown.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E30))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Analytics,
                                    "Categories",
                                    tint = Color(0xFF818CF8),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Threat Categories",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            analytics.categoryBreakdown.entries
                                .sortedByDescending { it.value }
                                .forEach { (category, count) ->
                                    CategoryRow(category, count, analytics.totalThreats)
                                    Spacer(Modifier.height(8.dp))
                                }
                        }
                    }
                }
            }

            // Recent threats
            item {
                Text(
                    text = "Recent Threats",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }

            if (threatHistory.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No threats detected yet",
                            color = Color.White.copy(alpha = 0.4f),
                            fontSize = 14.sp
                        )
                    }
                }
            } else {
                items(analyticsConsole.getRecentThreats(10)) { threat ->
                    ThreatCard(threat = threat)
                }
            }

            item { Spacer(Modifier.height(80.dp)) }
        }
    }
}

@Composable
private fun StatMiniCard(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E30))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                color = color,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun CategoryRow(category: String, count: Int, total: Int) {
    val fraction = if (total > 0) count.toFloat() / total else 0f
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(Color(0xFF6366F1))
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = category.replace("_", " "),
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "$count (${(fraction * 100).toInt()}%)",
            color = Color.White.copy(alpha = 0.5f),
            fontSize = 12.sp
        )
    }
}
