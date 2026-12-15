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

const subscription = startPolling(
  { exchange: "Bybit", symbol: "BTCUSDT", interval: "1m", marketType: "spot", limit: 2 },
  { intervalMs: 15000, onData: rows => console.log(rows), onError: error => console.error(error) }
);
subscription.stop();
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
| LBank | Yes | Yes (endpoint/schema requires runtime verification) |

Public exchange APIs impose per-request limits and different historical windows. `limit`, `from`, and `to` are supported by the common contract, but multi-page historical backfilling is not implemented for every provider.

## Price refresh semantics

`startPolling` periodically requests candles and prevents overlapping requests. It is polling, not a WebSocket connection. `fetchPriceSnapshot` derives a price snapshot from the close of the latest returned candle; it is not a dedicated exchange ticker endpoint.

## Broker: OANDA only

The only supported broker is OANDA. `market-data/brokers/tradingview.js` builds an external TradingView Embed configuration for OANDA. This does not provide OANDA OHLC data to this engine and does not use OANDA API credentials. The host application may render the returned embed URL; this module does not create an iframe or UI. FXCM, FOREX.com, and IG are not supported.

## Validation

- `npm run check` — JavaScript module syntax checks.
- `npm test` — unit tests for OHLCV validation, timestamps, sorting/deduplication, pair parsing, timeframe mapping, range validation, and OANDA-only broker configuration.

Runtime availability, CORS policy, symbol conventions, rate limits, and live endpoint schemas still require provider-by-provider integration testing in the eventual host application.
