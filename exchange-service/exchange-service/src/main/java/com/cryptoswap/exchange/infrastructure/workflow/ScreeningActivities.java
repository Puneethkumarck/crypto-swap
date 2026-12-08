package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

@ActivityInterface
public interface ScreeningActivities {

  @ActivityMethod
  ResultWait requestScreening(UUID exchangeId);

  @ActivityMethod
  void applyScreening(UUID exchangeId, ScreeningDecision decision);

  @ActivityMethod
  void screeningTimedOut(UUID exchangeId);

  @ActivityMethod
  ReviewOutcome reviewOutcome(UUID exchangeId);
}
