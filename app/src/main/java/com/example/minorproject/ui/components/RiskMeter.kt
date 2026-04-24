package com.example.minorproject.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Risk Meter — Animated circular gauge for displaying risk score.
 * Color transitions from green (safe) to red (danger).
 */
@Composable
fun RiskMeter(
    score: Float,  // 0f to 1f
    size: Dp = 120.dp,
    strokeWidth: Dp = 10.dp,
    modifier: Modifier = Modifier,
    label: String = "Risk Score"
) {
    var animTarget by remember { mutableFloatStateOf(0f) }
    val animatedScore by animateFloatAsState(
        targetValue = animTarget,
        animationSpec = tween(durationMillis = 1200, easing = LinearEasing),
        label = "risk_meter_anim"
    )

    LaunchedEffect(score) {
        animTarget = score.coerceIn(0f, 1f)
    }

    val meterColor = when {
        animatedScore >= 0.7f -> Color(0xFFEF4444)
        animatedScore >= 0.4f -> Color(0xFFF59E0B)
        else -> Color(0xFF10B981)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(size),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(size)) {
                val sweepAngle = 270f
                val startAngle = 135f
                val stroke = Stroke(
                    width = strokeWidth.toPx(),
                    cap = StrokeCap.Round
                )

                // Background arc
                drawArc(
                    color = Color.White.copy(alpha = 0.1f),
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    style = stroke,
                    topLeft = Offset(strokeWidth.toPx() / 2, strokeWidth.toPx() / 2),
                    size = Size(
                        this.size.width - strokeWidth.toPx(),
                        this.size.height - strokeWidth.toPx()
                    )
                )

                // Value arc
                drawArc(
                    color = meterColor,
                    startAngle = startAngle,
                    sweepAngle = sweepAngle * animatedScore,
                    useCenter = false,
                    style = stroke,
                    topLeft = Offset(strokeWidth.toPx() / 2, strokeWidth.toPx() / 2),
                    size = Size(
                        this.size.width - strokeWidth.toPx(),
                        this.size.height - strokeWidth.toPx()
                    )
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${(animatedScore * 100).toInt()}%",
                    color = meterColor,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = when {
                        animatedScore >= 0.7f -> "HIGH RISK"
                        animatedScore >= 0.4f -> "CAUTION"
                        else -> "SAFE"
                    },
                    color = meterColor.copy(alpha = 0.8f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 12.sp
        )
    }
}
