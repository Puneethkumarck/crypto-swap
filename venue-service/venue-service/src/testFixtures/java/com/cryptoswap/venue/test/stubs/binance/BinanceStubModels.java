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

  public record DepositRecordResponse(String id, @Nullable String amount, String coin, String network, int status,
    String address, String addressTag, String txId, long insertTime, long completeTime, int transferType,
    String confirmTimes, int unlockConfirm, int walletType, int travelRuleStatus) {
  }
}
