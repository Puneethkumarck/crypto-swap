package com.cryptoswap.venue.infrastructure.stream;

import com.cryptoswap.venue.domain.EventPublisher;
import com.cryptoswap.venue.domain.depositwatch.model.events.DepositCredited;
import com.cryptoswap.venue.infrastructure.stream.mapper.DepositEventMapper;
import io.namastack.outbox.Outbox;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Writes the event to the outbox in the caller's transaction, so it is sent only if the watch's
// change commits. The record is keyed by the Exchange ID, so one Exchange's events stay in order
// (ADR-0014).
@Component
@RequiredArgsConstructor
class OutboxEventPublisher implements EventPublisher<DepositCredited> {

  private final Outbox outbox;
  private final DepositEventMapper mapper;

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void publish(DepositCredited event) {
    outbox.schedule(mapper.toEvent(event), event.exchangeId().toString());
  }
}
