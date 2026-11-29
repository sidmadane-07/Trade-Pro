package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.domain.model.AlertConditionType
import com.example.domain.model.ChartDrawing
import com.example.domain.model.FirestoreDrawing
import com.example.domain.model.IndicatorConfig
import com.example.domain.model.IndicatorTemplate
import com.example.domain.model.InstrumentCatalog
import com.example.domain.model.PaperPosition
import com.example.domain.model.PaperSide
import com.example.domain.model.PaperStatus
import com.example.domain.model.PriceAlert
import com.example.domain.model.RsiFilter
import com.example.domain.model.ScreenerConfig
import com.example.domain.model.TrendFilter
import com.example.domain.model.UserProfile
import com.example.domain.model.Watchlist
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class TradeProFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    // --- User Profile ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId"
        emitAll(
            userDoc(userId).snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, OperationType.GET, path)
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val snap = userDoc(uid).get().await()
            if (!snap.exists()) {
                val user = auth.currentUser
                val name = user?.displayName?.trim()?.take(80)?.takeIf { it.isNotEmpty() } ?: "Trader"
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to name,
                    "email" to user?.email?.take(160),
                    "photoUrl" to user?.photoUrl?.toString()?.take(500),
                    "themeMode" to "DARK",
                    "defaultTimeframe" to "1h",
                    "defaultChartType" to "CANDLESTICK",
                    "paperBalance" to 100_000.0,
                    "paperStartingBalance" to 100_000.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userDoc(uid).set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserPreferences(
        displayName: String? = null,
        themeMode: String? = null,
        defaultTimeframe: String? = null,
        defaultChartType: String? = null,
        paperBalance: Double? = null,
        paperStartingBalance: Double? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            displayName?.trim()?.take(80)?.takeIf { it.isNotEmpty() }?.let { updates["displayName"] = it }
            themeMode?.takeIf { it in listOf("DARK", "LIGHT") }?.let { updates["themeMode"] = it }
            defaultTimeframe?.let { updates["defaultTimeframe"] = it }
            defaultChartType?.let { updates["defaultChartType"] = it }
            paperBalance?.coerceIn(0.0, 1_000_000_000.0)?.let { updates["paperBalance"] = it }
            paperStartingBalance?.coerceIn(100.0, 1_000_000_000.0)?.let { updates["paperStartingBalance"] = it }
            userDoc(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Watchlists ---

    fun observeWatchlists(userId: String): Flow<List<Watchlist>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/watchlists"
        emitAll(
            userDoc(userId).collection("watchlists")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Watchlist::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.sortOrder }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun ensureDefaultWatchlist(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/watchlists"
        return try {
            val snap = userDoc(uid).collection("watchlists").limit(1).get().await()
            if (snap.isEmpty) {
                createWatchlist("Core Markets", InstrumentCatalog.defaultWatchlistSymbols, favorite = true, sortOrder = 0L)
            } else {
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun createWatchlist(
        name: String,
        symbols: List<String>,
        favorite: Boolean = false,
        sortOrder: Long = 0L
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/watchlists"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Watchlist name cannot be blank" }
            val docRef = userDoc(uid).collection("watchlists").document()
            docPath = docRef.path
            val payload = mapOf(
                "name" to cleanName,
                "symbols" to symbols.map { it.trim().uppercase() }.distinct().take(60),
                "favorite" to favorite,
                "sortOrder" to sortOrder.coerceIn(0L, 1000L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateWatchlist(
        watchlistId: String,
        name: String? = null,
        symbols: List<String>? = null,
        favorite: Boolean? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/watchlists/$watchlistId"
        return try {
            require(watchlistId.isNotBlank())
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            name?.trim()?.take(60)?.takeIf { it.isNotEmpty() }?.let { updates["name"] = it }
            symbols?.let { updates["symbols"] = it.map { s -> s.trim().uppercase() }.distinct().take(60) }
            favorite?.let { updates["favorite"] = it }
            userDoc(uid).collection("watchlists").document(watchlistId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteWatchlist(watchlistId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/watchlists/$watchlistId"
        return try {
            require(watchlistId.isNotBlank())
            userDoc(uid).collection("watchlists").document(watchlistId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Chart Drawings ---

    fun observeDrawings(userId: String): Flow<List<ChartDrawing>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/drawings"
        emitAll(
            userDoc(userId).collection("drawings")
                .snapshots()
                .map { snap ->
                    snap.toObjects(FirestoreDrawing::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map { it.toDomain() }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun saveDrawing(drawing: ChartDrawing): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/drawings"
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection("drawings")
            val docRef = if (drawing.id.isNotBlank() && drawing.id.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
                col.document(drawing.id)
            } else {
                col.document()
            }
            docPath = docRef.path
            val payload = mapOf<String, Any?>(
                "symbol" to drawing.symbol.uppercase().take(24),
                "toolType" to drawing.toolType.name,
                "startTime" to drawing.startTime.coerceAtLeast(0L),
                "startPrice" to drawing.startPrice.coerceAtLeast(0.0),
                "endTime" to drawing.endTime.coerceAtLeast(0L),
                "endPrice" to drawing.endPrice.coerceAtLeast(0.0),
                "colorHex" to drawing.colorHex.take(10),
                "strokeWidth" to drawing.strokeWidth.toDouble().coerceIn(1.0, 12.0),
                "label" to drawing.label.take(120).takeIf { it.isNotEmpty() },
                "locked" to drawing.locked,
                "visible" to drawing.visible,
                "stopLossPrice" to drawing.stopLossPrice?.coerceAtLeast(0.0),
                "takeProfitPrice" to drawing.takeProfitPrice?.coerceAtLeast(0.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDrawing(drawing: ChartDrawing): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/drawings/${drawing.id}"
        return try {
            require(drawing.id.isNotBlank())
            val updates = mapOf<String, Any?>(
                "startTime" to drawing.startTime.coerceAtLeast(0L),
                "startPrice" to drawing.startPrice.coerceAtLeast(0.0),
                "endTime" to drawing.endTime.coerceAtLeast(0L),
                "endPrice" to drawing.endPrice.coerceAtLeast(0.0),
                "colorHex" to drawing.colorHex.take(10),
                "strokeWidth" to drawing.strokeWidth.toDouble().coerceIn(1.0, 12.0),
                "label" to drawing.label.take(120),
                "locked" to drawing.locked,
                "visible" to drawing.visible,
                "stopLossPrice" to drawing.stopLossPrice?.coerceAtLeast(0.0),
                "takeProfitPrice" to drawing.takeProfitPrice?.coerceAtLeast(0.0),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            userDoc(uid).collection("drawings").document(drawing.id).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteDrawing(drawingId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/drawings/$drawingId"
        return try {
            require(drawingId.isNotBlank())
            userDoc(uid).collection("drawings").document(drawingId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Indicator Templates ---

    fun observeIndicatorTemplates(userId: String): Flow<List<IndicatorTemplate>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/indicatorTemplates"
        emitAll(
            userDoc(userId).collection("indicatorTemplates")
                .snapshots()
                .map { it.toObjects(IndicatorTemplate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun saveIndicatorTemplate(name: String, configs: List<IndicatorConfig>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/indicatorTemplates"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty())
            val docRef = userDoc(uid).collection("indicatorTemplates").document()
            docPath = docRef.path
            val payload = mapOf(
                "name" to cleanName,
                "indicators" to configs.take(25).map { it.encode() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteIndicatorTemplate(templateId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/indicatorTemplates/$templateId"
        return try {
            require(templateId.isNotBlank())
            userDoc(uid).collection("indicatorTemplates").document(templateId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Price Alerts ---

    fun observeAlerts(userId: String): Flow<List<PriceAlert>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/alerts"
        emitAll(
            userDoc(userId).collection("alerts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PriceAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun createAlert(
        symbol: String,
        condition: AlertConditionType,
        targetValue: Double,
        timeframe: String,
        note: String?,
        expiresAtMillis: Long?
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/alerts"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("alerts").document()
            docPath = docRef.path
            val payload = mapOf<String, Any?>(
                "symbol" to symbol.uppercase().take(24),
                "conditionType" to condition.name,
                "targetValue" to targetValue,
                "timeframe" to timeframe.take(8),
                "note" to note?.trim()?.take(160)?.takeIf { it.isNotEmpty() },
                "active" to true,
                "triggered" to false,
                "expiresAtMillis" to expiresAtMillis?.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleAlertActive(alertId: String, active: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/alerts/$alertId"
        return try {
            require(alertId.isNotBlank())
            userDoc(uid).collection("alerts").document(alertId).update(
                mapOf("active" to active, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markAlertTriggered(alertId: String, triggeredPrice: Double): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/alerts/$alertId"
        return try {
            require(alertId.isNotBlank())
            userDoc(uid).collection("alerts").document(alertId).update(
                mapOf(
                    "active" to false,
                    "triggered" to true,
                    "triggeredPrice" to triggeredPrice.coerceAtLeast(0.0),
                    "triggeredAtMillis" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAlert(alertId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/alerts/$alertId"
        return try {
            require(alertId.isNotBlank())
            userDoc(uid).collection("alerts").document(alertId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Paper Trading Positions ---

    fun observePaperPositions(userId: String): Flow<List<PaperPosition>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/paperPositions"
        emitAll(
            userDoc(userId).collection("paperPositions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaperPosition::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.openedAtMillis }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun openPaperPosition(
        symbol: String,
        assetClass: String,
        side: PaperSide,
        quantity: Double,
        contractSize: Double,
        entryPrice: Double,
        stopLoss: Double?,
        takeProfit: Double?
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/paperPositions"
        return try {
            val uid = requireUserId()
            require(quantity > 0.0 && entryPrice > 0.0 && contractSize > 0.0)
            val docRef = userDoc(uid).collection("paperPositions").document()
            docPath = docRef.path
            val payload = mapOf<String, Any?>(
                "symbol" to symbol.uppercase().take(24),
                "assetClass" to assetClass.take(20),
                "side" to side.name,
                "status" to PaperStatus.OPEN.name,
                "quantity" to quantity.coerceIn(0.0001, 10_000_000.0),
                "contractSize" to contractSize.coerceIn(0.0001, 1_000_000.0),
                "entryPrice" to entryPrice,
                "stopLoss" to stopLoss?.takeIf { it > 0.0 },
                "takeProfit" to takeProfit?.takeIf { it > 0.0 },
                "openedAtMillis" to System.currentTimeMillis(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePositionSlTp(positionId: String, stopLoss: Double?, takeProfit: Double?): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/paperPositions/$positionId"
        return try {
            require(positionId.isNotBlank())
            val updates = mapOf<String, Any?>(
                "stopLoss" to stopLoss?.takeIf { it > 0.0 },
                "takeProfit" to takeProfit?.takeIf { it > 0.0 },
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            userDoc(uid).collection("paperPositions").document(positionId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun closePaperPosition(
        positionId: String,
        exitPrice: Double,
        realizedPnl: Double,
        newCashBalance: Double
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/paperPositions/$positionId"
        return try {
            require(positionId.isNotBlank() && exitPrice > 0.0)
            val batch = db.batch()
            val posRef = userDoc(uid).collection("paperPositions").document(positionId)
            batch.update(
                posRef,
                mapOf(
                    "status" to PaperStatus.CLOSED.name,
                    "exitPrice" to exitPrice,
                    "realizedPnl" to realizedPnl,
                    "closedAtMillis" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userDoc(uid),
                mapOf(
                    "paperBalance" to newCashBalance.coerceIn(0.0, 1_000_000_000.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- Saved Screener Configs ---

    fun observeScreenerConfigs(userId: String): Flow<List<ScreenerConfig>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/screenerConfigs"
        emitAll(
            userDoc(userId).collection("screenerConfigs")
                .snapshots()
                .map { it.toObjects(ScreenerConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun saveScreenerConfig(
        name: String,
        marketType: String,
        minChangePct: Double?,
        maxChangePct: Double?,
        rsiFilter: RsiFilter,
        trendFilter: TrendFilter
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/screenerConfigs"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty())
            val docRef = userDoc(uid).collection("screenerConfigs").document()
            docPath = docRef.path
            val payload = mapOf<String, Any?>(
                "name" to cleanName,
                "marketType" to marketType,
                "minChangePct" to minChangePct,
                "maxChangePct" to maxChangePct,
                "rsiFilter" to rsiFilter.name,
                "trendFilter" to trendFilter.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteScreenerConfig(configId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/screenerConfigs/$configId"
        return try {
            require(configId.isNotBlank())
            userDoc(uid).collection("screenerConfigs").document(configId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        userId: String,
        opType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val toLog = firestoreError ?: error
        if (auth.currentUser?.uid == userId) {
            handleFirestoreError(toLog, opType, path)
        }
    }
}
