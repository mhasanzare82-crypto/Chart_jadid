import test from "node:test";
import assert from "node:assert/strict";
import { normalizeCandle, normalizeCandles, splitPair } from "../market-data/normalizers.js";
import { timeframeSeconds, normalizeRange, toTradingViewInterval } from "../market-data/timeframes.js";
import { createBrokerChartConfig, createTradingViewEmbedUrl, TRADINGVIEW_BROKERS } from "../market-data/brokers/tradingview.js";

test("normalizes valid OHLCV and millisecond timestamps", () => {
  assert.deepEqual(normalizeCandle({time:1700000000000,open:"10",high:"12",low:"9",close:"11",volume:"4"}), {time:1700000000,open:10,high:12,low:9,close:11,volume:4});
});
test("rejects inconsistent OHLC ranges", () => {
  assert.throws(() => normalizeCandle({time:1700000000,open:10,high:9,low:8,close:9,volume:1}), /OHLCV/);
});
test("sorts and deduplicates candles", () => {
  const rows = [[1700000060,2,3,1,2.5,4],[1700000000,1,2,0.5,1.5,3],[1700000000,1,2,0.5,1.6,5]];
  const result = normalizeCandles(rows, r=>({time:r[0],open:r[1],high:r[2],low:r[3],close:r[4],volume:r[5]}),"test");
  assert.equal(result.length,2); assert.equal(result[0].close,1.6); assert.ok(result[0].time < result[1].time);
});
test("normalizes symbol pairs", () => assert.equal(splitPair("btcusdt"),"BTC-USDT"));
test("maps timeframes and validates ranges", () => {
  assert.equal(timeframeSeconds("4h"),14400); assert.equal(toTradingViewInterval("1d"),"D");
  assert.throws(()=>timeframeSeconds("2m"),/پشتیبانی/);
  assert.throws(()=>normalizeRange({from:200,to:100}),/نامعتبر/);
});
test("OANDA is the only supported broker and uses external TradingView embed", () => {
  assert.deepEqual(Object.keys(TRADINGVIEW_BROKERS), ["OANDA"]);
  const config=createBrokerChartConfig({broker:"OANDA",symbol:"EURUSD",interval:"1h"});
  assert.equal(config.symbol,"OANDA:EURUSD"); assert.equal(config.dataFeedAvailable,false);
  assert.match(createTradingViewEmbedUrl(config),/^https:\/\/www\.tradingview\.com\/widgetembed\//);
  assert.throws(()=>createBrokerChartConfig({broker:"FXCM",symbol:"EURUSD"}),/تنها بروکر/);
  assert.throws(()=>createBrokerChartConfig({broker:"IG",symbol:"EURUSD"}),/تنها بروکر/);
});
