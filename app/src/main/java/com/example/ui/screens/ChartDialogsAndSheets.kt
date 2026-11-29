package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AssetClass
import com.example.domain.model.ChartDrawing
import com.example.domain.model.IndicatorCategory
import com.example.domain.model.IndicatorConfig
import com.example.domain.model.IndicatorTemplate
import com.example.domain.model.IndicatorType
import com.example.domain.model.InstrumentCatalog
import com.example.domain.model.Quote
import com.example.ui.components.InstrumentTickerRow
import com.example.ui.components.parseHexColor
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TradeProThemeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SymbolSearchSheet(
    quotes: Map<String, Quote>,
    onDismiss: () -> Unit,
    onSelectSymbol: (String) -> Unit
) {
    val ext = TradeProThemeTokens.colors
    var query by remember { mutableStateOf("") }
    var selectedClass by remember { mutableStateOf<AssetClass?>(null) }

    val filtered = remember(query, selectedClass) {
        InstrumentCatalog.search(query, selectedClass)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ext.secondaryBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text("Symbol Search", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search BTCUSD, XAUUSD, EURUSD, AAPL, RELIANCE...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("symbol_search_input"),
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedClass == null,
                    onClick = { selectedClass = null },
                    label = { Text("All") }
                )
                AssetClass.entries.forEach { ac ->
                    FilterChip(
                        selected = selectedClass == ac,
                        onClick = { selectedClass = ac },
                        label = { Text(ac.label) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (query.trim().length >= 2 && filtered.none { it.symbol.equals(query.trim(), ignoreCase = true) }) {
                    item {
                        Button(
                            onClick = { onSelectSymbol(query.trim().uppercase()) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Open Custom Ticker '${query.trim().uppercase()}'")
                        }
                    }
                }
                items(filtered, key = { it.symbol }) { inst ->
                    InstrumentTickerRow(
                        instrument = inst,
                        quote = quotes[inst.symbol],
                        onClick = { onSelectSymbol(inst.symbol) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IndicatorsLibrarySheet(
    activeIndicators: List<IndicatorConfig>,
    templates: List<IndicatorTemplate>,
    onAdd: (IndicatorType, Int, String) -> Unit,
    onUpdate: (IndicatorConfig) -> Unit,
    onRemove: (String) -> Unit,
    onSaveTemplate: (String) -> Unit,
    onApplyTemplate: (IndicatorTemplate) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = TradeProThemeTokens.colors
    var selectedTab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<IndicatorCategory?>(null) }
    var templateName by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ext.secondaryBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text("Technical Indicators", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            TabRow(selectedTabIndex = selectedTab, containerColor = Color.Transparent) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Library (25)") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Active (${activeIndicators.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Templates") })
            }
            Spacer(Modifier.height(10.dp))

            when (selectedTab) {
                0 -> {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Search EMA, RSI, MACD, Ichimoku, Supertrend...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(selected = category == null, onClick = { category = null }, label = { Text("All") })
                        IndicatorCategory.entries.forEach { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat.label) })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    val items = remember(search, category) {
                        IndicatorType.entries.filter { ind ->
                            (category == null || ind.category == category) &&
                                (search.isBlank() || ind.shortName.contains(search, true) || ind.fullName.contains(search, true))
                        }
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(items, key = { it.name }) { type ->
                            Surface(
                                color = ext.cardBackground,
                                shape = RoundedCornerShape(10.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onAdd(type, type.defaultPeriod, type.defaultColorHex) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${type.shortName} · ${type.fullName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${type.category.label} · ${if (type.isOverlay) "Price Overlay" else "Lower Pane"} · Default ${type.defaultPeriod}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ext.textSecondary
                                        )
                                    }
                                    Icon(Icons.Filled.Add, contentDescription = "Add ${type.shortName}", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (activeIndicators.isEmpty()) {
                        Text("No indicators active. Add one from the Library tab.", color = ext.textSecondary, modifier = Modifier.padding(16.dp))
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(activeIndicators, key = { it.id }) { cfg ->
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
                                                Box(
                                                    modifier = Modifier
                                                        .size(12.dp)
                                                        .clip(CircleShape)
                                                        .background(parseHexColor(cfg.colorHex))
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text("${cfg.type.shortName}(${cfg.period})", fontWeight = FontWeight.Bold)
                                            }
                                            Row {
                                                IconButton(onClick = { onUpdate(cfg.copy(visible = !cfg.visible)) }) {
                                                    Icon(
                                                        if (cfg.visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                                        contentDescription = "Toggle Visibility"
                                                    )
                                                }
                                                IconButton(onClick = { onRemove(cfg.id) }) {
                                                    Icon(Icons.Filled.Delete, contentDescription = "Remove Indicator", tint = ext.bearish)
                                                }
                                            }
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Period:", style = MaterialTheme.typography.bodySmall, color = ext.textSecondary)
                                            listOf(9, 14, 20, 50, 100, 200).forEach { p ->
                                                Surface(
                                                    color = if (cfg.period == p) MaterialTheme.colorScheme.primary else ext.elevatedSurface,
                                                    shape = RoundedCornerShape(6.dp),
                                                    modifier = Modifier.clickable { onUpdate(cfg.copy(period = p)) }
                                                ) {
                                                    Text(
                                                        text = p.toString(),
                                                        fontFamily = MonoFontFamily,
                                                        fontSize = 11.sp,
                                                        color = if (cfg.period == p) Color.White else MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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

                2 -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = templateName,
                            onValueChange = { templateName = it },
                            placeholder = { Text("Template name (e.g. Swing Setup)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        Button(
                            onClick = {
                                if (templateName.isNotBlank()) {
                                    onSaveTemplate(templateName)
                                    templateName = ""
                                }
                            },
                            enabled = templateName.isNotBlank() && activeIndicators.isNotEmpty()
                        ) {
                            Text("Save")
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = ext.border)
                    Spacer(Modifier.height(8.dp))
                    if (templates.isEmpty()) {
                        Text("No saved cloud templates yet.", color = ext.textSecondary, modifier = Modifier.padding(12.dp))
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(templates, key = { it.id }) { tpl ->
                                Surface(
                                    color = ext.cardBackground,
                                    shape = RoundedCornerShape(10.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onApplyTemplate(tpl) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(tpl.name, fontWeight = FontWeight.Bold)
                                            Text("${tpl.indicators.size} indicators · Cloud synced", style = MaterialTheme.typography.bodySmall, color = ext.textSecondary)
                                        }
                                        IconButton(onClick = { onDeleteTemplate(tpl.id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete Template", tint = ext.bearish)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrawingsManagerSheet(
    drawings: List<ChartDrawing>,
    onToggleLock: (ChartDrawing) -> Unit,
    onToggleVisible: (ChartDrawing) -> Unit,
    onDelete: (ChartDrawing) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = TradeProThemeTokens.colors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = ext.secondaryBackground) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .padding(16.dp)
        ) {
            Text("Saved Drawings (${drawings.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            if (drawings.isEmpty()) {
                Text(
                    "No drawings on this chart yet. Pick any tool in the Draw ribbon and tap on the chart to place anchor points.",
                    color = ext.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(drawings, key = { it.id }) { d ->
                        Surface(
                            color = ext.cardBackground,
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(parseHexColor(d.colorHex))
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(d.toolType.label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${d.symbol} · ${"%.2f".format(d.startPrice)} -> ${"%.2f".format(d.endPrice)}",
                                            fontFamily = MonoFontFamily,
                                            fontSize = 11.sp,
                                            color = ext.textSecondary
                                        )
                                    }
                                }
                                Row {
                                    IconButton(onClick = { onToggleLock(d) }) {
                                        Icon(if (d.locked) Icons.Filled.Lock else Icons.Filled.LockOpen, contentDescription = "Lock")
                                    }
                                    IconButton(onClick = { onToggleVisible(d) }) {
                                        Icon(if (d.visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff, contentDescription = "Visibility")
                                    }
                                    IconButton(onClick = { onDelete(d) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = ext.bearish)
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
