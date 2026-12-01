package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.EventHandler;
import com.cryptoswap.compliance.domain.exceptions.DuplicateScreeningReferenceException;
import com.cryptoswap.compliance.domain.exceptions.ReusedScreeningReferenceException;
import com.cryptoswap.compliance.domain.screening.model.core.DepositScreening;
import com.cryptoswap.compliance.domain.screening.model.events.DepositScreeningRequestedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

// Screens each deposit screening request once per idempotent reference. A reference on record for the same deposit
// has had its result published, whatever it was, so a redelivery changes nothing; an unavailable result is not
// screened again under the same reference. A reference on record for another deposit is refused, so the request
// reaches the dead-letter topic. Unlike the standard's event handlers it holds no transaction itself: the vendor
// call sits between reading the record and writing it, so no transaction or connection is held during the call,
// and DepositScreeningCommandHandler owns the one transaction that records and publishes (docs/agents/harness.md).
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
      requireSameDeposit(request, recorded.get());
      log.info("Deposit screening {} of Exchange {} already on record: {}", request.reference(),
        request.exchangeId(), recorded.get().decision());
      return;
    }
    var result = screeningProvider.screenDeposit(request.exchangeId(), request.transaction());
    try {
      var screening = commandHandler.record(request, result);
      log.info("Deposit screening {} of Exchange {} screened {}: {}", request.reference(), request.exchangeId(),
        result, screening.decision());
    } catch (DuplicateScreeningReferenceException e) {
      // Another delivery recorded the reference first; it must have been for this same deposit.
      queryHandler.findDepositByReference(request.reference())
        .ifPresent(winner -> requireSameDeposit(request, winner));
      log.info("Deposit screening {} of Exchange {} was recorded by another delivery; this one changes nothing",
        request.reference(), request.exchangeId());
    }
  }

  private static void requireSameDeposit(DepositScreeningRequestedEvent request, DepositScreening recorded) {
    if (!isSameDeposit(request, recorded)) {
      throw ReusedScreeningReferenceException.forAnotherDeposit(request.reference(), recorded.exchangeId(),
        recorded.transaction().transactionHash(), request.exchangeId(), request.transaction().transactionHash());
    }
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
