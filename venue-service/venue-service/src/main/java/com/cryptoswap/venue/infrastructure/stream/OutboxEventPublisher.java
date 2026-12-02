package com.cryptoswap.venue.infrastructure.stream;

import com.cryptoswap.venue.domain.EventPublisher;
import com.cryptoswap.venue.domain.depositwatch.model.events.DepositCredited;
import com.cryptoswap.venue.domain.statemachine.StateChangedEvent;
import com.cryptoswap.venue.domain.venueorder.model.events.VenueOrderSettled;
import com.cryptoswap.venue.domain.withdrawal.model.events.WithdrawalSettled;
import com.cryptoswap.venue.infrastructure.stream.mapper.DepositEventMapper;
import com.cryptoswap.venue.infrastructure.stream.mapper.VenueOrderEventMapper;
import com.cryptoswap.venue.infrastructure.stream.mapper.WithdrawalEventMapper;
import io.namastack.outbox.Outbox;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Writes the event to the outbox in the caller's transaction, so it is sent only if the change
// commits. The record is keyed by the Exchange ID, not the aggregate's public id as the standard's
// sample has it, so one Exchange's events stay in order (ADR-0014).
@Component
@RequiredArgsConstructor
class OutboxEventPublisher implements EventPublisher<StateChangedEvent> {

  private final Outbox outbox;
  private final DepositEventMapper mapper;
  private final VenueOrderEventMapper venueOrderMapper;
  private final WithdrawalEventMapper withdrawalMapper;

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void publish(@Nullable StateChangedEvent event) {
    switch (event) {
      case null -> {
        // a transition declared with noAction()
      }
      case DepositCredited credited -> outbox.schedule(mapper.toEvent(credited), credited.exchangeId().toString());
      case VenueOrderSettled settled ->
        outbox.schedule(venueOrderMapper.toEvent(settled), settled.exchangeId().toString());
      case WithdrawalSettled settled ->
        outbox.schedule(withdrawalMapper.toEvent(settled), settled.exchangeId().toString());
      default -> throw new IllegalArgumentException("No contract for " + event.getClass().getSimpleName());
    }
  }
}
