package com.cryptoswap.custody.infrastructure.stream;

import com.cryptoswap.custody.domain.EventPublisher;
import com.cryptoswap.custody.domain.transfer.model.events.TransferSettled;
import com.cryptoswap.custody.infrastructure.stream.mapper.TransferEventMapper;
import io.namastack.outbox.Outbox;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Writes a transfer's result to the outbox in the caller's transaction, beside the transfer it
// settles; CustodyOutboxHandler sends it after commit. The key is the Exchange ID, or the Deposit
// Address of a returned deposit no Exchange holds (ADR-0014).
@Component
@RequiredArgsConstructor
class TransferEventPublisher implements EventPublisher<TransferSettled> {

  private final Outbox outbox;
  private final TransferEventMapper mapper;

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void publish(TransferSettled event) {
    outbox.schedule(mapper.toEvent(event), event.key());
  }
}
