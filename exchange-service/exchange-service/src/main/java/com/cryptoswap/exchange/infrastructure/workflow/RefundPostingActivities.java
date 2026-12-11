package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

@ActivityInterface
public interface RefundPostingActivities {

  @ActivityMethod
  ResultWait requestRefundPosting(UUID exchangeId);

  @ActivityMethod
  void applyRefundPosting(UUID exchangeId, String reference, PostingOutcome outcome);

  @ActivityMethod
  void refundPostingTimedOut(UUID exchangeId);
}
