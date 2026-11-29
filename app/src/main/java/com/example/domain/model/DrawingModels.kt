package com.example.domain.model

enum class DrawingToolType(
    val label: String,
    val shortLabel: String,
    val requiresTwoPoints: Boolean
) {
    HORIZONTAL_LINE("Horizontal Line", "H-Line", false),
    VERTICAL_LINE("Vertical Line", "V-Line", false),
    TRENDLINE("Trendline", "Trend", true),
    RAY("Ray", "Ray", true),
    EXTENDED_LINE("Extended Line", "Extend", true),
    PARALLEL_CHANNEL("Parallel Channel", "Channel", true),
    FIB_RETRACEMENT("Fibonacci Retracement", "Fib Ret", true),
    FIB_EXTENSION("Fibonacci Extension", "Fib Ext", true),
    RECTANGLE("Rectangle", "Rect", true),
    CIRCLE("Circle", "Circle", true),
    TEXT("Text Annotation", "Text", false),
    ARROW("Arrow", "Arrow", true),
    LONG_POSITION("Long Position Tool", "Long", true),
    SHORT_POSITION("Short Position Tool", "Short", true),
    SR_ZONE("Support / Resistance Zone", "S/R Zone", true),
    PRICE_RANGE("Price Range Measure", "Price Δ", true),
    DATE_RANGE("Date Range Measure", "Time Δ", true);

    companion object {
        fun fromName(raw: String): DrawingToolType =
            entries.firstOrNull { it.name == raw } ?: TRENDLINE
    }
}

data class ChartDrawing(
    val id: String,
    val symbol: String,
    val toolType: DrawingToolType,
    val startTime: Long,
    val startPrice: Double,
    val endTime: Long,
    val endPrice: Double,
    val colorHex: String = "#2962FF",
    val strokeWidth: Float = 2f,
    val label: String = "",
    val locked: Boolean = false,
    val visible: Boolean = true,
    val stopLossPrice: Double? = null,
    val takeProfitPrice: Double? = null
)
