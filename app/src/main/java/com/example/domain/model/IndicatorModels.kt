package com.example.domain.model

enum class IndicatorCategory(val label: String) {
    TREND("Trend"),
    MOMENTUM("Momentum"),
    VOLATILITY("Volatility"),
    VOLUME("Volume")
}

enum class IndicatorType(
    val shortName: String,
    val fullName: String,
    val category: IndicatorCategory,
    val isOverlay: Boolean,
    val defaultPeriod: Int,
    val defaultColorHex: String
) {
    // Trend (10)
    EMA("EMA", "Exponential Moving Average", IndicatorCategory.TREND, true, 20, "#2962FF"),
    SMA("SMA", "Simple Moving Average", IndicatorCategory.TREND, true, 50, "#F59E0B"),
    WMA("WMA", "Weighted Moving Average", IndicatorCategory.TREND, true, 20, "#06B6D4"),
    VWAP("VWAP", "Volume Weighted Avg Price", IndicatorCategory.TREND, true, 20, "#EC4899"),
    SUPERTREND("Supertrend", "Supertrend (ATR)", IndicatorCategory.TREND, true, 10, "#00C087"),
    ICHIMOKU("Ichimoku", "Ichimoku Cloud", IndicatorCategory.TREND, true, 9, "#38BDF8"),
    PARABOLIC_SAR("PSAR", "Parabolic SAR", IndicatorCategory.TREND, true, 2, "#FBBF24"),
    ADX("ADX", "Average Directional Index", IndicatorCategory.TREND, false, 14, "#F97316"),
    ALLIGATOR("Alligator", "Williams Alligator", IndicatorCategory.TREND, true, 13, "#22C55E"),
    MA_RIBBON("MA Ribbon", "Moving Average Ribbon", IndicatorCategory.TREND, true, 10, "#6366F1"),

    // Momentum (7)
    RSI("RSI", "Relative Strength Index", IndicatorCategory.MOMENTUM, false, 14, "#A855F7"),
    MACD("MACD", "MACD (12, 26, 9)", IndicatorCategory.MOMENTUM, false, 12, "#2962FF"),
    STOCHASTIC("Stoch", "Stochastic Oscillator", IndicatorCategory.MOMENTUM, false, 14, "#06B6D4"),
    CCI("CCI", "Commodity Channel Index", IndicatorCategory.MOMENTUM, false, 20, "#F59E0B"),
    WILLIAMS_R("Will %R", "Williams %R", IndicatorCategory.MOMENTUM, false, 14, "#EC4899"),
    MOMENTUM("MOM", "Momentum", IndicatorCategory.MOMENTUM, false, 10, "#10B981"),
    ROC("ROC", "Rate of Change", IndicatorCategory.MOMENTUM, false, 12, "#38BDF8"),

    // Volatility (5)
    BOLLINGER_BANDS("BB", "Bollinger Bands", IndicatorCategory.VOLATILITY, true, 20, "#38BDF8"),
    ATR("ATR", "Average True Range", IndicatorCategory.VOLATILITY, false, 14, "#FB7185"),
    KELTNER_CHANNELS("KC", "Keltner Channels", IndicatorCategory.VOLATILITY, true, 20, "#818CF8"),
    DONCHIAN_CHANNELS("DC", "Donchian Channels", IndicatorCategory.VOLATILITY, true, 20, "#14B8A6"),
    STD_DEV("StdDev", "Standard Deviation", IndicatorCategory.VOLATILITY, false, 20, "#F43F5E"),

    // Volume (3)
    VOLUME("Vol", "Volume Histogram", IndicatorCategory.VOLUME, false, 20, "#00C087"),
    OBV("OBV", "On-Balance Volume", IndicatorCategory.VOLUME, false, 14, "#60A5FA"),
    MFI("MFI", "Money Flow Index", IndicatorCategory.VOLUME, false, 14, "#C084FC");

    companion object {
        fun fromName(raw: String): IndicatorType? = entries.firstOrNull { it.name == raw }
    }
}

data class IndicatorConfig(
    val id: String,
    val type: IndicatorType,
    val period: Int = type.defaultPeriod,
    val secondaryPeriod: Int = if (type == IndicatorType.MACD) 26 else 3,
    val tertiaryPeriod: Int = if (type == IndicatorType.MACD) 9 else 2,
    val colorHex: String = type.defaultColorHex,
    val strokeWidth: Float = 2f,
    val visible: Boolean = true
) {
    fun encode(): String = "${type.name}:$period:$secondaryPeriod:$tertiaryPeriod:$colorHex:$strokeWidth:$visible"

    companion object {
        fun decode(encoded: String, fallbackId: String): IndicatorConfig? {
            val parts = encoded.split(":")
            if (parts.size < 2) return null
            val type = IndicatorType.fromName(parts[0]) ?: return null
            return IndicatorConfig(
                id = fallbackId,
                type = type,
                period = parts.getOrNull(1)?.toIntOrNull() ?: type.defaultPeriod,
                secondaryPeriod = parts.getOrNull(2)?.toIntOrNull() ?: 26,
                tertiaryPeriod = parts.getOrNull(3)?.toIntOrNull() ?: 9,
                colorHex = parts.getOrNull(4)?.takeIf { it.startsWith("#") } ?: type.defaultColorHex,
                strokeWidth = parts.getOrNull(5)?.toFloatOrNull() ?: 2f,
                visible = parts.getOrNull(6)?.toBooleanStrictOrNull() ?: true
            )
        }
    }
}

data class IndicatorSeries(
    val label: String,
    val colorHex: String,
    val values: List<Double?>,
    val isHistogram: Boolean = false,
    val isDots: Boolean = false
)

data class IndicatorBandFill(
    val upper: List<Double?>,
    val lower: List<Double?>,
    val fillColorHex: String
)

data class IndicatorOutput(
    val config: IndicatorConfig,
    val series: List<IndicatorSeries>,
    val bandFill: IndicatorBandFill? = null,
    val referenceLevels: List<Double> = emptyList()
)

enum class TechnicalSignal(val label: String) {
    STRONG_BUY("Strong Buy"),
    BUY("Buy"),
    NEUTRAL("Neutral"),
    SELL("Sell"),
    STRONG_SELL("Strong Sell")
}

data class IndicatorSignalRow(
    val name: String,
    val valueText: String,
    val signal: TechnicalSignal,
    val conditionNote: String
)

data class TechnicalAnalysisSummary(
    val symbol: String,
    val timeframe: Timeframe,
    val overallSignal: TechnicalSignal,
    val movingAverageSignal: TechnicalSignal,
    val oscillatorSignal: TechnicalSignal,
    val buyCount: Int,
    val neutralCount: Int,
    val sellCount: Int,
    val maBuyCount: Int,
    val maNeutralCount: Int,
    val maSellCount: Int,
    val oscBuyCount: Int,
    val oscNeutralCount: Int,
    val oscSellCount: Int,
    val movingAverageRows: List<IndicatorSignalRow>,
    val oscillatorRows: List<IndicatorSignalRow>,
    val calculatedAtMillis: Long
)
