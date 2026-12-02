package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningWait;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Component;

// The screening Activities on the service's worker: the domain changes the Exchange and writes the outbox, reading
// the timeout and the time, which Workflow code may not (ADR-0011, ADR-0024).
@Component
@RequiredArgsConstructor
class ScreeningActivitiesImpl implements ScreeningActivities {

  private final ExchangeCommandHandler commandHandler;

  @Override
  public ScreeningWait requestScreening(UUID exchangeId) {
    return commandHandler.requestScreening(exchangeId);
  }

  @Override
  public void applyScreening(UUID exchangeId, ScreeningDecision decision) {
    commandHandler.applyScreening(exchangeId, decision);
  }

  @Override
  public void screeningTimedOut(UUID exchangeId) {
    commandHandler.screeningTimedOut(exchangeId);
  }
}
