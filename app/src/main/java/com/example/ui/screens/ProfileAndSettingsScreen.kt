package com.example.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.firebase.signOutUser
import com.example.ui.components.formatClockTime
import com.example.ui.components.formatCurrencyUsd
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TradeProThemeTokens
import com.example.ui.viewmodel.TradeProViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun ProfileAndSettingsScreen(
    viewModel: TradeProViewModel,
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onOpenPaperTrading: () -> Unit,
    onOpenAlerts: () -> Unit
) {
    val ext = TradeProThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val diagnostics by viewModel.providerDiagnostics.collectAsStateWithLifecycle()
    val metrics by viewModel.portfolioMetrics.collectAsStateWithLifecycle()
    val firebaseUser = Firebase.auth.currentUser

    var showEditNameDialog by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf(profile?.displayName ?: firebaseUser?.displayName ?: "Trader") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Profile Card
        item {
            Surface(
                color = ext.cardBackground,
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val photoUrl = profile?.photoUrl ?: firebaseUser?.photoUrl?.toString()
                    if (!photoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = photoUrl,
                            contentDescription = "User Avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(28.dp))
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile?.displayName ?: firebaseUser?.displayName ?: "Trader",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = profile?.email ?: firebaseUser?.email ?: "Google Account",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textSecondary
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CloudDone, contentDescription = null, tint = ext.bullish, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Firestore Cloud Sync Active", style = MaterialTheme.typography.labelSmall, color = ext.bullish)
                        }
                    }
                    IconButton(onClick = {
                        nameInput = profile?.displayName ?: firebaseUser?.displayName ?: "Trader"
                        showEditNameDialog = true
                    }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit Name")
                    }
                }
            }
        }

        // Quick Links to Paper Trading & Alerts
        item {
            Surface(
                color = ext.cardBackground,
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenPaperTrading)
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Paper Trading & Portfolio", fontWeight = FontWeight.SemiBold)
                                Text("Equity: ${formatCurrencyUsd(metrics.equity)} · ${metrics.openCount} open", style = MaterialTheme.typography.bodySmall, color = ext.textSecondary)
                            }
                        }
                    }
                    HorizontalDivider(color = ext.border)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenAlerts)
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = ext.warning)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Price & Indicator Alerts", fontWeight = FontWeight.SemiBold)
                                Text("Manage active alerts and trigger history", style = MaterialTheme.typography.bodySmall, color = ext.textSecondary)
                            }
                        }
                    }
                }
            }
        }

        // Appearance Settings
        item {
            Surface(
                color = ext.cardBackground,
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("AMOLED Dark Terminal Theme", fontWeight = FontWeight.SemiBold)
                            Text("Switch between Dark AMOLED and Light mode", style = MaterialTheme.typography.bodySmall, color = ext.textSecondary)
                        }
                    }
                    Switch(
                        checked = darkTheme,
                        onCheckedChange = onToggleTheme,
                        modifier = Modifier.testTag("settings_theme_switch")
                    )
                }
            }
        }

        // Market Data Providers & Diagnostics Panel (Admin Telemetry)
        item {
            Surface(
                color = ext.cardBackground,
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, ext.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Dns, contentDescription = null, tint = ext.info)
                        Spacer(Modifier.width(8.dp))
                        Text("Market Data Providers & Diagnostics", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    diagnostics.values.forEach { diag ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ext.elevatedSurface)
                                .padding(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(diag.provider.displayName, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(
                                    text = if (diag.connected) "CONNECTED · ${diag.latencyMs}ms" else "STANDBY",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (diag.connected) ext.bullish else ext.warning
                                )
                            }
                            Text(diag.rateLimitNote, style = MaterialTheme.typography.bodySmall, color = ext.textSecondary)
                            if (diag.lastSyncMillis > 0L) {
                                Text("Last sync: ${formatClockTime(diag.lastSyncMillis)}", fontFamily = MonoFontFamily, fontSize = 10.sp, color = ext.textSecondary)
                            }
                            if (!diag.lastError.isNullOrBlank()) {
                                Text("Note: ${diag.lastError}", style = MaterialTheme.typography.bodySmall, color = ext.bearish)
                            }
                        }
                    }
                    Text(
                        text = "Free public providers (Binance Live WS/REST, Yahoo Finance, ECB Frankfurter) operate with zero embedded secrets. Licensed real-time feeds (Twelve Data / Finnhub) can be configured server-side.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textSecondary
                    )
                }
            }
        }

        // Sign Out Button
        item {
            Button(
                onClick = {
                    signOutUser(credentialManager, scope)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ext.bearishContainer,
                    contentColor = ext.bearish
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("profile_sign_out_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sign Out", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = { Text("Update Display Name") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Trader Display Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateDisplayName(nameInput)
                    showEditNameDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEditNameDialog = false }) { Text("Cancel") } }
        )
    }
}
