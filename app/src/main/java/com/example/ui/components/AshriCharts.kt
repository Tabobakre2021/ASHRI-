package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AshriBurgundy
import com.example.ui.theme.AshriChampagneGold
import com.example.ui.theme.AshriDustyRose
import com.example.ui.theme.LocalAshriGlass
import com.example.ui.theme.StatusEmerald

data class ChartBarPoint(
    val label: String,
    val sales: Double,
    val profit: Double
)

data class CategorySlice(
    val name: String,
    val amount: Double,
    val color: Color
)

@Composable
fun SalesProfitTrendChart(
    points: List<ChartBarPoint>,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalAshriGlass.current
    if (points.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(180.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("-", color = palette.textSecondary)
        }
        return
    }

    val maxVal = points.maxOfOrNull { maxOf(it.sales, it.profit, 1.0) } ?: 1.0
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
        ) {
            val w = size.width
            val h = size.height
            val bottomPad = 16f
            val topPad = 12f
            val chartH = (h - bottomPad - topPad).coerceAtLeast(10f)
            val step = w / points.size.coerceAtLeast(1)
            val barW = (step * 0.44f).coerceIn(10f, 36f)

            // Grid lines
            for (i in 0..3) {
                val y = topPad + (chartH * i / 3f)
                drawLine(
                    color = palette.glassBorderSubtle.copy(alpha = 0.45f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.5f
                )
            }

            // Bars for Sales
            val profitPath = Path()
            points.forEachIndexed { index, pt ->
                val cx = step * index + step / 2f
                val barH = ((pt.sales / maxVal) * chartH).toFloat().coerceAtLeast(4f)
                val topY = topPad + chartH - barH

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(AshriBurgundy, AshriDustyRose)
                    ),
                    topLeft = Offset(cx - barW / 2f, topY),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(10f, 10f)
                )

                val profitY = topPad + chartH - ((pt.profit.coerceAtLeast(0.0) / maxVal) * chartH).toFloat()
                if (index == 0) profitPath.moveTo(cx, profitY) else profitPath.lineTo(cx, profitY)
            }

            // Profit trend line
            drawPath(
                path = profitPath,
                color = AshriChampagneGold,
                style = Stroke(width = 5f, cap = StrokeCap.Round)
            )
            points.forEachIndexed { index, pt ->
                val cx = step * index + step / 2f
                val profitY = topPad + chartH - ((pt.profit.coerceAtLeast(0.0) / maxVal) * chartH).toFloat()
                drawCircle(color = palette.backgroundBase, radius = 8f, center = Offset(cx, profitY))
                drawCircle(color = AshriChampagneGold, radius = 5f, center = Offset(cx, profitY))
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            points.forEach { pt ->
                Text(
                    text = pt.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            LegendDot(color = AshriBurgundy, label = currencyCode)
            LegendDot(color = AshriChampagneGold, label = "Profit")
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    val palette = LocalAshriGlass.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
    }
}

@Composable
fun CategorySalesBreakdown(
    slices: List<CategorySlice>,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalAshriGlass.current
    val total = slices.sumOf { it.amount }.coerceAtLeast(1.0)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        slices.take(6).forEach { slice ->
            val pct = (slice.amount / total).toFloat().coerceIn(0f, 1f)
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = slice.name,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${(pct * 100).toInt()}% • ${"%.0f".format(slice.amount)} $currencyCode",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                }
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(palette.glassBorderSubtle.copy(alpha = 0.35f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(pct)
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(slice.color)
                    )
                }
            }
        }
    }
}
