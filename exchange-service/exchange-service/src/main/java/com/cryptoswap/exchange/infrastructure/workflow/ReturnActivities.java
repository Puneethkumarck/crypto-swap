package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@ActivityInterface
public interface ReturnActivities {

  @ActivityMethod
  @Nullable
  ResultWait requestVenueReturn(UUID exchangeId);

  @ActivityMethod
  PayoutOutcome applyVenueReturn(UUID exchangeId, PayoutSignal result);

  @ActivityMethod
  void venueReturnTimedOut(UUID exchangeId);

  @ActivityMethod
  ResultWait requestVenueReturnPosting(UUID exchangeId);

  @ActivityMethod
  void applyVenueReturnPosting(UUID exchangeId, PostingOutcome outcome);

  @ActivityMethod
  void venueReturnPostingTimedOut(UUID exchangeId);
}
