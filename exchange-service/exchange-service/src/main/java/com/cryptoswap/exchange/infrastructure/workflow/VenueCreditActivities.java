package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

@ActivityInterface
public interface VenueCreditActivities {

  @ActivityMethod
  ResultWait requestVenueCredit(UUID exchangeId);

  @ActivityMethod
  void applyVenueCredit(UUID exchangeId);

  @ActivityMethod
  void venueCreditTimedOut(UUID exchangeId);
}
