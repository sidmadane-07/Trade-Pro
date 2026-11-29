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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.IndicatorSignalRow
import com.example.domain.model.TechnicalAnalysisSummary
import com.example.domain.model.TechnicalSignal
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TradeProThemeTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun TechnicalGaugePanel(
    summary: TechnicalAnalysisSummary,
    modifier: Modifier = Modifier
) {
    val ext = TradeProThemeTokens.colors
    val signalColor = signalColor(summary.overallSignal)

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ext.cardBackground,
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, ext.border)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Technical Summary (${summary.timeframe.label})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = summary.overallSignal.label.uppercase(),
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = signalColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(signalColor.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            Spacer(Modifier.height(14.dp))

            // Semicircular Speedometer Gauge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                val needleRatio = when (summary.overallSignal) {
                    TechnicalSignal.STRONG_SELL -> 0.10f
                    TechnicalSignal.SELL -> 0.30f
                    TechnicalSignal.NEUTRAL -> 0.50f
                    TechnicalSignal.BUY -> 0.70f
                    TechnicalSignal.STRONG_BUY -> 0.90f
                }
                val bullish = ext.bullish
                val bearish = ext.bearish
                val primary = MaterialTheme.colorScheme.primary
                val neutralCol = ext.textSecondary

                Canvas(modifier = Modifier.size(width = 220.dp, height = 116.dp)) {
                    val strokeW = 14.dp.toPx()
                    val arcSize = Size(size.width - strokeW * 2, (size.width - strokeW * 2))
                    val topLeft = Offset(strokeW, strokeW)
                    val segments = listOf(
                        bearish to 34f,
                        bearish.copy(alpha = 0.6f) to 34f,
                        neutralCol.copy(alpha = 0.5f) to 36f,
                        primary to 34f,
                        bullish to 34f
                    )
                    var startAngle = 180f
                    for ((col, sweep) in segments) {
                        drawArc(
                            color = col,
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                        )
                        startAngle += sweep + 2f
                    }

                    // Needle
                    val center = Offset(size.width / 2f, size.height - 10.dp.toPx())
                    val angleRad = (180.0 + needleRatio * 180.0) * PI / 180.0
                    val needleLen = size.width * 0.36f
                    val tip = Offset(
                        center.x + (cos(angleRad) * needleLen).toFloat(),
                        center.y + (sin(angleRad) * needleLen).toFloat()
                    )
                    drawLine(
                        color = signalColor,
                        start = center,
                        end = tip,
                        strokeWidth = 3.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(color = signalColor, radius = 6.dp.toPx(), center = center)
                }

                Text(
                    text = summary.overallSignal.label,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = signalColor,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                SignalCountPill("Sell", summary.sellCount, ext.bearish)
                SignalCountPill("Neutral", summary.neutralCount, ext.textSecondary)
                SignalCountPill("Buy", summary.buyCount, ext.bullish)
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = ext.border)
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SubSummaryColumn("Moving Averages", summary.movingAverageSignal, summary.maBuyCount, summary.maSellCount)
                SubSummaryColumn("Oscillators", summary.oscillatorSignal, summary.oscBuyCount, summary.oscSellCount)
            }

            if (summary.oscillatorRows.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "OSCILLATORS",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textSecondary,
                    letterSpacing = 1.sp
                )
                Spacer(Modifier.height(6.dp))
                summary.oscillatorRows.forEach { row ->
                    IndicatorSignalRowView(row)
                }
            }

            if (summary.movingAverageRows.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "MOVING AVERAGES",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textSecondary,
                    letterSpacing = 1.sp
                )
                Spacer(Modifier.height(6.dp))
                summary.movingAverageRows.forEach { row ->
                    IndicatorSignalRowView(row)
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = "Automated technical indicator summary calculated from loaded candles — informational only, not financial advice.",
                style = MaterialTheme.typography.bodySmall,
                color = ext.textSecondary
            )
        }
    }
}

@Composable
private fun SignalCountPill(label: String, count: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count.toString(),
            fontFamily = MonoFontFamily,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TradeProThemeTokens.colors.textSecondary
        )
    }
}

@Composable
private fun SubSummaryColumn(title: String, signal: TechnicalSignal, buys: Int, sells: Int) {
    val col = signalColor(signal)
    Column {
        Text(text = title, style = MaterialTheme.typography.labelMedium, color = TradeProThemeTokens.colors.textSecondary)
        Text(text = signal.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = col)
        Text(
            text = "Buy $buys · Sell $sells",
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            color = TradeProThemeTokens.colors.textSecondary
        )
    }
}

@Composable
private fun IndicatorSignalRowView(row: IndicatorSignalRow) {
    val col = signalColor(row.signal)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = row.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(text = row.conditionNote, style = MaterialTheme.typography.bodySmall, color = TradeProThemeTokens.colors.textSecondary)
        }
        Text(
            text = row.valueText,
            fontFamily = MonoFontFamily,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp)
        )
        Text(
            text = row.signal.label,
            fontFamily = MonoFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = col
        )
    }
}

@Composable
fun signalColor(signal: TechnicalSignal): Color {
    val ext = TradeProThemeTokens.colors
    return when (signal) {
        TechnicalSignal.STRONG_BUY, TechnicalSignal.BUY -> ext.bullish
        TechnicalSignal.STRONG_SELL, TechnicalSignal.SELL -> ext.bearish
        TechnicalSignal.NEUTRAL -> ext.textSecondary
    }
}
