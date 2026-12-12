package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.exceptions.ReusedScreeningReferenceException;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecipientAddressScreeningService {

  private final ScreeningProvider screeningProvider;
  private final AddressScreeningQueryHandler queryHandler;
  private final AddressScreeningCommandHandler commandHandler;

  public Decision screen(String reference, UUID exchangeId, Asset asset, String address) {
    var recorded = queryHandler.findFirstSettled(reference);
    if (recorded.isPresent()) {
      var earlier = recorded.get();
      if (!earlier.screens(exchangeId, asset, address)) {
        log.info("Address screening refused, reference {} is on record for another address exchangeId={}", reference,
          exchangeId);
        throw ReusedScreeningReferenceException.forAnotherAddress(reference, earlier.exchangeId(), exchangeId);
      }
      log.info("Address of Exchange {} already screened under {}: {}", exchangeId, reference, earlier.decision());
      return earlier.decision();
    }
    var result = screeningProvider.screenAddress(asset, address);
    var screening = commandHandler.record(reference, exchangeId, asset, address, result);
    log.info("Address of Exchange {} screened under {} {}: {}", exchangeId, reference, result,
      screening.decision());
    return screening.decision();
  }
}
