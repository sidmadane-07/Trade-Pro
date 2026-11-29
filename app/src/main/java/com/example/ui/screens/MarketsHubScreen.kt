package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AssetClass
import com.example.domain.model.ImpactLevel
import com.example.domain.model.InstrumentCatalog
import com.example.domain.model.RsiFilter
import com.example.domain.model.TrendFilter
import com.example.ui.components.InstrumentTickerRow
import com.example.ui.components.formatPrice
import com.example.ui.components.formatShortDateTime
import com.example.ui.components.formatSignedPercent
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TradeProThemeTokens
import com.example.ui.viewmodel.TradeProViewModel
import java.util.Locale
import java.util.TimeZone

@Composable
fun MarketsHubScreen(
    viewModel: TradeProViewModel,
    initialTab: Int = 0,
    onOpenChart: (String) -> Unit
) {
    val ext = TradeProThemeTokens.colors
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = ext.secondaryBackground
        ) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Markets") }, modifier = Modifier.testTag("tab_markets"))
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Screener") }, modifier = Modifier.testTag("tab_screener"))
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Calendar") }, modifier = Modifier.testTag("tab_calendar"))
            Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("News") }, modifier = Modifier.testTag("tab_news"))
        }

        when (selectedTab) {
            0 -> MarketWatchTab(viewModel, onOpenChart)
            1 -> ScreenerTab(viewModel, onOpenChart)
            2 -> EconomicCalendarTab(viewModel)
            3 -> MarketNewsTab(viewModel, onOpenChart)
        }
    }
}

@Composable
private fun MarketWatchTab(viewModel: TradeProViewModel, onOpenChart: (String) -> Unit) {
    val quotes by viewModel.quotes.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var selectedClass by remember { mutableStateOf<AssetClass?>(null) }

    val instruments = remember(query, selectedClass) {
        InstrumentCatalog.search(query, selectedClass)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Filter Forex, Crypto, Metals, Indices, NSE/US Stocks...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            shape = RoundedCornerShape(12.dp)
        )
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(selected = selectedClass == null, onClick = { selectedClass = null }, label = { Text("All (${InstrumentCatalog.all.size})") })
            AssetClass.entries.forEach { ac ->
                FilterChip(selected = selectedClass == ac, onClick = { selectedClass = ac }, label = { Text(ac.label) })
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(instruments, key = { it.symbol }) { inst ->
                InstrumentTickerRow(
                    instrument = inst,
                    quote = quotes[inst.symbol],
                    onClick = { onOpenChart(inst.symbol) }
                )
            }
        }
    }
}

@Composable
private fun ScreenerTab(viewModel: TradeProViewModel, onOpenChart: (String) -> Unit) {
    val ext = TradeProThemeTokens.colors
    val rows by viewModel.screenerRows.collectAsStateWithLifecycle()
    val loading by viewModel.screenerLoading.collectAsStateWithLifecycle()
    val savedConfigs by viewModel.screenerConfigs.collectAsStateWithLifecycle()

    var selectedMarket by remember { mutableStateOf<AssetClass?>(AssetClass.CRYPTO) }
    var rsiFilter by remember { mutableStateOf(RsiFilter.ANY) }
    var trendFilter by remember { mutableStateOf(TrendFilter.ANY) }
    var sortDesc by remember { mutableStateOf(true) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }

    val filtered = remember(rows, rsiFilter, trendFilter, sortDesc) {
        rows.filter { row ->
            val rsiOk = when (rsiFilter) {
                RsiFilter.ANY -> true
                RsiFilter.OVERSOLD -> (row.rsi14 ?: 50.0) < 35.0
                RsiFilter.OVERBOUGHT -> (row.rsi14 ?: 50.0) > 65.0
                RsiFilter.NEUTRAL -> (row.rsi14 ?: 50.0) in 35.0..65.0
            }
            val trendOk = when (trendFilter) {
                TrendFilter.ANY -> true
                TrendFilter.BULLISH -> row.emaTrend == "BULLISH"
                TrendFilter.BEARISH -> row.emaTrend == "BEARISH"
            }
            rsiOk && trendOk
        }.let { list ->
            if (sortDesc) list.sortedByDescending { it.quote?.changePercent ?: Double.NEGATIVE_INFINITY }
            else list.sortedBy { it.quote?.changePercent ?: Double.POSITIVE_INFINITY }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(AssetClass.CRYPTO, AssetClass.FOREX, AssetClass.STOCKS, AssetClass.METALS, AssetClass.INDICES).forEach { ac ->
                    FilterChip(
                        selected = selectedMarket == ac,
                        onClick = {
                            selectedMarket = ac
                            viewModel.runScreenerScan(ac)
                        },
                        label = { Text(ac.label) }
                    )
                }
            }
            IconButton(onClick = { showSaveDialog = true }) {
                Icon(Icons.Filled.BookmarkAdd, contentDescription = "Save Screener Preset")
            }
            IconButton(onClick = { viewModel.runScreenerScan(selectedMarket) }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Rescan Market")
            }
        }

        // Custom Filter Chips
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RsiFilter.entries.forEach { rf ->
                FilterChip(selected = rsiFilter == rf, onClick = { rsiFilter = rf }, label = { Text(rf.label, fontSize = 11.sp) })
            }
            TrendFilter.entries.filter { it != TrendFilter.ANY }.forEach { tf ->
                FilterChip(
                    selected = trendFilter == tf,
                    onClick = { trendFilter = if (trendFilter == tf) TrendFilter.ANY else tf },
                    label = { Text(tf.label, fontSize = 11.sp) }
                )
            }
            FilterChip(
                selected = !sortDesc,
                onClick = { sortDesc = !sortDesc },
                label = { Text(if (sortDesc) "Top Gainers" else "Top Losers", fontSize = 11.sp) }
            )
        }

        if (savedConfigs.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                savedConfigs.forEach { cfg ->
                    Surface(
                        color = ext.cardBackground,
                        shape = RoundedCornerShape(8.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
                        modifier = Modifier.clickable {
                            rsiFilter = RsiFilter.fromName(cfg.rsiFilter)
                            trendFilter = TrendFilter.fromName(cfg.trendFilter)
                            val ac = AssetClass.entries.firstOrNull { it.name == cfg.marketType }
                            selectedMarket = ac
                            viewModel.runScreenerScan(ac)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(cfg.name, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = "Delete preset",
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { viewModel.deleteScreenerPreset(cfg.id) },
                                tint = ext.textSecondary
                            )
                        }
                    }
                }
            }
        }

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(strokeWidth = 2.5.dp)
                    Spacer(Modifier.height(8.dp))
                    Text("Calculating RSI(14), EMA(9/21), and ATR volatility...", color = ext.textSecondary, fontSize = 12.sp)
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Text("No instruments match the selected screener filters.", color = ext.textSecondary, modifier = Modifier.padding(16.dp))
                    }
                }
                items(filtered, key = { it.instrument.symbol }) { row ->
                    val chg = row.quote?.changePercent ?: 0.0
                    val col = if (chg >= 0) ext.bullish else ext.bearish
                    Surface(
                        color = ext.cardBackground,
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenChart(row.instrument.symbol) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(row.instrument.symbol, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "EMA: ${row.emaTrend} · Vol: ${row.volatilityPct?.let { String.format(Locale.US, "%.2f%%", it) } ?: "—"}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    color = if (row.emaTrend == "BULLISH") ext.bullish else if (row.emaTrend == "BEARISH") ext.bearish else ext.textSecondary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 12.dp)) {
                                Text("RSI(14)", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                                Text(
                                    text = row.rsi14?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = when {
                                        (row.rsi14 ?: 50.0) < 30.0 -> ext.bullish
                                        (row.rsi14 ?: 50.0) > 70.0 -> ext.bearish
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = row.quote?.let { formatPrice(it.price, row.instrument.decimals) } ?: "—",
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = formatSignedPercent(chg),
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    color = col
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Screener Preset") },
            text = {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text("Preset Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (presetName.isNotBlank()) {
                        viewModel.saveScreenerPreset(
                            presetName,
                            selectedMarket?.name ?: "ALL",
                            null, null,
                            rsiFilter,
                            trendFilter
                        )
                        presetName = ""
                        showSaveDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun EconomicCalendarTab(viewModel: TradeProViewModel) {
    val ext = TradeProThemeTokens.colors
    val events by viewModel.economicEvents.collectAsStateWithLifecycle()
    val loading by viewModel.calendarLoading.collectAsStateWithLifecycle()
    val error by viewModel.calendarError.collectAsStateWithLifecycle()

    var impactFilter by remember { mutableStateOf<ImpactLevel?>(null) }
    var currencyFilter by remember { mutableStateOf<String?>(null) }

    val filtered = remember(events, impactFilter, currencyFilter) {
        events.filter {
            (impactFilter == null || it.impact == impactFilter) &&
                (currencyFilter == null || it.currency == currencyFilter)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Local TZ: ${TimeZone.getDefault().id}",
                style = MaterialTheme.typography.labelSmall,
                color = ext.textSecondary
            )
            IconButton(onClick = { viewModel.refreshEconomicCalendar() }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh Calendar")
            }
        }

        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(selected = impactFilter == null, onClick = { impactFilter = null }, label = { Text("All Impact") })
            ImpactLevel.entries.forEach { lvl ->
                FilterChip(selected = impactFilter == lvl, onClick = { impactFilter = lvl }, label = { Text(lvl.label) })
            }
            listOf("USD", "EUR", "GBP", "JPY", "AUD").forEach { ccy ->
                FilterChip(
                    selected = currencyFilter == ccy,
                    onClick = { currencyFilter = if (currencyFilter == ccy) null else ccy },
                    label = { Text(ccy) }
                )
            }
        }

        if (loading && events.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (error != null && events.isEmpty()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(error ?: "Calendar unavailable", color = ext.textSecondary)
                Spacer(Modifier.height(10.dp))
                Button(onClick = { viewModel.refreshEconomicCalendar() }) { Text("Retry") }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { ev ->
                    val impactCol = when (ev.impact) {
                        ImpactLevel.HIGH -> ext.bearish
                        ImpactLevel.MEDIUM -> ext.warning
                        ImpactLevel.LOW -> ext.info
                    }
                    Surface(
                        color = ext.cardBackground,
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = ev.currency,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = Color.White,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MaterialTheme.colorScheme.primary)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = ev.impact.label.uppercase(),
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = impactCol,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(impactCol.copy(alpha = 0.16f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = formatShortDateTime(ev.timestampMillis),
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    color = ext.textSecondary
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(ev.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(ev.country, style = MaterialTheme.typography.bodySmall, color = ext.textSecondary)
                            Spacer(Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Prev: ${ev.previous}", fontFamily = MonoFontFamily, fontSize = 11.sp, color = ext.textSecondary)
                                Text("Fcst: ${ev.forecast}", fontFamily = MonoFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("Act: ${ev.actual}", fontFamily = MonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ext.bullish)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarketNewsTab(viewModel: TradeProViewModel, onOpenChart: (String) -> Unit) {
    val ext = TradeProThemeTokens.colors
    val context = LocalContext.current
    val articles by viewModel.newsArticles.collectAsStateWithLifecycle()
    val loading by viewModel.newsLoading.collectAsStateWithLifecycle()
    val error by viewModel.newsError.collectAsStateWithLifecycle()
    var selectedCategory by remember { mutableStateOf("All") }

    val categories = listOf("All", "Forex", "Gold", "Silver", "Cryptocurrency", "Stocks", "Global Economy")
    val filtered = remember(articles, selectedCategory) {
        if (selectedCategory == "All") articles
        else articles.filter { it.category.equals(selectedCategory, ignoreCase = true) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(selected = selectedCategory == cat, onClick = { selectedCategory = cat }, label = { Text(cat) })
                }
            }
            IconButton(onClick = { viewModel.refreshNews() }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh News")
            }
        }

        if (loading && articles.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (error != null && articles.isEmpty()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(error ?: "News unavailable", color = ext.textSecondary)
                Spacer(Modifier.height(10.dp))
                Button(onClick = { viewModel.refreshNews() }) { Text("Retry") }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { art ->
                    Surface(
                        color = ext.cardBackground,
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (art.url.startsWith("http")) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(art.url)))
                                    }
                                }
                            }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${art.source} · ${art.category}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(formatShortDateTime(art.publishedAtMillis), fontFamily = MonoFontFamily, fontSize = 10.sp, color = ext.textSecondary)
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.Filled.OpenInNew, contentDescription = "Open Article", modifier = Modifier.size(13.dp), tint = ext.textSecondary)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = art.headline,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (art.summary.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = art.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (art.relatedSymbols.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    art.relatedSymbols.forEach { sym ->
                                        Surface(
                                            color = ext.elevatedSurface,
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier.clickable { onOpenChart(sym) }
                                        ) {
                                            Text(
                                                text = sym,
                                                fontFamily = MonoFontFamily,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
