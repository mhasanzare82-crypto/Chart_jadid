export class MarketDataError extends Error {
  constructor(message, { provider, status, cause } = {}) {
    super(message, { cause });
    this.name = "MarketDataError";
    this.provider = provider || null;
    this.status = status ?? null;
  }
}
export function abortError() {
  return new DOMException("درخواست دریافت داده لغو شد", "AbortError");
}
