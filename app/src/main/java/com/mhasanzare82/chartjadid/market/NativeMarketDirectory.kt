package com.mhasanzare82.chartjadid.market

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class MarketTicker(
    val providerId: String, val marketType: MarketType, val symbol: String,
    val lastPrice: String?, val change24h: String?, val high24h: String?,
    val low24h: String?, val volume24h: String?, val bid: String?,
    val ask: String?, val timestamp: Long, val raw: String
)

data class OandaCredentials(val token: String, val accountId: String, val environment: OandaEnvironment)

object NativeMarketDirectory {
    private val http = NativeMarketClient()
    private fun url(s: String) = s
    private fun json(s: String, headers: Map<String,String> = emptyMap()) = JSONObject(http.getText(url(s), headers))
    private fun post(s: String, body: JSONObject) = JSONObject(http.postJson(s, body.toString()))
    private fun arr(o: JSONObject, key: String): JSONArray = o.optJSONArray(key) ?: JSONArray()
    private fun clean(s: String) = s.trim().uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9_]"), "")
    private fun splitPair(symbol: String): Pair<String?,String?> {
        val s = clean(symbol).replace("_","").replace("-","")
        val quote = listOf("USDT","USDC","USD","EUR","BTC","ETH","GBP","JPY","AUD","CAD","CHF").firstOrNull { s.endsWith(it) && s.length > it.length }
        return if (quote == null) null to null else s.removeSuffix(quote) to quote
    }
    private fun marketName(v: MarketType) = when(v) { MarketType.SPOT -> "spot"; MarketType.FUTURES, MarketType.SWAP -> "linear"; MarketType.INVERSE -> "inverse"; MarketType.FOREX -> "forex" }
    private fun instrument(provider: String, market: MarketType, symbol: String, display: String = symbol, base: String? = null, quote: String? = null, candles: Boolean = true) : Instrument {
        val pair = splitPair(symbol)
        return Instrument(provider, symbol, display, market, base ?: pair.first, quote ?: pair.second, true, candles)
    }
    private fun rows(data: JSONArray, block: (JSONObject)->Instrument?): List<Instrument> =
        (0 until data.length()).mapNotNull { i -> runCatching { data.optJSONObject(i)?.let(block) }.getOrNull() }.distinctBy { it.providerId+"|"+it.marketType+"|"+it.symbol }

    fun fetchInstruments(providerId: String, market: MarketType, oanda: OandaCredentials? = null): List<Instrument> {
        val p = providerId.uppercase(Locale.ROOT)
        return when(p) {
            "BINANCE" -> {
                val root = if (market == MarketType.FUTURES) "https://fapi.binance.com/fapi/v1/exchangeInfo" else "https://api.binance.com/api/v3/exchangeInfo"
                if (market !in setOf(MarketType.SPOT,MarketType.FUTURES)) emptyList() else {
                    val a = arr(json(root), "symbols")
                    rows(a) { r -> if (r.optString("status") != "TRADING") null else instrument(p,market,r.optString("symbol"),r.optString("baseAsset")+r.optString("quoteAsset"),r.optString("baseAsset"),r.optString("quoteAsset")) }
                }
            }
            "BYBIT" -> {
                val category = when(market) { MarketType.SPOT -> "spot"; MarketType.INVERSE -> "inverse"; MarketType.FUTURES -> "linear"; else -> return emptyList() }
                val out = mutableListOf<Instrument>(); var cursor = ""
                repeat(20) {
                    val suffix = if(cursor.isBlank()) "" else "&cursor="+java.net.URLEncoder.encode(cursor,"UTF-8")
                    val r = json("https://api.bybit.com/v5/market/instruments-info?category=$category&limit=1000$suffix")
                    val result = r.optJSONObject("result") ?: return@repeat
                    out += rows(arr(result,"list")) { x -> if(x.optString("status") != "Trading") null else instrument(p,market,x.optString("symbol"),x.optString("symbol"),x.optString("baseCoin"),x.optString("quoteCoin")) }
                    cursor = result.optString("nextPageCursor")
                    if(cursor.isBlank()) return@repeat
                }
                out
            }
            "OKX" -> {
                val instType = when(market) { MarketType.SPOT -> "SPOT"; MarketType.SWAP -> "SWAP"; MarketType.FUTURES -> "FUTURES"; else -> return emptyList() }
                val r = json("https://www.okx.com/api/v5/public/instruments?instType=$instType")
                rows(arr(r,"data")) { x -> if(x.optString("state") != "live") null else instrument(p,market,x.optString("instId"),x.optString("instId"),x.optString("baseCcy").ifBlank { x.optString("ctValCcy") },x.optString("quoteCcy").ifBlank { x.optString("settleCcy") }) }
            }
            "BITGET" -> {
                when(market) {
                    MarketType.SPOT -> rows(arr(json("https://api.bitget.com/api/v2/spot/public/symbols"),"data")) { x -> if(x.optString("status") !in setOf("online","normal","")) null else instrument(p,market,x.optString("symbol"),x.optString("symbol"),x.optString("baseCoin"),x.optString("quoteCoin")) }
                    MarketType.FUTURES -> rows(arr(json("https://api.bitget.com/api/v2/mix/market/contracts?productType=USDT-FUTURES"),"data")) { x -> instrument(p,market,x.optString("symbol"),x.optString("symbol"),x.optString("baseCoin"),x.optString("quoteCoin")) }
                    else -> emptyList()
                }
            }
            "KUCOIN" -> if(market != MarketType.SPOT) emptyList() else rows(arr(json("https://api.kucoin.com/api/v2/symbols"),"data")) { x -> if(!x.optBoolean("enableTrading",true)) null else instrument(p,market,x.optString("symbol"),x.optString("symbol"),x.optString("baseCurrency"),x.optString("quoteCurrency")) }
            "KRAKEN" -> if(market != MarketType.SPOT) emptyList() else {
                val r = json("https://api.kraken.com/0/public/AssetPairs")
                val data = r.optJSONObject("result") ?: JSONObject()
                data.keys().asSequence().mapNotNull { k -> data.optJSONObject(k)?.let { x -> if(x.optString("status","online") != "online") null else instrument(p,market,x.optString("altname",k),x.optString("wsname",x.optString("altname",k)),x.optString("base"),x.optString("quote")) } }.toList()
            }
            "COINBASE" -> if(market != MarketType.SPOT) emptyList() else {
                val a = JSONArray(http.getText("https://api.exchange.coinbase.com/products", mapOf("User-Agent" to "ChartJadid/0.1")))
                rows(a) { x -> if(x.optString("status") != "online" || x.optBoolean("trading_disabled")) null else instrument(p,market,x.optString("id"),x.optString("display_name",x.optString("id")),x.optString("base_currency"),x.optString("quote_currency")) }
            }
            "LBANK" -> {
                val category = if(market == MarketType.SPOT) "spot" else if(market == MarketType.FUTURES) "linear" else return emptyList()
                val r = post("https://openapi.lbank.com/api/v3/market/symbols", JSONObject().put("category",category))
                rows(arr(r,"data")) { x -> instrument(p,market,x.optString("symbol"),x.optString("symbolName",x.optString("symbol")),x.optString("baseCoin"),x.optString("quoteCoin")) }
            }
            "OANDA" -> {
                val c = oanda ?: throw MarketProviderException("برای دریافت نمادهای OANDA توکن و Account ID لازم است.")
                val root = c.environment.apiRoot
                val r = json("$root/v3/accounts/${c.accountId}/instruments", mapOf("Authorization" to "Bearer ${c.token}"))
                rows(arr(r,"instruments")) { x -> instrument(p,MarketType.FOREX,x.optString("name"),x.optString("displayName",x.optString("name")),x.optString("name").substringBefore("_"),x.optString("name").substringAfter("_","")) }
            }
            else -> emptyList()
        }
    }

    fun fetchTicker(providerId: String, market: MarketType, symbol: String, oanda: OandaCredentials? = null): MarketTicker {
        val p = providerId.uppercase(Locale.ROOT); val s = clean(symbol)
        val result: JSONObject
        var item: JSONObject? = null
        when(p) {
            "BINANCE" -> { val root=if(market==MarketType.FUTURES) "https://fapi.binance.com/fapi/v1/ticker/24hr" else "https://api.binance.com/api/v3/ticker/24hr"; result=json("$root?symbol=$s"); item=result }
            "BYBIT" -> { val cat=when(market){MarketType.SPOT->"spot";MarketType.INVERSE->"inverse";else->"linear"}; result=json("https://api.bybit.com/v5/market/tickers?category=$cat&symbol=$s"); item=arr(result.optJSONObject("result")?:JSONObject(),"list").optJSONObject(0); if(result.optInt("retCode",-1)!=0) throw MarketProviderException("Bybit: ${result.optString("retMsg")}") }
            "OKX" -> { val inst=if(market==MarketType.SPOT) s.replace(Regex("([A-Z0-9]+)(USDT|USDC|USD|BTC|ETH)$"),"$1-$2") else s.replace(Regex("([A-Z0-9]+)(USDT|USDC|USD|BTC|ETH)$"),"$1-$2")+(if(market==MarketType.SWAP) "-SWAP" else "-FUTURES"); result=json("https://www.okx.com/api/v5/market/ticker?instId=$inst"); item=arr(result,"data").optJSONObject(0) }
            "BITGET" -> { val cat=if(market==MarketType.SPOT) "SPOT" else "USDT-FUTURES"; result=json("https://api.bitget.com/api/v3/market/tickers?category=$cat&symbol=$s"); item=arr(result,"data").optJSONObject(0); if(result.optString("code")!="00000") throw MarketProviderException("Bitget: ${result.optString("msg")}") }
            "KUCOIN" -> { if(market!=MarketType.SPOT) throw MarketProviderException("KuCoin در این نسخه فقط بازار Spot دارد."); val pair=s.replace(Regex("([A-Z0-9]+)(USDT|USDC|USD|BTC|ETH)$"),"$1-$2"); result=json("https://api.kucoin.com/api/v1/market/stats?symbol=$pair"); item=result.optJSONObject("data") }
            "KRAKEN" -> { if(market!=MarketType.SPOT) throw MarketProviderException("Kraken در این نسخه فقط بازار Spot دارد."); val pair=s.replace("BTC","XBT"); result=json("https://api.kraken.com/0/public/Ticker?pair=$pair"); val obj=result.optJSONObject("result")?:JSONObject(); item=obj.keys().asSequence().firstOrNull()?.let{obj.optJSONObject(it)} }
            "COINBASE" -> { if(market!=MarketType.SPOT) throw MarketProviderException("Coinbase در این نسخه فقط بازار Spot دارد."); val pair=s.replace(Regex("([A-Z0-9]+)(USDT|USDC|USD|BTC|ETH)$"),"$1-$2"); result=json("https://api.exchange.coinbase.com/products/$pair/ticker",mapOf("User-Agent" to "ChartJadid/0.1")); item=result }
            "LBANK" -> { val category=if(market==MarketType.SPOT)"spot" else "linear"; result=post("https://openapi.lbank.com/api/v3/market/tickers",JSONObject().put("category",category).put("symbols",JSONArray().put(s))); item=arr(result,"data").optJSONObject(0); if(result.optString("code")!="200") throw MarketProviderException("LBank: ${result.optString("message",result.optString("msg"))}") }
            "OANDA" -> { val c=oanda?:throw MarketProviderException("توکن و Account ID مربوط به OANDA وارد نشده است."); val instrument=s.replace(Regex("([A-Z]{3})([A-Z]{3})"),"$1_$2"); result=json("${c.environment.apiRoot}/v3/accounts/${c.accountId}/pricing?instruments=$instrument",mapOf("Authorization" to "Bearer ${c.token}")); val price=arr(result,"prices").optJSONObject(0)?:throw MarketProviderException("OANDA قیمت این نماد را برنگرداند."); val bid=arr(price,"bids").optJSONObject(0)?.optString("price"); val ask=arr(price,"asks").optJSONObject(0)?.optString("price"); val mid=if(bid!=null&&ask!=null) ((bid.toDoubleOrNull()?:0.0)+(ask.toDoubleOrNull()?:0.0))/2.0 else null; return MarketTicker(p,market,s,mid?.toString(),null,null,null,null,bid,ask,System.currentTimeMillis(),price.toString()) }
            else -> throw MarketProviderException("منبع ناشناخته است.")
        }
        val x=item?:throw MarketProviderException("$p داده قیمت برای $s برنگرداند.")
        fun first(vararg keys:String):String?=keys.firstNotNullOfOrNull { k -> x.opt(k)?.takeUnless{it==JSONObject.NULL}?.toString()?.takeIf{it.isNotBlank()} }
        return MarketTicker(p,market,s,first("lastPrice","last","c","price","close","latest","lastPr"),first("price24hPcnt","priceChangePercent","changeRate","change","change24h","change24hPcnt"),first("highPrice24h","high","h","high24h","highPrice24"),first("lowPrice24h","low","l","low24h","lowPrice24"),first("volume24h","vol","v","volume","baseVolume","volume24"),first("bid1Price","bid","b"),first("ask1Price","ask","a"),System.currentTimeMillis(),x.toString())
    }
}
