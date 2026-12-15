import { MarketDataError } from "../errors.js";
import { normalizeCandles, normalizeSymbol, splitPair } from "../normalizers.js";
import { normalizeRange, timeframeSeconds } from "../timeframes.js";

async function requestJson(url, { signal, method = "GET", headers = {}, body } = {}, provider) {
  let response;
  try {
    response = await fetch(url, { method, signal, headers: { Accept: "application/json", ...headers }, ...(body === undefined ? {} : { body: JSON.stringify(body) }) });
  } catch (cause) {
    if (cause?.name === "AbortError") throw cause;
    throw new MarketDataError("خطای شبکه هنگام دریافت داده از " + provider, { provider, cause });
  }
  if (!response.ok) throw new MarketDataError("HTTP " + response.status + " از " + provider, { provider, status: response.status });
  try { return await response.json(); }
  catch (cause) { throw new MarketDataError("پاسخ JSON نامعتبر از " + provider, { provider, cause }); }
}
const params = values => new URLSearchParams(Object.entries(values).filter(([,v]) => v !== undefined && v !== null).map(([k,v]) => [k,String(v)]));
const c = (time, open, high, low, close, volume) => ({ time, open, high, low, close, volume });
const msOrSeconds = value => { const n = Number(value); return n > 1e12 ? Math.floor(n / 1000) : n; };
const mapInterval = (interval, map = {}) => map[interval] || interval;

export const EXCHANGE_CAPABILITIES = Object.freeze({
  Binance: { spot: true, futures: true }, Bybit: { spot: true, futures: true },
  OKX: { spot: true, futures: true }, Bitget: { spot: true, futures: true },
  KuCoin: { spot: true, futures: false }, Kraken: { spot: true, futures: false },
  Coinbase: { spot: true, futures: false }, LBank: { spot: true, futures: true }
});

export async function fetchExchangeCandles({ exchange, symbol, interval, marketType = "spot", limit = 300, from, to, signal }) {
  const provider = String(exchange || "");
  const market = marketType === "futures" ? "futures" : "spot";
  if (!EXCHANGE_CAPABILITIES[provider]) throw new MarketDataError("صرافی پشتیبانی نمی‌شود: " + provider, { provider });
  if (!EXCHANGE_CAPABILITIES[provider][market]) throw new MarketDataError("بازار " + market + " برای " + provider + " در این آداپتر پشتیبانی نمی‌شود.", { provider });
  const s = normalizeSymbol(symbol);
  if (!s) throw new TypeError("نماد معاملاتی معتبر نیست.");
  const range = normalizeRange({ from, to });
  const count = Math.max(1, Math.min(1000, Math.floor(Number(limit) || 300)));
  let data, url, mapper;
  switch (provider) {
    case "Binance": {
      url = (market === "futures" ? "https://fapi.binance.com/fapi/v1/klines?" : "https://api.binance.com/api/v3/klines?") + params({ symbol:s, interval, limit:count, startTime:range.from == null ? undefined : range.from*1000, endTime:range.to == null ? undefined : range.to*1000 });
      data = await requestJson(url, { signal }, provider);
      mapper = r => c(r[0],r[1],r[2],r[3],r[4],r[5]); break;
    }
    case "Bybit": {
      url = "https://api.bybit.com/v5/market/kline?" + params({ category:market === "futures" ? "linear":"spot", symbol:s, interval:mapInterval(interval,{"1w":"W","1M":"M"}), limit:count, start:range.from == null ? undefined : range.from*1000, end:range.to == null ? undefined : range.to*1000 });
      data = await requestJson(url,{signal},provider);
      if (data.retCode !== 0) throw new MarketDataError("Bybit: " + data.retMsg,{provider});
      mapper = r => c(r[0],r[1],r[2],r[3],r[4],r[5]); data = data.result?.list; break;
    }
    case "OKX": {
      const instId = market === "futures" ? splitPair(s) + "-SWAP" : splitPair(s).replace("-", "-");
      url = "https://www.okx.com/api/v5/market/candles?" + params({ instId, bar:mapInterval(interval,{"1h":"1H","4h":"4H","1d":"1D","1w":"1W","1M":"1M"}), limit:count, after:range.from == null ? undefined : String(range.from*1000), before:range.to == null ? undefined : String(range.to*1000) });
      data = await requestJson(url,{signal},provider);
      if (data.code !== "0") throw new MarketDataError("OKX: " + data.msg,{provider});
      mapper = r => c(r[0],r[1],r[2],r[3],r[4],r[5]); data = data.data; break;
    }
    case "Bitget": {
      const bar = mapInterval(interval,{"1h":"1H","4h":"4H","1d":"1D"});
      url = "https://api.bitget.com/api/v3/market/candles?" + params({ category:market === "futures" ? "USDT-FUTURES":"SPOT", symbol:s, interval:bar, limit:count, type:"market", startTime:range.from == null ? undefined : range.from*1000, endTime:range.to == null ? undefined : range.to*1000 });
      data = await requestJson(url,{signal},provider);
      if (!["00000","0"].includes(String(data.code))) throw new MarketDataError("Bitget: " + data.msg,{provider});
      mapper = r => c(r[0],r[1],r[2],r[3],r[4],r[5]); data = data.data; break;
    }
    case "KuCoin": {
      const type = mapInterval(interval,{"1m":"1min","5m":"5min","15m":"15min","30m":"30min","1h":"1hour","4h":"4hour","1d":"1day","1w":"1week","1M":"1month"});
      const end = range.to ?? Math.floor(Date.now()/1000), start = range.from ?? end-timeframeSeconds(interval)*count;
      url = "https://api.kucoin.com/api/v1/market/candles?" + params({ symbol:splitPair(s), type, startAt:start, endAt:end });
      data = await requestJson(url,{signal},provider);
      if (data.code !== "200000") throw new MarketDataError("KuCoin: " + data.msg,{provider});
      mapper = r => c(Number(r[0]),r[1],r[3],r[4],r[2],r[5]); data = data.data; break;
    }
    case "Kraken": {
      const mins = {"1m":1,"5m":5,"15m":15,"30m":30,"1h":60,"4h":240,"1d":1440,"1w":10080}[interval];
      if (!mins) throw new MarketDataError("تایم‌فریم Kraken پشتیبانی نمی‌شود.",{provider});
      const pair = splitPair(s).split("-").map(x=>x==="BTC"?"XBT":x).join("");
      url = "https://api.kraken.com/0/public/OHLC?" + params({ pair, interval:mins, since:range.from });
      data = await requestJson(url,{signal},provider);
      if (data.error?.length) throw new MarketDataError("Kraken: " + data.error.join(", "),{provider});
      const key = Object.keys(data.result || {}).find(k=>k!=="last");
      mapper = r => c(Number(r[0]),r[1],r[2],r[3],r[4],r[6]); data = data.result?.[key]; break;
    }
    case "Coinbase": {
      const gran = {"1m":60,"5m":300,"15m":900,"1h":3600,"1d":86400}[interval];
      if (!gran) throw new MarketDataError("تایم‌فریم Coinbase پشتیبانی نمی‌شود.",{provider});
      const end = range.to ?? Math.floor(Date.now()/1000), start = range.from ?? end-gran*count;
      url = "https://api.exchange.coinbase.com/products/" + splitPair(s).replace("-", "-") + "/candles?" + params({ granularity:gran, start:new Date(start*1000).toISOString(), end:new Date(end*1000).toISOString() });
      data = await requestJson(url,{signal},provider);
      mapper = r => c(Number(r[0]),r[3],r[2],r[1],r[4],r[5]); break;
    }
    case "LBank": {
      const body = { category:market === "futures" ? "linear":"spot", symbol:s, interval:mapInterval(interval,{"1M":"1o"}), limit:count, ...(range.from == null ? {} : { startTime:range.from*1000 }), ...(range.to == null ? {} : { endTime:range.to*1000 }) };
      data = await requestJson("https://openapi.lbank.com/api/v3/market/kline",{ method:"POST", signal, headers:{"Content-Type":"application/json","ex-timestamp":String(Date.now()*1000000)}, body },provider);
      if (String(data.code) !== "200") throw new MarketDataError("LBank: " + (data.message || data.msg || "پاسخ نامعتبر"),{provider});
      mapper = r => Array.isArray(r) ? c(msOrSeconds(r[0]),r[1],r[2],r[3],r[4],r[5]) : c(msOrSeconds(r.timestamp ?? r.time),r.open,r.high,r.low,r.close,r.qty ?? r.volume);
      data = data.data; break;
    }
  }
  return normalizeCandles(data, mapper, provider);
}
