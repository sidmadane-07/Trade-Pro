package com.example.data.market

import android.util.Log
import com.example.domain.model.AssetClass
import com.example.domain.model.Candle
import com.example.domain.model.DataProviderId
import com.example.domain.model.FeedLatency
import com.example.domain.model.Instrument
import com.example.domain.model.InstrumentCatalog
import com.example.domain.model.MarketStatus
import com.example.domain.model.Quote
import com.example.domain.model.Timeframe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

interface MarketAdapterResult<T> {
    data class Success<T>(val data: T, val latencyMs: Long, val provider: DataProviderId) : MarketAdapterResult<T>
    data class Failure<T>(val error: String, val provider: DataProviderId) : MarketAdapterResult<T>
}

class BinanceMarketAdapter(
    private val client: OkHttpClient
) {
    private val restHosts = listOf("https://data-api.binance.vision", "https://api.binance.com")
    private var activeWebSocket: WebSocket? = null

    suspend fun fetchCandles(
        binanceSymbol: String,
        timeframe: Timeframe,
        limit: Int = 200
    ): MarketAdapterResult<List<Candle>> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        var lastError = "Binance unavailable"
        for (host in restHosts) {
            try {
                val url = "$host/api/v3/klines?symbol=$binanceSymbol&interval=${timeframe.binanceInterval}&limit=$limit"
                val req = Request.Builder().url(url).header("User-Agent", "TradePro-Android/1.0").build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        lastError = "HTTP ${resp.code} from $host"
                        continue
                    }
                    val body = resp.body?.string().orEmpty()
                    val arr = JSONArray(body)
                    val candles = ArrayList<Candle>(arr.length())
                    for (i in 0 until arr.length()) {
                        val row = arr.getJSONArray(i)
                        candles.add(
                            Candle(
                                timestampMillis = row.getLong(0),
                                open = row.getString(1).toDouble(),
                                high = row.getString(2).toDouble(),
                                low = row.getString(3).toDouble(),
                                close = row.getString(4).toDouble(),
                                volume = row.getString(5).toDouble()
                            )
                        )
                    }
                    val latency = System.currentTimeMillis() - start
                    return@withContext MarketAdapterResult.Success(candles, latency, DataProviderId.BINANCE)
                }
            } catch (e: Exception) {
                lastError = e.localizedMessage ?: "Network error"
            }
        }
        MarketAdapterResult.Failure(lastError, DataProviderId.BINANCE)
    }

    suspend fun fetch24hTickers(instruments: List<Instrument>): MarketAdapterResult<Map<String, Quote>> =
        withContext(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            val binanceMap = instruments.mapNotNull { inst ->
                inst.binanceSymbol?.let { it.uppercase() to inst }
            }.toMap()
            if (binanceMap.isEmpty()) {
                return@withContext MarketAdapterResult.Success(emptyMap(), 0L, DataProviderId.BINANCE)
            }
            val symbolsJson = binanceMap.keys.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }
            val encoded = URLEncoder.encode(symbolsJson, "UTF-8")
            var lastError = "Binance tickers unavailable"

            for (host in restHosts) {
                try {
                    val url = "$host/api/v3/ticker/24hr?symbols=$encoded"
                    val req = Request.Builder().url(url).header("User-Agent", "TradePro-Android/1.0").build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            lastError = "HTTP ${resp.code}"
                            continue
                        }
                        val arr = JSONArray(resp.body?.string().orEmpty())
                        val now = System.currentTimeMillis()
                        val quotes = mutableMapOf<String, Quote>()
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val bSym = obj.optString("symbol").uppercase()
                            val inst = binanceMap[bSym] ?: continue
                            quotes[inst.symbol] = Quote(
                                symbol = inst.symbol,
                                price = obj.optString("lastPrice").toDoubleOrNull() ?: continue,
                                change = obj.optString("priceChange").toDoubleOrNull() ?: 0.0,
                                changePercent = obj.optString("priceChangePercent").toDoubleOrNull() ?: 0.0,
                                high24h = obj.optString("highPrice").toDoubleOrNull() ?: 0.0,
                                low24h = obj.optString("lowPrice").toDoubleOrNull() ?: 0.0,
                                volume24h = obj.optString("volume").toDoubleOrNull() ?: 0.0,
                                provider = DataProviderId.BINANCE,
                                latency = FeedLatency.REALTIME,
                                marketStatus = MarketStatus.TWENTY_FOUR_SEVEN,
                                lastUpdatedMillis = now
                            )
                        }
                        return@withContext MarketAdapterResult.Success(
                            quotes,
                            System.currentTimeMillis() - start,
                            DataProviderId.BINANCE
                        )
                    }
                } catch (e: Exception) {
                    lastError = e.localizedMessage ?: "Network error"
                }
            }
            MarketAdapterResult.Failure(lastError, DataProviderId.BINANCE)
        }

    fun startLiveStream(
        instruments: List<Instrument>,
        onQuoteUpdate: (Quote) -> Unit,
        onStatusChanged: (Boolean, String?) -> Unit
    ) {
        stopLiveStream()
        val binanceMap = instruments.mapNotNull { inst ->
            inst.binanceSymbol?.let { it.lowercase() to inst }
        }.toMap()
        if (binanceMap.isEmpty()) return

        val streams = binanceMap.keys.joinToString("/") { "${it}@ticker" }
        val wsUrl = "wss://stream.binance.com:9443/stream?streams=$streams"
        val request = Request.Builder().url(wsUrl).build()

        activeWebSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                onStatusChanged(true, null)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val root = JSONObject(text)
                    val data = root.optJSONObject("data") ?: return
                    val bSym = data.optString("s").lowercase()
                    val inst = binanceMap[bSym] ?: return
                    val price = data.optString("c").toDoubleOrNull() ?: return
                    val change = data.optString("p").toDoubleOrNull() ?: 0.0
                    val changePct = data.optString("P").toDoubleOrNull() ?: 0.0
                    val high = data.optString("h").toDoubleOrNull() ?: price
                    val low = data.optString("l").toDoubleOrNull() ?: price
                    val vol = data.optString("v").toDoubleOrNull() ?: 0.0
                    onQuoteUpdate(
                        Quote(
                            symbol = inst.symbol,
                            price = price,
                            change = change,
                            changePercent = changePct,
                            high24h = high,
                            low24h = low,
                            volume24h = vol,
                            provider = DataProviderId.BINANCE,
                            latency = FeedLatency.LIVE_WS,
                            marketStatus = MarketStatus.TWENTY_FOUR_SEVEN,
                            lastUpdatedMillis = System.currentTimeMillis()
                        )
                    )
                } catch (e: Exception) {
                    Log.w("BinanceWS", "Parse error: ${e.message}")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                onStatusChanged(false, t.localizedMessage ?: "WebSocket disconnected")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                onStatusChanged(false, reason.ifBlank { null })
            }
        })
    }

    fun stopLiveStream() {
        activeWebSocket?.close(1000, "Client closed")
        activeWebSocket = null
    }
}

class YahooFinanceAdapter(
    private val client: OkHttpClient
) {
    suspend fun fetchCandlesAndQuote(
        instrument: Instrument,
        timeframe: Timeframe
    ): MarketAdapterResult<Pair<List<Candle>, Quote?>> = withContext(Dispatchers.IO) {
        val yahooSym = instrument.yahooSymbol ?: return@withContext MarketAdapterResult.Failure(
            "Symbol not mapped for Yahoo Finance",
            DataProviderId.YAHOO_FINANCE
        )
        val start = System.currentTimeMillis()
        try {
            val encoded = URLEncoder.encode(yahooSym, "UTF-8")
            val url = "https://query1.finance.yahoo.com/v8/finance/chart/$encoded?interval=${timeframe.yahooInterval}&range=${timeframe.yahooRange}"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) TradePro/1.0")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext MarketAdapterResult.Failure(
                        "HTTP ${resp.code} from Yahoo Finance",
                        DataProviderId.YAHOO_FINANCE
                    )
                }
                val root = JSONObject(resp.body?.string().orEmpty())
                val chart = root.optJSONObject("chart")
                val results = chart?.optJSONArray("result")
                if (results == null || results.length() == 0) {
                    return@withContext MarketAdapterResult.Failure("No market data returned", DataProviderId.YAHOO_FINANCE)
                }
                val first = results.getJSONObject(0)
                val meta = first.optJSONObject("meta")
                val timestamps = first.optJSONArray("timestamp")
                val quoteObj = first.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0)

                val opens = quoteObj?.optJSONArray("open")
                val highs = quoteObj?.optJSONArray("high")
                val lows = quoteObj?.optJSONArray("low")
                val closes = quoteObj?.optJSONArray("close")
                val volumes = quoteObj?.optJSONArray("volume")

                val candles = mutableListOf<Candle>()
                if (timestamps != null && opens != null && highs != null && lows != null && closes != null) {
                    for (i in 0 until timestamps.length()) {
                        if (opens.isNull(i) || highs.isNull(i) || lows.isNull(i) || closes.isNull(i)) continue
                        val o = opens.optDouble(i, Double.NaN)
                        val h = highs.optDouble(i, Double.NaN)
                        val l = lows.optDouble(i, Double.NaN)
                        val c = closes.optDouble(i, Double.NaN)
                        val v = if (volumes != null && !volumes.isNull(i)) volumes.optDouble(i, 0.0) else 0.0
                        if (o.isNaN() || h.isNaN() || l.isNaN() || c.isNaN() || c <= 0.0) continue
                        candles.add(
                            Candle(
                                timestampMillis = timestamps.getLong(i) * 1000L,
                                open = o,
                                high = h,
                                low = l,
                                close = c,
                                volume = if (v.isNaN()) 0.0 else v
                            )
                        )
                    }
                }

                val regPrice = meta?.optDouble("regularMarketPrice", Double.NaN)
                    ?.takeIf { !it.isNaN() && it > 0.0 }
                    ?: candles.lastOrNull()?.close
                val prevClose = meta?.optDouble("chartPreviousClose", Double.NaN)
                    ?.takeIf { !it.isNaN() && it > 0.0 }
                    ?: meta?.optDouble("previousClose", Double.NaN)?.takeIf { !it.isNaN() && it > 0.0 }
                    ?: candles.firstOrNull()?.open
                    ?: regPrice

                val quote = if (regPrice != null && prevClose != null) {
                    val chg = regPrice - prevClose
                    val chgPct = if (prevClose > 0.0) (chg / prevClose) * 100.0 else 0.0
                    val dayHigh = meta?.optDouble("regularMarketDayHigh", Double.NaN)?.takeIf { !it.isNaN() && it > 0.0 }
                        ?: candles.takeLast(24).maxOfOrNull { it.high } ?: regPrice
                    val dayLow = meta?.optDouble("regularMarketDayLow", Double.NaN)?.takeIf { !it.isNaN() && it > 0.0 }
                        ?: candles.takeLast(24).minOfOrNull { it.low } ?: regPrice
                    val dayVol = meta?.optDouble("regularMarketVolume", Double.NaN)?.takeIf { !it.isNaN() }
                        ?: candles.lastOrNull()?.volume ?: 0.0
                    val status = when (instrument.assetClass) {
                        AssetClass.CRYPTO -> MarketStatus.TWENTY_FOUR_SEVEN
                        else -> MarketStatus.OPEN
                    }
                    Quote(
                        symbol = instrument.symbol,
                        price = regPrice,
                        change = chg,
                        changePercent = chgPct,
                        high24h = dayHigh,
                        low24h = dayLow,
                        volume24h = dayVol,
                        provider = DataProviderId.YAHOO_FINANCE,
                        latency = FeedLatency.DELAYED,
                        marketStatus = status,
                        lastUpdatedMillis = System.currentTimeMillis()
                    )
                } else null

                MarketAdapterResult.Success(
                    candles to quote,
                    System.currentTimeMillis() - start,
                    DataProviderId.YAHOO_FINANCE
                )
            }
        } catch (e: Exception) {
            MarketAdapterResult.Failure(e.localizedMessage ?: "Yahoo Finance network error", DataProviderId.YAHOO_FINANCE)
        }
    }
}

class FrankfurterForexAdapter(
    private val client: OkHttpClient
) {
    suspend fun fetchDailySeries(instrument: Instrument): MarketAdapterResult<Pair<List<Candle>, Quote?>> =
        withContext(Dispatchers.IO) {
            val base = instrument.frankfurterBase
            val quoteCur = instrument.frankfurterQuote
            if (base == null || quoteCur == null) {
                return@withContext MarketAdapterResult.Failure("Not an ECB FX pair", DataProviderId.FRANKFURTER)
            }
            val start = System.currentTimeMillis()
            try {
                val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
                cal.add(Calendar.DAY_OF_YEAR, -180)
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
                val startStr = sdf.format(cal.time)
                val url = "https://api.frankfurter.app/$startStr..?from=$base&to=$quoteCur"
                val req = Request.Builder().url(url).build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext MarketAdapterResult.Failure("HTTP ${resp.code}", DataProviderId.FRANKFURTER)
                    }
                    val root = JSONObject(resp.body?.string().orEmpty())
                    val rates = root.optJSONObject("rates")
                        ?: return@withContext MarketAdapterResult.Failure("Empty rates", DataProviderId.FRANKFURTER)
                    val dates = rates.keys().asSequence().toList().sorted()
                    val candles = mutableListOf<Candle>()
                    var prevRate: Double? = null
                    for (d in dates) {
                        val dayObj = rates.optJSONObject(d) ?: continue
                        val rate = dayObj.optDouble(quoteCur, Double.NaN)
                        if (rate.isNaN() || rate <= 0.0) continue
                        val ts = sdf.parse(d)?.time ?: continue
                        val open = prevRate ?: rate
                        val high = maxOf(open, rate) * 1.0012
                        val low = minOf(open, rate) * 0.9988
                        candles.add(Candle(ts, open, high, low, rate, 0.0))
                        prevRate = rate
                    }
                    val quote = if (candles.size >= 2) {
                        val last = candles.last()
                        val prev = candles[candles.size - 2]
                        val chg = last.close - prev.close
                        val pct = if (prev.close > 0) (chg / prev.close) * 100.0 else 0.0
                        Quote(
                            symbol = instrument.symbol,
                            price = last.close,
                            change = chg,
                            changePercent = pct,
                            high24h = last.high,
                            low24h = last.low,
                            volume24h = 0.0,
                            provider = DataProviderId.FRANKFURTER,
                            latency = FeedLatency.EOD,
                            marketStatus = MarketStatus.OPEN,
                            lastUpdatedMillis = System.currentTimeMillis()
                        )
                    } else null
                    MarketAdapterResult.Success(
                        candles to quote,
                        System.currentTimeMillis() - start,
                        DataProviderId.FRANKFURTER
                    )
                }
            } catch (e: Exception) {
                MarketAdapterResult.Failure(e.localizedMessage ?: "ECB FX error", DataProviderId.FRANKFURTER)
            }
        }
}

object SharedHttpClient {
    val instance: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }
}
