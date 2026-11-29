package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.engine.PaperTradingEngine
import com.example.domain.model.InstrumentCatalog
import com.example.domain.model.PaperPosition
import com.example.domain.model.PaperSide
import com.example.domain.model.PaperStatus
import com.example.ui.components.formatCurrencyUsd
import com.example.ui.components.formatPrice
import com.example.ui.components.formatShortDateTime
import com.example.ui.components.formatSignedPercent
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TradeProThemeTokens
import com.example.ui.viewmodel.TradeProViewModel
import java.util.Locale

@Composable
fun PaperTradingScreen(
    viewModel: TradeProViewModel,
    initialSymbol: String? = null,
    initialSide: PaperSide = PaperSide.BUY,
    onBack: () -> Unit,
    onOpenChart: (String) -> Unit
) {
    BackHandler { onBack() }

    val ext = TradeProThemeTokens.colors
    val quotes by viewModel.quotes.collectAsStateWithLifecycle()
    val positions by viewModel.paperPositions.collectAsStateWithLifecycle()
    val metrics by viewModel.portfolioMetrics.collectAsStateWithLifecycle()
    val activeSymbol by viewModel.activeSymbol.collectAsStateWithLifecycle()

    var orderSymbol by remember(initialSymbol) { mutableStateOf(initialSymbol ?: activeSymbol) }
    var orderSide by remember(initialSide) { mutableStateOf(initialSide) }
    var quantityText by remember { mutableStateOf("0.1") }
    var slText by remember { mutableStateOf("") }
    var tpText by remember { mutableStateOf("") }
    var tabIndex by remember { mutableIntStateOf(0) }
    var showSymbolSearch by remember { mutableStateOf(false) }
    var showResetBalanceDialog by remember { mutableStateOf(false) }
    var balanceInput by remember { mutableStateOf(metrics.startingBalance.toInt().toString()) }
    var editingPosition by remember { mutableStateOf<PaperPosition?>(null) }

    val inst = remember(orderSymbol) { InstrumentCatalog.find(orderSymbol) }
    val livePrice = quotes[orderSymbol]?.price ?: 0.0
    val slVal = slText.toDoubleOrNull()
    val tpVal = tpText.toDoubleOrNull()
    val rrRatio = remember(orderSide, livePrice, slVal, tpVal) {
        PaperTradingEngine.calculateRiskReward(orderSide, livePrice, slVal, tpVal)
    }

    val openPositions = remember(positions) { positions.filter { PaperStatus.fromName(it.status) == PaperStatus.OPEN } }
    val closedPositions = remember(positions) { positions.filter { PaperStatus.fromName(it.status) == PaperStatus.CLOSED } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ext.secondaryBackground)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("paper_back_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column {
                    Text("Paper Trading", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Virtual Simulation · No Real Broker Execution", style = MaterialTheme.typography.bodySmall, color = ext.textSecondary)
                }
            }
            IconButton(onClick = { showResetBalanceDialog = true }, modifier = Modifier.testTag("paper_reset_balance_btn")) {
                Icon(Icons.Filled.Refresh, contentDescription = "Customize Virtual Balance")
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Portfolio Summary Card
            item {
                Surface(
                    color = ext.cardBackground,
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("VIRTUAL EQUITY", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                                Text(
                                    text = formatCurrencyUsd(metrics.equity),
                                    fontFamily = MonoFontFamily,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            val retCol = if (metrics.totalReturnPercent >= 0) ext.bullish else ext.bearish
                            Text(
                                text = formatSignedPercent(metrics.totalReturnPercent),
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = retCol
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            StatColumn("Cash", formatCurrencyUsd(metrics.cashBalance), MaterialTheme.colorScheme.onSurface)
                            StatColumn("Unrealized", formatCurrencyUsd(metrics.unrealizedPnl, signed = true), if (metrics.unrealizedPnl >= 0) ext.bullish else ext.bearish)
                            StatColumn("Realized", formatCurrencyUsd(metrics.realizedPnl, signed = true), if (metrics.realizedPnl >= 0) ext.bullish else ext.bearish)
                            StatColumn("Win Rate", "${String.format(Locale.US, "%.0f", metrics.winRatePercent)}%", MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            // Virtual Order Ticket
            item {
                Surface(
                    color = ext.cardBackground,
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ext.elevatedSurface)
                                .clickable { showSymbolSearch = true }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(inst.symbol, fontWeight = FontWeight.Bold)
                                    Text("Contract Size: ${inst.contractSize} · ${inst.quoteCurrency}", style = MaterialTheme.typography.bodySmall, color = ext.textSecondary)
                                }
                            }
                            Text(
                                text = if (livePrice > 0) formatPrice(livePrice, inst.decimals) else "Loading...",
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { orderSide = PaperSide.BUY },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (orderSide == PaperSide.BUY) ext.bullish else ext.elevatedSurface,
                                    contentColor = if (orderSide == PaperSide.BUY) Color(0xFF021F15) else ext.textSecondary
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("BUY / LONG", fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { orderSide = PaperSide.SELL },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (orderSide == PaperSide.SELL) ext.bearish else ext.elevatedSurface,
                                    contentColor = if (orderSide == PaperSide.SELL) Color.White else ext.textSecondary
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("SELL / SHORT", fontWeight = FontWeight.Bold)
                            }
                        }

                        OutlinedTextField(
                            value = quantityText,
                            onValueChange = { quantityText = it },
                            label = { Text("Position Size (Units / Lots)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("paper_qty_input"),
                            shape = RoundedCornerShape(10.dp)
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = slText,
                                onValueChange = { slText = it },
                                label = { Text("Stop Loss (Opt)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            OutlinedTextField(
                                value = tpText,
                                onValueChange = { tpText = it },
                                label = { Text("Take Profit (Opt)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )
                        }

                        if (rrRatio != null) {
                            Text(
                                text = "Estimated Risk / Reward Ratio: 1 : ${String.format(Locale.US, "%.2f", rrRatio)}",
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = ext.bullish
                            )
                        }

                        Button(
                            onClick = {
                                val qty = quantityText.toDoubleOrNull() ?: 0.0
                                viewModel.placePaperOrder(orderSymbol, orderSide, qty, slVal, tpVal)
                                slText = ""
                                tpText = ""
                            },
                            enabled = livePrice > 0.0 && (quantityText.toDoubleOrNull() ?: 0.0) > 0.0,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("paper_submit_order_btn"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (orderSide == PaperSide.BUY) ext.bullish else ext.bearish,
                                contentColor = if (orderSide == PaperSide.BUY) Color(0xFF021F15) else Color.White
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "Execute Virtual ${orderSide.name} @ ${if (livePrice > 0) formatPrice(livePrice, inst.decimals) else "—"}",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Open vs Closed Tabs
            item {
                TabRow(selectedTabIndex = tabIndex, containerColor = Color.Transparent) {
                    Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Open (${openPositions.size})") })
                    Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Trade History (${closedPositions.size})") })
                }
            }

            val list = if (tabIndex == 0) openPositions else closedPositions
            if (list.isEmpty()) {
                item {
                    Text(
                        text = if (tabIndex == 0) "No open virtual positions. Execute a paper trade above." else "No closed trades yet.",
                        color = ext.textSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                items(list, key = { it.id }) { pos ->
                    val pInst = InstrumentCatalog.find(pos.symbol)
                    val curPrice = quotes[pos.symbol]?.price ?: pos.entryPrice
                    val pnl = if (tabIndex == 0) PaperTradingEngine.calculatePnl(pos, curPrice, quotes) else (pos.realizedPnl ?: 0.0)
                    val pnlCol = if (pnl >= 0) ext.bullish else ext.bearish
                    val sideCol = if (pos.side == PaperSide.BUY.name) ext.bullish else ext.bearish

                    Surface(
                        color = ext.cardBackground,
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenChart(pos.symbol) }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = pos.side,
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = sideCol,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(sideCol.copy(alpha = 0.16f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("${pos.symbol} × ${pos.quantity}", fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    text = formatCurrencyUsd(pnl, signed = true),
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = pnlCol
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Entry: ${formatPrice(pos.entryPrice, pInst.decimals)}", fontFamily = MonoFontFamily, fontSize = 11.sp, color = ext.textSecondary)
                                Text(
                                    text = if (tabIndex == 0) "Mark: ${formatPrice(curPrice, pInst.decimals)}"
                                    else "Exit: ${formatPrice(pos.exitPrice ?: pos.entryPrice, pInst.decimals)}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    color = ext.textSecondary
                                )
                            }
                            if (pos.stopLoss != null || pos.takeProfit != null) {
                                Text(
                                    text = "SL: ${pos.stopLoss?.let { formatPrice(it, pInst.decimals) } ?: "—"}   TP: ${pos.takeProfit?.let { formatPrice(it, pInst.decimals) } ?: "—"}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    color = ext.textSecondary
                                )
                            }
                            if (tabIndex == 0) {
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { editingPosition = pos },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("SL / TP")
                                    }
                                    Button(
                                        onClick = { viewModel.closePaperPosition(pos) },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("Close Position")
                                    }
                                }
                            } else {
                                Text(
                                    text = "Closed ${formatShortDateTime(pos.closedAtMillis ?: pos.openedAtMillis)}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    color = ext.textSecondary,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSymbolSearch) {
        SymbolSearchSheet(
            quotes = quotes,
            onDismiss = { showSymbolSearch = false },
            onSelectSymbol = {
                orderSymbol = it
                showSymbolSearch = false
            }
        )
    }

    if (showResetBalanceDialog) {
        AlertDialog(
            onDismissRequest = { showResetBalanceDialog = false },
            title = { Text("Customize Virtual Starting Balance") },
            text = {
                OutlinedTextField(
                    value = balanceInput,
                    onValueChange = { balanceInput = it },
                    label = { Text("USD Starting Capital ($100 - $10M)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    balanceInput.toDoubleOrNull()?.let { viewModel.resetPaperBalance(it) }
                    showResetBalanceDialog = false
                }) { Text("Apply Balance") }
            },
            dismissButton = { TextButton(onClick = { showResetBalanceDialog = false }) { Text("Cancel") } }
        )
    }

    editingPosition?.let { pos ->
        var editSl by remember(pos.id) { mutableStateOf(pos.stopLoss?.toString() ?: "") }
        var editTp by remember(pos.id) { mutableStateOf(pos.takeProfit?.toString() ?: "") }
        AlertDialog(
            onDismissRequest = { editingPosition = null },
            title = { Text("Modify SL / TP (${pos.symbol})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editSl,
                        onValueChange = { editSl = it },
                        label = { Text("Stop Loss Price") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = editTp,
                        onValueChange = { editTp = it },
                        label = { Text("Take Profit Price") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updatePaperSlTp(pos.id, editSl.toDoubleOrNull(), editTp.toDoubleOrNull())
                    editingPosition = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingPosition = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun StatColumn(label: String, value: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TradeProThemeTokens.colors.textSecondary)
        Text(value, fontFamily = MonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color)
    }
}
