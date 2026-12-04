package com.cryptoswap.venue.test.stubs.binance;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

// Binance's answers as its API documentation shows them, decimals as strings, with fields
// venue-service does not read, so a stub looks like the real thing.
@NoArgsConstructor(access = PRIVATE)
public final class BinanceStubModels {

  public record TickerPriceResponse(String symbol, String price) {
  }

  public record ExchangeInfoResponse(String timezone, long serverTime, List<SymbolResponse> symbols) {
  }

  public record SymbolResponse(String symbol, String status, String baseAsset, String quoteAsset,
    List<Map<String, Object>> filters) {
  }

  public record TradeFeeResponse(String symbol, String makerCommission, String takerCommission) {
  }

  public record CoinConfigResponse(String coin, String name, List<NetworkResponse> networkList) {
  }

  public record NetworkResponse(String network, String coin, boolean isDefault, boolean withdrawEnable,
    String withdrawFee, String withdrawMin, String withdrawMax) {
  }

  // The capital configuration is asked for all coins at once, with no parameter.
  public record AllCoins() {
  }

  public record DepositAddressRequest(String coin, String network) {
  }

  public record DepositAddressResponse(String address, String coin, String tag, String url) {
  }

  public record DepositHistoryRequest(String coin, String txId) {
  }

  // POST /api/v3/order: a MARKET order sells either quantity or quoteOrderQty; the other is absent.
  public record NewOrderRequest(String symbol, String side, @Nullable String quantity,
    @Nullable String quoteOrderQty) {
  }

  public record QueryOrderRequest(String symbol, String origClientOrderId) {
  }

  public record AccountTradesRequest(String symbol, long orderId) {
  }

  // An order as Binance answers a placement with newOrderRespType FULL, or a query (no fills).
  public record OrderResponse(String symbol, long orderId, long orderListId, String clientOrderId, long transactTime,
    String price, @Nullable String origQty, String executedQty, String origQuoteOrderQty, String cummulativeQuoteQty,
    String status, String timeInForce, String type, String side, long workingTime, String selfTradePreventionMode,
    @Nullable List<FillResponse> fills) {
  }

  public record FillResponse(String price, String qty, String commission, String commissionAsset, long tradeId) {
  }

  public record AccountTradeResponse(String symbol, long id, long orderId, long orderListId, String price, String qty,
    String quoteQty, String commission, String commissionAsset, long time, boolean isBuyer, boolean isMaker,
    boolean isBestMatch) {
  }

  // POST /sapi/v1/capital/withdraw/apply: the withdrawOrderId is the service's own, so a stub matches
  // any UUID there.
  public record WithdrawRequest(String coin, String network, String address, String amount) {
  }

  public record WithdrawResponse(String id) {
  }

  public record WithdrawHistoryRequest(String coin, String withdrawOrderId) {
  }

  // One entry of the withdrawal history, shaped like Binance's documented example.
  public record WithdrawalRecordResponse(String id, String amount, @Nullable String transactionFee, String coin,
    int status, String address, @Nullable String txId, String applyTime, String network, int transferType,
    String withdrawOrderId, String info, int confirmNo, int walletType, String txKey,
    @Nullable String completeTime) {
  }

  // Binance's error answer: a negative code and a text.
  public record ErrorResponse(int code, String msg) {
  }

  public record DepositRecordResponse(String id, @Nullable String amount, String coin, String network, int status,
    String address, String addressTag, String txId, long insertTime, long completeTime, int transferType,
    String confirmTimes, int unlockConfirm, int walletType, int travelRuleStatus) {
  }
}
