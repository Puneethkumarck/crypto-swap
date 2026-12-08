package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveStart;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

@ActivityInterface
public interface HoldingActivities {

  @ActivityMethod
  HoldingMoveStart requestMove(UUID exchangeId);

  @ActivityMethod
  HoldingMoveStart moveUnrequested(UUID exchangeId, String cause);

  @ActivityMethod
  boolean applyMove(UUID exchangeId, TransferSignal result);

  @ActivityMethod
  void moveTimedOut(UUID exchangeId);
}
