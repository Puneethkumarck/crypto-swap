package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

@ActivityInterface
public interface PayoutPostingActivities {

  @ActivityMethod
  ResultWait requestPayoutPosting(UUID exchangeId);

  @ActivityMethod
  void applyPayoutPosting(UUID exchangeId, PostingOutcome outcome);

  @ActivityMethod
  void payoutPostingTimedOut(UUID exchangeId);
}
