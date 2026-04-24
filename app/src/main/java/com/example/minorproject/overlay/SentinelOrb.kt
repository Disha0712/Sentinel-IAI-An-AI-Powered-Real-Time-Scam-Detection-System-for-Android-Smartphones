package com.example.minorproject.overlay

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

/**
 * Sentinel Orb
 * Floating animated indicator that reflects the current risk level.
 * Pulses and changes color from green (safe) → yellow (caution) → red (danger).
 */
@Composable
fun SentinelOrb(
    riskScore: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb_pulse")

    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (riskScore > 0.6f) 1.15f else 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (riskScore > 0.6f) 800 else 2000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow"
    )

    // Choose color based on risk level
    val orbColor = getOrbColor(riskScore)
    val glowColor = orbColor.copy(alpha = glowAlpha)

    Box(
        modifier = modifier
            .offset(x = 8.dp, y = 100.dp)
            .size(56.dp)
            .scale(pulseScale)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        // Outer glow
        Canvas(modifier = Modifier.size(56.dp)) {
            drawGlow(glowColor, orbColor)
        }

        // Inner orb
        Box(
            modifier = Modifier
                .size(40.dp)
                .shadow(8.dp, CircleShape)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            orbColor.copy(alpha = 0.9f),
                            orbColor
                        )
                    )
                )
        )
    }
}

private fun DrawScope.drawGlow(glowColor: Color, baseColor: Color) {
    drawCircle(
        color = glowColor,
        radius = size.minDimension / 2,
        center = Offset(size.width / 2f, size.height / 2f)
    )
    drawCircle(
        color = baseColor.copy(alpha = 0.15f),
        radius = size.minDimension / 2 * 0.85f,
        center = Offset(size.width / 2f, size.height / 2f)
    )
}

fun getOrbColor(riskScore: Float): Color {
    return when {
        riskScore >= 0.7f -> Color(0xFFEF4444) // Red — danger
        riskScore >= 0.4f -> Color(0xFFF59E0B) // Yellow — caution
        else -> Color(0xFF10B981) // Green — safe
    }
}
