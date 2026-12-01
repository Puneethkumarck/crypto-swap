package com.cryptoswap.venue.application.controller.quote.mapper;

import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.quote.model.core.VenueQuote;
import java.math.BigDecimal;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface VenueQuoteMapper {

  Asset toDomain(com.cryptoswap.venue.api.model.Asset asset);

  @Mapping(target = "send", source = "pair.send")
  @Mapping(target = "receive", source = "pair.receive")
  VenueQuoteResponse toResponse(VenueQuote quote);

  CryptoAmountResponse toResponse(CryptoAmount amount);

  // MapStruct's own conversion uses toString(), which writes 6000 without trailing zeros as 6E+3.
  default String toDecimalString(BigDecimal value) {
    return value.toPlainString();
  }
}
