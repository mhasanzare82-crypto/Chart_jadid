package com.mhasanzare82.chartjadid.data

import com.mhasanzare82.chartjadid.market.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MarketRepository(private val dao: MarketDao) {
    suspend fun refreshInstruments(provider: String, market: MarketType, credentials: OandaCredentials? = null): List<InstrumentEntity> = withContext(Dispatchers.IO) {
        val found = NativeMarketDirectory.fetchInstruments(provider, market, credentials)
        val now = System.currentTimeMillis()
        val entities = found.map { InstrumentEntity(it.providerId,it.marketType.name,it.symbol,it.displayName,it.baseAsset,it.quoteAsset,it.hasTicker,it.hasCandles,now) }
        if(entities.isNotEmpty()) dao.upsertInstruments(entities)
        dao.saveSync(ProviderSyncEntity(provider,market.name,now,now,entities.size,"success",null))
        entities
    }

    suspend fun refreshTicker(provider: String, market: MarketType, symbol: String, credentials: OandaCredentials? = null): TickerEntity = withContext(Dispatchers.IO) {
        val t = NativeMarketDirectory.fetchTicker(provider,market,symbol,credentials)
        val entity = TickerEntity(t.providerId,t.marketType.name,t.symbol,t.lastPrice,t.change24h,t.raw,t.timestamp)
        dao.saveTicker(entity)
        entity
    }

    suspend fun search(query: String) = dao.search(query.trim())
    suspend fun saveCandles(provider: String, market: MarketType, symbol: String, interval: String, candles: List<Candle>) = withContext(Dispatchers.IO) {
        dao.saveCandles(candles.map { CandleEntity(provider,market.name,symbol,interval,it.time,it.open,it.high,it.low,it.close,it.volume,System.currentTimeMillis()) })
    }
    suspend fun candles(provider: String, market: MarketType, symbol: String, interval: String) =
        dao.candles(provider,market.name,symbol,interval).map { Candle(it.time,it.open,it.high,it.low,it.close,it.volume) }
    suspend fun ticker(provider: String, market: MarketType, symbol: String) = dao.ticker(provider,market.name,symbol)
}
