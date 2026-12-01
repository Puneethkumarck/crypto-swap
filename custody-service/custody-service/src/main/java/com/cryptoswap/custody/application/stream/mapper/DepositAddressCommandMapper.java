package com.cryptoswap.custody.application.stream.mapper;

import com.cryptoswap.custody.api.model.ReleaseDepositAddressCommand;
import com.cryptoswap.custody.domain.depositaddress.model.events.ReleaseDepositAddress;
import org.mapstruct.Mapper;

// The consumed Deposit Address release to its domain request.
@Mapper
public interface DepositAddressCommandMapper {

  ReleaseDepositAddress toDomain(ReleaseDepositAddressCommand command);
}
