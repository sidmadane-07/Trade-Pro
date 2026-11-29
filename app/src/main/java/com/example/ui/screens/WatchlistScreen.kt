package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.InstrumentCatalog
import com.example.ui.components.InstrumentTickerRow
import com.example.ui.theme.TradeProThemeTokens
import com.example.ui.viewmodel.TradeProViewModel

@Composable
fun WatchlistScreen(
    viewModel: TradeProViewModel,
    onOpenChart: (String) -> Unit
) {
    val ext = TradeProThemeTokens.colors
    val watchlists by viewModel.watchlists.collectAsStateWithLifecycle()
    val quotes by viewModel.quotes.collectAsStateWithLifecycle()

    var selectedIdx by remember { mutableIntStateOf(0) }
    var sortMode by remember { mutableStateOf("CUSTOM") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showAddSymbolSheet by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf("") }

    val safeIdx = selectedIdx.coerceIn(0, (watchlists.size - 1).coerceAtLeast(0))
    val activeWatchlist = watchlists.getOrNull(safeIdx)

    val displayedSymbols = remember(activeWatchlist, quotes, sortMode) {
        val base = activeWatchlist?.symbols ?: emptyList()
        when (sortMode) {
            "GAINERS" -> base.sortedByDescending { quotes[it]?.changePercent ?: Double.NEGATIVE_INFINITY }
            "LOSERS" -> base.sortedBy { quotes[it]?.changePercent ?: Double.POSITIVE_INFINITY }
            "ALPHA" -> base.sorted()
            else -> base
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (activeWatchlist != null) {
                FloatingActionButton(
                    onClick = { showAddSymbolSheet = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("watchlist_add_symbol_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add Symbol to Watchlist")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ext.secondaryBackground)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Watchlists", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Cloud synced · ${watchlists.size} list${if (watchlists.size != 1) "s" else ""}", style = MaterialTheme.typography.bodySmall, color = ext.textSecondary)
                }
                Button(
                    onClick = {
                        nameInput = ""
                        showCreateDialog = true
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("watchlist_new_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New List")
                }
            }

            // Watchlist Selector Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                watchlists.forEachIndexed { idx, wl ->
                    FilterChip(
                        selected = idx == safeIdx,
                        onClick = { selectedIdx = idx },
                        label = { Text("${if (wl.favorite) "★ " else ""}${wl.name} (${wl.symbols.size})") }
                    )
                }
            }

            if (activeWatchlist != null) {
                // Actions & Sort Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CUSTOM" to "Custom", "GAINERS" to "Gainers", "LOSERS" to "Losers", "ALPHA" to "A-Z").forEach { (key, label) ->
                            FilterChip(
                                selected = sortMode == key,
                                onClick = { sortMode = key },
                                label = { Text(label) }
                            )
                        }
                    }
                    Row {
                        IconButton(onClick = { viewModel.toggleWatchlistFavorite(activeWatchlist) }) {
                            Icon(
                                if (activeWatchlist.favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = "Favorite Watchlist",
                                tint = if (activeWatchlist.favorite) ext.warning else ext.textSecondary
                            )
                        }
                        IconButton(onClick = {
                            nameInput = activeWatchlist.name
                            showRenameDialog = true
                        }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Rename Watchlist")
                        }
                        if (watchlists.size > 1) {
                            IconButton(onClick = {
                                viewModel.deleteWatchlist(activeWatchlist.id)
                                selectedIdx = 0
                            }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete Watchlist", tint = ext.bearish)
                            }
                        }
                    }
                }

                LazyColumn(
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(displayedSymbols, key = { _, s -> s }) { idx, sym ->
                        val inst = InstrumentCatalog.find(sym)
                        InstrumentTickerRow(
                            instrument = inst,
                            quote = quotes[sym],
                            onClick = { onOpenChart(sym) },
                            trailingAction = {
                                Row {
                                    if (sortMode == "CUSTOM") {
                                        IconButton(
                                            onClick = { viewModel.moveSymbolInWatchlist(activeWatchlist, idx, -1) },
                                            enabled = idx > 0,
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(Icons.Filled.ArrowUpward, contentDescription = "Move Up", modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(
                                            onClick = { viewModel.moveSymbolInWatchlist(activeWatchlist, idx, 1) },
                                            enabled = idx < displayedSymbols.lastIndex,
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(Icons.Filled.ArrowDownward, contentDescription = "Move Down", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    IconButton(
                                        onClick = { viewModel.removeSymbolFromWatchlist(activeWatchlist, sym) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Remove $sym", modifier = Modifier.size(16.dp), tint = ext.bearish)
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Watchlist") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Watchlist Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (nameInput.isNotBlank()) {
                        viewModel.createWatchlist(nameInput)
                        showCreateDialog = false
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } }
        )
    }

    if (showRenameDialog && activeWatchlist != null) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Watchlist") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("New Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (nameInput.isNotBlank()) {
                        viewModel.renameWatchlist(activeWatchlist.id, nameInput)
                        showRenameDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAddSymbolSheet && activeWatchlist != null) {
        SymbolSearchSheet(
            quotes = quotes,
            onDismiss = { showAddSymbolSheet = false },
            onSelectSymbol = { sym ->
                viewModel.addSymbolToWatchlist(activeWatchlist, sym)
                showAddSymbolSheet = false
            }
        )
    }
}
