package com.example.domain.engine

import com.example.domain.model.Candle
import com.example.domain.model.IndicatorBandFill
import com.example.domain.model.IndicatorConfig
import com.example.domain.model.IndicatorOutput
import com.example.domain.model.IndicatorSeries
import com.example.domain.model.IndicatorSignalRow
import com.example.domain.model.IndicatorType
import com.example.domain.model.TechnicalAnalysisSummary
import com.example.domain.model.TechnicalSignal
import com.example.domain.model.Timeframe
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object TechnicalIndicatorEngine {

    fun toHeikinAshi(candles: List<Candle>): List<Candle> {
        if (candles.isEmpty()) return emptyList()
        val result = ArrayList<Candle>(candles.size)
        for (i in candles.indices) {
            val c = candles[i]
            val haClose = (c.open + c.high + c.low + c.close) / 4.0
            val haOpen = if (i == 0) (c.open + c.close) / 2.0 else (result[i - 1].open + result[i - 1].close) / 2.0
            val haHigh = max(c.high, max(haOpen, haClose))
            val haLow = min(c.low, min(haOpen, haClose))
            result.add(c.copy(open = haOpen, high = haHigh, low = haLow, close = haClose))
        }
        return result
    }

    fun calculate(candles: List<Candle>, config: IndicatorConfig): IndicatorOutput {
        if (candles.isEmpty()) return IndicatorOutput(config, emptyList())
        val closes = candles.map { it.close }
        val p = config.period.coerceIn(2, 200)

        return when (config.type) {
            IndicatorType.SMA -> IndicatorOutput(
                config,
                listOf(IndicatorSeries("SMA($p)", config.colorHex, sma(closes, p)))
            )

            IndicatorType.EMA -> IndicatorOutput(
                config,
                listOf(IndicatorSeries("EMA($p)", config.colorHex, ema(closes, p)))
            )

            IndicatorType.WMA -> IndicatorOutput(
                config,
                listOf(IndicatorSeries("WMA($p)", config.colorHex, wma(closes, p)))
            )

            IndicatorType.VWAP -> IndicatorOutput(
                config,
                listOf(IndicatorSeries("VWAP", config.colorHex, vwap(candles)))
            )

            IndicatorType.SUPERTREND -> {
                val (line, _) = supertrend(candles, p, config.secondaryPeriod.coerceIn(1, 10).toDouble())
                IndicatorOutput(config, listOf(IndicatorSeries("Supertrend($p)", config.colorHex, line)))
            }

            IndicatorType.ICHIMOKU -> {
                val tenkan = midpoint(candles, 9)
                val kijun = midpoint(candles, 26)
                val spanA = tenkan.indices.map { i ->
                    val t = tenkan[i]; val k = kijun[i]
                    if (t != null && k != null) (t + k) / 2.0 else null
                }
                val spanB = midpoint(candles, 52)
                IndicatorOutput(
                    config = config,
                    series = listOf(
                        IndicatorSeries("Tenkan(9)", "#38BDF8", tenkan),
                        IndicatorSeries("Kijun(26)", "#F23645", kijun),
                        IndicatorSeries("Span A", "#00C087", spanA),
                        IndicatorSeries("Span B", "#F59E0B", spanB)
                    ),
                    bandFill = IndicatorBandFill(spanA, spanB, "#2200C087")
                )
            }

            IndicatorType.PARABOLIC_SAR -> IndicatorOutput(
                config,
                listOf(IndicatorSeries("PSAR", config.colorHex, parabolicSar(candles), isDots = true))
            )

            IndicatorType.ADX -> {
                val (adxVals, plusDi, minusDi) = adx(candles, p)
                IndicatorOutput(
                    config = config,
                    series = listOf(
                        IndicatorSeries("ADX($p)", config.colorHex, adxVals),
                        IndicatorSeries("+DI", "#00C087", plusDi),
                        IndicatorSeries("-DI", "#F23645", minusDi)
                    ),
                    referenceLevels = listOf(20.0, 25.0)
                )
            }

            IndicatorType.ALLIGATOR -> {
                val medians = candles.map { (it.high + it.low) / 2.0 }
                IndicatorOutput(
                    config = config,
                    series = listOf(
                        IndicatorSeries("Jaw(13)", "#2962FF", shiftRight(sma(medians, 13), 8)),
                        IndicatorSeries("Teeth(8)", "#F23645", shiftRight(sma(medians, 8), 5)),
                        IndicatorSeries("Lips(5)", "#00C087", shiftRight(sma(medians, 5), 3))
                    )
                )
            }

            IndicatorType.MA_RIBBON -> {
                val periods = listOf(10, 20, 30, 40, 50)
                val colors = listOf("#38BDF8", "#60A5FA", "#818CF8", "#A855F7", "#EC4899")
                IndicatorOutput(
                    config = config,
                    series = periods.mapIndexed { idx, len ->
                        IndicatorSeries("EMA($len)", colors[idx], ema(closes, len))
                    }
                )
            }

            IndicatorType.RSI -> IndicatorOutput(
                config = config,
                series = listOf(IndicatorSeries("RSI($p)", config.colorHex, rsi(closes, p))),
                referenceLevels = listOf(30.0, 50.0, 70.0)
            )

            IndicatorType.MACD -> {
                val fast = config.period.coerceIn(2, 100)
                val slow = config.secondaryPeriod.coerceIn(fast + 1, 200)
                val sig = config.tertiaryPeriod.coerceIn(2, 50)
                val (macdLine, signalLine, hist) = macd(closes, fast, slow, sig)
                IndicatorOutput(
                    config = config,
                    series = listOf(
                        IndicatorSeries("Hist", "#00C087", hist, isHistogram = true),
                        IndicatorSeries("MACD", config.colorHex, macdLine),
                        IndicatorSeries("Signal", "#F59E0B", signalLine)
                    ),
                    referenceLevels = listOf(0.0)
                )
            }

            IndicatorType.STOCHASTIC -> {
                val (k, d) = stochastic(candles, p, config.secondaryPeriod.coerceIn(2, 14))
                IndicatorOutput(
                    config = config,
                    series = listOf(
                        IndicatorSeries("%K($p)", config.colorHex, k),
                        IndicatorSeries("%D", "#F59E0B", d)
                    ),
                    referenceLevels = listOf(20.0, 80.0)
                )
            }

            IndicatorType.CCI -> IndicatorOutput(
                config = config,
                series = listOf(IndicatorSeries("CCI($p)", config.colorHex, cci(candles, p))),
                referenceLevels = listOf(-100.0, 0.0, 100.0)
            )

            IndicatorType.WILLIAMS_R -> IndicatorOutput(
                config = config,
                series = listOf(IndicatorSeries("Will%R($p)", config.colorHex, williamsR(candles, p))),
                referenceLevels = listOf(-80.0, -20.0)
            )

            IndicatorType.MOMENTUM -> IndicatorOutput(
                config = config,
                series = listOf(IndicatorSeries("MOM($p)", config.colorHex, momentum(closes, p))),
                referenceLevels = listOf(0.0)
            )

            IndicatorType.ROC -> IndicatorOutput(
                config = config,
                series = listOf(IndicatorSeries("ROC($p)", config.colorHex, roc(closes, p))),
                referenceLevels = listOf(0.0)
            )

            IndicatorType.BOLLINGER_BANDS -> {
                val mult = config.tertiaryPeriod.coerceIn(1, 5).toDouble()
                val (upper, mid, lower) = bollingerBands(closes, p, mult)
                IndicatorOutput(
                    config = config,
                    series = listOf(
                        IndicatorSeries("Upper", config.colorHex, upper),
                        IndicatorSeries("Basis", "#F59E0B", mid),
                        IndicatorSeries("Lower", config.colorHex, lower)
                    ),
                    bandFill = IndicatorBandFill(upper, lower, "#1A38BDF8")
                )
            }

            IndicatorType.ATR -> IndicatorOutput(
                config = config,
                series = listOf(IndicatorSeries("ATR($p)", config.colorHex, atr(candles, p)))
            )

            IndicatorType.KELTNER_CHANNELS -> {
                val basis = ema(closes, p)
                val atrVals = atr(candles, p)
                val upper = basis.indices.map { i ->
                    val b = basis[i]; val a = atrVals[i]
                    if (b != null && a != null) b + 2.0 * a else null
                }
                val lower = basis.indices.map { i ->
                    val b = basis[i]; val a = atrVals[i]
                    if (b != null && a != null) b - 2.0 * a else null
                }
                IndicatorOutput(
                    config = config,
                    series = listOf(
                        IndicatorSeries("KC Upper", config.colorHex, upper),
                        IndicatorSeries("KC Mid", "#F59E0B", basis),
                        IndicatorSeries("KC Lower", config.colorHex, lower)
                    ),
                    bandFill = IndicatorBandFill(upper, lower, "#1A818CF8")
                )
            }

            IndicatorType.DONCHIAN_CHANNELS -> {
                val upper = rollingMax(candles.map { it.high }, p)
                val lower = rollingMin(candles.map { it.low }, p)
                val mid = upper.indices.map { i ->
                    val u = upper[i]; val l = lower[i]
                    if (u != null && l != null) (u + l) / 2.0 else null
                }
                IndicatorOutput(
                    config = config,
                    series = listOf(
                        IndicatorSeries("DC High", config.colorHex, upper),
                        IndicatorSeries("DC Mid", "#94A3B8", mid),
                        IndicatorSeries("DC Low", config.colorHex, lower)
                    ),
                    bandFill = IndicatorBandFill(upper, lower, "#1A14B8A6")
                )
            }

            IndicatorType.STD_DEV -> IndicatorOutput(
                config = config,
                series = listOf(IndicatorSeries("StdDev($p)", config.colorHex, stdDev(closes, p)))
            )

            IndicatorType.VOLUME -> IndicatorOutput(
                config = config,
                series = listOf(IndicatorSeries("Volume", config.colorHex, candles.map { it.volume }, isHistogram = true))
            )

            IndicatorType.OBV -> IndicatorOutput(
                config = config,
                series = listOf(IndicatorSeries("OBV", config.colorHex, obv(candles)))
            )

            IndicatorType.MFI -> IndicatorOutput(
                config = config,
                series = listOf(IndicatorSeries("MFI($p)", config.colorHex, mfi(candles, p))),
                referenceLevels = listOf(20.0, 80.0)
            )
        }
    }

    fun computeTechnicalSummary(
        symbol: String,
        timeframe: Timeframe,
        candles: List<Candle>,
        decimals: Int
    ): TechnicalAnalysisSummary {
        if (candles.size < 15) {
            return TechnicalAnalysisSummary(
                symbol = symbol,
                timeframe = timeframe,
                overallSignal = TechnicalSignal.NEUTRAL,
                movingAverageSignal = TechnicalSignal.NEUTRAL,
                oscillatorSignal = TechnicalSignal.NEUTRAL,
                buyCount = 0, neutralCount = 0, sellCount = 0,
                maBuyCount = 0, maNeutralCount = 0, maSellCount = 0,
                oscBuyCount = 0, oscNeutralCount = 0, oscSellCount = 0,
                movingAverageRows = emptyList(),
                oscillatorRows = emptyList(),
                calculatedAtMillis = System.currentTimeMillis()
            )
        }

        val closes = candles.map { it.close }
        val lastClose = closes.last()
        val fmt = { v: Double -> String.format(Locale.US, "%.${decimals.coerceIn(2, 5)}f", v) }

        val maRows = mutableListOf<IndicatorSignalRow>()
        val maPeriods = listOf(10, 20, 50, 100, 200)
        for (p in maPeriods) {
            if (closes.size >= p) {
                val emaVal = ema(closes, p).lastOrNull()
                if (emaVal != null) {
                    val sig = when {
                        lastClose > emaVal * 1.0005 -> TechnicalSignal.BUY
                        lastClose < emaVal * 0.9995 -> TechnicalSignal.SELL
                        else -> TechnicalSignal.NEUTRAL
                    }
                    maRows.add(
                        IndicatorSignalRow(
                            "EMA ($p)", fmt(emaVal), sig,
                            if (sig == TechnicalSignal.BUY) "Price above EMA($p)" else if (sig == TechnicalSignal.SELL) "Price below EMA($p)" else "At EMA($p)"
                        )
                    )
                }
                val smaVal = sma(closes, p).lastOrNull()
                if (smaVal != null) {
                    val sig = when {
                        lastClose > smaVal * 1.0005 -> TechnicalSignal.BUY
                        lastClose < smaVal * 0.9995 -> TechnicalSignal.SELL
                        else -> TechnicalSignal.NEUTRAL
                    }
                    maRows.add(
                        IndicatorSignalRow(
                            "SMA ($p)", fmt(smaVal), sig,
                            if (sig == TechnicalSignal.BUY) "Price above SMA($p)" else if (sig == TechnicalSignal.SELL) "Price below SMA($p)" else "At SMA($p)"
                        )
                    )
                }
            }
        }

        val oscRows = mutableListOf<IndicatorSignalRow>()
        // RSI(14)
        val rsi14 = rsi(closes, 14).lastOrNull()
        if (rsi14 != null) {
            val sig = when {
                rsi14 < 30.0 -> TechnicalSignal.BUY
                rsi14 > 70.0 -> TechnicalSignal.SELL
                else -> TechnicalSignal.NEUTRAL
            }
            oscRows.add(IndicatorSignalRow("RSI (14)", String.format(Locale.US, "%.2f", rsi14), sig, "Oversold <30 / Overbought >70"))
        }
        // MACD(12,26,9)
        val (macdLine, signalLine, _) = macd(closes, 12, 26, 9)
        val mLast = macdLine.lastOrNull()
        val sLast = signalLine.lastOrNull()
        if (mLast != null && sLast != null) {
            val sig = when {
                mLast > sLast -> TechnicalSignal.BUY
                mLast < sLast -> TechnicalSignal.SELL
                else -> TechnicalSignal.NEUTRAL
            }
            oscRows.add(IndicatorSignalRow("MACD (12,26)", String.format(Locale.US, "%.4f", mLast), sig, "MACD vs Signal (${String.format(Locale.US, "%.4f", sLast)})"))
        }
        // Stochastic(14,3)
        val (stochK, _) = stochastic(candles, 14, 3)
        val kLast = stochK.lastOrNull()
        if (kLast != null) {
            val sig = when {
                kLast < 20.0 -> TechnicalSignal.BUY
                kLast > 80.0 -> TechnicalSignal.SELL
                else -> TechnicalSignal.NEUTRAL
            }
            oscRows.add(IndicatorSignalRow("Stochastic %K (14)", String.format(Locale.US, "%.2f", kLast), sig, "Oversold <20 / Overbought >80"))
        }
        // CCI(20)
        val cciLast = cci(candles, 20).lastOrNull()
        if (cciLast != null) {
            val sig = when {
                cciLast < -100.0 -> TechnicalSignal.BUY
                cciLast > 100.0 -> TechnicalSignal.SELL
                else -> TechnicalSignal.NEUTRAL
            }
            oscRows.add(IndicatorSignalRow("CCI (20)", String.format(Locale.US, "%.1f", cciLast), sig, "Below -100 Buy / Above +100 Sell"))
        }
        // Williams %R(14)
        val willLast = williamsR(candles, 14).lastOrNull()
        if (willLast != null) {
            val sig = when {
                willLast < -80.0 -> TechnicalSignal.BUY
                willLast > -20.0 -> TechnicalSignal.SELL
                else -> TechnicalSignal.NEUTRAL
            }
            oscRows.add(IndicatorSignalRow("Williams %R (14)", String.format(Locale.US, "%.1f", willLast), sig, "Below -80 Buy / Above -20 Sell"))
        }
        // Momentum(10)
        val momLast = momentum(closes, 10).lastOrNull()
        if (momLast != null) {
            val sig = when {
                momLast > 0.0 -> TechnicalSignal.BUY
                momLast < 0.0 -> TechnicalSignal.SELL
                else -> TechnicalSignal.NEUTRAL
            }
            oscRows.add(IndicatorSignalRow("Momentum (10)", String.format(Locale.US, "%.3f", momLast), sig, "Positive >0 / Negative <0"))
        }
        // ADX(14)
        val (adxVals, plusDi, minusDi) = adx(candles, 14)
        val adxLast = adxVals.lastOrNull()
        val pDi = plusDi.lastOrNull()
        val mDi = minusDi.lastOrNull()
        if (adxLast != null && pDi != null && mDi != null) {
            val sig = when {
                adxLast > 20.0 && pDi > mDi -> TechnicalSignal.BUY
                adxLast > 20.0 && mDi > pDi -> TechnicalSignal.SELL
                else -> TechnicalSignal.NEUTRAL
            }
            oscRows.add(IndicatorSignalRow("ADX (14)", String.format(Locale.US, "%.1f", adxLast), sig, "Trend >20 (+DI vs -DI)"))
        }

        val maBuy = maRows.count { it.signal == TechnicalSignal.BUY }
        val maSell = maRows.count { it.signal == TechnicalSignal.SELL }
        val maNeutral = maRows.count { it.signal == TechnicalSignal.NEUTRAL }

        val oscBuy = oscRows.count { it.signal == TechnicalSignal.BUY }
        val oscSell = oscRows.count { it.signal == TechnicalSignal.SELL }
        val oscNeutral = oscRows.count { it.signal == TechnicalSignal.NEUTRAL }

        val totalBuy = maBuy + oscBuy
        val totalSell = maSell + oscSell
        val totalNeutral = maNeutral + oscNeutral

        return TechnicalAnalysisSummary(
            symbol = symbol,
            timeframe = timeframe,
            overallSignal = scoreToSignal(totalBuy, totalSell, totalNeutral),
            movingAverageSignal = scoreToSignal(maBuy, maSell, maNeutral),
            oscillatorSignal = scoreToSignal(oscBuy, oscSell, oscNeutral),
            buyCount = totalBuy,
            neutralCount = totalNeutral,
            sellCount = totalSell,
            maBuyCount = maBuy,
            maNeutralCount = maNeutral,
            maSellCount = maSell,
            oscBuyCount = oscBuy,
            oscNeutralCount = oscNeutral,
            oscSellCount = oscSell,
            movingAverageRows = maRows,
            oscillatorRows = oscRows,
            calculatedAtMillis = System.currentTimeMillis()
        )
    }

    private fun scoreToSignal(buys: Int, sells: Int, neutrals: Int): TechnicalSignal {
        val total = (buys + sells + neutrals).coerceAtLeast(1)
        val score = (buys - sells).toDouble() / total.toDouble()
        return when {
            score >= 0.5 -> TechnicalSignal.STRONG_BUY
            score >= 0.15 -> TechnicalSignal.BUY
            score <= -0.5 -> TechnicalSignal.STRONG_SELL
            score <= -0.15 -> TechnicalSignal.SELL
            else -> TechnicalSignal.NEUTRAL
        }
    }

    // --- Mathematical Core Calculations ---

    fun sma(values: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(values.size) { null }
        if (period <= 0 || values.size < period) return out
        var sum = 0.0
        for (i in values.indices) {
            sum += values[i]
            if (i >= period) sum -= values[i - period]
            if (i >= period - 1) out[i] = sum / period
        }
        return out
    }

    fun ema(values: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(values.size) { null }
        if (period <= 0 || values.size < period) return out
        val k = 2.0 / (period + 1)
        var prev = values.take(period).average()
        out[period - 1] = prev
        for (i in period until values.size) {
            prev = values[i] * k + prev * (1.0 - k)
            out[i] = prev
        }
        return out
    }

    fun wma(values: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(values.size) { null }
        if (period <= 0 || values.size < period) return out
        val denom = period * (period + 1) / 2.0
        for (i in (period - 1) until values.size) {
            var sum = 0.0
            for (j in 0 until period) {
                sum += values[i - period + 1 + j] * (j + 1)
            }
            out[i] = sum / denom
        }
        return out
    }

    fun vwap(candles: List<Candle>): List<Double?> {
        var cumPv = 0.0
        var cumVol = 0.0
        return candles.map { c ->
            val typical = (c.high + c.low + c.close) / 3.0
            val vol = if (c.volume > 0) c.volume else 1.0
            cumPv += typical * vol
            cumVol += vol
            cumPv / cumVol
        }
    }

    fun rsi(values: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(values.size) { null }
        if (values.size <= period) return out
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = values[i] - values[i - 1]
            if (diff >= 0) gainSum += diff else lossSum -= diff
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        out[period] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        for (i in (period + 1) until values.size) {
            val diff = values[i] - values[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = (avgGain * (period - 1) + gain) / period
            avgLoss = (avgLoss * (period - 1) + loss) / period
            out[i] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        }
        return out
    }

    fun macd(
        values: List<Double>,
        fast: Int,
        slow: Int,
        signalPeriod: Int
    ): Triple<List<Double?>, List<Double?>, List<Double?>> {
        val emaFast = ema(values, fast)
        val emaSlow = ema(values, slow)
        val macdLine = MutableList<Double?>(values.size) { null }
        val nonNullMacd = mutableListOf<Double>()
        val nonNullIndices = mutableListOf<Int>()
        for (i in values.indices) {
            val f = emaFast[i]; val s = emaSlow[i]
            if (f != null && s != null) {
                val m = f - s
                macdLine[i] = m
                nonNullMacd.add(m)
                nonNullIndices.add(i)
            }
        }
        val sigCompact = ema(nonNullMacd, signalPeriod)
        val signalLine = MutableList<Double?>(values.size) { null }
        val hist = MutableList<Double?>(values.size) { null }
        for (k in nonNullIndices.indices) {
            val idx = nonNullIndices[k]
            val sv = sigCompact[k]
            val mv = macdLine[idx]
            if (sv != null && mv != null) {
                signalLine[idx] = sv
                hist[idx] = mv - sv
            }
        }
        return Triple(macdLine, signalLine, hist)
    }

    fun bollingerBands(
        values: List<Double>,
        period: Int,
        multiplier: Double
    ): Triple<List<Double?>, List<Double?>, List<Double?>> {
        val mid = sma(values, period)
        val sd = stdDev(values, period)
        val upper = MutableList<Double?>(values.size) { null }
        val lower = MutableList<Double?>(values.size) { null }
        for (i in values.indices) {
            val m = mid[i]; val s = sd[i]
            if (m != null && s != null) {
                upper[i] = m + multiplier * s
                lower[i] = m - multiplier * s
            }
        }
        return Triple(upper, mid, lower)
    }

    fun stdDev(values: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(values.size) { null }
        if (period <= 1 || values.size < period) return out
        for (i in (period - 1) until values.size) {
            val slice = values.subList(i - period + 1, i + 1)
            val mean = slice.average()
            val variance = slice.sumOf { (it - mean) * (it - mean) } / period
            out[i] = sqrt(variance)
        }
        return out
    }

    fun atr(candles: List<Candle>, period: Int): List<Double?> {
        val out = MutableList<Double?>(candles.size) { null }
        if (candles.size < period) return out
        val tr = DoubleArray(candles.size)
        for (i in candles.indices) {
            val c = candles[i]
            tr[i] = if (i == 0) {
                c.high - c.low
            } else {
                val prevClose = candles[i - 1].close
                max(c.high - c.low, max(abs(c.high - prevClose), abs(c.low - prevClose)))
            }
        }
        var avg = tr.take(period).average()
        out[period - 1] = avg
        for (i in period until candles.size) {
            avg = (avg * (period - 1) + tr[i]) / period
            out[i] = avg
        }
        return out
    }

    private fun supertrend(candles: List<Candle>, period: Int, mult: Double): Pair<List<Double?>, List<Boolean>> {
        val atrVals = atr(candles, period)
        val out = MutableList<Double?>(candles.size) { null }
        val bullish = MutableList(candles.size) { true }
        var prevUpper = 0.0
        var prevLower = 0.0
        var trendUp = true
        for (i in candles.indices) {
            val a = atrVals[i] ?: continue
            val hl2 = (candles[i].high + candles[i].low) / 2.0
            var upper = hl2 + mult * a
            var lower = hl2 - mult * a
            if (i > period) {
                if (lower > prevLower || candles[i - 1].close < prevLower) lower = lower else lower = prevLower
                if (upper < prevUpper || candles[i - 1].close > prevUpper) upper = upper else upper = prevUpper
                trendUp = if (trendUp) {
                    candles[i].close >= lower
                } else {
                    candles[i].close > upper
                }
            }
            prevUpper = upper
            prevLower = lower
            bullish[i] = trendUp
            out[i] = if (trendUp) lower else upper
        }
        return out to bullish
    }

    private fun parabolicSar(candles: List<Candle>): List<Double?> {
        if (candles.size < 3) return List(candles.size) { null }
        val out = MutableList<Double?>(candles.size) { null }
        var isUp = candles[1].close >= candles[0].close
        var sar = if (isUp) candles[0].low else candles[0].high
        var ep = if (isUp) candles[1].high else candles[1].low
        var af = 0.02
        out[1] = sar
        for (i in 2 until candles.size) {
            sar += af * (ep - sar)
            if (isUp) {
                sar = min(sar, min(candles[i - 1].low, candles[i - 2].low))
                if (candles[i].low < sar) {
                    isUp = false
                    sar = ep
                    ep = candles[i].low
                    af = 0.02
                } else if (candles[i].high > ep) {
                    ep = candles[i].high
                    af = min(0.2, af + 0.02)
                }
            } else {
                sar = max(sar, max(candles[i - 1].high, candles[i - 2].high))
                if (candles[i].high > sar) {
                    isUp = true
                    sar = ep
                    ep = candles[i].high
                    af = 0.02
                } else if (candles[i].low < ep) {
                    ep = candles[i].low
                    af = min(0.2, af + 0.02)
                }
            }
            out[i] = sar
        }
        return out
    }

    private fun adx(candles: List<Candle>, period: Int): Triple<List<Double?>, List<Double?>, List<Double?>> {
        val n = candles.size
        val adxOut = MutableList<Double?>(n) { null }
        val pDiOut = MutableList<Double?>(n) { null }
        val mDiOut = MutableList<Double?>(n) { null }
        if (n <= period * 2) return Triple(adxOut, pDiOut, mDiOut)
        val tr = DoubleArray(n)
        val pDm = DoubleArray(n)
        val mDm = DoubleArray(n)
        for (i in 1 until n) {
            val up = candles[i].high - candles[i - 1].high
            val dn = candles[i - 1].low - candles[i].low
            pDm[i] = if (up > dn && up > 0) up else 0.0
            mDm[i] = if (dn > up && dn > 0) dn else 0.0
            tr[i] = max(
                candles[i].high - candles[i].low,
                max(abs(candles[i].high - candles[i - 1].close), abs(candles[i].low - candles[i - 1].close))
            )
        }
        var smTr = (1..period).sumOf { tr[it] }
        var smP = (1..period).sumOf { pDm[it] }
        var smM = (1..period).sumOf { mDm[it] }
        val dxList = MutableList<Double?>(n) { null }
        for (i in period until n) {
            if (i > period) {
                smTr = smTr - smTr / period + tr[i]
                smP = smP - smP / period + pDm[i]
                smM = smM - smM / period + mDm[i]
            }
            val pDi = if (smTr > 0) 100.0 * smP / smTr else 0.0
            val mDi = if (smTr > 0) 100.0 * smM / smTr else 0.0
            pDiOut[i] = pDi
            mDiOut[i] = mDi
            val sum = pDi + mDi
            dxList[i] = if (sum > 0) 100.0 * abs(pDi - mDi) / sum else 0.0
        }
        val firstAdxIdx = period * 2 - 1
        var adxVal = (period..firstAdxIdx).mapNotNull { dxList[it] }.average()
        adxOut[firstAdxIdx] = adxVal
        for (i in (firstAdxIdx + 1) until n) {
            val dx = dxList[i] ?: continue
            adxVal = (adxVal * (period - 1) + dx) / period
            adxOut[i] = adxVal
        }
        return Triple(adxOut, pDiOut, mDiOut)
    }

    private fun stochastic(candles: List<Candle>, period: Int, smoothD: Int): Pair<List<Double?>, List<Double?>> {
        val kList = MutableList<Double?>(candles.size) { null }
        for (i in (period - 1) until candles.size) {
            var hh = Double.NEGATIVE_INFINITY
            var ll = Double.POSITIVE_INFINITY
            for (j in (i - period + 1)..i) {
                if (candles[j].high > hh) hh = candles[j].high
                if (candles[j].low < ll) ll = candles[j].low
            }
            val range = hh - ll
            kList[i] = if (range > 0) ((candles[i].close - ll) / range) * 100.0 else 50.0
        }
        val dList = MutableList<Double?>(candles.size) { null }
        for (i in candles.indices) {
            if (i >= period - 1 + smoothD - 1) {
                val slice = (i - smoothD + 1..i).mapNotNull { kList[it] }
                if (slice.size == smoothD) dList[i] = slice.average()
            }
        }
        return kList to dList
    }

    private fun cci(candles: List<Candle>, period: Int): List<Double?> {
        val tp = candles.map { (it.high + it.low + it.close) / 3.0 }
        val smaTp = sma(tp, period)
        val out = MutableList<Double?>(candles.size) { null }
        for (i in (period - 1) until candles.size) {
            val mean = smaTp[i] ?: continue
            var mad = 0.0
            for (j in (i - period + 1)..i) mad += abs(tp[j] - mean)
            mad /= period
            out[i] = if (mad > 0) (tp[i] - mean) / (0.015 * mad) else 0.0
        }
        return out
    }

    private fun williamsR(candles: List<Candle>, period: Int): List<Double?> {
        val out = MutableList<Double?>(candles.size) { null }
        for (i in (period - 1) until candles.size) {
            var hh = Double.NEGATIVE_INFINITY
            var ll = Double.POSITIVE_INFINITY
            for (j in (i - period + 1)..i) {
                if (candles[j].high > hh) hh = candles[j].high
                if (candles[j].low < ll) ll = candles[j].low
            }
            val range = hh - ll
            out[i] = if (range > 0) ((hh - candles[i].close) / range) * -100.0 else -50.0
        }
        return out
    }

    private fun momentum(values: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(values.size) { null }
        for (i in period until values.size) out[i] = values[i] - values[i - period]
        return out
    }

    private fun roc(values: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(values.size) { null }
        for (i in period until values.size) {
            val prev = values[i - period]
            out[i] = if (prev != 0.0) ((values[i] - prev) / prev) * 100.0 else 0.0
        }
        return out
    }

    private fun obv(candles: List<Candle>): List<Double?> {
        val out = MutableList<Double?>(candles.size) { null }
        var acc = 0.0
        for (i in candles.indices) {
            if (i > 0) {
                acc += when {
                    candles[i].close > candles[i - 1].close -> candles[i].volume
                    candles[i].close < candles[i - 1].close -> -candles[i].volume
                    else -> 0.0
                }
            }
            out[i] = acc
        }
        return out
    }

    private fun mfi(candles: List<Candle>, period: Int): List<Double?> {
        val out = MutableList<Double?>(candles.size) { null }
        if (candles.size <= period) return out
        val tp = candles.map { (it.high + it.low + it.close) / 3.0 }
        val rmf = candles.mapIndexed { idx, c -> tp[idx] * c.volume.coerceAtLeast(1.0) }
        for (i in period until candles.size) {
            var pos = 0.0
            var neg = 0.0
            for (j in (i - period + 1)..i) {
                if (tp[j] >= tp[j - 1]) pos += rmf[j] else neg += rmf[j]
            }
            out[i] = if (neg == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + pos / neg))
        }
        return out
    }

    private fun midpoint(candles: List<Candle>, period: Int): List<Double?> {
        val out = MutableList<Double?>(candles.size) { null }
        for (i in (period - 1) until candles.size) {
            var hh = Double.NEGATIVE_INFINITY
            var ll = Double.POSITIVE_INFINITY
            for (j in (i - period + 1)..i) {
                if (candles[j].high > hh) hh = candles[j].high
                if (candles[j].low < ll) ll = candles[j].low
            }
            out[i] = (hh + ll) / 2.0
        }
        return out
    }

    private fun rollingMax(values: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(values.size) { null }
        for (i in (period - 1) until values.size) {
            var mx = Double.NEGATIVE_INFINITY
            for (j in (i - period + 1)..i) if (values[j] > mx) mx = values[j]
            out[i] = mx
        }
        return out
    }

    private fun rollingMin(values: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(values.size) { null }
        for (i in (period - 1) until values.size) {
            var mn = Double.POSITIVE_INFINITY
            for (j in (i - period + 1)..i) if (values[j] < mn) mn = values[j]
            out[i] = mn
        }
        return out
    }

    private fun shiftRight(values: List<Double?>, shift: Int): List<Double?> {
        if (shift <= 0) return values
        val out = MutableList<Double?>(values.size) { null }
        for (i in shift until values.size) out[i] = values[i - shift]
        return out
    }
}
