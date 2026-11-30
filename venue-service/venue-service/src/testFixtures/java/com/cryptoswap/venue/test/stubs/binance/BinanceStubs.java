package com.cryptoswap.venue.test.stubs.binance;

import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.AllCoins;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.CoinConfigResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.ExchangeInfoResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.NetworkResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.SymbolResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.TickerPriceResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.TradeFeeResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;

// Binance's four endpoints as venue-service calls them, one StubDefinition each, with answers
// shaped like Binance's documented responses.
public class BinanceStubs {

  public static final String TRADING = "TRADING";
  public static final String TAKER_FEE_RATE = "0.001";

  public record Market(String symbol, String base, String quote, String price, String minQty, String maxQty,
    String minNotional, String maxNotional) {
  }

  // The limits Binance showed for each market on 2026-11-30.
  public static final Market BTC_USDT = new Market("BTCUSDT", "BTC", "USDT", "50000.00000000", "0.00001000",
    "9000.00000000", "5.00000000", "9000000.00000000");
  public static final Market ETH_USDT = new Market("ETHUSDT", "ETH", "USDT", "3000.00000000", "0.00010000",
    "9000.00000000", "5.00000000", "9000000.00000000");
  public static final Market ETH_BTC = new Market("ETHBTC", "ETH", "BTC", "0.06000000", "0.00100000",
    "100000.00000000", "0.00010000", "9000000.00000000");
  public static final Market BTC_USDC = new Market("BTCUSDC", "BTC", "USDC", "50010.00000000", "0.00001000",
    "9000.00000000", "5.00000000", "9000000.00000000");
  public static final Market ETH_USDC = new Market("ETHUSDC", "ETH", "USDC", "3001.00000000", "0.00010000",
    "9000.00000000", "5.00000000", "9000000.00000000");
  public static final Market USDC_USDT = new Market("USDCUSDT", "USDC", "USDT", "1.00010000", "1.00000000",
    "10000000.00000000", "5.00000000", "9000000.00000000");
  public static final List<Market> MARKETS = List.of(BTC_USDT, ETH_USDT, ETH_BTC, BTC_USDC, ETH_USDC, USDC_USDT);

  // Each coin's networks, its own first where Binance lists another before it.
  public static final List<CoinConfigResponse> COINS = List.of(
    new CoinConfigResponse("BTC", "Bitcoin", List.of(
      network("BNB", "BTC", false, "0.0000001", "0.0000001", "10000"),
      network("BTC", "BTC", true, "0.00002", "0.0001", "10000"))),
    new CoinConfigResponse("ETH", "Ethereum", List.of(network("ETH", "ETH", true, "0.0008", "0.001", "10000"))),
    new CoinConfigResponse("USDT", "TetherUS", List.of(
      network("TRX", "USDT", true, "1", "10", "9999999"),
      network("ETH", "USDT", false, "3.2", "10", "9999999"))),
    new CoinConfigResponse("USDC", "USD Coin", List.of(network("ETH", "USDC", true, "3.5", "10", "9999999"))));

  private final TickerPriceStubDefinition tickerPrice;
  private final ExchangeInfoStubDefinition exchangeInfo;
  private final TradeFeeStubDefinition tradeFee;
  private final CapitalConfigStubDefinition capitalConfig;

  public BinanceStubs(ObjectMapper objectMapper, WireMockServer server) {
    this.tickerPrice = new TickerPriceStubDefinition(objectMapper, server);
    this.exchangeInfo = new ExchangeInfoStubDefinition(objectMapper, server);
    this.tradeFee = new TradeFeeStubDefinition(objectMapper, server);
    this.capitalConfig = new CapitalConfigStubDefinition(objectMapper, server);
  }

  public TickerPriceStubDefinition tickerPrice() {
    return tickerPrice;
  }

  public ExchangeInfoStubDefinition exchangeInfo() {
    return exchangeInfo;
  }

  public TradeFeeStubDefinition tradeFee() {
    return tradeFee;
  }

  public CapitalConfigStubDefinition capitalConfig() {
    return capitalConfig;
  }

  public void stubEveryMarket() {
    MARKETS.forEach(market -> stubMarket(market, TRADING));
    stubCapitalConfig();
  }

  public void stubMarket(Market market, String status) {
    stubTickerPrice(market.symbol(), new TickerPriceResponse(market.symbol(), market.price()));
    stubExchangeInfo(market.symbol(), exchangeInfoOf(market, status));
    stubTradeFee(market.symbol(), List.of(new TradeFeeResponse(market.symbol(), TAKER_FEE_RATE, TAKER_FEE_RATE)));
  }

  public void stubTickerPrice(String symbol, TickerPriceResponse response) {
    tickerPrice.respondsWith(symbol, response);
  }

  public void stubExchangeInfo(String symbol, ExchangeInfoResponse response) {
    exchangeInfo.respondsWith(symbol, response);
  }

  public void stubTradeFee(String symbol, List<TradeFeeResponse> response) {
    tradeFee.respondsWith(symbol, response);
  }

  public void stubCapitalConfig() {
    stubCapitalConfig(COINS);
  }

  public void stubCapitalConfig(List<CoinConfigResponse> response) {
    capitalConfig.respondsWith(new AllCoins(), response);
  }

  public static ExchangeInfoResponse exchangeInfoOf(Market market, String status) {
    return new ExchangeInfoResponse("UTC", 1764547200000L, List.of(new SymbolResponse(market.symbol(), status,
      market.base(), market.quote(), List.of(
        Map.of("filterType", "PRICE_FILTER", "minPrice", "0.01000000", "maxPrice", "1000000.00000000", "tickSize",
          "0.01000000"),
        Map.of("filterType", "LOT_SIZE", "minQty", market.minQty(), "maxQty", market.maxQty(), "stepSize",
          market.minQty()),
        Map.of("filterType", "MARKET_LOT_SIZE", "minQty", "0.00000000", "maxQty", "162.89177506", "stepSize",
          "0.00000000"),
        Map.of("filterType", "NOTIONAL", "minNotional", market.minNotional(), "applyMinToMarket", true,
          "maxNotional", market.maxNotional(), "applyMaxToMarket", false, "avgPriceMins", 5)))));
  }

  private static NetworkResponse network(String network, String coin, boolean isDefault, String withdrawFee,
    String withdrawMin, String withdrawMax) {
    return new NetworkResponse(network, coin, isDefault, true, withdrawFee, withdrawMin, withdrawMax);
  }
}
