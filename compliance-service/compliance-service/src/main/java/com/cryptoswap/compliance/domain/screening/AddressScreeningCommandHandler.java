package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.domain.screening.model.core.CompliancePolicy;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import lombok.RequiredArgsConstructor;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// Records a screening result with the Compliance policy's decision, in one transaction.
@Component
@RequiredArgsConstructor
public class AddressScreeningCommandHandler {

  private final ComplianceRecordRepository complianceRecordRepository;
  private final CompliancePolicy compliancePolicy;
  private final Clock clock;

  @Transactional
  public AddressScreening record(UUID exchangeId, Asset asset, String address, ScreeningResult result) {
    var decision = compliancePolicy.recipientAddress().decide(result);
    return complianceRecordRepository.save(AddressScreening.createNew(exchangeId, asset, address, result, decision,
      clock.instant()));
  }
}
