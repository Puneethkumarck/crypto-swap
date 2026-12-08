package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// What the Exchange Workflow asks of the service about the refund of a deposit to the Refund Address (#30, ADR-0024).
// Each changes nothing when run again.
@ActivityInterface
public interface RefundActivities {

  // Reads the network fee estimate for BTC and ETH, then moves the Exchange to Failed with the reason and publishes the
  // refund's transfer request, in one transaction, and says what to wait for: the request's reference and the
  // configured timeout. Null when no transfer was requested: no Refund Address yet (Refund Pending, #31), or a deposit
  // no larger than the fee.
  @ActivityMethod
  @Nullable
  ResultWait requestRefund(UUID exchangeId, RefundReason reason);

  // When the deposit of an Exchange in Refund Pending is due to move to the holding wallet (#34): the configured delay
  // after it entered Refund Pending, whether or not the Guest's Refund Address has arrived since. The Workflow waits
  // until then for the signal that it was given, which a given address always sends (#31). Null in any other Stage.
  @ActivityMethod
  @Nullable
  Instant holdingMoveDueAt(UUID exchangeId);

  // Called once requestRefund has failed for good, with the failure: the refund's wait when an earlier attempt
  // requested it after all; otherwise stops the Exchange for an operator and gives null.
  @ActivityMethod
  @Nullable
  ResultWait refundUnrequested(UUID exchangeId, RefundReason reason, String cause);

  // Applies custody-service's result received for the refund.
  @ActivityMethod
  void applyRefund(UUID exchangeId, TransferSignal result);

  // Records that no result came in time, so the Exchange waits for an operator.
  @ActivityMethod
  void refundTimedOut(UUID exchangeId);
}
