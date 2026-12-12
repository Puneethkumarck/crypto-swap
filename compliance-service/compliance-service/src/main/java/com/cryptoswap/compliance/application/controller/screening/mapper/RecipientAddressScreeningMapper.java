package com.cryptoswap.compliance.application.controller.screening.mapper;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import org.mapstruct.Mapper;

@Mapper
public interface RecipientAddressScreeningMapper {

  Asset toDomain(com.cryptoswap.compliance.api.model.Asset asset);

  com.cryptoswap.compliance.api.model.Decision toResponse(Decision decision);
}
