package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Component;

// The sweep Posting Activities on the service's worker: the domain changes the Exchange and writes the outbox,
// reading the timeout and the time, which Workflow code may not (ADR-0011, ADR-0024).
@Component
@RequiredArgsConstructor
class SweepPostingActivitiesImpl implements SweepPostingActivities {

  private final ExchangeCommandHandler commandHandler;

  @Override
  public ResultWait requestSweepPosting(UUID exchangeId) {
    return commandHandler.requestSweepPosting(exchangeId);
  }

  @Override
  public void applySweepPosting(UUID exchangeId, PostingOutcome outcome) {
    commandHandler.applySweepPosting(exchangeId, outcome);
  }

  @Override
  public void sweepPostingTimedOut(UUID exchangeId) {
    commandHandler.sweepPostingTimedOut(exchangeId);
  }
}
