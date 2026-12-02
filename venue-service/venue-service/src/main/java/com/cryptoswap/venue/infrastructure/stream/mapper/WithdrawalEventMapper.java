package com.cryptoswap.venue.infrastructure.stream.mapper;

import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.WithdrawalOutcome;
import com.cryptoswap.venue.api.model.WithdrawalSettledEvent;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.withdrawal.model.events.WithdrawalSettled;
import java.math.BigDecimal;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface WithdrawalEventMapper {

  @Mapping(target = "withdrawalId", source = "publicId")
  @Mapping(target = "outcome", expression = "java(outcomeOf(event.completed()))")
  WithdrawalSettledEvent toEvent(WithdrawalSettled event);

  CryptoAmountResponse toResponse(CryptoAmount amount);

  default WithdrawalOutcome outcomeOf(boolean completed) {
    return completed ? WithdrawalOutcome.COMPLETED : WithdrawalOutcome.FAILED;
  }

  // MapStruct's own conversion uses toString(), which can write an exponent.
  default String toDecimalString(BigDecimal value) {
    return value.toPlainString();
  }
}
