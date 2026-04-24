package com.example.minorproject.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Animated Graph — Simple line graph for risk trend visualization.
 * Supports smooth entry animation and gradient fill.
 */
@Composable
fun AnimatedGraph(
    dataPoints: List<Float>,
    title: String = "Risk Trend",
    modifier: Modifier = Modifier,
    lineColor: Color = Color(0xFF6366F1),
    maxValue: Float = 1f
) {
    var animProgress by remember { mutableFloatStateOf(0f) }
    val animatedProgress by animateFloatAsState(
        targetValue = animProgress,
        animationSpec = tween(durationMillis = 1500, easing = LinearEasing),
        label = "graph_anim"
    )

    LaunchedEffect(dataPoints) {
        animProgress = 0f
        animProgress = 1f
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF1E1E30)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f)
                )
                if (dataPoints.isNotEmpty()) {
                    val latest = dataPoints.last()
                    Text(
                        text = "${(latest * 100).toInt()}%",
                        color = when {
                            latest >= 0.7f -> Color(0xFFEF4444)
                            latest >= 0.4f -> Color(0xFFF59E0B)
                            else -> Color(0xFF10B981)
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (dataPoints.size >= 2) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp)
                ) {
                    val width = size.width
                    val height = size.height
                    val stepX = width / (dataPoints.size - 1).coerceAtLeast(1)
                    val visiblePoints = (dataPoints.size * animatedProgress).toInt().coerceAtLeast(2)

                    // Draw grid lines
                    for (i in 0..4) {
                        val y = height * (1 - i / 4f)
                        drawLine(
                            color = Color.White.copy(alpha = 0.05f),
                            start = Offset(0f, y),
                            end = Offset(width, y),
                            strokeWidth = 1f
                        )
                    }

                    // Draw line path
                    val path = Path()
                    val points = dataPoints.take(visiblePoints)

                    points.forEachIndexed { idx, value ->
                        val x = idx * stepX
                        val y = height * (1f - (value / maxValue).coerceIn(0f, 1f))
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }

                    drawPath(
                        path = path,
                        color = lineColor,
                        style = Stroke(width = 2.5f)
                    )

                    // Draw dots at data points
                    points.forEachIndexed { idx, value ->
                        val x = idx * stepX
                        val y = height * (1f - (value / maxValue).coerceIn(0f, 1f))
                        drawCircle(
                            color = lineColor,
                            radius = 3f,
                            center = Offset(x, y)
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Not enough data yet",
                        color = Color.White.copy(alpha = 0.3f),
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // X-axis labels
            if (dataPoints.size >= 2) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Oldest",
                        color = Color.White.copy(alpha = 0.3f),
                        fontSize = 10.sp
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "Latest",
                        color = Color.White.copy(alpha = 0.3f),
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}
