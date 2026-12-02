package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Component;

// The Venue credit Activities on the service's worker: the domain changes the Exchange and writes the outbox,
// reading the timeout and the time, which Workflow code may not (ADR-0011, ADR-0024).
@Component
@RequiredArgsConstructor
class VenueCreditActivitiesImpl implements VenueCreditActivities {

  private final ExchangeCommandHandler commandHandler;

  @Override
  public ResultWait requestVenueCredit(UUID exchangeId) {
    return commandHandler.requestVenueCredit(exchangeId);
  }

  @Override
  public void applyVenueCredit(UUID exchangeId) {
    commandHandler.applyVenueCredit(exchangeId);
  }

  @Override
  public void venueCreditTimedOut(UUID exchangeId) {
    commandHandler.venueCreditTimedOut(exchangeId);
  }
}
