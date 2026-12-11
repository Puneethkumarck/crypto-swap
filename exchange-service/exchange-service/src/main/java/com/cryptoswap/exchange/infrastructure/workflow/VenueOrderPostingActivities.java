package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

@ActivityInterface
public interface VenueOrderPostingActivities {

  @ActivityMethod
  ResultWait requestVenueOrderPosting(UUID exchangeId, int number);

  @ActivityMethod
  void applyVenueOrderPosting(UUID exchangeId, int number, String reference, PostingOutcome outcome);

  @ActivityMethod
  void venueOrderPostingTimedOut(UUID exchangeId, int number);
}
