package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.LaterDeposit;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.time.Instant;
import java.util.UUID;

@ActivityInterface
public interface DepositActivities {

  @ActivityMethod
  DepositProgress recordDeposit(UUID exchangeId, DepositSignal deposit);

  @ActivityMethod
  LaterDeposit recordLaterDeposit(UUID exchangeId, DepositSignal deposit);

  @ActivityMethod
  DepositProgress dropDeposit(UUID exchangeId, String transferId);

  @ActivityMethod
  Instant expire(UUID exchangeId);
}
