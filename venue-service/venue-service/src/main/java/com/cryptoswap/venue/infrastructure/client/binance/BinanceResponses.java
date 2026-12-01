package com.cryptoswap.venue.infrastructure.client.binance;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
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
    @Nullable BigDecimal minNotional,
    @Nullable BigDecimal maxNotional) {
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
}
