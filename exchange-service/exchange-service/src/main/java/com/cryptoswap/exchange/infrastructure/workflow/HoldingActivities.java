package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveStart;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

// What the Exchange Workflow asks of the service about the move of an unclaimed deposit to the holding wallet (#34,
// ADR-0004). Each changes nothing when run again.
@ActivityInterface
public interface HoldingActivities {

  // Called when the holding-move timer fires. Decides from the record: a Refund Address on file is answered, so the
  // refund is requested instead; otherwise reads the network fee estimate for BTC and ETH, then records the move and
  // publishes its transfer request in one transaction and answers what to wait for, or moves the Exchange to Failed
  // when the deposit is too small to move.
  @ActivityMethod
  HoldingMoveStart requestMove(UUID exchangeId);

  // Called once requestMove has failed for good, with the failure: what was decided when an earlier attempt decided it
  // after all; otherwise stops the Exchange for an operator.
  @ActivityMethod
  HoldingMoveStart moveUnrequested(UUID exchangeId, String cause);

  // Applies custody-service's result received for the move, and says whether the move completed.
  @ActivityMethod
  boolean applyMove(UUID exchangeId, TransferSignal result);

  // Records that no result came in time, so the Exchange waits for an operator.
  @ActivityMethod
  void moveTimedOut(UUID exchangeId);
}
