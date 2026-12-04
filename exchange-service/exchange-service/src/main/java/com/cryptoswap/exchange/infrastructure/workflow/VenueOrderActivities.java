package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.ConversionStep;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// What the Exchange Workflow asks of the service about the Exchange's Venue Orders (#26), each named by its number,
// counted from 1, since every order enters the same Stages. Each changes nothing when run again.
@ActivityInterface
public interface VenueOrderActivities {

  // Records order number n and publishes its request, in one transaction, and says what to wait for: the request's
  // reference and the configured timeout. Null when n is past the cap, and the Exchange stopped for an operator.
  @ActivityMethod
  @Nullable
  ResultWait requestVenueOrder(UUID exchangeId, int number);

  // Applies venue-service's result received for order number n, and says what follows it.
  @ActivityMethod
  ConversionStep applyVenueOrder(UUID exchangeId, int number, VenueOrderSignal result);

  // Records that no result for order number n came in time, so the Exchange waits for an operator.
  @ActivityMethod
  void venueOrderTimedOut(UUID exchangeId, int number);
}
