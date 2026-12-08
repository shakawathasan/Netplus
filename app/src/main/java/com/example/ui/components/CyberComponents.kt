package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.TrafficSampleEntity
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CyberBorder
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.HighRiskOrange
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val dateTimeFmt = SimpleDateFormat("MMM dd, HH:mm", Locale.US)

    fun formatBytesPerSec(bytes: Long): String {
        return when {
            bytes >= 1_048_576L -> String.format(Locale.US, "%.2f MB/s", bytes / 1_048_576.0)
            bytes >= 1024L -> String.format(Locale.US, "%.1f KB/s", bytes / 1024.0)
            else -> "$bytes B/s"
        }
    }

    fun formatTime(ts: Long): String = timeFmt.format(Date(ts))
    fun formatDateTime(ts: Long): String = dateTimeFmt.format(Date(ts))
}

@Composable
fun CyberCard(
    modifier: Modifier = Modifier,
    accentColor: Color = CyberBorder,
    containerColor: Color = CharcoalCard,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, accentColor.copy(alpha = if (accentColor == CyberBorder) 0.9f else 0.45f))
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

fun riskColorFor(level: String): Color = when (level.uppercase()) {
    "CRITICAL" -> CrimsonAlert
    "HIGH" -> HighRiskOrange
    "MEDIUM" -> AmberWarning
    "LOW" -> NeonGreen
    else -> ElectricBlue
}

@Composable
fun RiskBadge(level: String, modifier: Modifier = Modifier) {
    val color = riskColorFor(level)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = level.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun StatusPill(
    label: String,
    active: Boolean,
    activeColor: Color = NeonGreen,
    inactiveColor: Color = TextMuted,
    modifier: Modifier = Modifier
) {
    val color = if (active) activeColor else inactiveColor
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun LiveThroughputChart(
    samples: List<TrafficSampleEntity>,
    modifier: Modifier = Modifier
) {
    val ordered = samples.reversed()
    val maxBytes = ordered.maxOfOrNull { maxOf(it.rxBytesPerSec, it.txBytesPerSec) }
        ?.coerceAtLeast(1024L) ?: 1024L

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(NeonGreen))
                Spacer(Modifier.width(6.dp))
                Text("DL (RX)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Spacer(Modifier.width(12.dp))
                Box(Modifier.size(8.dp).clip(CircleShape).background(ElectricBlue))
                Spacer(Modifier.width(6.dp))
                Text("UL (TX)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
            Text(
                text = "Peak ${Formatters.formatBytesPerSec(maxBytes)}",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0A0E15))
                .border(1.dp, CyberBorder.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                .padding(8.dp)
        ) {
            if (ordered.size < 2) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Collecting live TrafficStats telemetry...",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            } else {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    // Grid lines
                    for (i in 1..3) {
                        val y = h * i / 4f
                        drawLine(
                            color = CyberBorder.copy(alpha = 0.35f),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1f
                        )
                    }

                    val stepX = w / (ordered.size - 1).coerceAtLeast(1)
                    val rxPath = Path()
                    val rxFill = Path()
                    val txPath = Path()

                    ordered.forEachIndexed { idx, s ->
                        val x = idx * stepX
                        val rxY = h - (s.rxBytesPerSec.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f) * (h - 8f) - 4f
                        val txY = h - (s.txBytesPerSec.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f) * (h - 8f) - 4f
                        if (idx == 0) {
                            rxPath.moveTo(x, rxY)
                            rxFill.moveTo(x, h)
                            rxFill.lineTo(x, rxY)
                            txPath.moveTo(x, txY)
                        } else {
                            rxPath.lineTo(x, rxY)
                            rxFill.lineTo(x, rxY)
                            txPath.lineTo(x, txY)
                        }
                        if (idx == ordered.lastIndex) {
                            rxFill.lineTo(x, h)
                            rxFill.close()
                        }
                    }

                    drawPath(
                        path = rxFill,
                        brush = Brush.verticalGradient(
                            listOf(NeonGreen.copy(alpha = 0.25f), Color.Transparent)
                        )
                    )
                    drawPath(
                        path = rxPath,
                        color = NeonGreen,
                        style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                    )
                    drawPath(
                        path = txPath,
                        color = ElectricBlue,
                        style = Stroke(width = 2.8f, cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}

@Composable
fun LatencySparkline(
    samples: List<TrafficSampleEntity>,
    modifier: Modifier = Modifier
) {
    val ordered = samples.reversed()
    val maxLat = ordered.maxOfOrNull { it.gatewayLatencyMs }?.coerceAtLeast(25L) ?: 50L

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(90.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A0E15))
            .border(1.dp, CyberBorder.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .padding(8.dp)
    ) {
        if (ordered.size < 2) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Measuring gateway RTT...", style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val stepX = w / (ordered.size - 1).coerceAtLeast(1)
                val path = Path()
                ordered.forEachIndexed { idx, s ->
                    val x = idx * stepX
                    val y = h - (s.gatewayLatencyMs.toFloat() / maxLat.toFloat()).coerceIn(0f, 1f) * (h - 8f) - 4f
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = AmberWarning,
                    style = Stroke(width = 3f, cap = StrokeCap.Round)
                )
            }
        }
    }
}
