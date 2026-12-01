package com.cryptoswap.exchange.infrastructure.client.venue.mapper;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.VenueTerms;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// Between venue-service's quote contract and the domain's terms. A field the domain cannot accept (a
// number that does not parse, an amount finer than its Asset, terms out of range) throws
// IllegalArgumentException.
@Mapper
public interface VenueQuoteMapper {

  com.cryptoswap.venue.api.model.Asset toRequest(Asset asset);

  Asset toDomain(com.cryptoswap.venue.api.model.Asset asset);

  @Mapping(target = "pair", source = "pair")
  @Mapping(target = "price", source = "quote.price")
  @Mapping(target = "venueMinimum", source = "quote.minimum")
  @Mapping(target = "venueMaximum", source = "quote.maximum")
  @Mapping(target = "venueFeeRate", source = "quote.venueFeeRate")
  @Mapping(target = "networkFee", source = "quote.networkFee")
  VenueTerms toDomain(Pair pair, VenueQuoteResponse quote);

  CryptoAmount toDomain(CryptoAmountResponse amount);
}
