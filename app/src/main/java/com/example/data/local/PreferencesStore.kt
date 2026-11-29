package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.tradeProDataStore by preferencesDataStore(name = "tradepro_prefs")

data class LocalUserPrefs(
    val darkTheme: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val lastSymbol: String = "BTCUSD",
    val lastTimeframe: String = "1h",
    val lastChartType: String = "CANDLESTICK"
)

class PreferencesStore(private val context: Context) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val LAST_SYMBOL = stringPreferencesKey("last_symbol")
        val LAST_TIMEFRAME = stringPreferencesKey("last_timeframe")
        val LAST_CHART_TYPE = stringPreferencesKey("last_chart_type")
    }

    val prefsFlow: Flow<LocalUserPrefs> = context.applicationContext.tradeProDataStore.data.map { p ->
        LocalUserPrefs(
            darkTheme = p[Keys.DARK_THEME] ?: true,
            onboardingCompleted = p[Keys.ONBOARDING_COMPLETED] ?: false,
            lastSymbol = p[Keys.LAST_SYMBOL] ?: "BTCUSD",
            lastTimeframe = p[Keys.LAST_TIMEFRAME] ?: "1h",
            lastChartType = p[Keys.LAST_CHART_TYPE] ?: "CANDLESTICK"
        )
    }

    suspend fun setDarkTheme(dark: Boolean) {
        context.applicationContext.tradeProDataStore.edit { it[Keys.DARK_THEME] = dark }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.applicationContext.tradeProDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun saveChartWorkspace(symbol: String, timeframe: String, chartType: String) {
        context.applicationContext.tradeProDataStore.edit {
            it[Keys.LAST_SYMBOL] = symbol
            it[Keys.LAST_TIMEFRAME] = timeframe
            it[Keys.LAST_CHART_TYPE] = chartType
        }
    }
}
