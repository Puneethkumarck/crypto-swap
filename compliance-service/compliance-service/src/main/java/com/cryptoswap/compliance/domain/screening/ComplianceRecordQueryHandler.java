package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.review.ReviewRecordRepository;
import com.cryptoswap.compliance.domain.screening.model.core.DepositScreening;
import com.cryptoswap.compliance.domain.screening.model.query.ComplianceRecord;
import lombok.RequiredArgsConstructor;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// Reads an Exchange's whole compliance record, and deposit screenings by their reference.
@Component
@RequiredArgsConstructor
public class ComplianceRecordQueryHandler {

  private final ComplianceRecordRepository complianceRecordRepository;
  private final ReviewRecordRepository reviewRecordRepository;

  @Transactional(readOnly = true)
  public ComplianceRecord find(UUID exchangeId) {
    return new ComplianceRecord(exchangeId, complianceRecordRepository.findByExchangeId(exchangeId),
      complianceRecordRepository.findDepositsByExchangeId(exchangeId),
      reviewRecordRepository.findDecisionsByExchangeId(exchangeId),
      reviewRecordRepository.findKycDocumentsByExchangeId(exchangeId));
  }

  @Transactional(readOnly = true)
  public Optional<DepositScreening> findDepositByReference(String reference) {
    return complianceRecordRepository.findDepositByReference(reference);
  }
}
