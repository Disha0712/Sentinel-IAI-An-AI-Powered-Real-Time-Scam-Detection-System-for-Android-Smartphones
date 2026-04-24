package com.example.minorproject.overlay

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.minorproject.intelligence.AIRiskIntelligenceSystem

/**
 * Zave+ Overlay System (ZOX)
 * 3-layer composable overlay with context blending:
 *   Layer 1: Floating Sentinel Orb (always visible when active)
 *   Layer 2: Risk Insight Card (shown when orb is tapped or risk is high)
 *   Layer 3: Quick actions (analyze in chat)
 */
@Composable
fun ZaveOverlayContent(
    riskAssessment: AIRiskIntelligenceSystem.RiskAssessment,
    onDismiss: () -> Unit,
    onAnalyze: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCard by remember { mutableStateOf(riskAssessment.score > 0.3f) }
    var showOrb by remember { mutableStateOf(true) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.Start
        ) {
            // Layer 1: Sentinel Orb — always visible
            AnimatedVisibility(
                visible = showOrb,
                enter = fadeIn(animationSpec = spring(stiffness = Spring.StiffnessLow)),
                exit = fadeOut()
            ) {
                SentinelOrb(
                    riskScore = riskAssessment.score,
                    onClick = { showCard = !showCard }
                )
            }
        }

        // Layer 2: Risk Insight Card — shown on tap or high risk
        AnimatedVisibility(
            visible = showCard && riskAssessment.score > 0.2f,
            enter = slideInVertically(
                initialOffsetY = { -it },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                )
            ) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 80.dp)
        ) {
            RiskInsightCard(
                riskAssessment = riskAssessment,
                onDismiss = {
                    showCard = false
                    onDismiss()
                },
                onAnalyze = onAnalyze
            )
        }
    }
}
