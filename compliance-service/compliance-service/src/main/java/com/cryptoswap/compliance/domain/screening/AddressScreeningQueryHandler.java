package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import lombok.RequiredArgsConstructor;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class AddressScreeningQueryHandler {

  private final ComplianceRecordRepository complianceRecordRepository;

  @Transactional(readOnly = true)
  public Optional<AddressScreening> findFirstSettled(String reference) {
    return complianceRecordRepository.findFirstSettled(reference);
  }

  @Transactional(readOnly = true)
  public Optional<AddressScreening> findFirstByReference(String reference) {
    return complianceRecordRepository.findFirstByReference(reference);
  }
}
