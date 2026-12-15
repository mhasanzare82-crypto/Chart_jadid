package com.mhasanzare82.chartjadid.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(
    tableName = "instruments",
    primaryKeys = ["providerId", "marketType", "symbol"],
    indices = [Index(value = ["symbol"]), Index(value = ["displayName"])]
)
data class InstrumentEntity(
    val providerId: String,
    val marketType: String,
    val symbol: String,
    val displayName: String,
    val baseAsset: String?,
    val quoteAsset: String?,
    val hasTicker: Boolean,
    val hasCandles: Boolean,
    val updatedAt: Long
)

@Entity(tableName = "ticker_snapshots", primaryKeys = ["providerId", "marketType", "symbol"])
data class TickerEntity(
    val providerId: String,
    val marketType: String,
    val symbol: String,
    val lastPrice: String?,
    val change24h: String?,
    val payload: String,
    val capturedAt: Long
)

@Entity(
    tableName = "market_candles",
    primaryKeys = ["providerId", "marketType", "symbol", "interval", "time"],
    indices = [Index(value = ["symbol", "interval"])]
)
data class CandleEntity(
    val providerId: String,
    val marketType: String,
    val symbol: String,
    val interval: String,
    val time: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val cachedAt: Long
)

@Entity(tableName = "provider_sync", primaryKeys = ["providerId", "marketType"])
data class ProviderSyncEntity(
    val providerId: String,
    val marketType: String,
    val startedAt: Long,
    val completedAt: Long,
    val itemCount: Int,
    val status: String,
    val error: String?
)

@Dao
interface MarketDao {
    @Query("SELECT * FROM instruments WHERE symbol LIKE '%' || :query || '%' OR displayName LIKE '%' || :query || '%' OR baseAsset LIKE '%' || :query || '%' OR quoteAsset LIKE '%' || :query || '%' ORDER BY providerId, marketType, symbol LIMIT 300")
    suspend fun search(query: String): List<InstrumentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInstruments(items: List<InstrumentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTicker(item: TickerEntity)

    @Query("SELECT * FROM ticker_snapshots WHERE providerId = :provider AND marketType = :market AND symbol = :symbol")
    suspend fun ticker(provider: String, market: String, symbol: String): TickerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCandles(items: List<CandleEntity>)

    @Query("SELECT * FROM market_candles WHERE providerId = :provider AND marketType = :market AND symbol = :symbol AND interval = :interval ORDER BY time ASC LIMIT 2000")
    suspend fun candles(provider: String, market: String, symbol: String, interval: String): List<CandleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSync(item: ProviderSyncEntity)

    @Query("SELECT * FROM provider_sync WHERE providerId = :provider AND marketType = :market")
    suspend fun sync(provider: String, market: String): ProviderSyncEntity?

    @Query("DELETE FROM instruments WHERE updatedAt < :cutoff")
    suspend fun pruneInstruments(cutoff: Long)

    @Query("DELETE FROM market_candles WHERE cachedAt < :cutoff")
    suspend fun pruneCandles(cutoff: Long)
}

@Database(
    entities = [InstrumentEntity::class, TickerEntity::class, CandleEntity::class, ProviderSyncEntity::class],
    version = 2,
    exportSchema = false
)
abstract class MarketDatabase : RoomDatabase() {
    abstract fun marketDao(): MarketDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS market_candles (" +
                        "providerId TEXT NOT NULL, marketType TEXT NOT NULL, symbol TEXT NOT NULL, " +
                        "interval TEXT NOT NULL, time INTEGER NOT NULL, open REAL NOT NULL, " +
                        "high REAL NOT NULL, low REAL NOT NULL, close REAL NOT NULL, " +
                        "volume REAL NOT NULL, cachedAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(providerId, marketType, symbol, interval, time))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_market_candles_symbol_interval ON market_candles(symbol, interval)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS provider_sync (" +
                        "providerId TEXT NOT NULL, marketType TEXT NOT NULL, startedAt INTEGER NOT NULL, " +
                        "completedAt INTEGER NOT NULL, itemCount INTEGER NOT NULL, status TEXT NOT NULL, " +
                        "error TEXT, PRIMARY KEY(providerId, marketType))"
                )
            }
        }

        @Volatile
        private var INSTANCE: MarketDatabase? = null

        fun get(context: Context): MarketDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                MarketDatabase::class.java,
                "market-cache.db"
            )
                .addMigrations(MIGRATION_1_2)
                .build()
                .also { INSTANCE = it }
        }
    }
}
