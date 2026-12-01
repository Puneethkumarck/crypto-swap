package com.cryptoswap.compliance.infrastructure.stream.mapper;

import com.cryptoswap.compliance.api.model.DepositScreeningDecision;
import com.cryptoswap.compliance.domain.screening.model.events.DepositScreenedEvent;
import org.mapstruct.Mapper;

@Mapper
public interface DepositScreeningEventMapper {

  DepositScreeningDecision toEvent(DepositScreenedEvent event);
}
