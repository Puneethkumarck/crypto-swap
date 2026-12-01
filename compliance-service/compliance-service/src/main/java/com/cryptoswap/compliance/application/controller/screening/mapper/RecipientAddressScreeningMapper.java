package com.cryptoswap.compliance.application.controller.screening.mapper;

import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import java.util.UUID;
import org.mapstruct.Mapper;

@Mapper
public interface RecipientAddressScreeningMapper {

  Asset toDomain(com.cryptoswap.compliance.api.model.Asset asset);

  ScreeningDecisionResponse toResponse(UUID exchangeId, Decision decision);
}
