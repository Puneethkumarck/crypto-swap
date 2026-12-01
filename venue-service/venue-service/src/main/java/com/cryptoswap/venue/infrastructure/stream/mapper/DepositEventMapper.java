package com.cryptoswap.venue.infrastructure.stream.mapper;

import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.DepositCreditedEvent;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.depositwatch.model.events.DepositCredited;
import java.math.BigDecimal;
import org.mapstruct.Mapper;

@Mapper
public interface DepositEventMapper {

  DepositCreditedEvent toEvent(DepositCredited event);

  CryptoAmountResponse toResponse(CryptoAmount amount);

  // MapStruct's own conversion uses toString(), which can write an exponent.
  default String toDecimalString(BigDecimal value) {
    return value.toPlainString();
  }
}
