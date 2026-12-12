package com.cryptoswap.compliance.infrastructure.stream.mapper;

import com.cryptoswap.compliance.api.model.AddressScreeningDecision;
import com.cryptoswap.compliance.domain.screening.model.events.AddressScreenedEvent;
import org.mapstruct.Mapper;

@Mapper
public interface AddressScreeningEventMapper {

  AddressScreeningDecision toEvent(AddressScreenedEvent event);
}
