package com.cryptoswap.exchange.application.stream.mapper;

import com.cryptoswap.custody.api.model.DepositDroppedNotification;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositDropped;
import org.mapstruct.Mapper;

// custody-service's deposit-dropped notification as the domain takes it: only the Exchange and the transfer matter.
// The contract marks no field as required, so a missing transfer ID fails in DepositDropped and the record is
// dead-lettered at once.
@Mapper
public interface DepositDroppedMapper {

  DepositDropped toDomain(DepositDroppedNotification notification);
}
