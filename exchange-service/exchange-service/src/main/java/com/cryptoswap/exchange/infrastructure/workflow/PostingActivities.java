package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

@ActivityInterface
public interface PostingActivities {

  @ActivityMethod
  ResultWait requestPosting(UUID exchangeId);

  @ActivityMethod
  void applyPosting(UUID exchangeId, String reference, PostingOutcome outcome);

  @ActivityMethod
  void postingTimedOut(UUID exchangeId);
}
