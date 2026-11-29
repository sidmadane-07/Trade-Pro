package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.InstrumentCatalog
import com.example.domain.model.PaperStatus
import com.example.ui.components.InstrumentTickerRow
import com.example.ui.components.TradeProBrandLogo
import com.example.ui.components.formatCurrencyUsd
import com.example.ui.components.formatPrice
import com.example.ui.components.formatSignedPercent
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TradeProThemeTokens
import com.example.ui.viewmodel.TradeProViewModel

@Composable
fun HomeDashboardScreen(
    viewModel: TradeProViewModel,
    onOpenChart: (String) -> Unit,
    onOpenPaperTrading: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenMarketsTab: (Int) -> Unit,
    onOpenSymbolSearch: () -> Unit
) {
    val ext = TradeProThemeTokens.colors
    val quotes by viewModel.quotes.collectAsStateWithLifecycle()
    val metrics by viewModel.portfolioMetrics.collectAsStateWithLifecycle()
    val watchlists by viewModel.watchlists.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val positions by viewModel.paperPositions.collectAsStateWithLifecycle()

    val activeWatchlist = watchlists.firstOrNull { it.favorite } ?: watchlists.firstOrNull()
    val featuredSymbols = (activeWatchlist?.symbols ?: InstrumentCatalog.defaultWatchlistSymbols).take(8)
    val openPositions = positions.filter { it.status == PaperStatus.OPEN.name }
    val activeAlertCount = alerts.count { it.active && !it.triggered }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TradeProBrandLogo()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenSymbolSearch,
                        modifier = Modifier.testTag("home_search_button")
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = "Search Instruments")
                    }
                    IconButton(
                        onClick = onOpenAlerts,
                        modifier = Modifier.testTag("home_alerts_button")
                    ) {
                        Icon(
                            Icons.Filled.NotificationsActive,
                            contentDescription = "Price Alerts",
                            tint = if (activeAlertCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Paper Portfolio Hero Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, ext.border, RoundedCornerShape(20.dp))
                    .clickable(onClick = onOpenPaperTrading)
                    .testTag("home_portfolio_card")
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_terminal_1795932782426),
                    contentDescription = "Portfolio Background",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xE8080D16),
                                    Color(0xB80F172A)
                                )
                            )
                        )
                )
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "PAPER PORTFOLIO EQUITY",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8),
                            letterSpacing = 1.1.sp
                        )
                        val retColor = if (metrics.totalReturnPercent >= 0) ext.bullish else ext.bearish
                        Text(
                            text = formatSignedPercent(metrics.totalReturnPercent),
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = retColor,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(retColor.copy(alpha = 0.2f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = formatCurrencyUsd(metrics.equity),
                        fontFamily = MonoFontFamily,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        HeroMetricCell("Cash", formatCurrencyUsd(metrics.cashBalance), Color.White)
                        HeroMetricCell(
                            "Unrealized",
                            formatCurrencyUsd(metrics.unrealizedPnl, signed = true),
                            if (metrics.unrealizedPnl >= 0) ext.bullish else ext.bearish
                        )
                        HeroMetricCell("Open / Alerts", "${openPositions.size} / $activeAlertCount", Color.White)
                    }
                }
            }
        }

        // Quick Workspace Modules
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickModuleTile("Paper Trade", Icons.Filled.AccountBalanceWallet, MaterialTheme.colorScheme.primary, Modifier.weight(1f), "quick_paper_btn", onOpenPaperTrading)
                QuickModuleTile("Screener", Icons.Filled.FilterList, ext.bullish, Modifier.weight(1f), "quick_screener_btn") { onOpenMarketsTab(1) }
                QuickModuleTile("Calendar", Icons.Filled.CalendarMonth, ext.warning, Modifier.weight(1f), "quick_calendar_btn") { onOpenMarketsTab(2) }
                QuickModuleTile("News", Icons.Filled.Newspaper, ext.info, Modifier.weight(1f), "quick_news_btn") { onOpenMarketsTab(3) }
            }
        }

        // Live Movers Horizontal Strip
        item {
            Text(
                text = "Live Market Pulse",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            val movers = quotes.values.sortedByDescending { kotlin.math.abs(it.changePercent) }.take(6)
            if (movers.isEmpty()) {
                Surface(
                    color = ext.cardBackground,
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Connecting to Binance Live WebSocket & global market feeds...",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textSecondary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(movers, key = { it.symbol }) { q ->
                        val inst = InstrumentCatalog.find(q.symbol)
                        val col = if (q.changePercent >= 0) ext.bullish else ext.bearish
                        Surface(
                            color = ext.cardBackground,
                            shape = RoundedCornerShape(14.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
                            modifier = Modifier
                                .width(136.dp)
                                .clickable { onOpenChart(q.symbol) }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(q.symbol, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(inst.assetClass.label, style = MaterialTheme.typography.bodySmall, color = ext.textSecondary)
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = formatPrice(q.price, inst.decimals),
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = formatSignedPercent(q.changePercent),
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = col
                                )
                            }
                        }
                    }
                }
            }
        }

        // Primary Watchlist Preview
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = activeWatchlist?.name ?: "Core Markets",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${featuredSymbols.size} Instruments",
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.textSecondary
                )
            }
        }

        items(featuredSymbols, key = { it }) { sym ->
            val inst = InstrumentCatalog.find(sym)
            InstrumentTickerRow(
                instrument = inst,
                quote = quotes[sym],
                onClick = { onOpenChart(sym) }
            )
        }
    }
}

@Composable
private fun HeroMetricCell(label: String, value: String, valueColor: Color) {
    Column {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
        Text(
            text = value,
            fontFamily = MonoFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = valueColor
        )
    }
}

@Composable
private fun QuickModuleTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier,
    tag: String,
    onClick: () -> Unit
) {
    val ext = TradeProThemeTokens.colors
    Surface(
        color = ext.cardBackground,
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
        modifier = modifier
            .height(74.dp)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
