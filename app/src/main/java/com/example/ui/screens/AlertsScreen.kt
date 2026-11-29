package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AlertConditionType
import com.example.ui.components.formatShortDateTime
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TradeProThemeTokens
import com.example.ui.viewmodel.TradeProViewModel

@Composable
fun AlertsScreen(
    viewModel: TradeProViewModel,
    initialSymbol: String? = null,
    onBack: () -> Unit,
    onOpenChart: (String) -> Unit
) {
    BackHandler { onBack() }

    val ext = TradeProThemeTokens.colors
    val context = LocalContext.current
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val quotes by viewModel.quotes.collectAsStateWithLifecycle()
    val activeSymbol by viewModel.activeSymbol.collectAsStateWithLifecycle()

    var tabIndex by remember { mutableIntStateOf(0) }
    var showCreateDialog by remember(initialSymbol) { mutableStateOf(initialSymbol != null) }
    var notifGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifGranted = granted
    }

    val activeAlerts = remember(alerts) { alerts.filter { !it.triggered } }
    val historyAlerts = remember(alerts) { alerts.filter { it.triggered } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("alerts_add_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Create Price Alert")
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
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("alerts_back_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column {
                    Text("Price & Indicator Alerts", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Cloud synced · Duplicate-safe trigger engine", style = MaterialTheme.typography.bodySmall, color = ext.textSecondary)
                }
            }

            if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Enable Android notifications to receive instant alert pings.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                            Text("Enable")
                        }
                    }
                }
            }

            TabRow(selectedTabIndex = tabIndex, containerColor = ext.secondaryBackground) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Active (${activeAlerts.size})") })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Triggered (${historyAlerts.size})") })
            }

            val list = if (tabIndex == 0) activeAlerts else historyAlerts
            LazyColumn(
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (list.isEmpty()) {
                    item {
                        Text(
                            text = if (tabIndex == 0) "No active alerts. Tap + to monitor price, % change, RSI, EMA, or MACD." else "No alerts have triggered yet.",
                            color = ext.textSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                items(list, key = { it.id }) { alert ->
                    val cond = AlertConditionType.fromName(alert.conditionType)
                    Surface(
                        color = ext.cardBackground,
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenChart(alert.symbol) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Filled.NotificationsActive,
                                        contentDescription = null,
                                        tint = if (alert.triggered) ext.bullish else MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("${alert.symbol} (${alert.timeframe})", fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text("${cond.label} ${alert.targetValue}", fontFamily = MonoFontFamily, fontSize = 12.sp)
                                if (!alert.note.isNullOrBlank()) {
                                    Text(alert.note, style = MaterialTheme.typography.bodySmall, color = ext.textSecondary)
                                }
                                if (alert.triggered && alert.triggeredPrice != null) {
                                    Text(
                                        "Triggered @ ${alert.triggeredPrice} · ${formatShortDateTime(alert.triggeredAtMillis ?: 0L)}",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.sp,
                                        color = ext.bullish
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!alert.triggered) {
                                    Switch(
                                        checked = alert.active,
                                        onCheckedChange = { viewModel.toggleAlert(alert.id, it) }
                                    )
                                }
                                IconButton(onClick = { viewModel.deleteAlert(alert.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete Alert", tint = ext.bearish)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        val defaultSym = initialSymbol ?: activeSymbol
        val defaultPrice = quotes[defaultSym]?.price?.let { "%.2f".format(it) } ?: "100.0"
        var sym by remember { mutableStateOf(defaultSym) }
        var condition by remember { mutableStateOf(AlertConditionType.CROSSES_ABOVE) }
        var targetStr by remember { mutableStateOf(defaultPrice) }
        var note by remember { mutableStateOf("") }
        var expireHours by remember { mutableStateOf("24") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Price / Indicator Alert") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = sym, onValueChange = { sym = it.uppercase() }, label = { Text("Symbol (e.g. BTCUSD)") }, singleLine = true)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AlertConditionType.entries.forEach { c ->
                            FilterChip(selected = condition == c, onClick = { condition = c }, label = { Text(c.label, fontSize = 11.sp) })
                        }
                    }
                    OutlinedTextField(
                        value = targetStr,
                        onValueChange = { targetStr = it },
                        label = { Text("Target Value (Price, %, or RSI)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = expireHours,
                        onValueChange = { expireHours = it },
                        label = { Text("Expires in Hours (Opt)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note (Optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val target = targetStr.toDoubleOrNull() ?: 0.0
                    if (sym.isNotBlank()) {
                        viewModel.createAlert(sym, condition, target, "1h", note, expireHours.toIntOrNull())
                        showCreateDialog = false
                    }
                }) { Text("Create Alert") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } }
        )
    }
}
