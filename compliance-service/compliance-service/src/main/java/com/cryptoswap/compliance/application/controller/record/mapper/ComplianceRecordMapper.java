package com.cryptoswap.compliance.application.controller.record.mapper;

import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.domain.review.model.core.KycDocumentLink;
import com.cryptoswap.compliance.domain.review.model.core.ReviewDecision;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.domain.screening.model.core.DepositScreening;
import com.cryptoswap.compliance.domain.screening.model.query.ComplianceRecord;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface ComplianceRecordMapper {

  ComplianceRecordResponse toResponse(ComplianceRecord record);

  ComplianceRecordResponse.RecipientAddressScreening toResponse(AddressScreening screening);

  @Mapping(target = "asset", source = "transaction.amount.asset")
  @Mapping(target = "depositAddress", source = "transaction.depositAddress")
  @Mapping(target = "transactionHash", source = "transaction.transactionHash")
  @Mapping(target = "amount", source = "transaction.amount.value")
  ComplianceRecordResponse.DepositScreening toResponse(DepositScreening screening);

  ComplianceRecordResponse.ReviewDecision toResponse(ReviewDecision decision);

  ComplianceRecordResponse.KycDocument toResponse(KycDocumentLink link);
}
