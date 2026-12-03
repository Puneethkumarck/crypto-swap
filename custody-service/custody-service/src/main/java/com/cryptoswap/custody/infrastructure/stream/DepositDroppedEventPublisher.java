package com.cryptoswap.custody.infrastructure.stream;

import com.cryptoswap.custody.domain.EventPublisher;
import com.cryptoswap.custody.domain.deposit.model.events.DepositDropped;
import com.cryptoswap.custody.infrastructure.stream.mapper.DepositEventMapper;
import io.namastack.outbox.Outbox;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Writes a deposit's drop to the outbox in the caller's transaction, beside the dropped deposit,
// and CustodyOutboxHandler sends it after commit. The key is the deposit's notifications' key: the
// Exchange ID, or the Deposit Address when there is none (ADR-0014).
@Component
@RequiredArgsConstructor
class DepositDroppedEventPublisher implements EventPublisher<DepositDropped> {

  private final Outbox outbox;
  private final DepositEventMapper mapper;

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void publish(DepositDropped event) {
    outbox.schedule(mapper.toEvent(event), event.key());
  }
}
