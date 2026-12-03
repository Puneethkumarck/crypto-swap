package com.cryptoswap.exchange.infrastructure.client.compliance.mapper;

import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ComplianceRecord;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// compliance-service's compliance record as the domain reads it. A deposit screening's amount takes its Asset; one
// with more decimal places than its Asset has is refused by CryptoAmount.
@Mapper(imports = CryptoAmount.class)
public interface ComplianceRecordMapper {

  ComplianceRecord toDomain(ComplianceRecordResponse record);

  ComplianceRecord.RecipientAddressScreening toDomain(ComplianceRecordResponse.RecipientAddressScreening screening);

  @Mapping(target = "amount", expression = "java(new CryptoAmount(screening.amount(), toDomain(screening.asset())))")
  ComplianceRecord.DepositScreening toDomain(ComplianceRecordResponse.DepositScreening screening);

  ComplianceRecord.ReviewDecision toDomain(ComplianceRecordResponse.ReviewDecision decision);

  ComplianceRecord.KycDocument toDomain(ComplianceRecordResponse.KycDocument document);

  com.cryptoswap.exchange.domain.common.model.Asset toDomain(com.cryptoswap.compliance.api.model.Asset asset);
}
