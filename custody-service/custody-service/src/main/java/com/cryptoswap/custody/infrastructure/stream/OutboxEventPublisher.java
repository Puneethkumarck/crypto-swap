package com.cryptoswap.custody.infrastructure.stream;

import com.cryptoswap.custody.domain.EventPublisher;
import com.cryptoswap.custody.domain.deposit.model.events.DepositNotified;
import com.cryptoswap.custody.infrastructure.stream.mapper.DepositEventMapper;
import io.namastack.outbox.Outbox;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Writes the notification to the outbox in the caller's transaction, beside the deposit it
// announces; CustodyOutboxHandler sends it after commit. The key is the Exchange ID, or the
// Deposit Address when there is none (ADR-0014).
@Component
@RequiredArgsConstructor
class OutboxEventPublisher implements EventPublisher<DepositNotified> {

  private final Outbox outbox;
  private final DepositEventMapper mapper;

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void publish(DepositNotified event) {
    outbox.schedule(mapper.toEvent(event), event.key());
  }
}
