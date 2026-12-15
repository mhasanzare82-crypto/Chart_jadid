export const TIMEFRAMES = Object.freeze({
  "1m": 60, "5m": 300, "15m": 900, "30m": 1800,
  "1h": 3600, "4h": 14400, "1d": 86400, "1w": 604800, "1M": 2592000
});
export function timeframeSeconds(interval) {
  const value = TIMEFRAMES[interval];
  if (!value) throw new RangeError("تایم‌فریم پشتیبانی نمی‌شود: " + interval);
  return value;
}
export function toTradingViewInterval(interval) {
  const map = { "1m":"1", "5m":"5", "15m":"15", "30m":"30", "1h":"60", "4h":"240", "1d":"D", "1w":"W", "1M":"M" };
  const result = map[interval];
  if (!result) throw new RangeError("تایم‌فریم TradingView پشتیبانی نمی‌شود: " + interval);
  return result;
}
export function normalizeRange({ from, to } = {}) {
  const start = from == null ? undefined : toEpochSeconds(from);
  const end = to == null ? undefined : toEpochSeconds(to);
  if (start !== undefined && end !== undefined && start >= end) throw new RangeError("بازه تاریخی نامعتبر است؛ from باید قبل از to باشد.");
  return { from: start, to: end };
}
export function toEpochSeconds(value) {
  const number = typeof value === "number" ? value : Date.parse(value) / 1000;
  if (!Number.isFinite(number) || number <= 0) throw new TypeError("زمان ورودی معتبر نیست.");
  return Math.floor(number > 1e12 ? number / 1000 : number);
}
