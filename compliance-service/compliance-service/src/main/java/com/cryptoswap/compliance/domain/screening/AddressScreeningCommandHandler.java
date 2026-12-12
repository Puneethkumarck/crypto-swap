package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.domain.screening.model.core.CompliancePolicy;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningSubject;
import lombok.RequiredArgsConstructor;
import java.time.Clock;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class AddressScreeningCommandHandler {

  private final ComplianceRecordRepository complianceRecordRepository;
  private final CompliancePolicy compliancePolicy;
  private final Clock clock;

  @Transactional
  public AddressScreening record(String reference, ScreeningSubject subject, Asset asset, String address,
    ScreeningResult result) {
    var decision = compliancePolicy.recipientAddress().decide(result);
    return complianceRecordRepository.save(AddressScreening.createNew(reference, subject, asset, address, result,
      decision, clock.instant()));
  }
}
