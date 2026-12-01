package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.EventHandler;
import com.cryptoswap.compliance.domain.exceptions.DuplicateScreeningReferenceException;
import com.cryptoswap.compliance.domain.screening.model.core.DepositScreening;
import com.cryptoswap.compliance.domain.screening.model.events.DepositScreeningRequestedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

// Screens each deposit screening request once per idempotent reference. A reference on record has had its result
// published, whatever it was, so a redelivery changes nothing; an unavailable result is not screened again under
// the same reference. Unlike the standard's event handlers it holds no transaction itself: the vendor call sits
// between reading the record and writing it, so no transaction or connection is held during the call, and
// DepositScreeningCommandHandler owns the one transaction that records and publishes (docs/agents/harness.md).
@Slf4j
@Component
@RequiredArgsConstructor
public class DepositScreeningRequestedEventHandler implements EventHandler<DepositScreeningRequestedEvent> {

  private final ScreeningProvider screeningProvider;
  private final ComplianceRecordQueryHandler queryHandler;
  private final DepositScreeningCommandHandler commandHandler;

  @Override
  public void handle(DepositScreeningRequestedEvent request) {
    var recorded = queryHandler.findDepositByReference(request.reference());
    if (recorded.isPresent()) {
      logRedelivery(request, recorded.get());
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

  // Another request under a known reference is dropped either way; one that differs means the reference was
  // reused for another deposit, which only a bug in the caller explains.
  private static void logRedelivery(DepositScreeningRequestedEvent request, DepositScreening recorded) {
    if (isSameDeposit(request, recorded)) {
      log.info("Deposit screening {} of Exchange {} already on record: {}", request.reference(),
        request.exchangeId(), recorded.decision());
      return;
    }
    log.warn("Deposit screening {} is on record for Exchange {} and transaction {}; a request under the same "
      + "reference for Exchange {} and transaction {} is dropped", request.reference(), recorded.exchangeId(),
      recorded.transaction().transactionHash(), request.exchangeId(), request.transaction().transactionHash());
  }

  private static boolean isSameDeposit(DepositScreeningRequestedEvent request, DepositScreening recorded) {
    var requested = request.transaction();
    var onRecord = recorded.transaction();
    return request.exchangeId().equals(recorded.exchangeId())
      && requested.depositAddress().equals(onRecord.depositAddress())
      && requested.transactionHash().equals(onRecord.transactionHash())
      && requested.asset() == onRecord.asset()
      && requested.amount().value().compareTo(onRecord.amount().value()) == 0;
  }
}
