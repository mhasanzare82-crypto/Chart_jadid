import { normalizeSymbol } from "../normalizers.js";
import { toTradingViewInterval } from "../timeframes.js";

// تنها بروکر فعال در این پروژه: OANDA از طریق TradingView Embed.
export const TRADINGVIEW_BROKERS = Object.freeze({ OANDA: "OANDA" });

export function createBrokerChartConfig({ broker, symbol, interval = "15m" }) {
  const key = String(broker || "").toUpperCase();
  const feed = TRADINGVIEW_BROKERS[key];
  if (!feed) throw new RangeError("تنها بروکر پشتیبانی‌شده OANDA است.");
  const normalized = normalizeSymbol(symbol);
  if (!normalized) throw new TypeError("نماد بروکر معتبر نیست.");
  const pair = normalized.endsWith("USDT") ? normalized.slice(0, -4) + "USD" : normalized;
  return Object.freeze({
    broker: "OANDA",
    symbol: feed + ":" + pair,
    interval: toTradingViewInterval(interval),
    provider: "TradingView",
    mode: "external-embed",
    dataFeedAvailable: false
  });
}

export function createTradingViewEmbedUrl(config, options = {}) {
  if (!config || config.provider !== "TradingView" || config.mode !== "external-embed" || config.broker !== "OANDA") {
    throw new TypeError("پیکربندی OANDA معتبر نیست.");
  }
  const query = new URLSearchParams({
    symbol: config.symbol,
    interval: config.interval,
    theme: options.theme || "dark",
    style: "1",
    locale: options.locale || "en",
    timezone: options.timezone || "Etc/UTC",
    hide_top_toolbar: "0",
    hide_side_toolbar: "0",
    allow_symbol_change: "1",
    withdateranges: "1",
    details: "1",
    hotlist: "0",
    calendar: "0"
  });
  return "https://www.tradingview.com/widgetembed/?" + query.toString();
}
