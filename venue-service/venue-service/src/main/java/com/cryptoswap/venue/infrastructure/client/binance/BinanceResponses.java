package com.cryptoswap.venue.infrastructure.client.binance;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

// The fields venue-service reads from Binance's answers; everything else is ignored. Public for the
// mapper in the mapper subpackage only; nothing outside this adapter reads them.
public final class BinanceResponses {

  private BinanceResponses() {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record TickerPrice(@Nullable String symbol, @Nullable BigDecimal price) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record ExchangeInfo(@Nullable List<@Nullable SymbolInfo> symbols) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record SymbolInfo(
    @Nullable String symbol,
    @Nullable String status,
    @Nullable String baseAsset,
    @Nullable String quoteAsset,
    @Nullable List<@Nullable Filter> filters) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Filter(
    @Nullable String filterType,
    @Nullable BigDecimal minQty,
    @Nullable BigDecimal maxQty,
    @Nullable BigDecimal stepSize,
    @Nullable BigDecimal minNotional,
    @Nullable BigDecimal maxNotional,
    @Nullable Boolean applyMinToMarket) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record TradeFee(@Nullable String symbol, @Nullable BigDecimal takerCommission) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record CoinConfig(@Nullable String coin, @Nullable List<@Nullable NetworkConfig> networkList) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record NetworkConfig(@Nullable String network, @Nullable BigDecimal withdrawFee) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record DepositAddress(@Nullable String address, @Nullable String coin, @Nullable String tag) {
  }

  // One entry of the deposit history. Status 1 (success) and 6 (credited, not yet withdrawable)
  // mean the Venue has credited the deposit; 0 (pending), 2 (rejected), 7 (wrong deposit) and 8
  // (waiting for user confirmation) do not.
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record DepositRecord(
    @Nullable String coin,
    @Nullable String network,
    @Nullable String txId,
    @Nullable Integer status,
    @Nullable BigDecimal amount) {
  }

  // An order as Binance answers a placement (newOrderRespType FULL, with its fills) or a query (no
  // fills). Status FILLED, EXPIRED, EXPIRED_IN_MATCH and CANCELED are final, REJECTED placed nothing,
  // NEW, PENDING_NEW and PARTIALLY_FILLED may still fill. origQty (the quantity the order offered) and executedQty
  // are in the market's base Asset, cummulativeQuoteQty in its quote Asset.
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Order(
    @Nullable String symbol,
    @Nullable Long orderId,
    @Nullable String clientOrderId,
    @Nullable String status,
    @Nullable BigDecimal origQty,
    @Nullable BigDecimal executedQty,
    @Nullable BigDecimal cummulativeQuoteQty,
    @Nullable List<@Nullable Fill> fills) {
  }

  // One trade of an order in a placement's answer; the commission is in commissionAsset.
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Fill(@Nullable BigDecimal qty, @Nullable BigDecimal commission, @Nullable String commissionAsset) {
  }

  // One trade of our account, from the trade list.
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record AccountTrade(
    @Nullable Long orderId,
    @Nullable BigDecimal qty,
    @Nullable BigDecimal commission,
    @Nullable String commissionAsset) {
  }

  // Binance's answer to a withdrawal it took: its own withdrawal ID.
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record WithdrawAnswer(@Nullable String id) {
  }

  // One entry of the withdrawal history. Status 0 (email sent), 2 (awaiting approval) and 4
  // (processing) are pending; 6 is completed, with txId and transactionFee; 1 (cancelled), 3
  // (rejected) and 5 (failure) failed. info, Binance's text about a failure, is never read. status and
  // transactionFee are kept as read, so one that cannot be read is about this withdrawal alone and
  // never fails the decoding of the whole answer.
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record WithdrawalRecord(
    @Nullable String id,
    @Nullable String withdrawOrderId,
    @Nullable String coin,
    @Nullable JsonNode status,
    @Nullable String txId,
    @Nullable JsonNode transactionFee) {
  }

  // The body of a Binance error answer: a negative code and a text, which is never passed on.
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record ErrorAnswer(@Nullable Integer code, @Nullable String msg) {
  }
}
