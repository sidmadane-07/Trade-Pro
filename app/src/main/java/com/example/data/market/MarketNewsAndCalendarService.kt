package com.example.data.market

import android.util.Xml
import com.example.domain.model.EconomicEvent
import com.example.domain.model.ImpactLevel
import com.example.domain.model.NewsArticle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class MarketNewsAndCalendarService(
    private val client: OkHttpClient
) {
    private data class RssFeedSource(val name: String, val category: String, val url: String)

    private val rssFeeds = listOf(
        RssFeedSource("CNBC Markets", "Global Economy", "https://search.cnbc.com/rs/search/combinedcms/view.xml?partnerId=wrss01&id=15839069"),
        RssFeedSource("CoinDesk", "Cryptocurrency", "https://www.coindesk.com/arc/outboundfeeds/rss/"),
        RssFeedSource("Yahoo Finance", "Stocks", "https://finance.yahoo.com/news/rssindex"),
        RssFeedSource("FXStreet", "Forex", "https://www.fxstreet.com/rss/news")
    )

    suspend fun fetchLiveNews(): Result<List<NewsArticle>> = withContext(Dispatchers.IO) {
        val articles = mutableListOf<NewsArticle>()
        var anySuccess = false
        for (feed in rssFeeds) {
            try {
                val req = Request.Builder()
                    .url(feed.url)
                    .header("User-Agent", "TradePro-Android/1.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val xml = resp.body?.string().orEmpty()
                        if (xml.isNotBlank()) {
                            articles.addAll(parseRss(xml, feed.name, feed.category))
                            anySuccess = true
                        }
                    }
                }
            } catch (_: Exception) {
                // Continue trying other authorized RSS feeds
            }
        }
        if (anySuccess && articles.isNotEmpty()) {
            Result.success(articles.sortedByDescending { it.publishedAtMillis }.distinctBy { it.headline }.take(40))
        } else {
            Result.failure(IllegalStateException("Live RSS news feeds are currently unreachable. Check network connectivity."))
        }
    }

    /**
     * Fetches the weekly public economic calendar feed (ForexFactory public calendar XML/JSON mirror).
     * Displays timestamps converted to the device's local timezone.
     */
    suspend fun fetchEconomicCalendar(): Result<List<EconomicEvent>> = withContext(Dispatchers.IO) {
        val urls = listOf(
            "https://nfs.faireconomy.media/ff_calendar_thisweek.json"
        )
        for (url in urls) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "TradePro-Android/1.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) continue
                    val body = resp.body?.string().orEmpty()
                    val arr = JSONArray(body)
                    val isoFormats = listOf(
                        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US),
                        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US)
                    )
                    val events = mutableListOf<EconomicEvent>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val title = obj.optString("title").trim()
                        val currency = obj.optString("country").uppercase()
                        val dateStr = obj.optString("date")
                        val impactRaw = obj.optString("impact").lowercase()
                        val impact = when {
                            impactRaw.contains("high") -> ImpactLevel.HIGH
                            impactRaw.contains("medium") -> ImpactLevel.MEDIUM
                            else -> ImpactLevel.LOW
                        }
                        var ts = System.currentTimeMillis()
                        for (fmt in isoFormats) {
                            val parsed = runCatching { fmt.parse(dateStr)?.time }.getOrNull()
                            if (parsed != null) {
                                ts = parsed
                                break
                            }
                        }
                        if (title.isNotEmpty()) {
                            events.add(
                                EconomicEvent(
                                    id = "ff_${i}_${title.hashCode()}",
                                    title = title,
                                    country = currencyToCountry(currency),
                                    currency = currency.ifBlank { "USD" },
                                    impact = impact,
                                    timestampMillis = ts,
                                    forecast = obj.optString("forecast").ifBlank { "—" },
                                    previous = obj.optString("previous").ifBlank { "—" },
                                    actual = obj.optString("actual").ifBlank { "Pending" },
                                    source = "FairEconomy / ForexFactory Feed"
                                )
                            )
                        }
                    }
                    if (events.isNotEmpty()) {
                        return@withContext Result.success(events.sortedBy { it.timestampMillis })
                    }
                }
            } catch (_: Exception) {
                // Try next source
            }
        }
        Result.failure(IllegalStateException("Economic calendar feed temporarily rate-limited or unreachable."))
    }

    private fun parseRss(xml: String, sourceName: String, defaultCategory: String): List<NewsArticle> {
        val result = mutableListOf<NewsArticle>()
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(xml))
        var eventType = parser.eventType
        var inItem = false
        var title = ""
        var link = ""
        var desc = ""
        var pubDate = ""

        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.lowercase()
                    if (tag == "item" || tag == "entry") {
                        inItem = true
                        title = ""; link = ""; desc = ""; pubDate = ""
                    } else if (inItem) {
                        when (tag) {
                            "title" -> title = runCatching { parser.nextText() }.getOrDefault("")
                            "link" -> {
                                val href = parser.getAttributeValue(null, "href")
                                link = href ?: runCatching { parser.nextText() }.getOrDefault("")
                            }
                            "description", "summary" -> desc = runCatching { parser.nextText() }.getOrDefault("")
                            "pubdate", "published", "updated" -> pubDate = runCatching { parser.nextText() }.getOrDefault("")
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.lowercase()
                    if ((tag == "item" || tag == "entry") && inItem) {
                        inItem = false
                        val cleanTitle = stripHtml(title).trim()
                        if (cleanTitle.isNotEmpty()) {
                            val detectedCategory = detectCategory(cleanTitle, defaultCategory)
                            val symbols = detectSymbols(cleanTitle)
                            result.add(
                                NewsArticle(
                                    id = "${sourceName}_${cleanTitle.hashCode()}",
                                    headline = cleanTitle,
                                    summary = stripHtml(desc).trim().take(200),
                                    source = sourceName,
                                    url = link.trim(),
                                    category = detectedCategory,
                                    publishedAtMillis = parseRssDate(pubDate),
                                    relatedSymbols = symbols
                                )
                            )
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return result.take(15)
    }

    private fun stripHtml(raw: String): String =
        raw.replace(Regex("<[^>]*>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")

    private fun parseRssDate(raw: String): Long {
        if (raw.isBlank()) return System.currentTimeMillis()
        val formats = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        for (pattern in formats) {
            val sdf = SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            val parsed = runCatching { sdf.parse(raw.trim())?.time }.getOrNull()
            if (parsed != null) return parsed
        }
        return Date().time
    }

    private fun detectCategory(headline: String, fallback: String): String {
        val h = headline.lowercase()
        return when {
            h.contains("gold") || h.contains("xau") -> "Gold"
            h.contains("silver") || h.contains("xag") -> "Silver"
            h.contains("bitcoin") || h.contains("btc") || h.contains("ethereum") || h.contains("crypto") || h.contains("solana") -> "Cryptocurrency"
            h.contains("eur/usd") || h.contains("forex") || h.contains("dollar") || h.contains("yen") || h.contains("gbp") -> "Forex"
            h.contains("nasdaq") || h.contains("s&p") || h.contains("apple") || h.contains("nvidia") || h.contains("stocks") || h.contains("nifty") -> "Stocks"
            else -> fallback
        }
    }

    private fun detectSymbols(headline: String): List<String> {
        val h = headline.uppercase()
        val found = mutableListOf<String>()
        if (h.contains("BITCOIN") || h.contains("BTC")) found.add("BTCUSD")
        if (h.contains("ETHEREUM") || h.contains("ETH")) found.add("ETHUSD")
        if (h.contains("SOLANA") || h.contains("SOL ")) found.add("SOLUSD")
        if (h.contains("GOLD") || h.contains("XAU")) found.add("XAUUSD")
        if (h.contains("SILVER") || h.contains("XAG")) found.add("XAGUSD")
        if (h.contains("EUR/USD") || h.contains("EURUSD")) found.add("EURUSD")
        if (h.contains("GBP/USD") || h.contains("GBPUSD")) found.add("GBPUSD")
        if (h.contains("USD/JPY") || h.contains("USDJPY")) found.add("USDJPY")
        if (h.contains("NASDAQ") || h.contains("NAS100")) found.add("NAS100")
        if (h.contains("S&P") || h.contains("SPX")) found.add("SPX500")
        if (h.contains("OIL") || h.contains("CRUDE")) found.add("USOIL")
        if (h.contains("NVIDIA") || h.contains("NVDA")) found.add("NVDA")
        if (h.contains("APPLE") || h.contains("AAPL")) found.add("AAPL")
        return found.distinct().take(3)
    }

    private fun currencyToCountry(ccy: String): String = when (ccy) {
        "USD" -> "United States"
        "EUR" -> "Eurozone"
        "GBP" -> "United Kingdom"
        "JPY" -> "Japan"
        "AUD" -> "Australia"
        "NZD" -> "New Zealand"
        "CAD" -> "Canada"
        "CHF" -> "Switzerland"
        "CNY" -> "China"
        "INR" -> "India"
        else -> "Global"
    }
}
