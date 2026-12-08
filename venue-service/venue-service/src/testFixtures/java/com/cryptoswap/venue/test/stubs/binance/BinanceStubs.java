package com.cryptoswap.venue.test.stubs.binance;

import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.AccountTradeResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.AccountTradesRequest;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.AllCoins;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.CoinConfigResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.DepositAddressRequest;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.DepositAddressResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.DepositHistoryRequest;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.DepositRecordResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.ExchangeInfoResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.FillResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.NetworkResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.NewOrderRequest;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.OrderResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.QueryOrderRequest;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.SymbolResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.TickerPriceResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.TradeFeeResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.WithdrawHistoryRequest;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.WithdrawRequest;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.WithdrawResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.WithdrawalRecordResponse;
import com.cryptoswap.venue.test.stubs.binance.DepositHistoryStubDefinition.Step;
import com.github.tomakehurst.wiremock.WireMockServer;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;

public class BinanceStubs {

  public static final String TRADING = "TRADING";
  public static final String TAKER_FEE_RATE = "0.001";

  public record Market(String symbol, String base, String quote, String price, String minQty, String maxQty,
    String minNotional, String maxNotional) {
  }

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

  public static final List<CoinConfigResponse> COINS = List.of(
    new CoinConfigResponse("BTC", "Bitcoin", List.of(
      network("BNB", "BTC", false, "0.0000001", "0.0000001", "10000"),
      network("BTC", "BTC", true, "0.00002", "0.0001", "10000"))),
    new CoinConfigResponse("ETH", "Ethereum", List.of(network("ETH", "ETH", true, "0.0008", "0.001", "10000"))),
    new CoinConfigResponse("USDT", "TetherUS", List.of(
      network("TRX", "USDT", true, "1", "10", "9999999"),
      network("ETH", "USDT", false, "3.2", "10", "9999999"))),
    new CoinConfigResponse("USDC", "USD Coin", List.of(network("ETH", "USDC", true, "3.5", "10", "9999999"))));

  public static final int PENDING = 0;
  public static final int SUCCESS = 1;
  public static final int CREDITED_NOT_WITHDRAWABLE = 6;
  public static final int REJECTED = 2;

  public static final String BTC_FUNDING_ADDRESS = "1HPn8Rx2y6nNSfagQBKy27GB99Vbzg89wv";
  public static final String ETH_FUNDING_ADDRESS = "0x1f9840a85d5af5bf1d1762f925bdaddc4201f984";

  private final TickerPriceStubDefinition tickerPrice;
  private final ExchangeInfoStubDefinition exchangeInfo;
  private final TradeFeeStubDefinition tradeFee;
  private final CapitalConfigStubDefinition capitalConfig;
  private final DepositAddressStubDefinition depositAddress;
  private final DepositHistoryStubDefinition depositHistory;
  private final NewOrderStubDefinition newOrder;
  private final QueryOrderStubDefinition queryOrder;
  private final AccountTradesStubDefinition accountTrades;
  private final WithdrawStubDefinition withdraw;
  private final WithdrawHistoryStubDefinition withdrawHistory;

  public BinanceStubs(ObjectMapper objectMapper, WireMockServer server) {
    this.tickerPrice = new TickerPriceStubDefinition(objectMapper, server);
    this.exchangeInfo = new ExchangeInfoStubDefinition(objectMapper, server);
    this.tradeFee = new TradeFeeStubDefinition(objectMapper, server);
    this.capitalConfig = new CapitalConfigStubDefinition(objectMapper, server);
    this.depositAddress = new DepositAddressStubDefinition(objectMapper, server);
    this.depositHistory = new DepositHistoryStubDefinition(objectMapper, server);
    this.newOrder = new NewOrderStubDefinition(objectMapper, server);
    this.queryOrder = new QueryOrderStubDefinition(objectMapper, server);
    this.accountTrades = new AccountTradesStubDefinition(objectMapper, server);
    this.withdraw = new WithdrawStubDefinition(objectMapper, server);
    this.withdrawHistory = new WithdrawHistoryStubDefinition(objectMapper, server);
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

  public DepositAddressStubDefinition depositAddress() {
    return depositAddress;
  }

  public DepositHistoryStubDefinition depositHistory() {
    return depositHistory;
  }

  public NewOrderStubDefinition newOrder() {
    return newOrder;
  }

  public QueryOrderStubDefinition queryOrder() {
    return queryOrder;
  }

  public AccountTradesStubDefinition accountTrades() {
    return accountTrades;
  }

  public WithdrawStubDefinition withdraw() {
    return withdraw;
  }

  public WithdrawHistoryStubDefinition withdrawHistory() {
    return withdrawHistory;
  }

  public static final String WITHDRAWAL_ID = "7213fea8e94b4a5593d507237e5a555b";
  public static final int WITHDRAWAL_EMAIL_SENT = 0;
  public static final int WITHDRAWAL_CANCELLED = 1;
  public static final int WITHDRAWAL_AWAITING_APPROVAL = 2;
  public static final int WITHDRAWAL_REJECTED = 3;
  public static final int WITHDRAWAL_PROCESSING = 4;
  public static final int WITHDRAWAL_FAILURE = 5;
  public static final int WITHDRAWAL_COMPLETED = 6;
  public static final int INSUFFICIENT_BALANCE = -4026;
  public static final String WITHDRAWAL_TX_ID = "0xb5ef8c13b968a406cc62a93a8bd80f9e9a906ef1b3fcf20a2e48573c17659268";

  public static WithdrawRequest withdrawal(String coin, String network, String address, String amount) {
    return new WithdrawRequest(coin, network, address, amount);
  }

  public void stubWithdrawalAccepted(WithdrawRequest request) {
    withdraw.respondsWith(request, new WithdrawResponse(WITHDRAWAL_ID));
  }

  public void stubWithdrawalRefused(WithdrawRequest request, int code) {
    withdraw.refuses(request, code, "The user has insufficient balance available");
  }

  public void stubWithdrawHistory(String coin, String withdrawOrderId, List<WithdrawalRecordResponse> answer) {
    withdrawHistory.respondsWith(new WithdrawHistoryRequest(coin, withdrawOrderId), answer);
  }

  public static WithdrawalRecordResponse withdrawalRecord(String coin, String network, String withdrawOrderId,
    String amount, int status, @Nullable String txId, @Nullable String transactionFee) {
    return new WithdrawalRecordResponse(WITHDRAWAL_ID, amount, transactionFee, coin, status, ETH_FUNDING_ADDRESS,
      txId, "2026-12-01 10:00:01", network, 0, withdrawOrderId, "", 12, 0, "",
      status == WITHDRAWAL_COMPLETED ? "2026-12-01 10:03:00" : null);
  }

  public static final long ORDER_ID = 12569099453L;
  public static final int NEW_ORDER_REJECTED = -2010;
  public static final int FILTER_FAILURE = -1013;

  public void stubOrder(NewOrderRequest request, OrderResponse answer) {
    newOrder.respondsWith(request, answer);
  }

  public void stubFilledSale(Market market, String quantity, String proceeds) {
    stubOrder(sell(market, quantity), placed(market, "SELL", "FILLED", quantity, proceeds,
      fill("3000.00000000", "0.25000000", "0.75000000", market.quote()),
      fill("3001.00000000", "0.25000000", "0.75012500", market.quote())));
  }

  public void stubOrderTakenOnTheSecondTry(NewOrderRequest request, OrderResponse answer) {
    newOrder.refusesOnceThenRespondsWith(request, HttpStatus.TOO_MANY_REQUESTS, answer);
  }

  public void stubRejectedOrder(NewOrderRequest request, int code) {
    newOrder.refuses(request, code, code == NEW_ORDER_REJECTED
      ? "Account has insufficient balance for requested action."
      : "Filter failure: LOT_SIZE");
  }

  public void stubFoundOrder(String symbol, String clientOrderId, OrderResponse answer,
    List<AccountTradeResponse> trades) {
    queryOrder.respondsWith(new QueryOrderRequest(symbol, clientOrderId), answer);
    accountTrades.respondsWith(new AccountTradesRequest(symbol, answer.orderId()), trades);
  }

  public void stubNoOtherOrders() {
    queryOrder.findsNothingForOtherOrders();
  }

  public static NewOrderRequest sell(Market market, String quantity) {
    return new NewOrderRequest(market.symbol(), "SELL", quantity, null);
  }

  public static NewOrderRequest buy(Market market, String quoteOrderQty) {
    return new NewOrderRequest(market.symbol(), "BUY", null, quoteOrderQty);
  }

  public static OrderResponse placed(Market market, String side, String status, String executedQty,
    String cummulativeQuoteQty, FillResponse... fills) {
    return order(market, NewOrderStubDefinition.CLIENT_ORDER_ID, side, status, executedQty, cummulativeQuoteQty,
      List.of(fills));
  }

  public static OrderResponse placedOffering(Market market, String status, String origQty, String executedQty,
    String cummulativeQuoteQty, FillResponse... fills) {
    return order(market, NewOrderStubDefinition.CLIENT_ORDER_ID, "SELL", status, origQty, executedQty,
      cummulativeQuoteQty, List.of(fills));
  }

  public static OrderResponse placedWithoutOrigQty(Market market, String status, String executedQty,
    String cummulativeQuoteQty, FillResponse... fills) {
    return order(market, NewOrderStubDefinition.CLIENT_ORDER_ID, "SELL", status, null, executedQty,
      cummulativeQuoteQty, List.of(fills));
  }

  public static OrderResponse found(Market market, String clientOrderId, String side, String status,
    String executedQty, String cummulativeQuoteQty) {
    return order(market, clientOrderId, side, status, executedQty, cummulativeQuoteQty, null);
  }

  public static OrderResponse foundOffering(Market market, String clientOrderId, String status, String origQty,
    String executedQty, String cummulativeQuoteQty) {
    return order(market, clientOrderId, "SELL", status, origQty, executedQty, cummulativeQuoteQty, null);
  }

  public static FillResponse fill(String price, String qty, String commission, String commissionAsset) {
    return new FillResponse(price, qty, commission, commissionAsset, 1650422481L);
  }

  public static AccountTradeResponse trade(Market market, String price, String qty, String quoteQty,
    String commission, String commissionAsset) {
    return new AccountTradeResponse(market.symbol(), 28457L, ORDER_ID, -1L, price, qty, quoteQty, commission,
      commissionAsset, 1764547260000L, false, false, true);
  }

  private static OrderResponse order(Market market, String clientOrderId, String side, String status,
    String executedQty, String cummulativeQuoteQty, @Nullable List<FillResponse> fills) {
    return order(market, clientOrderId, side, status, "SELL".equals(side) ? executedQty : "0.00000000", executedQty,
      cummulativeQuoteQty, fills);
  }

  private static OrderResponse order(Market market, String clientOrderId, String side, String status,
    @Nullable String origQty, String executedQty, String cummulativeQuoteQty, @Nullable List<FillResponse> fills) {
    return new OrderResponse(market.symbol(), ORDER_ID, -1L, clientOrderId, 1764547260000L, "0.00000000", origQty,
      executedQty, "0.00000000", cummulativeQuoteQty, status, "GTC", "MARKET", side, 1764547260000L, "EXPIRE_MAKER",
      fills);
  }

  public void stubFundingAddresses() {
    stubFundingAddress("BTC", "BTC", BTC_FUNDING_ADDRESS);
    stubFundingAddress("ETH", "ETH", ETH_FUNDING_ADDRESS);
    stubFundingAddress("USDT", "ETH", ETH_FUNDING_ADDRESS);
    stubFundingAddress("USDC", "ETH", ETH_FUNDING_ADDRESS);
  }

  public void stubFundingAddress(String coin, String network, String address) {
    depositAddress.respondsWith(new DepositAddressRequest(coin, network),
      new DepositAddressResponse(address, coin, "", "https://etherscan.io/address/" + address));
  }

  public void stubDepositHistory(String coin, String txId, List<DepositRecordResponse> answer) {
    depositHistory.respondsWith(new DepositHistoryRequest(coin, txId), answer);
  }

  public void scriptDepositHistory(String coin, String txId, List<Step> script) {
    depositHistory.plays(new DepositHistoryRequest(coin, txId), script);
  }

  public static Step absentFor(int polls) {
    return new Step(List.of(), polls);
  }

  public static Step answerFor(int polls, DepositRecordResponse... entries) {
    return new Step(List.of(entries), polls);
  }

  public static DepositRecordResponse deposit(String coin, String network, String txId, int status,
    @Nullable String amount) {
    return new DepositRecordResponse("769800519366885376", amount, coin, network, status, ETH_FUNDING_ADDRESS, "",
      txId, 1764547200000L, 1764547260000L, 0, "12/12", 0, 0, 0);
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
    return exchangeInfoOf(market, status, true);
  }

  public static ExchangeInfoResponse exchangeInfoWithoutMarketMinimumOf(Market market) {
    return exchangeInfoOf(market, TRADING, false);
  }

  private static ExchangeInfoResponse exchangeInfoOf(Market market, String status, boolean applyMinToMarket) {
    return new ExchangeInfoResponse("UTC", 1764547200000L, List.of(new SymbolResponse(market.symbol(), status,
      market.base(), market.quote(), List.of(
        Map.of("filterType", "PRICE_FILTER", "minPrice", "0.01000000", "maxPrice", "1000000.00000000", "tickSize",
          "0.01000000"),
        Map.of("filterType", "LOT_SIZE", "minQty", market.minQty(), "maxQty", market.maxQty(), "stepSize",
          market.minQty()),
        Map.of("filterType", "MARKET_LOT_SIZE", "minQty", "0.00000000", "maxQty", "162.89177506", "stepSize",
          "0.00000000"),
        Map.of("filterType", "NOTIONAL", "minNotional", market.minNotional(), "applyMinToMarket", applyMinToMarket,
          "maxNotional", market.maxNotional(), "applyMaxToMarket", false, "avgPriceMins", 5)))));
  }

  private static NetworkResponse network(String network, String coin, boolean isDefault, String withdrawFee,
    String withdrawMin, String withdrawMax) {
    return new NetworkResponse(network, coin, isDefault, true, withdrawFee, withdrawMin, withdrawMax);
  }
}
