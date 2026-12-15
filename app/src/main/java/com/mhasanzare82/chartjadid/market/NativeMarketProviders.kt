package com.mhasanzare82.chartjadid.market

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

data class Candle(
    val time: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

data class CandleRequest(
    val symbol: String,
    val marketType: MarketType,
    val interval: String = "15m",
    val limit: Int = 300,
    val oandaToken: String? = null,
    val oandaEnvironment: OandaEnvironment = OandaEnvironment.PRACTICE
)

enum class OandaEnvironment(val apiRoot: String) {
    PRACTICE("https://api-fxpractice.oanda.com"),
    LIVE("https://api-fxtrade.oanda.com")
}

class MarketProviderException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

interface NativeMarketProvider {
    val definition: ProviderDefinition
    fun fetchCandles(request: CandleRequest): List<Candle>
}

object NativeMarketProviderRegistry {
    private val client = NativeMarketClient()
    private val providers: Map<String, NativeMarketProvider> = listOf(
        BinanceNativeProvider(client),
        BybitNativeProvider(client),
        OkxNativeProvider(client),
        BitgetNativeProvider(client),
        KucoinNativeProvider(client),
        KrakenNativeProvider(client),
        CoinbaseNativeProvider(client),
        LbankNativeProvider(client),
        OandaNativeProvider(client)
    ).associateBy { it.definition.id }

    fun get(providerId: String): NativeMarketProvider =
        providers[providerId.uppercase(Locale.ROOT)]
            ?: throw MarketProviderException("Unknown market provider: $providerId")

    fun all(): List<ProviderDefinition> = ProviderCatalog.all
}

private abstract class JsonMarketProvider(
    protected val client: NativeMarketClient
) : NativeMarketProvider {
    protected fun json(url: String, headers: Map<String, String> = emptyMap()) =
        JSONObject(client.getText(url, headers))

    protected fun array(value: Any?): JSONArray = value as? JSONArray
        ?: throw MarketProviderException("Provider response does not contain an array")

    protected fun number(value: Any?): Double {
        val result = value?.toString()?.toDoubleOrNull()
            ?: throw MarketProviderException("Invalid numeric field in provider response")
        if (!result.isFinite()) throw MarketProviderException("Non-finite market value")
        return result
    }

    protected fun epoch(value: Any?): Long {
        val raw = value?.toString()?.toDoubleOrNull()
        if (raw != null && raw.isFinite()) {
            val timestamp = raw.toLong()
            return if (timestamp > 1_000_000_000_000L) timestamp / 1000L else timestamp
        }
        val text = value?.toString().orEmpty()
        return try {
            java.time.Instant.parse(text).epochSecond
        } catch (error: Exception) {
            throw MarketProviderException("Invalid candle timestamp", error)
        }
    }

    protected fun row(
        time: Any?, open: Any?, high: Any?, low: Any?, close: Any?, volume: Any?
    ): Candle {
        val candle = Candle(
            epoch(time), number(open), number(high), number(low), number(close),
            if (volume == null) 0.0 else number(volume)
        )
        if (candle.low > candle.high ||
            candle.high < maxOf(candle.open, candle.close) ||
            candle.low > minOf(candle.open, candle.close) ||
            candle.volume < 0.0
        ) throw MarketProviderException("Invalid OHLCV candle")
        return candle
    }

    protected fun normalize(candles: List<Candle>): List<Candle> {
        val result = candles.distinctBy { it.time }.sortedBy { it.time }
        if (result.isEmpty()) throw MarketProviderException("Provider returned no valid candles")
        return result
    }

    protected fun pair(symbol: String): String {
        val s = cleanSymbol(symbol)
        val quote = listOf("USDT", "USDC", "USD", "BTC", "ETH", "EUR")
            .firstOrNull { s.endsWith(it) && s.length > it.length }
            ?: throw MarketProviderException("Use a complete pair such as BTCUSDT")
        return "${s.removeSuffix(quote)}-$quote"
    }

    protected fun cleanSymbol(symbol: String): String =
        symbol.trim().uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]"), "")

    protected fun encoded(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())

    protected fun boundedLimit(request: CandleRequest): Int = request.limit.coerceIn(1, 1000)

    protected fun validateMarket(request: CandleRequest, allowed: Set<MarketType>) {
        if (request.marketType !in allowed) {
            throw MarketProviderException("${definition.title} does not support ${request.marketType} candles")
        }
        if (cleanSymbol(request.symbol).isBlank()) throw MarketProviderException("Symbol is required")
    }
}

private class BinanceNativeProvider(client: NativeMarketClient) : JsonMarketProvider(client) {
    override val definition = ProviderCatalog.all.first { it.id == "BINANCE" }
    override fun fetchCandles(request: CandleRequest): List<Candle> {
        validateMarket(request, setOf(MarketType.SPOT, MarketType.FUTURES))
        val root = if (request.marketType == MarketType.FUTURES)
            "https://fapi.binance.com/fapi/v1/klines" else "https://api.binance.com/api/v3/klines"
        val url = "$root?symbol=${encoded(cleanSymbol(request.symbol))}&interval=${encoded(request.interval)}&limit=${boundedLimit(request)}"
        val rows = array(client.getText(url).let(::JSONArray))
        return normalize((0 until rows.length()).mapNotNull { i ->
            val r = rows.optJSONArray(i) ?: return@mapNotNull null
            try { row(r.opt(0), r.opt(1), r.opt(2), r.opt(3), r.opt(4), r.opt(5)) }
            catch (_: Exception) { null }
        })
    }
}

private class BybitNativeProvider(client: NativeMarketClient) : JsonMarketProvider(client) {
    override val definition = ProviderCatalog.all.first { it.id == "BYBIT" }
    override fun fetchCandles(request: CandleRequest): List<Candle> {
        validateMarket(request, setOf(MarketType.SPOT, MarketType.FUTURES, MarketType.INVERSE))
        val category = when (request.marketType) {
            MarketType.SPOT -> "spot"
            MarketType.INVERSE -> "inverse"
            else -> "linear"
        }
        val interval = mapOf("1w" to "W", "1M" to "M").getOrDefault(request.interval, request.interval)
        val url = "https://api.bybit.com/v5/market/kline?category=$category&symbol=${encoded(cleanSymbol(request.symbol))}&interval=${encoded(interval)}&limit=${boundedLimit(request)}"
        val result = json(url)
        if (result.optInt("retCode", -1) != 0) throw MarketProviderException("Bybit: ${result.optString("retMsg")}")
        val rows = array(result.optJSONObject("result")?.optJSONArray("list"))
        return normalize((0 until rows.length()).mapNotNull { i ->
            val r = rows.optJSONArray(i) ?: return@mapNotNull null
            try { row(r.opt(0), r.opt(1), r.opt(2), r.opt(3), r.opt(4), r.opt(5)) }
            catch (_: Exception) { null }
        })
    }
}

private class OkxNativeProvider(client: NativeMarketClient) : JsonMarketProvider(client) {
    override val definition = ProviderCatalog.all.first { it.id == "OKX" }
    override fun fetchCandles(request: CandleRequest): List<Candle> {
        validateMarket(request, setOf(MarketType.SPOT, MarketType.FUTURES, MarketType.SWAP))
        val inst = if (request.marketType == MarketType.SPOT) pair(request.symbol)
            else pair(request.symbol) + "-SWAP"
        val bar = mapOf("1h" to "1H", "4h" to "4H", "1d" to "1D", "1w" to "1W", "1M" to "1M")
            .getOrDefault(request.interval, request.interval)
        val result = json("https://www.okx.com/api/v5/market/candles?instId=${encoded(inst)}&bar=${encoded(bar)}&limit=${boundedLimit(request)}")
        if (result.optString("code") != "0") throw MarketProviderException("OKX: ${result.optString("msg")}")
        val rows = array(result.optJSONArray("data"))
        return normalize((0 until rows.length()).mapNotNull { i ->
            val r = rows.optJSONArray(i) ?: return@mapNotNull null
            try { row(r.opt(0), r.opt(1), r.opt(2), r.opt(3), r.opt(4), r.opt(5)) }
            catch (_: Exception) { null }
        })
    }
}

private class BitgetNativeProvider(client: NativeMarketClient) : JsonMarketProvider(client) {
    override val definition = ProviderCatalog.all.first { it.id == "BITGET" }
    override fun fetchCandles(request: CandleRequest): List<Candle> {
        validateMarket(request, setOf(MarketType.SPOT, MarketType.FUTURES))
        val category = if (request.marketType == MarketType.SPOT) "SPOT" else "USDT-FUTURES"
        val interval = mapOf("1h" to "1H", "4h" to "4H", "1d" to "1D").getOrDefault(request.interval, request.interval)
        val url = "https://api.bitget.com/api/v3/market/candles?category=$category&symbol=${encoded(cleanSymbol(request.symbol))}&interval=${encoded(interval)}&limit=${boundedLimit(request)}&type=market"
        val result = json(url)
        if (result.optString("code") !in setOf("00000", "0")) throw MarketProviderException("Bitget: ${result.optString("msg")}")
        val rows = array(result.optJSONArray("data"))
        return normalize((0 until rows.length()).mapNotNull { i ->
            val r = rows.optJSONArray(i) ?: return@mapNotNull null
            try { row(r.opt(0), r.opt(1), r.opt(2), r.opt(3), r.opt(4), r.opt(5)) }
            catch (_: Exception) { null }
        })
    }
}

private class KucoinNativeProvider(client: NativeMarketClient) : JsonMarketProvider(client) {
    override val definition = ProviderCatalog.all.first { it.id == "KUCOIN" }
    override fun fetchCandles(request: CandleRequest): List<Candle> {
        validateMarket(request, setOf(MarketType.SPOT))
        val type = mapOf("1m" to "1min", "5m" to "5min", "15m" to "15min", "30m" to "30min",
            "1h" to "1hour", "4h" to "4hour", "1d" to "1day", "1w" to "1week", "1M" to "1month")
            .getOrElse(request.interval) { throw MarketProviderException("Unsupported KuCoin interval") }
        val end = System.currentTimeMillis() / 1000L
        val seconds = intervalSeconds(request.interval)
        val start = end - seconds * boundedLimit(request)
        val url = "https://api.kucoin.com/api/v1/market/candles?symbol=${encoded(pair(request.symbol))}&type=$type&startAt=$start&endAt=$end"
        val result = json(url)
        if (result.optString("code") != "200000") throw MarketProviderException("KuCoin: ${result.optString("msg")}")
        val rows = array(result.optJSONArray("data"))
        return normalize((0 until rows.length()).mapNotNull { i ->
            val r = rows.optJSONArray(i) ?: return@mapNotNull null
            try { row(r.opt(0), r.opt(1), r.opt(3), r.opt(4), r.opt(2), r.opt(5)) }
            catch (_: Exception) { null }
        })
    }
}

private class KrakenNativeProvider(client: NativeMarketClient) : JsonMarketProvider(client) {
    override val definition = ProviderCatalog.all.first { it.id == "KRAKEN" }
    override fun fetchCandles(request: CandleRequest): List<Candle> {
        validateMarket(request, setOf(MarketType.SPOT))
        val minutes = mapOf("1m" to 1, "5m" to 5, "15m" to 15, "30m" to 30,
            "1h" to 60, "4h" to 240, "1d" to 1440, "1w" to 10080)[request.interval]
            ?: throw MarketProviderException("Unsupported Kraken interval")
        val krakenPair = pair(request.symbol).split("-").joinToString("") { if (it == "BTC") "XBT" else it }
        val result = json("https://api.kraken.com/0/public/OHLC?pair=${encoded(krakenPair)}&interval=$minutes")
        val errors = result.optJSONArray("error")
        if (errors != null && errors.length() > 0) throw MarketProviderException("Kraken: $errors")
        val data = result.optJSONObject("result") ?: throw MarketProviderException("Kraken response has no result")
        val key = data.keys().asSequence().firstOrNull { it != "last" }
            ?: throw MarketProviderException("Kraken response has no OHLC data")
        val rows = array(data.optJSONArray(key))
        return normalize((0 until rows.length()).mapNotNull { i ->
            val r = rows.optJSONArray(i) ?: return@mapNotNull null
            try { row(r.opt(0), r.opt(1), r.opt(2), r.opt(3), r.opt(4), r.opt(6)) }
            catch (_: Exception) { null }
        })
    }
}

private class CoinbaseNativeProvider(client: NativeMarketClient) : JsonMarketProvider(client) {
    override val definition = ProviderCatalog.all.first { it.id == "COINBASE" }
    override fun fetchCandles(request: CandleRequest): List<Candle> {
        validateMarket(request, setOf(MarketType.SPOT))
        val seconds = mapOf("1m" to 60, "5m" to 300, "15m" to 900, "1h" to 3600, "1d" to 86400)[request.interval]
            ?: throw MarketProviderException("Unsupported Coinbase interval")
        val end = System.currentTimeMillis() / 1000L
        val start = end - seconds * boundedLimit(request)
        val product = pair(request.symbol).replace("-", "-")
        val url = "https://api.exchange.coinbase.com/products/${encoded(product)}/candles?granularity=$seconds&start=${encoded(java.time.Instant.ofEpochSecond(start).toString())}&end=${encoded(java.time.Instant.ofEpochSecond(end).toString())}"
        val rows = JSONArray(client.getText(url, mapOf("User-Agent" to "ChartJadid/0.1")))
        return normalize((0 until rows.length()).mapNotNull { i ->
            val r = rows.optJSONArray(i) ?: return@mapNotNull null
            try { row(r.opt(0), r.opt(3), r.opt(2), r.opt(1), r.opt(4), r.opt(5)) }
            catch (_: Exception) { null }
        })
    }
}

private class LbankNativeProvider(client: NativeMarketClient) : JsonMarketProvider(client) {
    override val definition = ProviderCatalog.all.first { it.id == "LBANK" }
    override fun fetchCandles(request: CandleRequest): List<Candle> {
        validateMarket(request, setOf(MarketType.SPOT, MarketType.FUTURES))
        val interval = mapOf("1M" to "1o").getOrDefault(request.interval, request.interval)
        val payload = JSONObject()
            .put("category", if (request.marketType == MarketType.FUTURES) "linear" else "spot")
            .put("symbol", cleanSymbol(request.symbol))
            .put("interval", interval)
            .put("limit", boundedLimit(request))
        val result = JSONObject(client.postJson(
            "https://openapi.lbank.com/api/v3/market/kline",
            payload.toString(),
            mapOf("ex-timestamp" to (System.currentTimeMillis() * 1_000_000L).toString())
        ))
        if (result.optString("code") != "200") {
            throw MarketProviderException("LBank: ${result.optString("message", result.optString("msg", "invalid response"))}")
        }
        val rows = array(result.optJSONArray("data"))
        return normalize((0 until rows.length()).mapNotNull { i ->
            val item = rows.opt(i)
            try {
                if (item is JSONArray) row(item.opt(0), item.opt(1), item.opt(2), item.opt(3), item.opt(4), item.opt(5))
                else {
                    val r = item as JSONObject
                    row(r.opt("timestamp").takeUnless { it == JSONObject.NULL } ?: r.opt("time"),
                        r.opt("open"), r.opt("high"), r.opt("low"), r.opt("close"),
                        r.opt("qty").takeUnless { it == JSONObject.NULL } ?: r.opt("volume"))
                }
            } catch (_: Exception) { null }
        })
    }
}

private class OandaNativeProvider(client: NativeMarketClient) : JsonMarketProvider(client) {
    override val definition = ProviderCatalog.all.first { it.id == "OANDA" }
    override fun fetchCandles(request: CandleRequest): List<Candle> {
        validateMarket(request, setOf(MarketType.FOREX))
        val token = request.oandaToken?.trim().orEmpty()
        if (token.isBlank()) throw MarketProviderException("OANDA API token is required in Settings")
        val normalized = cleanSymbol(request.symbol)
        val quote = listOf("USD", "JPY", "EUR", "GBP", "CHF", "CAD", "AUD", "NZD", "SGD", "HKD")
            .firstOrNull { normalized.endsWith(it) && normalized.length > it.length }
            ?: throw MarketProviderException("Use a valid OANDA instrument such as EURUSD")
        val instrument = normalized.removeSuffix(quote) + "_" + quote
        val granularity = mapOf("1m" to "M1", "5m" to "M5", "15m" to "M15", "30m" to "M30",
            "1h" to "H1", "4h" to "H4", "1d" to "D", "1w" to "W", "1M" to "M")[request.interval]
            ?: throw MarketProviderException("Unsupported OANDA interval")
        val url = "${request.oandaEnvironment.apiRoot}/v3/instruments/${encoded(instrument)}/candles?price=M&granularity=$granularity&count=${boundedLimit(request)}"
        val result = json(url, mapOf("Authorization" to "Bearer $token"))
        val rows = array(result.optJSONArray("candles"))
        return normalize((0 until rows.length()).mapNotNull { i ->
            val r = rows.optJSONObject(i) ?: return@mapNotNull null
            if (!r.optBoolean("complete", true)) return@mapNotNull null
            val mid = r.optJSONObject("mid") ?: return@mapNotNull null
            try { row(r.optString("time"), mid.optString("o"), mid.optString("h"),
                mid.optString("l"), mid.optString("c"), r.optString("volume")) }
            catch (_: Exception) { null }
        })
    }
}

private fun intervalSeconds(interval: String): Long = when (interval) {
    "1m" -> 60L
    "5m" -> 300L
    "15m" -> 900L
    "30m" -> 1800L
    "1h" -> 3600L
    "4h" -> 14400L
    "1d" -> 86400L
    "1w" -> 604800L
    "1M" -> 2592000L
    else -> throw MarketProviderException("Unsupported interval: $interval")
}
