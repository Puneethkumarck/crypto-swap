package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Component;

// The payout Posting Activities on the service's worker: the domain changes the Exchange and writes the outbox, reading
// the timeout and the time, which Workflow code may not (ADR-0011, ADR-0024).
@Component
@RequiredArgsConstructor
class PayoutPostingActivitiesImpl implements PayoutPostingActivities {

  private final ExchangeCommandHandler commandHandler;

  @Override
  public ResultWait requestPayoutPosting(UUID exchangeId) {
    return commandHandler.requestPayoutPosting(exchangeId);
  }

  @Override
  public void applyPayoutPosting(UUID exchangeId, PostingOutcome outcome) {
    commandHandler.applyPayoutPosting(exchangeId, outcome);
  }

  @Override
  public void payoutPostingTimedOut(UUID exchangeId) {
    commandHandler.payoutPostingTimedOut(exchangeId);
  }
}
