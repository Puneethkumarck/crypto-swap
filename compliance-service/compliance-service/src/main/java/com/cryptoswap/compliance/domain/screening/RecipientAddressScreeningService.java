package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.domain.screening.model.core.CompliancePolicy;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecipientAddressScreeningService {

  private final ScreeningProvider screeningProvider;
  private final ComplianceRecordRepository complianceRecordRepository;
  private final CompliancePolicy compliancePolicy;
  private final Clock clock;

  public Decision screen(UUID exchangeId, Asset asset, String address) {
    var recorded = complianceRecordRepository.findFirstSettled(exchangeId, asset, address);
    if (recorded.isPresent()) {
      log.info("Recipient Address of Exchange {} already screened: {}", exchangeId, recorded.get().decision());
      return recorded.get().decision();
    }
    var result = screeningProvider.screenAddress(asset, address);
    var decision = compliancePolicy.decide(result);
    complianceRecordRepository.save(AddressScreening.record(exchangeId, asset, address, result, decision,
      clock.instant()));
    log.info("Recipient Address of Exchange {} screened {}: {}", exchangeId, result, decision);
    return decision;
  }
}
