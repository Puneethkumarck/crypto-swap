package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheckResult;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@ActivityInterface
public interface SweepActivities {

  @ActivityMethod
  AmountCheckResult checkAmountReceived(UUID exchangeId);

  @ActivityMethod
  ResultWait requestSweep(UUID exchangeId);

  @ActivityMethod
  @Nullable
  ResultWait sweepUnrequested(UUID exchangeId, String cause);

  @ActivityMethod
  void applySweep(UUID exchangeId, TransferSignal result);

  @ActivityMethod
  void sweepTimedOut(UUID exchangeId);
}
