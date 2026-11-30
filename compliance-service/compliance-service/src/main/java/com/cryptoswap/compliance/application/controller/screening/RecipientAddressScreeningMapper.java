package com.cryptoswap.compliance.application.controller.screening;

import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.Decision;
import java.util.UUID;
import org.mapstruct.Mapper;

@Mapper
interface RecipientAddressScreeningMapper {

  Asset toDomain(com.cryptoswap.compliance.api.model.Asset asset);

  ScreeningDecisionResponse toResponse(UUID exchangeId, Decision decision);
}
