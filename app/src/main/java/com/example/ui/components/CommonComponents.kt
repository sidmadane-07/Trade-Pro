package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.FeedLatency
import com.example.domain.model.Instrument
import com.example.domain.model.Quote
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TradeProThemeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

fun formatPrice(price: Double, decimals: Int = 2): String {
    val d = decimals.coerceIn(2, 5)
    return String.format(Locale.US, "%,.${d}f", price)
}

fun formatSignedPercent(pct: Double): String {
    val sign = if (pct >= 0) "+" else ""
    return "$sign${String.format(Locale.US, "%.2f", pct)}%"
}

fun formatCurrencyUsd(amount: Double, signed: Boolean = false): String {
    val sign = when {
        amount < 0 -> "-"
        signed && amount > 0 -> "+"
        else -> ""
    }
    return "$sign$${String.format(Locale.US, "%,.2f", abs(amount))}"
}

fun formatCompactVolume(vol: Double): String = when {
    vol >= 1_000_000_000 -> String.format(Locale.US, "%.2fB", vol / 1_000_000_000)
    vol >= 1_000_000 -> String.format(Locale.US, "%.2fM", vol / 1_000_000)
    vol >= 1_000 -> String.format(Locale.US, "%.1fK", vol / 1_000)
    else -> String.format(Locale.US, "%.0f", vol)
}

fun formatClockTime(millis: Long): String {
    if (millis <= 0L) return "—"
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(millis))
}

fun formatShortDateTime(millis: Long): String {
    if (millis <= 0L) return "—"
    return SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()).format(Date(millis))
}

fun parseHexColor(hex: String, fallback: Color = Color(0xFF2962FF)): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

@Composable
fun TradeProBrandLogo(sizeDp: Int = 34) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            painter = painterResource(id = R.drawable.img_tradepro_icon_1795932783452),
            contentDescription = "TradePro Logo",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = "TradePro",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "MARKET TERMINAL",
                style = MaterialTheme.typography.labelSmall,
                color = TradeProThemeTokens.colors.textSecondary,
                letterSpacing = 1.2.sp
            )
        }
    }
}

@Composable
fun FeedLatencyBadge(latency: FeedLatency, providerName: String? = null) {
    val ext = TradeProThemeTokens.colors
    val (bg, fg) = when (latency) {
        FeedLatency.LIVE_WS, FeedLatency.REALTIME -> ext.bullishContainer to ext.bullish
        FeedLatency.DELAYED, FeedLatency.EOD -> ext.warning.copy(alpha = 0.18f) to ext.warning
        FeedLatency.CACHED -> ext.info.copy(alpha = 0.18f) to ext.info
        FeedLatency.UNAVAILABLE -> ext.bearishContainer to ext.bearish
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(fg)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = if (providerName != null) "${latency.badge} · $providerName" else latency.badge,
            fontFamily = MonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun InstrumentTickerRow(
    instrument: Instrument,
    quote: Quote?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val ext = TradeProThemeTokens.colors
    val isUp = (quote?.changePercent ?: 0.0) >= 0.0
    val accent = if (isUp) ext.bullish else ext.bearish
    val accentBg = if (isUp) ext.bullishContainer else ext.bearishContainer

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = ext.cardBackground,
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, ext.border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = instrument.symbol,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = instrument.exchange,
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(ext.elevatedSurface)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = instrument.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (quote != null) {
                    Spacer(Modifier.height(4.dp))
                    FeedLatencyBadge(quote.latency, quote.provider.displayName)
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                if (quote != null) {
                    Text(
                        text = formatPrice(quote.price, instrument.decimals),
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = formatSignedPercent(quote.changePercent),
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(accentBg)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                } else {
                    Text(
                        text = "Loading...",
                        fontFamily = MonoFontFamily,
                        fontSize = 12.sp,
                        color = ext.textSecondary
                    )
                }
            }

            if (trailingAction != null) {
                Spacer(Modifier.width(8.dp))
                trailingAction()
            }
        }
    }
}
