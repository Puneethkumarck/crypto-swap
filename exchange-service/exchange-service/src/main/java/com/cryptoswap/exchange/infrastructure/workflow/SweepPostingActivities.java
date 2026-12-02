package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

// What the Exchange Workflow asks of the service about the Posting of a credited sweep in the Ledger (ADR-0024).
// Each changes nothing when run again.
@ActivityInterface
public interface SweepPostingActivities {

  // Moves the Exchange to the sweep Posting and publishes the Posting request, in one transaction, and says what to
  // wait for: the request's reference and the configured timeout.
  @ActivityMethod
  ResultWait requestSweepPosting(UUID exchangeId);

  // Applies ledger-service's result received for the request.
  @ActivityMethod
  void applySweepPosting(UUID exchangeId, PostingOutcome outcome);

  // Records that no result came in time, so the Exchange waits for an operator.
  @ActivityMethod
  void sweepPostingTimedOut(UUID exchangeId);
}
