package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Component;

// The holding Posting Activities on the service's worker: the domain changes the Exchange and writes the outbox,
// reading the timeout and the time, which Workflow code may not (ADR-0011, ADR-0024).
@Component
@RequiredArgsConstructor
class HoldingPostingActivitiesImpl implements HoldingPostingActivities {

  private final ExchangeCommandHandler commandHandler;

  @Override
  public ResultWait requestHoldingPosting(UUID exchangeId) {
    return commandHandler.requestHoldingPosting(exchangeId);
  }

  @Override
  public void applyHoldingPosting(UUID exchangeId, PostingOutcome outcome) {
    commandHandler.applyHoldingPosting(exchangeId, outcome);
  }

  @Override
  public void holdingPostingTimedOut(UUID exchangeId) {
    commandHandler.holdingPostingTimedOut(exchangeId);
  }
}
