package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.ConversionStep;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@ActivityInterface
public interface VenueOrderActivities {

  @ActivityMethod
  @Nullable
  ResultWait requestVenueOrder(UUID exchangeId, int number);

  @ActivityMethod
  ConversionStep applyVenueOrder(UUID exchangeId, int number, VenueOrderSignal result);

  @ActivityMethod
  void venueOrderTimedOut(UUID exchangeId, int number);
}
