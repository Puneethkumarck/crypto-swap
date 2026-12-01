package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.EventPublisher;
import com.cryptoswap.compliance.domain.screening.model.core.CompliancePolicy;
import com.cryptoswap.compliance.domain.screening.model.core.DepositScreening;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.cryptoswap.compliance.domain.screening.model.events.DepositScreenedEvent;
import com.cryptoswap.compliance.domain.screening.model.events.DepositScreeningRequestedEvent;
import lombok.RequiredArgsConstructor;
import java.time.Clock;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// Records a deposit screening with the Compliance policy's decision and writes its result to the outbox, in one
// transaction: the result is published only if the record is committed.
@Component
@RequiredArgsConstructor
public class DepositScreeningCommandHandler {

  private final ComplianceRecordRepository complianceRecordRepository;
  private final CompliancePolicy compliancePolicy;
  private final EventPublisher<DepositScreenedEvent> eventPublisher;
  private final Clock clock;

  @Transactional
  public DepositScreening record(DepositScreeningRequestedEvent request, ScreeningResult result) {
    var decision = compliancePolicy.deposit().decide(result);
    var screening = complianceRecordRepository.saveDeposit(DepositScreening.createNew(request.exchangeId(),
      request.reference(), request.transaction(), result, decision, clock.instant()));
    eventPublisher
      .publish(new DepositScreenedEvent(screening.exchangeId(), screening.reference(), screening.decision()));
    return screening;
  }
}
