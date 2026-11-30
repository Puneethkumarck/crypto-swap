package com.cryptoswap.venue.infrastructure.client.binance;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

// The fields venue-service reads from Binance's answers; everything else is ignored.
final class BinanceResponses {

  private BinanceResponses() {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record TickerPrice(@Nullable String symbol, @Nullable BigDecimal price) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record ExchangeInfo(@Nullable List<SymbolInfo> symbols) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record SymbolInfo(
    @Nullable String symbol,
    @Nullable String status,
    @Nullable String baseAsset,
    @Nullable String quoteAsset,
    @Nullable List<Filter> filters) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Filter(
    @Nullable String filterType,
    @Nullable BigDecimal minQty,
    @Nullable BigDecimal maxQty,
    @Nullable BigDecimal minNotional,
    @Nullable BigDecimal maxNotional) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record TradeFee(@Nullable String symbol, @Nullable BigDecimal takerCommission) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record CoinConfig(@Nullable String coin, @Nullable List<NetworkConfig> networkList) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record NetworkConfig(@Nullable String network, @Nullable BigDecimal withdrawFee) {
  }
}
