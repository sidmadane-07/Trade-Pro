package com.example.data.market

import com.example.data.local.CandleDao
import com.example.data.local.CandleEntity
import com.example.domain.model.AssetClass
import com.example.domain.model.Candle
import com.example.domain.model.DataProviderId
import com.example.domain.model.EconomicEvent
import com.example.domain.model.FeedLatency
import com.example.domain.model.Instrument
import com.example.domain.model.InstrumentCatalog
import com.example.domain.model.MarketStatus
import com.example.domain.model.NewsArticle
import com.example.domain.model.ProviderDiagnostic
import com.example.domain.model.Quote
import com.example.domain.model.Timeframe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

data class CandleLoadResult(
    val candles: List<Candle>,
    val provider: DataProviderId,
    val latency: FeedLatency,
    val error: String? = null
)

class MarketRepository(
    private val candleDao: CandleDao,
    private val binanceAdapter: BinanceMarketAdapter = BinanceMarketAdapter(SharedHttpClient.instance),
    private val yahooAdapter: YahooFinanceAdapter = YahooFinanceAdapter(SharedHttpClient.instance),
    private val frankfurterAdapter: FrankfurterForexAdapter = FrankfurterForexAdapter(SharedHttpClient.instance),
    private val newsAndCalendarService: MarketNewsAndCalendarService = MarketNewsAndCalendarService(SharedHttpClient.instance)
) {
    private val _quotes = MutableStateFlow<Map<String, Quote>>(emptyMap())
    val quotes: StateFlow<Map<String, Quote>> = _quotes.asStateFlow()

    private val _diagnostics = MutableStateFlow(
        mapOf(
            DataProviderId.BINANCE to ProviderDiagnostic(
                DataProviderId.BINANCE, false, 0L, "Public REST + Live WebSocket (No API Key)", 0L
            ),
            DataProviderId.YAHOO_FINANCE to ProviderDiagnostic(
                DataProviderId.YAHOO_FINANCE, false, 0L, "Public Chart Endpoint (Delayed Quotes)", 0L
            ),
            DataProviderId.FRANKFURTER to ProviderDiagnostic(
                DataProviderId.FRANKFURTER, false, 0L, "ECB Reference Rates (EOD FX Fallback)", 0L
            )
        )
    )
    val diagnostics: StateFlow<Map<DataProviderId, ProviderDiagnostic>> = _diagnostics.asStateFlow()

    fun startBinanceWebSocket() {
        val cryptoInstruments = InstrumentCatalog.all.filter { it.binanceSymbol != null }
        binanceAdapter.startLiveStream(
            instruments = cryptoInstruments,
            onQuoteUpdate = { quote ->
                _quotes.update { current -> current + (quote.symbol to quote) }
                updateDiag(DataProviderId.BINANCE, connected = true, latencyMs = 25L, error = null)
            },
            onStatusChanged = { connected, error ->
                updateDiag(DataProviderId.BINANCE, connected = connected, latencyMs = if (connected) 35L else 0L, error = error)
            }
        )
    }

    fun stopLiveStreams() {
        binanceAdapter.stopLiveStream()
    }

    suspend fun refreshQuotes(symbols: List<String>) = coroutineScope {
        val instruments = symbols.distinct().map { InstrumentCatalog.find(it) }
        val binanceOnes = instruments.filter { it.primaryProvider == DataProviderId.BINANCE }
        val yahooOnes = instruments.filter { it.primaryProvider != DataProviderId.BINANCE }

        val binanceJob = async(Dispatchers.IO) {
            if (binanceOnes.isNotEmpty()) {
                when (val res = binanceAdapter.fetch24hTickers(binanceOnes)) {
                    is MarketAdapterResult.Success -> {
                        _quotes.update { it + res.data }
                        updateDiag(DataProviderId.BINANCE, true, res.latencyMs, null)
                    }
                    is MarketAdapterResult.Failure -> {
                        updateDiag(DataProviderId.BINANCE, false, 0L, res.error)
                    }
                }
            }
        }

        val yahooJobs = yahooOnes.map { inst ->
            async(Dispatchers.IO) {
                when (val res = yahooAdapter.fetchCandlesAndQuote(inst, Timeframe.D1)) {
                    is MarketAdapterResult.Success -> {
                        res.data.second?.let { q ->
                            _quotes.update { it + (q.symbol to q) }
                        }
                        updateDiag(DataProviderId.YAHOO_FINANCE, true, res.latencyMs, null)
                    }
                    is MarketAdapterResult.Failure -> {
                        updateDiag(DataProviderId.YAHOO_FINANCE, false, 0L, res.error)
                        // Fallback for Forex pairs using ECB Frankfurter API
                        if (inst.assetClass == AssetClass.FOREX && inst.frankfurterBase != null) {
                            when (val fxRes = frankfurterAdapter.fetchDailySeries(inst)) {
                                is MarketAdapterResult.Success -> {
                                    fxRes.data.second?.let { q -> _quotes.update { it + (q.symbol to q) } }
                                    updateDiag(DataProviderId.FRANKFURTER, true, fxRes.latencyMs, null)
                                }
                                is MarketAdapterResult.Failure -> {
                                    updateDiag(DataProviderId.FRANKFURTER, false, 0L, fxRes.error)
                                }
                            }
                        } else if (inst.binanceSymbol != null) {
                            // E.g. XAUUSD fallback to PAXGUSDT gold-backed token only if Yahoo unavailable
                            when (val bRes = binanceAdapter.fetch24hTickers(listOf(inst))) {
                                is MarketAdapterResult.Success -> {
                                    bRes.data[inst.symbol]?.let { q ->
                                        _quotes.update { it + (q.symbol to q.copy(latency = FeedLatency.DELAYED)) }
                                    }
                                }
                                is MarketAdapterResult.Failure -> Unit
                            }
                        }
                    }
                }
            }
        }

        binanceJob.await()
        yahooJobs.awaitAll()
    }

    suspend fun loadCandles(symbol: String, timeframe: Timeframe): CandleLoadResult = withContext(Dispatchers.IO) {
        val inst = InstrumentCatalog.find(symbol)

        // 1. Primary live provider fetch
        if (inst.primaryProvider == DataProviderId.BINANCE && inst.binanceSymbol != null) {
            when (val res = binanceAdapter.fetchCandles(inst.binanceSymbol, timeframe, 220)) {
                is MarketAdapterResult.Success -> {
                    if (res.data.isNotEmpty()) {
                        cacheCandles(inst.symbol, timeframe.code, res.data)
                        updateQuoteFromCandles(inst, res.data, DataProviderId.BINANCE, FeedLatency.REALTIME)
                        updateDiag(DataProviderId.BINANCE, true, res.latencyMs, null)
                        return@withContext CandleLoadResult(res.data, DataProviderId.BINANCE, FeedLatency.REALTIME)
                    }
                }
                is MarketAdapterResult.Failure -> {
                    updateDiag(DataProviderId.BINANCE, false, 0L, res.error)
                }
            }
        }

        // 2. Yahoo Finance OHLCV fetch (Stocks, Metals, Forex, Indices, Commodities, or Crypto fallback)
        if (inst.yahooSymbol != null) {
            when (val res = yahooAdapter.fetchCandlesAndQuote(inst, timeframe)) {
                is MarketAdapterResult.Success -> {
                    val (candles, quote) = res.data
                    if (candles.isNotEmpty()) {
                        cacheCandles(inst.symbol, timeframe.code, candles)
                        if (quote != null) {
                            _quotes.update { it + (quote.symbol to quote) }
                        }
                        updateDiag(DataProviderId.YAHOO_FINANCE, true, res.latencyMs, null)
                        return@withContext CandleLoadResult(candles, DataProviderId.YAHOO_FINANCE, FeedLatency.DELAYED)
                    }
                }
                is MarketAdapterResult.Failure -> {
                    updateDiag(DataProviderId.YAHOO_FINANCE, false, 0L, res.error)
                }
            }
        }

        // 3. Frankfurter ECB fallback for Forex
        if (inst.frankfurterBase != null) {
            when (val fxRes = frankfurterAdapter.fetchDailySeries(inst)) {
                is MarketAdapterResult.Success -> {
                    val (candles, quote) = fxRes.data
                    if (candles.isNotEmpty()) {
                        cacheCandles(inst.symbol, timeframe.code, candles)
                        if (quote != null) _quotes.update { it + (quote.symbol to quote) }
                        updateDiag(DataProviderId.FRANKFURTER, true, fxRes.latencyMs, null)
                        return@withContext CandleLoadResult(candles, DataProviderId.FRANKFURTER, FeedLatency.EOD)
                    }
                }
                is MarketAdapterResult.Failure -> {
                    updateDiag(DataProviderId.FRANKFURTER, false, 0L, fxRes.error)
                }
            }
        }

        // 4. Room offline cache fallback (honestly labeled as CACHED)
        val cached = candleDao.getCandles(inst.symbol, timeframe.code).map { it.toDomain() }
        if (cached.isNotEmpty()) {
            return@withContext CandleLoadResult(
                candles = cached,
                provider = DataProviderId.CACHE,
                latency = FeedLatency.CACHED,
                error = "Live feed unreachable — showing locally cached candles"
            )
        }

        CandleLoadResult(
            candles = emptyList(),
            provider = inst.primaryProvider,
            latency = FeedLatency.UNAVAILABLE,
            error = "Market data unavailable for ${inst.symbol} (${timeframe.label}). Check internet connection or switch timeframe."
        )
    }

    suspend fun fetchNews(): Result<List<NewsArticle>> = newsAndCalendarService.fetchLiveNews()

    suspend fun fetchEconomicCalendar(): Result<List<EconomicEvent>> = newsAndCalendarService.fetchEconomicCalendar()

    private suspend fun cacheCandles(symbol: String, timeframeCode: String, candles: List<Candle>) {
        runCatching {
            val now = System.currentTimeMillis()
            candleDao.deleteSeries(symbol, timeframeCode)
            candleDao.insertAll(
                candles.map {
                    CandleEntity(
                        symbol = symbol,
                        timeframe = timeframeCode,
                        timestampMillis = it.timestampMillis,
                        open = it.open,
                        high = it.high,
                        low = it.low,
                        close = it.close,
                        volume = it.volume,
                        cachedAtMillis = now
                    )
                }
            )
        }
    }

    private fun updateQuoteFromCandles(
        inst: Instrument,
        candles: List<Candle>,
        provider: DataProviderId,
        latency: FeedLatency
    ) {
        if (candles.size < 2 || _quotes.value.containsKey(inst.symbol)) return
        val last = candles.last()
        val prev = candles[candles.size - 2]
        val chg = last.close - prev.close
        val pct = if (prev.close > 0) (chg / prev.close) * 100.0 else 0.0
        _quotes.update { current ->
            current + (inst.symbol to Quote(
                symbol = inst.symbol,
                price = last.close,
                change = chg,
                changePercent = pct,
                high24h = candles.takeLast(24).maxOf { it.high },
                low24h = candles.takeLast(24).minOf { it.low },
                volume24h = last.volume,
                provider = provider,
                latency = latency,
                marketStatus = if (inst.assetClass == AssetClass.CRYPTO) MarketStatus.TWENTY_FOUR_SEVEN else MarketStatus.OPEN,
                lastUpdatedMillis = System.currentTimeMillis()
            ))
        }
    }

    private fun updateDiag(provider: DataProviderId, connected: Boolean, latencyMs: Long, error: String?) {
        _diagnostics.update { map ->
            val prev = map[provider] ?: ProviderDiagnostic(provider, connected, latencyMs, "", System.currentTimeMillis())
            map + (provider to prev.copy(
                connected = connected,
                latencyMs = if (latencyMs > 0) latencyMs else prev.latencyMs,
                lastSyncMillis = System.currentTimeMillis(),
                lastError = error
            ))
        }
    }
}
