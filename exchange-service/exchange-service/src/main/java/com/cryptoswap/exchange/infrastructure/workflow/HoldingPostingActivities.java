package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

@ActivityInterface
public interface HoldingPostingActivities {

  @ActivityMethod
  ResultWait requestHoldingPosting(UUID exchangeId);

  @ActivityMethod
  void applyHoldingPosting(UUID exchangeId, PostingOutcome outcome);

  @ActivityMethod
  void holdingPostingTimedOut(UUID exchangeId);
}
