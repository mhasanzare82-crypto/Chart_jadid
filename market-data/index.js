import { fetchExchangeCandles, EXCHANGE_CAPABILITIES } from "./providers/exchanges.js";
import { lastPriceSnapshot, normalizeSymbol } from "./normalizers.js";
import { MarketDataError } from "./errors.js";
export { EXCHANGE_CAPABILITIES, TIMEFRAMES, timeframeSeconds, toTradingViewInterval, normalizeCandle, normalizeCandles, normalizeSymbol, splitPair, MarketDataError } from "./public.js";
export { createBrokerChartConfig, createTradingViewEmbedUrl, TRADINGVIEW_BROKERS } from "./brokers/tradingview.js";

export async function fetchCandles(options) {
  if (!options || typeof options !== "object") throw new TypeError("پارامترهای دریافت کندل الزامی است.");
  return fetchExchangeCandles(options);
}
// این snapshot از close آخرین کندل استخراج می‌شود و ticker مستقل صرافی نیست.
export async function fetchPriceSnapshot(options) {
  const candles = await fetchCandles({ ...options, limit:1 });
  return { ...lastPriceSnapshot(candles), symbol:normalizeSymbol(options.symbol), provider:options.exchange };
}
export function startPolling(options, { onData, onError, intervalMs = 15000, immediate = true } = {}) {
  if (typeof onData !== "function") throw new TypeError("تابع onData الزامی است.");
  if (!Number.isFinite(intervalMs) || intervalMs < 1000) throw new RangeError("فاصله polling باید حداقل ۱۰۰۰ میلی‌ثانیه باشد.");
  let stopped = false, running = false, timeout = null, controller = null;
  const tick = async () => {
    if (stopped || running) return;
    running = true; controller = new AbortController();
    try { const data = await fetchCandles({ ...options, signal:controller.signal }); if (!stopped) onData(data); }
    catch (error) { if (!stopped && error?.name !== "AbortError" && typeof onError === "function") onError(error); }
    finally { running = false; controller = null; if (!stopped) timeout = setTimeout(tick, intervalMs); }
  };
  if (immediate) void tick(); else timeout = setTimeout(tick, intervalMs);
  return Object.freeze({ stop() { stopped = true; if (timeout !== null) clearTimeout(timeout); controller?.abort(); }, get running() { return running; } });
}
