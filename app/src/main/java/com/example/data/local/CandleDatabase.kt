package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.domain.model.Candle

@Entity(
    tableName = "cached_candles",
    primaryKeys = ["symbol", "timeframe", "timestampMillis"]
)
data class CandleEntity(
    val symbol: String,
    val timeframe: String,
    val timestampMillis: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val cachedAtMillis: Long = System.currentTimeMillis()
) {
    fun toDomain(): Candle = Candle(
        timestampMillis = timestampMillis,
        open = open,
        high = high,
        low = low,
        close = close,
        volume = volume
    )
}

@Dao
interface CandleDao {
    @Query("SELECT * FROM cached_candles WHERE symbol = :symbol AND timeframe = :timeframe ORDER BY timestampMillis ASC")
    suspend fun getCandles(symbol: String, timeframe: String): List<CandleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(candles: List<CandleEntity>)

    @Query("DELETE FROM cached_candles WHERE symbol = :symbol AND timeframe = :timeframe")
    suspend fun deleteSeries(symbol: String, timeframe: String)

    @Query("DELETE FROM cached_candles WHERE cachedAtMillis < :cutoffMillis")
    suspend fun purgeStale(cutoffMillis: Long)
}

@Database(entities = [CandleEntity::class], version = 1, exportSchema = false)
abstract class TradeProDatabase : RoomDatabase() {
    abstract fun candleDao(): CandleDao

    companion object {
        @Volatile
        private var INSTANCE: TradeProDatabase? = null

        fun getInstance(context: Context): TradeProDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TradeProDatabase::class.java,
                    "tradepro_market_cache.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
