package com.cryptoswap.venue.infrastructure.client.binance.mapper;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.quote.model.core.VenueMarket;
import com.cryptoswap.venue.domain.quote.model.core.VenueQuote;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.Filter;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.NetworkConfig;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.SymbolInfo;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.TickerPrice;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.TradeFee;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

// Binance's answers to the domain's market and withdrawal fee. The adapter checks that every field
// read here is present before it maps; how a reported amount becomes one of its Asset is the
// domain's (VenueMarket's limits, VenueQuote's network fee).
@Mapper(imports = {VenueMarket.class, Objects.class})
public interface BinanceMarketMapper {

  String TRADING = "TRADING";

  @Mapping(target = "base", source = "base")
  @Mapping(target = "quote", source = "quote")
  @Mapping(target = "trading", source = "info.status", qualifiedByName = "trading")
  @Mapping(target = "lastPrice", source = "ticker.price")
  @Mapping(target = "minQuantity", expression = "java(VenueMarket.lowerLimit(Objects.requireNonNull(lotSize.minQty()), base))")
  @Mapping(target = "maxQuantity", expression = "java(VenueMarket.upperLimit(Objects.requireNonNull(lotSize.maxQty()), base))")
  @Mapping(target = "minNotional", expression = "java(VenueMarket.lowerLimit(Objects.requireNonNull(notional.minNotional()), quote))")
  @Mapping(target = "maxNotional", expression = "java(VenueMarket.upperLimit(Objects.requireNonNull(notional.maxNotional()), quote))")
  @Mapping(target = "takerFeeRate", source = "fee.takerCommission")
  VenueMarket toMarket(Asset base, Asset quote, TickerPrice ticker, SymbolInfo info, Filter lotSize,
    Filter notional, TradeFee fee);

  default CryptoAmount toWithdrawalFee(NetworkConfig network, Asset asset) {
    return VenueQuote.networkFee(Objects.requireNonNull(network.withdrawFee()), asset);
  }

  @Named("trading")
  default boolean trading(@Nullable String status) {
    return TRADING.equals(status);
  }
}
