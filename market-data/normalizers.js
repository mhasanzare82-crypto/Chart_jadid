import { MarketDataError } from "./errors.js";
import { toEpochSeconds } from "./timeframes.js";
export const normalizeSymbol = value => String(value ?? "").trim().toUpperCase().replace(/[^A-Z0-9]/g, "");
export function splitPair(value) {
  const symbol = normalizeSymbol(value);
  for (const quote of ["USDT","USDC","USD","BTC","ETH","EUR"]) {
    if (symbol.endsWith(quote) && symbol.length > quote.length) return symbol.slice(0, -quote.length) + "-" + quote;
  }
  throw new TypeError("نماد باید ارز پایه و مظنه داشته باشد؛ مانند BTCUSDT.");
}
export function toNumber(value, field = "price") {
  const number = Number(value);
  if (!Number.isFinite(number)) throw new TypeError("فیلد عددی نامعتبر: " + field);
  return number;
}
export function normalizeCandle(input) {
  const time = toEpochSeconds(input.time);
  const open = toNumber(input.open, "open");
  const high = toNumber(input.high, "high");
  const low = toNumber(input.low, "low");
  const close = toNumber(input.close, "close");
  const volume = input.volume == null ? 0 : toNumber(input.volume, "volume");
  if (low > high || high < Math.max(open, close) || low > Math.min(open, close) || volume < 0) {
    throw new TypeError("ساختار OHLCV ناسازگار است.");
  }
  return { time, open, high, low, close, volume };
}
export function normalizeCandles(rows, mapper, provider = "unknown") {
  if (!Array.isArray(rows)) throw new MarketDataError("پاسخ کندل‌ها آرایه نیست.", { provider });
  const byTime = new Map();
  for (const row of rows) {
    try {
      const candle = normalizeCandle(mapper(row));
      byTime.set(candle.time, candle);
    } catch { /* discard malformed provider rows */ }
  }
  const result = [...byTime.values()].sort((a, b) => a.time - b.time);
  if (!result.length) throw new MarketDataError("هیچ کندل OHLCV معتبری دریافت نشد.", { provider });
  return result;
}
export function lastPriceSnapshot(candles) {
  if (!Array.isArray(candles) || !candles.length) throw new MarketDataError("برای استخراج قیمت، کندلی موجود نیست.");
  const last = candles[candles.length - 1];
  return { symbol: null, price: last.close, time: last.time, source: "last-candle-close" };
}
