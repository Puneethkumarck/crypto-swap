package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

@ActivityInterface
public interface SweepPostingActivities {

  @ActivityMethod
  ResultWait requestSweepPosting(UUID exchangeId);

  @ActivityMethod
  void applySweepPosting(UUID exchangeId, String reference, PostingOutcome outcome);

  @ActivityMethod
  void sweepPostingTimedOut(UUID exchangeId);
}
