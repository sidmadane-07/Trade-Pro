package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Trader",
    val email: String? = null,
    val photoUrl: String? = null,
    val themeMode: String = "DARK",
    val defaultTimeframe: String = "1h",
    val defaultChartType: String = "CANDLESTICK",
    val paperBalance: Double = 100_000.0,
    val paperStartingBalance: Double = 100_000.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Watchlist(
    @DocumentId val id: String = "",
    val name: String = "Core Markets",
    val symbols: List<String> = InstrumentCatalog.defaultWatchlistSymbols,
    val favorite: Boolean = false,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreDrawing(
    @DocumentId val id: String = "",
    val symbol: String = "",
    val toolType: String = "TRENDLINE",
    val startTime: Long = 0L,
    val startPrice: Double = 0.0,
    val endTime: Long = 0L,
    val endPrice: Double = 0.0,
    val colorHex: String = "#2962FF",
    val strokeWidth: Double = 2.0,
    val label: String? = null,
    val locked: Boolean = false,
    val visible: Boolean = true,
    val stopLossPrice: Double? = null,
    val takeProfitPrice: Double? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): ChartDrawing = ChartDrawing(
        id = id,
        symbol = symbol,
        toolType = DrawingToolType.fromName(toolType),
        startTime = startTime,
        startPrice = startPrice,
        endTime = endTime,
        endPrice = endPrice,
        colorHex = colorHex,
        strokeWidth = strokeWidth.toFloat(),
        label = label ?: "",
        locked = locked,
        visible = visible,
        stopLossPrice = stopLossPrice,
        takeProfitPrice = takeProfitPrice
    )
}

@Keep
@IgnoreExtraProperties
data class IndicatorTemplate(
    @DocumentId val id: String = "",
    val name: String = "",
    val indicators: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class AlertConditionType(val label: String) {
    CROSSES_ABOVE("Price Crosses Above"),
    CROSSES_BELOW("Price Crosses Below"),
    GREATER_THAN("Price Greater Than"),
    LESS_THAN("Price Less Than"),
    PERCENT_CHANGE("24h % Change >="),
    RSI_ABOVE("RSI Above"),
    RSI_BELOW("RSI Below"),
    EMA_CROSS_UP("EMA 9/21 Bullish Cross"),
    EMA_CROSS_DOWN("EMA 9/21 Bearish Cross"),
    MACD_CROSS_UP("MACD Bullish Cross");

    companion object {
        fun fromName(raw: String): AlertConditionType =
            entries.firstOrNull { it.name == raw } ?: CROSSES_ABOVE
    }
}

@Keep
@IgnoreExtraProperties
data class PriceAlert(
    @DocumentId val id: String = "",
    val symbol: String = "",
    val conditionType: String = AlertConditionType.CROSSES_ABOVE.name,
    val targetValue: Double = 0.0,
    val timeframe: String = "1h",
    val note: String? = null,
    val active: Boolean = true,
    val triggered: Boolean = false,
    val triggeredPrice: Double? = null,
    val triggeredAtMillis: Long? = null,
    val expiresAtMillis: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class PaperSide(val label: String) {
    BUY("LONG / BUY"),
    SELL("SHORT / SELL");

    companion object {
        fun fromName(raw: String): PaperSide =
            entries.firstOrNull { it.name == raw } ?: BUY
    }
}

enum class PaperStatus {
    OPEN, CLOSED;

    companion object {
        fun fromName(raw: String): PaperStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class PaperPosition(
    @DocumentId val id: String = "",
    val symbol: String = "",
    val assetClass: String = AssetClass.CRYPTO.name,
    val side: String = PaperSide.BUY.name,
    val status: String = PaperStatus.OPEN.name,
    val quantity: Double = 0.0,
    val contractSize: Double = 1.0,
    val entryPrice: Double = 0.0,
    val exitPrice: Double? = null,
    val stopLoss: Double? = null,
    val takeProfit: Double? = null,
    val realizedPnl: Double? = null,
    val openedAtMillis: Long = 0L,
    val closedAtMillis: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class RsiFilter(val label: String) {
    ANY("Any RSI"),
    OVERSOLD("Oversold (<30)"),
    OVERBOUGHT("Overbought (>70)"),
    NEUTRAL("Neutral (30-70)");

    companion object {
        fun fromName(raw: String): RsiFilter =
            entries.firstOrNull { it.name == raw } ?: ANY
    }
}

enum class TrendFilter(val label: String) {
    ANY("Any Trend"),
    BULLISH("Bullish EMA"),
    BEARISH("Bearish EMA");

    companion object {
        fun fromName(raw: String): TrendFilter =
            entries.firstOrNull { it.name == raw } ?: ANY
    }
}

@Keep
@IgnoreExtraProperties
data class ScreenerConfig(
    @DocumentId val id: String = "",
    val name: String = "",
    val marketType: String = "ALL",
    val minChangePct: Double? = null,
    val maxChangePct: Double? = null,
    val rsiFilter: String = RsiFilter.ANY.name,
    val trendFilter: String = TrendFilter.ANY.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
