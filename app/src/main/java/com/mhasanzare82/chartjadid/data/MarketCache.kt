package com.mhasanzare82.chartjadid.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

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

@Dao
interface MarketDao {
    @Query("SELECT * FROM instruments WHERE symbol LIKE '%' || :query || '%' OR displayName LIKE '%' || :query || '%' ORDER BY providerId, symbol LIMIT 250")
    suspend fun search(query: String): List<InstrumentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInstruments(items: List<InstrumentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTicker(item: TickerEntity)

    @Query("SELECT * FROM ticker_snapshots WHERE providerId = :provider AND marketType = :market AND symbol = :symbol")
    suspend fun ticker(provider: String, market: String, symbol: String): TickerEntity?

    @Query("DELETE FROM instruments WHERE updatedAt < :cutoff")
    suspend fun pruneInstruments(cutoff: Long)
}

@Database(entities = [InstrumentEntity::class, TickerEntity::class], version = 1, exportSchema = false)
abstract class MarketDatabase : RoomDatabase() {
    abstract fun marketDao(): MarketDao
    companion object {
        @Volatile private var INSTANCE: MarketDatabase? = null
        fun get(context: Context): MarketDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(context.applicationContext, MarketDatabase::class.java, "market-cache.db")
                .fallbackToDestructiveMigration()
                .build().also { INSTANCE = it }
        }
    }
}
