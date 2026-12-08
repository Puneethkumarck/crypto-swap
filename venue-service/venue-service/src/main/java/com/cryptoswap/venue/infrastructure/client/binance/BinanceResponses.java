package com.cryptoswap.venue.infrastructure.client.binance;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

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

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record DepositRecord(
    @Nullable String coin,
    @Nullable String network,
    @Nullable String txId,
    @Nullable Integer status,
    @Nullable BigDecimal amount) {
  }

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

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Fill(@Nullable BigDecimal qty, @Nullable BigDecimal commission, @Nullable String commissionAsset) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record AccountTrade(
    @Nullable Long orderId,
    @Nullable BigDecimal qty,
    @Nullable BigDecimal commission,
    @Nullable String commissionAsset) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record WithdrawAnswer(@Nullable String id) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record WithdrawalRecord(
    @Nullable String id,
    @Nullable String withdrawOrderId,
    @Nullable String coin,
    @Nullable JsonNode status,
    @Nullable String txId,
    @Nullable JsonNode transactionFee) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record ErrorAnswer(@Nullable Integer code, @Nullable String msg) {
  }
}
