package com.cryptoswap.compliance.application.controller.screening.mapper;

import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningSubject;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface RecipientAddressScreeningMapper {

  Asset toDomain(com.cryptoswap.compliance.api.model.Asset asset);

  ScreeningSubject subjectOf(RecipientAddressScreeningRequest request);

  @Mapping(target = "exchangeId", source = "subject.exchangeId")
  @Mapping(target = "unassignedDepositId", source = "subject.unassignedDepositId")
  ScreeningDecisionResponse toResponse(ScreeningSubject subject, Decision decision);
}
