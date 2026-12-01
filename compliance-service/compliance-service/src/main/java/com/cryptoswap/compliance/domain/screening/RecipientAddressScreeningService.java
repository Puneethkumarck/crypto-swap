package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import org.springframework.stereotype.Service;

// Not transactional: it calls the screening vendor between reading the record and writing to it, so no transaction
// or connection is held during the call.
@Slf4j
@Service
@RequiredArgsConstructor
public class RecipientAddressScreeningService {

  private final ScreeningProvider screeningProvider;
  private final AddressScreeningQueryHandler queryHandler;
  private final AddressScreeningCommandHandler commandHandler;

  public Decision screen(UUID exchangeId, Asset asset, String address) {
    var recorded = queryHandler.findFirstSettled(exchangeId, asset, address);
    if (recorded.isPresent()) {
      log.info("Recipient Address of Exchange {} already screened: {}", exchangeId, recorded.get().decision());
      return recorded.get().decision();
    }
    var result = screeningProvider.screenAddress(asset, address);
    var screening = commandHandler.record(exchangeId, asset, address, result);
    log.info("Recipient Address of Exchange {} screened {}: {}", exchangeId, result, screening.decision());
    return screening.decision();
  }
}
