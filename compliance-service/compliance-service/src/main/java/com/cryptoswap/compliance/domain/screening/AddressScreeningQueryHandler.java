package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import lombok.RequiredArgsConstructor;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class AddressScreeningQueryHandler {

  private final ComplianceRecordRepository complianceRecordRepository;

  @Transactional(readOnly = true)
  public Optional<AddressScreening> findFirstSettled(UUID exchangeId, Asset asset, String address) {
    return complianceRecordRepository.findFirstSettled(exchangeId, asset, address);
  }
}
