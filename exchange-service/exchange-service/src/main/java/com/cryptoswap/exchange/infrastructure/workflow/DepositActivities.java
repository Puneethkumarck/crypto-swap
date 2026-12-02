package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.time.Instant;
import java.util.UUID;

// What the Exchange Workflow asks of the service about a deposit (ADR-0024).
@ActivityInterface
public interface DepositActivities {

  // Records a deposit on the Exchange with its Stage change and Status event, in one transaction, and says how
  // far the deposit has come. Running it again with the same deposit changes nothing.
  @ActivityMethod
  DepositProgress recordDeposit(UUID exchangeId, DepositSignal deposit);

  // Expires an Exchange whose deadline passed with no deposit, with its Stage change and Status event, in one
  // transaction, and says when its late-deposit window ends. Running it again, or on an Exchange that took a
  // deposit, changes nothing.
  @ActivityMethod
  Instant expire(UUID exchangeId);
}
