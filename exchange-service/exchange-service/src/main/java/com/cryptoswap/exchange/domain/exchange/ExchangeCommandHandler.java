package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositWindow;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.NewExchange;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import lombok.RequiredArgsConstructor;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Records Exchanges. The Exchange and the outbox entry that starts its Workflow commit together, so an
// Exchange whose record committed always gets its Workflow (ADR-0024).
@Service
@RequiredArgsConstructor
public class ExchangeCommandHandler {

  private final ExchangeRepository exchanges;
  private final EventPublisher<StateChangedEvent> eventPublisher;
  private final DepositWindow depositWindow;
  private final Clock clock;

  // Throws ExchangeAlreadyExistsException when a concurrent creation with the same key recorded it first.
  @Transactional
  public Exchange create(NewExchange created) {
    var change = Exchange.createNew(created, depositWindow, clock);
    var saved = exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    return saved;
  }
}
