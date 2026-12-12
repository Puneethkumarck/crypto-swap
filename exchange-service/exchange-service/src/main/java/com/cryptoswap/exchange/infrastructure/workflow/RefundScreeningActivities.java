package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreeningEnd;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreeningStart;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

@ActivityInterface(namePrefix = "RefundScreening")
public interface RefundScreeningActivities {

  @ActivityMethod
  RefundScreeningStart requestRefundScreening(UUID exchangeId, RefundReason reason);

  @ActivityMethod
  RefundScreeningStart requestVenueReturnScreening(UUID exchangeId);

  @ActivityMethod
  RefundScreeningEnd applyRefundScreening(UUID exchangeId, String reference, ScreeningDecision decision);

  @ActivityMethod
  void refundScreeningTimedOut(UUID exchangeId, String reference);
}
