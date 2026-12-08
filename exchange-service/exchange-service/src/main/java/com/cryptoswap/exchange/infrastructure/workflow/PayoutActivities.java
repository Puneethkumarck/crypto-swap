package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@ActivityInterface
public interface PayoutActivities {

  @ActivityMethod
  @Nullable
  ResultWait requestPayout(UUID exchangeId);

  @ActivityMethod
  PayoutOutcome applyPayout(UUID exchangeId, PayoutSignal result);

  @ActivityMethod
  void payoutTimedOut(UUID exchangeId);
}
