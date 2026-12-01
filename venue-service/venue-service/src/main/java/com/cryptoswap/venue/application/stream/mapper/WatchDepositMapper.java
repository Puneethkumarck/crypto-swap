package com.cryptoswap.venue.application.stream.mapper;

import com.cryptoswap.venue.api.model.WatchDepositCommand;
import com.cryptoswap.venue.domain.depositwatch.model.events.WatchDeposit;
import org.mapstruct.Mapper;

@Mapper
public interface WatchDepositMapper {

  WatchDeposit toDomain(WatchDepositCommand command);
}
