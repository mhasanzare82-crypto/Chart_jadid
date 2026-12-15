# Chart Jadid — Market Data Engine

This repository currently contains an isolated market-data subsystem. It does not create or modify chart UI, drawing tools, touch handlers, menus, or presentation settings.

## Public API

Import from `market-data/index.js`:

```js
import { fetchCandles, fetchPriceSnapshot, startPolling } from "./market-data/index.js";

const candles = await fetchCandles({
  exchange: "Binance",
  symbol: "BTCUSDT",
  interval: "15m",
  marketType: "futures",
  limit: 300
});

// Periodic OHLC refresh (polling; not a WebSocket stream).
const subscription = startPolling(
  { exchange: "Bybit", symbol: "BTCUSDT", interval: "1m", marketType: "spot", limit: 2 },
  { intervalMs: 15000, onData: rows => console.log(rows), onError: error => console.error(error) }
);
// subscription.stop() when no longer needed.
```

The canonical candle shape is `{ time, open, high, low, close, volume }`, with `time` in Unix seconds. Invalid OHLCV rows are discarded, duplicate timestamps are deduplicated, and results are sorted ascending.

## Exchange adapters

| Provider | Spot candles | Futures candles |
| --- | --- | --- |
| Binance | Yes | Yes |
| Bybit | Yes | Yes (linear) |
| OKX | Yes | Yes (SWAP) |
| Bitget | Yes | Yes (USDT-FUTURES) |
| KuCoin | Yes | No |
| Kraken | Yes | No |
| Coinbase | Yes | No |
| LBank | Yes | Yes (endpoint/schema must be confirmed against the currently enabled LBank public API) |

Public exchange APIs impose per-request limits and different historical windows. `limit`, `from`, and `to` are supported by the common contract, but this version does not implement multi-page backfilling for every provider. A single request therefore does not guarantee complete history for a long date range. Unsupported intervals and markets return explicit errors.

## Price refresh semantics

`startPolling` periodically requests candles and prevents overlapping requests. It is polling, not a WebSocket connection. `fetchPriceSnapshot` derives a price snapshot from the close of the latest returned candle; it is **not** a dedicated exchange ticker endpoint and may lag a ticker feed.

## Brokers / OANDA

`market-data/brokers/tradingview.js` builds an external TradingView Embed configuration for OANDA, FXCM, FOREX.com, and IG. For OANDA, this does not provide OHLC data to this engine and does not use OANDA API credentials. The host application may use the returned URL/config to render the external TradingView widget; no iframe or UI is created here.

## Validation

- `npm run check` — JavaScript module syntax checks.
- `npm test` — unit tests for OHLCV validation, timestamp normalization, sorting/deduplication, pair parsing, timeframe mapping, range validation, and broker configuration.

Runtime availability, CORS policy, symbol conventions, rate limits, and live endpoint schemas still require provider-by-provider integration testing in the eventual host application.
