package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

// What the Exchange Workflow asks of the service about the Posting of a completed Venue Order in the Ledger (#26),
// the order named by its number. Each changes nothing when run again.
@ActivityInterface
public interface VenueOrderPostingActivities {

  // Moves the Exchange to order number n's Posting and publishes the Posting request, in one transaction, and says
  // what to wait for: the request's reference and the configured timeout.
  @ActivityMethod
  ResultWait requestVenueOrderPosting(UUID exchangeId, int number);

  // Applies ledger-service's result received for the request.
  @ActivityMethod
  void applyVenueOrderPosting(UUID exchangeId, int number, PostingOutcome outcome);

  // Records that no result came in time, so the Exchange waits for an operator.
  @ActivityMethod
  void venueOrderPostingTimedOut(UUID exchangeId, int number);
}
