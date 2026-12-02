package com.cryptoswap.custody.infrastructure.stream.mapper;

import com.cryptoswap.custody.api.model.DepositDroppedNotification;
import com.cryptoswap.custody.api.model.DepositNotification;
import com.cryptoswap.custody.domain.deposit.model.events.DepositDropped;
import com.cryptoswap.custody.domain.deposit.model.events.DepositNotified;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// Domain events to the contracts in custody-service-api; a domain record is never serialised. The
// deposit's publicId stays in custody-service.
@Mapper
public interface DepositEventMapper {

  @Mapping(target = "asset", source = "amount.asset")
  @Mapping(target = "amount", source = "amount.value")
  DepositNotification toEvent(DepositNotified event);

  @Mapping(target = "asset", source = "amount.asset")
  @Mapping(target = "amount", source = "amount.value")
  DepositDroppedNotification toEvent(DepositDropped event);
}
