package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@ActivityInterface
public interface RefundActivities {

  @ActivityMethod
  @Nullable
  ResultWait requestRefund(UUID exchangeId, RefundReason reason);

  @ActivityMethod
  @Nullable
  Instant holdingMoveDueAt(UUID exchangeId);

  @ActivityMethod
  @Nullable
  ResultWait refundUnrequested(UUID exchangeId, RefundReason reason, String cause);

  @ActivityMethod
  void applyRefund(UUID exchangeId, TransferSignal result);

  @ActivityMethod
  void refundTimedOut(UUID exchangeId);
}
