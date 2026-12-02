package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

// What the Exchange Workflow asks of the service about the Posting of a confirmed deposit in the Ledger (ADR-0024).
// Each changes nothing when run again.
@ActivityInterface
public interface PostingActivities {

  // Moves the Exchange to the Posting and publishes the request, in one transaction, and says what to wait for: the
  // request's reference and the configured timeout.
  @ActivityMethod
  ResultWait requestPosting(UUID exchangeId);

  // Applies ledger-service's result for the request: a recorded Posting completes the step, a refused one fails it.
  @ActivityMethod
  void applyPosting(UUID exchangeId, PostingOutcome outcome);

  // Records that no result came in time, so the Exchange waits for an operator.
  @ActivityMethod
  void postingTimedOut(UUID exchangeId);
}
