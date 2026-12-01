package com.cryptoswap.compliance.infrastructure.stream;

import com.cryptoswap.compliance.domain.EventPublisher;
import com.cryptoswap.compliance.domain.screening.model.events.DepositScreenedEvent;
import com.cryptoswap.compliance.infrastructure.stream.mapper.DepositScreeningEventMapper;
import io.namastack.outbox.Outbox;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Writes the result to the outbox in the caller's transaction, keyed by the Exchange ID (ADR-0014); it is sent
// only once that transaction commits. Outside a transaction it fails rather than send on its own.
@Component
@RequiredArgsConstructor
class OutboxEventPublisher implements EventPublisher<DepositScreenedEvent> {

  private final Outbox outbox;
  private final DepositScreeningEventMapper mapper;

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void publish(DepositScreenedEvent event) {
    outbox.schedule(mapper.toEvent(event), event.exchangeId().toString());
  }
}
