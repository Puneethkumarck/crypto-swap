package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Component;

// The refund Posting Activities on the service's worker: the domain changes the Exchange and writes the outbox, reading
// the timeout and the time, which Workflow code may not (ADR-0011, ADR-0024).
@Component
@RequiredArgsConstructor
class RefundPostingActivitiesImpl implements RefundPostingActivities {

  private final ExchangeCommandHandler commandHandler;

  @Override
  public ResultWait requestRefundPosting(UUID exchangeId) {
    return commandHandler.requestRefundPosting(exchangeId);
  }

  @Override
  public void applyRefundPosting(UUID exchangeId, PostingOutcome outcome) {
    commandHandler.applyRefundPosting(exchangeId, outcome);
  }

  @Override
  public void refundPostingTimedOut(UUID exchangeId) {
    commandHandler.refundPostingTimedOut(exchangeId);
  }
}
