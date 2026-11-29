package com.example.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.ChartLayoutMode
import com.example.domain.model.ChartType
import com.example.domain.model.DrawingToolType
import com.example.domain.model.InstrumentCatalog
import com.example.domain.model.PaperSide
import com.example.domain.model.Timeframe
import com.example.ui.components.FeedLatencyBadge
import com.example.ui.components.TechnicalGaugePanel
import com.example.ui.components.TradingChartCanvas
import com.example.ui.components.formatClockTime
import com.example.ui.components.formatPrice
import com.example.ui.components.formatSignedPercent
import com.example.ui.components.parseHexColor
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TradeProThemeTokens
import com.example.ui.viewmodel.ChartPaneState
import com.example.ui.viewmodel.TradeProViewModel

@Composable
fun ChartWorkspaceScreen(
    viewModel: TradeProViewModel,
    isFullScreen: Boolean,
    onToggleFullScreen: (Boolean) -> Unit,
    onOpenCreateAlert: (String) -> Unit,
    onOpenPaperOrder: (String, PaperSide) -> Unit
) {
    val ext = TradeProThemeTokens.colors
    val context = LocalContext.current
    val activeSymbol by viewModel.activeSymbol.collectAsStateWithLifecycle()
    val activeTimeframe by viewModel.activeTimeframe.collectAsStateWithLifecycle()
    val chartType by viewModel.chartType.collectAsStateWithLifecycle()
    val layoutMode by viewModel.layoutMode.collectAsStateWithLifecycle()
    val primaryPane by viewModel.primaryPane.collectAsStateWithLifecycle()
    val secondaryPanes by viewModel.secondaryPanes.collectAsStateWithLifecycle()
    val quotes by viewModel.quotes.collectAsStateWithLifecycle()
    val indicatorOutputs by viewModel.indicatorOutputs.collectAsStateWithLifecycle()
    val activeIndicators by viewModel.activeIndicators.collectAsStateWithLifecycle()
    val templates by viewModel.indicatorTemplates.collectAsStateWithLifecycle()
    val allDrawings by viewModel.allDrawings.collectAsStateWithLifecycle()
    val selectedDrawingTool by viewModel.selectedDrawingTool.collectAsStateWithLifecycle()
    val drawingColorHex by viewModel.drawingColorHex.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val technicalSummary by viewModel.technicalSummary.collectAsStateWithLifecycle()

    var crosshairEnabled by remember { mutableStateOf(true) }
    var showVolume by remember { mutableStateOf(true) }
    var resetTrigger by remember { mutableIntStateOf(0) }
    var showSymbolSearch by remember { mutableStateOf(false) }
    var showIndicatorsSheet by remember { mutableStateOf(false) }
    var showDrawingsSheet by remember { mutableStateOf(false) }
    var showDrawingBar by remember { mutableStateOf(false) }
    var showTechnicalPanel by remember { mutableStateOf(false) }
    var showChartTypeMenu by remember { mutableStateOf(false) }
    var showLayoutMenu by remember { mutableStateOf(false) }
    var landscapeRequested by remember { mutableStateOf(false) }

    DisposableEffect(landscapeRequested) {
        val act = context as? Activity
        if (landscapeRequested) {
            act?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            act?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onDispose {
            if (landscapeRequested) {
                act?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    val inst = remember(activeSymbol) { InstrumentCatalog.find(activeSymbol) }
    val liveQuote = quotes[activeSymbol]
    val symbolDrawings = remember(allDrawings, activeSymbol) {
        allDrawings.filter { it.symbol.equals(activeSymbol, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 1. Top Ticker Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ext.secondaryBackground)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showSymbolSearch = true }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .testTag("chart_symbol_picker"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Search, contentDescription = "Pick Symbol", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(6.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = inst.symbol,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(6.dp))
                        FeedLatencyBadge(liveQuote?.latency ?: primaryPane.latency)
                    }
                    Text(
                        text = "${inst.exchange} · ${primaryPane.provider.displayName} · ${formatClockTime(liveQuote?.lastUpdatedMillis ?: 0L)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textSecondary
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                val price = liveQuote?.price ?: primaryPane.candles.lastOrNull()?.close
                val chgPct = liveQuote?.changePercent ?: 0.0
                val col = if (chgPct >= 0) ext.bullish else ext.bearish
                if (price != null) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatPrice(price, inst.decimals),
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = col
                        )
                        Text(
                            text = formatSignedPercent(chgPct),
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = col
                        )
                    }
                }
                IconButton(onClick = { onOpenCreateAlert(activeSymbol) }, modifier = Modifier.testTag("chart_alert_btn")) {
                    Icon(Icons.Filled.AddAlert, contentDescription = "Create Alert", modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = {
                        val next = !isFullScreen
                        onToggleFullScreen(next)
                    },
                    modifier = Modifier.testTag("chart_fullscreen_btn")
                ) {
                    Icon(
                        if (isFullScreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                        contentDescription = "Toggle Fullscreen",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // 2. Timeframe Ribbon (All 12 Timeframes)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Timeframe.entries.forEach { tf ->
                val selected = tf == activeTimeframe
                Surface(
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .clickable { viewModel.selectTimeframe(tf) }
                        .testTag("tf_${tf.code}")
                ) {
                    Text(
                        text = tf.label,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color.White else ext.textSecondary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // 3. Pro Tool Ribbon (Chart Type, Indicators, Drawings, Layout, Crosshair, Volume, Fit, Rotate, TA)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ext.secondaryBackground)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Chart Type Picker
            Box {
                ChartToolbarChip(
                    label = chartType.label,
                    icon = Icons.Filled.CandlestickChart,
                    selected = false,
                    onClick = { showChartTypeMenu = true },
                    tag = "chart_type_btn"
                )
                DropdownMenu(expanded = showChartTypeMenu, onDismissRequest = { showChartTypeMenu = false }) {
                    ChartType.entries.forEach { ct ->
                        DropdownMenuItem(
                            text = { Text(ct.label, fontWeight = if (ct == chartType) FontWeight.Bold else FontWeight.Normal) },
                            onClick = {
                                viewModel.selectChartType(ct)
                                showChartTypeMenu = false
                            }
                        )
                    }
                }
            }

            ChartToolbarChip(
                label = "Fx (${activeIndicators.count { it.visible }})",
                icon = Icons.Filled.Timeline,
                selected = activeIndicators.isNotEmpty(),
                onClick = { showIndicatorsSheet = true },
                tag = "chart_indicators_btn"
            )

            ChartToolbarChip(
                label = "Draw (${symbolDrawings.size})",
                icon = Icons.Filled.Edit,
                selected = showDrawingBar || selectedDrawingTool != null,
                onClick = { showDrawingBar = !showDrawingBar },
                tag = "chart_draw_toggle_btn"
            )

            // Layout Mode (1x1 / 2x1 / 2x2)
            Box {
                ChartToolbarChip(
                    label = layoutMode.label,
                    icon = Icons.Filled.GridView,
                    selected = layoutMode != ChartLayoutMode.SINGLE,
                    onClick = { showLayoutMenu = true },
                    tag = "chart_layout_btn"
                )
                DropdownMenu(expanded = showLayoutMenu, onDismissRequest = { showLayoutMenu = false }) {
                    ChartLayoutMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text("Layout ${mode.label} (${mode.paneCount} chart${if (mode.paneCount > 1) "s" else ""})") },
                            onClick = {
                                viewModel.selectLayoutMode(mode)
                                showLayoutMenu = false
                            }
                        )
                    }
                }
            }

            ChartToolbarChip(
                label = "Cross",
                icon = Icons.Filled.MyLocation,
                selected = crosshairEnabled,
                onClick = { crosshairEnabled = !crosshairEnabled },
                tag = "chart_crosshair_btn"
            )

            ChartToolbarChip(
                label = "Vol",
                icon = Icons.Filled.BarChart,
                selected = showVolume,
                onClick = { showVolume = !showVolume },
                tag = "chart_volume_btn"
            )

            ChartToolbarChip(
                label = "Fit",
                icon = Icons.Filled.CropFree,
                selected = false,
                onClick = { resetTrigger++ },
                tag = "chart_autofit_btn"
            )

            ChartToolbarChip(
                label = "Rotate",
                icon = Icons.Filled.ScreenRotation,
                selected = landscapeRequested,
                onClick = { landscapeRequested = !landscapeRequested },
                tag = "chart_rotate_btn"
            )

            ChartToolbarChip(
                label = "TA",
                icon = Icons.Filled.Analytics,
                selected = showTechnicalPanel,
                onClick = { showTechnicalPanel = !showTechnicalPanel },
                tag = "chart_ta_btn"
            )
        }

        // 4. Interactive Drawing Tools Ribbon (All 17 Tools + Color Swatches + Undo/Redo + Manage)
        if (showDrawingBar) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ext.cardBackground)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DrawingToolType.entries.forEach { tool ->
                        val active = selectedDrawingTool == tool
                        Surface(
                            color = if (active) MaterialTheme.colorScheme.primary else ext.elevatedSurface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable {
                                viewModel.selectDrawingTool(if (active) null else tool)
                            }
                        ) {
                            Text(
                                text = tool.shortLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf("#2962FF", "#00C087", "#F23645", "#F59E0B", "#A855F7", "#FFFFFF").forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(hex))
                                    .border(
                                        width = if (drawingColorHex == hex) 2.5.dp else 1.dp,
                                        color = if (drawingColorHex == hex) Color.White else ext.border,
                                        shape = CircleShape
                                    )
                                    .clickable { viewModel.setDrawingColor(hex) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { viewModel.undoLastDrawing() }, enabled = canUndo, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo Drawing", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { viewModel.redoLastDrawing() }, enabled = canRedo, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo Drawing", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { showDrawingsSheet = true }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Filled.Layers, contentDescription = "Manage Drawings", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { showDrawingBar = false; viewModel.selectDrawingTool(null) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "Close Drawing Bar", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // 5. Main Chart Workspace OR Technical Analysis View
        if (showTechnicalPanel && technicalSummary != null) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                TechnicalGaugePanel(summary = technicalSummary!!)
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (layoutMode) {
                    ChartLayoutMode.SINGLE -> {
                        if (primaryPane.loading && primaryPane.candles.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(strokeWidth = 2.5.dp)
                                    Spacer(Modifier.height(10.dp))
                                    Text("Loading ${inst.symbol} ${activeTimeframe.label} candles...", color = ext.textSecondary, fontSize = 12.sp)
                                }
                            }
                        } else if (primaryPane.candles.isEmpty() && primaryPane.error != null) {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(primaryPane.error ?: "Unavailable", color = ext.bearish, style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.height(12.dp))
                                Button(onClick = { viewModel.loadPrimaryChart(activeSymbol, activeTimeframe) }) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Retry Feed")
                                }
                            }
                        } else {
                            TradingChartCanvas(
                                symbol = activeSymbol,
                                candles = primaryPane.candles,
                                decimals = inst.decimals,
                                chartType = chartType,
                                indicatorOutputs = indicatorOutputs,
                                drawings = symbolDrawings,
                                activeDrawingTool = selectedDrawingTool,
                                drawingColorHex = drawingColorHex,
                                crosshairEnabled = crosshairEnabled,
                                showVolume = showVolume,
                                resetTrigger = resetTrigger,
                                onCreateDrawing = { viewModel.addDrawing(it) },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    ChartLayoutMode.DUAL -> {
                        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            MiniPaneWrapper(
                                pane = primaryPane,
                                chartType = chartType,
                                resetTrigger = resetTrigger,
                                onSelectPane = {},
                                modifier = Modifier.weight(1f)
                            )
                            MiniPaneWrapper(
                                pane = secondaryPanes.getOrElse(0) { ChartPaneState("ETHUSD", activeTimeframe) },
                                chartType = chartType,
                                resetTrigger = resetTrigger,
                                onSelectPane = { viewModel.selectSymbol(it); viewModel.selectLayoutMode(ChartLayoutMode.SINGLE) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    ChartLayoutMode.QUAD -> {
                        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                MiniPaneWrapper(primaryPane, chartType, resetTrigger, {}, Modifier.weight(1f))
                                MiniPaneWrapper(
                                    secondaryPanes.getOrElse(0) { ChartPaneState("ETHUSD", activeTimeframe) },
                                    chartType, resetTrigger,
                                    { viewModel.selectSymbol(it); viewModel.selectLayoutMode(ChartLayoutMode.SINGLE) },
                                    Modifier.weight(1f)
                                )
                            }
                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                MiniPaneWrapper(
                                    secondaryPanes.getOrElse(1) { ChartPaneState("XAUUSD", activeTimeframe) },
                                    chartType, resetTrigger,
                                    { viewModel.selectSymbol(it); viewModel.selectLayoutMode(ChartLayoutMode.SINGLE) },
                                    Modifier.weight(1f)
                                )
                                MiniPaneWrapper(
                                    secondaryPanes.getOrElse(2) { ChartPaneState("EURUSD", activeTimeframe) },
                                    chartType, resetTrigger,
                                    { viewModel.selectSymbol(it); viewModel.selectLayoutMode(ChartLayoutMode.SINGLE) },
                                    Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 6. Quick Paper Trading Action Strip (Hidden in Fullscreen for max chart real estate)
        if (!isFullScreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ext.secondaryBackground)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onOpenPaperOrder(activeSymbol, PaperSide.SELL) },
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("chart_quick_sell_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = ext.bearish, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("PAPER SELL", fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Button(
                    onClick = { onOpenPaperOrder(activeSymbol, PaperSide.BUY) },
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("chart_quick_buy_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = ext.bullish, contentColor = Color(0xFF021F15)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("PAPER BUY", fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }

    if (showSymbolSearch) {
        SymbolSearchSheet(
            quotes = quotes,
            onDismiss = { showSymbolSearch = false },
            onSelectSymbol = {
                viewModel.selectSymbol(it)
                showSymbolSearch = false
            }
        )
    }

    if (showIndicatorsSheet) {
        IndicatorsLibrarySheet(
            activeIndicators = activeIndicators,
            templates = templates,
            onAdd = { type, period, hex -> viewModel.addIndicator(type, period, hex) },
            onUpdate = { viewModel.updateIndicator(it) },
            onRemove = { viewModel.removeIndicator(it) },
            onSaveTemplate = { viewModel.saveCurrentIndicatorTemplate(it) },
            onApplyTemplate = { viewModel.applyIndicatorTemplate(it) },
            onDeleteTemplate = { viewModel.deleteIndicatorTemplate(it) },
            onDismiss = { showIndicatorsSheet = false }
        )
    }

    if (showDrawingsSheet) {
        DrawingsManagerSheet(
            drawings = symbolDrawings,
            onToggleLock = { viewModel.updateDrawing(it.copy(locked = !it.locked)) },
            onToggleVisible = { viewModel.updateDrawing(it.copy(visible = !it.visible)) },
            onDelete = { viewModel.deleteDrawing(it) },
            onDismiss = { showDrawingsSheet = false }
        )
    }
}

@Composable
private fun MiniPaneWrapper(
    pane: ChartPaneState,
    chartType: ChartType,
    resetTrigger: Int,
    onSelectPane: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = TradeProThemeTokens.colors
    val inst = remember(pane.symbol) { InstrumentCatalog.find(pane.symbol) }
    Column(
        modifier = modifier
            .fillMaxHeight()
            .border(1.dp, ext.border)
            .clickable { onSelectPane(pane.symbol) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ext.secondaryBackground)
                .padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("${pane.symbol} · ${pane.timeframe.label}", fontFamily = MonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            pane.candles.lastOrNull()?.let {
                Text(formatPrice(it.close, inst.decimals), fontFamily = MonoFontFamily, fontSize = 11.sp, color = ext.bullish)
            }
        }
        TradingChartCanvas(
            symbol = pane.symbol,
            candles = pane.candles,
            decimals = inst.decimals,
            chartType = chartType,
            indicatorOutputs = emptyList(),
            drawings = emptyList(),
            activeDrawingTool = null,
            drawingColorHex = "#2962FF",
            crosshairEnabled = false,
            showVolume = false,
            resetTrigger = resetTrigger,
            onCreateDrawing = {},
            compactMode = true,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ChartToolbarChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    val ext = TradeProThemeTokens.colors
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else ext.cardBackground,
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else ext.border
        ),
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(14.dp),
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
