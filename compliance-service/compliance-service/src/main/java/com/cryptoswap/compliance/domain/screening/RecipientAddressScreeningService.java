package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.exceptions.ReusedScreeningReferenceException;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningSubject;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecipientAddressScreeningService {

  private final ScreeningProvider screeningProvider;
  private final AddressScreeningQueryHandler queryHandler;
  private final AddressScreeningCommandHandler commandHandler;

  public Decision screen(String reference, ScreeningSubject subject, Asset asset, String address) {
    var recorded = queryHandler.findFirstSettled(reference);
    if (recorded.isPresent()) {
      var earlier = recorded.get();
      if (!earlier.screens(subject, asset, address)) {
        log.info("Address screening refused, reference {} is on record for another address subject={}", reference,
          subject);
        throw ReusedScreeningReferenceException.forAnotherAddress(reference, earlier.subject(), subject);
      }
      log.info("Address of {} already screened under {}: {}", subject, reference, earlier.decision());
      return earlier.decision();
    }
    var result = screeningProvider.screenAddress(asset, address);
    var screening = commandHandler.record(reference, subject, asset, address, result);
    log.info("Address of {} screened under {} {}: {}", subject, reference, result,
      screening.decision());
    return screening.decision();
  }
}
