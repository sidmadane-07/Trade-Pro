package com.example.domain.engine

import com.example.domain.model.InstrumentCatalog
import com.example.domain.model.PaperPosition
import com.example.domain.model.PaperSide
import com.example.domain.model.PaperStatus
import com.example.domain.model.Quote
import kotlin.math.abs

data class PortfolioMetrics(
    val cashBalance: Double,
    val startingBalance: Double,
    val unrealizedPnl: Double,
    val realizedPnl: Double,
    val equity: Double,
    val totalReturnPercent: Double,
    val openCount: Int,
    val closedCount: Int,
    val winRatePercent: Double,
    val profitFactor: Double
)

object PaperTradingEngine {

    /**
     * Calculates position P/L in USD accounting for instrument contractSize, side, and quote currency conversion.
     */
    fun calculatePnl(
        position: PaperPosition,
        currentPrice: Double,
        quotes: Map<String, Quote> = emptyMap()
    ): Double {
        if (currentPrice <= 0.0 || position.entryPrice <= 0.0) return 0.0
        val direction = if (PaperSide.fromName(position.side) == PaperSide.BUY) 1.0 else -1.0
        val rawDiff = (currentPrice - position.entryPrice) * direction
        val rawPnl = rawDiff * position.quantity * position.contractSize

        val inst = InstrumentCatalog.find(position.symbol)
        return when (inst.quoteCurrency.uppercase()) {
            "USD" -> rawPnl
            "JPY" -> {
                val usdJpy = quotes["USDJPY"]?.price?.takeIf { it > 0 } ?: currentPrice.takeIf { position.symbol == "USDJPY" } ?: 150.0
                rawPnl / usdJpy
            }
            "CAD" -> {
                val usdCad = quotes["USDCAD"]?.price?.takeIf { it > 0 } ?: 1.38
                rawPnl / usdCad
            }
            "CHF" -> {
                val usdChf = quotes["USDCHF"]?.price?.takeIf { it > 0 } ?: 0.88
                rawPnl / usdChf
            }
            "EUR" -> {
                val eurUsd = quotes["EURUSD"]?.price?.takeIf { it > 0 } ?: 1.08
                rawPnl * eurUsd
            }
            "INR" -> rawPnl / 84.0
            else -> rawPnl
        }
    }

    fun calculateRiskReward(
        side: PaperSide,
        entryPrice: Double,
        stopLoss: Double?,
        takeProfit: Double?
    ): Double? {
        if (entryPrice <= 0.0 || stopLoss == null || takeProfit == null) return null
        val risk = if (side == PaperSide.BUY) entryPrice - stopLoss else stopLoss - entryPrice
        val reward = if (side == PaperSide.BUY) takeProfit - entryPrice else entryPrice - takeProfit
        if (risk <= 0.0 || reward <= 0.0) return null
        return reward / risk
    }

    fun isStopOrTargetHit(position: PaperPosition, currentPrice: Double): String? {
        if (PaperStatus.fromName(position.status) != PaperStatus.OPEN || currentPrice <= 0.0) return null
        val side = PaperSide.fromName(position.side)
        val sl = position.stopLoss
        val tp = position.takeProfit
        return when (side) {
            PaperSide.BUY -> when {
                sl != null && sl > 0.0 && currentPrice <= sl -> "STOP_LOSS"
                tp != null && tp > 0.0 && currentPrice >= tp -> "TAKE_PROFIT"
                else -> null
            }
            PaperSide.SELL -> when {
                sl != null && sl > 0.0 && currentPrice >= sl -> "STOP_LOSS"
                tp != null && tp > 0.0 && currentPrice <= tp -> "TAKE_PROFIT"
                else -> null
            }
        }
    }

    fun computePortfolioMetrics(
        cashBalance: Double,
        startingBalance: Double,
        positions: List<PaperPosition>,
        quotes: Map<String, Quote>
    ): PortfolioMetrics {
        val openPositions = positions.filter { PaperStatus.fromName(it.status) == PaperStatus.OPEN }
        val closedPositions = positions.filter { PaperStatus.fromName(it.status) == PaperStatus.CLOSED }

        val unrealized = openPositions.sumOf { pos ->
            val price = quotes[pos.symbol]?.price ?: pos.entryPrice
            calculatePnl(pos, price, quotes)
        }
        val realized = closedPositions.sumOf { it.realizedPnl ?: 0.0 }
        val equity = cashBalance + unrealized
        val safeStart = startingBalance.coerceAtLeast(1.0)
        val returnPct = ((equity - safeStart) / safeStart) * 100.0

        val wins = closedPositions.filter { (it.realizedPnl ?: 0.0) > 0.0 }
        val losses = closedPositions.filter { (it.realizedPnl ?: 0.0) < 0.0 }
        val winRate = if (closedPositions.isEmpty()) 0.0 else (wins.size.toDouble() / closedPositions.size) * 100.0
        val grossWin = wins.sumOf { it.realizedPnl ?: 0.0 }
        val grossLoss = abs(losses.sumOf { it.realizedPnl ?: 0.0 })
        val profitFactor = when {
            grossLoss > 0.0 -> grossWin / grossLoss
            grossWin > 0.0 -> 99.9
            else -> 0.0
        }

        return PortfolioMetrics(
            cashBalance = cashBalance,
            startingBalance = startingBalance,
            unrealizedPnl = unrealized,
            realizedPnl = realized,
            equity = equity,
            totalReturnPercent = returnPct,
            openCount = openPositions.size,
            closedCount = closedPositions.size,
            winRatePercent = winRate,
            profitFactor = profitFactor
        )
    }
}
