package com.example.domain.model

enum class AssetClass(val label: String) {
    CRYPTO("Crypto"),
    FOREX("Forex"),
    METALS("Metals"),
    INDICES("Indices"),
    STOCKS("Stocks"),
    COMMODITIES("Commodities")
}

enum class MarketStatus(val label: String) {
    OPEN("Open"),
    CLOSED("Closed"),
    TWENTY_FOUR_SEVEN("24/7 Live"),
    UNAVAILABLE("Unavailable")
}

enum class FeedLatency(val badge: String) {
    LIVE_WS("LIVE WS"),
    REALTIME("REAL-TIME"),
    DELAYED("DELAYED"),
    EOD("EOD"),
    CACHED("CACHED"),
    UNAVAILABLE("OFFLINE")
}

enum class DataProviderId(val displayName: String) {
    BINANCE("Binance Public"),
    YAHOO_FINANCE("Yahoo Finance"),
    FRANKFURTER("Frankfurter ECB"),
    CACHE("Local Cache")
}

data class Instrument(
    val symbol: String,
    val displayName: String,
    val assetClass: AssetClass,
    val exchange: String,
    val quoteCurrency: String = "USD",
    val decimals: Int = 2,
    val contractSize: Double = 1.0,
    val tickSize: Double = 0.01,
    val primaryProvider: DataProviderId,
    val binanceSymbol: String? = null,
    val yahooSymbol: String? = null,
    val frankfurterBase: String? = null,
    val frankfurterQuote: String? = null
)

data class Candle(
    val timestampMillis: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

data class Quote(
    val symbol: String,
    val price: Double,
    val change: Double,
    val changePercent: Double,
    val high24h: Double,
    val low24h: Double,
    val volume24h: Double,
    val provider: DataProviderId,
    val latency: FeedLatency,
    val marketStatus: MarketStatus,
    val lastUpdatedMillis: Long,
    val errorMessage: String? = null
)

enum class Timeframe(
    val code: String,
    val label: String,
    val binanceInterval: String,
    val yahooInterval: String,
    val yahooRange: String,
    val durationMillis: Long
) {
    M1("1m", "1m", "1m", "1m", "1d", 60_000L),
    M3("3m", "3m", "3m", "2m", "5d", 180_000L),
    M5("5m", "5m", "5m", "5m", "5d", 300_000L),
    M15("15m", "15m", "15m", "15m", "1mo", 900_000L),
    M30("30m", "30m", "30m", "30m", "1mo", 1_800_000L),
    M45("45m", "45m", "30m", "30m", "1mo", 2_700_000L),
    H1("1h", "1H", "1h", "60m", "3mo", 3_600_000L),
    H2("2h", "2H", "2h", "60m", "3mo", 7_200_000L),
    H4("4h", "4H", "4h", "60m", "6mo", 14_400_000L),
    D1("1d", "1D", "1d", "1d", "1y", 86_400_000L),
    W1("1w", "1W", "1w", "1wk", "5y", 604_800_000L),
    MN1("1M", "1M", "1M", "1mo", "10y", 2_592_000_000L);

    companion object {
        fun fromCode(code: String): Timeframe =
            entries.firstOrNull { it.code == code } ?: H1
    }
}

enum class ChartType(val label: String) {
    CANDLESTICK("Candles"),
    HEIKIN_ASHI("Heikin Ashi"),
    OHLC_BARS("OHLC Bars"),
    LINE("Line"),
    AREA("Area"),
    BASELINE("Baseline"),
    HOLLOW_CANDLES("Hollow");

    companion object {
        fun fromName(raw: String): ChartType =
            entries.firstOrNull { it.name == raw } ?: CANDLESTICK
    }
}

enum class ChartLayoutMode(val label: String, val paneCount: Int) {
    SINGLE("1x1", 1),
    DUAL("2x1", 2),
    QUAD("2x2", 4)
}

data class NewsArticle(
    val id: String,
    val headline: String,
    val summary: String,
    val source: String,
    val url: String,
    val category: String,
    val publishedAtMillis: Long,
    val relatedSymbols: List<String>
)

enum class ImpactLevel(val label: String) {
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low")
}

data class EconomicEvent(
    val id: String,
    val title: String,
    val country: String,
    val currency: String,
    val impact: ImpactLevel,
    val timestampMillis: Long,
    val forecast: String,
    val previous: String,
    val actual: String,
    val source: String
)

data class ProviderDiagnostic(
    val provider: DataProviderId,
    val connected: Boolean,
    val latencyMs: Long,
    val rateLimitNote: String,
    val lastSyncMillis: Long,
    val lastError: String? = null
)

object InstrumentCatalog {
    val defaultWatchlistSymbols = listOf(
        "XAUUSD", "XAGUSD", "EURUSD", "GBPUSD", "USDJPY",
        "BTCUSD", "ETHUSD", "NAS100", "US30", "SPX500"
    )

    val all: List<Instrument> = listOf(
        // METALS
        Instrument("XAUUSD", "Gold Spot / USD", AssetClass.METALS, "COMEX", "USD", 2, 100.0, 0.01, DataProviderId.YAHOO_FINANCE, binanceSymbol = "PAXGUSDT", yahooSymbol = "GC=F"),
        Instrument("XAGUSD", "Silver Spot / USD", AssetClass.METALS, "COMEX", "USD", 3, 5000.0, 0.005, DataProviderId.YAHOO_FINANCE, yahooSymbol = "SI=F"),
        // FOREX
        Instrument("EURUSD", "Euro / US Dollar", AssetClass.FOREX, "FX", "USD", 5, 100000.0, 0.0001, DataProviderId.YAHOO_FINANCE, yahooSymbol = "EURUSD=X", frankfurterBase = "EUR", frankfurterQuote = "USD"),
        Instrument("GBPUSD", "British Pound / USD", AssetClass.FOREX, "FX", "USD", 5, 100000.0, 0.0001, DataProviderId.YAHOO_FINANCE, yahooSymbol = "GBPUSD=X", frankfurterBase = "GBP", frankfurterQuote = "USD"),
        Instrument("USDJPY", "US Dollar / Japanese Yen", AssetClass.FOREX, "FX", "JPY", 3, 100000.0, 0.01, DataProviderId.YAHOO_FINANCE, yahooSymbol = "USDJPY=X", frankfurterBase = "USD", frankfurterQuote = "JPY"),
        Instrument("AUDUSD", "Australian Dollar / USD", AssetClass.FOREX, "FX", "USD", 5, 100000.0, 0.0001, DataProviderId.YAHOO_FINANCE, yahooSymbol = "AUDUSD=X", frankfurterBase = "AUD", frankfurterQuote = "USD"),
        Instrument("NZDUSD", "New Zealand Dollar / USD", AssetClass.FOREX, "FX", "USD", 5, 100000.0, 0.0001, DataProviderId.YAHOO_FINANCE, yahooSymbol = "NZDUSD=X", frankfurterBase = "NZD", frankfurterQuote = "USD"),
        Instrument("USDCAD", "US Dollar / Canadian Dollar", AssetClass.FOREX, "FX", "CAD", 5, 100000.0, 0.0001, DataProviderId.YAHOO_FINANCE, yahooSymbol = "USDCAD=X", frankfurterBase = "USD", frankfurterQuote = "CAD"),
        Instrument("USDCHF", "US Dollar / Swiss Franc", AssetClass.FOREX, "FX", "CHF", 5, 100000.0, 0.0001, DataProviderId.YAHOO_FINANCE, yahooSymbol = "USDCHF=X", frankfurterBase = "USD", frankfurterQuote = "CHF"),
        // CRYPTO (Live Binance WebSocket + REST)
        Instrument("BTCUSD", "Bitcoin / USD", AssetClass.CRYPTO, "Binance", "USD", 2, 1.0, 0.01, DataProviderId.BINANCE, binanceSymbol = "BTCUSDT", yahooSymbol = "BTC-USD"),
        Instrument("ETHUSD", "Ethereum / USD", AssetClass.CRYPTO, "Binance", "USD", 2, 1.0, 0.01, DataProviderId.BINANCE, binanceSymbol = "ETHUSDT", yahooSymbol = "ETH-USD"),
        Instrument("BNBUSD", "BNB / USD", AssetClass.CRYPTO, "Binance", "USD", 2, 1.0, 0.01, DataProviderId.BINANCE, binanceSymbol = "BNBUSDT", yahooSymbol = "BNB-USD"),
        Instrument("SOLUSD", "Solana / USD", AssetClass.CRYPTO, "Binance", "USD", 2, 1.0, 0.01, DataProviderId.BINANCE, binanceSymbol = "SOLUSDT", yahooSymbol = "SOL-USD"),
        Instrument("XRPUSD", "XRP / USD", AssetClass.CRYPTO, "Binance", "USD", 4, 1.0, 0.0001, DataProviderId.BINANCE, binanceSymbol = "XRPUSDT", yahooSymbol = "XRP-USD"),
        Instrument("ADAUSD", "Cardano / USD", AssetClass.CRYPTO, "Binance", "USD", 4, 1.0, 0.0001, DataProviderId.BINANCE, binanceSymbol = "ADAUSDT", yahooSymbol = "ADA-USD"),
        Instrument("AVAXUSD", "Avalanche / USD", AssetClass.CRYPTO, "Binance", "USD", 2, 1.0, 0.01, DataProviderId.BINANCE, binanceSymbol = "AVAXUSDT", yahooSymbol = "AVAX-USD"),
        Instrument("LINKUSD", "Chainlink / USD", AssetClass.CRYPTO, "Binance", "USD", 3, 1.0, 0.001, DataProviderId.BINANCE, binanceSymbol = "LINKUSDT", yahooSymbol = "LINK-USD"),
        // INDICES
        Instrument("NAS100", "Nasdaq 100 Index", AssetClass.INDICES, "NASDAQ", "USD", 2, 1.0, 0.25, DataProviderId.YAHOO_FINANCE, yahooSymbol = "^NDX"),
        Instrument("US30", "Dow Jones Industrial 30", AssetClass.INDICES, "NYSE", "USD", 2, 1.0, 1.0, DataProviderId.YAHOO_FINANCE, yahooSymbol = "^DJI"),
        Instrument("SPX500", "S&P 500 Index", AssetClass.INDICES, "NYSE", "USD", 2, 1.0, 0.25, DataProviderId.YAHOO_FINANCE, yahooSymbol = "^GSPC"),
        Instrument("GER40", "DAX 40 Index", AssetClass.INDICES, "XETRA", "EUR", 2, 1.0, 0.5, DataProviderId.YAHOO_FINANCE, yahooSymbol = "^GDAXI"),
        Instrument("NIFTY50", "Nifty 50 Index", AssetClass.INDICES, "NSE", "INR", 2, 1.0, 0.05, DataProviderId.YAHOO_FINANCE, yahooSymbol = "^NSEI"),
        // US STOCKS
        Instrument("AAPL", "Apple Inc.", AssetClass.STOCKS, "NASDAQ", "USD", 2, 1.0, 0.01, DataProviderId.YAHOO_FINANCE, yahooSymbol = "AAPL"),
        Instrument("MSFT", "Microsoft Corp.", AssetClass.STOCKS, "NASDAQ", "USD", 2, 1.0, 0.01, DataProviderId.YAHOO_FINANCE, yahooSymbol = "MSFT"),
        Instrument("NVDA", "NVIDIA Corp.", AssetClass.STOCKS, "NASDAQ", "USD", 2, 1.0, 0.01, DataProviderId.YAHOO_FINANCE, yahooSymbol = "NVDA"),
        Instrument("TSLA", "Tesla Inc.", AssetClass.STOCKS, "NASDAQ", "USD", 2, 1.0, 0.01, DataProviderId.YAHOO_FINANCE, yahooSymbol = "TSLA"),
        Instrument("GOOGL", "Alphabet Inc.", AssetClass.STOCKS, "NASDAQ", "USD", 2, 1.0, 0.01, DataProviderId.YAHOO_FINANCE, yahooSymbol = "GOOGL"),
        Instrument("AMZN", "Amazon.com Inc.", AssetClass.STOCKS, "NASDAQ", "USD", 2, 1.0, 0.01, DataProviderId.YAHOO_FINANCE, yahooSymbol = "AMZN"),
        // INDIAN STOCKS (NSE / BSE)
        Instrument("RELIANCE", "Reliance Industries", AssetClass.STOCKS, "NSE", "INR", 2, 1.0, 0.05, DataProviderId.YAHOO_FINANCE, yahooSymbol = "RELIANCE.NS"),
        Instrument("TCS", "Tata Consultancy Svcs", AssetClass.STOCKS, "NSE", "INR", 2, 1.0, 0.05, DataProviderId.YAHOO_FINANCE, yahooSymbol = "TCS.NS"),
        Instrument("INFY", "Infosys Ltd", AssetClass.STOCKS, "NSE", "INR", 2, 1.0, 0.05, DataProviderId.YAHOO_FINANCE, yahooSymbol = "INFY.NS"),
        Instrument("HDFCBANK", "HDFC Bank Ltd", AssetClass.STOCKS, "NSE", "INR", 2, 1.0, 0.05, DataProviderId.YAHOO_FINANCE, yahooSymbol = "HDFCBANK.NS"),
        Instrument("ICICIBANK", "ICICI Bank Ltd", AssetClass.STOCKS, "BSE", "INR", 2, 1.0, 0.05, DataProviderId.YAHOO_FINANCE, yahooSymbol = "ICICIBANK.BO"),
        // COMMODITIES
        Instrument("USOIL", "WTI Crude Oil", AssetClass.COMMODITIES, "NYMEX", "USD", 2, 1000.0, 0.01, DataProviderId.YAHOO_FINANCE, yahooSymbol = "CL=F"),
        Instrument("NATGAS", "Natural Gas Futures", AssetClass.COMMODITIES, "NYMEX", "USD", 3, 10000.0, 0.001, DataProviderId.YAHOO_FINANCE, yahooSymbol = "NG=F")
    )

    private val bySymbol: Map<String, Instrument> = all.associateBy { it.symbol.uppercase() }

    fun find(symbol: String): Instrument {
        val key = symbol.trim().uppercase()
        return bySymbol[key] ?: Instrument(
            symbol = key,
            displayName = key,
            assetClass = AssetClass.STOCKS,
            exchange = "GLOBAL",
            quoteCurrency = "USD",
            decimals = 2,
            contractSize = 1.0,
            tickSize = 0.01,
            primaryProvider = DataProviderId.YAHOO_FINANCE,
            yahooSymbol = key
        )
    }

    fun search(query: String, assetClass: AssetClass? = null): List<Instrument> {
        val q = query.trim().lowercase()
        val base = if (assetClass == null) all else all.filter { it.assetClass == assetClass }
        if (q.isEmpty()) return base
        return base.filter {
            it.symbol.lowercase().contains(q) ||
                it.displayName.lowercase().contains(q) ||
                it.exchange.lowercase().contains(q)
        }
    }
}
