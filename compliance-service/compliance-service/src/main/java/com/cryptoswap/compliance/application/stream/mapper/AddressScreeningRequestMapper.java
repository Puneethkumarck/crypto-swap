package com.cryptoswap.compliance.application.stream.mapper;

import com.cryptoswap.compliance.api.model.AddressScreeningRequest;
import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.events.AddressScreeningRequestedEvent;
import org.mapstruct.Mapper;

@Mapper
public interface AddressScreeningRequestMapper {

  Asset toDomain(com.cryptoswap.compliance.api.model.Asset asset);

  AddressScreeningRequestedEvent toDomain(AddressScreeningRequest request);
}
