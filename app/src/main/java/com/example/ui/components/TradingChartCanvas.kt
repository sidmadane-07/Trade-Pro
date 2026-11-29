package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.engine.TechnicalIndicatorEngine
import com.example.domain.model.Candle
import com.example.domain.model.ChartDrawing
import com.example.domain.model.ChartType
import com.example.domain.model.DrawingToolType
import com.example.domain.model.IndicatorOutput
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TradeProThemeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun TradingChartCanvas(
    symbol: String,
    candles: List<Candle>,
    decimals: Int,
    chartType: ChartType,
    indicatorOutputs: List<IndicatorOutput>,
    drawings: List<ChartDrawing>,
    activeDrawingTool: DrawingToolType?,
    drawingColorHex: String,
    crosshairEnabled: Boolean,
    showVolume: Boolean,
    resetTrigger: Int,
    onCreateDrawing: (ChartDrawing) -> Unit,
    modifier: Modifier = Modifier,
    compactMode: Boolean = false
) {
    val ext = TradeProThemeTokens.colors
    val primaryColor = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val cardBg = ext.cardBackground

    val renderCandles = remember(candles, chartType) {
        if (chartType == ChartType.HEIKIN_ASHI) TechnicalIndicatorEngine.toHeikinAshi(candles) else candles
    }

    var visibleCount by remember(symbol, resetTrigger) { mutableFloatStateOf(if (compactMode) 45f else 68f) }
    var scrollOffset by remember(symbol, resetTrigger) { mutableFloatStateOf(0f) } // candles from right edge
    var verticalScale by remember(symbol, resetTrigger) { mutableFloatStateOf(1f) }
    var crosshairIndex by remember { mutableIntStateOf(-1) }
    var pendingAnchor by remember(activeDrawingTool, symbol) { mutableStateOf<Pair<Long, Double>?>(null) }

    LaunchedEffect(renderCandles.size, resetTrigger) {
        if (renderCandles.isNotEmpty() && scrollOffset > renderCandles.size) {
            scrollOffset = 0f
        }
    }

    val overlayIndicators = remember(indicatorOutputs) {
        indicatorOutputs.filter { it.config.type.isOverlay && it.config.visible }
    }
    val subPaneIndicators = remember(indicatorOutputs, compactMode) {
        if (compactMode) emptyList()
        else indicatorOutputs.filter { !it.config.type.isOverlay && it.config.visible }.take(2)
    }

    val total = renderCandles.size
    val clampedVisible = visibleCount.roundToInt().coerceIn(14, max(14, min(200, total.coerceAtLeast(14))))
    val maxStart = max(0, total - clampedVisible)
    val startIdx = (total - clampedVisible - scrollOffset.roundToInt()).coerceIn(0, maxStart)
    val endIdx = min(total, startIdx + clampedVisible)

    val visibleSlice = if (total > 0 && endIdx > startIdx) renderCandles.subList(startIdx, endIdx) else emptyList()

    // Compute visible Y range
    var rawMax = visibleSlice.maxOfOrNull { it.high } ?: 1.0
    var rawMin = visibleSlice.minOfOrNull { it.low } ?: 0.0
    overlayIndicators.forEach { ind ->
        ind.series.forEach { s ->
            for (i in startIdx until endIdx) {
                val v = s.values.getOrNull(i) ?: continue
                if (v > rawMax) rawMax = v
                if (v < rawMin) rawMin = v
            }
        }
    }
    val midPrice = (rawMax + rawMin) / 2.0
    val halfSpan = ((rawMax - rawMin) * 0.56).coerceAtLeast(midPrice * 0.002).coerceAtLeast(0.0001) / verticalScale.coerceIn(0.4f, 4f)
    val maxPrice = midPrice + halfSpan
    val minPrice = midPrice - halfSpan

    Column(modifier = modifier.fillMaxWidth()) {
        // Crosshair / Active Drawing Instruction HUD
        if (!compactMode) {
            val hudCandle = renderCandles.getOrNull(
                if (crosshairIndex in renderCandles.indices) crosshairIndex else renderCandles.lastIndex
            )
            if (hudCandle != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ext.secondaryBackground)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isUp = hudCandle.close >= hudCandle.open
                    val col = if (isUp) ext.bullish else ext.bearish
                    Text(
                        text = "O ${formatPrice(hudCandle.open, decimals)}  H ${formatPrice(hudCandle.high, decimals)}  L ${formatPrice(hudCandle.low, decimals)}  C ${formatPrice(hudCandle.close, decimals)}",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = col,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (activeDrawingTool != null) {
                            if (pendingAnchor == null) "Tap 1st point (${activeDrawingTool.shortLabel})"
                            else "Tap 2nd point (${activeDrawingTool.shortLabel})"
                        } else {
                            "Vol ${formatCompactVolume(hudCandle.volume)}"
                        },
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = if (activeDrawingTool != null) primaryColor else ext.textSecondary,
                        fontWeight = if (activeDrawingTool != null) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        // Main Interactive Price Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(cardBg)
        ) {
            if (renderCandles.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No candle data available",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.textSecondary
                    )
                }
            } else {
                val axisPaint = remember(ext.textSecondary) {
                    Paint().apply {
                        color = ext.textSecondary.toArgb()
                        textSize = if (compactMode) 24f else 28f
                        typeface = Typeface.MONOSPACE
                        isAntiAlias = true
                    }
                }
                val labelPaint = remember {
                    Paint().apply {
                        color = android.graphics.Color.WHITE
                        textSize = 26f
                        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                        isAntiAlias = true
                    }
                }
                val timeFmt = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(renderCandles.size, activeDrawingTool, crosshairEnabled) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                if (zoom != 1f) {
                                    visibleCount = (visibleCount / zoom).coerceIn(14f, max(14f, min(200f, renderCandles.size.toFloat())))
                                }
                                if (abs(pan.x) > 0.5f) {
                                    val chartW = (size.width - 140f).coerceAtLeast(100f)
                                    val pxPerBar = chartW / visibleCount.coerceAtLeast(1f)
                                    val deltaBars = pan.x / pxPerBar
                                    scrollOffset = (scrollOffset + deltaBars).coerceIn(0f, max(0f, renderCandles.size - visibleCount))
                                }
                                if (abs(pan.y) > 4f && zoom == 1f && activeDrawingTool == null) {
                                    // Subtle vertical price scale adjustment when dragging vertically
                                    verticalScale = (verticalScale * (1f - pan.y / 3000f)).coerceIn(0.5f, 3.0f)
                                }
                            }
                        }
                        .pointerInput(symbol, renderCandles, activeDrawingTool, startIdx, endIdx, minPrice, maxPrice, crosshairEnabled) {
                            detectTapGestures { offset ->
                                val rightAxisW = if (compactMode) 96f else 136f
                                val bottomAxisH = if (compactMode) 26f else 42f
                                val plotW = (size.width - rightAxisW).coerceAtLeast(1f)
                                val plotH = (size.height - bottomAxisH).coerceAtLeast(1f)
                                val count = (endIdx - startIdx).coerceAtLeast(1)
                                val relIdx = ((offset.x / plotW) * count).toInt().coerceIn(0, count - 1)
                                val candleIdx = (startIdx + relIdx).coerceIn(0, renderCandles.lastIndex)
                                val tappedTime = renderCandles[candleIdx].timestampMillis
                                val tappedPrice = maxPrice - ((offset.y / plotH).coerceIn(0f, 1f) * (maxPrice - minPrice))

                                if (activeDrawingTool != null) {
                                    if (!activeDrawingTool.requiresTwoPoints) {
                                        val label = if (activeDrawingTool == DrawingToolType.TEXT) "Note @ ${formatPrice(tappedPrice, decimals)}" else ""
                                        onCreateDrawing(
                                            ChartDrawing(
                                                id = "",
                                                symbol = symbol,
                                                toolType = activeDrawingTool,
                                                startTime = tappedTime,
                                                startPrice = tappedPrice,
                                                endTime = tappedTime,
                                                endPrice = tappedPrice,
                                                colorHex = drawingColorHex,
                                                label = label
                                            )
                                        )
                                        pendingAnchor = null
                                    } else {
                                        val first = pendingAnchor
                                        if (first == null) {
                                            pendingAnchor = tappedTime to tappedPrice
                                        } else {
                                            val isLong = activeDrawingTool == DrawingToolType.LONG_POSITION
                                            val isShort = activeDrawingTool == DrawingToolType.SHORT_POSITION
                                            val span = abs(tappedPrice - first.second).coerceAtLeast(first.second * 0.005)
                                            onCreateDrawing(
                                                ChartDrawing(
                                                    id = "",
                                                    symbol = symbol,
                                                    toolType = activeDrawingTool,
                                                    startTime = first.first,
                                                    startPrice = first.second,
                                                    endTime = tappedTime,
                                                    endPrice = tappedPrice,
                                                    colorHex = drawingColorHex,
                                                    stopLossPrice = if (isLong) first.second - span else if (isShort) first.second + span else null,
                                                    takeProfitPrice = if (isLong) first.second + span * 2.0 else if (isShort) first.second - span * 2.0 else null
                                                )
                                            )
                                            pendingAnchor = null
                                        }
                                    }
                                } else if (crosshairEnabled) {
                                    crosshairIndex = if (crosshairIndex == candleIdx) -1 else candleIdx
                                }
                            }
                        }
                ) {
                    val rightAxisW = if (compactMode) 96f else 136f
                    val bottomAxisH = if (compactMode) 26f else 42f
                    val plotW = (size.width - rightAxisW).coerceAtLeast(1f)
                    val plotH = (size.height - bottomAxisH).coerceAtLeast(1f)
                    val count = (endIdx - startIdx).coerceAtLeast(1)
                    val stepX = plotW / count.toFloat()

                    fun priceToY(p: Double): Float {
                        val norm = ((maxPrice - p) / (maxPrice - minPrice)).toFloat()
                        return norm * plotH
                    }

                    fun indexToX(absIdx: Int): Float = (absIdx - startIdx + 0.5f) * stepX

                    fun timeToX(ts: Long): Float {
                        if (renderCandles.size < 2) return plotW / 2f
                        var nearest = startIdx
                        var bestDiff = Long.MAX_VALUE
                        for (i in renderCandles.indices) {
                            val d = abs(renderCandles[i].timestampMillis - ts)
                            if (d < bestDiff) {
                                bestDiff = d
                                nearest = i
                            }
                        }
                        return indexToX(nearest)
                    }

                    // 1. Grid Lines & Price Axis Labels
                    val gridRows = if (compactMode) 4 else 6
                    for (r in 0..gridRows) {
                        val y = (r.toFloat() / gridRows) * plotH
                        drawLine(
                            color = ext.chartGrid,
                            start = Offset(0f, y),
                            end = Offset(plotW, y),
                            strokeWidth = 1f
                        )
                        val p = maxPrice - (r.toDouble() / gridRows) * (maxPrice - minPrice)
                        if (r in 1 until gridRows) {
                            drawContext.canvas.nativeCanvas.drawText(
                                formatPrice(p, decimals),
                                plotW + 8f,
                                y + 9f,
                                axisPaint
                            )
                        }
                    }

                    // Vertical Time Grid
                    val vCols = if (compactMode) 3 else 4
                    for (c in 1 until vCols) {
                        val x = (c.toFloat() / vCols) * plotW
                        drawLine(
                            color = ext.chartGrid,
                            start = Offset(x, 0f),
                            end = Offset(x, plotH),
                            strokeWidth = 1f
                        )
                        val idx = (startIdx + ((c.toFloat() / vCols) * count).toInt()).coerceIn(0, renderCandles.lastIndex)
                        if (!compactMode) {
                            val label = timeFmt.format(Date(renderCandles[idx].timestampMillis))
                            drawContext.canvas.nativeCanvas.drawText(label, (x - 65f).coerceAtLeast(4f), plotH + 30f, axisPaint)
                        }
                    }

                    // 2. Volume Histogram (bottom 18% of plot)
                    if (showVolume && !compactMode) {
                        val maxVol = visibleSlice.maxOfOrNull { it.volume }?.coerceAtLeast(1.0) ?: 1.0
                        val volMaxH = plotH * 0.18f
                        val barW = (stepX * 0.65f).coerceAtLeast(2f)
                        for (i in startIdx until endIdx) {
                            val c = renderCandles[i]
                            val h = ((c.volume / maxVol) * volMaxH).toFloat()
                            val x = indexToX(i)
                            val col = if (c.close >= c.open) ext.bullish.copy(alpha = 0.24f) else ext.bearish.copy(alpha = 0.24f)
                            drawRect(
                                color = col,
                                topLeft = Offset(x - barW / 2f, plotH - h),
                                size = Size(barW, h)
                            )
                        }
                    }

                    // 3. Overlay Band Fills (Bollinger, Keltner, Donchian, Ichimoku Cloud)
                    overlayIndicators.forEach { ind ->
                        val band = ind.bandFill
                        if (band != null) {
                            val fillPath = Path()
                            var started = false
                            val lowerPts = mutableListOf<Offset>()
                            for (i in startIdx until endIdx) {
                                val u = band.upper.getOrNull(i)
                                val l = band.lower.getOrNull(i)
                                if (u != null && l != null) {
                                    val x = indexToX(i)
                                    val uy = priceToY(u).coerceIn(0f, plotH)
                                    val ly = priceToY(l).coerceIn(0f, plotH)
                                    if (!started) {
                                        fillPath.moveTo(x, uy)
                                        started = true
                                    } else {
                                        fillPath.lineTo(x, uy)
                                    }
                                    lowerPts.add(Offset(x, ly))
                                }
                            }
                            if (started && lowerPts.isNotEmpty()) {
                                for (pt in lowerPts.asReversed()) fillPath.lineTo(pt.x, pt.y)
                                fillPath.close()
                                drawPath(fillPath, color = parseHexColor(band.fillColorHex, primaryColor.copy(alpha = 0.12f)))
                            }
                        }
                    }

                    // 4. Price Series (All 7 Chart Types)
                    when (chartType) {
                        ChartType.CANDLESTICK, ChartType.HEIKIN_ASHI, ChartType.HOLLOW_CANDLES -> {
                            val bodyW = (stepX * 0.66f).coerceIn(2f, 24f)
                            for (i in startIdx until endIdx) {
                                val c = renderCandles[i]
                                val x = indexToX(i)
                                val isUp = c.close >= c.open
                                val col = if (isUp) ext.bullish else ext.bearish
                                val yHigh = priceToY(c.high).coerceIn(0f, plotH)
                                val yLow = priceToY(c.low).coerceIn(0f, plotH)
                                val yOpen = priceToY(c.open).coerceIn(0f, plotH)
                                val yClose = priceToY(c.close).coerceIn(0f, plotH)
                                drawLine(col, Offset(x, yHigh), Offset(x, yLow), strokeWidth = max(1.2f, bodyW * 0.14f))
                                val top = min(yOpen, yClose)
                                val h = max(2f, abs(yClose - yOpen))
                                if (chartType == ChartType.HOLLOW_CANDLES && isUp) {
                                    drawRect(
                                        color = col,
                                        topLeft = Offset(x - bodyW / 2f, top),
                                        size = Size(bodyW, h),
                                        style = Stroke(width = 2f)
                                    )
                                } else {
                                    drawRect(
                                        color = col,
                                        topLeft = Offset(x - bodyW / 2f, top),
                                        size = Size(bodyW, h)
                                    )
                                }
                            }
                        }

                        ChartType.OHLC_BARS -> {
                            val tickW = (stepX * 0.4f).coerceIn(3f, 14f)
                            for (i in startIdx until endIdx) {
                                val c = renderCandles[i]
                                val x = indexToX(i)
                                val col = if (c.close >= c.open) ext.bullish else ext.bearish
                                val yH = priceToY(c.high).coerceIn(0f, plotH)
                                val yL = priceToY(c.low).coerceIn(0f, plotH)
                                val yO = priceToY(c.open).coerceIn(0f, plotH)
                                val yC = priceToY(c.close).coerceIn(0f, plotH)
                                drawLine(col, Offset(x, yH), Offset(x, yL), strokeWidth = 2.2f)
                                drawLine(col, Offset(x - tickW, yO), Offset(x, yO), strokeWidth = 2.2f)
                                drawLine(col, Offset(x, yC), Offset(x + tickW, yC), strokeWidth = 2.2f)
                            }
                        }

                        ChartType.LINE, ChartType.AREA -> {
                            val linePath = Path()
                            val areaPath = Path()
                            var firstX = 0f
                            var lastX = 0f
                            for (i in startIdx until endIdx) {
                                val x = indexToX(i)
                                val y = priceToY(renderCandles[i].close).coerceIn(0f, plotH)
                                if (i == startIdx) {
                                    firstX = x
                                    linePath.moveTo(x, y)
                                    areaPath.moveTo(x, plotH)
                                    areaPath.lineTo(x, y)
                                } else {
                                    linePath.lineTo(x, y)
                                    areaPath.lineTo(x, y)
                                }
                                lastX = x
                            }
                            if (chartType == ChartType.AREA) {
                                areaPath.lineTo(lastX, plotH)
                                areaPath.close()
                                drawPath(
                                    areaPath,
                                    brush = Brush.verticalGradient(
                                        listOf(primaryColor.copy(alpha = 0.35f), primaryColor.copy(alpha = 0.02f)),
                                        startY = 0f,
                                        endY = plotH
                                    )
                                )
                            }
                            drawPath(linePath, color = primaryColor, style = Stroke(width = 2.6f, cap = StrokeCap.Round))
                        }

                        ChartType.BASELINE -> {
                            val basePrice = visibleSlice.firstOrNull()?.close ?: midPrice
                            val baseY = priceToY(basePrice).coerceIn(0f, plotH)
                            drawLine(
                                color = ext.textSecondary.copy(alpha = 0.6f),
                                start = Offset(0f, baseY),
                                end = Offset(plotW, baseY),
                                strokeWidth = 1.5f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                            )
                            for (i in (startIdx + 1) until endIdx) {
                                val x1 = indexToX(i - 1)
                                val y1 = priceToY(renderCandles[i - 1].close).coerceIn(0f, plotH)
                                val x2 = indexToX(i)
                                val y2 = priceToY(renderCandles[i].close).coerceIn(0f, plotH)
                                val col = if (renderCandles[i].close >= basePrice) ext.bullish else ext.bearish
                                drawLine(col, Offset(x1, y1), Offset(x2, y2), strokeWidth = 2.6f)
                            }
                        }
                    }

                    // 5. Overlay Indicator Lines & PSAR Dots
                    overlayIndicators.forEach { ind ->
                        ind.series.forEach { series ->
                            val col = parseHexColor(series.colorHex, primaryColor)
                            if (series.isDots) {
                                for (i in startIdx until endIdx) {
                                    val v = series.values.getOrNull(i) ?: continue
                                    val y = priceToY(v)
                                    if (y in 0f..plotH) {
                                        drawCircle(col, radius = 3.2f, center = Offset(indexToX(i), y))
                                    }
                                }
                            } else {
                                val path = Path()
                                var moved = false
                                for (i in startIdx until endIdx) {
                                    val v = series.values.getOrNull(i)
                                    if (v != null) {
                                        val x = indexToX(i)
                                        val y = priceToY(v).coerceIn(0f, plotH)
                                        if (!moved) {
                                            path.moveTo(x, y)
                                            moved = true
                                        } else {
                                            path.lineTo(x, y)
                                        }
                                    } else {
                                        moved = false
                                    }
                                }
                                if (moved) {
                                    drawPath(path, color = col, style = Stroke(width = ind.config.strokeWidth * 1.15f))
                                }
                            }
                        }
                    }

                    // 6. All 17 Interactive Drawing Tools
                    drawings.filter { it.visible && it.symbol.equals(symbol, ignoreCase = true) }.forEach { d ->
                        drawChartAnnotation(
                            d = d,
                            plotW = plotW,
                            plotH = plotH,
                            decimals = decimals,
                            bullish = ext.bullish,
                            bearish = ext.bearish,
                            timeToX = ::timeToX,
                            priceToY = ::priceToY,
                            labelPaint = labelPaint
                        )
                    }

                    // Pending 1st anchor preview dot
                    pendingAnchor?.let { (ts, pr) ->
                        drawCircle(
                            color = parseHexColor(drawingColorHex, primaryColor),
                            radius = 7f,
                            center = Offset(timeToX(ts), priceToY(pr).coerceIn(0f, plotH))
                        )
                    }

                    // 7. Live Current Price Line + Pill
                    val lastClose = renderCandles.last().close
                    val lastY = priceToY(lastClose).coerceIn(8f, plotH - 8f)
                    val lastCol = if (renderCandles.last().close >= renderCandles.last().open) ext.bullish else ext.bearish
                    drawLine(
                        color = lastCol.copy(alpha = 0.85f),
                        start = Offset(0f, lastY),
                        end = Offset(plotW, lastY),
                        strokeWidth = 1.6f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))
                    )
                    drawRoundRect(
                        color = lastCol,
                        topLeft = Offset(plotW + 2f, lastY - 14f),
                        size = Size(rightAxisW - 4f, 28f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        formatPrice(lastClose, decimals),
                        plotW + 8f,
                        lastY + 8f,
                        labelPaint
                    )

                    // 8. Interactive Crosshair
                    if (crosshairEnabled && crosshairIndex in startIdx until endIdx) {
                        val c = renderCandles[crosshairIndex]
                        val cx = indexToX(crosshairIndex)
                        val cy = priceToY(c.close).coerceIn(0f, plotH)
                        val crossCol = onSurface.copy(alpha = 0.55f)
                        drawLine(crossCol, Offset(cx, 0f), Offset(cx, plotH), 1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                        drawLine(crossCol, Offset(0f, cy), Offset(plotW, cy), 1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                        drawCircle(primaryColor, radius = 5f, center = Offset(cx, cy))
                    }
                }
            }
        }

        // 9. Lower Oscillator Sub-Panes (RSI, MACD, Stochastic, ADX, CCI, ATR, OBV, MFI, etc.)
        subPaneIndicators.forEach { ind ->
            Spacer(Modifier.height(2.dp))
            OscillatorSubPane(
                output = ind,
                startIdx = startIdx,
                endIdx = endIdx,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
            )
        }
    }
}

private fun DrawScope.drawChartAnnotation(
    d: ChartDrawing,
    plotW: Float,
    plotH: Float,
    decimals: Int,
    bullish: Color,
    bearish: Color,
    timeToX: (Long) -> Float,
    priceToY: (Double) -> Float,
    labelPaint: Paint
) {
    val col = parseHexColor(d.colorHex)
    val sw = (d.strokeWidth * 1.4f).coerceIn(2f, 10f)
    val x1 = timeToX(d.startTime)
    val y1 = priceToY(d.startPrice)
    val x2 = timeToX(d.endTime)
    val y2 = priceToY(d.endPrice)

    when (d.toolType) {
        DrawingToolType.HORIZONTAL_LINE -> {
            drawLine(col, Offset(0f, y1), Offset(plotW, y1), strokeWidth = sw)
            drawContext.canvas.nativeCanvas.drawText(formatPrice(d.startPrice, decimals), 8f, y1 - 6f, labelPaint)
        }
        DrawingToolType.VERTICAL_LINE -> {
            drawLine(col, Offset(x1, 0f), Offset(x1, plotH), strokeWidth = sw)
        }
        DrawingToolType.TRENDLINE -> {
            drawLine(col, Offset(x1, y1), Offset(x2, y2), strokeWidth = sw)
            drawCircle(col, 5f, Offset(x1, y1))
            drawCircle(col, 5f, Offset(x2, y2))
        }
        DrawingToolType.RAY -> {
            val dx = x2 - x1
            val dy = y2 - y1
            val scale = if (abs(dx) > 1f) (plotW - x1) / dx else 1f
            drawLine(col, Offset(x1, y1), Offset(x1 + dx * max(1f, scale), y1 + dy * max(1f, scale)), strokeWidth = sw)
        }
        DrawingToolType.EXTENDED_LINE -> {
            val dx = x2 - x1
            val dy = y2 - y1
            if (abs(dx) > 1f) {
                val slope = dy / dx
                val leftY = y1 - slope * x1
                val rightY = y1 + slope * (plotW - x1)
                drawLine(col, Offset(0f, leftY), Offset(plotW, rightY), strokeWidth = sw)
            } else {
                drawLine(col, Offset(x1, 0f), Offset(x1, plotH), strokeWidth = sw)
            }
        }
        DrawingToolType.PARALLEL_CHANNEL -> {
            val offsetPx = 36f
            drawLine(col, Offset(x1, y1), Offset(x2, y2), strokeWidth = sw)
            drawLine(col, Offset(x1, y1 - offsetPx), Offset(x2, y2 - offsetPx), strokeWidth = sw)
            val fill = Path().apply {
                moveTo(x1, y1); lineTo(x2, y2); lineTo(x2, y2 - offsetPx); lineTo(x1, y1 - offsetPx); close()
            }
            drawPath(fill, color = col.copy(alpha = 0.14f))
        }
        DrawingToolType.FIB_RETRACEMENT, DrawingToolType.FIB_EXTENSION -> {
            val levels = if (d.toolType == DrawingToolType.FIB_RETRACEMENT)
                listOf(0.0, 0.236, 0.382, 0.5, 0.618, 0.786, 1.0)
            else
                listOf(0.0, 0.618, 1.0, 1.272, 1.618, 2.0)
            val leftX = min(x1, x2)
            val rightX = max(max(x1, x2), leftX + 140f).coerceAtMost(plotW)
            levels.forEach { lvl ->
                val price = d.startPrice + (d.endPrice - d.startPrice) * lvl
                val ly = priceToY(price)
                if (ly in 0f..plotH) {
                    drawLine(col.copy(alpha = 0.8f), Offset(leftX, ly), Offset(rightX, ly), strokeWidth = 1.6f)
                    drawContext.canvas.nativeCanvas.drawText(
                        "${"%.3f".format(lvl)} (${formatPrice(price, decimals)})",
                        leftX + 6f,
                        ly - 4f,
                        labelPaint
                    )
                }
            }
        }
        DrawingToolType.RECTANGLE, DrawingToolType.SR_ZONE -> {
            val left = min(x1, x2)
            val top = min(y1, y2)
            val w = max(24f, abs(x2 - x1))
            val h = max(14f, abs(y2 - y1))
            drawRect(col.copy(alpha = 0.18f), Offset(left, top), Size(w, h))
            drawRect(col, Offset(left, top), Size(w, h), style = Stroke(width = sw))
        }
        DrawingToolType.CIRCLE -> {
            val radius = hypot(x2 - x1, y2 - y1).coerceAtLeast(16f)
            drawCircle(col.copy(alpha = 0.14f), radius, Offset(x1, y1))
            drawCircle(col, radius, Offset(x1, y1), style = Stroke(width = sw))
        }
        DrawingToolType.TEXT -> {
            drawCircle(col, 4f, Offset(x1, y1))
            drawContext.canvas.nativeCanvas.drawText(d.label.ifBlank { "Note" }, x1 + 8f, y1 - 6f, labelPaint)
        }
        DrawingToolType.ARROW -> {
            drawLine(col, Offset(x1, y1), Offset(x2, y2), strokeWidth = sw)
            val angle = kotlin.math.atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
            val headLen = 18f
            val a1 = angle - 2.6
            val a2 = angle + 2.6
            drawLine(col, Offset(x2, y2), Offset(x2 + (kotlin.math.cos(a1) * headLen).toFloat(), y2 + (kotlin.math.sin(a1) * headLen).toFloat()), sw)
            drawLine(col, Offset(x2, y2), Offset(x2 + (kotlin.math.cos(a2) * headLen).toFloat(), y2 + (kotlin.math.sin(a2) * headLen).toFloat()), sw)
        }
        DrawingToolType.LONG_POSITION, DrawingToolType.SHORT_POSITION -> {
            val left = min(x1, x2)
            val w = max(90f, abs(x2 - x1))
            val entryY = y1
            val slY = priceToY(d.stopLossPrice ?: d.endPrice)
            val tpY = priceToY(d.takeProfitPrice ?: (2 * d.startPrice - d.endPrice))
            drawRect(bullish.copy(alpha = 0.22f), Offset(left, min(entryY, tpY)), Size(w, abs(tpY - entryY).coerceAtLeast(10f)))
            drawRect(bearish.copy(alpha = 0.22f), Offset(left, min(entryY, slY)), Size(w, abs(slY - entryY).coerceAtLeast(10f)))
            drawLine(Color.White, Offset(left, entryY), Offset(left + w, entryY), 2f)
            drawContext.canvas.nativeCanvas.drawText(
                if (d.toolType == DrawingToolType.LONG_POSITION) "LONG R:R 2.0" else "SHORT R:R 2.0",
                left + 6f,
                entryY - 6f,
                labelPaint
            )
        }
        DrawingToolType.PRICE_RANGE, DrawingToolType.DATE_RANGE -> {
            val left = min(x1, x2)
            val top = min(y1, y2)
            val w = max(24f, abs(x2 - x1))
            val h = max(20f, abs(y2 - y1))
            drawRect(col.copy(alpha = 0.16f), Offset(left, top), Size(w, h))
            drawRect(col, Offset(left, top), Size(w, h), style = Stroke(width = 1.6f))
            val delta = d.endPrice - d.startPrice
            val pct = if (d.startPrice > 0) (delta / d.startPrice) * 100.0 else 0.0
            val text = if (d.toolType == DrawingToolType.PRICE_RANGE) {
                "${if (delta >= 0) "+" else ""}${formatPrice(delta, decimals)} (${formatSignedPercent(pct)})"
            } else {
                val hrs = abs(d.endTime - d.startTime) / 3_600_000L
                "${hrs}h span"
            }
            drawContext.canvas.nativeCanvas.drawText(text, left + 6f, top + 24f, labelPaint)
        }
    }
}

@Composable
private fun OscillatorSubPane(
    output: IndicatorOutput,
    startIdx: Int,
    endIdx: Int,
    modifier: Modifier = Modifier
) {
    val ext = TradeProThemeTokens.colors
    val primary = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .background(ext.cardBackground)
            .clip(RoundedCornerShape(4.dp))
    ) {
        val lastVal = output.series.firstOrNull()?.values?.getOrNull((endIdx - 1).coerceAtLeast(0))
        Text(
            text = "${output.config.type.shortName}(${output.config.period}): ${lastVal?.let { String.format(Locale.US, "%.2f", it) } ?: "—"}",
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            color = parseHexColor(output.config.colorHex, primary),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 8.dp, vertical = 2.dp)
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val plotW = (size.width - 136f).coerceAtLeast(1f)
            val plotH = size.height
            val count = (endIdx - startIdx).coerceAtLeast(1)
            val stepX = plotW / count.toFloat()

            var maxV = Double.NEGATIVE_INFINITY
            var minV = Double.POSITIVE_INFINITY
            output.referenceLevels.forEach {
                if (it > maxV) maxV = it
                if (it < minV) minV = it
            }
            output.series.forEach { s ->
                for (i in startIdx until endIdx) {
                    val v = s.values.getOrNull(i) ?: continue
                    if (v > maxV) maxV = v
                    if (v < minV) minV = v
                }
            }
            if (maxV == Double.NEGATIVE_INFINITY || minV == Double.POSITIVE_INFINITY) return@Canvas
            val pad = ((maxV - minV) * 0.15).coerceAtLeast(0.01)
            val hi = maxV + pad
            val lo = minV - pad

            fun valToY(v: Double): Float = (((hi - v) / (hi - lo)).toFloat() * plotH).coerceIn(2f, plotH - 2f)

            output.referenceLevels.forEach { ref ->
                val y = valToY(ref)
                drawLine(
                    color = ext.chartGrid,
                    start = Offset(0f, y),
                    end = Offset(plotW, y),
                    strokeWidth = 1f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
            }

            output.series.forEach { s ->
                val col = parseHexColor(s.colorHex, primary)
                if (s.isHistogram) {
                    val zeroY = valToY(0.0)
                    val bw = (stepX * 0.6f).coerceAtLeast(2f)
                    for (i in startIdx until endIdx) {
                        val v = s.values.getOrNull(i) ?: continue
                        val x = (i - startIdx + 0.5f) * stepX
                        val y = valToY(v)
                        val barCol = if (v >= 0) ext.bullish.copy(alpha = 0.65f) else ext.bearish.copy(alpha = 0.65f)
                        drawRect(barCol, Offset(x - bw / 2f, min(zeroY, y)), Size(bw, abs(y - zeroY).coerceAtLeast(1f)))
                    }
                } else {
                    val path = Path()
                    var moved = false
                    for (i in startIdx until endIdx) {
                        val v = s.values.getOrNull(i)
                        if (v != null) {
                            val x = (i - startIdx + 0.5f) * stepX
                            val y = valToY(v)
                            if (!moved) {
                                path.moveTo(x, y); moved = true
                            } else {
                                path.lineTo(x, y)
                            }
                        } else {
                            moved = false
                        }
                    }
                    if (moved) drawPath(path, color = col, style = Stroke(width = 2f))
                }
            }
        }
    }
}
