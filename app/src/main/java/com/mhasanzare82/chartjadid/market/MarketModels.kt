package com.mhasanzare82.chartjadid.market

enum class MarketType { FOREX, SPOT, FUTURES, SWAP, INVERSE }

data class ProviderDefinition(
    val id: String,
    val title: String,
    val kind: String,
    val authenticationRequired: Boolean,
    val supportedMarkets: Set<MarketType>,
    val hasTicker: Boolean,
    val hasCandles: Boolean,
    val notes: String
)

data class Instrument(
    val providerId: String,
    val symbol: String,
    val displayName: String,
    val marketType: MarketType,
    val baseAsset: String?,
    val quoteAsset: String?,
    val hasTicker: Boolean,
    val hasCandles: Boolean
)

object ProviderCatalog {
    val all = listOf(
        ProviderDefinition("OANDA", "OANDA", "Broker", true, setOf(MarketType.FOREX), true, true, "برای API رسمی، توکن و شناسه حساب لازم است."),
        ProviderDefinition("BINANCE", "Binance", "Exchange", false, setOf(MarketType.SPOT, MarketType.FUTURES), true, true, "بازار نقدی و قراردادهای آتی عمومی."),
        ProviderDefinition("BYBIT", "Bybit", "Exchange", false, setOf(MarketType.SPOT, MarketType.FUTURES, MarketType.INVERSE), true, true, "بازارهای Spot، Linear و Inverse."),
        ProviderDefinition("OKX", "OKX", "Exchange", false, setOf(MarketType.SPOT, MarketType.FUTURES, MarketType.SWAP), true, true, "بازار Spot و مشتقات."),
        ProviderDefinition("BITGET", "Bitget", "Exchange", false, setOf(MarketType.SPOT, MarketType.FUTURES), true, true, "بازار Spot و Futures عمومی."),
        ProviderDefinition("KUCOIN", "KuCoin", "Exchange", false, setOf(MarketType.SPOT, MarketType.FUTURES), true, true, "قابلیت هر بازار باید از endpoint همان بازار تأیید شود."),
        ProviderDefinition("KRAKEN", "Kraken", "Exchange", false, setOf(MarketType.SPOT), true, true, "بازار نقدی عمومی."),
        ProviderDefinition("COINBASE", "Coinbase", "Exchange", false, setOf(MarketType.SPOT), true, true, "بازار نقدی عمومی."),
        ProviderDefinition("LBANK", "LBank", "Exchange", false, setOf(MarketType.SPOT, MarketType.FUTURES), true, true, "Spot و قراردادهای خطی؛ نیازمند آزمون زنده endpointها.")
    )
}
