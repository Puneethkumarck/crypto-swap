package com.cryptoswap.venue.application.stream.mapper;

import com.cryptoswap.venue.api.model.PlaceVenueOrderCommand;
import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.venueorder.model.events.PlaceVenueOrder;
import java.math.BigDecimal;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface PlaceVenueOrderMapper {

  @Mapping(target = "amount", expression = "java(amountOf(command.amount(), toAsset(command.sendAsset())))")
  PlaceVenueOrder toDomain(PlaceVenueOrderCommand command);

  Asset toAsset(com.cryptoswap.venue.api.model.Asset asset);

  default CryptoAmount amountOf(BigDecimal value, Asset asset) {
    return new CryptoAmount(value, asset);
  }
}
