package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

// What the Exchange Workflow asks of the service about the Posting of the confirmed payout in the Ledger (#28). Each
// changes nothing when run again.
@ActivityInterface
public interface PayoutPostingActivities {

  // Moves the Exchange to the payout's Posting and publishes the Posting request, in one transaction, and says what to
  // wait for: the request's reference and the configured timeout.
  @ActivityMethod
  ResultWait requestPayoutPosting(UUID exchangeId);

  // Applies ledger-service's result received for the request.
  @ActivityMethod
  void applyPayoutPosting(UUID exchangeId, PostingOutcome outcome);

  // Records that no result came in time, so an operator is alerted.
  @ActivityMethod
  void payoutPostingTimedOut(UUID exchangeId);
}
