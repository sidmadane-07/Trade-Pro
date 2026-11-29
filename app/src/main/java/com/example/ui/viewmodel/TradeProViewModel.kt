package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.TradeProFirestoreRepository
import com.example.data.local.PreferencesStore
import com.example.data.market.MarketRepository
import com.example.domain.engine.PaperTradingEngine
import com.example.domain.engine.PortfolioMetrics
import com.example.domain.engine.TechnicalIndicatorEngine
import com.example.domain.model.AlertConditionType
import com.example.domain.model.AssetClass
import com.example.domain.model.Candle
import com.example.domain.model.ChartDrawing
import com.example.domain.model.ChartLayoutMode
import com.example.domain.model.ChartType
import com.example.domain.model.DataProviderId
import com.example.domain.model.DrawingToolType
import com.example.domain.model.EconomicEvent
import com.example.domain.model.FeedLatency
import com.example.domain.model.IndicatorConfig
import com.example.domain.model.IndicatorOutput
import com.example.domain.model.IndicatorTemplate
import com.example.domain.model.IndicatorType
import com.example.domain.model.Instrument
import com.example.domain.model.InstrumentCatalog
import com.example.domain.model.NewsArticle
import com.example.domain.model.PaperPosition
import com.example.domain.model.PaperSide
import com.example.domain.model.PaperStatus
import com.example.domain.model.PriceAlert
import com.example.domain.model.ProviderDiagnostic
import com.example.domain.model.Quote
import com.example.domain.model.RsiFilter
import com.example.domain.model.ScreenerConfig
import com.example.domain.model.TechnicalAnalysisSummary
import com.example.domain.model.Timeframe
import com.example.domain.model.TrendFilter
import com.example.domain.model.UserProfile
import com.example.domain.model.Watchlist
import com.example.notifications.AlertNotificationHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class ChartPaneState(
    val symbol: String,
    val timeframe: Timeframe,
    val candles: List<Candle> = emptyList(),
    val loading: Boolean = false,
    val provider: DataProviderId = DataProviderId.BINANCE,
    val latency: FeedLatency = FeedLatency.REALTIME,
    val error: String? = null
)

data class ScreenerRow(
    val instrument: Instrument,
    val quote: Quote?,
    val rsi14: Double?,
    val emaTrend: String,
    val volatilityPct: Double?
)

class TradeProViewModel(
    private val currentUserId: String,
    private val firestoreRepo: TradeProFirestoreRepository,
    private val marketRepo: MarketRepository,
    private val prefsStore: PreferencesStore,
    private val appContext: Context
) : ViewModel() {

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _cloudSyncError = MutableStateFlow<String?>(null)
    val cloudSyncError: StateFlow<String?> = _cloudSyncError.asStateFlow()

    // --- Cloud-Synced User Streams (Two-Tier Flow Unwrapping) ---
    val userProfile: StateFlow<UserProfile?> = firestoreRepo.observeUserProfile(currentUserId)
        .safeFirestoreCatch("UserProfile", null)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val watchlists: StateFlow<List<Watchlist>> = firestoreRepo.observeWatchlists(currentUserId)
        .safeFirestoreCatch("Watchlists", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allDrawings: StateFlow<List<ChartDrawing>> = firestoreRepo.observeDrawings(currentUserId)
        .safeFirestoreCatch("Drawings", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val indicatorTemplates: StateFlow<List<IndicatorTemplate>> = firestoreRepo.observeIndicatorTemplates(currentUserId)
        .safeFirestoreCatch("IndicatorTemplates", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val alerts: StateFlow<List<PriceAlert>> = firestoreRepo.observeAlerts(currentUserId)
        .safeFirestoreCatch("Alerts", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val paperPositions: StateFlow<List<PaperPosition>> = firestoreRepo.observePaperPositions(currentUserId)
        .safeFirestoreCatch("PaperPositions", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val screenerConfigs: StateFlow<List<ScreenerConfig>> = firestoreRepo.observeScreenerConfigs(currentUserId)
        .safeFirestoreCatch("ScreenerConfigs", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // --- Live Market Data ---
    val quotes: StateFlow<Map<String, Quote>> = marketRepo.quotes
    val providerDiagnostics: StateFlow<Map<DataProviderId, ProviderDiagnostic>> = marketRepo.diagnostics

    // --- Chart Workspace State ---
    private val _activeSymbol = MutableStateFlow("BTCUSD")
    val activeSymbol: StateFlow<String> = _activeSymbol.asStateFlow()

    private val _activeTimeframe = MutableStateFlow(Timeframe.H1)
    val activeTimeframe: StateFlow<Timeframe> = _activeTimeframe.asStateFlow()

    private val _chartType = MutableStateFlow(ChartType.CANDLESTICK)
    val chartType: StateFlow<ChartType> = _chartType.asStateFlow()

    private val _layoutMode = MutableStateFlow(ChartLayoutMode.SINGLE)
    val layoutMode: StateFlow<ChartLayoutMode> = _layoutMode.asStateFlow()

    private val _primaryPane = MutableStateFlow(ChartPaneState("BTCUSD", Timeframe.H1, loading = true))
    val primaryPane: StateFlow<ChartPaneState> = _primaryPane.asStateFlow()

    private val _secondaryPanes = MutableStateFlow(
        listOf(
            ChartPaneState("ETHUSD", Timeframe.H1),
            ChartPaneState("XAUUSD", Timeframe.H1),
            ChartPaneState("EURUSD", Timeframe.H1)
        )
    )
    val secondaryPanes: StateFlow<List<ChartPaneState>> = _secondaryPanes.asStateFlow()

    // --- Technical Indicators ---
    private val _activeIndicators = MutableStateFlow(
        listOf(
            IndicatorConfig("ind_ema20", IndicatorType.EMA, period = 20, colorHex = "#2962FF"),
            IndicatorConfig("ind_ema50", IndicatorType.EMA, period = 50, colorHex = "#F59E0B"),
            IndicatorConfig("ind_rsi14", IndicatorType.RSI, period = 14, colorHex = "#A855F7")
        )
    )
    val activeIndicators: StateFlow<List<IndicatorConfig>> = _activeIndicators.asStateFlow()

    private val _indicatorOutputs = MutableStateFlow<List<IndicatorOutput>>(emptyList())
    val indicatorOutputs: StateFlow<List<IndicatorOutput>> = _indicatorOutputs.asStateFlow()

    private val _technicalSummary = MutableStateFlow<TechnicalAnalysisSummary?>(null)
    val technicalSummary: StateFlow<TechnicalAnalysisSummary?> = _technicalSummary.asStateFlow()

    // --- Drawing Tool State + Undo/Redo ---
    private val _selectedDrawingTool = MutableStateFlow<DrawingToolType?>(null)
    val selectedDrawingTool: StateFlow<DrawingToolType?> = _selectedDrawingTool.asStateFlow()

    private val _drawingColorHex = MutableStateFlow("#2962FF")
    val drawingColorHex: StateFlow<String> = _drawingColorHex.asStateFlow()

    private val _undoStack = MutableStateFlow<List<ChartDrawing>>(emptyList())
    private val _redoStack = MutableStateFlow<List<ChartDrawing>>(emptyList())
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    // --- Portfolio Metrics ---
    val portfolioMetrics: StateFlow<PortfolioMetrics> = combine(
        userProfile,
        paperPositions,
        quotes
    ) { profile, positions, quoteMap ->
        PaperTradingEngine.computePortfolioMetrics(
            cashBalance = profile?.paperBalance ?: 100_000.0,
            startingBalance = profile?.paperStartingBalance ?: 100_000.0,
            positions = positions,
            quotes = quoteMap
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        PortfolioMetrics(100_000.0, 100_000.0, 0.0, 0.0, 100_000.0, 0.0, 0, 0, 0.0, 0.0)
    )

    // --- Screener, News, Economic Calendar ---
    private val _screenerRows = MutableStateFlow<List<ScreenerRow>>(emptyList())
    val screenerRows: StateFlow<List<ScreenerRow>> = _screenerRows.asStateFlow()

    private val _screenerLoading = MutableStateFlow(false)
    val screenerLoading: StateFlow<Boolean> = _screenerLoading.asStateFlow()

    private val _newsArticles = MutableStateFlow<List<NewsArticle>>(emptyList())
    val newsArticles: StateFlow<List<NewsArticle>> = _newsArticles.asStateFlow()
    private val _newsError = MutableStateFlow<String?>(null)
    val newsError: StateFlow<String?> = _newsError.asStateFlow()
    private val _newsLoading = MutableStateFlow(false)
    val newsLoading: StateFlow<Boolean> = _newsLoading.asStateFlow()

    private val _economicEvents = MutableStateFlow<List<EconomicEvent>>(emptyList())
    val economicEvents: StateFlow<List<EconomicEvent>> = _economicEvents.asStateFlow()
    private val _calendarError = MutableStateFlow<String?>(null)
    val calendarError: StateFlow<String?> = _calendarError.asStateFlow()
    private val _calendarLoading = MutableStateFlow(false)
    val calendarLoading: StateFlow<Boolean> = _calendarLoading.asStateFlow()

    // Alert duplicate suppression map
    private val triggeredInSession = mutableSetOf<String>()
    private val previousPrices = mutableMapOf<String, Double>()

    init {
        bootstrapSession()
    }

    private fun bootstrapSession() {
        viewModelScope.launch {
            firestoreRepo.ensureUserProfile()
            firestoreRepo.ensureDefaultWatchlist()
        }
        marketRepo.startBinanceWebSocket()
        loadPrimaryChart(_activeSymbol.value, _activeTimeframe.value)
        startMarketPollingLoop()
        startLiveTickListeners()
        refreshNews()
        refreshEconomicCalendar()
        runScreenerScan(AssetClass.CRYPTO)
    }

    private fun startMarketPollingLoop() {
        viewModelScope.launch {
            while (isActive) {
                val watchedSymbols = (watchlists.value.flatMap { it.symbols } +
                    InstrumentCatalog.defaultWatchlistSymbols +
                    _activeSymbol.value +
                    paperPositions.value.filter { it.status == PaperStatus.OPEN.name }.map { it.symbol })
                    .distinct()
                marketRepo.refreshQuotes(watchedSymbols)
                delay(25_000L)
            }
        }
    }

    private fun startLiveTickListeners() {
        viewModelScope.launch {
            quotes.collect { quoteMap ->
                // Update last candle close live for primary pane if quote arrives
                val activeSym = _activeSymbol.value
                val liveQuote = quoteMap[activeSym]
                if (liveQuote != null && _primaryPane.value.candles.isNotEmpty() && _primaryPane.value.symbol == activeSym) {
                    val list = _primaryPane.value.candles.toMutableList()
                    val last = list.last()
                    val updated = last.copy(
                        close = liveQuote.price,
                        high = maxOf(last.high, liveQuote.price),
                        low = minOf(last.low, liveQuote.price)
                    )
                    list[list.lastIndex] = updated
                    _primaryPane.update { it.copy(candles = list, latency = liveQuote.latency, provider = liveQuote.provider) }
                }

                // Evaluate active price alerts & auto SL/TP on open paper positions
                evaluateAlerts(quoteMap)
                evaluatePaperSlTp(quoteMap)
            }
        }
    }

    private fun evaluateAlerts(quoteMap: Map<String, Quote>) {
        val now = System.currentTimeMillis()
        for (alert in alerts.value) {
            if (!alert.active || alert.triggered || alert.id in triggeredInSession) continue
            val exp = alert.expiresAtMillis
            if (exp != null && exp > 0 && now > exp) continue
            val q = quoteMap[alert.symbol] ?: continue
            val prev = previousPrices[alert.symbol] ?: q.price
            val cond = AlertConditionType.fromName(alert.conditionType)
            val hit = when (cond) {
                AlertConditionType.CROSSES_ABOVE -> prev < alert.targetValue && q.price >= alert.targetValue
                AlertConditionType.CROSSES_BELOW -> prev > alert.targetValue && q.price <= alert.targetValue
                AlertConditionType.GREATER_THAN -> q.price >= alert.targetValue
                AlertConditionType.LESS_THAN -> q.price <= alert.targetValue
                AlertConditionType.PERCENT_CHANGE -> q.changePercent >= alert.targetValue
                AlertConditionType.RSI_ABOVE, AlertConditionType.RSI_BELOW -> {
                    if (alert.symbol == _activeSymbol.value && _primaryPane.value.candles.size >= 16) {
                        val rsiVal = TechnicalIndicatorEngine.rsi(_primaryPane.value.candles.map { it.close }, 14).lastOrNull()
                        if (rsiVal != null) {
                            if (cond == AlertConditionType.RSI_ABOVE) rsiVal >= alert.targetValue else rsiVal <= alert.targetValue
                        } else false
                    } else false
                }
                AlertConditionType.EMA_CROSS_UP, AlertConditionType.EMA_CROSS_DOWN -> {
                    if (alert.symbol == _activeSymbol.value && _primaryPane.value.candles.size >= 25) {
                        val closes = _primaryPane.value.candles.map { it.close }
                        val e9 = TechnicalIndicatorEngine.ema(closes, 9)
                        val e21 = TechnicalIndicatorEngine.ema(closes, 21)
                        val n = closes.size
                        val p9 = e9[n - 2]; val p21 = e21[n - 2]; val c9 = e9[n - 1]; val c21 = e21[n - 1]
                        if (p9 != null && p21 != null && c9 != null && c21 != null) {
                            if (cond == AlertConditionType.EMA_CROSS_UP) p9 <= p21 && c9 > c21 else p9 >= p21 && c9 < c21
                        } else false
                    } else false
                }
                AlertConditionType.MACD_CROSS_UP -> {
                    if (alert.symbol == _activeSymbol.value && _primaryPane.value.candles.size >= 36) {
                        val (m, s, _) = TechnicalIndicatorEngine.macd(_primaryPane.value.candles.map { it.close }, 12, 26, 9)
                        val n = m.size
                        val pm = m[n - 2]; val ps = s[n - 2]; val cm = m[n - 1]; val cs = s[n - 1]
                        pm != null && ps != null && cm != null && cs != null && pm <= ps && cm > cs
                    } else false
                }
            }
            if (hit) {
                triggeredInSession.add(alert.id)
                val title = "TradePro Alert: ${alert.symbol}"
                val msg = "${cond.label} ${alert.targetValue} triggered at ${q.price}${alert.note?.let { " — $it" } ?: ""}"
                AlertNotificationHelper.sendAlertNotification(appContext, alert.id, title, msg)
                showToast(msg)
                viewModelScope.launch {
                    firestoreRepo.markAlertTriggered(alert.id, q.price)
                }
            }
        }
        quoteMap.forEach { (sym, q) -> previousPrices[sym] = q.price }
    }

    private fun evaluatePaperSlTp(quoteMap: Map<String, Quote>) {
        val openPositions = paperPositions.value.filter { PaperStatus.fromName(it.status) == PaperStatus.OPEN }
        for (pos in openPositions) {
            val q = quoteMap[pos.symbol] ?: continue
            val reason = PaperTradingEngine.isStopOrTargetHit(pos, q.price) ?: continue
            if ("sltp_${pos.id}" in triggeredInSession) continue
            triggeredInSession.add("sltp_${pos.id}")
            closePaperPosition(pos, q.price, reason)
        }
    }

    // --- Chart Actions ---

    fun selectSymbol(symbol: String) {
        val clean = symbol.trim().uppercase()
        _activeSymbol.value = clean
        loadPrimaryChart(clean, _activeTimeframe.value)
        viewModelScope.launch {
            prefsStore.saveChartWorkspace(clean, _activeTimeframe.value.code, _chartType.value.name)
            marketRepo.refreshQuotes(listOf(clean))
        }
    }

    fun selectTimeframe(timeframe: Timeframe) {
        _activeTimeframe.value = timeframe
        loadPrimaryChart(_activeSymbol.value, timeframe)
        if (_layoutMode.value != ChartLayoutMode.SINGLE) {
            loadSecondaryPanes(timeframe)
        }
        viewModelScope.launch {
            prefsStore.saveChartWorkspace(_activeSymbol.value, timeframe.code, _chartType.value.name)
            firestoreRepo.updateUserPreferences(defaultTimeframe = timeframe.code)
        }
    }

    fun selectChartType(type: ChartType) {
        _chartType.value = type
        viewModelScope.launch {
            prefsStore.saveChartWorkspace(_activeSymbol.value, _activeTimeframe.value.code, type.name)
            firestoreRepo.updateUserPreferences(defaultChartType = type.name)
        }
    }

    fun selectLayoutMode(mode: ChartLayoutMode) {
        _layoutMode.value = mode
        if (mode != ChartLayoutMode.SINGLE) {
            loadSecondaryPanes(_activeTimeframe.value)
        }
    }

    fun setSecondaryPaneSymbol(index: Int, symbol: String) {
        val list = _secondaryPanes.value.toMutableList()
        if (index !in list.indices) return
        list[index] = list[index].copy(symbol = symbol.uppercase(), loading = true)
        _secondaryPanes.value = list
        viewModelScope.launch {
            val res = marketRepo.loadCandles(symbol.uppercase(), _activeTimeframe.value)
            val updated = _secondaryPanes.value.toMutableList()
            if (index in updated.indices) {
                updated[index] = ChartPaneState(
                    symbol = symbol.uppercase(),
                    timeframe = _activeTimeframe.value,
                    candles = res.candles,
                    loading = false,
                    provider = res.provider,
                    latency = res.latency,
                    error = res.error
                )
                _secondaryPanes.value = updated
            }
        }
    }

    fun loadPrimaryChart(symbol: String, timeframe: Timeframe) {
        _primaryPane.value = _primaryPane.value.copy(symbol = symbol, timeframe = timeframe, loading = true, error = null)
        viewModelScope.launch {
            val res = marketRepo.loadCandles(symbol, timeframe)
            _primaryPane.value = ChartPaneState(
                symbol = symbol,
                timeframe = timeframe,
                candles = res.candles,
                loading = false,
                provider = res.provider,
                latency = res.latency,
                error = res.error
            )
            recalculateIndicatorsAndSummary(symbol, timeframe, res.candles)
        }
    }

    private fun loadSecondaryPanes(timeframe: Timeframe) {
        val panes = _secondaryPanes.value
        panes.forEachIndexed { idx, pane ->
            setSecondaryPaneSymbol(idx, pane.symbol)
        }
    }

    private fun recalculateIndicatorsAndSummary(symbol: String, timeframe: Timeframe, candles: List<Candle>) {
        viewModelScope.launch(Dispatchers.Default) {
            val configs = _activeIndicators.value
            val outputs = configs.filter { it.visible }.map { TechnicalIndicatorEngine.calculate(candles, it) }
            val inst = InstrumentCatalog.find(symbol)
            val summary = TechnicalIndicatorEngine.computeTechnicalSummary(symbol, timeframe, candles, inst.decimals)
            withContext(Dispatchers.Main) {
                _indicatorOutputs.value = outputs
                _technicalSummary.value = summary
            }
        }
    }

    // --- Indicators Actions ---

    fun addIndicator(type: IndicatorType, period: Int = type.defaultPeriod, colorHex: String = type.defaultColorHex) {
        val cfg = IndicatorConfig(
            id = "ind_${UUID.randomUUID().toString().take(8)}",
            type = type,
            period = period.coerceIn(2, 200),
            colorHex = colorHex
        )
        _activeIndicators.update { it + cfg }
        recalculateIndicatorsAndSummary(_activeSymbol.value, _activeTimeframe.value, _primaryPane.value.candles)
        showToast("Added ${type.shortName}($period)")
    }

    fun updateIndicator(updated: IndicatorConfig) {
        _activeIndicators.update { list -> list.map { if (it.id == updated.id) updated else it } }
        recalculateIndicatorsAndSummary(_activeSymbol.value, _activeTimeframe.value, _primaryPane.value.candles)
    }

    fun removeIndicator(id: String) {
        _activeIndicators.update { list -> list.filterNot { it.id == id } }
        recalculateIndicatorsAndSummary(_activeSymbol.value, _activeTimeframe.value, _primaryPane.value.candles)
    }

    fun saveCurrentIndicatorTemplate(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val res = firestoreRepo.saveIndicatorTemplate(name, _activeIndicators.value)
            showToast(if (res.isSuccess) "Template '$name' synced to cloud" else "Failed to save template")
        }
    }

    fun applyIndicatorTemplate(template: IndicatorTemplate) {
        val decoded = template.indicators.mapIndexedNotNull { idx, raw ->
            IndicatorConfig.decode(raw, "tpl_${template.id}_$idx")
        }
        _activeIndicators.value = decoded
        recalculateIndicatorsAndSummary(_activeSymbol.value, _activeTimeframe.value, _primaryPane.value.candles)
        showToast("Applied template '${template.name}'")
    }

    fun deleteIndicatorTemplate(templateId: String) {
        viewModelScope.launch { firestoreRepo.deleteIndicatorTemplate(templateId) }
    }

    // --- Drawing Actions (with Undo/Redo & Firestore Sync) ---

    fun selectDrawingTool(tool: DrawingToolType?) {
        _selectedDrawingTool.value = tool
    }

    fun setDrawingColor(hex: String) {
        _drawingColorHex.value = hex
    }

    fun addDrawing(drawing: ChartDrawing) {
        val withColor = drawing.copy(colorHex = _drawingColorHex.value)
        viewModelScope.launch {
            val res = firestoreRepo.saveDrawing(withColor)
            res.onSuccess { newId ->
                val saved = withColor.copy(id = newId)
                _undoStack.update { (it + saved).takeLast(30) }
                _redoStack.value = emptyList()
                syncUndoRedoFlags()
            }
        }
        _selectedDrawingTool.value = null
    }

    fun updateDrawing(drawing: ChartDrawing) {
        viewModelScope.launch { firestoreRepo.updateDrawing(drawing) }
    }

    fun deleteDrawing(drawing: ChartDrawing) {
        viewModelScope.launch {
            firestoreRepo.deleteDrawing(drawing.id)
            _redoStack.update { (it + drawing).takeLast(30) }
            syncUndoRedoFlags()
        }
    }

    fun undoLastDrawing() {
        val last = _undoStack.value.lastOrNull() ?: return
        _undoStack.update { it.dropLast(1) }
        _redoStack.update { (it + last).takeLast(30) }
        syncUndoRedoFlags()
        viewModelScope.launch { firestoreRepo.deleteDrawing(last.id) }
    }

    fun redoLastDrawing() {
        val item = _redoStack.value.lastOrNull() ?: return
        _redoStack.update { it.dropLast(1) }
        syncUndoRedoFlags()
        viewModelScope.launch {
            val res = firestoreRepo.saveDrawing(item)
            res.onSuccess { newId ->
                _undoStack.update { (it + item.copy(id = newId)).takeLast(30) }
                syncUndoRedoFlags()
            }
        }
    }

    private fun syncUndoRedoFlags() {
        _canUndo.value = _undoStack.value.isNotEmpty()
        _canRedo.value = _redoStack.value.isNotEmpty()
    }

    // --- Watchlist Actions ---

    fun createWatchlist(name: String, symbols: List<String> = listOf("BTCUSD", "ETHUSD", "XAUUSD")) {
        viewModelScope.launch {
            val res = firestoreRepo.createWatchlist(name, symbols, favorite = false, sortOrder = watchlists.value.size.toLong())
            showToast(if (res.isSuccess) "Watchlist '$name' created" else "Could not create watchlist")
        }
    }

    fun renameWatchlist(watchlistId: String, newName: String) {
        viewModelScope.launch { firestoreRepo.updateWatchlist(watchlistId, name = newName) }
    }

    fun deleteWatchlist(watchlistId: String) {
        viewModelScope.launch { firestoreRepo.deleteWatchlist(watchlistId) }
    }

    fun addSymbolToWatchlist(watchlist: Watchlist, symbol: String) {
        val clean = symbol.trim().uppercase()
        if (clean in watchlist.symbols) {
            showToast("$clean is already in ${watchlist.name}")
            return
        }
        viewModelScope.launch {
            firestoreRepo.updateWatchlist(watchlist.id, symbols = watchlist.symbols + clean)
            marketRepo.refreshQuotes(listOf(clean))
            showToast("Added $clean to ${watchlist.name}")
        }
    }

    fun removeSymbolFromWatchlist(watchlist: Watchlist, symbol: String) {
        viewModelScope.launch {
            firestoreRepo.updateWatchlist(watchlist.id, symbols = watchlist.symbols.filterNot { it == symbol })
        }
    }

    fun moveSymbolInWatchlist(watchlist: Watchlist, index: Int, delta: Int) {
        val target = index + delta
        if (index !in watchlist.symbols.indices || target !in watchlist.symbols.indices) return
        val mutable = watchlist.symbols.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(target, item)
        viewModelScope.launch {
            firestoreRepo.updateWatchlist(watchlist.id, symbols = mutable)
        }
    }

    fun toggleWatchlistFavorite(watchlist: Watchlist) {
        viewModelScope.launch {
            firestoreRepo.updateWatchlist(watchlist.id, favorite = !watchlist.favorite)
        }
    }

    // --- Alerts Actions ---

    fun createAlert(
        symbol: String,
        condition: AlertConditionType,
        targetValue: Double,
        timeframe: String,
        note: String?,
        expiresInHours: Int?
    ) {
        val expiresAt = expiresInHours?.takeIf { it > 0 }?.let { System.currentTimeMillis() + it * 3_600_000L }
        viewModelScope.launch {
            val res = firestoreRepo.createAlert(symbol, condition, targetValue, timeframe, note, expiresAt)
            showToast(if (res.isSuccess) "Alert created for $symbol" else "Failed to create alert")
        }
    }

    fun toggleAlert(alertId: String, active: Boolean) {
        viewModelScope.launch { firestoreRepo.toggleAlertActive(alertId, active) }
    }

    fun deleteAlert(alertId: String) {
        viewModelScope.launch { firestoreRepo.deleteAlert(alertId) }
    }

    // --- Paper Trading Actions ---

    fun placePaperOrder(
        symbol: String,
        side: PaperSide,
        quantity: Double,
        stopLoss: Double?,
        takeProfit: Double?
    ) {
        val inst = InstrumentCatalog.find(symbol)
        val livePrice = quotes.value[symbol]?.price
            ?: _primaryPane.value.takeIf { it.symbol == symbol }?.candles?.lastOrNull()?.close
        if (livePrice == null || livePrice <= 0.0) {
            showToast("Cannot place paper order — live price unavailable for $symbol")
            return
        }
        if (quantity <= 0.0) {
            showToast("Order quantity must be greater than zero")
            return
        }
        viewModelScope.launch {
            val res = firestoreRepo.openPaperPosition(
                symbol = inst.symbol,
                assetClass = inst.assetClass.name,
                side = side,
                quantity = quantity,
                contractSize = inst.contractSize,
                entryPrice = livePrice,
                stopLoss = stopLoss,
                takeProfit = takeProfit
            )
            showToast(
                if (res.isSuccess) "Paper ${side.name} $quantity ${inst.symbol} @ $livePrice"
                else "Failed to open paper position"
            )
        }
    }

    fun updatePaperSlTp(positionId: String, stopLoss: Double?, takeProfit: Double?) {
        viewModelScope.launch {
            val res = firestoreRepo.updatePositionSlTp(positionId, stopLoss, takeProfit)
            showToast(if (res.isSuccess) "Updated Stop Loss / Take Profit" else "Failed to update SL/TP")
        }
    }

    fun closePaperPosition(position: PaperPosition, overrideExitPrice: Double? = null, reason: String? = null) {
        val exitPrice = overrideExitPrice
            ?: quotes.value[position.symbol]?.price
            ?: position.entryPrice
        val realized = PaperTradingEngine.calculatePnl(position, exitPrice, quotes.value)
        val currentCash = userProfile.value?.paperBalance ?: 100_000.0
        val updatedCash = (currentCash + realized).coerceAtLeast(0.0)
        viewModelScope.launch {
            val res = firestoreRepo.closePaperPosition(position.id, exitPrice, realized, updatedCash)
            if (res.isSuccess) {
                val tag = reason?.let { " ($it)" } ?: ""
                showToast("Closed ${position.symbol}$tag: ${if (realized >= 0) "+" else ""}${"%.2f".format(realized)} USD")
            } else {
                showToast("Failed to close position")
            }
        }
    }

    fun resetPaperBalance(newStartingBalance: Double) {
        val valid = newStartingBalance.coerceIn(100.0, 10_000_000.0)
        viewModelScope.launch {
            val res = firestoreRepo.updateUserPreferences(paperBalance = valid, paperStartingBalance = valid)
            showToast(if (res.isSuccess) "Virtual paper balance set to $${"%.2f".format(valid)}" else "Failed to update balance")
        }
    }

    // --- Market Screener ---

    fun runScreenerScan(assetClass: AssetClass?) {
        viewModelScope.launch {
            _screenerLoading.value = true
            val targets = if (assetClass == null) {
                InstrumentCatalog.all.take(18)
            } else {
                InstrumentCatalog.all.filter { it.assetClass == assetClass }
            }
            marketRepo.refreshQuotes(targets.map { it.symbol })
            val rows = targets.map { inst ->
                val quote = quotes.value[inst.symbol]
                val candleRes = marketRepo.loadCandles(inst.symbol, Timeframe.D1)
                val candles = candleRes.candles
                val rsiVal = if (candles.size >= 16) {
                    TechnicalIndicatorEngine.rsi(candles.map { it.close }, 14).lastOrNull()
                } else null
                val trend = if (candles.size >= 22) {
                    val closes = candles.map { it.close }
                    val e9 = TechnicalIndicatorEngine.ema(closes, 9).lastOrNull()
                    val e21 = TechnicalIndicatorEngine.ema(closes, 21).lastOrNull()
                    when {
                        e9 != null && e21 != null && e9 > e21 -> "BULLISH"
                        e9 != null && e21 != null && e9 < e21 -> "BEARISH"
                        else -> "NEUTRAL"
                    }
                } else "NEUTRAL"
                val volPct = if (candles.size >= 15) {
                    val atr = TechnicalIndicatorEngine.atr(candles, 14).lastOrNull()
                    val last = candles.last().close
                    if (atr != null && last > 0) (atr / last) * 100.0 else null
                } else null
                ScreenerRow(inst, quotes.value[inst.symbol] ?: quote, rsiVal, trend, volPct)
            }
            _screenerRows.value = rows
            _screenerLoading.value = false
        }
    }

    fun saveScreenerPreset(
        name: String,
        marketType: String,
        minChangePct: Double?,
        maxChangePct: Double?,
        rsiFilter: RsiFilter,
        trendFilter: TrendFilter
    ) {
        viewModelScope.launch {
            val res = firestoreRepo.saveScreenerConfig(name, marketType, minChangePct, maxChangePct, rsiFilter, trendFilter)
            showToast(if (res.isSuccess) "Screener '$name' saved" else "Failed to save screener")
        }
    }

    fun deleteScreenerPreset(id: String) {
        viewModelScope.launch { firestoreRepo.deleteScreenerConfig(id) }
    }

    // --- News & Calendar ---

    fun refreshNews() {
        viewModelScope.launch {
            _newsLoading.value = true
            _newsError.value = null
            marketRepo.fetchNews()
                .onSuccess { _newsArticles.value = it }
                .onFailure { _newsError.value = it.localizedMessage ?: "News feed unavailable" }
            _newsLoading.value = false
        }
    }

    fun refreshEconomicCalendar() {
        viewModelScope.launch {
            _calendarLoading.value = true
            _calendarError.value = null
            marketRepo.fetchEconomicCalendar()
                .onSuccess { _economicEvents.value = it }
                .onFailure { _calendarError.value = it.localizedMessage ?: "Calendar feed unavailable" }
            _calendarLoading.value = false
        }
    }

    // --- Theme & Preferences ---

    fun toggleTheme(dark: Boolean) {
        viewModelScope.launch {
            prefsStore.setDarkTheme(dark)
            firestoreRepo.updateUserPreferences(themeMode = if (dark) "DARK" else "LIGHT")
        }
    }

    fun updateDisplayName(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val res = firestoreRepo.updateUserPreferences(displayName = name)
            showToast(if (res.isSuccess) "Profile updated" else "Failed to update profile")
        }
    }

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    private fun <T> Flow<T>.safeFirestoreCatch(tag: String, fallback: T): Flow<T> = this.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w("TradeProVM", "Firestore stream error ($tag)", rootError)
        _cloudSyncError.value = rootError.localizedMessage ?: "Cloud sync warning ($tag)"
        emit(fallback)
    }

    override fun onCleared() {
        super.onCleared()
        marketRepo.stopLiveStreams()
    }
}
