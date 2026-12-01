package com.cryptoswap.venue.infrastructure.stream.mapper;

import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueOrderOutcome;
import com.cryptoswap.venue.api.model.VenueOrderSettledEvent;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.venueorder.model.events.VenueOrderSettled;
import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface VenueOrderEventMapper {

  @Mapping(target = "venueOrderId", source = "publicId")
  @Mapping(target = "outcome", expression = "java(outcomeOf(event.completed()))")
  VenueOrderSettledEvent toEvent(VenueOrderSettled event);

  CryptoAmountResponse toResponse(CryptoAmount amount);

  default VenueOrderOutcome outcomeOf(boolean completed) {
    return completed ? VenueOrderOutcome.COMPLETED : VenueOrderOutcome.FAILED;
  }

  // MapStruct's own conversion uses toString(), which can write an exponent.
  default @Nullable String toDecimalString(@Nullable BigDecimal value) {
    return value == null ? null : value.toPlainString();
  }
}
