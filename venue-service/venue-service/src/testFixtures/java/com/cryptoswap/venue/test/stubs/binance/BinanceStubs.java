package com.cryptoswap.venue.test.stubs.binance;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import java.time.Duration;
import java.util.List;

// Binance's four endpoints as venue-service calls them, with bodies shaped like Binance's
// documented responses.
public class BinanceStubs {

  public static final String TICKER_PRICE = "/api/v3/ticker/price";
  public static final String EXCHANGE_INFO = "/api/v3/exchangeInfo";
  public static final String TRADE_FEE = "/sapi/v1/asset/tradeFee";
  public static final String CAPITAL_CONFIG = "/sapi/v1/capital/config/getall";

  public record Market(String symbol, String base, String quote, String price, String minQty, String maxQty,
    String minNotional, String maxNotional) {
  }

  // The limits Binance showed for each market on 2026-11-30.
  public static final List<Market> MARKETS = List.of(
    new Market("BTCUSDT", "BTC", "USDT", "50000.00000000", "0.00001000", "9000.00000000", "5.00000000",
      "9000000.00000000"),
    new Market("ETHUSDT", "ETH", "USDT", "3000.00000000", "0.00010000", "9000.00000000", "5.00000000",
      "9000000.00000000"),
    new Market("ETHBTC", "ETH", "BTC", "0.06000000", "0.00100000", "100000.00000000", "0.00010000", "9000000.00000000"),
    new Market("BTCUSDC", "BTC", "USDC", "50010.00000000", "0.00001000", "9000.00000000", "5.00000000",
      "9000000.00000000"),
    new Market("ETHUSDC", "ETH", "USDC", "3001.00000000", "0.00010000", "9000.00000000", "5.00000000",
      "9000000.00000000"),
    new Market("USDCUSDT", "USDC", "USDT", "1.00010000", "1.00000000", "10000000.00000000", "5.00000000",
      "9000000.00000000"));

  private final WireMockServer server;

  public BinanceStubs(WireMockServer server) {
    this.server = server;
  }

  public void stubEveryMarket() {
    MARKETS.forEach(market -> stubMarket(market, "TRADING"));
    stubCapitalConfig();
  }

  public void stubMarket(Market market, String status) {
    stubPrice(market.symbol(), market.price());
    server.stubFor(bySymbol(EXCHANGE_INFO, market.symbol()).willReturn(okJson(
      """
        {
          "timezone": "UTC",
          "serverTime": 1764547200000,
          "rateLimits": [],
          "exchangeFilters": [],
          "symbols": [
            {
              "symbol": "%s",
              "status": "%s",
              "baseAsset": "%s",
              "baseAssetPrecision": 8,
              "quoteAsset": "%s",
              "quotePrecision": 8,
              "orderTypes": ["LIMIT", "MARKET"],
              "filters": [
                {"filterType": "PRICE_FILTER", "minPrice": "0.01000000", "maxPrice": "1000000.00000000", "tickSize": "0.01000000"},
                {"filterType": "LOT_SIZE", "minQty": "%s", "maxQty": "%s", "stepSize": "%s"},
                {"filterType": "MARKET_LOT_SIZE", "minQty": "0.00000000", "maxQty": "162.89177506", "stepSize": "0.00000000"},
                {"filterType": "NOTIONAL", "minNotional": "%s", "applyMinToMarket": true, "maxNotional": "%s", "applyMaxToMarket": false, "avgPriceMins": 5}
              ],
              "permissionSets": [["SPOT"]]
            }
          ]
        }
        """
        .formatted(market.symbol(), status, market.base(), market.quote(), market.minQty(), market.maxQty(),
          market.minQty(), market.minNotional(), market.maxNotional()))));
    server.stubFor(bySymbol(TRADE_FEE, market.symbol()).willReturn(okJson("""
      [{"symbol": "%s", "makerCommission": "0.001", "takerCommission": "0.001"}]
      """.formatted(market.symbol()))));
  }

  public void stubPrice(String symbol, String price) {
    server.stubFor(bySymbol(TICKER_PRICE, symbol).willReturn(okJson("""
      {"symbol": "%s", "price": "%s"}
      """.formatted(symbol, price))));
  }

  public void stubCapitalConfig() {
    server.stubFor(get(urlPathEqualTo(CAPITAL_CONFIG)).willReturn(okJson(
      """
        [
          {"coin": "BTC", "name": "Bitcoin", "networkList": [
            {"network": "BNB", "coin": "BTC", "isDefault": false, "withdrawEnable": true, "withdrawFee": "0.0000001", "withdrawMin": "0.0000001", "withdrawMax": "10000"},
            {"network": "BTC", "coin": "BTC", "isDefault": true, "withdrawEnable": true, "withdrawFee": "0.00002", "withdrawMin": "0.0001", "withdrawMax": "10000"}
          ]},
          {"coin": "ETH", "name": "Ethereum", "networkList": [
            {"network": "ETH", "coin": "ETH", "isDefault": true, "withdrawEnable": true, "withdrawFee": "0.0008", "withdrawMin": "0.001", "withdrawMax": "10000"}
          ]},
          {"coin": "USDT", "name": "TetherUS", "networkList": [
            {"network": "TRX", "coin": "USDT", "isDefault": true, "withdrawEnable": true, "withdrawFee": "1", "withdrawMin": "10", "withdrawMax": "9999999"},
            {"network": "ETH", "coin": "USDT", "isDefault": false, "withdrawEnable": true, "withdrawFee": "3.2", "withdrawMin": "10", "withdrawMax": "9999999"}
          ]},
          {"coin": "USDC", "name": "USD Coin", "networkList": [
            {"network": "ETH", "coin": "USDC", "isDefault": true, "withdrawEnable": true, "withdrawFee": "3.5", "withdrawMin": "10", "withdrawMax": "9999999"}
          ]}
        ]
        """)));
  }

  public void stubServerError(String path) {
    server.stubFor(get(urlPathEqualTo(path)).atPriority(1).willReturn(aResponse().withStatus(503)));
  }

  public void stubDelay(String path, Duration delay) {
    server.stubFor(get(urlPathEqualTo(path)).atPriority(1)
      .willReturn(okJson("{}").withFixedDelay((int) delay.toMillis())));
  }

  public void stubBody(String path, ResponseDefinitionBuilder response) {
    server.stubFor(get(urlPathEqualTo(path)).atPriority(1).willReturn(response));
  }

  private static MappingBuilder bySymbol(String path, String symbol) {
    return get(urlPathEqualTo(path)).withQueryParam("symbol", equalTo(symbol));
  }
}
