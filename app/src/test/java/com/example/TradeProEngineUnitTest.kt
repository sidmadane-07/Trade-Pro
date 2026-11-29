package com.example

import com.example.domain.engine.PaperTradingEngine
import com.example.domain.engine.TechnicalIndicatorEngine
import com.example.domain.model.Candle
import com.example.domain.model.DataProviderId
import com.example.domain.model.FeedLatency
import com.example.domain.model.IndicatorConfig
import com.example.domain.model.IndicatorType
import com.example.domain.model.MarketStatus
import com.example.domain.model.PaperPosition
import com.example.domain.model.PaperSide
import com.example.domain.model.PaperStatus
import com.example.domain.model.Quote
import com.example.domain.model.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TradeProEngineUnitTest {

    private fun buildTrendingCandles(count: Int, startPrice: Double = 100.0, step: Double = 1.5): List<Candle> {
        val baseTime = 1_700_000_000_000L
        return (0 until count).map { i ->
            val open = startPrice + i * step
            val close = open + step * 0.8
            Candle(
                timestampMillis = baseTime + i * 3_600_000L,
                open = open,
                high = close + 0.6,
                low = open - 0.4,
                close = close,
                volume = 1_000.0 + i * 25.0
            )
        }
    }

    @Test
    fun technicalIndicators_calculateAcrossAll25TypesWithoutCrashing() {
        val candles = buildTrendingCandles(120)
        for (type in IndicatorType.entries) {
            val cfg = IndicatorConfig(
                id = "test_${type.name}",
                type = type,
                period = type.defaultPeriod
            )
            val output = TechnicalIndicatorEngine.calculate(candles, cfg)
            assertTrue("Expected series for ${type.name}", output.series.isNotEmpty())
            val hasAnyValue = output.series.any { s -> s.values.any { it != null && it.isFinite() } }
            assertTrue("Expected finite values for ${type.name}", hasAnyValue)
        }
    }

    @Test
    fun smaAndRsiAndHeikinAshi_returnExpectedMathematicalValues() {
        val prices = listOf(10.0, 20.0, 30.0, 40.0, 50.0)
        val sma3 = TechnicalIndicatorEngine.sma(prices, 3)
        assertNull(sma3[0])
        assertNull(sma3[1])
        assertEquals(20.0, sma3[2]!!, 1e-6)
        assertEquals(30.0, sma3[3]!!, 1e-6)
        assertEquals(40.0, sma3[4]!!, 1e-6)

        val uptrend = buildTrendingCandles(40, startPrice = 100.0, step = 2.0)
        val rsi = TechnicalIndicatorEngine.rsi(uptrend.map { it.close }, 14).last()
        assertNotNull(rsi)
        assertTrue("Strong uptrend RSI should be > 70, was $rsi", rsi!! > 70.0)

        val ha = TechnicalIndicatorEngine.toHeikinAshi(uptrend)
        assertEquals(uptrend.size, ha.size)
        val firstHaClose = (uptrend[0].open + uptrend[0].high + uptrend[0].low + uptrend[0].close) / 4.0
        assertEquals(firstHaClose, ha[0].close, 1e-6)
    }

    @Test
    fun technicalSummary_identifiesBullishUptrend() {
        val candles = buildTrendingCandles(220, startPrice = 100.0, step = 1.0)
        val summary = TechnicalIndicatorEngine.computeTechnicalSummary("BTCUSD", Timeframe.H1, candles, 2)
        assertTrue("Expected buy count > sell count in strong uptrend", summary.buyCount > summary.sellCount)
        assertTrue(
            "Expected BUY or STRONG_BUY in strong uptrend, was ${summary.overallSignal}",
            summary.overallSignal == com.example.domain.model.TechnicalSignal.BUY ||
                summary.overallSignal == com.example.domain.model.TechnicalSignal.STRONG_BUY
        )
    }

    @Test
    fun paperTradingEngine_computesPnlRiskRewardAndSlTpAccurately() {
        val longBtc = PaperPosition(
            id = "p1",
            symbol = "BTCUSD",
            assetClass = "CRYPTO",
            side = PaperSide.BUY.name,
            status = PaperStatus.OPEN.name,
            quantity = 0.5,
            contractSize = 1.0,
            entryPrice = 60_000.0,
            stopLoss = 58_000.0,
            takeProfit = 66_000.0
        )
        assertEquals(1_500.0, PaperTradingEngine.calculatePnl(longBtc, 63_000.0), 1e-6)
        assertEquals(-1_000.0, PaperTradingEngine.calculatePnl(longBtc, 58_000.0), 1e-6)
        assertEquals("STOP_LOSS", PaperTradingEngine.isStopOrTargetHit(longBtc, 57_900.0))
        assertEquals("TAKE_PROFIT", PaperTradingEngine.isStopOrTargetHit(longBtc, 66_100.0))
        assertNull(PaperTradingEngine.isStopOrTargetHit(longBtc, 61_000.0))

        val rr = PaperTradingEngine.calculateRiskReward(PaperSide.BUY, 60_000.0, 58_000.0, 66_000.0)
        assertNotNull(rr)
        assertEquals(3.0, rr!!, 1e-6)

        val shortUsdJpy = PaperPosition(
            id = "p2",
            symbol = "USDJPY",
            assetClass = "FOREX",
            side = PaperSide.SELL.name,
            status = PaperStatus.OPEN.name,
            quantity = 0.1,
            contractSize = 100_000.0,
            entryPrice = 151.0
        )
        val jpyQuote = Quote(
            symbol = "USDJPY",
            price = 150.0,
            change = -1.0,
            changePercent = -0.66,
            high24h = 151.5,
            low24h = 149.8,
            volume24h = 0.0,
            provider = DataProviderId.YAHOO_FINANCE,
            latency = FeedLatency.DELAYED,
            marketStatus = MarketStatus.OPEN,
            lastUpdatedMillis = 1_700_000_000_000L
        )
        // (150 - 151) * -1 * 0.1 * 100,000 = +10,000 JPY / 150 = +66.6667 USD
        val pnlUsd = PaperTradingEngine.calculatePnl(shortUsdJpy, 150.0, mapOf("USDJPY" to jpyQuote))
        assertEquals(10_000.0 / 150.0, pnlUsd, 1e-4)
    }

    @Test
    fun paperTradingEngine_computesPortfolioMetricsCorrectly() {
        val openPos = PaperPosition(
            id = "open1",
            symbol = "BTCUSD",
            side = PaperSide.BUY.name,
            status = PaperStatus.OPEN.name,
            quantity = 1.0,
            contractSize = 1.0,
            entryPrice = 50_000.0
        )
        val closedWin = PaperPosition(
            id = "c1",
            symbol = "ETHUSD",
            side = PaperSide.BUY.name,
            status = PaperStatus.CLOSED.name,
            quantity = 2.0,
            contractSize = 1.0,
            entryPrice = 3_000.0,
            exitPrice = 3_300.0,
            realizedPnl = 600.0
        )
        val closedLoss = PaperPosition(
            id = "c2",
            symbol = "ETHUSD",
            side = PaperSide.SELL.name,
            status = PaperStatus.CLOSED.name,
            quantity = 1.0,
            contractSize = 1.0,
            entryPrice = 3_000.0,
            exitPrice = 3_200.0,
            realizedPnl = -200.0
        )
        val btcQuote = Quote(
            symbol = "BTCUSD",
            price = 52_000.0,
            change = 2_000.0,
            changePercent = 4.0,
            high24h = 52_500.0,
            low24h = 49_500.0,
            volume24h = 1000.0,
            provider = DataProviderId.BINANCE,
            latency = FeedLatency.LIVE_WS,
            marketStatus = MarketStatus.TWENTY_FOUR_SEVEN,
            lastUpdatedMillis = 1_700_000_000_000L
        )
        val metrics = PaperTradingEngine.computePortfolioMetrics(
            cashBalance = 100_400.0,
            startingBalance = 100_000.0,
            positions = listOf(openPos, closedWin, closedLoss),
            quotes = mapOf("BTCUSD" to btcQuote)
        )
        assertEquals(2_000.0, metrics.unrealizedPnl, 1e-6)
        assertEquals(400.0, metrics.realizedPnl, 1e-6)
        assertEquals(102_400.0, metrics.equity, 1e-6)
        assertEquals(2.4, metrics.totalReturnPercent, 1e-6)
        assertEquals(50.0, metrics.winRatePercent, 1e-6)
        assertEquals(3.0, metrics.profitFactor, 1e-6)
    }
}
