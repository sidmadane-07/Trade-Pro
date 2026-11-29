package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.TradeProFirestoreRepository
import com.example.data.firebase.authStateFlow
import com.example.data.local.LocalUserPrefs
import com.example.data.local.PreferencesStore
import com.example.data.local.TradeProDatabase
import com.example.data.market.MarketRepository
import com.example.domain.model.PaperSide
import com.example.notifications.AlertNotificationHelper
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChartWorkspaceScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.MarketsHubScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PaperTradingScreen
import com.example.ui.screens.ProfileAndSettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.SymbolSearchSheet
import com.example.ui.screens.WatchlistScreen
import com.example.ui.theme.TradeProTheme
import com.example.ui.theme.TradeProThemeTokens
import com.example.ui.viewmodel.TradeProViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AlertNotificationHelper.ensureChannel(applicationContext)
        setContent {
            TradeProRoot()
        }
    }
}

private enum class MainTab(val label: String, val icon: ImageVector, val testTag: String) {
    HOME("Home", Icons.Filled.Home, "nav_home"),
    CHART("Chart", Icons.Filled.CandlestickChart, "nav_chart"),
    MARKETS("Markets", Icons.Filled.Explore, "nav_markets"),
    WATCHLIST("Watchlist", Icons.Filled.Bookmark, "nav_watchlist"),
    PROFILE("Profile", Icons.Filled.Person, "nav_profile")
}

private sealed interface OverlayRoute {
    data object None : OverlayRoute
    data class PaperTrading(val symbol: String? = null, val side: PaperSide = PaperSide.BUY) : OverlayRoute
    data class Alerts(val symbol: String? = null) : OverlayRoute
}

@Composable
private fun TradeProRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsStore = remember { PreferencesStore(context.applicationContext) }
    val localPrefs by prefsStore.prefsFlow.collectAsStateWithLifecycle(initialValue = LocalUserPrefs())
    val currentUser by Firebase.auth.authStateFlow().collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    var showSplash by remember { mutableStateOf(true) }

    TradeProTheme(darkTheme = localPrefs.darkTheme) {
        when {
            showSplash -> SplashScreen(onFinished = { showSplash = false })
            !localPrefs.onboardingCompleted -> OnboardingScreen(
                onComplete = {
                    scope.launch { prefsStore.setOnboardingCompleted(true) }
                }
            )
            currentUser == null -> AuthScreen(onAuthSuccess = {})
            else -> {
                val uid = currentUser!!.uid
                key(uid) {
                    AuthenticatedTradeProApp(
                        currentUserId = uid,
                        darkTheme = localPrefs.darkTheme,
                        onToggleTheme = { dark -> scope.launch { prefsStore.setDarkTheme(dark) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedTradeProApp(
    currentUserId: String,
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit
) {
    val viewModel: TradeProViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val firestoreRepo = TradeProFirestoreRepository(db)
                val candleDao = TradeProDatabase.getInstance(app).candleDao()
                val marketRepo = MarketRepository(candleDao)
                val prefsStore = PreferencesStore(app)
                TradeProViewModel(currentUserId, firestoreRepo, marketRepo, prefsStore, app)
            }
        }
    )

    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val quotes by viewModel.quotes.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTab by remember { mutableStateOf(MainTab.HOME) }
    var marketsInitialTab by remember { mutableIntStateOf(0) }
    var overlayRoute by remember { mutableStateOf<OverlayRoute>(OverlayRoute.None) }
    var chartFullScreen by remember { mutableStateOf(false) }
    var showGlobalSearch by remember { mutableStateOf(false) }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    val openChartFor: (String) -> Unit = { sym ->
        viewModel.selectSymbol(sym)
        overlayRoute = OverlayRoute.None
        activeTab = MainTab.CHART
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavRail && !chartFullScreen && overlayRoute == OverlayRoute.None) {
                    NavigationBar(
                        containerColor = TradeProThemeTokens.colors.secondaryBackground
                    ) {
                        MainTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail && !chartFullScreen && overlayRoute == OverlayRoute.None) {
                    NavigationRail(
                        containerColor = TradeProThemeTokens.colors.secondaryBackground
                    ) {
                        MainTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (val overlay = overlayRoute) {
                        is OverlayRoute.PaperTrading -> PaperTradingScreen(
                            viewModel = viewModel,
                            initialSymbol = overlay.symbol,
                            initialSide = overlay.side,
                            onBack = { overlayRoute = OverlayRoute.None },
                            onOpenChart = openChartFor
                        )

                        is OverlayRoute.Alerts -> AlertsScreen(
                            viewModel = viewModel,
                            initialSymbol = overlay.symbol,
                            onBack = { overlayRoute = OverlayRoute.None },
                            onOpenChart = openChartFor
                        )

                        OverlayRoute.None -> when (activeTab) {
                            MainTab.HOME -> HomeDashboardScreen(
                                viewModel = viewModel,
                                onOpenChart = openChartFor,
                                onOpenPaperTrading = { overlayRoute = OverlayRoute.PaperTrading() },
                                onOpenAlerts = { overlayRoute = OverlayRoute.Alerts() },
                                onOpenMarketsTab = { idx ->
                                    marketsInitialTab = idx
                                    activeTab = MainTab.MARKETS
                                },
                                onOpenSymbolSearch = { showGlobalSearch = true }
                            )

                            MainTab.CHART -> ChartWorkspaceScreen(
                                viewModel = viewModel,
                                isFullScreen = chartFullScreen,
                                onToggleFullScreen = { chartFullScreen = it },
                                onOpenCreateAlert = { sym -> overlayRoute = OverlayRoute.Alerts(sym) },
                                onOpenPaperOrder = { sym, side -> overlayRoute = OverlayRoute.PaperTrading(sym, side) }
                            )

                            MainTab.MARKETS -> MarketsHubScreen(
                                viewModel = viewModel,
                                initialTab = marketsInitialTab,
                                onOpenChart = openChartFor
                            )

                            MainTab.WATCHLIST -> WatchlistScreen(
                                viewModel = viewModel,
                                onOpenChart = openChartFor
                            )

                            MainTab.PROFILE -> ProfileAndSettingsScreen(
                                viewModel = viewModel,
                                darkTheme = darkTheme,
                                onToggleTheme = { dark ->
                                    onToggleTheme(dark)
                                    viewModel.toggleTheme(dark)
                                },
                                onOpenPaperTrading = { overlayRoute = OverlayRoute.PaperTrading() },
                                onOpenAlerts = { overlayRoute = OverlayRoute.Alerts() }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showGlobalSearch) {
        SymbolSearchSheet(
            quotes = quotes,
            onDismiss = { showGlobalSearch = false },
            onSelectSymbol = {
                showGlobalSearch = false
                openChartFor(it)
            }
        )
    }
}
