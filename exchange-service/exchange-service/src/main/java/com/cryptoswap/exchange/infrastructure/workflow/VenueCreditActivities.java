package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

// What the Exchange Workflow asks of the service about the Venue's credit of a completed sweep (ADR-0002,
// ADR-0024). Each changes nothing when run again.
@ActivityInterface
public interface VenueCreditActivities {

  // Moves the Exchange to the Venue credit and publishes the watch request, in one transaction, and says what to wait
  // for: the request's reference and the configured timeout.
  @ActivityMethod
  ResultWait requestVenueCredit(UUID exchangeId);

  // Applies venue-service's report of the credit.
  @ActivityMethod
  void applyVenueCredit(UUID exchangeId);

  // Records that no credit was reported in time, so the Exchange waits for an operator.
  @ActivityMethod
  void venueCreditTimedOut(UUID exchangeId);
}
