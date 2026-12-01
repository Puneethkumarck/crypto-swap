package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.EventHandler;
import com.cryptoswap.compliance.domain.exceptions.DuplicateScreeningReferenceException;
import com.cryptoswap.compliance.domain.screening.model.events.DepositScreeningRequested;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

// Screens each deposit screening request once per idempotent reference. A reference on record has had its result
// published, whatever it was, so a redelivery changes nothing; an unavailable result is not screened again under
// the same reference. Not transactional: the vendor call sits between reading the record and writing to it, so no
// transaction or connection is held during it.
@Slf4j
@Service
@RequiredArgsConstructor
public class DepositScreeningService implements EventHandler<DepositScreeningRequested> {

  private final ScreeningProvider screeningProvider;
  private final ComplianceRecordQueryHandler queryHandler;
  private final DepositScreeningCommandHandler commandHandler;

  @Override
  public void handle(DepositScreeningRequested request) {
    var recorded = queryHandler.findDepositByReference(request.reference());
    if (recorded.isPresent()) {
      log.info("Deposit screening {} of Exchange {} already on record: {}", request.reference(),
        request.exchangeId(), recorded.get().decision());
      if (!recorded.get().exchangeId().equals(request.exchangeId())) {
        log.warn("Deposit screening {} is on record for Exchange {}, not {}", request.reference(),
          recorded.get().exchangeId(), request.exchangeId());
      }
      return;
    }
    var result = screeningProvider.screenDeposit(request.exchangeId(), request.transaction());
    try {
      var screening = commandHandler.record(request, result);
      log.info("Deposit screening {} of Exchange {} screened {}: {}", request.reference(), request.exchangeId(),
        result, screening.decision());
    } catch (DuplicateScreeningReferenceException e) {
      log.info("Deposit screening {} of Exchange {} was recorded by another delivery; this one changes nothing",
        request.reference(), request.exchangeId());
    }
  }
}
