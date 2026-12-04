package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Component;

// The Venue Order Posting Activities on the service's worker: the domain changes the Exchange and writes the outbox,
// reading the timeout and the time, which Workflow code may not (ADR-0011, ADR-0024).
@Component
@RequiredArgsConstructor
class VenueOrderPostingActivitiesImpl implements VenueOrderPostingActivities {

  private final ExchangeCommandHandler commandHandler;

  @Override
  public ResultWait requestVenueOrderPosting(UUID exchangeId, int number) {
    return commandHandler.requestVenueOrderPosting(exchangeId, number);
  }

  @Override
  public void applyVenueOrderPosting(UUID exchangeId, int number, PostingOutcome outcome) {
    commandHandler.applyVenueOrderPosting(exchangeId, number, outcome);
  }

  @Override
  public void venueOrderPostingTimedOut(UUID exchangeId, int number) {
    commandHandler.venueOrderPostingTimedOut(exchangeId, number);
  }
}
